package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.phys.Vec3;

/** The aperture is visual only. No blocks, commands or inventories are placed at the exit. */
final class PhotoEdge {
    private final Map<UUID,Long> raised=new HashMap<>();
    private final Map<UUID,Long> pushing=new HashMap<>();
    private final Map<UUID,Integer> effort=new HashMap<>();
    private long dent=-100;
    private Vec3 foot;

    void place(Photo f,ServerLevel sl) {
        if (foot!=null) return;
        var lens=PhotoLens.from(f);
        Vec3 center=Vec3.atBottomCenterOf(f.toWorld(f.center));
        Vec3 back=lens.eye().subtract(center).multiply(1,0,1).normalize();
        if (back.lengthSqr()<.1) back=Vec3.directionFromRotation(0,lens.yaw()).scale(-1);
        // Prefer the space behind the lens, keeping the subject in front of the visitor.
        for (int dist=7;dist>=0;dist--) {
            Vec3 pos=dist==7?lens.eye().add(Vec3.directionFromRotation(0,lens.yaw()).scale(-2)).add(0,-1.62,0)
                    :center.add(back.scale(dist));
            if (dist==7 && lens.eye().distanceToSqr(center)>144) continue;
            if (!f.contains(BlockPos.containing(pos))) continue;
            for (int dy:new int[]{0,1,-1,2,-2}) {
                var at=BlockPos.containing(pos).above(dy);
                if (!sl.getBlockState(at).getCollisionShape(sl,at).isEmpty() ||
                        !sl.getBlockState(at.above()).getCollisionShape(sl,at.above()).isEmpty()) continue;
                if (sl.getBlockState(at.below()).isAir()) continue;
                foot=Vec3.atBottomCenterOf(at);
                return;
            }
        }
        foot=center;
    }
    void raise(ServerPlayer p,boolean open,long now) {
        if (open) raised.put(p.getUUID(),now+26);
        else raised.remove(p.getUUID());
    }
    private boolean held(Photos m,Photo f) {
        raised.entrySet().removeIf(e -> {
            var p=m.server.getPlayerList().getPlayer(e.getKey());
            return e.getValue()<m.now() || p==null || p.level()==m.studio() ||
                    (!f.id.equals(PhotoCatalog.id(p.getMainHandItem())) && !f.id.equals(PhotoCatalog.id(p.getOffhandItem())));
        });
        return !raised.isEmpty();
    }
    private boolean near(ServerPlayer p) {
        return foot!=null && !p.getPersistentData().getBoolean(Photos.LOST) &&
                Math.abs(p.getY()-foot.y)<2.3 && p.position().subtract(foot).horizontalDistanceSqr()<3.24;
    }
    void action(Photos m,Photo f,ServerPlayer p,boolean knock) {
        if (!near(p)) return;
        if (knock) {
            if (m.now()-dent<3) return;
            dent=m.now();
            var outside=m.exits.current(f.id);
            if (outside!=null)
                outside.level().playSound(null,BlockPos.containing(outside.pos()),SoundEvents.WOODEN_TRAPDOOR_CLOSE,SoundSource.BLOCKS,.42f,.58f);
            p.level().playSound(null,p.blockPosition(),SoundEvents.BOOK_PAGE_TURN,SoundSource.PLAYERS,.64f,.7f);
        } else {
            pushing.put(p.getUUID(),m.now()+6);
        }
    }
    void clear(ServerPlayer p) {
        var id=p.getUUID();
        effort.remove(id);
        pushing.remove(id);
        raised.remove(id);
    }
    boolean step(Photos m,Photo f,ServerPlayer p) {
        var id=p.getUUID();
        if (!near(p) || pushing.getOrDefault(id,-1L)<m.now()) {
            effort.remove(id);
            return false;
        }
        int progress=effort.merge(id,1,Integer::sum);
        if (progress>=120 || held(m,f) || !p.getPersistentData().getBoolean("OobTaken")) {
            m.leave(p,f);
            return p.level()!=m.studio();
        }
        return false;
    }
    void write(Photos m,Photo f,ServerPlayer p,CompoundTag tag) {
        if (foot!=null && p.level()==m.studio()) {
            tag.putDouble("EdgeX",foot.x);
            tag.putDouble("EdgeY",foot.y);
            tag.putDouble("EdgeZ",foot.z);
            tag.putFloat("EdgeYaw",f.data.getFloat("Yaw"));
            tag.putBoolean("Near",near(p));
            boolean looking=held(m,f);
            tag.putBoolean("Open",looking || !p.getPersistentData().getBoolean("OobTaken"));
            if (looking) {
                ServerPlayer watcher=null;
                long best=Long.MIN_VALUE;
                for (var e:raised.entrySet()) {
                    var other=m.server.getPlayerList().getPlayer(e.getKey());
                    if (other==null || !other.isAlive() || other.isSpectator() || other.isInvisibleTo(p)) continue;
                    if (watcher==null || e.getValue()>best) { watcher=other; best=e.getValue(); }
                }
                if (watcher!=null) {
                    tag.putUUID("Peeking",watcher.getUUID());
                    tag.putFloat("PeekPitch",watcher.getXRot());
                }
            }
            tag.putInt("Push",effort.getOrDefault(p.getUUID(),0));
        } else {
            int progress=0;
            for (int n:effort.values()) progress=Math.max(n,progress);
            tag.putInt("Push",progress);
        }
        imprint(m,f,tag);
    }
    void imprint(Photos m,Photo f,CompoundTag tag) {
        f.surface.write(m,f,tag);
        tag.putInt("Dent",(int)Math.max(0,12-(m.now()-dent)));
    }
}
