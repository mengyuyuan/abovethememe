package com.abovethememe.port;

import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.*;

public final class PotionUtils {
    // Reserved for old captures whose only effects were custom doses.
    public static final Potion EMPTY = new Potion();
    public static PotionContents contents(ItemStack stack) {
        return stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
    }
    public static Potion getPotion(ItemStack stack) { return contents(stack).potion().map(Holder::value).orElse(EMPTY); }
    public static List<MobEffectInstance> getCustomEffects(ItemStack stack) { return contents(stack).customEffects(); }
    public static List<MobEffectInstance> getMobEffects(ItemStack stack) {
        List<MobEffectInstance> effects = new ArrayList<>();
        contents(stack).forEachEffect(effects::add);
        return effects;
    }
    public static ItemStack setPotion(ItemStack stack, Potion potion) {
        var old = contents(stack);
        Optional<Holder<Potion>> type = potion == EMPTY ? Optional.empty() : Optional.of(BuiltInRegistries.POTION.wrapAsHolder(potion));
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(type,old.customColor(),old.customEffects()));
        return stack;
    }
    public static ItemStack setPotion(ItemStack stack, Holder<Potion> potion) { return setPotion(stack,potion.value()); }
    public static ItemStack setCustomEffects(ItemStack stack, Collection<MobEffectInstance> effects) {
        var old = contents(stack);
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(old.potion(),old.customColor(),List.copyOf(effects)));
        return stack;
    }

    public static void setColor(ItemStack stack, int tint) {
        var old = contents(stack);
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(old.potion(), Optional.of(tint), old.customEffects()));
    }

}
