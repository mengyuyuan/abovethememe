package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

/** A timer keeps its own optical axis even after its owner turns around or runs into shot. */
record PhotoLens(Vec3 eye,float yaw,float pitch,double tangent,double aspect) {
    static PhotoLens of(ServerPlayer p) {
        return new PhotoLens(p.getEyePosition(),p.getYRot(),p.getXRot(),.7,16.0/9);
    }
    PhotoLens optics(CompoundTag input) {
        double fov=input.getDouble("Fov"),ratio=input.getDouble("Aspect");
        if (!(fov>=20 && fov<=145 && ratio>=.3 && ratio<=5)) return this;
        return new PhotoLens(eye,yaw,pitch,Math.tan(Math.toRadians(fov*.5)),ratio);
    }
    static PhotoLens from(Photo f) {
        var d=f.data;
        return new PhotoLens(new Vec3(d.getDouble("EyeX")+f.dx,d.getDouble("EyeY"),d.getDouble("EyeZ")+f.dz),
                d.getFloat("Yaw"),d.getFloat("Pitch"),d.contains("Tangent")?d.getDouble("Tangent"):.7,
                d.contains("Aspect")?d.getDouble("Aspect"):16.0/9);
    }
    void save(CompoundTag tag) {
        tag.putDouble("EyeX",eye.x); tag.putDouble("EyeY",eye.y); tag.putDouble("EyeZ",eye.z);
        tag.putFloat("Yaw",yaw); tag.putFloat("Pitch",pitch);
        tag.putDouble("Tangent",tangent); tag.putDouble("Aspect",aspect);
    }
    Vec3 forward() { return Vec3.directionFromRotation(pitch,yaw); }

    private boolean inView(Vec3 point) {
        Vec3 delta=point.subtract(eye),ahead=forward(),right=Vec3.directionFromRotation(0,yaw+90);
        double depth=delta.dot(ahead);
        return depth>.05 && depth<=96 && Math.abs(delta.dot(right))<=depth*tangent*aspect &&
                Math.abs(delta.dot(right.cross(ahead)))<=depth*tangent;
    }
    boolean sees(ServerLevel sl,LivingEntity target) {
        if (target.getBoundingBox().contains(eye)) return false;
        var right=Vec3.directionFromRotation(0,yaw+90).scale(.42*target.getBbWidth());
        for (double h:new double[]{target.getEyeHeight(),target.getBbHeight()*.5,.08})
            for (int side:new int[]{0,-1,1}) {
                Vec3 point=target.position().add(0,h,0).add(right.scale(side));
                if (inView(point) && sl.clip(new ClipContext(eye,point,ClipContext.Block.VISUAL,
                        ClipContext.Fluid.NONE,target)).getType()==HitResult.Type.MISS) return true;
            }
        return false;
    }

    List<LivingEntity> subjects(ServerPlayer p,boolean timer) {
        var sl=p.serverLevel();
        var result=new ArrayList<>(sl.getEntitiesOfClass(LivingEntity.class,new AABB(eye,eye).inflate(96),
                e -> (timer || e!=p) && e.isAlive() && !e.isSpectator() && !e.isInvisibleTo(p) && sees(sl,e)));
        result.sort(Comparator.comparingDouble(e -> e.distanceToSqr(eye)));
        return result;
    }
    BlockPos scenery(ServerPlayer p) {
        var hit=p.level().clip(new ClipContext(eye,eye.add(forward().scale(96)),ClipContext.Block.OUTLINE,
                ClipContext.Fluid.ANY,p));
        return hit.getType()==HitResult.Type.MISS?BlockPos.containing(eye):hit.getBlockPos().above();
    }
    static ItemEntity setDown(ServerLevel level,Vec3 at,ItemStack item,int delay) {
        var entity=new ItemEntity(level,at.x,at.y+.08,at.z,item);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setPickUpDelay(delay);
        entity.setUnlimitedLifetime();
        return level.addFreshEntity(entity)?entity:null;
    }
}
