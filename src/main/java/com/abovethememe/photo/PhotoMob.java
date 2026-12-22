package com.abovethememe.photo;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.npc.*;

/** Sparse wardrobe changes. Never serialize an item stack, trade, inventory, target or brain. */
final class PhotoMob {
    static final String KEY="Outfit";
    static final List<EquipmentSlot> SLOTS=List.of(EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET);
    static final int LEFT=1, ATTACK=2, DRINK=4, CHARGE=8, OFF=16;
    private static final CompoundTag EMPTY=new CompoundTag();

    static String slot(EquipmentSlot slot) {
        return slot==EquipmentSlot.MAINHAND?"Hand":"Wear"+slot.name();
    }
    static CompoundTag capture(LivingEntity actor) {
        if (!(actor instanceof Mob mob)) return EMPTY;
        int flags=(mob.isLeftHanded()?LEFT:0) | (mob.isAggressive()?ATTACK:0);
        if (mob instanceof Pillager p && p.isChargingCrossbow()) flags|=CHARGE;
        if (mob instanceof Witch w && w.isDrinkingPotion()) flags|=DRINK;
        int draw=mob.isUsingItem()?Mth.clamp(mob.getUseItemRemainingTicks(),0,72000):0;
        if (draw>0 && mob.getUsedItemHand()==InteractionHand.OFF_HAND) flags|=OFF;
        CompoundTag out=null;
        for (var slot:SLOTS) {
            var stack=mob.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            if (out==null) out=new CompoundTag();
            out.putString(slot(slot),BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            PhotoWardrobe.capture(out,slot,stack);
        }
        if (mob instanceof VillagerDataHolder holder) {
            if (out==null) out=new CompoundTag();
            var info=holder.getVillagerData();
            out.putString("Job",BuiltInRegistries.VILLAGER_PROFESSION.getKey(info.getProfession()).toString());
            out.putString("Region",BuiltInRegistries.VILLAGER_TYPE.getKey(info.getType()).toString());
            out.putInt("Rank",Mth.clamp(info.getLevel(),1,5));
            if (mob instanceof AbstractVillager villager && villager.getUnhappyCounter()>0)
                out.putInt("Shake",Math.min(200,villager.getUnhappyCounter()));
        }
        if (flags==0 && draw==0 && out==null) return EMPTY;
        if (out==null) out=new CompoundTag();
        if (flags!=0) out.putInt("Flags",flags);
        if (draw>0) out.putInt("Draw",draw);
        return out;
    }
    // Imported rows can contain arbitrary tags. Only these scalar channels reach a viewer or a new clip.
    static CompoundTag read(CompoundTag row) {
        if (!row.contains(KEY,10)) return EMPTY;
        var raw=row.getCompound(KEY);
        var out=new CompoundTag();
        for (var slot:SLOTS) {
            copyId(raw,out,slot(slot));
            if (out.contains(slot(slot))) PhotoWardrobe.copy(raw,out,slot);
        }
        if (raw.contains("Job",8)) {
            copyId(raw,out,"Job");
            copyId(raw,out,"Region");
            out.putInt("Rank",Mth.clamp(raw.getInt("Rank"),1,5));
        }
        int flags=raw.getInt("Flags")&31;
        if (flags!=0) out.putInt("Flags",flags);
        if (raw.getInt("Draw")>0) out.putInt("Draw",Math.min(72000,raw.getInt("Draw")));
        if (raw.getInt("Shake")>0) out.putInt("Shake",Math.min(200,raw.getInt("Shake")));
        return out;
    }
    private static void copyId(CompoundTag raw,CompoundTag out,String key) {
        String value=raw.getString(key);
        if (!value.isEmpty() && value.length()<=160 && ResourceLocation.tryParse(value)!=null) out.putString(key,value);
    }
    static CompoundTag after(CompoundTag outfit,long ticks) {
        if (ticks<=0 || !outfit.contains("Draw") && !outfit.contains("Shake")) return outfit;
        var next=outfit.copy();
        for (String key:List.of("Draw","Shake")) {
            int left=next.getInt(key);
            if (left>ticks) next.putInt(key,left-(int)ticks);
            else next.remove(key);
        }
        if (!next.contains("Draw") && (next.getInt("Flags")&OFF)!=0) {
            int flags=next.getInt("Flags")&~OFF;
            if (flags==0) next.remove("Flags"); else next.putInt("Flags",flags);
        }
        return next;
    }
}
