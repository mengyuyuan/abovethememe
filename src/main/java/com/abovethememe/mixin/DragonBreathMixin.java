package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ice and Fire 2.1.13 invokes this from AI, riders and sync packets, outside goal selectors.
 * 3..5 are charged shots with their own cut. Keep those and unrelated dragon AI independent. */
@Pseudo
@Mixin(targets = {"com.github.alexthe666.iceandfire.entity.EntityFireDragon",
        "com.github.alexthe666.iceandfire.entity.EntityIceDragon",
        "com.github.alexthe666.iceandfire.entity.EntityLightningDragon"}, remap = false)
public abstract class DragonBreathMixin {
    @Inject(method = "stimulateFire(DDDI)V", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void abovethememe$severBreath(double x, double y, double z, int mode, CallbackInfo callback) {
        if ((mode < 3 || mode > 5) && NativeMobMechanicEngine.hasSeveredActiveSkillPrefix(
                (LivingEntity)(Object)this, "dragon_breath|iceandfire:")) callback.cancel();
    }
}
