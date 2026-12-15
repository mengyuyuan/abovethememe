package com.abovethememe.client.render;

import com.abovethememe.core.conceptknife.ItemLooks;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;

/** Repaint just the baked surface. Preserve the recipient's UVs, per-layer
 * alpha, geometry, pose, lighting and enchantment pass. No resource files
 * are extracted. Sprite identity changes with the active resource pack. */
public record ItemSurface(ItemStack stack,MultiBufferSource buffers,SpriteContents paint) {
    private record Pair(SpriteContents mask,SpriteContents ink) {}
    private static final Map<Pair,ResourceLocation> CACHE=new LinkedHashMap<>(32,.75f,true);
    private static int index;
    public static ItemSurface of(ItemRenderer renderer,ItemStack stack,LivingEntity wearer,MultiBufferSource buffers) {
        String source=ItemLooks.surface(stack,wearer);
        if (source==null) return null;
        if (source.isEmpty()) return new ItemSurface(stack,buffers,null);
        var id=ResourceLocation.tryParse(source);
        if (id==null) return null;
        var item=BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item==null) return null;
        try {
            var model=renderer.getItemModelShaper().getItemModel(new ItemStack(item));
            if (model==null) return null;
            var sprite=model.getParticleIcon();
            if (sprite==null || sprite.contents().name().getPath().equals("missingno")) return null;
            return new ItemSurface(stack,buffers,sprite.contents());
        } catch (RuntimeException | LinkageError unavailable) { return null; }
    }

    public static void clear() {
        var manager=Minecraft.getInstance().getTextureManager();
        CACHE.values().forEach(manager::release);
        CACHE.clear();
        index=0;
    }

    public ResourceLocation material(TextureAtlasSprite sprite) {
        var key=new Pair(sprite.contents(),paint);
        var found=CACHE.get(key);
        if (found!=null) return found;
        var manager=Minecraft.getInstance().getTextureManager();
        NativeImage image;
        try { image=compose(key.mask,key.ink); }
        catch (RuntimeException | LinkageError unavailable) { return null; }
        if (image==null) return null;
        if (CACHE.size()>=128) manager.release(CACHE.remove(CACHE.keySet().iterator().next()));
        var location=ResourceLocation.tryParse("abovethememe:surface/"+(++index));
        manager.register(location,new DynamicTexture(image));
        CACHE.put(key,location);
        return location;
    }

    // Transparent pixels in the donor describe its shape, not holes to punch
    // into a new object. Extend the nearest opaque edge into those pixels.
    private static int[] pigments(SpriteContents ink,int w,int h) {
        var color=new int[w*h];
        var frontier=new ArrayDeque<Integer>();
        var pixels=ink.getOriginalImage();
        for (int y=0;y<h;y++) for (int x=0;x<w;x++) {
            int c=pixels.getPixelRGBA(x*ink.width()/w,y*ink.height()/h);
            if ((c>>>24)==0) continue;
            int i=y*w+x;
            color[i]=c | 0xff000000;
            frontier.add(i);
        }
        if (frontier.isEmpty()) return null;
        while (!frontier.isEmpty()) {
            int index=frontier.remove();
            if (index%w>0) fill(frontier,color,index-1,color[index]);
            if (index%w<w-1) fill(frontier,color,index+1,color[index]);
            if (index>=w) fill(frontier,color,index-w,color[index]);
            if (index<color.length-w) fill(frontier,color,index+w,color[index]);
        }
        return color;
    }
    private static void fill(ArrayDeque<Integer> queue,int[] palette,int index,int color) {
        if (palette[index]!=0) return;
        palette[index]=color;
        queue.add(index);
    }
    private static NativeImage compose(SpriteContents mask,SpriteContents ink) {
        int w=Math.min(512,Math.max(mask.width(),ink==null ? 0 : ink.width()));
        int h=Math.min(512,Math.max(mask.height(),ink==null ? 0 : ink.height()));
        var color=ink==null ? null : pigments(ink,w,h);
        if (ink!=null && color==null) return null;
        var source=mask.getOriginalImage();
        var output=new NativeImage(w,h,false);
        for (int y=0;y<h;y++) for (int x=0;x<w;x++) {
            int a=source.getPixelRGBA(x*mask.width()/w,y*mask.height()/h)&0xff000000;
            output.setPixelRGBA(x,y,a | (color==null ? 0xe1d7cf : color[y*w+x]&0xffffff));
        }
        return output;
    }

    public static BakedQuad local(BakedQuad quad) {
        var sprite=quad.getSprite();
        var data=quad.getVertices().clone();
        int stride=data.length/4;
        for (int v=0;v<4;v++) {
            int uv=v*stride+4;
            data[uv]=unit(data[uv],sprite.getU0(),sprite.getU1());
            data[uv+1]=unit(data[uv+1],sprite.getV0(),sprite.getV1());
        }
        return new BakedQuad(data,-1,quad.getDirection(),sprite,quad.isShade(),quad.hasAmbientOcclusion());
    }
    private static int unit(int uv,float lo,float hi) {
        return Float.floatToRawIntBits((Float.intBitsToFloat(uv)-lo)/(hi-lo));
    }
}
