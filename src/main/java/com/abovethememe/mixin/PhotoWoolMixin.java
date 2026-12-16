package com.abovethememe.mixin;

import com.abovethememe.photo.PhotoCues;
import com.abovethememe.photo.PhotoFold;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.DyeColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Sheep.class)
abstract class PhotoWoolMixin {
    @Inject(method="setSheared",at=@At("HEAD"))
    private void above$photoSheared(boolean value,CallbackInfo ci) {
        var sheep=(Sheep)(Object)this;
        if (sheep.isSheared()!=value && PhotoCues.watching(sheep)) {
            PhotoFold.changed(sheep);
            PhotoCues.action(sheep,value?"Shear":"Fleece");
        }
    }

    @Inject(method="setColor",at=@At("HEAD"))
    private void above$photoDye(DyeColor color,CallbackInfo ci) {
        var sheep=(Sheep)(Object)this;
        if (sheep.getColor()!=color && PhotoCues.watching(sheep)) {
            PhotoFold.changed(sheep);
            PhotoCues.action(sheep,"Dye");
        }
    }
}
