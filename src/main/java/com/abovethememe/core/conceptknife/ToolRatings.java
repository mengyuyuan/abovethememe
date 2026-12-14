package com.abovethememe.core.conceptknife;

import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.abovethememe.item.JsonTraitPaperItem.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** A rating is a read-only query on a block state. It never lends use, mining
 * callbacks, loot predicates, energy, enchantments or a copy of the tool itself. */
public final class ToolRatings implements RuleLayer {
    static final String PREFIX="tool_rating:";
    // These two fields travel inside the existing item_power snapshot.
    private static final String SPEED="above$speedCut", DROPS="above$harvestCut";
    private static final String PAYLOAD="abovethememe:rating_source";
    private static final String HINT="持物挖掘，或贴给玩家、脚下方块和坐骑。可切回，贴回原件恢复。";

    @Override public String prefix() { return PREFIX; }

    private static String title(boolean speed) { return speed ? "挖掘速度" : "采集资格"; }
    private static String field(boolean speed) { return speed ? SPEED : DROPS; }
    private static String channel(boolean speed) { return speed ? "speed/" : "drops/"; }

    public static boolean missing(ItemStack stack,boolean speed) {
        var data=ConceptRules.data(stack);
        return data!=null && data.hasUUID(field(speed));
    }

    static void transferred(ItemStack stack) {
        for (String key:List.of(SPEED,DROPS)) ConceptRules.clear(stack,key);
    }

    private record Source(String path,ItemStack stack,CompoundTag whole) {
        String id() { return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(); }
        String key(boolean speed) { return channel(speed)+path+id(); }
        void change(boolean speed,UUID origin) {
            if (origin==null) ConceptRules.clear(stack,field(speed));
            else ConceptRules.write(stack).putUUID(field(speed),origin);
            if (whole!=null) {
                var tag=whole.getCompound(TAG_SOURCE_ITEM_NBT);
                if (origin==null) tag.remove(field(speed));
                else tag.putUUID(field(speed),origin);
                if (tag.isEmpty()) whole.remove(TAG_SOURCE_ITEM_NBT);
                else whole.put(TAG_SOURCE_ITEM_NBT,tag);
            }
        }
        CompoundTag snapshot() {
            CompoundTag payload;
            if (whole!=null) payload=ItemPowerActivation.sanitize(whole);
            else {
                var item=BuiltInRegistries.ITEM.getKey(stack.getItem());
                var paper=JsonTraitPaperItem.createItemSpecialPaper("item_power:"+item,"","",item,ConceptRules.snapshot(stack));
                var tag=ConceptRules.data(paper);
                var caps=ConceptItemGrafting.extractProxyCaps(stack);
                if (caps!=null) tag.put("source_item_caps",caps);
                payload=ItemPowerActivation.sanitize(tag);
            }
            if (payload.isEmpty()) return payload;
            var nbt=payload.getCompound(TAG_SOURCE_ITEM_NBT);
            nbt.remove(SPEED);
            nbt.remove(DROPS);
            if (nbt.isEmpty()) payload.remove(TAG_SOURCE_ITEM_NBT);
            return payload;
        }
    }

    private static ItemStack preview(CompoundTag payload) {
        if (payload.isEmpty() || ItemPowerActivation.source(payload)==null) return ItemStack.EMPTY;
        return PlayerUniversalTraitHandler.createProxyFromEntry(InheritanceEngine.sourceEntry(payload,false));
    }

    private static void embedded(List<Source> sources,String path,CompoundTag whole) {
        if (ItemPowerActivation.inUse(whole) || !whole.getString(TAG_KEY_ID).startsWith("item_power:")) return;
        try {
            var tool=preview(ItemPowerActivation.sanitize(whole));
            if (!tool.isEmpty() && ItemCallbacks.ratingMask(tool)!=0)
                sources.add(new Source(path,tool,whole));
        } catch (RuntimeException | LinkageError unavailable) {
            // Leave the intact power and any other independent ratings accessible.
        }
    }

    private static List<Source> sources(Focus f) {
        if (!f.item() || f.stack().getCount()!=1) return List.of();
        var host=f.stack();
        var result=new ArrayList<Source>();
        if (!ItemMechanicInspector.isSpecialSevered(host) && ItemCallbacks.ratingMask(host)!=0
                && InheritanceEngine.canTransfer(host))
            result.add(new Source("item/",host,null));
        if (ConceptRules.key(host).startsWith("item_power:")) embedded(result,"paper/",ConceptRules.data(host));
        var grafts=ConceptItemGrafting.getGraftedTraitsTag(host);
        for (int i=0;i<grafts.size();i++) {
            var entry=grafts.getCompound(i);
            if (entry.getString("keyId").startsWith("item_power:"))
                embedded(result,"graft/"+i+"/",entry.getCompound("paperTag"));
        }
        return result;
    }

    @Override public void list(Focus f,List<TraitEntry> entries) {
        var mounts=MiningGrants.read(f);
        if (mounts!=null) for (var key:mounts.getAllKeys()) {
            var source=mounts.getCompound(key);
            row(entries,"take/"+key,"[已嫁接] "+title(key.startsWith("speed/"))+" · "+source.getString(TAG_SOURCE_ITEM_ID),HINT);
        }
        for (var src:sources(f)) {
            int mask=ItemCallbacks.ratingMask(src.stack);
            for (int bit=1;bit<=2;bit*=2) {
                if ((mask&bit)==0) continue;
                boolean speed=bit==1;
                entries.add(new TraitEntry(KIND_RULE,0,PREFIX+src.key(speed),
                        (src.whole==null ? "[工具] " : "[器物权能] ")+title(speed)+" · "+src.id(),
                        speed ? "按目标方块计算挖掘速度。保留原件采集资格、耐久和其他能力。"
                                : "判断工具能否采出需要合适工具的方块。速度、时运和精准采集留在原件。",
                        missing(src.stack,speed)));
            }
        }
    }

    static ItemStack sheet(String key,CompoundTag source) {
        var paper=ConceptRules.paper(PREFIX+key,title(key.startsWith("speed/"))+" · "+source.getString(TAG_SOURCE_ITEM_ID),HINT);
        ConceptRules.write(paper).put(PAYLOAD,source.copy());
        return paper;
    }

    @Override public ItemStack cut(Focus f,String key) {
        if (key.startsWith("take/")) {
            var mounts=MiningGrants.read(f);
            String ticket=key.substring(5);
            if (mounts==null || !mounts.contains(ticket)) return ItemStack.EMPTY;
            var paper=sheet(ticket,mounts.getCompound(ticket));
            var next=mounts.copy();
            next.remove(ticket);
            MiningGrants.store(f,next);
            return paper;
        }
        boolean speed=key.startsWith("speed/");
        for (var src:sources(f)) {
            if (!src.key(speed).equals(key) || missing(src.stack,speed)
                    || (ItemCallbacks.ratingMask(src.stack)&(speed ? 1 : 2))==0) continue;
            CompoundTag payload;
            try { payload=src.snapshot(); }
            catch (RuntimeException | LinkageError unavailable) { return ItemStack.EMPTY; }
            if (payload.isEmpty()) return ItemStack.EMPTY;
            var origin=UUID.randomUUID();
            var result=sheet(channel(speed)+origin,payload);
            src.change(speed,origin);
            return result;
        }
        return ItemStack.EMPTY;
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        boolean speed=key.startsWith("speed/");
        if (!speed && !key.startsWith("drops/")) return false;
        UUID id;
        try { id=UUID.fromString(key.substring(channel(speed).length())); }
        catch (IllegalArgumentException invalid) { return false; }
        var payload=ItemPowerActivation.sanitize(ConceptRules.data(paper).getCompound(PAYLOAD));
        if (payload.isEmpty() || !payload.getString(TAG_KEY_ID).startsWith("item_power:")) return false;
        for (var src:sources(f)) {
            if (missing(src.stack,speed) && id.equals(ConceptRules.data(src.stack).getUUID(field(speed)))
                    && src.id().equals(payload.getString(TAG_SOURCE_ITEM_ID))) {
                src.change(speed,null);
                return true;
            }
        }
        if (ItemPowerActivation.source(payload)==null) return false;
        var mounts=MiningGrants.read(f);
        if (mounts!=null && mounts.contains(key)) return false;
        var next=mounts==null ? new CompoundTag() : mounts.copy();
        next.put(key,payload);
        return MiningGrants.store(f,next);
    }

    // Query a fresh isolated stack. A mod changing the stack during a read must
    // not change the grant, the source or the item in the player's real hand.
    public static float speed(ItemStack host,BlockState state,float base) {
        return best(host,state,true,base);
    }
    public static boolean harvest(ItemStack host,BlockState state,boolean base) {
        return base || best(host,state,false,0)>0;
    }
    private static float best(ItemStack host,BlockState state,boolean speed,float base) {
        var grants=MiningGrants.on(host);
        if (grants==null) return base;
        for (var key:grants.getAllKeys()) {
            if (!key.startsWith(channel(speed))) continue;
            try {
                var tool=preview(grants.getCompound(key));
                if (tool.isEmpty()) continue;
                if (!speed) {
                    if (tool.isCorrectToolForDrops(state)) return 1;
                } else {
                    float value=tool.getDestroySpeed(state);
                    if (Float.isFinite(value) && value>base) base=value;
                }
            } catch (RuntimeException | LinkageError unavailable) {
                // Keep native behavior and the detachable sheet if a mod is missing or incompatible.
            }
        }
        return base;
    }
}
