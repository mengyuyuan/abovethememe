package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.util.EntityUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative manager for 「囚禁」(Void Prison):
 * Permanent transparent void barrier that locks creatures/players in place and blocks
 * ALL forms of teleportation (Ender Pearls, Chorus Fruit, /tp, teleportTo, randomTeleport, portals, dimensions).
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class VoidPrisonManager {

    public static final String SAVED_DATA_NAME = "abovethememe_void_prisons";

    public record PrisonRecord(
            UUID prisonerUuid,
            UUID casterUuid,
            ResourceLocation dimension,
            double cx,
            double cy,
            double cz,
            double radius,
            double height,
            long seed
    ) {
        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("prisoner", prisonerUuid);
            tag.putUUID("caster", casterUuid);
            tag.putString("dim", dimension.toString());
            tag.putDouble("cx", cx);
            tag.putDouble("cy", cy);
            tag.putDouble("cz", cz);
            tag.putDouble("radius", radius);
            tag.putDouble("height", height);
            tag.putLong("seed", seed);
            return tag;
        }

        @Nullable
        static PrisonRecord load(CompoundTag tag) {
            if (!tag.hasUUID("prisoner") || !tag.contains("dim", Tag.TAG_STRING)) {
                return null;
            }
            ResourceLocation dim = ResourceLocation.tryParse(tag.getString("dim"));
            if (dim == null) {
                return null;
            }
            UUID caster = tag.hasUUID("caster") ? tag.getUUID("caster") : new UUID(0L, 0L);
            return new PrisonRecord(
                    tag.getUUID("prisoner"),
                    caster,
                    dim,
                    tag.getDouble("cx"),
                    tag.getDouble("cy"),
                    tag.getDouble("cz"),
                    Math.max(1.8, tag.getDouble("radius")),
                    Math.max(2.6, tag.getDouble("height")),
                    tag.getLong("seed")
            );
        }
    }

    public static final class PrisonSavedData extends SavedData {
        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (PrisonRecord rec : ACTIVE_PRISONS.values()) {
                list.add(rec.save());
            }
            tag.put("prisons", list);
            return tag;
        }

        static PrisonSavedData load(CompoundTag tag) {
            ACTIVE_PRISONS.clear();
            ListTag list = tag.getList("prisons", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                PrisonRecord rec = PrisonRecord.load(list.getCompound(i));
                if (rec != null) {
                    ACTIVE_PRISONS.put(rec.prisonerUuid(), rec);
                }
            }
            hasActivePrisons = !ACTIVE_PRISONS.isEmpty();
            return new PrisonSavedData();
        }
    }

    private interface OwnerExtractor {
        @Nullable
        UUID extractUuid(Entity entity);
    }

    private static final OwnerExtractor NO_OP_EXTRACTOR = e -> null;

    private static final Map<UUID, PrisonRecord> ACTIVE_PRISONS = new ConcurrentHashMap<>();
    private static final Map<UUID, WeakReference<LivingEntity>> PRISONER_REFS = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> BOUND_SUB_ENTITIES = new ConcurrentHashMap<>();
    private static final Map<Class<?>, OwnerExtractor> OWNER_EXTRACTOR_CACHE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_IMPACT_NOTIFY_MS = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> INTERNAL_CLAMP = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static volatile boolean hasActivePrisons = false;
    private static volatile boolean loadedFromDisk = false;

    private VoidPrisonManager() {
    }

    public static boolean hasActivePrisons() {
        return hasActivePrisons;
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
        ACTIVE_PRISONS.clear();
        PRISONER_REFS.clear();
        BOUND_SUB_ENTITIES.clear();
        LAST_IMPACT_NOTIFY_MS.clear();
        OWNER_EXTRACTOR_CACHE.clear();
        INTERNAL_CLAMP.remove();
        hasActivePrisons = false;
        loadedFromDisk = false;
    }

    private static void ensureLoaded(@Nullable MinecraftServer server) {
        if (loadedFromDisk || server == null) {
            return;
        }
        ServerLevel overworld = server.overworld();
        if (overworld != null) {
            overworld.getDataStorage().computeIfAbsent(PrisonSavedData::load, PrisonSavedData::new, SAVED_DATA_NAME);
            loadedFromDisk = true;
        }
    }

    private static void markSavedDirty(@Nullable MinecraftServer server) {
        if (server == null) {
            return;
        }
        ServerLevel overworld = server.overworld();
        if (overworld != null) {
            PrisonSavedData data = overworld.getDataStorage()
                    .computeIfAbsent(PrisonSavedData::load, PrisonSavedData::new, SAVED_DATA_NAME);
            data.setDirty();
        }
    }

    public static boolean isInternalClamp() {
        return Boolean.TRUE.equals(INTERNAL_CLAMP.get());
    }

    public static boolean isImprisoned(@Nullable UUID entityUuid) {
        return entityUuid != null && ACTIVE_PRISONS.containsKey(entityUuid);
    }

    public static boolean isPosInsideAnyPrison(@Nullable Level level, @Nullable BlockPos bp) {
        if (!hasActivePrisons || level == null || bp == null) {
            return false;
        }
        ResourceLocation dim = level.dimension().location();
        double x = bp.getX() + 0.5;
        double y = bp.getY() + 0.5;
        double z = bp.getZ() + 0.5;
        for (PrisonRecord rec : ACTIVE_PRISONS.values()) {
            if (rec.dimension().equals(dim) && isInsidePrison(rec, x, y, z)) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    public static PrisonRecord getPrison(@Nullable UUID entityUuid) {
        return entityUuid == null ? null : ACTIVE_PRISONS.get(entityUuid);
    }

    public static boolean isInsidePrison(PrisonRecord p, double x, double y, double z) {
        double allowedHalf = Math.max(0.55, p.radius() - 0.12);
        return Math.abs(x - p.cx()) <= allowedHalf
                && Math.abs(z - p.cz()) <= allowedHalf
                && y >= p.cy() - 0.05
                && y <= p.cy() + p.height() - 0.15;
    }

    public static boolean isEntityInsidePrison(@Nullable PrisonRecord p, @Nullable Entity e) {
        if (p == null || e == null || e.level() == null || !e.level().dimension().location().equals(p.dimension())) {
            return false;
        }
        double midY = e.getY() + e.getBbHeight() * 0.5;
        return isInsidePrison(p, e.getX(), midY, e.getZ())
                && e.getY() >= p.cy() - 0.10
                && e.getY() <= p.cy() + p.height() + 0.10;
    }

    public static boolean isEntityInsidePrison(@Nullable UUID prisonerUuid, @Nullable Entity e) {
        if (prisonerUuid == null || e == null) {
            return false;
        }
        return isEntityInsidePrison(ACTIVE_PRISONS.get(prisonerUuid), e);
    }

    public static boolean isMetaLevelAnomaly(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.getItem() instanceof ConceptKnifeItem
                || ConceptBladeAttachment.isAttached(stack)
                || stack.getItem() instanceof AuthorBrushItem) {
            return true;
        }
        if (stack.hasTag() && stack.getTag().contains(AuthorAnnotationManager.TAG_CUSTOM_ANOMALY, Tag.TAG_COMPOUND)) {
            CompoundTag ca = stack.getTag().getCompound(AuthorAnnotationManager.TAG_CUSTOM_ANOMALY);
            String tier = ca.getString("tier");
            if (tier.contains("元理") || tier.toLowerCase(Locale.ROOT).contains("meta")) {
                return true;
            }
        }
        return false;
    }

    public static boolean imprison(ServerLevel sl, @Nullable ServerPlayer caster, LivingEntity target, long seed) {
        if (sl == null || target == null || target.isRemoved()) {
            return false;
        }
        ensureLoaded(sl.getServer());
        UUID casterUuid = caster != null ? caster.getUUID() : new UUID(0L, 0L);

        PrisonRecord existing = ACTIVE_PRISONS.get(target.getUUID());
        if (existing != null) {
            if (caster != null) {
                return breakPrisonWithMetaAnomaly(caster, existing, "OOB-作者之笔");
            }
            release(sl.getServer(), target.getUUID());
            sl.playSound(null, target.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.2f, 1.25f);
            return true;
        }

        double halfSize = Mth.clamp(Math.max(1.85, Math.max(target.getBbWidth(), target.getBbHeight()) * 0.78 + 0.85), 1.85, 6.5);
        double height = halfSize * 2.0;

        PrisonRecord rec = new PrisonRecord(
                target.getUUID(),
                casterUuid,
                sl.dimension().location(),
                target.getX(),
                target.getY() - 0.05,
                target.getZ(),
                halfSize,
                height,
                seed
        );
        ACTIVE_PRISONS.put(target.getUUID(), rec);
        PRISONER_REFS.put(target.getUUID(), new WeakReference<>(target));
        hasActivePrisons = true;
        markSavedDirty(sl.getServer());

        sl.playSound(null, target.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.35f, 1.45f);
        sl.playSound(null, target.blockPosition(), SoundEvents.GLASS_PLACE, SoundSource.PLAYERS, 1.2f, 0.55f);
        sl.playSound(null, target.blockPosition(), SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.PLAYERS, 1.2f, 0.72f);

        broadcastPrisonSync(sl, rec, target.getId(), 1);
        RealityLogLedger.appendEntry(
                RealityLogEntry.Category.STORY,
                "凌空朱批「囚禁」：透明虚空正方体屏障永久封锁了 " + target.getDisplayName().getString(),
                false,
                sl.dimension().location().toString(),
                target.blockPosition(),
                List.of(target.getUUID()),
                new CompoundTag()
        );
        if (caster != null && !(caster instanceof FakePlayer)) {
            caster.displayClientMessage(Component.literal("✦ 「囚禁」成型 · 已将「"
                            + target.getDisplayName().getString() + "」永久封入透明虚空正方体")
                    .withStyle(ChatFormatting.AQUA), true);
        }
        if (target instanceof ServerPlayer tp && !(tp instanceof FakePlayer)
                && com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(tp)) {
            tp.displayClientMessage(Component.literal("✦ 你已被透明虚空正方体「囚禁」，一切传送与死亡均无法逃脱（唯有元理级收容物方可斩破）！")
                    .withStyle(ChatFormatting.AQUA), true);
        }
        return true;
    }

    public static boolean breakPrisonWithMetaAnomaly(@Nullable ServerPlayer actor,
                                                     @Nullable PrisonRecord rec,
                                                     String anomalyName) {
        if (actor == null || rec == null || actor.level().isClientSide) {
            return false;
        }
        if (!ACTIVE_PRISONS.containsKey(rec.prisonerUuid())) {
            return false;
        }
        MinecraftServer server = actor.getServer();
        ServerLevel prisonLevel = findLevelById(server, rec.dimension());
        if (prisonLevel == null) {
            prisonLevel = actor.serverLevel();
        }
        double centerY = rec.cy() + rec.height() * 0.5;
        BlockPos centerPos = BlockPos.containing(rec.cx(), centerY, rec.cz());
        prisonLevel.playSound(null, centerPos, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.4f, 0.72f);
        prisonLevel.playSound(null, centerPos, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.2f, 1.35f);
        prisonLevel.playSound(null, centerPos, SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.65f, 1.55f);
        AuthorCalligraphyManager.broadcastNearby(prisonLevel, new Vec3(rec.cx(), centerY, rec.cz()),
                new AuthorCalligraphyVfxPacket(
                        AuthorCalligraphyVfxPacket.PHASE_IMPRISON_IMPACT,
                        AuthorCalligraphySpell.IMPRISON.ordinal(),
                        rec.casterUuid(),
                        actor.getId(),
                        rec.cx(), centerY, rec.cz(),
                        (float) rec.radius(), (float) rec.height(), 0f,
                        24,
                        rec.seed(),
                        rec.prisonerUuid().toString()
                ));

        Entity prisonerEnt = findPrisonEntity(server, rec);
        String prisonerLabel = prisonerEnt != null ? prisonerEnt.getDisplayName().getString() : rec.prisonerUuid().toString();
        String safeName = (anomalyName == null || anomalyName.isBlank()) ? "元理级收容物" : anomalyName;

        release(server, rec.prisonerUuid());
        RealityLogLedger.appendEntry(
                RealityLogEntry.Category.STORY,
                "元理级破封：" + actor.getDisplayName().getString() + " 动用「" + safeName + "」斩破了「" + prisonerLabel + "」的虚空「囚禁」",
                false,
                prisonLevel.dimension().location().toString(),
                centerPos,
                List.of(actor.getUUID(), rec.prisonerUuid()),
                new CompoundTag()
        );
        if (!(actor instanceof FakePlayer)) {
            actor.displayClientMessage(Component.literal("✦ 已以元理级收容物「" + safeName + "」斩破透明虚空「囚禁」！")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
        if (server != null) {
            ServerPlayer prisonerSp = server.getPlayerList().getPlayer(rec.prisonerUuid());
            if (prisonerSp != null && !prisonerSp.getUUID().equals(actor.getUUID()) && !(prisonerSp instanceof FakePlayer)
                    && com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(prisonerSp)) {
                prisonerSp.displayClientMessage(Component.literal("✦ 你的透明虚空「囚禁」已被元理级收容物「" + safeName + "」斩破！")
                        .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
            ServerPlayer casterSp = server.getPlayerList().getPlayer(rec.casterUuid());
            if (casterSp != null && !casterSp.getUUID().equals(actor.getUUID())
                    && !casterSp.getUUID().equals(rec.prisonerUuid()) && !(casterSp instanceof FakePlayer)) {
                casterSp.displayClientMessage(Component.literal("✦ 警告：「" + prisonerLabel + "」的虚空「囚禁」被「"
                                + safeName + "」强行斩破！")
                        .withStyle(ChatFormatting.YELLOW), false);
            }
        }
        return true;
    }

    public static boolean tryBreakOwnPrisonWithMeta(@Nullable ServerPlayer actor, String anomalyName) {
        if (actor == null || actor.level().isClientSide || !hasActivePrisons) {
            return false;
        }
        ensureLoaded(actor.getServer());
        PrisonRecord rec = ACTIVE_PRISONS.get(actor.getUUID());
        return rec != null && breakPrisonWithMetaAnomaly(actor, rec, anomalyName);
    }

    public static boolean tryBreakPrisonByMetaRay(@Nullable ServerPlayer actor, double reach, String anomalyName) {
        if (actor == null || actor.level().isClientSide || !hasActivePrisons) {
            return false;
        }
        if (tryBreakOwnPrisonWithMeta(actor, anomalyName)) {
            return true;
        }
        ResourceLocation dim = actor.serverLevel().dimension().location();
        Vec3 eye = actor.getEyePosition();
        Vec3 look = actor.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(Math.max(4.0, reach)));

        PrisonRecord bestRec = null;
        double bestDistSq = Double.MAX_VALUE;
        for (PrisonRecord rec : ACTIVE_PRISONS.values()) {
            if (!rec.dimension().equals(dim)) {
                continue;
            }
            AABB cube = new AABB(
                    rec.cx() - rec.radius(), rec.cy(), rec.cz() - rec.radius(),
                    rec.cx() + rec.radius(), rec.cy() + rec.height(), rec.cz() + rec.radius()
            );
            Optional<Vec3> hit = cube.clip(eye, end);
            if (hit.isPresent()) {
                double dSq = hit.get().distanceToSqr(eye);
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    bestRec = rec;
                }
            }
        }
        return bestRec != null && breakPrisonWithMetaAnomaly(actor, bestRec, anomalyName);
    }

    public static void release(@Nullable MinecraftServer server, @Nullable UUID prisonerUuid) {
        if (prisonerUuid == null) {
            return;
        }
        PrisonRecord removed = ACTIVE_PRISONS.remove(prisonerUuid);
        PRISONER_REFS.remove(prisonerUuid);
        BOUND_SUB_ENTITIES.entrySet().removeIf(entry -> prisonerUuid.equals(entry.getValue()));
        hasActivePrisons = !ACTIVE_PRISONS.isEmpty();
        if (removed == null) {
            return;
        }
        LAST_IMPACT_NOTIFY_MS.remove(prisonerUuid);
        markSavedDirty(server);
        if (server != null) {
            for (ServerLevel sl : server.getAllLevels()) {
                if (sl.dimension().location().equals(removed.dimension())) {
                    broadcastPrisonSync(sl, removed, -1, 0);
                    break;
                }
            }
        }
    }

    /**
     * Used by Entity/LivingEntity/ServerPlayer/ServerGamePacketListenerImpl mixins and Forge teleport events
     * to block ANY teleportation outside an active prison.
     */
    public static boolean shouldBlockDirectTeleport(@Nullable Entity entity,
                                                    double destX, double destY, double destZ,
                                                    @Nullable ResourceKey<Level> destDim) {
        if (entity == null || entity.level() == null || entity.level().isClientSide || isInternalClamp() || !entity.isAlive()) {
            return false;
        }
        PrisonRecord prison = ACTIVE_PRISONS.get(entity.getUUID());
        if (prison == null) {
            return false;
        }
        boolean crossDim = destDim != null && !destDim.location().equals(prison.dimension());
        boolean outside = crossDim || !isInsidePrison(prison, destX, destY, destZ);
        if (outside) {
            notifyBlockedEscape(entity, prison, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5, entity.getZ());
        }
        return outside;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityTeleport(EntityTeleportEvent event) {
        Entity e = event.getEntity();
        if (e == null || e.level().isClientSide) {
            return;
        }
        if (shouldBlockDirectTeleport(e, event.getTargetX(), event.getTargetY(), event.getTargetZ(), e.level().dimension())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDimensionTravel(EntityTravelToDimensionEvent event) {
        if (!hasActivePrisons || isInternalClamp()) return;
        Entity entity = event.getEntity();
        if (shouldBlockDirectTeleport(entity, entity.getX(), entity.getY(), entity.getZ(), event.getDimension())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!hasActivePrisons) {
            return;
        }
        Projectile proj = event.getProjectile();
        if (proj == null || proj.level().isClientSide) {
            return;
        }
        UUID prisonerUuid = resolvePrisonerForEntity(proj);
        if (prisonerUuid == null) {
            return;
        }
        PrisonRecord prison = ACTIVE_PRISONS.get(prisonerUuid);
        if (prison == null) {
            return;
        }
        Vec3 hitLoc = event.getRayTraceResult() != null ? event.getRayTraceResult().getLocation() : proj.position();
        boolean wrongDim = !proj.level().dimension().location().equals(prison.dimension());
        boolean hitOutside = wrongDim || !isInsidePrison(prison, hitLoc.x, hitLoc.y, hitLoc.z);
        if (!hitOutside && event.getRayTraceResult() instanceof EntityHitResult ehr) {
            Entity hitEnt = ehr.getEntity();
            if (hitEnt != null && !hitEnt.getUUID().equals(prisonerUuid) && !isEntityInsidePrison(prison, hitEnt)) {
                hitOutside = true;
            }
        }
        if (hitOutside) {
            event.setCanceled(true);
            Entity notifyEnt = proj.getOwner() != null ? proj.getOwner() : proj;
            notifyBlockedEscape(notifyEnt, prison, hitLoc.x, hitLoc.y, hitLoc.z);
            BOUND_SUB_ENTITIES.remove(proj.getUUID());
            proj.discard();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer newSp && !newSp.level().isClientSide) {
            ensureLoaded(newSp.getServer());
            if (ACTIVE_PRISONS.containsKey(newSp.getUUID())) {
                PRISONER_REFS.put(newSp.getUUID(), new WeakReference<>(newSp));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            ensureLoaded(sp.getServer());
            PrisonRecord rec = ACTIVE_PRISONS.get(sp.getUUID());
            if (rec != null) {
                reimprisonPlayer(sp, rec, true);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            ensureLoaded(sp.getServer());
            PrisonRecord rec = ACTIVE_PRISONS.get(sp.getUUID());
            if (rec != null) {
                reimprisonPlayer(sp, rec, false);
            }
            syncAllInDimensionToPlayer(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            PRISONER_REFS.remove(sp.getUUID());
        }
    }

    private static void reimprisonPlayer(ServerPlayer sp, PrisonRecord rec, boolean fromDeath) {
        ServerLevel prisonLevel = findLevelById(sp.getServer(), rec.dimension());
        if (prisonLevel == null) {
            prisonLevel = sp.serverLevel();
        }
        prisonLevel.getChunk(SectionPos.blockToSectionCoord(rec.cx()), SectionPos.blockToSectionCoord(rec.cz()));
        double px = rec.cx();
        double py = rec.cy() + 0.08;
        double pz = rec.cz();
        INTERNAL_CLAMP.set(Boolean.TRUE);
        try {
            PRISONER_REFS.put(rec.prisonerUuid(), new WeakReference<>(sp));
            com.abovethememe.network.ModNetwork.safeTeleport(sp, prisonLevel, px, py, pz, sp.getYRot(), sp.getXRot());
            sp.setDeltaMovement(Vec3.ZERO);
            sp.fallDistance = 0.0f;
            sp.hurtMarked = true;
        } finally {
            INTERNAL_CLAMP.set(Boolean.FALSE);
        }
        syncAllInDimensionToPlayer(sp);
        broadcastPrisonSync(prisonLevel, rec, sp.getId(), 1);
        notifyBlockedEscape(sp, rec, px, py + 1.0, pz);
        if (fromDeath && !(sp instanceof FakePlayer)
                && com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(sp)) {
            sp.displayClientMessage(Component.literal(
                            "✦ 死亡亦无法逃脱「囚禁」——透明虚空牢笼已将你强行拉回！（唯有元理级收容物方可破除）")
                    .withStyle(ChatFormatting.AQUA), true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide || !hasActivePrisons || !(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        if (!isImprisoned(sp.getUUID())) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (isMetaLevelAnomaly(stack)
                && !(stack.getItem() instanceof ConceptKnifeItem)
                && !(stack.getItem() instanceof AuthorBrushItem)) {
            if (tryBreakOwnPrisonWithMeta(sp, stack.getHoverName().getString())) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!hasActivePrisons || event.getLevel().isClientSide) {
            return;
        }
        Entity e = event.getEntity();
        if (e == null || e instanceof net.minecraft.world.entity.player.Player
                || e instanceof ItemEntity || e instanceof ExperienceOrb
                || ACTIVE_PRISONS.containsKey(e.getUUID())) {
            return;
        }

        UUID ownerPrisoner = resolveOwnerOrParentPrisoner(e);
        if (ownerPrisoner != null) {
            PrisonRecord rec = ACTIVE_PRISONS.get(ownerPrisoner);
            if (rec != null) {
                if (!e.level().dimension().location().equals(rec.dimension()) || !isEntityInsidePrison(rec, e)) {
                    notifyBlockedEscape(e, rec, e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ());
                    event.setCanceled(true);
                    return;
                }
                BOUND_SUB_ENTITIES.put(e.getUUID(), ownerPrisoner);
                return;
            }
        }

        // Skip spatial binding if the entity explicitly declares a non-imprisoned owner
        UUID explicitOwner = getExplicitOwnerUuid(e);
        if (explicitOwner != null && !ACTIVE_PRISONS.containsKey(explicitOwner) && !BOUND_SUB_ENTITIES.containsKey(explicitOwner)) {
            return;
        }

        ResourceLocation dim = e.level().dimension().location();
        for (PrisonRecord rec : ACTIVE_PRISONS.values()) {
            if (!rec.dimension().equals(dim)) {
                continue;
            }
            if (isInsidePrison(rec, e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ())) {
                BOUND_SUB_ENTITIES.put(e.getUUID(), rec.prisonerUuid());
                break;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingAttackEvent event) {
        if (shouldBlockOutboundAttack(event.getEntity(), event.getSource())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurt(LivingHurtEvent event) {
        if (shouldBlockOutboundAttack(event.getEntity(), event.getSource())) {
            event.setAmount(0.0f);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDamage(LivingDamageEvent event) {
        if (shouldBlockOutboundAttack(event.getEntity(), event.getSource())) {
            event.setAmount(0.0f);
            event.setCanceled(true);
        }
    }

    private static boolean shouldBlockOutboundAttack(@Nullable LivingEntity victim, @Nullable DamageSource source) {
        if (!hasActivePrisons || victim == null || victim.level().isClientSide || source == null) {
            return false;
        }
        UUID attackerPrisoner = resolvePrisonerForEntity(source.getDirectEntity());
        if (attackerPrisoner == null) {
            attackerPrisoner = resolvePrisonerForEntity(source.getEntity());
        }
        if (attackerPrisoner == null) {
            return false;
        }
        PrisonRecord rec = ACTIVE_PRISONS.get(attackerPrisoner);
        if (rec == null || victim.getUUID().equals(attackerPrisoner)) {
            return false;
        }
        if (isEntityInsidePrison(rec, victim)) {
            return false;
        }
        Entity notifyTarget = source.getEntity() != null ? source.getEntity() : victim;
        notifyBlockedEscape(notifyTarget, rec, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ());

        Entity direct = source.getDirectEntity();
        if (direct != null && !direct.getUUID().equals(attackerPrisoner)) {
            if (isDisposableAttackEntity(direct)) {
                BOUND_SUB_ENTITIES.remove(direct.getUUID());
                direct.discard();
            } else if (direct.level().dimension().location().equals(rec.dimension())) {
                clampSubEntityInside(direct, rec);
            }
        }
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (!hasActivePrisons || event.getLevel().isClientSide) {
            return;
        }
        var exp = event.getExplosion();
        UUID prisonerUuid = resolvePrisonerForEntity(exp.getDirectSourceEntity());
        if (prisonerUuid == null) {
            prisonerUuid = resolvePrisonerForEntity(exp.getIndirectSourceEntity());
        }
        PrisonRecord rec = prisonerUuid != null ? ACTIVE_PRISONS.get(prisonerUuid) : null;
        if (rec == null) {
            Vec3 pos = exp.getPosition();
            ResourceLocation dim = event.getLevel().dimension().location();
            for (PrisonRecord cand : ACTIVE_PRISONS.values()) {
                if (cand.dimension().equals(dim) && isInsidePrison(cand, pos.x, pos.y, pos.z)) {
                    rec = cand;
                    break;
                }
            }
        }
        if (rec == null) {
            return;
        }
        final PrisonRecord prison = rec;
        event.getAffectedBlocks().removeIf(bp -> !isInsidePrison(prison, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5));
        event.getAffectedEntities().removeIf(ent -> ent != null && !isEntityInsidePrison(prison, ent));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (!hasActivePrisons || event.getEntity() == null || event.getEntity().level().isClientSide) {
            return;
        }
        UUID prisonerUuid = resolvePrisonerForEntity(event.getEntity());
        if (prisonerUuid == null) {
            return;
        }
        PrisonRecord rec = ACTIVE_PRISONS.get(prisonerUuid);
        LivingEntity newTarget = event.getNewTarget();
        if (rec != null && newTarget != null && !newTarget.getUUID().equals(prisonerUuid) && !isEntityInsidePrison(rec, newTarget)) {
            event.setNewTarget(null);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPrisonBlockBreak(BlockEvent.BreakEvent event) {
        if (!hasActivePrisons || !(event.getPlayer() instanceof ServerPlayer sp) || sp.level().isClientSide) {
            return;
        }
        PrisonRecord rec = ACTIVE_PRISONS.get(sp.getUUID());
        BlockPos pos = event.getPos();
        if (rec != null && sp.level().dimension().location().equals(rec.dimension())
                && !isInsidePrison(rec, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)) {
            event.setCanceled(true);
            notifyBlockedEscape(sp, rec, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPrisonBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!hasActivePrisons || !(event.getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide) {
            return;
        }
        PrisonRecord rec = ACTIVE_PRISONS.get(sp.getUUID());
        BlockPos pos = event.getPos();
        if (rec != null && sp.level().dimension().location().equals(rec.dimension())
                && !isInsidePrison(rec, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)) {
            event.setCanceled(true);
            notifyBlockedEscape(sp, rec, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPrisonRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!hasActivePrisons || !(event.getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide) {
            return;
        }
        PrisonRecord rec = ACTIVE_PRISONS.get(sp.getUUID());
        if (rec == null || isMetaLevelAnomaly(sp.getItemInHand(event.getHand()))) {
            return;
        }
        BlockPos pos = event.getPos();
        if (sp.level().dimension().location().equals(rec.dimension())
                && !isInsidePrison(rec, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            notifyBlockedEscape(sp, rec, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        }
    }

    public static void onEntitySetPos(Entity entity, double x, double y, double z) {
        if (!hasActivePrisons || entity == null || entity.level() == null || entity.level().isClientSide
                || !entity.isAlive() || entity.isRemoved() || isInternalClamp() || entity instanceof ServerPlayer) {
            return;
        }
        UUID entUuid = entity.getUUID();
        UUID prisonerUuid = ACTIVE_PRISONS.containsKey(entUuid) ? entUuid : BOUND_SUB_ENTITIES.get(entUuid);
        if (prisonerUuid == null) {
            return;
        }
        PrisonRecord rec = ACTIVE_PRISONS.get(prisonerUuid);
        if (rec == null || !entity.level().dimension().location().equals(rec.dimension())) {
            return;
        }
        double maxHalf = Math.max(0.35, rec.radius() - Math.max(0.25, entity.getBbWidth() * 0.5) - 0.10);
        double minY = rec.cy();
        double maxY = Math.max(minY + 0.5, rec.cy() + rec.height() - Math.max(0.3, entity.getBbHeight()) - 0.10);
        if (Math.abs(x - rec.cx()) > maxHalf || Math.abs(z - rec.cz()) > maxHalf
                || y < minY - 0.05 || y > maxY + 0.05) {
            notifyBlockedEscape(entity, rec, x, y + entity.getBbHeight() * 0.5, z);
            if (!entUuid.equals(prisonerUuid) && isDisposableAttackEntity(entity)) {
                BOUND_SUB_ENTITIES.remove(entUuid);
                entity.discard();
                return;
            }
            double clampX = Mth.clamp(x, rec.cx() - maxHalf, rec.cx() + maxHalf);
            double clampY = Mth.clamp(y, minY, maxY);
            double clampZ = Mth.clamp(z, rec.cz() - maxHalf, rec.cz() + maxHalf);
            double rvx = Math.abs(x - rec.cx()) > maxHalf ? -Math.signum(x - rec.cx()) * 0.42 : entity.getDeltaMovement().x * 0.35;
            double rvz = Math.abs(z - rec.cz()) > maxHalf ? -Math.signum(z - rec.cz()) * 0.42 : entity.getDeltaMovement().z * 0.35;
            double rvy = y < minY - 0.05 ? 0.16 : (y > maxY + 0.05 ? -0.25 : entity.getDeltaMovement().y * 0.35);
            INTERNAL_CLAMP.set(Boolean.TRUE);
            try {
                entity.setPos(clampX, clampY, clampZ);
                entity.setDeltaMovement(rvx, rvy, rvz);
                entity.hurtMarked = true;
            } finally {
                INTERNAL_CLAMP.set(Boolean.FALSE);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            PrisonRecord rec = ACTIVE_PRISONS.get(sp.getUUID());
            if (rec != null && sp.isAlive() && !isInternalClamp()
                    && !rec.dimension().equals(sp.level().dimension().location())
                    && findLevelById(sp.getServer(), rec.dimension()) != null) {
                reimprisonPlayer(sp, rec, false);
            } else {
                syncAllInDimensionToPlayer(sp);
            }
        }
    }

    private static void syncAllInDimensionToPlayer(ServerPlayer sp) {
        ensureLoaded(sp.getServer());
        ResourceLocation playerDim = sp.serverLevel().dimension().location();
        for (PrisonRecord rec : ACTIVE_PRISONS.values()) {
            if (rec.dimension().equals(playerDim)) {
                Entity target = findPrisonEntity(sp.getServer(), rec);
                ModNetwork.sendToPlayer(sp, new AuthorCalligraphyVfxPacket(
                        AuthorCalligraphyVfxPacket.PHASE_IMPRISON_SYNC,
                        AuthorCalligraphySpell.IMPRISON.ordinal(),
                        rec.casterUuid(),
                        target != null ? target.getId() : -1,
                        rec.cx(), rec.cy(), rec.cz(),
                        (float) rec.radius(), (float) rec.height(), 0f,
                        1,
                        rec.seed(),
                        rec.prisonerUuid().toString()
                ));
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        tickPrisons(event.getServer());
    }

    public static void tickPrisons(@Nullable MinecraftServer server) {
        if (server == null) {
            return;
        }
        ensureLoaded(server);
        if (ACTIVE_PRISONS.isEmpty()) {
            return;
        }

        List<PrisonRecord> records = new ArrayList<>(ACTIVE_PRISONS.values());
        for (PrisonRecord rec : records) {
            ServerLevel prisonLevel = findLevelById(server, rec.dimension());
            if (prisonLevel == null) {
                continue;
            }
            Entity target = findPrisonEntity(server, rec);
            if (target == null) {
                continue;
            }
            if (!target.isAlive() && !(target instanceof ServerPlayer)) {
                // Chunk unloads and dimension transfers detach an entity without destroying it.
                // Its UUID must remain locked when the saved entity joins the world again.
                Entity.RemovalReason reason = target.getRemovalReason();
                if (reason != null && reason.shouldDestroy()) {
                    release(server, rec.prisonerUuid());
                } else if (target.isRemoved()) {
                    PRISONER_REFS.remove(rec.prisonerUuid());
                }
                continue;
            }
            if (!target.isAlive()) {
                continue;
            }

            // Intercept thrown ender pearls launched by the imprisoned entity before they land outside
            AABB scanBox = new AABB(
                    rec.cx() - rec.radius() - 12.0, rec.cy() - 4.0, rec.cz() - rec.radius() - 12.0,
                    rec.cx() + rec.radius() + 12.0, rec.cy() + rec.height() + 10.0, rec.cz() + rec.radius() + 12.0);
            for (ThrownEnderpearl pearl : prisonLevel.getEntitiesOfClass(ThrownEnderpearl.class, scanBox)) {
                if (rec.prisonerUuid().equals(pearl.getOwner() != null ? pearl.getOwner().getUUID() : null)) {
                    Vec3 pPos = pearl.position();
                    if (!isInsidePrison(rec, pPos.x, pPos.y, pPos.z)) {
                        notifyBlockedEscape(target, rec, pPos.x, pPos.y, pPos.z);
                        pearl.discard();
                    }
                }
            }

            // Dismount any vehicle/passenger escape attempt
            if (target.isPassenger()) {
                target.stopRiding();
            }

            // Check dimension + strict cube X/Y/Z containment
            boolean wrongDim = !target.level().dimension().location().equals(rec.dimension());
            double dx = target.getX() - rec.cx();
            double dz = target.getZ() - rec.cz();
            double maxHalf = Math.max(0.35, rec.radius() - Math.max(0.30, target.getBbWidth() * 0.5) - 0.10);
            double minY = rec.cy();
            double maxY = Math.max(minY + 0.5, rec.cy() + rec.height() - target.getBbHeight() - 0.10);

            boolean breached = wrongDim
                    || Math.abs(dx) > maxHalf
                    || Math.abs(dz) > maxHalf
                    || target.getY() < minY - 0.05
                    || target.getY() > maxY + 0.05;

            if (breached) {
                double clampX = wrongDim ? rec.cx() : Mth.clamp(target.getX(), rec.cx() - maxHalf, rec.cx() + maxHalf);
                double clampY = Mth.clamp(wrongDim ? rec.cy() + 0.1 : target.getY(), minY, maxY);
                double clampZ = wrongDim ? rec.cz() : Mth.clamp(target.getZ(), rec.cz() - maxHalf, rec.cz() + maxHalf);

                notifyBlockedEscape(target, rec, target.getX(), clampY + target.getBbHeight() * 0.5, target.getZ());
                INTERNAL_CLAMP.set(Boolean.TRUE);
                try {
                    if (target instanceof ServerPlayer sp) {
                        com.abovethememe.network.ModNetwork.safeTeleport(sp, prisonLevel, clampX, clampY, clampZ, sp.getYRot(), sp.getXRot());
                    } else if (wrongDim) {
                        final double fx = clampX, fy = clampY, fz = clampZ;
                        Entity pulled = target.changeDimension(prisonLevel, new ITeleporter() {
                            @Override
                            public PortalInfo getPortalInfo(Entity ent, ServerLevel destWorld,
                                                            java.util.function.Function<ServerLevel, PortalInfo> defaultPortalInfo) {
                                return new PortalInfo(new Vec3(fx, fy, fz), Vec3.ZERO, ent.getYRot(), ent.getXRot());
                            }

                            @Override
                            public Entity placeEntity(Entity oldEnt, ServerLevel currentWorld, ServerLevel newWorld,
                                                      float yaw, java.util.function.Function<Boolean, Entity> repositionEntity) {
                                Entity placed = repositionEntity.apply(false);
                                if (placed != null) {
                                    placed.moveTo(fx, fy, fz, yaw, oldEnt.getXRot());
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
                        if (pulled instanceof LivingEntity lm) {
                            PRISONER_REFS.put(rec.prisonerUuid(), new java.lang.ref.WeakReference<>(lm));
                        }
                    } else {
                        target.setPos(clampX, clampY, clampZ);
                    }
                    double rvx = wrongDim ? 0.0 : (Math.abs(dx) > maxHalf ? -Math.signum(dx) * 0.42 : target.getDeltaMovement().x * 0.35);
                    double rvz = wrongDim ? 0.0 : (Math.abs(dz) > maxHalf ? -Math.signum(dz) * 0.42 : target.getDeltaMovement().z * 0.35);
                    double rvy = wrongDim ? 0.0 : (target.getY() < minY - 0.05 ? 0.16 : (target.getY() > maxY + 0.05 ? -0.25 : target.getDeltaMovement().y * 0.35));
                    target.setDeltaMovement(rvx, rvy, rvz);
                    target.fallDistance = 0.0f;
                    target.hurtMarked = true;
                } finally {
                    INTERNAL_CLAMP.set(Boolean.FALSE);
                }
            }
            // Clear out-of-prison aggro / Brain attack targets
            if (target instanceof Mob mob) {
                clearOutOfPrisonMobTargets(mob, rec);
                if (Math.abs(dx) > maxHalf * 0.85 || Math.abs(dz) > maxHalf * 0.85) {
                    mob.getNavigation().stop();
                }
            }

            // Clamp multipart entity sub-parts (e.g., dragon/boss parts) back inside the cube
            if (target.isMultipartEntity() && target.getParts() != null) {
                for (PartEntity<?> part : target.getParts()) {
                    if (part != null && !isEntityInsidePrison(rec, part)) {
                        clampSubEntityInside(part, rec);
                    }
                }
            }

            // Discover & contain ALL projectiles and modded tethered/owned sub-entities around the prison
            AABB wideScan = new AABB(
                    rec.cx() - rec.radius() - 36.0, rec.cy() - 12.0, rec.cz() - rec.radius() - 36.0,
                    rec.cx() + rec.radius() + 36.0, rec.cy() + rec.height() + 24.0, rec.cz() + rec.radius() + 36.0);
            for (Entity near : prisonLevel.getEntities(target, wideScan,
                    e -> e.isAlive() && !(e instanceof net.minecraft.world.entity.player.Player)
                            && !(e instanceof ItemEntity) && !(e instanceof ExperienceOrb))) {
                UUID ownerPrisoner = resolveOwnerOrParentPrisoner(near);
                if (rec.prisonerUuid().equals(ownerPrisoner)) {
                    BOUND_SUB_ENTITIES.putIfAbsent(near.getUUID(), rec.prisonerUuid());
                }
            }

            List<UUID> subIds = new ArrayList<>();
            for (var entry : BOUND_SUB_ENTITIES.entrySet()) {
                if (rec.prisonerUuid().equals(entry.getValue())) {
                    subIds.add(entry.getKey());
                }
            }
            for (UUID subUuid : subIds) {
                Entity sub = findEntityAnywhere(server, prisonLevel, subUuid);
                if (sub == null || !sub.isAlive() || sub.isRemoved()) {
                    BOUND_SUB_ENTITIES.remove(subUuid);
                    continue;
                }
                if (sub instanceof Mob subMob) {
                    clearOutOfPrisonMobTargets(subMob, rec);
                }
                if (!isEntityInsidePrison(rec, sub)) {
                    Vec3 subPos = sub.position();
                    notifyBlockedEscape(target, rec, subPos.x, subPos.y + sub.getBbHeight() * 0.5, subPos.z);
                    if (isDisposableAttackEntity(sub)) {
                        BOUND_SUB_ENTITIES.remove(subUuid);
                        sub.discard();
                    } else {
                        if (!sub.level().dimension().location().equals(rec.dimension())) {
                            Entity pulled = changeEntityToPrisonDim(sub, prisonLevel, rec);
                            if (pulled != null && pulled.getUUID().equals(subUuid)) {
                                clampSubEntityInside(pulled, rec);
                            }
                        } else {
                            clampSubEntityInside(sub, rec);
                        }
                    }
                }
            }
        }
    }

    private static void clearOutOfPrisonMobTargets(Mob mob, PrisonRecord rec) {
        LivingEntity curTarget = mob.getTarget();
        if (curTarget != null && !curTarget.getUUID().equals(rec.prisonerUuid()) && !isEntityInsidePrison(rec, curTarget)) {
            mob.setTarget(null);
            mob.setLastHurtByMob(null);
            mob.getNavigation().stop();
        }
        Brain<?> brain = mob.getBrain();
        if (brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)) {
            brain.getMemory(MemoryModuleType.ATTACK_TARGET).ifPresent(bt -> {
                if (!bt.getUUID().equals(rec.prisonerUuid()) && !isEntityInsidePrison(rec, bt)) {
                    brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
                    if (brain.hasMemoryValue(MemoryModuleType.ANGRY_AT)) {
                        brain.eraseMemory(MemoryModuleType.ANGRY_AT);
                    }
                }
            });
        }
    }

    private static void clampSubEntityInside(Entity sub, PrisonRecord rec) {
        double maxHalf = Math.max(0.35, rec.radius() - Math.max(0.25, sub.getBbWidth() * 0.5) - 0.10);
        double minY = rec.cy();
        double maxY = Math.max(minY + 0.5, rec.cy() + rec.height() - Math.max(0.3, sub.getBbHeight()) - 0.10);
        double clampX = Mth.clamp(sub.getX(), rec.cx() - maxHalf, rec.cx() + maxHalf);
        double clampY = Mth.clamp(sub.getY(), minY, maxY);
        double clampZ = Mth.clamp(sub.getZ(), rec.cz() - maxHalf, rec.cz() + maxHalf);
        INTERNAL_CLAMP.set(Boolean.TRUE);
        try {
            sub.setPos(clampX, clampY, clampZ);
            sub.setDeltaMovement(Vec3.ZERO);
            sub.fallDistance = 0.0f;
            sub.hurtMarked = true;
        } finally {
            INTERNAL_CLAMP.set(Boolean.FALSE);
        }
    }

    @Nullable
    private static Entity changeEntityToPrisonDim(Entity sub, ServerLevel prisonLevel, PrisonRecord rec) {
        final double fx = rec.cx();
        final double fy = rec.cy() + 0.1;
        final double fz = rec.cz();
        INTERNAL_CLAMP.set(Boolean.TRUE);
        try {
            return sub.changeDimension(prisonLevel, new ITeleporter() {
                @Override
                public PortalInfo getPortalInfo(Entity ent, ServerLevel destWorld,
                                                java.util.function.Function<ServerLevel, PortalInfo> defaultPortalInfo) {
                    return new PortalInfo(new Vec3(fx, fy, fz), Vec3.ZERO, ent.getYRot(), ent.getXRot());
                }

                @Override
                public Entity placeEntity(Entity oldEnt, ServerLevel currentWorld, ServerLevel newWorld,
                                          float yaw, java.util.function.Function<Boolean, Entity> repositionEntity) {
                    Entity placed = repositionEntity.apply(false);
                    if (placed != null) {
                        placed.moveTo(fx, fy, fz, yaw, oldEnt.getXRot());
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
        } finally {
            INTERNAL_CLAMP.set(Boolean.FALSE);
        }
    }

    @Nullable
    private static Entity findEntityAnywhere(@Nullable MinecraftServer server, ServerLevel primaryLevel, UUID uuid) {
        Entity e = primaryLevel.getEntity(uuid);
        if (e != null) {
            return e;
        }
        if (server != null) {
            for (ServerLevel other : server.getAllLevels()) {
                if (other == primaryLevel) continue;
                e = other.getEntity(uuid);
                if (e != null) {
                    return e;
                }
            }
        }
        return null;
    }

    private static boolean isDisposableAttackEntity(@Nullable Entity e) {
        return e instanceof Projectile
                || e instanceof EvokerFangs
                || e instanceof AreaEffectCloud
                || e instanceof LightningBolt
                || e instanceof PrimedTnt;
    }

    @Nullable
    private static UUID matchPrisonerUuid(@Nullable UUID candidate) {
        if (candidate == null) {
            return null;
        }
        if (ACTIVE_PRISONS.containsKey(candidate)) {
            return candidate;
        }
        UUID parent = BOUND_SUB_ENTITIES.get(candidate);
        if (parent != null && ACTIVE_PRISONS.containsKey(parent)) {
            return parent;
        }
        return null;
    }

    @Nullable
    private static UUID getExplicitOwnerUuid(@Nullable Entity e) {
        if (e instanceof Projectile proj && proj.getOwner() != null) {
            return proj.getOwner().getUUID();
        }
        if (e instanceof TraceableEntity trace && trace.getOwner() != null) {
            return trace.getOwner().getUUID();
        }
        if (e instanceof OwnableEntity own && own.getOwnerUUID() != null) {
            return own.getOwnerUUID();
        }
        if (e instanceof PartEntity<?> part && part.getParent() != null) {
            return part.getParent().getUUID();
        }
        return null;
    }

    @Nullable
    public static UUID resolveOwnerOrParentPrisoner(@Nullable Entity e) {
        if (e == null || !hasActivePrisons) {
            return null;
        }
        if (e instanceof Projectile proj && proj.getOwner() != null) {
            UUID m = matchPrisonerUuid(proj.getOwner().getUUID());
            if (m != null) return m;
        }
        if (e instanceof TraceableEntity trace && trace.getOwner() != null) {
            UUID m = matchPrisonerUuid(trace.getOwner().getUUID());
            if (m != null) return m;
        }
        if (e instanceof OwnableEntity own && own.getOwnerUUID() != null) {
            UUID m = matchPrisonerUuid(own.getOwnerUUID());
            if (m != null) return m;
        }
        if (e instanceof PartEntity<?> part && part.getParent() != null) {
            UUID m = matchPrisonerUuid(part.getParent().getUUID());
            if (m != null) return m;
        }
        if (e.getVehicle() != null) {
            UUID m = matchPrisonerUuid(e.getVehicle().getUUID());
            if (m != null) return m;
        }
        Class<?> cls = e.getClass();
        if (!cls.getName().startsWith("net.minecraft.")) {
            OwnerExtractor extractor = OWNER_EXTRACTOR_CACHE.computeIfAbsent(cls, VoidPrisonManager::buildOwnerExtractor);
            UUID reflected = extractor.extractUuid(e);
            if (reflected != null) {
                return matchPrisonerUuid(reflected);
            }
        }
        return null;
    }

    @Nullable
    public static UUID resolvePrisonerForEntity(@Nullable Entity e) {
        if (e == null || !hasActivePrisons) {
            return null;
        }
        if (ACTIVE_PRISONS.containsKey(e.getUUID())) {
            return e.getUUID();
        }
        UUID bound = BOUND_SUB_ENTITIES.get(e.getUUID());
        if (bound != null && ACTIVE_PRISONS.containsKey(bound)) {
            return bound;
        }
        return resolveOwnerOrParentPrisoner(e);
    }

    private static OwnerExtractor buildOwnerExtractor(Class<?> cls) {
        List<Method> getterMethods = new ArrayList<>();
        List<Field> ownerFields = new ArrayList<>();
        Class<?> cur = cls;
        while (cur != null && cur != Entity.class && cur != Object.class) {
            if (!cur.getName().startsWith("net.minecraft.")) {
                try {
                    for (Method m : cur.getDeclaredMethods()) {
                        if (Modifier.isStatic(m.getModifiers()) || m.getParameterCount() != 0) {
                            continue;
                        }
                        String name = m.getName().toLowerCase(Locale.ROOT);
                        if (!isOwnerLikeName(name)) {
                            continue;
                        }
                        Class<?> rt = m.getReturnType();
                        if (Entity.class.isAssignableFrom(rt) || UUID.class.equals(rt) || Optional.class.equals(rt)) {
                            if (m.trySetAccessible()) {
                                getterMethods.add(m);
                            }
                        }
                    }
                    for (Field f : cur.getDeclaredFields()) {
                        if (Modifier.isStatic(f.getModifiers())) {
                            continue;
                        }
                        String name = f.getName().toLowerCase(Locale.ROOT);
                        if (!isOwnerLikeName(name)) {
                            continue;
                        }
                        Class<?> ft = f.getType();
                        if (Entity.class.isAssignableFrom(ft) || UUID.class.equals(ft) || Optional.class.equals(ft)) {
                            if (f.trySetAccessible()) {
                                ownerFields.add(f);
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            cur = cur.getSuperclass();
        }
        if (getterMethods.isEmpty() && ownerFields.isEmpty()) {
            return NO_OP_EXTRACTOR;
        }
        return entity -> {
            for (Method m : getterMethods) {
                try {
                    UUID uid = unwrapUuidValue(m.invoke(entity));
                    if (uid != null && !uid.equals(entity.getUUID())) {
                        return uid;
                    }
                } catch (Throwable ignored) {
                }
            }
            for (Field f : ownerFields) {
                try {
                    UUID uid = unwrapUuidValue(f.get(entity));
                    if (uid != null && !uid.equals(entity.getUUID())) {
                        return uid;
                    }
                } catch (Throwable ignored) {
                }
            }
            return null;
        };
    }

    private static boolean isOwnerLikeName(String lowerName) {
        if (lowerName.contains("target") || lowerName.contains("victim") || lowerName.contains("prey")
                || lowerName.contains("attack") || lowerName.contains("lasthurt")
                || lowerName.contains("killcredit") || lowerName.contains("vehicle")
                || lowerName.contains("passenger")) {
            return false;
        }
        return lowerName.contains("owner")
                || lowerName.contains("parent")
                || lowerName.contains("host")
                || lowerName.contains("body")
                || lowerName.contains("caster")
                || lowerName.contains("shooter")
                || lowerName.contains("master")
                || lowerName.contains("summoner")
                || lowerName.contains("creator")
                || lowerName.contains("whisperer")
                || lowerName.contains("origin")
                || lowerName.contains("source")
                || lowerName.contains("thrower")
                || lowerName.contains("mob")
                || lowerName.contains("head");
    }

    @Nullable
    private static UUID unwrapUuidValue(@Nullable Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof UUID uid) {
            return uid;
        }
        if (val instanceof Entity ent) {
            return ent.getUUID();
        }
        if (val instanceof Optional<?> opt && opt.isPresent()) {
            Object inner = opt.get();
            if (inner instanceof UUID uid) {
                return uid;
            }
            if (inner instanceof Entity ent) {
                return ent.getUUID();
            }
        }
        return null;
    }

    private static void notifyBlockedEscape(Entity target, PrisonRecord rec, double hitX, double hitY, double hitZ) {
        long now = System.currentTimeMillis();
        Long prev = LAST_IMPACT_NOTIFY_MS.get(rec.prisonerUuid());
        if (prev != null && (now - prev) < 300L) {
            return;
        }
        LAST_IMPACT_NOTIFY_MS.put(rec.prisonerUuid(), now);

        MinecraftServer server = target.getServer();
        ServerLevel sl = findLevelById(server, rec.dimension());
        if (sl == null && target.level() instanceof ServerLevel tsl) {
            sl = tsl;
        }
        if (sl != null) {
            // Snap impact coordinate onto the exact nearest square face of the Void Cube!
            double lx = hitX - rec.cx();
            double ly = hitY - (rec.cy() + rec.radius());
            double lz = hitZ - rec.cz();
            double hs = rec.radius();
            double ax = Math.abs(lx), ay = Math.abs(ly), az = Math.abs(lz);
            double surfX, surfY, surfZ;
            if (ax >= ay && ax >= az) {
                surfX = rec.cx() + (lx >= 0 ? hs : -hs);
                surfY = rec.cy() + hs + Mth.clamp(ly, -hs, hs);
                surfZ = rec.cz() + Mth.clamp(lz, -hs, hs);
            } else if (az >= ay) {
                surfX = rec.cx() + Mth.clamp(lx, -hs, hs);
                surfY = rec.cy() + hs + Mth.clamp(ly, -hs, hs);
                surfZ = rec.cz() + (lz >= 0 ? hs : -hs);
            } else {
                surfX = rec.cx() + Mth.clamp(lx, -hs, hs);
                surfY = rec.cy() + hs + (ly >= 0 ? hs : -hs);
                surfZ = rec.cz() + Mth.clamp(lz, -hs, hs);
            }
            BlockPos bp = BlockPos.containing(surfX, surfY, surfZ);
            sl.playSound(null, bp, SoundEvents.RESPAWN_ANCHOR_DEPLETE.get(), SoundSource.PLAYERS, 0.75f, 1.55f);
            AuthorCalligraphyManager.broadcastNearby(sl, new Vec3(rec.cx(), rec.cy() + rec.height() * 0.5, rec.cz()),
                    new AuthorCalligraphyVfxPacket(
                            AuthorCalligraphyVfxPacket.PHASE_IMPRISON_IMPACT,
                            AuthorCalligraphySpell.IMPRISON.ordinal(),
                            rec.casterUuid(),
                            target.getId(),
                            surfX, surfY, surfZ,
                            (float) rec.radius(), (float) rec.height(), 0f,
                            18,
                            rec.seed(),
                            rec.prisonerUuid().toString()
                    ));
        }
        if (target instanceof ServerPlayer sp && !(sp instanceof FakePlayer)
                && com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(sp)) {
            sp.displayClientMessage(Component.literal("✦ 虚空屏障封锁了一切空间移动与传送，无法逃脱！")
                    .withStyle(ChatFormatting.AQUA), true);
        }
    }

    private static void broadcastPrisonSync(ServerLevel sl, PrisonRecord rec, int entityId, int activeFlag) {
        AuthorCalligraphyVfxPacket pkt = new AuthorCalligraphyVfxPacket(
                AuthorCalligraphyVfxPacket.PHASE_IMPRISON_SYNC,
                AuthorCalligraphySpell.IMPRISON.ordinal(),
                rec.casterUuid(),
                entityId,
                rec.cx(), rec.cy(), rec.cz(),
                (float) rec.radius(), (float) rec.height(), 0f,
                activeFlag,
                rec.seed(),
                rec.prisonerUuid().toString()
        );
        for (ServerPlayer sp : sl.players()) {
            if (!(sp instanceof FakePlayer)) {
                ModNetwork.sendToPlayer(sp, pkt);
            }
        }
    }

    @Nullable
    private static Entity findPrisonEntity(@Nullable MinecraftServer server, PrisonRecord rec) {
        if (server == null) {
            return null;
        }
        ServerPlayer sp = server.getPlayerList().getPlayer(rec.prisonerUuid());
        if (sp != null) {
            return sp;
        }
        ServerLevel sl = findLevelById(server, rec.dimension());
        if (sl != null) {
            Entity e = sl.getEntity(rec.prisonerUuid());
            if (e != null) {
                return e;
            }
        }
        for (ServerLevel other : server.getAllLevels()) {
            Entity e = other.getEntity(rec.prisonerUuid());
            if (e != null) {
                return e;
            }
        }
        var ref = PRISONER_REFS.get(rec.prisonerUuid());
        if (ref != null) {
            LivingEntity cached = ref.get();
            if (cached != null) {
                return cached;
            }
        }
        return null;
    }

    @Nullable
    private static ServerLevel findLevelById(@Nullable MinecraftServer server, ResourceLocation dimId) {
        if (server == null || dimId == null) {
            return null;
        }
        for (ServerLevel sl : server.getAllLevels()) {
            if (sl.dimension().location().equals(dimId)) {
                return sl;
            }
        }
        return null;
    }
}
