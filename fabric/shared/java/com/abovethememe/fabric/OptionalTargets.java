package com.abovethememe.fabric;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Only the optional integrations in the gameplay mixin set name non-Minecraft classes. */
public final class OptionalTargets implements IMixinConfigPlugin {
    public boolean shouldApplyMixin(String target,String mixin) {
        return target.startsWith("net.minecraft.") || target.startsWith("com.mojang.")
                || getClass().getClassLoader().getResource(target.replace('.','/')+".class")!=null;
    }
    public void onLoad(String pkg) {}
    public String getRefMapperConfig() { return null; }
    public void acceptTargets(Set<String> mine,Set<String> others) {}
    public List<String> getMixins() { return List.of(); }
    public void preApply(String name,ClassNode target,String mixin,IMixinInfo info) {}
    public void postApply(String name,ClassNode target,String mixin,IMixinInfo info) {}
}
