package com.abovethememe.client.slice;

import com.abovethememe.core.conceptknife.FluidBody;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

/** Query the actual Fabric fluid renderer at the host position, including biome tint. */
record FluidAppearance(TextureAtlasSprite still, TextureAtlasSprite flow, int argb, int emission, float mobility) {
    @Nullable static FluidAppearance resolve(@Nullable LivingEntity entity,int form) {
        if (form!=LivingLiquefactionHandler.LIQUID_MODDED || entity==null) return null;
        var fluid=FluidBody.fluid(entity);
        if (fluid==null) fluid=Fluids.WATER;
        var handler=FluidRenderHandlerRegistry.INSTANCE.get(fluid);
        if (handler==null) return null;
        var state=fluid.defaultFluidState();
        var level=entity.level();
        var pos=entity.blockPosition();
        try {
            var sprites=handler.getFluidSprites(level,pos,state);
            if (sprites==null || sprites.length==0 || sprites[0]==null) return null;
            int tint=handler.getFluidColor(level,pos,state);
            int light=state.createLegacyBlock().getLightEmission();
            float movement=Mth.clamp(Mth.sqrt(5.0F/Math.max(1,fluid.getTickDelay(level))),.24F,1.36F);
            return new FluidAppearance(sprites[0],sprites.length>1 && sprites[1]!=null?sprites[1]:sprites[0],
                tint,Mth.clamp(light,0,15),movement);
        } catch (RuntimeException | LinkageError incompatible) { return null; }
    }
    int red() { return (argb >>> 16) & 255; }
    int green() { return (argb >>> 8) & 255; }
    int blue() { return argb & 255; }
    int alpha() {
        int a = argb >>> 24;
        return a == 0 ? 255 : a; // Some extensions supply RGB without the alpha byte.
    }

    int light(int packed) {
        return LightTexture.pack(Math.max(emission, LightTexture.block(packed)), LightTexture.sky(packed));
    }
}
