package com.abovethememe.photo;

import com.abovethememe.mixin.client.PhotoAtlasAccess;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.resources.ResourceLocation;

/** Resolve only the sprites actually touched by a draw, before quantizing atlas UVs. */
public final class FilmAtlas {
    // Untextured model passes carry colour on their vertices.
    static final Layer WHITE=new Layer(ResourceLocation.tryParse("abovethememe:film/vertex_colour"),null,
            new FilmArt.Ink(1,1,new int[]{-1},true,false));
    public interface Frame {
        NativeImage above$photoImage();
        int above$photoX();
        int above$photoY();
    }

    record Layer(ResourceLocation texture,ResourceLocation sprite,FilmArt.Ink paint) {
        Layer(ResourceLocation texture,ResourceLocation sprite) { this(texture,sprite,null); }
        FilmArt.Ink tile(boolean animatedOnly) {
            var source=Minecraft.getInstance().getTextureManager().getTexture(texture,null);
            if (!(source instanceof TextureAtlas atlas)) return null;
            var spriteData=tiles(atlas).get(sprite);
            if (spriteData==null) return null;
            var data=spriteData.contents();
            if (animatedOnly && data.getOriginalImage().getWidth()==data.width() &&
                    data.getOriginalImage().getHeight()==data.height()) return null;
            return image(data,256);
        }
    }
    static FilmArt.Ink image(SpriteContents data,int limit) {
        if ((Object)data instanceof Frame shown && shown.above$photoImage()!=null) {
            return FilmCapture.ink(shown.above$photoImage(),shown.above$photoX(),shown.above$photoY(),
                    data.width(),data.height(),limit);
        }
        return FilmCapture.ink(data.getOriginalImage(),data.width(),data.height(),limit);
    }

    private static final Map<TextureAtlas,Index> cache=new WeakHashMap<>();
    static void clear() { cache.clear(); }
    private static Map<ResourceLocation,TextureAtlasSprite> tiles(TextureAtlas atlas) {
        return ((PhotoAtlasAccess)(Object)atlas).above$photoTiles();
    }
    // A single lookup cell can overlap several sprites. Never treat a cross-sprite face as one UV island.
    private static final int GRID=64;
    private static int bin(float t) { return Math.max(0,Math.min(GRID-1,(int)(t*GRID))); }
    private record Cell(TextureAtlasSprite sprite,ResourceLocation name,Cell next) {}
    private static final class Index {
        final Map<ResourceLocation,TextureAtlasSprite> tiles;
        final Cell[] cells=new Cell[GRID*GRID];
        Index(Map<ResourceLocation,TextureAtlasSprite> tiles) {
            this.tiles=tiles;
            tiles.forEach((name,s)->{
                if (s.contents().name().getPath().equals("missingno") || s.getU1()<=s.getU0() || s.getV1()<=s.getV0()) return;
                int right=bin(Math.nextDown(s.getU1())),bottom=bin(Math.nextDown(s.getV1()));
                for (int y=bin(s.getV0());y<=bottom;y++) for (int x=bin(s.getU0());x<=right;x++) {
                    int i=y*GRID+x;
                    cells[i]=new Cell(s,name,cells[i]);
                }
            });
        }

        Cell find(float[] uv,int count) {
            float u0=1,v0=1,u1=0,v1=0;
            for (int i=0;i<count*2;i+=2) {
                u0=Math.min(u0,uv[i]);v0=Math.min(v0,uv[i+1]);
                u1=Math.max(u1,uv[i]);v1=Math.max(v1,uv[i+1]);
            }
            if (!(u0>=0 && v0>=0 && u1<=1 && v1<=1)) return null;
            int cell=bin((u0+u1)*.5f)+GRID*bin((v0+v1)*.5f);
            for (var hit=cells[cell];hit!=null;hit=hit.next) {
                var s=hit.sprite;
                if (u0>=s.getU0() && u1<=s.getU1() && v0>=s.getV0() && v1<=s.getV1()) return hit;
            }
            return null;
        }
    }

    final List<Layer> layers=new ArrayList<>();
    int slot(Layer layer) {
        int found=layers.indexOf(layer);
        if (found>=0) return found;
        if (layers.size()>=FilmPixels.LAYERS) return -1;
        layers.add(layer);
        return layers.size()-1;
    }
    FilmFaces.Tiles pass(ResourceLocation id,TextureAtlas atlas) {
        var map=tiles(atlas);
        var old=cache.get(atlas);
        // A resource reload can reuse the texture object while replacing every stitched rectangle.
        if (old==null || old.tiles!=map) cache.put(atlas,old=new Index(map));
        Index index=old;
        return (uv,count,face)->{
            var hit=index.find(uv,count);
            if (hit==null) return -1;
            var s=hit.sprite;
            for (int k=0;k<count;k++) {
                face[k*5+3]=FilmArt.fixed((uv[k*2]-s.getU0())/(s.getU1()-s.getU0()),FilmUv.UNIT);
                face[k*5+4]=FilmArt.fixed((uv[k*2+1]-s.getV0())/(s.getV1()-s.getV0()),FilmUv.UNIT);
            }
            return slot(new Layer(id,hit.name));
        };
    }
}
