package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.EnchantmentInheritance;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Capture at release. The arrow retains the weapon view for impact even if its owner moves away. */
@Mixin(ProjectileWeaponItem.class)
public abstract class ProjectileLoanMixin {
    @WrapOperation(method = "createProjectile", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ArrowItem;createArrow(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/projectile/AbstractArrow;"))
    private AbstractArrow above$release(ArrowItem item, Level level, ItemStack ammo, LivingEntity owner,
                                       ItemStack weapon, Operation<AbstractArrow> original) {
        return original.call(item, level, ammo, owner, EnchantmentInheritance.tool(owner, weapon, false));
    }
}
