package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.core.resonance.ActionMedia;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.abovethememe.port.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Server-side measurements. The dissection screen uses only stable identifiers.
 * Parameters are read again from the source at sever time, never from the client.
 * A paper carries a bounded immutable snapshot, independent of future observations.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class KnifeCombatMemory {
    static final String VOLLEY = "observed_volley";
    static final String STRIKE = "observed_strike";
    static final String EFFECT_PREFIX = "obs_eff:";
    private static final String DATA = "abovethememe:battle_samples";
    private static final String EFFECT = "effect";
    private static final String REPLAY = "abovethememe:volley_replay";
    private static final String IMPRINTS = "abovethememe:volley_effects";
    private static final int MAX_IMPRINTS = 4;
    private static final EquipmentSlot[] GRAFT_PRIORITY = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final int PER_KIND = 12;
    private static final int SPECIES = 256;
    private static final ThreadLocal<MobEffectInstance> ATTRIBUTED = new ThreadLocal<>();

    // Only server thread data. Retain no entity/world references after unload.
    private static final Map<ResourceLocation, CompoundTag> SHARED = new LinkedHashMap<>();
    private KnifeCombatMemory() {}

    static void clear() {
        SHARED.clear();
        StrikeInheritance.clear();
    }

    private static CompoundTag getOrCreate(CompoundTag parent, String key) {
        if (!parent.contains(key, Tag.TAG_COMPOUND)) parent.put(key, new CompoundTag());
        return parent.getCompound(key);
    }

    private static void store(CompoundTag group, String id, CompoundTag entry) {
        if (!group.contains(id) && group.size() >= PER_KIND) {
            String oldest = null;
            for (String key : group.getAllKeys()) {
                if (oldest == null || group.getCompound(key).getLong("tick") < group.getCompound(oldest).getLong("tick")) {
                    oldest = key;
                }
            }
            if (oldest != null) group.remove(oldest);
        }
        group.put(id, entry);
    }

    private static void remember(LivingEntity owner, String kind, String id, CompoundTag entry) {
        if (!(owner.level() instanceof ServerLevel) || id.length() > 145) return;
        entry.putLong("tick", owner.level().getGameTime());
        CompoundTag own = getOrCreate(owner.getPersistentData(), DATA);
        store(getOrCreate(own, kind), id, entry);
        if (owner instanceof Player) return;
        ResourceLocation species = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(owner.getType());
        if (species == null) return;
        if (!SHARED.containsKey(species) && SHARED.size() >= SPECIES) {
            SHARED.remove(SHARED.keySet().iterator().next());
        }
        CompoundTag shared = SHARED.computeIfAbsent(species, ignored -> new CompoundTag());
        // A direct status can arrive later in the same tick. Keep its strike row
        // linked until either map replaces the sample. Rows contain no live entities.
        store(getOrCreate(shared, kind), id, STRIKE.equals(kind) ? entry : entry.copy());
    }

    private static Map<String, CompoundTag> samples(LivingEntity owner, String kind) {
        Map<String, CompoundTag> out = new LinkedHashMap<>();
        if (!(owner.level() instanceof ServerLevel)) return out;
        CompoundTag own = owner.getPersistentData().getCompound(DATA);
        CompoundTag shared = owner instanceof Player ? null : SHARED.get(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(owner.getType()));
        collect(own.getCompound(kind), out);
        if (shared != null) collect(shared.getCompound(kind), out);
        return out;
    }

    private static void collect(CompoundTag group, Map<String, CompoundTag> out) {
        if (group.isEmpty()) return;
        group.getAllKeys().stream().filter(id -> id.length() <= 145)
                .sorted(java.util.Comparator.<String>comparingLong(id -> group.getCompound(id).getLong("tick"))
                        .reversed().thenComparing(java.util.Comparator.naturalOrder()))
                .limit(PER_KIND).forEach(id -> out.putIfAbsent(id, group.getCompound(id)));
    }

    /**
     * Forge posts Added before inserting the effect into the map. Resolve a real
     * source at canBeAffected time instead of removing an older, unrelated buff.
     */
    public static boolean deniedBySource(LivingEntity victim, MobEffectInstance effect, @Nullable Entity source) {
        if (!(victim.level() instanceof ServerLevel) || DynamicModBehaviorSniffer.isConceptKnifeCastInProgress()) return false;
        if (replayContext() || borrowedEffect(source)) return false;
        LivingEntity owner = null;
        if (source instanceof Projectile shot) {
            if (isReplay(shot)) return false;
            if (shot.getOwner() instanceof LivingEntity shooter) owner = shooter;
        } else if (source instanceof LivingEntity living) {
            owner = living;
        } else if (source == null && effect.getEffect().value().isBeneficial()) {
            owner = victim;
        }
        if (owner == null || (owner instanceof Player && source == null)) return false;
        var cap = SeveredCapabilityProvider.get(owner).orElse(null);
        if (cap == null || cap.getSeveredKeys().isEmpty()) return false;
        var id = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value());
        return id != null && cap.hasSeveredKey(EFFECT_PREFIX + id);
    }

    /** Nested effects (e.g. author substitutions) must not inherit another status's source. */
    public static MobEffectInstance enterAttributedEffect(MobEffectInstance incoming) {
        var previous = ATTRIBUTED.get();
        ATTRIBUTED.set(incoming);
        return previous;
    }

    public static void restoreAttributedEffect(@Nullable MobEffectInstance previous) {
        if (previous == null) ATTRIBUTED.remove();
        else ATTRIBUTED.set(previous);
    }

    static boolean allowLastAttackerFallback(LivingEntity victim, MobEffectInstance incoming) {
        return incoming != ATTRIBUTED.get() && !DynamicModBehaviorSniffer.isConceptKnifeCastInProgress()
                && !(victim.getLastHurtByMob() instanceof Player)
                && victim.tickCount - victim.getLastHurtByMobTimestamp() <= 2;
    }

    static void rememberEffect(LivingEntity owner, String id, MobEffectInstance effect) {
        CompoundTag sample = new CompoundTag();
        sample.putInt("amp", Mth.clamp(effect.getAmplifier(), 0, 255));
        sample.putInt("duration", effect.isInfiniteDuration() ? -1 : Mth.clamp(effect.getDuration(), 1, 72000));
        CarrierEffects.appearance(sample, effect);
        remember(owner, EFFECT, id, sample);
    }

    static List<MobEffectInstance> effects(LivingEntity target) {
        Map<String, CompoundTag> seen = samples(target, EFFECT);
        // Legacy worlds and records from add-ons may have a registry id but no measured magnitude.
        var local = target.getPersistentData().getList(DynamicModBehaviorSniffer.TAG_OBS_EFFECT, Tag.TAG_STRING);
        for (int i = 0; i < Math.min(local.size(), PER_KIND); i++) seen.putIfAbsent(local.getString(i), new CompoundTag());
        var species = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (species != null && !(target instanceof Player)) {
            for (String id : DynamicModBehaviorSniffer.getObservedEffectsForType(species.toString())) {
                seen.putIfAbsent(id, new CompoundTag());
            }
        }
        List<MobEffectInstance> out = new ArrayList<>();
        for (var e : seen.entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(e.getKey());
            MobEffect effect = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id);
            if (effect == null) continue;
            var data = e.getValue();
            int duration = data.contains("duration") ? data.getInt("duration") : 200;
            out.add(CarrierEffects.instance(effect, duration == -1 ? -1 : Mth.clamp(duration, 1, 72000),
                    data.getInt("amp"), data));
        }
        return out;
    }

    /**
     * Run at the entity join hook, after the firing mod has supplied its launch data.
     * A cut is matched even when the caster is temporarily ineligible for observation.
     */
    static boolean interceptVolley(LivingEntity owner, Projectile projectile, ResourceLocation id) {
        if (!(owner.level() instanceof ServerLevel) || id.toString().length() > 120) return false;
        if (severed(owner, VOLLEY, id.toString())) return true; // v0.3.0 wildcard
        boolean record = !DynamicModBehaviorSniffer.isBorrowedOrConceptCast(owner);
        if (!record && !hasVariantCut(owner, id.toString())) return false;
        try {
            ShotSignature signature = ShotSignature.read(owner, projectile, id);
            if (severed(owner, VOLLEY, signature.key())) return true;
            if (!record) return false;
            DynamicModBehaviorSniffer.recordObservedProjectile(owner, id.toString());
            observeVolley(owner, projectile, id, signature);
        } catch (RuntimeException | LinkageError incompatible) {
            AboveTheMemeMod.LOGGER.debug("Could not read attack data from {}", id, incompatible);
        }
        return false;
    }

    private static void observeVolley(LivingEntity owner, Projectile projectile, ResourceLocation id, ShotSignature signature) {
        CompoundTag group = owner.getPersistentData().getCompound(DATA).getCompound(VOLLEY);
        CompoundTag prev = group.getCompound(signature.key());
        CompoundTag sample = new CompoundTag();
        if (projectile instanceof ThrownPotion thrown) {
            var potion = PotionUtils.getPotion(thrown.getItem());
            ResourceLocation potionId = potion == PotionUtils.EMPTY ? ResourceLocation.withDefaultNamespace("empty")
                    : net.minecraft.core.registries.BuiltInRegistries.POTION.getKey(potion);
            if ((potion == com.abovethememe.port.PotionUtils.EMPTY && !ShotSignature.hasExtras(signature.row()))
                    || potionId == null || potionId.toString().length() > 60) return;
            sample.putString("potion", potionId.toString());
            sample.putBoolean("lingering", thrown.getItem().is(Items.LINGERING_POTION));
        }
        long now = owner.level().getGameTime();
        boolean sameTick = prev.contains("tick") && prev.getLong("tick") == now;
        boolean continuing = signature.channelEnd() > 0 && prev.contains("start")
                && prev.getLong("channelEnd") == signature.channelEnd()
                && now >= prev.getLong("start") && now - prev.getLong("start") <= VolleySequence.MAX_TICKS;
        boolean sameBurst = sameTick || continuing;
        long started = continuing ? prev.getLong("start") : now;
        if (signature.channelEnd() > 0) {
            sample.putLong("channelEnd", signature.channelEnd());
            sample.putLong("start", started);
        }
        if (started < now) signature.row().putInt("after", (int)(now - started));
        byte[] previous = sameBurst ? prev.getByteArray("shots") : new byte[0];
        byte[] captured = KnifeVolley.append(previous, projectile.getDeltaMovement());
        if (captured == previous && previous.length < KnifeVolley.MAX_SHOTS * 4) return;
        if (!ProjectileInheritance.append(sample, sameBurst ? prev : null, projectile,
                owner.getEyePosition(), signature.row())) return;
        sample.putByteArray("shots", captured);
        if (!signature.label().isEmpty()) sample.putString("variant", signature.label());
        String media = ActionMedia.observe(owner, id, projectile, projectile.getDeltaMovement(), signature.profile());
        if (started == now) {
            if (ActionMedia.validId(media)) sample.putString("media", media);
        } else {
            sample.putString("media", prev.getString("media"));
            if (!sameTick && ActionMedia.validId(media)) signature.row().putString("waveMedia", media);
        }
        // Supersede stale, unqualified measurements, but never undo an existing legacy cut.
        group.remove(id.toString());
        remember(owner, VOLLEY, signature.key(), sample);
    }

    private static String stableKey(String kind, String id) {
        String base = ShotSignature.base(id);
        return kind + "|" + base + "|" + (VOLLEY.equals(kind) ? "实战弹幕" : "伤害法则") + id.substring(base.length());
    }

    private static boolean hasVariantCut(LivingEntity source, String projectileId) {
        return NativeMobMechanicEngine.hasSeveredActiveSkillPrefix(source, stableKey(VOLLEY, projectileId) + "#");
    }

    static boolean severed(LivingEntity source, String kind, String id) {
        return SeveredCapabilityProvider.get(source).map(cap ->
                cap.hasSeveredKey("active_skill:" + stableKey(kind, id)) || id.indexOf('#') >= 0
                        && cap.hasSeveredKey("active_skill:" + stableKey(kind, ShotSignature.base(id)))).orElse(false);
    }

    private static boolean legacyVolleyCut(LivingEntity source, String kind, String id) {
        return VOLLEY.equals(kind) && NativeMobMechanicEngine.hasSeveredActiveSkillPrefix(source,
                "mod_proj|" + ShotSignature.base(id) + "|");
    }

    private static boolean foreign(ResourceLocation id) {
        return id != null && !"minecraft".equals(id.getNamespace()) && !AboveTheMemeMod.MOD_ID.equals(id.getNamespace());
    }

    @Nullable
    private static ResourceLocation damageId(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return null;
        ResourceLocation id = source.typeHolder().unwrapKey().map(ResourceKey::location).orElse(null);
        return foreign(id) ? id : null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void preventSeveredDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel)) return;
        if (event.getSource().getDirectEntity() != null && borrowedEffect(event.getSource().getDirectEntity())) return;
        Entity direct=event.getSource().getDirectEntity();
        if (isReplay(direct)) {
            Entity caster=direct instanceof Projectile shot ? shot.getOwner() : event.getSource().getEntity();
            if (caster instanceof LivingEntity owner && protectedTarget(owner, event.getEntity())) {
                event.setCanceled(true);
            }
            return;
        }
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker)
                || DynamicModBehaviorSniffer.isConceptKnifeCastInProgress()) return;
        ResourceLocation id = damageId(event.getSource());
        if (id != null && severed(attacker, STRIKE, id.toString())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void recordDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity().level() instanceof ServerLevel) || Port.canceledDamage(event)
                || !(event.getSource().getEntity() instanceof LivingEntity attacker) || event.getEntity() == attacker
                || event.getSource().getDirectEntity() != null && borrowedEffect(event.getSource().getDirectEntity())
                || isReplay(event.getSource().getDirectEntity())
                || !Float.isFinite(event.getNewDamage()) || event.getNewDamage() <= 0.0f) return;
        ResourceLocation id = damageId(event.getSource());
        if (id == null || replayContext() || DynamicModBehaviorSniffer.isBorrowedOrConceptCast(attacker)
                || severed(attacker, STRIKE, id.toString())) return;
        CompoundTag sample = new CompoundTag();
        if (event.getSource().getDirectEntity() == attacker) {
            StrikeInheritance.damage(attacker, event.getEntity(), sample, event.getNewDamage());
        }
        sample.putInt("tenths", Mth.clamp(Math.round(event.getNewDamage() * 10.0f), 1, 240));
        String media = ActionMedia.observe(attacker, id, event.getEntity(), event.getEntity().position().subtract(attacker.position()));
        if (ActionMedia.validId(media)) sample.putString("media", media);
        remember(attacker, STRIKE, id.toString(), sample);
    }

    static String firstSample(LivingEntity target, String kind) {
        for (var entry : samples(target, kind).entrySet()) {
            if (severed(target, kind, entry.getKey()) || legacyVolleyCut(target, kind, entry.getKey())) continue;
            String spec = bake(kind, entry.getKey(), entry.getValue());
            if (spec.isEmpty()) continue;
            if (!STRIKE.equals(kind) || damageAvailable(target, entry.getKey())) {
                return freeze((ServerLevel)target.level(), kind, entry.getKey(), entry.getValue());
            }
        }
        return "";
    }

    private static boolean damageAvailable(LivingEntity target, String key) {
        var id = ResourceLocation.tryParse(key);
        if (!foreign(id)) return false;
        var type = target.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolder(ResourceKey.create(Registries.DAMAGE_TYPE, id)).orElse(null);
        return type != null && !type.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    /** Freeze only a key that is actually present on the live source. */
    static String freezeSkill(LivingEntity target, String spec) {
        String kind;
        if (spec.startsWith(NativeEffectInheritance.KIND + "|")) return NativeEffectInheritance.freezeSkill(target, spec);
        if (spec.startsWith(VanillaAndForgeCloud.KIND + "|")) return VanillaAndForgeCloud.freezeSkill(target, spec);
        if (spec.startsWith(VOLLEY + "|")) kind = VOLLEY;
        else if (spec.startsWith(STRIKE + "|")) kind = STRIKE;
        else if (spec.startsWith("mod_proj|")) {
            String id = spec.split("\\|", 3)[1];
            return severed(target, VOLLEY, id) || hasVariantCut(target, id)
                    || legacyVolleyCut(target, VOLLEY, id) ? "" : spec;
        } else return spec;
        for (var entry : samples(target, kind).entrySet()) {
            if (stableKey(kind, entry.getKey()).equals(spec) && !severed(target, kind, entry.getKey())
                    && !legacyVolleyCut(target, kind, entry.getKey())) {
                return freeze((ServerLevel)target.level(), kind, entry.getKey(), entry.getValue());
            }
        }
        return "";
    }

    // Old papers have no suffix. Referenced settings and recordings stay in world data.
    private record Capture(String base, String media, String settings) {
        @Nullable static Capture parse(String raw) {
            String[] fields = raw.split("~", -1);
            if (fields.length == 1) return new Capture(raw, "", "");
            if (fields.length != 3 || !fields[1].isEmpty() && !ActionMedia.validId(fields[1])
                    || !fields[2].isEmpty() && !ProjectileInheritance.validId(fields[2])) return null;
            return new Capture(fields[0], fields[1], fields[2]);
        }
    }

    private static String freeze(ServerLevel level, String kind, String key, CompoundTag data) {
        String spec = bake(kind, key, data);
        if (spec.isEmpty()) return "";
        String media = data.getString("media");
        if (!ActionMedia.validId(media)) media = "";
        String settings = ProjectileInheritance.retain(level, VOLLEY.equals(kind) ? ShotSignature.base(key) : "strike/" + key, data);
        if (media.isEmpty() && settings.isEmpty()) return spec;
        if (!media.isEmpty()) ActionMedia.retain(level, media);
        var rows = data.getList("settings", Tag.TAG_COMPOUND);
        for (int i = 0; i < rows.size(); i++) {
            String wave = rows.getCompound(i).getString("waveMedia");
            if (!wave.isEmpty()) ActionMedia.retain(level, wave);
        }
        int label = spec.lastIndexOf('|');
        return spec.substring(0, label) + "~" + media + "~" + settings + spec.substring(label);
    }

    private static String bake(String kind, String key, CompoundTag data) {
        key = ShotSignature.base(key);
        ResourceLocation id = ResourceLocation.tryParse(key);
        if (id == null) return "";
        String param;
        String label;
        if (VOLLEY.equals(kind)) {
            if (!DynamicModBehaviorSniffer.isAllowedObservedProjectile(id) || !net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(id)) return "";
            byte[] shots = data.getByteArray("shots");
            String encoded = KnifeVolley.encode(shots);
            if (encoded.isEmpty()) return "";
            param = key + ";" + encoded;
            if (data.contains("potion")) param += ";" + data.getString("potion") + ";" + (data.getBoolean("lingering") ? "1" : "0");
            var projectile = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
            String translated = projectile == null ? "" : projectile.getDescription().getString();
            String name = translated.isBlank() || translated.startsWith("entity.") ? id.getPath() : translated;
            String qualifier = data.getString("variant");
            if (!qualifier.isEmpty()) name = data.contains("potion") ? qualifier : qualifier + " · " + name;
            String count = " ×" + Math.max(shots.length / 4, ProjectileInheritance.count(data));
            int room = 26 - count.length();
            if (name.length() > room) name = name.substring(0, room - 1) + "…";
            label = name.replace('|', ' ') + count;
        } else {
            if (!foreign(id) || data.getInt("tenths") <= 0) return "";
            param = key + ";" + Math.min(240, data.getInt("tenths"));
            label = "伤害法则 · " + id.getPath();
        }
        // Allow space for both retained IDs in a long modded potion identifier.
        if (param.length() > 252 || param.indexOf('|') >= 0) return "";
        if (label.length() > 26) label = label.substring(0, 25) + "…";
        return kind + "|" + param + "|" + label;
    }

    static void appendEntries(List<OpenTraitSeverScreenPacket.TraitEntry> out, LivingEntity target,
                              @Nullable ISeveredCapability cap, String kind) {
        for (var e : samples(target, kind).entrySet()) {
            String id = e.getKey();
            String frozen = bake(kind, id, e.getValue());
            if (frozen.isEmpty()) continue;
            String stable = stableKey(kind, id);
            String title = NativeMobMechanicEngine.extractSkillLabel(frozen);
            String detail;
            if (VOLLEY.equals(kind)) {
                var sample = e.getValue();
                detail = "按 G 发射 · 保留原弹体与弹道";
                if (sample.contains("potion")) {
                    detail = sample.getBoolean("lingering")
                            ? "按 G 投掷 · 落地后留下持续生效的药雾"
                            : "按 G 投掷 · 命中后向周围喷溅药液";
                }
                if (sample.contains("start") && sample.getLong("start") < sample.getLong("tick")) {
                    detail += " · 连续施放 " + (sample.getLong("tick") - sample.getLong("start") + 1) + " 刻";
                }
                // Registry IDs stay searchable and appear on a secondary line in the tooltip.
                detail += "\n" + ShotSignature.base(id);
                if (sample.contains("potion")) detail += " · " + sample.getString("potion");
            } else {
                if (!damageAvailable(target, id)) continue;
                detail = String.format(Locale.ROOT, "按 G 复现 %.1f 点基础伤害，沿用 %s 的伤害规则。射程 32 格。",
                        e.getValue().getList("settings", Tag.TAG_COMPOUND).isEmpty()
                                ? Math.min(240, e.getValue().getInt("tenths")) / 10f
                                : e.getValue().getList("settings", Tag.TAG_COMPOUND).getCompound(0).getFloat("amount"), id);
            }
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL,
                    0, stable, "[实战捕获] " + title, detail,
                    cap != null && (severed(target, kind, id) || legacyVolleyCut(target, kind, id))));
        }
    }

    static boolean castStrike(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target, String param) {
        return castStrike(level,caster,target,param,SkillChannels.Mode.BOTH);
    }

    static boolean castStrike(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target, String param,
                              SkillChannels.Mode mode) {
        if (target == null || target.level() != level || caster.distanceToSqr(target) > 32.0 * 32.0
                || protectedTarget(caster, target) || !caster.hasLineOfSight(target) || param.length() > 294) return false;
        Capture capture = Capture.parse(param);
        if (capture == null) return false;
        String[] parts = capture.base().split(";", -1);
        if (parts.length != 2) return false;
        ResourceLocation id = ResourceLocation.tryParse(parts[0]);
        if (!foreign(id)) return false;
        int tenths;
        try {
            tenths = Integer.parseInt(parts[1]);
        } catch (NumberFormatException ignored) {
            return false;
        }
        if (tenths < 1 || tenths > 240) return false;
        var type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolder(ResourceKey.create(Registries.DAMAGE_TYPE, id)).orElse(null);
        if (type == null || type.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        Vec3 point = target.getBoundingBox().getCenter();
        ListTag attached = ProjectileInheritance.resolve(level, "strike/" + id, capture.settings(), 1);
        if (attached == null) return false;
        CompoundTag row = attached.getCompound(0);
        float strength = row.contains("amount") ? row.getFloat("amount") : tenths / 10f;
        if (!Float.isFinite(strength) || strength <= 0 || strength > 2048) return false;
        if (mode.presentation())
            return ActionMedia.replay(level,caster,id,capture.media(),target,point.subtract(caster.getEyePosition()),mode.track());
        if (!target.hurt(new DamageSource(type, caster), strength)) return false;
        StrikeInheritance.apply(caster, target, row);
        if (mode!=SkillChannels.Mode.EFFECT) ActionMedia.replay(level, caster, id, capture.media(), target, point.subtract(caster.getEyePosition()));
        return true;
    }

    static boolean borrowedEffect(@Nullable Entity source) {
        return source != null && (VanillaAndForgeCloud.isReplay(source) || NativeEffectInheritance.isReplay(source));
    }

    static boolean replayContext() {
        Entity emitter = ActionMedia.currentEmitter();
        return isReplay(emitter) || borrowedEffect(emitter);
    }

    static void markReplay(Entity shot) {
        shot.getPersistentData().putBoolean(REPLAY, true);
    }

    static boolean isReplay(@Nullable Entity shot) {
        return shot!=null && !(shot instanceof LivingEntity) && shot.getPersistentData().getBoolean(REPLAY);
    }

    static boolean protectedTarget(LivingEntity caster, LivingEntity target) {
        if (!target.isAlive() || NativeMobMechanicEngine.isAlliedTo(target, caster) || caster.isAlliedTo(target)) return true;
        if (!(target instanceof Player player)) return false;
        if (player.isSpectator() || player.isCreative()) return true;
        if (caster instanceof ServerPlayer sp) return !sp.serverLevel().getServer().isPvpAllowed() || !sp.canHarmPlayer(player);
        if (caster.getPersistentData().hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)
                && caster.level() instanceof ServerLevel sl) {
            var owner = sl.getServer().getPlayerList().getPlayer(caster.getPersistentData().getUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER));
            return owner == null || !sl.getServer().isPvpAllowed() || !owner.canHarmPlayer(player);
        }
        return false;
    }

    /** Only the actual host may contribute effects, never an unrelated item in another slot. */
    private static ListTag imprints(LivingEntity caster, String param) {
        ListTag list = new ListTag();
        String prefix = VOLLEY + "|" + param + "|";
        for (var slot : GRAFT_PRIORITY) {
            ItemStack host = caster.getItemBySlot(slot);
            if (host.isEmpty() || !StackData.hasTag(host) || ConceptItemGrafting.getGraftedActiveSkills(host).stream()
                    .noneMatch(key -> key.startsWith(prefix))) continue;
            for (var effect : ConceptItemGrafting.getGraftedEffectSpecs(host)) {
                var id = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value());
                if (id == null || id.toString().length() > 120) continue;
                CompoundTag tag = new CompoundTag();
                tag.putString("id", id.toString());
                tag.putInt("duration", effect.isInfiniteDuration() ? -1 : Mth.clamp(effect.getDuration(), 1, 72000));
                tag.putInt("amp", Mth.clamp(effect.getAmplifier(), 0, 255));
                CarrierEffects.appearance(tag, effect);
                list.add(tag);
                if (list.size() >= MAX_IMPRINTS) break;
            }
            break;
        }
        return list;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onReplayImpact(ProjectileImpactEvent event) {
        Projectile shot = event.getProjectile();
        if (!(shot.level() instanceof ServerLevel) || !isReplay(shot)
                || event.isCanceled()
                || !(event.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity target)) return;
        if (!(shot.getOwner() instanceof LivingEntity caster) || protectedTarget(caster, target)) {
            event.setCanceled(true);
            return;
        }
        if (!shot.getPersistentData().contains(IMPRINTS, Tag.TAG_LIST)) return;
        ListTag imprints = shot.getPersistentData().getList(IMPRINTS, Tag.TAG_COMPOUND);
        shot.getPersistentData().remove(IMPRINTS);
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
        try {
            for (int i = 0; i < Math.min(MAX_IMPRINTS, imprints.size()); ++i) {
                CompoundTag tag = imprints.getCompound(i);
                ResourceLocation id = ResourceLocation.tryParse(tag.getString("id"));
                MobEffect effect = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id);
                if (effect == null) continue;
                MobEffectInstance instance = CarrierEffects.instance(effect, tag.getInt("duration") == -1 ? -1 : Mth.clamp(tag.getInt("duration"), 1, 72000),
                        tag.getInt("amp"), tag);
                ConceptItemGrafting.applyGraftedEffectInstance(caster, effect.isBeneficial() ? caster : target, instance);
            }
        } finally {
            DynamicModBehaviorSniffer.endConceptKnifeCast();
        }
    }

    static boolean castVolley(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target,
                              String param, Vec3 eye, Vec3 look) {
        return fireWave(level, caster, target, param, eye, look, -1);
    }

    static boolean fireWave(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target,
                            String param, Vec3 eye, Vec3 look, int delay) {
        return fireWave(level,caster,target,param,eye,look,delay,SkillChannels.Mode.BOTH);
    }

    static boolean fireWave(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target,
                            String param, Vec3 eye, Vec3 look, int delay, SkillChannels.Mode mode) {
        if (param.length() > 294) return false;
        Capture capture = Capture.parse(param);
        if (capture == null) return false;
        String[] parts = capture.base().split(";", -1);
        if (parts.length != 2 && parts.length != 4) return false;
        ResourceLocation id = ResourceLocation.tryParse(parts[0]);
        if (!DynamicModBehaviorSniffer.isAllowedObservedProjectile(id) || !net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(id)) return false;
        var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null) return false;
        ItemStack potionStack = ItemStack.EMPTY;
        if (parts.length == 4) {
            var pid = ResourceLocation.tryParse(parts[2]);
            if (pid == null) return false;
            var potion = pid.equals(ResourceLocation.withDefaultNamespace("empty")) ? PotionUtils.EMPTY
                    : net.minecraft.core.registries.BuiltInRegistries.POTION.getOptional(pid).orElse(null);
            if (potion == null || potion == PotionUtils.EMPTY && capture.settings().isEmpty()) return false;
            potionStack = PotionUtils.setPotion(new ItemStack("1".equals(parts[3])
                    ? Items.LINGERING_POTION : Items.SPLASH_POTION), potion);
        }
        Vec3 aimPoint = RealModVfxSkillEngine.resolveAimTargetPoint(level, caster, target, eye, look, 48);
        Vec3 aim = aimPoint.subtract(eye);
        List<Vec3> motions = KnifeVolley.replay(parts[1], aim);
        if (motions.isEmpty()) return false;
        ListTag settings = ProjectileInheritance.resolve(level, id.toString(), capture.settings(), motions.size());
        if (settings == null) return false;
        if (delay < 0) {
            if (!settings.isEmpty() && settings.getCompound(settings.size() - 1).getInt("after") > 0) {
                return VolleySequence.cast(level, caster, target, param, eye, look, settings, mode);
            }
            delay = 0;
        }
        String media = delay == 0 ? capture.media() : "";
        if (!settings.isEmpty()) {
            motions = ProjectileInheritance.velocities(settings, aim);
            if (motions.isEmpty()) return false;
        }
        if (mode.presentation()) {
            for (int i=0; i<settings.size(); i++) {
                var row=settings.getCompound(i);
                if (row.getInt("after")==delay && row.contains("waveMedia")) media=row.getString("waveMedia");
            }
            if (delay>0 && media.isEmpty()) return true;
            boolean played=ActionMedia.replay(level,caster,id,media,target,aim,mode.track());
            // A silent wave between two recorded sounds must not cancel the tail.
            return played || delay>0 && mode!=SkillChannels.Mode.CUES;
        }
        ListTag imprints = imprints(caster, param);
        int spawned = 0;
        for (int index = 0; index < motions.size(); index++) {
            if (!settings.isEmpty()) {
                CompoundTag row = settings.getCompound(index);
                if (row.getInt("after") != delay) continue;
                if (row.contains("waveMedia")) media = row.getString("waveMedia");
            }
            Vec3 velocity = motions.get(index);
            Vec3 direction = velocity.normalize();
            Vec3 start = eye.add(settings.isEmpty() ? direction.scale(0.65)
                    : ProjectileInheritance.muzzle(settings.getCompound(index), velocity));
            if (level.clip(new ClipContext(eye, start, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    caster)).getType() == HitResult.Type.BLOCK) start = eye;
            try {
                Entity shot = RealModVfxSkillEngine.instantiateAttackEntity(level, type, caster, target, start, direction, 10f, 60, 0, false);
                if (shot == null) continue;
                if (!(shot instanceof Projectile projectile) || shot.getType() != type
                        || (shot instanceof ThrownPotion) != !potionStack.isEmpty()) {
                    shot.discard();
                    continue;
                }
                if (projectile instanceof ThrownPotion thrown) {
                    ItemStack dose = potionStack.copy();
                    CompoundTag row = settings.getCompound(index);
                    if (!ShotSignature.addExtras(dose, row)
                            || PotionUtils.getPotion(dose) == com.abovethememe.port.PotionUtils.EMPTY && !ShotSignature.hasExtras(row)) {
                        shot.discard();
                        continue;
                    }
                    thrown.setItem(dose);
                }
                if (projectile instanceof AbstractHurtingProjectile hurting) {
                    hurting.accelerationPower = 0.1;
                }
                if (!settings.isEmpty()) ProjectileInheritance.apply(projectile, settings.getCompound(index), direction);
                markReplay(projectile);
                if (!imprints.isEmpty()) projectile.getPersistentData().put(IMPRINTS, imprints.copy());
                projectile.setOwner(caster);
                // AbstractArrow.setOwner(Player) changes pickup back to ALLOWED.
                if (projectile instanceof AbstractArrow arrow) arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
                projectile.setPos(start.x, start.y, start.z);
                projectile.setDeltaMovement(velocity);
                projectile.hurtMarked = true;
                RealModVfxSkillEngine.tagIfIafRestrictedProjectile(projectile, caster, id, 10f);
                if (level.addFreshEntity(projectile)) spawned++;
                else projectile.discard();
            } catch (RuntimeException | LinkageError ex) {
                AboveTheMemeMod.LOGGER.debug("Could not replay projectile {}", id, ex);
                break;
            }
        }
        if (spawned > 0 && mode!=SkillChannels.Mode.EFFECT) ActionMedia.replay(level, caster, id, media, target, aim);
        return spawned > 0;
    }
}
