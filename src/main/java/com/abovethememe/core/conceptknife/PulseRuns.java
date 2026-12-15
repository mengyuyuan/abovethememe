package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** A burst owns an immutable recording and a movable cursor. A paper for the
 * unfinished part carries only a ticket, never another copy of the recording.
 * The overworld keeps these tickets usable across dimensions. */
final class PulseRuns {
    static final String MODE="above$burstMode", CUT="rest/", TAIL="/resume/";
    static final int BURST=1, CATCH=2;
    private static final String COUNT="above$wavesLeft", WAIT="above$nextWave";
    private final Map<UUID,Run> live=new LinkedHashMap<>(), paused=new LinkedHashMap<>();

    private static PulseRuns book(ServerLevel level) { return ActionSites.get(level.getServer().overworld()).pulses; }
    private static void dirty(ServerLevel level) {
        BlockMechanicManager.BlockSeverSavedData.get(level.getServer().overworld()).setDirty();
    }
    boolean empty() { return live.isEmpty() && paused.isEmpty(); }

    static boolean tail(String key) { return key.contains(TAIL); }
    static boolean finite(CompoundTag state) { return state.contains(COUNT) || state.getInt(MODE)>0; }
    static String title(Part part,CompoundTag state) {
        return "剩余 "+state.getInt(COUNT)+" 波 · "+part.title;
    }
    static String hint(CompoundTag state) {
        return "再等 "+state.getInt(WAIT)+" 刻续发，仅此一次。贴给生物或自己直接续上，物品右键、食物吃完、方块通电（位移、状态为踩踏）后续上。";
    }

    // Keep the recorded time axis, including gaps left by previously cut waves.
    private static final class Run {
        final Part part;
        final CompoundTag sample;
        final int[] times;
        int cursor, delay, lastTick;
        UUID actor;
        String dimension;
        BlockPos block;
        Direction face;
        boolean busy,aimed;

        Run(Part part,CompoundTag sample) {
            this.part=part;
            this.sample=sample;
            var rows=HitEffects.read(sample);
            var missing=HeldWaves.holes(rows);
            times=Arrays.stream(HeldWaves.times(rows)).filter(t->!missing.hasUUID(Integer.toString(t))).toArray();
        }
        void bind(LivingEntity user,BlockPos at,Direction side,boolean aimed) {
            this.aimed=aimed && part.channel()==Part.STATUS && user instanceof net.minecraft.server.level.ServerPlayer;
            lastTick=user.level().getServer().getTickCount();
            actor=at==null ? user.getUUID() : null;
            dimension=user.level().dimension().location().toString();
            block=at==null ? null : at.immutable();
            face=side;
        }
        boolean here(ServerLevel level,BlockPos at) {
            return block!=null && block.equals(at) && level.dimension().location().toString().equals(dimension);
        }
        boolean matches(Focus focus) {
            if (busy) return false;
            return focus.block() ? here(focus.level(),focus.pos())
                    : actor!=null && focus.target()!=null && actor.equals(focus.target().getUUID());
        }
        CompoundTag ticket() {
            var state=new CompoundTag();
            state.putString(TAG_SOURCE_ITEM_ID,sample.getString(TAG_SOURCE_ITEM_ID));
            state.putInt(COUNT,times.length-cursor);
            state.putInt(WAIT,delay);
            return state;
        }
        ServerLevel loadedSite(ServerLevel root) {
            for (var level:root.getServer().getAllLevels())
                if (here(level,block) && level.isLoaded(block)) return level;
            return null;
        }
        LivingEntity owner(ServerLevel root) {
            for (var level:root.getServer().getAllLevels()) {
                if (level.getEntity(actor) instanceof LivingEntity user && user.isAlive() && !user.isSpectator()
                        && !WorldConceptHandler.isInsideActiveTimeStop(level,user)
                        && !SeveredCapabilityProvider.get(user).map(cap->cap.getTimeFreezeTicks()>0).orElse(false))
                    return user;
            }
            return null;
        }
        boolean emit(LivingEntity user) {
            var frame=HeldWaves.select(HitEffects.read(sample),times[cursor]);
            if (frame==null) return false;
            busy=true;
            try {
                if (!UseGrants.apply(part,user,sample,frame,aimed)) return false;
                int previous=times[cursor++];
                if (cursor<times.length) delay=times[cursor]-previous;
                return true;
            } catch (RuntimeException | LinkageError unavailable) {
                AboveTheMemeMod.LOGGER.debug("Unable to play a recorded wave",unavailable);
                return false;
            } finally { busy=false; }
        }
    }

    static boolean start(Part part,LivingEntity user,CompoundTag state,BlockPos pos,Direction face,boolean aimed) {
        if (!(user.level() instanceof ServerLevel level)) return false;
        var run=new Run(part,state.copy());
        run.bind(user,pos,face,aimed);
        if (run.times.length==0 || !run.emit(user)) return false;
        if (run.cursor<run.times.length) {
            var data=book(level);
            if (state.getInt(MODE)==CATCH) {
                var sheet=data.seal(run);
                if (pos==null) ConceptKnifeDispatcher.returnFromMeal(level,user,sheet);
                else Block.popResource(level,pos,sheet);
            } else data.live.put(UUID.randomUUID(),run);
            dirty(level);
        }
        return true;
    }

    private ItemStack seal(Run run) {
        UUID id=UUID.randomUUID();
        paused.put(id,run);
        return ToolRatings.sheet(run.part.name+TAIL+id,run.ticket());
    }
    static void list(Focus f,List<TraitEntry> rows) {
        if (f.item() || f.world()) return;
        book(f.level()).live.forEach((id,run)->{
            if (!run.matches(f)) return;
            rows.add(new TraitEntry(KIND_RULE,0,ToolRatings.PREFIX+CUT+id,
                    "[过程] 切走"+title(run.part,run.ticket()),
                    "距下一波 "+run.delay+" 刻。只带走还没发出的部分，不改变下次使用。",
                    false,run.sample.getString(TAG_SOURCE_ITEM_ID)));
        });
    }
    static ItemStack cut(Focus f,String key) {
        var data=book(f.level());
        UUID id=parse(key.substring(CUT.length()));
        var run=data.live.get(id);
        if (run==null || !run.matches(f)) return ItemStack.EMPTY;
        data.live.remove(id);
        dirty(f.level());
        return data.seal(run);
    }
    private static UUID parse(String value) {
        try { return UUID.fromString(value); }
        catch (IllegalArgumentException ex) { return null; }
    }
    private static UUID token(String key) { return parse(key.substring(key.lastIndexOf('/')+1)); }

    // Rotate the ticket on each transfer. A stale paper cannot resume a run
    // already handed to a different item, even before the new item fires.
    static boolean give(Focus f,String key) {
        var data=book(f.level());
        var id=token(key);
        var run=data.paused.get(id);
        if (run==null || !key.equals(run.part.name+TAIL+id)) return false;
        if (f.target() instanceof LivingEntity user)
            return resume(key,user,null,null,true);
        if (!f.item() && !f.block()) return false;
        var grants=MiningGrants.read(f);
        var next=grants==null ? new CompoundTag() : grants.copy();
        var replacement=UUID.randomUUID();
        next.put(run.part.name+TAIL+replacement,run.ticket());
        if (!MiningGrants.store(f,next)) return false;
        data.paused.remove(id);
        data.paused.put(replacement,run);
        dirty(f.level());
        return true;
    }
    static boolean resume(String key,LivingEntity user,BlockPos pos,Direction face,boolean aimed) {
        if (!(user.level() instanceof ServerLevel level)) return false;
        var data=book(level);
        var id=token(key);
        var run=data.paused.get(id);
        if (run==null || !key.equals(run.part.name+TAIL+id)) return false;
        data.paused.remove(id);
        run.bind(user,pos,face,aimed);
        data.live.put(UUID.randomUUID(),run);
        dirty(level);
        return true;
    }

    // Unloading and changing dimensions are not destruction. Their clocks
    // simply wait for the same UUID to appear again.
    static void removed(ServerLevel level,LivingEntity actor) {
        var data=book(level);
        if (data.live.isEmpty()) return;
        data.live.values().removeIf(run->{
            if (run.busy || !actor.getUUID().equals(run.actor)) return false;
            Block.popResource(level,actor.blockPosition(),data.seal(run));
            dirty(level);
            return true;
        });
    }

    // A destroyed block must not lend a pending action to its replacement.
    static boolean bound(ServerLevel level,BlockPos pos) {
        for (var run:book(level).live.values()) if (run.here(level,pos)) return true;
        return false;
    }
    static void shift(ServerLevel level,BlockPos from,BlockPos to) {
        for (var run:book(level).live.values()) if (run.here(level,from)) {
            run.block=to;
            dirty(level);
        }
    }
    static void removed(ServerLevel level,BlockPos pos) {
        var data=book(level);
        if (data.live.isEmpty()) return;
        data.live.values().removeIf(run->{
            if (run.busy || !run.here(level,pos)) return false;
            Block.popResource(level,pos,data.seal(run));
            dirty(level);
            return true;
        });
    }

    // Advance only loaded, present owners. No elapsed real time, catch-up
    // volley or duplicate tick when the trigger happens during level tick.
    void tick(ServerLevel level,int now) {
        if (live.isEmpty()) return;
        for (UUID id:new ArrayList<>(live.keySet())) {
            var run=live.get(id);
            if (run==null || run.busy || run.lastTick==now) continue;
            run.lastTick=now;
            var site=run.block==null ? null : run.loadedSite(level);
            var owner=run.actor==null ? null : run.owner(level);
            if (site==null ? owner==null : PistonTransit.moving(site,run.block)) continue;
            dirty(level);
            if (run.delay>0 && --run.delay>0) continue;
            if (site!=null) owner=UseGrants.emitter(site,run.block,run.face);
            if (!run.emit(owner)) {
                // e.g. the emitting mod was uninstalled while the world was
                // closed. Give the cursor back instead of retrying every tick.
                live.remove(id);
                if (site!=null) Block.popResource(site,run.block,seal(run));
                else ConceptKnifeDispatcher.returnFromMeal((ServerLevel)owner.level(),owner,seal(run));
            } else if (run.cursor==run.times.length) live.remove(id);
        }
    }

    void save(CompoundTag tag) {
        if (empty()) return;
        var rows=new ListTag();
        live.forEach((id,run)->save(rows,id,run,false));
        paused.forEach((id,run)->save(rows,id,run,true));
        tag.put("above$bursts",rows);
    }
    private static void save(ListTag rows,UUID id,Run run,boolean held) {
        var row=new CompoundTag();
        row.putUUID("id",id);
        row.putString("part",run.part.name);
        row.put("sample",run.sample.copy());
        row.putInt("cursor",run.cursor);
        row.putInt("delay",run.delay);
        if (run.aimed) row.putBoolean("aimed",true);
        if (held) row.putBoolean("held",true);
        else if (run.actor!=null) row.putUUID("actor",run.actor);
        else {
            row.putString("dim",run.dimension);
            row.putLong("block",run.block.asLong());
            row.putString("face",run.face.getName());
        }
        rows.add(row);
    }
    void load(CompoundTag tag) {
        var rows=tag.getList("above$bursts",Tag.TAG_COMPOUND);
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            var part=Part.parse(row.getString("part")+"/");
            if (part==null || !part.continuous() || !row.hasUUID("id")) continue;
            var run=new Run(part,row.getCompound("sample").copy());
            run.aimed=row.getBoolean("aimed");
            run.cursor=row.getInt("cursor");
            run.delay=row.getInt("delay");
            if (run.cursor<1 || run.cursor>=run.times.length || run.delay<0) continue;
            UUID id=row.getUUID("id");
            if (row.getBoolean("held")) { paused.put(id,run); continue; }
            if (row.hasUUID("actor")) run.actor=row.getUUID("actor");
            else {
                run.dimension=row.getString("dim");
                run.block=BlockPos.of(row.getLong("block"));
                run.face=Direction.byName(row.getString("face"));
                if (run.face==null || run.dimension.isEmpty()) continue;
            }
            live.put(id,run);
        }
    }
}
