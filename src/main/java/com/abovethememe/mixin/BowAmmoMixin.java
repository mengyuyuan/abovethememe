package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BowCallbacks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
public abstract class BowAmmoMixin {
    @ModifyReturnValue(method="getProjectile",at=@At("RETURN"))
    private ItemStack above$activeDraw(ItemStack result,ItemStack bow) {
        return BowCallbacks.ammo((Player)(Object)this,bow,result);
    }
}
