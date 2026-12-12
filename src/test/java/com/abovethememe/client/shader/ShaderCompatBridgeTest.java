package com.abovethememe.client.shader;

import com.abovethememe.client.vfx.CalligraphyVfxTextures;
import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShaderCompatBridgeTest {

    @Test
    void testNoShaderPackDetectedSafelyInHeadlessClasspath() {
        assertFalse(ShaderCompatBridge.isShaderPackActive());
        assertFalse(ShaderCompatBridge.isRenderingShadowPass());
        assertFalse(ShaderCompatBridge.canUseCustomWorldShader(null));
    }

    @Test
    void testEntityVertexFormatDetectsVanillaAndIrisExtendedEntityFormats() {
        assertFalse(ShaderCompatBridge.isEntityVertexFormat(null));
        assertTrue(ShaderCompatBridge.isEntityVertexFormat(DefaultVertexFormat.NEW_ENTITY));
        assertFalse(ShaderCompatBridge.isEntityVertexFormat(DefaultVertexFormat.POSITION_COLOR));
        assertFalse(ShaderCompatBridge.isEntityVertexFormat(DefaultVertexFormat.POSITION_COLOR_TEX));

        VertexFormat simulatedIrisEntity = new VertexFormat(
                ImmutableMap.<String, VertexFormatElement>builder()
                        .put("Position", DefaultVertexFormat.ELEMENT_POSITION)
                        .put("Color", DefaultVertexFormat.ELEMENT_COLOR)
                        .put("UV0", DefaultVertexFormat.ELEMENT_UV0)
                        .put("UV1", DefaultVertexFormat.ELEMENT_UV1)
                        .put("UV2", DefaultVertexFormat.ELEMENT_UV2)
                        .put("Normal", DefaultVertexFormat.ELEMENT_NORMAL)
                        .put("Padding", DefaultVertexFormat.ELEMENT_PADDING)
                        .put("ExtraPad", new VertexFormatElement(0, VertexFormatElement.Type.BYTE, VertexFormatElement.Usage.PADDING, 4))
                        .build()
        );
        assertTrue(ShaderCompatBridge.isEntityVertexFormat(simulatedIrisEntity));
    }

    @Test
    void testTextureMappingLifecycleAndSafeNullBufferDraw() {
        ResourceLocation customRl = ResourceLocation.fromNamespaceAndPath("abovethememe", "vfx/test_compat_tex");
        int glId = 98765;
        try {
            ShaderCompatBridge.registerTextureMapping(glId, customRl);
            assertEquals(customRl, ShaderCompatBridge.resolveTextureRl(glId));

            ShaderCompatBridge.unregisterTextureMapping(glId);
            assertEquals(CalligraphyVfxTextures.getWhitePixelRl(), ShaderCompatBridge.resolveTextureRl(glId));
        } finally {
            ShaderCompatBridge.unregisterTextureMapping(glId);
        }

        assertDoesNotThrow(() ->
                ShaderCompatBridge.drawVfxBuffer(null, ShaderCompatBridge.VfxRenderMode.TRANSLUCENT));
        assertDoesNotThrow(() ->
                ShaderCompatBridge.drawVfxBuffer(null, ShaderCompatBridge.VfxRenderMode.TRANSLUCENT_NO_DEPTH));
        assertNotNull(ShaderCompatBridge.VfxRenderMode.valueOf("TRANSLUCENT_NO_DEPTH"));
    }
}
