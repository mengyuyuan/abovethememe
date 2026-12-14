package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ArrowRules;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Reuse Forge's own no-cost path, including creative-only pickup. */
@Mixin(BowItem.class)
public abstract class ArrowCostMixin {
    @WrapOperation(method="releaseUsing",at=@At(value="INVOKE",remap=false,
            target="Lnet/minecraft/world/item/ArrowItem;isInfinite(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Z"))
    private boolean above$cost(ArrowItem type,ItemStack ammo,ItemStack bow,Player player,Operation<Boolean> original) {
        return ArrowRules.free(bow) || original.call(type,ammo,bow,player);
    }

    @WrapOperation(method="releaseUsing",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ArrowItem;createArrow(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/entity/projectile/AbstractArrow;"))
    private AbstractArrow above$create(ArrowItem type,Level level,ItemStack ammo,LivingEntity shooter,
                                      Operation<AbstractArrow> original,@Local(argsOnly=true) ItemStack bow) {
        if (ArrowRules.generateOnly(bow)) return original.call((ArrowItem)Items.ARROW,level,new ItemStack(Items.ARROW),shooter);
        return original.call(type,level,ammo,shooter);
    }
}
