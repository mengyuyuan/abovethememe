package com.abovethememe.photo;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.*;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.LevelChunk;

/** A small separate set of columns for a detached camera. Never move the client's
 * normal chunk cache, evict the visitor's chunk, or keep a second level ticking. */
public final class PhotoWindow {
    private static volatile ClientChunkCache owner;
    private static final Map<Long,LevelChunk> extra=new ConcurrentHashMap<>();
    private static final Set<Long> incoming=new HashSet<>();
    private static boolean dirty;
    static void flush() {
        if (!dirty) return;
        dirty=false;
        var level=Minecraft.getInstance().level;
        PhotoRenderColumns.update(level!=null && owner==level.getChunkSource()?level:null,extra.keySet());
    }
    public static LevelChunk get(ClientChunkCache cache,int x,int z) {
        return owner==cache?extra.get(ChunkPos.asLong(x,z)):null;
    }
    public static LevelChunk accept(ClientChunkCache cache,int x,int z,FriendlyByteBuf buf,CompoundTag data,
            Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> blocks) {
        if (owner!=cache || !incoming.remove(ChunkPos.asLong(x,z))) return null;
        var level=Minecraft.getInstance().level;
        if (level==null || level.getChunkSource()!=cache || level.dimension()!=Photos.STUDIO) return null;
        var pos=new ChunkPos(x,z);
        var chunk=new LevelChunk(level,pos);
        chunk.replaceWithPacketData(buf,data,blocks);
        extra.put(pos.toLong(),chunk);
        level.onChunkLoaded(pos);
        dirty=true;
        return chunk;
    }
    static void update(CompoundTag tag) {
        var level=Minecraft.getInstance().level;
        if (level==null || level.dimension()!=Photos.STUDIO) { clear(); return; }
        var cache=level.getChunkSource();
        if (cache!=owner) clear();
        owner=cache;
        Set<Long> keep=new HashSet<>();
        for (long k:tag.getLongArray("Keep")) keep.add(k);
        incoming.retainAll(keep);
        for (long k:tag.getLongArray("Incoming")) if (keep.contains(k)) incoming.add(k);
        for (long k:extra.keySet()) if (!keep.contains(k)) release(level,k);
        if (keep.isEmpty()) {
            flush();
            owner=null;
        }
    }
    static void clear() {
        var level=Minecraft.getInstance().level;
        if (level!=null && owner==level.getChunkSource()) for (long k:extra.keySet()) release(level,k);
        if (owner!=null) {
            dirty=true;
            flush();
        }
        owner=null;
        incoming.clear();
        extra.clear();
    }
    private static void release(ClientLevel level,long key) {
        var chunk=extra.remove(key);
        if (chunk==null) return;
        dirty=true;
        var cp=chunk.getPos();
        if (level.getChunkSource().getChunk(cp.x,cp.z,false)!=null) {
            chunk.clearAllBlockEntities();
            return;
        }
        level.unload(chunk);
        level.queueLightUpdate(()->{
            if (level.getChunkSource().getChunk(cp.x,cp.z,false)!=null) return;
            var engine=level.getLightEngine();
            engine.setLightEnabled(cp,false);
            for (int i=engine.getMinLightSection();i<engine.getMaxLightSection();i++) {
                var section=SectionPos.of(cp,i);
                engine.queueSectionData(LightLayer.BLOCK,section,null);
                engine.queueSectionData(LightLayer.SKY,section,null);
            }
            for (int i=level.getMinSection();i<level.getMaxSection();i++)
                engine.updateSectionStatus(SectionPos.of(cp,i),true);
        });
    }
}
