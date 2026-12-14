package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ArrowRules;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Let NeoForge handle free shots as it handles extra, non-pickable projectiles. */
@Mixin(ProjectileWeaponItem.class)
public abstract class ArrowCostMixin {
    @ModifyVariable(method="useAmmo",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private static boolean above$cost(boolean intangible,@Local(argsOnly=true,ordinal=0) ItemStack bow) {
        return intangible || ArrowRules.free(bow);
    }

    @ModifyReturnValue(method="useAmmo",at=@At("RETURN"))
    private static ItemStack above$create(ItemStack result,@Local(argsOnly=true,ordinal=0) ItemStack bow) {
        if (result.isEmpty() || !ArrowRules.generateOnly(bow)) return result;
        var generated=new ItemStack(Items.ARROW);
        if (result.has(DataComponents.INTANGIBLE_PROJECTILE)) generated.set(DataComponents.INTANGIBLE_PROJECTILE,Unit.INSTANCE);
        return generated;
    }
}
