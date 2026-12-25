package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.BlockMechanicManager.BlockSeverSavedData;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** All queued edges carry the exact installation. Replacing a block or
 * changing its settings never makes a new host replay an old event. */
public final class ActionSites {
    private static final int OPEN=4;
    private static final class Site {
        final UUID id;
        final Direction face;
        boolean powered;
        Site(UUID id,Direction face,boolean powered) {
            this.id=id;
            this.face=face;
            this.powered=powered;
        }
    }
    private record Edge(BlockPos pos,Site site) {}
    private final Map<Long,Site> sites=new HashMap<>();
    final List<WetPath> waves=new ArrayList<>();
    private final List<Edge> pending=new ArrayList<>();
    private final Map<UUID,BlockPos> standing=new HashMap<>();
    final GroundAction.FollowUps followUps=new GroundAction.FollowUps();

    final PulseRuns pulses=new PulseRuns();
    final FollowMotion following=new FollowMotion();
    final BlockSurfaces surfaces=new BlockSurfaces();
    final MiningGrants ratings=new MiningGrants();
    final ImpactTracks.Sites cues=new ImpactTracks.Sites();
    final MagneticBlocks magnets=new MagneticBlocks();
    static ActionSites get(ServerLevel level) { return BlockSeverSavedData.get(level).pistons.sites; }
    boolean empty() { return sites.isEmpty() && magnets.empty() && cues.empty() && ratings.empty() && pulses.empty(); }
    boolean bound(BlockPos pos) { return magnets.bound(pos) || sites.containsKey(pos.asLong()) || cues.at(pos).mask()!=0 || ratings.bound(pos); }

    void shift(ServerLevel level,BlockPos from,BlockPos to) {
        ratings.shift(from,to);
        magnets.shift(from,to);
        cues.shift(from,to);
        PulseRuns.shift(level,from,to);
        var site=PistonTransit.shift(sites,from,to);
        if (site==null) return;
        pending.replaceAll(e->e.site==site ? new Edge(to,site) : e);
        var book=ActionRoutes.book(level);
        var action=book.get(site.id,ActionBook.BLOCK);
        if (action==null) return;
        var end=action.group.sites.remove(SharedActions.address(level,from));
        if (end!=null) {
            action.group.sites.put(SharedActions.address(level,to),end);
            action.group.revision++;
            book.dirty();
        }
    }

    static BlockPos base(ServerLevel level,BlockPos pos) {
        var state=level.getBlockState(pos);
        return state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF)==DoubleBlockHalf.UPPER
                ? pos.below() : pos;
    }

    static UUID at(ServerLevel level,BlockPos pos) {
        var sites=get(level).sites;
        if (sites.isEmpty() || !level.isLoaded(pos)) return null;
        var at=base(level,pos);
        var site=sites.get(at.asLong());
        if (site==null) return null;
        var action=ActionRoutes.book(level).get(site.id,ActionBook.BLOCK);
        if (action!=null && action.group.end(site.id,SharedActions.address(level,at))!=null) return site.id;
        // Another dimension may have been unavailable when the entire action was removed.
        detach(level,pos);
        return null;
    }

    static void attach(Focus f,UUID id) {
        var pos=base(f.level(),f.pos());
        Direction face=f.face()==null ? f.actor().getDirection().getOpposite() : f.face();
        var book=ActionRoutes.book(f.level());
        WaveCues.rejoin(book.get(id,ActionBook.BLOCK),f.level(),pos);
        book.ends.add(id,book.get(id,ActionBook.BLOCK),SharedActions.address(f.level(),pos));
        book.dirty();
        get(f.level()).sites.put(pos.asLong(),new Site(id,face,f.level().hasNeighborSignal(pos)));
        BlockSeverSavedData.get(f.level()).setDirty();
    }

    static void detach(ServerLevel level,BlockPos pos) {
        get(level).sites.remove(base(level,pos).asLong());
        BlockSeverSavedData.get(level).setDirty();
    }

    static void reconfigured(ServerLevel level,BlockPos pos) {
        var at=base(level,pos);
        get(level).sites.computeIfPresent(at.asLong(),(key,old)->new Site(old.id,old.face,level.hasNeighborSignal(at)));
        BlockSeverSavedData.get(level).setDirty();
    }

    static void refresh(Focus f,UUID id,ActionBook.Action a,boolean remove) {
        refresh(f.level(),base(f.level(),f.pos()),id,a,remove);
    }

    private static void refresh(ServerLevel here,BlockPos pos,UUID id,ActionBook.Action a,boolean remove) {
        var sites=a.group.sites;
        var places=sites.isEmpty() ? java.util.Set.of(SharedActions.address(here,pos)) : sites.keySet();
        for (var address:places) {
            var level=here.getServer().getLevel(address.dimension());
            if (level==null) continue;
            var at=address.pos();
            var map=get(level).sites;
            var current=map.get(at.asLong());
            if (current==null || !id.equals(current.id)) continue;
            // Work from saved addresses. Never load a distant chunk to remove a connection.
            if (remove) map.remove(at.asLong());
            else map.put(at.asLong(),new Site(id,current.face,level.isLoaded(at) ? level.hasNeighborSignal(at) : current.powered));
            BlockSeverSavedData.get(level).setDirty();
        }
    }

    private static int trigger(BlockState state,ActionBook.Action a) {
        if (a.settings.wall()!=ActionSettings.AUTO) return a.settings.wall();
        if (state.hasProperty(BlockStateProperties.OPEN) || state.getBlock() instanceof ChestBlock) return OPEN;
        return a.piston() && a.key().equals("piston:pull") ? ActionSettings.FALL : ActionSettings.RISE;
    }

    static String eventName(Focus f,ActionBook.Action a) {
        int when=trigger(f.level().getBlockState(f.pos()),a);
        return when==OPEN ? "打开" : ActionSettings.WALLS[when];
    }

    static String explain(Focus f,ActionBook.Action a) {
        if (ActionRoutes.book(f.level()).ends.link(SharedActions.end(f))!=null) return "本端触发已断开 · 取走动作会解除连接";
        return eventName(f,a)+" · "+(a.piston() ? "贴纸所在面" : "贴纸面外一格触地");
    }

    private void request(ServerLevel level,BlockPos pos,Site site,int event) {
        var book=ActionRoutes.book(level);
        var a=book.get(site.id,ActionBook.BLOCK);
        if (a==null || a.busy) return;
        var end=a.group.end(site.id,SharedActions.address(level,pos));
        if (end!=null && book.ends.link(end)==null && trigger(level.getBlockState(pos),a)==event)
            pending.add(new Edge(pos.immutable(),site));
    }

    static void power(ServerLevel level,BlockPos pos) {
        var data=get(level);
        UseGrants.power(level,pos,data.ratings.at(pos));
        var site=data.sites.get(pos.asLong());
        if (site==null) return;
        if (level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.ButtonBlock
                && PaperAssembly.assembled(ActionRoutes.book(level).get(site.id,ActionBook.BLOCK))) return;
        boolean high=level.hasNeighborSignal(pos);
        if (high==site.powered) return;
        site.powered=high;
        BlockSeverSavedData.get(level).setDirty();
        data.request(level,pos,site,high ? ActionSettings.RISE : ActionSettings.FALL);
    }

    public static void opened(ServerLevel level,BlockPos pos) {
        var data=get(level);
        var site=data.sites.get(pos.asLong());
        UseGrants.opened(level,pos,data.ratings.at(pos));
        WaveCues.emit(level,pos,data.cues.at(pos));
        CircuitParts.book(level).opened(level,pos);
        if (site!=null) data.request(level,pos,site,OPEN);
    }

    public static void stepped(Level world,BlockPos pos,Entity entity) {
        if (!(world instanceof ServerLevel level) || entity.isSpectator()) return;
        var data=get(level);
        var site=data.sites.get(pos.asLong());
        var grants=data.ratings.at(pos);
        boolean contact=entity instanceof LivingEntity && UseGrants.contact(grants);
        if (site==null && !contact || pos.equals(data.standing.put(entity.getUUID(),pos.immutable()))) return;
        if (site!=null) data.request(level,pos,site,ActionSettings.STEP);
        if (contact) {
            int count=grants.size();
            UseGrants.step((LivingEntity)entity,pos,grants);
            if (count!=grants.size()) {
                MiningGrants.clearSpent(level,pos,grants);
                BlockSeverSavedData.get(level).setDirty();
            }
        }
    }

    public static void transition(ServerLevel level,BlockPos pos,BlockState old,BlockState next) {
        if (!level.getServer().isSameThread()) return;
        if (old.getBlock()==next.getBlock()) {
            if (old.getBlock() instanceof net.minecraft.world.level.block.ButtonBlock
                    && old.hasProperty(BlockStateProperties.POWERED)
                    && old.getValue(BlockStateProperties.POWERED)!=next.getValue(BlockStateProperties.POWERED)) {
                var data=get(level);
                var site=data.sites.get(pos.asLong());
                if (site!=null && PaperAssembly.assembled(ActionRoutes.book(level).get(site.id,ActionBook.BLOCK)))
                    data.request(level,pos,site,next.getValue(BlockStateProperties.POWERED) ? ActionSettings.RISE : ActionSettings.FALL);
            }
            if (old.hasProperty(BlockStateProperties.OPEN) && !old.getValue(BlockStateProperties.OPEN)
                    && next.getValue(BlockStateProperties.OPEN)) opened(level,pos);
            return;
        }
        if (old.hasBlockEntity()) ActionRoutes.book(level).removed(net.minecraft.core.GlobalPos.of(level.dimension(),pos));
        var data=get(level);
        data.cues.removed(level,pos);
        // Adding a candle or eating the first slice changes the registry ID, not the host.
        if (data.ratings.bound(pos) && !FoodBlockEffects.sameCake(
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(old.getBlock()).toString(),next))
            data.ratings.removed(level,pos);
        PulseRuns.removed(level,pos);
        data.magnets.removed(level,pos);
        var site=data.sites.remove(pos.asLong());
        if (site==null) return;
        BlockSeverSavedData.get(level).setDirty();
        var book=ActionRoutes.book(level);
        var action=book.get(site.id,ActionBook.BLOCK);
        var where=SharedActions.address(level,pos);
        if (action==null || action.group.end(site.id,where)==null) return;
        if (action.group.size()>1) {
            book.ends.remove(action,where);
            book.dirty();
            return;
        }
        var nextId=book.transfer(site.id,ActionBook.BLOCK,ActionBook.PAPER);
        if (nextId!=null) BlockHarvest.drop(level,pos,ActionRoutes.sheet(book,nextId),site.face);
    }

    static void flush(ServerLevel level) {
        var data=get(level);
        data.pulses.tick(level,level.getServer().getTickCount());
        data.magnets.tick(level);
        data.surfaces.sensors.tick(level);
        WetPath.tick(level,data.waves);
        data.standing.entrySet().removeIf(entry->{
            var entity=level.getEntity(entry.getKey());
            return entity==null || !entity.onGround() || !entity.getOnPos().equals(entry.getValue());
        });
        if (data.pending.isEmpty()) return;
        var work=List.copyOf(data.pending);
        data.pending.clear();
        for (var edge:work) {
            var pos=edge.pos;
            var site=edge.site;
            if (!level.isLoaded(pos) || data.sites.get(pos.asLong())!=site) continue;
            if (PistonTransit.moving(level,pos)) data.pending.add(edge);
            else fire(level,pos,site.id,null);
        }
    }

    // A block can be replaced with the very same block type between a cut and the next event.
    // Require the actual installation, and do not load an absent endpoint to deliver an event.
    static void fire(ServerLevel level,BlockPos pos,UUID id,LivingEntity trigger) {
        if (!level.isLoaded(pos)) return;
        var site=get(level).sites.get(pos.asLong());
        if (site==null) return;
        var book=ActionRoutes.book(level);
        var a=book.get(site.id,ActionBook.BLOCK);
        if (a==null || a.busy) return;
        var end=a.group.end(site.id,SharedActions.address(level,pos));
        if (end==null || !id.equals(trigger==null ? site.id : end)) return;
        var link=book.ends.link(end);
        if (trigger==null ? link!=null : link==null || !trigger.getUUID().equals(link.owner())) return;
        if (trigger!=null && link.feet()) {
            // The trigger selects the origin and facing. Its hands, inventory and cooldown are not the source.
            ActionRoutes.fire((ServerLevel)trigger.level(),a,null,trigger.blockPosition(),trigger.getDirection());
        } else ActionRoutes.fire(level,a,null,a.piston() ? pos : pos.relative(site.face),site.face);
        if (ItemPowerActivation.spent(a.source)) {
            book.consume(site.id);
            refresh(level,pos,site.id,a,true);
        } else if (get(level).sites.get(pos.asLong())!=site
                && a.group.end(site.id,SharedActions.address(level,pos))!=null) {
            // The native callback destroyed its last host while the action was busy.
            var next=book.transfer(site.id,ActionBook.BLOCK,ActionBook.PAPER);
            if (next!=null) Block.popResource(level,pos,ActionRoutes.sheet(book,next));
        }
    }

    void save(CompoundTag tag) {
        cues.save(tag);
        ratings.save(tag);
        surfaces.save(tag);
        pulses.save(tag);
        magnets.save(tag);
        var out=new ListTag();
        sites.forEach((pos,site)->{
            var row=new CompoundTag();
            row.putUUID("id",site.id);
            row.putLong("pos",pos);
            row.putString("face",site.face.getName());
            row.putBoolean("high",site.powered);
            out.add(row);
        });
        if (!out.isEmpty()) tag.put("actionSites",out);
    }

    void load(CompoundTag tag) {
        cues.load(tag);
        ratings.load(tag);
        surfaces.load(tag);
        pulses.load(tag);
        magnets.load(tag);
        var rows=tag.getList("actionSites",Tag.TAG_COMPOUND);
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            var dir=Direction.byName(row.getString("face"));
            if (dir!=null && row.hasUUID("id") && row.contains("pos",Tag.TAG_LONG))
                sites.put(row.getLong("pos"),new Site(row.getUUID("id"),dir,row.getBoolean("high")));
        }
    }
}
