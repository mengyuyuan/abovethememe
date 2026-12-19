package com.abovethememe.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.consume_effects.ConsumeEffect;

public final class Meals {
    private Meals() {}

    public record Dose(MobEffectInstance effect, float probability) {}

    /** Preserve the paper's flat effect indices across groups of effects sharing a roll. */
    public static List<Dose> doses(ItemStack stack) {
        var meal=stack.get(DataComponents.CONSUMABLE);
        if (meal==null || meal.onConsumeEffects().isEmpty()) return List.of();
        var doses=new ArrayList<Dose>();
        for (var action:meal.onConsumeEffects()) if (action instanceof ApplyStatusEffectsConsumeEffect group) {
            for (var effect:group.effects()) doses.add(new Dose(effect,group.probability()));
        }
        return doses;
    }

    public static List<ConsumeEffect> filter(List<ConsumeEffect> before,Set<Integer> removed) {
        if (removed.isEmpty()) return before;
        int index=0;
        var result=new ArrayList<ConsumeEffect>(before.size());
        for (var action:before) {
            if (action instanceof ApplyStatusEffectsConsumeEffect group) {
                var keep=new ArrayList<MobEffectInstance>();
                for (var effect:group.effects()) if (!removed.contains(index++)) keep.add(effect);
                if (!keep.isEmpty()) result.add(new ApplyStatusEffectsConsumeEffect(keep,group.probability()));
            } else result.add(action);
        }
        return result;
    }
}
