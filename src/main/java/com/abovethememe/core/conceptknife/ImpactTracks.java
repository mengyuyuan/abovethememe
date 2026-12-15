package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.BlockMechanicManager.BlockSeverSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Each track remembers its own tool. Only paper in transit needs a single-use ticket. */
record ImpactTracks(UUID sound,UUID ring) {
    static final int SOUND=1, RING=2, BOTH=3;
    static final ImpactTracks NONE=new ImpactTracks(null,null);

    int mask() { return (sound==null ? 0 : SOUND)|(ring==null ? 0 : RING); }
    ImpactTracks select(int mask) {
        return new ImpactTracks((mask&SOUND)==0 ? null : sound,(mask&RING)==0 ? null : ring);
    }
    ImpactTracks plus(ImpactTracks other) {
        return new ImpactTracks(sound==null ? other.sound : sound,ring==null ? other.ring : ring);
    }
    boolean belongsTo(UUID id) {
        return id!=null && (sound==null || sound.equals(id)) && (ring==null || ring.equals(id));
    }
    CompoundTag save() {
        var data=new CompoundTag();
        if (sound!=null) data.putUUID("sound",sound);
        if (ring!=null) data.putUUID("ring",ring);
        return data;
    }
    static ImpactTracks read(CompoundTag data) {
        return new ImpactTracks(data.hasUUID("sound") ? data.getUUID("sound") : null,
                data.hasUUID("ring") ? data.getUUID("ring") : null);
    }

    static final class Ledger {
        private final Map<UUID,ImpactTracks> pending=new HashMap<>();
        private final Runnable dirty;
        Ledger(Runnable dirty) { this.dirty=dirty; }
        ImpactTracks get(UUID key) { return pending.getOrDefault(key,NONE); }
        ItemStack issue(ImpactTracks tracks) {
            UUID key=UUID.randomUUID();
            pending.put(key,tracks);
            dirty.run();
            return WaveCues.sheet(key,tracks.mask());
        }
        void retire(UUID key) {
            pending.remove(key);
            dirty.run();
        }
        void save(CompoundTag tag) {
            if (pending.isEmpty()) return;
            var list=new ListTag();
            pending.forEach((id,t)->{
                var row=t.save();
                row.putUUID("ticket",id);
                list.add(row);
            });
            tag.put("wavePapers",list);
        }
        void load(CompoundTag tag) {
            var list=tag.getList("wavePapers",Tag.TAG_COMPOUND);
            for (int i=0;i<list.size();i++) {
                var row=list.getCompound(i);
                var t=read(row);
                if (row.hasUUID("ticket") && t.mask()!=0) pending.put(row.getUUID("ticket"),t);
            }
        }
    }

    static final class Sites {
        private final Map<Long,ImpactTracks> mounts=new HashMap<>();
        boolean empty() { return mounts.isEmpty(); }
        void shift(BlockPos from,BlockPos to) { PistonTransit.shift(mounts,from,to); }
        ImpactTracks at(BlockPos pos) { return mounts.getOrDefault(pos.asLong(),NONE); }
        void set(ServerLevel level,BlockPos pos,ImpactTracks t) {
            if (t.mask()==0) mounts.remove(pos.asLong());
            else mounts.put(pos.asLong(),t);
            BlockSeverSavedData.get(level).setDirty();
        }
        void removed(ServerLevel level,BlockPos pos) {
            var t=mounts.remove(pos.asLong());
            if (t==null) return;
            BlockSeverSavedData.get(level).setDirty();
            Block.popResource(level,pos,ActionRoutes.book(level).cues.issue(t));
        }
        void save(CompoundTag tag) {
            if (empty()) return;
            var list=new ListTag();
            mounts.forEach((pos,t)->{
                var row=t.save();
                row.putLong("pos",pos);
                list.add(row);
            });
            tag.put("waveSites",list);
        }
        void load(CompoundTag tag) {
            var list=tag.getList("waveSites",Tag.TAG_COMPOUND);
            for (int i=0;i<list.size();i++) {
                var row=list.getCompound(i);
                var t=read(row);
                if (row.contains("pos",Tag.TAG_LONG) && t.mask()!=0) mounts.put(row.getLong("pos"),t);
            }
        }
    }
}
