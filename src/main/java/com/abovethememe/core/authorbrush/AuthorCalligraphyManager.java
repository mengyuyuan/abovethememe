package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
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
    private static final long CAST_COOLDOWN_TICKS = 22L;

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

        ActiveCast(AuthorCalligraphySpell spell,
                   ResourceKey<Level> dimension,
                   UUID casterUuid,
                   boolean bypassPlayerEffects,
                   @Nullable UUID targetUuid,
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
        if (actor == null || actor.level().isClientSide || !(actor.level() instanceof ServerLevel sl)) {
            return false;
        }
        MinecraftServer server = sl.getServer();
        if (!ServerConfig.AUTHOR_BRUSH_ENABLED.get() || !RealityLogRewriter.hasPermission(server, actor)) {
            return false;
        }

        boolean isTestFake = actor instanceof FakePlayer;
        long now = sl.getGameTime();
        if (!isTestFake) {
            Long prev = LAST_CAST_GAME_TIME.get(actor.getUUID());
            if (prev != null && (now - prev) < CAST_COOLDOWN_TICKS) {
                return false;
            }
        }

        LivingEntity aimed = findAimedLivingGenerous(sl, actor, SPELL_RANGE);
        if (spell.requiresLivingTarget() && aimed == null) {
            actor.displayClientMessage(
                    Component.literal("⚠ 请先将准星瞄准一个生物，再右键凌空书写「" + spell.glyph() + "」")
                            .withStyle(ChatFormatting.YELLOW),
                    true);
            return false;
        }

        BlockPos impactPos;
        Vec3 targetAnchor;
        if (aimed != null) {
            targetAnchor = aimed.position().add(0.0, aimed.getBbHeight() * 0.5, 0.0);
            impactPos = snapToGround(sl, aimed.blockPosition(), 10);
        } else {
            HitResult hit = actor.pick(SPELL_RANGE, 0.0f, false);
            if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
                BlockPos hitBp = bhr.getBlockPos();
                impactPos = sl.getBlockState(hitBp).getCollisionShape(sl, hitBp).isEmpty()
                        ? snapToGround(sl, hitBp, 12)
                        : hitBp.above();
            } else {
                Vec3 ahead = actor.getEyePosition().add(actor.getLookAngle().normalize().scale(14.0));
                impactPos = snapToGround(sl, BlockPos.containing(ahead), 20);
            }
            targetAnchor = Vec3.atBottomCenterOf(impactPos);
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
                targetName,
                seed,
                writeOrigin,
                look,
                targetAnchor,
                impactPos.immutable(),
                AuthorCalligraphySpell.pickRandomMountainTheme(seed)
        );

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
                seed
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
        LivingEntity target = resolveTarget(sl, cast.targetUuid);

        switch (cast.stage) {
            case WRITING -> {
                if (target != null && target.isAlive()) {
                    cast.trackedPos = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
                    cast.impactPos = snapToGround(sl, target.blockPosition(), 10);
                    if (cast.stageTick % 3 == 0) {
                        sl.sendParticles(
                                cast.spell == AuthorCalligraphySpell.BANISH ? ParticleTypes.REVERSE_PORTAL : ParticleTypes.FLAME,
                                target.getX(), target.getY() + 0.15, target.getZ(),
                                5, 0.45, 0.1, 0.45, 0.02);
                    }
                }
                // Ink sparkles along mid-air glyph plane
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

                if (cast.stageTick >= cast.writeTicks) {
                    if (cast.spell == AuthorCalligraphySpell.BANISH) {
                        beginBanishRift(sl, actor, target, cast);
                    } else {
                        beginFallingMountain(sl, actor, target, cast);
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

                    if (!(target instanceof ServerPlayer tp && tp.getAbilities().instabuild)) {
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
                        if (dist > 0.45) {
                            Vec3 step = pull.add(swirl);
                            target.setDeltaMovement(step);
                            target.setPos(target.getX() + step.x * 0.55,
                                    target.getY() + step.y * 0.55,
                                    target.getZ() + step.z * 0.55);
                        } else {
                            target.setDeltaMovement(Vec3.ZERO);
                            target.setPos(riftCenter.x, riftCenter.y - target.getBbHeight() * 0.5, riftCenter.z);
                        }
                        target.fallDistance = 0.0f;
                        target.hurtMarked = true;
                        target.setYRot(target.getYRot() + 34.0f);
                        if (target instanceof Mob mob) {
                            mob.setTarget(null);
                            mob.getNavigation().stop();
                        }
                    }

                    sl.sendParticles(ParticleTypes.SQUID_INK, curCenter.x, curCenter.y, curCenter.z, 5, 0.45, 0.45, 0.45, 0.05);
                }

                // Battlefield gravitational wind gently dragging bystanders toward the singularity funnel
                if (cast.stageTick % 2 == 0) {
                    AABB windBox = new AABB(
                            cast.riftX - 18.0, Math.max(sl.getMinBuildHeight(), cast.riftY - 22.0), cast.riftZ - 18.0,
                            cast.riftX + 18.0, cast.riftY + 8.0, cast.riftZ + 18.0);
                    for (LivingEntity mob : sl.getEntitiesOfClass(LivingEntity.class, windBox)) {
                        if (mob == actor || mob == target || !mob.isAlive() || mob instanceof Player) {
                            continue;
                        }
                        Vec3 toRift = riftCenter.subtract(mob.position()).normalize();
                        mob.push(toRift.x * 0.09, 0.05 + frac * 0.05, toRift.z * 0.09);
                        mob.hurtMarked = true;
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
                if (!tp.getAbilities().instabuild) {
                    BlockPos safeDest = findSafeBanishTeleport(sl, tp.blockPosition(), 48.0, 72.0);
                    if (safeDest != null) {
                        tp.teleportTo(sl, safeDest.getX() + 0.5, safeDest.getY(), safeDest.getZ() + 0.5, tp.getYRot(), tp.getXRot());
                    } else {
                        tp.push((sl.getRandom().nextDouble() - 0.5) * 1.4, 0.45, (sl.getRandom().nextDouble() - 0.5) * 1.4);
                        tp.hurtMarked = true;
                    }
                    tp.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0));
                    tp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0));
                    tp.hurt(sl.damageSources().magic(), 12.0f);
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
        if (actor != null && !(actor instanceof FakePlayer)) {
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

        broadcastNearby(sl, Vec3.atCenterOf(cast.impactPos), new AuthorCalligraphyVfxPacket(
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
                    actor.teleportTo(sl, actor.getX(), footBp.getY() + 0.1, actor.getZ(), actor.getYRot(), actor.getXRot());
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
        for (LivingEntity living : crushTargets) {
            if (living instanceof Player p && (p.getAbilities().instabuild || p.isSpectator())) {
                continue;
            }
            ModMechanicSeverHandler.executeDamageCapBypassHit(
                    living,
                    sl.damageSources().fallingBlock(actor),
                    120.0f,
                    () -> false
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
            if (living instanceof Player p && (p.getAbilities().instabuild || p.isSpectator())) {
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
                living.hurt(sl.damageSources().fallingBlock(actor), 14.0f);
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

        broadcastNearby(sl, Vec3.atCenterOf(center), new AuthorCalligraphyVfxPacket(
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
    private static LivingEntity resolveTarget(ServerLevel sl, @Nullable UUID uuid) {
        if (uuid == null) {
            return null;
        }
        Entity e = sl.getEntity(uuid);
        return EntityUtils.unwrapLiving(e);
    }

    @Nullable
    public static LivingEntity findAimedLivingGenerous(ServerLevel level, Player player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(range));
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.8);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : level.getEntities(player, box)) {
            LivingEntity living = EntityUtils.unwrapLiving(e);
            if (living == null || living == player || !living.isAlive()) {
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

    @Nullable
    private static BlockPos findSafeBanishTeleport(ServerLevel sl, BlockPos origin, double minDist, double maxDist) {
        int minY = sl.getMinBuildHeight() + 2;
        int ceilingCap = sl.dimensionType().hasCeiling() ? 122 : sl.getMaxBuildHeight() - 3;
        for (int attempt = 0; attempt < 8; attempt++) {
            double ang = sl.getRandom().nextDouble() * Math.PI * 2.0;
            double dist = minDist + sl.getRandom().nextDouble() * (maxDist - minDist);
            int tx = Mth.floor(origin.getX() + Math.cos(ang) * dist);
            int tz = Mth.floor(origin.getZ() + Math.sin(ang) * dist);
            int startY = Math.min(ceilingCap, Math.max(minY + 1, origin.getY() + 12));
            BlockPos probe = new BlockPos(tx, startY, tz);
            if (!sl.isLoaded(probe)) {
                continue;
            }
            BlockPos g = snapToGround(sl, probe, 32);
            if (g.getY() <= minY || g.getY() >= ceilingCap) {
                continue;
            }
            BlockPos below = g.below();
            if (sl.getBlockState(below).getCollisionShape(sl, below).isEmpty()) {
                continue;
            }
            if (sl.getFluidState(below).is(FluidTags.LAVA) || sl.getFluidState(g).is(FluidTags.LAVA)) {
                continue;
            }
            if (sl.getBlockState(g).getCollisionShape(sl, g).isEmpty()
                    && sl.getBlockState(g.above()).getCollisionShape(sl, g.above()).isEmpty()) {
                return g;
            }
        }
        return null;
    }

    private static void broadcastNearby(ServerLevel sl, Vec3 origin, AuthorCalligraphyVfxPacket packet) {
        for (ServerPlayer sp : sl.players()) {
            if (sp instanceof FakePlayer) {
                continue;
            }
            if (sp.distanceToSqr(origin) <= 160.0 * 160.0) {
                ModNetwork.sendToPlayer(sp, packet);
            }
        }
    }
}
