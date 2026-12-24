package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.FlightImpact;
import com.abovethememe.core.dayun.PlaneBody;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/** Plain entities have no ProjectileImpactEvent. Select a recipient only;
 * an actual effect still has to run in that same entity tick. */
@Mixin(ProjectileUtil.class)
public abstract class PlainShotMixin {
    // Named overloads map to different methods on Forge. Both candidate loops must be patched.
    private static final String ABOVE_PICK="getEntityHitResult(Lnet/minecraft/world/entity/Entity;"
            + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;"
            + "Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;";
    private static final String ABOVE_SHOT="getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;"
            + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;"
            + "Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;";
    // The loop contains a source, a previous closest hit and a candidate. Bind the actual
    // box owner so an earlier miss never masks the next hit, even if locals are reordered.
    @WrapOperation(method={ABOVE_PICK,ABOVE_SHOT}, require=2, at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private static AABB above$selectPlane(Entity candidate,Operation<AABB> vanilla,
            @Share("surface") LocalRef<PlaneBody.Body> surface) {
        surface.set(PlaneBody.of(candidate));
        return vanilla.call(candidate);
    }

    @WrapOperation(method={ABOVE_PICK,ABOVE_SHOT}, require=2, at=@At(value="INVOKE",
            target="Lnet/minecraft/world/phys/AABB;clip(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Ljava/util/Optional;"))
    private static Optional<Vec3> above$hitPlane(AABB bounds, Vec3 start, Vec3 end,
            Operation<Optional<Vec3>> vanilla, @Share("surface") LocalRef<PlaneBody.Body> surface) {
        var plane=surface.get();
        return plane==null ? vanilla.call(bounds,start,end) : plane.clip(start,end);
    }

    @WrapOperation(method=ABOVE_PICK, at=@At(value="INVOKE",
            target="Lnet/minecraft/world/phys/AABB;contains(Lnet/minecraft/world/phys/Vec3;)Z"))
    private static boolean above$inPlane(AABB bounds, Vec3 start, Operation<Boolean> vanilla,
                                         @Share("surface") LocalRef<PlaneBody.Body> surface) {
        var plane=surface.get();
        return plane==null ? vanilla.call(bounds,start) : plane.clip(start,start).isPresent();
    }

    @Inject(method="getHitResultOnMoveVector(Lnet/minecraft/world/entity/Entity;Ljava/util/function/Predicate;)Lnet/minecraft/world/phys/HitResult;",
            at=@At("RETURN"))
    private static void above$tracePlain(Entity emitter, Predicate<Entity> filter, CallbackInfoReturnable<HitResult> result) {
        if (!(emitter instanceof Projectile) && result.getReturnValue() instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity victim) FlightImpact.hit(emitter,victim);
    }
}
