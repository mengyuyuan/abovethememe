package com.abovethememe.yulong;

import com.abovethememe.registry.ModBlocks;
import com.abovethememe.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.yulong.ModuleType.*;

/** Individual return tickets. A membrane is never owned by, or keyed to, the first traveller. */
public final class Transit {
    public static final ResourceKey<Level> YULONG=ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("abovethememe","yulong"));
    private static final String TRANSFER="abovethememe:yulong_crossing";
    private static final String FROM="ReturnDimension", AT="ReturnCell";
    private static final BlockPos LOBBY=new BlockPos(0,65,16);
    private Transit() {}

    static void field(ServerPlayer player) {
        if (player.level().dimension()==YULONG) {
            depart(player);
            return;
        }
        var level=player.serverLevel();
        var direction=player.getDirection();
        // Prefer a reachable floor, including the step down into a service passage.
        // A flying player can also project over a gap. Never replace a floor or wall.
        BlockPos air=null, floor=null;
        outer: for (int distance : new int[]{2,3,1}) for (int dy : new int[]{0,-1,1}) {
            var pos=player.blockPosition().relative(direction,distance).above(dy);
            if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos) || level.isOutsideBuildHeight(pos.above())
                    || !level.getWorldBorder().isWithinBounds(pos) || !level.mayInteract(player,pos)
                    || !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())) continue;
            if (level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP)) {
                floor=pos;
                break outer;
            }
            if (air==null && dy==0) air=pos;
        }
        var pos=floor!=null?floor:air;
        var film=ModBlocks.station(FILM);
        if (pos!=null && level.setBlockAndUpdate(pos,film.defaultBlockState())) {
            level.scheduleTick(pos,film,1200);
            Xiaoshi.hint(player,"3614 号临时传送门已展开。踏入蓝色波纹即可抵达玉龙。");
            return;
        }
        Xiaoshi.hint(player,"面前没有能展开薄膜的空间。换个方向试试。");
    }

    static void cross(Entity entity,BlockPos pos,ModuleType kind) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        if (entity instanceof ItemEntity drop && (kind==HATCH || kind==FILM) && level.dimension()!=YULONG) {
            // Like the stone thrown through the novel's manhole. Hand over the stack
            // only once the destination has accepted its new entity.
            var target=level.getServer().getLevel(YULONG);
            if (target==null || drop.getItem().isEmpty() || drop.isRemoved()) return;
            target.getChunkAt(LOBBY);
            var copy=new ItemEntity(target,.5,65.3,15.5,drop.getItem().copy(),0,.03,0);
            copy.setDefaultPickUpDelay();
            if(target.addFreshEntity(copy)) drop.discard();
            return;
        }
        if (!(entity instanceof ServerPlayer p) || p.isSpectator() || !p.isAlive()) return;
        var n=p.getPersistentData();
        if(n.contains(TRANSFER)) return;
        // Leave the block collision loop before changing dimensions.
        n.putLong(TRANSFER,pos.asLong());
    }

    static void tick(ServerPlayer p) {
        if(p.level().dimension()==YULONG && p.tickCount%40==0) {
            var level=p.serverLevel();
            for(var at:YulongCity.STAFF)
                if(p.blockPosition().distSqr(at)<30*30 && level.hasChunkAt(at)) admit(level,at,false);
            if(level.hasChunkAt(YulongCity.BED))admit(level,YulongCity.BED,true);
        }
        var data=p.getPersistentData();
        if (!data.contains(TRANSFER)) return;
        var pos=BlockPos.of(data.getLong(TRANSFER));
        data.remove(TRANSFER);
        if (!p.isAlive() || p.isSpectator() || !p.level().hasChunkAt(pos) ||
                !p.position().closerThan(Vec3.atCenterOf(pos),9)) return;
        var s=p.level().getBlockState(pos);
        if (!(s.getBlock() instanceof StationBlock block)) return;
        var kind=block.type;
        if(kind==LIFT) { lift(p,pos); return; }
        if(kind==HATCH || kind==FILM) {
            if (p.level().dimension()==YULONG) {depart(p);return;}
            var target=p.serverLevel().getServer().getLevel(YULONG);
            if(target==null) {Xiaoshi.hint(p,"未收到玉龙基地的信号。");return;}
            var landing=landing(target,LOBBY);
            if(landing==null) {Xiaoshi.hint(p,"传送厅落点被遮挡。");return;}
            admit(target,YulongCity.BED,true);
            var j=Xiaoshi.connect(p);
            j.putString(FROM,p.level().dimension().location().toString());
            j.putLong(AT,pos.asLong());
            j.putFloat("Facing",p.getYRot());
            Xiaoshi.clear(j);
            go(p,target,landing,180,-9);
            Xiaoshi.hint(p,"玉龙基地  /  传送厅。中庭前方接入小时，身后通往城区。");
            return;
        }
        if (p.level().dimension()!=YULONG) return;
        switch(kind) {
            case RETURN_GATE -> depart(p);
            case HALL_GATE -> {
                if(pos.getZ()>40) go(p,p.serverLevel(),LOBBY,180,-8);
                else go(p,p.serverLevel(),new BlockPos(0,65,-21),180,0);
            }
            case CITY_GATE -> go(p,p.serverLevel(),new BlockPos(0,65,50),0,-12);
            case SUMMIT_GATE -> go(p,p.serverLevel(),new BlockPos(0,81,62),180,-5);
            default -> {}
        }
    }

    private static void admit(ServerLevel level, BlockPos at,boolean patient) {
        if(!level.getBlockState(at.below()).is(ModBlocks.station(WAYMARK))) return;
        var witness=(patient?ModEntities.STATION_WITNESS.get():ModEntities.STATION_STAFF.get()).create(level);
        if(witness==null)return;
        witness.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
        if(level.addFreshEntity(witness))
            level.setBlockAndUpdate(at.below(),ModBlocks.station(PEARL).defaultBlockState());
    }

    private static boolean safe(ServerLevel level,BlockPos at) {
        if (!level.getWorldBorder().isWithinBounds(at) || level.isOutsideBuildHeight(at.above())) return false;
        var foot=level.getBlockState(at.below());
        if (foot.getBlock() instanceof StationBlock b && (b.type==HATCH || b.type==FILM || b.type.portal())) return false;
        return foot.isFaceSturdy(level,at.below(),Direction.UP)
                && level.isEmptyBlock(at) && level.isEmptyBlock(at.above());
    }

    private static BlockPos landing(ServerLevel level,BlockPos center) {
        for(var pos:BlockPos.withinManhattan(center,3,2,3))
            if(safe(level,pos))return pos.immutable();
        return null;
    }

    private static void depart(ServerPlayer player) {
        var n=Xiaoshi.connect(player);
        var server=player.serverLevel().getServer();
        var id=ResourceLocation.tryParse(n.getString(FROM));
        var target=id!=null && n.contains(AT) ? server.getLevel(ResourceKey.create(Registries.DIMENSION,id)):null;
        BlockPos exit=null;
        if(target!=null && target.dimension()!=YULONG) {
            var original=BlockPos.of(n.getLong(AT));
            exit=landing(target,original);
            if(exit==null) {
                // Airborne entry is possible in creative mode. A closed hatch is a safe floor.
                var up=original.above();
                if(target.getBlockState(original).is(ModBlocks.station(HATCH)) && target.isEmptyBlock(up)
                        && target.isEmptyBlock(up.above())) {
                    target.setBlockAndUpdate(original,ModBlocks.station(HATCH).defaultBlockState());
                    exit=up;
                } else if(player.getAbilities().mayfly && target.isEmptyBlock(up) && target.isEmptyBlock(up.above())) exit=up;
            }
        }
        boolean fallback=exit==null;
        if(fallback) {
            target=server.overworld();
            var spawn=target.getSharedSpawnPos();
            exit=landing(target,spawn);
            if(exit==null)exit=target.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,spawn);
        }
        go(player,target,exit,n.getFloat("Facing"),0);
        n.remove(AT);n.remove(FROM);n.remove("Facing");
        Xiaoshi.hint(player,fallback?"原出口不可用，已返回主世界出生点。":"已返回接入点。");
    }

    private static void go(ServerPlayer p,ServerLevel level,BlockPos pos,float yaw,float pitch) {
        p.stopRiding();
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance=0;
        p.teleportTo(level,pos.getX()+.5,pos.getY()+.02,pos.getZ()+.5,yaw,pitch);
    }

    private static void lift(ServerPlayer p,BlockPos at) {
        var level=p.serverLevel();
        BlockPos bottom=null;
        for(int i=-64;i<=64;i++) {
            if(i==0)continue;
            var next=at.above(i);
            if(!level.getBlockState(next).is(ModBlocks.station(LIFT)) || !safe(level,next.above()))continue;
            if(i>0) {go(p,level,next.above(),p.getYRot(),0);return;}
            if(bottom==null)bottom=next;
        }
        if(bottom!=null)go(p,level,bottom.above(),p.getYRot(),0);
        else Xiaoshi.hint(p,"同列没有其他升降台。");
    }
}
