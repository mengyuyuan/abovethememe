package com.abovethememe.client.slice;

import com.abovethememe.core.conceptknife.FluidBody;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;

import javax.annotation.Nullable;
import java.util.function.Function;
import java.util.function.Supplier;

/** One render pass only. Retaining atlas sprites across a resource reload invalidates their UVs. */
record FluidAppearance(TextureAtlasSprite still, TextureAtlasSprite flow, int argb, int emission, float mobility) {
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("forge", "white");

    @Nullable
    static FluidAppearance resolve(@Nullable LivingEntity entity, int form) {
        if (form != LivingLiquefactionHandler.LIQUID_MODDED) {
            return null;
        }
        Function<ResourceLocation, TextureAtlasSprite> atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        Fluid fluid = entity == null ? null : FluidBody.fluid(entity);
        FluidType type = fluid == null ? null : read(fluid::getFluidType, null);
        if (type == null) {
            TextureAtlasSprite blank = atlas.apply(WHITE);
            return new FluidAppearance(blank, blank, 0xFFCCCCCC, 0, 1.0f);
        }

        FluidState state = fluid.defaultFluidState();
        Level level = entity.level();
        BlockPos pos = entity.blockPosition();
        IClientFluidTypeExtensions ext = read(() -> IClientFluidTypeExtensions.of(type), IClientFluidTypeExtensions.DEFAULT);
        TextureAtlasSprite still = sprite(atlas, read(() -> ext.getStillTexture(state, level, pos), null));
        TextureAtlasSprite flow = sprite(atlas, read(() -> ext.getFlowingTexture(state, level, pos), null));
        int tint = read(() -> ext.getTintColor(state, level, pos), -1);

        // Some mods only implement stack overloads. A single valid sprite
        // can animate both passes. If neither exists keep the fluid's own pigment on a blank atlas texel.
        if (still == null && flow == null) {
            FluidStack stack = new FluidStack(fluid, FluidType.BUCKET_VOLUME);
            still = sprite(atlas, read(() -> ext.getStillTexture(stack), null));
            flow = sprite(atlas, read(() -> ext.getFlowingTexture(stack), null));
            if (tint == -1) {
                tint = read(() -> ext.getTintColor(stack), -1);
            }
        }
        if (still == null) {
            still = flow != null ? flow : atlas.apply(WHITE);
        }
        int light = read(() -> type.getLightLevel(state, level, pos), 0);
        int viscosity = read(() -> type.getViscosity(state, level, pos), 1000);
        float mobility = Mth.clamp(Mth.sqrt(1000.0f / Math.max(1, viscosity)), 0.24f, 1.36f);
        return new FluidAppearance(still, flow != null ? flow : still, tint, Mth.clamp(light, 0, 15), mobility);
    }

    @Nullable
    private static TextureAtlasSprite sprite(Function<ResourceLocation, TextureAtlasSprite> atlas, @Nullable ResourceLocation id) {
        TextureAtlasSprite result = id == null ? null : atlas.apply(id);
        return result == null || MissingTextureAtlasSprite.getLocation().equals(result.contents().name()) ? null : result;
    }

    private static <T> T read(Supplier<T> hook, T fallback) {
        try {
            return hook.get();
        } catch (RuntimeException | LinkageError ignored) {
            // A positional hook may expect a fluid block at pos. The liquid here is an entity.
            return fallback;
        }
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
