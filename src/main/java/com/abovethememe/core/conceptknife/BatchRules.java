package com.abovethememe.core.conceptknife;

import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.BatchPlan.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** Extract real parameters, not a duplicate of the ability which produced them. */
public final class BatchRules implements RuleLayer {
    static final String PREFIX="batch:", EDIT=ActionSettings.EDIT+"chance:";
    private static final String MULTI="minecraft:multishot";
    private static final String RATE=FoodEffectTransfer.CHANCE;

    @Override public String prefix() { return PREFIX; }

    private static boolean effect(ItemStack item,CompoundTag data) {
        return item.getItem() instanceof JsonTraitPaperItem && data!=null
                && JsonTraitPaperItem.KIND_EFFECT.equals(data.getString(JsonTraitPaperItem.TAG_PAPER_KIND));
    }
    private static boolean volley(ItemStack item) {
        if (!item.is(Items.CROSSBOW)) return false;
        for (var row:ItemEnchantments.rows(item))
            if (row instanceof CompoundTag entry && MULTI.equals(entry.getString("id")) && entry.getInt("lvl")==1) return true;
        return false;
    }
    private static int radius(BeaconBlockEntity beacon) {
        return (1+((BatchPlan.BeaconLevels)beacon).above$levels())*10;
    }
    private static CompoundTag host(Focus f) {
        if (f.target() instanceof Chicken hen) return hen.getPersistentData();
        return f.item() && f.stack().getCount()==1 ? ConceptRules.data(f.stack()) : null;
    }
    private static String editor(Focus f,CompoundTag roll) {
        String type=f.target() instanceof Chicken ? "egg" : ConceptRules.special(f.stack()) ? "draw" : "meal";
        return EDIT+type+":"+roll.getInt("mode")+":"+roll.getUUID("id");
    }
    private static String name(CompoundTag roll) {
        return percent(chance(roll))+((roll.getInt("mode")&8)==0 ? " · 每次 / 每波" : " · 逐个目标");
    }
    private static String hint(CompoundTag roll) {
        return "原值 "+percent(roll.getFloat("base"))+" · "+(roll.hasUUID("batch")
                ? "本批已抽取，改动从下一批开始。" : "命中才增产或派发附加效果。");
    }

    @Override public void list(Focus f,List<TraitEntry> rows) {
        if (f.block() && f.level().getBlockEntity(f.pos()) instanceof BeaconBlockEntity beacon) {
            if (!beacon.getPersistentData().getBoolean(REMOVED))
                row(rows,"range/beacon/"+radius(beacon),"[范围] 信标 · "+radius(beacon)+" 格",
                        "取当前半径。原信标只保留中心柱，贴回后随基座恢复。");
            return;
        }
        if (f.item() && f.stack().getCount()==1 && volley(f.stack()))
            row(rows,"count/volley","[数量] 多重射击 · 三发","取下多重射击。接给鸡，一次产三枚，或贴回弩。已装填的弹体保留。");
        var data=host(f);
        if (data==null) return;
        if (effect(f.stack(),data) && data.contains(RATE))
            row(rows,"chance/source/"+FoodEffectTransfer.chance(data),"[概率] 食用 · "+percent(FoodEffectTransfer.chance(data)),
                    "抽走食用概率，原效果纸仍保留效果，食用必定触发。");
        var roll=data.getCompound(ROLL);
        if (roll.hasUUID("id")) {
            rows.add(new TraitEntry(KIND_RULE,0,editor(f,roll),"[接法] 概率 · "+name(roll),hint(roll),false));
            if (!ConceptRules.special(f.stack()))
                row(rows,"chance/take/"+roll.getUUID("id"),"[已嫁接] 概率 · "+name(roll),
                        "取回概率和本批判定。"+(f.target() instanceof Chicken ? "保留数量时每次都增产。" : "附加效果恢复各自的概率。"));
        }
        if (f.target() instanceof Chicken && data.contains(COUNT))
            row(rows,"count/take","[已嫁接] 产蛋 · "+(roll.isEmpty() ? "每次三枚" : percent(chance(roll))+" 三枚，否则一枚"),
                    "只改变每批数量。下蛋间隔、声音和联动次数保持不变。");
        if (f.item() && !ConceptRules.special(f.stack()) && data.contains(RADIUS))
            row(rows,"range/take/"+data.getInt(RADIUS),"[已嫁接] 食用范围 · "+data.getInt(RADIUS)+" 格",
                    "以食用者为球心，含边界和自己。范围内生物共享嫁接的药水效果，包含负面效果。");
    }

    static boolean configure(Focus f,String request) {
        var data=host(f);
        if (data==null) return false;
        var roll=data.getCompound(ROLL);
        if (!roll.hasUUID("id")) return false;
        var key=editor(f,roll)+"/";
        for (int mode=0;mode<16;mode++) {
            if (!valid(mode) || !request.equals(key+mode)) continue;
            var updated=roll.copy();
            updated.putInt("mode",mode);
            if (f.item()) ConceptRules.write(f.stack()).put(ROLL,updated);
            else data.put(ROLL,updated);
            return true;
        }
        return false;
    }

    @Override public ItemStack cut(Focus f,String key) {
        if (key.startsWith("range/beacon/") && f.block()
                && f.level().getBlockEntity(f.pos()) instanceof BeaconBlockEntity beacon
                && !beacon.getPersistentData().getBoolean(REMOVED) && key.equals("range/beacon/"+radius(beacon))) {
            beacon.getPersistentData().putBoolean(REMOVED,true);
            beacon.setChanged();
            return area(radius(beacon));
        }
        if (key.equals("count/volley") && f.item() && volley(f.stack())) {
            var source=ItemEnchantments.cut(f.stack(),MULTI,1,f.stack().getHoverName().getString());
            return source.isEmpty() ? ItemStack.EMPTY : triple(ItemEnchantments.sanitize(ConceptRules.data(source)));
        }
        var data=host(f);
        if (data==null || ConceptRules.special(f.stack())) return ItemStack.EMPTY;
        if (key.equals("count/take") && f.target() instanceof Chicken && data.contains(COUNT)) {
            var sheet=triple(data.getCompound(COUNT).copy());
            data.remove(COUNT);
            return sheet;
        }
        if (f.item() && data.contains(RADIUS) && key.equals("range/take/"+data.getInt(RADIUS))) {
            var sheet=area(data.getInt(RADIUS));
            ConceptRules.clear(f.stack(),RADIUS);
            return sheet;
        }
        CompoundTag roll;
        if (effect(f.stack(),data) && data.contains(RATE) && key.equals("chance/source/"+FoodEffectTransfer.chance(data))) {
            roll=new CompoundTag();
            roll.putUUID("id",UUID.randomUUID());
            roll.putFloat("base",FoodEffectTransfer.chance(data));
            ConceptRules.clear(f.stack(),RATE);
        } else {
            roll=data.getCompound(ROLL).copy();
            if (!roll.hasUUID("id") || !key.equals("chance/take/"+roll.getUUID("id"))) return ItemStack.EMPTY;
            if (f.item()) ConceptRules.clear(f.stack(),ROLL);
            else data.remove(ROLL);
        }
        var sheet=paper("chance","概率 · 原值 "+percent(roll.getFloat("base")),"解构可改概率与抽取时机。右键鸡，或贴给食物与效果纸。");
        ConceptRules.write(sheet).put(ROLL,roll);
        return sheet;
    }

    private ItemStack triple(CompoundTag source) {
        var sheet=paper("count","数量 · 三份","右键鸡。每次产三枚，接入概率后未命中仍产一枚。也可贴回弩。");
        ConceptRules.write(sheet).put(COUNT,source);
        return sheet;
    }
    private ItemStack area(int radius) {
        var sheet=paper("range","范围 · "+radius+" 格","贴给食物。球内所有生物共享嫁接药效，含边界。也可贴回已切范围的信标。");
        ConceptRules.write(sheet).putInt(RADIUS,radius);
        return sheet;
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        var tag=ConceptRules.data(paper);
        if (key.equals("count")) {
            var source=ItemEnchantments.sanitize(tag.getCompound(COUNT));
            if (!MULTI.equals(source.getString(JsonTraitPaperItem.TAG_ITEM_ENCH_ID))
                    || source.getInt(JsonTraitPaperItem.TAG_ITEM_ENCH_LVL)!=1) return false;
            if (f.item() && f.stack().is(Items.CROSSBOW)) return ItemEnchantments.apply(f.stack(),source);
            if (!(f.target() instanceof Chicken hen) || hen.getPersistentData().contains(COUNT)) return false;
            hen.getPersistentData().put(COUNT,source);
            return true;
        }
        if (key.equals("range")) {
            int radius=tag.getInt(RADIUS);
            if (radius<10 || radius>50 || radius%10!=0) return false;
            if (f.block() && f.level().getBlockEntity(f.pos()) instanceof BeaconBlockEntity beacon
                    && beacon.getPersistentData().getBoolean(REMOVED)) {
                beacon.getPersistentData().remove(REMOVED);
                beacon.setChanged();
                return true;
            }
            var data=host(f);
            if (!f.item() || !FoodEffectTransfer.consumable(f.stack()) || data!=null && data.contains(RADIUS)) return false;
            ConceptRules.write(f.stack()).putInt(RADIUS,radius);
            return true;
        }
        if (!key.equals("chance")) return false;
        var roll=tag.getCompound(ROLL);
        if (!roll.hasUUID("id") || !valid(roll.getInt("mode"))) return false;
        var data=host(f);
        if (data!=null && data.contains(ROLL)) return false;
        if (f.target() instanceof Chicken hen) hen.getPersistentData().put(ROLL,roll.copy());
        else if (f.item() && FoodEffectTransfer.consumable(f.stack())) ConceptRules.write(f.stack()).put(ROLL,roll.copy());
        else if (effect(f.stack(),data) && !data.contains(RATE) && !roll.hasUUID("batch"))
            ConceptRules.write(f.stack()).putFloat(RATE,chance(roll));
        else return false;
        return true;
    }
}
