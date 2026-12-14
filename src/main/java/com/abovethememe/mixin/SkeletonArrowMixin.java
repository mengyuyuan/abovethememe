package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ArrowRules;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSkeleton.class)
public abstract class SkeletonArrowMixin {
    @Inject(method="performRangedAttack",at=@At("HEAD"),cancellable=true)
    private void above$check(LivingEntity target,float distance,CallbackInfo ci) {
        if (!ArrowRules.skeletonReady((AbstractSkeleton)(Object)this)) ci.cancel();
    }

    @WrapOperation(method="performRangedAttack",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/monster/AbstractSkeleton;getProjectile(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack above$source(AbstractSkeleton self,ItemStack stack,Operation<ItemStack> original) {
        return ArrowRules.skeletonSource(self,original.call(self,stack));
    }

    @WrapOperation(method="performRangedAttack",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean above$pay(Level level,Entity entity,Operation<Boolean> original) {
        boolean spawned=original.call(level,entity);
        if (spawned && !level.isClientSide) ArrowRules.skeletonPaid((AbstractSkeleton)(Object)this);
        return spawned;
    }
}
