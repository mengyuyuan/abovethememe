package com.abovethememe.client.shader;

import com.abovethememe.port.Meshes;

import com.abovethememe.client.vfx.CalligraphyVfxTextures;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Compatibility bridge for shader packs (Oculus 1.6 / Oculus 1.7+ / Iris / OptiFine).
 *
 * When a shader pack is active:
 * - Custom core shaders are bypassed because Iris/Oculus deferred/MRT pipelines expect shader-pack
 *   programs (without them, MRT G-Buffers or depth/lighting break).
 * - Raw Tesselator / BufferUploader draws are routed through Minecraft's MultiBufferSource + vanilla
 *   RenderTypes so Iris/Oculus intercepts textures, lightmaps, normals, and extended vertex formats.
 */
public final class ShaderCompatBridge {

    public enum VfxRenderMode {
        TRANSLUCENT,
        TRANSLUCENT_NO_DEPTH,
        ADDITIVE,
        SOLID,
        SEE_THROUGH
    }

    private static final class FormatLayout {
        final int stride;
        final int posOff;
        final int colOff;
        final int uv0Off;
        final int uv2Off;
        final int normOff;

        FormatLayout(VertexFormat fmt) {
            this.stride = fmt.getVertexSize();
            int p = -1, c = -1, u0 = -1, u2 = -1, n = -1;
            List<VertexFormatElement> elements = fmt.getElements();
            int offset = 0;
            for (VertexFormatElement el : elements) {
                if (el == com.mojang.blaze3d.vertex.VertexFormatElement.POSITION) {
                    p = offset;
                } else if (el == com.mojang.blaze3d.vertex.VertexFormatElement.COLOR) {
                    c = offset;
                } else if (el == com.mojang.blaze3d.vertex.VertexFormatElement.UV0) {
                    u0 = offset;
                } else if (el == com.mojang.blaze3d.vertex.VertexFormatElement.UV2) {
                    u2 = offset;
                } else if (el == com.mojang.blaze3d.vertex.VertexFormatElement.NORMAL) {
                    n = offset;
                }
                offset += el.byteSize();
            }
            this.posOff = p;
            this.colOff = c;
            this.uv0Off = u0;
            this.uv2Off = u2;
            this.normOff = n;
        }
    }

    private static volatile boolean reflectionInit = false;
    private static Object irisApiInstance;
    private static Method irisIsShaderPackInUse;
    private static Method irisIsRenderingShadowPass;

    private static Class<?> optiFineShadersClass;
    private static Method optiFineIsShaderPackLoaded;
    private static Field optiFineShaderPackLoadedField;
    private static Field optiFineIsShadowPassField;

    private static final Map<Integer, ResourceLocation> GL_ID_TO_RL = new ConcurrentHashMap<>();
    private static final Map<VertexFormat, FormatLayout> FORMAT_LAYOUTS = new IdentityHashMap<>();
    private static final Map<VertexFormat, Boolean> ENTITY_FORMAT_CACHE = new IdentityHashMap<>();

    private ShaderCompatBridge() {
    }

    private static void ensureReflection() {
        if (reflectionInit) {
            return;
        }
        synchronized (ShaderCompatBridge.class) {
            if (reflectionInit) {
                return;
            }
            for (String apiClassName : new String[]{
                    "net.irisshaders.iris.api.v0.IrisApi",
                    "net.coderbot.iris.api.v0.IrisApi"
            }) {
                try {
                    Class<?> cls = Class.forName(apiClassName);
                    Method getInst = cls.getMethod("getInstance");
                    Object inst = getInst.invoke(null);
                    if (inst != null) {
                        irisApiInstance = inst;
                        irisIsShaderPackInUse = cls.getMethod("isShaderPackInUse");
                        irisIsRenderingShadowPass = cls.getMethod("isRenderingShadowPass");
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
            try {
                Class<?> of = Class.forName("net.optifine.shaders.Shaders");
                optiFineShadersClass = of;
                try {
                    optiFineIsShaderPackLoaded = of.getMethod("isShaderPackLoaded");
                } catch (Throwable ignored) {
                }
                try {
                    optiFineShaderPackLoadedField = of.getField("shaderPackLoaded");
                } catch (Throwable ignored) {
                }
                try {
                    optiFineIsShadowPassField = of.getField("isShadowPass");
                } catch (Throwable ignored) {
                }
            } catch (Throwable ignored) {
            }
            reflectionInit = true;
        }
    }

    public static boolean isShaderPackActive() {
        ensureReflection();
        if (irisApiInstance != null && irisIsShaderPackInUse != null) {
            try {
                if (Boolean.TRUE.equals(irisIsShaderPackInUse.invoke(irisApiInstance))) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        if (optiFineShadersClass != null) {
            try {
                if (optiFineIsShaderPackLoaded != null
                        && Boolean.TRUE.equals(optiFineIsShaderPackLoaded.invoke(null))) {
                    return true;
                }
                if (optiFineShaderPackLoadedField != null
                        && optiFineShaderPackLoadedField.getBoolean(null)) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    public static boolean isRenderingShadowPass() {
        ensureReflection();
        if (irisApiInstance != null && irisIsRenderingShadowPass != null) {
            try {
                if (Boolean.TRUE.equals(irisIsRenderingShadowPass.invoke(irisApiInstance))) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        if (optiFineIsShadowPassField != null) {
            try {
                return optiFineIsShadowPassField.getBoolean(null);
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    public static boolean canUseCustomWorldShader(@Nullable ShaderInstance shader) {
        return shader != null && !isShaderPackActive();
    }

    public static boolean isEntityVertexFormat(@Nullable VertexFormat fmt) {
        if (fmt == null) {
            return false;
        }
        if (fmt == DefaultVertexFormat.NEW_ENTITY) {
            return true;
        }
        Boolean cached;
        synchronized (ENTITY_FORMAT_CACHE) {
            cached = ENTITY_FORMAT_CACHE.get(fmt);
        }
        if (cached != null) {
            return cached;
        }
        List<VertexFormatElement> els = fmt.getElements();
        boolean hasPos = false, hasCol = false, hasUv0 = false, hasUv1 = false, hasUv2 = false, hasNorm = false;
        for (VertexFormatElement el : els) {
            if (el == com.mojang.blaze3d.vertex.VertexFormatElement.POSITION) hasPos = true;
            else if (el == com.mojang.blaze3d.vertex.VertexFormatElement.COLOR) hasCol = true;
            else if (el == com.mojang.blaze3d.vertex.VertexFormatElement.UV0) hasUv0 = true;
            else if (el == com.mojang.blaze3d.vertex.VertexFormatElement.UV1) hasUv1 = true;
            else if (el == com.mojang.blaze3d.vertex.VertexFormatElement.UV2) hasUv2 = true;
            else if (el == com.mojang.blaze3d.vertex.VertexFormatElement.NORMAL) hasNorm = true;
        }
        boolean result = hasPos && hasCol && hasUv0 && hasUv1 && hasUv2 && hasNorm;
        synchronized (ENTITY_FORMAT_CACHE) {
            ENTITY_FORMAT_CACHE.put(fmt, result);
        }
        return result;
    }

    public static void registerTextureMapping(int glTexId, @Nullable ResourceLocation rl) {
        if (glTexId > 0 && rl != null) {
            GL_ID_TO_RL.put(glTexId, rl);
        }
    }

    public static void unregisterTextureMapping(int glTexId) {
        if (glTexId > 0) {
            GL_ID_TO_RL.remove(glTexId);
        }
    }

    public static ResourceLocation resolveTextureRl(int glTexId) {
        if (glTexId > 0) {
            ResourceLocation mapped = GL_ID_TO_RL.get(glTexId);
            if (mapped != null) {
                return mapped;
            }
            try {
                Minecraft mc = Minecraft.getInstance();
                if (mc != null && mc.getTextureManager() != null) {
                    AbstractTexture atlas = mc.getTextureManager().getTexture(InventoryMenu.BLOCK_ATLAS);
                    if (atlas != null && atlas.getId() == glTexId) {
                        return InventoryMenu.BLOCK_ATLAS;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return CalligraphyVfxTextures.getWhitePixelRl();
    }

    private static FormatLayout getLayout(VertexFormat fmt) {
        synchronized (FORMAT_LAYOUTS) {
            return FORMAT_LAYOUTS.computeIfAbsent(fmt, FormatLayout::new);
        }
    }

    public static void drawVfxBuffer(@Nullable com.mojang.blaze3d.vertex.MeshData rendered, VfxRenderMode mode) {
        if (rendered == null) {
            return;
        }
        if (!isShaderPackActive()) {
            BufferUploader.drawWithShader(rendered);
            return;
        }
        try {
            com.mojang.blaze3d.vertex.MeshData.DrawState state = rendered.drawState();
            if (state.vertexCount() <= 0) {
                return;
            }
            VertexFormat fmt = state.format();
            FormatLayout layout = getLayout(fmt);
            if (layout.posOff < 0 || layout.stride <= 0) {
                return;
            }

            VertexFormat.Mode primMode = state.mode();
            if (primMode != VertexFormat.Mode.QUADS && primMode != VertexFormat.Mode.TRIANGLES) {
                return;
            }

            int savedTex0 = RenderSystem.getShaderTexture(0);
            float[] rawCol = RenderSystem.getShaderColor();
            float cR = rawCol.length >= 1 ? rawCol[0] : 1.0f;
            float cG = rawCol.length >= 2 ? rawCol[1] : 1.0f;
            float cB = rawCol.length >= 3 ? rawCol[2] : 1.0f;
            float cA = rawCol.length >= 4 ? rawCol[3] : 1.0f;

            boolean hasTex = layout.uv0Off >= 0;
            ResourceLocation texRl = hasTex ? resolveTextureRl(savedTex0) : CalligraphyVfxTextures.getWhitePixelRl();

            RenderType rt = switch (mode) {
                case SEE_THROUGH -> RenderType.textSeeThrough(texRl);
                case TRANSLUCENT_NO_DEPTH -> RenderType.entityTranslucentEmissive(texRl);
                case ADDITIVE -> !hasTex ? RenderType.lightning() : RenderType.entityTranslucentEmissive(texRl);
                case SOLID -> RenderType.entityCutoutNoCull(texRl);
                case TRANSLUCENT -> RenderType.entityTranslucent(texRl);
            };

            ByteBuffer vb = rendered.vertexBuffer().duplicate().order(ByteOrder.nativeOrder());
            int vCount = state.vertexCount();
            if (vCount * layout.stride > vb.remaining()) {
                return;
            }

            Minecraft mc = Minecraft.getInstance();
            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
            boolean beganBatch = false;
            try {
                VertexConsumer vc = buf.getBuffer(rt);
                beganBatch = true;

                int baseOff = vb.position();
                boolean isLightning = (mode == VfxRenderMode.ADDITIVE && !hasTex);
                boolean isSeeThrough = (mode == VfxRenderMode.SEE_THROUGH);
                boolean isTriangles = (primMode == VertexFormat.Mode.TRIANGLES);
                int step = isTriangles ? 3 : 4;

                for (int v = 0; v + (step - 1) < vCount; v += step) {
                    float fnx = 0.0f, fny = 1.0f, fnz = 0.0f;
                    if (layout.normOff < 0 && !isLightning && !isSeeThrough) {
                        int i0 = baseOff + v * layout.stride + layout.posOff;
                        int i1 = baseOff + (v + 1) * layout.stride + layout.posOff;
                        int i2 = baseOff + (v + 2) * layout.stride + layout.posOff;
                        float x0 = vb.getFloat(i0), y0 = vb.getFloat(i0 + 4), z0 = vb.getFloat(i0 + 8);
                        float ax = vb.getFloat(i1) - x0, ay = vb.getFloat(i1 + 4) - y0, az = vb.getFloat(i1 + 8) - z0;
                        float bx = vb.getFloat(i2) - x0, by = vb.getFloat(i2 + 4) - y0, bz = vb.getFloat(i2 + 8) - z0;
                        float cx = ay * bz - az * by;
                        float cy = az * bx - ax * bz;
                        float cz = ax * by - ay * bx;
                        float lenSq = cx * cx + cy * cy + cz * cz;
                        if (lenSq > 1.0e-10f) {
                            float inv = 1.0f / Mth.sqrt(lenSq);
                            fnx = cx * inv;
                            fny = cy * inv;
                            fnz = cz * inv;
                        }
                    }

                    for (int k = 0; k < step; k++) {
                        emitExtractedVertex(vb, baseOff + (v + k) * layout.stride, layout,
                                cR, cG, cB, cA, fnx, fny, fnz, isLightning, isSeeThrough, vc);
                    }
                    if (isTriangles) {
                        emitExtractedVertex(vb, baseOff + (v + 2) * layout.stride, layout,
                                cR, cG, cB, cA, fnx, fny, fnz, isLightning, isSeeThrough, vc);
                    }
                }

                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                buf.endBatch(rt);
                beganBatch = false;
            } finally {
                if (beganBatch) {
                    try {
                        buf.endBatch(rt);
                    } catch (Throwable ignored) {
                    }
                }
                RenderSystem.setShaderTexture(0, savedTex0);
                RenderSystem.setShaderColor(cR, cG, cB, cA);
            }
        } finally {
            rendered.close();
        }
    }

    private static void emitExtractedVertex(ByteBuffer vb, int vBase, FormatLayout layout,
                                            float cR, float cG, float cB, float cA,
                                            float fnx, float fny, float fnz,
                                            boolean isLightning, boolean isSeeThrough,
                                            VertexConsumer vc) {
        float x = vb.getFloat(vBase + layout.posOff);
        float y = vb.getFloat(vBase + layout.posOff + 4);
        float z = vb.getFloat(vBase + layout.posOff + 8);

        int r = 255, g = 255, b = 255, a = 255;
        if (layout.colOff >= 0) {
            r = vb.get(vBase + layout.colOff) & 0xFF;
            g = vb.get(vBase + layout.colOff + 1) & 0xFF;
            b = vb.get(vBase + layout.colOff + 2) & 0xFF;
            a = vb.get(vBase + layout.colOff + 3) & 0xFF;
        }
        r = Mth.clamp(Math.round(r * cR), 0, 255);
        g = Mth.clamp(Math.round(g * cG), 0, 255);
        b = Mth.clamp(Math.round(b * cB), 0, 255);
        a = Mth.clamp(Math.round(a * cA), 0, 255);

        if (isLightning) {
            Meshes.vertex(vc, x, y, z).setColor(r, g, b, a);
            return;
        }

        float u = layout.uv0Off >= 0 ? vb.getFloat(vBase + layout.uv0Off) : 0.5f;
        float v = layout.uv0Off >= 0 ? vb.getFloat(vBase + layout.uv0Off + 4) : 0.5f;

        if (isSeeThrough) {
            Meshes.vertex(vc, x, y, z).setColor(r, g, b, a).setUv(u, v).setLight(LightTexture.FULL_BRIGHT);
            return;
        }

        int uv2 = LightTexture.FULL_BRIGHT;
        if (layout.uv2Off >= 0) {
            int l0 = vb.getShort(vBase + layout.uv2Off) & 0xFFFF;
            int l1 = vb.getShort(vBase + layout.uv2Off + 2) & 0xFFFF;
            uv2 = l0 | (l1 << 16);
        }

        float nx = fnx, ny = fny, nz = fnz;
        if (layout.normOff >= 0) {
            nx = vb.get(vBase + layout.normOff) / 127.0f;
            ny = vb.get(vBase + layout.normOff + 1) / 127.0f;
            nz = vb.get(vBase + layout.normOff + 2) / 127.0f;
        }

        Meshes.vertex(vc, x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(uv2)
                .setNormal(nx, ny, nz)
                ;
    }
}
