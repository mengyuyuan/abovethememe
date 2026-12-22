package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.StorySubtitlePacket;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.abovethememe.world.AuthorRealityWorldData;
import com.abovethememe.world.AuthorManuscriptWorldData.SpeciesRule;
import com.mojang.datafixers.util.Pair;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Stage 3 Director: executes compiled StoryBeats on server ticks, persists cross-beat pronoun subjects,
 * manages temporary ink bridges (30s expire) & timed invulnerability, broadcasts StorySubtitlePacket,
 * and bridges natural-language decrees into all World Codex engines.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class StoryDirectorScheduler {

    private static class RunningStory {
        final WeakReference<ServerPlayer> actorRef;
        final UUID actorUuid;
        final ResourceKey<Level> dim;
        final List<StoryScriptCompiler.StoryBeat> beats;
        int cursor = 0;
        UUID reviewedTarget;
        int remainingTensionBudget;
        long nextBeatTick;
        final List<UUID> lastSubjects = new ArrayList<>();

        final UUID walker;

        RunningStory(@Nullable ServerPlayer actor, ServerLevel level, @Nullable UUID walker,
                     List<StoryScriptCompiler.StoryBeat> beats, long startTick) {
            this.actorRef = new WeakReference<>(actor);
            this.actorUuid = actor == null ? walker : actor.getUUID();
            this.dim = level.dimension();
            this.walker = walker;
            this.beats = beats;
            this.nextBeatTick = startTick;
        }
    }

    private record TempInkBlock(ResourceKey<Level> dim, BlockPos pos, long expireTick) {}

    private static final List<RunningStory> STORIES = new CopyOnWriteArrayList<>();
    private static final List<TempInkBlock> TEMP_INK_BLOCKS = new CopyOnWriteArrayList<>();
    private static final Map<UUID, ServerPlayer> ACTOR_KEEPALIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> TEMP_INVUL_EXPIRY = new ConcurrentHashMap<>();

    private StoryDirectorScheduler() {
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clearAllStories();
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            UUID uid = sp.getUUID();
            StoryProof.forget(sp);
            ACTOR_KEEPALIVE.remove(uid);
            STORIES.removeIf(story -> story.actorUuid.equals(uid));
            clearTempInvuln(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            clearTempInvuln(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            clearTempInvuln(sp);
        }
    }

    private static void clearTempInvuln(ServerPlayer sp) {
        if (TEMP_INVUL_EXPIRY.remove(sp.getUUID()) != null && !sp.isCreative() && !sp.isSpectator()) {
            sp.getAbilities().invulnerable = false;
            sp.onUpdateAbilities();
        }
    }

    public static void clearAllStories() {
        STORIES.clear();
        TEMP_INK_BLOCKS.clear();
        ACTOR_KEEPALIVE.clear();
        TEMP_INVUL_EXPIRY.clear();
    }

    private static boolean billsOnSuccess(StoryScriptCompiler.StoryBeat beat) {
        return beat.actions().size() == 1 && switch (beat.actions().get(0).kind()) {
            case REPLAY_BRUSH_SKILL, REPLAY_BRUSH_EFFECTS, WRITE_REGISTRY_EFFECT, MOD_SPAWN_RULE -> true;
            default -> false;
        };
    }

    public static void enqueueStory(ServerPlayer actor, String script) {
        enqueueReviewed(actor, script, null);
    }

    static void enqueueReviewed(ServerPlayer actor, String script, UUID confirmed) {
        if (actor == null || script == null || script.isBlank() || actor.level().isClientSide) {
            return;
        }
        enqueue(actor, actor.serverLevel(), null, script, confirmed);
    }

    static void enqueueFootstep(ServerLevel level, @Nullable UUID owner, LivingEntity walker, String outcome) {
        if (outcome.isBlank()) return;
        ServerPlayer actor = walker instanceof ServerPlayer p ? p
                : owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
        enqueue(actor, level, walker.getUUID(), outcome, null);
    }

    private static void enqueue(@Nullable ServerPlayer actor, ServerLevel level, @Nullable UUID walker,
                                String script, @Nullable UUID confirmed) {
        MinecraftServer server = level.getServer();
        if (!RealityLogRewriter.hasPermission(server, actor)) {
            return;
        }
        if (script.trim().startsWith(AuthoredLaws.RECALL)) return;
        if (DawnClause.read(script) != null) {
            if (actor != null) actor.displayClientMessage(Component.literal("请在手稿校对页圈定钟和院界，再确认落笔"), true);
            return;
        }
        List<StoryScriptCompiler.StoryBeat> beats = StoryScriptCompiler.compile(script);
        if (beats.isEmpty()) {
            return;
        }
        // Registry-backed actions can fail at runtime when a mod is missing, a cast is on cooldown
        // or the target rejects the status. Only successful operations cost narrative tension.
        int immediate = (int) beats.stream().filter(b -> b.understood() && !billsOnSuccess(b)).count();
        int cost = actor == null || actor.isCreative() ? 0 : Math.min(24, immediate * 4);
        if (cost > 0 && !RealityLogRewriter.consumeTension(actor, cost)) {
            return;
        }
        if (actor != null) ACTOR_KEEPALIVE.put(actor.getUUID(), actor);
        ServerLevel ow = server.overworld();
        long now = ow != null ? ow.getGameTime() : level.getGameTime();
        RunningStory story = new RunningStory(actor, level, walker, beats, now);
        story.reviewedTarget = confirmed;
        story.remainingTensionBudget = Math.max(0, 24 - cost);
        STORIES.add(story);
        advanceStoryIfDue(server, story, now);
    }

    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server == null || server.overworld() == null) {
            return;
        }
        InkArchive.tick(server);
        DawnBook.tick(server);
        tickAll(server, server.overworld().getGameTime());
    }

    public static void tickStoriesForTest(MinecraftServer server, int ticksToAdvance) {
        ServerLevel ow = server.overworld();
        long base = ow != null ? ow.getGameTime() : 0L;
        for (int i = 1; i <= ticksToAdvance; i++) {
            tickAll(server, base + i);
        }
    }

    private static void tickAll(MinecraftServer server, long now) {
        if (!STORIES.isEmpty()) {
            Iterator<RunningStory> it = STORIES.iterator();
            while (it.hasNext()) {
                RunningStory st = it.next();
                advanceStoryIfDue(server, st, now);
                if (st.cursor >= st.beats.size()) {
                    STORIES.remove(st);
                    boolean stillActive = false;
                    for (RunningStory rem : STORIES) {
                        if (st.actorUuid.equals(rem.actorUuid)) {
                            stillActive = true;
                            break;
                        }
                    }
                    if (!stillActive) {
                        ACTOR_KEEPALIVE.remove(st.actorUuid);
                    }
                }
            }
        }
        if (!TEMP_INK_BLOCKS.isEmpty()) {
            boolean expiredAny = false;
            for (TempInkBlock tb : TEMP_INK_BLOCKS) {
                if (now >= tb.expireTick()) {
                    ServerLevel sl = server.getLevel(tb.dim());
                    if (sl != null && sl.getBlockState(tb.pos()).is(Blocks.TINTED_GLASS)) {
                        sl.setBlock(tb.pos(), Blocks.AIR.defaultBlockState(), 3);
                        sl.sendParticles(ParticleTypes.SQUID_INK, tb.pos().getX() + 0.5, tb.pos().getY() + 0.5, tb.pos().getZ() + 0.5,
                                4, 0.2, 0.2, 0.2, 0.01);
                    }
                    expiredAny = true;
                }
            }
            if (expiredAny) {
                TEMP_INK_BLOCKS.removeIf(tb -> now >= tb.expireTick());
            }
        }
        if (!TEMP_INVUL_EXPIRY.isEmpty()) {
            Iterator<Map.Entry<UUID, Long>> invIt = TEMP_INVUL_EXPIRY.entrySet().iterator();
            while (invIt.hasNext()) {
                var e = invIt.next();
                if (now >= e.getValue()) {
                    ServerPlayer sp = server.getPlayerList().getPlayer(e.getKey());
                    if (sp != null && !sp.isCreative() && !sp.isSpectator()) {
                        sp.getAbilities().invulnerable = false;
                        sp.onUpdateAbilities();
                    }
                    invIt.remove();
                }
            }
        }
    }

    private static void advanceStoryIfDue(MinecraftServer server, RunningStory st, long now) {
        while (st.cursor < st.beats.size() && now >= st.nextBeatTick) {
            StoryScriptCompiler.StoryBeat beat = st.beats.get(st.cursor);
            ServerPlayer actor = resolveActor(server, st);
            ServerLevel level = server.getLevel(st.dim);
            if (st.walker == null ? actor == null : level == null) {
                st.cursor = st.beats.size();
                return;
            }
            if (level == null) level = actor.serverLevel();
            try {
                executeBeat(level, actor, st, beat, now);
            } catch (Throwable t) {
                AboveTheMemeMod.LOGGER.error("Failed executing story beat '{}'", beat.clause(), t);
            }
            st.cursor++;
            if (st.cursor < st.beats.size()) {
                st.nextBeatTick = now + Math.max(1, st.beats.get(st.cursor).delayTicksFromPrev());
            }
        }
    }

    @Nullable
    private static ServerPlayer resolveActor(MinecraftServer server, RunningStory st) {
        ServerPlayer sp = server.getPlayerList().getPlayer(st.actorUuid);
        if (sp != null) return sp;
        sp = st.actorRef.get();
        if (sp != null && (sp instanceof FakePlayer || sp.isAlive())) return sp;
        return ACTOR_KEEPALIVE.get(st.actorUuid);
    }

    private static void executeBeat(ServerLevel level, @Nullable ServerPlayer actor, RunningStory st,
                                    StoryScriptCompiler.StoryBeat beat, long now) {
        boolean adaptive = billsOnSuccess(beat);
        if (adaptive && (actor == null || level != actor.level() || !BrushImprint.allowed(actor)
                || !RealityLogRewriter.canSpendTension(actor))) return;
        List<LivingEntity> targets;
        LivingEntity focus = actor;
        if (st.walker != null) {
            // Never re-aim from the writer, even on a delayed beat or after a target disappears.
            UUID id = beat.subject() == StoryScriptCompiler.SubjectSelector.LAST_SUBJECT && !st.lastSubjects.isEmpty()
                    ? st.lastSubjects.get(0) : st.walker;
            if (!(level.getEntity(id) instanceof LivingEntity walker) || !walker.isAlive()) return;
            targets = List.of(walker);
            focus = walker;
        } else if (st.reviewedTarget != null && StoryProof.targeted(beat)
                && beat.subject() == StoryScriptCompiler.SubjectSelector.AIMED_OR_NEAREST) {
            if (!(level.getEntity(st.reviewedTarget) instanceof LivingEntity target)
                    || !BrushImprint.validTarget(actor, target)) return;
            targets = List.of(target);
        } else if (adaptive && beat.subject() == StoryScriptCompiler.SubjectSelector.NEARBY_HOSTILES) {
            targets = level.getEntitiesOfClass(LivingEntity.class, actor.getBoundingBox().inflate(18.0),
                            entity -> entity.isAlive() && AuthorWorldLawManager.isHostileEntity(entity)
                                    && !NativeMobMechanicEngine.isAlliedTo(entity, actor))
                    .stream().sorted(Comparator.comparingDouble(entity -> actor.distanceToSqr(entity))).limit(12).toList();
        } else {
            targets = resolveSubjects(level, actor, st, beat.subject());
        }
        if (beat.subject() == StoryScriptCompiler.SubjectSelector.LAST_SUBJECT && targets.isEmpty()) return;
        List<UUID> updatedSubjects = new ArrayList<>();

        for (StoryScriptCompiler.StoryAction action : beat.actions()) {
            if (st.walker != null && !(focus instanceof ServerPlayer) && !BlockFootsteps.canRunWithoutPlayer(action.kind())
                    && (actor == null || beat.subject() != StoryScriptCompiler.SubjectSelector.SELF)) continue;
            switch (action.kind()) {
                case SET_WEATHER -> {
                    if ("THUNDER".equals(action.paramA())) {
                        level.setWeatherParameters(0, 6000, true, true);
                        level.setRainLevel(1.0f);
                        level.setThunderLevel(1.0f);
                    } else if ("RAIN".equals(action.paramA())) {
                        level.setWeatherParameters(0, 6000, true, false);
                        level.setRainLevel(1.0f);
                        level.setThunderLevel(0.0f);
                    } else {
                        level.setWeatherParameters(6000, 0, false, false);
                        level.setRainLevel(0.0f);
                        level.setThunderLevel(0.0f);
                    }
                }
                case SET_TIME -> {
                    try {
                        long t = Long.parseLong(action.paramA());
                        long baseDay = (level.getDayTime() / 24000L) * 24000L;
                        level.setDayTime(baseDay + t);
                    } catch (NumberFormatException ignored) {
                    }
                }
                case SUMMON_LIGHTNING -> {
                    int n = Math.max(1, Math.min(16, action.intParam()));
                    for (int i = 0; i < n; i++) {
                        LivingEntity lt = !targets.isEmpty() ? targets.get(i % targets.size()) : null;
                        Vec3 strikePos = lt != null ? lt.position()
                                : actor.position().add(actor.getLookAngle().scale(6.0 + i * 1.2));
                        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                        if (bolt != null) {
                            bolt.moveTo(strikePos.x, strikePos.y, strikePos.z);
                            if (actor != null) bolt.setCause(actor);
                            level.addFreshEntity(bolt);
                        }
                    }
                }
                case MORPH_ENTITY -> {
                    EntityType<?> newType = StoryDictionary.resolveEntityType(action.paramA());
                    ResourceLocation newKey = newType != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(newType) : null;
                    if (newType != null && newKey != null) {
                        for (LivingEntity old : targets) {
                            if (old instanceof ServerPlayer tp) {
                                if ((tp == actor && st.walker == null) || tp.isSpectator()) continue;
                                SeveredCapabilityProvider.get(tp).ifPresent(cap -> {
                                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE, ISeveredCapability.PERMANENT_DURATION);
                                    cap.setBorrowedDisguiseEntityId(newKey.toString());
                                    cap.setBorrowedDisguiseNbt(new CompoundTag());
                                    SeveredCapabilityProvider.syncToPersistentData(tp, cap);
                                    ConceptKnifeDispatcher.syncSever(tp);
                                });
                                updatedSubjects.add(tp.getUUID());
                                level.sendParticles(ParticleTypes.SQUID_INK, tp.getX(), tp.getY() + 0.8, tp.getZ(), 20, 0.4, 0.5, 0.4, 0.06);
                                continue;
                            }
                            Vec3 p = old.position();
                            float yaw = old.getYRot();
                            old.discard();
                            AuthorWorldLawManager.withAuthorSpawning(() -> {
                                Entity spawned = newType.create(level);
                                if (spawned instanceof LivingEntity le) {
                                    le.moveTo(p.x, p.y, p.z, yaw, 0.0f);
                                    level.addFreshEntity(le);
                                    updatedSubjects.add(le.getUUID());
                                    level.sendParticles(ParticleTypes.SQUID_INK, p.x, p.y + 0.8, p.z, 20, 0.4, 0.5, 0.4, 0.06);
                                }
                            });
                        }
                    }
                }
                case SUMMON_ENTITY -> {
                    EntityType<?> spawnType = StoryDictionary.resolveEntityType(action.paramA());
                    if (spawnType != null) {
                        int n = Math.max(1, Math.min(8, action.intParam()));
                        LivingEntity origin = focus;
                        Vec3 front = st.walker == null ? actor.position().add(actor.getLookAngle().scale(3.0)) : origin.position();
                        for (int i = 0; i < n; i++) {
                            double ox = (i - (n - 1) * 0.5) * 1.4;
                            AuthorWorldLawManager.withAuthorSpawning(() -> {
                                Entity e = spawnType.create(level);
                                if (e instanceof LivingEntity le) {
                                    le.moveTo(front.x + ox, origin.getY(), front.z, origin.getYRot() + 180.0f, 0.0f);
                                    if (actor != null && action.boolParam() && le instanceof Mob mob) {
                                        mob.getPersistentData().putUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER, actor.getUUID());
                                        mob.getPersistentData().putLong(NativeMobMechanicEngine.TAG_ALLIED_EXPIRE, now + 3600L);
                                        mob.setCustomName(Component.literal("✦ [墨卫·" + le.getType().getDescription().getString() + "]")
                                                .withStyle(ChatFormatting.DARK_RED));
                                        mob.setCustomNameVisible(true);
                                    }
                                    level.addFreshEntity(le);
                                    updatedSubjects.add(le.getUUID());
                                    level.sendParticles(ParticleTypes.SQUID_INK, le.getX(), le.getY() + 0.8, le.getZ(), 18, 0.35, 0.45, 0.35, 0.05);
                                }
                            });
                        }
                    }
                }
                case MAKE_FRAGILE -> {
                    for (LivingEntity le : targets) {
                        if ((le == actor && st.walker == null) || !ConceptKnifeDispatcher.canPlayerConceptAttack(actor, le)) continue;
                        SeveredCapabilityProvider.get(le).ifPresent(cap -> {
                            cap.addSeveredTrait(ISeveredCapability.TRAIT_DAMAGE_CAP);
                            SeveredCapabilityProvider.syncToPersistentData(le, cap);
                            ConceptKnifeDispatcher.syncSever(le);
                        });
                        le.removeAllEffects();
                        le.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 1));
                        le.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0));
                        var armor = le.getAttribute(Attributes.ARMOR);
                        if (armor != null) armor.setBaseValue(0.0);
                        level.sendParticles(ParticleTypes.SQUID_INK, le.getX(), le.getY() + 0.8, le.getZ(), 12, 0.3, 0.4, 0.3, 0.04);
                    }
                }
                case TIME_FREEZE -> {
                    for (LivingEntity le : targets) {
                        if ((le == actor && st.walker == null) || !ConceptKnifeDispatcher.canPlayerConceptAttack(actor, le)) continue;
                        SeveredCapabilityProvider.get(le).ifPresent(cap -> {
                            cap.extendTimeFreeze(Math.max(40, action.intParam()));
                            SeveredCapabilityProvider.syncToPersistentData(le, cap);
                            ConceptKnifeDispatcher.syncSever(le);
                        });
                        level.sendParticles(ParticleTypes.ENCHANT, le.getX(), le.getY() + 0.8, le.getZ(), 16, 0.35, 0.5, 0.35, 0.05);
                    }
                }
                case PACIFY_SLEEP -> {
                    for (LivingEntity le : targets) {
                        if (le instanceof Mob mob) {
                            mob.setTarget(null);
                            mob.setLastHurtByMob(null);
                            mob.getNavigation().stop();
                            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 160, 4));
                        } else if (le instanceof ServerPlayer tp && (tp != actor || st.walker != null) && !tp.isSpectator()) {
                            tp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 160, 4));
                            tp.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 160, 1));
                            tp.setDeltaMovement(0.0, 0.0, 0.0);
                            tp.hurtMarked = true;
                        }
                    }
                }
                case FULL_HEAL -> {
                    List<LivingEntity> healTargets = st.walker == null && (beat.subject() == StoryScriptCompiler.SubjectSelector.SELF || targets.isEmpty())
                            ? List.of(actor) : targets;
                    for (LivingEntity le : healTargets) {
                        le.setHealth(le.getMaxHealth());
                        if (le instanceof Player p) p.getFoodData().eat(20, 1.0f);
                        le.getActiveEffects().stream()
                                .filter(eff -> !eff.getEffect().value().isBeneficial())
                                .map(MobEffectInstance::getEffect)
                                .toList()
                                .forEach(le::removeEffect);
                        level.sendParticles(ParticleTypes.HEART, le.getX(), le.getY() + 1.2, le.getZ(), 10, 0.3, 0.3, 0.3, 0.05);
                    }
                }
                case LEVITATE_LAUNCH -> {
                    for (LivingEntity le : targets) {
                        if (!ConceptKnifeDispatcher.canPlayerConceptAttack(actor, le)) continue;
                        if ("SLAM".equals(action.paramA())) {
                            le.setDeltaMovement(0.0, -1.4, 0.0);
                            le.hurtMarked = true;
                        } else if (!VoidPrisonManager.isImprisoned(le.getUUID())) {
                            le.teleportTo(le.getX(), le.getY() + Math.min(14.0, action.intParam()), le.getZ());
                            le.setDeltaMovement(0.0, 0.35, 0.0);
                            le.hurtMarked = true;
                        }
                    }
                }
                case NARRATIVE_KILL -> {
                    for (LivingEntity le : targets) {
                        if ((le == actor && st.walker == null) || !ConceptKnifeDispatcher.canPlayerConceptAttack(actor, le)) continue;
                        RealityLogRewriter.forceSetHealthOrKill(level, le, actor, 0.0f);
                    }
                }
                case BUILD_WALL -> {
                    Block blk = StoryDictionary.resolveBlock(action.paramA());
                    if (blk == null || blk == Blocks.BEDROCK) blk = Blocks.STONE_BRICKS;
                    int budget = ServerConfig.AUTHOR_BRUSH_MAX_STORY_BLOCKS_PER_BEAT.get();
                    Direction facing = actor.getDirection();
                    Direction right = facing.getClockWise();
                    BlockPos base = actor.blockPosition().relative(facing, 4);
                    BlockState state = blk.defaultBlockState();
                    int placed = 0;
                    for (int s = -4; s <= 4 && placed < budget; s++) {
                        for (int y = 0; y < 4 && placed < budget; y++) {
                            BlockPos p = base.relative(right, s).above(y);
                            if (level.getBlockState(p).canBeReplaced()) {
                                level.setBlock(p, state, 3);
                                placed++;
                            }
                        }
                    }
                }
                case BUILD_INK_BRIDGE -> {
                    Direction facing = actor.getDirection();
                    Direction right = facing.getClockWise();
                    BlockPos start = actor.blockPosition().below();
                    int len = Math.max(4, Math.min(20, action.intParam()));
                    int budget = ServerConfig.AUTHOR_BRUSH_MAX_STORY_BLOCKS_PER_BEAT.get();
                    int placed = 0;
                    for (int d = 1; d <= len && placed < budget; d++) {
                        for (int w = -1; w <= 1 && placed < budget; w++) {
                            BlockPos p = start.relative(facing, d).relative(right, w);
                            if (level.getBlockState(p).canBeReplaced()) {
                                level.setBlock(p, Blocks.TINTED_GLASS.defaultBlockState(), 3);
                                TEMP_INK_BLOCKS.add(new TempInkBlock(level.dimension(), p.immutable(), now + 600L));
                                placed++;
                            }
                        }
                    }
                }
                case TRANSFORM_BLOCKS -> {
                    Block fromB = "*".equals(action.paramA()) ? null : StoryDictionary.resolveBlock(action.paramA());
                    Block toB = StoryDictionary.resolveBlock(action.paramB());
                    if (toB != null && toB != Blocks.BEDROCK) {
                        int r = Math.max(2, Math.min(8, action.intParam()));
                        int budget = ServerConfig.AUTHOR_BRUSH_MAX_STORY_BLOCKS_PER_BEAT.get();
                        BlockPos c = actor.blockPosition().relative(actor.getDirection(), 3);
                        BlockState toSt = toB.defaultBlockState();
                        int changed = 0;
                        for (int dx = -r; dx <= r && changed < budget; dx++) {
                            for (int dy = -2; dy <= 3 && changed < budget; dy++) {
                                for (int dz = -r; dz <= r && changed < budget; dz++) {
                                    BlockPos p = c.offset(dx, dy, dz);
                                    BlockState cur = level.getBlockState(p);
                                    if (!cur.isAir() && cur.getBlock() != Blocks.BEDROCK && (fromB == null || cur.is(fromB))) {
                                        level.setBlock(p, toSt, 3);
                                        changed++;
                                    }
                                }
                            }
                        }
                    }
                }
                case SPAWN_TREASURE_CHEST -> {
                    BlockPos chestPos = actor.blockPosition().relative(actor.getDirection(), 3);
                    if (!level.getBlockState(chestPos).canBeReplaced()) {
                        chestPos = chestPos.above();
                    }
                    level.setBlock(chestPos, Blocks.CHEST.defaultBlockState()
                            .setValue(ChestBlock.FACING, actor.getDirection().getOpposite()), 3);
                    BlockEntity be = level.getBlockEntity(chestPos);
                    if (be instanceof ChestBlockEntity chest) {
                        populateStoryChest(chest, action.paramA());
                    }
                    level.sendParticles(ParticleTypes.HAPPY_VILLAGER, chestPos.getX() + 0.5, chestPos.getY() + 0.8, chestPos.getZ() + 0.5,
                            12, 0.3, 0.3, 0.3, 0.05);
                }
                case TELEPORT -> {
                    if ("COORDS".equals(action.paramA())) {
                        String[] xyz = action.paramB().split(",");
                        if (xyz.length == 3) {
                            try {
                                double x = Double.parseDouble(xyz[0].trim()) + 0.5;
                                double y = Double.parseDouble(xyz[1].trim());
                                double z = Double.parseDouble(xyz[2].trim()) + 0.5;
                                if (Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)) {
                                    double cx = Math.max(-29_999_984.0, Math.min(29_999_984.0, x));
                                    double cy = Math.max(level.getMinBuildHeight() - 32.0,
                                            Math.min(level.getMaxBuildHeight() + 128.0, y));
                                    double cz = Math.max(-29_999_984.0, Math.min(29_999_984.0, z));
                                    ModNetwork.safeTeleport(actor, level, cx, cy, cz, actor.getYRot(), actor.getXRot());
                                }
                            } catch (NumberFormatException ignored) {
                            }
                        }
                    } else if (!VoidPrisonManager.isImprisoned(actor.getUUID())) {
                        ServerLevel destLevel = level.getServer().getLevel(actor.getRespawnDimension());
                        if (destLevel == null) destLevel = level.getServer().overworld();
                        BlockPos respawn = actor.getRespawnPosition();
                        if (respawn == null) respawn = destLevel.getSharedSpawnPos();
                        ModNetwork.safeTeleport(actor, destLevel, respawn.getX() + 0.5, respawn.getY() + 0.2, respawn.getZ() + 0.5,
                                actor.getYRot(), actor.getXRot());
                        actor.hurtMarked = true;
                    }
                }
                case CREATE_REALITY_ZONE -> RealityZoneManager.createZone(level, actor, action.paramA(), beat.clause());
                case REPLAY_BRUSH_SKILL -> {
                    if (!BrushImprint.replay(actor, false)) return;
                }
                case REPLAY_BRUSH_EFFECTS, WRITE_REGISTRY_EFFECT -> {
                    if (!BrushImprint.applyStory(actor, targets, action)) return;
                    for (LivingEntity target : targets) updatedSubjects.add(target.getUUID());
                }
                case ANOMALY_RULE -> {
                    com.abovethememe.core.anomaly.AnomalyRules.write(actor,action.paramA(),action.boolParam());
                }
                case MOD_SPAWN_RULE -> {
                    String namespace = action.paramA();
                    boolean blocked = AuthorRealityWorldData.get(level.getServer()).isSpawnNamespaceBlocked(namespace);
                    if (!action.boolParam() && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.keySet().stream()
                            .noneMatch(key -> namespace.equals(key.getNamespace()))) {
                        actor.displayClientMessage(Component.literal("未找到该模组的生物注册项，生成规则未变更 · " + namespace)
                                .withStyle(ChatFormatting.YELLOW), true);
                        return;
                    }
                    if (blocked != action.boolParam()) {
                        actor.displayClientMessage(Component.literal(namespace + " 的生成规则已是该状态。")
                                .withStyle(ChatFormatting.GRAY), true);
                        return;
                    }
                    // applyWorldLawEdit charges its own world-law cost once.
                    if (!RealityLogRewriter.applyWorldLawEdit(level.getServer(), actor, "mod_spawn:" + namespace,
                            Boolean.toString(action.boolParam()))) return;
                    WorldCodexFileSync.markDirty();
                    actor.displayClientMessage(Component.literal(namespace + (action.boolParam() ? " 已恢复生成" : " 已禁止生成"))
                            .withStyle(ChatFormatting.GOLD), true);
                }
                case SET_WORLD_LAW -> {
                    RealityLogRewriter.applyWorldLawEdit(level.getServer(), actor, action.paramA(), action.paramB());
                    WorldCodexFileSync.markDirty();
                }
                case GIVE_ITEM -> {
                    for (ServerPlayer spTarget : resolvePlayerBeatTargets(actor, targets, beat.subject())) {
                        executeGiveItem(level, spTarget, action);
                    }
                }
                case RAIN_ITEMS -> executeRainItems(level, actor, action);
                case ENCHANT_OR_ANNOTATE_ITEM -> executeEnchantOrAnnotate(level, actor, action);
                case APPLY_BUFF -> {
                    if (st.walker != null) executeApplyBuff(focus, action);
                    else for (ServerPlayer spTarget : resolvePlayerBeatTargets(actor, targets, beat.subject())) {
                        executeApplyBuff(spTarget, action);
                    }
                }
                case TOGGLE_FLIGHT -> {
                    for (ServerPlayer spTarget : resolvePlayerBeatTargets(actor, targets, beat.subject())) {
                        spTarget.getAbilities().mayfly = action.boolParam();
                        if (action.boolParam()) {
                            spTarget.getAbilities().flying = true;
                        } else if (!spTarget.isCreative() && !spTarget.isSpectator()) {
                            spTarget.getAbilities().flying = false;
                        }
                        spTarget.onUpdateAbilities();
                        if (spTarget == actor || com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(spTarget)) {
                            spTarget.displayClientMessage(Component.literal(action.boolParam() ? "✦ [言出法随] 已赐予苍穹飞行权限！" : "✦ [言出法随] 已收回飞行权限")
                                    .withStyle(ChatFormatting.AQUA), true);
                        }
                    }
                }
                case SET_INVULNERABLE -> {
                    for (ServerPlayer spTarget : resolvePlayerBeatTargets(actor, targets, beat.subject())) {
                        spTarget.getAbilities().invulnerable = action.boolParam();
                        spTarget.onUpdateAbilities();
                        if (action.boolParam()) {
                            TEMP_INVUL_EXPIRY.put(spTarget.getUUID(), now + Math.max(10, action.intParam()) * 20L);
                            if (spTarget == actor || com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(spTarget)) {
                                spTarget.displayClientMessage(Component.literal("✦ [言出法随] 不灭无敌护佑已开启 (" + action.intParam() + "秒)！")
                                        .withStyle(ChatFormatting.GOLD), true);
                            }
                        } else {
                            TEMP_INVUL_EXPIRY.remove(spTarget.getUUID());
                        }
                    }
                }
                case GIVE_XP -> {
                    for (ServerPlayer spTarget : resolvePlayerBeatTargets(actor, targets, beat.subject())) {
                        spTarget.giveExperienceLevels(action.intParam());
                        level.playSound(null, spTarget.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.1f);
                    }
                }
                case EXPLOSION -> {
                    Vec3 p = st.walker != null ? focus.position() : actor.position().add(actor.getLookAngle().scale(6.0));
                    float power = Math.max(2.0f, Math.min(9.0f, action.intParam() / 10.0f));
                    boolean destroy = !"SAFE".equals(action.paramA());
                    level.explode(actor, p.x, p.y + 0.5, p.z, power,
                            destroy ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
                }
                case ELEMENTAL_STORM -> executeElementalStorm(level, actor, st.walker == null ? null : focus.position(), action);
                case SET_ENTITY_HP -> {
                    float hp = Float.parseFloat(action.paramA());
                    for (LivingEntity le : targets) {
                        if ((le == actor && st.walker == null) || !ConceptKnifeDispatcher.canPlayerConceptAttack(actor, le)) continue;
                        SceneBody.makeRoom(le, hp);
                        RealityLogRewriter.forceSetHealthOrKill(level, le, actor, hp);
                    }
                }
                case EXCAVATE_AREA -> executeExcavate(level, actor, action);
                case BUILD_STRUCTURE -> executeBuildStructure(level, actor, action);
                case TELEPORT_DIMENSION -> executeTeleportDimension(level.getServer(), actor, action.paramA());
                case TELEPORT_STRUCTURE -> executeTeleportStructure(level, actor, action.paramA(), action.paramB());
                case BLINK_FORWARD -> executeBlinkForward(level, actor, action.intParam());
                case SET_SPECIES_RULE_NL -> executeSpeciesRuleNl(level.getServer(), actor, action);
                case ADD_CAUSALITY_NL -> executeCausalityNl(level.getServer(), actor, beat.clause(), action);
                case ADD_ECONOMY_NL -> executeEconomyNl(level.getServer(), actor, beat.clause(), action);
                case REWRITE_VILLAGER_TRADE -> executeRewriteVillagerTrade(level, actor, targets, action);
                case SET_GAMERULE_NL -> {
                    AuthoredLaws.apply(level.getServer(), actor, "gamerule:" + action.paramA(), action.paramB());
                    WorldCodexFileSync.markDirty();
                    actor.displayClientMessage(Component.literal("✦ [言出法随] GameRule " + action.paramA() + " = " + action.paramB())
                            .withStyle(ChatFormatting.GREEN), true);
                }
                case ROLLBACK_TERRAIN -> {
                    var res = AuthorRollbackManager.undoRegion(level, actor.blockPosition(), action.intParam(), 300, null);
                    actor.displayClientMessage(Component.literal("✦ [时光倒流] 复原 " + res.blocksRestored() + " 个方块、复活 " + res.entitiesRevived() + " 个单位")
                            .withStyle(ChatFormatting.GOLD), true);
                }
                case NARRATION_ONLY -> {
                }
            }
        }

        if (adaptive && beat.actions().get(0).kind() != StoryScriptCompiler.ActionKind.MOD_SPAWN_RULE
                && st.remainingTensionBudget > 0) {
            int cost = Math.min(4, st.remainingTensionBudget);
            RealityLogRewriter.consumeTension(actor, cost);
            st.remainingTensionBudget -= cost;
        }

        if (!updatedSubjects.isEmpty()) {
            st.lastSubjects.clear();
            st.lastSubjects.addAll(updatedSubjects);
        } else if (st.lastSubjects.isEmpty() && !targets.isEmpty()) {
            for (LivingEntity le : targets) {
                st.lastSubjects.add(le.getUUID());
            }
        }

        RealityLogLedger.appendEntry(
                RealityLogEntry.Category.STORY,
                beat.clause() + " -> " + beat.previewSummary(),
                false,
                level.dimension().location().toString(),
                focus.blockPosition(),
                List.of(focus.getUUID()),
                new CompoundTag()
        );

        Vec3 fxPos = st.walker == null ? actor.position().add(actor.getLookAngle().scale(2.5)).add(0, 1.1, 0)
                : focus.position().add(0, focus.getBbHeight() * 0.6, 0);
        level.sendParticles(ParticleTypes.SQUID_INK, fxPos.x, fxPos.y, fxPos.z, 12, 0.4, 0.3, 0.4, 0.04);
        level.playSound(null, focus.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.7f, 1.25f);
        StorySubtitlePacket subPkt = new StorySubtitlePacket(
                beat.clause(), 50,
                fxPos.x, fxPos.y, fxPos.z,
                (float) focus.getLookAngle().x, (float) focus.getLookAngle().y, (float) focus.getLookAngle().z,
                true
        );
        for (ServerPlayer sp : level.players()) {
            if (!(sp instanceof FakePlayer) && sp.distanceToSqr(focus) <= 32.0 * 32.0) {
                ModNetwork.sendToPlayer(sp, subPkt);
            }
        }
    }

    private static void giveStack(ServerPlayer actor, ItemStack stack) {
        if (stack.isEmpty()) return;
        int remain = stack.getCount();
        int maxS = Math.max(1, stack.getMaxStackSize());
        while (remain > 0) {
            int take = Math.min(maxS, remain);
            ItemStack part = stack.copy();
            part.setCount(take);
            if (!actor.getInventory().add(part) && !part.isEmpty()) {
                actor.drop(part, false);
            }
            remain -= take;
        }
    }

    private static void executeGiveItem(ServerLevel level, ServerPlayer actor, StoryScriptCompiler.StoryAction action) {
        switch (action.paramA()) {
            case "SET_GOD" -> {
                ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
                StackData.enchant(sword, Enchantments.SHARPNESS, 5);
                StackData.enchant(sword, Enchantments.LOOTING, 3);
                StackData.enchant(sword, Enchantments.UNBREAKING, 3);
                StackData.enchant(sword, Enchantments.MENDING, 1);
                ItemStack pick = new ItemStack(Items.NETHERITE_PICKAXE);
                StackData.enchant(pick, Enchantments.EFFICIENCY, 5);
                StackData.enchant(pick, Enchantments.FORTUNE, 3);
                StackData.enchant(pick, Enchantments.UNBREAKING, 3);
                StackData.enchant(pick, Enchantments.MENDING, 1);
                giveStack(actor, sword);
                giveStack(actor, pick);
                for (Item piece : List.of(Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS)) {
                    ItemStack armor = new ItemStack(piece);
                    StackData.enchant(armor, Enchantments.PROTECTION, 4);
                    StackData.enchant(armor, Enchantments.UNBREAKING, 3);
                    StackData.enchant(armor, Enchantments.MENDING, 1);
                    giveStack(actor, armor);
                }
                giveStack(actor, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 8));
                giveStack(actor, new ItemStack(Items.ELYTRA, 1));
            }
            case "SET_NETHERITE" -> {
                for (Item it : List.of(Items.NETHERITE_SWORD, Items.NETHERITE_PICKAXE, Items.NETHERITE_HELMET,
                        Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS, Items.TOTEM_OF_UNDYING)) {
                    giveStack(actor, new ItemStack(it));
                }
            }
            case "SET_DIAMOND" -> {
                for (Item it : List.of(Items.DIAMOND_SWORD, Items.DIAMOND_PICKAXE, Items.DIAMOND_HELMET,
                        Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS)) {
                    giveStack(actor, new ItemStack(it));
                }
            }
            default -> {
                Item item = StoryDictionary.resolveItem(action.paramA());
                if (item != null && item != Items.AIR) {
                    giveStack(actor, new ItemStack(item, Math.max(1, action.intParam())));
                }
            }
        }
        level.playSound(null, actor.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.8f, 1.2f);
    }

    private static void executeRainItems(ServerLevel level, ServerPlayer actor, StoryScriptCompiler.StoryAction action) {
        int count = Math.max(6, Math.min(48, action.intParam()));
        Vec3 center = actor.position().add(actor.getLookAngle().scale(6.0));
        var rnd = level.getRandom();
        for (int i = 0; i < count; i++) {
            double rx = center.x + (rnd.nextDouble() - 0.5) * 14.0;
            double ry = actor.getY() + 10.0 + rnd.nextDouble() * 6.0;
            double rz = center.z + (rnd.nextDouble() - 0.5) * 14.0;
            switch (action.paramA()) {
                case "FIREBALL" -> {
                    LargeFireball fb = new LargeFireball(level, actor, new Vec3(0.0, -0.8, 0.0), 2);
                    fb.setPos(rx, ry, rz);
                    level.addFreshEntity(fb);
                }
                case "TNT" -> {
                    PrimedTnt tnt = new PrimedTnt(level, rx, ry, rz, actor);
                    tnt.setFuse(35 + rnd.nextInt(25));
                    level.addFreshEntity(tnt);
                }
                case "ARROW" -> {
                    Arrow arrow = new Arrow(level, rx, ry, rz,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW),null);
                    arrow.setOwner(actor);
                    arrow.setDeltaMovement((rnd.nextDouble() - 0.5) * 0.1, -1.6, (rnd.nextDouble() - 0.5) * 0.1);
                    level.addFreshEntity(arrow);
                }
                default -> {
                    Item item = StoryDictionary.resolveItem(action.paramA());
                    if (item != null && item != Items.AIR) {
                        ItemEntity ie = new ItemEntity(level, rx, ry, rz, new ItemStack(item, 1));
                        ie.setDeltaMovement((rnd.nextDouble() - 0.5) * 0.15, -0.3, (rnd.nextDouble() - 0.5) * 0.15);
                        level.addFreshEntity(ie);
                    }
                }
            }
        }
    }

    private static void executeEnchantOrAnnotate(ServerLevel level, ServerPlayer actor, StoryScriptCompiler.StoryAction action) {
        InteractionHand hand = actor.getMainHandItem().getItem() instanceof AuthorBrushItem
                ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack stack = actor.getItemInHand(hand);
        if (stack.isEmpty() || stack.getItem() instanceof AuthorBrushItem) {
            actor.displayClientMessage(Component.literal("⚠ 请先在副手持有武器/工具/防具再施展天道附魔！").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (!action.paramA().isBlank()) {
            CompoundTag tag = StackData.getOrCreateTag(stack);
            ListTag list = tag.getList("Enchantments", 10);
            for (String pair : action.paramA().split(";")) {
                String[] kv = pair.split("=", 2);
                if (kv.length != 2) continue;
                ResourceLocation rl = ResourceLocation.tryParse(kv[0]);
                Enchantment ench = rl != null ? Port.enchantments().get(rl) : null;
                int lvl = 1;
                try {
                    lvl = Math.max(1, Math.min(255, Integer.parseInt(kv[1])));
                } catch (NumberFormatException ignored) {
                }
                if (ench != null) {
                    String eid = String.valueOf(Port.enchantments().getKey(ench));
                    list.removeIf(nbt -> nbt instanceof CompoundTag ct && eid.equals(ct.getString("id")));
                    CompoundTag entry = new CompoundTag();
                    entry.putString("id", eid);
                    entry.putShort("lvl", (short) lvl);
                    list.add(entry);
                }
            }
            tag.put("Enchantments", list);
        }
        if (action.intParam() != 0) {
            AuthorAnnotationManager.applyExtendedAnnotation(stack, action.paramB(), null, null);
        }
        level.playSound(null, actor.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0f, 1.15f);
        actor.displayClientMessage(Component.literal("✦ [言出法随] 已对「" + stack.getHoverName().getString() + "」加冕天道附魔与朱批！")
                .withStyle(ChatFormatting.GOLD), true);
    }

    private static void executeApplyBuff(LivingEntity actor, StoryScriptCompiler.StoryAction action) {
        ResourceLocation rl = ResourceLocation.tryParse(action.paramA());
        MobEffect effect = rl != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(rl) : null;
        if (effect != null) {
            int amp = Math.max(0, Math.min(19, action.intParam() - 1));
            actor.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(effect), 2400, amp, false, true));
        }
    }

    private static void executeElementalStorm(ServerLevel level, @Nullable ServerPlayer actor, @Nullable Vec3 site, StoryScriptCompiler.StoryAction action) {
        Vec3 focus = site != null ? site : actor.position().add(actor.getLookAngle().scale(6.0));
        AABB box = new AABB(focus.x - 12, focus.y - 6, focus.z - 12, focus.x + 12, focus.y + 8, focus.z + 12);
        List<LivingEntity> areaTargets = level.getEntitiesOfClass(LivingEntity.class, box);
        for (LivingEntity le : areaTargets) {
            if (le == actor || !ConceptKnifeDispatcher.canPlayerConceptAttack(actor, le)) continue;
            switch (action.paramA()) {
                case "VORTEX" -> {
                    Vec3 pull = focus.subtract(le.position()).normalize().scale(1.3);
                    le.setDeltaMovement(pull.x, 0.35, pull.z);
                    le.hurtMarked = true;
                    ModMechanicSeverHandler.executeConceptBypassHit(
                            le, level.damageSources().magic(), 8.0f,
                            () -> le.hurt(level.damageSources().magic(), 8.0f), true);
                    level.sendParticles(ParticleTypes.PORTAL, le.getX(), le.getY() + 0.8, le.getZ(), 12, 0.3, 0.4, 0.3, 0.08);
                }
                case "ICE" -> {
                    SeveredCapabilityProvider.get(le).ifPresent(cap -> {
                        cap.extendTimeFreeze(140);
                        SeveredCapabilityProvider.syncToPersistentData(le, cap);
                        ConceptKnifeDispatcher.syncSever(le);
                    });
                    le.setTicksFrozen(260);
                    le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 160, 5));
                    level.sendParticles(ParticleTypes.SNOWFLAKE, le.getX(), le.getY() + 0.8, le.getZ(), 14, 0.3, 0.4, 0.3, 0.04);
                }
                case "FIRE" -> {
                    le.igniteForSeconds(12);
                    ModMechanicSeverHandler.executeConceptBypassHit(
                            le, level.damageSources().inFire(), 12.0f,
                            () -> le.hurt(level.damageSources().inFire(), 12.0f), true);
                    level.sendParticles(ParticleTypes.FLAME, le.getX(), le.getY() + 0.8, le.getZ(), 16, 0.35, 0.5, 0.35, 0.05);
                }
            }
        }
    }

    private static void executeExcavate(ServerLevel level, ServerPlayer actor, StoryScriptCompiler.StoryAction action) {
        int r = Math.max(4, Math.min(12, action.intParam()));
        int budget = ServerConfig.AUTHOR_BRUSH_MAX_STORY_BLOCKS_PER_BEAT.get() * 2;
        int changed = 0;
        if ("TUNNEL".equals(action.paramA())) {
            Direction f = actor.getDirection();
            Direction right = f.getClockWise();
            BlockPos start = actor.blockPosition();
            for (int d = 1; d <= r && changed < budget; d++) {
                for (int s = -1; s <= 1 && changed < budget; s++) {
                    for (int y = 0; y <= 2 && changed < budget; y++) {
                        BlockPos p = start.relative(f, d).relative(right, s).above(y);
                        if (level.getBlockState(p).getBlock() != Blocks.BEDROCK && !level.getBlockState(p).isAir()) {
                            level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                            changed++;
                        }
                    }
                }
            }
        } else if ("DRAIN_LIQUID".equals(action.paramA())) {
            BlockPos c = actor.blockPosition();
            for (int dx = -r; dx <= r && changed < budget; dx++) {
                for (int dy = -4; dy <= 4 && changed < budget; dy++) {
                    for (int dz = -r; dz <= r && changed < budget; dz++) {
                        BlockPos p = c.offset(dx, dy, dz);
                        if (!level.getFluidState(p).isEmpty()) {
                            level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                            changed++;
                        }
                    }
                }
            }
        } else { // FLAT
            BlockPos c = actor.blockPosition().relative(actor.getDirection(), 3);
            int baseY = actor.blockPosition().getY();
            for (int dx = -r; dx <= r && changed < budget; dx++) {
                for (int dy = 0; dy <= 6 && changed < budget; dy++) {
                    for (int dz = -r; dz <= r && changed < budget; dz++) {
                        BlockPos p = new BlockPos(c.getX() + dx, baseY + dy, c.getZ() + dz);
                        BlockState st = level.getBlockState(p);
                        if (!st.isAir() && st.getBlock() != Blocks.BEDROCK) {
                            level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                            changed++;
                        }
                    }
                }
            }
        }
    }

    private static void executeBuildStructure(ServerLevel level, ServerPlayer actor, StoryScriptCompiler.StoryAction action) {
        Block mat = StoryDictionary.resolveBlock(action.paramB());
        if (mat == null || mat == Blocks.BEDROCK) mat = Blocks.OAK_PLANKS;
        BlockState wallSt = mat.defaultBlockState();
        BlockPos center = actor.blockPosition().relative(actor.getDirection(), 4);
        int budget = ServerConfig.AUTHOR_BRUSH_MAX_STORY_BLOCKS_PER_BEAT.get() * 2;
        int placed = 0;
        switch (action.paramA()) {
            case "HOUSE", "FORTRESS" -> {
                for (int dx = -2; dx <= 2 && placed < budget; dx++) {
                    for (int dz = -2; dz <= 2 && placed < budget; dz++) {
                        level.setBlock(center.offset(dx, -1, dz), wallSt, 3);
                        level.setBlock(center.offset(dx, 3, dz), wallSt, 3);
                        placed += 2;
                        for (int dy = 0; dy <= 2 && placed < budget; dy++) {
                            boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                            boolean door = dx == 0 && dz == -2 && (dy == 0 || dy == 1);
                            BlockPos p = center.offset(dx, dy, dz);
                            if (edge && !door) {
                                level.setBlock(p, (dy == 1 && (dx == 0 || dz == 0)) ? Blocks.GLASS.defaultBlockState() : wallSt, 3);
                            } else {
                                level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                            }
                            placed++;
                        }
                    }
                }
                level.setBlock(center.offset(0, 0, 0), Blocks.TORCH.defaultBlockState(), 3);
            }
            case "DOME" -> {
                int rad = 4;
                for (int dx = -rad; dx <= rad && placed < budget; dx++) {
                    for (int dy = 0; dy <= rad && placed < budget; dy++) {
                        for (int dz = -rad; dz <= rad && placed < budget; dz++) {
                            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                            if (dist >= rad - 0.65 && dist <= rad + 0.55) {
                                BlockPos p = actor.blockPosition().offset(dx, dy, dz);
                                if (level.getBlockState(p).canBeReplaced()) {
                                    level.setBlock(p, wallSt, 3);
                                    placed++;
                                }
                            }
                        }
                    }
                }
            }
            case "NETHER_PORTAL" -> {
                Direction right = actor.getDirection().getClockWise();
                for (int s = -1; s <= 2; s++) {
                    for (int y = 0; y <= 4; y++) {
                        boolean frame = s == -1 || s == 2 || y == 0 || y == 4;
                        if (frame) {
                            BlockPos p = center.relative(right, s).above(y);
                            level.setBlock(p, Blocks.OBSIDIAN.defaultBlockState(), 3);
                        }
                    }
                }
                for (int s = 0; s <= 1; s++) {
                    for (int y = 1; y <= 3; y++) {
                        BlockPos p = center.relative(right, s).above(y);
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
                level.setBlock(center.relative(right, 1).above(1), Blocks.FIRE.defaultBlockState(), 3);
            }
        }
    }

    private static void executeTeleportDimension(MinecraftServer server, ServerPlayer actor, String dimId) {
        ResourceKey<Level> targetKey = switch (dimId) {
            case "minecraft:the_nether" -> Level.NETHER;
            case "minecraft:the_end" -> Level.END;
            default -> Level.OVERWORLD;
        };
        ServerLevel dest = server.getLevel(targetKey);
        if (dest == null) return;
        double x = actor.getX();
        double z = actor.getZ();
        if (targetKey == Level.NETHER && actor.serverLevel().dimension() == Level.OVERWORLD) {
            x /= 8.0;
            z /= 8.0;
        } else if (targetKey == Level.OVERWORLD && actor.serverLevel().dimension() == Level.NETHER) {
            x *= 8.0;
            z *= 8.0;
        } else if (targetKey == Level.END) {
            x = 0.5;
            z = 0.5;
        }
        int ix = (int) Math.floor(x);
        int iz = (int) Math.floor(z);
        dest.getChunk(ix >> 4, iz >> 4);
        int sy = targetKey == Level.NETHER ? 72 : Math.max(64, dest.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ix, iz));
        if (targetKey == Level.NETHER) {
            for (int y = 96; y >= 36; y--) {
                BlockPos feet = new BlockPos(ix, y, iz);
                if (dest.getBlockState(feet.below()).isSolidRender(dest, feet.below())
                        && dest.getBlockState(feet).isAir() && dest.getBlockState(feet.above()).isAir()) {
                    sy = y;
                    break;
                }
            }
            // Guarantee safe obsidian standing pad if Nether gap
            BlockPos stand = new BlockPos(ix, sy - 1, iz);
            if (!dest.getBlockState(stand).isSolidRender(dest, stand)) {
                dest.setBlock(stand, Blocks.OBSIDIAN.defaultBlockState(), 3);
                dest.setBlock(stand.above(), Blocks.AIR.defaultBlockState(), 3);
                dest.setBlock(stand.above(2), Blocks.AIR.defaultBlockState(), 3);
            }
        }
        ModNetwork.safeTeleport(actor, dest, x, sy, z, actor.getYRot(), actor.getXRot());
        actor.displayClientMessage(Component.literal("✦ [跨界传送] 已抵达维度 " + dimId)
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    private static void executeTeleportStructure(ServerLevel level, ServerPlayer actor, String key, String label) {
        HolderSet<Structure> set = resolveStructureHolderSet(level, key);
        if (set == null) {
            actor.displayClientMessage(Component.literal("⚠ 当前维度无法解析结构：" + label).withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        Pair<BlockPos, Holder<Structure>> pair = level.getChunkSource().getGenerator()
                .findNearestMapStructure(level, set, actor.blockPosition(), 100, false);
        if (pair == null) {
            actor.displayClientMessage(Component.literal("⚠ 附近未能定位到「" + label + "」（可能位于其他维度）")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        BlockPos target = pair.getFirst();
        level.getChunk(target.getX() >> 4, target.getZ() >> 4);
        int y = Math.max(level.getMinBuildHeight() + 4,
                level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, target.getX(), target.getZ()));
        if (level.dimension() == Level.NETHER) y = 68;
        ModNetwork.safeTeleport(actor, level, target.getX() + 0.5, y + 0.2, target.getZ() + 0.5, actor.getYRot(), actor.getXRot());
        actor.displayClientMessage(Component.literal(
                String.format(Locale.ROOT, "✦ [空间跃迁] 已抵达最近「%s」(%d, %d, %d)", label, target.getX(), y, target.getZ()))
                .withStyle(ChatFormatting.GOLD), true);
    }

    @Nullable
    private static HolderSet<Structure> resolveStructureHolderSet(ServerLevel level, String key) {
        var reg = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        return switch (key) {
            case "village" -> reg.getTag(StructureTags.VILLAGE).<HolderSet<Structure>>map(s -> s).orElse(null);
            case "mineshaft" -> reg.getTag(StructureTags.MINESHAFT).<HolderSet<Structure>>map(s -> s).orElse(null);
            case "shipwreck" -> reg.getTag(StructureTags.SHIPWRECK).<HolderSet<Structure>>map(s -> s).orElse(null);
            case "stronghold" -> reg.getHolder(BuiltinStructures.STRONGHOLD).map(HolderSet::direct).orElse(null);
            case "ancient_city" -> reg.getHolder(BuiltinStructures.ANCIENT_CITY).map(HolderSet::direct).orElse(null);
            case "monument" -> reg.getHolder(BuiltinStructures.OCEAN_MONUMENT).map(HolderSet::direct).orElse(null);
            case "mansion" -> reg.getHolder(BuiltinStructures.WOODLAND_MANSION).map(HolderSet::direct).orElse(null);
            case "pillager_outpost" -> reg.getHolder(BuiltinStructures.PILLAGER_OUTPOST).map(HolderSet::direct).orElse(null);
            case "desert_pyramid" -> reg.getHolder(BuiltinStructures.DESERT_PYRAMID).map(HolderSet::direct).orElse(null);
            case "jungle_pyramid" -> reg.getHolder(BuiltinStructures.JUNGLE_TEMPLE).map(HolderSet::direct).orElse(null);
            case "swamp_hut" -> reg.getHolder(BuiltinStructures.SWAMP_HUT).map(HolderSet::direct).orElse(null);
            case "fortress" -> reg.getHolder(BuiltinStructures.FORTRESS).map(HolderSet::direct).orElse(null);
            case "bastion_remnant" -> reg.getHolder(BuiltinStructures.BASTION_REMNANT).map(HolderSet::direct).orElse(null);
            case "end_city" -> reg.getHolder(BuiltinStructures.END_CITY).map(HolderSet::direct).orElse(null);
            default -> null;
        };
    }

    private static void executeBlinkForward(ServerLevel level, ServerPlayer actor, int distance) {
        Vec3 look = actor.getLookAngle();
        Vec3 eye = actor.getEyePosition();
        Vec3 best = actor.position();
        for (int d = 2; d <= distance; d++) {
            Vec3 p = eye.add(look.scale(d));
            BlockPos bp = BlockPos.containing(p.x, p.y - 0.5, p.z);
            if (!level.getBlockState(bp).isSolidRender(level, bp)
                    && !level.getBlockState(bp.above()).isSolidRender(level, bp.above())) {
                best = new Vec3(p.x, bp.getY(), p.z);
            } else if (d > 3) {
                break;
            }
        }
        ModNetwork.safeTeleport(level == actor.serverLevel() ? actor : actor, level, best.x, best.y, best.z, actor.getYRot(), actor.getXRot());
        level.sendParticles(ParticleTypes.PORTAL, best.x, best.y + 1.0, best.z, 24, 0.3, 0.5, 0.3, 0.08);
    }

    private static void executeSpeciesRuleNl(MinecraftServer server, ServerPlayer actor, StoryScriptCompiler.StoryAction action) {
        String entityId = action.paramA();
        SpeciesRule cur = AuthorManuscriptWorldData.get(server).getSpeciesRule(entityId);
        float maxHp = cur != null ? cur.maxHpOverride() : -1.0f;
        double speed = cur != null ? cur.speedOverride() : -1.0;
        double attack = cur != null ? cur.attackOverride() : -1.0;
        String role = cur != null ? cur.role() : "DEFAULT";
        String sunBurn = cur != null ? cur.sunBurn() : "DEFAULT";
        String exp = cur != null ? cur.explosionMode() : "DEFAULT";
        String proj = cur != null ? cur.projectileOverride() : "";
        String drop = cur != null ? cur.dropOverride() : "";
        boolean blockHeal = cur != null && cur.blockHeal();

        for (String patch : action.paramB().split(";")) {
            String[] kv = patch.split("=", 2);
            if (kv.length != 2) continue;
            switch (kv[0]) {
                case "role" -> role = kv[1];
                case "sunBurn" -> sunBurn = kv[1];
                case "explosion" -> exp = kv[1];
                case "blockHeal" -> blockHeal = Boolean.parseBoolean(kv[1]);
                case "drop" -> drop = kv[1];
                case "maxHp" -> maxHp = Float.parseFloat(kv[1]);
                case "attack" -> attack = Double.parseDouble(kv[1]);
            }
        }
        SpeciesRule updated = new SpeciesRule(entityId, maxHp, speed, attack, role, sunBurn, exp, proj, drop, blockHeal);
        AuthorSpeciesRuleManager.putAndApplySpeciesRule(server, updated);
        WorldCodexFileSync.markDirty();
        com.abovethememe.network.AuthorBrushNetworkHelper.broadcastWorldFeatures(server);
        actor.displayClientMessage(Component.literal("✦ [族群改写] 已重写全服 " + entityId + " 法则（已同步宇宙法典）！")
                .withStyle(ChatFormatting.GOLD), true);
    }

    private static void executeCausalityNl(MinecraftServer server, ServerPlayer actor, String clause, StoryScriptCompiler.StoryAction action) {
        String[] trig = action.paramA().split("\\|", 2);
        String[] act = action.paramB().split("\\|", 2);
        String triggerType = trig[0];
        String filter = trig.length > 1 ? trig[1] : "*";
        String actType = act[0];
        String actParam = act.length > 1 ? act[1] : "";
        AuthorCausalityEngine.addRule(server, clause, triggerType, filter, actType, actParam);
        WorldCodexFileSync.markDirty();
        com.abovethememe.network.AuthorBrushNetworkHelper.broadcastWorldFeatures(server);
        actor.displayClientMessage(Component.literal("✦ [因果重写] 已铭刻全局因果律：" + clause)
                .withStyle(ChatFormatting.GOLD), true);
    }

    private static void executeEconomyNl(MinecraftServer server, ServerPlayer actor, String clause, StoryScriptCompiler.StoryAction action) {
        String[] lr = action.paramB().split("->", 2);
        if (lr.length != 2) return;
        String rhs = lr[1].trim();
        int lastColon = rhs.lastIndexOf(':');
        String itemSpec = rhs;
        int count = 1;
        if (lastColon > 0 && lastColon + 1 < rhs.length()) {
            String tail = rhs.substring(lastColon + 1).trim();
            if (tail.matches("\\d+")) {
                itemSpec = rhs.substring(0, lastColon).trim();
                try {
                    count = Math.max(1, Integer.parseInt(tail));
                } catch (NumberFormatException ignored) {
                    count = 1;
                }
            }
        }
        Item outItem = StoryDictionary.resolveItem(itemSpec);
        if (outItem == null || outItem == Items.AIR) return;
        count = Math.min(64, count);
        ItemStack outStack = new ItemStack(outItem, count);

        if ("RECIPE".equals(action.paramA())) {
            List<String> ings = new ArrayList<>();
            for (String p : lr[0].split("\\+")) {
                if (!p.isBlank()) ings.add(p.trim());
            }
            if (!ings.isEmpty()) {
                AuthorEconomyManager.addCustomRecipe(server, clause, action.boolParam(), ings, outStack);
                WorldCodexFileSync.markDirty();
                com.abovethememe.network.AuthorBrushNetworkHelper.broadcastWorldFeatures(server);
                actor.displayClientMessage(Component.literal("✦ [合成改写] 新配方即刻生效：" + lr[0] + " → " + outItem.getDescription().getString() + " x" + count)
                        .withStyle(ChatFormatting.GREEN), true);
            }
        } else {
            float chance = (action.intParam() > 0 && action.intParam() <= 100) ? action.intParam() / 100.0f : 1.0f;
            AuthorEconomyManager.addDropOverride(server, "BLOCK", lr[0].trim(), outStack, chance, true);
            WorldCodexFileSync.markDirty();
            com.abovethememe.network.AuthorBrushNetworkHelper.broadcastWorldFeatures(server);
            actor.displayClientMessage(Component.literal("✦ [掉落改写] 挖掘 " + lr[0] + " 必掉 " + outItem.getDescription().getString() + " x" + count)
                    .withStyle(ChatFormatting.GREEN), true);
        }
    }

    private static void executeRewriteVillagerTrade(ServerLevel level, ServerPlayer actor,
                                                    List<LivingEntity> targets, StoryScriptCompiler.StoryAction action) {
        net.minecraft.world.entity.npc.AbstractVillager villager = null;
        for (LivingEntity le : targets) {
            if (le instanceof net.minecraft.world.entity.npc.AbstractVillager av && av.isAlive()) {
                villager = av;
                break;
            }
        }
        if (villager == null) {
            var nearby = level.getEntitiesOfClass(net.minecraft.world.entity.npc.AbstractVillager.class,
                    actor.getBoundingBox().inflate(12.0), net.minecraft.world.entity.Entity::isAlive);
            nearby.sort(java.util.Comparator.comparingDouble(v -> v.distanceToSqr(actor)));
            if (!nearby.isEmpty()) {
                villager = nearby.get(0);
            }
        }
        if (villager == null) {
            actor.displayClientMessage(Component.literal("⚠ 面前 12 格内未找到可改写交易的村民")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        ItemStack costA = AuthorEconomyManager.resolveStackFromText(action.paramA());
        ItemStack result = AuthorEconomyManager.resolveStackFromText(action.paramB());
        if (!costA.isEmpty() && !result.isEmpty()) {
            AuthorEconomyManager.rewriteVillagerTrade(actor, villager, costA, ItemStack.EMPTY, result, action.boolParam());
            com.abovethememe.network.AuthorBrushNetworkHelper.broadcastWorldFeatures(level.getServer());
        }
    }

    private static List<ServerPlayer> resolvePlayerBeatTargets(ServerPlayer actor, List<LivingEntity> targets,
                                                               StoryScriptCompiler.SubjectSelector sel) {
        if (sel != StoryScriptCompiler.SubjectSelector.SELF && !targets.isEmpty()) {
            List<ServerPlayer> out = new ArrayList<>();
            for (LivingEntity le : targets) {
                if (le instanceof ServerPlayer sp && !sp.isSpectator()) {
                    out.add(sp);
                }
            }
            if (!out.isEmpty()) {
                return out;
            }
        }
        return List.of(actor);
    }

    static LivingEntity proofTarget(ServerPlayer author) {
        var list = resolveSubjects(author.serverLevel(), author, null, StoryScriptCompiler.SubjectSelector.AIMED_OR_NEAREST);
        return list.isEmpty() ? null : list.get(0);
    }

    private static List<LivingEntity> resolveSubjects(ServerLevel level, ServerPlayer actor,
                                                      RunningStory st, StoryScriptCompiler.SubjectSelector sel) {
        List<LivingEntity> out = new ArrayList<>();
        if (sel == StoryScriptCompiler.SubjectSelector.SELF) {
            out.add(actor);
            return out;
        }
        if (sel == StoryScriptCompiler.SubjectSelector.LAST_SUBJECT) {
            for (UUID uid : st.lastSubjects) {
                LivingEntity found = RealityLogRewriter.findLivingByUuids(level.getServer(), List.of(uid));
                if (found != null) out.add(found);
            }
            return out;
        }
        if (sel == StoryScriptCompiler.SubjectSelector.NEARBY_HOSTILES) {
            AABB box = actor.getBoundingBox().inflate(18.0);
            for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class, box)) {
                if (le != actor && le.isAlive()
                        && (le instanceof Enemy || le instanceof Mob
                        || (le instanceof Player tp && ConceptKnifeDispatcher.canPlayerConceptAttack(actor, tp)))) {
                    out.add(le);
                    if (out.size() >= 12) break;
                }
            }
            return out;
        }
        LivingEntity aimed = AuthorBrushItem.findAimedLiving(level, actor, 18.0);
        if (aimed != null) {
            out.add(aimed);
            return out;
        }
        LivingEntity nearest = null;
        double bestD = 12.0 * 12.0;
        for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class, actor.getBoundingBox().inflate(12.0))) {
            if (le == actor || !le.isAlive()) continue;
            double d = le.distanceToSqr(actor);
            if (d < bestD) {
                bestD = d;
                nearest = le;
            }
        }
        if (nearest != null) out.add(nearest);
        return out;
    }

    private static void populateStoryChest(ChestBlockEntity chest, String theme) {
        switch (theme) {
            case "GOLD" -> {
                chest.setItem(0, new ItemStack(Items.GOLD_INGOT, 12));
                chest.setItem(1, new ItemStack(Items.GOLDEN_APPLE, 2));
                chest.setItem(2, new ItemStack(Items.GOLD_BLOCK, 2));
            }
            case "DIAMOND" -> {
                chest.setItem(0, new ItemStack(Items.DIAMOND, 6));
                chest.setItem(1, new ItemStack(Items.EMERALD, 8));
                chest.setItem(2, new ItemStack(Items.AMETHYST_SHARD, 12));
            }
            case "WEAPON" -> {
                chest.setItem(0, new ItemStack(Items.IRON_SWORD, 1));
                chest.setItem(1, new ItemStack(Items.BOW, 1));
                chest.setItem(2, new ItemStack(Items.ARROW, 32));
                chest.setItem(3, new ItemStack(Items.SHIELD, 1));
            }
            case "FOOD" -> {
                chest.setItem(0, new ItemStack(Items.COOKED_BEEF, 16));
                chest.setItem(1, new ItemStack(Items.BREAD, 16));
                chest.setItem(2, new ItemStack(Items.APPLE, 8));
            }
            default -> {
                chest.setItem(0, new ItemStack(Items.ENDER_PEARL, 4));
                chest.setItem(1, new ItemStack(Items.EXPERIENCE_BOTTLE, 8));
                chest.setItem(2, new ItemStack(Items.BOOK, 3));
                chest.setItem(3, new ItemStack(Items.GOLD_INGOT, 5));
            }
        }
    }
}
