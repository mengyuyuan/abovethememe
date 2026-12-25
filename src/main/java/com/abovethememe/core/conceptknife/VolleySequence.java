package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.TreeSet;

/** Only emissions within one verified held-use countdown share a timeline. */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class VolleySequence {
    static final int MAX_TICKS = 120;
    private static final int MAX_ACTIVE = 128;
    private static final Map<ServerLevel, Map<Object, VolleySequence>> RUNS = new IdentityHashMap<>();

    private final double factor = SkillDamage.current();
    private final NativeGoalRun.Binding binding;
    private final LivingEntity caster;
    private final LivingEntity target;
    private final String param;
    private final SkillChannels.Mode mode;
    private final long start;
    private final Vec3 offset;
    private final Vec3 initialLook;
    private final TreeSet<Integer> delays;

    private VolleySequence(NativeGoalRun.Binding binding, LivingEntity caster, @Nullable LivingEntity target,
                           String param, Vec3 initialLook, TreeSet<Integer> delays, SkillChannels.Mode mode) {
        this.mode=mode;
        this.binding = binding;
        this.caster = caster;
        this.target = target;
        this.param = param;
        this.initialLook = initialLook;
        this.start = caster.level().getGameTime();
        this.offset = binding.host() instanceof Entity host ? caster.position().subtract(host.position()) : Vec3.ZERO;
        this.delays = delays;
    }

    static boolean cast(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target, String param,
                        Vec3 eye, Vec3 look, ListTag settings, SkillChannels.Mode mode) {
        TreeSet<Integer> delays = new TreeSet<>();
        for (int i = 0; i < settings.size(); i++) {
            int delay = settings.getCompound(i).getInt("after");
            if (delay < 0 || delay > MAX_TICKS) return false;
            if (delay > 0) delays.add(delay);
        }
        if (delays.isEmpty()) return KnifeCombatMemory.fireWave(level, caster, target, param, eye, look, 0,mode);
        String prefix=switch(mode) {
            case BOTH -> "";
            case EFFECT -> SkillChannels.EFFECT+"|";
            case CUES, SOUND, PARTICLES -> SkillChannels.FORM+"|";
        };
        String skill=prefix+KnifeCombatMemory.VOLLEY+(prefix.isEmpty()?"|":"/")+param+"|";
        NativeGoalRun.Binding binding = NativeGoalRun.attachment(caster,skill);
        // Direct invocations (e.g. a brush imprint) are bound to the living caster.
        if (binding == null) binding = new NativeGoalRun.Binding(caster, caster instanceof Player p ? p : null, () -> true);
        Map<Object, VolleySequence> runs = RUNS.computeIfAbsent(level, k -> new HashMap<>());
        if (runs.size() >= MAX_ACTIVE || runs.containsKey(binding.host()) || !binding.attached().getAsBoolean()) return false;
        VolleySequence sequence = new VolleySequence(binding, caster, target, param, look, delays,mode);
        runs.put(binding.host(), sequence);
        boolean emitted = false;
        try {
            emitted = KnifeCombatMemory.fireWave(level, caster, target, param, eye, look, 0,mode);
            return emitted;
        } finally {
            if (!emitted) runs.remove(binding.host(), sequence);
        }
    }

    private boolean step(ServerLevel level) {
        if (!binding.attached().getAsBoolean() || caster.level() != level || !caster.isAlive()
                || caster.isRemoved() || caster.isSpectator() || (target != null && (target.level() != level
                || !target.isAlive() || target.isRemoved() || target.isSpectator() || caster.isAlliedTo(target)))
                || WorldConceptHandler.isInsideActiveTimeStop(level, caster)
                || SeveredCapabilityProvider.get(caster).map(cap -> cap.getTimeFreezeTicks() > 0).orElse(false)) return false;
        Player player = binding.actor();
        if (player != null && (player.level() != level || !player.isAlive() || player.isSpectator())) {
            return false;
        }
        if (binding.host() instanceof Entity host && host != caster) {
            if (host.level() != level || !host.isAlive() || host.isRemoved()) return false;
            caster.setPos(host.position().add(offset));
        }
        if (!level.isLoaded(caster.blockPosition())) return false;
        long elapsed = level.getGameTime() - start;
        if (elapsed < 0 || elapsed > MAX_TICKS || delays.isEmpty()) return false;
        if (elapsed < delays.first()) return true;
        // Never catch up many missed waves in the same server tick.
        int next = delays.pollFirst();
        if (elapsed != next) return false;
        if (target != null && (caster.distanceToSqr(target) > 48 * 48 || !caster.hasLineOfSight(target))) return false;
        Vec3 look = binding.host() == caster ? caster.getLookAngle() : initialLook;
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
        try (var cast = new SkillDamage(caster, factor)) {
            return KnifeCombatMemory.fireWave(level, caster, target, param, caster.getEyePosition(), look, next,mode)
                    && !delays.isEmpty();
        } finally {
            DynamicModBehaviorSniffer.endConceptKnifeCast();
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        Map<Object, VolleySequence> runs = RUNS.get(level);
        if (runs == null || runs.isEmpty()) return;
        for (var seq : new ArrayList<>(runs.values())) {
            if (runs.get(seq.binding.host()) != seq) continue;
            boolean keep = false;
            try {
                keep = seq.step(level);
            } catch (RuntimeException | LinkageError e) {
                AboveTheMemeMod.LOGGER.debug("Ceased a timed volley", e);
            } finally {
                if (!keep) runs.remove(seq.binding.host(), seq);
            }
        }
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var runs = RUNS.get(level);
        if (runs == null || runs.isEmpty()) return;
        Entity who = event.getEntity();
        runs.values().removeIf(s -> s.binding.host() == who || s.binding.actor() == who || s.caster == who || s.target == who);
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) RUNS.remove(level);
    }

    @SubscribeEvent public static void stop(ServerStoppedEvent event) { RUNS.clear(); }
}
