package com.abovethememe.photo;

import com.abovethememe.client.slice.PaperPlayer;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.entity.player.PlayerModelPart;
import java.nio.ByteBuffer;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import static org.lwjgl.opengl.GL11.*;

/** Read only an already bound player skin. Never take a URL or a texture path from a packet. */
final class SkinExposure {
    static int flags(AbstractClientPlayer player) {
        int flags=PaperPlayer.slim(player)?128:0;
        for (var part:PlayerModelPart.values()) if (player.isModelPartShown(part)) flags|=part.getMask();
        return flags;
    }
    static byte[] capture(AbstractClientPlayer player) {
        return read(PaperPlayer.surface(player),flags(player),false);
    }
    static FilmArt.Ink layer(ResourceLocation id) {
        byte[] bytes=read(id,0,true);
        if (bytes==null) return null;
        int width=FilmArt.layerWidth(bytes);
        if (width==0) return null;
        var colors=new int[(bytes.length-1)/4];
        ByteBuffer.wrap(bytes,1,bytes.length-1).asIntBuffer().get(colors);
        return new FilmArt.Ink(width,colors.length/width,colors);
    }
    private static byte[] read(ResourceLocation id,int flags,boolean back) {
        if (id==null) return null;
        var tex=Minecraft.getInstance().getTextureManager().getTexture(id,null);
        if (tex==null) {
            // A first-person player may never have drawn the packaged skin.
            var source=Minecraft.getInstance().getResourceManager().getResource(id);
            if (source.isEmpty()) return null;
            try (var stream=source.get().open();var image=NativeImage.read(stream)) {
                return pixels(image,flags,back);
            } catch (java.io.IOException ignored) { return null; }
        }
        if (tex instanceof TextureAtlas) return null;
        if (tex instanceof DynamicTexture dyn && dyn.getPixels()!=null) return pixels(dyn.getPixels(),flags,back);
        // HttpTexture and skin loaders can release their CPU image as soon as the upload is complete.
        int old=glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            glBindTexture(GL_TEXTURE_2D,tex.getId());
            int side=glGetTexLevelParameteri(GL_TEXTURE_2D,0,GL_TEXTURE_WIDTH);
            int height=glGetTexLevelParameteri(GL_TEXTURE_2D,0,GL_TEXTURE_HEIGHT);
            if (side<32 || side>2048 || height<=0 || height>2048) return null;
            try (var image=new NativeImage(side,height,false)) {
                image.downloadTexture(0,false);
                return pixels(image,flags,back);
            }
        } finally { glBindTexture(GL_TEXTURE_2D,old); }
    }
    static byte[] pixels(NativeImage image,int flags) {
        return pixels(image,flags,false);
    }
    private static byte[] pixels(NativeImage image,int flags,boolean back) {
        int side=image.getWidth(),height=image.getHeight();
        if (side<32 || side>2048 || height!=side && height*2!=side) return null;
        int size=side>=256?256:side>=128?128:64;
        int rows=height==side?size:size/2;
        var result=ByteBuffer.allocate(1+size*(back?rows:size)*4);
        result.put((byte)flags);
        for (int y=0;y<rows;y++) for (int x=0;x<size;x++)
            result.putInt(image.getPixelRGBA(x*side/size,y*height/rows));
        if (!back && rows<size) {
            // Legacy 2:1 skins have only one arm and one leg. Reflect the six UV islands,
            // swapping the inner and outer faces while leaving the second layer empty.
            for (int i=0;i<2;i++) {
                int src=i*40,dst=16+i*16;
                mirror(result,size,src+4,16,dst+4,48,4);
                mirror(result,size,src+8,16,dst+8,48,4);
                for (int face=0;face<4;face++)
                    mirror(result,size,src+4*face,20,dst+4*(face==3?3:2-face),52,12);
            }
        }
        return result.array();
    }
    private static void mirror(ByteBuffer image,int size,int sx,int sy,int tx,int ty,int h) {
        int scale=size/64;
        for (int y=0;y<h*scale;y++) for (int x=0;x<4*scale;x++) {
            int source=(sy*scale+y)*size+(sx+4)*scale-1-x;
            int target=(ty*scale+y)*size+tx*scale+x;
            System.arraycopy(image.array(),1+source*4,image.array(),1+target*4,4);
        }
    }

    // Keep a bounded, local change log. A texture is read on change, never by a file
    // name from the server. A camera request can expose only the subject standing here.
    private record Channel(UUID who,int part) {}
    private record Snap(long tick,String key,byte[] bytes) {}
    private static final class Track {
        final NavigableMap<Long,Snap> changes=new TreeMap<>();
        ResourceLocation id;
        java.lang.ref.WeakReference<Object> object;
        long checked,last;
        int mask=-1;
        boolean retry;
    }
    // Shared across the subjects and layers of one shutter. Repeated outfits cost only a timestamp.
    static final class Budget {
        final Set<String> sent=new HashSet<>();
        int used,changes;
    }
    private static final class Feed {
        final UUID token;
        final Budget budget;
        final Channel channel;
        final long taken,end;
        final String base;
        long cursor;
        boolean initial=true;
        String prior="";
        Feed(CompoundTag ask,Channel ch,String base,Budget budget) {
            this.budget=budget;
            token=ask.getUUID("Id");
            channel=ch;
            taken=ask.getLong("Taken");
            cursor=taken-ask.getInt("Before");
            end=taken+ask.getInt("After");
            this.base=base;
        }
    }
    private static final Map<Channel,Track> history=new LinkedHashMap<>(16,.75f,true);
    private static final Deque<Feed> feeds=new ArrayDeque<>();
    private static final Deque<CompoundTag> parts=new ArrayDeque<>();
    private static final int LIMIT=6<<20;
    private static int used;
    private static long lastFlush=Long.MIN_VALUE;

    static void clear() {
        history.clear();feeds.clear();parts.clear();used=0;lastFlush=Long.MIN_VALUE;
    }
    private static void trim(Track track,long before) {
        while (track.changes.size()>1 && track.changes.higherKey(track.changes.firstKey())<=before)
            used-=track.changes.pollFirstEntry().getValue().bytes.length+192;
    }
    static void observe(AbstractClientPlayer p,long now) {
        for (int part=0;part<3;part++) try {
            var ch=new Channel(p.getUUID(),part);
            var id=part==0?PaperPlayer.surface(p):part==1?PaperPlayer.cloak(p):PaperPlayer.elytra(p);
            if (id==null && !history.containsKey(ch)) continue;
            var track=history.computeIfAbsent(ch,k->new Track());
            track.last=now;
            int mask=part==0?flags(p):0;
            var tex=id==null?null:Minecraft.getInstance().getTextureManager().getTexture(id,null);
            boolean same=Objects.equals(id,track.id) && track.mask==mask && track.object!=null && track.object.get()==tex;
            if (same && (id==null || now-track.checked<(track.retry?20:tex instanceof DynamicTexture?4:200))) continue;
            track.checked=now;track.mask=mask;track.id=id;
            if (!same) track.object=new java.lang.ref.WeakReference<>(tex);
            track.retry=true;
            byte[] bytes=id==null?new byte[0]:read(id,mask,part!=0);
            if (bytes==null) continue;
            track.retry=false;
            if (!track.changes.isEmpty() && Arrays.equals(track.changes.lastEntry().getValue().bytes,bytes)) continue;
            String key=bytes.length==0?"":(part==0?"s/":"c/")+AvatarData.hash(bytes);
            var previous=track.changes.put(now,new Snap(now,key,bytes));
            used+=bytes.length+192;
            if (previous!=null) used-=previous.bytes.length+192;
            trim(track,now-Math.max(1,com.abovethememe.config.ServerConfig.PHOTO_MAX_BEFORE.get())*1200L);
            while (history.size()>192 || used>LIMIT) {
                var first=history.entrySet().iterator().next();
                var entries=first.getValue().changes;
                if (!entries.isEmpty()) used-=entries.pollFirstEntry().getValue().bytes.length+192;
                if (entries.isEmpty()) history.remove(first.getKey());
            }
        } catch (RuntimeException | LinkageError ignored) { /* a private layer cannot hide the others */ }
    }
    static void watch(CompoundTag ask,AbstractClientPlayer player,byte[] body,boolean reuse,Budget budget) {
        long now=player.level().getGameTime();
        long taken=ask.getLong("Taken");
        if (!ask.contains("Taken") || taken<now-240 || taken>now+240 ||
                ask.getInt("Before")<0 || ask.getInt("After")<0 ||
                ask.getInt("Before")>com.abovethememe.config.ServerConfig.PHOTO_MAX_BEFORE.get()*1200 ||
                ask.getInt("After")>com.abovethememe.config.ServerConfig.PHOTO_MAX_AFTER.get()*1200) return;
        observe(player,now);
        for (int part=0;part<3 && feeds.size()<FilmArt.COUNT*3;part++) {
            var ch=new Channel(player.getUUID(),part);
            String base=part==0 && !reuse && body!=null?"s/"+AvatarData.hash(body):"";
            feeds.addLast(new Feed(ask,ch,base,budget));
        }
    }
    private static void offer(Feed feed,Snap snap,long tick) {
        feed.cursor=tick+1;
        if (feed.prior.equals(snap.key)) return;
        boolean initial=feed.prior.isEmpty();
        String key=snap.key;
        if (feed.channel.part==0 && key.equals(feed.base)) {
            if (initial) { feed.prior=snap.key;return; } // baseline already travels with the shutter
            key="s/"+feed.channel.who;
        }
        var budget=feed.budget;
        boolean fresh=key.length()==66 && !budget.sent.contains(key);
        if (fresh && (budget.sent.size()>=FilmArt.COUNT || budget.used+snap.bytes.length>FilmArt.TOTAL)) return;
        feed.prior=snap.key;
        budget.changes++;
        var row=new CompoundTag();
        row.putUUID("Id",feed.token);
        row.putUUID("Who",feed.channel.who);
        row.putInt("Layer",feed.channel.part);
        row.putString("Style",key);
        row.putInt("T",(int)(tick-feed.taken));
        if (fresh) {
            budget.sent.add(key);
            budget.used+=snap.bytes.length;
            FilmLink.split(feed.token,key,snap.bytes,chunk->{
                chunk.merge(row);
                parts.addLast(chunk);
            });
        } else parts.addLast(row);
    }
    static void tick() {
        var mc=Minecraft.getInstance();
        if (mc.level==null || mc.player==null || mc.isPaused()) return;
        long now=mc.level.getGameTime();
        if (lastFlush==now) return;
        lastFlush=now;
        if (now%100==0) {
            long before=now-Math.max(1,com.abovethememe.config.ServerConfig.PHOTO_MAX_BEFORE.get())*1200L;
            history.values().removeIf(track->{
                trim(track,before);
                if (track.last>=before) return false;
                for (var snap:track.changes.values()) used-=snap.bytes.length+192;
                return true;
            });
        }
        int count=feeds.size();
        while (count-->0 && parts.isEmpty()) {
            var f=feeds.removeFirst();
            if (now>f.end+1200 || f.cursor>f.end || f.budget.changes>=SkinTrack.MAX) continue;
            var track=history.get(f.channel);
            var prior=track==null || !f.initial?null:track.changes.floorEntry(f.cursor);
            var next=track==null?null:track.changes.ceilingEntry(f.cursor);
            if (prior!=null) offer(f,prior.getValue(),f.cursor);
            else if (next!=null && next.getKey()<=f.end) offer(f,next.getValue(),next.getKey());
            // A first-person texture can finish loading just after a still exposure.
            else if (f.initial && next!=null && next.getKey()<=f.end+20) offer(f,next.getValue(),f.end);
            else if (now>f.end+(f.initial?20:3)) continue;
            if (prior!=null || next!=null) f.initial=false;
            feeds.addLast(f);
        }
        if (!parts.isEmpty()) Viewer.send("filmSkin",parts.removeFirst());
    }
}
