package com.abovethememe.core.authorbrush;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.*;

/** A detonation lists candidates before vanilla processes the blocks. Confirm the actual
 * transitions, and retire a cell on any subsequent edit, even an air -> glass -> air cycle. */
public final class BlastHistory {
    private BlastHistory() {}
    private record Cell(RealityLogEntry entry,CompoundTag row) {}
    private static final Map<String,Map<BlockPos,Cell>> CELLS=new HashMap<>();
    private static final Map<RealityLogEntry,ServerLevel> PENDING=new LinkedHashMap<>();
    private static final IdentityHashMap<DamageSource,String> CAUSES=new IdentityHashMap<>();
    private static CompoundTag writing;

    static void clear() { CELLS.clear(); PENDING.clear(); CAUSES.clear(); writing=null; }
    static void begin(DamageSource source,Entity direct,CompoundTag meta) {
        String action=UUID.randomUUID().toString();
        if (source!=null) CAUSES.put(source,action);
        meta.putString("inkAction",action);
        if (direct!=null) {
            meta.putUUID("carrier",direct.getUUID());
            LiveScene.remember(direct,action);
            if (direct instanceof Creeper creeper) meta.put("creeper",LifeHistory.snapshot(creeper));
        }
        meta.putBoolean("settling",true);
    }
    static String cause(DamageSource source) { return CAUSES.get(source); }

    static BlockPos pos(CompoundTag b) { return new BlockPos(b.getInt("x"),b.getInt("y"),b.getInt("z")); }
    private static ListTag cells(RealityLogEntry e) { return e.meta().getList("explosionBlocks",Tag.TAG_COMPOUND); }
    static void watch(RealityLogEntry e) {
        if (e.category()!=RealityLogEntry.Category.EXPLOSION) return;
        var index=CELLS.computeIfAbsent(e.dimensionId(),k->new HashMap<>());
        var list=cells(e);
        for (int i=0;i<list.size();i++) {
            var row=list.getCompound(i);
            if (row.getBoolean("touched")) continue;
            var at=pos(row);
            var old=index.put(at,new Cell(e,row));
            if (old!=null && old.entry!=e) retire(old);
        }
    }
    static void forget(RealityLogEntry e) {
        if (e.category()!=RealityLogEntry.Category.EXPLOSION) return;
        var index=CELLS.get(e.dimensionId());
        if (index==null) return;
        var list=cells(e);
        for (int i=0;i<list.size();i++) {
            var at=pos(list.getCompound(i));
            var cell=index.get(at);
            if (cell!=null && cell.entry==e) index.remove(at);
        }
    }
    static void queue(ServerLevel sl,RealityLogEntry e) { PENDING.put(e,sl); }
    private static void retire(Cell cell) {
        cell.row.putBoolean("touched",true);
        cell.entry.meta().putInt("touchedVersion",cell.entry.meta().getInt("touchedVersion")+1);
        InkArchive.changed(cell.entry);
    }
    public static void changed(ServerLevel sl,BlockPos pos,BlockState state) {
        if (CELLS.isEmpty()) return;
        var index=CELLS.get(sl.dimension().location().toString());
        if (index==null) return;
        var cell=index.get(pos);
        if (cell==null || cell.row==writing) return;
        if (cell.entry.meta().getBoolean("settling") && gap(state) && !cell.row.contains("after")) {
            cell.row.put("after",NbtUtils.writeBlockState(state));
            return;
        }
        if (!cell.entry.meta().getBoolean("settling") || cell.row.contains("after")) {
            retire(cell);
            index.remove(pos);
        }
    }
    static void tick() {
        if (!PENDING.isEmpty()) {
            var batch=new LinkedHashMap<>(PENDING);
            PENDING.clear();
            batch.forEach((entry,level)->finish(level,entry));
        }
        CAUSES.clear();
        BlastDrops.endTick();
    }
    private static boolean gap(BlockState state) {
        return state.isAir() || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)
                || state.is(Blocks.WATER) || state.is(Blocks.LAVA);
    }
    private static BlockState state(ServerLevel sl,CompoundTag row,String key) {
        return NbtUtils.readBlockState(sl.holderLookup(Registries.BLOCK),row.getCompound(key));
    }
    private static void finish(ServerLevel sl,RealityLogEntry e) {
        if (!e.meta().getBoolean("settling")) return;
        var list=cells(e);
        int unseen=Math.max(0,e.meta().getInt("blockCount")-list.size());
        for (int i=list.size()-1;i>=0;i--) {
            var row=list.getCompound(i);
            var p=pos(row);
            if (!row.contains("after") && sl.hasChunkAt(p)) {
                var now=sl.getBlockState(p);
                if (gap(now) && !state(sl,row,"state").equals(now)) row.put("after",NbtUtils.writeBlockState(now));
            }
            if (!row.contains("after")) {
                var index=CELLS.get(e.dimensionId());
                if (index!=null) index.remove(p,new Cell(e,row));
                list.remove(i);
            }
        }
        e.meta().remove("settling");
        e.meta().putInt("beyondRecord",unseen);
        e.meta().putInt("blockCount",list.size());
        e.meta().putInt("originalLoss",list.size());
        InkFuture.mend(sl,e);
        if (!e.meta().getBoolean("mended")) AuthorRollbackManager.confirmedExplosion(sl,e,list);
        InkArchive.changed(e);
    }
    static int remaining(RealityLogEntry e) {
        int n=0;
        var list=cells(e);
        for (int i=0;i<list.size();i++) {
            var row=list.getCompound(i);
            if (!row.getBoolean("touched") && !row.contains("applied")) n++;
        }
        return n;
    }

    private static BlockPos partner(BlockState s,BlockPos p) {
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF))
            return s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.LOWER?p.above():p.below();
        if (s.getBlock() instanceof BedBlock) {
            var d=s.getValue(BedBlock.FACING);
            return p.relative(s.getValue(BedBlock.PART)==BedPart.FOOT?d:d.getOpposite());
        }
        if (s.getBlock() instanceof ChestBlock && s.getValue(ChestBlock.TYPE)!=ChestType.SINGLE)
            return p.relative(ChestBlock.getConnectedDirection(s));
        return null;
    }
    static List<CompoundTag> available(ServerLevel sl,RealityLogEntry e,boolean undo) {
        if (e.meta().getBoolean("settling")) {
            PENDING.remove(e);
            finish(sl,e);
        }
        var list=cells(e);
        var rows=new ArrayList<CompoundTag>();
        for (int i=0;i<list.size();i++) {
            var row=list.getCompound(i);
            if (row.getBoolean("touched") || row.contains("applied")!=undo) continue;
            if (undo && row.getInt("run")!=e.meta().getInt("lastRun")) continue;
            var p=pos(row);
            if (!SceneWriting.editable(sl,p)) continue;
            var now=sl.getBlockState(p);
            if (undo && sl.getBlockEntity(p)!=null) continue;
            if (!undo && !gap(now)) continue;
            String expected=undo?"applied":"after";
            if (row.contains(expected) && !now.equals(state(sl,row,expected))) continue;
            if (!undo && state(sl,row,"state").isAir()) continue;
            rows.add(row);
        }
        rows.sort(Comparator.comparingDouble(row->e.originPos().distSqr(pos(row))));
        return rows;
    }

    /** Simulate and commit use this same selection. Never split the two halves of a structure. */
    static Map<BlockPos,CompoundTag> selected(ServerLevel sl,RealityLogEntry e,int keep,boolean undo) {
        return selected(sl,e,keep,undo,null);
    }
    private static Map<BlockPos,CompoundTag> selected(ServerLevel sl,RealityLogEntry e,int keep,boolean undo,Set<BlockPos> allowed) {
        var rows=available(sl,e,undo);
        if (allowed!=null) rows.removeIf(row->!allowed.contains(pos(row)));
        Map<BlockPos,CompoundTag> selected=new LinkedHashMap<>();
        if (keep>=rows.size() || keep<0) return selected;
        rows.subList(keep,rows.size()).sort(Comparator.comparingInt(b->pos(b).getY()));
        for (var row:rows.subList(keep,rows.size())) selected.put(pos(row),row);
        for (var p:new ArrayList<>(selected.keySet())) {
            var row=selected.get(p);
            var s=state(sl,row,undo?"applied":"state");
            var other=partner(s,p);
            if (other==null) continue;
            var mate=selected.get(other);
            if (mate==null || !state(sl,mate,undo?"applied":"state").is(s.getBlock())) selected.remove(p);
        }
        return selected;
    }
    // This is the explicitly selected street sentence. Never reach outside the circle,
    // including the far half of a double chest. Ordinary repairs stay on their own page.
    static int street(ServerLevel sl,BlockPos bell,int radius,boolean apply,List<BlockPos> points) {
        int count=0;
        for (var e:InkArchive.atScene(sl,bell,radius,RealityLogEntry.Category.EXPLOSION)) {
            if (e.category()!=RealityLogEntry.Category.EXPLOSION || e.locked()
                    || e.meta().getBoolean("settling") || remaining(e)==0) continue;
            var allowed=new HashSet<BlockPos>();
            var list=cells(e);
            for (int i=0;i<list.size();i++) {
                var p=pos(list.getCompound(i));
                if (p.distSqr(bell)<=radius*radius) allowed.add(p);
            }
            var chosen=selected(sl,e,0,false,allowed);
            if (apply) {
                int changed=apply(sl,null,e,null,false,chosen,null);
                if (changed>0 && remaining(e)==0) e.meta().putBoolean("mended",true);
                count+=changed;
            } else {
                count+=chosen.size();
                for (var p:chosen.keySet()) {
                    if (points.size()>=48) break;
                    points.add(p);
                }
            }
        }
        return count;
    }
    static int repair(ServerLevel sl,ServerPlayer writer,RealityLogEntry e,int keep,BlockState material) {
        return change(sl,writer,e,keep,material,false);
    }
    static int undo(ServerLevel sl,ServerPlayer writer,RealityLogEntry e) {
        if (!own(writer,e)) return 0;
        return change(sl,writer,e,0,null,true);
    }
    static boolean own(ServerPlayer writer,RealityLogEntry e) {
        return writer!=null && e.meta().hasUUID("brickAuthor") && writer.getUUID().equals(e.meta().getUUID("brickAuthor"));
    }
    private static int change(ServerLevel sl,ServerPlayer writer,RealityLogEntry e,int keep,BlockState material,boolean undo) {
        return apply(sl,writer,e,material,undo,selected(sl,e,keep,undo),null);
    }
    static int repairOnly(ServerLevel sl,ServerPlayer writer,RealityLogEntry e,Set<BlockPos> allowed,List<BlockPos> inkSites) {
        return apply(sl,writer,e,null,false,selected(sl,e,0,false,allowed),inkSites);
    }
    private static int apply(ServerLevel sl,ServerPlayer writer,RealityLogEntry e,BlockState material,boolean undo,
                             Map<BlockPos,CompoundTag> selected,List<BlockPos> inkSites) {
        if (selected.isEmpty()) return 0;
        var applied=new LinkedHashMap<BlockPos,BlockState>();
        int run=e.meta().getInt("lastRun")+1;
        for (var cell:selected.entrySet()) {
            var p=cell.getKey();
            var row=cell.getValue();
            var target=undo?(row.contains("after")?state(sl,row,"after"):Blocks.AIR.defaultBlockState())
                    :material!=null?material:state(sl,row,"state");
            if (row.getBoolean("touched")) continue;
            if (!undo && !gap(sl.getBlockState(p))) continue;
            if (target.equals(sl.getBlockState(p))) continue;
            writing=row;
            try {
                if (!sl.setBlock(p,target,2) || !sl.getBlockState(p).equals(target)) continue;
                applied.put(p,target);
                if (!undo && material==null) BlastDrops.reclaim(sl,row,target);
                if (inkSites!=null && inkSites.size()<AuthorInk.MAX_SITES) inkSites.add(p);
                if (undo) { row.remove("applied"); row.remove("run"); }
                else { row.put("applied",NbtUtils.writeBlockState(target)); row.putInt("run",run); }
            } finally { writing=null; }
        }
        if (applied.isEmpty()) return 0;
        if (undo || writer==null) e.meta().remove("brickAuthor");
        else e.meta().putUUID("brickAuthor",writer.getUUID());
        e.meta().putInt("lastRun",run);
        e.meta().putInt("blockCount",remaining(e));
        e.meta().putInt("lastCount",applied.size());
        applied.forEach((p,s)->sl.updateNeighborsAt(p,s.getBlock()));
        AuthorInk.show(sl,writer,AuthorInk.Path.WALL,applied.keySet().stream().limit(AuthorInk.MAX_SITES).toList());
        InkArchive.changed(e);
        return applied.size();
    }
}
