package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import java.util.function.BooleanSupplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Capture wear of the callback's stack only. A nested write to Damage belongs to
 * the enclosing charge. Suppress the charge before vanilla decides to break it. */
public final class WearTransfer {
    private WearTransfer() {}

    static final class Scope {
        final ItemStack source;
        final LivingEntity actor;
        final CompoundTag holes,flips,sample;
        final String phase;
        boolean paying;

        Scope(ItemStack stack,LivingEntity actor,Part part,String phase,CompoundTag sample) {
            this.source=stack;
            this.actor=actor;
            var data=ConceptRules.data(stack);
            this.holes=part.missing(stack) ? data.getCompound(part.field) : null;
            this.flips=ImpactFlip.flags(data,part);
            this.phase=phase;
            this.sample=sample;
        }

        void record(String id,int amount) {
            if (sample==null) return;
            var group=sample.getCompound(Part.USE_WEAR.name);
            var rows=group.getList(id,Tag.TAG_COMPOUND);
            var row=new CompoundTag();
            row.putString("item",id);
            row.putInt("amount",amount);
            rows.add(row);
            group.put(id,rows);
            sample.put(Part.USE_WEAR.name,group);
        }
    }

    private static boolean creative(LivingEntity actor) {
        return actor instanceof Player p && p.getAbilities().instabuild;
    }

    public static boolean watching(ItemStack stack) {
        var scope=HitEffects.wear();
        return scope!=null && scope.source==stack && !scope.paying && !stack.isEmpty()
                && stack.isDamageableItem() && !creative(scope.actor);
    }

    public static boolean charge(ItemStack stack,int amount,BooleanSupplier original) {
        if (amount<=0 || !watching(stack)) return original.getAsBoolean();
        var scope=HitEffects.wear();
        String id=BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        if (ReleaseSamples.removed(scope.holes,id,scope.phase)) return false;
        int before=stack.getDamageValue();
        scope.paying=true;
        try {
            if (ImpactFlip.reversed(scope.flips,id,scope.phase)) {
                stack.setDamageValue(Math.max(0,before-amount));
                scope.record(id,amount);
                return false;
            }
            boolean broke=original.getAsBoolean();
            // Ignore an entirely waived charge. Replay the request so the new
            // recipient gets its own durability hooks and Unbreaking roll.
            if (broke || stack.isEmpty() || stack.getDamageValue()>before) scope.record(id,amount);
            return broke;
        } finally {
            scope.paying=false;
        }
    }

    static String slot(ListTag rows) { return rows.isEmpty() ? "" : rows.getCompound(0).getString("item"); }

    static boolean valid(ListTag rows) {
        String id=slot(rows);
        var name=ResourceLocation.tryParse(id);
        if (name==null || name.getPath().isEmpty() || !name.toString().equals(id)) return false;
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            if (!id.equals(row.getString("item")) || !row.contains("amount",Tag.TAG_INT) || row.getInt("amount")<=0)
                return false;
        }
        return true;
    }

    static String describe(ListTag rows) {
        long total=0;
        for (int i=0;i<rows.size();i++) total+=rows.getCompound(i).getInt("amount");
        return (ImpactFlip.reversed(rows) ? "修复 " : "消耗 ")+total+" 点耐久。"
                +"优先作用于贴纸的工具，否则依次选取触发者的主手、副手和护甲。";
    }

    private static final EquipmentSlot[] SLOTS={EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};

    // Identical items in opposite hands can have different grants.
    private static String mountedKey(ItemStack stack,CompoundTag grant) {
        var grants=MiningGrants.on(stack);
        if (grants!=null) for (String key:grants.getAllKeys()) if (grants.get(key)==grant) return key;
        return null;
    }

    static boolean apply(LivingEntity actor,Item host,CompoundTag grant,ListTag rows) {
        EquipmentSlot slot=null;
        String mounted=null;
        for (var candidate:SLOTS) {
            var stack=actor.getItemBySlot(candidate);
            if (stack.isEmpty() || !stack.isDamageableItem()) continue;
            if (slot==null) slot=candidate;
            if ((host==null || stack.is(host)) && (mounted=mountedKey(stack,grant))!=null) {
                slot=candidate;
                break;
            }
        }
        if (slot==null) return false;
        var stack=actor.getItemBySlot(slot);
        boolean reverse=ImpactFlip.reversed(rows);
        if (!reverse && creative(actor)) return true;
        for (int i=0;i<rows.size();i++) {
            int amount=rows.getCompound(i).getInt("amount");
            if (reverse) stack.setDamageValue(Math.max(0,stack.getDamageValue()-amount));
            else ToolWorkHooks.wear(stack,amount,actor,slot);
            if (stack.isEmpty()) {
                if (mounted!=null) ConceptKnifeDispatcher.returnFromMeal((ServerLevel)actor.level(),actor,
                        ToolRatings.sheet(mounted,grant));
                break;
            }
        }
        return true;
    }
}
