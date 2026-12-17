package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The halo is re-read from the accessory grid on every tick, even on the death screen. */
@Pseudo
@Mixin(targets = "com.luoee.arcanevortex.Mixin.Protection.ProtectionSource", remap = false)
public abstract class ArcaneExecutionMixin {
    @Inject(method = "levelOf(Lnet/minecraft/world/entity/player/Player;)F", at = @At("HEAD"),
            cancellable = true, require = 0, remap = false)
    private static void abovethememe$skipDeadBody(Player player, CallbackInfoReturnable<Float> cir) {
        if (player != null && player.getPersistentData().getBoolean(ModMechanicSeverHandler.EXECUTED)) {
            cir.setReturnValue(0.0f);
        }
    }
}
