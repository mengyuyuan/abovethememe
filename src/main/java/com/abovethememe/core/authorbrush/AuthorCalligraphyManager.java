package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.util.EntityUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative director for Author's Brush mid-air calligraphy spells:
 * - 「放逐」(BANISH): Black-hole rift pulls target inward vortex-style and erases them.
 * - 「山」(MOUNTAIN): 3D falling mountain plummets onto target/terrain and solidifies into real blocks.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class AuthorCalligraphyManager {

    private static final int BANISH_RIFT_TICKS = 64;
    private static final int MOUNTAIN_FALL_TICKS = 54;
    private static final int MOUNTAIN_START_HEIGHT = 72;
    private static final double SPELL_RANGE = 64.0;
    public static final double MOUNTAIN_SPELL_RANGE = 220.0;
    private static final double MOUNTAIN_BROADCAST_RADIUS = 288.0;
    private static final long CAST_COOLDOWN_TICKS = 22L;
    private static final long MOUNTAIN_COOLDOWN_TICKS = 10L;

    private enum CastStage {
        WRITING,
        BANISH_RIFT,
        FALLING_MOUNTAIN
    }

    private static final class ActiveCast {
        final AuthorCalligraphySpell spell;
        final ResourceKey<Level> dimension;
        final UUID casterUuid;
        final boolean bypassPlayerEffects;
        @Nullable
        final UUID targetUuid;
        @Nullable
        final WeakReference<LivingEntity> targetRef;
        final String targetName;
        final long seed;

        CastStage stage = CastStage.WRITING;
        int stageTick = 0;
        final int writeTicks;

        Vec3 writeOrigin;
        Vec3 lookVec;
        Vec3 trackedPos;
        double riftX, riftY, riftZ;
        BlockPos impactPos;
        int biomeStyle;
        double fallStartY;
        boolean savedNoGravity = false;
        boolean capturedNoGravity = false;
        AuthorElementalSpellManager.DeathTargetInfo deathInfo = AuthorElementalSpellManager.DeathTargetInfo.NONE;

        ActiveCast(AuthorCalligraphySpell spell,
                   ResourceKey<Level> dimension,
                   UUID casterUuid,
                   boolean bypassPlayerEffects,
                   @Nullable UUID targetUuid,
                   @Nullable LivingEntity targetRef,
                   String targetName,
                   long seed,
                   Vec3 writeOrigin,
                   Vec3 lookVec,
                   Vec3 trackedPos,
                   BlockPos impactPos,
                   int biomeStyle) {
            this.spell = spell;
            this.dimension = dimension;
            this.casterUuid = casterUuid;
            this.bypassPlayerEffects = bypassPlayerEffects;
            this.targetUuid = targetUuid;
            this.targetRef = targetRef != null ? new WeakReference<>(targetRef) : null;
            this.targetName = targetName;
            this.seed = seed;
            this.writeTicks = spell.writeDurationTicks();
            this.writeOrigin = writeOrigin;
            this.lookVec = lookVec;
            this.trackedPos = trackedPos;
            this.impactPos = impactPos;
            this.biomeStyle = biomeStyle;
        }
    }

    private static final Map<UUID, Long> LAST_CAST_GAME_TIME = new ConcurrentHashMap<>();
    private static final List<ActiveCast> ACTIVE_CASTS = new ArrayList<>();
    private static final Map<UUID, Boolean> BANISH_SAVED_NOGRAVITY = new ConcurrentHashMap<>();

    private AuthorCalligraphyManager() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        clearAll();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        restoreAllTrackedNoGravity(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clearAll();
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            restoreBanishNoGravity(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            restoreBanishNoGravity(sp);
        }
    }

    private static void restoreAllTrackedNoGravity(@Nullable MinecraftServer server) {
        if (server == null || BANISH_SAVED_NOGRAVITY.isEmpty()) {
            return;
        }
        for (UUID uid : new ArrayList<>(BANISH_SAVED_NOGRAVITY.keySet())) {
            Boolean orig = BANISH_SAVED_NOGRAVITY.remove(uid);
            if (orig == null) continue;
            ServerPlayer sp = server.getPlayerList().getPlayer(uid);
            if (sp != null) {
                sp.setNoGravity(orig);
                continue;
            }
            for (ServerLevel sl : server.getAllLevels()) {
                Entity e = sl.getEntity(uid);
                if (e != null) {
                    e.setNoGravity(orig);
                    break;
                }
            }
        }
    }

    private static void restoreBanishNoGravity(@Nullable Entity entity) {
        if (entity == null) {
            return;
        }
        Boolean orig = BANISH_SAVED_NOGRAVITY.remove(entity.getUUID());
        if (orig != null) {
            entity.setNoGravity(orig);
        }
    }

    public static synchronized void clearAll() {
        LAST_CAST_GAME_TIME.clear();
        ACTIVE_CASTS.clear();
        BANISH_SAVED_NOGRAVITY.clear();
    }

    public static synchronized int getActiveCastCount() {
        return ACTIVE_CASTS.size();
    }

    public static boolean startCalligraphyCast(ServerPlayer actor, InteractionHand hand, AuthorCalligraphySpell spell) {
        return startCalligraphyCast(actor, hand, spell, null);
    }

    public static boolean startCalligraphyCast(ServerPlayer actor, InteractionHand hand,
                                             AuthorCalligraphySpell spell, @Nullable LivingEntity explicitTarget) {
        if (actor == null || actor.level().isClientSide || !(actor.level() instanceof ServerLevel sl)) {
            return false;
        }
        MinecraftServer server = sl.getServer();
        if (!ServerConfig.AUTHOR_BRUSH_ENABLED.get() || !RealityLogRewriter.hasPermission(server, actor)) {
            return false;
        }
        if (VoidPrisonManager.isImprisoned(actor.getUUID())) {
            if (!(actor instanceof FakePlayer)) {
                actor.displayClientMessage(Component.literal("✦ 你正处于「囚禁」虚空牢笼封锁中，作者之笔言出法随被隔绝！")
                        .withStyle(ChatFormatting.AQUA), true);
            }
            return false;
        }

        boolean enforceMultiplayerFakeLimits = (server.isDedicatedServer() || server.isPublished())
                && ServerConfig.AUTHOR_BRUSH_REQUIRE_OP_IN_MULTIPLAYER.get();
        boolean isTestFake = (actor instanceof FakePlayer) && !enforceMultiplayerFakeLimits;
        long now = sl.getGameTime();
        long cooldownTicks = (spell == AuthorCalligraphySpell.MOUNTAIN) ? MOUNTAIN_COOLDOWN_TICKS : CAST_COOLDOWN_TICKS;
        if (!isTestFake) {
            Long prev = LAST_CAST_GAME_TIME.get(actor.getUUID());
            if (prev != null && (now - prev) < cooldownTicks) {
                return false;
            }
        }

        double spellReach = (spell == AuthorCalligraphySpell.MOUNTAIN) ? MOUNTAIN_SPELL_RANGE : SPELL_RANGE;
        LivingEntity aimed = null;
        if (explicitTarget != null && explicitTarget != actor && explicitTarget.isAlive()
                && ConceptKnifeDispatcher.canPlayerConceptAttack(actor, explicitTarget)) {
            aimed = explicitTarget;
        }
        if (aimed == null) {
            aimed = findAimedLivingGenerous(sl, actor, spellReach);
        }
        boolean inAbyssalWaterRecast = spell == AuthorCalligraphySpell.WATER
                && sl.dimension().equals(AbyssalOceanManager.ABYSSAL_OCEAN_KEY);
        if (spell.requiresLivingTarget() && aimed == null && !inAbyssalWaterRecast) {
            actor.displayClientMessage(
                    Component.literal("⚠ 请先将准星瞄准一个生物，再右键凌空书写「" + spell.glyph() + "」")
                            .withStyle(ChatFormatting.YELLOW),
                    true);
            return false;
        }

        AuthorElementalSpellManager.DeathTargetInfo deathInfo = AuthorElementalSpellManager.DeathTargetInfo.NONE;
        if (spell == AuthorCalligraphySpell.DEATH) {
            deathInfo = AuthorElementalSpellManager.resolveDeathTarget(sl, actor, aimed);
            if (aimed == null && deathInfo.entity() != null) {
                aimed = deathInfo.entity();
            }
        }

        BlockPos impactPos;
        Vec3 targetAnchor;
        if (aimed != null) {
            targetAnchor = aimed.position().add(0.0, aimed.getBbHeight() * 0.5, 0.0);
            impactPos = snapToGround(sl, aimed.blockPosition(), 10);
        } else if (deathInfo.blockPos() != null) {
            impactPos = deathInfo.blockPos();
            targetAnchor = Vec3.atCenterOf(impactPos);
        } else if (spell == AuthorCalligraphySpell.MOUNTAIN) {
            BlockPos loadedHit = pickLoadedBlockOrFluid(sl, actor, spellReach);
            if (loadedHit != null) {
                impactPos = sl.getBlockState(loadedHit).getCollisionShape(sl, loadedHit).isEmpty()
                        ? snapToGround(sl, loadedHit, 12)
                        : loadedHit.above();
            } else {
                impactPos = resolveDistantMountainFallback(sl, actor);
            }
            targetAnchor = Vec3.atBottomCenterOf(impactPos);
        } else {
            HitResult hit = actor.pick(spellReach, 0.0f, false);
            if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
                BlockPos hitBp = bhr.getBlockPos();
                if (spell == AuthorCalligraphySpell.FIRE) {
                    impactPos = hitBp;
                    targetAnchor = Vec3.atCenterOf(impactPos);
                } else {
                    impactPos = sl.getBlockState(hitBp).getCollisionShape(sl, hitBp).isEmpty()
                            ? snapToGround(sl, hitBp, 12)
                            : hitBp.above();
                    targetAnchor = Vec3.atBottomCenterOf(impactPos);
                }
            } else {
                Vec3 ahead = actor.getEyePosition().add(actor.getLookAngle().normalize().scale(14.0));
                impactPos = snapToGround(sl, BlockPos.containing(ahead), 20);
                targetAnchor = Vec3.atBottomCenterOf(impactPos);
            }
        }

        if (!isTestFake && !RealityLogRewriter.consumeTension(actor, 12)) {
            return false;
        }
        if (!isTestFake) {
            LAST_CAST_GAME_TIME.put(actor.getUUID(), now);
        }

        Vec3 look = actor.getLookAngle().normalize();
        Vec3 writeOrigin = actor.getEyePosition().add(look.scale(2.15));
        long seed = sl.getRandom().nextLong();
        int targetId = aimed != null ? aimed.getId() : -1;
        String targetName = aimed != null ? aimed.getName().getString()
                : String.format("(%d,%d,%d)", impactPos.getX(), impactPos.getY(), impactPos.getZ());

        ActiveCast cast = new ActiveCast(
                spell,
                sl.dimension(),
                actor.getUUID(),
                isTestFake,
                aimed != null ? aimed.getUUID() : null,
                aimed,
                targetName,
                seed,
                writeOrigin,
                look,
                targetAnchor,
                impactPos.immutable(),
                AuthorCalligraphySpell.pickRandomMountainTheme(seed)
        );
        cast.deathInfo = deathInfo;

        synchronized (AuthorCalligraphyManager.class) {
            ACTIVE_CASTS.add(cast);
        }

        actor.swing(hand, true);
        sl.playSound(null, actor.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.75f, 1.45f);
        sl.playSound(null, actor.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9f, 0.92f);

        broadcastNearby(sl, actor.position(), new AuthorCalligraphyVfxPacket(
                AuthorCalligraphyVfxPacket.PHASE_WRITING,
                spell.ordinal(),
                actor.getUUID(),
                targetId,
                writeOrigin.x, writeOrigin.y, writeOrigin.z,
                (float) look.x, (float) look.y, (float) look.z,
                cast.writeTicks,
                seed,
                deathInfo.wireCustomText()
        ));
        return true;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        tickServer(event.getServer());
    }

    public static void tickServer(MinecraftServer server) {
        if (server == null) {
            return;
        }
        List<ActiveCast> snapshot;
        synchronized (AuthorCalligraphyManager.class) {
            if (ACTIVE_CASTS.isEmpty()) {
                return;
            }
            snapshot = new ArrayList<>(ACTIVE_CASTS);
        }

        List<ActiveCast> finished = new ArrayList<>();
        for (ActiveCast cast : snapshot) {
            ServerLevel sl = server.getLevel(cast.dimension);
            if (sl == null) {
                finished.add(cast);
                continue;
            }
            if (advanceCast(sl, cast)) {
                finished.add(cast);
            }
        }

        if (!finished.isEmpty()) {
            synchronized (AuthorCalligraphyManager.class) {
                ACTIVE_CASTS.removeAll(finished);
            }
        }
    }

    private static boolean advanceCast(ServerLevel sl, ActiveCast cast) {
        cast.stageTick++;
        ServerPlayer actor = sl.getServer().getPlayerList().getPlayer(cast.casterUuid);
        LivingEntity target = resolveTarget(sl, cast.targetUuid, cast.targetRef);

        switch (cast.stage) {
            case WRITING -> {
                if (target != null && target.isAlive()) {
                    cast.trackedPos = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
                    cast.impactPos = snapToGround(sl, target.blockPosition(), 10);
                    if (cast.spell.isClassicSpell() && cast.stageTick % 3 == 0) {
                        sl.sendParticles(
                                cast.spell == AuthorCalligraphySpell.BANISH ? ParticleTypes.REVERSE_PORTAL : ParticleTypes.FLAME,
                                target.getX(), target.getY() + 0.15, target.getZ(),
                                5, 0.45, 0.1, 0.45, 0.02);
                    }
                }
                if (cast.spell.isClassicSpell()) {
                    // Ink sparkles along mid-air glyph plane for classic spells
                    float prog = Math.min(1.0f, cast.stageTick / (float) Math.max(1, cast.writeTicks));
                    AuthorCalligraphySpell.StrokeSample sample = cast.spell.sampleAt(prog);
                    Vec3 right = cast.lookVec.cross(new Vec3(0, 1, 0));
                    if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
                    right = right.normalize();
                    Vec3 up = right.cross(cast.lookVec).normalize();
                    Vec3 penPos = cast.writeOrigin.add(right.scale(sample.x() * 0.72)).add(up.scale(sample.y() * 0.72));
                    if (sample.penDown()) {
                        sl.sendParticles(ParticleTypes.SQUID_INK, penPos.x, penPos.y, penPos.z, 2, 0.03, 0.03, 0.03, 0.01);
                        sl.sendParticles(ParticleTypes.END_ROD, penPos.x, penPos.y, penPos.z, 1, 0.02, 0.02, 0.02, 0.005);
                    }
                }

                if (cast.stageTick >= cast.writeTicks) {
                    if (cast.spell == AuthorCalligraphySpell.BANISH) {
                        beginBanishRift(sl, actor, target, cast);
                    } else if (cast.spell == AuthorCalligraphySpell.MOUNTAIN) {
                        beginFallingMountain(sl, actor, target, cast);
                    } else {
                        AuthorElementalSpellManager.beginElementalEffect(
                                sl, actor, target, cast.spell,
                                cast.casterUuid, cast.targetUuid,
                                cast.trackedPos, cast.impactPos, cast.seed, cast.deathInfo);
                        return true;
                    }
                }
                return false;
            }
            case BANISH_RIFT -> {
                Vec3 riftCenter = new Vec3(cast.riftX, cast.riftY, cast.riftZ);
                float frac = Math.min(1.0f, cast.stageTick / (float) BANISH_RIFT_TICKS);

                if (target != null && !target.isRemoved()) {
                    Vec3 curCenter = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
                    Vec3 delta = riftCenter.subtract(curCenter);
                    double dist = delta.length();

                    boolean canPullTarget = !(target instanceof ServerPlayer tp
                            && (!ConceptKnifeDispatcher.canPlayerConceptAttack(actor, tp)));
                    if (canPullTarget) {
                        if (!cast.capturedNoGravity) {
                            Boolean prevNg = BANISH_SAVED_NOGRAVITY.putIfAbsent(target.getUUID(), target.isNoGravity());
                            cast.savedNoGravity = prevNg != null ? prevNg : target.isNoGravity();
                            cast.capturedNoGravity = true;
                            target.setNoGravity(true);
                        }
                        Vec3 pull = dist > 0.12 ? delta.normalize().scale(0.28 + frac * 0.88) : Vec3.ZERO;
                        Vec3 horiz = new Vec3(delta.x, 0.0, delta.z);
                        Vec3 swirl = horiz.lengthSqr() > 1e-4
                                ? new Vec3(-horiz.z, 0.0, horiz.x).normalize().scale(0.42 * (1.0 - frac * 0.65))
                                : Vec3.ZERO;
                        double nx;
                        double ny;
                        double nz;
                        Vec3 nextMotion;
                        if (dist > 0.45) {
                            Vec3 step = pull.add(swirl);
                            nextMotion = step;
                            nx = target.getX() + step.x * 0.55;
                            ny = target.getY() + step.y * 0.55;
                            nz = target.getZ() + step.z * 0.55;
                        } else {
                            nextMotion = Vec3.ZERO;
                            nx = riftCenter.x;
                            ny = riftCenter.y - target.getBbHeight() * 0.5;
                            nz = riftCenter.z;
                        }
                        float nextYaw = target.getYRot() + 34.0f;
                        if (target instanceof ServerPlayer tp) {
                            if (tp.connection != null && !(tp instanceof FakePlayer)) {
                                tp.connection.teleport(nx, ny, nz, nextYaw, tp.getXRot());
                            } else {
                                tp.moveTo(nx, ny, nz, nextYaw, tp.getXRot());
                            }
                            tp.setDeltaMovement(Vec3.ZERO);
                            tp.fallDistance = 0.0f;
                            tp.hurtMarked = true;
                        } else {
                            target.setDeltaMovement(nextMotion);
                            target.setPos(nx, ny, nz);
                            target.setYRot(nextYaw);
                            target.fallDistance = 0.0f;
                            target.hurtMarked = true;
                        }
                        if (target instanceof Mob mob) {
                            mob.setTarget(null);
                            mob.getNavigation().stop();
                        }
                    }

                    sl.sendParticles(ParticleTypes.SQUID_INK, curCenter.x, curCenter.y, curCenter.z, 5, 0.45, 0.45, 0.45, 0.05);
                }

                // Battlefield gravitational wind dragging bystanders, items & projectiles into the singularity funnel
                if (cast.stageTick % 2 == 0) {
                    AABB windBox = new AABB(
                            cast.riftX - 18.0, Math.max(sl.getMinBuildHeight(), cast.riftY - 22.0), cast.riftZ - 18.0,
                            cast.riftX + 18.0, cast.riftY + 8.0, cast.riftZ + 18.0);
                    for (Entity e : sl.getEntities(actor, windBox)) {
                        if (!e.isAlive() || e.isRemoved() || e == actor || e == target
                                || VoidPrisonManager.isImprisoned(e.getUUID())) {
                            continue;
                        }
                        Vec3 rel = riftCenter.subtract(e.position());
                        double hDist = Math.sqrt(rel.x * rel.x + rel.z * rel.z);
                        Vec3 inHoriz = hDist > 0.25 ? new Vec3(rel.x / hDist, 0.0, rel.z / hDist) : Vec3.ZERO;
                        Vec3 tanSwirl = new Vec3(-inHoriz.z, 0.0, inHoriz.x);
                        LivingEntity mob = EntityUtils.unwrapLiving(e);
                        if (mob != null && mob != actor && mob != target) {
                            if (mob instanceof Player tp && !ConceptKnifeDispatcher.canPlayerConceptAttack(actor, tp)) {
                                continue;
                            }
                            Vec3 drag = inHoriz.scale(0.24).add(tanSwirl.scale(0.12)).add(0.0, 0.13 + frac * 0.08, 0.0);
                            mob.setDeltaMovement(mob.getDeltaMovement().scale(0.60).add(drag));
                            mob.hurtMarked = true;
                            mob.fallDistance = 0.0f;
                        } else if (e instanceof net.minecraft.world.entity.item.ItemEntity
                                || e instanceof net.minecraft.world.entity.projectile.Projectile) {
                            Vec3 toRift = rel.lengthSqr() > 0.04 ? rel.normalize() : Vec3.ZERO;
                            e.setDeltaMovement(e.getDeltaMovement().scale(0.55)
                                    .add(toRift.scale(0.32))
                                    .add(tanSwirl.scale(0.14)));
                            e.hurtMarked = true;
                        }
                    }
                }

                // Sleek monochrome void motes & ink droplets spiraling inward
                for (int i = 0; i < 6; i++) {
                    double ang = (cast.stageTick * 0.42) + (i * Math.PI / 3.0);
                    double rad = Math.max(0.8, 10.5 * (1.0 - frac * 0.65));
                    double px = cast.riftX + Math.cos(ang) * rad;
                    double py = cast.riftY + Math.sin(ang * 1.3) * (rad * 0.35) - (i % 2) * 3.0;
                    double pz = cast.riftZ + Math.sin(ang) * rad;
                    sl.sendParticles(i % 3 == 0 ? ParticleTypes.END_ROD : ParticleTypes.SQUID_INK,
                            px, py, pz, 1, 0.08, 0.08, 0.08, 0.02);
                }

                if (cast.stageTick >= BANISH_RIFT_TICKS) {
                    finishBanishRift(sl, actor, target, cast);
                    return true;
                }
                return false;
            }
            case FALLING_MOUNTAIN -> {
                float t = Math.min(1.0f, cast.stageTick / (float) MOUNTAIN_FALL_TICKS);
                float eased = 0.08f * t + 0.92f * t * t * t;
                double curBaseY = Mth.lerp(eased, cast.fallStartY, cast.impactPos.getY());

                if (cast.stageTick % 2 == 0) {
                    BlockState dustBlock = AuthorCalligraphySpell.foundationMaterialForTheme(cast.biomeStyle).toBlockState();
                    sl.sendParticles(ParticleTypes.CLOUD,
                            cast.impactPos.getX() + 0.5, curBaseY + 3.0, cast.impactPos.getZ() + 0.5,
                            24, 7.5, 2.5, 7.5, 0.08);
                    sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, dustBlock),
                            cast.impactPos.getX() + 0.5, curBaseY + 1.5, cast.impactPos.getZ() + 0.5,
                            24, 8.2, 1.5, 8.2, 0.14);
                    for (int i = 0; i < 18; i++) {
                        double ang = i * (Math.PI * 2.0 / 18.0) + cast.stageTick * 0.10;
                        double r = 11.2 * (1.0 - 0.14 * t);
                        sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                                cast.impactPos.getX() + 0.5 + Math.cos(ang) * r,
                                cast.impactPos.getY() + 0.25,
                                cast.impactPos.getZ() + 0.5 + Math.sin(ang) * r,
                                1, 0.08, 0.05, 0.08, 0.02);
                    }
                }

                if (cast.stageTick >= MOUNTAIN_FALL_TICKS) {
                    finishMountainImpact(sl, actor, cast);
                    return true;
                }
                return false;
            }
        }
        return true;
    }

    private static void beginBanishRift(ServerLevel sl, @Nullable ServerPlayer actor, @Nullable LivingEntity target, ActiveCast cast) {
        cast.stage = CastStage.BANISH_RIFT;
        cast.stageTick = 0;
        double tx = target != null ? target.getX() : cast.trackedPos.x;
        double ty = target != null ? target.getY() + target.getBbHeight() + 13.5 : cast.trackedPos.y + 13.5;
        double tz = target != null ? target.getZ() : cast.trackedPos.z;
        cast.riftX = tx;
        double maxRiftY = sl.dimensionType().hasCeiling() ? 123.0 : sl.getMaxBuildHeight() - 20.0;
        cast.riftY = Math.min(maxRiftY, ty);
        cast.riftZ = tz;

        BlockPos rBp = BlockPos.containing(cast.riftX, cast.riftY, cast.riftZ);
        sl.playSound(null, rBp, SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 1.35f, 0.85f);
        sl.playSound(null, rBp, SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.85f, 1.35f);
        sl.playSound(null, rBp, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.15f, 0.72f);
        sl.playSound(null, rBp, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.9f, 0.65f);

        broadcastNearby(sl, new Vec3(cast.riftX, cast.riftY, cast.riftZ), new AuthorCalligraphyVfxPacket(
                AuthorCalligraphyVfxPacket.PHASE_BANISH_RIFT,
                cast.spell.ordinal(),
                cast.casterUuid,
                target != null ? target.getId() : -1,
                cast.riftX, cast.riftY, cast.riftZ,
                (float) cast.biomeStyle, 0f, 0f,
                BANISH_RIFT_TICKS,
                cast.seed
        ));
    }

    private static void finishBanishRift(ServerLevel sl, @Nullable ServerPlayer actor, @Nullable LivingEntity target, ActiveCast cast) {
        BlockPos riftBp = BlockPos.containing(cast.riftX, cast.riftY, cast.riftZ);
        sl.playSound(null, riftBp, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.85f, 0.50f);
        sl.playSound(null, riftBp, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.8f, 0.55f);
        sl.playSound(null, riftBp, SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, 1.4f, 0.58f);
        sl.playSound(null, riftBp, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.3f, 0.65f);
        sl.playSound(null, riftBp, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.3f, 0.50f);

        sl.sendParticles(ParticleTypes.SQUID_INK, cast.riftX, cast.riftY, cast.riftZ, 80, 3.6, 2.4, 3.6, 0.22);
        sl.sendParticles(ParticleTypes.END_ROD, cast.riftX, cast.riftY, cast.riftZ, 45, 5.0, 0.4, 5.0, 0.28);

        broadcastNearby(sl, new Vec3(cast.riftX, cast.riftY, cast.riftZ), new AuthorCalligraphyVfxPacket(
                AuthorCalligraphyVfxPacket.PHASE_BANISH_IMPLODE,
                cast.spell.ordinal(),
                cast.casterUuid,
                target != null ? target.getId() : -1,
                cast.riftX, cast.riftY, cast.riftZ,
                0f, 0f, 0f,
                16,
                cast.seed
        ));

        // Implosion shockwave knocking nearby bystanders outward
        AABB implodeBox = new AABB(
                cast.riftX - 12.0, Math.max(sl.getMinBuildHeight(), cast.riftY - 16.0), cast.riftZ - 12.0,
                cast.riftX + 12.0, cast.riftY + 12.0, cast.riftZ + 12.0);
        Vec3 riftVec = new Vec3(cast.riftX, cast.riftY, cast.riftZ);
        for (Entity e : sl.getEntities(actor, implodeBox)) {
            LivingEntity le = EntityUtils.unwrapLiving(e);
            if (le == null || le == actor || le == target || !le.isAlive()
                    || VoidPrisonManager.isImprisoned(le.getUUID())
                    || le.distanceToSqr(riftVec) > 12.0 * 12.0) {
                continue;
            }
            if (le instanceof Player tp && !ConceptKnifeDispatcher.canPlayerConceptAttack(actor, tp)) {
                continue;
            }
            Vec3 out = le.position().subtract(riftVec);
            Vec3 horiz = new Vec3(out.x, 0.0, out.z);
            Vec3 dir = horiz.lengthSqr() > 1e-4 ? horiz.normalize() : new Vec3(1.0, 0.0, 0.0);
            le.setDeltaMovement(dir.x * 0.65, Math.max(le.getDeltaMovement().y, 0.32), dir.z * 0.65);
            le.hurtMarked = true;
        }

        boolean otherCastHoldsTarget = false;
        if (cast.targetUuid != null) {
            synchronized (AuthorCalligraphyManager.class) {
                for (ActiveCast other : ACTIVE_CASTS) {
                    if (other != cast && cast.targetUuid.equals(other.targetUuid) && other.stage == CastStage.BANISH_RIFT) {
                        otherCastHoldsTarget = true;
                        break;
                    }
                }
            }
        }
        if (target != null && !target.isRemoved()) {
            if (target instanceof ServerPlayer tp) {
                if (!otherCastHoldsTarget) {
                    restoreBanishNoGravity(tp);
                }
                if (ConceptKnifeDispatcher.canPlayerConceptAttack(actor, tp)) {
                    BlockPos safeDest = findOrPrepareSafeBanishTeleport(sl, tp.blockPosition(), 160.0, 360.0);
                    sl.sendParticles(ParticleTypes.REVERSE_PORTAL, tp.getX(), tp.getY() + 0.9, tp.getZ(), 28, 0.4, 0.6, 0.4, 0.14);
                    sl.playSound(null, tp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.1f, 0.6f);
                    if (tp.connection != null && !(tp instanceof FakePlayer)) {
                        tp.teleportTo(sl, safeDest.getX() + 0.5, safeDest.getY(), safeDest.getZ() + 0.5, tp.getYRot(), tp.getXRot());
                    } else {
                        tp.moveTo(safeDest.getX() + 0.5, safeDest.getY(), safeDest.getZ() + 0.5, tp.getYRot(), tp.getXRot());
                    }
                    tp.setDeltaMovement(Vec3.ZERO);
                    tp.fallDistance = 0.0f;
                    tp.hurtMarked = true;
                    sl.sendParticles(ParticleTypes.REVERSE_PORTAL, safeDest.getX() + 0.5, safeDest.getY() + 0.9, safeDest.getZ() + 0.5,
                            36, 0.5, 0.8, 0.5, 0.16);
                    sl.playSound(null, safeDest, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.1f, 0.55f);
                    tp.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0));
                    tp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0));
                    ModMechanicSeverHandler.executeConceptBypassHit(
                            tp,
                            sl.damageSources().magic(),
                            12.0f,
                            () -> tp.hurt(sl.damageSources().magic(), 12.0f),
                            true
                    );
                    if (!(tp instanceof FakePlayer)) {
                        tp.displayClientMessage(Component.literal("✦ 你被作者之笔「放逐」至远方裂隙 ("
                                        + safeDest.getX() + ", " + safeDest.getY() + ", " + safeDest.getZ() + ")！")
                                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                    }
                    if (actor != null && !(actor instanceof FakePlayer)) {
                        actor.displayClientMessage(Component.literal("✦ 「放逐」完成 · 已将「" + tp.getDisplayName().getString()
                                        + "」放逐至 (" + safeDest.getX() + ", " + safeDest.getY() + ", " + safeDest.getZ() + ")！")
                                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                    }
                }
            } else {
                if (!otherCastHoldsTarget) {
                    BANISH_SAVED_NOGRAVITY.remove(target.getUUID());
                }
                if (target instanceof EnderDragon dragon && sl.getDragonFight() != null) {
                    dragon.setHealth(0.0f);
                    sl.getDragonFight().setDragonKilled(dragon);
                }
                RealityLogRewriter.forceDiscardOrKillBoss(sl, target);
                if (target.isMultipartEntity() && target.getParts() != null) {
                    for (PartEntity<?> part : target.getParts()) {
                        if (part != null && !part.isRemoved()) {
                            part.discard();
                        }
                    }
                }
                if (!target.isRemoved()) {
                    target.discard();
                }
            }
        } else if (cast.targetUuid != null && !otherCastHoldsTarget) {
            ServerPlayer movedOrOnline = sl.getServer().getPlayerList().getPlayer(cast.targetUuid);
            if (movedOrOnline != null) {
                restoreBanishNoGravity(movedOrOnline);
            } else {
                BANISH_SAVED_NOGRAVITY.remove(cast.targetUuid);
            }
        }

        RealityLogLedger.appendEntry(
                RealityLogEntry.Category.STORY,
                "凌空朱批「放逐」：黑洞裂缝吞噬了 " + cast.targetName,
                false,
                sl.dimension().location().toString(),
                riftBp,
                cast.targetUuid != null ? List.of(cast.targetUuid) : List.of(),
                new CompoundTag()
        );
        if (actor != null && !(actor instanceof FakePlayer) && !(target instanceof ServerPlayer)) {
            actor.displayClientMessage(
                    Component.literal("✦ 「放逐」完成 · 目标已被黑洞裂缝吞噬")
                            .withStyle(ChatFormatting.LIGHT_PURPLE),
                    true);
        }
    }

    private static void beginFallingMountain(ServerLevel sl, @Nullable ServerPlayer actor, @Nullable LivingEntity target, ActiveCast cast) {
        cast.stage = CastStage.FALLING_MOUNTAIN;
        cast.stageTick = 0;
        if (target != null && target.isAlive()) {
            cast.impactPos = snapToGround(sl, target.blockPosition(), 10);
        }
        cast.biomeStyle = AuthorCalligraphySpell.pickRandomMountainTheme(cast.seed);
        cast.fallStartY = Math.max(cast.impactPos.getY() + 16.0,
                Math.min(sl.getMaxBuildHeight() - 44.0, cast.impactPos.getY() + MOUNTAIN_START_HEIGHT));

        sl.playSound(null, cast.impactPos, SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.75f, 0.44f);
        sl.playSound(null, cast.impactPos, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.55f, 0.60f);
        sl.playSound(null, cast.impactPos, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.35f, 0.55f);
        if (actor != null && !(actor instanceof FakePlayer) && actor.serverLevel() == sl
                && actor.position().distanceToSqr(Vec3.atCenterOf(cast.impactPos)) > 36.0 * 36.0) {
            sl.playSound(null, actor.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.85f, 0.55f);
        }

        broadcastNearby(sl, Vec3.atCenterOf(cast.impactPos), MOUNTAIN_BROADCAST_RADIUS, cast.casterUuid, new AuthorCalligraphyVfxPacket(
                AuthorCalligraphyVfxPacket.PHASE_FALLING_MOUNTAIN,
                cast.spell.ordinal(),
                cast.casterUuid,
                target != null ? target.getId() : -1,
                cast.impactPos.getX() + 0.5,
                cast.fallStartY,
                cast.impactPos.getZ() + 0.5,
                (float) cast.biomeStyle, (float) cast.impactPos.getY(), 0f,
                MOUNTAIN_FALL_TICKS,
                cast.seed
        ));
    }

    private static void finishMountainImpact(ServerLevel sl, @Nullable ServerPlayer actor, ActiveCast cast) {
        BlockPos center = cast.impactPos;
        List<AuthorCalligraphySpell.MountainBlockSpec> specs =
                AuthorCalligraphySpell.buildMountainLayout(cast.seed, cast.biomeStyle);

        int placedCount = 0;
        int minY = sl.getMinBuildHeight() + 1;
        int maxY = sl.dimensionType().hasCeiling() ? Math.min(sl.getMaxBuildHeight() - 1, 125) : sl.getMaxBuildHeight() - 1;
        BlockState foundationState = AuthorCalligraphySpell.foundationMaterialForTheme(cast.biomeStyle).toBlockState();
        Map<BlockPos, AuthorRollbackManager.BlockChangeRecord> batch = new LinkedHashMap<>(specs.size() + 1024);

        boolean checkCasterCol = actor != null && !(actor instanceof FakePlayer)
                && actor.serverLevel() == sl
                && !actor.getAbilities().instabuild && !actor.isSpectator();
        int casterDx = checkCasterCol ? Math.round((float) (actor.getX() - (center.getX() + 0.5))) : Integer.MAX_VALUE;
        int casterDz = checkCasterCol ? Math.round((float) (actor.getZ() - (center.getZ() + 0.5))) : Integer.MAX_VALUE;
        int casterColTopDy = -1;

        for (AuthorCalligraphySpell.MountainBlockSpec spec : specs) {
            BlockPos bp = center.offset(spec.dx(), spec.dy(), spec.dz());
            if (bp.getY() < minY || bp.getY() > maxY || !sl.isLoaded(bp)) {
                continue;
            }
            if (sl.getBlockEntity(bp) != null) {
                continue;
            }
            BlockState oldState = sl.getBlockState(bp);
            if (oldState.getDestroySpeed(sl, bp) < 0.0f
                    || AuthorBlockAnnotationManager.isIndestructible(sl, bp)
                    || isNetherPortalFrame(sl, bp, oldState)) {
                continue;
            }
            BlockState nextState = spec.material().toBlockState();
            batch.putIfAbsent(bp.immutable(), AuthorRollbackManager.createSnapshotRecord(sl, bp, oldState, "calligraphy_mountain"));
            if (sl.setBlock(bp, nextState, 2 | 16)) {
                placedCount++;
                if (spec.dx() == casterDx && spec.dz() == casterDz && spec.dy() > casterColTopDy) {
                    casterColTopDy = spec.dy();
                }
            }
            // Seat base edge cleanly onto uneven dunes/slopes (up to 2 blocks deep foundation)
            if (spec.dy() == 0) {
                for (int down = 1; down <= 2; down++) {
                    BlockPos belowBp = bp.below(down);
                    if (belowBp.getY() < minY || !sl.isLoaded(belowBp) || sl.getBlockEntity(belowBp) != null) {
                        break;
                    }
                    BlockState belowOld = sl.getBlockState(belowBp);
                    if (!belowOld.getCollisionShape(sl, belowBp).isEmpty()
                            || belowOld.getDestroySpeed(sl, belowBp) < 0.0f
                            || AuthorBlockAnnotationManager.isIndestructible(sl, belowBp)
                            || isNetherPortalFrame(sl, belowBp, belowOld)) {
                        break;
                    }
                    batch.putIfAbsent(belowBp.immutable(), AuthorRollbackManager.createSnapshotRecord(sl, belowBp, belowOld, "calligraphy_mountain"));
                    if (sl.setBlock(belowBp, foundationState, 2 | 16)) {
                        placedCount++;
                    }
                }
            }
        }

        // Safely lift Survival caster above the actual placed terrain column at their (x, z)
        if (checkCasterCol) {
            double dxA = actor.getX() - (center.getX() + 0.5);
            double dzA = actor.getZ() - (center.getZ() + 0.5);
            if ((Math.abs(dxA) <= 24.0 && Math.abs(dzA) <= 24.0) && casterColTopDy >= 0) {
                int targetFootY = Math.min(maxY - 2, center.getY() + casterColTopDy + 1);
                BlockPos footBp = BlockPos.containing(actor.getX(), targetFootY, actor.getZ());
                while (footBp.getY() <= maxY - 2 && (!sl.getBlockState(footBp).getCollisionShape(sl, footBp).isEmpty()
                        || !sl.getBlockState(footBp.above()).getCollisionShape(sl, footBp.above()).isEmpty())) {
                    if (sl.dimensionType().hasCeiling() && footBp.getY() >= maxY - 3) {
                        break;
                    }
                    footBp = footBp.above();
                }
                if (sl.getBlockState(footBp).getCollisionShape(sl, footBp).isEmpty()
                        && sl.getBlockState(footBp.above()).getCollisionShape(sl, footBp.above()).isEmpty()) {
                    com.abovethememe.network.ModNetwork.safeTeleport(
                            actor, sl, actor.getX(), footBp.getY() + 0.1, actor.getZ(), actor.getYRot(), actor.getXRot());
                    actor.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0));
                }
            }
        }

        if (!batch.isEmpty()) {
            AuthorRollbackManager.recordBatchBlockChanges(sl, center, "calligraphy_mountain", batch);
        }

        // Crush entities under the natural mountain massif (deduplicated multipart support)
        AABB crushBox = new AABB(center).inflate(24.0, 6.0, 24.0).expandTowards(0.0, 43.0, 0.0);
        Set<LivingEntity> crushTargets = new HashSet<>();
        for (Entity e : sl.getEntities(actor, crushBox)) {
            LivingEntity living = EntityUtils.unwrapLiving(e);
            if (living != null && living != actor && living.isAlive()) {
                crushTargets.add(living);
            }
        }
        if (cast.targetRef != null) {
            LivingEntity tracked = cast.targetRef.get();
            if (tracked != null && tracked != actor && tracked.level() == sl && tracked.isAlive()
                    && crushBox.contains(tracked.position())) {
                crushTargets.add(tracked);
            }
        }
        for (LivingEntity living : crushTargets) {
            if (!ConceptKnifeDispatcher.canPlayerConceptAttack(actor, living)) {
                continue;
            }
            ModMechanicSeverHandler.executeConceptBypassHit(
                    living,
                    sl.damageSources().fallingBlock(actor),
                    120.0f,
                    () -> living.hurt(sl.damageSources().fallingBlock(actor), 120.0f),
                    true
            );
            if (living.isAlive()) {
                living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 160, 4));
                living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 140, 1));
            }
        }

        // Outer seismic shockwave blast ring (24..38 blocks)
        AABB blastBox = new AABB(center).inflate(38.0, 12.0, 38.0);
        Vec3 cVec = Vec3.atBottomCenterOf(center);
        Set<LivingEntity> blastTargets = new HashSet<>();
        for (Entity e : sl.getEntities(actor, blastBox)) {
            LivingEntity living = EntityUtils.unwrapLiving(e);
            if (living != null && living != actor && living.isAlive() && !crushTargets.contains(living)) {
                blastTargets.add(living);
            }
        }
        for (LivingEntity living : blastTargets) {
            if (!ConceptKnifeDispatcher.canPlayerConceptAttack(actor, living)) {
                continue;
            }
            double distSq = living.position().distanceToSqr(cVec);
            if (distSq > 24.0 * 24.0) {
                Vec3 out = living.position().subtract(cVec);
                Vec3 horiz = new Vec3(out.x, 0.0, out.z);
                if (horiz.lengthSqr() > 1e-4) {
                    Vec3 dir = horiz.normalize();
                    living.push(dir.x * 1.75, 0.85, dir.z * 1.75);
                    living.hurtMarked = true;
                }
                ModMechanicSeverHandler.executeConceptBypassHit(
                        living,
                        sl.damageSources().fallingBlock(actor),
                        14.0f,
                        () -> living.hurt(sl.damageSources().fallingBlock(actor), 14.0f),
                        true
                );
            }
        }

        sl.playSound(null, center, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 2.6f, 0.42f);
        sl.playSound(null, center, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 2.0f, 0.48f);
        sl.playSound(null, center, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.7f, 0.58f);
        sl.playSound(null, center, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.8f, 0.48f);
        sl.playSound(null, center, SoundEvents.DEEPSLATE_BREAK, SoundSource.PLAYERS, 2.0f, 0.45f);

        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.getX() + 0.5, center.getY() + 2.0, center.getZ() + 0.5,
                10, 12.0, 1.8, 12.0, 0.0);
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, foundationState),
                center.getX() + 0.5, center.getY() + 2.2, center.getZ() + 0.5,
                220, 18.0, 4.5, 18.0, 0.40);
        sl.sendParticles(ParticleTypes.CLOUD, center.getX() + 0.5, center.getY() + 1.8, center.getZ() + 0.5,
                140, 18.0, 2.2, 18.0, 0.24);
        sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, center.getX() + 0.5, center.getY() + 2.5, center.getZ() + 0.5,
                110, 18.0, 3.0, 18.0, 0.14);

        if (actor != null && !(actor instanceof FakePlayer) && actor.serverLevel() == sl
                && actor.position().distanceToSqr(Vec3.atCenterOf(center)) > 36.0 * 36.0) {
            sl.playSound(null, actor.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.95f, 0.45f);
            sl.playSound(null, actor.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.85f, 0.55f);
        }

        broadcastNearby(sl, Vec3.atCenterOf(center), MOUNTAIN_BROADCAST_RADIUS, cast.casterUuid, new AuthorCalligraphyVfxPacket(
                AuthorCalligraphyVfxPacket.PHASE_MOUNTAIN_IMPACT,
                cast.spell.ordinal(),
                cast.casterUuid,
                -1,
                center.getX() + 0.5, center.getY() + 0.08, center.getZ() + 0.5,
                (float) cast.biomeStyle, 0f, 0f,
                12,
                cast.seed
        ));

        RealityLogLedger.appendEntry(
                RealityLogEntry.Category.STORY,
                "凌空朱批「山」：百岳镇压化实 (" + placedCount + " 方块) 镇于 " + cast.targetName,
                false,
                sl.dimension().location().toString(),
                center,
                cast.targetUuid != null ? List.of(cast.targetUuid) : List.of(),
                new CompoundTag()
        );
        if (actor != null && !(actor instanceof FakePlayer)) {
            actor.displayClientMessage(
                    Component.literal("✦ 「山」岳镇压完成 · 已化为 " + placedCount + " 个真实方块（Shift+Z 可撤回）")
                            .withStyle(ChatFormatting.GOLD),
                    true);
        }
    }

    @Nullable
    private static LivingEntity resolveTarget(ServerLevel sl, @Nullable UUID uuid,
                                              @Nullable WeakReference<LivingEntity> fallbackRef) {
        if (uuid != null) {
            Entity e = sl.getEntity(uuid);
            LivingEntity unwrapped = EntityUtils.unwrapLiving(e);
            if (unwrapped != null) {
                return unwrapped;
            }
            ServerPlayer sp = sl.getServer().getPlayerList().getPlayer(uuid);
            if (sp != null && sp.level() == sl) {
                return sp;
            }
        }
        if (fallbackRef != null) {
            LivingEntity ref = fallbackRef.get();
            if (ref != null && ref.level() == sl && !ref.isRemoved()) {
                return ref;
            }
        }
        return null;
    }

    @Nullable
    public static LivingEntity findAimedLivingGenerous(ServerLevel level, Player player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(range));
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.8);
        ServerPlayer sp = player instanceof ServerPlayer s ? s : null;
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : level.getEntities(player, box)) {
            LivingEntity living = EntityUtils.unwrapLiving(e);
            if (living == null || living == player || !living.isAlive()
                    || !ConceptKnifeDispatcher.canPlayerConceptAttack(sp, living)) {
                continue;
            }
            if (e.getBoundingBox().inflate(0.65).clip(eye, end).isPresent()) {
                double d = e.distanceToSqr(eye);
                if (d < bestDist) {
                    bestDist = d;
                    best = living;
                }
            }
        }
        return best;
    }

    private static BlockPos snapToGround(ServerLevel sl, BlockPos start, int maxDrop) {
        int minY = sl.getMinBuildHeight() + 1;
        BlockPos.MutableBlockPos cur = start.mutable();
        // If buried inside solid ground, step up briefly
        for (int up = 0; up < 4; up++) {
            if (sl.getBlockState(cur).getCollisionShape(sl, cur).isEmpty()) {
                break;
            }
            cur.move(0, 1, 0);
        }
        for (int down = 0; down < maxDrop && cur.getY() > minY; down++) {
            BlockPos below = cur.below();
            if (!sl.getBlockState(below).getCollisionShape(sl, below).isEmpty()) {
                return cur.immutable();
            }
            cur.move(0, -1, 0);
        }
        return start;
    }

    private static boolean isNetherPortalFrame(ServerLevel sl, BlockPos bp, BlockState state) {
        if (!state.is(Blocks.OBSIDIAN)) {
            return false;
        }
        for (Direction d : Direction.values()) {
            BlockPos nb = bp.relative(d);
            if (sl.isLoaded(nb) && sl.getBlockState(nb).is(Blocks.NETHER_PORTAL)) {
                return true;
            }
        }
        return false;
    }

    private static BlockPos findOrPrepareSafeBanishTeleport(ServerLevel sl, BlockPos origin, double minDist, double maxDist) {
        var border = sl.getWorldBorder();
        int minX = Mth.floor(border.getMinX()) + 4;
        int maxX = Mth.floor(border.getMaxX()) - 4;
        int minZ = Mth.floor(border.getMinZ()) + 4;
        int maxZ = Mth.floor(border.getMaxZ()) - 4;
        int minY = sl.getMinBuildHeight() + 2;
        boolean hasCeiling = sl.dimensionType().hasCeiling();
        int ceilingCap = hasCeiling ? 120 : sl.getMaxBuildHeight() - 3;

        for (int attempt = 0; attempt < 12; attempt++) {
            double ang = sl.getRandom().nextDouble() * Math.PI * 2.0;
            double dist = minDist + sl.getRandom().nextDouble() * (maxDist - minDist);
            int tx = Mth.clamp(Mth.floor(origin.getX() + Math.cos(ang) * dist), minX, maxX);
            int tz = Mth.clamp(Mth.floor(origin.getZ() + Math.sin(ang) * dist), minZ, maxZ);
            if (!sl.hasChunk(tx >> 4, tz >> 4)) {
                continue;
            }
            BlockPos safe = probeSafeBanishColumn(sl, origin, tx, tz, minY, ceilingCap, hasCeiling);
            if (safe != null) {
                return safe;
            }
        }

        for (int attempt = 0; attempt < 2; attempt++) {
            double ang = sl.getRandom().nextDouble() * Math.PI * 2.0;
            double dist = minDist + sl.getRandom().nextDouble() * (maxDist - minDist);
            int tx = Mth.clamp(Mth.floor(origin.getX() + Math.cos(ang) * dist), minX, maxX);
            int tz = Mth.clamp(Mth.floor(origin.getZ() + Math.sin(ang) * dist), minZ, maxZ);
            sl.getChunk(tx >> 4, tz >> 4);
            BlockPos safe = probeSafeBanishColumn(sl, origin, tx, tz, minY, ceilingCap, hasCeiling);
            if (safe != null) {
                return safe;
            }
        }

        double fallbackAng = sl.getRandom().nextDouble() * Math.PI * 2.0;
        double fallbackDist = Math.max(minDist, 180.0);
        int fx = Mth.clamp(Mth.floor(origin.getX() + Math.cos(fallbackAng) * fallbackDist), minX, maxX);
        int fz = Mth.clamp(Mth.floor(origin.getZ() + Math.sin(fallbackAng) * fallbackDist), minZ, maxZ);
        sl.getChunk(fx >> 4, fz >> 4);
        int fy = Mth.clamp(
                hasCeiling ? origin.getY() : sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, fx, fz),
                minY + 2,
                ceilingCap - 2);
        BlockPos landing = new BlockPos(fx, fy, fz);
        if (sl.getBlockState(landing.below()).getCollisionShape(sl, landing.below()).isEmpty()
                || !sl.getFluidState(landing.below()).isEmpty()) {
            sl.setBlock(landing.below(), Blocks.OBSIDIAN.defaultBlockState(), 3);
        }
        if (!sl.getBlockState(landing).getCollisionShape(sl, landing).isEmpty() || !sl.getFluidState(landing).isEmpty()) {
            sl.setBlock(landing, Blocks.AIR.defaultBlockState(), 3);
        }
        if (!sl.getBlockState(landing.above()).getCollisionShape(sl, landing.above()).isEmpty() || !sl.getFluidState(landing.above()).isEmpty()) {
            sl.setBlock(landing.above(), Blocks.AIR.defaultBlockState(), 3);
        }
        return landing;
    }

    @Nullable
    private static BlockPos probeSafeBanishColumn(ServerLevel sl, BlockPos origin, int tx, int tz,
                                                  int minY, int ceilingCap, boolean hasCeiling) {
        BlockPos g;
        if (!hasCeiling) {
            int topY = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
            if (topY <= minY || topY >= ceilingCap) {
                return null;
            }
            g = new BlockPos(tx, topY, tz);
        } else {
            int startY = Mth.clamp(origin.getY() + 12, minY + 1, ceilingCap);
            g = snapToGround(sl, new BlockPos(tx, startY, tz), 48);
            if (g.getY() <= minY || g.getY() >= ceilingCap) {
                return null;
            }
        }
        BlockPos below = g.below();
        if (sl.getBlockState(below).getCollisionShape(sl, below).isEmpty()) {
            return null;
        }
        if (sl.getFluidState(below).is(FluidTags.LAVA) || sl.getFluidState(g).is(FluidTags.LAVA)
                || !sl.getFluidState(below).isEmpty() || !sl.getFluidState(g).isEmpty()) {
            return null;
        }
        if (sl.getBlockState(g).getCollisionShape(sl, g).isEmpty()
                && sl.getBlockState(g.above()).getCollisionShape(sl, g.above()).isEmpty()) {
            return g;
        }
        return null;
    }

    @Nullable
    private static BlockPos pickLoadedBlockOrFluid(ServerLevel sl, Player actor, double maxDist) {
        Vec3 eye = actor.getEyePosition();
        Vec3 look = actor.getLookAngle();
        if (look.lengthSqr() < 1e-6) {
            return null;
        }
        Vec3 dir = look.normalize();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int lastChunkX = Integer.MIN_VALUE;
        int lastChunkZ = Integer.MIN_VALUE;
        for (double d = 1.0; d <= maxDist; d += 0.5) {
            Vec3 p = eye.add(dir.scale(d));
            cursor.set(Mth.floor(p.x), Mth.floor(p.y), Mth.floor(p.z));
            if (cursor.getY() < sl.getMinBuildHeight() || cursor.getY() >= sl.getMaxBuildHeight()) {
                continue;
            }
            int cx = cursor.getX() >> 4;
            int cz = cursor.getZ() >> 4;
            if (cx != lastChunkX || cz != lastChunkZ) {
                if (!sl.hasChunk(cx, cz)) {
                    return null;
                }
                lastChunkX = cx;
                lastChunkZ = cz;
            }
            BlockState st = sl.getBlockState(cursor);
            if (!st.isAir() && (!st.getCollisionShape(sl, cursor).isEmpty() || !st.getFluidState().isEmpty())) {
                return cursor.immutable();
            }
        }
        return null;
    }

    private static BlockPos clampMountainToLoadedChunk(ServerLevel sl, Player actor, BlockPos candidate) {
        if (sl.isLoaded(candidate)) {
            return candidate;
        }
        Vec3 start = actor.position();
        Vec3 target = Vec3.atCenterOf(candidate);
        Vec3 delta = target.subtract(start);
        double total = delta.length();
        if (total < 1.0) {
            return actor.blockPosition();
        }
        Vec3 dir = delta.scale(1.0 / total);
        for (double dist = total - 12.0; dist >= 12.0; dist -= 12.0) {
            BlockPos stepBp = BlockPos.containing(start.add(dir.scale(dist)));
            if (sl.isLoaded(stepBp)) {
                return stepBp;
            }
        }
        return actor.blockPosition();
    }

    private static BlockPos resolveDistantMountainFallback(ServerLevel sl, Player actor) {
        Vec3 eye = actor.getEyePosition();
        Vec3 look = actor.getLookAngle().normalize();
        Vec3 projected;
        if (look.y < -0.05) {
            double planeY = actor.getY() - 2.0;
            double t = Mth.clamp((planeY - eye.y) / look.y, 32.0, 180.0);
            projected = eye.add(look.scale(t));
        } else {
            Vec3 horiz = new Vec3(look.x, 0.0, look.z);
            Vec3 dir = horiz.lengthSqr() > 1e-4 ? horiz.normalize() : new Vec3(1.0, 0.0, 0.0);
            projected = actor.position().add(dir.scale(72.0));
        }
        BlockPos clamped = clampMountainToLoadedChunk(sl, actor, BlockPos.containing(projected));
        int minY = sl.getMinBuildHeight() + 1;
        int maxY = sl.dimensionType().hasCeiling() ? 122 : sl.getMaxBuildHeight() - 2;
        if (!sl.dimensionType().hasCeiling()) {
            int topY = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, clamped.getX(), clamped.getZ());
            if (topY > minY && topY < maxY) {
                return new BlockPos(clamped.getX(), topY, clamped.getZ());
            }
        }
        return snapToGround(sl, clamped, 64);
    }

    public static void broadcastNearby(ServerLevel sl, Vec3 origin, AuthorCalligraphyVfxPacket packet) {
        broadcastNearby(sl, origin, 160.0, null, packet);
    }

    public static void broadcastNearby(ServerLevel sl, Vec3 origin, double radius,
                                       @Nullable UUID alwaysIncludeUuid, AuthorCalligraphyVfxPacket packet) {
        double rSq = radius * radius;
        for (ServerPlayer sp : sl.players()) {
            if (sp instanceof FakePlayer) {
                continue;
            }
            if ((alwaysIncludeUuid != null && alwaysIncludeUuid.equals(sp.getUUID()))
                    || sp.distanceToSqr(origin) <= rSq) {
                ModNetwork.sendToPlayer(sp, packet);
            }
        }
    }
}
