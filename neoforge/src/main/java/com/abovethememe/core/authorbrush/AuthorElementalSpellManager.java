package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import com.abovethememe.util.EntityUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative runtime engine for the 7 new Author's Brush Calligraphy Spells:
 * WATER, WIND, FIRE, IMPRISON, LIGHTNING, DEATH, LIFE.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class AuthorElementalSpellManager {

    private static final int WATER_DOMAIN_TICKS = 76;
    private static final double WATER_DOMAIN_RADIUS = 16.0;
    private static final float WATER_VISUAL_RADIUS = 16.0f;
    private static final int WIND_FLAY_TICKS = 110;
    private static final double WIND_HURRICANE_LENGTH = 26.0;
    private static final double WIND_HURRICANE_HALF_WIDTH = 12.0;
    private static final double FIRE_SPLASH_RADIUS = 3.2;
    private static final int FIRE_ASH_TICKS = 96;
    private static final int LIGHTNING_DRAGON_DIVE_TICKS = 34;
    private static final int LIGHTNING_DRAGON_VFX_TICKS = 66;
    private static final int LIGHTNING_SNAKE_TICKS = 86;
    private static final double LIGHTNING_SNAKE_RADIUS = 18.0;
    private static final float LIGHTNING_VISUAL_RADIUS = 22.0f;
    private static final int DEATH_ENTITY_TICKS = 72;
    private static final int DEATH_BLOCK_TICKS = 60;
    private static final int DEATH_SKY_TICKS = 160;
    private static final int LIFE_RECONSTRUCT_TICKS = 76;

    public enum DeathMode {
        NONE,
        PLAYER,
        ENTITY,
        BLOCK,
        SKY
    }

    public record DeathTargetInfo(
            DeathMode mode,
            @Nullable LivingEntity entity,
            @Nullable BlockPos blockPos,
            @Nullable BlockState blockState,
            String wireCustomText,
            String serverReadableLabel
    ) {
        public static final DeathTargetInfo NONE = new DeathTargetInfo(DeathMode.NONE, null, null, null, "", "");
    }

    private interface ActiveElemental {
        boolean tick(ServerLevel sl);

        ResourceKey<Level> dimension();
    }

    private static final List<ActiveElemental> ACTIVE = new ArrayList<>();
    private static final Map<UUID, Boolean> DEATH_SAVED_NOGRAVITY = new ConcurrentHashMap<>();
    private static final Set<UUID> LIFE_TEMP_INVULN = ConcurrentHashMap.newKeySet();

    private AuthorElementalSpellManager() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        clearAll();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        MinecraftServer server = event.getServer();
        if (server == null) {
            return;
        }
        List<ActiveElemental> snap;
        synchronized (AuthorElementalSpellManager.class) {
            snap = new ArrayList<>(ACTIVE);
        }
        for (ActiveElemental eff : snap) {
            ServerLevel sl = server.getLevel(eff.dimension());
            if (sl == null) {
                continue;
            }
            if (eff instanceof DeathEntityEffect de && de.capturedNoGravity) {
                LivingEntity target = resolveLiving(sl, de.targetUuid, de.ref);
                if (target != null && !target.isRemoved()) {
                    target.setNoGravity(de.savedNoGravity);
                }
                DEATH_SAVED_NOGRAVITY.remove(de.targetUuid);
                de.capturedNoGravity = false;
            } else if (eff instanceof LifeReconstructEffect le && le.spawnedRef != null) {
                LivingEntity restored = le.spawnedRef.get();
                if (restored != null && !restored.isRemoved()) {
                    restored.setInvulnerable(false);
                    LIFE_TEMP_INVULN.remove(restored.getUUID());
                }
            }
        }
        for (ServerLevel sl : server.getAllLevels()) {
            for (var entry : DEATH_SAVED_NOGRAVITY.entrySet()) {
                Entity ent = sl.getEntity(entry.getKey());
                if (ent instanceof LivingEntity living && !living.isRemoved()) {
                    living.setNoGravity(entry.getValue());
                }
            }
            for (UUID uid : LIFE_TEMP_INVULN) {
                Entity ent = sl.getEntity(uid);
                if (ent instanceof LivingEntity living && !living.isRemoved()) {
                    living.setInvulnerable(false);
                }
            }
        }
        clearAll();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clearAll();
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof LivingEntity living)) {
            return;
        }
        DawnBook.removed(living);
        UUID uid = living.getUUID();
        Boolean savedNoGrav = DEATH_SAVED_NOGRAVITY.remove(uid);
        if (savedNoGrav != null) {
            living.setNoGravity(savedNoGrav);
        }
        if (LIFE_TEMP_INVULN.remove(uid)) {
            living.setInvulnerable(false);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        cleanupTempPlayerFlags(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        cleanupTempPlayerFlags(event.getEntity());
    }

    private static void cleanupTempPlayerFlags(Player player) {
        if (player == null) {
            return;
        }
        UUID uid = player.getUUID();
        Boolean savedNoGrav = DEATH_SAVED_NOGRAVITY.remove(uid);
        if (savedNoGrav != null) {
            player.setNoGravity(savedNoGrav);
        }
        if (LIFE_TEMP_INVULN.remove(uid)) {
            player.setInvulnerable(false);
        }
    }

    public static synchronized void clearAll() {
        ACTIVE.clear();
        DEATH_SAVED_NOGRAVITY.clear();
        LIFE_TEMP_INVULN.clear();
    }

    public static synchronized int getActiveCount() {
        return ACTIVE.size();
    }

    /**
     * Pure deterministic formatter for 「〇〇 寿尽」 text (Player ID for players, target name for entities/blocks, 天穹 for sky).
     */
    public static String formatDeathText(@Nullable String targetName, boolean isSky) {
        if (isSky || targetName == null || targetName.isBlank()) {
            return "天穹 寿尽";
        }
        return targetName.trim() + " 寿尽";
    }

    public static String formatDeathCalligraphyText(@Nullable LivingEntity aimedEntity,
                                                    @Nullable BlockState aimedBlock,
                                                    boolean isSky) {
        if (aimedEntity instanceof Player p) {
            return formatDeathText(p.getGameProfile().getName(), false);
        }
        if (aimedEntity != null) {
            return formatDeathText(aimedEntity.getDisplayName().getString(), false);
        }
        if (aimedBlock != null && !aimedBlock.isAir()) {
            return formatDeathText(aimedBlock.getBlock().getName().getString(), false);
        }
        return formatDeathText(null, true);
    }

    public static DeathTargetInfo resolveDeathTarget(ServerLevel sl, ServerPlayer actor,
                                                       @Nullable LivingEntity explicitTarget) {
        LivingEntity living = null;
        if (explicitTarget != null && explicitTarget != actor && explicitTarget.isAlive()
                && ConceptKnifeDispatcher.canPlayerConceptAttack(actor, explicitTarget)) {
            living = explicitTarget;
        }
        if (living == null) {
            living = AuthorCalligraphyManager.findAimedLivingGenerous(sl, actor, 64.0);
        }
        if (living != null) {
            if (living instanceof ServerPlayer sp) {
                String playerId = sp.getGameProfile().getName();
                String label = formatDeathText(playerId, false);
                return new DeathTargetInfo(DeathMode.PLAYER, sp, null, null, "@raw:" + label, label);
            }
            String fallbackName = living.getDisplayName().getString();
            String label = formatDeathText(fallbackName, false);
            return new DeathTargetInfo(DeathMode.ENTITY, living, null, null, "@entity:" + fallbackName, label);
        }

        HitResult hit = actor.pick(64.0, 0.0f, false);
        if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos bp = bhr.getBlockPos();
            BlockState state = sl.getBlockState(bp);
            if (!state.isAir()) {
                ResourceLocation rl = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
                String regId = rl != null ? rl.toString() : "minecraft:stone";
                String fallbackName = state.getBlock().getName().getString();
                String label = formatDeathText(fallbackName, false);
                return new DeathTargetInfo(DeathMode.BLOCK, null, bp.immutable(), state,
                        "@block:" + regId + "|" + fallbackName, label);
            }
        }

        String skyLabel = formatDeathText(null, true);
        return new DeathTargetInfo(DeathMode.SKY, null, null, null, "@raw:" + skyLabel, skyLabel);
    }

    public static boolean beginElementalEffect(ServerLevel sl,
                                               @Nullable ServerPlayer actor,
                                               @Nullable LivingEntity target,
                                               AuthorCalligraphySpell spell,
                                               UUID casterUuid,
                                               @Nullable UUID targetUuid,
                                               Vec3 anchorPos,
                                               BlockPos impactPos,
                                               long seed,
                                               DeathTargetInfo deathInfo) {
        return beginElementalEffect(sl, actor, target, spell, casterUuid, targetUuid, anchorPos,
                impactPos, seed, deathInfo, null);
    }

    static boolean beginElementalEffect(ServerLevel sl,
                                               @Nullable ServerPlayer actor,
                                               @Nullable LivingEntity target,
                                               AuthorCalligraphySpell spell,
                                               UUID casterUuid,
                                               @Nullable UUID targetUuid,
                                               Vec3 anchorPos,
                                               BlockPos impactPos,
                                               long seed,
                                               DeathTargetInfo deathInfo,
                                               @Nullable FireContact fireContact) {
        Vec3 look = actor != null ? actor.getLookAngle().normalize() : new Vec3(0, 0, 1);
        switch (spell) {
            case WATER -> {
                if (sl.dimension().equals(AbyssalOceanManager.ABYSSAL_OCEAN_KEY) && actor != null && !(actor instanceof FakePlayer)) {
                    return AbyssalOceanManager.beginPlunge(sl, actor, casterUuid, target, actor.position());
                }
                if (target == null || !target.isAlive()) {
                    sl.playSound(null, BlockPos.containing(anchorPos), SoundEvents.AMBIENT_UNDERWATER_ENTER, SoundSource.PLAYERS, 1.4f, 0.85f);
                    sl.playSound(null, BlockPos.containing(anchorPos), SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 1.6f, 0.62f);
                    AuthorCalligraphyManager.broadcastNearby(sl, anchorPos, new AuthorCalligraphyVfxPacket(
                            AuthorCalligraphyVfxPacket.PHASE_WATER_SUBMERGE,
                            spell.ordinal(), casterUuid, -1,
                            anchorPos.x, anchorPos.y, anchorPos.z,
                            WATER_VISUAL_RADIUS, 28.0f, 0f, WATER_DOMAIN_TICKS, seed));
                    addActive(new OverworldWaterVortexEffect(sl.dimension(), casterUuid, anchorPos));
                    return true;
                }
                Vec3 center = target.position();
                sl.playSound(null, BlockPos.containing(center), SoundEvents.AMBIENT_UNDERWATER_ENTER, SoundSource.PLAYERS, 1.4f, 0.85f);
                sl.playSound(null, BlockPos.containing(center), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 1.3f, 0.62f);
                if (AbyssalOceanManager.beginPlunge(sl, actor, casterUuid, target, center)) {
                    addActive(new OverworldWaterVortexEffect(sl.dimension(), casterUuid, center));
                    return true;
                }
                AuthorCalligraphyManager.broadcastNearby(sl, center, new AuthorCalligraphyVfxPacket(
                        AuthorCalligraphyVfxPacket.PHASE_WATER_SUBMERGE,
                        spell.ordinal(), casterUuid, target.getId(),
                        center.x, center.y, center.z,
                        WATER_VISUAL_RADIUS, 28.0f, 0f, WATER_DOMAIN_TICKS, seed));
                addActive(new WaterDomainEffect(sl.dimension(), casterUuid, target.getUUID(), target, center));
                addActive(new OverworldWaterVortexEffect(sl.dimension(), casterUuid, center));
                return true;
            }
            case WIND -> {
                Vec3 horizLook = new Vec3(look.x, 0.0, look.z);
                if (horizLook.lengthSqr() < 1e-4) {
                    horizLook = new Vec3(1.0, 0.0, 0.0);
                } else {
                    horizLook = horizLook.normalize();
                }
                Vec3 origin = target != null
                        ? target.position()
                        : Vec3.atBottomCenterOf(impactPos).add(horizLook.scale(2.5));
                sl.playSound(null, BlockPos.containing(origin), SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 1.8f, 1.15f);
                sl.playSound(null, BlockPos.containing(origin), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 1.7f, 0.62f);
                AuthorCalligraphyManager.broadcastNearby(sl, origin, new AuthorCalligraphyVfxPacket(
                        AuthorCalligraphyVfxPacket.PHASE_WIND_FLAY,
                        spell.ordinal(), casterUuid, -1,
                        origin.x, origin.y, origin.z,
                        (float) horizLook.x, 0f, (float) horizLook.z, WIND_FLAY_TICKS, seed));
                WindHurricaneEffect hurricane = new WindHurricaneEffect(sl.dimension(), casterUuid, origin, horizLook, seed);
                hurricane.sweepAndCatch(sl);
                addActive(hurricane);
                return true;
            }
            case FIRE -> {
                // Do not turn a lost entity lock into a destructive ground strike.
                if (targetUuid != null && (target == null || !target.isAlive() || target.isRemoved()
                        || target.level() != sl || !targetUuid.equals(target.getUUID()))) return false;
                if (target != null && target.isAlive()) {
                    if (!ConceptKnifeDispatcher.canPlayerConceptAttack(actor, target)) return false;
                    if (isBurningToAsh(target.getUUID())) return true;
                    FireContact contact = fireContact != null ? fireContact : actor != null
                            ? FireContact.aim(target, actor.getEyePosition(), look)
                            : FireContact.aim(target, target.getBoundingBox().getCenter().subtract(look.scale(target.getBbWidth()+1)), look);
                    sl.playSound(null, target.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.4f, 0.72f);
                    sl.playSound(null, target.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.2f, 0.65f);
                    ignite(sl, casterUuid, target, contact, seed);
                    Vec3 spark = contact.world(target);

                    // Splash ignition onto up to 6 nearby living creatures within 3.2 blocks
                    int splashed = 0;
                    Set<LivingEntity> splashSeen = new HashSet<>();
                    AABB splashBox = target.getBoundingBox().inflate(FIRE_SPLASH_RADIUS);
                    for (Entity e : sl.getEntities(actor, splashBox)) {
                        LivingEntity adj = EntityUtils.unwrapLiving(e);
                        if (adj != null && adj != actor && adj != target && adj.isAlive()
                                && splashSeen.add(adj)
                                && adj.distanceToSqr(target) <= FIRE_SPLASH_RADIUS * FIRE_SPLASH_RADIUS
                                && ConceptKnifeDispatcher.canPlayerConceptAttack(actor, adj)) {
                            if (isBurningToAsh(adj.getUUID())) continue;
                            ignite(sl, casterUuid, adj, FireContact.aim(adj, spark,
                                    adj.getBoundingBox().getCenter().subtract(spark)), seed ^ (adj.getId() * 31L));
                            if (++splashed >= 6) break;
                        }
                    }

                    // Ignite local flammable/breakable blocks around the burning entity
                    List<BlockPos> nearBlocks = collectFireBurnBlocks(sl, target.blockPosition(), 1, 7);
                    if (!nearBlocks.isEmpty()) {
                        startFireBlockCluster(sl, actor, casterUuid, nearBlocks, seed ^ 0x424C4B31L, false);
                    }
                    return true;
                }

                // Block / ground target mode: burn blocks & nearby entities in place to ash
                BlockPos originBp = !sl.getBlockState(impactPos).isAir() ? impactPos : impactPos.below();
                Vec3 originCenter = Vec3.atCenterOf(originBp);
                sl.playSound(null, originBp, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.4f, 0.72f);
                sl.playSound(null, originBp, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.2f, 0.65f);

                List<BlockPos> burnBlocks = collectFireBurnBlocks(sl, originBp, 2, 19);
                if (!burnBlocks.isEmpty()) {
                    startFireBlockCluster(sl, actor, casterUuid, burnBlocks, seed, true);
                } else {
                    AuthorCalligraphyManager.broadcastNearby(sl, anchorPos, new AuthorCalligraphyVfxPacket(
                            AuthorCalligraphyVfxPacket.PHASE_FIRE_ASH,
                            spell.ordinal(), casterUuid, -1,
                            anchorPos.x, anchorPos.y, anchorPos.z,
                            (float) look.x, (float) look.y, (float) look.z, FIRE_ASH_TICKS, seed));
                }

                int ignited = 0;
                Set<LivingEntity> fireSeen = new HashSet<>();
                AABB fireBox = new AABB(originCenter, originCenter).inflate(FIRE_SPLASH_RADIUS);
                for (Entity e : sl.getEntities(actor, fireBox)) {
                    LivingEntity adj = EntityUtils.unwrapLiving(e);
                    if (adj != null && adj != actor && adj.isAlive()
                            && fireSeen.add(adj)
                            && adj.distanceToSqr(originCenter) <= FIRE_SPLASH_RADIUS * FIRE_SPLASH_RADIUS
                            && ConceptKnifeDispatcher.canPlayerConceptAttack(actor, adj)) {
                        if (isBurningToAsh(adj.getUUID())) continue;
                        ignite(sl, casterUuid, adj, FireContact.aim(adj, originCenter,
                                adj.getBoundingBox().getCenter().subtract(originCenter)), seed ^ (adj.getId() * 31L));
                        if (++ignited >= 6) break;
                    }
                }
                return true;
            }
            case IMPRISON -> {
                if (target == null || !target.isAlive()) {
                    return false;
                }
                return VoidPrisonManager.imprison(sl, actor, target, seed);
            }
            case LIGHTNING -> {
                Vec3 hitPos = target != null
                        ? target.position().add(0.0, target.getBbHeight() * 0.4, 0.0)
                        : Vec3.atBottomCenterOf(impactPos);
                sl.playSound(null, BlockPos.containing(hitPos), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 2.0f, 0.75f);
                sl.playSound(null, BlockPos.containing(hitPos), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.5f, 1.25f);
                AuthorCalligraphyManager.broadcastNearby(sl, hitPos, new AuthorCalligraphyVfxPacket(
                        AuthorCalligraphyVfxPacket.PHASE_LIGHTNING_DRAGON,
                        spell.ordinal(), casterUuid, target != null ? target.getId() : -1,
                        hitPos.x, hitPos.y, hitPos.z,
                        LIGHTNING_VISUAL_RADIUS, 0f, 0f, LIGHTNING_DRAGON_VFX_TICKS, seed));
                addActive(new LightningDragonEffect(sl.dimension(), casterUuid, targetUuid, target, hitPos, seed));
                return true;
            }
            case DEATH -> {
                DeathMode mode = deathInfo != null ? deathInfo.mode() : DeathMode.SKY;
                if (mode == DeathMode.ENTITY || mode == DeathMode.PLAYER) {
                    LivingEntity dt = target != null ? target : (deathInfo != null ? deathInfo.entity() : null);
                    if (dt == null || dt.isRemoved()) {
                        BlockPos ap = BlockPos.containing(anchorPos);
                        sl.playSound(null, ap, SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.15f, 0.55f);
                        sl.playSound(null, ap, SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.55f, 0.48f);
                        String wireText = deathInfo != null ? deathInfo.wireCustomText() : "@raw:寿尽";
                        AuthorCalligraphyManager.broadcastNearby(sl, anchorPos, new AuthorCalligraphyVfxPacket(
                                AuthorCalligraphyVfxPacket.PHASE_DEATH_ENTITY_ASH,
                                spell.ordinal(), casterUuid, -1,
                                anchorPos.x, anchorPos.y, anchorPos.z,
                                0.9f, 1.8f, 0f, DEATH_ENTITY_TICKS, seed,
                                wireText));
                        return true;
                    }
                    sl.playSound(null, dt.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.15f, 0.55f);
                    sl.playSound(null, dt.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.55f, 0.48f);
                    AuthorCalligraphyManager.broadcastNearby(sl, dt.position(), new AuthorCalligraphyVfxPacket(
                            AuthorCalligraphyVfxPacket.PHASE_DEATH_ENTITY_ASH,
                            spell.ordinal(), casterUuid, dt.getId(),
                            dt.getX(), dt.getY(), dt.getZ(),
                            dt.getBbWidth(), dt.getBbHeight(), 0f, DEATH_ENTITY_TICKS, seed,
                            deathInfo.wireCustomText()));
                    if (!hasActiveDeathEffect(dt.getUUID())) {
                        addActive(new DeathEntityEffect(sl.dimension(), casterUuid, dt.getUUID(), dt, deathInfo.serverReadableLabel()));
                    }
                    return true;
                }
                if (mode == DeathMode.BLOCK && deathInfo.blockPos() != null) {
                    BlockPos bp = deathInfo.blockPos();
                    BlockState state = sl.isLoaded(bp) ? sl.getBlockState(bp) : Blocks.AIR.defaultBlockState();
                    ResourceLocation rl = !state.isAir() ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()) : null;
                    String regId = rl != null ? rl.toString() : "minecraft:stone";
                    int mapCol = (!state.isAir() && sl.isLoaded(bp)) ? state.getMapColor(sl, bp).col : 0x8A8A8A;
                    if (mapCol == 0) {
                        mapCol = 0x8A8A8A;
                    }
                    float br = ((mapCol >> 16) & 0xFF) / 255.0f;
                    float bg = ((mapCol >> 8) & 0xFF) / 255.0f;
                    float bb = (mapCol & 0xFF) / 255.0f;
                    sl.playSound(null, bp, SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.5f, 0.55f);
                    sl.playSound(null, bp, SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.55f, 0.52f);
                    AuthorCalligraphyManager.broadcastNearby(sl, Vec3.atCenterOf(bp), new AuthorCalligraphyVfxPacket(
                            AuthorCalligraphyVfxPacket.PHASE_DEATH_BLOCK_ASH,
                            spell.ordinal(), casterUuid, -1,
                            bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5,
                            br, bg, bb, DEATH_BLOCK_TICKS, seed, regId));
                    addActive(new DeathBlockEffect(sl.dimension(), casterUuid, bp, deathInfo.serverReadableLabel(), seed));
                    return true;
                }
                // SKY mode: 天穹 寿尽
                Vec3 center = actor != null ? actor.position() : anchorPos;
                sl.playSound(null, BlockPos.containing(center), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 1.6f, 0.52f);
                sl.playSound(null, BlockPos.containing(center), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.8f, 0.45f);
                AuthorCalligraphyManager.broadcastNearby(sl, center, new AuthorCalligraphyVfxPacket(
                        AuthorCalligraphyVfxPacket.PHASE_DEATH_SKY_WITHER,
                        spell.ordinal(), casterUuid, -1,
                        center.x, center.y + 42.0, center.z,
                        0f, 0f, 0f, DEATH_SKY_TICKS, seed, "天穹 寿尽"));
                RealityLogLedger.appendEntry(
                        RealityLogEntry.Category.STORY,
                        "凌空朱批「死」：天穹 寿尽 —— 天幕裂灰飞入笔尖",
                        false,
                        sl.dimension().location().toString(),
                        BlockPos.containing(center),
                        List.of(),
                        new CompoundTag()
                );
                return true;
            }
            case LIFE -> {
                Vec3 center = target != null ? target.position() : Vec3.atBottomCenterOf(impactPos);
                // Gentle emerald rebirth pulse: heal allies & nudge nearby hostiles outward
                AABB pulseBox = new AABB(center, center).inflate(10.0, 5.0, 10.0);
                Set<LivingEntity> pulseSeen = new HashSet<>();
                for (Entity raw : sl.getEntities((Entity) null, pulseBox)) {
                    LivingEntity le = EntityUtils.unwrapLiving(raw);
                    if (le == null || !le.isAlive() || le.isRemoved() || !pulseSeen.add(le) || le.distanceToSqr(center) > 100.0) {
                        continue;
                    }
                    if (le == actor || le instanceof Animal || le instanceof AbstractVillager
                            || (le instanceof TamableAnimal tam && tam.isTame())
                            || (le instanceof Player p && actor != null && !actor.canHarmPlayer(p))) {
                        le.heal(8.0f);
                    } else if ((le instanceof Monster || (le instanceof Player p && actor != null && actor.canHarmPlayer(p)))
                            && ConceptKnifeDispatcher.canPlayerConceptAttack(actor, le)) {
                        Vec3 out = le.position().subtract(center);
                        Vec3 hOut = new Vec3(out.x, 0.0, out.z);
                        Vec3 dir = hOut.lengthSqr() > 1e-4 ? hOut.normalize() : new Vec3(1.0, 0.0, 0.0);
                        le.setDeltaMovement(dir.x * 0.55, Math.max(le.getDeltaMovement().y, 0.24), dir.z * 0.55);
                        le.hurtMarked = true;
                    }
                }
                List<CalligraphyDeathLedger.DeathRecord> dead = CalligraphyDeathLedger.consumeEligibleDeaths(
                        sl, center, CalligraphyDeathLedger.RESURRECT_RADIUS,
                        System.currentTimeMillis(), CalligraphyDeathLedger.MAX_RECORDS);
                AuthorCalligraphyManager.broadcastNearby(sl, center, new AuthorCalligraphyVfxPacket(
                        AuthorCalligraphyVfxPacket.PHASE_LIFE_RECONSTRUCT,
                        spell.ordinal(), casterUuid, -1,
                        center.x, center.y, center.z,
                        1.4f, 2.0f, 0f, LIFE_RECONSTRUCT_TICKS, seed));
                if (dead.isEmpty()) {
                    if (actor != null && !(actor instanceof FakePlayer)) {
                        actor.displayClientMessage(Component.literal("✦ 周围"
                                        + (int) CalligraphyDeathLedger.RESURRECT_RADIUS
                                        + "格内在过去30分钟内暂无死亡生物记录")
                                .withStyle(ChatFormatting.GREEN), true);
                    }
                    sl.playSound(null, BlockPos.containing(center), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.1f, 0.9f);
                    return true;
                }

                sl.playSound(null, BlockPos.containing(center), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.4f, 1.15f);
                sl.playSound(null, BlockPos.containing(center), SoundEvents.MOSS_PLACE, SoundSource.PLAYERS, 1.5f, 0.85f);
                for (int i = 0; i < dead.size(); i++) {
                    CalligraphyDeathLedger.DeathRecord rec = dead.get(i);
                    long recSeed = seed ^ (i * 0x9E3779B97F4A7C15L);
                    int delay = (i / CalligraphyDeathLedger.MAX_RESURRECT_PER_CAST) * 20;
                    addActive(new LifeReconstructEffect(sl.dimension(), casterUuid, rec, recSeed, delay, seed));
                }
                RealityLogLedger.appendEntry(
                        RealityLogEntry.Category.STORY,
                        "凌空朱批「生」：绿光开始重构 " + dead.size() + " 个30分钟内逝去的生命",
                        false,
                        sl.dimension().location().toString(),
                        BlockPos.containing(center),
                        List.of(),
                        new CompoundTag()
                );
                if (actor != null && !(actor instanceof FakePlayer)) {
                    actor.displayClientMessage(Component.literal("✦ 「生」之绿光绽放 · 正在重构复活 "
                                    + dead.size() + " 个生物！")
                            .withStyle(ChatFormatting.GREEN), true);
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private static void ignite(ServerLevel level, UUID caster, LivingEntity target, FireContact hit, long seed) {
        AuthorCalligraphyManager.broadcastNearby(level, target.position(), new AuthorCalligraphyVfxPacket(
                AuthorCalligraphyVfxPacket.PHASE_FIRE_ASH, AuthorCalligraphySpell.FIRE.ordinal(),
                caster, target.getId(), target.getX(), target.getY(), target.getZ(),
                hit.x(), hit.y(), hit.z(), FIRE_ASH_TICKS, seed, FireContact.TAG));
        addActive(new FireAshEffect(level.dimension(), caster, target.getUUID(), target));
    }

    private static synchronized void addActive(ActiveElemental e) {
        ACTIVE.add(e);
    }

    // A burning patch can hurt a bystander. It must not double-hit a creature whose
    // body is already being consumed by the fire that created the patch.
    private static synchronized boolean isBurningToAsh(UUID targetUuid) {
        for (ActiveElemental e : ACTIVE) {
            if (e instanceof FireAshEffect fire && targetUuid.equals(fire.targetUuid)) return true;
        }
        return false;
    }

    private static synchronized boolean hasActiveDeathEffect(UUID targetUuid) {
        for (ActiveElemental e : ACTIVE) {
            if (e instanceof DeathEntityEffect de && targetUuid.equals(de.targetUuid)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        tickServer(event.getServer());
    }

    public static void tickServer(@Nullable MinecraftServer server) {
        if (server == null) {
            return;
        }
        List<ActiveElemental> snap;
        synchronized (AuthorElementalSpellManager.class) {
            if (ACTIVE.isEmpty()) {
                return;
            }
            snap = new ArrayList<>(ACTIVE);
        }
        List<ActiveElemental> finished = new ArrayList<>();
        for (ActiveElemental e : snap) {
            ServerLevel sl = server.getLevel(e.dimension());
            if (sl == null || e.tick(sl)) {
                finished.add(e);
            }
        }
        if (!finished.isEmpty()) {
            synchronized (AuthorElementalSpellManager.class) {
                ACTIVE.removeAll(finished);
            }
        }
    }

    // Keep even a low-health mob present until the visible erosion front reaches it.
    private static void applyErosionDamage(ServerLevel sl, LivingEntity target, float initialHealth, float fraction) {
        float damage = Math.min(initialHealth * fraction, target.getHealth() - 0.5f);
        if (damage > 0) applyElementalDamage(sl, target, sl.damageSources().magic(), damage);
    }

    static void applyElementalDamage(ServerLevel sl, LivingEntity target, DamageSource source, float amount) {
        if (target == null || !target.isAlive() || target.isRemoved()) {
            return;
        }
        if (target instanceof Player p && p.isSpectator()) {
            return;
        }
        target.invulnerableTime = 0;
        ModMechanicSeverHandler.executeConceptBypassHit(target, source, amount, () -> target.hurt(source, amount), true);
    }

    static void finishDissolvedEntity(ServerLevel sl, LivingEntity target, DamageSource source) {
        finishDissolvedEntity(sl, target, source, true);
    }

    static void finishDissolvedEntity(ServerLevel sl, LivingEntity target, DamageSource source, boolean instantDiscardAfterKill) {
        if (target == null || target.isRemoved()) {
            return;
        }
        if (target instanceof Player p) {
            if (!p.isSpectator()) {
                killAuthoritatively(sl, p, source);
            }
            return;
        }
        if (target instanceof EnderDragon dragon && sl.getDragonFight() != null) {
            dragon.setHealth(0.0f);
            sl.getDragonFight().setDragonKilled(dragon);
        }
        float lethal = Math.max(500.0f, target.getMaxHealth() * 10.0f);
        applyElementalDamage(sl, target, source, lethal);
        if (target.isAlive() && !target.isRemoved()) {
            CalligraphyDeathLedger.recordDeath(sl, target, System.currentTimeMillis());
            com.abovethememe.core.egg.EggBond.died(target);
            if (target.isMultipartEntity() && target.getParts() != null) {
                for (PartEntity<?> part : target.getParts()) {
                    if (part != null && !part.isRemoved()) {
                        part.discard();
                    }
                }
            }
            RealityLogRewriter.forceDiscardOrKillBoss(sl, target);
            if (!target.isRemoved()) {
                target.discard();
            }
        } else if (instantDiscardAfterKill && !target.isRemoved()) {
            if (target.isMultipartEntity() && target.getParts() != null) {
                for (PartEntity<?> part : target.getParts()) {
                    if (part != null && !part.isRemoved()) {
                        part.discard();
                    }
                }
            }
            target.discard();
        }
    }

    static boolean isNetherPortalBlock(ServerLevel sl, BlockPos bp, BlockState st) {
        if (!st.is(Blocks.OBSIDIAN)) {
            return st.is(Blocks.NETHER_PORTAL);
        }
        for (Direction d : Direction.values()) {
            BlockPos nb = bp.relative(d);
            if (sl.isLoaded(nb) && sl.getBlockState(nb).is(Blocks.NETHER_PORTAL)) {
                return true;
            }
        }
        return false;
    }

    static boolean canRemoveEnvBlock(ServerLevel sl, BlockPos bp, BlockState st) {
        return !st.isAir()
                && st.getFluidState().isEmpty()
                && st.getDestroySpeed(sl, bp) >= 0.0f
                && sl.getBlockEntity(bp) == null
                && !AuthorBlockAnnotationManager.isIndestructible(sl, bp)
                && !isNetherPortalBlock(sl, bp, st)
                && !VoidPrisonManager.isPosInsideAnyPrison(sl, bp);
    }

    static boolean isWindUprootableFoliage(BlockState st) {
        return st.is(BlockTags.LEAVES)
                || st.is(BlockTags.FLOWERS)
                || st.getBlock() instanceof BushBlock
                || st.getBlock() instanceof SnowLayerBlock
                || st.getBlock() instanceof VineBlock;
    }

    static boolean isWaterUprootablePlant(BlockState st) {
        return st.getBlock() instanceof BushBlock
                || st.getBlock() instanceof TallGrassBlock
                || st.getBlock() instanceof SnowLayerBlock;
    }

    private static void killAuthoritatively(ServerLevel sl, LivingEntity target, net.minecraft.world.damagesource.DamageSource source) {
        if (target == null || target.isRemoved()) {
            return;
        }
        if (target instanceof Player p && p.isSpectator()) {
            return;
        }
        if (target instanceof EnderDragon dragon && sl.getDragonFight() != null) {
            dragon.setHealth(0.0f);
            sl.getDragonFight().setDragonKilled(dragon);
        }
        float lethal = Math.max(500.0f, target.getMaxHealth() * 10.0f);
        ModMechanicSeverHandler.executeConceptBypassHit(target, source, lethal, () -> target.hurt(source, lethal), true);
        if (target.isAlive() && !target.isRemoved()) {
            if (target instanceof ServerPlayer) {
                ModMechanicSeverHandler.forceConceptKill(target, source);
                if (target.isAlive() && !target.isRemoved()) {
                    ModMechanicSeverHandler.runWithArcaneBypass(target, target::kill);
                }
            } else {
                RealityLogRewriter.forceDiscardOrKillBoss(sl, target);
                if (target.isAlive() && !target.isRemoved()) {
                    target.kill();
                }
            }
        }
    }

    @Nullable
    private static LivingEntity resolveLiving(ServerLevel sl, @Nullable UUID uuid, @Nullable WeakReference<LivingEntity> ref) {
        if (uuid != null) {
            Entity e = sl.getEntity(uuid);
            LivingEntity u = EntityUtils.unwrapLiving(e);
            if (u != null) {
                return u;
            }
            ServerPlayer sp = sl.getServer().getPlayerList().getPlayer(uuid);
            if (sp != null && sp.level() == sl) {
                return sp;
            }
        }
        if (ref != null) {
            LivingEntity r = ref.get();
            if (r != null && r.level() == sl && !r.isRemoved()) {
                return r;
            }
        }
        return null;
    }

    private static final class WaterDomainEffect implements ActiveElemental {
        final ResourceKey<Level> dim;
        final UUID casterUuid;
        final UUID targetUuid;
        final WeakReference<LivingEntity> ref;
        final Vec3 center;
        int tick = 0;

        WaterDomainEffect(ResourceKey<Level> dim, UUID casterUuid, UUID targetUuid, LivingEntity target, Vec3 center) {
            this.dim = dim;
            this.casterUuid = casterUuid;
            this.targetUuid = targetUuid;
            this.ref = new WeakReference<>(target);
            this.center = center;
        }

        @Override
        public ResourceKey<Level> dimension() {
            return dim;
        }

        @Override
        public boolean tick(ServerLevel sl) {
            tick++;
            LivingEntity target = resolveLiving(sl, targetUuid, ref);
            if (target == null || !target.isAlive() || target.isRemoved()) {
                return tick >= 24;
            }
            ServerPlayer actor = sl.getServer().getPlayerList().getPlayer(casterUuid);
            if (!ConceptKnifeDispatcher.canPlayerConceptAttack(actor, target)) {
                return true;
            }
            target.clearFire();
            double swirl = tick * 0.25;
            Vec3 pin = new Vec3(center.x + Math.cos(swirl) * 0.9, center.y + 0.5, center.z + Math.sin(swirl) * 0.9);
            Vec3 pull = pin.subtract(target.position()).scale(0.32);
            target.setDeltaMovement(pull.x, Mth.clamp(pull.y - 0.04, -0.22, 0.14), pull.z);
            target.hurtMarked = true;
            target.fallDistance = 0.0f;

            int nextAir = Math.max(-20, target.getAirSupply() - 20);
            target.setAirSupply(nextAir);
            if (nextAir <= 0 && tick % 6 == 0) {
                applyElementalDamage(sl, target, sl.damageSources().fellOutOfWorld(), 16.0f);
            }
            if (tick >= 22 && target.isAlive()) {
                finishDissolvedEntity(sl, target, sl.damageSources().fellOutOfWorld());
            }
            if (tick % 30 == 0) {
                sl.playSound(null, BlockPos.containing(center), SoundEvents.AMBIENT_UNDERWATER_LOOP_ADDITIONS,
                        SoundSource.PLAYERS, 0.9f, 0.85f);
            }
            return tick >= WATER_DOMAIN_TICKS;
        }
    }

    private static final class OverworldWaterVortexEffect implements ActiveElemental {
        static final int DURATION_TICKS = 56;
        static final double VORTEX_RADIUS = 14.0;
        final ResourceKey<Level> dim;
        final UUID casterUuid;
        final Vec3 center;
        int tick = 0;

        OverworldWaterVortexEffect(ResourceKey<Level> dim, UUID casterUuid, Vec3 center) {
            this.dim = dim;
            this.casterUuid = casterUuid;
            this.center = center;
        }

        @Override
        public ResourceKey<Level> dimension() {
            return dim;
        }

        @Override
        public boolean tick(ServerLevel sl) {
            tick++;
            ServerPlayer actor = sl.getServer().getPlayerList().getPlayer(casterUuid);
            AABB box = new AABB(center, center).inflate(VORTEX_RADIUS, 6.0, VORTEX_RADIUS);
            Set<LivingEntity> seen = new HashSet<>();
            for (Entity raw : sl.getEntities((Entity) null, box)) {
                if (!raw.isAlive() || raw.isRemoved() || raw.getUUID().equals(casterUuid)
                        || VoidPrisonManager.isImprisoned(raw.getUUID())) {
                    continue;
                }
                LivingEntity le = EntityUtils.unwrapLiving(raw);
                if (le != null) {
                    if (!seen.add(le) || le == actor || le.getUUID().equals(casterUuid)
                            || VoidPrisonManager.isImprisoned(le.getUUID())
                            || !ConceptKnifeDispatcher.canPlayerConceptAttack(actor, le)) {
                        continue;
                    }
                    double dx = center.x - le.getX();
                    double dz = center.z - le.getZ();
                    double hDist = Math.sqrt(dx * dx + dz * dz);
                    if (hDist > VORTEX_RADIUS || AbyssalOceanManager.plunging(le.getUUID())) {
                        continue;
                    }
                    le.clearFire();
                    Vec3 inDir = hDist > 0.25 ? new Vec3(dx / hDist, 0.0, dz / hDist) : Vec3.ZERO;
                    Vec3 swirlDir = new Vec3(-inDir.z, 0.0, inDir.x);
                    if (tick == 1) {
                        le.setDeltaMovement(inDir.x * 0.35 + swirlDir.x * 0.22,
                                Math.max(le.getDeltaMovement().y, 0.30),
                                inDir.z * 0.35 + swirlDir.z * 0.22);
                    } else {
                        Vec3 cur = le.getDeltaMovement();
                        le.setDeltaMovement(
                                cur.x * 0.45 + inDir.x * 0.32 + swirlDir.x * 0.22,
                                le.onGround() ? Math.max(cur.y, 0.06) : cur.y,
                                cur.z * 0.45 + inDir.z * 0.32 + swirlDir.z * 0.22);
                    }
                    le.hurtMarked = true;
                    le.fallDistance = 0.0f;
                    if (tick % 12 == 0 && hDist <= 6.0) {
                        applyElementalDamage(sl, le, sl.damageSources().fellOutOfWorld(), 6.0f);
                    }
                } else if (raw instanceof ItemEntity || raw instanceof Projectile || raw instanceof ExperienceOrb) {
                    double dx = center.x - raw.getX();
                    double dz = center.z - raw.getZ();
                    double hDist = Math.sqrt(dx * dx + dz * dz);
                    if (hDist <= VORTEX_RADIUS && hDist > 0.2) {
                        raw.clearFire();
                        Vec3 inDir = new Vec3(dx / hDist, 0.0, dz / hDist);
                        Vec3 swirlDir = new Vec3(-inDir.z, 0.0, inDir.x);
                        raw.setDeltaMovement(
                                raw.getDeltaMovement().x * 0.50 + inDir.x * 0.32 + swirlDir.x * 0.22,
                                raw.onGround() ? 0.12 : raw.getDeltaMovement().y * 0.85,
                                raw.getDeltaMovement().z * 0.50 + inDir.z * 0.32 + swirlDir.z * 0.22);
                        raw.hurtMarked = true;
                    }
                }
            }

            if (tick == 2) {
                BlockPos centerBp = BlockPos.containing(center);
                Map<BlockPos, AuthorRollbackManager.BlockChangeRecord> uprootSnaps = new LinkedHashMap<>();
                int uprooted = 0;
                for (int dx = -6; dx <= 6 && uprooted < 18; dx++) {
                    for (int dz = -6; dz <= 6 && uprooted < 18; dz++) {
                        int d2 = dx * dx + dz * dz;
                        if (d2 < 4 || d2 > 36) {
                            continue;
                        }
                        for (int dy = -1; dy <= 2 && uprooted < 18; dy++) {
                            BlockPos bp = centerBp.offset(dx, dy, dz);
                            if (bp.getY() < sl.getMinBuildHeight() + 1 || !sl.isLoaded(bp)) {
                                continue;
                            }
                            BlockState st = sl.getBlockState(bp);
                            if (isWaterUprootablePlant(st)
                                    && st.getCollisionShape(sl, bp).isEmpty()
                                    && canRemoveEnvBlock(sl, bp, st)) {
                                uprootSnaps.put(bp.immutable(), AuthorRollbackManager.createSnapshotRecord(sl, bp, st, "calligraphy_water"));
                                sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 2 | 16);
                                uprooted++;
                            }
                        }
                    }
                }
                if (!uprootSnaps.isEmpty()) {
                    AuthorRollbackManager.recordBatchBlockChanges(sl, centerBp, "calligraphy_water", uprootSnaps);
                }
            }
            return tick >= DURATION_TICKS;
        }
    }

    private static final class WindHurricaneEffect implements ActiveElemental {
        final ResourceKey<Level> dim;
        final UUID casterUuid;
        final Vec3 origin;
        final Vec3 windDir;
        final AABB search;
        final long seed;
        final Map<UUID, Float> caughtStartHp = new LinkedHashMap<>();
        final Map<BlockPos, AuthorRollbackManager.BlockChangeRecord> foliageSnaps = new LinkedHashMap<>();
        boolean loggedStory = false;
        int tick = 0;

        WindHurricaneEffect(ResourceKey<Level> dim, UUID casterUuid, Vec3 origin, Vec3 windDir, long seed) {
            this.dim = dim;
            this.casterUuid = casterUuid;
            this.origin = origin;
            Vec3 flat = new Vec3(windDir.x, 0.0, windDir.z);
            this.windDir = flat.lengthSqr() > 1e-4 ? flat.normalize() : new Vec3(1, 0, 0);
            // The projected rectangle includes both rear corners and both far
            // corners even on a diagonal. The oriented test still decides membership.
            var from = origin.subtract(this.windDir.scale(6));
            var to = origin.add(this.windDir.scale(WIND_HURRICANE_LENGTH));
            search = new AABB(from,to).inflate(
                    Math.abs(this.windDir.z)*WIND_HURRICANE_HALF_WIDTH + .01, 8.51,
                    Math.abs(this.windDir.x)*WIND_HURRICANE_HALF_WIDTH + .01);
            this.seed = seed;
        }

        @Override
        public ResourceKey<Level> dimension() {
            return dim;
        }

        void sweepAndCatch(ServerLevel sl) {
            ServerPlayer actor = sl.getServer().getPlayerList().getPlayer(casterUuid);
            int remainingTicks = WIND_FLAY_TICKS - tick;

            for (Entity raw : sl.getEntities(actor, search)) {
                LivingEntity target = EntityUtils.unwrapLiving(raw);
                if (target == null || target == actor || !target.isAlive() || target.isRemoved()) {
                    continue;
                }
                if (!ConceptKnifeDispatcher.canPlayerConceptAttack(actor, target)) {
                    continue;
                }
                Vec3 rel = target.position().subtract(origin);
                double along = rel.x * windDir.x + rel.z * windDir.z;
                double lateralSq = (rel.x - windDir.x * along) * (rel.x - windDir.x * along)
                        + (rel.z - windDir.z * along) * (rel.z - windDir.z * along);
                if (along < -6.0 || along > WIND_HURRICANE_LENGTH || Math.abs(rel.y) > 8.5
                        || lateralSq > WIND_HURRICANE_HALF_WIDTH * WIND_HURRICANE_HALF_WIDTH) {
                    continue;
                }
                UUID tid = target.getUUID();
                if (!caughtStartHp.containsKey(tid)) {
                    caughtStartHp.put(tid, Math.max(1.0f, target.getHealth()));
                    AuthorCalligraphyManager.broadcastNearby(sl, target.position(), new AuthorCalligraphyVfxPacket(
                            AuthorCalligraphyVfxPacket.PHASE_WIND_FLAY,
                            AuthorCalligraphySpell.WIND.ordinal(), casterUuid, target.getId(),
                            target.getX(), target.getY(), target.getZ(),
                            (float) windDir.x, 0f, (float) windDir.z, remainingTicks, seed ^ target.getId(), "@wind:body"));
                }
            }
        }

        @Override
        public boolean tick(ServerLevel sl) {
            tick++;
            if (tick == 1 || (tick % 4) == 0) {
                sweepAndCatch(sl);
            }
            ServerPlayer actor = sl.getServer().getPlayerList().getPlayer(casterUuid);

            for (var entry : new ArrayList<>(caughtStartHp.entrySet())) {
                LivingEntity target = resolveLiving(sl, entry.getKey(), null);
                if (target == null || !target.isAlive() || target.isRemoved()) {
                    continue;
                }
                if (!ConceptKnifeDispatcher.canPlayerConceptAttack(actor, target)) {
                    continue;
                }
                if (target instanceof Mob mob) {
                    mob.getNavigation().stop();
                }
                applyWindVelocity(target, tick);

                if (tick % 12 == 0) {
                    applyErosionDamage(sl, target, entry.getValue(), 0.105f);
                    if (target.isAlive()) {
                        applyWindVelocity(target, tick);
                    }
                }
                if (tick >= WIND_FLAY_TICKS - 6 && target.isAlive()) {
                    finishDissolvedEntity(sl, target, sl.damageSources().magic(), true);
                }
            }

            // Sweep loose items, projectiles, XP & falling blocks violently downwind
            if (tick % 2 == 0) {
                for (Entity raw : sl.getEntities(actor, search)) {
                    if (!raw.isAlive() || raw.isRemoved() || VoidPrisonManager.isImprisoned(raw.getUUID())) {
                        continue;
                    }
                    if (!(raw instanceof ItemEntity || raw instanceof Projectile
                            || raw instanceof ExperienceOrb || raw instanceof FallingBlockEntity)) {
                        continue;
                    }
                    Vec3 rel = raw.position().subtract(origin);
                    double along = rel.x * windDir.x + rel.z * windDir.z;
                    double lateralSq = (rel.x - windDir.x * along) * (rel.x - windDir.x * along)
                            + (rel.z - windDir.z * along) * (rel.z - windDir.z * along);
                    if (along < -6.0 || along > WIND_HURRICANE_LENGTH || Math.abs(rel.y) > 8.5
                            || lateralSq > WIND_HURRICANE_HALF_WIDTH * WIND_HURRICANE_HALF_WIDTH) {
                        continue;
                    }
                    raw.setDeltaMovement(windDir.x * 0.60, Math.max(raw.getDeltaMovement().y, 0.18), windDir.z * 0.60);
                    raw.hurtMarked = true;
                }
            }

            // Uproot fragile foliage & ground vegetation along the downwind gale corridor
            if ((tick == 4 || tick == 14 || tick == 24) && foliageSnaps.size() < 36) {
                uprootCorridorFoliage(sl);
            }

            if (tick % 12 == 0) {
                sl.playSound(null, BlockPos.containing(origin), SoundEvents.PLAYER_ATTACK_SWEEP,
                        SoundSource.PLAYERS, 1.35f, 1.25f);
            }
            if (tick >= WIND_FLAY_TICKS) {
                if (!foliageSnaps.isEmpty()) {
                    AuthorRollbackManager.recordBatchBlockChanges(sl, BlockPos.containing(origin), "calligraphy_wind", foliageSnaps);
                }
                if (!loggedStory) {
                    loggedStory = true;
                    RealityLogLedger.appendEntry(
                            RealityLogEntry.Category.STORY,
                            "凌空朱批「风」：罡风席卷 " + caughtStartHp.size() + " 个目标并扯断 " + foliageSnaps.size() + " 格草木",
                            false,
                            sl.dimension().location().toString(),
                            BlockPos.containing(origin),
                            new ArrayList<>(caughtStartHp.keySet()),
                            new CompoundTag()
                    );
                }
                return true;
            }
            return false;
        }

        private void applyWindVelocity(LivingEntity target, int tickNow) {
            float ramp = Math.min(1.0f, 0.45f + tickNow / 18.0f);
            Vec3 lat = new Vec3(-windDir.z, 0.0, windDir.x).scale(Math.cos(tickNow * 0.42 + target.getId()) * 0.24);
            Vec3 cur = target.getDeltaMovement();
            double desiredY;
            if (target.getY() >= origin.y + 7.5) {
                desiredY = -0.08;
            } else if (target.onGround()) {
                desiredY = 0.40;
            } else {
                desiredY = 0.12 + Math.sin(tickNow * 0.35 + target.getId()) * 0.08;
            }
            Vec3 desired = new Vec3(windDir.x * (0.74 * ramp) + lat.x, desiredY, windDir.z * (0.74 * ramp) + lat.z);
            target.setDeltaMovement(
                    Mth.lerp(0.55, cur.x, desired.x),
                    target.onGround() ? 0.40 : Mth.lerp(0.55, cur.y, desired.y),
                    Mth.lerp(0.55, cur.z, desired.z));
            target.hurtMarked = true;
            target.fallDistance = 0.0f;
        }

        private void uprootCorridorFoliage(ServerLevel sl) {
            double endX = origin.x + windDir.x * WIND_HURRICANE_LENGTH;
            double endZ = origin.z + windDir.z * WIND_HURRICANE_LENGTH;
            int lowX = Mth.floor(Math.min(origin.x, endX) - 14.0);
            int highX = Mth.ceil(Math.max(origin.x, endX) + 14.0);
            int lowZ = Mth.floor(Math.min(origin.z, endZ) - 14.0);
            int highZ = Mth.ceil(Math.max(origin.z, endZ) + 14.0);
            int lowY = Math.max(sl.getMinBuildHeight() + 1, Mth.floor(origin.y - 2.0));
            int highY = Mth.ceil(origin.y + 8.0);
            int budgetThisWave = 14;
            int minY = sl.getMinBuildHeight() + 1;
            for (int y = lowY; y <= highY && foliageSnaps.size() < 36 && budgetThisWave > 0; y++) {
                if (y < minY) continue;
                for (int x = lowX; x <= highX && foliageSnaps.size() < 36 && budgetThisWave > 0; x += 1 + ((x + y) & 1)) {
                    for (int z = lowZ; z <= highZ && foliageSnaps.size() < 36 && budgetThisWave > 0; z += 1 + ((z + y) & 1)) {
                        double relX = x + 0.5 - origin.x;
                        double relZ = z + 0.5 - origin.z;
                        double along = relX * windDir.x + relZ * windDir.z;
                        double lateralSq = (relX - windDir.x * along) * (relX - windDir.x * along)
                                + (relZ - windDir.z * along) * (relZ - windDir.z * along);
                        if (along < -2.0 || along > WIND_HURRICANE_LENGTH
                                || lateralSq > WIND_HURRICANE_HALF_WIDTH * WIND_HURRICANE_HALF_WIDTH) {
                            continue;
                        }
                        BlockPos bp = new BlockPos(x, y, z);
                        if (!sl.isLoaded(bp)) continue;
                        BlockState st = sl.getBlockState(bp);
                        if (isWindUprootableFoliage(st) && canRemoveEnvBlock(sl, bp, st)) {
                            foliageSnaps.put(bp.immutable(), AuthorRollbackManager.createSnapshotRecord(sl, bp, st, "calligraphy_wind"));
                            sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 2 | 16);
                            budgetThisWave--;
                        }
                    }
                }
            }
        }
    }

    private static final class FireAshEffect implements ActiveElemental {
        final ResourceKey<Level> dim;
        final UUID casterUuid;
        final UUID targetUuid;
        final WeakReference<LivingEntity> ref;
        final float startHp;
        boolean loggedStory = false;
        int tick = 0;

        FireAshEffect(ResourceKey<Level> dim, UUID casterUuid, UUID targetUuid, LivingEntity target) {
            this.dim = dim;
            this.casterUuid = casterUuid;
            this.targetUuid = targetUuid;
            this.ref = new WeakReference<>(target);
            this.startHp = Math.max(1.0f, target.getHealth());
        }

        @Override
        public ResourceKey<Level> dimension() {
            return dim;
        }

        @Override
        public boolean tick(ServerLevel sl) {
            tick++;
            LivingEntity target = resolveLiving(sl, targetUuid, ref);
            if (target == null || !target.isAlive() || target.isRemoved()) {
                return true;
            }
            ServerPlayer actor = sl.getServer().getPlayerList().getPlayer(casterUuid);
            if (!ConceptKnifeDispatcher.canPlayerConceptAttack(actor, target)) {
                return true;
            }
            if (tick == 1) {
                Vec3 center = target.position();
                AABB pulseBox = target.getBoundingBox().inflate(4.5);
                for (Entity raw : sl.getEntities(target, pulseBox)) {
                    if (!raw.isAlive() || raw.isRemoved() || raw == actor || VoidPrisonManager.isImprisoned(raw.getUUID())) {
                        continue;
                    }
                    if (raw.distanceToSqr(center) > 4.5 * 4.5) {
                        continue;
                    }
                    if (raw instanceof ItemEntity) {
                        raw.setDeltaMovement(raw.getDeltaMovement().x * 0.5, 0.28, raw.getDeltaMovement().z * 0.5);
                        raw.hurtMarked = true;
                    } else {
                        LivingEntity adj = EntityUtils.unwrapLiving(raw);
                        if (adj != null && adj != actor && ConceptKnifeDispatcher.canPlayerConceptAttack(actor, adj)) {
                            Vec3 out = adj.position().subtract(center);
                            Vec3 h = new Vec3(out.x, 0.0, out.z);
                            Vec3 dir = h.lengthSqr() > 1e-4 ? h.normalize() : new Vec3(1.0, 0.0, 0.0);
                            adj.setDeltaMovement(dir.x * 0.25, Math.max(adj.getDeltaMovement().y, 0.16), dir.z * 0.25);
                            adj.hurtMarked = true;
                        }
                    }
                }
            }

            if (tick % 10 == 0) {
                applyErosionDamage(sl, target, startHp, 0.098f);
                sl.playSound(null, target.blockPosition(), SoundEvents.FIRE_AMBIENT, SoundSource.PLAYERS, 1.25f, 0.72f);
            }
            // Explicitly clear vanilla fire ticks so ZERO vanilla block-fire flames or smoke appear
            target.clearFire();
            target.setDeltaMovement(target.getDeltaMovement().scale(0.12));
            target.hurtMarked = true;
            if (target instanceof Mob mob) {
                mob.getNavigation().stop();
            }

            if (tick >= FIRE_ASH_TICKS) {
                finishDissolvedEntity(sl, target, sl.damageSources().magic(), true);
                if (!loggedStory) {
                    loggedStory = true;
                    RealityLogLedger.appendEntry(
                            RealityLogEntry.Category.STORY,
                            "凌空朱批「火」：" + target.getDisplayName().getString() + " 原地焚为焦炭飞灰",
                            false,
                            sl.dimension().location().toString(),
                            target.blockPosition(),
                            List.of(targetUuid),
                            new CompoundTag()
                    );
                }
                return true;
            }
            return false;
        }
    }

    private static List<BlockPos> collectFireBurnBlocks(ServerLevel sl, BlockPos center, int radius, int maxBlocks) {
        List<BlockPos> cands = new ArrayList<>();
        int maxR2 = radius * radius + 1;
        int minY = sl.getMinBuildHeight() + 2;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dy * dy + dz * dz > maxR2) {
                        continue;
                    }
                    BlockPos bp = center.offset(dx, dy, dz);
                    if (bp.getY() < minY || !sl.isLoaded(bp)) {
                        continue;
                    }
                    BlockState st = sl.getBlockState(bp);
                    if (st.isAir() || !st.getFluidState().isEmpty()) {
                        continue;
                    }
                    if (st.getDestroySpeed(sl, bp) < 0.0f
                            || sl.getBlockEntity(bp) != null
                            || AuthorBlockAnnotationManager.isIndestructible(sl, bp)
                            || VoidPrisonManager.isPosInsideAnyPrison(sl, bp)
                            || isNetherPortalBlock(sl, bp, st)) {
                        continue;
                    }
                    cands.add(bp.immutable());
                }
            }
        }
        cands.sort(Comparator.comparingDouble(bp -> bp.distSqr(center)));
        if (cands.size() > maxBlocks) {
            return new ArrayList<>(cands.subList(0, maxBlocks));
        }
        return cands;
    }

    private static void startFireBlockCluster(ServerLevel sl, @Nullable ServerPlayer actor, UUID casterUuid,
                                              List<BlockPos> blocks, long seed, boolean emitPrimaryVortex) {
        if (blocks.isEmpty()) {
            return;
        }
        int total = blocks.size();
        FireBlockAshEffect fire = new FireBlockAshEffect(sl, casterUuid, blocks);
        for (int i = 0; i < total; i++) {
            BlockPos bp = blocks.get(i);
            BlockState st = sl.isLoaded(bp) ? sl.getBlockState(bp) : Blocks.AIR.defaultBlockState();
            ResourceLocation rl = !st.isAir() ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()) : null;
            String regId = rl != null ? rl.toString() : "minecraft:stone";
            float delayFrac = (i / (float) Math.max(1, total)) * 0.35f;
            float primaryFlag = (emitPrimaryVortex && i == 0) ? 1.0f : 0.0f;
            AuthorCalligraphyManager.broadcastNearby(sl, Vec3.atCenterOf(bp), new AuthorCalligraphyVfxPacket(
                    AuthorCalligraphyVfxPacket.PHASE_FIRE_ASH,
                    AuthorCalligraphySpell.FIRE.ordinal(),
                    casterUuid,
                    -1,
                    bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5,
                    delayFrac, primaryFlag, fire.burnTicks[i],
                    FIRE_ASH_TICKS,
                    seed ^ (i * 131L),
                    "@fireblock:" + regId));
        }
        addActive(fire);
    }

    private static final class FireBlockAshEffect implements ActiveElemental {
        final ResourceKey<Level> dim;
        final UUID casterUuid;
        final List<BlockPos> blocks;
        final int[] burnTicks;
        final BlockState[] original;
        final Map<BlockPos, AuthorRollbackManager.BlockChangeRecord> rollbackSnaps = new LinkedHashMap<>();
        final BlockPos centerBp;
        int tick = 0;
        boolean logged = false;

        FireBlockAshEffect(ServerLevel sl, UUID casterUuid, List<BlockPos> blocks) {
            this.dim = sl.dimension();
            this.original = blocks.stream().map(sl::getBlockState).toArray(BlockState[]::new);
            this.casterUuid = casterUuid;
            this.blocks = new ArrayList<>(blocks);
            this.centerBp = blocks.isEmpty() ? BlockPos.ZERO : blocks.get(0);
            int max = Math.max(1, blocks.size() - 1);
            this.burnTicks = new int[blocks.size()];
            for (int i = 0; i < blocks.size(); i++) {
                this.burnTicks[i] = 32 + Math.round((i / (float) max) * 34.0f);
            }
        }

        @Override
        public ResourceKey<Level> dimension() {
            return dim;
        }

        @Override
        public boolean tick(ServerLevel sl) {
            tick++;
            if (tick % 12 == 0) {
                sl.playSound(null, centerBp, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 1.15f, 0.72f);
            }
            if (tick % 14 == 0) {
                ServerPlayer actor = sl.getServer().getPlayerList().getPlayer(casterUuid);
                Vec3 centerVec = Vec3.atCenterOf(centerBp);
                AABB searBox = new AABB(centerVec, centerVec).inflate(2.8);
                Set<LivingEntity> seen = new HashSet<>();
                for (Entity raw : sl.getEntities(actor, searBox)) {
                    if (!raw.isAlive() || raw.isRemoved() || VoidPrisonManager.isImprisoned(raw.getUUID())) {
                        continue;
                    }
                    if (raw.distanceToSqr(centerVec) > 2.8 * 2.8) {
                        continue;
                    }
                    if (raw instanceof ItemEntity) {
                        raw.setDeltaMovement(raw.getDeltaMovement().x * 0.6, 0.26, raw.getDeltaMovement().z * 0.6);
                        raw.hurtMarked = true;
                    } else {
                        LivingEntity le = EntityUtils.unwrapLiving(raw);
                        if (le != null && le != actor && seen.add(le) && ConceptKnifeDispatcher.canPlayerConceptAttack(actor, le)) {
                            if (!isBurningToAsh(le.getUUID())) {
                                applyElementalDamage(sl, le, sl.damageSources().magic(), 6.0f);
                            }
                            le.clearFire();
                        }
                    }
                }
            }
            for (int i = 0; i < blocks.size(); i++) {
                if (tick == burnTicks[i]) {
                    BlockPos bp = blocks.get(i);
                    if (!sl.isLoaded(bp)) {
                        continue;
                    }
                    BlockState old = sl.getBlockState(bp);
                    if (old == original[i] && !old.isAir()
                            && old.getFluidState().isEmpty()
                            && old.getDestroySpeed(sl, bp) >= 0.0f
                            && sl.getBlockEntity(bp) == null
                            && !AuthorBlockAnnotationManager.isIndestructible(sl, bp)
                            && !VoidPrisonManager.isPosInsideAnyPrison(sl, bp)
                            && !isNetherPortalBlock(sl, bp, old)) {
                        rollbackSnaps.put(bp.immutable(), AuthorRollbackManager.createSnapshotRecord(sl, bp, old, "calligraphy_fire"));
                        sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 2 | 16);
                        if (i % 3 == 0) {
                            sl.playSound(null, bp, SoundEvents.SAND_BREAK, SoundSource.BLOCKS, 0.85f, 0.58f);
                        }
                    }
                }
            }
            if (tick >= FIRE_ASH_TICKS) {
                if (!rollbackSnaps.isEmpty() && !logged) {
                    logged = true;
                    AuthorRollbackManager.recordBatchBlockChanges(sl, centerBp, "calligraphy_fire", rollbackSnaps);
                    RealityLogLedger.appendEntry(
                            RealityLogEntry.Category.STORY,
                            "凌空朱批「火」：原地焚化 " + rollbackSnaps.size() + " 格方块为飞灰",
                            false,
                            sl.dimension().location().toString(),
                            centerBp,
                            List.of(),
                            new CompoundTag()
                    );
                }
                return true;
            }
            return false;
        }
    }

    private static final class LightningDragonEffect implements ActiveElemental {
        final ResourceKey<Level> dim;
        final UUID casterUuid;
        @Nullable
        final UUID targetUuid;
        @Nullable
        final WeakReference<LivingEntity> ref;
        Vec3 strikePos;
        final long seed;
        int tick = 0;

        LightningDragonEffect(ResourceKey<Level> dim, UUID casterUuid, @Nullable UUID targetUuid,
                              @Nullable LivingEntity target, Vec3 strikePos, long seed) {
            this.dim = dim;
            this.casterUuid = casterUuid;
            this.targetUuid = targetUuid;
            this.ref = target != null ? new WeakReference<>(target) : null;
            this.strikePos = strikePos;
            this.seed = seed;
        }

        @Override
        public ResourceKey<Level> dimension() {
            return dim;
        }

        @Override
        public boolean tick(ServerLevel sl) {
            tick++;
            LivingEntity target = resolveLiving(sl, targetUuid, ref);
            if (tick < LIGHTNING_DRAGON_DIVE_TICKS && target != null && target.isAlive()) {
                strikePos = target.position().add(0.0, target.getBbHeight() * 0.4, 0.0);
            }
            if (tick == LIGHTNING_DRAGON_DIVE_TICKS) {
                ServerPlayer actor = sl.getServer().getPlayerList().getPlayer(casterUuid);
                sl.playSound(null, BlockPos.containing(strikePos), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 2.2f, 0.65f);
                sl.playSound(null, BlockPos.containing(strikePos), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.6f, 0.85f);

                if (target != null && target.isAlive() && ConceptKnifeDispatcher.canPlayerConceptAttack(actor, target)) {
                    target.setDeltaMovement(target.getDeltaMovement().add(0.0, 0.55, 0.0));
                    target.hurtMarked = true;
                    finishDissolvedEntity(sl, target, sl.damageSources().lightningBolt(), false);
                }
                AABB impactBox = new AABB(strikePos, strikePos).inflate(10.0, 6.0, 10.0);
                Set<LivingEntity> impactSeen = new HashSet<>();
                for (Entity e : sl.getEntities(actor, impactBox)) {
                    if (!e.isAlive() || e.isRemoved() || e == actor || e == target
                            || VoidPrisonManager.isImprisoned(e.getUUID())) {
                        continue;
                    }
                    double d = Math.sqrt(e.distanceToSqr(strikePos));
                    if (d > 10.0) {
                        continue;
                    }
                    Vec3 out = e.position().subtract(strikePos);
                    Vec3 horiz = new Vec3(out.x, 0.0, out.z);
                    Vec3 outDir = horiz.lengthSqr() > 1e-4 ? horiz.normalize() : new Vec3(1.0, 0.0, 0.0);
                    LivingEntity le = EntityUtils.unwrapLiving(e);
                    if (le != null && le != actor && le != target) {
                        if (!impactSeen.add(le) || !ConceptKnifeDispatcher.canPlayerConceptAttack(actor, le)) {
                            continue;
                        }
                        float dmg = d <= 5.5 ? 36.0f : 18.0f;
                        applyElementalDamage(sl, le, sl.damageSources().lightningBolt(), dmg);
                        le.setDeltaMovement(outDir.x * 1.45, 0.78, outDir.z * 1.45);
                        le.hurtMarked = true;
                    } else if (e instanceof ItemEntity || e instanceof Projectile || e instanceof ExperienceOrb) {
                        e.setDeltaMovement(outDir.x * 1.25, 0.65, outDir.z * 1.25);
                        e.hurtMarked = true;
                    }
                }
                carveLightningCrater(sl);
                AuthorCalligraphyManager.broadcastNearby(sl, strikePos, new AuthorCalligraphyVfxPacket(
                        AuthorCalligraphyVfxPacket.PHASE_LIGHTNING_SNAKES,
                        AuthorCalligraphySpell.LIGHTNING.ordinal(), casterUuid, -1,
                        strikePos.x, strikePos.y, strikePos.z,
                        LIGHTNING_VISUAL_RADIUS, 0f, 0f, LIGHTNING_SNAKE_TICKS, seed));
            } else if (tick > LIGHTNING_DRAGON_DIVE_TICKS && (tick - LIGHTNING_DRAGON_DIVE_TICKS) % 8 == 0) {
                ServerPlayer actor = sl.getServer().getPlayerList().getPlayer(casterUuid);
                AABB snakeBox = new AABB(strikePos, strikePos).inflate(LIGHTNING_SNAKE_RADIUS, 4.5, LIGHTNING_SNAKE_RADIUS);
                Set<LivingEntity> snakeSeen = new HashSet<>();
                for (Entity e : sl.getEntities(actor, snakeBox)) {
                    LivingEntity le = EntityUtils.unwrapLiving(e);
                    if (le != null && le != actor && le.isAlive()
                            && snakeSeen.add(le)
                            && !VoidPrisonManager.isImprisoned(le.getUUID())
                            && le.distanceToSqr(strikePos.x, strikePos.y, strikePos.z) <= LIGHTNING_SNAKE_RADIUS * LIGHTNING_SNAKE_RADIUS
                            && ConceptKnifeDispatcher.canPlayerConceptAttack(actor, le)) {
                        applyElementalDamage(sl, le, sl.damageSources().lightningBolt(), 10.0f);
                        Vec3 out = le.position().subtract(strikePos);
                        Vec3 horiz = new Vec3(out.x, 0.0, out.z);
                        Vec3 outDir = horiz.lengthSqr() > 1e-4 ? horiz.normalize() : new Vec3(1.0, 0.0, 0.0);
                        le.setDeltaMovement(outDir.x * 0.55, Math.max(le.getDeltaMovement().y, 0.32), outDir.z * 0.55);
                        le.hurtMarked = true;
                    }
                }
            }
            return tick >= (LIGHTNING_DRAGON_DIVE_TICKS + LIGHTNING_SNAKE_TICKS);
        }

        private void carveLightningCrater(ServerLevel sl) {
            BlockPos strikeBp = BlockPos.containing(strikePos);
            int minY = sl.getMinBuildHeight() + 2;
            BlockPos surfaceBp = strikeBp;
            for (int dy = 1; dy >= -4; dy--) {
                BlockPos probe = strikeBp.offset(0, dy, 0);
                if (probe.getY() >= minY && sl.isLoaded(probe) && !sl.getBlockState(probe).isAir()) {
                    surfaceBp = probe;
                    break;
                }
            }
            final BlockPos centerCrater = surfaceBp.immutable();
            Map<BlockPos, AuthorRollbackManager.BlockChangeRecord> craterSnaps = new LinkedHashMap<>();
            List<BlockPos> candidates = new ArrayList<>();
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    int horizSq = dx * dx + dz * dz;
                    if (horizSq > 9) continue;
                    for (int dy = 0; dy >= -1; dy--) {
                        if (dy == -1 && horizSq > 4) continue;
                        BlockPos bp = centerCrater.offset(dx, dy, dz);
                        if (bp.getY() < minY || !sl.isLoaded(bp)) continue;
                        BlockState st = sl.getBlockState(bp);
                        if (canRemoveEnvBlock(sl, bp, st)) {
                            candidates.add(bp.immutable());
                        }
                    }
                }
            }
            candidates.sort(Comparator.comparingDouble(bp -> bp.distSqr(centerCrater)));
            for (BlockPos bp : candidates) {
                if (craterSnaps.size() >= 24) break;
                BlockState old = sl.getBlockState(bp);
                if (canRemoveEnvBlock(sl, bp, old)) {
                    craterSnaps.put(bp, AuthorRollbackManager.createSnapshotRecord(sl, bp, old, "calligraphy_lightning"));
                    sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
            }
            if (!craterSnaps.isEmpty()) {
                AuthorRollbackManager.recordBatchBlockChanges(sl, centerCrater, "calligraphy_lightning", craterSnaps);
            }
            RealityLogLedger.appendEntry(
                    RealityLogEntry.Category.STORY,
                    "凌空朱批「电」：九霄雷龙劈落并击穿 " + craterSnaps.size() + " 格雷坑，电蛇窜地四散",
                    false,
                    sl.dimension().location().toString(),
                    centerCrater,
                    targetUuid != null ? List.of(targetUuid) : List.of(),
                    new CompoundTag()
            );
        }
    }

    private static final class DeathEntityEffect implements ActiveElemental {
        final ResourceKey<Level> dim;
        final UUID casterUuid;
        final UUID targetUuid;
        final WeakReference<LivingEntity> ref;
        final String label;
        final int initialEntityId;
        boolean savedNoGravity = false;
        boolean capturedNoGravity = false;
        int tick = 0;

        DeathEntityEffect(ResourceKey<Level> dim, UUID casterUuid, UUID targetUuid, LivingEntity target, String label) {
            this.dim = dim;
            this.casterUuid = casterUuid;
            this.targetUuid = targetUuid;
            this.ref = new WeakReference<>(target);
            this.label = label;
            this.initialEntityId = target.getId();
        }

        @Override
        public ResourceKey<Level> dimension() {
            return dim;
        }

        private void applyDeathLevitation(LivingEntity target, @Nullable ServerPlayer actor) {
            double yVel = tick < 30 ? 0.055 : 0.015;
            double driftX = 0.0;
            double driftZ = 0.0;
            if (actor != null && actor.level() == target.level()) {
                Vec3 toCaster = actor.position().subtract(target.position());
                double hSq = toCaster.x * toCaster.x + toCaster.z * toCaster.z;
                if (hSq > 1.5 && hSq < 64.0 * 64.0) {
                    double inv = 0.05 / Math.sqrt(hSq);
                    driftX = toCaster.x * inv;
                    driftZ = toCaster.z * inv;
                }
            }
            target.setDeltaMovement(driftX, yVel, driftZ);
            target.hurtMarked = true;
            target.fallDistance = 0.0f;
            if (target instanceof Mob mob) {
                mob.getNavigation().stop();
            }
        }

        @Override
        public boolean tick(ServerLevel sl) {
            tick++;
            LivingEntity target = resolveLiving(sl, targetUuid, ref);
            if (target == null || target.isRemoved() || target.getId() != initialEntityId
                    || (target instanceof Player && !target.isAlive())) {
                if (target != null && capturedNoGravity) {
                    target.setNoGravity(savedNoGravity);
                    DEATH_SAVED_NOGRAVITY.remove(target.getUUID());
                    capturedNoGravity = false;
                }
                return true;
            }
            ServerPlayer actor = sl.getServer().getPlayerList().getPlayer(casterUuid);
            if (!ConceptKnifeDispatcher.canPlayerConceptAttack(actor, target)) {
                if (capturedNoGravity) {
                    target.setNoGravity(savedNoGravity);
                    DEATH_SAVED_NOGRAVITY.remove(target.getUUID());
                    capturedNoGravity = false;
                }
                return true;
            }
            if (target.isAlive()) {
                if (!capturedNoGravity) {
                    savedNoGravity = target.isNoGravity();
                    capturedNoGravity = true;
                    if (target instanceof Player) {
                        DEATH_SAVED_NOGRAVITY.putIfAbsent(target.getUUID(), savedNoGravity);
                    }
                    target.setNoGravity(true);
                }
                applyDeathLevitation(target, actor);
                if ((tick == 20 || tick == 40) && target.getHealth() > 1.5f) {
                    float severDmg = Math.max(1.0f, Math.min(target.getHealth() - 0.5f, target.getHealth() * 0.25f));
                    applyElementalDamage(sl, target, sl.damageSources().magic(), severDmg);
                    if (target.isAlive()) {
                        applyDeathLevitation(target, actor);
                    }
                }
            }
            if (tick == 56) {
                if (capturedNoGravity) {
                    target.setNoGravity(savedNoGravity);
                    DEATH_SAVED_NOGRAVITY.remove(target.getUUID());
                    capturedNoGravity = false;
                }
                if (target.isAlive()) {
                    sl.playSound(null, target.blockPosition(), SoundEvents.WITHER_DEATH, SoundSource.PLAYERS, 0.9f, 1.35f);
                    finishDissolvedEntity(sl, target, sl.damageSources().magic(), true);
                }
                RealityLogLedger.appendEntry(
                        RealityLogEntry.Category.STORY,
                        "凌空朱批「死」：" + label + " —— 化灰飞入笔尖",
                        false,
                        sl.dimension().location().toString(),
                        target.blockPosition(),
                        List.of(targetUuid),
                        new CompoundTag()
                );
                return true;
            }
            if (tick >= DEATH_ENTITY_TICKS) {
                if (capturedNoGravity) {
                    target.setNoGravity(savedNoGravity);
                    DEATH_SAVED_NOGRAVITY.remove(target.getUUID());
                    capturedNoGravity = false;
                }
                return true;
            }
            return false;
        }
    }

    private static final class DeathBlockEffect implements ActiveElemental {
        final ResourceKey<Level> dim;
        final UUID casterUuid;
        final BlockPos bp;
        final String label;
        final List<BlockPos> targets = new ArrayList<>();
        final int[] breakTicks;
        final Map<BlockPos, AuthorRollbackManager.BlockChangeRecord> snaps = new LinkedHashMap<>();
        boolean initialized = false;
        boolean committed = false;
        int tick = 0;

        final long cast;
        DeathBlockEffect(ResourceKey<Level> dim, UUID casterUuid, BlockPos bp, String label, long cast) {
            this.cast = cast;
            this.dim = dim;
            this.casterUuid = casterUuid;
            this.bp = bp;
            this.label = label;
            this.breakTicks = new int[7];
        }

        @Override
        public ResourceKey<Level> dimension() {
            return dim;
        }

        private void initCluster(ServerLevel sl) {
            initialized = true;
            targets.clear();
            if (!sl.isLoaded(bp)) return;
            BlockState rootState = sl.getBlockState(bp);
            if (!canRemoveEnvBlock(sl, bp, rootState)) return;
            targets.add(bp.immutable());
            breakTicks[0] = 12;

            List<BlockPos> adj = new ArrayList<>();
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -2; dy <= 2; dy++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        int manhattan = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
                        if (manhattan == 0 || manhattan > 2) continue;
                        BlockPos nb = bp.offset(dx, dy, dz);
                        if (nb.getY() < sl.getMinBuildHeight() + 1 || !sl.isLoaded(nb)) continue;
                        BlockState ns = sl.getBlockState(nb);
                        if (ns.is(rootState.getBlock()) && canRemoveEnvBlock(sl, nb, ns)) {
                            adj.add(nb.immutable());
                        }
                    }
                }
            }
            adj.sort(Comparator.comparingDouble(p -> p.distSqr(bp)));
            for (int i = 0; i < adj.size() && targets.size() < 7; i++) {
                int idx = targets.size();
                targets.add(adj.get(i));
                breakTicks[idx] = 12 + Math.min(10, (i + 1) * 2);
            }
        }

        @Override
        public boolean tick(ServerLevel sl) {
            tick++;
            if (tick == 12 && !initialized) {
                initCluster(sl);
            }
            if (initialized) {
                for (int i = 0; i < targets.size(); i++) {
                    if (tick == breakTicks[i]) {
                        BlockPos cur = targets.get(i);
                        if (!sl.isLoaded(cur)) continue;
                        BlockState old = sl.getBlockState(cur);
                        if (canRemoveEnvBlock(sl, cur, old)) {
                            // The central block has a leading erosion wave. Each neighbouring block
                            // now releases its own ash when it actually disappears.
                            if (i > 0) {
                                int col = old.getMapColor(sl, cur).col;
                                var blockId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(old.getBlock());
                                AuthorCalligraphyManager.broadcastLinked(sl, Vec3.atCenterOf(cur), cast, new AuthorCalligraphyVfxPacket(
                                        AuthorCalligraphyVfxPacket.PHASE_DEATH_BLOCK_ASH,
                                        AuthorCalligraphySpell.DEATH.ordinal(), casterUuid, -1,
                                        cur.getX()+.5, cur.getY()+.5, cur.getZ()+.5,
                                        ((col >> 16) & 255)/255f, ((col >> 8) & 255)/255f, (col & 255)/255f,
                                        28, cur.asLong() ^ casterUuid.getLeastSignificantBits(),
                                        blockId == null ? "" : blockId.toString()));
                            }
                            snaps.put(cur, AuthorRollbackManager.createSnapshotRecord(sl, cur, old, "calligraphy_death"));
                            sl.setBlock(cur, Blocks.AIR.defaultBlockState(), 2 | 16);
                            if (i == 0 || i % 2 == 0) {
                                sl.playSound(null, cur, SoundEvents.SAND_BREAK, SoundSource.BLOCKS, 1.0f, 0.55f);
                            }
                        }
                    }
                }
                if (!committed && tick >= 22) {
                    committed = true;
                    if (!snaps.isEmpty()) {
                        AuthorRollbackManager.recordBatchBlockChanges(sl, bp, "calligraphy_death", snaps);
                        RealityLogLedger.appendEntry(
                                RealityLogEntry.Category.STORY,
                                "凌空朱批「死」：" + label + "（连同同类 " + snaps.size() + " 格）—— 方块化灰飞入笔尖",
                                false,
                                sl.dimension().location().toString(),
                                bp,
                                List.of(),
                                new CompoundTag()
                        );
                    }
                }
            }
            return tick >= DEATH_BLOCK_TICKS;
        }
    }

    private static final class LifeReconstructEffect implements ActiveElemental {
        final ResourceKey<Level> dim;
        final UUID casterUuid;
        final CalligraphyDeathLedger.DeathRecord rec;
        final long seed;
        int tick = 0;
        @Nullable
        WeakReference<LivingEntity> spawnedRef;

        final long cast;
        LifeReconstructEffect(ResourceKey<Level> dim, UUID casterUuid, CalligraphyDeathLedger.DeathRecord rec, long seed,
                              int delay, long cast) {
            this.cast = cast;
            this.dim = dim;
            this.casterUuid = casterUuid;
            this.rec = rec;
            this.seed = seed;
            this.tick = -delay;
        }

        @Override
        public ResourceKey<Level> dimension() {
            return dim;
        }

        @Override
        public boolean tick(ServerLevel sl) {
            tick++;
            if (tick <= 0) return false;
            if (tick == 1) {
                AuthorCalligraphyManager.broadcastLinked(sl, new Vec3(rec.x(), rec.y(), rec.z()), cast,
                        new AuthorCalligraphyVfxPacket(
                                AuthorCalligraphyVfxPacket.PHASE_LIFE_RECONSTRUCT,
                                AuthorCalligraphySpell.LIFE.ordinal(), casterUuid, -1,
                                rec.x(), rec.y(), rec.z(),
                                rec.bbWidth(), rec.bbHeight(), 0f,
                                LIFE_RECONSTRUCT_TICKS, seed));
            }
            if (tick == 16) {
                LivingEntity restored = CalligraphyDeathLedger.reconstructEntity(sl, rec);
                if (restored == null) return true;
                if (restored != null) {
                    spawnedRef = new WeakReference<>(restored);
                    restored.setInvulnerable(true);
                    LIFE_TEMP_INVULN.add(restored.getUUID());
                    restored.setDeltaMovement(0.0, 0.18, 0.0);
                    restored.hurtMarked = true;
                    sl.playSound(null, restored.blockPosition(), SoundEvents.MOSS_STEP, SoundSource.PLAYERS, 1.3f, 1.2f);
                    AuthorCalligraphyManager.broadcastLinked(sl, restored.position(), cast, new AuthorCalligraphyVfxPacket(
                            AuthorCalligraphyVfxPacket.PHASE_LIFE_RECONSTRUCT,
                            AuthorCalligraphySpell.LIFE.ordinal(), casterUuid, restored.getId(),
                            rec.x(), rec.y(), rec.z(),
                            rec.bbWidth(), rec.bbHeight(), 1.0f,
                            LIFE_RECONSTRUCT_TICKS - tick, seed));
                }
            } else if (tick > 18 && tick < 62 && spawnedRef != null) {
                LivingEntity restored = spawnedRef.get();
                if (restored != null && restored.isAlive() && !restored.isRemoved()) {
                    restored.setDeltaMovement(Vec3.ZERO);
                    restored.hurtMarked = true;
                }
            } else if (tick >= LIFE_RECONSTRUCT_TICKS) {
                if (spawnedRef != null) {
                    LivingEntity restored = spawnedRef.get();
                    if (restored != null && !restored.isRemoved()) {
                        restored.setInvulnerable(false);
                        LIFE_TEMP_INVULN.remove(restored.getUUID());
                        if (restored.isAlive()) {
                            restored.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 1));
                            restored.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 40, 1));
                        }
                    }
                }
                return true;
            }
            return false;
        }
    }
}
