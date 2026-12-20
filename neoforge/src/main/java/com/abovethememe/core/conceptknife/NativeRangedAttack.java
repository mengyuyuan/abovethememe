package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedCrossbowAttackGoal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.projectile.Projectile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.InputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/** A real, synchronous RangedAttackMob callback is distinct from its species' signature VFX. */
final class NativeRangedAttack {
    private static final String LIVING = "Lnet/minecraft/world/entity/LivingEntity;";
    private static final String SPITTER = "spore:spitter";
    private static final StackWalker FRAMES = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    private NativeRangedAttack() {}

    private static boolean callback(String method) {
        return "performRangedAttack".equals(method) || "m_6504_".equals(method);
    }

    // Use the concrete server type and the bytecode of its declared callback, never text from a paper.
    // Do not probe the world by actually invoking a mob while inspecting the menu.
    private static final ClassValue<Set<Class<?>>> SHOTS = new ClassValue<>() {
        @Override protected Set<Class<?>> computeValue(Class<?> type) {
            try {
                for (Class<?> c = type; c != null && RangedAttackMob.class.isAssignableFrom(c); c = c.getSuperclass()) {
                    if (c.getClassLoader() == null) break;
                    String path = c.getName().replace('.', '/') + ".class";
                    try (InputStream in = c.getClassLoader().getResourceAsStream(path)) {
                        if (in == null) break;
                        ShotVisitor visitor = new ShotVisitor(c.getClassLoader());
                        new ClassReader(in).accept(visitor, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                        if (visitor.found) return visitor.results();
                    }
                }
            } catch (IOException | RuntimeException | LinkageError unavailable) {
                AboveTheMemeMod.LOGGER.debug("Ranged callback unavailable for {}", type.getName(), unavailable);
            }
            return Set.of();
        }
    };

    private static final class ShotVisitor extends ClassVisitor {
        private final ClassLoader loader;
        private final Set<Class<?>> shots = new HashSet<>();
        private boolean found, unsafe, factory;
        private int emissions, constructors;

        ShotVisitor(ClassLoader loader) {
            super(Opcodes.ASM9);
            this.loader = loader;
        }

        Set<Class<?>> results() {
            // Ignore empty/animation-only hooks, mixed summons and methods creating unrelated mobs.
            return unsafe || emissions > constructors || emissions == 0 && !factory ? Set.of() : Set.copyOf(shots);
        }

        private boolean projectile(String owner) {
            try {
                Class<?> cls = Class.forName(owner.replace('/', '.'), false, loader);
                if (Projectile.class.isAssignableFrom(cls)) {
                    shots.add(cls);
                    return true;
                }
                if (Entity.class.isAssignableFrom(cls)) unsafe = true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                unsafe = true;
            }
            return false;
        }

        @Override public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
            if (!callback(name) || !descriptor.equals("(" + LIVING + "F)V")) return null;
            found = true;
            return new MethodVisitor(Opcodes.ASM9) {
                @Override public void visitTypeInsn(int opcode, String type) {
                    if (opcode == Opcodes.NEW && projectile(type)) constructors++;
                }

                @Override public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                    if (opcode == Opcodes.INVOKESTATIC && "shoot".equals(name)
                            && desc.startsWith("(" + LIVING + LIVING) && desc.endsWith(")L" + owner + ";")
                            && projectile(owner)) factory = true;
                    switch (name) {
                        case "addFreshEntity", "m_7967_" -> emissions++;
                        case "explode", "setBlock", "m_7731_", "m_6933_", "destroyBlock", "m_46961_",
                                "hurt", "m_6469_", "finalizeSpawn", "m_6518_", "addFreshEntityWithPassengers",
                                "m_47205_", "discard", "m_146870_", "kill", "m_6074_" -> unsafe = true;
                        default -> {}
                    }
                    if (desc.contains("/world/level/Explosion;")) unsafe = true;
                }
            };
        }
    }

    static String secondary(LivingEntity source, ResourceLocation type) {
        if (!(source instanceof Mob) || !(source instanceof RangedAttackMob) || type == null
                || "minecraft".equals(type.getNamespace()) || AboveTheMemeMod.MOD_ID.equals(type.getNamespace())
                || NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity(type.toString())
                || SHOTS.get(source.getClass()).isEmpty() || !RealModVfxSkillEngine.hasAutoModVfx(source)) return "";
        return "ranged|" + type + "|" + source.getType().getDescription().getString() + " · 原生远程攻击";
    }

    static boolean canCut(LivingEntity source, String spec) {
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(source.getType());
        String prefix = "ranged|" + id + "|";
        return id != null && source instanceof Mob && source instanceof RangedAttackMob && spec.startsWith(prefix)
                && !NativeMobMechanicEngine.hasSeveredActiveSkillPrefix(source, prefix);
    }

    // Spore's RangedAttackMob delegates different projectiles and volley counts to private
    // helpers. Keep the menu/severance key stable, freezing only the actual variant on the paper.
    static String freeze(LivingEntity source, String spec) {
        if (!spec.startsWith("ranged|" + SPITTER + "|")) return spec;
        int variant = variant(source);
        return variant < 0 ? "" : "ranged|" + SPITTER + ";" + variant
                + spec.substring(("ranged|" + SPITTER).length());
    }

    private static int variant(LivingEntity source) {
        try {
            Object value = source.getClass().getMethod("getTypeVariant").invoke(source);
            return value instanceof Integer v && v >= 0 && v <= 4 ? v : -1;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return -1;
        }
    }

    static String sourceId(String param) {
        return param.startsWith(SPITTER + ";") ? SPITTER : param;
    }

    static boolean prepare(Mob proxy, String param) {
        if (!param.startsWith(SPITTER + ";")) return true;
        if (param.length() != SPITTER.length() + 2) return false;
        int value = param.charAt(param.length() - 1) - '0';
        if (value < 0 || value > 4) return false;
        try {
            proxy.getClass().getMethod("setVariant", int.class).invoke(proxy, value);
            return variant(proxy) == value;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    static void removeDedicatedGoals(Mob mob, String key) {
        // Class names such as ParasiticShooterEntity$Foo contain "Shoot" even on idle goals.
        // Exact vanilla attack tasks can be removed. Shared/custom tasks are gated on emission.
        for (var wrapped : new ArrayList<>(mob.goalSelector.getAvailableGoals())) {
            var type = wrapped.getGoal().getClass();
            if (type == RangedAttackGoal.class || type == RangedBowAttackGoal.class || type == RangedCrossbowAttackGoal.class) {
                mob.goalSelector.removeGoal(wrapped.getGoal());
                ModMechanicInspector.rememberGoal(mob, key, mob.goalSelector, wrapped);
            }
        }
    }

    static boolean blocks(LivingEntity owner, String source, Entity attack) {
        ResourceLocation species = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(owner.getType());
        if (species == null || !source.equals(species.toString()) || !(owner instanceof RangedAttackMob)) return false;
        var shots = SHOTS.get(owner.getClass());
        if (SPITTER.equals(source)) {
            // This method also delegates its short-range and alternate-ammo branches.
            if (!(attack instanceof Projectile)) return false;
        } else if (!shots.isEmpty() && shots.stream().noneMatch(cls -> cls.isInstance(attack))) return false;
        // Reached only for an actual emission from a severed source. Even another cast of the same
        // projectile class must survive if it did not come from the source's ranged callback.
        return FRAMES.walk(frames -> frames.limit(64)
                .anyMatch(frame -> callback(frame.getMethodName()) && frame.getDeclaringClass().isInstance(owner)));
    }
}
