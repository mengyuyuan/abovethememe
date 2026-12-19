package com.abovethememe.fabric.mixin.client;

import com.abovethememe.photo.FilmOffset;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(net.minecraft.client.renderer.rendertype.RenderTypes.class)
abstract class PhotoScrollMixin {
    @Inject(method={"energySwirl","breezeWind"},at=@At("RETURN"))
    private static void above$translation(Identifier texture,float u,float v,CallbackInfoReturnable<RenderType> result) {
        ((FilmOffset)(Object)result.getReturnValue()).above$photoOffset((FilmOffset.unit(u)<<16)|(FilmOffset.unit(v)&65535));
    }
}
