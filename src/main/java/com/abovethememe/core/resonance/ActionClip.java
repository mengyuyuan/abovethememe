package com.abovethememe.core.resonance;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Small, server-owned list of registry-backed emissions in the original caster's aim frame. */
final class ActionClip {
    static final int BEFORE = 3, LAUNCH = 4, AFTER = 60;
    static final int PHASES = 3, STAGE_CUES = 9, STAGE_PARTICLES = 64, MAX_CUES = PHASES * STAGE_CUES;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 X = new Vec3(1, 0, 0);
    private static final Set<String> VANILLA_VISUALS = Set.of("dust", "dust_color_transition", "flame",
            "small_flame", "soul_fire_flame", "electric_spark", "dragon_breath", "end_rod", "witch",
            "soul", "enchant", "sweep_attack", "sonic_boom", "flash", "spit", "snowflake", "portal",
            "reverse_portal", "squid_ink", "glow_squid_ink", "sculk_charge_pop", "explosion", "firework");
    private static final Set<String> PARAMS = Set.of("color", "colour", "from_color", "to_color", "alpha",
            "r", "g", "b", "red", "green", "blue", "scale", "size", "rotation", "roll", "angle",
            "hue", "saturation", "brightness", "intensity", "opacity", "a", "yaw", "pitch", "facescamera",
            "behavior", "gravity", "reduction", "acceleration", "direction", "duration", "life", "lifeticks",
            "lifetime", "width", "height", "indewidth", "startsize", "increase", "endsize", "fullbright");

    final ResourceLocation ability;
    boolean requested;
    private final ArrayList<Cue> cues = new ArrayList<>();
    private final int[] sounds = new int[PHASES], particles = new int[PHASES], sizes = new int[PHASES];

    ActionClip(ResourceLocation ability) {
        this.ability = ability;
    }

    enum Anchor { FEET, EYES, CONTACT }

    record Basis(Vec3 side, Vec3 up, Vec3 forward) {
        static Basis of(Vec3 direction) {
            Vec3 z = finite(direction) && direction.lengthSqr() > 1e-8 ? direction.normalize() : new Vec3(0, 0, 1);
            Vec3 x = z.cross(Math.abs(z.y) > .999 ? X : UP).normalize();
            return new Basis(x, x.cross(z), z);
        }

        Vec3 local(Vec3 v) {
            return new Vec3(v.dot(side), v.dot(up), v.dot(forward));
        }

        Vec3 world(Vec3 v) {
            return side.scale(v.x).add(up.scale(v.y)).add(forward.scale(v.z));
        }
    }

    /** No live entity references are retained during the pre-cast window. */
    record Context(UUID owner, String ownerMod, long tick, Vec3 feet, Vec3 eyes,
                   @Nullable Vec3 contact, Basis aim) {
        @Nullable Cue bind(ResourceLocation ability, Raw r) {
            long dt = r.tick - tick;
            if (dt < -BEFORE || dt > AFTER || !finite(r.point)) return null;
            boolean identified = r.emitter != null;
            if (identified && !owner.equals(r.emitter)) return null;
            String ns = r.resource.getNamespace();
            if (!identified && (Math.abs(dt) > 1 || ns.equals("minecraft")
                    || !(ns.equals(ability.getNamespace()) || ns.equals(ownerMod)))) return null;
            if (r.source != null && !actionSound(r.resource, r.source)) return null;
            if (r.source == null && ns.equals("minecraft") && !VANILLA_VISUALS.contains(r.resource.getPath())) return null;
            Anchor anchor = r.point.distanceToSqr(feet) < r.point.distanceToSqr(eyes) ? Anchor.FEET : Anchor.EYES;
            Vec3 origin = anchor == Anchor.FEET ? feet : eyes;
            // Only a living victim can be a contact. A projectile already replays its own onHit.
            if (contact != null && r.point.distanceToSqr(contact) < r.point.distanceToSqr(origin)) {
                anchor = Anchor.CONTACT;
                origin = contact;
            }
            if (r.point.distanceToSqr(origin) > (identified ? 12.25 : 2.25)) return null;
            Vec3 velocity = r.count == 0 ? aim.local(r.vector) : r.vector;
            return new Cue((int)dt + BEFORE, anchor, aim.local(r.point.subtract(origin)), r.resource,
                    r.source, r.volume, r.pitch, r.count, velocity, r.speed, r.options);
        }
    }

    // The opening burst must not crowd later phases out of the recording.
    private static int phase(int time) {
        return time <= BEFORE + LAUNCH ? 0 : time <= BEFORE + 24 ? 1 : 2;
    }

    boolean heard(String namespace) {
        for (var cue : cues) if (cue.resource.getNamespace().equals(namespace)) return true;
        return false;
    }

    boolean seen(ResourceLocation resource) {
        for (var cue : cues) if (cue.resource.equals(resource)) return true;
        return false;
    }

    record Raw(long tick, @Nullable UUID emitter, Vec3 point, ResourceLocation resource,
               @Nullable SoundSource source, float volume, float pitch, int count, Vec3 vector,
               float speed, @Nullable CompoundTag options) {}

    record Cue(int time, Anchor anchor, Vec3 offset, ResourceLocation resource, @Nullable SoundSource source,
               float volume, float pitch, int count, Vec3 vector, float speed, @Nullable CompoundTag options) {
        boolean valid() {
            if (time < 0 || time > BEFORE + AFTER || !usable(resource) || !finite(offset)
                    || offset.lengthSqr() > 12.26 || !finite(vector)) return false;
            if (source != null) return actionSound(resource, source) && volume > 0 && volume <= 2.5f
                    && pitch >= .25f && pitch <= 3f && options == null;
            return count >= 0 && count <= 24 && speed >= (count == 0 ? -3 : 0) && speed <= 3 && vector.lengthSqr() <= 25
                    && (options == null || safeOptions(options))
                    && (!resource.getNamespace().equals("minecraft") || VANILLA_VISUALS.contains(resource.getPath()));
        }

        Vec3 replayVector(Basis aim) {
            // count=0 is Minecraft's directed-particle mode, whereas positive counts use
            // axis-aligned Gaussian standard deviations, not a velocity.
            return count == 0 ? aim.world(vector) : vector;
        }

        CompoundTag save() {
            CompoundTag out = new CompoundTag();
            out.putByte("t", (byte) time);
            out.putString("at", anchor.name());
            out.putString("id", resource.toString());
            putVector(out, "p", offset);
            if (source != null) {
                out.putString("sound", source.name());
                out.putFloat("volume", volume);
                out.putFloat("pitch", pitch);
            } else {
                out.putByte("count", (byte)count);
                putVector(out, "v", vector);
                out.putFloat("speed", speed);
                if (options != null) out.put("params", options.copy());
            }
            return out;
        }

        static @Nullable Cue load(CompoundTag tag) {
            ResourceLocation id = parse(tag.getString("id"));
            if (id == null || !tag.contains("t", Tag.TAG_BYTE)) return null;
            try {
                Anchor anchor = Anchor.valueOf(tag.getString("at"));
                SoundSource sound = tag.contains("sound") ? SoundSource.valueOf(tag.getString("sound")) : null;
                if (sound == null && !tag.contains("count", Tag.TAG_BYTE)) return null;
                if (tag.contains("params") && !tag.contains("params", Tag.TAG_COMPOUND)) return null;
                CompoundTag params = tag.contains("params") ? tag.getCompound("params") : null;
                return new Cue(tag.getByte("t"), anchor, getVector(tag, "p"), id, sound,
                        tag.getFloat("volume"), tag.getFloat("pitch"), tag.getByte("count"),
                        getVector(tag, "v"), tag.getFloat("speed"), params);
            } catch (IllegalArgumentException badEnum) {
                return null;
            }
        }
    }

    boolean add(@Nullable Cue cue) {
        if (cue == null || !cue.valid()) return false;
        int stage = phase(cue.time);
        if (cue.source == null ? sizes[stage] >= STAGE_CUES : sounds[stage] >= 2) return false;
        int cost = cue.source == null ? Math.max(1, cue.count) : 0;
        if (particles[stage] + cost > STAGE_PARTICLES) return false;
        for (Cue old : cues) {
            if (!old.resource.equals(cue.resource) || old.source != cue.source) continue;
            if (cue.source != null && Math.abs(cue.time - old.time) <= 1) return false;
            // Per-player sendParticles calls often fan out identical emissions in one tick.
            if (cue.time == old.time && cue.offset.distanceToSqr(old.offset) < .0001
                    && old.anchor == cue.anchor && old.vector.equals(cue.vector)
                    && java.util.Objects.equals(old.options, cue.options)) return false;
        }
        // A spell often emits many individual streaks before it plays the launch sound.
        // Reserve room for that sound without reducing capacity for silent casts.
        if (sizes[stage] >= STAGE_CUES) {
            for (int i = cues.size() - 1; i >= 0; i--) {
                Cue old = cues.get(i);
                if (old.source != null || phase(old.time) != stage) continue;
                cues.remove(i);
                particles[stage] -= Math.max(1, old.count);
                sizes[stage]--;
                break;
            }
        }
        sizes[stage]++;
        if (cue.source != null) sounds[stage]++;
        particles[stage] += cost;
        int i = cues.size();
        while (i > 0 && cues.get(i-1).time > cue.time) i--;
        cues.add(i, cue);
        return true;
    }

    boolean empty() { return cues.isEmpty(); }
    List<Cue> snapshot() { return List.copyOf(cues); }

    CompoundTag save() {
        CompoundTag out = new CompoundTag();
        out.putString("ability", ability.toString());
        ListTag list = new ListTag();
        cues.forEach(cue -> list.add(cue.save()));
        out.put("events", list);
        return out;
    }

    static @Nullable ActionClip load(CompoundTag tag) {
        ResourceLocation id = parse(tag.getString("ability"));
        if (id == null) return null;
        var clip = new ActionClip(id);
        ListTag list = tag.getList("events", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(MAX_CUES, list.size()); i++) clip.add(Cue.load(list.getCompound(i)));
        return clip.empty() ? null : clip;
    }

    static boolean usable(@Nullable ResourceLocation id) {
        return id != null && !id.getNamespace().equals(AboveTheMemeMod.MOD_ID)
                && !id.getPath().isEmpty() && id.toString().length() <= 160;
    }

    private static @Nullable ResourceLocation parse(String name) {
        if (name.length() > 160 || name.indexOf(':') <= 0) return null;
        var id = ResourceLocation.tryParse(name);
        return usable(id) ? id : null;
    }

    static boolean actionSound(ResourceLocation id, SoundSource source) {
        if (source != SoundSource.HOSTILE && source != SoundSource.NEUTRAL && source != SoundSource.PLAYERS)
            return false;
        String p = id.getPath();
        if (p.contains("ambient") || p.contains("idle") || p.contains("hurt") || p.contains("death")
                || p.contains("step") || p.contains("music") || p.contains("breath_idle")
                || p.contains("impact") || p.endsWith(".hit") || p.endsWith("_hit")) return false;
        return !id.getNamespace().equals("minecraft") || p.endsWith(".shoot") || p.endsWith(".throw")
                || p.contains("cast_spell") || p.endsWith(".launch") || p.contains("sonic_boom")
                || p.endsWith(".attack") || p.endsWith(".charge");
    }

    // Registered particle codecs may carry small colour/size values. No arbitrary
    // NBT, entity handles, command text, positions, item stacks or network payloads.
    static boolean safeOptions(CompoundTag options) {
        if (options.size() > 16 || options.sizeInBytes() > 2048) return false;
        for (String field : options.getAllKeys()) {
            String key = field.toLowerCase(Locale.ROOT);
            if (!PARAMS.contains(key)) return false;
            Tag value = options.get(field);
            boolean color = key.contains("color") || key.equals("colour");
            if (value instanceof ListTag list && color) {
                if (list.size() < 3 || list.size() > 4) return false;
                for (Tag item : list) if (!(item instanceof NumericTag n) || !between(n, 0, 255)) return false;
            } else if (value instanceof NumericTag n) {
                if (color && (n instanceof IntTag || n instanceof ByteTag)) continue;
                if (!between(n, -360, 360)) return false;
                // Real Cataclysm rings, trails, roars and Legendary Monsters sweeps.
                // Keep codec field spelling and numeric types unchanged on the wire.
                boolean valid = switch (key) {
                    case "scale", "size", "width", "height", "indewidth", "startsize", "endsize" -> between(n, 0, 32);
                    case "facescamera", "fullbright" -> n.getAsDouble() == 0 || n.getAsDouble() == 1;
                    case "life", "lifeticks", "lifetime", "duration" -> between(n, 0, 240);
                    case "behavior" -> between(n, 0, 31);
                    case "gravity", "reduction", "acceleration", "increase" -> between(n, -16, 16);
                    default -> true;
                };
                if (!valid) return false;
            } else return false;
        }
        return true;
    }

    private static boolean between(NumericTag n, int min, int max) {
        return n.getAsDouble() >= min && n.getAsDouble() <= max;
    }

    static boolean finite(@Nullable Vec3 p) {
        return p != null && Double.isFinite(p.lengthSqr());
    }

    private static void putVector(CompoundTag tag, String key, Vec3 v) {
        tag.putFloat(key+"x", (float)v.x);
        tag.putFloat(key+"y", (float)v.y);
        tag.putFloat(key+"z", (float)v.z);
    }

    private static Vec3 getVector(CompoundTag tag, String key) {
        return new Vec3(tag.getFloat(key+"x"), tag.getFloat(key+"y"), tag.getFloat(key+"z"));
    }
}
