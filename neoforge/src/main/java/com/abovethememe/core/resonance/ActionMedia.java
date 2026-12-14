package com.abovethememe.core.resonance;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import static com.abovethememe.core.resonance.ActionClip.*;

/** Server-only capture of the short sequence around a real cast, independent of client skill strings. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class ActionMedia {
    private static final Map<ServerLevel, Stage> STAGES = new WeakHashMap<>();
    private static final ThreadLocal<Entity> TICKING = new ThreadLocal<>();
    private static final ThreadLocal<Invocation> USE = new ThreadLocal<>();
    private static boolean emitting;

    private ActionMedia() {}

    /** Also called in a finally block by the server tick mixin to restore nesting. */
    public static @Nullable Entity currentEmitter() { return TICKING.get(); }

    public static @Nullable Entity swapEmitter(@Nullable Entity next) {
        Entity old = TICKING.get();
        TICKING.set(next);
        return old;
    }

    /** Packet handling is outside player.doTick. One invocation can fire before or after
     * the sound, and two different invocations may share a server tick and projectile. */
    private static final class Invocation {
        long end = -1;

        boolean sameChannel(@Nullable Invocation other) {
            return end >= 0 && other != null && other.end == end;
        }
    }

    public static final class ItemUse implements AutoCloseable {
        private final Entity previous;
        private final Invocation enclosing;
        private final LivingEntity actor;

        public ItemUse(LivingEntity actor, int remaining) {
            this.actor = actor;
            previous = swapEmitter(actor);
            enclosing = USE.get();
            // The network callback and its nested ItemStack.use are one invocation.
            if (enclosing == null || previous != actor) USE.set(new Invocation());
            if (remaining >= 0 && actor.isUsingItem()) USE.get().end = actor.level().getGameTime() + remaining;
        }

        @Override public void close() {
            Invocation invocation = USE.get();
            if (enclosing == null) USE.remove();
            else USE.set(enclosing);
            try {
                // When a channel tick emits only its trailing cues, attach those at
                // return. A shot on this very tick would have claimed them first.
                if (invocation != enclosing && invocation.end >= 0 && actor.level() instanceof ServerLevel level) {
                    var stage = STAGES.get(level);
                    if (stage == null) return;
                    for (var w : stage.windows) {
                        if (!w.context.owner().equals(actor.getUUID()) || !invocation.sameChannel(w.use)) continue;
                        stage.recent.removeIf(r -> r.use == invocation && w.capture(level, w.match(level, r.raw, actor)));
                        break;
                    }
                }
            } finally {
                swapEmitter(previous);
            }
        }
    }

    public static boolean validId(@Nullable String id) {
        return ActionLibrary.validId(id);
    }

    public static String observe(LivingEntity owner, ResourceLocation ability,
                                 @Nullable Entity contact, @Nullable Vec3 direction) {
        return observe(owner, ability, contact, direction, "");
    }

    public static String observe(LivingEntity owner, ResourceLocation ability,
                                 @Nullable Entity contact, @Nullable Vec3 direction, String variant) {
        if (!(owner.level() instanceof ServerLevel level) || !allowed(level) || !usable(ability)
                || owner.getPersistentData().hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)
                || owner.getPersistentData().getBoolean("abovethememe:no_boss_dupe")) return "";
        long now = level.getGameTime();
        Stage stage = stage(level);
        if (variant == null) variant = "";
        Window burst = null;
        for (Window w : stage.windows) {
            if (w.context.tick() == now && w.context.owner().equals(owner.getUUID())
                    && w.clip.ability.equals(ability) && w.variant.equals(variant)) {
                burst = w;
                break;
            }
        }
        if (burst != null && burst == stage.windows.peekFirst() && burst.use == USE.get()) return burst.id;
        ResourceLocation species = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(owner.getType());
        Vec3 aim = finite(direction) && direction.lengthSqr() > 1e-8 ? direction : owner.getLookAngle();
        Vec3 victim = contact instanceof LivingEntity && contact != owner && contact.level() == level
                ? contact.getBoundingBox().getCenter() : null;
        var context = new Context(owner.getUUID(), species == null ? "" : species.getNamespace(),
                now, owner.position(), owner.getEyePosition(), victim, Basis.of(aim));
        var clip = burst == null ? new ActionClip(ability) : burst.clip;
        String id = burst == null ? ActionLibrary.get(level).open(clip) : burst.id;
        if (burst != null) stage.windows.remove(burst);
        var window = new Window(context, id, clip, variant, USE.get(), victim == null ? null : contact.getUUID());
        if (stage.windows.size() >= 96) stage.windows.removeLast();
        stage.windows.addFirst(window);
        // A pre-launch event may be claimed once. Never import media already heard
        // on another cast into every later projectile spawned by the same player.
        var pending = stage.recent.iterator();
        while (pending.hasNext()) {
            var early = pending.next();
            if (early.use != null && early.use != window.use && !early.use.sameChannel(window.use)) continue;
            if (window.capture(level, context.bind(ability, early.raw))) pending.remove();
        }
        return window.id;
    }

    public static void retain(ServerLevel level, String sampleId) {
        if (validId(sampleId) && level.getServer().isSameThread()) ActionLibrary.get(level).retain(sampleId);
    }

    public enum Track { BOTH, SOUND, PARTICLES }

    public static boolean hasBothTracks(ServerLevel level,ResourceLocation ability,String id) {
        if (!level.getServer().isSameThread() || !validId(id)) return false;
        var clip=ActionLibrary.get(level).find(id,ability);
        if (clip==null) return false;
        boolean sound=false,particles=false;
        for (var cue:clip.snapshot()) {
            if (cue.source()==null) particles=true;
            else sound=true;
        }
        return sound && particles;
    }

    /** Call only after the mechanic succeeds. Replay is not a condition for the mechanic itself. */
    public static boolean replay(ServerLevel level, LivingEntity host, ResourceLocation ability, String sampleId,
                                 @Nullable Entity target, @Nullable Vec3 direction) {
        return replay(level,host,ability,sampleId,target,direction,Track.BOTH);
    }

    public static boolean replay(ServerLevel level, LivingEntity host, ResourceLocation ability, String sampleId,
                                 @Nullable Entity target,@Nullable Vec3 direction,Track track) {
        if (emitting || !validId(sampleId) || host.level() != level || !level.getServer().isSameThread()
                || !usable(ability)) return false;
        ActionClip clip = ActionLibrary.get(level).find(sampleId, ability);
        if (clip == null) return false;
        Stage stage = stage(level);
        if (stage.playing.size() >= 64 || stage.starts >= 16) return false;
        Basis aim = Basis.of(finite(direction) && direction.lengthSqr() > 1e-8 ? direction : host.getLookAngle());
        if (target != null && (target.level() != level || host.distanceToSqr(target) > 64*64)) target = null;
        var cues=clip.snapshot();
        if (track!=Track.BOTH) cues=cues.stream().filter(c->(c.source()!=null)==(track==Track.SOUND)).toList();
        if (cues.isEmpty()) return false;
        var play = new Playback(level, host, aim, target, cues);
        stage.starts++;
        boolean more = play.advance(level);
        if (more) stage.playing.addLast(play);
        return more || play.emitted;
    }

    private static boolean allowed(ServerLevel level) {
        return level.getServer().isSameThread() && !emitting && !DynamicModBehaviorSniffer.isConceptKnifeCastInProgress();
    }

    private static Stage stage(ServerLevel level) {
        return STAGES.computeIfAbsent(level, ignored -> new Stage());
    }

    private record Pending(Raw raw, @Nullable Invocation use) {}

    private record Window(Context context, String id, ActionClip clip, String variant,
                          @Nullable Invocation use, @Nullable UUID victim) {
        boolean capture(ServerLevel level, @Nullable Cue cue) {
            if (cue == null) return false;
            // A duplicate or an over-budget emission still belongs to this action.
            if (clip.add(cue) && clip.requested) ActionLibrary.get(level).changed(id, clip);
            return true;
        }

        @Nullable Cue match(ServerLevel level, Raw raw, @Nullable Entity actor) {
            if (USE.get() != null && USE.get() != use) return null;
            if (raw.emitter() != null && !raw.emitter().equals(context.owner())) return null;
            long elapsed = raw.tick() - context.tick();
            if (elapsed <= 0) return context.bind(clip.ability, raw);
            // Keep extended tails only when the source and mod can be attributed.
            // A projectile's own tick/onHit is never observed a second time.
            if (elapsed > LAUNCH) {
                if (raw.emitter() == null) return null;
                String ns = raw.resource().getNamespace();
                if (ns.equals("minecraft") ? !clip.seen(raw.resource())
                        : !ns.equals(clip.ability.getNamespace()) && !ns.equals(context.ownerMod())
                        && !clip.heard(ns)) return null;
            }
            if (raw.emitter() == null) return context.bind(clip.ability, raw);
            if (actor == null || !actor.getUUID().equals(context.owner())) actor = level.getEntity(context.owner());
            if (actor == null) return context.bind(clip.ability, raw);
            var hit = victim == null ? null : level.getEntity(victim);
            var live = new Context(context.owner(), context.ownerMod(), context.tick(),
                    actor.position(), actor.getEyePosition(), hit == null ? context.contact() : hit.getBoundingBox().getCenter(),
                    context.aim());
            return live.bind(clip.ability, raw);
        }
    }

    private static final class Stage {
        final ArrayDeque<Pending> recent = new ArrayDeque<>();
        final ArrayDeque<Window> windows = new ArrayDeque<>();
        final ArrayDeque<Playback> playing = new ArrayDeque<>();
        int starts, samples;
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) STAGES.remove(level);
    }

    @SubscribeEvent
    public static void tick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Stage stage = STAGES.get(level);
        if (stage == null) return;
        long tick = level.getGameTime();
        stage.starts = stage.samples = 0;
        stage.recent.removeIf(r -> r.use != null && r.use.end < 0 || tick - r.raw.tick() >= BEFORE);
        stage.windows.removeIf(w -> tick - w.context.tick() >= AFTER);
        for (int i = stage.playing.size(); i > 0; --i) {
            var play = stage.playing.removeFirst();
            if (play.advance(level)) stage.playing.addLast(play);
        }
        if (stage.playing.isEmpty() && stage.windows.isEmpty() && stage.recent.isEmpty()) STAGES.remove(level);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void sound(PlayLevelSoundEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.isCanceled() || !allowed(level)
                || event.getSound() == null || !event.getSound().isBound()) return;
        Entity actor = TICKING.get();
        Vec3 point;
        if (event instanceof PlayLevelSoundEvent.AtEntity at) {
            if (actor != null && actor != at.getEntity()) return;
            actor = at.getEntity();
            point = actor.position();
        } else if (event instanceof PlayLevelSoundEvent.AtPosition at) point = at.getPosition();
        else return;
        if (!acceptable(actor)) return;
        var id = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getKey(event.getSound().value());
        float volume = event.getNewVolume(), pitch = event.getNewPitch();
        if (!usable(id) || !actionSound(id, event.getSource()) || !Float.isFinite(volume) || volume <= 0
                || !Float.isFinite(pitch) || pitch <= 0 || !finite(point)) return;
        Stage stage = stage(level);
        if (stage.samples++ >= 192) return;
        record(level, stage, actor, new Raw(level.getGameTime(), actor == null ? null : actor.getUUID(), point, id,
                event.getSource(), Math.min(volume, 2.5f), Mth.clamp(pitch, .25f, 3f), 0, Vec3.ZERO, 0, null));
    }

    private static boolean acceptable(@Nullable Entity actor) {
        // Include original mob and player attacks but exclude projectile ticks, in particular onHit.
        return actor == null || actor instanceof LivingEntity;
    }

    /** Called at RETURN on the two public ServerLevel.sendParticles overloads. */
    public static void particles(ServerLevel level, ParticleOptions options, double x, double y, double z,
                                 int count, double dx, double dy, double dz, double speed) {
        if (!allowed(level) || options == null || count < 0 || !Double.isFinite(speed) || count > 0 && speed < 0
                || !Double.isFinite(x+y+z) || !(dx*dx+dy*dy+dz*dz <= 25)) return;
        Entity actor = TICKING.get();
        if (!acceptable(actor)) return;
        try {
            ParticleType<?> type = options.getType();
            ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getKey(type);
            if (!usable(id) || actor == null && id.getNamespace().equals("minecraft")) return;
            Stage stage = stage(level);
            if (stage.samples++ >= 192) return;
            CompoundTag params = null;
            if (type != options) {
                params = encode(type, options);
                if (params == null) return;
            }
            record(level, stage, actor, new Raw(level.getGameTime(), actor == null ? null : actor.getUUID(),
                    new Vec3(x,y,z), id, null, 0, 0, Math.min(count,24),
                    new Vec3(dx,dy,dz), (float)Mth.clamp(speed,-3,3), params));
        } catch (RuntimeException | LinkageError unavailable) {
            // Third-party particle options do not have to implement a usable data codec.
        }
    }

    @Nullable
    @SuppressWarnings("unchecked")
    public static <T extends ParticleOptions> CompoundTag encode(ParticleType<T> type, ParticleOptions options) {
        Tag result = type.codec().codec().encodeStart(NbtOps.INSTANCE, (T)options).result().orElse(null);
        return result instanceof CompoundTag data && safeOptions(data) ? data.copy() : null;
    }

    @Nullable
    public static ParticleOptions decode(ParticleType<?> type,@Nullable CompoundTag data) {
        if (data==null) return type instanceof SimpleParticleType simple ? simple : null;
        if (!safeOptions(data)) return null;
        var options=type.codec().codec().parse(NbtOps.INSTANCE,data.copy()).result().orElse(null);
        return options!=null && options.getType()==type ? options : null;
    }

    private static void record(ServerLevel level, Stage stage, @Nullable Entity actor, Raw raw) {
        for (var window : stage.windows) {
            if (window.capture(level, window.match(level, raw, actor))) return;
        }
        if (stage.recent.size() >= 192) stage.recent.removeFirst();
        stage.recent.addLast(new Pending(raw, USE.get()));
    }

    private static final class Playback {
        final @Nullable UUID host;
        final Vec3 launchFeet, launchEyes;
        final long start;
        final Basis aim;
        final @Nullable UUID target;
        final @Nullable Vec3 initialContact;
        final List<Cue> cues;
        int next;
        boolean emitted;

        Playback(ServerLevel level, LivingEntity caster, Basis aim, @Nullable Entity target, List<Cue> cues) {
            // Block grafts cast through a temporary ArmorStand that never enters the world.
            // Keep its launch anchors for the tail, but follow an actual living caster.
            this.host = level.getEntity(caster.getUUID()) == caster ? caster.getUUID() : null;
            this.launchFeet = caster.position();
            this.launchEyes = caster.getEyePosition();
            this.start = level.getGameTime();
            this.aim = aim;
            this.target = target == null ? null : target.getUUID();
            this.initialContact = target == null ? null : target.getBoundingBox().getCenter();
            this.cues = cues;
        }

        boolean advance(ServerLevel level) {
            long age = level.getGameTime()-start;
            if (age < 0 || age > BEFORE+AFTER) return false;
            // A delayed first emission should stay delayed. Only compress pre-cast lead-in.
            long until = age + Math.min(BEFORE, cues.get(0).time());
            if (cues.get(next).time() > until) return true;
            Entity caster = host == null ? null : level.getEntity(host);
            if (host != null && (!(caster instanceof LivingEntity) || !caster.isAlive())) return false;
            Entity victim = target == null ? null : level.getEntity(target);
            Vec3 contact = victim != null && victim.isAlive() && victim.position().distanceToSqr(launchFeet) <= 64*64
                    ? victim.getBoundingBox().getCenter() : initialContact;
            emitting = true;
            DynamicModBehaviorSniffer.beginConceptKnifeCast();
            try {
                while (next < cues.size() && cues.get(next).time() <= until) {
                    Cue cue = cues.get(next++);
                    Vec3 origin = switch (cue.anchor()) {
                        case FEET -> caster == null ? launchFeet : caster.position();
                        case EYES -> caster == null ? launchEyes : caster.getEyePosition();
                        case CONTACT -> contact;
                    };
                    if (origin == null) continue;
                    Vec3 point = origin.add(aim.world(cue.offset()));
                    if (!finite(point)) continue;
                    try {
                        emitted |= emit(level, cue, point);
                    } catch (RuntimeException | LinkageError missing) {
                        // A removed mod or changed codec must not cancel the rest of the cast.
                    }
                }
            } finally {
                DynamicModBehaviorSniffer.endConceptKnifeCast();
                emitting = false;
            }
            return next < cues.size();
        }

        private boolean emit(ServerLevel level, Cue cue, Vec3 point) {
            if (cue.source() != null) {
                if (!net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.containsKey(cue.resource())) return false;
                SoundEvent sound = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(cue.resource());
                if (sound == null) return false;
                level.playSound(null, point.x, point.y, point.z, sound, cue.source(), cue.volume(), cue.pitch());
            } else {
                if (!net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.containsKey(cue.resource())) return false;
                ParticleType<?> type = net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.get(cue.resource());
                if (type == null) return false;
                ParticleOptions options = decode(type,cue.options());
                if (options == null || options.getType() != type) return false;
                Vec3 v = cue.replayVector(aim);
                level.sendParticles(options, point.x, point.y, point.z, cue.count(), v.x, v.y, v.z, cue.speed());
            }
            return true;
        }
    }
}
