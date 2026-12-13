package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.resonance.ActionMedia;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.regex.Pattern;

/** Transfer short-lived native attacks that are neither projectiles nor living summons. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class NativeEffectInheritance extends SavedData {
    public static final String KIND = "observed_native_effect";
    private static final String SAMPLES = "abovethememe:native_formations";
    private static final String REPLAY = "abovethememe:formation_caster";
    private static final int MAX_PARTS = 40, MAX_ACTIVE = 256, MAX_PATTERNS = 2048;
    private static final Pattern TOKEN = Pattern.compile("[0-9a-f]{24}");
    private static final Map<ServerLevel, Map<UUID, Long>> ACTIVE = new WeakHashMap<>();
    private CompoundTag patterns = new CompoundTag();

    private NativeEffectInheritance() {}

    private static NativeEffectInheritance library(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(NativeEffectInheritance::new, (tag, provider) -> NativeEffectInheritance.load(tag)), "abovethememe_native_formations");
    }

    static NativeEffectInheritance load(CompoundTag data) {
        var book = new NativeEffectInheritance();
        book.patterns = data.getCompound("patterns");
        return book;
    }

    @Override public CompoundTag save(CompoundTag data, net.minecraft.core.HolderLookup.Provider registries) {
        data.put("patterns", patterns.copy());
        return data;
    }

    private static String digest(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 12);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public static boolean handles(@Nullable Entity entity) {
        return entity != null && NativeEffectType.from(entity) != null;
    }

    private static boolean marked(@Nullable Entity entity) {
        return entity != null && !(entity instanceof LivingEntity) && !(entity instanceof Projectile)
                && entity.getPersistentData().hasUUID(REPLAY);
    }

    public static boolean isReplay(@Nullable Entity entity) {
        if (marked(entity)) return true;
        // Some effects report the caster directly instead of using an indirect damage source.
        Entity current = ActionMedia.currentEmitter();
        return entity instanceof LivingEntity && marked(current)
                && current.getPersistentData().getUUID(REPLAY).equals(entity.getUUID());
    }

    /** Horizontal actor space. Both line and radial formations keep their original scale. */
    record Frame(Vec3 forward, Vec3 side, float yaw) {
        static Frame of(Vec3 look, float fallbackYaw) {
            var flat = new Vec3(look.x,0,look.z);
            if (!Double.isFinite(flat.lengthSqr()) || flat.lengthSqr() < 1e-6) {
                double a = Math.toRadians(fallbackYaw);
                flat = new Vec3(-Math.sin(a),0,Math.cos(a));
            } else flat = flat.normalize();
            return new Frame(flat, new Vec3(flat.z,0,-flat.x), (float)Math.toDegrees(Math.atan2(-flat.x,flat.z)));
        }

        Vec3 local(Vec3 delta) { return new Vec3(delta.dot(side), delta.y, delta.dot(forward)); }
        Vec3 world(Vec3 local) { return forward.scale(local.z).add(side.scale(local.x)).add(0,local.y,0); }
    }

    private static String key(NativeEffectType type, LivingEntity actor, CompoundTag row) {
        AbilitySource source = AbilitySource.current(actor);
        String profile = source == null ? "" : source.item() + "|" + source.fields();
        if (row.getBoolean("soul")) profile += "|soul";
        return KIND + "|" + type.id + "|" + type.title + (profile.isEmpty() ? "" : "#" + digest(profile));
    }

    private static boolean cut(LivingEntity owner, String stable) {
        return SeveredCapabilityProvider.get(owner).map(cap ->
                cap.hasSeveredKey("active_skill:" + stable)).orElse(false);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void observe(EntityJoinLevelEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)
                || !level.getServer().isSameThread()) return;
        Entity effect = event.getEntity();
        var type = NativeEffectType.from(effect);
        if (type == null) return;
        if (event.loadedFromDisk()) {
            // A replay is a transient visual attack. It cannot be restarted by
            // chunk reload, including mod entities whose native NBT omits age.
            if (marked(effect)) event.setCanceled(true);
            return;
        }
        if (marked(effect) || DynamicModBehaviorSniffer.isConceptKnifeCastInProgress()) return;
        var emitter = ActionMedia.currentEmitter();
        if (marked(emitter) || emitter instanceof Projectile shot && KnifeCombatMemory.isReplay(shot)) return;
        try {
            var owner = type.owner(effect);
            if (owner == null || owner.level() != level || !owner.isAlive()) return;
            CompoundTag row = type.measure(effect);
            if (row == null) return;
            String stable = key(type, owner, row);
            if (cut(owner,stable)) {
                event.setCanceled(true);
                return;
            }
            if (DynamicModBehaviorSniffer.isBorrowedOrConceptCast(owner)) return;
            Vec3 heading = owner instanceof Mob mob && mob.getTarget() != null
                    ? mob.getTarget().position().subtract(owner.position()) : owner.getLookAngle();
            Frame basis = Frame.of(heading,owner.getYRot());
            Vec3 offset = basis.local(effect.position().subtract(owner.position()));
            if (!(offset.lengthSqr() <= 48*48) || !Float.isFinite(effect.getYRot())) return;
            row.putFloat("x", (float)offset.x);
            row.putFloat("y", (float)offset.y);
            row.putFloat("z", (float)offset.z);
            row.putFloat("angle", Mth.wrapDegrees(effect.getYRot() - basis.yaw));
            CompoundTag data = owner.getPersistentData();
            if (!data.contains(SAMPLES, Tag.TAG_COMPOUND)) data.put(SAMPLES, new CompoundTag());
            var samples = data.getCompound(SAMPLES);
            var sample = samples.getCompound(stable);
            long tick = level.getGameTime();
            if (!sample.contains("tick") || sample.getLong("tick") != tick) {
                if (!samples.contains(stable) && samples.size() >= 12) {
                    samples.getAllKeys().stream().min(Comparator.comparingLong(k -> samples.getCompound(k).getLong("tick")))
                            .ifPresent(samples::remove);
                }
                sample = new CompoundTag();
                sample.putLong("tick", tick);
                String media = ActionMedia.observe(owner,type.id,effect,basis.forward,stable);
                if (ActionMedia.validId(media)) sample.putString("media",media);
                var recipe = new CompoundTag();
                recipe.putString("type",type.id.toString());
                recipe.put("parts",new ListTag());
                sample.put("pattern",recipe);
                samples.put(stable,sample);
            }
            var list = sample.getCompound("pattern").getList("parts",Tag.TAG_COMPOUND);
            if (list.size() < MAX_PARTS) list.add(row);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError incompatible) {
            AboveTheMemeMod.LOGGER.debug("Unsupported native effect version {}",type.id,incompatible);
        }
    }

    private static List<String> newest(CompoundTag samples) {
        return samples.getAllKeys().stream().sorted(Comparator.<String>comparingLong(k ->
                samples.getCompound(k).getLong("tick")).reversed().thenComparing(Comparator.naturalOrder()))
                .limit(12).toList();
    }

    static boolean valid(NativeEffectType type, CompoundTag pattern) {
        if (!type.id.toString().equals(pattern.getString("type")) || pattern.sizeInBytes() > 48 * 1024) return false;
        ListTag points = pattern.getList("parts", Tag.TAG_COMPOUND);
        if (points.isEmpty() || points.size() > MAX_PARTS) return false;
        for (int i=0; i<points.size(); i++) {
            var row = points.getCompound(i);
            if (!type.valid(row) || !(delta(row).lengthSqr() <= 48*48 + .01)
                    || !(Math.abs(row.getFloat("angle")) <= 180)) return false;
        }
        return true;
    }

    private static Vec3 delta(CompoundTag row) {
        return new Vec3(row.getFloat("x"),row.getFloat("y"),row.getFloat("z"));
    }

    private static @Nullable NativeEffectType recipeType(String stable, CompoundTag recipe) {
        var type = NativeEffectType.from(ResourceLocation.tryParse(recipe.getString("type")));
        return type != null && stable.startsWith(KIND + "|" + type.id + "|")
                && type.available() && valid(type, recipe) ? type : null;
    }

    public static void appendEntries(List<OpenTraitSeverScreenPacket.TraitEntry> out, LivingEntity target,
                                     @Nullable ISeveredCapability cap) {
        CompoundTag samples = target.getPersistentData().getCompound(SAMPLES);
        for (var key : newest(samples)) {
            var pattern = samples.getCompound(key).getCompound("pattern");
            var type = recipeType(key, pattern);
            if (type == null) continue;
            var parts = pattern.getList("parts", Tag.TAG_COMPOUND);
            int last = 0;
            for (int i = 0; i < parts.size(); i++) last = Math.max(last, parts.getCompound(i).getInt("warmup"));
            String detail = type.id + " · 保留原阵形和命中规则，最晚第 " + last + " 刻启动。按 G 沿瞄准方向施放。";
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL,
                    0, key, "[实战捕获] " + type.title + " ×" + parts.size(),detail,
                    cap != null && cap.hasSeveredKey("active_skill:" + key)));
        }
    }

    public static String firstSample(LivingEntity target) {
        for (String key : newest(target.getPersistentData().getCompound(SAMPLES))) {
            String spec = freezeSkill(target,key);
            if (!spec.isEmpty()) return spec;
        }
        return "";
    }

    public static String freezeSkill(LivingEntity target, String spec) {
        if (!(target.level() instanceof ServerLevel level) || spec == null || cut(target,spec)) return "";
        var entry = target.getPersistentData().getCompound(SAMPLES).getCompound(spec);
        var pattern = entry.getCompound("pattern");
        var type = recipeType(spec,pattern);
        if (type == null) return "";
        String token = library(level).retain(pattern);
        if (token.isEmpty()) return "";
        String media = entry.getString("media");
        if (ActionMedia.validId(media)) ActionMedia.retain(level,media);
        else media = "";
        int count = pattern.getList("parts",Tag.TAG_COMPOUND).size();
        return KIND + "|" + type.id + ";" + token + ";" + media + "|" + type.title + " ×" + count;
    }

    String retain(CompoundTag pattern) {
        String token = digest(pattern.toString());
        if (!patterns.contains(token)) {
            if (patterns.size() >= MAX_PATTERNS) return "";
            patterns.put(token,pattern.copy());
            setDirty();
        }
        return token;
    }

    @Nullable CompoundTag lookup(NativeEffectType type,String token) {
        if (!TOKEN.matcher(token).matches() || !patterns.contains(token)) return null;
        var recipe = patterns.getCompound(token);
        return valid(type, recipe) && digest(recipe.toString()).equals(token) ? recipe.copy() : null;
    }

    private record Ref(NativeEffectType type,String token,String media) {
        @Nullable static Ref parse(@Nullable String param) {
            if (param == null || param.length() > 160) return null;
            String[] args = param.split(";",-1);
            if (args.length != 3 || !TOKEN.matcher(args[1]).matches()
                    || !args[2].isEmpty() && !ActionMedia.validId(args[2])) return null;
            var type = NativeEffectType.from(ResourceLocation.tryParse(args[0]));
            return type == null || !type.available() ? null : new Ref(type,args[1],args[2]);
        }
    }

    public static boolean accepts(@Nullable String param) {
        return Ref.parse(param) != null;
    }

    private static Vec3 centroid(ListTag rows) {
        Vec3 center = Vec3.ZERO;
        for (int i=0; i<rows.size(); i++) center = center.add(delta(rows.getCompound(i)));
        return center.scale(1d/rows.size());
    }

    private static Vec3 ground(ServerLevel level, LivingEntity actor, Vec3 point) {
        var hit = level.clip(new ClipContext(point.add(0,1.25,0),point.add(0,-3,0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, actor));
        return hit.getType()==HitResult.Type.BLOCK ? hit.getLocation() : point;
    }

    public static boolean cast(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target,
                               String param, Vec3 eye, Vec3 look) {
        var ref = Ref.parse(param);
        if (ref == null || !level.getServer().isSameThread() || !caster.isAlive() || caster.level() != level
                || !Double.isFinite(look.lengthSqr()) || !Double.isFinite(eye.lengthSqr())
                || target != null && (target.level()!=level || caster.distanceToSqr(target)>48*48
                || !target.isAlive() || !caster.hasLineOfSight(target))) return false;
        var pattern = library(level).lookup(ref.type,ref.token);
        if (pattern == null) return false;
        ListTag rows = pattern.getList("parts",Tag.TAG_COMPOUND);
        var active = ACTIVE.computeIfAbsent(level, ignored -> new HashMap<>());
        if (rows.size() + active.size() > MAX_ACTIVE) return false;
        Vec3 aim = target == null ? look : target.position().subtract(caster.position());
        Frame frame = Frame.of(aim,caster.getYRot());
        Vec3 center = centroid(rows);
        // A detached field or a compact group targets a point. A line beginning
        // at the caster (or rings centred on the caster) always retains its reach.
        double nearest = Double.POSITIVE_INFINITY;
        for (int i=0; i<rows.size(); i++) nearest = Math.min(nearest, delta(rows.getCompound(i)).horizontalDistanceSqr());
        boolean focused = nearest > 16 && center.horizontalDistanceSqr() > 9;
        Vec3 base = caster.position();
        if (focused && target != null) base = target.position().subtract(frame.world(center));
        else if (focused) {
            var hit = level.clip(new ClipContext(eye,eye.add(look.normalize().scale(48)),
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,caster));
            if (hit.getType()==HitResult.Type.BLOCK) base = hit.getLocation().subtract(frame.world(center));
        }
        List<Entity> ready = new ArrayList<>(rows.size());
        boolean committed = false;
        try {
            for (int i=0; i<rows.size(); i++) {
                CompoundTag row = rows.getCompound(i);
                Vec3 point = base.add(frame.world(delta(row)));
                BlockPos at = BlockPos.containing(point);
                if (!level.isLoaded(at) || !level.getWorldBorder().isWithinBounds(at)
                        || level.isOutsideBuildHeight(at) || caster.position().distanceToSqr(point)>49*49) continue;
                point = ground(level,caster,point);
                Entity part = ref.type.create(caster,point,frame.yaw + row.getFloat("angle"),row);
                ready.add(part);
                if (NativeEffectType.from(part) != ref.type || ref.type.owner(part) != caster) return false;
                part.getPersistentData().putUUID(REPLAY,caster.getUUID());
            }
            if (ready.isEmpty()) return false;
            for (Entity part : ready) {
                if (!level.addFreshEntity(part)) return false;
                // Guard exceptionally long mod configurations and stuck native ticks.
                active.put(part.getUUID(),level.getGameTime()+1200);
            }
            committed = true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unsupported) {
            AboveTheMemeMod.LOGGER.debug("Cannot transfer native effect {}",ref.type.id,unsupported);
            return false;
        } finally {
            if (!committed) for (var part : ready) part.discard();
        }
        ActionMedia.replay(level,caster,ref.type.id,ref.media,target,frame.forward);
        return true;
    }

    public static boolean protectedVictim(@Nullable Entity effect, LivingEntity victim) {
        if (!marked(effect) || !(victim.level() instanceof ServerLevel level)) return false;
        var type = NativeEffectType.from(effect);
        if (type == null) return false;
        try {
            var caster = type.owner(effect);
            // Block hosts keep a detached native caster. Its allied owner is the
            // installer, never the player who happened to trigger the block.
            return caster == null || !caster.isAlive() || caster.level() != level
                    || !caster.getUUID().equals(effect.getPersistentData().getUUID(REPLAY))
                    || KnifeCombatMemory.protectedTarget(caster,victim);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return true;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void protect(LivingIncomingDamageEvent event) {
        var direct = event.getSource().getDirectEntity();
        if (protectedVictim(marked(direct) ? direct : ActionMedia.currentEmitter(), event.getEntity()))
            event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void protect(MobEffectEvent.Applicable event) {
        if (protectedVictim(ActionMedia.currentEmitter(), event.getEntity())) event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var active = ACTIVE.get(level);
        if (active != null) active.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) ACTIVE.remove(level);
    }

    @SubscribeEvent
    public static void expire(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var active = ACTIVE.get(level);
        if (active == null || active.isEmpty() || level.getGameTime()%20 != 0) return;
        for (UUID id : List.copyOf(active.keySet())) {
            if (active.getOrDefault(id,Long.MAX_VALUE) > level.getGameTime()) continue;
            active.remove(id);
            var entity = level.getEntity(id);
            if (marked(entity)) entity.discard();
        }
    }
}
