package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.abovethememe.photo.Photos;

import java.util.*;

/** The long-lived part of the journal. Each incident is stored once. All indices hold only IDs
 * and are rebuilt from the save, never from nearby entities or material/name guesses. */
final class InkArchive {
    private static final int FORMAT=1;
    private static final long DAY=24000;
    private static long budget() { return 1024L*1024*ServerConfig.AUTHOR_BRUSH_HISTORY_MIB.get(); }
    private static InkArchive active;
    private MinecraftServer server;
    private final Runnable dirty;
    private int next=1;
    private long bytes;
    private final Map<Integer,RealityLogEntry> entries=new LinkedHashMap<>();
    private final Map<Integer,Long> sizes=new HashMap<>();
    private final NavigableSet<Integer> ordinary=new TreeSet<>(), important=new TreeSet<>();
    private final Map<Place,NavigableSet<Integer>> places=new HashMap<>(), pins=new HashMap<>();
    private final Map<String,LinkedHashSet<Integer>> actions=new HashMap<>();
    private final Map<UUID,NavigableSet<Integer>> actors=new HashMap<>();
    private final Set<Integer> pending=new HashSet<>(), memorials=new HashSet<>();
    // Links are shared references. Pinning the arrow and its fatal wound separately
    // must not duplicate a body or release it when just one of the pins is removed.
    private final Map<Integer,Set<Integer>> evidence=new HashMap<>();
    private final Map<Integer,Integer> retained=new HashMap<>();
    final ListTag futures=new ListTag();
    private final FutureBook promises=new FutureBook();
    static FutureBook book(MinecraftServer server) {
        return active!=null && active.server==server?active.promises:null;
    }

    private record Place(String dimension,int x,int z) {
        static Place of(String dimension,BlockPos p) { return new Place(dimension,p.getX()>>4,p.getZ()>>4); }
    }

    InkArchive(Runnable dirty) { this.dirty=dirty; }

    static int attach(MinecraftServer server) {
        active=InkLedger.get(server);
        active.server=server;
        return active.next;
    }

    static MinecraftServer server() { return active==null?null:active.server; }

    static void detach() {
        LifeHistory.clear();
        LiveScene.clear();
        BlastHistory.clear();
        if (active!=null) active.server=null;
        active=null;
    }

    static void tick(MinecraftServer server) {
        if (active==null || active.server!=server) return;
        LiveScene.tick(server);
        BlastHistory.tick();
        LifeHistory.finishTick();
        InkFuture.tick(server,active.futures);
        active.promises.tick(server);
        if (!active.memorials.isEmpty() && server.overworld().getGameTime()%20==0) {
            for (int id:List.copyOf(active.memorials)) {
                var e=active.entries.get(id);
                if (e!=null) InkFuture.bloom(server,e);
            }
        }
        active.account();
        long now=server.overworld().getGameTime();
        if (now%200==0 || active.bytes>budget()) active.prune(now);
    }

    private static final String PRINT="abovethememe:photo_studio";
    static boolean visible(ServerPlayer viewer,RealityLogEntry e) {
        if (!PRINT.equals(e.dimensionId())) return viewer==null || viewer.level().dimension()!=Photos.STUDIO;
        String page=e.meta().getString("inkPrint");
        return !page.isEmpty() && page.equals(Photos.pageOf(viewer));
    }
    private static boolean onPage(RealityLogEntry e,String page) {
        return !PRINT.equals(e.dimensionId()) || !page.isEmpty() && page.equals(e.meta().getString("inkPrint"));
    }
    static void record(RealityLogEntry e) {
        var book=active;
        if (book==null) return;
        book.next=Math.max(e.id()+1,book.next);
        if (PRINT.equals(e.dimensionId())) {
            String page=Photos.pageAt(e.originPos());
            if (page.isEmpty()) return;
            e.meta().putString("inkPrint",page);
        }
        switch (e.category()) {
            case DEATH, DAMAGE, EXPLOSION, TERRAIN, TARGET, ANOMALY, ENTITY, ITEM -> {}
            case STORY -> { if (!e.meta().getBoolean("trade") && !InkGrudge.memory(e)) return; }
            case SPAWN -> { if (!e.meta().getBoolean("memorable")) return; }
            default -> { return; }
        }
        var meta=e.meta();
        var level=book.server.overworld();
        meta.putLong("storyTick",level.getGameTime());
        var scene=RealityLogRewriter.resolveDim(book.server,e.dimensionId());
        meta.putLong("storyDay",scene==null?level.getDayTime():scene.getDayTime());
        if (!meta.contains("originalLine")) meta.putString("originalLine",e.text());
        book.index(e);
        changed(e);
    }

    static void retarget(RealityLogEntry e,int index,UUID id) {
        UUID old=null;
        if (index==e.entityUuids().size()) e.entityUuids().add(id);
        else old=e.entityUuids().set(index,id);
        if (id.equals(old) || active==null || active.entries.get(e.id())!=e) return;
        if (old!=null && !e.entityUuids().contains(old)) unlink(active.actors,old,e.id());
        active.actors.computeIfAbsent(id,k->new TreeSet<>()).add(e.id());
        changed(e);
    }
    static void changed(RealityLogEntry e) {
        if (active==null || !active.entries.containsKey(e.id())) return;
        active.pending.add(e.id());
        mark();
    }

    static void keep(RealityLogEntry e,boolean value) {
        if (active==null || active.entries.get(e.id())!=e) throw InkSentence.error("这一页不在往事中");
        if (e.meta().getBoolean("kept")==value) return;
        active.protect(e,value);
        e.meta().putBoolean("kept",value);
        active.pinIndex(e,value);
        changed(e);
    }
    private Set<Integer> links(RealityLogEntry e) {
        Set<Integer> ids=new HashSet<>();
        ids.add(e.id());
        var action=actions.get(e.meta().getString("inkAction"));
        if (action!=null) for (int id:action) {
            var r=entries.get(id);
            if (r!=null && !r.redacted() && !r.locked() && e.dimensionId().equals(r.dimensionId())
                    && e.meta().getString("inkPrint").equals(r.meta().getString("inkPrint"))) ids.add(id);
        }
        for (int id:List.copyOf(ids)) {
            var source=entries.get(id);
            if (source==null || !source.meta().contains("lastDeal")) continue;
            var receipt=entries.get(source.meta().getInt("lastDeal"));
            if (receipt!=null && !receipt.redacted() && receipt.meta().getBoolean("trade")
                    && !receipt.entityUuids().isEmpty() && !source.entityUuids().isEmpty()
                    && receipt.entityUuids().get(0).equals(source.entityUuids().get(0))
                    && source.dimensionId().equals(receipt.dimensionId())) ids.add(receipt.id());
        }
        return ids;
    }
    private void protect(RealityLogEntry e,boolean enable) {
        if (enable && evidence.containsKey(e.id())) return;
        var ids=enable?links(e):evidence.remove(e.id());
        if (ids==null) return;
        if (enable) evidence.put(e.id(),ids);
        for (int id:ids) {
            int n=retained.getOrDefault(id,0)+(enable?1:-1);
            if (n>0) retained.put(id,n); else retained.remove(id);
            pending.add(id);
        }
    }
    static String footprint(RealityLogEntry e) {
        if (active==null) throw InkSentence.error("往事尚未打开");
        var bundle=active.evidence.get(e.id());
        if (bundle==null) bundle=active.links(e);
        long size=bundle.stream().map(active.entries::get).filter(Objects::nonNull).mapToLong(InkArchive::estimate).sum();
        return "原稿与关联证据共 "+bundle.size()+" 条 · 约 "+Math.max(1,(size+1023)/1024)+" KiB";
    }
    private void pinIndex(RealityLogEntry e,boolean value) {
        for (var place:placesOf(e)) {
            if (value) pins.computeIfAbsent(place,k->new TreeSet<>()).add(e.id());
            else unlink(pins,place,e.id());
        }
    }

    static void mark() { if (active!=null) active.dirty.run(); }
    static ListTag plans() {
        if (active==null) throw InkSentence.error("往事尚未打开");
        return active.futures;
    }

    static RealityLogEntry find(int id) { return active==null?null:active.entries.get(id); }

    private void index(RealityLogEntry e) {
        entries.put(e.id(),e);
        BlastHistory.watch(e);
        if (e.meta().getBoolean("kept")) pinIndex(e,true);
        next=Math.max(next,e.id()+1);
        for (var k:placesOf(e)) places.computeIfAbsent(k,key->new TreeSet<>()).add(e.id());
        for (var id:e.entityUuids()) actors.computeIfAbsent(id,k->new TreeSet<>()).add(e.id());
        String action=e.meta().getString("inkAction");
        if (!action.isEmpty()) actions.computeIfAbsent(action,k->new LinkedHashSet<>()).add(e.id());
        pending.add(e.id());
    }

    private static Set<Place> placesOf(RealityLogEntry e) {
        Set<Place> result=new HashSet<>();
        String dim=e.dimensionId();
        result.add(Place.of(dim,e.originPos()));
        if (e.meta().contains("launch")) result.add(Place.of(dim,BlockPos.of(e.meta().getLong("launch"))));
        if (e.category()==RealityLogEntry.Category.EXPLOSION || e.category()==RealityLogEntry.Category.TERRAIN) {
            var blocks=e.meta().getList(e.category()==RealityLogEntry.Category.EXPLOSION?"explosionBlocks":"terrain",Tag.TAG_COMPOUND);
            for (int i=0;i<blocks.size();i++) result.add(Place.of(dim,BlastHistory.pos(blocks.getCompound(i))));
        }
        return result;
    }

    static void extend(RealityLogEntry event,BlockPos pos) {
        if (active==null || active.entries.get(event.id())!=event) return;
        var key=Place.of(event.dimensionId(),pos);
        active.places.computeIfAbsent(key,k->new TreeSet<>()).add(event.id());
        if (event.meta().getBoolean("kept")) active.pins.computeIfAbsent(key,k->new TreeSet<>()).add(event.id());
        changed(event);
    }

    private static boolean readable(ServerPlayer writer,RealityLogEntry e) {
        return e!=null && !e.redacted() && !e.locked() && visible(writer,e)
                && e.dimensionId().equals(writer.serverLevel().dimension().location().toString());
    }
    static RealityLogEntry history(ServerPlayer writer,UUID who,RealityLogEntry open,String direction) {
        if (active==null || open!=null && !open.entityUuids().contains(who)) return null;
        var ids=active.actors.get(who);
        if (ids==null) return null;
        var range=open==null || direction.equals("最新")?ids.descendingSet()
                :direction.equals("之前")?ids.headSet(open.id(),false).descendingSet():ids.tailSet(open.id(),false);
        for (int id:range) {
            var e=active.entries.get(id);
            if (readable(writer,e) && e.entityUuids().contains(who)) return e;
        }
        return null;
    }
    static RealityLogEntry at(ServerPlayer writer,BlockPos pos) {
        if (active==null) return null;
        var ids=active.places.get(Place.of(writer.serverLevel().dimension().location().toString(),pos));
        if (ids==null) return null;
        for (int id:ids.descendingSet()) {
            var e=active.entries.get(id);
            if (!readable(writer,e)) continue;
            if (e.originPos().equals(pos)) return e;
            var m=e.meta();
            if (m.contains("launch") && BlockPos.of(m.getLong("launch")).equals(pos)) return e;
            if (e.category()!=RealityLogEntry.Category.TERRAIN && e.category()!=RealityLogEntry.Category.EXPLOSION) continue;
            var blocks=m.getList(e.category()==RealityLogEntry.Category.EXPLOSION?"explosionBlocks":"terrain",Tag.TAG_COMPOUND);
            for (int i=0;i<blocks.size();i++) if (BlastHistory.pos(blocks.getCompound(i)).equals(pos)) return e;
        }
        return null;
    }
    static RealityLogEntry item(ServerPlayer player,net.minecraft.world.item.ItemStack stack,UUID drop) {
        if (active==null) return null;
        var ids=active.actors.get(player.getUUID());
        if (ids==null) return null;
        // An item without an ID is only evidence of a matching receipt. Never choose
        // between two identical receipts or infer ownership after a split/merge.
        RealityLogEntry only=null;
        String name=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        for (int id:ids.descendingSet()) {
            var e=active.entries.get(id);
            if (e==null || e.category()!=RealityLogEntry.Category.ITEM || !readable(player,e)) continue;
            var m=e.meta();
            if (drop!=null) {
                if (m.hasUUID("groundItem") && drop.equals(m.getUUID("groundItem"))) return e;
                continue;
            }
            if (m.hasUUID("groundItem") || !m.getString("itemId").equals(name) || m.getInt("itemCount")!=stack.getCount()) continue;
            try { if (!QuillPort.identical(stack,RealityLogRewriter.loggedSample(e))) continue; }
            catch (InkSentence.Mistake missing) { continue; }
            if (only!=null) return null;
            only=e;
        }
        return only;
    }

    private void account() {
        if (pending.isEmpty()) return;
        for (int id:pending) {
            var e=entries.get(id);
            if (e==null) continue;
            bytes-=sizes.getOrDefault(id,0L);
            ordinary.remove(id);
            important.remove(id);
            sizes.remove(id);
            if (e.meta().contains("blossom")) memorials.add(id);
            else memorials.remove(id);
            if (retained.containsKey(id) || memorials.contains(id)) continue;
            long cost=estimate(e);
            sizes.put(id,cost);
            bytes+=cost;
            switch(e.category()) {
                case DEATH, ANOMALY, TERRAIN, EXPLOSION, STORY -> important.add(id);
                default -> ordinary.add(id);
            }
        }
        pending.clear();
    }

    static long estimate(RealityLogEntry e) {
        return 768L+2L*e.text().length()+e.meta().sizeInBytes()+96L*e.entityUuids().size();
    }

    private void remove(RealityLogEntry e) {
        int id=e.id();
        entries.remove(id);
        bytes-=sizes.getOrDefault(id,0L);
        sizes.remove(id);
        pending.remove(id);
        memorials.remove(id);
        ordinary.remove(id);
        important.remove(id);
        BlastHistory.forget(e);
        if (e.meta().getBoolean("kept")) {
            protect(e,false);
            pinIndex(e,false);
        }
        for (var k:placesOf(e)) unlink(places,k,id);
        for (var actor:e.entityUuids()) unlink(actors,actor,id);
        unlink(actions,e.meta().getString("inkAction"),id);
        dirty.run();
    }

    static void forgetPrint(String page) {
        if (active==null || page.isEmpty()) return;
        for (var e:active.entries.values().stream().filter(e->page.equals(e.meta().getString("inkPrint"))).toList())
            active.remove(e);
        active.promises.forget(page);
        if (active.futures.removeIf(t->page.equals(((CompoundTag)t).getString("inkPrint")))) mark();
    }

    private void prune(long now) {
        int left=128;
        long limit=budget();
        for (var group:List.of(ordinary,important)) {
            long since=now-(group==important?ServerConfig.AUTHOR_BRUSH_HISTORY_IMPORTANT_DAYS.get():ServerConfig.AUTHOR_BRUSH_HISTORY_DAYS.get())*DAY;
            while (left>0 && !group.isEmpty()) {
                var e=entries.get(group.first());
                if (bytes<=limit && e.meta().getLong("storyTick")>=since) break;
                remove(e);
                left--;
            }
        }
    }

    private static <K> void unlink(Map<K,? extends Set<Integer>> index,K key,int id) {
        var set=index.get(key);
        if (set!=null && set.remove(id) && set.isEmpty()) index.remove(key);
    }

    static List<RealityLogEntry> action(String dim,String key) {
        if (active==null || key.isEmpty()) return List.of();
        var ids=active.actions.get(key);
        return ids==null?List.of():ids.stream().map(active.entries::get).filter(Objects::nonNull)
                .filter(e->dim.equals(e.dimensionId())).toList();
    }
    static List<RealityLogEntry> related(RealityLogEntry e) {
        return action(e.dimensionId(),e.meta().getString("inkAction"));
    }
    static List<RealityLogEntry> of(UUID entity,int limit) {
        if (active==null) return List.of();
        var ids=active.actors.get(entity);
        return ids==null?List.of():ids.descendingSet().stream().map(active.entries::get)
                .filter(e->e!=null && e.entityUuids().contains(entity)).limit(limit).toList();
    }
    static List<RealityLogEntry> near(ServerLevel level,BlockPos pos,int radius,int limit) {
        return active==null?List.of():active.nearBy(active.places,level,pos,radius,limit,null);
    }
    static List<RealityLogEntry> pinned(ServerLevel level,BlockPos pos,int radius,int limit) {
        return active==null || active.pins.isEmpty()?List.of():active.nearBy(active.pins,level,pos,radius,limit,null);
    }
    static List<RealityLogEntry> atScene(ServerLevel level,BlockPos pos,int radius,RealityLogEntry.Category type) {
        return active==null?List.of():active.nearBy(active.places,level,pos,radius,Integer.MAX_VALUE,type);
    }
    private List<RealityLogEntry> nearBy(Map<Place,NavigableSet<Integer>> index,ServerLevel level,BlockPos pos,int radius,
                                        int limit,RealityLogEntry.Category type) {
        String dim=level.dimension().location().toString();
        var ids=new TreeSet<Integer>();
        String page=PRINT.equals(dim)?Photos.pageAt(pos):"";
        for (int x=(pos.getX()-radius)>>4;x<=(pos.getX()+radius)>>4;x++) {
            for (int z=(pos.getZ()-radius)>>4;z<=(pos.getZ()+radius)>>4;z++) {
                var set=index.get(new Place(dim,x,z));
                if (set==null) continue;
                for (int id:set.descendingSet()) {
                    if (ids.size()>=limit && id<ids.first()) break;
                    var e=entries.get(id);
                    if (e==null || type!=null && type!=e.category() || e.redacted()
                            || !onPage(e,page) || point(e,pos).distSqr(pos)>radius*radius) continue;
                    ids.add(id);
                    if (ids.size()>limit) ids.pollFirst();
                }
            }
        }
        return ids.descendingSet().stream().map(entries::get).toList();
    }
    // Seek from the page the player actually has open. Taking the newest 256 rows first
    // made an old, deliberately kept page a dead end in busy settlements.
    static RealityLogEntry turn(ServerPlayer player,RealityLogEntry current,String direction) {
        if (active==null) return null;
        boolean forward=direction.equals("之后");
        int pivot=switch(direction) {
            case "之前","之后" -> current.id();
            case "最新" -> Integer.MAX_VALUE;
            default -> throw InkSentence.error("翻页可选之前、之后或最新");
        };
        BlockPos center=point(current,player.blockPosition());
        RealityLogEntry best=null;
        var dim=current.dimensionId();
        for (int x=(center.getX()-7)>>4;x<=(center.getX()+7)>>4;x++) {
            for (int z=(center.getZ()-7)>>4;z<=(center.getZ()+7)>>4;z++) {
                best=active.closest(player,active.places.get(new Place(dim,x,z)),center,7,pivot,forward,best);
            }
        }
        if (!current.entityUuids().isEmpty())
            best=active.closest(player,active.actors.get(current.entityUuids().get(0)),center,48,pivot,forward,best);
        return best;
    }
    private RealityLogEntry closest(ServerPlayer player,NavigableSet<Integer> ids,BlockPos center,int radius,
                                    int pivot,boolean forward,RealityLogEntry best) {
        if (ids==null) return best;
        var range=forward?ids.tailSet(pivot,false):ids.headSet(pivot,false).descendingSet();
        String dim=player.serverLevel().dimension().location().toString();
        for (int id:range) {
            if (best!=null && (forward?id>=best.id():id<=best.id())) break;
            var e=entries.get(id);
            if (e!=null && !e.locked() && !e.redacted() && dim.equals(e.dimensionId()) && visible(player,e)
                    && point(e,center).distSqr(center)<=radius*radius) return e;
        }
        return best;
    }
    static BlockPos point(RealityLogEntry e,BlockPos from) {
        var best=e.originPos();
        if (e.meta().contains("launch")) {
            var pos=BlockPos.of(e.meta().getLong("launch"));
            if (pos.distSqr(from)<best.distSqr(from)) best=pos;
        }
        if (e.category()==RealityLogEntry.Category.EXPLOSION && best.distSqr(from)>64) {
            var blocks=e.meta().getList("explosionBlocks",Tag.TAG_COMPOUND);
            for (int i=0;i<blocks.size();i++) {
                var at=BlastHistory.pos(blocks.getCompound(i));
                if (at.distSqr(from)<best.distSqr(from)) best=at;
            }
        }
        return best;
    }

    CompoundTag write(CompoundTag tag) {
        tag.putInt("format",FORMAT);
        tag.putInt("next",next);
        tag.put("future",futures.copy());
        promises.save(tag);
        var rows=new ListTag();
        for (var e:entries.values()) {
            var t=new CompoundTag();
            t.putInt("id",e.id());
            t.putString("kind",e.category().name());
            t.putString("stamp",e.timestamp());
            t.putString("line",e.text());
            t.putString("dim",e.dimensionId());
            t.putLong("at",e.originPos().asLong());
            t.putBoolean("lock",e.rawLock());
            t.putBoolean("erased",e.redacted());
            int i=0;
            for (var actor:e.entityUuids()) t.putUUID("who"+i++,actor);
            t.put("details",e.meta().copy());
            rows.add(t);
        }
        tag.put("events",rows);
        return tag;
    }
    void read(CompoundTag tag) {
        if (tag.getInt("format")!=FORMAT) return;
        next=Math.max(1,tag.getInt("next"));
        futures.addAll(tag.getList("future",Tag.TAG_COMPOUND));
        promises.load(tag);
        var rows=tag.getList("events",Tag.TAG_COMPOUND);
        for (int j=0;j<rows.size();j++) {
            var t=rows.getCompound(j);
            int id=t.getInt("id");
            if (id<=0 || entries.containsKey(id) || !t.contains("details")) continue;
            try {
                var actors=new ArrayList<UUID>();
                for (int n=0;t.hasUUID("who"+n);n++) actors.add(t.getUUID("who"+n));
                index(new RealityLogEntry(id,RealityLogEntry.Category.valueOf(t.getString("kind")),
                        t.getString("stamp"),t.getString("line"),t.getBoolean("lock"),t.getBoolean("erased"),
                        t.getString("dim"),BlockPos.of(t.getLong("at")),actors,t.getCompound("details")));
            } catch (IllegalArgumentException e) {
                AboveTheMemeMod.LOGGER.warn("Skipping unreadable ink history record {}",id,e);
            }
        }
        for (var e:entries.values()) if (e.meta().getBoolean("kept")) protect(e,true);
        account();
    }
}
