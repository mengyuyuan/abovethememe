package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.resonance.RuleEcho;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** One short-lived, detached native goal per actual host. No mob AI, physics or navigation tick loop. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class NativeGoalRun {
    private static final int MAX_TICKS = 260;
    private static final int MAX_ACTIVE = 64;
    private static final Map<ServerLevel, Map<Object, NativeGoalRun>> ACTIVE = new IdentityHashMap<>();
    private static final ThreadLocal<Binding> CARRIER = new ThreadLocal<>();
    static record Binding(Object host, @Nullable Player actor, BooleanSupplier attached) {}

    // A timer must change during the actual callback. Read only primitives on the real goal class.
    private static final ClassValue<List<Field>> COUNTERS = new ClassValue<>() {
        @Override
        protected List<Field> computeValue(Class<?> type) {
            List<Field> out = new ArrayList<>();
            try {
                for (Field f : type.getDeclaredFields()) {
                    if (Modifier.isFinal(f.getModifiers()) || Modifier.isStatic(f.getModifiers()) || !f.getType().isPrimitive()
                            || f.getType() == boolean.class || f.getType() == char.class) continue;
                    if (f.trySetAccessible()) out.add(f);
                    if (out.size() == 32) break;
                }
            } catch (RuntimeException | LinkageError ignored) {}
            return List.copyOf(out);
        }
    };

    static long[] counters(Goal goal) {
        List<Field> fields = COUNTERS.get(goal.getClass());
        long[] values = new long[fields.size()];
        try {
            for (int i = 0; i < values.length; i++) values[i] = Double.doubleToLongBits(fields.get(i).getDouble(goal));
            return values;
        } catch (IllegalAccessException | RuntimeException ignored) {
            return new long[0];
        }
    }

    static boolean advanced(Goal goal, long[] before) {
        if (before.length == 0) return false;
        long[] after = counters(goal);
        return before.length == after.length && !java.util.Arrays.equals(before, after);
    }

    static boolean fromCarrier(Object host, @Nullable Player actor, CompoundTag tag,
                               BooleanSupplier attached, BooleanSupplier cast) {
        String spec = tag.getString(JsonTraitPaperItem.TAG_KEY_ID);
        if (!spec.startsWith(NativeGoalInheritance.KIND + "|") && !spec.startsWith(KnifeCombatMemory.VOLLEY + "|")) {
            return cast.getAsBoolean();
        }
        if (CARRIER.get() != null) return false;
        CARRIER.set(new Binding(host, actor, attached));
        try {
            return cast.getAsBoolean();
        } finally {
            CARRIER.remove();
        }
    }

    @Nullable
    static Binding attachment(LivingEntity actor, String prefix) {
        Binding carrier = CARRIER.get();
        if (carrier != null) return carrier;
        Player player = actor instanceof Player p ? p : null;
        BooleanSupplier learned = () -> SeveredCapabilityProvider.get(actor)
                .map(c -> c.getBorrowedActiveSkills().stream().anyMatch(s -> s.startsWith(prefix))).orElse(false);
        if (learned.getAsBoolean()) return new Binding(actor, player, learned);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            var item = actor.getItemBySlot(slot);
            if (item.isEmpty() || !StackData.hasTag(item)) continue;
            BooleanSupplier equipped = () -> actor.getItemBySlot(slot) == item
                    && ConceptItemGrafting.getGraftedActiveSkills(item).stream().anyMatch(s -> s.startsWith(prefix));
            if (equipped.getAsBoolean()) return new Binding(actor, player, equipped);
        }
        return null;
    }

    static boolean pending(ServerLevel level, Object host) {
        Map<Object, NativeGoalRun> runs = ACTIVE.get(level);
        return runs != null && runs.containsKey(host);
    }

    static boolean busy(ServerLevel level, LivingEntity actor) {
        Binding anchor = CARRIER.get();
        return pending(level, anchor != null ? anchor.host : actor);
    }

    private final double factor = SkillDamage.current();
    private final Binding binding;
    private final LivingEntity caster;
    @Nullable private final LivingEntity target;
    private final Mob proxy;
    @Nullable private final Goal goal;
    @Nullable private final BorrowedStrike strike;
    private final UUID owner;
    private final String sourceId;
    private final Vec3 offset;
    private final long started;
    private long next;
    private boolean closed;

    private NativeGoalRun(Binding binding, LivingEntity caster, @Nullable LivingEntity target, Mob proxy,
                          @Nullable Goal goal, String id, long now, @Nullable BorrowedStrike strike) {
        this.binding = binding;
        this.caster = caster;
        this.target = target;
        this.proxy = proxy;
        this.goal = goal;
        this.strike = strike;
        owner = LivingSkillActivation.ownerOrSelf(caster);
        sourceId = id;
        offset = binding.host instanceof Entity anchor ? caster.position().subtract(anchor.position()) : Vec3.ZERO;
        started = now;
        next = now + delay();
    }

    private int delay() { return strike != null || goal.requiresUpdateEveryTick() ? 1 : 2; }

    static boolean swing(ServerLevel level, LivingEntity caster, Mob proxy, MotionClips.Clip clip,
                         String param, ResourceLocation id, Vec3 aim) {
        Binding anchor = attachment(caster, NativeGoalInheritance.KIND + "|" + param + "|");
        if (anchor == null || !anchor.attached.getAsBoolean()) return false;
        long now = level.getGameTime();
        var action = new BorrowedStrike(proxy,id,clip,caster,aim,now);
        var run = new NativeGoalRun(anchor,caster,null,proxy,null,id.toString(),now,action);
        var runs = ACTIVE.computeIfAbsent(level, k -> new HashMap<>());
        if (runs.size() >= MAX_ACTIVE || runs.putIfAbsent(anchor.host,run) != null) return false;
        try {
            action.show(level,false);
            return true;
        } catch (RuntimeException | LinkageError unavailable) {
            runs.remove(anchor.host,run);
            throw unavailable;
        }
    }

    static boolean begin(ServerLevel level, LivingEntity caster, LivingEntity target, Mob proxy,
                         Goal goal, String param, ResourceLocation id) {
        Binding anchor = attachment(caster, NativeGoalInheritance.KIND + "|" + param + "|");
        if (anchor == null || !anchor.attached.getAsBoolean() || !target.isAlive() || proxy.getTarget() != target
                || !proxy.isAlive() || !NativeGoalInheritance.valid(level, caster, target)) return false;
        NativeGoalRun run = new NativeGoalRun(anchor, caster, target, proxy, goal, id.toString(), level.getGameTime(), null);
        Map<Object, NativeGoalRun> runs = ACTIVE.computeIfAbsent(level, k -> new HashMap<>());
        return runs.size() < MAX_ACTIVE && runs.putIfAbsent(anchor.host, run) == null;
    }

    private boolean valid(ServerLevel level) {
        if (!binding.attached.getAsBoolean() || !owner.equals(LivingSkillActivation.ownerOrSelf(caster))
                || !proxy.isAlive() || strike == null && proxy.getTarget() != target || proxy.isAddedToLevel()) return false;
        if (binding.host instanceof Entity anchor && anchor != caster) {
            if (anchor.level() != level || !anchor.isAlive() || anchor.isRemoved()) return false;
            caster.setPos(anchor.position().add(offset));
        }
        if (binding.actor != null && (binding.actor.level() != level || !binding.actor.isAlive()
                || binding.actor.isRemoved() || binding.actor.isSpectator())) return false;
        return level.isLoaded(caster.blockPosition()) && caster.level() == level && caster.isAlive()
                && !caster.isRemoved() && !caster.isSpectator()
                && (strike != null || level.isLoaded(target.blockPosition()) && NativeGoalInheritance.valid(level, caster, target))
                && !WorldConceptHandler.isInsideActiveTimeStop(level, caster)
                && !SeveredCapabilityProvider.get(caster).map(c -> c.getTimeFreezeTicks() > 0).orElse(false);
    }

    private void advance(ServerLevel level, long now) {
        if (closed) return;
        if (now < started || now - started > MAX_TICKS || !valid(level)) {
            close(level, now - started > MAX_TICKS ? "未命中" : "已中断");
            return;
        }
        if (now < next) return;
        if (strike != null) {
            next = now + 1;
            if (!strike.advance(level,(int)(now - started))) close(level, null);
            return;
        }
        proxy.moveTo(caster.getX(), caster.getY(), caster.getZ(), caster.getYRot(), caster.getXRot());
        proxy.setYHeadRot(caster.getYHeadRot());
        proxy.tickCount = (int)(now - started);
        if (!goal.canContinueToUse() || proxy.getTarget() != target) {
            close(level, "已收招");
            return;
        }
        float before = target.getHealth() + target.getAbsorptionAmount();
        var effects = target.getActiveEffects().stream().map(MobEffectInstance::new).toList();
        goal.tick();
        if (NativeGoalInheritance.changed(target, before, effects)) {
            close(level, "命中");
            RuleEcho.cast(level, caster, NativeGoalInheritance.KIND, sourceId,
                    target.getEyePosition().subtract(caster.getEyePosition()).normalize());
            return;
        }
        next = now + delay();
        if ((now - started) % 10 == 0) {
            double angle = (now - started) * .17;
            Vec3 point = caster.getEyePosition().add(.55 * Math.cos(angle), -.22, .55 * Math.sin(angle));
            ConceptSight.particles(level, ParticleTypes.ENCHANT, point.x, point.y, point.z, 3, .08, .08, .08, .09);
            if ((now - started) % 30 == 0) message(level, "蓄势中 · 请保持近距离和视线");
        }
    }

    private void message(ServerLevel level, String status) {
        if (binding.actor instanceof ServerPlayer sp && sp.isAlive() && sp.level() == level && !sp.isRemoved()) {
            ConceptSight.tell(sp, Component.literal(proxy.getType().getDescription().getString() + " · " + status)
                    .withStyle(ChatFormatting.AQUA), true);
        }
    }

    private void close(ServerLevel level, @Nullable String status) {
        if (closed) return;
        closed = true;
        Map<Object, NativeGoalRun> runs = ACTIVE.get(level);
        if (runs != null) {
            runs.remove(binding.host, this);
            if (runs.isEmpty()) ACTIVE.remove(level);
        }
        try {
            if (strike != null) strike.show(level,true);
            else goal.stop();
        } catch (RuntimeException | LinkageError ignored) {
        } finally {
            if (!proxy.isAddedToLevel()) proxy.discard();
        }
        if (status != null) message(level, status);
    }

    @SubscribeEvent
    public static void tick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var runs = ACTIVE.get(level);
        if (runs == null) return;
        for (NativeGoalRun run : List.copyOf(runs.values())) {
            DynamicModBehaviorSniffer.beginConceptKnifeCast();
            try (var cast = new SkillDamage(run.caster, run.factor)) {
                run.advance(level, level.getGameTime());
            } catch (RuntimeException | LinkageError incompatible) {
                run.close(level, "已中断");
                AboveTheMemeMod.LOGGER.debug("Native action interrupted for {}", run.sourceId, incompatible);
            } finally {
                DynamicModBehaviorSniffer.endConceptKnifeCast();
            }
        }
    }

    private static void leave(Entity entity) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        var runs = ACTIVE.get(level);
        if (runs == null) return;
        for (NativeGoalRun run : List.copyOf(runs.values())) {
            if (entity == run.binding.host || entity == run.binding.actor || entity == run.target) run.close(level, null);
        }
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) { leave(event.getEntity()); }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { leave(event.getEntity()); }

    private static void clear(ServerLevel level) {
        var runs = ACTIVE.remove(level);
        if (runs != null) for (NativeGoalRun run : runs.values()) run.close(level, null);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) clear(level);
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        for (var level : List.copyOf(ACTIVE.keySet())) {
            if (level.getServer() == event.getServer()) clear(level);
        }
    }
}
