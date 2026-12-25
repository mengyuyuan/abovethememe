package com.abovethememe.photo;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.LivingGate;
import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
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
    // Global order for expiry and persistence, plus references grouped by source column.
    final Deque<Record> history=new ArrayDeque<>();
    private final Map<Long,Deque<Record>> columns=new HashMap<>();
    void rememberRecord(Record record) {
        if (!record.actor && PhotoInk.is(record.body)) { ink.remember(record); return; }
        history.addLast(record);
        columns.computeIfAbsent(record.chunk,k->new ArrayDeque<>()).addLast(record);
    }
    private void expireBefore(long cutoff) {
        while (!history.isEmpty() && history.peekFirst().tick<cutoff) {
            var old=history.removeFirst();
            var rows=columns.get(old.chunk);
            rows.removeFirst();
            if (rows.isEmpty()) columns.remove(old.chunk);
        }
    }
    void copyColumn(PhotoTake shot,ServerLevel sl,long key,long cursor,int elapsed) {
        long dest=shot.mapped(sl,key);
        ink.copy(shot,key,cursor-elapsed,elapsed,dest);
        props.copyColumn(shot,key,cursor-elapsed,dest);
        var rows=columns.get(key);
        if (rows==null) return;
        for (Record r:rows) {
            long at=r.tick-cursor+elapsed;
            if (at>=-shot.before && at<=elapsed) recordHistory(shot,sl,r,(int)at,cursor-elapsed);
        }
    }
    final Map<UUID,Deque<Step>> trails=new HashMap<>();
    final TrailColumns footprints=new TrailColumns();
    final TrailRelief relief=new TrailRelief();
    // Do not retain chunks, or rescan every chest each tick. The vanilla dirty
    // notification also covers automation and the far half of a large chest.
    private final Map<BlockEntity,CompoundTag> baseline=new WeakHashMap<>();
    private final Set<BlockEntity> changed=new LinkedHashSet<>();
    private final Map<ServerPlayer,BlockPos> handles=new WeakHashMap<>();
    private final Map<ServerPlayer,PhotoHands> hands=new WeakHashMap<>();
    private final List<Record> pending=new ArrayList<>();
    void cue(long tick,CompoundTag row) {
        long key=ChunkPos.asLong(BlockPos.containing(row.getDouble("X"),0,row.getDouble("Z")));
        if (!"Sound".equals(row.getString("Cue"))) row.putInt("Seed",Long.hashCode(tick*31+key)+pending.size());
        pending.add(new Record(tick,key,false,row));
    }
    final AnimalHistory animals=new AnimalHistory();
    final PropHistory props=new PropHistory();
    final Set<UUID> changedLooks=new HashSet<>();
    private BlockPos projecting;

    public static boolean projecting(Level level,BlockPos pos) {
        if (level.dimension()!=Photos.STUDIO) return false;
        var m=Photos.current;
        return m!=null && m.server.isSameThread() && level==m.studio() && pos.equals(m.history.projecting);
    }

    static void project(LevelChunk chunk,BlockPos pos,BlockState state,boolean sync) {
        var old=chunk.getBlockState(pos);
        if (old==state) return;
        var level=(ServerLevel)chunk.getLevel();
        if (sync) PhotoTicks.supersede(level,pos,old,state);
        if (old.hasBlockEntity() && !old.is(state.getBlock())) chunk.removeBlockEntity(pos);
        var history=Photos.current.history;
        var prior=history.projecting;
        history.projecting=pos;
        try { chunk.setBlockState(pos,state,false); }
        finally { history.projecting=prior; }
        if (sync) level.sendBlockUpdated(pos,old,state,2);
    }
    final Set<net.minecraft.world.entity.AgeableMob> newborns=new LinkedHashSet<>();
    final PhotoGesture gestures=new PhotoGesture();
    final PhotoInk.Memory ink=new PhotoInk.Memory();
    final PhotoWeather.Track weather=new PhotoWeather.Track();
    java.util.function.LongConsumer timing;
    java.util.function.Consumer<String> shutterStep;
    void step(String name) {
        if (shutterStep!=null) shutterStep.accept(name);
    }
    int age;
    long now;

    // A liquid update or a block placed across the seam must not turn a silhouette
    // into real studio terrain. Stored columns are valid even during wake-up.
    public static boolean outsidePrint(ServerLevel sl,BlockPos pos) {
        var m=Photos.current;
        if (m==null || m.server!=sl.getServer() || !sl.getServer().isSameThread()) return false;
        for (var f:m.album.active.values()) if (f.contains(pos)) return false;
        return true;
    }

    public static void change(LevelChunk chunk,BlockPos pos,BlockState state) {
        if (!(chunk.getLevel() instanceof ServerLevel sl) || !sl.getServer().isSameThread()) return;
        Photos manager=Photos.current;
        if (manager==null || manager.server!=sl.getServer()) return;
        BlockState before=chunk.getBlockState(pos);
        if (before==state) return;
        if (sl.dimension()!=Photos.STUDIO) {
            long key=chunk.getPos().toLong();
            var source=manager.history(sl);
            source.footprints.invalidate(key);
            source.relief.changed(key);
        }
        if (sl.dimension()==Photos.STUDIO) {
            if (projecting(sl,pos)) return;
            // Opening a barrel is a visual state, independent of changes to its contents.
            if (before.is(net.minecraft.world.level.block.Blocks.BARREL) && state.is(before.getBlock()) &&
                    before.cycle(net.minecraft.world.level.block.BarrelBlock.OPEN)==state) return;
            manager.edit(pos);
            return;
        }
        if (!manager.memory.mounts.isEmpty() && !state.is(chunk.getBlockState(pos).getBlock())) PhotoMounts.forget(sl,pos);
        if (!sl.isPositionEntityTicking(pos)) return;
        var history=manager.history(sl);
        CompoundTag event=new CompoundTag();
        event.putLong("Pos",pos.asLong());
        event.put("From",NbtUtils.writeBlockState(before));
        event.put("To",NbtUtils.writeBlockState(state));
        if (before.hasBlockEntity()) {
            BlockEntity be=chunk.getBlockEntities().get(pos);
            if (be!=null) {
                var previous=history.changed.contains(be)?history.baseline.get(be):null;
                boolean same=state.is(before.getBlock());
                var current=previous==null || same ? PhotoPort.save(be) : previous;
                if (current==null) return;
                event.put("Prev",previous==null?current:previous);
                if (same) event.put("Next",current);
            }
        }
        history.pending.add(new Record(sl.getGameTime(),chunk.getPos().toLong(),false,event));
    }

    void watch(ServerLevel level,BlockPos pos) {
        if (level.dimension()==Photos.STUDIO) return;
        remember(BlockSnapshots.find(level,pos));
    }

    void handle(ServerPlayer player,BlockPos pos) {
        if (player.serverLevel().dimension()==Photos.STUDIO) return;
        var block=BlockSnapshots.find(player.serverLevel(),pos);
        remember(block);
        if (block instanceof net.minecraft.world.level.block.entity.ChestBlockEntity)
            handles.put(player,pos.immutable());
    }

    public static void remember(BlockEntity be) {
        if (be instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity piston)
            PhotoPistons.record(piston);
        if (!(be instanceof net.minecraft.world.Container) || !(be.getLevel() instanceof ServerLevel sl) ||
                !sl.getServer().isSameThread()) return;
        Photos m=Photos.current;
        if (m!=null && m.server==sl.getServer() && sl.dimension()!=Photos.STUDIO && !be.isRemoved()) {
            var baseline=m.history(sl).baseline;
            if (baseline.containsKey(be)) return;
            // A mod's serializer can register another container while this one is being saved.
            var saved=PhotoPort.save(be);
            if (saved!=null && !be.isRemoved()) baseline.putIfAbsent(be,saved);
        }
    }

    public static void inventory(ServerLevel sl,BlockPos pos) {
        Photos m=Photos.current;
        if (m==null || m.server!=sl.getServer() || !m.server.isSameThread()) return;
        var chunk=sl.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if (chunk==null) return;
        var be=chunk.getBlockEntities().get(pos);
        if (!(be instanceof net.minecraft.world.Container) || be.isRemoved()) return;
        if (sl.dimension()==Photos.STUDIO) m.edit(pos);
        else {
            m.exits.changed(be);
            m.history(sl).changed.add(be);
        }
    }

    void flushInventories(long tick) {
        if (changed.isEmpty()) return;
        var work=new ArrayList<>(changed);
        changed.clear();
        for (var be:work) {
            if (be.isRemoved() || be.getLevel()==null) continue;
            var next=PhotoPort.save(be);
            if (next==null) continue; // retain the last known contents, never manufacture an empty inventory
            var prev=baseline.put(be,next);
            if (prev==null || prev.equals(next)) continue;
            var event=new CompoundTag();
            var pos=be.getBlockPos();
            event.putLong("Pos",pos.asLong());
            event.put("Prev",prev);
            event.put("Next",next);
            pending.add(new Record(tick,ChunkPos.asLong(pos),false,event));
        }
    }

    static CompoundTag describe(LivingEntity e,UUID skin,String name) {
        CompoundTag f=new CompoundTag();
        f.putUUID("Key",e.getUUID());
        f.putUUID("Skin",skin==null?e.getUUID():skin);
        f.putString("Name",name);
        f.putDouble("X",e.getX()); f.putDouble("Y",e.getY()); f.putDouble("Z",e.getZ());
        f.putFloat("Yaw",e.getYHeadRot()); f.putFloat("Pitch",e.getXRot()); f.putFloat("Body",e.yBodyRot);
        f.putFloat("Eye",e.getEyeHeight());
        if (e instanceof ServerPlayer p) {
            if (PlayerBlockCaptivityManager.isPlayerCaptive(p) || p.isInvisible() || p.isSpectator() || p.deathTime>=20) {
                f.putBoolean("Absent",true);
                return f;
            }
            var cap=SeveredCapabilityProvider.get(p).orElse(null);
            int form=LivingLiquefactionHandler.getLiquidForm(cap);
            if (cap!=null && cap.getLiquidSolidifyTicks()<=0 &&
                    (form==LivingLiquefactionHandler.LIQUID_WATER || form==LivingLiquefactionHandler.LIQUID_LAVA)) {
                f.putInt("FluidView",form);
                if (cap.getPigment()!=-1) f.putInt("FluidTint",cap.getPigment());
                f.putInt("ViewTick",p.tickCount);
            } else if (form==LivingLiquefactionHandler.LIQUID_NONE) {
                int gate=LivingGate.visibleKind(p);
                if (gate!=0) {
                    f.putInt("GateView",gate);
                    f.putFloat("GateYaw",p.getYRot());
                    f.putInt("ViewTick",p.tickCount);
                }
            }
            if (!f.contains("FluidView") && !f.contains("GateView")) PhotoLook.player(f,cap);
        }
        f.putBoolean("Crouch",e.isShiftKeyDown());
        f.putBoolean("Swing",e.swinging);
        f.putString("Hand",BuiltInRegistries.ITEM.getKey(e.getMainHandItem().getItem()).toString());
        f.putFloat("SwingProgress",e.attackAnim);
        f.putFloat("Stride",e.walkAnimation.position());
        f.putFloat("Pace",e.walkAnimation.speed());
        f.putBoolean("Riding",e.isPassenger());
        if (!f.contains("GateView") && !f.contains("FluidView")) PhotoFold.write(f,PhotoFold.capture(e));
        PhotoGesture.record(e,f);
        PhotoAlchemy.put(f,PhotoAlchemy.capture(e));
        if (e.onGround()) f.putBoolean("Ground",true);
        f.putBoolean("Sprint",e.isSprinting());
        f.putBoolean("Swim",e.isSwimming());
        f.putBoolean("Flying",e.isFallFlying());
        f.putBoolean("Using",e.isUsingItem());
        if (e.isUsingItem()) {
            f.putInt("UseLeft",e.getUseItemRemainingTicks());
            if (e.getUsedItemHand()==net.minecraft.world.InteractionHand.OFF_HAND) f.putBoolean("OffUse",true);
        }
        if (e.swingingArm==net.minecraft.world.InteractionHand.OFF_HAND) f.putBoolean("OffSwing",true);
        f.putInt("Death",e.deathTime);
        for (var slot:EquipmentSlot.values()) {
            if (e.getItemBySlot(slot).isEmpty()) continue;
            PhotoWardrobe.capture(f,slot,e.getItemBySlot(slot));
            if (slot==EquipmentSlot.MAINHAND) continue;
            f.putString("Wear"+slot.name(),BuiltInRegistries.ITEM.getKey(e.getItemBySlot(slot).getItem()).toString());
        }
        return f;
    }
    BlockPos observe(ServerPlayer player,net.minecraft.world.inventory.AbstractContainerMenu inventory,boolean closing) {
        BlockPos pos=null;
        if (inventory instanceof net.minecraft.world.inventory.ChestMenu menu) {
            pos=PhotoHands.position(player,menu,handles.get(player));
            if (pos!=null) hands.computeIfAbsent(player,k->new PhotoHands()).observe(player,menu,pos,player.level().getGameTime());
        }
        if ((closing || pos==null) && hands.containsKey(player)) hands.get(player).close();
        return pos;
    }

    private CompoundTag sample(LivingEntity e,long tick) {
        if (e instanceof ImpostorEntity imp) return PhotoFace.record(imp);
        var frame=describe(e,e.getUUID(),e instanceof ServerPlayer p?p.getGameProfile().getName():e.getName().getString());
        if (e instanceof ServerPlayer player) {
            if (Photos.current!=null) {
                Photos.current.motion.record(player,tick,frame);
                if (Photos.current.journey.cut(player.getUUID())) frame.putBoolean("CutHere",true);
            }
            var at=observe(player,player.containerMenu,false);
            if (at!=null) frame.putLong("Lid",at.asLong());
            else handles.remove(player);
            var gesture=hands.get(player);
            if (gesture!=null && !gesture.write(frame,tick)) hands.remove(player);
        }
        return frame;
    }

    void expose(PhotoTake shot,LivingEntity e) {
        if (e instanceof ServerPlayer || e instanceof ImpostorEntity) {
            long key=e.chunkPosition().toLong();
            var row=new Record(shot.taken,key,true,sample(e,shot.taken));
            shot.film.append(true,0,PhotoAtlas.project(row,shot.mapped((ServerLevel)e.level(),key)).body(),shot.index);
        }
        else animals.capture(shot,e,null);
    }

    void footstep(UUID id,long tick,long key) {
        var trail=trails.computeIfAbsent(id,k->new ArrayDeque<>());
        if (!trail.isEmpty() && trail.getLast().chunk==key) trail.removeLast();
        else if (!trail.isEmpty() && tick==now) {
            footprints.left(trail.getLast().chunk);
            relief.left(trail.getLast().chunk);
        }
        trail.addLast(new Step(tick,key));
    }

    void tick(ServerLevel sl,Collection<PhotoTake> developing) {
        begin(sl);
        var levels=Map.of(PhotoAtlas.name(sl),sl);
        for (var shot:developing) develop(sl,shot,levels);
        finish(sl);
    }
    private long began;
    void begin(ServerLevel sl) {
        began=timing==null?0:System.nanoTime();
        now=sl.getGameTime();
        int window=ServerConfig.PHOTO_MAX_BEFORE.get()*1200;
        age=Math.min(window,age+1);
        ink.start(sl,now,pending);
        props.tick(sl,now,window);
        // The breeding event runs before placement. A later listener may veto or replace the child.
        if (!newborns.isEmpty()) {
            for (var child:newborns) {
                var id=child.getUUID();
                if (sl.getEntity(id)!=child || !child.isAlive() || !child.isBaby() || child.isInvisible()) continue;
                changedLooks.add(id);
                var row=PhotoCues.at("Birth",child.position());
                row.putUUID("Actor",id);
                cue(now,row);
            }
            newborns.clear();
        }
        // Capture the exact hand-off once even if it falls between the regular 2/4 tick samples.
        props.changedSeats.addAll(changedLooks);
        changedLooks.clear();
        for (var id:props.changedSeats) {
            if (!(sl.getEntity(id) instanceof LivingEntity rider) || rider.isRemoved()) continue;
            if (now%2!=0) {
                footstep(id,now,rider.chunkPosition().toLong());
                if (rider instanceof ServerPlayer || rider instanceof ImpostorEntity && !rider.isInvisible())
                    pending.add(new Record(now,rider.chunkPosition().toLong(),true,sample(rider,now)));
            }
            if (window>0 && now%4!=0) animals.transition(rider,now);
        }
        long day=sl.getDayTime();
        int conditions=PhotoWeather.conditions(sl);
        weather.add(now,day,now,conditions,null);
        weather.expire(now-window);
        if (now%2==0) {
            for (ServerPlayer p:sl.players()) pending.add(new Record(now,p.chunkPosition().toLong(),true,sample(p,now)));
            // Bound rolling memory independently of the number of creatures in loaded chunks.
            int remaining=now%4==0?12:0;
            for (Entity e:sl.getAllEntities()) {
                if (!e.isAlive()) {
                    // Dying animals keep moving until the world actually removes them.
                    if (window>0 && e instanceof Mob mob && !e.isRemoved()) animals.observe(mob,now);
                    continue;
                }
                if (!(e instanceof LivingEntity) && (remaining==0 || !FilmObjects.extra(e))) continue;
                if (e instanceof ImpostorEntity imp && !imp.isInvisible())
                    pending.add(new Record(now,imp.chunkPosition().toLong(),true,PhotoFace.record(imp)));
                if (remaining>0 && !e.isInvisible() && !(e instanceof ServerPlayer)) {
                    var id=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
                    if (FilmObjects.foreign(id) && sl.getNearestPlayer(e,48)!=null) {
                        pending.add(new Record(now,e.chunkPosition().toLong(),true,
                                FilmObjects.motion(e,id.toString())));
                        remaining--;
                    }
                }
                if (!(e instanceof LivingEntity living)) continue;
                if (window>0) animals.observe(living,now);
                footstep(e.getUUID(),now,e.chunkPosition().toLong());
            }
        }
        flushInventories(now);
    }

    private FrameHistory source(ServerLevel main,ServerLevel actual) {
        return main==actual?this:Photos.current.history(actual);
    }
    void develop(ServerLevel sl,PhotoTake shot,Map<String,ServerLevel> levels) {
        Photo f=shot.film;
        boolean shutter=shot.end==0 && shot.taken==now;
        if (!shutter) {
            shot.end++;
            f.weather.track(shot.climate).add(shot.end,sl.getDayTime(),now,PhotoWeather.conditions(sl),f);
            f.end=Math.max(f.end,shot.end);
            for (UUID id:shot.subjects) {
                var e=PhotoJourney.locate(sl,id);
                var animal=shot.animals.get(id);
                if (e==null || !(e.level() instanceof ServerLevel level)) {
                    if (animal!=null) animal.follow(shot.end,null,false);
                    continue;
                }
                var h=source(sl,level);
                long key=e.chunkPosition().toLong();
                if (shot.add(level,key,shot.end)) {
                    Scene.extendLandscape(f,level,shot.mapped(level,key));
                    h.copyColumn(shot,level,key,now,shot.end);
                }
                long dest=shot.mapped(level,key);
                if (!shot.area.contains(dest)) continue;
                boolean last=shot.end==shot.after || h.props.changedSeats.contains(id);
                if (animal!=null) animal.follow(shot.end,e instanceof LivingEntity l?l:null,last,dest);
                else if (shot.outside && shot.end==shot.after && now%2!=0 && !h.props.changedSeats.contains(id)
                        && (e instanceof ServerPlayer || e instanceof ImpostorEntity) && !e.isInvisible()) {
                    var row=new Record(now,key,true,h.sample((LivingEntity)e,now));
                    f.append(true,shot.end,PhotoAtlas.project(row,dest).body(),shot.index);
                }
            }
            for (var it=shot.localActors.iterator();it.hasNext();) {
                var id=it.next();
                var e=PhotoJourney.locate(sl,id);
                var animal=shot.animals.get(id);
                if (animal!=null && animal.row.getInt("Release")<=shot.end) {
                    var level=e==null?sl:(ServerLevel)e.level();
                    long dest=e==null?PhotoAtlas.NONE:shot.mapped(level,e.chunkPosition().toLong());
                    animal.follow(shot.end,e instanceof LivingEntity l && shot.owns(dest)?l:null,
                            shot.end==shot.after || source(sl,level).props.changedSeats.contains(id),dest);
                }
                if (e==null && animal!=null && animal.row.getBoolean("Fallen")) {
                    animal.row.putBoolean("Ended",true);
                    it.remove();
                }
            }
        }
        for (String name:shot.worlds) {
            var level=levels.get(name);
            if (level==null) continue;
            var h=source(sl,level);
            h.props.develop(shot,now,name);
            for (Record r:h.pending) if (!shutter || r.tick<=now)
                h.recordNow(shot,level,r,shutter?(int)(r.tick-now):shot.end);
        }
        f.dirty=true;
    }

    void finish(ServerLevel sl) {
        int window=ServerConfig.PHOTO_MAX_BEFORE.get()*1200;
        for (var row:pending) rememberRecord(row);
        pending.clear();
        long expire=now-window;
        expireBefore(expire);
        if (now%100==0) animals.expire(now,window);
        footprints.tick(sl,now,window);
        relief.tick(sl,now,window);
        if (now%100==0) ink.prune(expire);
        if (now%100==0) trails.values().removeIf(q -> {
            while (!q.isEmpty() && q.getFirst().tick<expire) q.removeFirst();
            return q.isEmpty();
        });
        if (timing!=null) timing.accept(System.nanoTime()-began);
    }

    private void recordHistory(PhotoTake shot,ServerLevel sl,Record r,int time,long zero) {
        long dest=shot.mapped(sl,r.chunk());
        if (!shot.area.contains(dest)) return;
        r=PhotoAtlas.project(r,dest);
        shot.record(r,time);
        var row=r.body();
        if (r.actor() || !row.contains("Combatant",10) || !row.hasUUID("Actor") || !shot.owns(r.chunk())
                || !shot.outside && time>=0) return;
        var id=row.getUUID("Actor");
        if (shot.subjects.contains(id)) return;
        var track=shot.animals.get(id);
        if (track==null) {
            var current=sl.getEntity(id) instanceof Mob mob?mob:null;
            // A scenery shutter will capture all still-living residents after collecting history.
            if (shot.end==0 && shot.subjects.isEmpty() && current!=null && current.isAlive() &&
                    shot.owns(shot.mapped(sl,current.chunkPosition().toLong()))) return;
            animals.encounter(shot,id,row.getCompound("Combatant"),current,zero,shot.end);
            track=shot.animals.get(id);
        }
        if (track!=null && "Death".equals(row.getString("Cue"))) track.row.putBoolean("Fallen",true);
    }

    private void recordNow(PhotoTake shot,ServerLevel sl,Record r,int time) {
        recordHistory(shot,sl,r,time,sl.getGameTime()-shot.end);
        var row=r.body();
        if (r.actor() || !shot.outside || time<0 || !row.hasUUID("Actor")) return;
        boolean born="Birth".equals(row.getString("Cue"));
        if (!born && !("Rise".equals(row.getString("Phase")) && PhotoInk.is(row))) return;
        if (!shot.owns(shot.mapped(sl,r.chunk()))) return;
        var id=row.getUUID("Actor");
        // Neither a birth nor a revival should extend the original subjects' footprint.
        if (!shot.animals.containsKey(id) && sl.getEntity(id) instanceof net.minecraft.world.entity.Mob mob)
            animals.arrive(shot,mob,time,born);
    }

    void collect(PhotoTake shot,ServerLevel sl) {
        long shutter=shot.taken>0?shot.taken:now;
        if (shot.before>0) for (UUID id:shot.subjects) {
            var trail=trails.get(id);
            if (trail!=null) for (Step step:trail) if (step.tick>=shutter-shot.before && step.tick<=shutter) shot.add(sl,step.chunk,0);
        }
        if (Photos.current!=null && Photos.current.history(sl)==this) Photos.current.journey.collect(shot,sl,shutter);
        step("trails");
        props.collect(shot,sl,shutter,now);
        int budget=12;
        for (var e:sl.getAllEntities()) {
            if (!FilmObjects.extra(e)) continue;
            long key=e.chunkPosition().toLong(),dest=shot.mapped(sl,key);
            if (!shot.owns(dest)) continue;
            var type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
            shot.film.append(true,0,PhotoAtlas.project(new Record(shutter,key,true,FilmObjects.motion(e,type.toString())),dest).body(),shot.index);
            if (--budget==0) break;
        }
        for (var key:shot.area) if (shot.world.equals(shot.film.atlas.dimension(key)))
            ink.copy(shot,shot.film.atlas.source(key),shutter,0,key);
        shot.film.weather.collect(shot,weather,sl,shutter);
        step("props_weather");
        if (shot.before==0) {
            if (shot.after==0 && shutter>now) for (var r:pending)
                if (r.tick==shutter && PhotoInk.is(r.body)) shot.record(r,0);
            return;
        }
        if (shot.after==0 && shutter>now) {
            // No future-tick collector will see an in-tick "past only" shutter.
            flushInventories(shutter);
            for (Record r:pending) if (r.tick==shutter) recordHistory(shot,sl,r,0,shutter);
        }
        for (Record r:history) if (r.tick<=shutter && shutter-r.tick<=shot.before)
            recordHistory(shot,sl,r,(int)(r.tick-shutter),shutter);
    }

    void collect(Photo f,ServerLevel sl) {
        f.commit();
        var shot=new PhotoTake(f,f.data);
        shot.area.addAll(f.terrain.keySet());
        collect(shot,sl);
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
                    if (at.getY()<Scene.LOW || at.getY()>=Scene.HIGH) continue;
                    if (event.contains("From")) {
                        var target=f.film.resolve(sl,event.getCompound(forward?"To":"From"));
                        // A moving piston is rendered from the playhead. A live piston tick would push visitors.
                        if (target.is(net.minecraft.world.level.block.Blocks.MOVING_PISTON))
                            target=net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
                        Scene.projectBlock(f,sl.getChunkAt(at),at,target,true);
                    }
                    if (event.contains(forward?"Next":"Prev"))
                        Scene.restoreBe(f,sl.getChunkAt(at),at,event.getCompound(forward?"Next":"Prev"));
                    if (only==null) f.focus.changed(at);
                }
            }
        } finally { f.writing=busy; }
    }

    static ListTag lids(Photo f) {
        var result=new ListTag();
        if (PhotoReel.gap(f,f.time)) return result;
        int first=f.time-12;
        var targets=new HashMap<UUID,CompoundTag>();
        var bits=new HashMap<Long,Integer>();
        for (int t=first-4;t<=Math.min(f.end,f.time+8);t++) {
            if (PhotoReel.gap(f,t)) {
                if (t>f.time) break;
                targets.clear(); bits.clear();
                continue;
            }
            var rows=f.frames.get(t);
            if (rows!=null) for (var row:rows) {
                UUID key=row.getUUID("Key");
                if (row.contains("Lid") && !row.getBoolean("Absent")) targets.put(key,row);
                else targets.remove(key);
            }
            if (t<first) continue;
            for (var row:targets.values()) if (t-row.getInt("T")<=4)
                bits.merge(row.getLong("Lid"),1<<(t-first),(a,b)->a|b);
        }
        for (var e:bits.entrySet()) {
            var src=BlockPos.of(e.getKey());
            if (!f.terrain.containsKey(f.key(src))) continue;
            var lid=new CompoundTag();
            lid.putLong("Pos",f.toWorld(src).asLong());
            lid.putInt("Open",e.getValue());
            result.add(lid);
        }
        return result;
    }

    static ListTag poses(Photo f) {
        ListTag actors=new ListTag();
        int first=PhotoReel.contiguousFrom(f,f.time);
        if (first>f.time) return actors;
        var seen=new HashSet<UUID>();
        AnimalHistory.project(f,actors,seen);
        for (var rows:f.frames.subMap(first,true,f.time,true).descendingMap().values()) {
            // If the same person appears in two takes at exactly this tick, prefer the later shutter.
            for (int i=rows.size()-1;i>=0;i--) {
                var row=rows.get(i);
                // An absent sample must also supersede the last visible pose.
                if (!seen.add(row.getUUID("Key")) || row.getBoolean("Absent")) continue;
                if (row.getBoolean("FilmTrack") && !row.getBoolean("FilmObject") && !row.getBoolean("Outside") && !FilmObjects.absent(row.getString("Mob"),
                        net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE)) continue;
                CompoundTag pose=row.copy();
                PhotoMotion.window(f,row,pose);
                if (!f.playing && row.getBoolean("FilmTrack")) FilmObjects.between(f,pose);
                pose.putDouble("X",pose.getDouble("X")+f.dx);
                pose.putDouble("Z",pose.getDouble("Z")+f.dz);
                if (row.contains("Lid")) {
                    var handle=BlockPos.of(row.getLong("Lid"));
                    if (f.terrain.containsKey(f.key(handle))) pose.putLong("Lid",f.toWorld(handle).asLong());
                    else pose.remove("Lid");
                }
                if (row.contains("ExchangeAt")) {
                    var handle=BlockPos.of(row.getLong("ExchangeAt"));
                    if (f.terrain.containsKey(f.key(handle))) pose.putLong("ExchangeAt",f.toWorld(handle).asLong());
                    else { pose.remove("ExchangeAt"); pose.remove("Exchange"); }
                }
                actors.add(pose);
            }
        }
        FilmObjects.residents(f,actors,seen);
        PhotoCues.animate(f,actors);
        return actors;
    }
}
