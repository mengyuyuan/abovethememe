package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.abovethememe.port.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;

/** Identifies the ability, not the fired entity. Damage rolls, position, trajectory,
 * owner UUID, server time and other per-shot data deliberately never split a volley. */
record ShotSignature(String key, String profile, String label, CompoundTag row, long channelEnd) {
    private static final Set<String> KEYS = Set.of("element", "elementtype", "elementid", "elementaltype",
            "spell", "spelltype", "spellid", "spellname", "school", "schoolid", "magictype",
            "ability", "abilityid", "abilitytype", "skill", "skillid", "skilltype", "variant", "variantid",
            "mode", "attacktype", "attackid", "projectiletype", "ammotype", "potion", "potionid");
    private static final int FIELD_LIMIT = 12;

    /** Narrow scalar allowlist for Forge persistent data. No nested item, capability or owner tags. */
    static CompoundTag discriminators(@Nullable CompoundTag source) {
        CompoundTag safe = new CompoundTag();
        if (source == null || source.isEmpty()) return safe;
        for (String name : source.getAllKeys()) {
            if (safe.size() >= FIELD_LIMIT) break;
            if (name.length() > 72) continue;
            String shortName = name.substring(name.lastIndexOf(':') + 1).toLowerCase(Locale.ROOT).replace("_", "");
            if (shortName.startsWith("data")) shortName = shortName.substring(4);
            if (!KEYS.contains(shortName)) continue;
            Tag value = source.get(name);
            if (value instanceof NumericTag n) {
                if (Math.abs(n.getAsDouble()) <= Integer.MAX_VALUE) safe.put(name, value.copy());
            } else if (value != null && value.getId() == Tag.TAG_STRING) {
                String text = value.getAsString();
                if (!text.isBlank() && text.length() <= 120 && ResourceLocation.tryParse(text) != null) {
                    safe.putString(name, text);
                }
            }
        }
        return safe;
    }

    static boolean modeSelector(ResourceLocation id) {
        return id!=null && (id.getPath().equals("mode") || id.getPath().endsWith("_mode"));
    }

    // A thrown bottle is consumed before the delayed effect can be sampled.
    // A fresh bottle with the same formula must still find that observation.
    static void potionMode(ItemStack stack, CompoundTag mode) {
        var id=net.minecraft.core.registries.BuiltInRegistries.POTION.getKey(PotionUtils.getPotion(stack));
        if (id!=null) mode.putString("Potion",id.toString());
        var custom=PotionUtils.getCustomEffects(stack);
        if (custom.isEmpty()) return;
        var formula=new StringBuilder();
        for (var effect:custom) {
            formula.append(ToolWorkHooks.statusId(effect)).append('/').append(effect.getAmplifier())
                    .append('/').append(effect.getDuration()).append('/').append(effect.isAmbient())
                    .append('/').append(effect.isVisible()).append('/').append(effect.showIcon()).append(';');
        }
        mode.putString("customDose",digest(formula.toString()));
    }

    static String base(String key) {
        int split = key.indexOf('#');
        return split < 0 ? key : key.substring(0, split);
    }

    private static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)), 0, 12);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    static ShotSignature read(LivingEntity owner, Projectile shot, ResourceLocation id) {
        CompoundTag row = ProjectileInheritance.capture(shot);
        TreeMap<String, String> profile = new TreeMap<>();
        String label = "";
        AbilitySource source = AbilitySource.current(owner);
        if (source != null) {
            profile.put("item", source.item().toString());
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(source.item());
            if (item != null) label = item.getDescription().getString();
            append(profile, "item.", source.fields());
        }

        CompoundTag forge = discriminators(shot.getPersistentData());
        if (!forge.isEmpty()) row.put("forge", forge);
        append(profile, "tag.", forge);
        append(profile, "nbt.", discriminators(row.getCompound("nbt")));
        append(profile, "sync.", discriminators(row.getCompound("sync")));
        append(profile, "mode.",row.getCompound("nbt").getCompound("neoforge:attachments"));

        if (shot instanceof ThrownPotion potion) {
            var stack = potion.getItem();
            String form = stack.is(Items.LINGERING_POTION) ? "lingering" : "splash";
            profile.put("form", form);
            var key = net.minecraft.core.registries.BuiltInRegistries.POTION.getKey(PotionUtils.getPotion(stack));
            if (key != null) profile.put("potion", key.toString());
            label = stack.getItem().getName(stack).getString();
            if (key != null && key.getNamespace().equals("minecraft")) {
                if (key.getPath().startsWith("long_")) label += "（延长）";
                if (key.getPath().startsWith("strong_")) label += "（增强）";
            }
            ListTag custom = new ListTag();
            for (var effect : PotionUtils.getCustomEffects(stack)) {
                if (custom.size() >= 12) break;
                ResourceLocation type = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value());
                if (type == null || type.toString().length() > 120) continue;
                CompoundTag e = new CompoundTag();
                e.putString("id", type.toString());
                e.putInt("amp", Math.max(0, Math.min(255, effect.getAmplifier())));
                e.putInt("ticks", effect.isInfiniteDuration() ? -1 : Math.max(1, Math.min(72000, effect.getDuration())));
                e.putBoolean("ambient", effect.isAmbient());
                e.putBoolean("visible", effect.isVisible());
                e.putBoolean("icon", effect.showIcon());
                if (custom.isEmpty() && PotionUtils.getPotion(stack) == com.abovethememe.port.PotionUtils.EMPTY) {
                    label = (stack.is(Items.LINGERING_POTION) ? "滞留" : "喷溅") + effect.getEffect().value().getDisplayName().getString();
                }
                custom.add(e);
                profile.put("effect." + type, e.toString());
            }
            if (!custom.isEmpty()) row.put("extra", custom);
            if (PotionUtils.contents(stack).customColor().isPresent()) {
                row.putInt("tint", PotionUtils.contents(stack).customColor().get());
            } else if (StackData.hasTag(stack) && StackData.getTag(stack).contains("CustomPotionColor", Tag.TAG_ANY_NUMERIC)) {
                row.putInt("tint", StackData.getTag(stack).getInt("CustomPotionColor"));
            }
        }
        StringBuilder text = new StringBuilder();
        for (var entry : profile.entrySet()) {
            if (text.length() > 0) text.append(';');
            text.append(entry.getKey()).append('=').append(entry.getValue());
            String value = entry.getValue();
            if (entry.getKey().startsWith("effect.") || entry.getKey().equals("item")
                    || entry.getKey().equals("form") || entry.getKey().equals("potion")
                    || value.equals(profile.get("potion"))) continue;
            if (!value.isBlank() && value.length() <= 120) {
                String shortName = value.substring(value.lastIndexOf(':') + 1);
                label = label.isEmpty() ? shortName : label + " · " + shortName;
            }
        }
        String variant = text.toString();
        String token = variant.isEmpty() ? "plain" : digest(variant);
        label = label.replace('|', ' ').strip();
        if (label.length() > 42) label = label.substring(0, 42);
        return new ShotSignature(id + "#" + token, variant, label, row, source == null ? -1 : source.channelEnd());
    }

    private static void append(TreeMap<String,String> profile, String prefix, CompoundTag tag) {
        for (String key : tag.getAllKeys()) profile.put(prefix + key, tag.get(key).getAsString());
    }

    static boolean recordDose(ThrownPotion shot,CompoundTag row) {
        var stack=shot.getItem();
        var potion=PotionUtils.getPotion(stack);
        var id=net.minecraft.core.registries.BuiltInRegistries.POTION.getKey(potion);
        if (potion==PotionUtils.EMPTY) {
            if (!hasExtras(row)) return false;
            row.putString("potion","minecraft:empty");
        } else if (id!=null) row.putString("potion",id.toString());
        else return false;
        row.putBoolean("lingering",stack.is(Items.LINGERING_POTION));
        return true;
    }

    static boolean applyDose(ThrownPotion shot,CompoundTag row) {
        String name=row.getString("potion");
        var id=ResourceLocation.tryParse(name);
        if (id==null) return false;
        var potion="minecraft:empty".equals(name) ? PotionUtils.EMPTY
                : net.minecraft.core.registries.BuiltInRegistries.POTION.getOptional(id).orElse(null);
        if (potion==null || potion==PotionUtils.EMPTY && !hasExtras(row)) return false;
        var stack=PotionUtils.setPotion(new ItemStack(row.getBoolean("lingering")
                ? Items.LINGERING_POTION : Items.SPLASH_POTION),potion);
        if (!addExtras(stack,row)) return false;
        shot.setItem(stack);
        return true;
    }

    static boolean hasExtras(CompoundTag row) {
        return !row.getList("extra", Tag.TAG_COMPOUND).isEmpty();
    }

    static boolean addExtras(ItemStack stack, CompoundTag row) {
        ListTag extra = row.getList("extra", Tag.TAG_COMPOUND);
        if (extra.size() > 12) return false;
        java.util.List<MobEffectInstance> doses = new java.util.ArrayList<>(extra.size());
        for (int i = 0; i < extra.size(); i++) {
            CompoundTag e = extra.getCompound(i);
            ResourceLocation id = ResourceLocation.tryParse(e.getString("id"));
            var type = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id);
            if (type == null) return false;
            var effect = new MobEffectInstance(com.abovethememe.port.Port.effect(type), e.getInt("ticks"), e.getInt("amp"), e.getBoolean("ambient"),
                    e.getBoolean("visible"), e.getBoolean("icon"));
            doses.add(effect);
        }
        if (!doses.isEmpty()) PotionUtils.setCustomEffects(stack, doses);
        if (row.contains("tint")) PotionUtils.setColor(stack, row.getInt("tint"));
        return true;
    }
}
