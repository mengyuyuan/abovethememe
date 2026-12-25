package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.abovethememe.world.AuthorManuscriptWorldData.ChapterBookmark;
import com.abovethememe.world.AuthorManuscriptWorldData.SavedBlockSnapshot;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * System 1 & System 5 (Chat Redaction):
 * - Local Ctrl+Z Draft Rollback (block changes + explosions + deaths in a region)
 * - Chapter Bookmarks (named region snapshots saved to WorldData)
 * - Clickable Chat Redaction links ("涂改聊天栏回溯现实")
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class AuthorRollbackManager {

    public static final int MAX_BLOCK_HISTORY = 32768;
    public static final int MAX_DEATH_HISTORY = 64;
    private static final int MAX_BATCH_HISTORY = 6;

    public record BlockBatchRecord(
            String dimId,
            BlockPos center,
            long gameTime,
            String cause,
            Map<BlockPos, BlockChangeRecord> records
    ) {}

    public record BlockChangeRecord(
            String dimId,
            BlockPos pos,
            CompoundTag oldStateTag,
            @Nullable CompoundTag oldBeTag,
            long gameTime,
            String cause,
            int eventGroupId
    ) {}

    public static final class EntityDeathRecord {
        UUID inkDeath;
        public final int eventId;
        public final String dimId;
        public final String entityTypeId;
        public final String displayName;
        public final Vec3 pos;
        @Nullable
        public final CompoundTag entityTag;
        @Nullable
        public final UUID playerUuid;
        UUID formerId;
        public final String cause;
        public final long gameTime;
        public boolean redacted;

        public EntityDeathRecord(int eventId, String dimId, String entityTypeId, String displayName,
                                 Vec3 pos, @Nullable CompoundTag entityTag, @Nullable UUID playerUuid,
                                 String cause, long gameTime) {
            this.eventId = eventId;
            this.dimId = dimId;
            this.entityTypeId = entityTypeId;
            this.displayName = displayName;
            this.pos = pos;
            this.entityTag = entityTag;
            this.playerUuid = playerUuid;
            this.cause = cause;
            this.gameTime = gameTime;
        }
    }

    public record UndoResult(int blocksRestored, int entitiesRevived) {}

    private static final Map<String, Deque<BlockChangeRecord>> BLOCK_HISTORY = new ConcurrentHashMap<>();
    private static final Map<String, Deque<BlockBatchRecord>> BATCH_HISTORY = new ConcurrentHashMap<>();
    private static final Deque<EntityDeathRecord> DEATH_HISTORY = new ArrayDeque<>();
    private static final AtomicInteger NEXT_EVENT_ID = new AtomicInteger(100);
    private static final ThreadLocal<Boolean> SUPPRESS_HISTORY = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private AuthorRollbackManager() {
    }

    public static void withSuppressedHistory(Runnable r) {
        boolean prev = SUPPRESS_HISTORY.get();
        SUPPRESS_HISTORY.set(Boolean.TRUE);
        try {
            r.run();
        } finally {
            SUPPRESS_HISTORY.set(prev);
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        clearAll();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clearAll();
    }

    public static void clearAll() {
        for (Deque<BlockChangeRecord> q : BLOCK_HISTORY.values()) {
            synchronized (q) {
                q.clear();
            }
        }
        BLOCK_HISTORY.clear();
        for (Deque<BlockBatchRecord> bq : BATCH_HISTORY.values()) {
            synchronized (bq) {
                bq.clear();
            }
        }
        BATCH_HISTORY.clear();
        synchronized (DEATH_HISTORY) {
            DEATH_HISTORY.clear();
        }
        NEXT_EVENT_ID.set(100);
    }

    public static void recordBatchBlockChanges(ServerLevel sl, BlockPos center, String cause,
                                               Map<BlockPos, BlockChangeRecord> records) {
        if (SUPPRESS_HISTORY.get() || sl == null || center == null || records == null || records.isEmpty()) {
            return;
        }
        String dim = sl.dimension().location().toString();
        BlockBatchRecord batch = new BlockBatchRecord(
                dim, center.immutable(), sl.getGameTime(), cause == null ? "batch" : cause,
                new LinkedHashMap<>(records));
        Deque<BlockBatchRecord> bq = BATCH_HISTORY.computeIfAbsent(dim, k -> new ArrayDeque<>());
        synchronized (bq) {
            while (bq.size() >= MAX_BATCH_HISTORY) {
                bq.removeFirst();
            }
            bq.addLast(batch);
        }
    }

    /** A null record means the original cannot be restored. Do not overwrite that cell. */
    @Nullable
    public static BlockChangeRecord createSnapshotRecord(ServerLevel sl, BlockPos pos, BlockState oldState, String cause) {
        BlockEntity be = com.abovethememe.photo.BlockSnapshots.find(sl,pos);
        CompoundTag beTag = be != null ? com.abovethememe.photo.PhotoPort.save(be) : null;
        if (beTag==null && (be!=null || oldState.hasBlockEntity())) return null;
        return new BlockChangeRecord(
                sl.dimension().location().toString(),
                pos.immutable(),
                NbtUtils.writeBlockState(oldState),
                beTag,
                sl.getGameTime(),
                cause == null ? "manual" : cause,
                0
        );
    }

    public static void recordManualBlockChange(ServerLevel sl, BlockPos pos, BlockState oldState, String cause) {
        if (SUPPRESS_HISTORY.get() || sl == null || pos == null || oldState == null) {
            return;
        }
        var snapshot = createSnapshotRecord(sl,pos,oldState,cause);
        if (snapshot!=null) pushBlockRecord(snapshot);
    }

    static boolean rememberBeforeChange(Map<BlockPos,BlockChangeRecord> batch,ServerLevel level,
                                        BlockPos pos,BlockState before,String cause) {
        if (batch.containsKey(pos)) return true;
        var snapshot=createSnapshotRecord(level,pos,before,cause);
        if (snapshot==null) return false;
        batch.put(pos.immutable(),snapshot);
        return true;
    }

    private static void pushBlockRecord(BlockChangeRecord rec) {
        Deque<BlockChangeRecord> q = BLOCK_HISTORY.computeIfAbsent(rec.dimId(), k -> new ArrayDeque<>());
        synchronized (q) {
            while (q.size() >= MAX_BLOCK_HISTORY) {
                q.removeFirst();
            }
            q.addLast(rec);
        }
    }

    /** Keep the old shortcuts, but refer to the very same confirmed holes as X.
     * A second pre-blast copy would resurrect inventory and overwrite later work. */
    static void confirmedExplosion(ServerLevel sl,RealityLogEntry event,net.minecraft.nbt.ListTag cells) {
        if (SUPPRESS_HISTORY.get() || cells.isEmpty()) return;
        int group=NEXT_EVENT_ID.getAndIncrement();
        for (int i=0;i<cells.size();i++) {
            var row=cells.getCompound(i);
            var original=row.getCompound("state").copy();
            original.putInt("inkBlast",event.id());
            pushBlockRecord(new BlockChangeRecord(event.dimensionId(),BlastHistory.pos(row),original,
                    null,sl.getGameTime(),"explosion",group));
        }
        if (cells.size()>=4) notifyBrushHoldersClickable(sl,Vec3.atCenterOf(event.originPos()),
                "✦ [实录捕捉] 爆炸改写了 "+cells.size()+" 个方块 ","[■ 浓墨涂黑并复原]",
                "只补上这一场爆炸仍敞开的缺口",group);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (SUPPRESS_HISTORY.get() || event.isCanceled() || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        BlockPos bp = event.getPos();
        BlockState oldState = event.getState();
        if (oldState.isAir()) {
            return;
        }
        // The contents may already have been picked up, including boxed items.
        CompoundTag beTag=null;
        BlockChangeRecord cell=new BlockChangeRecord(
                sl.dimension().location().toString(),
                bp.immutable(),
                NbtUtils.writeBlockState(oldState),
                beTag,
                sl.getGameTime(),
                "break",
                0
        );
        pushBlockRecord(cell);
        if (event.getPlayer() instanceof ServerPlayer player) TerrainTrace.capture(player,oldState,cell);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (SUPPRESS_HISTORY.get() || event.isCanceled() || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        BlockPos bp = event.getPos();
        BlockState replaced = event.getBlockSnapshot().getState();
        BlockChangeRecord cell=new BlockChangeRecord(
                sl.dimension().location().toString(),
                bp.immutable(),
                NbtUtils.writeBlockState(replaced),
                null,
                sl.getGameTime(),
                "place",
                0
        );
        pushBlockRecord(cell);
        if (event.getEntity() instanceof ServerPlayer player) TerrainTrace.capture(player,event.getPlacedBlock(),cell);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (SUPPRESS_HISTORY.get() || event.isCanceled()) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        int eventId = NEXT_EVENT_ID.getAndIncrement();
        String dim = sl.dimension().location().toString();
        ResourceLocation typeKey = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType());
        String typeId = typeKey != null ? typeKey.toString() : "minecraft:pig";
        CompoundTag snap = null;
        UUID playerUuid = null;
        if (victim instanceof ServerPlayer sp) {
            playerUuid = sp.getUUID();
        } else {
            snap = LifeHistory.snapshot(victim);
        }
        String cause = event.getSource().getLocalizedDeathMessage(victim).getString();
        EntityDeathRecord rec = new EntityDeathRecord(
                eventId, dim, typeId, victim.getName().getString(),
                victim.position(), snap, playerUuid, cause, sl.getGameTime()
        );
        rec.formerId=victim.getUUID();
        rec.inkDeath=LifeHistory.ticket(victim);
        synchronized (DEATH_HISTORY) {
            while (DEATH_HISTORY.size() >= MAX_DEATH_HISTORY) {
                DEATH_HISTORY.removeFirst();
            }
            DEATH_HISTORY.addLast(rec);
        }

        if (!(victim instanceof net.minecraft.world.entity.monster.Enemy) || victim instanceof ServerPlayer) {
            notifyBrushHoldersClickable(sl, victim.position(),
                    "✦ [死亡实录 #" + eventId + "] " + cause + " ",
                    "[■ 浓墨涂黑此死亡]",
                    "点击聊天栏朱批即可抹除该死亡事件并使「" + rec.displayName + "」原地复苏",
                    eventId);
        }
    }

    private static void notifyBrushHoldersClickable(ServerLevel sl, Vec3 pos, String prefix,
                                                    String linkText, String hoverText, int eventId) {
        MutableComponent msg = Component.literal(prefix).withStyle(ChatFormatting.GRAY)
                .append(Component.literal(linkText).withStyle(s -> s
                        .withColor(ChatFormatting.RED)
                        .withBold(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/oob_author_redact " + eventId))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(hoverText)))));
        for (ServerPlayer sp : sl.players()) {
            if (sp instanceof FakePlayer) {
                continue;
            }
            // In reach, the held brush already draws the editable sentence at its origin.
            if (BrushTraces.held(sp) && sp.distanceToSqr(pos) <= BrushTraces.RANGE*BrushTraces.RANGE
                    && RealityLogRewriter.canObserve(sl.getServer(), sp, false)) continue;
            if (sp.distanceToSqr(pos) <= 64.0 * 64.0 && AuthorBrushItem.hasAuthorBrushInInventory(sp)) {
                sp.sendSystemMessage(msg);
            }
        }
    }

    private static void notifyConceptToolHolders(@Nullable MinecraftServer server, @Nullable ServerPlayer actor, Component msg) {
        if (server == null) {
            return;
        }
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (sp instanceof FakePlayer) {
                continue;
            }
            if (sp == actor || com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(sp)) {
                sp.sendSystemMessage(msg);
            }
        }
    }

    public static UndoResult undoRegion(ServerLevel level, BlockPos center, int radius, int maxSecondsBack,
                                        @Nullable ServerPlayer actor) {
        int clampedR = Math.max(4, Math.min(64, radius));
        var inkSites = new java.util.ArrayList<BlockPos>();
        long minTick = level.getGameTime() - Math.max(10, maxSecondsBack) * 20L;
        String dim = level.dimension().location().toString();
        double rSq = clampedR * clampedR;

        // 1. Prioritize atomic batch undo (e.g. entire 「山」 placement) so mountains never split or slice
        BlockBatchRecord matchedBatch = null;
        Deque<BlockBatchRecord> bq = BATCH_HISTORY.get(dim);
        if (bq != null) {
            long horizMaxSq = (long) Math.max(clampedR + 40, 260);
            horizMaxSq *= horizMaxSq;
            synchronized (bq) {
                Iterator<BlockBatchRecord> bit = bq.descendingIterator();
                while (bit.hasNext()) {
                    BlockBatchRecord batch = bit.next();
                    if (batch.gameTime() < minTick) {
                        break;
                    }
                    long dx = (long) batch.center().getX() - center.getX();
                    long dz = (long) batch.center().getZ() - center.getZ();
                    if (dx * dx + dz * dz <= horizMaxSq) {
                        matchedBatch = batch;
                        break;
                    }
                }
            }
        }
        if (matchedBatch != null) {
            if (actor != null && !RealityLogRewriter.consumeTension(actor, 18)) {
                return new UndoResult(0, 0);
            }
            synchronized (bq) {
                bq.remove(matchedBatch);
            }
            var blockLookup = level.holderLookup(Registries.BLOCK);
            int[] restoredBatch = new int[1];
            BlockBatchRecord finalBatch = matchedBatch;
            withSuppressedHistory(() -> {
                for (var entry : finalBatch.records().entrySet()) {
                    BlockPos bp = entry.getKey();
                    if (!level.isLoaded(bp)) {
                        continue;
                    }
                    BlockChangeRecord rec = entry.getValue();
                    BlockState state = NbtUtils.readBlockState(blockLookup, rec.oldStateTag());
                    BlockEntity existingBe = level.getBlockEntity(bp);
                    if (existingBe != null) {
                        Clearable.tryClear(existingBe);
                    }
                    level.setBlock(bp, state, 2 | 16);
                    if (rec.oldBeTag() != null) {
                        BlockEntity be = BlockEntity.loadStatic(bp, state, rec.oldBeTag(), com.abovethememe.port.Port.registries());
                        if (be != null) {
                            level.setBlockEntity(be);
                            be.setChanged();
                            level.sendBlockUpdated(bp, state, state, 3);
                        }
                    }
                    restoredBatch[0]++;
                    if (inkSites.size() < AuthorInk.MAX_SITES) inkSites.add(bp.immutable());
                }
            });
            if (restoredBatch[0] > 0) {
                BlockPos bc = matchedBatch.center();
                level.sendParticles(ParticleTypes.SQUID_INK, bc.getX() + 0.5, bc.getY() + 1.0, bc.getZ() + 0.5,
                        40, 12.0, 2.0, 12.0, 0.05);
                level.playSound(null, bc, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 0.8f);
            }
            AuthorInk.undo(actor, restoredBatch[0], 0, inkSites);
            return new UndoResult(restoredBatch[0], 0);
        }

        // 2. Peek fine-grained block history & entity deaths before charging tension or removing records
        Map<BlockPos, BlockChangeRecord> restoreTargets = new HashMap<>();
        Deque<BlockChangeRecord> q = BLOCK_HISTORY.get(dim);
        if (q != null) {
            synchronized (q) {
                Iterator<BlockChangeRecord> it = q.descendingIterator();
                while (it.hasNext()) {
                    BlockChangeRecord rec = it.next();
                    if (rec.gameTime() < minTick) {
                        break;
                    }
                    if (rec.pos().distSqr(center) <= rSq) {
                        restoreTargets.put(rec.pos(), rec);
                    }
                }
            }
        }

        List<EntityDeathRecord> deathCandidates = new ArrayList<>();
        synchronized (DEATH_HISTORY) {
            Vec3 centerVec = Vec3.atCenterOf(center);
            for (EntityDeathRecord rec : DEATH_HISTORY) {
                if (rec.redacted || !rec.dimId.equals(dim) || rec.gameTime < minTick) {
                    continue;
                }
                if (rec.pos.distanceToSqr(centerVec) <= rSq && (rec.playerUuid != null || rec.entityTag != null)) {
                    deathCandidates.add(rec);
                }
            }
        }

        if (restoreTargets.isEmpty() && deathCandidates.isEmpty()) {
            return new UndoResult(0, 0);
        }
        if (actor != null && !RealityLogRewriter.consumeTension(actor, 18)) {
            return new UndoResult(0, 0);
        }

        // Remove committed block records only after tension succeeded
        if (q != null && !restoreTargets.isEmpty()) {
            synchronized (q) {
                Iterator<BlockChangeRecord> it = q.descendingIterator();
                while (it.hasNext()) {
                    BlockChangeRecord rec = it.next();
                    if (rec.gameTime() < minTick) {
                        break;
                    }
                    if (rec.pos().distSqr(center) <= rSq) {
                        it.remove();
                    }
                }
            }
        }

        var blockLookup = level.holderLookup(Registries.BLOCK);
        var byBlast=new java.util.LinkedHashMap<Integer,java.util.Set<BlockPos>>();
        int[] countBlocks={0};
        withSuppressedHistory(() -> {
            for (var entry : restoreTargets.entrySet()) {
                BlockChangeRecord rec = entry.getValue();
                if (!level.isLoaded(rec.pos())) {
                    continue;
                }
                if (rec.oldStateTag().contains("inkBlast")) {
                    int id=rec.oldStateTag().getInt("inkBlast");
                    byBlast.computeIfAbsent(id,ignored->new java.util.LinkedHashSet<>()).add(rec.pos());
                    continue;
                }
                BlockState state = NbtUtils.readBlockState(blockLookup, rec.oldStateTag());
                BlockEntity existingBe = level.getBlockEntity(rec.pos());
                if (existingBe != null) {
                    Clearable.tryClear(existingBe);
                }
                if (!level.setBlock(rec.pos(),state,2 | 16)) continue;
                countBlocks[0]++;
                if (inkSites.size() < AuthorInk.MAX_SITES) inkSites.add(rec.pos().immutable());
                if (rec.oldBeTag() != null) {
                    BlockEntity be = BlockEntity.loadStatic(rec.pos(), state, rec.oldBeTag(), com.abovethememe.port.Port.registries());
                    if (be != null) {
                        level.setBlockEntity(be);
                        be.setChanged();
                        level.sendBlockUpdated(rec.pos(), state, state, 3);
                    }
                }
            }
            byBlast.forEach((id,sites)->{
                var event=RealityLogLedger.findById(id);
                if (event==null || event.locked() || event.redacted() || !event.dimensionId().equals(dim)) return;
                countBlocks[0]+=BlastHistory.repairOnly(level,actor,event,sites,inkSites);
            });
        });
        int restoredBlocks=countBlocks[0];

        int revivedEntities = 0;
        synchronized (DEATH_HISTORY) {
            for (EntityDeathRecord rec : deathCandidates) {
                if (rec.redacted) {
                    continue;
                }
                if (rec.playerUuid != null) {
                    ServerPlayer deadP = level.getServer().getPlayerList().getPlayer(rec.playerUuid);
                    if (deadP != null && deadP.isDeadOrDying()) {
                        if (RealityLogRewriter.tryRewritePlayerDeathAndRevive(actor, deadP)) {
                            rec.redacted = true;
                            LifeHistory.redeemed(rec.formerId,rec.inkDeath);
                            revivedEntities++;
                        }
                    } else if (deadP != null) {
                        if (deadP.isSpectator() && level.getServer().isHardcore()) {
                            deadP.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                        }
                        if (!deadP.isSpectator()) {
                            neutralizeHazardsAround(level, BlockPos.containing(rec.pos));
                            if (!VoidPrisonManager.isImprisoned(deadP.getUUID()) && deadP.level() == level) {
                                ModNetwork.safeTeleport(deadP, level, rec.pos.x, rec.pos.y + 0.5, rec.pos.z,
                                        deadP.getYRot(), deadP.getXRot());
                                deadP.setDeltaMovement(Vec3.ZERO);
                                deadP.fallDistance = 0.0f;
                                deadP.hurtMarked = true;
                            }
                            deadP.clearFire();
                            deadP.setHealth(deadP.getMaxHealth());
                            deadP.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                    net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 80, 3, false, false));
                            rec.redacted = true;
                            LifeHistory.redeemed(rec.formerId,rec.inkDeath);
                            revivedEntities++;
                        }
                    }
                } else if (reviveRecordedEntity(level, rec)) {
                    rec.redacted = true;
                    LifeHistory.redeemed(rec.formerId,rec.inkDeath);
                    revivedEntities++;
                }
            }
        }

        if (restoredBlocks > 0 || revivedEntities > 0) {
            AuthorInk.undo(actor, restoredBlocks, revivedEntities, inkSites);
            level.sendParticles(ParticleTypes.SQUID_INK, center.getX() + 0.5, center.getY() + 1.0, center.getZ() + 0.5,
                    36, clampedR * 0.25, 1.0, clampedR * 0.25, 0.05);
            level.playSound(null, center, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 0.8f);
        }
        return new UndoResult(restoredBlocks, revivedEntities);
    }

    public static boolean redactChatEvent(ServerPlayer actor, int eventId) {
        if (!ServerConfig.AUTHOR_BRUSH_ENABLED.get()
                || !AuthorBrushItem.hasAuthorBrushInInventory(actor)
                || !RealityLogRewriter.hasPermission(actor.getServer(), actor)) {
            return false;
        }
        // 1. Check death events first
        EntityDeathRecord matchedDeath = null;
        synchronized (DEATH_HISTORY) {
            for (EntityDeathRecord rec : DEATH_HISTORY) {
                if (rec.eventId == eventId) {
                    matchedDeath = rec;
                    break;
                }
            }
        }
        if (matchedDeath != null) {
            if (matchedDeath.redacted) {
                actor.displayClientMessage(Component.literal("⚠ 该行记录已被浓墨涂黑过，无法重复回溯。")
                        .withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
            ServerLevel targetLevel = resolveDim(actor.getServer(), matchedDeath.dimId);
            if (matchedDeath.playerUuid != null) {
                ServerPlayer deadP = actor.getServer().getPlayerList().getPlayer(matchedDeath.playerUuid);
                if (deadP != null && deadP.isDeadOrDying()) {
                    if (RealityLogRewriter.tryRewritePlayerDeathAndRevive(actor, deadP)) {
                        matchedDeath.redacted = true;
                        LifeHistory.redeemed(matchedDeath.formerId,matchedDeath.inkDeath);
                        return true;
                    }
                } else if (deadP != null) {
                    if (!RealityLogRewriter.consumeTension(actor, 20)) return false;
                    if (deadP.isSpectator() && targetLevel.getServer().isHardcore()) {
                        deadP.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    }
                    neutralizeHazardsAround(targetLevel, BlockPos.containing(matchedDeath.pos));
                    if (!VoidPrisonManager.isImprisoned(deadP.getUUID())) {
                        ModNetwork.safeTeleport(deadP, targetLevel, matchedDeath.pos.x, matchedDeath.pos.y + 0.5, matchedDeath.pos.z,
                                deadP.getYRot(), deadP.getXRot());
                        deadP.setDeltaMovement(Vec3.ZERO);
                        deadP.fallDistance = 0.0f;
                        deadP.hurtMarked = true;
                    }
                    deadP.clearFire();
                    deadP.invulnerableTime = 60;
                    deadP.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 80, 3, false, false));
                    deadP.setHealth(deadP.getMaxHealth());
                    matchedDeath.redacted = true;
                    LifeHistory.redeemed(matchedDeath.formerId,matchedDeath.inkDeath);
                    notifyConceptToolHolders(actor.getServer(), actor,
                            Component.literal("████ [涂黑修订] 「" + matchedDeath.cause + "」已被执笔人抹除，现实回溯！")
                                    .withStyle(ChatFormatting.RED));
                    return true;
                }
                return false;
            }
            if (!RealityLogRewriter.consumeTension(actor, 20)) {
                return false;
            }
            neutralizeHazardsAround(targetLevel, BlockPos.containing(matchedDeath.pos));
            if (reviveRecordedEntity(targetLevel, matchedDeath)) {
                matchedDeath.redacted = true;
                LifeHistory.redeemed(matchedDeath.formerId,matchedDeath.inkDeath);
                notifyConceptToolHolders(actor.getServer(), actor,
                        Component.literal("████ [涂黑修订] 「" + matchedDeath.displayName + "」之死已被朱笔否定，原地重返现实！")
                                .withStyle(ChatFormatting.RED));
                return true;
            }
        }

        // 2. Check explosion block group
        int restored = 0;
        MinecraftServer server = actor.getServer();
        for (ServerLevel sl : server.getAllLevels()) {
            String dim = sl.dimension().location().toString();
            Deque<BlockChangeRecord> q = BLOCK_HISTORY.get(dim);
            if (q == null) continue;
            List<BlockChangeRecord> batch = new ArrayList<>();
            synchronized (q) {
                for (BlockChangeRecord rec : q) {
                    if (rec.eventGroupId() == eventId) {
                        batch.add(rec);
                    }
                }
            }
            if (!batch.isEmpty()) {
                var blast=RealityLogLedger.findById(batch.get(0).oldStateTag().getInt("inkBlast"));
                if (blast==null || blast.locked() || blast.redacted() || !blast.dimensionId().equals(dim)
                        || !RealityLogRewriter.canSpendTension(actor)) return false;
                int n=BlastHistory.repair(sl,actor,blast,0,null);
                if (n<=0) return false;
                RealityLogRewriter.consumeTension(actor,16);
                synchronized (q) { q.removeIf(rec->rec.eventGroupId()==eventId); }
                restored+=n;
            }
        }
        if (restored > 0) {
            notifyConceptToolHolders(actor.getServer(), actor,
                    Component.literal("████ [涂黑修订] 执笔人涂销了整场爆炸，已原样复原 " + restored + " 个方块！")
                            .withStyle(ChatFormatting.RED));
            return true;
        }
        return false;
    }

    public static void neutralizeHazardsAround(ServerLevel level, BlockPos center) {
        withSuppressedHistory(() -> {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -1; dy <= 2; dy++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        BlockPos bp = center.offset(dx, dy, dz);
                        BlockState st = level.getBlockState(bp);
                        if (st.is(Blocks.LAVA)) {
                            level.setBlock(bp, dy == -1 ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.WATER.defaultBlockState(), 3);
                        } else if (st.is(Blocks.FIRE) || st.is(Blocks.SOUL_FIRE)) {
                            level.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
                        }
                    }
                }
            }
        });
    }

    private static boolean reviveRecordedEntity(ServerLevel level, EntityDeathRecord rec) {
        if (rec.entityTag == null) {
            return false;
        }
        ResourceLocation rl = ResourceLocation.tryParse(rec.entityTypeId);
        EntityType<?> et = rl != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null) : null;
        if (et == null) {
            return false;
        }
        final boolean[] ok = {false};
        AuthorWorldLawManager.withAuthorSpawning(() -> {
            Entity e = et.create(level);
            if (e instanceof LivingEntity living) {
                CompoundTag nbt = rec.entityTag.copy();
                nbt.remove("UUID");
                try {
                    living.load(nbt);
                } catch (Throwable ignored) {
                }
                living.moveTo(rec.pos.x, rec.pos.y + 0.1, rec.pos.z, 0.0f, 0.0f);
                living.setHealth(living.getMaxHealth());
                living.clearFire();
                living.refreshDimensions();
                ok[0] = level.addFreshEntity(living);
                if (ok[0]) {
                    level.sendParticles(ParticleTypes.SQUID_INK, rec.pos.x, rec.pos.y + 0.8, rec.pos.z,
                            20, 0.4, 0.5, 0.4, 0.05);
                }
            } else if (e != null) {
                e.discard();
            }
        });
        return ok[0];
    }

    @Nullable
    public static ChapterBookmark createBookmark(ServerLevel level, BlockPos center, int radius, String name,
                                                 @Nullable ServerPlayer actor) {
        if (!RealityLogRewriter.canSpendTension(actor)) return null;
        int r = Math.max(3, Math.min(12, radius));
        String cleanName = (name == null || name.isBlank()) ? ("书签@" + center.toShortString()) : name.trim();
        List<SavedBlockSnapshot> snaps = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos bp = center.offset(dx, dy, dz);
                    BlockState st = level.getBlockState(bp);
                    if (st.isAir()) {
                        continue;
                    }
                    BlockEntity be = com.abovethememe.photo.BlockSnapshots.find(level,bp);
                    CompoundTag content = be==null ? null : com.abovethememe.photo.PhotoPort.save(be);
                    if (content==null && (be!=null || st.hasBlockEntity())) {
                        if (actor!=null) actor.displayClientMessage(Component.literal("书签未写入，无法保存方块 " + bp.toShortString()),true);
                        return null;
                    }
                    snaps.add(new SavedBlockSnapshot(bp.getX(), bp.getY(), bp.getZ(),
                            NbtUtils.writeBlockState(st), content));
                }
            }
        }
        if (!RealityLogRewriter.consumeTension(actor,14)) return null;
        String id = "bm_" + UUID.randomUUID().toString().substring(0, 6);
        ChapterBookmark bm = new ChapterBookmark(id, cleanName, level.dimension().location().toString(),
                center.getX(), center.getY(), center.getZ(), r, snaps);
        AuthorManuscriptWorldData.get(level.getServer()).addBookmark(bm);
        level.playSound(null, center, SoundEvents.BOOK_PUT, SoundSource.PLAYERS, 1.0f, 1.0f);
        return bm;
    }

    public static int restoreBookmark(MinecraftServer server, String bookmarkId, @Nullable ServerPlayer actor) {
        AuthorManuscriptWorldData data = AuthorManuscriptWorldData.get(server);
        ChapterBookmark target = null;
        for (ChapterBookmark bm : data.getBookmarks()) {
            if (bm.id().equals(bookmarkId)) {
                target = bm;
                break;
            }
        }
        if (target == null) {
            return -1;
        }
        if (actor != null && !RealityLogRewriter.consumeTension(actor, 22)) {
            return -1;
        }
        ServerLevel sl = resolveDim(server, target.dimensionId());
        int r = target.radius();
        BlockPos center = new BlockPos(target.centerX(), target.centerY(), target.centerZ());
        ChapterBookmark finalBm = target;
        withSuppressedHistory(() -> {
            // Clear region first so blocks placed after bookmark are cleanly removed
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        BlockPos bp = center.offset(dx, dy, dz);
                        if (!sl.isLoaded(bp)) {
                            continue;
                        }
                        BlockEntity existingBe = sl.getBlockEntity(bp);
                        if (existingBe != null) {
                            Clearable.tryClear(existingBe);
                        }
                        if (!sl.getBlockState(bp).isAir()) {
                            sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
                        }
                    }
                }
            }
            var lookup = sl.holderLookup(Registries.BLOCK);
            for (SavedBlockSnapshot snap : finalBm.blocks()) {
                BlockPos bp = new BlockPos(snap.x(), snap.y(), snap.z());
                if (!sl.isLoaded(bp)) {
                    continue;
                }
                BlockState st = NbtUtils.readBlockState(lookup, snap.stateTag());
                sl.setBlock(bp, st, 3);
                if (snap.beTag() != null) {
                    BlockEntity be = BlockEntity.loadStatic(bp, st, snap.beTag(), com.abovethememe.port.Port.registries());
                    if (be != null) {
                        sl.setBlockEntity(be);
                        be.setChanged();
                        sl.sendBlockUpdated(bp, st, st, 3);
                    }
                }
            }
        });
        sl.sendParticles(ParticleTypes.SQUID_INK, center.getX() + 0.5, center.getY() + 1.0, center.getZ() + 0.5,
                40, r * 0.3, 1.2, r * 0.3, 0.05);
        sl.playSound(null, center, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 0.85f);
        return target.blocks().size();
    }

    public static List<EntityDeathRecord> getRecentDeathsSnapshot() {
        synchronized (DEATH_HISTORY) {
            return new ArrayList<>(DEATH_HISTORY);
        }
    }

    private static ServerLevel resolveDim(MinecraftServer server, String dimId) {
        ResourceLocation rl = ResourceLocation.tryParse(dimId);
        if (rl != null) {
            ServerLevel sl = server.getLevel(net.minecraft.resources.ResourceKey.create(Registries.DIMENSION, rl));
            if (sl != null) return sl;
        }
        return server.overworld();
    }
}
