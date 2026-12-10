package com.abovethememe.client.vfx;

import com.abovethememe.client.shader.ModShaders;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Custom RenderTypes bound to ModShaders.entityElementalDissolve for multi-layer GPU entity manipulation.
 */
public final class CalligraphyRenderTypes extends RenderType {

    private static final ShaderStateShard ELEMENTAL_DISSOLVE_SHADER = new ShaderStateShard(
            () -> ModShaders.entityElementalDissolve != null
                    ? ModShaders.entityElementalDissolve
                    : GameRenderer.getRendertypeEntityTranslucentShader()
    );

    private CalligraphyRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize,
                                   boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState) {
        super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
    }

    public static RenderType entityDissolveCutout(ResourceLocation texture) {
        CompositeState state = CompositeState.builder()
                .setShaderState(ELEMENTAL_DISSOLVE_SHADER)
                .setTextureState(new TextureStateShard(texture, false, false))
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setLightmapState(LIGHTMAP)
                .setOverlayState(NO_OVERLAY)
                .setWriteMaskState(COLOR_DEPTH_WRITE)
                .createCompositeState(true);
        return create("abovethememe_entity_dissolve_cutout",
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                256,
                true,
                false,
                state);
    }

    public static RenderType entityDissolveInner(ResourceLocation texture) {
        CompositeState state = CompositeState.builder()
                .setShaderState(ELEMENTAL_DISSOLVE_SHADER)
                .setTextureState(new TextureStateShard(texture, false, false))
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setLightmapState(LIGHTMAP)
                .setOverlayState(NO_OVERLAY)
                .setWriteMaskState(COLOR_WRITE)
                .createCompositeState(true);
        return create("abovethememe_entity_dissolve_inner",
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                256,
                true,
                true,
                state);
    }
}
