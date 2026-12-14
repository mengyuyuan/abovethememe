package com.abovethememe.core.conceptknife;

import com.abovethememe.port.PotionUtils;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.resonance.ActionMedia;
import com.abovethememe.mixin.AreaCloudAccess;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Observed clouds use real AreaEffectCloud mechanics, including Forge-registered subclasses.
 * The client chooses a stable skill from a living host. Only the server can freeze its recipe. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class VanillaAndForgeCloud extends SavedData {
    public static final String KIND = "observed_cloud";
    private static final String LOCAL = "abovethememe:cloud_samples";
    private static final String REPLAY = "abovethememe:cloud_replay";
    private static final String SAFE = "abovethememe:cloud_beneficial";
    private static final int MAX_EFFECTS = 16, MAX_SAMPLES = 12, MAX_FROZEN = 4096;
    private static final Pattern TOKEN = Pattern.compile("[0-9a-f]{24}");
    private CompoundTag recipes = new CompoundTag();

    private VanillaAndForgeCloud() {}

    private static VanillaAndForgeCloud store(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(VanillaAndForgeCloud::new, (tag, provider) -> VanillaAndForgeCloud.load(tag)), "abovethememe_cloud_recipes");
    }

    static VanillaAndForgeCloud load(CompoundTag tag) {
        var library = new VanillaAndForgeCloud();
        library.recipes = tag.getCompound("recipes");
        return library;
    }

    @Override public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        tag.put("recipes", recipes.copy());
        return tag;
    }

    public static boolean isReplay(@Nullable Entity source) {
        return source instanceof AreaEffectCloud && source.getPersistentData().getBoolean(REPLAY);
    }

    public static boolean canAffect(AreaEffectCloud cloud, LivingEntity victim) {
        if (!isReplay(cloud) || cloud.getPersistentData().getBoolean(SAFE)) return true;
        LivingEntity owner = cloud.getOwner();
        var data=cloud.getPersistentData();
        if (owner==victim && data.hasUUID(HitSpawns.MEAL) && victim.getUUID().equals(data.getUUID(HitSpawns.MEAL)))
            return victim.isAlive() && !victim.isSpectator();
        if (owner == null || !victim.isAlive() || victim.isSpectator() || owner.isAlliedTo(victim)
                || NativeMobMechanicEngine.isAlliedTo(victim, owner)) return false;
        if (!(victim instanceof Player player)) return true;
        if (player.isCreative() || !(cloud.level() instanceof ServerLevel level)) return false;
        if (owner instanceof ServerPlayer sp) return level.getServer().isPvpAllowed() && sp.canHarmPlayer(player);
        if (!owner.getPersistentData().hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)) return true;
        var id = owner.getPersistentData().getUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER);
        var caster = level.getServer().getPlayerList().getPlayer(id);
        return caster != null && level.getServer().isPvpAllowed() && caster.canHarmPlayer(player);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void observe(EntityJoinLevelEvent event) {
        if (event.isCanceled() || event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof AreaEffectCloud cloud) || isReplay(cloud)
                || !level.getServer().isSameThread()) return;
        try {
            Entity emitter = ActionMedia.currentEmitter();
            LivingEntity owner = cloud.getOwner();
            // Some native casts (e.g. Creeper.spawnLingeringCloud) omit setOwner.
            // Use only the actual ticking source, never an arbitrary nearby entity.
            if (owner == null && emitter instanceof LivingEntity direct) owner = direct;
            if (owner == null && emitter instanceof Projectile p && p.getOwner() instanceof LivingEntity shooter)
                owner = shooter;
            if (owner == null || owner.level() != level) return;
            // A copied lingering potion can create its cloud long after the cast's scope closes.
            if (DynamicModBehaviorSniffer.isConceptKnifeCastInProgress() || isReplay(emitter)
                    || emitter instanceof Projectile shot && KnifeCombatMemory.isReplay(shot)) {
                if (cloud.getOwner() == null) cloud.setOwner(owner);
                markReplay(cloud);
                return;
            }
            ResourceLocation type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(cloud.getType());
            if (!valid(type) || AboveTheMemeMod.MOD_ID.equals(type.getNamespace())) return;
            CompoundTag recipe = capture(cloud, type);
            if (recipe == null) return;
            String family = family(recipe);
            if (cut(owner, family)) {
                event.setCanceled(true);
                return;
            }
            if (DynamicModBehaviorSniffer.isBorrowedOrConceptCast(owner)) return;
            CompoundTag entry = new CompoundTag();
            entry.put("recipe", recipe);
            entry.putLong("time", level.getGameTime());
            String media = ActionMedia.observe(owner, type, null, cloud.position().subtract(owner.getEyePosition()));
            if (ActionMedia.validId(media)) entry.putString("media", media);
            CompoundTag data = owner.getPersistentData();
            if (!data.contains(LOCAL, Tag.TAG_COMPOUND)) data.put(LOCAL, new CompoundTag());
            CompoundTag local = data.getCompound(LOCAL);
            if (local.size() >= MAX_SAMPLES && !local.contains(family)) {
                local.getAllKeys().stream().min(Comparator.comparingLong(k -> local.getCompound(k).getLong("time")))
                        .ifPresent(local::remove);
            }
            local.put(family, entry);
        } catch (RuntimeException | LinkageError incompatible) {
            AboveTheMemeMod.LOGGER.debug("Cannot record cloud {}", cloud.getType(), incompatible);
        }
    }

    private static void markReplay(AreaEffectCloud cloud) {
        cloud.getPersistentData().putBoolean(REPLAY, true);
        var base = ((AreaCloudAccess)cloud).abovethememe$contents().potion().map(net.minecraft.core.Holder::value).orElse(com.abovethememe.port.PotionUtils.EMPTY).getEffects();
        var extra = ((AreaCloudAccess)cloud).abovethememe$contents().customEffects();
        boolean beneficial = (!base.isEmpty() || !extra.isEmpty())
                && base.stream().allMatch(e -> e.getEffect().value().isBeneficial())
                && extra.stream().allMatch(e -> e.getEffect().value().isBeneficial());
        cloud.getPersistentData().putBoolean(SAFE, beneficial);
    }

    private static boolean valid(@Nullable ResourceLocation id) {
        return id != null && !id.getPath().isEmpty() && id.toString().length() <= 120;
    }

    @Nullable static CompoundTag capture(AreaEffectCloud cloud, ResourceLocation type) {
        var access = (AreaCloudAccess)cloud;
        var base = ((AreaCloudAccess)cloud).abovethememe$contents().potion().map(net.minecraft.core.Holder::value).orElse(com.abovethememe.port.PotionUtils.EMPTY).getEffects();
        var extra = access.abovethememe$contents().customEffects();
        if (base.size() + extra.size() > MAX_EFFECTS || base.isEmpty() && extra.isEmpty()) return null;
        var potion = net.minecraft.core.registries.BuiltInRegistries.POTION.getKey(((AreaCloudAccess)cloud).abovethememe$contents().potion().map(net.minecraft.core.Holder::value).orElse(com.abovethememe.port.PotionUtils.EMPTY));
        CompoundTag r = new CompoundTag();
        r.putString("type", type.toString());
        if (valid(potion) && ((AreaCloudAccess)cloud).abovethememe$contents().potion().map(net.minecraft.core.Holder::value).orElse(com.abovethememe.port.PotionUtils.EMPTY) != com.abovethememe.port.PotionUtils.EMPTY) r.putString("potion", potion.toString());
        ListTag defaults = ingredients(base), added = ingredients(extra);
        if (defaults == null || added == null) return null;
        r.put("base", defaults);
        r.put("extra", added);
        r.putInt("duration", cloud.getDuration());
        r.putInt("wait", cloud.getWaitTime());
        r.putInt("delay", access.abovethememe$repeatDelay());
        r.putInt("onUse", cloud.getDurationOnUse());
        r.putFloat("radius", cloud.getRadius());
        r.putFloat("shrink", cloud.getRadiusOnUse());
        r.putFloat("growth", cloud.getRadiusPerTick());
        r.putInt("color", ((AreaCloudAccess)cloud).abovethememe$contents().getColor());
        captureParticle(r, cloud.getParticle());
        return bounded(r) ? r : null;
    }

    @Nullable private static ListTag ingredients(List<MobEffectInstance> effects) {
        var list = new ListTag();
        for (var effect : effects) {
            var id = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value());
            if (!valid(id) || effect.getDuration() < -1 || effect.getDuration() > 72000
                    || effect.getAmplifier() < 0 || effect.getAmplifier() > 255) return null;
            var e = new CompoundTag();
            e.putString("id", id.toString());
            e.putInt("ticks", effect.getDuration());
            e.putInt("amplifier", effect.getAmplifier());
            e.putBoolean("ambient", effect.isAmbient());
            e.putBoolean("visible", effect.isVisible());
            e.putBoolean("icon", effect.showIcon());
            list.add(e);
        }
        return list;
    }

    static boolean bounded(CompoundTag r) {
        int count = r.getList("base", Tag.TAG_COMPOUND).size() + r.getList("extra", Tag.TAG_COMPOUND).size();
        return count > 0 && count <= MAX_EFFECTS && r.sizeInBytes() <= 12288
                && r.getInt("duration") >= 1 && r.getInt("duration") <= 72000
                && r.getInt("wait") >= 0 && r.getInt("wait") <= 72000
                && r.getInt("delay") >= 0 && r.getInt("delay") <= 72000
                && Math.abs((long)r.getInt("onUse")) <= 72000
                && r.getFloat("radius") >= .5f && r.getFloat("radius") <= 32
                && Math.abs(r.getFloat("shrink")) <= 32 && Math.abs(r.getFloat("growth")) <= 32;
    }

    @SuppressWarnings("unchecked")
    private static <T extends ParticleOptions> void captureParticle(CompoundTag r, T options) {
        try {
            var type = (ParticleType<T>)options.getType();
            var id = net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getKey(type);
            if (!valid(id)) return;
            if (!(options instanceof SimpleParticleType)) {
                Tag data = type.codec().codec().encodeStart(NbtOps.INSTANCE, options).result().orElse(null);
                if (data == null || data.sizeInBytes() > 2048 || !safeParticle(data, 0)) return;
                r.put("params", data.copy());
            }
            r.putString("particle", id.toString());
        } catch (RuntimeException | LinkageError ignored) {
            // Unsupported particles do not invalidate the actual cloud mechanics.
        }
    }

    // Colour vectors, numeric parameters and registry identifiers only. Never an entity,
    // arbitrary item tag, world coordinates, custom packet, or particle command.
    static boolean safeParticle(Tag value, int depth) {
        if (depth > 3) return false;
        if (value instanceof NumericTag n) return Math.abs(n.getAsDouble()) <= 4294967295d;
        if (value instanceof ListTag list) return list.size() <= 8
                && list.stream().allMatch(t -> t instanceof NumericTag && safeParticle(t, depth+1));
        if (value instanceof CompoundTag tag) {
            if (tag.size() > 12) return false;
            for (String key : tag.getAllKeys()) {
                if (!switch (key.toLowerCase(Locale.ROOT)) {
                    case "color", "from_color", "to_color", "colour", "scale", "size", "alpha", "hue",
                         "r", "g", "b", "red", "green", "blue", "roll", "rotation", "angle", "opacity",
                         "block_state", "blockstate", "name", "id", "count", "item" -> true;
                    default -> false;
                } || !safeParticle(tag.get(key), depth+1)) return false;
                if (tag.get(key) instanceof NumericTag n && (key.equalsIgnoreCase("size") || key.equalsIgnoreCase("scale"))
                        && !(n.getAsDouble() >= 0 && n.getAsDouble() <= 8)) return false;
            }
            return true;
        }
        return value != null && value.getId() == Tag.TAG_STRING && value.getAsString().contains(":")
                && valid(ResourceLocation.tryParse(value.getAsString()));
    }

    private static void applyParticle(AreaEffectCloud cloud, CompoundTag r) {
        try {
            if (!r.contains("particle")) return;
            var id = ResourceLocation.tryParse(r.getString("particle"));
            if (!valid(id) || !net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.containsKey(id)) return;
            var type = net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.get(id);
            if (type instanceof SimpleParticleType simple) cloud.setParticle(simple);
            else if (type != null && r.contains("params") && safeParticle(r.get("params"), 0)) {
                type.codec().codec().parse(NbtOps.INSTANCE, r.get("params").copy()).result()
                        .filter(p -> p.getType() == type).ifPresent(cloud::setParticle);
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Missing resource or changed codec. Preserve the cloud's own default particle.
        }
    }

    private static String digest(String content) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 12);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static List<String> ingredientIds(CompoundTag r) {
        var ids = new ArrayList<String>();
        for (String key : List.of("base", "extra")) {
            var entries = r.getList(key, Tag.TAG_COMPOUND);
            for (int i = 0; i < entries.size(); i++) ids.add(entries.getCompound(i).getString("id"));
        }
        return ids;
    }

    /** Radius, potency, ingredient order and tint may vary across casts of the same spell. */
    static String family(CompoundTag r) {
        var ids = ingredientIds(r);
        ids.sort(String::compareTo);
        return r.getString("type") + ";" + digest(r.getString("potion") + "|" + String.join("|", ids));
    }

    private static String stable(String family) {
        return KIND + "|" + family + "|范围效果云";
    }

    private static boolean cut(LivingEntity owner, String family) {
        return SeveredCapabilityProvider.get(owner)
                .map(cap -> cap.hasSeveredKey("active_skill:" + stable(family))).orElse(false);
    }

    private static List<String> keys(CompoundTag local) {
        return local.getAllKeys().stream().sorted(Comparator.<String>comparingLong(k ->
                local.getCompound(k).getLong("time")).reversed().thenComparing(Comparator.naturalOrder()))
                .limit(MAX_SAMPLES).toList();
    }

    private static String title(CompoundTag recipe) {
        ListTag list = recipe.getList("base", Tag.TAG_COMPOUND);
        if (list.isEmpty()) list = recipe.getList("extra", Tag.TAG_COMPOUND);
        String id = list.getCompound(0).getString("id");
        String name = id.substring(id.indexOf(':') + 1);
        return "范围效果云 · " + (name.length() > 18 ? name.substring(0, 17) + "…" : name);
    }

    public static void appendEntries(List<OpenTraitSeverScreenPacket.TraitEntry> out, LivingEntity target,
                                     @Nullable ISeveredCapability cap) {
        CompoundTag local = target.getPersistentData().getCompound(LOCAL);
        for (String key : keys(local)) {
            var r = local.getCompound(key).getCompound("recipe");
            if (!bounded(r) || !family(r).equals(key)) continue;
            String detail = String.format(Locale.ROOT, "半径 %.1f 格，持续 %.1f 秒，重新施加间隔 %d 刻。%s",
                    r.getFloat("radius"), r.getInt("duration") / 20f, r.getInt("delay"), String.join("、",ingredientIds(r)));
            if (detail.length() > 200) detail = detail.substring(0, 199) + "…";
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL,
                    0, stable(key), "[实战捕获] " + title(r), detail,
                    cap != null && cap.hasSeveredKey("active_skill:" + stable(key))));
        }
    }

    public static String firstSample(LivingEntity target) {
        for (String key : keys(target.getPersistentData().getCompound(LOCAL))) {
            String spec = freezeSkill(target, stable(key));
            if (!spec.isEmpty()) return spec;
        }
        return "";
    }

    public static String freezeSkill(LivingEntity target, String spec) {
        if (!(target.level() instanceof ServerLevel level) || spec == null) return "";
        CompoundTag local = target.getPersistentData().getCompound(LOCAL);
        for (String key : keys(local)) {
            if (!stable(key).equals(spec) || cut(target, key)) continue;
            var entry = local.getCompound(key);
            var recipe = entry.getCompound("recipe");
            if (!bounded(recipe) || !family(recipe).equals(key)) return "";
            String media = entry.getString("media");
            if (!ActionMedia.validId(media)) media = "";
            String id = store(level).freeze(recipe);
            if (id.isEmpty()) return "";
            if (!media.isEmpty()) ActionMedia.retain(level, media);
            return KIND + "|" + key + ";" + id + ";" + media + "|" + title(recipe);
        }
        return "";
    }

    String freeze(CompoundTag recipe) {
        if (!bounded(recipe)) return "";
        String id = digest(recipe.toString());
        if (!recipes.contains(id)) {
            if (recipes.size() >= MAX_FROZEN) return "";
            recipes.put(id, recipe.copy());
            setDirty();
        }
        return id;
    }

    @Nullable CompoundTag resolve(String key, String token) {
        if (!TOKEN.matcher(token).matches() || !recipes.contains(token)) return null;
        var recipe = recipes.getCompound(token);
        return bounded(recipe) && family(recipe).equals(key) && digest(recipe.toString()).equals(token)
                ? recipe.copy() : null;
    }

    private static boolean add(AreaEffectCloud cloud, ListTag list, boolean quarter) {
        for (int i = 0; i < list.size(); i++) {
            var data = list.getCompound(i);
            var id = ResourceLocation.tryParse(data.getString("id"));
            int ticks = data.getInt("ticks"), amp = data.getInt("amplifier");
            if (!valid(id) || ticks < -1 || ticks > 72000 || amp < 0 || amp > 255) return false;
            var effect = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id);
            if (effect == null) return false;
            boolean visible = data.getBoolean("visible");
            cloud.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(effect), quarter && ticks > 0 ? ticks / 4 : ticks, amp,
                    data.getBoolean("ambient"), visible, quarter ? visible : data.getBoolean("icon")));
        }
        return true;
    }

    static boolean configure(AreaEffectCloud cloud, CompoundTag r) {
        var access = (AreaCloudAccess)cloud;

        cloud.setPotionContents(net.minecraft.world.item.alchemy.PotionContents.EMPTY);
        ListTag base = r.getList("base", Tag.TAG_COMPOUND);
        var pid = ResourceLocation.tryParse(r.getString("potion"));
        var potion = valid(pid) && net.minecraft.core.registries.BuiltInRegistries.POTION.containsKey(pid) ? net.minecraft.core.registries.BuiltInRegistries.POTION.get(pid) : null;
        // Vanilla quarters potion durations inside tick(). Preserve the registered potion
        // whenever possible, otherwise materialize its frozen quarter-duration ingredients.
        if (potion != null && base.equals(ingredients(potion.getEffects()))) cloud.setPotionContents(new net.minecraft.world.item.alchemy.PotionContents(net.minecraft.core.registries.BuiltInRegistries.POTION.wrapAsHolder(potion)));
        else if (!add(cloud, base, true)) return false;
        if (!add(cloud, r.getList("extra", Tag.TAG_COMPOUND), false)) return false;
        cloud.setRadius(r.getFloat("radius"));
        cloud.setRadiusOnUse(r.getFloat("shrink"));
        cloud.setRadiusPerTick(r.getFloat("growth"));
        cloud.setWaitTime(r.getInt("wait"));
        cloud.setDuration(r.getInt("duration"));
        cloud.setDurationOnUse(r.getInt("onUse"));
        access.abovethememe$setRepeatDelay(r.getInt("delay"));
        cloud.setPotionContents(new net.minecraft.world.item.alchemy.PotionContents(access.abovethememe$contents().potion(),
                java.util.Optional.of(r.getInt("color")),access.abovethememe$contents().customEffects()));
        applyParticle(cloud, r);
        markReplay(cloud);
        return true;
    }

    public static boolean cast(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target,
                               String param, Vec3 eye, Vec3 look) {
        if (param == null || param.length() > 252 || caster.level() != level || !caster.isAlive()
                || target != null && (target.level() != level || !target.isAlive()
                || caster.distanceToSqr(target) > 32 * 32 || !caster.hasLineOfSight(target))) return false;
        String[] parts = param.split(";", -1);
        if (parts.length != 4 || !parts[3].isEmpty() && !ActionMedia.validId(parts[3])) return false;
        var typeId = ResourceLocation.tryParse(parts[0]);
        if (!valid(typeId) || !net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(typeId)) return false;
        CompoundTag recipe = store(level).resolve(parts[0] + ";" + parts[1], parts[2]);
        if (recipe == null || !parts[0].equals(recipe.getString("type"))) return false;
        var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(typeId).orElse(null);
        Vec3 at = target == null ? RealModVfxSkillEngine.resolveAimTargetPoint(level, caster, null, eye, look, 32)
                : target.position();
        if (type == null || !Double.isFinite(at.lengthSqr()) || !level.isLoaded(BlockPos.containing(at))) return false;
        try {
            if (!(type.create(level) instanceof AreaEffectCloud cloud) || cloud.getType() != type) return false;
            cloud.setPos(at.x, at.y, at.z);
            cloud.setOwner(caster);
            if (!configure(cloud, recipe) || !level.addFreshEntity(cloud)) {
                cloud.discard();
                return false;
            }
        } catch (RuntimeException | LinkageError incompatible) {
            AboveTheMemeMod.LOGGER.debug("Cannot reconstruct cloud {}", typeId, incompatible);
            return false;
        }
        ActionMedia.replay(level, caster, typeId, parts[3], target, at.subtract(eye));
        return true;
    }
}
