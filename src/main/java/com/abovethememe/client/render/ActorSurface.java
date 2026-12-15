package com.abovethememe.client.render;

import com.abovethememe.core.conceptknife.ItemLooks;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.opengl.GL11;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Only the base layer of the recipient changes. Its renderer still owns the
 * mesh, visibility, pose, overlays, equipment and all gameplay queries. */
public final class ActorSurface {
    private ActorSurface() {}
    private record Layer(ResourceLocation skin,SpriteContents ink,boolean tiled) {}
    private static final int LIMIT=96;
    private static final Map<Layer,ResourceLocation> LAYERS=new LinkedHashMap<>(32,.75f,true);
    private static final Map<ResourceLocation,SpriteContents> SAMPLES=new LinkedHashMap<>(32,.75f,true);
    private static final Map<String,ResourceLocation> KNOWN=new LinkedHashMap<>(32,.75f,true);
    private static int index;

    public static void clear() {
        var manager=Minecraft.getInstance().getTextureManager();
        LAYERS.values().forEach(manager::release);
        SAMPLES.values().forEach(SpriteContents::close);
        LAYERS.clear();
        SAMPLES.clear();
        KNOWN.clear();
        index=0;
    }

    // An ID is only a fast path to a live variant. Never use a different
    // entity that happens to inherit the same network ID after a reload.
    static SpriteContents skin(String source) {
        var mc=Minecraft.getInstance();
        if (mc.level==null) return null;
        String[] keys=source.substring(ItemLooks.HIDE.length()).split("/",4);
        if (keys.length!=4) return null;
        try {
            var typeKey=ResourceLocation.tryParse(keys[0]+":"+keys[3]);
            if (typeKey==null) return null;
            var type=BuiltInRegistries.ENTITY_TYPE.getOptional(typeKey).orElse(null);
            if (type==null) return null;
            var uuid=UUID.fromString(keys[1]);
            var live=mc.level.getEntity(Integer.parseInt(keys[2]));
            var texture=KNOWN.get(source);
            if (type==net.minecraft.world.entity.EntityType.PLAYER) {
                var info=mc.getConnection()==null ? null : mc.getConnection().getPlayerInfo(uuid);
                texture=ActorTextures.player(uuid,info,texture);
            } else if (live instanceof LivingEntity living && live.getType()==type && uuid.equals(live.getUUID())) {
                texture=mc.getEntityRenderDispatcher().getRenderer(living).getTextureLocation(living);
            } else if (texture==null && type.create(mc.level) instanceof LivingEntity preview) {
                // Preview only. This object is never added to a level or ticked.
                texture=mc.getEntityRenderDispatcher().getRenderer(preview).getTextureLocation(preview);
            }
            if (texture==null) return null;
            if (KNOWN.size()>=LIMIT && !KNOWN.containsKey(source)) KNOWN.remove(KNOWN.keySet().iterator().next());
            KNOWN.put(source,texture);
            return sample(texture);
        } catch (RuntimeException | LinkageError unavailable) { return null; }
    }

    // Online skins may exist only as a client texture. Read that texture once,
    // preserving the caller's binding. No pixel data is sent or saved.
    private static NativeImage pixels(ResourceLocation location) throws java.io.IOException {
        var mc=Minecraft.getInstance();
        var resource=mc.getResourceManager().getResource(location);
        if (resource.isPresent()) {
            try (var stream=resource.get().open()) { return NativeImage.read(stream); }
        }
        var texture=mc.getTextureManager().getTexture(location,null);
        if (texture==null || texture==net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getTexture()) return null;
        int old=GlStateManager._getInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            texture.bind();
            int w=GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D,0,GL11.GL_TEXTURE_WIDTH);
            int h=GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D,0,GL11.GL_TEXTURE_HEIGHT);
            if (w<1 || h<1 || w>4096 || h>4096) return null;
            var image=new NativeImage(w,h,false);
            try {
                image.downloadTexture(0,false);
                return image;
            } catch (RuntimeException error) {
                image.close();
                throw error;
            }
        } finally { GlStateManager._bindTexture(old); }
    }

    private static SpriteContents sample(ResourceLocation location) {
        var found=SAMPLES.get(location);
        if (found!=null) return found;
        try {
            var image=pixels(location);
            if (image==null) return null;
            if (image.getWidth()>512 || image.getHeight()>512) {
                var original=image;
                try (original) {
                    double scale=512d/Math.max(original.getWidth(),original.getHeight());
                    image=new NativeImage(Math.max(1,(int)(original.getWidth()*scale)),
                            Math.max(1,(int)(original.getHeight()*scale)),false);
                    original.resizeSubRectTo(0,0,original.getWidth(),original.getHeight(),image);
                }
            }
            var sample=ActorTextures.sprite(location,image);
            if (SAMPLES.size()>=LIMIT) SAMPLES.remove(SAMPLES.keySet().iterator().next()).close();
            SAMPLES.put(location,sample);
            return sample;
        } catch (java.io.IOException | RuntimeException | LinkageError unavailable) { return null; }
    }

    public static ResourceLocation texture(LivingEntity entity,ResourceLocation original) {
        String source=ItemLooks.body(entity);
        if (source==null) return original;
        try {
            var material=ItemSurface.world(source,null);
            if (material==null) return original;
            var key=new Layer(original,material.paint(),!source.startsWith(ItemLooks.HIDE));
            var cached=LAYERS.get(key);
            if (cached!=null) return cached;
            var mask=sample(original);
            if (mask==null) return original;
            var output=compose(mask,key.ink,key.tiled);
            if (output==null) return original;
            var mc=Minecraft.getInstance();
            var manager=mc.getTextureManager();
            if (LAYERS.size()>=LIMIT) manager.release(LAYERS.remove(LAYERS.keySet().iterator().next()));
            var name=ResourceLocation.tryParse("abovethememe:body_surface/"+(++index));
            manager.register(name,new DynamicTexture(output));
            LAYERS.put(key,name);
            return name;
        } catch (RuntimeException | LinkageError unavailable) { return original; }
    }

    // One block tile per eight model pixels on a standard 64-wide skin.
    // A second skin instead uses the entire UV layout of the receiving model.
    private static NativeImage compose(SpriteContents mask,SpriteContents ink,boolean tiled) {
        int w=mask.width(),h=mask.height();
        if (ink!=null && tiled && w<128) {
            h=Math.min(512,Math.max(1,128*h/w));
            w=128;
        }
        int a=tiled ? Math.max(1,w/8) : w, b=tiled ? a : h;
        var paint=ink==null ? null : ItemSurface.pigments(ink,a,b);
        if (ink!=null && paint==null) return null;
        var alpha=mask.getOriginalImage();
        var output=new NativeImage(w,h,false);
        for (int y=0;y<h;y++) for (int x=0;x<w;x++) {
            int opacity=alpha.getPixelRGBA(x*mask.width()/w,y*mask.height()/h)&0xff000000;
            int rgb=paint==null ? 0xe1d7cf : paint[(y%b)*a+x%a]&0xffffff;
            output.setPixelRGBA(x,y,opacity|rgb);
        }
        return output;
    }
}
