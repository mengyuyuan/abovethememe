package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** The trigger belongs to the graft, not the original sheet. Old saves keep their click actions. */
final class MealSkills {
    private MealSkills() {}
    private static final String EAT = "castOnMeal";

    static boolean compatible(String kind,String key) {
        return (KIND_NATIVE_SKILL.equals(kind) || KIND_MOD_GOAL.equals(kind))
                && key!=null && key.contains("|") && NativeMobMechanicEngine.canCastSkillFromHost(key);
    }

    static void mark(CompoundTag entry) {
        if (compatible(entry.getString("graftKind"),entry.getString("keyId"))) entry.putBoolean(EAT,true);
    }

    static boolean attached(CompoundTag entry) {
        return entry.getBoolean(EAT) && KIND_NATIVE_SKILL.equals(entry.getString("graftKind"));
    }

    static boolean onFood(ItemStack carrier,CompoundTag entry) {
        return attached(entry) && DeathMeal.canEat(carrier);
    }

    // One dispatch per finished serving, separate from probability/radius processing for potion doses.
    // Keep the sheet intact on reusable carriers. A consumed carrier cannot hold a failed cast.
    static void finish(LivingEntity eater,List<CompoundTag> sheets,boolean consumed) {
        if (sheets.isEmpty() || !(eater.level() instanceof ServerLevel level)) return;
        for (var paper:sheets) {
            String key=paper.getString(TAG_KEY_ID);
            if (NativeMobMechanicEngine.castSkillFromHost(level,eater,null,key) || !consumed) continue;
            var back=createNativeSkillPaper(key,paper.getString(TAG_SOURCE_NAME));
            ConceptRules.replace(back,paper.copy());
            ConceptKnifeDispatcher.returnFromMeal(level,eater,back);
        }
    }
}
