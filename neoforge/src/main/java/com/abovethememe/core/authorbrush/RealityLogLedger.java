package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.anomaly.AnomalyDepth;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.world.AuthorRealityWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Rolling 120-entry real-time world reality ledger supporting 9+ event categories with anti-spam merging
 * and explosion block restoration snapshots.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class RealityLogLedger {

    public static final int MAX_ENTRIES = 120;
    public static final int MAX_EXPLOSION_BLOCKS = 256;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private static final Deque<RealityLogEntry> ENTRIES = new ArrayDeque<>();
    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);
    private static final Map<UUID, Long> TARGET_DEDUP_MS = new ConcurrentHashMap<>();
    private static final Map<String, Long> LAW_OVERRIDE_DEDUP_MS = new ConcurrentHashMap<>();
    private static final Map<String, Integer> LAW_OVERRIDE_COUNTS = new ConcurrentHashMap<>();
    private static final Set<UUID> CATALOGED_ENTITIES = ConcurrentHashMap.newKeySet();

    private static final ThreadLocal<Boolean> SUPPRESS_RECORDING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private RealityLogLedger() {
    }

    public static void withSuppressedRecording(Runnable r) {
        boolean prev = SUPPRESS_RECORDING.get();
        SUPPRESS_RECORDING.set(Boolean.TRUE);
        try {
            r.run();
        } finally {
            SUPPRESS_RECORDING.set(prev);
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        clear();
        ExternalRealityLogWatcher.markDirty();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clear();
    }

    public static synchronized void clear() {
        ENTRIES.clear();
        NEXT_ID.set(1);
        TARGET_DEDUP_MS.clear();
        LAW_OVERRIDE_DEDUP_MS.clear();
        LAW_OVERRIDE_COUNTS.clear();
        CATALOGED_ENTITIES.clear();
    }

    public static String nowTimestamp() {
        return LocalTime.now().format(TIME_FMT);
    }

    public static String buildEnvLine(ServerLevel level) {
        MinecraftServer server = level.getServer();
        AuthorRealityWorldData data = AuthorRealityWorldData.get(server);
        long dayTime = level.getDayTime() % 24000L;
        String weather = level.isThundering() ? "THUNDER" : (level.isRaining() ? "RAIN" : "CLEAR");
        boolean fire = level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOFIRETICK);
        boolean mobSpawn = level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING);
        return String.format(Locale.ROOT,
                "[#0000] [ENV] time=%d weather=%s gravity=%.2f fire=%s mob_spawn=%s",
                dayTime, weather, data.getGlobalGravityScale(), fire, mobSpawn);
    }

    public static synchronized List<RealityLogEntry> getEntriesSnapshot() {
        return new ArrayList<>(ENTRIES);
    }

    public static synchronized List<RealityLogEntry.ClientView> getClientViews() {
        List<RealityLogEntry.ClientView> list = new ArrayList<>(ENTRIES.size());
        for (RealityLogEntry e : ENTRIES) {
            list.add(e.toClientView());
        }
        return list;
    }

    @Nullable
    static synchronized RealityLogEntry recentTerrain(AuthorRollbackManager.BlockChangeRecord cell,UUID player,String material) {
        var tail=ENTRIES.descendingIterator();
        for (int seen=0;tail.hasNext() && seen<16;seen++) {
            RealityLogEntry e=tail.next();
            if (e.category()!=RealityLogEntry.Category.TERRAIN || e.redacted() || !e.entityUuids().contains(player)) continue;
            if (!e.dimensionId().equals(cell.dimId()) || e.originPos().distSqr(cell.pos())>16*16
                    || cell.gameTime()-e.meta().getLong("lastTick")>60
                    || !e.meta().getString("inkObject").equals(material) || !e.meta().getString("inkDetail").equals(cell.cause())
                    || e.meta().getList("terrain",net.minecraft.nbt.Tag.TAG_COMPOUND).size()>=48) return null;
            return e;
        }
        return null;
    }

    @Nullable
    public static synchronized RealityLogEntry findById(int id) {
        for (RealityLogEntry e : ENTRIES) {
            if (e.id() == id) {
                return e;
            }
        }
        return null;
    }

    public static synchronized RealityLogEntry appendEntry(
            RealityLogEntry.Category category,
            String text,
            boolean locked,
            String dimensionId,
            BlockPos pos,
            List<UUID> uuids,
            CompoundTag meta
    ) {
        while (ENTRIES.size() >= MAX_ENTRIES) {
            RealityLogEntry removed = ENTRIES.pollFirst();
            if (removed != null && !removed.meta().isEmpty()) {
                removed.meta().remove("explosionBlocks");
            }
        }
        RealityLogEntry entry = new RealityLogEntry(
                NEXT_ID.getAndIncrement(),
                category,
                nowTimestamp(),
                text,
                locked,
                false,
                dimensionId,
                pos,
                uuids,
                meta
        );
        ENTRIES.addLast(entry);
        AboveTheMemeMod.LOGGER.info("[RealityLog] {}", entry.formattedLine());
        ExternalRealityLogWatcher.markDirty();
        return entry;
    }

    public static RealityLogEntry catalogEntity(ServerLevel level, LivingEntity living, @Nullable ServerPlayer actor) {
        CATALOGED_ENTITIES.add(living.getUUID());
        refreshAnomalies(level, living);
        ResourceLocation typeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(living.getType());
        String reg = typeId != null ? typeId.toString() : "unknown";
        CompoundTag meta = new CompoundTag();
        meta.putString("entityType", reg);
        BrushTraces.describe(meta, living, null, "");
        meta.putFloat("prevHp", living.getHealth());
        return appendEntry(RealityLogEntry.Category.ENTITY, describeEntity(living, actor, reg), false,
                level.dimension().location().toString(), living.blockPosition(), List.of(living.getUUID()), meta);
    }

    static String describeEntity(LivingEntity living, @Nullable ServerPlayer actor, String reg) {
        String faction = "NEUTRAL";
        if (actor != null && living.getPersistentData().hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)
                && actor.getUUID().equals(living.getPersistentData().getUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER))) {
            faction = "ALLY";
        } else if (living instanceof Enemy) {
            faction = "HOSTILE";
        }
        boolean frozen = SeveredCapabilityProvider.get(living).map(c -> c.getTimeFreezeTicks() > 0).orElse(false);
        BlockPos bp = living.blockPosition();
        String name = living.getName().getString();
        return String.format(Locale.ROOT,
                "%s (%s) hp=%.1f/%.1f pos=(%d,%d,%d) faction=%s frozen=%s",
                name, reg, living.getHealth(), living.getMaxHealth(), bp.getX(), bp.getY(), bp.getZ(), faction, frozen);
    }

    /** A saved world retains the state even when its rolling log has expired. */
    public static void refreshAnomalies(ServerLevel level, LivingEntity victim) {
        for (AnomalyLog kind : AnomalyLog.values()) {
            var cap = kind.state(victim);
            if (cap != null && (cap.isFullyTransformed() || cap.getAlienationProgress() > 0))
                recordAnomalyEvent(level, victim, kind.nameInLog, cap.getStage(), cap.getAlienationProgress());
        }
        if (com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(victim)
                .map(cap -> cap.is2d()).orElse(false)) recordFlattening(level, victim);
    }

    public static synchronized void recordFlattening(ServerLevel level, LivingEntity victim) {
        if (SUPPRESS_RECORDING.get()) return;
        for (var row : ENTRIES) {
            if (!row.redacted() && AnomalyLog.isFlattening(row) && row.entityUuids().contains(victim.getUUID())) return;
        }
        var meta = new CompoundTag();
        meta.putString("memeName", "MEME-006 OOB-Dayun");
        BrushTraces.describe(meta, victim, null, "flatten");
        appendEntry(RealityLogEntry.Category.ANOMALY,
                "[DAYUN_2D_FLATTEN] " + victim.getName().getString() + " 被降维为二维纸片态",
                false, level.dimension().location().toString(), victim.blockPosition(), List.of(victim.getUUID()), meta);
    }

    public static void recordAnomalyEvent(ServerLevel level, LivingEntity victim, String memeName, int stage, float progressPct) {
        if (SUPPRESS_RECORDING.get() || level == null || victim == null) {
            return;
        }
        boolean locked = progressPct >= 100.0f;
        int pct = locked ? 100 : Math.max(0, Math.min(99, Math.round(progressPct)));
        String text = String.format(Locale.ROOT, "%s afflicted by %s stage=%d progress=%d%%",
                victim.getName().getString(), memeName, stage, pct);
        CompoundTag meta = new CompoundTag();
        meta.putString("memeName", memeName);
        BrushTraces.describe(meta, victim, null, memeName);
        meta.putInt("stage", stage);
        meta.putInt("progress", pct);

        synchronized (RealityLogLedger.class) {
            for (RealityLogEntry existing : ENTRIES) {
                if (existing.category() == RealityLogEntry.Category.ANOMALY
                        && !existing.redacted()
                        && existing.entityUuids().contains(victim.getUUID())
                        && memeName.equals(existing.meta().getString("memeName"))) {
                    existing.setText(text);
                    if (locked && existing.meta().getInt("progress")<100
                            && victim instanceof net.minecraft.server.level.ServerPlayer observed)
                        com.abovethememe.yulong.FieldLog.incident(observed,"overview","同化读数已达上限。");
                    existing.setLocked(locked);
                    existing.meta().putInt("stage", stage);
                    existing.meta().putInt("progress", pct);
                    existing.setTimestamp(nowTimestamp());
                    ExternalRealityLogWatcher.markDirty();
                    return;
                }
            }
        }
        if (locked && victim instanceof net.minecraft.server.level.ServerPlayer observed)
            com.abovethememe.yulong.FieldLog.incident(observed,"overview","同化读数已达上限。");
        appendEntry(
                RealityLogEntry.Category.ANOMALY,
                text,
                locked,
                level.dimension().location().toString(),
                victim.blockPosition(),
                List.of(victim.getUUID()),
                meta
        );
    }

    public static void recordLawOverride(ServerLevel level, String lawKey, String modId, String detail) {
        if (SUPPRESS_RECORDING.get() || level == null) {
            return;
        }
        long now = System.currentTimeMillis();
        String key = lawKey + "|" + modId;
        int count = LAW_OVERRIDE_COUNTS.merge(key, 1, Integer::sum);
        Long last = LAW_OVERRIDE_DEDUP_MS.get(key);
        if (last != null && (now - last) < 2000L) {
            return;
        }
        LAW_OVERRIDE_DEDUP_MS.put(key, now);
        LAW_OVERRIDE_COUNTS.put(key, 0);
        String countStr = count > 1 ? " (x" + count + ")" : "";
        String text = String.format(Locale.ROOT, "Blocked %s %s%s (Author's Law: %s)", modId, detail, countStr, lawKey);
        appendEntry(
                RealityLogEntry.Category.LAW_OVERRIDE,
                text,
                false,
                level.dimension().location().toString(),
                BlockPos.ZERO,
                List.of(),
                new CompoundTag()
        );
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (SUPPRESS_RECORDING.get() || event.getLevel().isClientSide || event.loadedFromDisk() || event.isCanceled()) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel sl) || !(event.getEntity() instanceof LivingEntity living)) {
            return;
        }
        if (living instanceof Player || living instanceof AmbientCreature || living instanceof WaterAnimal) {
            return;
        }
        boolean isBossOrElite = living instanceof EnderDragon || living instanceof WitherBoss
                || living.getMaxHealth() >= 40.0f || living.hasCustomName();
        double range = isBossOrElite ? 64.0 : (living instanceof Enemy ? 24.0 : 14.0);
        boolean nearPlayer = false;
        for (ServerPlayer sp : sl.players()) {
            if (sp.distanceToSqr(living) <= range * range) {
                nearPlayer = true;
                break;
            }
        }
        // In GameTest or isolated chunks without real ServerPlayers, also allow named / enemy / elite spawns near origin
        if (!nearPlayer && !sl.players().isEmpty()) {
            return;
        }
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(living.getType());
        if (id == null) {
            return;
        }
        String reg = id.toString();
        BlockPos pos = living.blockPosition();
        synchronized (RealityLogLedger.class) {
            if (!ENTRIES.isEmpty()) {
                RealityLogEntry tail = ENTRIES.peekLast();
                if (tail != null && tail.category() == RealityLogEntry.Category.SPAWN && !tail.redacted()
                    && tail.dimensionId().equals(sl.dimension().location().toString()) && tail.originPos().distSqr(pos)<=256
                        && reg.equals(tail.meta().getString("entityType"))
                        && (System.currentTimeMillis() - tail.meta().getLong("createdMs")) <= 1000L
                        && tail.entityUuids().size() < 8) {
                    tail.entityUuids().add(living.getUUID());
                    int n = tail.entityUuids().size();
                    tail.setText(String.format(Locale.ROOT, "%s x%d at (%d,%d,%d) hp=%.1f",
                            reg, n, tail.originPos().getX(), tail.originPos().getY(), tail.originPos().getZ(),
                            living.getHealth()));
                    tail.setTimestamp(nowTimestamp());
                    ExternalRealityLogWatcher.markDirty();
                    return;
                }
            }
        }
        CompoundTag meta = new CompoundTag();
        meta.putString("entityType", reg);
        meta.putLong("createdMs", System.currentTimeMillis());
        meta.putFloat("hp", living.getHealth());
        String text = String.format(Locale.ROOT, "%s x1 at (%d,%d,%d) hp=%.1f",
                reg, pos.getX(), pos.getY(), pos.getZ(), living.getHealth());
        appendEntry(
                RealityLogEntry.Category.SPAWN,
                text,
                false,
                sl.dimension().location().toString(),
                pos,
                List.of(living.getUUID()),
                meta
        );
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDamage(LivingDamageEvent.Pre event) {
        if (SUPPRESS_RECORDING.get() || Port.canceledDamage(event) || event.getEntity().level().isClientSide
                || !(event.getEntity().level() instanceof ServerLevel sl)) {
            return;
        }
        LivingEntity victim = event.getEntity();
        float dmg = event.getNewDamage();
        if (!(victim instanceof Player) && dmg < 4.0f && !CATALOGED_ENTITIES.contains(victim.getUUID())) {
            return;
        }
        DamageSource src = event.getSource();
        Entity attacker = src.getEntity();
        String detail = BrushTraces.cause(src);
        String attackerName = attacker != null ? attacker.getName().getString() : src.getMsgId();
        float afterHp = Math.max(0.0f, victim.getHealth() - dmg);

        synchronized (RealityLogLedger.class) {
            RealityLogEntry tail = ENTRIES.peekLast();
            if (tail != null && tail.category() == RealityLogEntry.Category.DAMAGE && !tail.redacted()
                    && !tail.meta().contains("inkHealed")
                    && !tail.entityUuids().isEmpty() && tail.entityUuids().get(0).equals(victim.getUUID())
                    && tail.meta().getString("inkSubject").equals(BrushTraces.name(attacker))
                    && tail.meta().getString("inkDetail").equals(detail)
                    && tail.dimensionId().equals(sl.dimension().location().toString())
                    && tail.originPos().distSqr(victim.blockPosition()) <= 4
                    && (System.currentTimeMillis() - tail.meta().getLong("createdMs")) <= 1000L) {
                float totalDmg = tail.meta().getFloat("damageAmount") + dmg;
                tail.meta().putFloat("damageAmount", totalDmg);
                tail.setText(String.format(Locale.ROOT, "%s dealt %.1f dmg to %s (hp=%.1f)",
                        attackerName, totalDmg, victim.getName().getString(), afterHp));
                tail.setTimestamp(nowTimestamp());
                ExternalRealityLogWatcher.markDirty();
                return;
            }
        }

        CompoundTag meta = new CompoundTag();
        BrushTraces.describe(meta, attacker, victim, detail);
        meta.putFloat("damageAmount", dmg);
        meta.putFloat("prevHp", victim.getHealth());
        meta.putLong("createdMs", System.currentTimeMillis());
        List<UUID> uuids = new ArrayList<>();
        uuids.add(victim.getUUID());
        if (attacker != null) {
            uuids.add(attacker.getUUID());
        }
        String text = String.format(Locale.ROOT, "%s dealt %.1f dmg to %s (hp=%.1f)",
                attackerName, dmg, victim.getName().getString(), afterHp);
        appendEntry(
                RealityLogEntry.Category.DAMAGE,
                text,
                false,
                sl.dimension().location().toString(),
                victim.blockPosition(),
                uuids,
                meta
        );
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (SUPPRESS_RECORDING.get() || event.isCanceled() || event.getEntity().level().isClientSide
                || !(event.getEntity().level() instanceof ServerLevel sl)) {
            return;
        }
        LivingEntity victim = event.getEntity();
        BlockPos bp = victim.blockPosition();
        ResourceLocation typeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType());
        CompoundTag meta = new CompoundTag();
        meta.putString("entityType", typeId != null ? typeId.toString() : "minecraft:player");
        meta.putBoolean("isPlayer", victim instanceof Player);
        meta.putFloat("maxHp", victim.getMaxHealth());
        meta.putLong("deathTick",sl.getGameTime());
        if (victim instanceof net.minecraft.server.level.ServerPlayer observer) {
            String line=event.getSource().getLocalizedDeathMessage(observer).getString();
            com.abovethememe.yulong.FieldLog.incident(observer,"overview",
                    com.abovethememe.yulong.StationNotes.clean(line));
        }
        String cause = event.getSource().getMsgId();
        BrushTraces.describe(meta, event.getSource().getEntity(), victim, BrushTraces.cause(event.getSource()));
        String text = String.format(Locale.ROOT, "%s died by %s at (%d,%d,%d)",
                victim.getName().getString(), cause, bp.getX(), bp.getY(), bp.getZ());
        appendEntry(
                RealityLogEntry.Category.DEATH,
                text,
                false,
                sl.dimension().location().toString(),
                bp,
                List.of(victim.getUUID()),
                meta
        );
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (SUPPRESS_RECORDING.get() || event.isCanceled() || event.getEntity().level().isClientSide
                || !(event.getEntity().level() instanceof ServerLevel sl)) {
            return;
        }
        LivingEntity mob = event.getEntity();
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (!(target instanceof Player)) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = TARGET_DEDUP_MS.get(mob.getUUID());
        if (last != null && (now - last) < 10_000L) {
            return;
        }
        TARGET_DEDUP_MS.put(mob.getUUID(), now);
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        String mobName = id != null ? id.toString() : mob.getName().getString();
        CompoundTag meta = new CompoundTag();
        meta.putString("entityType", mobName);
        BrushTraces.describe(meta, mob, target, "");
        String text = String.format(Locale.ROOT, "%s targeted %s", mobName, target.getName().getString());
        appendEntry(
                RealityLogEntry.Category.TARGET,
                text,
                false,
                sl.dimension().location().toString(),
                mob.blockPosition(),
                List.of(mob.getUUID(), target.getUUID()),
                meta
        );
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemPickup(net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Post event) {
        if (!SUPPRESS_RECORDING.get()) {
            var picked=event.getOriginalStack().copy();
            picked.shrink(event.getCurrentStack().getCount());
            if (!picked.isEmpty()) recordItemEvent(event.getPlayer(),picked);
        }
    }

    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (SUPPRESS_RECORDING.get()) {
            return;
        }
        recordItemEvent(event.getEntity(), event.getCrafting(), true);
    }

    public static void catalogGroundItem(ServerPlayer player, net.minecraft.world.entity.item.ItemEntity drop) {
        ItemStack stack = drop.getItem();
        if (stack.isEmpty() || !drop.isAlive()) return;
        String item = String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()));
        CompoundTag meta = new CompoundTag();
        meta.putUUID("groundItem", drop.getUUID());
        meta.putString("itemId", item);
        meta.putInt("itemCount", stack.getCount());
        meta.put("sample", StackData.serializeNBT(stack.copyWithCount(1)));
        appendEntry(RealityLogEntry.Category.ITEM, "Ground obtained " + item + " x" + stack.getCount(),
                AnomalyDepth.isMetaItem(stack), drop.level().dimension().location().toString(), drop.blockPosition(),
                List.of(player.getUUID()), meta);
    }

    public static void recordItemEvent(Player player, ItemStack stack) {
        recordItemEvent(player, stack, false);
    }

    private static void recordItemEvent(Player player, ItemStack stack, boolean crafted) {
        if (player == null || player.level().isClientSide || stack.isEmpty() || !(player.level() instanceof ServerLevel sl)) {
            return;
        }
        ResourceLocation itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (itemId == null) {
            return;
        }
        String reg = itemId.toString();
        int count = stack.getCount();
        CompoundTag sample = StackData.serializeNBT(stack.copyWithCount(1));
        synchronized (RealityLogLedger.class) {
            RealityLogEntry tail = ENTRIES.peekLast();
            if (tail != null && tail.category() == RealityLogEntry.Category.ITEM && !tail.redacted()
                    && !tail.entityUuids().isEmpty() && tail.entityUuids().get(0).equals(player.getUUID())
                    && reg.equals(tail.meta().getString("itemId"))
                    && (crafted ? "craft" : "obtain").equals(tail.meta().getString("inkDetail"))
                    && tail.dimensionId().equals(player.level().dimension().location().toString())
                    && tail.originPos().distSqr(player.blockPosition()) <= 4
                    && !tail.meta().hasUUID("groundItem")
                    && sample.equals(tail.meta().getCompound("sample"))
                    && tail.meta().getInt("itemCount") + count <= 64
                    && (System.currentTimeMillis() - tail.meta().getLong("createdMs")) <= 2000L) {
                int newCount = Math.min(64, tail.meta().getInt("itemCount") + count);
                tail.meta().putInt("itemCount", newCount);
                tail.setText(String.format(Locale.ROOT, "%s obtained %s x%d",
                        player.getName().getString(), reg, newCount));
                tail.setTimestamp(nowTimestamp());
                ExternalRealityLogWatcher.markDirty();
                return;
            }
        }
        CompoundTag meta = new CompoundTag();
        BrushTraces.describe(meta, player, null, crafted ? "craft" : "obtain");
        meta.putString("itemId", reg);
        meta.put("sample", sample);
        meta.putInt("itemCount", count);
        meta.putLong("createdMs", System.currentTimeMillis());
        String text = String.format(Locale.ROOT, "%s obtained %s x%d",
                player.getName().getString(), reg, count);
        appendEntry(
                RealityLogEntry.Category.ITEM,
                text,
                AnomalyDepth.isMetaItem(stack),
                sl.dimension().location().toString(),
                player.blockPosition(),
                List.of(player.getUUID()),
                meta
        );
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (SUPPRESS_RECORDING.get() || event.getLevel().isClientSide || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        Explosion exp = event.getExplosion();
        List<BlockPos> rawBlocks = event.getAffectedBlocks();
        if (rawBlocks.isEmpty()) {
            return;
        }
        List<BlockPos> snapshotCandidates = new ArrayList<>();
        for (BlockPos bp : rawBlocks) {
            if (!sl.getBlockState(bp).isAir()) {
                snapshotCandidates.add(bp.immutable());
            }
        }
        if (snapshotCandidates.isEmpty()) {
            return;
        }
        // Prioritize containers / block entities first so chests aren't dropped if > 256 blocks
        snapshotCandidates.sort(Comparator.comparingInt(bp -> {
            BlockEntity be = sl.getBlockEntity(bp);
            return be != null ? 0 : 1;
        }));
        ListTag snapList = new ListTag();
        int cap = Math.min(MAX_EXPLOSION_BLOCKS, snapshotCandidates.size());
        for (int i = 0; i < cap; i++) {
            BlockPos bp = snapshotCandidates.get(i);
            BlockState st = sl.getBlockState(bp);
            CompoundTag bt = new CompoundTag();
            bt.putInt("x", bp.getX());
            bt.putInt("y", bp.getY());
            bt.putInt("z", bp.getZ());
            bt.put("state", NbtUtils.writeBlockState(st));
            BlockEntity be = sl.getBlockEntity(bp);
            if (be != null) {
                bt.put("be", Port.saveWithFullMetadata(be));
            }
            snapList.add(bt);
        }

        BlockPos center = BlockPos.containing(exp.center());
        Entity srcEnt = exp.getDirectSourceEntity() != null ? exp.getDirectSourceEntity() : exp.getIndirectSourceEntity();
        String srcName = srcEnt != null ? srcEnt.getName().getString() : "Explosion";
        CompoundTag meta = new CompoundTag();
        var direct = exp.getDirectSourceEntity();
        var owner = exp.getIndirectSourceEntity();
        String material = "";
        var first = sl.getBlockState(snapshotCandidates.get(0)).getBlock();
        if (snapshotCandidates.stream().allMatch(bp -> sl.getBlockState(bp).is(first)))
            material = first.getDescriptionId();
        BrushTraces.describe(meta, owner != direct ? owner : null, direct, material);
        meta.put("explosionBlocks", snapList);
        meta.putInt("blockCount", snapshotCandidates.size());
        List<UUID> uuids = srcEnt != null ? List.of(srcEnt.getUUID()) : List.of();
        String text = String.format(Locale.ROOT, "%s destroyed %d blocks at (%d,%d,%d)",
                srcName, snapshotCandidates.size(), center.getX(), center.getY(), center.getZ());
        appendEntry(
                RealityLogEntry.Category.EXPLOSION,
                text,
                false,
                sl.dimension().location().toString(),
                center,
                uuids,
                meta
        );
    }
}
