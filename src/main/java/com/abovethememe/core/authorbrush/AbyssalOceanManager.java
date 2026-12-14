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

    private record Passenger(UUID id, WeakReference<LivingEntity> entity, OceanPassage entry) {}
    private record Sample(ResourceKey<Level> dimension, Vec3 position) {}
    private static final Map<UUID, Sample> LAST_POSITION = new java.util.HashMap<>();

    private static final class PendingPlunge {
        final ResourceKey<Level> originDim;
        final UUID casterUuid;
        final List<Passenger> passengers;
        final Vec3 center;
        int tick;

        PendingPlunge(ResourceKey<Level> originDim, UUID casterUuid, List<Passenger> passengers, Vec3 center) {
            this.originDim = originDim;
            this.casterUuid = casterUuid;
            this.passengers = passengers;
            this.center = center;
        }
    }

    static boolean plunging(UUID id) {
        synchronized (PENDING_PLUNGES) {
            for (PendingPlunge p : PENDING_PLUNGES) {
                for (Passenger passenger : p.passengers) if (passenger.id.equals(id)) return true;
            }
        }
        return false;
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

    private static final Map<UUID, Long> RETRY_AFTER = new java.util.HashMap<>();
    private static final Map<UUID, ReturnRecord> RETURN_RECORDS = new ConcurrentHashMap<>();
    private static final List<PendingPlunge> PENDING_PLUNGES = new ArrayList<>();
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
        RETRY_AFTER.clear();
        LAST_POSITION.clear();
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

        if (explicitTarget == null || explicitTarget.level() != originLevel || !explicitTarget.isAlive() || explicitTarget == caster
                || explicitTarget.getUUID().equals(casterUuid)
                || VoidPrisonManager.isImprisoned(explicitTarget.getUUID())
                || (caster != null && !ConceptKnifeDispatcher.canPlayerConceptAttack(caster, explicitTarget))) {
            return false;
        }

        if (plunging(explicitTarget.getUUID())) return true;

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
                    && seen.add(le) && !plunging(le.getUUID())
                    && !VoidPrisonManager.isImprisoned(le.getUUID())
                    && le.distanceToSqr(targetPos) <= CROSSHAIR_SPLASH_RADIUS * CROSSHAIR_SPLASH_RADIUS
                    && (caster == null || ConceptKnifeDispatcher.canPlayerConceptAttack(caster, le))) {
                targets.add(le);
            }
        }

        List<Passenger> passengers = new ArrayList<>(targets.size());
        Set<ChunkPos> tickets = new HashSet<>();
        for (LivingEntity target : targets) {
            Sample last = LAST_POSITION.get(target.getUUID());
            Vec3 delta = last != null && last.dimension.equals(originLevel.dimension())
                    ? target.position().subtract(last.position) : Vec3.ZERO;
            OceanPassage entry = OceanPassage.capture(target, delta);
            passengers.add(new Passenger(target.getUUID(), new WeakReference<>(target), entry));
            ChunkPos chunk = new ChunkPos(target.blockPosition());
            if (tickets.add(chunk)) {
                oceanLevel.getChunkSource().addRegionTicket(TicketType.POST_TELEPORT, chunk, 3, target.getId());
            }
        }

        long seed = originLevel.getRandom().nextLong();
        // Broadcast Overworld chasm & waterspout swallow VFX to nearby players (caster watches from dry land!)
        AuthorCalligraphyManager.broadcastNearby(originLevel, targetPos, new AuthorCalligraphyVfxPacket(
                AuthorCalligraphyVfxPacket.PHASE_WATER_SUBMERGE,
                AuthorCalligraphySpell.WATER.ordinal(), casterUuid, explicitTarget.getId(),
                targetPos.x, targetPos.y, targetPos.z,
                16.0f, 16.0f, 0f, OVERWORLD_WATER_VFX_TICKS, seed));

        for (Passenger passenger : passengers) {
            LivingEntity t = passenger.entity.get();
            if (t == null) continue;
            t.setAirSupply(t instanceof Player ? -1 : -20);
            t.setDeltaMovement(passenger.entry.drift().add(0, -.25, 0));
            t.hurtMarked = true;
            if (t instanceof ServerPlayer targetPlayer && !(targetPlayer instanceof FakePlayer)) {
                ModNetwork.sendToPlayer(targetPlayer, new WaterDimensionTransitionPacket(
                        WaterDimensionTransitionPacket.STATE_BEGIN_PLUNGE, ABYSSAL_STAY_TICKS));
            }
        }

        PendingPlunge plunge = new PendingPlunge(originLevel.dimension(), casterUuid, passengers, targetPos);
        synchronized (PENDING_PLUNGES) {
            PENDING_PLUNGES.add(plunge);
        }
        return true;
    }

    public static boolean returnFromOcean(ServerLevel oceanLevel, ServerPlayer actor) {
        MinecraftServer server = oceanLevel.getServer();
        UUID id = actor.getUUID();
        ReturnRecord rec = RETURN_RECORDS.get(id);
        if (rec == null || actor.level() != oceanLevel || !oceanLevel.dimension().equals(ABYSSAL_OCEAN_KEY)
                || VoidPrisonManager.isImprisoned(id) || !actor.isAlive() || returning(id)
                || server.overworld().getGameTime() < RETRY_AFTER.getOrDefault(id, 0L)) return false;
        // Store the requested departure before starting the animation. A disconnect or
        // restart during the five-tick warmup must resume the return, not lose it.
        ReturnRecord due = new ReturnRecord(id, rec.originDim(), rec.ox(), rec.oy(), rec.oz(),
                rec.yaw(), rec.pitch(), server.overworld().getGameTime());
        RETURN_RECORDS.put(id, due);
        markDirty(server);
        beginReturn(server, actor, due);
        return true;
    }

    private static boolean returning(UUID id) {
        synchronized (PENDING_RETURNS) {
            return PENDING_RETURNS.stream().anyMatch(r -> r.playerUuid.equals(id));
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide) {
            return;
        }
        ModNetwork.sendToPlayer(sp, new WaterDimensionTransitionPacket(WaterDimensionTransitionPacket.STATE_CLEAR, 0));
        MinecraftServer server = sp.getServer();
        ensureLoaded(server);
        if (server == null) return;
        if (!sp.level().dimension().equals(ABYSSAL_OCEAN_KEY)) {
            if (RETURN_RECORDS.remove(sp.getUUID()) != null) markDirty(server);
            return;
        }
        if (!RETURN_RECORDS.containsKey(sp.getUUID())) {
            ServerLevel home = server.getLevel(sp.getRespawnDimension());
            BlockPos spawn = home == null ? null : sp.getRespawnPosition();
            if (home == null) home = server.overworld();
            if (spawn == null) spawn = home.getSharedSpawnPos();
            RETURN_RECORDS.put(sp.getUUID(), new ReturnRecord(sp.getUUID(), home.dimension().location(),
                    spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, sp.getYRot(), sp.getXRot(),
                    server.overworld().getGameTime()));
            markDirty(server);
        }
        // Due tickets are picked up by the regular server tick after the login completes.
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide) {
            return;
        }
        UUID uid = sp.getUUID();
        RETRY_AFTER.remove(uid);
        LAST_POSITION.remove(uid);
        synchronized (PENDING_PLUNGES) {
            for (PendingPlunge p : PENDING_PLUNGES) p.passengers.removeIf(t -> t.id.equals(uid));
        }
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

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            LAST_POSITION.put(player.getUUID(), new Sample(player.level().dimension(), player.position()));
        }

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
            if (sp != null && !(sp instanceof FakePlayer)
                    && (sp.level() == oceanLevel) == (pdr.packetState == WaterDimensionTransitionPacket.STATE_DIM_READY)) {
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
            if (sp != null && sp.isAlive() && sp.level() == oceanLevel && RETURN_RECORDS.get(pr.playerUuid) == pr.rec) {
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
                if (trip != null && trip.returnAtGameTime() <= server.overworld().getGameTime()) continue;
                if (descending) {
                    // Empty oxygen without triggering vanilla drowning during the visual descent.
                    sp.setAirSupply(-1);
                    Vec3 v = sp.getDeltaMovement();
                    double drag = trip.returnAtGameTime() - server.overworld().getGameTime() == RETURN_DELAY_TICKS ? 1 : .85;
                    sp.setDeltaMovement(v.x * drag, -.31, v.z * drag);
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
        for (ReturnRecord rec : RETURN_RECORDS.values()) {
            ServerPlayer sp = server.getPlayerList().getPlayer(rec.entityUuid());
            if (sp == null) continue; // Offline: the saved origin remains valid across restarts.
            if (sp.level() != oceanLevel || !sp.isAlive()) {
                RETRY_AFTER.remove(rec.entityUuid());
                if (RETURN_RECORDS.remove(rec.entityUuid(), rec)) markDirty(server);
            } else if (nowTick >= rec.returnAtGameTime() && !returning(rec.entityUuid())
                    && nowTick >= RETRY_AFTER.getOrDefault(rec.entityUuid(), 0L)
                    && !VoidPrisonManager.isImprisoned(rec.entityUuid())) {
                beginReturn(server, sp, rec);
            }
        }
    }

    private static void tickPendingPlungeUndertow(MinecraftServer server, PendingPlunge plunge) {
        ServerLevel originLevel = server.getLevel(plunge.originDim);
        if (originLevel == null) {
            return;
        }
        for (Passenger passenger : plunge.passengers) {
            UUID tUid = passenger.id;
            if (tUid.equals(plunge.casterUuid) || VoidPrisonManager.isImprisoned(tUid)) {
                continue;
            }
            LivingEntity target = passenger.entity.get();
            if (target == null || target.level() != originLevel || !target.isAlive() || target.isRemoved()) {
                continue;
            }
            target.clearFire();
            target.setAirSupply(target instanceof Player ? -1 : -20);
            Vec3 drift = passenger.entry.drift();
            double pull = Math.min(.14, drift.horizontalDistance() * .25);
            Vec3 toward = plunge.center.subtract(target.position()).multiply(1, 0, 1);
            if (drift.lengthSqr() == 0) pull = Math.min(.22, toward.length() * .2);
            target.setDeltaMovement(drift.scale(.6).add(toward.normalize().scale(pull)).add(0, -.32, 0));
            target.hurtMarked = true;
            target.fallDistance = 0;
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
        List<UUID> plunged = new ArrayList<>();

        for (Passenger passenger : plunge.passengers) {
            UUID tUid = passenger.id;
            LivingEntity target = passenger.entity.get();
            if (target == null || target.level() != originLevel || !target.isAlive() || target.isRemoved()
                    || target == caster || tUid.equals(plunge.casterUuid) || VoidPrisonManager.isImprisoned(tUid)
                    || (caster != null && !ConceptKnifeDispatcher.canPlayerConceptAttack(caster, target))) {
                if (target instanceof ServerPlayer sp && !sp.isRemoved()) cancelTransition(sp);
                continue;
            }
            target.setAirSupply(target instanceof Player ? -1 : -20);

            OceanPassage entry = passenger.entry;
            Vec3 destination = new Vec3(entry.origin().x, ABYSSAL_SUBMERGE_Y, entry.origin().z);
            if (target instanceof ServerPlayer tp) {
                tp.teleportTo(oceanLevel, destination.x, destination.y, destination.z, entry.yaw(), entry.pitch());
                if (tp.level() != oceanLevel) {
                    cancelTransition(tp);
                    continue;
                }
                RETURN_RECORDS.put(tUid, new ReturnRecord(tUid, plunge.originDim.location(),
                        entry.origin().x, entry.origin().y, entry.origin().z, entry.yaw(), entry.pitch(), returnTick));
                tp.setSwimming(true);
                tp.setDeltaMovement(entry.drift().add(0, -.31, 0));
                tp.fallDistance = 0;
                tp.hurtMarked = true;
                if (!(tp instanceof FakePlayer)) {
                    tp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(tp));
                    synchronized (PENDING_DIM_READY) {
                        PENDING_DIM_READY.add(new PendingDimReady(tUid, WaterDimensionTransitionPacket.STATE_DIM_READY, 3));
                    }
                }
            } else {
                Vec3 velocity = entry.drift().add(0, -.45, 0);
                Entity movedTarget = target.changeDimension(oceanLevel, new ITeleporter() {
                    @Override
                    public PortalInfo getPortalInfo(Entity e, ServerLevel dest, Function<ServerLevel, PortalInfo> def) {
                        return new PortalInfo(destination,
                                velocity, entry.yaw(), entry.pitch());
                    }

                    @Override
                    public Entity placeEntity(Entity oldEnt, ServerLevel cur, ServerLevel dest, float yaw, Function<Boolean, Entity> repos) {
                        Entity placed = repos.apply(false);
                        if (placed != null) {
                            placed.moveTo(destination.x, destination.y, destination.z, entry.yaw(), entry.pitch());
                            placed.setDeltaMovement(velocity);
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
            plunged.add(tUid);
        }
        if (!plunged.isEmpty()) {
            originLevel.playSound(null, BlockPos.containing(plunge.center),
                    SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 2.0f, 0.55f);
            originLevel.playSound(null, BlockPos.containing(plunge.center),
                    SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 1.5f, 0.68f);
            RealityLogLedger.appendEntry(
                    RealityLogEntry.Category.STORY,
                    "凌空朱批「水」：渊海裂缝吞噬并沉没了 " + plunged.size() + " 个目标",
                    false,
                    originLevel.dimension().location().toString(),
                    BlockPos.containing(plunge.center),
                    plunged,
                    new CompoundTag()
            );
            markDirty(server);
        }
    }

    private static void cancelTransition(ServerPlayer sp) {
        sp.setAirSupply(sp.getMaxAirSupply());
        if (!(sp instanceof FakePlayer)) {
            ModNetwork.sendToPlayer(sp, new WaterDimensionTransitionPacket(WaterDimensionTransitionPacket.STATE_CLEAR, 0));
        }
    }

    private static ServerLevel resolveOriginLevel(MinecraftServer server, ReturnRecord rec) {
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, rec.originDim()));
        return level == null || level.dimension().equals(ABYSSAL_OCEAN_KEY) ? server.overworld() : level;
    }

    private static Vec3 anchor(ServerLevel home, ReturnRecord rec) {
        if (home.dimension().location().equals(rec.originDim())) {
            Vec3 point = new Vec3(rec.ox(), rec.oy(), rec.oz());
            if (Double.isFinite(point.lengthSqr()) && home.getWorldBorder().isWithinBounds(BlockPos.containing(point))) {
                return point;
            }
        }
        return Vec3.atBottomCenterOf(home.getSharedSpawnPos());
    }

    private static void beginReturn(MinecraftServer server, ServerPlayer sp, ReturnRecord rec) {
        if (sp instanceof FakePlayer) {
            executePlayerReturnTeleport(server, sp, rec);
            return;
        }
        ServerLevel home = resolveOriginLevel(server, rec);
        ChunkPos chunk = new ChunkPos(BlockPos.containing(anchor(home, rec)));
        home.getChunkSource().addRegionTicket(TicketType.POST_TELEPORT, chunk, 3, sp.getId());
        ModNetwork.sendToPlayer(sp, new WaterDimensionTransitionPacket(WaterDimensionTransitionPacket.STATE_BEGIN_RETURN, 32));
        synchronized (PENDING_RETURNS) {
            PENDING_RETURNS.add(new PendingPlayerReturn(sp.getUUID(), rec));
        }
    }

    private static void executePlayerReturnTeleport(MinecraftServer server, ServerPlayer sp, ReturnRecord rec) {
        if (VoidPrisonManager.isImprisoned(sp.getUUID())) {
            cancelTransition(sp);
            return;
        }
        ServerLevel home = resolveOriginLevel(server, rec);
        var safe = OceanPassage.landing(home, sp, anchor(home, rec), rec.yaw())
                .or(() -> OceanPassage.landing(home, sp, Vec3.atBottomCenterOf(home.getSharedSpawnPos()), rec.yaw()));
        if (safe.isPresent()) {
            Vec3 pos = safe.get();
            ModNetwork.safeTeleport(sp, home, pos.x, pos.y, pos.z, rec.yaw(), rec.pitch());
        }
        if (safe.isEmpty() || sp.level() != home) {
            RETRY_AFTER.put(sp.getUUID(), server.overworld().getGameTime() + 60);
            cancelTransition(sp);
            return;
        }
        RETRY_AFTER.remove(sp.getUUID());
        RETURN_RECORDS.remove(sp.getUUID(), rec);
        markDirty(server);
        sp.setDeltaMovement(Vec3.ZERO);
        sp.fallDistance = 0;
        sp.hurtMarked = true;
        sp.setSwimming(false);
        sp.setAirSupply(sp.getMaxAirSupply());
        home.playSound(null, sp.blockPosition(), SoundEvents.AMBIENT_UNDERWATER_EXIT, SoundSource.PLAYERS, 1.3f, .92f);
        if (!(sp instanceof FakePlayer)) {
            synchronized (PENDING_DIM_READY) {
                PENDING_DIM_READY.add(new PendingDimReady(sp.getUUID(), WaterDimensionTransitionPacket.STATE_RETURN_READY, 3));
            }
        }
    }
}
