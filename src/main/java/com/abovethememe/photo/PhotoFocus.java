package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** One lens per visitor. The shared playhead only moves on an explicit timeline command.
 * Requests identify a recorded actor, never a client-supplied position or chunk. */
final class PhotoFocus {
    private static final TicketType<UUID> LENS=TicketType.create("abovethememe:photo_view",Comparator.<UUID>naturalOrder(),60);
    private static final class Lens {
        final UUID key;
        final Set<Long> columns=new HashSet<>(), extra=new HashSet<>();
        final Set<BlockPos> changes=new HashSet<>();
        Vec3 last;
        long refresh,check;
        int recorded;
        ChunkPos area,body;
        Lens(UUID key) { this.key=key; }
    }
    private final Map<UUID,Lens> viewers=new HashMap<>();
    private PhotoCast index;
    PhotoCast cast(Photo f) {
        if (index==null || !index.current(f)) index=new PhotoCast(f);
        return index;
    }
    // Only build the cast on an explicit request. The preferred animal is the one
    // at the shutter centre, even if another animal is nearer at the current time.
    void markFirst(Photo f,ServerPlayer player,CompoundTag card) {
        var lens=viewers.get(player.getUUID());
        var roles=cast(f).byId;
        PhotoCast.Role subject=lens==null?null:roles.get(lens.key);
        if (subject==null) subject=roles.values().stream().filter(r->f.subjects.contains(r.id))
                .min(Comparator.comparingDouble((PhotoCast.Role r)->r.place.distSqr(f.center))
                        .thenComparing(r->r.id)).orElse(null);
        if (subject!=null) {
            card.putUUID("FirstSubject",subject.id);
            card.putInt("FirstTime",subject.ranges.firstKey());
        }
    }
    void request(Photos m,Photo f,ServerPlayer p,String op,CompoundTag n) {
        if (op.equals("unfocus")) { stop(f,p); return; }
        if (p.getPersistentData().getBoolean(Photos.LOST)) return;
        UUID key=n.hasUUID("Subject")?n.getUUID("Subject"):null;
        var actors=cast(f);
        if (op.equals("cast")) {
            PhotoActions.send(p,"cast",actors.page(f,n.getInt("Page"),key));
            return;
        }
        var role=actors.byId.get(key);
        if (role==null) { Photos.message(p,"这段相片里已没有这个身影"); return; }
        int step=n.getInt("Part");
        if (n.contains("Moment")) {
            int at=n.getInt("Moment");
            if (!role.visible(at) || PhotoReel.gap(f,at) || f.cues.getOrDefault(at,List.of()).stream().noneMatch(row->
                    PhotoJournal.journey(row) && row.hasUUID("Actor") && row.getUUID("Actor").equals(key) &&
                    row.getInt("Take")==n.getInt("Take") && row.getInt("Age")==0)) return;
            f.playing=false;
            f.seekSerial++;
            m.seek(f,at);
        } else if (step!=0 || n.getBoolean("First")) {
            Integer target=n.getBoolean("First")?role.ranges.firstKey():
                    step<0?role.previous(f.time):role.next(f.time);
            if (target==null) return;
            f.playing=false;
            f.seekSerial++;
            m.seek(f,target);
        }
        var lens=viewers.get(p.getUUID());
        if (lens==null || !lens.key.equals(key)) {
            stop(f,p);
            viewers.put(p.getUUID(),new Lens(key));
        }
        var reply=new CompoundTag();
        reply.putUUID("Id",f.id);
        role.write(reply,f);
        reply.putBoolean("Eyes",n.getBoolean("Eyes"));
        PhotoActions.send(p,"focus",reply);
        m.sync(p,f);
    }

    void stop(Photo f,ServerPlayer p) {
        Lens lens=viewers.remove(p.getUUID());
        if (lens==null) return;
        ServerLevel sl=p.getServer().getLevel(Photos.STUDIO);
        if (sl!=null) for (long k:lens.columns) sl.getChunkSource().removeRegionTicket(LENS,world(f,k),0,p.getUUID());
        if (p.level()==sl && !lens.extra.isEmpty()) area(p,f,Set.of(),Set.of());
    }
    private static ChunkPos world(Photo f,long key) {
        return new ChunkPos(ChunkPos.getX(key)+(f.dx>>4),ChunkPos.getZ(key)+(f.dz>>4));
    }
    void keep(Photo f,ServerLevel sl,Set<Long> keep) {
        for (var id:List.copyOf(viewers.keySet())) {
            var p=sl.getServer().getPlayerList().getPlayer(id);
            if (p==null) {
                for (long k:viewers.remove(id).columns) sl.getChunkSource().removeRegionTicket(LENS,world(f,k),0,id);
            } else if (p.level()!=sl || Photos.current.inside(p)!=f) stop(f,p);
            else keep.addAll(viewers.get(id).columns);
        }
    }
    void changed(BlockPos pos) {
        if (viewers.isEmpty()) return;
        for (var v:viewers.values()) if (v.extra.contains(ChunkPos.asLong(pos))) v.changes.add(pos.immutable());
    }

    // Use the same visible pose list as the renderer. A gap freezes the last valid lens,
    // including its terrain. No entity search, footstep reconstruction or live-player fallback.
    Vec3 aim(ServerPlayer p,Photo f,ListTag poses,CompoundTag clock) {
        var lens=viewers.get(p.getUUID());
        if (lens==null) return p.getEyePosition();
        if (clock.getBoolean("Lost") || f.suppressed>Photos.current.now()) {
            stop(f,p);
            return p.getEyePosition();
        }
        clock.putUUID("Focus",lens.key);
        for (var raw:poses) {
            var r=(CompoundTag)raw;
            if (!r.hasUUID("Key") || !lens.key.equals(r.getUUID("Key")) || !r.contains("T")) continue;
            var eye=new Vec3(r.getDouble("X"),r.getDouble("Y")+r.getFloat("Eye"),r.getDouble("Z"));
            if (Double.isFinite(eye.x+eye.y+eye.z) && f.contains(BlockPos.containing(eye))) {
                lens.last=eye;
                clock.putBoolean("InFrame",true);
            }
            break;
        }
        if (lens.last==null) return p.getEyePosition();
        load(p,f,lens);
        return lens.last;
    }

    private static void area(ServerPlayer p,Photo f,Set<Long> extra,Set<Long> added) {
        var msg=new CompoundTag();
        msg.putUUID("Id",f.id);
        msg.putLongArray("Keep",extra.stream().mapToLong(Long::longValue).toArray());
        msg.putLongArray("Incoming",added.stream().mapToLong(Long::longValue).toArray());
        PhotoActions.send(p,"focusArea",msg);
    }
    private static void load(ServerPlayer p,Photo f,Lens lens) {
        var sl=p.serverLevel();
        var source=sl.getChunkSource();
        var center=new ChunkPos(f.toSource(BlockPos.containing(lens.last)));
        long now=sl.getGameTime();
        if (center.equals(lens.area) && p.chunkPosition().equals(lens.body) &&
                lens.recorded==f.terrain.size() && now<lens.check) {
            flush(p,sl,lens);
            return;
        }
        lens.check=now+10;
        lens.recorded=f.terrain.size();
        lens.area=center;
        lens.body=p.chunkPosition();
        boolean renew=now>=lens.refresh;
        if (renew) lens.refresh=now+20;
        Set<Long> keep=new HashSet<>(),extra=new LinkedHashSet<>();
        for (int radius=0;radius<=2;radius++) for (int x=-radius;x<=radius;x++) for (int z=-radius;z<=radius;z++) {
            if (Math.max(Math.abs(x),Math.abs(z))!=radius) continue;
            long k=ChunkPos.asLong(center.x+x,center.z+z);
            if (!f.terrain.containsKey(k)) continue;
            keep.add(k);
            var cp=world(f,k);
            if (lens.columns.add(k) || renew) source.addRegionTicket(LENS,cp,0,p.getUUID());
            Scene.load(f,sl,k);
            if (!source.chunkMap.getPlayers(cp,false).contains(p)) extra.add(cp.toLong());
        }
        lens.columns.removeIf(k->{
            if (keep.contains(k)) return false;
            source.removeRegionTicket(LENS,world(f,k),0,p.getUUID());
            return true;
        });
        if (!extra.equals(lens.extra)) {
            var added=new LinkedHashSet<>(extra);
            added.removeAll(lens.extra);
            area(p,f,extra,added);
            lens.extra.clear(); lens.extra.addAll(extra);
            for (long k:added) {
                var cp=new ChunkPos(k);
                var c=sl.getChunk(cp.x,cp.z);
                p.connection.send(new ClientboundLevelChunkWithLightPacket(c,source.getLightEngine(),null,null));
            }
        }
        flush(p,sl,lens);
    }
    private static void flush(ServerPlayer p,ServerLevel sl,Lens lens) {
        for (var at:lens.changes) if (lens.extra.contains(ChunkPos.asLong(at))) {
            p.connection.send(new ClientboundBlockUpdatePacket(sl,at));
            var be=sl.getBlockEntity(at);
            if (be!=null) {
                var update=be.getUpdatePacket();
                if (update!=null) p.connection.send(update);
            }
        }
        lens.changes.clear();
    }
}
