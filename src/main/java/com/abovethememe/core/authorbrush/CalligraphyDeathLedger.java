package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Real-time 30-minute regional death ledger for 「生」(Resurrection / Botanical Reconstruction).
 * Records living entity deaths across all levels with full appearance/equipment NBT and real epoch time.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class CalligraphyDeathLedger {

    public static final String SAVED_DATA_NAME = "abovethememe_calligraphy_death_ledger";
    public static final long RETENTION_WINDOW_MS = 30L * 60L * 1000L;
    public static final double RESURRECT_RADIUS = 36.0;
    public static final int MAX_RECORDS = 512;
    public static final int MAX_RESURRECT_PER_CAST = 32;

    public record DeathRecord(
            UUID recordId,
            String entityTypeId,
            boolean isPlayer,
            @Nullable UUID playerUuid,
            String displayName,
            ResourceLocation dimension,
            double x,
            double y,
            double z,
            float bbWidth,
            float bbHeight,
            long deathEpochMs,
            CompoundTag entityNbt
    ) {
        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("recordId", recordId);
            tag.putString("type", entityTypeId);
            tag.putBoolean("isPlayer", isPlayer);
            if (playerUuid != null) {
                tag.putUUID("playerUuid", playerUuid);
            }
            tag.putString("name", displayName);
            tag.putString("dim", dimension.toString());
            tag.putDouble("x", x);
            tag.putDouble("y", y);
            tag.putDouble("z", z);
            tag.putFloat("w", bbWidth);
            tag.putFloat("h", bbHeight);
            tag.putLong("ts", deathEpochMs);
            if (entityNbt != null && !entityNbt.isEmpty()) {
                tag.put("nbt", entityNbt.copy());
            }
            return tag;
        }

        @Nullable
        static DeathRecord load(CompoundTag tag) {
            if (!tag.hasUUID("recordId") || !tag.contains("dim", Tag.TAG_STRING)) {
                return null;
            }
            ResourceLocation dim = ResourceLocation.tryParse(tag.getString("dim"));
            if (dim == null) {
                return null;
            }
            return new DeathRecord(
                    tag.getUUID("recordId"),
                    tag.getString("type"),
                    tag.getBoolean("isPlayer"),
                    tag.hasUUID("playerUuid") ? tag.getUUID("playerUuid") : null,
                    tag.getString("name"),
                    dim,
                    tag.getDouble("x"),
                    tag.getDouble("y"),
                    tag.getDouble("z"),
                    Math.max(0.4f, tag.getFloat("w")),
                    Math.max(0.6f, tag.getFloat("h")),
                    tag.getLong("ts"),
                    tag.contains("nbt", Tag.TAG_COMPOUND) ? tag.getCompound("nbt") : new CompoundTag()
            );
        }
    }

    public static final class LedgerSavedData extends SavedData {
        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            long now = System.currentTimeMillis();
            synchronized (RECORDS) {
                pruneExpiredLocked(now);
                for (DeathRecord r : RECORDS) {
                    list.add(r.save());
                }
            }
            tag.put("deaths", list);
            return tag;
        }

        static LedgerSavedData load(CompoundTag tag) {
            synchronized (RECORDS) {
                RECORDS.clear();
                ListTag list = tag.getList("deaths", Tag.TAG_COMPOUND);
                long now = System.currentTimeMillis();
                for (int i = 0; i < list.size(); i++) {
                    DeathRecord r = DeathRecord.load(list.getCompound(i));
                    if (r != null && (now - r.deathEpochMs()) >= 0L && (now - r.deathEpochMs()) <= RETENTION_WINDOW_MS) {
                        RECORDS.add(r);
                    }
                }
            }
            return new LedgerSavedData();
        }
    }

    private static final List<DeathRecord> RECORDS = new ArrayList<>();
    private static volatile boolean loadedFromDisk = false;

    private CalligraphyDeathLedger() {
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
        synchronized (RECORDS) {
            RECORDS.clear();
        }
        loadedFromDisk = false;
    }

    private static void ensureLoaded(@Nullable MinecraftServer server) {
        if (loadedFromDisk || server == null) {
            return;
        }
        ServerLevel overworld = server.overworld();
        if (overworld != null) {
            overworld.getDataStorage().computeIfAbsent(LedgerSavedData::load, LedgerSavedData::new, SAVED_DATA_NAME);
            loadedFromDisk = true;
        }
    }

    private static void markDirty(@Nullable MinecraftServer server) {
        if (server == null) {
            return;
        }
        ServerLevel overworld = server.overworld();
        if (overworld != null) {
            LedgerSavedData data = overworld.getDataStorage()
                    .computeIfAbsent(LedgerSavedData::load, LedgerSavedData::new, SAVED_DATA_NAME);
            data.setDirty();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity living = event.getEntity();
        if (living == null || living.level().isClientSide || !(living.level() instanceof ServerLevel sl)) {
            return;
        }
        if ((Object) living instanceof PartEntity<?>) {
            return;
        }
        ensureLoaded(sl.getServer());
        recordDeath(sl, living, System.currentTimeMillis());
    }

    public static void recordDeath(ServerLevel sl, LivingEntity living, long epochMs) {
        if (sl == null || living == null) {
            return;
        }
        boolean isPlayer = living instanceof Player;
        ResourceLocation typeRl = ForgeRegistries.ENTITY_TYPES.getKey(living.getType());
        String typeId = typeRl != null ? typeRl.toString() : "minecraft:pig";
        CompoundTag savedNbt = new CompoundTag();
        if (!isPlayer) {
            try {
                living.saveWithoutId(savedNbt);
                sanitizeResurrectNbt(savedNbt);
            } catch (Throwable ignored) {
                savedNbt = new CompoundTag();
            }
        }
        String name = living instanceof ServerPlayer sp
                ? sp.getGameProfile().getName()
                : living.getDisplayName().getString();
        DeathRecord rec = new DeathRecord(
                UUID.randomUUID(),
                typeId,
                isPlayer,
                isPlayer ? living.getUUID() : null,
                name,
                sl.dimension().location(),
                living.getX(),
                living.getY(),
                living.getZ(),
                Math.max(0.4f, living.getBbWidth()),
                Math.max(0.6f, living.getBbHeight()),
                epochMs,
                savedNbt
        );
        synchronized (RECORDS) {
            pruneExpiredLocked(epochMs);
            if (!isPlayer) {
                ResourceLocation dimRl = sl.dimension().location();
                double lx = living.getX(), ly = living.getY(), lz = living.getZ();
                for (DeathRecord r : RECORDS) {
                    if (!r.isPlayer() && dimRl.equals(r.dimension()) && typeId.equals(r.entityTypeId())
                            && Math.abs(epochMs - r.deathEpochMs()) <= 250L) {
                        double dx = r.x() - lx, dy = r.y() - ly, dz = r.z() - lz;
                        if ((dx * dx + dy * dy + dz * dz) <= 1.0) {
                            return;
                        }
                    }
                }
            }
            if (isPlayer && rec.playerUuid() != null) {
                RECORDS.removeIf(r -> r.isPlayer() && rec.playerUuid().equals(r.playerUuid()));
            }
            RECORDS.add(rec);
            while (RECORDS.size() > MAX_RECORDS) {
                RECORDS.remove(0);
            }
        }
        markDirty(sl.getServer());
    }

    private static void sanitizeResurrectNbt(CompoundTag tag) {
        tag.remove("UUID");
        tag.remove("Pos");
        tag.remove("Motion");
        tag.remove("FallDistance");
        tag.remove("Fire");
        tag.remove("Air");
        tag.remove("HurtTime");
        tag.remove("HurtByTimestamp");
        tag.remove("DeathTime");
        tag.remove("Health");
        tag.remove("abovethememe:sever_killed");
        if (tag.contains("ForgeData", Tag.TAG_COMPOUND)) {
            CompoundTag fd = tag.getCompound("ForgeData");
            fd.remove("abovethememe:sever_killed");
        }
    }

    /**
     * Pure deterministic check for whether a death record qualifies for 「生」 resurrection
     * within the real-world 30-minute window and spatial radius.
     */
    public static boolean isRecordEligible(@Nullable DeathRecord rec,
                                           @Nullable ResourceLocation dimension,
                                           double cx, double cy, double cz,
                                           double radius,
                                           long nowEpochMs) {
        if (rec == null || dimension == null || !dimension.equals(rec.dimension())) {
            return false;
        }
        long ageMs = nowEpochMs - rec.deathEpochMs();
        if (ageMs < 0L || ageMs > RETENTION_WINDOW_MS) {
            return false;
        }
        double dx = rec.x() - cx;
        double dy = rec.y() - cy;
        double dz = rec.z() - cz;
        return (dx * dx + dy * dy + dz * dz) <= (radius * radius);
    }

    public static List<DeathRecord> consumeEligibleDeaths(ServerLevel sl, Vec3 center, double radius,
                                                          long nowEpochMs, int maxCount) {
        ensureLoaded(sl.getServer());
        ResourceLocation dim = sl.dimension().location();
        List<DeathRecord> picked = new ArrayList<>();
        synchronized (RECORDS) {
            pruneExpiredLocked(nowEpochMs);
            Iterator<DeathRecord> it = RECORDS.iterator();
            while (it.hasNext() && picked.size() < maxCount) {
                DeathRecord r = it.next();
                if (!isRecordEligible(r, dim, center.x, center.y, center.z, radius, nowEpochMs)) {
                    continue;
                }
                if (r.isPlayer() && r.playerUuid() != null) {
                    ServerPlayer online = sl.getServer().getPlayerList().getPlayer(r.playerUuid());
                    if (online == null || online.isRemoved()) {
                        continue;
                    }
                }
                picked.add(r);
                it.remove();
            }
        }
        if (!picked.isEmpty()) {
            markDirty(sl.getServer());
        }
        return picked;
    }

    @Nullable
    public static LivingEntity reconstructEntity(ServerLevel sl, DeathRecord rec) {
        if (sl == null || rec == null) {
            return null;
        }
        if (rec.isPlayer() && rec.playerUuid() != null) {
            ServerPlayer sp = sl.getServer().getPlayerList().getPlayer(rec.playerUuid());
            if (sp != null && !sp.isRemoved()) {
                boolean wasRespawned = false;
                if (sp.isDeadOrDying()) {
                    if (sp.connection != null && !(sp instanceof FakePlayer)) {
                        sp = com.abovethememe.core.conceptknife.InPlaceReviveHelper.respawnInPlace(
                                sp,
                                new com.abovethememe.core.conceptknife.InPlaceReviveHelper.DeathOrigin(
                                        sl, rec.x(), rec.y(), rec.z(), sp.getYRot(), sp.getXRot()),
                                true);
                        wasRespawned = true;
                    } else {
                        return null;
                    }
                } else if (sp.isSpectator() && sl.getServer().isHardcore()) {
                    sp.setGameMode(GameType.SURVIVAL);
                    wasRespawned = true;
                }
                if (!VoidPrisonManager.isImprisoned(sp.getUUID()) && (wasRespawned || sp.level() == sl)) {
                    if (sp.level() != sl || sp.position().distanceToSqr(rec.x(), rec.y(), rec.z()) > 0.01) {
                        if (sp.connection != null && !(sp instanceof FakePlayer)) {
                            sp.teleportTo(sl, rec.x(), rec.y(), rec.z(), sp.getYRot(), sp.getXRot());
                        } else {
                            sp.moveTo(rec.x(), rec.y(), rec.z(), sp.getYRot(), sp.getXRot());
                        }
                    }
                    sp.setDeltaMovement(Vec3.ZERO);
                    sp.fallDistance = 0.0f;
                    sp.hurtMarked = true;
                }
                sp.setHealth(sp.getMaxHealth());
                sp.getFoodData().setFoodLevel(20);
                sp.clearFire();
                if (wasRespawned) {
                    sp.removeAllEffects();
                } else {
                    sp.getActiveEffects().stream()
                            .filter(eff -> !eff.getEffect().isBeneficial())
                            .map(net.minecraft.world.effect.MobEffectInstance::getEffect)
                            .toList()
                            .forEach(sp::removeEffect);
                }
                return sp;
            }
            return null;
        }

        EntityType<?> type = EntityType.byString(rec.entityTypeId()).orElse(null);
        if (type == null) {
            return null;
        }
        Entity raw = type.create(sl);
        if (!(raw instanceof LivingEntity living)) {
            if (raw != null) {
                raw.discard();
            }
            return null;
        }
        if (rec.entityNbt() != null && !rec.entityNbt().isEmpty()) {
            try {
                CompoundTag copy = rec.entityNbt().copy();
                sanitizeResurrectNbt(copy);
                living.load(copy);
            } catch (Throwable ignored) {
            }
        }
        living.setUUID(UUID.randomUUID());
        living.getPersistentData().remove("abovethememe:sever_killed");
        living.moveTo(rec.x(), rec.y(), rec.z(), sl.getRandom().nextFloat() * 360.0f, 0.0f);
        living.setHealth(living.getMaxHealth());
        living.deathTime = 0;
        living.hurtTime = 0;
        living.clearFire();
        living.removeAllEffects();
        living.setDeltaMovement(Vec3.ZERO);
        living.fallDistance = 0.0f;
        final boolean[] added = {false};
        AuthorWorldLawManager.withAuthorSpawning(() -> added[0] = sl.addFreshEntity(living));
        if (!added[0]) {
            return null;
        }
        return living;
    }

    private static void pruneExpiredLocked(long nowEpochMs) {
        RECORDS.removeIf(r -> {
            long age = nowEpochMs - r.deathEpochMs();
            return age < 0L || age > RETENTION_WINDOW_MS;
        });
    }
}
