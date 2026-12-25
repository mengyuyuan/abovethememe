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
import net.minecraft.world.item.Item;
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
    private static final String ACTIVE="/running/", WAVE="/wave@held!";
    static final int BURST=1, CATCH=2;
    private static final String COUNT="above$wavesLeft", WAIT="above$nextWave";
    private final Map<UUID,Run> live=new LinkedHashMap<>(), paused=new LinkedHashMap<>();

    private static PulseRuns book(ServerLevel level) { return ActionSites.get(level.getServer().overworld()).pulses; }
    private static void dirty(ServerLevel level) {
        BlockMechanicManager.BlockSeverSavedData.get(level.getServer().overworld()).setDirty();
    }
    boolean empty() { return live.isEmpty() && paused.isEmpty(); }

    static boolean tail(String key) { return key.contains(TAIL); }
    static boolean process(String key) {
        int slash=key.indexOf('/');
        return slash>=0 && (key.startsWith(ACTIVE,slash) || key.startsWith(TAIL,slash));
    }
    static boolean finite(CompoundTag state) { return state.contains(COUNT) || state.getInt(MODE)>0; }
    static String title(Part part,CompoundTag state) {
        return "剩余 "+state.getInt(COUNT)+" 波 · "+part.title;
    }
    static String hint(CompoundTag state) {
        return "给谁 · "+RecipientRoutes.label(state)+"。再等 "+state.getInt(WAIT)+" 刻续发，仅此一次。解构余波纸可改对象。贴给生物或自己直接续上，物品右键、食物吃完、方块通电（接触类为踩踏）后续上。";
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
        Item host;
        BurstOrigin origin;

        Run(Part part,CompoundTag sample) {
            this.part=part;
            this.sample=sample;
            var rows=HitEffects.read(sample);
            var missing=HeldWaves.holes(rows);
            times=Arrays.stream(HeldWaves.times(rows)).filter(t->!missing.hasUUID(Integer.toString(t))).toArray();
        }
        // Times are always on the original recording's axis. Splitting out
        // the next frame must not pull later frames forward by one interval.
        int waitFor(int time) { return delay+(time-times[cursor]); }

        Run without(int time,UUID moved) {
            var rest=sample.copy();
            HeldWaves.change(HitEffects.read(rest),time,moved);
            var kept=new Run(part,rest);
            kept.cursor=cursor;
            kept.delay=waitFor(kept.times[cursor]);
            kept.lastTick=lastTick;
            kept.actor=actor;
            kept.dimension=dimension;
            kept.block=block;
            kept.face=face;
            kept.aimed=aimed;
            kept.origin=origin;
            kept.host=host;
            return kept;
        }

        Run single(int time) {
            var frame=HeldWaves.isolated(HitEffects.read(sample),time);
            if (frame==null) return null;
            var state=sample.copy();
            HitEffects.write(state,frame);
            var isolated=new Run(part,state);
            isolated.delay=waitFor(time);
            return isolated;
        }

        void listWaves(String key,List<TraitEntry> entries) {
            if (busy || times.length-cursor<2) return;
            var source=sample.getString(TAG_SOURCE_ITEM_ID);
            for (int i=cursor;i<times.length;i++) {
                int time=times[i];
                entries.add(new TraitEntry(KIND_RULE,0,ToolRatings.PREFIX+key+WAVE+time,
                        "[余波] 第 "+time+" 刻 · "+part.title+" · "+source,
                        "只带走本轮这一波。接手后再等 "+waitFor(time)+" 刻，施放一次。",
                        false,source));
            }
        }

        void bind(LivingEntity user,BlockPos at,Direction side,boolean aimed,Item host) {
            this.host=part==Part.HOLD_COOLDOWN ? host : null;
            this.aimed=aimed && part.aimed() && user instanceof net.minecraft.server.level.ServerPlayer;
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
            RecipientRoutes.set(state,RecipientRoutes.mode(sample));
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
        boolean play(LivingEntity user,ListTag frame,LivingEntity initial,int protection) {
            if (origin!=null) return origin.play(part,user,sample,frame,host,initial,protection);
            int role=RecipientRoutes.mode(sample);
            if (block!=null && (role!=RecipientRoutes.ORIGINAL || TriggerRoutes.mode(sample)!=TriggerRoutes.DEFAULT))
                return UseGrants.blockFrame(user,block,face,part,sample,frame);
            if (role!=RecipientRoutes.ORIGINAL) {
                var other=role==RecipientRoutes.OTHER || role==RecipientRoutes.OWNER ? RecipientRoutes.opponent(user) : null;
                return HitEffects.pulse(part.channel(),user,other,sample,frame,null,host,null,-1);
            }
            return UseGrants.apply(part,user,sample,frame,aimed,host);
        }
        boolean emit(LivingEntity user,LivingEntity initial,int protection) {
            var frame=HeldWaves.select(HitEffects.read(sample),times[cursor]);
            if (frame==null) return false;
            busy=true;
            try {
                if (!FlightLinks.play(sample,frame,()->play(user,frame,initial,protection))) return false;
                int previous=times[cursor++];
                if (cursor<times.length) delay=times[cursor]-previous;
                return true;
            } catch (RuntimeException | LinkageError unavailable) {
                AboveTheMemeMod.LOGGER.debug("Unable to play a recorded wave",unavailable);
                return false;
            } finally { busy=false; }
        }
    }

    static boolean start(Part part,LivingEntity user,CompoundTag state,BlockPos pos,Direction face,boolean aimed,Item host,
                         BurstOrigin origin,LivingEntity initial,int protection) {
        if (!(user.level() instanceof ServerLevel level) || ItemPowerActivation.inCallback()) return false;
        var run=new Run(part,state.copy());
        // A projectile already captured the launch mask at takeoff.
        if (part.launch() && (origin==null || origin.impact()==null)) FlightLinks.freeze(level,run.sample);
        run.origin=origin;
        run.bind(user,pos,face,aimed,host);
        if (run.times.length==0 || !run.emit(user,initial,protection)) return false;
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
        run.origin=null;
        TriggerRoutes.detach(run.sample);
        UseGrants.unbind(run.sample);
        UUID id=UUID.randomUUID();
        paused.put(id,run);
        return ToolRatings.sheet(run.part.name+TAIL+id,run.ticket());
    }
    static void list(Focus f,List<TraitEntry> rows) {
        if (f.world()) return;
        var data=book(f.level());
        if (!data.paused.isEmpty()) {
            if (f.item() && f.stack().getCount()==1) {
                var paper=ConceptRules.key(f.stack());
                if (paper.startsWith(ToolRatings.PREFIX))
                    data.listPaused(paper.substring(ToolRatings.PREFIX.length()),rows);
            }
            var grants=MiningGrants.read(f);
            if (grants!=null) for (String key:grants.getAllKeys()) data.listPaused(key,rows);
        }
        if (f.item()) return;
        data.live.forEach((id,run)->{
            if (!run.matches(f)) return;
            rows.add(new TraitEntry(KIND_RULE,0,ToolRatings.PREFIX+CUT+id,
                    "[过程] 切走"+title(run.part,run.ticket()),
                    "距下一波 "+run.delay+" 刻。只带走还没发出的部分，不改变下次使用。",
                    false,run.sample.getString(TAG_SOURCE_ITEM_ID)));
            run.listWaves(run.part.name+ACTIVE+id,rows);
        });
    }

    private Run pending(String key) {
        if (!tail(key)) return null;
        var id=token(key);
        var run=paused.get(id);
        return run!=null && !run.busy && key.equals(run.part.name+TAIL+id) ? run : null;
    }

    static CompoundTag ticket(ServerLevel level,String key) {
        var run=tail(key) ? book(level).pending(key) : null;
        return run==null ? null : run.ticket();
    }

    // A paper is a receipt, not a second source of truth. Editing a spent
    // receipt must never change the run now held by somebody else.
    static boolean direct(Focus f,String key,int choice,CompoundTag grants) {
        var run=book(f.level()).pending(key);
        if (run==null) return false;
        if (grants!=null) {
            var next=grants.copy();
            RecipientRoutes.set(next.getCompound(key),choice);
            if (!MiningGrants.store(f,next)) return false;
        }
        RecipientRoutes.set(run.sample,choice);
        if (grants==null) ToolRatings.updatePaper(f.stack(),key,run.ticket());
        dirty(f.level());
        return true;
    }

    private void listPaused(String key,List<TraitEntry> rows) {
        var run=pending(key);
        if (run!=null) run.listWaves(key,rows);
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

    // Validate the current cursor, not the count sent to the menu.
    static ItemStack split(Focus f,String key) {
        int split=key.lastIndexOf(WAVE);
        if (split<0) return ItemStack.EMPTY;
        String parent=key.substring(0,split);
        int time=HeldWaves.tick(key);
        boolean held=tail(parent);
        var data=book(f.level());
        UUID id=token(parent);
        var run=(held ? data.paused : data.live).get(id);
        if (run==null || run.busy || run.times.length-run.cursor<2
                || !key.equals(run.part.name+(held ? TAIL : ACTIVE)+id+WAVE+time)
                || Arrays.binarySearch(run.times,run.cursor,run.times.length,time)<0) return ItemStack.EMPTY;
        boolean paper=held && f.item() && f.stack().getCount()==1
                && ConceptRules.key(f.stack()).equals(ToolRatings.PREFIX+parent);
        var grants=held && !paper ? MiningGrants.read(f) : null;
        if (held ? !paper && (grants==null || !grants.contains(parent)) : !run.matches(f)) return ItemStack.EMPTY;
        var piece=run.single(time);
        if (piece==null) return ItemStack.EMPTY;
        UUID issued=UUID.randomUUID();
        var result=ToolRatings.sheet(run.part.name+TAIL+issued,piece.ticket());
        if (result.isEmpty()) return ItemStack.EMPTY;
        var rest=run.without(time,issued);
        if (held) {
            UUID next=UUID.randomUUID();
            String newKey=run.part.name+TAIL+next;
            if (paper) ToolRatings.updatePaper(f.stack(),newKey,rest.ticket());
            else {
                var updated=grants.copy();
                // Keep the original face and redstone edge latch.
                var state=updated.getCompound(parent);
                state.merge(rest.ticket());
                updated.remove(parent);
                updated.put(newKey,state);
                if (!MiningGrants.store(f,updated)) return ItemStack.EMPTY;
            }
            data.paused.remove(id);
            data.paused.put(next,rest);
        } else data.live.put(id,rest);
        data.paused.put(issued,piece);
        dirty(f.level());
        return result;
    }

    static ItemStack detach(Focus f,String key,CompoundTag grants) {
        var data=book(f.level());
        var id=token(key);
        var run=data.paused.get(id);
        if (run==null || !key.equals(run.part.name+TAIL+id)) return ItemStack.EMPTY;
        var next=grants.copy();
        next.remove(key);
        if (!MiningGrants.store(f,next)) return ItemStack.EMPTY;
        data.paused.remove(id);
        dirty(f.level());
        return data.seal(run);
    }

    // Rotate the ticket on each transfer. A stale paper cannot resume a run
    // already handed to a different item, even before the new item fires.
    static boolean give(Focus f,String key) {
        var data=book(f.level());
        var id=token(key);
        var run=data.paused.get(id);
        if (run==null || !key.equals(run.part.name+TAIL+id)) return false;
        if (f.target() instanceof LivingEntity user)
            return resume(key,user,null,null,true,null,null);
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
    static boolean resume(String key,LivingEntity user,BlockPos pos,Direction face,boolean aimed,Item host,BurstOrigin origin) {
        if (!(user.level() instanceof ServerLevel level)) return false;
        var data=book(level);
        var id=token(key);
        var run=data.paused.get(id);
        if (run==null || !key.equals(run.part.name+TAIL+id)) return false;
        data.paused.remove(id);
        run.origin=origin;
        TriggerRoutes.detach(run.sample);
        UseGrants.unbind(run.sample);
        run.bind(user,pos,face,aimed,host);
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
            BlockHarvest.drop(level,pos,data.seal(run));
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
            if (!run.emit(owner,null,-1)) {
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
        if (!held && run.origin!=null) run.origin.save(row);
        if (!held && run.host!=null) row.putString("host",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(run.host).toString());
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
            run.origin=BurstOrigin.load(row);
            if (part==Part.HOLD_COOLDOWN && row.contains("host")) {
                var id=net.minecraft.resources.ResourceLocation.tryParse(row.getString("host"));
                if (id!=null) run.host=net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            }
            run.cursor=row.getInt("cursor");
            run.delay=row.getInt("delay");
            // Only a single isolated frame can be sealed before its first emission.
            if (run.cursor<0 || run.cursor>=run.times.length || run.delay<0
                    || run.cursor==0 && run.times.length!=1) continue;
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
