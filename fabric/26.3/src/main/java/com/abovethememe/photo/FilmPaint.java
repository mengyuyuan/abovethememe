package com.abovethememe.photo;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** RenderPearl stages feature meshes before execution. Sample the material at
 * submission without a GPU readback or a reference to a shader in the photo. */
record FilmPaint(String pipeline,Identifier texture,boolean translucent,boolean additive) {
    static FilmPaint current(RenderType type) {
        var pipeline=type.pipeline();
        var targets=pipeline.getColorTargetStates();
        var blend=targets.isEmpty()?null:targets.getFirst().blendFunction().orElse(null);
        return new FilmPaint(pipeline.getLocation().toString(),FilmCapture.drawnTexture(type),blend!=null,
                BlendFunction.ADDITIVE.equals(blend));
    }
    static void clear() { /* no persistent GPU target on this backend */ }
    static boolean colourEffect(RenderType type) {
        return type==net.minecraft.client.renderer.rendertype.RenderTypes.lightning()
                || FilmObjects.foreign(type.pipeline().getLocation());
    }
    boolean custom() { return additive; }

    private FilmArt.Ink textureData() {
        if (texture==null) return null;
        var mc=Minecraft.getInstance();
        var current=mc.getTextureManager().byPath.get(texture);
        if (current instanceof DynamicTexture dyn && dyn.getPixels()!=null) {
            var image=dyn.getPixels();
            return FilmCapture.ink(image,image.getWidth(),image.getHeight(),256);
        }
        var resource=mc.getResourceManager().getResource(texture);
        if (resource.isEmpty()) return null;
        try (var in=resource.get().open();var image=NativeImage.read(in)) {
            return FilmCapture.ink(image,image.getWidth(),image.getHeight(),256);
        } catch (IOException missing) { return null; }
    }
    FilmArt.Ink bake(FilmGeometry source,int[] selected,short[] uv,boolean fx) {
        var atlas=textureData();
        if (atlas==null) return null;
        int size=fx?96:192;
        int[] out=new int[size*size];
        for (var tile:FilmSwatches.pack(source,selected,uv,fx)) {
            int i=tile.source()*4;
            int a=selected[i],b=selected[i+1],c=selected[i+2],d=selected[i+3];
            for (int y=0;y<tile.height();y++) for (int x=0;x<tile.width();x++) {
                float s=(x+.5f)/tile.width(),t=(y+.5f)/tile.height();
                float u=(1-t)*((1-s)*source.u(a)+s*source.u(b))+t*((1-s)*source.u(d)+s*source.u(c));
                float v=(1-t)*((1-s)*source.w(a)+s*source.w(b))+t*((1-s)*source.w(d)+s*source.w(c));
                int col=Math.floorMod((int)Math.floor(u*atlas.width()),atlas.width());
                int row=Math.floorMod((int)Math.floor(v*atlas.height()),atlas.height());
                out[(tile.y()+y)*size+tile.x()+x]=FilmTint.light(atlas.rgba()[row*atlas.width()+col]);
            }
        }
        return new FilmArt.Ink(size,size,out,true,fx);
    }
}
