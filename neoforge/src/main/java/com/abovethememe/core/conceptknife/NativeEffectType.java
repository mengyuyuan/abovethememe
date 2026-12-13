package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Optional-mod boundary for ground effects verified against Cataclysm 3.31 and
 * Legendary Monsters 2.0.6. Each entry names an exact class, a fixed public
 * constructor and an explicit set of scalar properties. No reflective scanning,
 * arbitrary class names from the save, or reconstruction via Entity.load().
 */
enum NativeEffectType {
    RUNE("void_rune", "虚空符文", "projectile.Void_Rune_Entity", Form.SPIKE),
    JET("flame_jet", "烈焰喷柱", "projectile.Flame_Jet_Entity", Form.SPIKE),
    HALBERD("phantom_halberd", "幻影战戟", "projectile.Phantom_Halberd_Entity", Form.HALBERD),
    STRIKE("flame_strike", "烈焰法阵", "effect.Flame_Strike_Entity", Form.STRIKE),
    STORM("lightning_storm", "雷暴", "effect.Lightning_Storm_Entity", Form.STORM),
    FIELD("lightning_area_effect", "雷电领域", "effect.Lightning_Area_Effect_Entity", Form.FIELD),
    ICE("ice_spike", "冰刺", "IceSpikeEntity", Form.PILLAR),
    FIRE("fire_pillar", "火柱", "FireColumnEntity", Form.PILLAR),
    HAND("soul_arm", "魂臂", "SoulHandEntity", Form.PILLAR);

    private static final List<NativeEffectType> ALL = List.of(values());
    private enum Form { SPIKE, HALBERD, STRIKE, STORM, FIELD, PILLAR }

    final ResourceLocation id;
    final String title;
    private final String binary;
    private final Form form;
    private volatile Api cached;

    NativeEffectType(String path, String title, String suffix, Form form) {
        boolean pillar = form == Form.PILLAR;
        this.id = ResourceLocation.fromNamespaceAndPath(pillar ? "legendary_monsters" : "cataclysm", path);
        this.title = title;
        this.form = form;
        this.binary = (pillar ? "net.miauczel.legendary_monsters.entity.AnimatedMonster.Projectile."
                : "com.github.L_Ender.cataclysm.entity.") + suffix;
    }

    @Nullable static NativeEffectType from(@Nullable ResourceLocation id) {
        if (id != null) for (var type : ALL) if (type.id.equals(id)) return type;
        return null;
    }

    @Nullable static NativeEffectType from(Entity e) {
        if (e instanceof LivingEntity || e instanceof Projectile) return null;
        var type = from(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()));
        return type != null && e.getClass().getName().equals(type.binary) ? type : null;
    }

    private record Api(Constructor<? extends Entity> create, Method owner, @Nullable Method damage) {}

    private Api api() throws ReflectiveOperationException {
        Api result = cached;
        if (result != null) return result;
        var type = Class.forName(binary, false, NativeEffectType.class.getClassLoader()).asSubclass(Entity.class);
        var ctor = switch (form) {
            case SPIKE -> type.getConstructor(Level.class, double.class, double.class, double.class,
                    float.class, int.class, float.class, LivingEntity.class);
            case HALBERD -> type.getConstructor(Level.class, double.class, double.class, double.class,
                    float.class, int.class, LivingEntity.class, float.class);
            case STRIKE -> type.getConstructor(Level.class, double.class, double.class, double.class,
                    float.class, int.class, int.class, int.class, float.class, float.class, float.class, boolean.class, LivingEntity.class);
            case STORM -> type.getConstructor(Level.class, double.class, double.class, double.class,
                    float.class, int.class, float.class, float.class, LivingEntity.class, float.class);
            case FIELD -> type.getConstructor(Level.class, double.class, double.class, double.class);
            case PILLAR -> type.getConstructor(Level.class, double.class, double.class, double.class,
                    float.class, int.class, LivingEntity.class);
        };
        result = new Api(ctor, type.getMethod(form == Form.STRIKE || form == Form.FIELD ? "getOwner" : "getCaster"),
                form == Form.PILLAR ? null : type.getMethod("getDamage"));
        cached = result;
        return result;
    }

    boolean available() {
        if (!net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(id)) return false;
        try {
            api();
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError incompatible) {
            return false;
        }
    }

    @Nullable LivingEntity owner(Entity effect) throws ReflectiveOperationException {
        return api().owner.invoke(effect) instanceof LivingEntity owner ? owner : null;
    }

    /** Only copy the fields consumed by the constructor. Old UUID, inventory, age,
     * position, passengers and Forge capabilities never enter the recording. */
    @Nullable CompoundTag measure(Entity effect) throws ReflectiveOperationException {
        CompoundTag raw = effect.saveWithoutId(new CompoundTag());
        var out = new CompoundTag();
        if (form != Form.PILLAR) out.putFloat("damage", ((Number)api().damage.invoke(effect)).floatValue());
        switch (form) {
            case SPIKE, HALBERD, PILLAR -> {
                if (!raw.contains("Warmup")) return null;
                out.putInt("warmup", raw.getInt("Warmup"));
            }
            case FIELD, STRIKE -> {
                out.putFloat("radius", raw.getFloat("Radius"));
                out.putInt("duration", raw.getInt("Duration"));
                out.putInt("wait", raw.getInt("WaitTime"));
                if (form == Form.STRIKE) {
                    out.putInt("warmup", raw.getInt("Delay"));
                    out.putFloat("hp", raw.getFloat("Hpdamage"));
                    out.putBoolean("soul", raw.getBoolean("is_soul"));
                } else {
                    out.putFloat("growth", raw.getFloat("RadiusPerTick"));
                    out.putFloat("shrink", raw.getFloat("RadiusOnUse"));
                    out.putInt("onUse", raw.getInt("DurationOnUse"));
                }
            }
            case STORM -> {
                out.putFloat("radius", raw.getFloat("size"));
                out.putFloat("hp", raw.getFloat("Hpdamage"));
                out.putInt("warmup", raw.getInt("delay"));
                out.putInt("elapsed", raw.getInt("lifespan"));
            }
        }
        return valid(out) ? out : null;
    }

    boolean valid(CompoundTag row) {
        boolean area = form == Form.FIELD || form == Form.STRIKE;
        return (form == Form.PILLAR || row.contains("damage"))
                && row.getFloat("damage") >= 0 && row.getFloat("damage") <= 2048
                && row.getFloat("hp") >= 0 && row.getFloat("hp") <= 100
                && row.getInt("warmup") >= -1 && row.getInt("warmup") <= 200
                && row.getInt("elapsed") >= 0 && row.getInt("elapsed") <= 120
                && row.getInt("wait") >= 0 && row.getInt("wait") <= 200
                && (!area || row.getInt("duration") > 0 && row.getInt("duration") <= 600)
                && (!(area || form == Form.STORM) || row.getFloat("radius") > 0 && row.getFloat("radius") <= 24)
                && Math.abs(row.getFloat("growth")) <= 8 && Math.abs(row.getFloat("shrink")) <= 24
                && Math.abs((long)row.getInt("onUse")) <= 600;
    }

    /** The original mods use a horizontal angle in radians, not Minecraft's degrees. */
    Entity create(LivingEntity caster, Vec3 p, float yaw, CompoundTag row) throws ReflectiveOperationException {
        Level level = caster.level();
        var ctor = api().create;
        int delay = row.getInt("warmup");
        float angle = (float)Math.toRadians(yaw);
        float damage = row.getFloat("damage");
        return switch (form) {
            case SPIKE -> ctor.newInstance(level,p.x,p.y,p.z,angle,delay,damage,caster);
            case HALBERD -> ctor.newInstance(level,p.x,p.y,p.z,angle,delay,caster,damage);
            case PILLAR -> ctor.newInstance(level,p.x,p.y,p.z,angle,delay,caster);
            case STRIKE -> ctor.newInstance(level,p.x,p.y,p.z,angle,row.getInt("duration"),row.getInt("wait"),
                    delay,row.getFloat("radius"),damage,row.getFloat("hp"),row.getBoolean("soul"),caster);
            case STORM -> {
                var entity = ctor.newInstance(level,p.x,p.y,p.z,angle,delay,damage,row.getFloat("hp"),caster,row.getFloat("radius"));
                entity.getClass().getMethod("setLifespan",int.class).invoke(entity,row.getInt("elapsed"));
                yield entity;
            }
            case FIELD -> {
                var entity = ctor.newInstance(level,p.x,p.y,p.z);
                var type = entity.getClass();
                entity.setYRot(yaw);
                type.getMethod("setOwner",LivingEntity.class).invoke(entity,caster);
                type.getMethod("setDamage",float.class).invoke(entity,damage);
                type.getMethod("setDuration",int.class).invoke(entity,row.getInt("duration"));
                type.getMethod("setWaitTime",int.class).invoke(entity,row.getInt("wait"));
                type.getMethod("setDurationOnUse",int.class).invoke(entity,row.getInt("onUse"));
                type.getMethod("setRadius",float.class).invoke(entity,row.getFloat("radius"));
                type.getMethod("setRadiusOnUse",float.class).invoke(entity,row.getFloat("shrink"));
                type.getMethod("setRadiusPerTick",float.class).invoke(entity,row.getFloat("growth"));
                yield entity;
            }
        };
    }
}
