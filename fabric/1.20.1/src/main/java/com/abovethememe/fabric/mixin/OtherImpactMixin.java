package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.abovethememe.fabric.Impacts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.phys.*;

@Mixin({ThrowableProjectile.class,AbstractHurtingProjectile.class,ShulkerBullet.class,
        LlamaSpit.class,FireworkRocketEntity.class})
abstract class OtherImpactMixin {
    @ModifyExpressionValue(method="tick",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/projectile/ProjectileUtil;getHitResultOnMoveVector(Lnet/minecraft/world/entity/Entity;Ljava/util/function/Predicate;)Lnet/minecraft/world/phys/HitResult;"))
    private HitResult oob$impact(HitResult hit) {
        if(!Impacts.skip((Projectile)(Object)this,hit)) return hit;
        return BlockHitResult.miss(hit.getLocation(),Direction.UP,BlockPos.containing(hit.getLocation()));
    }
}
