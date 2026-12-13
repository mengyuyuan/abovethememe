package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.WearableRules;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Preserve Forge's short circuit. A working mask prevents the anger event
 * from being posted. Other listeners still decide when no mask applies. */
@Mixin(value = CommonHooks.class, remap = false)
public abstract class RuleMaskMixin {
    @ModifyExpressionValue(method = "shouldSuppressEnderManAnger", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;isEnderMask(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/monster/EnderMan;)Z"))
    private static boolean abovethememe$maskRule(boolean actual, EnderMan enderman, Player player) {
        return actual || WearableRules.mask(player,enderman);
    }
}
