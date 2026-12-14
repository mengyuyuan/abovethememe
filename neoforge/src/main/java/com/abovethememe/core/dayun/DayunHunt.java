package com.abovethememe.core.dayun;

import com.abovethememe.port.*;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.world.DayunWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import javax.annotation.Nullable;

/** A wild paper truck may project again only when its rider and trackers are gone. */
public final class DayunHunt {
    private DayunHunt() {}

    public static boolean protectedFlat(DayunWorldData data, @Nullable DayunFlatEntity flat) {
        if (data.isFlatTamed() || data.getFlatTameProgress()>0) return true;
        if (flat==null) return false;
        if (flat.isVehicle() || flat.isTamed() || flat.getTameProgress()>0) return true;
        for (var p:((ServerLevel)flat.level()).players()) {
            if (!p.isSpectator() && p.distanceToSqr(flat)<48*48
                    && Flat2dCapabilityProvider.get(p).map(IFlat2dCapability::is2d).orElse(false)) return true;
        }
        return false;
    }

    public static boolean distracted(ServerPlayer p) {
        return p.containerMenu!=p.inventoryMenu || p.isUsingItem() || p.isShiftKeyDown() && p.getXRot()>53
                || p.swinging && p.getMainHandItem().isCorrectToolForDrops(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
    }

    public static boolean seenBy(LivingEntity viewer,Vec3 base) {
        if (!viewer.isAlive() || viewer.isSpectator()) return false;
        var eyes=viewer.getEyePosition();
        Vec3 point=base.add(0,1.45,0);
        Vec3 line=point.subtract(eyes);
        if (line.lengthSqr()>48*48 || line.dot(viewer.getLookAngle())<.48*line.length()) return false;
        return viewer.level().clip(new ClipContext(eyes,point,ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE,viewer)).getType()==HitResult.Type.MISS;
    }

    public static boolean watched(ServerLevel level,Vec3 base) {
        for (ServerPlayer viewer:level.players()) if (seenBy(viewer,base)) return true;
        return false;
    }

    // Check a truck-sized sweep, including support. Never load chunks to plan an encounter.
    public static boolean lane(ServerLevel level,Vec3 base,Vec3 target) {
        Vec3 delta=target.subtract(base);
        double len=delta.horizontalDistance();
        if (len<6 || len>23 || Math.abs(delta.y)>1.1) return false;
        int segments=(int)Math.ceil(len);
        for (int i=0;i<=segments;i++) {
            Vec3 at=base.lerp(target,i/(double)segments);
            BlockPos p=BlockPos.containing(at.add(0,.08,0));
            if (!level.hasChunksAt(p.offset(-2,-1,-2),p.offset(2,3,2)) || !level.getWorldBorder().isWithinBounds(p)
                    || !level.getBlockState(p.below()).isFaceSturdy(level,p.below(),Direction.UP)
                    || !level.getFluidState(p).isEmpty()) return false;
            AABB box=new AABB(at.x-1.32,p.getY()+.01,at.z-1.32,at.x+1.32,p.getY()+2.92,at.z+1.32);
            if (level.getBlockCollisions(null,box).iterator().hasNext()) return false;
        }
        return true;
    }

    @Nullable public static Vec3 choose(ServerLevel sl,LivingEntity target,boolean natural) {
        float turn=sl.random.nextBoolean()?1:-1;
        float start=target.getYRot()+180+(sl.random.nextFloat()-.5f)*12;
        for (float offset:new float[]{0,turn*19,-turn*19,turn*56,-turn*56}) {
            double angle=(start+offset)*Math.PI/180;
            for (int dist:natural ? new int[]{18,14,11,9} : new int[]{12,10,8,7}) {
                Vec3 pos=target.position().add(-Math.sin(angle)*dist,0,Math.cos(angle)*dist);
                pos=new Vec3(pos.x,Math.floor(pos.y+.05),pos.z);
                if (natural) pos=Vec3.atBottomCenterOf(BlockPos.containing(pos));
                if (!lane(sl,pos,target.position()) || natural && watched(sl,pos)) continue;
                if (!sl.getEntities(target,new AABB(pos.x-1.4,pos.y,pos.z-1.4,pos.x+1.4,pos.y+3,pos.z+1.4),
                        e->e instanceof LivingEntity && !e.isSpectator()).isEmpty()) continue;
                return pos;
            }
        }
        return null;
    }
}
