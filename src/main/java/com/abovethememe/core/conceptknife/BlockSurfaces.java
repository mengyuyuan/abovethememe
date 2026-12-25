package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.BlockMechanicManager.BlockSeverSavedData;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Store the properties of individual units. Never duplicate the block, inventory or tool.
 * Each placed unit keeps its own paper identities when two slabs merge. */
public final class BlockSurfaces {
    private static final String TAG="above$blockSurfaces";
    final FollowFields sensors=new FollowFields();
    private final Map<Long,Site> sites=new HashMap<>();
    private final Map<Long,Set<Long>> chunks=new HashMap<>();
    private final Map<UUID,Long> orbSites=new HashMap<>();

    private record Site(String host,List<CompoundTag> units) {
        CompoundTag save() {
            var data=new CompoundTag();
            data.putString("host",host);
            var list=new ListTag();
            units.forEach(unit->list.add(unit.copy()));
            data.put("units",list);
            return data;
        }
        static Site read(CompoundTag data) {
            var list=data.getList("units",Tag.TAG_COMPOUND);
            var units=new ArrayList<CompoundTag>();
            for (int i=0;i<list.size();i++) units.add(list.getCompound(i).copy());
            return new Site(data.getString("host"),units);
        }
        String paint() {
            String donor=null;
            for (var unit:units) {
                var list=unit.getList(ItemLooks.LIST,Tag.TAG_STRING);
                for (int i=0;i<list.size();i++) {
                    String source=ItemLooks.paint(list.getString(i));
                    if (source!=null) donor=source;
                }
                if (donor==null && unit.hasUUID(ItemLooks.SKIN)) donor="";
            }
            return donor;
        }
    }

    private static BlockSurfaces get(ServerLevel level) { return ActionSites.get(level).surfaces; }
    private static String id(BlockState state) { return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(); }
    static boolean supported(BlockState state) { return !state.isAir() && state.getRenderShape()==RenderShape.MODEL; }
    static String donor(BlockState state) {
        var item=state.getBlock().asItem();
        return item==net.minecraft.world.item.Items.AIR ? "abovethememe:surface/"+id(state).replace(':','/')
                : BuiltInRegistries.ITEM.getKey(item).toString();
    }

    private void index(long pos,Site value) {
        var old=sites.get(pos);
        if (old!=null) for (var unit:old.units) orbSites.remove(OrbRelations.stamp(unit),pos);
        if (value!=null) for (var unit:value.units) {
            var id=OrbRelations.stamp(unit);
            if (id!=null) orbSites.put(id,pos);
        }
        sensors.index(pos,value==null ? List.of() : value.units);
        long chunk=new ChunkPos(BlockPos.of(pos)).toLong();
        if (value==null) {
            sites.remove(pos);
            var keys=chunks.get(chunk);
            if (keys!=null && keys.remove(pos) && keys.isEmpty()) chunks.remove(chunk);
        } else {
            sites.put(pos,value);
            chunks.computeIfAbsent(chunk,k->new HashSet<>()).add(pos);
        }
    }

    Set<Long> positions() { return sites.keySet(); }
    Set<Long> inChunk(long key) { return chunks.getOrDefault(key,Set.of()); }
    void save(CompoundTag data) {
        if (sites.isEmpty()) return;
        var all=new ListTag();
        sites.forEach((key,site)->{
            var row=site.save();
            row.putLong("pos",key);
            all.add(row);
        });
        data.put(TAG,all);
    }
    void load(CompoundTag data) {
        sites.clear();
        chunks.clear();
        sensors.clear();
        orbSites.clear();
        var all=data.getList(TAG,Tag.TAG_COMPOUND);
        for (int i=0;i<all.size();i++) {
            var row=all.getCompound(i);
            var site=Site.read(row);
            if (!site.units.isEmpty() && !site.host.isEmpty() && row.contains("pos",Tag.TAG_LONG))
                index(row.getLong("pos"),site);
        }
    }
    private static void set(ServerLevel level,BlockPos pos,Site site) {
        if (site!=null) {
            site.units.removeIf(CompoundTag::isEmpty);
            if (site.units.isEmpty()) site=null;
        }
        get(level).index(pos.asLong(),site);
        var data=BlockSeverSavedData.get(level);
        data.setDirty();
        BlockMechanicManager.syncBlockEntryToClients(level,pos,data.getMask(pos),data.getGraft(pos));
    }
    private static Site at(Focus f,boolean create) {
        var state=f.level().getBlockState(f.pos());
        var site=get(f.level()).sites.get(f.pos().asLong());
        if (site!=null && site.host.equals(id(state))) return site;
        return create && supported(state) ? new Site(id(state),new ArrayList<>()) : null;
    }
    private static CompoundTag top(Site site) {
        if (site.units.isEmpty()) site.units.add(new CompoundTag());
        return site.units.get(site.units.size()-1);
    }

    static List<String> mounted(Focus f) { return mounted(f,ItemLooks.LIST); }
    static List<String> mounted(Focus f,String field) {
        var all=new ArrayList<String>();
        var site=at(f,false);
        if (site!=null) for (var unit:site.units)
            for (var key:unit.getList(field,Tag.TAG_STRING)) all.add(key.getAsString());
        return all;
    }

    // Follow sheets travel on the same physical unit through placement,
    // harvesting, slab merging, pistons and falling. They never affect paint.
    static boolean follow(Focus f,String key,boolean add) {
        var state=f.level().getBlockState(f.pos());
        if (state.isAir()) return false;
        var site=at(f,false);
        if (add) {
            if (mounted(f,FollowRules.LIST).contains(key)) return false;
            if (site==null) site=new Site(id(state),new ArrayList<>());
            if (!FollowRules.change(top(site),key,true)) return false;
        } else if (site==null || site.units.stream().noneMatch(unit->FollowRules.change(unit,key,false))) {
            return false;
        }
        set(f.level(),f.pos(),site);
        return true;
    }
    static boolean bare(Focus f) {
        var site=at(f,false);
        return site!=null && site.units.stream().anyMatch(unit->unit.hasUUID(ItemLooks.SKIN));
    }
    static boolean cut(Focus f,UUID token) {
        var site=at(f,true);
        if (site==null || bare(f)) return false;
        top(site).putUUID(ItemLooks.SKIN,token);
        set(f.level(),f.pos(),site);
        return true;
    }
    static boolean take(Focus f,String key) {
        var site=at(f,false);
        if (site==null) return false;
        for (var unit:site.units) {
            var list=unit.getList(ItemLooks.LIST,Tag.TAG_STRING);
            if (!list.remove(StringTag.valueOf(key))) continue;
            if (list.isEmpty()) unit.remove(ItemLooks.LIST);
            set(f.level(),f.pos(),site);
            return true;
        }
        return false;
    }
    static boolean hasCut(Focus f,UUID token,boolean surface) {
        var site=at(f,false);
        if (site==null) return false;
        String field=surface ? ItemLooks.SKIN : ItemLooks.GESTURE;
        for (var unit:site.units) if (unit.hasUUID(field) && token.equals(unit.getUUID(field))) return true;
        return false;
    }

    static boolean give(Focus f,String key,UUID token,boolean surface) {
        var site=at(f,true);
        if (site==null) return false;
        // A surface follows the unit across placement, state changes and piston moves.
        // Check the cut UUID before considering a new layer, including in old saves.
        String field=surface ? ItemLooks.SKIN : ItemLooks.GESTURE;
        for (var unit:site.units) if (unit.hasUUID(field) && token.equals(unit.getUUID(field))) {
            unit.remove(field);
            for (var layer:site.units) ItemLooks.clearDuplicate(layer, token);
            set(f.level(),f.pos(),site);
            return true;
        }
        if (!surface || mounted(f).contains(key)) return false;
        var unit=top(site);
        var list=unit.getList(ItemLooks.LIST,Tag.TAG_STRING);
        list.add(StringTag.valueOf(key));
        unit.put(ItemLooks.LIST,list);
        set(f.level(),f.pos(),site);
        return true;
    }

    static CompoundTag adhesion(ServerLevel level,BlockPos pos,BlockState state) {
        var site=get(level).sites.get(pos.asLong());
        if (site==null || !site.host.equals(id(state))) return null;
        for (int i=site.units.size()-1;i>=0;i--) {
            var unit=site.units.get(i);
            if (unit.contains(Adhesion.GRANT) || unit.contains(Adhesion.HOLE)) return unit;
        }
        return null;
    }
    static void adhesion(Focus f,String key,Tag value) {
        var site=at(f,false);
        if (site==null) site=new Site(id(f.level().getBlockState(f.pos())),new ArrayList<>());
        var unit=adhesion(f.level(),f.pos(),f.level().getBlockState(f.pos()));
        if (unit==null) unit=top(site);
        if (value==null) unit.remove(key);
        else unit.put(key,value);
        set(f.level(),f.pos(),site);
    }

    static BlockPos orbPosition(ServerLevel level,UUID id) {
        Long packed=get(level).orbSites.get(id);
        return packed==null ? null : BlockPos.of(packed);
    }
    static List<CompoundTag> orbUnits(ServerLevel level,BlockPos pos) {
        var site=get(level).sites.get(pos.asLong());
        return site==null ? null : site.units;
    }
    static void orb(ServerLevel level,BlockPos pos,UUID token,CompoundTag tag) {
        var store=get(level);
        var site=store.sites.get(pos.asLong());
        if (tag==null && site==null) return;
        // Work on a copy so index() can remove the old stamp before indexing the new one.
        site=site==null ? new Site(id(level.getBlockState(pos)),new ArrayList<>()) : Site.read(site.save());
        if (tag!=null) top(site).put(OrbRelations.MARK,tag);
        else for (var unit:site.units) if (token.equals(OrbRelations.stamp(unit))) unit.remove(OrbRelations.MARK);
        site.units.removeIf(CompoundTag::isEmpty);
        store.index(pos.asLong(),site.units.isEmpty() ? null : site);
        BlockSeverSavedData.get(level).setDirty();
    }

    private static final List<String> FIELDS=List.of(ItemLooks.SKIN,ItemLooks.GESTURE,ItemLooks.LIST,FollowRules.LIST,
            Adhesion.GRANT,Adhesion.HOLE,OrbRelations.MARK);
    static void placed(ServerLevel level,BlockPos pos,ItemStack source,ItemStack held,boolean creative) {
        var data=ConceptRules.data(source);
        if (data==null) return;
        var unit=new CompoundTag();
        for (String key:FIELDS) if (data.contains(key)) unit.put(key,data.get(key).copy());
        OrbRelations.placed(level,unit);
        if (unit.isEmpty()) return;
        String host=id(level.getBlockState(pos));
        var site=get(level).sites.get(pos.asLong());
        if (site==null || !host.equals(site.host)) site=new Site(host,new ArrayList<>());
        site.units.add(unit);
        set(level,pos,site);
        // Creative mode keeps the block item. Transfer the papers just once.
        if (creative && held!=ItemStack.EMPTY) {
            // GameMode restores the count after useOn returns. NeoForge hides data
            // components on empty stacks until that restoration.
            int count=held.getCount();
            if (count==0) held.setCount(1);
            try {
                for (String key:FIELDS) if (unit.contains(key)) ConceptRules.clear(held,key);
            } finally { held.setCount(count); }
        }
    }
    static void snapshot(ServerLevel level,BlockPos pos,Deque<CompoundTag> out) {
        var site=get(level).sites.get(pos.asLong());
        if (site!=null) for (var unit:site.units) out.add(unit.copy());
    }
    static void attach(ItemStack item,CompoundTag unit) {
        var data=ConceptRules.write(item);
        for (String key:FIELDS) if (unit.contains(key)) data.put(key,unit.get(key).copy());
    }
    static void refund(ServerLevel level,BlockPos pos,Iterable<CompoundTag> units) {
        for (var unit:units) {
            if (unit.contains(Adhesion.GRANT)) {
                var paper=Adhesion.sheet(unit.getCompound(Adhesion.GRANT));
                if (!paper.isEmpty()) Block.popResource(level,pos,paper);
            }
            for (var row:unit.getList(ItemLooks.LIST,Tag.TAG_STRING)) {
                var sheet=ItemLooks.refund(row.getAsString());
                if (!sheet.isEmpty()) Block.popResource(level,pos,sheet);
            }
            for (var row:unit.getList(FollowRules.LIST,Tag.TAG_STRING)) {
                var part=FollowRules.parse(row.getAsString());
                if (part!=null) Block.popResource(level,pos,part.paper());
            }
        }
    }
    static void replaced(ServerLevel level,BlockPos pos,BlockState actual) {
        var site=get(level).sites.get(pos.asLong());
        if (site==null || site.host.equals(id(actual))) return;
        if (CakeBreath.isCake(actual) && FoodBlockEffects.sameCake(site.host,actual)) {
            set(level,pos,new Site(id(actual),site.units));
            return;
        }
        if (actual.is(net.minecraft.world.level.block.Blocks.MOVING_PISTON)
                && (site.host.equals("minecraft:piston") || site.host.equals("minecraft:sticky_piston"))) return;
        set(level,pos,null);
        if (!BlockHarvest.removing(level,pos) && !BlockFallTransfer.moving(level,pos))
            refund(level,pos,site.units);
    }

    /** Vanilla builds the moving block entity before clearing the old cell.
     * Move its records in the same far-to-near order as the piston. */
    public static void moving(ServerLevel level,PistonMovingBlockEntity piston) {
        if (piston.isSourcePiston()) return;
        var to=piston.getBlockPos();
        var from=to.relative(piston.getMovementDirection().getOpposite());
        shift(level,from,to,piston.getMovedState());
    }
    static void shift(ServerLevel level,BlockPos from,BlockPos to,BlockState state) {
        var site=get(level).sites.get(from.asLong());
        if (site==null || !site.host.equals(id(state))) return;
        set(level,from,null);
        set(level,to,site);
    }
    static CompoundTag payload(ServerLevel level,BlockPos pos) {
        var site=get(level).sites.get(pos.asLong());
        return site==null ? null : site.save();
    }
    static void land(ServerLevel level,BlockPos pos,FallingBlockEntity entity,ItemStack drop) {
        var pd=entity.getPersistentData();
        if (!pd.contains(TAG,Tag.TAG_COMPOUND)) return;
        var site=Site.read(pd.getCompound(TAG));
        pd.remove(TAG);
        if (drop==null && id(level.getBlockState(pos)).equals(site.host)) set(level,pos,site);
        else {
            if (drop!=null && !drop.isEmpty() && !site.units.isEmpty()) attach(drop,site.units.remove(0));
            refund(level,pos,site.units);
        }
    }
    static void carry(FallingBlockEntity entity,CompoundTag payload) {
        if (payload!=null) entity.getPersistentData().put(TAG,payload);
    }

    // No paper IDs, action data or knife-only descriptions go over this channel.
    public record View(String host,String paint) {
        public boolean matches(BlockState state) { return supported(state) && host.equals(id(state)); }
    }
    public static View view(ServerLevel level,BlockPos pos) {
        var site=get(level).sites.get(pos.asLong());
        if (site==null) return null;
        var paint=site.paint();
        return paint==null ? null : new View(site.host,paint);
    }
    public static final Map<Long,View> CLIENT=new ConcurrentHashMap<>();
    public static boolean update(BlockPos pos,View view) {
        var old=view==null ? CLIENT.remove(pos.asLong()) : CLIENT.put(pos.asLong(),view);
        return !Objects.equals(old,view);
    }
    static void forget(int x,int z) {
        CLIENT.keySet().removeIf(k->(BlockPos.getX(k)>>4)==x && (BlockPos.getZ(k)>>4)==z);
    }
}
