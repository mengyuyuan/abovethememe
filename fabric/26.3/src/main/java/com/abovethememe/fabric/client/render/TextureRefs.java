package com.abovethememe.fabric.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

/** IDs only name local references. They are deliberately independent of OpenGL or Vulkan handles. */
public final class TextureRefs {
    private static final Map<Object,Integer> ids=new WeakHashMap<>();
    private static final Map<Integer,WeakReference<Object>> textures=new HashMap<>();
    private static final Map<Integer,Identifier> resources=new HashMap<>();
    private static int next=1;
    private TextureRefs() {}
    public static synchronized int id(Object texture) {
        if (texture==null) return 0;
        var old=ids.get(texture);
        if (old!=null) return old;
        int id=next++;
        ids.put(texture,id);
        if (texture instanceof Identifier key) resources.put(id,key);
        else textures.put(id,new WeakReference<>(texture));
        if ((id&255)==0) textures.values().removeIf(r->r.get()==null);
        return id;
    }
    public static synchronized void map(int id,Identifier name) {
        if (name==null) resources.remove(id);
        else if (id!=0) resources.put(id,name);
    }
    public static synchronized Identifier key(int id) { return resources.get(id); }
    public static synchronized Object lookup(int id) {
        var ref=textures.get(id);
        if (ref!=null && ref.get()!=null) return ref.get();
        return resources.get(id);
    }
    static void bind(RenderPass pass,int slot,Object texture) {
        var mc=Minecraft.getInstance();
        if (texture instanceof Identifier id) texture=mc.getTextureManager().getTexture(id);
        String sampler="Sampler"+slot;
        if (texture instanceof AbstractTexture resource) {
            pass.setUniform(sampler,resource.getTextureView(),resource.getSampler());
        } else if (texture instanceof RenderTarget target) {
            pass.setUniform(sampler,target.getColorTextureView(),RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
        } else if (slot==2) {
            pass.setUniform(sampler,mc.gameRenderer.levelLightmap(),RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
        } else {
            var missing=mc.getTextureManager().getTexture(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation());
            pass.setUniform(sampler,missing.getTextureView(),missing.getSampler());
        }
    }
}
