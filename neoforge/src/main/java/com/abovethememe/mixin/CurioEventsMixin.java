package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.CurioQueries;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.neoforged.neoforge.event.entity.living.EnderManAngerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** These handlers iterate physical stacks directly, without using findCurios. */
@Pseudo
@Mixin(targets = "top.theillusivec4.curios.common.event.CuriosEventHandler", remap = false)
public abstract class CurioEventsMixin {
    @Inject(method = "enderManAnger", at = @At("RETURN"), require = 0)
    private void abovethememe$mask(EnderManAngerEvent event, CallbackInfo ci) {
        if (!event.isCanceled() && CurioQueries.enderMask(event.getPlayer(), event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @ModifyExpressionValue(method = "onBreakBlock", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/atomic/AtomicInteger;get()I", ordinal = 1), require = 0)
    private int abovethememe$fortuneXp(int actual, BlockDropsEvent event) {
        // The first read is Curios’ eligibility check. Only adjust the final XP value.
        return event.getBreaker() instanceof net.minecraft.world.entity.LivingEntity owner
                ? actual + CurioQueries.fortune(owner, null) : actual;
    }
}
