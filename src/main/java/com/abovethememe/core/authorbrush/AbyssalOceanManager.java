package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.WaterDimensionTransitionPacket;
import com.abovethememe.util.EntityUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Server manager for seamless cross-dimension abyssal ocean immersion (abovethememe:abyssal_ocean):
 * preloads target ocean chunks via ChunkTicket, suppresses loading screens via WaterDimensionTransitionPacket,
 * sustains underwater pressure & drowning inside the deep sea, and returns targets seamlessly after timeout or recast.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class AbyssalOceanManager {

    public static final ResourceKey<Level> ABYSSAL_OCEAN_KEY = ResourceKey.create(
            Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "abyssal_ocean")
    );
    public static final String SAVED_DATA_NAME = "abovethememe_ocean_returns";
    public static final double ABYSSAL_SUBMERGE_Y = 38.0;
    private static final int PLUNGE_WARMUP_TICKS = 11;
    private static final int ABYSSAL_STAY_TICKS = 135;
    private static final int RETURN_DELAY_TICKS = ABYSSAL_STAY_TICKS + 40;
    private static final int DESCENT_TICKS = 60;
    private static final double TARGET_FORWARD_DIST = 7.5;
    private static final double CROSSHAIR_SPLASH_RADIUS = 3.8;
    private static final int OVERWORLD_WATER_VFX_TICKS = 76;

    public record ReturnRecord(
            UUID entityUuid,
            ResourceLocation originDim,
            double ox,
            double oy,
            double oz,
            float yaw,
            float pitch,
            long returnAtGameTime
    ) {
        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("uid", entityUuid);
            tag.putString("dim", originDim.toString());
            tag.putDouble("ox", ox);
            tag.putDouble("oy", oy);
            tag.putDouble("oz", oz);
            tag.putFloat("yaw", yaw);
            tag.putFloat("pitch", pitch);
            tag.putLong("retTick", returnAtGameTime);
            return tag;
        }

        @Nullable
        static ReturnRecord load(CompoundTag tag) {
            if (!tag.hasUUID("uid") || !tag.contains("dim", Tag.TAG_STRING)) {
                return null;
            }
            ResourceLocation dim = ResourceLocation.tryParse(tag.getString("dim"));
            if (dim == null) {
                return null;
            }
            return new ReturnRecord(
                    tag.getUUID("uid"),
                    dim,
                    tag.getDouble("ox"),
                    tag.getDouble("oy"),
                    tag.getDouble("oz"),
                    tag.getFloat("yaw"),
                    tag.getFloat("pitch"),
                    tag.getLong("retTick")
            );
        }
    }

    public static final class OceanSavedData extends SavedData {
        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (ReturnRecord r : RETURN_RECORDS.values()) {
                list.add(r.save());
            }
            tag.put("returns", list);
            return tag;
        }

        static OceanSavedData load(CompoundTag tag) {
            RETURN_RECORDS.clear();
            ListTag list = tag.getList("returns", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                ReturnRecord r = ReturnRecord.load(list.getCompound(i));
                if (r != null) {
                    RETURN_RECORDS.put(r.entityUuid(), r);
                }
            }
            return new OceanSavedData();
        }
    }

    private static final class PendingPlunge {
        final ResourceKey<Level> originDim;
        final UUID casterUuid;
        final List<UUID> targetUuids;
        final List<WeakReference<LivingEntity>> targetRefs;
        final double centerX, centerY, centerZ;
        final float casterYaw, casterPitch;
        final long seed;
        int tick = 0;

        PendingPlunge(ResourceKey<Level> originDim, UUID casterUuid,
                      List<UUID> targetUuids, List<WeakReference<LivingEntity>> targetRefs,
                      double cx, double cy, double cz, float casterYaw, float casterPitch, long seed) {
            this.originDim = originDim;
            this.casterUuid = casterUuid;
            this.targetUuids = targetUuids;
            this.targetRefs = targetRefs;
            this.centerX = cx;
            this.centerY = cy;
            this.centerZ = cz;
            this.casterYaw = casterYaw;
            this.casterPitch = casterPitch;
            this.seed = seed;
        }
    }

    private static final class ActiveExecution {
        final UUID casterUuid;
        final UUID targetUuid;
        final double anchorX, anchorY, anchorZ;
        final double targetPinX, targetPinZ;
        int oceanTick = 0;
        int targetKilledTick = -1;

        ActiveExecution(UUID casterUuid, UUID targetUuid, double anchorX, double anchorY, double anchorZ,
                        double targetPinX, double targetPinZ) {
            this.casterUuid = casterUuid;
            this.targetUuid = targetUuid;
            this.anchorX = anchorX;
            this.anchorY = anchorY;
            this.anchorZ = anchorZ;
            this.targetPinX = targetPinX;
            this.targetPinZ = targetPinZ;
        }
    }

    private static final class PendingDimReady {
        final UUID playerUuid;
        final int packetState;
        int ticksLeft;

        PendingDimReady(UUID playerUuid, int packetState, int ticksLeft) {
            this.playerUuid = playerUuid;
            this.packetState = packetState;
            this.ticksLeft = ticksLeft;
        }
    }

    private static final class PendingPlayerReturn {
        final UUID playerUuid;
        final ReturnRecord rec;
        int warmupTicks = 5;

        PendingPlayerReturn(UUID playerUuid, ReturnRecord rec) {
            this.playerUuid = playerUuid;
            this.rec = rec;
        }
    }

    private static final Map<UUID, ReturnRecord> RETURN_RECORDS = new ConcurrentHashMap<>();
    private static final List<PendingPlunge> PENDING_PLUNGES = new ArrayList<>();
    private static final List<ActiveExecution> ACTIVE_EXECUTIONS = new ArrayList<>();
    private static final List<PendingDimReady> PENDING_DIM_READY = new ArrayList<>();
    private static final List<PendingPlayerReturn> PENDING_RETURNS = new ArrayList<>();
    private static volatile boolean loadedFromDisk = false;

    private AbyssalOceanManager() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        clearRuntime();
        ensureLoaded(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clearRuntime();
    }

    public static void clearRuntime() {
        RETURN_RECORDS.clear();
        synchronized (PENDING_PLUNGES) {
            PENDING_PLUNGES.clear();
        }
        synchronized (ACTIVE_EXECUTIONS) {
            ACTIVE_EXECUTIONS.clear();
        }
        synchronized (PENDING_DIM_READY) {
            PENDING_DIM_READY.clear();
        }
        synchronized (PENDING_RETURNS) {
            PENDING_RETURNS.clear();
        }
        loadedFromDisk = false;
    }

    private static void ensureLoaded(@Nullable MinecraftServer server) {
        if (loadedFromDisk || server == null) {
            return;
        }
        ServerLevel overworld = server.overworld();
        if (overworld != null) {
            overworld.getDataStorage().computeIfAbsent(OceanSavedData::load, OceanSavedData::new, SAVED_DATA_NAME);
            loadedFromDisk = true;
        }
    }

    private static void markDirty(@Nullable MinecraftServer server) {
        if (server == null) {
            return;
        }
        ServerLevel overworld = server.overworld();
        if (overworld != null) {
            OceanSavedData data = overworld.getDataStorage()
                    .computeIfAbsent(OceanSavedData::load, OceanSavedData::new, SAVED_DATA_NAME);
            data.setDirty();
        }
    }

    public static boolean beginPlunge(ServerLevel originLevel,
                                      @Nullable ServerPlayer caster,
                                      @Nullable LivingEntity explicitTarget,
                                      Vec3 center) {
        UUID casterUid = caster != null ? caster.getUUID() : new UUID(0L, 0L);
        return beginPlunge(originLevel, caster, casterUid, explicitTarget, center);
    }

    public static boolean beginPlunge(ServerLevel originLevel,
                                      @Nullable ServerPlayer caster,
                                      UUID casterUuid,
                                      @Nullable LivingEntity explicitTarget,
                                      Vec3 center) {
        if (originLevel == null) {
            return false;
        }
        MinecraftServer server = originLevel.getServer();
        ensureLoaded(server);
        ServerLevel oceanLevel = server.getLevel(ABYSSAL_OCEAN_KEY);
        if (oceanLevel == null) {
            return false;
        }

        if (originLevel.dimension().equals(ABYSSAL_OCEAN_KEY) && caster != null && !(caster instanceof FakePlayer)) {
            return returnFromOcean(oceanLevel, caster);
        }

        if (explicitTarget == null || !explicitTarget.isAlive() || explicitTarget == caster
                || explicitTarget.getUUID().equals(casterUuid)
                || VoidPrisonManager.isImprisoned(explicitTarget.getUUID())
                || (caster != null && !ConceptKnifeDispatcher.canPlayerConceptAttack(caster, explicitTarget))) {
            return false;
        }

        // Collect strictly entities inside the crosshair judgment zone (caster is NEVER dragged in!)
        List<LivingEntity> targets = new ArrayList<>();
        Set<LivingEntity> seen = new HashSet<>();
        targets.add(explicitTarget);
        seen.add(explicitTarget);
        Vec3 targetPos = explicitTarget.position();
        AABB splashBox = new AABB(targetPos, targetPos).inflate(CROSSHAIR_SPLASH_RADIUS);
        for (Entity e : originLevel.getEntities(caster, splashBox)) {
            LivingEntity le = EntityUtils.unwrapLiving(e);
            if (le != null && le != explicitTarget && le != caster && !le.getUUID().equals(casterUuid) && le.isAlive()
                    && seen.add(le)
                    && !VoidPrisonManager.isImprisoned(le.getUUID())
                    && le.distanceToSqr(targetPos) <= CROSSHAIR_SPLASH_RADIUS * CROSSHAIR_SPLASH_RADIUS
                    && (caster == null || ConceptKnifeDispatcher.canPlayerConceptAttack(caster, le))) {
                targets.add(le);
            }
        }

        float casterYaw = caster != null ? caster.getYRot() : 0.0f;
        float casterPitch = caster != null ? caster.getXRot() : 0.0f;
        double fwdRad = Math.toRadians(casterYaw);
        double fwdX = -Math.sin(fwdRad);
        double fwdZ = Math.cos(fwdRad);
        double destX = targetPos.x;
        double destZ = targetPos.z;

        // Preload destination chunks in abyssal_ocean
        BlockPos destAnchor = BlockPos.containing(destX + fwdX * (TARGET_FORWARD_DIST * 0.5),
                ABYSSAL_SUBMERGE_Y, destZ + fwdZ * (TARGET_FORWARD_DIST * 0.5));
        oceanLevel.getChunkSource().addRegionTicket(TicketType.POST_TELEPORT, new ChunkPos(destAnchor), 3, explicitTarget.getId());

        long seed = originLevel.getRandom().nextLong();
        // Broadcast Overworld chasm & waterspout swallow VFX to nearby players (caster watches from dry land!)
        AuthorCalligraphyManager.broadcastNearby(originLevel, targetPos, new AuthorCalligraphyVfxPacket(
                AuthorCalligraphyVfxPacket.PHASE_WATER_SUBMERGE,
                AuthorCalligraphySpell.WATER.ordinal(), casterUuid, explicitTarget.getId(),
                targetPos.x, targetPos.y, targetPos.z,
                16.0f, 16.0f, 0f, OVERWORLD_WATER_VFX_TICKS, seed));

        List<UUID> targetUuids = new ArrayList<>(targets.size());
        List<WeakReference<LivingEntity>> targetRefs = new ArrayList<>(targets.size());
        for (LivingEntity t : targets) {
            t.setAirSupply(t instanceof Player ? -1 : -20);
            t.setDeltaMovement(0.0, -0.25, 0.0);
            t.hurtMarked = true;
            targetUuids.add(t.getUUID());
            targetRefs.add(new WeakReference<>(t));
            if (t instanceof ServerPlayer targetPlayer && !(targetPlayer instanceof FakePlayer)) {
                ModNetwork.sendToPlayer(targetPlayer, new WaterDimensionTransitionPacket(
                        WaterDimensionTransitionPacket.STATE_BEGIN_PLUNGE, ABYSSAL_STAY_TICKS));
            }
        }

        PendingPlunge plunge = new PendingPlunge(
                originLevel.dimension(),
                casterUuid,
                targetUuids,
                targetRefs,
                destX, targetPos.y, destZ,
                casterYaw, casterPitch,
                seed
        );

        synchronized (PENDING_PLUNGES) {
            PENDING_PLUNGES.add(plunge);
        }
        return true;
    }

    public static boolean returnFromOcean(ServerLevel oceanLevel, ServerPlayer actor) {
        MinecraftServer server = oceanLevel.getServer();
        ReturnRecord rec = RETURN_RECORDS.remove(actor.getUUID());
        if (rec == null) {
            return false;
        }
        List<UUID> linkedTargets = new ArrayList<>();
        synchronized (ACTIVE_EXECUTIONS) {
            var it = ACTIVE_EXECUTIONS.iterator();
            while (it.hasNext()) {
                ActiveExecution ex = it.next();
                if (ex.casterUuid.equals(actor.getUUID())) {
                    linkedTargets.add(ex.targetUuid);
                    it.remove();
                }
            }
        }
        restoreEntityFromOcean(server, actor, rec);
        for (UUID tUid : linkedTargets) {
            ReturnRecord tRec = RETURN_RECORDS.remove(tUid);
            if (tRec != null) {
                Entity ent = findEntityInOcean(server, oceanLevel, tUid);
                if (ent != null && !ent.isRemoved() && ent.isAlive()) {
                    restoreEntityFromOcean(server, ent, tRec);
                }
            }
        }
        markDirty(server);
        return true;
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide) {
            return;
        }
        ModNetwork.sendToPlayer(sp, new WaterDimensionTransitionPacket(WaterDimensionTransitionPacket.STATE_CLEAR, 0));
        MinecraftServer server = sp.getServer();
        ensureLoaded(server);
        if (server != null && sp.level().dimension().equals(ABYSSAL_OCEAN_KEY)) {
            ReturnRecord rec = RETURN_RECORDS.get(sp.getUUID());
            long nowTick = server.overworld() != null ? server.overworld().getGameTime() : 0L;
            if (rec != null && nowTick >= rec.returnAtGameTime()) {
                RETURN_RECORDS.remove(sp.getUUID());
                markDirty(server);
                executePlayerReturnTeleport(server, sp, rec);
            } else if (rec == null) {
                ServerLevel fallback = server.getLevel(sp.getRespawnDimension());
                if (fallback == null) {
                    fallback = server.overworld();
                }
                if (fallback != null) {
                    BlockPos spawn = sp.getRespawnPosition() != null ? sp.getRespawnPosition() : fallback.getSharedSpawnPos();
                    ModNetwork.safeTeleport(sp, fallback, spawn.getX() + 0.5, spawn.getY() + 0.5, spawn.getZ() + 0.5,
                            sp.getYRot(), sp.getXRot());
                    sp.setSwimming(false);
                    sp.setAirSupply(sp.getMaxAirSupply());
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide) {
            return;
        }
        UUID uid = sp.getUUID();
        synchronized (PENDING_DIM_READY) {
            PENDING_DIM_READY.removeIf(p -> uid.equals(p.playerUuid));
        }
        synchronized (PENDING_RETURNS) {
            PENDING_RETURNS.removeIf(p -> uid.equals(p.playerUuid));
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        tickServer(event.getServer());
    }

    public static void tickServer(@Nullable MinecraftServer server) {
        if (server == null) {
            return;
        }
        ensureLoaded(server);
        ServerLevel oceanLevel = server.getLevel(ABYSSAL_OCEAN_KEY);

        // 0. Deliver delayed dim/return ready packets after client chunk sync (~3 ticks after teleport)
        List<PendingDimReady> readyPackets = new ArrayList<>();
        synchronized (PENDING_DIM_READY) {
            var it = PENDING_DIM_READY.iterator();
            while (it.hasNext()) {
                PendingDimReady pdr = it.next();
                pdr.ticksLeft--;
                if (pdr.ticksLeft <= 0) {
                    readyPackets.add(pdr);
                    it.remove();
                }
            }
        }
        for (PendingDimReady pdr : readyPackets) {
            ServerPlayer sp = server.getPlayerList().getPlayer(pdr.playerUuid);
            if (sp != null && !(sp instanceof FakePlayer)) {
                ModNetwork.sendToPlayer(sp, new WaterDimensionTransitionPacket(pdr.packetState, ABYSSAL_STAY_TICKS));
            }
        }

        // 0b. Advance pending return warmups (client holds FBO underwater snapshot for 5 ticks before teleporting home)
        List<PendingPlayerReturn> readyReturns = new ArrayList<>();
        synchronized (PENDING_RETURNS) {
            var it = PENDING_RETURNS.iterator();
            while (it.hasNext()) {
                PendingPlayerReturn pr = it.next();
                pr.warmupTicks--;
                if (pr.warmupTicks <= 0) {
                    readyReturns.add(pr);
                    it.remove();
                }
            }
        }
        for (PendingPlayerReturn pr : readyReturns) {
            ServerPlayer sp = server.getPlayerList().getPlayer(pr.playerUuid);
            if (sp != null && !sp.isRemoved()) {
                executePlayerReturnTeleport(server, sp, pr.rec);
            }
        }

        // 1. Advance pending plunge warmups (transfer happens silently at peak refraction tick 11 = ~0.55s)
        List<PendingPlunge> ready = new ArrayList<>();
        List<PendingPlunge> active = new ArrayList<>();
        synchronized (PENDING_PLUNGES) {
            for (PendingPlunge p : PENDING_PLUNGES) {
                p.tick++;
                if (p.tick >= PLUNGE_WARMUP_TICKS) {
                    ready.add(p);
                } else {
                    active.add(p);
                }
            }
            PENDING_PLUNGES.removeAll(ready);
        }
        for (PendingPlunge activePlunge : active) {
            tickPendingPlungeUndertow(server, activePlunge);
        }
        if (oceanLevel != null) {
            for (PendingPlunge plunge : ready) {
                executeDimensionPlunge(server, oceanLevel, plunge);
            }
        }

        // 2. Void-Equivalent Abyssal Dimension Hazard: EVERY living non-creative entity inside dies immediately/rapidly!
        if (oceanLevel == null) {
            return;
        }
        tickAbyssalVoidHazard(server, oceanLevel);
    }

    private static void tickAbyssalVoidHazard(MinecraftServer server, ServerLevel oceanLevel) {
        List<Entity> snapshot = new ArrayList<>();
        oceanLevel.getAllEntities().forEach(snapshot::add);
        for (Entity raw : snapshot) {
            LivingEntity le = EntityUtils.unwrapLiving(raw);
            if (le == null || !le.isAlive() || le.isRemoved() || VoidPrisonManager.isImprisoned(le.getUUID())) {
                continue;
            }
            if (le instanceof Player p && p.isSpectator()) {
                continue;
            }
            // Pressure starts after the horizon has crossed the camera. A return in progress
            // must not become lethal between the snapshot and the return teleport.
            if (le instanceof ServerPlayer sp) {
                ReturnRecord trip = RETURN_RECORDS.get(sp.getUUID());
                boolean descending = trip != null && trip.returnAtGameTime() - server.overworld().getGameTime()
                        > RETURN_DELAY_TICKS - DESCENT_TICKS;
                if (trip == null) {
                    synchronized (PENDING_RETURNS) {
                        if (PENDING_RETURNS.stream().anyMatch(r -> r.playerUuid.equals(sp.getUUID()))) continue;
                    }
                }
                if (descending) {
                    // Empty oxygen without triggering vanilla drowning during the visual descent.
                    sp.setAirSupply(-1);
                    Vec3 v = sp.getDeltaMovement();
                    sp.setDeltaMovement(v.x * .68, -.31, v.z * .68);
                    sp.hurtMarked = true;
                    sp.fallDistance = 0;
                    continue;
                }
            }
            le.setAirSupply(-20);
            Vec3 vel = le.getDeltaMovement();
            le.setDeltaMovement(vel.x * 0.65, Math.min(vel.y - 0.14, -0.38), vel.z * 0.65);
            le.hurtMarked = true;

            if (!(le instanceof Player)) {
                float fatal = Math.max(Float.MAX_VALUE * 0.5f, le.getMaxHealth() * 100.0f);
                ModMechanicSeverHandler.executeConceptBypassHit(
                        le, oceanLevel.damageSources().fellOutOfWorld(), fatal,
                        () -> le.hurt(oceanLevel.damageSources().fellOutOfWorld(), fatal));
                if (le.isAlive() && !le.isRemoved()) {
                    AuthorElementalSpellManager.finishDissolvedEntity(
                            oceanLevel, le, oceanLevel.damageSources().fellOutOfWorld());
                }
            } else if ((oceanLevel.getGameTime() & 3L) == 0L) {
                ModMechanicSeverHandler.executeConceptBypassHit(
                        le, oceanLevel.damageSources().fellOutOfWorld(), 8.0f,
                        () -> le.hurt(oceanLevel.damageSources().fellOutOfWorld(), 8.0f), true);
            }
        }

        if (RETURN_RECORDS.isEmpty()) {
            return;
        }
        ServerLevel ow = server.overworld();
        long nowTick = ow != null ? ow.getGameTime() : oceanLevel.getGameTime();
        List<ReturnRecord> dueReturns = new ArrayList<>();
        boolean dirty = false;
        for (ReturnRecord rec : RETURN_RECORDS.values()) {
            Entity e = findEntityInOcean(server, oceanLevel, rec.entityUuid());
            if (e == null) {
                // Keep offline players' ReturnRecords until expired by 1-hour fallback so disconnect never strands them
                if (nowTick >= rec.returnAtGameTime() + 20L * 60L * 60L) {
                    RETURN_RECORDS.remove(rec.entityUuid());
                    dirty = true;
                }
                continue;
            }
            if (e.isRemoved() || !e.isAlive()) {
                RETURN_RECORDS.remove(rec.entityUuid());
                dirty = true;
                continue;
            }
            if (nowTick >= rec.returnAtGameTime()) {
                dueReturns.add(rec);
            }
        }
        if (dirty && dueReturns.isEmpty()) {
            markDirty(server);
        }
        if (!dueReturns.isEmpty()) {
            for (ReturnRecord rec : dueReturns) {
                RETURN_RECORDS.remove(rec.entityUuid());
                Entity e = findEntityInOcean(server, oceanLevel, rec.entityUuid());
                if (e != null && !e.isRemoved() && e.isAlive()) {
                    restoreEntityFromOcean(server, e, rec);
                }
            }
            markDirty(server);
        }
    }

    private static void tickPendingPlungeUndertow(MinecraftServer server, PendingPlunge plunge) {
        ServerLevel originLevel = server.getLevel(plunge.originDim);
        if (originLevel == null) {
            return;
        }
        for (int i = 0; i < plunge.targetUuids.size(); i++) {
            UUID tUid = plunge.targetUuids.get(i);
            if (tUid.equals(plunge.casterUuid) || VoidPrisonManager.isImprisoned(tUid)) {
                continue;
            }
            LivingEntity target = resolveLiving(originLevel, tUid, plunge.targetRefs.get(i));
            if (target == null || !target.isAlive() || target.isRemoved()) {
                continue;
            }
            target.clearFire();
            target.setAirSupply(target instanceof Player ? -1 : -20);
            double dx = plunge.centerX - target.getX();
            double dz = plunge.centerZ - target.getZ();
            double hDist = Math.sqrt(dx * dx + dz * dz);
            Vec3 inDir = hDist > 0.25 ? new Vec3(dx / hDist, 0.0, dz / hDist) : Vec3.ZERO;
            Vec3 swirlDir = new Vec3(-inDir.z, 0.0, inDir.x);
            Vec3 undertow = inDir.scale(0.35).add(swirlDir.scale(0.25)).add(0.0, -0.32, 0.0);
            // The throat carries even low-health targets into the destination before applying pressure.
            if (target.isAlive() && !target.isRemoved()) {
                target.setDeltaMovement(undertow);
                target.hurtMarked = true;
                target.fallDistance = 0.0f;
            }
        }
    }

    private static void executeDimensionPlunge(MinecraftServer server, ServerLevel oceanLevel, PendingPlunge plunge) {
        ServerLevel ow = server.overworld();
        long returnTick = (ow != null ? ow.getGameTime() : oceanLevel.getGameTime()) + RETURN_DELAY_TICKS;
        ServerLevel originLevel = server.getLevel(plunge.originDim);
        if (originLevel == null) {
            return;
        }
        ServerPlayer caster = server.getPlayerList().getPlayer(plunge.casterUuid);
        double targetDestX = plunge.centerX;
        double targetDestY = ABYSSAL_SUBMERGE_Y;
        double targetDestZ = plunge.centerZ;
        boolean anyPlunged = false;
        int plungedCount = 0;

        for (int i = 0; i < plunge.targetUuids.size(); i++) {
            UUID tUid = plunge.targetUuids.get(i);
            if (tUid.equals(plunge.casterUuid) || VoidPrisonManager.isImprisoned(tUid)) {
                continue;
            }
            LivingEntity target = resolveLiving(originLevel, tUid, plunge.targetRefs.get(i));
            if (target == null || !target.isAlive() || target.isRemoved() || target == caster) {
                continue;
            }
            if (caster != null && !ConceptKnifeDispatcher.canPlayerConceptAttack(caster, target)) {
                continue;
            }
            target.setAirSupply(target instanceof Player ? -1 : -20);

            if (target instanceof ServerPlayer tp) {
                anyPlunged = true;
                plungedCount++;
                RETURN_RECORDS.put(tUid, new ReturnRecord(
                        tUid, tp.level().dimension().location(),
                        tp.getX(), tp.getY(), tp.getZ(),
                        tp.getYRot(), tp.getXRot(), returnTick));
                tp.teleportTo(oceanLevel, targetDestX, targetDestY, targetDestZ, plunge.casterYaw + 180.0f, 0.0f);
                tp.setSwimming(true);
                tp.setDeltaMovement(0.0, -0.38, 0.0);
                tp.hurtMarked = true;
                if (!(tp instanceof FakePlayer)) {
                    synchronized (PENDING_DIM_READY) {
                        PENDING_DIM_READY.add(new PendingDimReady(tp.getUUID(), WaterDimensionTransitionPacket.STATE_DIM_READY, 3));
                    }
                }
            } else {
                anyPlunged = true;
                plungedCount++;
                double offX = (i == 0) ? 0.0 : Math.cos(i * 1.9) * 1.6;
                double offZ = (i == 0) ? 0.0 : Math.sin(i * 1.9) * 1.6;
                Entity movedTarget = target.changeDimension(oceanLevel, new ITeleporter() {
                    @Override
                    public PortalInfo getPortalInfo(Entity e, ServerLevel dest, Function<ServerLevel, PortalInfo> def) {
                        return new PortalInfo(new Vec3(targetDestX + offX, targetDestY, targetDestZ + offZ),
                                new Vec3(0.0, -0.45, 0.0), e.getYRot(), e.getXRot());
                    }

                    @Override
                    public Entity placeEntity(Entity oldEnt, ServerLevel cur, ServerLevel dest, float yaw, Function<Boolean, Entity> repos) {
                        Entity placed = repos.apply(false);
                        if (placed != null) {
                            placed.moveTo(targetDestX + offX, targetDestY, targetDestZ + offZ, yaw, oldEnt.getXRot());
                            placed.setDeltaMovement(0.0, -0.45, 0.0);
                            placed.fallDistance = 0.0f;
                        }
                        return placed;
                    }

                    @Override
                    public boolean isVanilla() {
                        return false;
                    }
                });
                LivingEntity movedLiving = EntityUtils.unwrapLiving(movedTarget);
                if (movedLiving != null && !movedLiving.isRemoved() && movedLiving.level() == oceanLevel) {
                    movedLiving.setAirSupply(-20);
                    AuthorElementalSpellManager.finishDissolvedEntity(
                            oceanLevel, movedLiving, oceanLevel.damageSources().fellOutOfWorld());
                } else if (target.isAlive() && !target.isRemoved()) {
                    // Fail-safe for bosses refusing changeDimension: execute cleanly on originLevel so no target survives unharmed
                    AuthorElementalSpellManager.finishDissolvedEntity(
                            originLevel, target, originLevel.damageSources().fellOutOfWorld());
                }
            }
        }
        if (anyPlunged) {
            originLevel.playSound(null, BlockPos.containing(plunge.centerX, plunge.centerY, plunge.centerZ),
                    SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 2.0f, 0.55f);
            originLevel.playSound(null, BlockPos.containing(plunge.centerX, plunge.centerY, plunge.centerZ),
                    SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 1.5f, 0.68f);
            RealityLogLedger.appendEntry(
                    RealityLogEntry.Category.STORY,
                    "凌空朱批「水」：渊海裂缝吞噬并沉没了 " + plungedCount + " 个目标",
                    false,
                    originLevel.dimension().location().toString(),
                    BlockPos.containing(plunge.centerX, plunge.centerY, plunge.centerZ),
                    plunge.targetUuids,
                    new CompoundTag()
            );
            markDirty(server);
        }
    }

    private static void restoreEntityFromOcean(MinecraftServer server, Entity e, ReturnRecord rec) {
        ServerLevel finalDest = resolveOriginLevel(server, rec);
        if (e instanceof ServerPlayer sp) {
            if (sp instanceof FakePlayer) {
                executePlayerReturnTeleport(server, sp, rec);
                return;
            }
            BlockPos destBp = BlockPos.containing(rec.ox(), rec.oy(), rec.oz());
            finalDest.getChunkSource().addRegionTicket(TicketType.POST_TELEPORT, new ChunkPos(destBp), 3, sp.getId());
            ModNetwork.sendToPlayer(sp, new WaterDimensionTransitionPacket(
                    WaterDimensionTransitionPacket.STATE_BEGIN_RETURN, 32));
            synchronized (PENDING_RETURNS) {
                PENDING_RETURNS.add(new PendingPlayerReturn(sp.getUUID(), rec));
            }
        } else if (e.isAlive()) {
            e.changeDimension(finalDest, new ITeleporter() {
                @Override
                public PortalInfo getPortalInfo(Entity ent, ServerLevel d, Function<ServerLevel, PortalInfo> def) {
                    return new PortalInfo(new Vec3(rec.ox(), rec.oy(), rec.oz()), Vec3.ZERO, rec.yaw(), rec.pitch());
                }

                @Override
                public Entity placeEntity(Entity oldEnt, ServerLevel cur, ServerLevel d, float yaw, Function<Boolean, Entity> repos) {
                    Entity placed = repos.apply(false);
                    if (placed != null) {
                        placed.moveTo(rec.ox(), rec.oy(), rec.oz(), rec.yaw(), rec.pitch());
                        placed.setDeltaMovement(Vec3.ZERO);
                        placed.fallDistance = 0.0f;
                    }
                    return placed;
                }

                @Override
                public boolean isVanilla() {
                    return false;
                }
            });
        }
    }

    private static ServerLevel resolveOriginLevel(MinecraftServer server, ReturnRecord rec) {
        for (ServerLevel lvl : server.getAllLevels()) {
            if (lvl.dimension().location().equals(rec.originDim())) {
                return lvl;
            }
        }
        return server.overworld();
    }

    private static void executePlayerReturnTeleport(MinecraftServer server, ServerPlayer sp, ReturnRecord rec) {
        ServerLevel finalDest = resolveOriginLevel(server, rec);
        ModNetwork.safeTeleport(sp, finalDest, rec.ox(), rec.oy(), rec.oz(), rec.yaw(), rec.pitch());
        sp.setDeltaMovement(Vec3.ZERO);
        sp.fallDistance = 0.0f;
        sp.hurtMarked = true;
        sp.setSwimming(false);
        sp.setAirSupply(sp.getMaxAirSupply());
        finalDest.playSound(null, sp.blockPosition(), SoundEvents.AMBIENT_UNDERWATER_EXIT, SoundSource.PLAYERS, 1.3f, 0.92f);
        if (!(sp instanceof FakePlayer)) {
            synchronized (PENDING_DIM_READY) {
                PENDING_DIM_READY.add(new PendingDimReady(sp.getUUID(), WaterDimensionTransitionPacket.STATE_RETURN_READY, 3));
            }
        }
    }

    @Nullable
    private static Entity findEntityInOcean(MinecraftServer server, ServerLevel oceanLevel, UUID uid) {
        ServerPlayer sp = server.getPlayerList().getPlayer(uid);
        if (sp != null && sp.level() == oceanLevel) {
            return sp;
        }
        return oceanLevel.getEntity(uid);
    }

    @Nullable
    private static LivingEntity resolveLiving(ServerLevel sl, UUID uid, @Nullable WeakReference<LivingEntity> ref) {
        Entity e = sl.getEntity(uid);
        LivingEntity u = EntityUtils.unwrapLiving(e);
        if (u != null) {
            return u;
        }
        ServerPlayer sp = sl.getServer().getPlayerList().getPlayer(uid);
        if (sp != null && sp.level() == sl) {
            return sp;
        }
        if (ref != null) {
            LivingEntity r = ref.get();
            if (r != null && r.level() == sl && !r.isRemoved()) {
                return r;
            }
        }
        return null;
    }
}
