package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.photo.Photos;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

import static com.abovethememe.core.authorbrush.FutureLine.When;
import static com.abovethememe.core.authorbrush.InkSentence.error;

/** One ledger per save. Store decisions, not entity references. No client can report a trigger. */
final class FutureBook {
    static final String PAGE="未来", REMOVE="撤回未来=", REVISE="改写未来=";
    private final Map<UUID,LinkedHashMap<Integer,Promise>> byPlayer=new HashMap<>();
    private final Map<UUID,EnumSet<When>> edges=new HashMap<>();
    private final Map<UUID,EnumSet<When>> last=new HashMap<>();
    private int next=1;
    private boolean executing;

    static class Promise {
        final int id;
        final UUID actor,writer;
        final String name,line,print,world;
        final BlockPos here;
        final FutureLine rule;
        final Map<String,UUID> names=new HashMap<>();
        int matches;
        String failure="";
        Set<UUID> near;

        Promise(int id,UUID actor,UUID writer,String name,String line,String print,String world,BlockPos here) {
            this.id=id; this.actor=actor; this.writer=writer; this.name=name; this.line=line;
            this.print=print; this.world=world; this.here=here;
            rule=FutureLine.parse(line);
        }
        boolean page(ServerPlayer p) {
            return p.level().dimension()==Photos.STUDIO ? !print.isEmpty() && print.equals(Photos.pageOf(p)) : print.isEmpty();
        }
        boolean accessible(ServerPlayer p,ServerPlayer subject) {
            return page(p) && (actor.equals(subject.getUUID()) || p==subject && writer.equals(p.getUUID()));
        }
        CompoundTag save() {
            var tag=new CompoundTag();
            tag.putInt("id",id);
            tag.putUUID("actor",actor);
            tag.putUUID("writer",writer);
            tag.putString("name",name);
            tag.putString("line",line);
            tag.putString("print",print);
            tag.putString("world",world);
            tag.putLong("here",here.asLong());
            tag.putInt("matches",matches);
            var pins=new CompoundTag();
            names.forEach((key,id)->pins.putUUID(key,id));
            tag.put("people",pins);
            return tag;
        }
        static Promise load(CompoundTag tag) {
            var entry=new Promise(tag.getInt("id"),tag.getUUID("actor"),tag.getUUID("writer"),tag.getString("name"),
                    tag.getString("line"),tag.getString("print"),tag.getString("world"),BlockPos.of(tag.getLong("here")));
            entry.matches=Math.max(0,Math.min(entry.rule.interval()-1,tag.getInt("matches")));
            var people=tag.getCompound("people");
            for (String key:people.getAllKeys()) if (people.hasUUID(key)) entry.names.put(key,people.getUUID(key));
            return entry;
        }
    }
    static final class Event {
        final When when;
        final ServerPlayer player;
        LivingEntity other;
        ItemStack item=ItemStack.EMPTY;
        BlockState block;
        BlockPos at;
        net.minecraft.world.entity.projectile.Projectile shot;
        AbstractContainerMenu menu;
        String cause="";
        float amount;
        boolean cancel;
        Event(When when,ServerPlayer player) { this.when=when;this.player=player; }
        Event with(LivingEntity who) {other=who;return this;}
        Event with(ItemStack stack) {item=stack;return this;}
        Event at(BlockPos pos,BlockState state) {at=pos.immutable();block=state;return this;}
        Event shot(net.minecraft.world.entity.projectile.Projectile projectile) {shot=projectile;return this;}
        Event with(AbstractContainerMenu box) {menu=box;return this;}
        Event hit(float value,String type) {amount=value;cause=type;return this;}
        boolean fire() {
            var book=InkArchive.book(player.serverLevel().getServer());
            if (book!=null) book.fire(this);
            return cancel;
        }
    }

    private void add(Promise p) {
        byPlayer.computeIfAbsent(p.actor,k->new LinkedHashMap<>()).put(p.id,p);
        next=Math.max(next,p.id+1);
        if (p.rule.when().edge()) edges.computeIfAbsent(p.actor,k->EnumSet.noneOf(When.class)).add(p.rule.when());
    }
    private void remove(Promise p) {
        var rows=byPlayer.get(p.actor);
        if (rows==null || !rows.remove(p.id,p)) return;
        if (rows.isEmpty()) byPlayer.remove(p.actor);
        var watch=edges.get(p.actor);
        if (watch!=null && rows.values().stream().noneMatch(q->q.rule.when()==p.rule.when())) {
            watch.remove(p.rule.when());
            if (watch.isEmpty()) { edges.remove(p.actor); last.remove(p.actor); }
        }
        InkArchive.mark();
    }
    void forget(String page) {
        byPlayer.values().stream().flatMap(m->m.values().stream()).filter(p->page.equals(p.print)).toList().forEach(this::remove);
    }
    void save(CompoundTag tag) {
        var items=new ListTag();
        byPlayer.values().forEach(m->m.values().forEach(p->items.add(p.save())));
        tag.put("playerFutures",items);
        tag.putInt("nextFuture",next);
    }
    void load(CompoundTag tag) {
        next=Math.max(1,tag.getInt("nextFuture"));
        var list=tag.getList("playerFutures",Tag.TAG_COMPOUND);
        for (int i=0;i<list.size();i++) {
            var row=list.getCompound(i);
            try {
                if (row.getInt("id")>0 && row.hasUUID("actor") && row.hasUUID("writer")) add(Promise.load(row));
            } catch (IllegalArgumentException ex) {
                AboveTheMemeMod.LOGGER.warn("Unreadable ink promise #{} skipped: {}",row.getInt("id"),ex.getMessage());
            }
        }
    }

    /** A person can be revisited in the field. The writer can also recall their own
     * lines from the self page while the original person is away. */
    List<String> lines(ServerPlayer writer,ServerPlayer subject,int before) {
        var output=new ArrayList<String>();
        var all=byPlayer.values().stream().flatMap(m->m.values().stream())
                .filter(p->p.id<before && p.accessible(writer,subject))
                .sorted(Comparator.comparingInt((Promise p)->p.id).reversed()).limit(13).toList();
        for (int i=0;i<Math.min(12,all.size());i++) {
            var p=all.get(i);
            String status=p.failure.isBlank()?(p.rule.interval()>1?p.matches+"/"+p.rule.interval():""):p.failure;
            output.add("@future\t"+p.id+"\t"+p.name+"\t"+p.line+"\t"+status);
        }
        if (all.size()>12) output.add("@earlier\t"+all.get(11).id);
        return output;
    }
    static boolean accepts(String line) {
        return FutureLine.starts(line) || line.startsWith(REMOVE) || line.startsWith(REVISE);
    }
    String write(ServerPlayer writer,ServerPlayer subject,String request) {
        Promise old=null;
        String text=request.strip();
        if (text.startsWith(REMOVE) || text.startsWith(REVISE)) {
            boolean erase=text.startsWith(REMOVE);
            var parts=text.substring(REMOVE.length()).split("\\|",2);
            int id=InkSentence.integer(parts[0],1,Integer.MAX_VALUE);
            for (var rows:byPlayer.values()) {
                var found=rows.get(id);
                if (found!=null && found.accessible(writer,subject)) {old=found;break;}
            }
            if (old==null) throw error("未来已经改过或应验，重新翻阅这一页");
            if (erase) {
                if (parts.length!=1) throw error("选中要撤回的那一句");
                remove(old);
                return "「"+old.name+"」的这一句已收回";
            }
            if (parts.length!=2) throw error("写下修改后的未来");
            text=parts[1].strip();
        }
        var sl=subject.serverLevel();
        String print=sl.dimension()==Photos.STUDIO?Photos.pageOf(subject):"";
        if (sl.dimension()==Photos.STUDIO && (print.isBlank() || !print.equals(Photos.pageOf(writer)))) throw error("他们不在这张相片里");
        var p=new Promise(next,old==null?subject.getUUID():old.actor,writer.getUUID(),
                old==null?subject.getName().getString():old.name,text,print,
                old==null?sl.dimension().location().toString():old.world,old==null?subject.blockPosition():old.here);
        FutureOutcomes.validate(p,writer,subject,old);
        for (var q:byPlayer.getOrDefault(p.actor,new LinkedHashMap<>()).values()) {
            if (q!=old && q.writer.equals(p.writer) && q.print.equals(p.print) && q.rule.equals(p.rule) && q.names.equals(p.names))
                throw error("这一句已经在「已写」里");
        }
        if (old!=null) remove(old);
        add(p);
        if (p.actor.equals(subject.getUUID()) && p.rule.when().edge()) baseline(subject,p);
        InkArchive.mark();
        return "「"+p.name+"」的未来已落笔";
    }
    static boolean watching(ServerPlayer p) {
        var book=InkArchive.book(p.serverLevel().getServer());
        return book!=null && !book.executing && book.byPlayer.containsKey(p.getUUID());
    }
    private void fire(Event e) {
        if (executing || byPlayer.isEmpty() || !ServerConfig.AUTHOR_BRUSH_ENABLED.get()) return;
        var who=e.player.getUUID();
        var rows=byPlayer.get(who);
        if (rows==null) return;
        if (e.when==When.OUT || e.when==When.DIM || e.when==When.IN || e.when==When.RESPAWN) {
            last.remove(who);
            rows.values().forEach(p->p.near=null);
        }
        for (Promise p:List.copyOf(rows.values())) {
            if (p.rule.when()==e.when && p.page(e.player)) run(p,e);
            if (e.cancel) break;
        }
    }
    private void run(Promise p,Event e) {
        if (executing || !ServerConfig.AUTHOR_BRUSH_ENABLED.get()) return;
        executing=true;
        try {
            if (!FutureOutcomes.matches(p,e)) return;
            if (p.matches+1<p.rule.interval()) {
                p.matches++;
                InkArchive.mark();
                return;
            }
            FutureOutcomes.apply(p,e);
            if (p.rule.once()) remove(p);
            else if (p.matches!=0) {p.matches=0;InkArchive.mark();}
            p.failure="";
        } catch (InkSentence.Mistake unavailable) {
            // No suitable substitute or recipient. Keep a one-shot until it can take effect.
            String note=unavailable.getMessage().replaceAll("\\p{Cntrl}"," ");
            p.failure=note.substring(0,Math.min(note.length(),80));
        } catch (RuntimeException failure) {
            if (p.failure.isEmpty()) AboveTheMemeMod.LOGGER.warn("Cannot apply ink promise #{}",p.id,failure);
            p.failure="上次未能兑现";
        } finally {executing=false;}
    }

    private static EnumSet<When> state(ServerPlayer p) {
        var s=EnumSet.noneOf(When.class);
        s.add(p.isSleeping()?When.SLEEP:When.WAKE);
        s.add(p.isShiftKeyDown()?When.SNEAK:When.STAND);
        s.add(p.isInWater()?When.WATER:When.DRY);
        s.add(p.isPassenger()?When.RIDE:When.DISMOUNT);
        if (p.isOnFire()) s.add(When.BURN);
        if (p.isSprinting()) s.add(When.RUN);
        if (p.onGround()) s.add(When.LAND);
        s.add(Math.floorMod(p.serverLevel().getDayTime(),24000L)<13000?When.DAWN:When.DUSK);
        return s;
    }
    private void baseline(ServerPlayer subject,Promise p) {
        last.putIfAbsent(subject.getUUID(),state(subject));
        if (p.rule.when()==When.MEET) p.near=new HashSet<>(neighbors(subject).keySet());
    }
    private static Map<UUID,LivingEntity> neighbors(ServerPlayer subject) {
        var result=new LinkedHashMap<UUID,LivingEntity>();
        var around=subject.level().getEntitiesOfClass(LivingEntity.class,subject.getBoundingBox().inflate(4),
                b->b!=subject && b.isAlive() && !b.isSpectator() && subject.distanceToSqr(b)<=16);
        around.sort(Comparator.comparingDouble(b->subject.distanceToSqr(b)));
        for (var body:around) result.put(body.getUUID(),body);
        return result;
    }
    void tick(MinecraftServer server) {
        if (edges.isEmpty()) return;
        for (var id:List.copyOf(edges.keySet())) {
            var subject=server.getPlayerList().getPlayer(id);
            if (subject==null || !subject.isAlive()) {last.remove(id);continue;}
            var now=state(subject);
            var was=last.put(id,now.clone());
            if (was==null) continue;
            var watch=edges.get(id);
            if (watch==null) continue;
            now.removeAll(was);
            now.retainAll(watch);
            for (When kind:now) fire(new Event(kind,subject));
            if (watch.contains(When.MEET) && subject.tickCount%4==0 && byPlayer.containsKey(id)) {
                Map<UUID,LivingEntity> neighbors=neighbors(subject);
                for (Promise p:List.copyOf(byPlayer.get(id).values())) {
                    if (p.rule.when()!=When.MEET || !p.page(subject)) continue;
                    var prev=p.near;
                    p.near=new HashSet<>(neighbors.keySet());
                    if (prev==null) continue;
                    for (var row:neighbors.entrySet()) {
                        if (prev.contains(row.getKey())) continue;
                        run(p,new Event(When.MEET,subject).with(row.getValue()));
                        if (!byPlayer.containsKey(id) || !byPlayer.get(id).containsKey(p.id)) break;
                    }
                }
            }
        }
    }
}
