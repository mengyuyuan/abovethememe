package com.abovethememe.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import net.minecraftforge.fml.loading.FMLPaths;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

@Mixin(Window.class)
public abstract class WindowMixin {

    @Unique
    private static volatile Boolean abovethememe$cachedTransparentWindow;

    @Unique
    private static boolean abovethememe$isTransparentWindowEnabled() {
        Boolean cached = abovethememe$cachedTransparentWindow;
        if (cached != null) {
            return cached;
        }
        boolean enabled = true;
        try {
            Path cfg = FMLPaths.CONFIGDIR.get().resolve("abovethememe-client.toml");
            if (Files.isRegularFile(cfg)) {
                for (String raw : Files.readAllLines(cfg, StandardCharsets.UTF_8)) {
                    int commentIdx = raw.indexOf('#');
                    String line = (commentIdx >= 0 ? raw.substring(0, commentIdx) : raw).trim();
                    if (line.isEmpty()) {
                        continue;
                    }
                    int eq = line.indexOf('=');
                    if (eq > 0 && "enableTransparentWindow".equals(line.substring(0, eq).trim())) {
                        String val = line.substring(eq + 1).trim();
                        if ("false".equalsIgnoreCase(val)) {
                            enabled = false;
                        }
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        abovethememe$cachedTransparentWindow = enabled;
        return enabled;
    }

    @WrapOperation(
            method = "<init>",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/lwjgl/glfw/GLFW;glfwDefaultWindowHints()V",
                    remap = false
            )
    )
    private void abovethememe$enableTransparentFramebuffer(Operation<Void> original) {
        original.call();
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win") && abovethememe$isTransparentWindowEnabled()) {
            GLFW.glfwWindowHint(GLFW.GLFW_TRANSPARENT_FRAMEBUFFER, GLFW.GLFW_TRUE);
        }
    }
}
