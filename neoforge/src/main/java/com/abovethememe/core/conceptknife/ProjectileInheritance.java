package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Content-addressed, per-save shot settings. A paper is only a reference.
 * A captured entity is never spawned from an NBT dump. Bind the type and start
 * with a fresh instance; retain only the attack's data, never a previous owner.
 */
final class ProjectileInheritance extends SavedData {
    private static final String STORE = "abovethememe_projectile_settings";
    private static final String ROWS = "settings";
    private static final int MAX_BYTES = 8192;
    private static final int MAX_SHOTS = 32;
    private static final Pattern TOKEN = Pattern.compile("[0-9a-f]{24}");
    private static final Pattern MECHANIC = Pattern.compile(
            ".*(?:dmg|damage|crit|pierce|punch|knockback|charge|power|energy|scale|speed|gravity|burn|flam|fire|freeze|ice|"
            + "duration|strength|level|tier|variant|element|school|spell|magic|ability|attack|color|colour|tint|glow|"
            + "trail|texture|particle|sound|radius|size|range|explosion|splash|poison|venom|acid|bounce|ricochet|"
            + "homing|seeking|lightning|potion|effect|amplifier|potency|crossbow|spectral|no_physics).*");
    private static final Pattern PRIVATE = Pattern.compile(
            ".*(?:uuid|owner|target|entity|actor|caster|shooter|shooterid|player|parent|team|location|position|"
            + "origin|dimension|command|loot|passenger|inventory|item|stack|pickup|block|portal|seed|world|token|datafix).*");

    private CompoundTag records = new CompoundTag();

    private static ProjectileInheritance load(CompoundTag tag) {
        ProjectileInheritance data = new ProjectileInheritance();
        data.records = tag.getCompound(ROWS);
        return data;
    }

    private static ProjectileInheritance storage(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(ProjectileInheritance::new, (tag, provider) -> ProjectileInheritance.load(tag)), STORE);
    }

    @Override public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        tag.put(ROWS, records.copy());
        return tag;
    }

    private static boolean field(String name) {
        if (name.length() > 64) return false;
        String key = name.toLowerCase(Locale.ROOT);
        return MECHANIC.matcher(key).matches() && !PRIVATE.matcher(key).matches();
    }

    // Deliberately disallow arbitrary lists, arrays, nested entity data and JSON.
    private static boolean scalar(Tag tag) {
        if (tag instanceof NumericTag n) return Double.isFinite(n.getAsDouble()) && Math.abs(n.getAsDouble()) <= 4294967296d;
        return tag != null && tag.getId() == Tag.TAG_STRING && tag.getAsString().length() <= 120
                && ResourceLocation.tryParse(tag.getAsString()) != null;
    }

    // Some temporary spell entities keep their wind-up on synchronized
    // data, others only write it when saved. Never copy a world yaw.
    private static boolean effectField(String name) {
        return HitSpawns.timing(name) || switch (name.replace("_","").toLowerCase(Locale.ROOT)) {
            case "duration","offset","phase","state" -> true;
            default -> false;
        };
    }

    static boolean hasEffectState(Class<?> type) {
        for (var slot:FIELDS.get(type)) {
            switch (slot.name.replace("_","").toLowerCase(Locale.ROOT)) {
                case "lifespan","lifetime","maxticks","duration","damage" -> { return true; }
            }
        }
        return false;
    }

    private static final ClassValue<List<Slot>> FIELDS = new ClassValue<>() {
        @Override protected List<Slot> computeValue(Class<?> type) {
            List<Slot> slots = new ArrayList<>();
            try {
                for (Class<?> c = type; c != null && c != Projectile.class && c != Entity.class; c = c.getSuperclass()) {
                    for (var f : c.getDeclaredFields()) {
                        if (f.getType() != EntityDataAccessor.class || !Modifier.isStatic(f.getModifiers())
                                || !(field(f.getName()) || !Projectile.class.isAssignableFrom(type) && effectField(f.getName()))
                                || !f.trySetAccessible()) continue;
                        if (f.get(null) instanceof EntityDataAccessor<?> a) slots.add(new Slot(f.getName(), a));
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
            return List.copyOf(slots);
        }
    };

    private record Slot(String name, EntityDataAccessor<?> key) {
        void capture(Entity shot, CompoundTag tag) {
            Object v = shot.getEntityData().get(key);
            if (v instanceof Boolean b) tag.putBoolean(name, b);
            else if (v instanceof Integer i) tag.putInt(name, i);
            else if (v instanceof Float f && Float.isFinite(f)) tag.putFloat(name, f);
            else if (v instanceof Byte b) tag.putByte(name, b);
            else if (v instanceof String s && s.length() <= 120 && ResourceLocation.tryParse(s) != null) tag.putString(name, s);
        }

        @SuppressWarnings("unchecked")
        void apply(Entity shot, CompoundTag tag) {
            if (!tag.contains(name)) return;
            Object current = shot.getEntityData().get(key);
            Object v;
            if (current instanceof Boolean) v = tag.getBoolean(name);
            else if (current instanceof Integer) v = tag.getInt(name);
            else if (current instanceof Float) v = tag.getFloat(name);
            else if (current instanceof Byte) v = tag.getByte(name);
            else if (current instanceof String) v = tag.getString(name);
            else return;
            shot.getEntityData().set((EntityDataAccessor<Object>)key, v);
        }
    }

    static CompoundTag capture(Entity shot) {
        CompoundTag settings = new CompoundTag();
        try {
            CompoundTag raw = shot.saveWithoutId(new CompoundTag());
            CompoundTag fields = new CompoundTag();
            boolean effect = ShotOwner.effect(shot);
            for (String name : raw.getAllKeys()) {
                if (fields.size() == 48) break;
                Tag value = raw.get(name);
                if ((field(name) || effect && HitSpawns.timing(name) && value instanceof NumericTag) && scalar(value))
                    fields.put(name, value.copy());
            }
            fields.merge(ShotSignature.discriminators(raw));
            // A scalar, serialized flight mode may be the only difference
            // between two otherwise identical mod projectiles.
            var attachments=raw.getCompound("neoforge:attachments");
            var modes=new CompoundTag();
            var type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(shot.getType());
            for (var name:attachments.getAllKeys()) {
                var id=ResourceLocation.tryParse(name);
                if (type!=null && ShotSignature.modeSelector(id) && type.getNamespace().equals(id.getNamespace())
                        && scalar(attachments.get(name))) modes.put(name,attachments.get(name).copy());
            }
            if (!modes.isEmpty()) fields.put("neoforge:attachments",modes);
            if (shot instanceof AbstractArrow arrow) {
                var weapon=arrow.getWeaponItem();
            if (weapon!=null) settings.putInt("push",weapon.getEnchantmentLevel(com.abovethememe.port.Port.enchantments()
                    .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.PUNCH)));
                // Tip effects are a standard list. Whitelist each effect's fields,
                // including Forge's resource id, instead of copying nested metadata.
                ListTag src = raw.getList("CustomPotionEffects", Tag.TAG_COMPOUND);
                ListTag list = new ListTag();
                for (int i = 0; i < Math.min(12, src.size()); i++) {
                    CompoundTag entry = new CompoundTag();
                    for (String k : List.of("Id", "forge:id", "Duration", "Amplifier", "Ambient", "ShowParticles", "ShowIcon")) {
                        Tag value = src.getCompound(i).get(k);
                        if (scalar(value)) entry.put(k, value.copy());
                    }
                    if (!entry.isEmpty()) list.add(entry);
                }
                if (!list.isEmpty()) fields.put("CustomPotionEffects", list);
            }
            if (!fields.isEmpty()) settings.put("nbt", fields);
            if (shot instanceof AbstractHurtingProjectile p) {
                double length = p.accelerationPower;
                if (Double.isFinite(length)) settings.putDouble("accel", Math.min(4, length));
            }
            CompoundTag sync = new CompoundTag();
            for (Slot slot : FIELDS.get(shot.getClass())) {
                if (sync.size() >= 32) break;
                try { slot.capture(shot, sync); } catch (RuntimeException | LinkageError ignored) {}
            }
            if (!sync.isEmpty()) settings.put("sync", sync);
        } catch (RuntimeException | LinkageError ex) {
            AboveTheMemeMod.LOGGER.debug("Shot has no portable settings for {}", shot.getType(), ex);
        }
        return settings.sizeInBytes() <= MAX_BYTES ? settings : new CompoundTag();
    }

    static boolean append(CompoundTag sample, @Nullable CompoundTag prev, Projectile projectile, Vec3 eye,
                          CompoundTag next) {
        ListTag settings = prev == null ? new ListTag() : prev.getList(ROWS, Tag.TAG_COMPOUND);
        Vec3 velocity = projectile.getDeltaMovement();
        if (settings.size() >= MAX_SHOTS || !Double.isFinite(velocity.lengthSqr()) || velocity.length() < .025) return false;
        if (next.sizeInBytes() > 16384 || settings.sizeInBytes() + next.sizeInBytes() > 65536) return false;
        // Only relative, short muzzle offsets. An attack summoned at a distant
        // location must never carry absolute world coordinates to its new owner.
        Vec3 offset = projectile.position().subtract(eye);
        if (offset.lengthSqr() <= 16) {
            next.putDouble("ox", offset.x);
            next.putDouble("oy", offset.y);
            next.putDouble("oz", offset.z);
        }
        velocity = velocity.length() > 16 ? velocity.normalize().scale(16) : velocity;
        next.putDouble("vx", velocity.x);
        next.putDouble("vy", velocity.y);
        next.putDouble("vz", velocity.z);
        settings.add(next);
        sample.put(ROWS, settings);
        return true;
    }

    static int count(CompoundTag sample) { return sample.getList(ROWS, Tag.TAG_COMPOUND).size(); }

    static List<Vec3> velocities(ListTag rows, Vec3 aim) {
        List<Vec3> vectors = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); ++i) {
            CompoundTag row = rows.getCompound(i);
            Vec3 v = new Vec3(row.getDouble("vx"), row.getDouble("vy"), row.getDouble("vz"));
            if (v.lengthSqr() > 256.001) return List.of();
            vectors.add(v);
        }
        return KnifeVolley.rotate(vectors, aim);
    }

    static Vec3 muzzle(CompoundTag row, Vec3 velocity) {
        if (!row.contains("ox")) return velocity.normalize().scale(.65);
        Vec3 offset = new Vec3(row.getDouble("ox"), row.getDouble("oy"), row.getDouble("oz"));
        Vec3 initial = new Vec3(row.getDouble("vx"), row.getDouble("vy"), row.getDouble("vz"));
        return offset.lengthSqr() <= 16 ? KnifeVolley.rotateOffset(offset, initial, velocity) : velocity.normalize().scale(.65);
    }

    static boolean validId(String id) { return TOKEN.matcher(id).matches(); }

    /** Called at extraction time, not on each attack or screen refresh. */
    static String retain(ServerLevel level, String type, CompoundTag sample) {
        ListTag settings = sample.getList(ROWS, Tag.TAG_COMPOUND);
        if (settings.isEmpty() || settings.stream().allMatch(t -> ((CompoundTag)t).isEmpty())) return "";
        CompoundTag record = new CompoundTag();
        record.putString("type", type);
        record.put(ROWS, settings.copy());
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(record.toString().getBytes(StandardCharsets.UTF_8));
            String id = HexFormat.of().formatHex(digest, 0, 12);
            ProjectileInheritance data = storage(level);
            if (!data.records.contains(id)) {
                data.records.put(id, record);
                data.setDirty();
            }
            return id;
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Nullable static ListTag resolve(ServerLevel level, String type, String id, int count) {
        if (id.isEmpty()) return new ListTag(); // legacy paper
        CompoundTag record = storage(level).records.getCompound(id);
        ListTag rows = record.getList(ROWS, Tag.TAG_COMPOUND);
        return type.equals(record.getString("type")) && Math.min(rows.size(), KnifeVolley.MAX_SHOTS) == count
                && rows.size() <= MAX_SHOTS ? rows : null;
    }

    static void apply(Entity shot, CompoundTag row, Vec3 direction) {
        if (row.isEmpty() || row.sizeInBytes() > 16384 + 512) return;
        CompoundTag fields = row.getCompound("nbt");
        if (!fields.isEmpty()) {
            CompoundTag fresh = shot.saveWithoutId(new CompoundTag());
            fresh.merge(fields);
            shot.load(fresh);
        }
        if (row.contains("forge", Tag.TAG_COMPOUND)) {
            shot.getPersistentData().merge(ShotSignature.discriminators(row.getCompound("forge")));
        }
        if (shot instanceof AbstractArrow arrow && row.contains("push")) {
            var weapon=arrow.getWeaponItem();
            if (weapon==null) weapon=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOW);
            var key=com.abovethememe.port.Port.enchantments().getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.PUNCH);
            net.minecraft.world.item.enchantment.EnchantmentHelper.updateEnchantments(weapon, e->e.set(key,row.getInt("push")));
            ((com.abovethememe.mixin.ShotWeaponAccess)arrow).abovethememe$setWeapon(weapon);
        }
        if (shot instanceof AbstractHurtingProjectile p && row.contains("accel")) {
            Vec3 power = direction.scale(row.getDouble("accel"));
            p.accelerationPower = power.length();
        }
        CompoundTag sync = row.getCompound("sync");
        for (Slot slot : FIELDS.get(shot.getClass())) {
            try { slot.apply(shot, sync); } catch (RuntimeException | LinkageError ignored) {}
        }
    }
}
