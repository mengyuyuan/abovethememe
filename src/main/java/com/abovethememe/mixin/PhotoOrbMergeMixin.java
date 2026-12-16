package com.abovethememe.mixin;

import com.abovethememe.photo.PhotoCues;
import net.minecraft.world.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ExperienceOrb.class)
abstract class PhotoOrbMergeMixin {
    @Inject(method="merge",at=@At("RETURN"))
    private void above$joinOrbs(ExperienceOrb other,CallbackInfo ci) {
        PhotoCues.merge((ExperienceOrb)(Object)this,other);
    }
}
