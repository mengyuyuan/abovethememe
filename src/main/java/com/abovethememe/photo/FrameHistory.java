package com.abovethememe.photo;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.entity.ImpostorEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import java.util.*;

/** Short rolling history, pruned by server time. Camera tracks are samples, never AI tasks. */
public final class FrameHistory {
    record Record(long tick,long chunk,boolean actor,CompoundTag body) {}
    record Step(long tick,long chunk) {}
    final Deque<Record> history=new ArrayDeque<>();
    final Map<UUID,Deque<Step>> trails=new HashMap<>();
    private final Map<BlockPos,CompoundTag> watching=new HashMap<>();
    private final List<Record> pending=new ArrayList<>();
    int age;
    long now;

    public static void change(LevelChunk chunk,BlockPos pos,BlockState state) {
        if (!(chunk.getLevel() instanceof ServerLevel sl) || !sl.getServer().isSameThread()) return;
        Photos manager=Photos.current;
        if (manager==null || manager.server!=sl.getServer()) return;
        if (sl.dimension()==Photos.STUDIO) {
            manager.edit(pos);
            return;
        }
        if (!manager.memory.mounts.isEmpty() && !state.is(chunk.getBlockState(pos).getBlock())) PhotoMounts.forget(sl,pos);
        if (sl.dimension()!=Level.OVERWORLD || !sl.isPositionEntityTicking(pos)) return;
        BlockState before=chunk.getBlockState(pos);
        if (before==state) return;
        CompoundTag event=new CompoundTag();
        event.putLong("Pos",pos.asLong());
        event.put("From",NbtUtils.writeBlockState(before));
        event.put("To",NbtUtils.writeBlockState(state));
        if (before.hasBlockEntity()) {
            BlockEntity be=chunk.getBlockEntities().get(pos);
            if (be!=null) event.put("Prev",PhotoPort.save(be));
        }
        manager.history.pending.add(new Record(sl.getGameTime(),chunk.getPos().toLong(),false,event));
    }

    void watch(ServerLevel level,BlockPos pos) {
        if (level.dimension()!=Level.OVERWORLD) return;
        var be=level.getBlockEntity(pos);
        if (be instanceof net.minecraft.world.Container) watching.putIfAbsent(pos.immutable(),PhotoPort.save(be));
    }

    static CompoundTag describe(LivingEntity e,UUID skin,String name) {
        CompoundTag f=new CompoundTag();
        f.putUUID("Key",e.getUUID());
        f.putUUID("Skin",skin==null?e.getUUID():skin);
        f.putString("Name",name);
        f.putDouble("X",e.getX()); f.putDouble("Y",e.getY()); f.putDouble("Z",e.getZ());
        f.putFloat("Yaw",e.getYHeadRot()); f.putFloat("Pitch",e.getXRot()); f.putFloat("Body",e.yBodyRot);
        f.putBoolean("Crouch",e.isShiftKeyDown());
        f.putBoolean("Swing",e.swinging);
        f.putString("Hand",BuiltInRegistries.ITEM.getKey(e.getMainHandItem().getItem()).toString());
        f.putFloat("SwingProgress",e.attackAnim);
        f.putFloat("Stride",e.walkAnimation.position());
        f.putFloat("Pace",e.walkAnimation.speed());
        f.putBoolean("Riding",e.isPassenger());
        f.putBoolean("Sprint",e.isSprinting());
        f.putBoolean("Swim",e.isSwimming());
        f.putBoolean("Flying",e.isFallFlying());
        f.putBoolean("Using",e.isUsingItem());
        f.putInt("Death",e.deathTime);
        for (var slot:EquipmentSlot.values()) {
            if (slot==EquipmentSlot.MAINHAND || e.getItemBySlot(slot).isEmpty()) continue;
            f.putString("Wear"+slot.name(),BuiltInRegistries.ITEM.getKey(e.getItemBySlot(slot).getItem()).toString());
        }
        return f;
    }
    private void sample(ServerLevel sl,LivingEntity e,UUID skin,String name) {
        pending.add(new Record(now,e.chunkPosition().toLong(),true,describe(e,skin,name)));
    }

    void footstep(UUID id,long tick,long key) {
        var trail=trails.computeIfAbsent(id,k->new ArrayDeque<>());
        if (!trail.isEmpty() && trail.getLast().chunk==key) trail.removeLast();
        trail.addLast(new Step(tick,key));
    }

    void tick(ServerLevel sl,Collection<Photo> developing) {
        now=sl.getGameTime();
        int window=ServerConfig.PHOTO_MAX_BEFORE.get()*1200;
        age=Math.min(window,age+1);
        if (now%2==0) {
            for (ServerPlayer p:sl.players()) sample(sl,p,p.getUUID(),p.getGameProfile().getName());
            for (var entry:watching.entrySet()) {
                BlockPos pos=entry.getKey();
                if (!sl.hasChunkAt(pos)) continue;
                var be=sl.getBlockEntity(pos);
                if (be==null) continue;
                CompoundTag current=PhotoPort.save(be);
                if (current.equals(entry.getValue())) continue;
                CompoundTag event=new CompoundTag();
                event.putLong("Pos",pos.asLong());
                event.put("Prev",entry.setValue(current));
                event.put("Next",current);
                pending.add(new Record(now,ChunkPos.asLong(pos),false,event));
            }
            if (now%100==0) watching.keySet().removeIf(pos -> !sl.hasChunkAt(pos) ||
                    sl.getNearestPlayer(pos.getX(),pos.getY(),pos.getZ(),12,false)==null);
        }
        if (now%2==0) {
            for (Entity e:sl.getAllEntities()) {
                if (!(e instanceof LivingEntity) || !e.isAlive()) continue;
                if (e instanceof ImpostorEntity imp && imp.isPlayerDisguise() && !imp.isExposed())
                    sample(sl,imp,imp.getMimicProfileUuid(),imp.getMimicName());
                footstep(e.getUUID(),now,e.chunkPosition().toLong());
            }
        }
        for (Photo f:developing) {
            f.end++;
            for (UUID id:f.subjects) {
                var e=sl.getEntity(id);
                if (e!=null && !f.terrain.containsKey(e.chunkPosition().toLong())) {
                    long key=e.chunkPosition().toLong();
                    Scene.add(f,sl,key);
                    if (!f.terrain.containsKey(key)) continue;
                    f.terrain.get(key).putInt("BaseTime",f.end);
                    Scene.landscape(f,sl);
                    for (Record r:history) if (r.chunk==key && now-r.tick<=f.before()+f.end)
                        f.append(r.actor,(int)(r.tick-now+f.end),r.body);
                }
            }
            for (Record r:pending) if (f.terrain.containsKey(r.chunk)) f.append(r.actor,f.end,r.body);
            f.dirty=true;
        }
        history.addAll(pending);
        pending.clear();
        long expire=now-window;
        while (!history.isEmpty() && history.peekFirst().tick<expire) history.removeFirst();
        if (now%100==0) trails.values().removeIf(q -> {
            while (!q.isEmpty() && q.getFirst().tick<expire) q.removeFirst();
            return q.isEmpty();
        });
    }

    void collect(Photo f,ServerLevel sl) {
        if (f.before()==0) return;
        for (UUID id:f.subjects) {
            Deque<Step> trail=trails.get(id);
            if (trail!=null) for (Step s:trail) if (s.tick>=now-f.before()) Scene.add(f,sl,s.chunk);
        }
        for (Record r:history) if (r.tick<=now && now-r.tick<=f.before() && f.terrain.containsKey(r.chunk))
            f.append(r.actor,(int)(r.tick-now),r.body);
    }

    static void seekBlocks(Photo f,ServerLevel sl,int from,int to,Long only) {
        if (from==to || f.changes.isEmpty()) return;
        boolean forward=to>from;
        var range=f.changes.subMap(Math.min(from,to),false,Math.max(from,to),true);
        boolean busy=f.writing;
        f.writing=true;
        try {
            for (var rows:(forward?range:range.descendingMap()).values()) {
                for (int i=0;i<rows.size();i++) {
                    var event=rows.get(forward?i:rows.size()-1-i);
                    long pos=event.getLong("Pos");
                    if (f.edited.contains(pos)) continue;
                    BlockPos src=BlockPos.of(pos);
                    long key=f.key(src);
                    if (!f.loaded.contains(key) || (only!=null && key!=only)) continue;
                    BlockPos at=f.toWorld(src);
                    if (event.contains("From")) {
                        if (sl.getBlockEntity(at)!=null) sl.getChunkAt(at).removeBlockEntity(at);
                        sl.setBlock(at,PhotoPort.block(sl,event.getCompound(forward?"To":"From")),18);
                    }
                    if (event.contains(forward?"Next":"Prev"))
                        Scene.restoreBe(sl.getChunkAt(at),at,event.getCompound(forward?"Next":"Prev"));
                }
            }
        } finally { f.writing=busy; }
    }

    static ListTag poses(Photo f) {
        ListTag actors=new ListTag();
        if (PhotoReel.gap(f,f.time)) return actors;
        var seen=new HashSet<UUID>();
        for (var rows:f.frames.subMap(f.time-4,true,f.time,true).descendingMap().values()) {
            for (var row:rows) {
                if (!seen.add(row.getUUID("Key"))) continue;
                CompoundTag pose=row.copy();
                pose.putDouble("X",row.getDouble("X")+f.dx);
                pose.putDouble("Z",row.getDouble("Z")+f.dz);
                actors.add(pose);
            }
        }
        return actors;
    }
}
