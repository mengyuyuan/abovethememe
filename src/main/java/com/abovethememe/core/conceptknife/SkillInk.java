package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityImpl;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleConsumer;

import static com.abovethememe.core.authorbrush.InkSentence.*;
import static com.abovethememe.item.JsonTraitPaperItem.*;

/** A paper carries one number. After grafting it belongs to the exact skill, never to the cast key. */
public final class SkillInk {
    static final String FACTOR = "abovethememe:skill_multiplier";
    private static final String FIELD = "技能倍率";
    private static final String HIT = "native_hit:";
    // Match the selection order in collectAllAvailableActiveSkills, including two identical grafts.
    private static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private SkillInk() {}

    static double valid(double value) {
        return Double.isFinite(value) && value >= 0 && value <= Float.MAX_VALUE ? value : 1;
    }

    public static double read(CompoundTag paper) {
        return paper != null && paper.contains(FACTOR, Tag.TAG_DOUBLE) ? valid(paper.getDouble(FACTOR)) : 1;
    }

    private static void store(CompoundTag paper, double factor) {
        if (factor == 1) paper.remove(FACTOR);
        else paper.putDouble(FACTOR, factor);
    }

    static void copy(CompoundTag source, CompoundTag output) {
        store(output, read(source));
    }

    public static void learn(ISeveredCapability cap, String spec, CompoundTag paper) {
        if (cap instanceof SeveredCapabilityImpl saved) saved.skillMultiplier(spec, read(paper));
    }

    static void recover(ISeveredCapability cap, String spec, ItemStack paper) {
        if (paper.isEmpty() || !(cap instanceof SeveredCapabilityImpl saved)) return;
        double value = valid(saved.skillMultiplier(spec));
        if (value != 1) store(ConceptRules.write(paper), value);
    }

    static double factor(LivingEntity caster, String spec) {
        boolean hit = spec.startsWith(HIT);
        if (!hit && !combat(spec)) return 1;
        var cap = SeveredCapabilityProvider.get(caster).orElse(null);
        String key = hit ? spec.substring(HIT.length()) : spec;
        if (cap instanceof SeveredCapabilityImpl saved && (hit ? cap.getBorrowedNativeOnHitEntities()
                : cap.getBorrowedActiveSkills()).contains(key)) return valid(saved.skillMultiplier(spec));
        for (var slot : SLOTS) {
            var item = caster.getItemBySlot(slot);
            if (item.isEmpty()) continue;
            var list = ConceptItemGrafting.getGraftedTraitsTag(item);
            for (int i = 0; i < list.size(); i++) {
                var desc = list.getCompound(i);
                if (key.equals(desc.getString("keyId")) && (hit ? KIND_NATIVE_ON_HIT : KIND_NATIVE_SKILL)
                        .equals(desc.getString("graftKind"))) return read(desc.getCompound("paperTag"));
            }
        }
        return 1;
    }

    private record Rate(double value, DoubleConsumer apply) {}
    private static final class Fields extends LinkedHashMap<String, Rate> {
        void add(String label, double value, DoubleConsumer apply) {
            String clean = label.replaceAll("§.|[^\\p{L}\\p{N}_-]", "");
            if (clean.isEmpty()) clean = "招式";
            if (clean.codePointCount(0, clean.length()) > 22) clean = clean.substring(0, clean.offsetByCodePoints(0, 22));
            String base = FIELD + "·" + clean;
            String key = base;
            for (int i = 2; containsKey(key); ++i) key = base + "·" + i;
            put(key, new Rate(value, apply));
        }

        void list(List<String> out) {
            forEach((key, entry) -> out.add(key + "=" + decimal(entry.value)));
        }

        void plan(Map<String, String> input, List<Runnable> changes) {
            var used = new java.util.HashSet<Rate>();
            for (var it = input.entrySet().iterator(); it.hasNext();) {
                var field = it.next();
                String key = field.getKey();
                if (!requested(key)) continue;
                Rate target = get(key);
                if (target == null && !key.startsWith(FIELD + "·") && size() == 1) target = values().iterator().next();
                if (target == null) throw error(isEmpty() ? "这里没有可改的战斗技能" : "请点选具体技能的倍率");
                if (!used.add(target)) throw error("同一招的倍率写了两遍");
                String raw = field.getValue().strip().replaceFirst("^[xX×*]\\s*", "").replaceFirst("倍$", "").strip();
                boolean percent = raw.endsWith("%") || raw.endsWith("％");
                double value = switch (raw) {
                    case "原样", "还原", "重置", "清除" -> 1;
                    default -> percent ? number(raw.substring(0, raw.length()-1), 0, (double)Float.MAX_VALUE*100) / 100
                            : number(raw, 0, Float.MAX_VALUE);
                };
                var apply = target.apply;
                changes.add(() -> apply.accept(value));
                it.remove();
            }
        }
    }

    private static boolean requested(String key) {
        return key.startsWith(FIELD + "·") || key.equals(FIELD) || key.equals("倍率") || key.equals("伤害倍率");
    }

    private static boolean combat(String spec) {
        int split = spec.indexOf('|');
        if (split < 1) return false;
        String type = spec.substring(0, split);
        return switch (type) {
            case "lay_egg", "enderman_tp", "voice_mimic", "ai_dominate", "vex_phase", "phase_ghost",
                    "summon_ally", SkillChannels.FORM -> false;
            default -> NativeMobMechanicEngine.isMobCastableCombatSkill(type);
        };
    }

    private static boolean supported(CompoundTag paper) {
        if (paper == null) return false;
        String kind = paper.getString(TAG_PAPER_KIND), id = paper.getString(TAG_KEY_ID);
        if (KIND_NATIVE_ON_HIT.equals(kind)) return !id.isEmpty();
        if (ItemPowerActivation.isPower(paper)) return !PlacementPower.paper(paper)
                && ItemPowerActivation.active(ItemPowerActivation.source(paper), true);
        return (KIND_NATIVE_SKILL.equals(kind) || KIND_MOD_GOAL.equals(kind)) && combat(id);
    }

    private static Fields stack(ItemStack stack, CompoundTag root) {
        Fields fields = new Fields();
        if (root == null) return fields;
        if (stack.getItem() instanceof JsonTraitPaperItem && supported(root)) {
            fields.put(FIELD, new Rate(read(root), value -> store(root, value)));
        }
        var list = root.getList(ConceptItemGrafting.TAG_GRAFTED_TRAITS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); ++i) {
            var paper = list.getCompound(i).getCompound("paperTag");
            if (supported(paper)) fields.add(paper.getString(TAG_DISPLAY_LABEL), read(paper), value -> store(paper, value));
        }
        return fields;
    }

    public static void words(ItemStack stack, List<String> out) {
        stack(stack, ConceptRules.data(stack)).list(out);
    }

    public static void revise(ItemStack item, Map<String, String> input) {
        if (input.keySet().stream().noneMatch(SkillInk::requested)) return;
        var root = ConceptRules.snapshot(item);
        var changes = new ArrayList<Runnable>();
        stack(item, root).plan(input, changes);
        changes.forEach(Runnable::run);
        ConceptRules.replace(item, root);
    }

    private static Fields body(LivingEntity body, SeveredCapabilityImpl cap) {
        Fields fields = new Fields();
        if (cap == null) return fields;
        for (String spec : cap.getBorrowedActiveSkills()) {
            if (!combat(spec)) continue;
            String label = NativeMobMechanicEngine.extractSkillLabel(spec);
            if (spec.startsWith("item_power_cast|")) {
                String id = spec.split("\\|", 3)[1];
                var powers = body.getPersistentData().getList(PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS, Tag.TAG_COMPOUND);
                for (int i = 0; i < powers.size(); ++i) {
                    var power = powers.getCompound(i);
                    if (power.getString("itemId").equals(id)) fields.add(label, read(power), value -> store(power, value));
                }
            } else fields.add(label, valid(cap.skillMultiplier(spec)), value -> cap.skillMultiplier(spec, value));
        }
        for (String id : cap.getBorrowedNativeOnHitEntities()) {
            String spec = HIT + id;
            fields.add("近战·" + id.substring(id.indexOf(':')+1), valid(cap.skillMultiplier(spec)), value -> cap.skillMultiplier(spec, value));
        }
        return fields;
    }

    public static void words(LivingEntity body, List<String> out) {
        var cap = SeveredCapabilityProvider.get(body).orElse(null);
        if (cap instanceof SeveredCapabilityImpl saved) body(body, saved).list(out);
    }

    public static void prepare(LivingEntity body, Map<String, String> input, List<Runnable> changes) {
        if (input.keySet().stream().noneMatch(SkillInk::requested)) return;
        var cap = SeveredCapabilityProvider.get(body).orElse(null);
        if (!(cap instanceof SeveredCapabilityImpl saved)) throw error("这一位没有借来的技能");
        body(body, saved).plan(input, changes);
        changes.add(() -> SeveredCapabilityProvider.syncToPersistentData(body, cap));
    }
}
