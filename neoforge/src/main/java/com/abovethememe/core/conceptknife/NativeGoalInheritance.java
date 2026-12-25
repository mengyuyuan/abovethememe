package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static com.abovethememe.core.conceptknife.NativeMobMechanicEngine.TAG_ALLIED_OWNER;

/** Fallback for direct, targeted combat actions. Never attach a goal that still points at the donor. */
public final class NativeGoalInheritance {
    public static final String KIND = "native_goal";
    static final int MAX_PARAM = 202;
    private static final double RANGE = 6;

    private NativeGoalInheritance() {}

    // Only inspect classes from real, server-created goals. A paper's text is never a class-loading input.
    private static final ClassValue<Boolean> DIRECT_ACTION = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            String path = type.getName().replace('.', '/') + ".class";
            if (type.getClassLoader() == null) return false;
            try (InputStream source = type.getClassLoader().getResourceAsStream(path)) {
                if (source == null) return false;
                DirectAction visitor = new DirectAction();
                new ClassReader(source).accept(visitor, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                return visitor.readsTarget && visitor.active && !visitor.unsuitable;
            } catch (IOException | RuntimeException | LinkageError unavailable) {
                return false;
            }
        }
    };

    /** Both official and SRG names occur in Forge mod jars. Leave area, spawn, terrain, inventory,
     * travel and arbitrary navigation goals to their dedicated adapters. */
    private static final class DirectAction extends ClassVisitor {
        boolean readsTarget;
        boolean active;
        boolean unsuitable;
        DirectAction() { super(Opcodes.ASM9); }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
            if (name.startsWith("<")) return null;
            boolean action = "()V".equals(descriptor) && switch (name) {
                case "start", "tick", "m_8056_", "m_8037_", "method_6269", "method_6268" -> true;
                default -> false;
            };
            return new MethodVisitor(Opcodes.ASM9) {
                @Override
                public void visitMethodInsn(int opcode, String owner, String method, String desc, boolean isInterface) {
                    switch (method) {
                        case "getTarget", "m_5448_", "method_5968" -> readsTarget = true;
                        case "hurt", "m_6469_", "method_5643", "method_6121", "method_6092", "method_37222",
                                "hurtServer", "doHurtTarget", "m_7327_", "addEffect", "m_7292_", "m_147207_" -> {
                            if (action && desc.endsWith(")Z")) active = true;
                            else unsuitable = true;
                        }
                        case "method_8649", "method_8501", "method_8651", "method_8652", "method_31472", "method_5768",
                                "method_6033", "method_5859", "method_5804", "method_5873", "method_8333", "method_8335",
                                "method_8390", "method_18467", "method_8348", "method_8437", "method_8454", "method_8537",
                                "addFreshEntity", "m_7967_", "explode", "setBlock", "m_7731_", "m_6933_",
                                "destroyBlock", "m_46961_", "discard", "m_146870_", "kill", "m_6074_",
                                "setHealth", "m_21153_", "teleportTo", "m_6021_", "startRiding", "m_7998_",
                                "getEntities", "getEntitiesOfClass", "m_45976_", "m_6443_", "m_45933_" -> unsuitable = true;
                        default -> {}
                    }
                    if (desc.contains("/class_1799;") || desc.contains("/class_1927;")
                            || desc.contains("/class_238;") && desc.contains("Ljava/util/List;")
                            || desc.contains("/world/item/ItemStack;") || desc.contains("/world/level/Explosion;")
                            || desc.contains("/world/phys/AABB;") && desc.contains("Ljava/util/List;")) unsuitable = true;
                }
            };
        }
    }

    static boolean direct(Class<?> type) { return DIRECT_ACTION.get(type); }

    @Nullable
    static Goal locate(Mob mob, String name) {
        if (name.isBlank() || name.startsWith("net.minecraft.") || name.startsWith("com.abovethememe.")) return null;
        for (var selector : ModEntityDeepInspector.collectAllGoalSelectors(mob)) {
            if (selector == mob.targetSelector) continue;
            for (var wrapped : selector.getAvailableGoals()) {
                Goal goal = wrapped.getGoal();
                if (goal != null && name.equals(goal.getClass().getName()) && DIRECT_ACTION.get(goal.getClass())) return goal;
            }
        }
        return null;
    }

    static boolean eligible(@Nullable ResourceLocation id) {
        return id != null && !"minecraft".equals(id.getNamespace()) && !AboveTheMemeMod.MOD_ID.equals(id.getNamespace())
                && !NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity(id.toString());
    }

    static String capture(Mob donor, String className, String label) {
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(donor.getType());
        if (!eligible(id)) return "";
        String param = id + ";" + className;
        if (param.length() > MAX_PARAM || param.indexOf('|') >= 0) return "";
        try {
            if (locate(donor, className) == null) return "";
            String title = "原生战技 · " + label;
            return KIND + "|" + param + "|" + title.substring(0, Math.min(title.length(), 240 - param.length() - KIND.length() - 2));
        } catch (RuntimeException | LinkageError incompatible) {
            return "";
        }
    }

    public static boolean isPending(LivingEntity caster) {
        return caster.level() instanceof ServerLevel sl && NativeGoalRun.pending(sl, caster);
    }

    static boolean valid(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target) {
        return caster.level() == level && caster.isAlive() && !caster.isRemoved() && !caster.isSpectator()
                && target != null && !target.isRemoved() && LivingSkillActivation.validTarget(level, caster, target)
                && !caster.isAlliedTo(target) && caster.distanceToSqr(target) <= RANGE * RANGE
                && caster.hasLineOfSight(target) && !LivingSkillActivation.protectedByOwner(caster, target,
                LivingSkillActivation.ownerOrSelf(caster)) && (!(target instanceof Player) || level.getServer().isPvpAllowed());
    }

    public static boolean cast(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target,
                               String param, Vec3 eye, Vec3 look) {
        if (param == null || param.length() > MAX_PARAM || !level.getServer().isSameThread()
                || caster.level() != level || !caster.isAlive() || caster.isRemoved() || caster.isSpectator()
                || NativeGoalRun.busy(level, caster)) return false;
        var owner = LivingSkillActivation.ownerOrSelf(caster);
        int split = param.indexOf(';');
        if (split <= 0 || split == param.length() - 1 || split != param.lastIndexOf(';')) return false;
        ResourceLocation id = ResourceLocation.tryParse(param.substring(0, split));
        if (!eligible(id) || !net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(id)) return false;
        var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null) return false;
        String className = param.substring(split + 1);
        boolean animation = className.startsWith("@");
        if (!animation && !valid(level,caster,target)) return false;
        Entity proxy = null;
        Goal started = null;
        boolean pending = false;
        float health = animation ? 0 : target.getHealth() + target.getAbsorptionAmount();
        List<MobEffectInstance> effects = animation ? List.of() : target.getActiveEffects().stream().map(MobEffectInstance::new).toList();
        try {
            proxy = type.create(level);
            if (!(proxy instanceof Mob mob) || proxy.isAddedToLevel() || proxy.getType() != type) return false;
            if (animation) {
                var clip = MotionClips.find(mob,className.substring(1));
                if (clip == null || !clip.task().isEmpty() && locate(mob,clip.task()) == null) return false;
                mob.getPersistentData().putUUID(TAG_ALLIED_OWNER, owner);
                pending = NativeGoalRun.swing(level,caster,mob,clip,param,id,look);
                return pending;
            }
            Goal goal = locate(mob, className);
            if (goal == null) return false;
            mob.getPersistentData().putUUID(TAG_ALLIED_OWNER, owner);
            mob.moveTo(caster.getX(), caster.getY(), caster.getZ(), caster.getYRot(), caster.getXRot());
            mob.setYHeadRot(caster.getYHeadRot());
            mob.setTarget(target);
            if (mob.getTarget() != target || !goal.canUse() || mob.getTarget() != target) return false;
            started = goal;
            goal.start();
            if (target.isAlive() && mob.getTarget() == target && !changed(target, health, effects)) {
                // Only retain a goal if its own tick advanced a timer. A navigation request or an
                // out-of-range melee attempt by itself must not trigger cooldown or fake a hit.
                var progress = NativeGoalRun.counters(goal);
                goal.tick();
                if (!changed(target, health, effects) && NativeGoalRun.advanced(goal, progress)) {
                    pending = NativeGoalRun.begin(level, caster, target, mob, goal, param, id);
                }
            }
        } catch (RuntimeException | LinkageError incompatible) {
            AboveTheMemeMod.LOGGER.debug("Native goal unavailable for {}", id, incompatible);
        } finally {
            if (!pending && started != null) {
                try {
                    started.stop();
                } catch (RuntimeException | LinkageError ignored) {}
            }
            if (!pending && proxy != null && !proxy.isAddedToLevel()) proxy.discard();
        }
        return pending || started != null && changed(target, health, effects);
    }

    static boolean changed(LivingEntity target, float before, List<MobEffectInstance> effects) {
        return !target.isAlive() || target.getHealth() + target.getAbsorptionAmount() < before
                || target.getActiveEffects().stream().anyMatch(effect -> !effects.contains(effect));
    }
}
