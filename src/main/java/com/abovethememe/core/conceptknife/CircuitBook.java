package com.abovethememe.core.conceptknife;

import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.CircuitParts.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** Per-level records. Unmodified blocks have no entry. Only in-flight
 * transitions need time checks; input changes come from neighbor callbacks. */
final class CircuitBook {
    private static final String TAG="above$circuitParts";
    private record Stroke(long due,int action,int data) {}
    private static final class Node {
        final String host;
        final Map<Part,UUID> holes=new EnumMap<>(Part.class);
        final List<CircuitPort> ports=new ArrayList<>();
        Sheet timer,loan;
        Sheet timer() { return timer==null ? loan : timer; }
        Stroke stroke;
        boolean retry,refresh;
        // A dimension can tick for a while before the chunk resumes on login.
        // Advance at most once per active tick, including neighbor callbacks
        // arriving on either side of the end-of-level update.
        long clock, lastTick=Long.MIN_VALUE;
        long time(ServerLevel level) {
            long tick=level.getGameTime();
            if (lastTick!=tick) {
                lastTick=tick;
                clock++;
                dirty(level);
            }
            return clock;
        }
        Node(String host) { this.host=host; }
        boolean pending() { return refresh || retry || stroke!=null || ports.stream().anyMatch(CircuitPort::pending); }
        boolean empty() { return holes.isEmpty() && ports.isEmpty() && timer()==null && stroke==null && !refresh; }
        boolean has(Sheet sheet) {
            return sheet.equals(timer) || ports.stream().anyMatch(p->!p.retired && !p.projected && p.sheet.equals(sheet));
        }
    }
    private final Map<Long,Node> sites=new HashMap<>();
    private final Set<Long> active=new HashSet<>();
    void shift(BlockPos from,BlockPos to) {
        if (PistonTransit.shift(sites,from,to)==null) return;
        if (active.remove(from.asLong())) active.add(to.asLong());
        borrowed.replaceAll((sheet,p)->p.pos.equals(from) ? new Projection(to,p.face,p.owner,p.held,p.port) : p);
    }
    private static String id(BlockState state) { return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(); }
    private static void dirty(ServerLevel level) { BlockMechanicManager.BlockSeverSavedData.get(level).setDirty(); }
    boolean empty() { return sites.isEmpty(); }
    boolean bound(BlockPos pos) { return sites.containsKey(pos.asLong()); }
    boolean missing(BlockPos pos,Part part) {
        var node=sites.get(pos.asLong());
        return node!=null && node.holes.containsKey(part);
    }
    int delay(BlockPos pos,int original) {
        var node=sites.get(pos.asLong());
        return node==null ? original : node.timer()!=null ? node.timer().ticks() :
                node.holes.containsKey(Part.DELAY) ? 0 : original;
    }
    int signal(BlockPos pos,Direction side) {
        var node=sites.get(pos.asLong());
        int value=0;
        if (node!=null) for (var port:node.ports) if (port.face.getOpposite()==side)
            value=Math.max(value,port.output);
        return value;
    }
    boolean connected(BlockPos pos,Direction side) {
        var node=sites.get(pos.asLong());
        if (node!=null) for (var port:node.ports) if (port.face.getAxis()==side.getAxis()) return true;
        return false;
    }
    private void update(ServerLevel level,BlockPos pos,Node node) {
        long key=pos.asLong();
        if (node.empty()) sites.remove(key);
        else sites.put(key,node);
        if (node.pending()) active.add(key);
        else active.remove(key);
        dirty(level);
    }
    private static void notify(ServerLevel level,BlockPos pos,boolean shape) {
        GraftedRedstone.refreshShapes(level,pos,shape,true);
        level.updateNeighborsAt(pos,level.getBlockState(pos).getBlock());
    }
    private static void row(List<TraitEntry> rows,Sheet sheet,String where) {
        rows.add(new TraitEntry(KIND_RULE,0,PREFIX+"take/"+sheet.key(),
                "[已嫁接] "+sheet.part().title(sheet.ticks())+" · "+where,sheet.part().hint,false));
    }
    void describe(BlockPos pos,List<TraitEntry> rows) {
        var node=sites.get(pos.asLong());
        if (node==null) return;
        if (node.timer!=null) row(rows,node.timer,"机构");
        for (var port:node.ports) if (!port.retired && !port.projected) row(rows,port.sheet,side(port.face)+"面输出");
    }
    ItemStack cut(ServerLevel level,BlockPos pos,String key) {
        var state=level.getBlockState(pos);
        var node=sites.get(pos.asLong());
        if (key.startsWith("take/")) {
            var sheet=Sheet.read(key.substring(5));
            if (sheet==null || node==null || !node.has(sheet)) return ItemStack.EMPTY;
            boolean timer=sheet.equals(node.timer);
            if (timer) node.timer=null;
            else node.ports.removeIf(p->!p.retired && !p.projected && p.sheet.equals(sheet) && !p.retire());
            update(level,pos,node);
            if (!timer) notify(level,pos,true);
            return sheet.paper();
        }
        for (var part:Part.values()) {
            if (!part.nativeTo(state) || !source(part,state).equals(key) || missing(pos,part)) continue;
            if (node==null) node=new Node(id(state));
            var sheet=new Sheet(part,part.ticks(state),UUID.randomUUID());
            node.holes.put(part,sheet.id());
            update(level,pos,node);
            if (part!=Part.DELAY) reevaluate(level,pos,state);
            return sheet.paper();
        }
        return ItemStack.EMPTY;
    }

    boolean give(ServerLevel level,BlockPos pos,Direction face,Sheet sheet) {
        var state=level.getBlockState(pos);
        if (state.isAir() || state.is(Blocks.MOVING_PISTON)) return false;
        var node=sites.get(pos.asLong());
        if (node==null) node=new Node(id(state));
        if (node.has(sheet)) return false;
        var part=sheet.part();
        if (sheet.id().equals(node.holes.get(part))) {
            node.holes.remove(part);
            update(level,pos,node);
            if (part!=Part.DELAY) reevaluate(level,pos,state);
            return true;
        }
        if (part==Part.DELAY && mechanism(level,pos,state)) {
            if (node.timer()!=null) return false;
            node.timer=sheet;
            update(level,pos,node);
            return true;
        }
        var port=new CircuitPort(face,sheet);
        if (!port.ready(level,pos)) return false;
        port.sample(level,pos,node.time(level));
        node.ports.add(port);
        update(level,pos,node);
        GraftedRedstone.refreshShapes(level,pos,true,false);
        return true;
    }

    private record Projection(BlockPos pos,Direction face,LivingEntity owner,boolean held,CircuitPort port) {}
    private final Map<Sheet,Projection> borrowed=new HashMap<>();

    /** A cast never gives the clicked block a recoverable copy. Committed
     * pulses are just pending edges, including when their caster moves on. */
    boolean project(ServerLevel level,BlockPos pos,Direction face,Sheet sheet,LivingEntity actor,
                    boolean held,boolean toggle) {
        if (!level.hasChunkAt(pos)) return false;
        var state=level.getBlockState(pos);
        if (state.isAir() || state.is(Blocks.MOVING_PISTON)) return false;
        var prior=borrowed.get(sheet);
        if (prior!=null && prior.pos.equals(pos) && prior.face==face && prior.owner==actor) {
            if (toggle) withdraw(level,sheet);
            return true;
        }
        boolean timer=sheet.part()==Part.DELAY && mechanism(level,pos,state);
        var node=sites.get(pos.asLong());
        if (timer && node!=null && node.timer()!=null && !sheet.equals(node.loan)) return false;
        var port=new CircuitPort(face,sheet);
        boolean burst=!timer && (sheet.part()==Part.PULSE || sheet.part()==Part.DELAY);
        if (!timer && !burst && !port.ready(level,pos)) return false;
        withdraw(level,sheet);
        if (!level.getBlockState(pos).is(state.getBlock())) return false;
        node=sites.computeIfAbsent(pos.asLong(),k->new Node(id(state)));
        if (burst) {
            port.fire(node.time(level));
        } else {
            borrowed.put(sheet,new Projection(pos.immutable(),face,actor,held,port));
            port.projected=true;
            if (timer) node.loan=sheet;
            else port.sample(level,pos,node.time(level));
        }
        if (!timer) node.ports.add(port);
        update(level,pos,node);
        if (!timer) GraftedRedstone.refreshShapes(level,pos,true,false);
        return true;
    }
    private static boolean mechanism(ServerLevel level,BlockPos pos,BlockState state) {
        return state.getBlock() instanceof PistonBaseBlock || state.is(Blocks.REPEATER)
                || PistonDrive.surfaces(level).bound(pos);
    }
    void withdraw(ServerLevel level,Sheet sheet) {
        var cast=borrowed.remove(sheet);
        if (cast==null) return;
        var node=sites.get(cast.pos.asLong());
        if (node==null) return;
        if (sheet.equals(node.loan)) node.loan=null;
        boolean port=node.ports.remove(cast.port);
        boolean loaded=level.hasChunkAt(cast.pos);
        if (port && !loaded) node.refresh=true;
        update(level,cast.pos,node);
        if (port && loaded) notify(level,cast.pos,true);
    }
    private void releaseExpired(ServerLevel level) {
        if (borrowed.isEmpty()) return;
        for (var sheet:List.copyOf(borrowed.keySet())) {
            var cast=borrowed.get(sheet);
            if (cast!=null && (cast.owner.level()!=level || cast.owner.isRemoved() || !cast.owner.isAlive()
                    || cast.owner.isSpectator() || !level.hasChunkAt(cast.pos)
                    || !SignalGrants.owns(cast.owner,sheet,cast.held))) withdraw(level,sheet);
        }
    }

    void changed(ServerLevel level,BlockPos pos) {
        var node=sites.get(pos.asLong());
        if (node==null || node.ports.isEmpty()) return;
        node.retry=false;
        for (var port:node.ports) {
            if (port.ready(level,pos)) port.sample(level,pos,node.time(level));
            else node.retry=true;
        }
        update(level,pos,node);
    }
    void observed(ServerLevel level,BlockPos pos,Direction side) {
        var node=sites.get(pos.asLong());
        if (node==null) return;
        for (var port:node.ports) if (port.observes(side)) {
            port.observe(node.time(level));
            update(level,pos,node);
        }
    }
    void opened(ServerLevel level,BlockPos pos) {
        var node=sites.get(pos.asLong());
        if (node==null) return;
        for (var port:node.ports) port.opened(node.time(level));
        update(level,pos,node);
    }
    boolean defer(ServerLevel level,BlockPos pos,Block host,int action,int data) {
        var node=sites.get(pos.asLong());
        if (node==null || !(host instanceof PistonBaseBlock)) return false;
        if (node.stroke!=null) return true;
        if (node.timer()==null) return false;
        node.stroke=new Stroke(node.time(level)+node.timer().ticks(),action,data);
        update(level,pos,node);
        return true;
    }
    void tick(ServerLevel level) {
        releaseExpired(level);
        if (active.isEmpty()) return;
        for (long key:List.copyOf(active)) {
            var node=sites.get(key);
            var pos=BlockPos.of(key);
            if (node==null || !level.isPositionEntityTicking(pos)) continue;
            var state=level.getBlockState(pos);
            if (!node.host.equals(id(state))) continue;
            long now=node.time(level);
            if (node.retry) changed(level,pos);
            boolean power=false;
            for (var port:node.ports) power|=port.advance(now);
            boolean shape=node.ports.removeIf(p->p.retired && !p.pending()) || node.refresh;
            node.refresh=false;
            var stroke=node.stroke;
            boolean move=stroke!=null && stroke.due<=now;
            if (move) node.stroke=null;
            if (move || power || shape) update(level,pos,node);
            if (move && state.getBlock() instanceof PistonBaseBlock && state.getValue(PistonBaseBlock.EXTENDED))
                level.blockEvent(pos,state.getBlock(),stroke.action,stroke.data);
            if (power || shape) notify(level,pos,shape);
        }
    }
    void removed(ServerLevel level,BlockPos pos,BlockState old,BlockState next) {
        var node=sites.get(pos.asLong());
        if (node==null) return;
        if (old.getBlock() instanceof PistonBaseBlock && old.getValue(PistonBaseBlock.EXTENDED)
                && next.is(Blocks.MOVING_PISTON)) return;
        if (old.is(Blocks.MOVING_PISTON) && node.host.equals(id(next))) return;
        sites.remove(pos.asLong());
        active.remove(pos.asLong());
        dirty(level);
        if (node.loan!=null) borrowed.remove(node.loan);
        for (var p:node.ports) if (p.projected) borrowed.remove(p.sheet);
        if (node.timer!=null) BlockHarvest.drop(level,pos,node.timer.paper());
        for (var p:node.ports) if (!p.retired && !p.projected) BlockHarvest.drop(level,pos,p.sheet.paper(),p.face);
    }

    void save(CompoundTag root) {
        var list=new ListTag();
        sites.forEach((key,node)->{
            var row=new CompoundTag();
            row.putLong("at",key);
            row.putString("host",node.host);
            row.putLong("clock",node.clock);
            row.putLong("lastTick",node.lastTick);
            node.holes.forEach((part,token)->row.putUUID(part.key,token));
            if (node.timer!=null) row.putString("timer",node.timer.key());
            if (node.stroke!=null) {
                row.putLong("due",node.stroke.due);
                row.putInt("action",node.stroke.action);
                row.putInt("data",node.stroke.data);
            }
            var ports=new ListTag();
            // Continuous casts belong to the carrier. Clear any powered
            // neighbors when the chunk comes back without its projection.
            if (node.refresh || node.ports.stream().anyMatch(p->p.projected)) row.putBoolean("refresh",true);
            for (var port:node.ports) if (!port.projected) ports.add(port.save());
            if (!ports.isEmpty()) row.put("ports",ports);
            if (node.retry) row.putBoolean("retry",true);
            list.add(row);
        });
        if (!list.isEmpty()) root.put(TAG,list);
    }
    void load(CompoundTag root) {
        borrowed.clear();
        sites.clear();
        active.clear();
        var list=root.getList(TAG,Tag.TAG_COMPOUND);
        for (int i=0;i<list.size();i++) {
            var row=list.getCompound(i);
            var node=new Node(row.getString("host"));
            node.clock=row.getLong("clock");
            node.lastTick=row.getLong("lastTick");
            for (var part:Part.values()) if (row.hasUUID(part.key)) node.holes.put(part,row.getUUID(part.key));
            if (row.contains("timer")) node.timer=Sheet.read(row.getString("timer"));
            if (row.contains("due")) node.stroke=new Stroke(row.getLong("due"),row.getInt("action"),row.getInt("data"));
            node.retry=row.getBoolean("retry");
            node.refresh=row.getBoolean("refresh");
            var ports=row.getList("ports",Tag.TAG_COMPOUND);
            for (int j=0;j<ports.size();j++) {
                var port=CircuitPort.read(ports.getCompound(j));
                if (port!=null) node.ports.add(port);
            }
            long pos=row.getLong("at");
            if (!node.empty()) sites.put(pos,node);
            if (node.pending()) active.add(pos);
        }
    }
}
