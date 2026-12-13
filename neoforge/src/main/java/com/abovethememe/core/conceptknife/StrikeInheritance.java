package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Match only a directly attributed status with the same attacker, victim and server tick.
 * An unrelated nearby effect, an old last-attacker pointer or a status from another
 * participant in the fight can never supply the payload of the recorded damage. */
final class StrikeInheritance {
    private static final Map<LivingEntity, Contact> CONTACTS = new WeakHashMap<>();
    private record Contact(long tick, UUID victim, CompoundTag row) {}

    private StrikeInheritance() {}

    private static CompoundTag contact(LivingEntity owner, LivingEntity target) {
        long now = owner.level().getGameTime();
        Contact old = CONTACTS.get(owner);
        if (old != null && old.tick == now && old.victim.equals(target.getUUID())) return old.row;
        CompoundTag row = new CompoundTag();
        CONTACTS.put(owner, new Contact(now, target.getUUID(), row));
        return row;
    }

    static void clear() { CONTACTS.clear(); }

    static void damage(LivingEntity owner, LivingEntity victim, CompoundTag sample, float amount) {
        CompoundTag row = contact(owner, victim);
        row.putFloat("amount", Math.min(2048f, amount));
        ListTag rows = new ListTag();
        rows.add(row);
        sample.put("settings", rows);
    }

    static void effect(LivingEntity owner, LivingEntity victim, String id, MobEffectInstance effect) {
        if (owner == victim || effect.getEffect().value().isInstantenous()
                || effect.getEffect().value().getCategory() != MobEffectCategory.HARMFUL
                || id.length() > 120 || owner.level() != victim.level()) return;
        CompoundTag row = contact(owner, victim);
        CompoundTag effects = row.getCompound("statuses");
        if (effects.size() >= 8) return;
        CompoundTag tag = new CompoundTag();
        tag.putInt("amp", Math.max(0, Math.min(effect.getAmplifier(), 255)));
        tag.putInt("duration", effect.isInfiniteDuration() ? -1 : Math.max(1, Math.min(72000, effect.getDuration())));
        tag.putBoolean("ambient", effect.isAmbient());
        tag.putBoolean("visible", effect.isVisible());
        tag.putBoolean("icon", effect.showIcon());
        effects.put(id, tag);
        row.put("statuses", effects);
    }

    static void apply(LivingEntity owner, LivingEntity target, CompoundTag row) {
        if (!target.isAlive() || !row.contains("statuses", Tag.TAG_COMPOUND)) return;
        CompoundTag effects = row.getCompound("statuses");
        for (String name : effects.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(name);
            MobEffect effect = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id);
            if (effect == null || effect.isInstantenous() || effect.getCategory() != MobEffectCategory.HARMFUL) continue;
            CompoundTag tag = effects.getCompound(name);
            var current = target.getEffect(com.abovethememe.port.Port.effect(effect));
            int amp = tag.getInt("amp"), duration = tag.getInt("duration");
            if (current != null && (current.getAmplifier() > amp || current.getAmplifier() == amp
                    && (current.isInfiniteDuration() || duration != -1 && current.getDuration() >= duration))) continue;
            target.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(effect), duration, amp, tag.getBoolean("ambient"),
                    tag.getBoolean("visible"), tag.getBoolean("icon")), owner);
        }
    }
}
