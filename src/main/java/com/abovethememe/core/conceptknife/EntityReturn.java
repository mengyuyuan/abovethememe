package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityImpl;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.ItemStack;

import static com.abovethememe.item.JsonTraitPaperItem.*;
import static com.abovethememe.core.conceptknife.EntityConceptRulesHandler.*;
import static com.abovethememe.core.conceptknife.NativeMobMechanicEngine.*;

/** Undo only the source's missing ability. No borrowed entry, ability echo or extra attribute. */
public final class EntityReturn {
    private static final String STATE = "abovethememe:cut_state";
    private static final String FLIGHT = "bio:" + BIO_FLIGHT;
    private static final String PHYSICS = "core:" + ISeveredCapability.TRAIT_PHYSICS;
    private EntityReturn() {}

    static ItemStack mark(ItemStack paper, LivingEntity source, String slot) {
        var mark = CutOrigin.stamp(paper);
        mark.putString("entity", source.getUUID().toString());
        mark.putString("slot", slot);
        return paper;
    }

    static ItemStack core(ItemStack paper, LivingEntity source, int bit) {
        return mark(paper, source, "core:" + bit);
    }

    // Only the server's original entity holds mutable state. Never import
    // arbitrary persistent data, flight permissions or a mob's AI from paper.
    static CompoundTag remember(LivingEntity target, String key) {
        var root = target.getPersistentData();
        var slots = root.getCompound(STATE);
        CompoundTag state = new CompoundTag();
        slots.put(key, state);
        root.put(STATE, slots);
        return state;
    }

    static void forget(LivingEntity target) {
        target.getPersistentData().remove(STATE);
    }

    static void rememberBody(LivingEntity target, String key) {
        if (FLIGHT.equals(key) || PHYSICS.equals(key)) {
            var data = remember(target, key);
            data.putBoolean("weightless", target.isNoGravity());
            if (target instanceof ServerPlayer player) {
                data.putBoolean("mayfly", player.getAbilities().mayfly);
                data.putBoolean("flying", player.getAbilities().flying);
            }
        } else if (("bio:" + BIO_SHEEP_WOOL).equals(key) && target instanceof Sheep sheep) {
            remember(target, key).putBoolean("shorn", sheep.isSheared());
        } else if (("bio:" + BIO_CHICKEN_EGG).equals(key) && target instanceof Chicken chicken) {
            remember(target, key).putInt("eggTime", chicken.eggTime);
        }
    }

    /** Old saves have a display name but no UUID. Require both name and an outstanding cut. */
    static String slot(CompoundTag paper, String owner, String name) {
        if (paper == null) return "";
        if (paper.contains(CutOrigin.ROOT)) {
            var mark = CutOrigin.read(paper);
            return mark != null && owner.equals(mark.getString("entity")) ? mark.getString("slot") : "";
        }
        if (paper.getInt(TAG_TRAIT_BIT) == ISeveredCapability.TRAIT_MODEL_TEXTURE) {
            String player = paper.getCompound(TAG_APPEARANCE_NBT).getString("abovethememe:player_uuid");
            if (!player.isEmpty()) return player.equals(owner) ? "core:" + ISeveredCapability.TRAIT_MODEL_TEXTURE : "";
        }
        if (name.isEmpty() || !name.equals(paper.getString(TAG_SOURCE_NAME))) return "";
        String id = paper.getString(TAG_KEY_ID);
        return switch (paper.getString(TAG_PAPER_KIND)) {
            case KIND_CORE, KIND_MOD_MECH, "" -> "core:" + paper.getInt(TAG_TRAIT_BIT);
            case KIND_BIO_PASSIVE -> switch (id) {
                case BIO_CONCEPT_ATTACK_SURGE -> KEY_SEVERED_ATTACK;
                case BIO_CONCEPT_DEFENSE_AEGIS -> KEY_SEVERED_DEFENSE;
                case BIO_CONCEPT_INVULN_FRAME -> KEY_SEVERED_INVULN;
                default -> "bio:" + id;
            };
            case KIND_MOD_ATTR -> "attr:" + id;
            case KIND_MOD_NBT -> id.startsWith("synched:") ? id : "nbt:" + id;
            case KIND_MOD_GOAL -> "goal:" + id;
            case KIND_NATIVE_ON_HIT -> "native_hit:" + id;
            case KIND_NATIVE_SKILL -> "active_skill:" + id;
            case KIND_FACTION -> "faction:" + id;
            case KIND_CONCEPT_RULE -> switch (id) {
                case "physics_gravity", "physics_zero_g" -> PHYSICS;
                case BIO_HATRED_MAGNET -> "bio:" + BIO_HOSTILITY;
                case BIO_SCALE -> "bio:" + BIO_SCALE;
                case BIO_KEEP_INVENTORY -> "rule:drop_lock";
                case "sound:minecraft:block.stone.step" -> "bio:" + BIO_SILENT_FOOTSTEPS;
                default -> id.startsWith("sound:") ? "bio:" + BIO_VOICE : "";
            };
            default -> "";
        };
    }

    static boolean missing(ISeveredCapability cap, String key, int bit) {
        if (key.isEmpty()) return false;
        if (key.startsWith("core:")) {
            return Integer.bitCount(bit) == 1 && key.equals("core:" + bit) && cap.hasSeveredTrait(bit);
        }
        return (key.startsWith("bio:") || key.startsWith("attr:") || key.startsWith("goal:")
                || key.startsWith("nbt:") || key.startsWith("synched:") || key.startsWith("obs_eff:")
                || key.startsWith("native_hit:") || key.startsWith("active_skill:") || key.startsWith("faction:")
                || key.equals(KEY_SEVERED_ATTACK) || key.equals(KEY_SEVERED_DEFENSE)
                || key.equals(KEY_SEVERED_INVULN) || key.equals("rule:drop_lock")) && cap.hasSeveredKey(key);
    }

    public static void lend(ISeveredCapability cap, String slot, CompoundTag paper) {
        if (cap instanceof SeveredCapabilityImpl actual) actual.trackSource(slot, CutOrigin.read(paper));
    }

    static void reissue(ISeveredCapability cap, String slot, ItemStack paper) {
        if (cap instanceof SeveredCapabilityImpl actual) CutOrigin.passOn(paper, actual.takeSource(slot));
    }

    public static boolean restore(LivingEntity target, CompoundTag paper) {
        if (paper == null || target.level().isClientSide) return false;
        String key = slot(paper, target.getUUID().toString(), target.getDisplayName().getString());
        if (key.isEmpty()) return false;
        if (key.startsWith("effect:") && KIND_EFFECT.equals(paper.getString(TAG_PAPER_KIND))
                && key.equals("effect:" + paper.getString(TAG_EFFECT_ID))) {
            var effect = CarrierEffects.read(paper, "");
            if (effect == null) return false;
            target.addEffect(effect);
            return true;
        }
        var cap = SeveredCapabilityProvider.get(target).orElse(null);
        int bit = paper.getInt(TAG_TRAIT_BIT);
        if (cap == null || !missing(cap, key, bit)) return false;
        var slots = target.getPersistentData().getCompound(STATE);
        var saved = slots.getCompound(key);
        if (key.startsWith("core:")) {
            if (bit == ISeveredCapability.TRAIT_DAMAGE_CAP) cap.setBypassDamageCapUntilTick(0);
            if (bit == ISeveredCapability.TRAIT_REGEN_COLONY && saved.contains("absorption")) {
                target.setAbsorptionAmount(Math.max(target.getAbsorptionAmount(), saved.getFloat("absorption")));
                for (String field : COLONY) if (saved.contains(field))
                    target.getPersistentData().put(field, saved.get(field).copy());
            }
            ConceptKnifeDispatcher.restoreSeveredCoreTrait(target, cap, bit);
            if (bit == ISeveredCapability.TRAIT_MODEL_TEXTURE) target.refreshDimensions();
            if (PHYSICS.equals(key)) GravityAxis.set(target, DirectionRules.state(paper));
        } else {
            cap.getSeveredKeys().remove(key);
            if (key.startsWith("active_skill:wither_storm_tractor|") && saved.getBoolean("linked"))
                cap.getSeveredKeys().remove("bio:" + BIO_WITHER_STORM_TRACTOR);
            if (cap instanceof SeveredCapabilityImpl actual) actual.restoreCutGoals(key);
            restoreKey(target, key, saved);
        }
        if (PHYSICS.equals(key) || FLIGHT.equals(key)) {
            if (saved.contains("weightless")) target.setNoGravity(saved.getBoolean("weightless"));
            if (!cap.hasSeveredKey(FLIGHT) && !cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS)) {
                target.getPersistentData().remove("abovethememe:severed_flight");
                if (target instanceof ServerPlayer player) {
                    player.getAbilities().mayfly |= player.isCreative() || player.isSpectator() || saved.getBoolean("mayfly");
                    if (player.getAbilities().mayfly && saved.getBoolean("flying")) player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                }
            }
        }
        slots.remove(key);
        if (slots.isEmpty()) forget(target);
        if (!key.startsWith("core:")) {
            SeveredCapabilityProvider.syncToPersistentData(target, cap);
            ConceptKnifeDispatcher.syncSever(target);
        }
        return true;
    }

    static final String[] COLONY = {"srpsystem:colony", "srp_colony", "Colony"};

    private static void restoreKey(LivingEntity target, String key, CompoundTag data) {
        if (key.equals("bio:" + BIO_VOICE)) {
            target.setSilent(data.getBoolean("silent"));
        } else if (key.equals("bio:" + BIO_SCALE)) {
            applyCustomScale(target, data.contains("scale") ? data.getFloat("scale") : 1.0f);
        } else if (key.equals("bio:" + BIO_SHEEP_WOOL) && target instanceof Sheep sheep) {
            sheep.setSheared(data.getBoolean("shorn"));
        } else if (key.equals("bio:" + BIO_CHICKEN_EGG) && target instanceof Chicken chicken && data.contains("eggTime")) {
            chicken.eggTime = data.getInt("eggTime");
        } else if (key.startsWith("attr:")) {
            ModMechanicInspector.restoreAttribute(target, key.substring(5));
        } else if (key.startsWith("synched:") && data.contains("raw")) {
            ModEntityDeepInspector.setSynchedFieldValue(target, key, data.get("raw"));
        } else if (key.startsWith("nbt:") && data.contains("raw")) {
            String path = key.substring(4);
            String leaf = path.substring(path.lastIndexOf('.') + 1);
            if (data.getBoolean("persistent")) {
                CompoundTag root = target.getPersistentData();
                if (data.getBoolean("direct")) root.put(path, data.get("raw").copy());
                else {
                    for (String part : path.substring(0, path.lastIndexOf('.')).split("\\.")) root = root.getCompound(part);
                    root.put(leaf, data.get("raw").copy());
                }
            }
            ModEntityDeepInspector.tryReflectivelyApplyNbtField(target, leaf, data.get("raw"));
        } else {
            ModMechanicInspector.restoreBody(target, key, data);
        }
    }
}
