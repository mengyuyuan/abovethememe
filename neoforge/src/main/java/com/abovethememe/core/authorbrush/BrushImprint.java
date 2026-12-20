package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.resonance.RuleEcho;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** One server-owned study per author. No entity NBT, player identifiers or client-supplied skill specs. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class BrushImprint {
    private static final String KEY = "abovethememe:brush_imprint";
    private static final int PER_CATEGORY = 4;
    private static final int MAX_SPEC = 1024;

    private BrushImprint() {}

    private record Effect(String id, int ticks, int amplifier, boolean beneficial) {
        CompoundTag encode() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Id", id);
            tag.putInt("Ticks", ticks);
            tag.putInt("Amplifier", amplifier);
            return tag;
        }
    }

    public static boolean paperMode(ServerPlayer actor, InteractionHand hand) {
        ItemStack paper = actor.getOffhandItem();
        return hand == InteractionHand.MAIN_HAND && !actor.isShiftKeyDown()
                && actor.getMainHandItem().getItem() instanceof AuthorBrushItem
                && paper.is(Items.PAPER) && !StackData.hasTag(paper);
    }

    static void copyOnClone(Player old, Player next) {
        if (old.getPersistentData().contains(KEY, Tag.TAG_COMPOUND)) {
            next.getPersistentData().put(KEY, old.getPersistentData().getCompound(KEY).copy());
        }
    }

    static boolean allowed(ServerPlayer actor) {
        return actor.isAlive() && !actor.isSpectator() && !actor.isRemoved()
                && (actor instanceof FakePlayer || actor.serverLevel().getServer().getPlayerList().getPlayer(actor.getUUID()) == actor)
                && AuthorBrushItem.hasAuthorBrushInInventory(actor)
                && RealityLogRewriter.hasPermission(actor.getServer(), actor)
                && !VoidPrisonManager.isImprisoned(actor.getUUID());
    }

    private static void addSample(Map<String, Effect> samples, MobEffectInstance active) {
        MobEffect effect = active.getEffect().value();
        if (effect.isInstantenous() || effect.getCategory() == MobEffectCategory.NEUTRAL) return;
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect);
        if (id == null || !BrushRuleScript.validEffectId(id.toString())) return;
        int ticks = active.isInfiniteDuration() ? 1200 : Math.min(active.getDuration(), 1200);
        if (ticks < 1) return;
        Effect next = new Effect(id.toString(), ticks, Math.max(0, Math.min(4, active.getAmplifier())),
                effect.isBeneficial());
        samples.merge(next.id(), next, (a, b) -> a.amplifier() > b.amplifier()
                || (a.amplifier() == b.amplifier() && a.ticks() >= b.ticks()) ? a : b);
    }

    private static String identifySkill(LivingEntity source) {
        // Observations apply their own per-ability sever checks. A cut volley must not
        // suppress unrelated skills learned from the same species.
        String volley = DynamicModBehaviorSniffer.observedVolley(source);
        if (!volley.isEmpty() && volley.length() <= MAX_SPEC) return volley;
        String field = com.abovethememe.core.conceptknife.NativeEffectInheritance.firstSample(source);
        if (!field.isEmpty() && field.length() <= MAX_SPEC) return field;
        String cloud = com.abovethememe.core.conceptknife.VanillaAndForgeCloud.firstSample(source);
        if (!cloud.isEmpty() && cloud.length() <= MAX_SPEC) return cloud;
        String skill = NativeMobMechanicEngine.detectNativeActiveSkill(source);
        int split = skill.indexOf('|');
        if (split > 0 && skill.length() <= MAX_SPEC
                && !NativeMobMechanicEngine.hasSeveredActiveSkillPrefix(source, skill.substring(0, split))) {
            return skill;
        }
        String strike = DynamicModBehaviorSniffer.observedStrike(source);
        return strike.length() <= MAX_SPEC ? strike : "";
    }

    public static boolean study(ServerPlayer actor, LivingEntity source) {
        if (!allowed(actor) || source == actor || source.level() != actor.level() || !source.isAlive()
                || source instanceof Player || actor.distanceToSqr(source) > 32.0 * 32.0) return false;
        ResourceLocation type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(source.getType());
        if (type == null || !BrushRuleScript.validEffectId(type.toString())) return false;
        String spec = "";
        Map<String, Effect> samples = new LinkedHashMap<>();
        try {
            spec = identifySkill(source);
            for (MobEffectInstance eff : DynamicModBehaviorSniffer.observedEffects(source)) addSample(samples, eff);
        } catch (RuntimeException | LinkageError failure) {
            // A missing optional compatibility dependency must not interrupt the ordinary catalog sweep.
            AboveTheMemeMod.LOGGER.debug("No brush skill data for {}", type, failure);
        }
        for (MobEffectInstance eff : source.getActiveEffects()) addSample(samples, eff);
        if (spec.isEmpty() && samples.isEmpty()) return false;

        CompoundTag study = new CompoundTag();
        study.putString("Source", type.toString());
        study.putString("Skill", spec);
        ListTag effects = new ListTag();
        List<Effect> sorted = new ArrayList<>(samples.values());
        sorted.sort(Comparator.comparing((Effect e) -> e.id().startsWith("minecraft:"))
                .thenComparing(Comparator.comparingInt(Effect::amplifier).reversed()).thenComparing(Effect::id));
        int good = 0, bad = 0;
        for (Effect effect : sorted) {
            if (effect.beneficial()) {
                if (good == PER_CATEGORY) continue;
                good++;
            } else {
                if (bad == PER_CATEGORY) continue;
                bad++;
            }
            effects.add(effect.encode());
        }
        study.put("Effects", effects);
        actor.getPersistentData().put(KEY, study);
        RuleEcho.brush(actor.serverLevel(), source, type.toString());
        AuthorInk.mark(actor, AuthorInk.Kind.STUDY, source.getId(), good + bad, source.blockPosition());
        actor.displayClientMessage(Component.literal("✦ 收录 " + type + " · " + (spec.isEmpty() ? "状态摹本" : "已摹得招式")
                + " · 增益 " + good + " / 减益 " + bad + " ｜ 副手白纸右键复写").withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    static void appendCodex(StringBuilder out, @Nullable ServerPlayer actor, @Nullable LivingEntity inspected) {
        if (inspected != null) {
            var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(inspected.getType());
            if (type != null) {
                out.append("# 当前生物 ID  ").append(type).append('\n');
                out.append("# 族群示例  [生物] ").append(type).append(" | 禁回血=是\n");
            }
        }
        if (actor == null) return;
        CompoundTag study = actor.getPersistentData().getCompound(KEY);
        if (study.isEmpty()) {
            out.append("# 主手持笔，左键收录生物。副手放普通纸后右键，可复写最近一次成功的摹本。\n");
            return;
        }
        if (!sourcePresent(study)) {
            out.append("# 摹本来源未加载。重新安装原模组后可继续复写，也可左键收录新的生物。\n");
            return;
        }
        out.append("# 我的摹本  ").append(study.getString("Source")).append("  ·  左键重新收录可更新\n");
        if (!study.getString("Skill").isEmpty()) {
            out.append("# 言出法随  复写招式  ｜  主手持笔，副手普通纸，右键复写\n");
        }
        for (Effect e : readEffects(study)) {
            out.append("# ").append(e.beneficial() ? "增益  " : "减益  ").append(e.id()).append("  ")
                    .append(e.amplifier() + 1).append("级  ").append((e.ticks() + 19) / 20).append("秒\n");
        }
        if (!study.getList("Effects", Tag.TAG_COMPOUND).isEmpty()) {
            out.append("# 言出法随  给我复写增益，给周围敌人复写减益\n");
        }
    }

    static void appendWardExamples(StringBuilder out, @Nullable ServerPlayer actor) {
        if (actor == null) return;
        Map<String, Effect> found = new LinkedHashMap<>();
        for (MobEffectInstance active : actor.getActiveEffects()) addSample(found, active);
        for (Effect sample : readEffects(actor.getPersistentData().getCompound(KEY))) found.putIfAbsent(sample.id(), sample);
        found.values().stream().filter(e -> !e.beneficial()).limit(3).forEach(e ->
                out.append("# [因果] 驳回 ").append(e.id()).append(" | 当 玩家负面状态(")
                        .append(e.id()).append(") -> 强行驳回() | 启用=是\n"));
    }

    private static boolean sourcePresent(CompoundTag study) {
        String id = study.getString("Source");
        if (!BrushRuleScript.validEffectId(id)) return false;
        ResourceLocation source = ResourceLocation.tryParse(id);
        return source != null && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(source);
    }

    private static List<Effect> readEffects(CompoundTag study) {
        if (!sourcePresent(study)) return List.of();
        ListTag raw = study.getList("Effects", Tag.TAG_COMPOUND);
        List<Effect> result = new ArrayList<>();
        for (int i = 0; i < Math.min(raw.size(), 2 * PER_CATEGORY); i++) {
            CompoundTag tag = raw.getCompound(i);
            String id = tag.getString("Id");
            MobEffect effect = resolve(id);
            if (effect == null || effect.isInstantenous() || effect.getCategory() == MobEffectCategory.NEUTRAL) continue;
            result.add(new Effect(id, Math.max(1, Math.min(1200, tag.getInt("Ticks"))),
                    Math.max(0, Math.min(4, tag.getInt("Amplifier"))), effect.isBeneficial()));
        }
        return result;
    }

    @Nullable
    static MobEffect resolve(String id) {
        if (!BrushRuleScript.validEffectId(id)) return null;
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.containsKey(key) ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(key) : null;
    }

    private static boolean warn(ServerPlayer actor, String message) {
        actor.displayClientMessage(Component.literal(message).withStyle(ChatFormatting.YELLOW), true);
        return false;
    }

    @FunctionalInterface
    interface ImpactSink {
        void send(ServerLevel level, AuthorCalligraphyVfxPacket packet);
    }

    private static final ImpactSink NEARBY = (level, packet) -> AuthorCalligraphyManager.broadcastNearby(
            level, new Vec3(packet.x(), packet.y(), packet.z()), 48, packet.casterUuid(), packet);

    public static boolean replay(ServerPlayer actor, boolean fromPaper) {
        return replay(actor, fromPaper, NEARBY);
    }

    static boolean replay(ServerPlayer actor, boolean fromPaper, ImpactSink impacts) {
        if (!allowed(actor) || (fromPaper && !paperMode(actor, InteractionHand.MAIN_HAND))) return false;
        ServerLevel level = actor.serverLevel();
        CompoundTag study = actor.getPersistentData().getCompound(KEY);
        if (!sourcePresent(study)) {
            return warn(actor, "未找到有效摹本，请先左键收录会施展招式或带有状态的生物。");
        }
        if (actor.getPersistentData().getLong(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN) > level.getGameTime()) {
            return warn(actor, "墨迹未干，请稍后再复写。");
        }
        String spec = study.getString("Skill");
        if (spec.length() > MAX_SPEC) return false;
        if (spec.isEmpty()) {
            if (!fromPaper) return warn(actor, "当前摹本只记录了状态，可使用“复写增益”或“复写减益”。");
            List<Effect> effects = readEffects(study);
            LivingEntity aimed = AuthorBrushItem.findAimedLiving(level, actor, 24.0);
            boolean canApply = effects.stream().anyMatch(e -> e.beneficial() || (aimed != null && validTarget(actor, aimed)));
            if (!canApply) return warn(actor, "没有可用增益，请瞄准生物复写减益。");
            if (!RealityLogRewriter.canSpendTension(actor)) return false;
            Set<Integer> touched = new HashSet<>();
            for (Effect effect : effects) {
                LivingEntity recipient = effect.beneficial() ? actor : aimed;
                if (recipient != null && apply(actor, recipient, effect, false) && touched.add(recipient.getId())) {
                    announceEffect(actor, recipient, effect, false, touched.size() - 1, impacts);
                }
            }
            if (touched.isEmpty()) return warn(actor, "状态未改变，目标可能已免疫或持有更强效果。");
            RealityLogRewriter.consumeTension(actor, 8);
            actor.getPersistentData().putLong(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN, level.getGameTime() + 20L);
            AuthorInk.mark(actor, AuthorInk.Kind.REPLAY, touched.iterator().next(), touched.size(), null);
            actor.swing(InteractionHand.MAIN_HAND, true);
            return true;
        }
        if (fromPaper && !RealityLogRewriter.canSpendTension(actor)) return false;
        Vec3 look = actor.getLookAngle().normalize();
        Vec3 origin = actor.getEyePosition().add(look.scale(2.15));
        CastTrace trace = new CastTrace(actor.getUUID(), look, level.getServer().getTickCount(), impacts);
        CastTrace previous = activeCast;
        activeCast = trace;
        try {
            if (!NativeMobMechanicEngine.castSkillSpec(level, actor, spec)) {
                return warn(actor, "招式未能施展，请对准目标或重新收录。");
            }
        } catch (RuntimeException | LinkageError failure) {
            AboveTheMemeMod.LOGGER.debug("Could not replay brush skill from {}", study.getString("Source"), failure);
            return warn(actor, "该模组招式暂不可复写，请重新收录。");
        } finally {
            activeCast = previous;
        }
        if (fromPaper) RealityLogRewriter.consumeTension(actor, 8);
        AuthorInk.mark(actor, AuthorInk.Kind.REPLAY, trace.hits.isEmpty() ? -1 : trace.hits.get(0).getId(),
                trace.hits.size(), null);
        // A projectile launch or a movement skill is not a confirmed hit.
        pulse(actor, trace.hits.isEmpty() ? -1 : trace.hits.get(0).getId(), AuthorCalligraphySpell.LIGHTNING, "摹");
        if (trace.hits.isEmpty()) {
            impact(level, trace.caster, null, origin, look, "摹", impacts);
        }
        for (LivingEntity hit : trace.hits) trace.showHit(level, hit);
        trace.hits.clear();
        for (UUID shot : trace.projectiles) SHOTS.put(shot, trace);
        trace.projectiles.clear();
        if (fromPaper) actor.swing(InteractionHand.MAIN_HAND, true);
        return true;
    }

    static boolean applyStory(ServerPlayer actor, List<LivingEntity> targets, StoryScriptCompiler.StoryAction action) {
        boolean clear = false;
        List<Effect> effects;
        if (action.kind() == StoryScriptCompiler.ActionKind.REPLAY_BRUSH_EFFECTS) {
            effects = readEffects(actor.getPersistentData().getCompound(KEY)).stream()
                    .filter(effect -> effect.beneficial() == action.boolParam()).limit(PER_CATEGORY).toList();
            if (effects.isEmpty()) {
                return warn(actor, action.boolParam() ? "摹本没有可复写的增益。" : "摹本没有可复写的减益。");
            }
        } else {
            MobEffect resolved = resolve(action.paramA());
            if (resolved == null) {
                return warn(actor, "此世界未注册状态 " + action.paramA());
            }
            clear = !action.boolParam();
            effects = List.of(new Effect(action.paramA(), Integer.parseInt(action.paramB()) * 20,
                    action.intParam() - 1, resolved.isBeneficial()));
        }
        int changed = 0;
        for (LivingEntity target : targets) {
            if (changed >= 12 || !validTarget(actor, target)) continue;
            boolean touched = false;
            for (Effect effect : effects) {
                if (!apply(actor, target, effect, clear)) continue;
                if (!touched) announceEffect(actor, target, effect, clear, changed, NEARBY);
                touched = true;
            }
            if (touched) changed++;
        }
        if (changed == 0) return warn(actor, "没有状态改变，请检查目标、免疫规则及已有状态。");
        actor.displayClientMessage(Component.literal("✦ " + (clear ? "涤去" : "写入") + "状态 · " + changed + " 个目标")
                .withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    static boolean validTarget(ServerPlayer actor, LivingEntity target) {
        return actor.level() == target.level() && actor.distanceToSqr(target) <= 32 * 32
                && ConceptKnifeDispatcher.canPlayerConceptAttack(actor, target)
                && (actor == target || !(target instanceof Player other)
                || (actor.serverLevel().getServer().isPvpAllowed() && actor.canHarmPlayer(other) && !other.isCreative()));
    }

    private static boolean apply(ServerPlayer actor, LivingEntity target, Effect effect, boolean clear) {
        MobEffect registered = resolve(effect.id());
        if (registered == null || !validTarget(actor, target)) return false;
        try {
            if (clear) return target.removeEffect(com.abovethememe.port.Port.effect(registered));
            return target.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(registered), registered.isInstantenous() ? 1 : effect.ticks(),
                    effect.amplifier(), false, true), actor);
        } catch (RuntimeException | LinkageError failure) {
            AboveTheMemeMod.LOGGER.debug("Brush could not apply status {}", effect.id(), failure);
            return false;
        }
    }

    private static void announceEffect(ServerPlayer actor, LivingEntity target, Effect effect, boolean clear, int index,
                                       ImpactSink impacts) {
        String word = clear ? "涤" : effect.beneficial() ? "赋" : "印";
        if (index == 0) pulse(actor, target.getId(), glyphSpell(word), word);
        if (index < 4) RuleEcho.brush(actor.serverLevel(), target, effect.id());
        Vec3 center = target.getBoundingBox().getCenter();
        Vec3 direction = target == actor ? actor.getLookAngle() : center.subtract(actor.getEyePosition());
        impact(actor.serverLevel(), actor.getUUID(), target, center, direction.normalize(), word, impacts);
    }

    static void wardImpact(ServerPlayer player, boolean granted) {
        impact(player.serverLevel(), player.getUUID(), player, player.getBoundingBox().getCenter(),
                player.getLookAngle().normalize(), granted ? "赋" : "涤", NEARBY);
    }

    private static AuthorCalligraphySpell glyphSpell(String word) {
        return switch (word) {
            case "摹" -> AuthorCalligraphySpell.LIGHTNING;
            case "赋" -> AuthorCalligraphySpell.LIFE;
            case "印" -> AuthorCalligraphySpell.IMPRISON;
            default -> AuthorCalligraphySpell.WATER;
        };
    }

    private static void impact(ServerLevel level, UUID caster, @Nullable LivingEntity target, Vec3 center, Vec3 look,
                               String word, ImpactSink impacts) {
        if (target != null && target.level() != level) return;
        int ticks = "涤".equals(word) ? 22 : "印".equals(word) ? 24 : 26;
        impacts.send(level,
                new AuthorCalligraphyVfxPacket(AuthorCalligraphyVfxPacket.PHASE_IMPRINT_IMPACT, glyphSpell(word).ordinal(),
                        caster, target == null ? -1 : target.getId(), center.x, center.y, center.z,
                        (float) look.x, (float) look.y, (float) look.z, ticks, level.random.nextLong(), word));
    }

    // Server thread only. Never keep loaded entities or levels in the delayed impact index.
    @Nullable private static CastTrace activeCast;
    private static final Map<UUID, CastTrace> SHOTS = new HashMap<>();
    private static final int SHOT_LIFETIME = 200;

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        activeCast = null;
        SHOTS.clear();
    }

    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (SHOTS.isEmpty()) return;
        int now = event.getServer().getTickCount();
        if (now % 20 == 0) expireShots(now);
    }

    static void expireShots(int now) {
        SHOTS.values().removeIf(trace -> trace.expired(now));
    }

    private static final class CastTrace {
        final UUID caster;
        final Vec3 look;
        final int started;
        final ImpactSink impacts;
        final List<LivingEntity> hits = new ArrayList<>();
        final Set<Integer> shown = new HashSet<>();
        final List<UUID> projectiles = new ArrayList<>();

        CastTrace(UUID caster, Vec3 look, int started, ImpactSink impacts) {
            this.caster = caster;
            this.look = look;
            this.started = started;
            this.impacts = impacts;
        }

        boolean expired(int now) {
            return now - started >= SHOT_LIFETIME;
        }

        void showHit(ServerLevel level, LivingEntity target) {
            if (shown.size() < 8 && shown.add(target.getId())) {
                impact(level, caster, target, target.getBoundingBox().getCenter(), look, "摹", impacts);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onReplayProjectile(EntityJoinLevelEvent event) {
        CastTrace trace = activeCast;
        if (trace == null || !(event.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || !(event.getEntity() instanceof Projectile shot) || trace.projectiles.size() >= 16
                || !(shot.getOwner() instanceof ServerPlayer owner) || !owner.getUUID().equals(trace.caster)) return;
        trace.projectiles.add(shot.getUUID());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onReplayDamage(LivingDamageEvent.Pre event) {
        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        CastTrace trace = activeCast;
        if (trace == null && SHOTS.isEmpty()) return;
        if (!(event.getNewDamage() > 0) || !(event.getSource().getEntity() instanceof ServerPlayer actor)
                || actor == target) return;
        if (trace != null && trace.caster.equals(actor.getUUID())) {
            if (trace.hits.size() < 8 && !trace.hits.contains(target)) trace.hits.add(target);
        } else if (event.getSource().getDirectEntity() instanceof Projectile shot) {
            CastTrace fired = SHOTS.get(shot.getUUID());
            if (fired != null && !fired.expired(level.getServer().getTickCount())
                    && fired.caster.equals(actor.getUUID())) fired.showHit(level, target);
        }
    }

    private static void pulse(ServerPlayer actor, int targetId, AuthorCalligraphySpell spell, String word) {
        ServerLevel level = actor.serverLevel();
        Vec3 look = actor.getLookAngle().normalize();
        Vec3 origin = actor.getEyePosition().add(look.scale(2.15));
        AuthorCalligraphyManager.broadcastNearby(level, actor.position(), 48, actor.getUUID(),
                new AuthorCalligraphyVfxPacket(AuthorCalligraphyVfxPacket.PHASE_WRITING, spell.ordinal(),
                        actor.getUUID(), targetId, origin.x, origin.y, origin.z,
                        (float) look.x, (float) look.y, (float) look.z, 18, level.random.nextLong(), "@raw:" + word));
        level.playSound(null, actor.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.65f, 1.12f);
    }
}
