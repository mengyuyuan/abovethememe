package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityEvents;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.entity.ImpostorEntity;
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
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;

/**
 * Real-time 30-minute regional death ledger for 「生」(Resurrection / Botanical Reconstruction).
 * Keeps appearance and variant data, excluding dropped inventory and equipment.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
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
        public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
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
                PENDING.clear();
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
    // Only an in-flight animation owns a claim. The durable record survives until a spawn succeeds.
    private static final Map<UUID, Integer> PENDING = new HashMap<>();
    private static final int CLAIM_TICKS = 1200;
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
            PENDING.clear();
        }
        loadedFromDisk = false;
    }

    private static void ensureLoaded(@Nullable MinecraftServer server) {
        if (loadedFromDisk || server == null) {
            return;
        }
        ServerLevel overworld = server.overworld();
        if (overworld != null) {
            overworld.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(LedgerSavedData::new, (tag, provider) -> LedgerSavedData.load(tag)), SAVED_DATA_NAME);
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
                    .computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(LedgerSavedData::new, (tag, provider) -> LedgerSavedData.load(tag)), SAVED_DATA_NAME);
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
        ensureLoaded(sl.getServer());
        boolean isPlayer = living instanceof Player;
        ResourceLocation typeRl = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(living.getType());
        if (typeRl == null) return;
        String typeId = typeRl.toString();
        CompoundTag savedNbt=isPlayer?new CompoundTag():LifeHistory.snapshot(living);
        savedNbt.putUUID("inkDeath",LifeHistory.ticket(living));
        String name = living instanceof ServerPlayer sp
                ? sp.getGameProfile().getName()
                : living.getDisplayName().getString();
        DeathRecord rec = new DeathRecord(
                isPlayer ? UUID.randomUUID() : living.getUUID(),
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
            pruneExpiredLocked(System.currentTimeMillis());
            // The manual boss fallback and Forge death event can both report one victim.
            // Separate individuals of the same species may die in exactly the same spot.
            RECORDS.removeIf(r -> {
                if (!(isPlayer ? rec.playerUuid().equals(r.playerUuid()) : rec.recordId().equals(r.recordId()))) return false;
                PENDING.remove(r.recordId());
                return true;
            });
            RECORDS.add(rec);
            while (RECORDS.size() > MAX_RECORDS) {
                int evict = 0;
                while (evict < RECORDS.size() && PENDING.containsKey(RECORDS.get(evict).recordId())) evict++;
                RECORDS.remove(Math.min(evict, RECORDS.size() - 1));
            }
        }
        markDirty(sl.getServer());
    }

    static void sanitizeResurrectNbt(CompoundTag tag) {
        // Death already paid out the original items. Never reconstruct a second copy of
        // equipment, inventories, riders or a nested Forge item-handler payload.
        for (String key : List.of("Passengers", "Leash", "ArmorItems", "HandItems", "Inventory", "Items",
                "ArmorItem", "SaddleItem", "DecorItem", "Saddle", "ChestedHorse", "DeathLootTableSeed")) {
            tag.remove(key);
        }
        tag.putString("DeathLootTable", "minecraft:empty");
        // Recipes are prices and stock, not a second set of dropped goods.
        var offers=tag.get("Offers");
        var modern=tag.get("offers");
        tag.remove("Offers");
        tag.remove("offers");
        stripItemStacks(tag, 0);
        if (offers!=null) tag.put("Offers",offers);
        if (modern!=null) tag.put("offers",modern);
        tag.remove("inkDeath");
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
        if (tag.contains("NeoForgeData", Tag.TAG_COMPOUND)) {
            CompoundTag fd = tag.getCompound("NeoForgeData");
            fd.remove("abovethememe:sever_killed");
        }
    }

    private static void stripItemStacks(Tag node, int depth) {
        if (depth >= 32) return;
        if (node instanceof CompoundTag compound) {
            if (compound.contains("id", Tag.TAG_STRING) && (compound.contains("Count", Tag.TAG_ANY_NUMERIC) || compound.contains("count", Tag.TAG_ANY_NUMERIC))) {
                compound.putString("id", "minecraft:air");
                compound.putInt("count",0);
                compound.remove("components");
                compound.remove("Count");
                compound.remove("tag");
                compound.remove("ForgeCaps");
                return;
            }
            for (String key : compound.getAllKeys()) stripItemStacks(compound.get(key), depth + 1);
        } else if (node instanceof ListTag list && (list.getElementType() == Tag.TAG_COMPOUND
                || list.getElementType() == Tag.TAG_LIST)) {
            for (Tag child : list) stripItemStacks(child, depth + 1);
        }
    }

    private static boolean canRevive(@Nullable ServerPlayer player) {
        // A client may leave the death screen open long after the body has been
        // removed from the world. Both callers look up the current online session.
        if (player == null) return false;
        if (player.isDeadOrDying()) {
            return !player.isRemoved() || player.getRemovalReason() == Entity.RemovalReason.KILLED;
        }
        return !player.isRemoved() && player.isSpectator() && player.serverLevel().getServer().isHardcore();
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
            int nowTick = sl.getServer().getTickCount();
            PENDING.values().removeIf(start -> nowTick - start >= CLAIM_TICKS);
            pruneExpiredLocked(nowEpochMs);
            for (DeathRecord r : RECORDS) {
                if (picked.size() >= maxCount) break;
                if (PENDING.containsKey(r.recordId())) continue;
                if (!isRecordEligible(r, dim, center.x, center.y, center.z, radius, nowEpochMs)) {
                    continue;
                }
                if (r.isPlayer()) {
                    if (r.playerUuid() == null) continue;
                    ServerPlayer online = sl.getServer().getPlayerList().getPlayer(r.playerUuid());
                    if (!canRevive(online)) continue;
                } else {
                    ResourceLocation type = ResourceLocation.tryParse(r.entityTypeId());
                    if (type == null || !net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(type)) continue;
                    Entity existing = sl.getEntity(r.recordId());
                    if (existing != null && existing.isAlive()) continue;
                }
                picked.add(r);
                PENDING.put(r.recordId(), nowTick);
            }
        }
        return picked;
    }

    @Nullable
    public static LivingEntity reconstructEntity(ServerLevel sl, DeathRecord rec) {
        if (sl == null || rec == null || !sl.dimension().location().equals(rec.dimension())) return null;
        synchronized (RECORDS) {
            if (!PENDING.containsKey(rec.recordId()) || !RECORDS.contains(rec)) return null;
        }
        LivingEntity restored = null;
        try {
            restored = restore(sl, rec);
            return restored;
        } catch (RuntimeException | LinkageError failure) {
            AboveTheMemeMod.LOGGER.debug("Unable to reconstruct {}", rec.entityTypeId(), failure);
            return null;
        } finally {
            synchronized (RECORDS) {
                PENDING.remove(rec.recordId());
                if (restored != null) RECORDS.remove(rec);
            }
            if (restored != null) {
                markDirty(sl.getServer());
                if (rec.entityNbt()!=null && rec.entityNbt().hasUUID("inkDeath"))
                    LifeHistory.redeemed(rec.isPlayer()?rec.playerUuid():rec.recordId(),rec.entityNbt().getUUID("inkDeath"));
            }
        }
    }

    @Nullable
    private static LivingEntity restore(ServerLevel sl, DeathRecord rec) {
        if (rec.isPlayer() && rec.playerUuid() != null) {
            ServerPlayer sp = sl.getServer().getPlayerList().getPlayer(rec.playerUuid());
            if (canRevive(sp)) {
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
                            .filter(eff -> !eff.getEffect().value().isBeneficial())
                            .map(net.minecraft.world.effect.MobEffectInstance::getEffect)
                            .toList()
                            .forEach(sp::removeEffect);
                }
                return sp;
            }
            return null;
        }

        Entity existing = sl.getEntity(rec.recordId());
        if (existing != null && existing.isAlive()) return null;
        ResourceLocation key = ResourceLocation.tryParse(rec.entityTypeId());
        if (key == null || !net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(key)) return null;
        EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
        if (type == null) {
            return null;
        }
        Entity raw = com.abovethememe.util.EntityFactory.create(type,sl);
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
                if (living instanceof ImpostorEntity) {
                    copy.remove("MeltTicks");
                    copy.remove("DisguiseProbes");
                }
                living.load(copy);
            } catch (Throwable ignored) {
            }
        }
        living.setUUID(UUID.randomUUID());
        living.getPersistentData().remove("abovethememe:sever_killed");
        // Clear both persisted and runtime state before the ordinary entity join hook runs.
        WorldConceptHandler.clearFrozenExecution(living);
        SeveredCapabilityProvider.get(living).ifPresent(cap -> {
            SeveredCapabilityEvents.clearPreviousBodyDamage(cap);
            SeveredCapabilityProvider.syncToPersistentData(living, cap);
        });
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
            living.discard();
            return null;
        }
        com.abovethememe.core.egg.EggBond.reconstructed(rec.recordId(), living);
        return living;
    }

    static void redeem(MinecraftServer server,UUID ticket) {
        ensureLoaded(server);
        boolean changed;
        synchronized (RECORDS) {
            changed=RECORDS.removeIf(r->{
                if (r.entityNbt()==null || !r.entityNbt().hasUUID("inkDeath")
                        || !ticket.equals(r.entityNbt().getUUID("inkDeath"))) return false;
                PENDING.remove(r.recordId());
                return true;
            });
        }
        if (changed) markDirty(server);
    }

    private static void pruneExpiredLocked(long nowEpochMs) {
        RECORDS.removeIf(r -> {
            long age = nowEpochMs - r.deathEpochMs();
            return !PENDING.containsKey(r.recordId()) && (age < 0L || age > RETENTION_WINDOW_MS);
        });
    }
}
