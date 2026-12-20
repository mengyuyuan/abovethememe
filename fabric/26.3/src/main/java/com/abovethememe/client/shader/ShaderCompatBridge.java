package com.abovethememe.client.shader;

import com.abovethememe.fabric.client.render.*;
import com.abovethememe.fabric.client.render.ShaderInstance.Blend;
import com.abovethememe.client.vfx.CalligraphyVfxTextures;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

public final class ShaderCompatBridge {
    private ShaderCompatBridge(){}
    public enum VfxRenderMode { TRANSLUCENT, TRANSLUCENT_NO_DEPTH, ADDITIVE, SOLID, SEE_THROUGH }

    private static volatile boolean reflectionInit = false;
    private static Object irisApiInstance;
    private static Method irisIsShaderPackInUse;
    private static Method irisIsRenderingShadowPass;

    private static Class<?> optiFineShadersClass;
    private static Method optiFineIsShaderPackLoaded;
    private static Field optiFineShaderPackLoadedField;
    private static Field optiFineIsShadowPassField;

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
        return fmt!=null && fmt.contains("Position") && fmt.contains("UV0") &&
                fmt.contains("UV1") && fmt.contains("UV2") && fmt.contains("Normal");
    }
    public static void registerTextureMapping(int id,@Nullable Identifier key) { TextureRefs.map(id,key); }
    public static void unregisterTextureMapping(int id) { TextureRefs.map(id,null); }
    public static Identifier resolveTextureRl(int id) {
        var resource=TextureRefs.key(id);
        if (resource!=null) return resource;
        if (TextureRefs.lookup(id) instanceof net.minecraft.client.renderer.texture.TextureAtlas)
            return net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS;
        return CalligraphyVfxTextures.getWhitePixelRl();
    }
    public static void drawVfxBuffer(@Nullable MeshData mesh,VfxRenderMode mode) {
        if (mesh==null) return;
        if (!isShaderPackActive()) { Effects.drawWithShader(mesh); return; }
        var blend=switch(mode) { case SOLID->Blend.OPAQUE;case ADDITIVE->Blend.GLOW;default->Blend.ALPHA; };
        Effects.draw(mesh,blend,mode!=VfxRenderMode.SEE_THROUGH,mode==VfxRenderMode.SOLID);
    }
}
