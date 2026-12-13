package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles Entity & Rules Concepts (#10-#13, #15 + mobile weather/climate/HUD debuffs):
 * #10 Physical Scale scaling (dimensions, eyeHeight, step height, speed/knockback modifiers)
 * #11 Hostility severing (pacify forever) & Hatred Magnet (force mob/boss infighting)
 * #12 Mobile Living Respawn Anchor (sever Bed spawn + bind respawn to moving animal/mob)
 * #13 Sound & Sculk Vibration stealth (cancel VanillaGameEvent + step sound + voice/sound traps)
 * #15 Personal keepInventory & Force Drop all equipped gear on kill
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class EntityConceptRulesHandler {

    public static final String BIO_SCALE = "bio:scale";
    public static final String BIO_HEAVY_GRAVITY = "bio:heavy_gravity";
    public static final String BIO_HOSTILITY = "bio:hostility";
    public static final String BIO_HATRED_MAGNET = "bio:hatred_magnet";
    public static final String BIO_SILENT_FOOTSTEPS = "bio:silent_footsteps";
    public static final String BIO_VOICE = "bio:voice";
    public static final String BIO_CLIMATE_NETHER = "bio:climate_nether";
    public static final String BIO_CLIMATE_COLD = "bio:climate_cold";
    public static final String BIO_TRANSPARENT_BODY = "bio:transparent_body";
    public static final String BIO_EXPLOSIVE_BODY = "bio:explosive_body";
    public static final String BIO_FORCE_DROP = "rule:force_drop";
    public static final String BIO_KEEP_INVENTORY = "rule:keep_inventory";
    public static final String KEY_SEVERED_ATTACK = "concept:severed_attack";
    public static final String KEY_SEVERED_DEFENSE = "concept:severed_defense";
    public static final String KEY_SEVERED_INVULN = "concept:severed_invuln";
    public static final String BIO_CONCEPT_ATTACK_SURGE = "bio:concept_attack_surge";
    public static final String BIO_CONCEPT_DEFENSE_AEGIS = "bio:concept_defense_aegis";
    public static final String BIO_CONCEPT_INVULN_FRAME = "bio:concept_invuln_frame";

    public static final float MIN_SCALE = 0.20f;
    public static final float MAX_SCALE = 5.0f;
    public static final float HUMAN_BASE_HEIGHT = 1.80f;

    private static final UUID SCALE_STEP_UUID = UUID.fromString("92f01c2a-51c2-437b-a3e8-19f8c2a00101");
    private static final UUID SCALE_SPEED_UUID = UUID.fromString("92f01c2a-51c2-437b-a3e8-19f8c2a00102");
    private static final UUID SCALE_KB_UUID = UUID.fromString("92f01c2a-51c2-437b-a3e8-19f8c2a00103");
    private static final UUID SCALE_ENTITY_REACH_UUID = UUID.fromString("92f01c2a-51c2-437b-a3e8-19f8c2a00104");
    private static final UUID SCALE_BLOCK_REACH_UUID = UUID.fromString("92f01c2a-51c2-437b-a3e8-19f8c2a00105");

    static final String TAG_KEPT_INV_TEMP = "abovethememe:kept_inv_snapshot";
    private static final String TAG_KEPT_XP_LEVEL = "abovethememe:kept_xp_level";
    private static final String TAG_KEPT_XP_PROG = "abovethememe:kept_xp_prog";
    private static final String TAG_KEPT_XP_TOTAL = "abovethememe:kept_xp_total";
    private static final String TAG_GRAFTED_SOUND_ATK_CD = "abovethememe:grafted_sound_atk_cd";

    private static final ThreadLocal<Boolean> PLAYING_GRAFTED_SOUND = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final Map<Class<?>, Method> AMBIENT_SOUND_METHOD_CACHE = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Boolean> AMBIENT_SOUND_MISSING_CACHE = new ConcurrentHashMap<>();

    private static final Map<String, String> SIGNATURE_SOUND_OVERRIDES = Map.ofEntries(
            Map.entry("ender_dragon", "minecraft:entity.ender_dragon.growl"),
            Map.entry("warden", "minecraft:entity.warden.roar"),
            Map.entry("ghast", "minecraft:entity.ghast.scream"),
            Map.entry("creeper", "minecraft:entity.creeper.primed"),
            Map.entry("iron_golem", "minecraft:entity.iron_golem.hurt"),
            Map.entry("enderman", "minecraft:entity.enderman.scream"),
            Map.entry("slime", "minecraft:entity.slime.squish"),
            Map.entry("magma_cube", "minecraft:entity.magma_cube.squish"),
            Map.entry("snow_golem", "minecraft:entity.snow_golem.hurt"),
            Map.entry("allay", "minecraft:entity.allay.ambient_without_item"),
            Map.entry("ravager", "minecraft:entity.ravager.roar"),
            Map.entry("wither", "minecraft:entity.wither.ambient"),
            Map.entry("guardian", "minecraft:entity.guardian.ambient"),
            Map.entry("elder_guardian", "minecraft:entity.elder_guardian.curse"),
            Map.entry("shulker", "minecraft:entity.shulker.ambient"),
            Map.entry("phantom", "minecraft:entity.phantom.ambient"),
            Map.entry("bee", "minecraft:entity.bee.loop"),
            Map.entry("wolf", "minecraft:entity.wolf.ambient"),
            Map.entry("cat", "minecraft:entity.cat.ambient"),
            Map.entry("cow", "minecraft:entity.cow.ambient"),
            Map.entry("pig", "minecraft:entity.pig.ambient"),
            Map.entry("sheep", "minecraft:entity.sheep.ambient"),
            Map.entry("chicken", "minecraft:entity.chicken.ambient"),
            Map.entry("horse", "minecraft:entity.horse.ambient"),
            Map.entry("donkey", "minecraft:entity.donkey.ambient"),
            Map.entry("mule", "minecraft:entity.mule.ambient"),
            Map.entry("villager", "minecraft:entity.villager.ambient"),
            Map.entry("wandering_trader", "minecraft:entity.wandering_trader.ambient"),
            Map.entry("blaze", "minecraft:entity.blaze.ambient"),
            Map.entry("zombie", "minecraft:entity.zombie.ambient"),
            Map.entry("skeleton", "minecraft:entity.skeleton.ambient"),
            Map.entry("spider", "minecraft:entity.spider.ambient"),
            Map.entry("cave_spider", "minecraft:entity.spider.ambient"),
            Map.entry("witch", "minecraft:entity.witch.ambient"),
            Map.entry("fox", "minecraft:entity.fox.ambient"),
            Map.entry("goat", "minecraft:entity.goat.ambient"),
            Map.entry("frog", "minecraft:entity.frog.ambient"),
            Map.entry("axolotl", "minecraft:entity.axolotl.idle_air"),
            Map.entry("piglin", "minecraft:entity.piglin.ambient"),
            Map.entry("piglin_brute", "minecraft:entity.piglin_brute.ambient"),
            Map.entry("zombified_piglin", "minecraft:entity.zombified_piglin.ambient"),
            Map.entry("hoglin", "minecraft:entity.hoglin.ambient"),
            Map.entry("zoglin", "minecraft:entity.zoglin.ambient"),
            Map.entry("pillager", "minecraft:entity.pillager.ambient"),
            Map.entry("evoker", "minecraft:entity.evoker.ambient"),
            Map.entry("vindicator", "minecraft:entity.vindicator.ambient"),
            Map.entry("dolphin", "minecraft:entity.dolphin.ambient"),
            Map.entry("parrot", "minecraft:entity.parrot.ambient"),
            Map.entry("panda", "minecraft:entity.panda.ambient"),
            Map.entry("polar_bear", "minecraft:entity.polar_bear.ambient"),
            Map.entry("llama", "minecraft:entity.llama.ambient"),
            Map.entry("trader_llama", "minecraft:entity.llama.ambient"),
            Map.entry("camel", "minecraft:entity.camel.ambient"),
            Map.entry("sniffer", "minecraft:entity.sniffer.idle"),
            Map.entry("rabbit", "minecraft:entity.rabbit.ambient"),
            Map.entry("squid", "minecraft:entity.squid.ambient"),
            Map.entry("glow_squid", "minecraft:entity.glow_squid.ambient"),
            Map.entry("bat", "minecraft:entity.bat.ambient")
    );
    private static final String TAG_HAS_KEPT_INV = "abovethememe:has_kept_inv";
    public static final String TAG_KEPT_INV_HAS_KNIFE = "abovethememe:kept_inv_has_knife";
    private static final java.util.Set<UUID> SKIP_LIVING_ANCHOR_ONCE = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static void markSkipLivingAnchorOnce(UUID playerId) {
        if (playerId != null) {
            SKIP_LIVING_ANCHOR_ONCE.add(playerId);
        }
    }

    public static void clearSkipLivingAnchorOnce(UUID playerId) {
        if (playerId != null) {
            SKIP_LIVING_ANCHOR_ONCE.remove(playerId);
        }
    }

    private EntityConceptRulesHandler() {
    }

    // ==================== #10 SCALE ====================

    public static float computeScaleFactorForHeight(float targetHeight, float targetBaseHeight) {
        if (!Float.isFinite(targetHeight) || targetHeight <= 0.0f) {
            return 1.0f;
        }
        float base = Float.isFinite(targetBaseHeight) && targetBaseHeight > 0.25f ? targetBaseHeight : 0.25f;
        return Mth.clamp(targetHeight / base, MIN_SCALE, MAX_SCALE);
    }

    public static float computeRemainingScaleForHeight(float currentHeight, float currentScale) {
        float safeCur = Float.isFinite(currentScale) && currentScale > 0.0f ? currentScale : 1.0f;
        float ratio = currentHeight <= 0.90f ? 0.55f : 0.42f;
        return Mth.clamp(safeCur * ratio, MIN_SCALE, 0.58f);
    }

    public static float computeRealEntityHeight(LivingEntity entity) {
        boolean isDisguised = SeveredCapabilityProvider.get(entity)
                .map(c -> !c.getBorrowedDisguiseEntityId().isEmpty())
                .orElse(false);
        boolean useStandingDef = entity instanceof Player
                || entity.getPose() != net.minecraft.world.entity.Pose.STANDING
                || LivingLiquefactionHandler.isActivelyLiquefied(entity)
                || isDisguised;
        if (useStandingDef) {
            float curScale = SeveredCapabilityProvider.get(entity)
                    .map(ISeveredCapability::getCustomScaleFactor).orElse(1.0f);
            float safeScale = Float.isFinite(curScale) && curScale > 0.0f ? Mth.clamp(curScale, MIN_SCALE, MAX_SCALE) : 1.0f;
            float base = entity instanceof Player ? HUMAN_BASE_HEIGHT : entity.getType().getDimensions().height();
            float safeBase = Float.isFinite(base) && base > 0.1f ? base : HUMAN_BASE_HEIGHT;
            return Math.max(0.25f, safeBase * safeScale);
        }
        float live = entity.getBbHeight();
        if (Float.isFinite(live) && live > 0.1f) {
            return live;
        }
        float defH = entity.getType().getDimensions().height();
        return Float.isFinite(defH) && defH > 0.1f ? defH : HUMAN_BASE_HEIGHT;
    }

    public static float getUnscaledHeight(LivingEntity target) {
        if (target instanceof Player) {
            return HUMAN_BASE_HEIGHT;
        }
        boolean isDisguised = SeveredCapabilityProvider.get(target)
                .map(c -> !c.getBorrowedDisguiseEntityId().isEmpty())
                .orElse(false);
        if (target.getPose() != net.minecraft.world.entity.Pose.STANDING
                || LivingLiquefactionHandler.isActivelyLiquefied(target)
                || isDisguised) {
            float defH = target.getType().getDimensions().height();
            return Float.isFinite(defH) && defH > 0.1f ? Math.max(0.25f, defH) : HUMAN_BASE_HEIGHT;
        }
        float live = target.getBbHeight();
        if (!Float.isFinite(live) || live <= 0.1f) {
            float defH = target.getType().getDimensions().height();
            live = Float.isFinite(defH) && defH > 0.1f ? defH : HUMAN_BASE_HEIGHT;
        }
        float cur = SeveredCapabilityProvider.get(target).map(ISeveredCapability::getCustomScaleFactor).orElse(1.0f);
        if (Float.isFinite(cur) && cur > 0.05f && Math.abs(cur - 1.0f) > 0.01f) {
            return Math.max(0.25f, live / cur);
        }
        return Math.max(0.25f, live);
    }

    public static float computeSeveredScalePayload(LivingEntity source) {
        return computeScaleFactorForHeight(computeRealEntityHeight(source), HUMAN_BASE_HEIGHT);
    }

    public static float computeSourceRemainingScale(LivingEntity source) {
        float h = computeRealEntityHeight(source);
        return h <= 1.15f ? 1.55f : 0.48f;
    }

    public static void applyCustomScale(LivingEntity target, float scale) {
        final float clamped = Float.isFinite(scale) && scale > 0.0f ? Mth.clamp(scale, MIN_SCALE, MAX_SCALE) : 1.0f;
        SeveredCapabilityProvider.get(target).ifPresent(cap -> {
            float targetScale = clamped;
            float prev = cap.getCustomScaleFactor();
            float baseH = getUnscaledHeight(target);
            boolean ceilingCapped = false;
            if (targetScale > prev && !cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_PHASE)) {
                float newH = Math.min(12.0f, baseH * targetScale);
                float halfW = Math.min(4.8f, Math.max(0.25f, target.getType().getDimensions().width() * targetScale * 0.45f));
                double[][] offsets = halfW > 0.45f
                        ? new double[][]{{0, 0}, {-halfW, -halfW}, {-halfW, halfW}, {halfW, -halfW}, {halfW, halfW}}
                        : new double[][]{{0, 0}};
                int minCheckY = Math.max(target.getBlockY() + 1, Mth.floor(target.getY() + baseH * prev + 0.05));
                int maxCheckY = Mth.floor(target.getY() + newH - 0.05);
                outerCeiling:
                for (int y = minCheckY; y <= maxCheckY; y++) {
                    for (double[] off : offsets) {
                        BlockPos checkPos = BlockPos.containing(target.getX() + off[0], y + 0.1, target.getZ() + off[1]);
                        if (target.level().isLoaded(checkPos)
                                && !target.level().getBlockState(checkPos).getCollisionShape(target.level(), checkPos).isEmpty()) {
                            float availH = (float) (y - target.getY());
                            float capped = Math.max(prev, Mth.clamp(availH / Math.max(0.25f, baseH), MIN_SCALE, targetScale));
                            if (capped < targetScale - 0.02f) {
                                ceilingCapped = true;
                            }
                            targetScale = capped;
                            break outerCeiling;
                        }
                    }
                }
            }
            cap.setCustomScaleFactor(targetScale);
            refreshScaleAttributes(target, targetScale);
            target.refreshDimensions();
            ConceptKnifeDispatcher.syncAndPersist(target, cap);
            if (target instanceof ServerPlayer sp) {
                if (ceilingCapped) {
                    ConceptSight.tell(sp, Component.literal(String.format(Locale.ROOT,
                            "✦ 头顶方块阻挡，体型暂缩放至 ×%.2f（到空旷处重新使用可完全放大）", targetScale))
                            .withStyle(ChatFormatting.YELLOW), true);
                } else {
                    ConceptSight.tell(sp, Component.literal(String.format(Locale.ROOT,
                            "✦ 体型法则生效：当前倍率 ×%.2f（身高约 %.2fm）", targetScale, target.getBbHeight()))
                            .withStyle(ChatFormatting.AQUA), true);
                }
            }
        });
    }

    public static void refreshScaleAttributes(LivingEntity target, float scale) {
        AttributeInstance step = target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT);
        if (step != null) {
            Port.removeModifier(step, SCALE_STEP_UUID);
            if (scale > 1.05f) {
                step.addTransientModifier(Port.modifier(
                        SCALE_STEP_UUID, "Concept Scale Step",
                        Math.min(2.5, (scale - 1.0f) * 0.65), AttributeModifier.Operation.ADD_VALUE));
            }
        }
        AttributeInstance spd = target.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spd != null) {
            Port.removeModifier(spd, SCALE_SPEED_UUID);
            if (Math.abs(scale - 1.0f) > 0.05f) {
                double mult = scale > 1.0f ? Math.min(0.45, (scale - 1.0f) * 0.15) : -0.15;
                spd.addTransientModifier(Port.modifier(
                        SCALE_SPEED_UUID, "Concept Scale Speed", mult, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
        AttributeInstance kb = target.getAttribute(Attributes.ATTACK_KNOCKBACK);
        if (kb != null) {
            Port.removeModifier(kb, SCALE_KB_UUID);
            if (scale > 1.05f) {
                kb.addTransientModifier(Port.modifier(
                        SCALE_KB_UUID, "Concept Scale Knockback",
                        Math.min(3.5, (scale - 1.0f) * 1.1), AttributeModifier.Operation.ADD_VALUE));
            }
        }
        AttributeInstance entReach = target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE);
        if (entReach != null) {
            Port.removeModifier(entReach, SCALE_ENTITY_REACH_UUID);
            if (scale > 1.15f) {
                entReach.addTransientModifier(Port.modifier(
                        SCALE_ENTITY_REACH_UUID, "Concept Scale Entity Reach",
                        Math.min(4.5, (scale - 1.0) * 1.1), AttributeModifier.Operation.ADD_VALUE));
            }
        }
        AttributeInstance blkReach = target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.BLOCK_INTERACTION_RANGE);
        if (blkReach != null) {
            Port.removeModifier(blkReach, SCALE_BLOCK_REACH_UUID);
            if (scale > 1.15f) {
                blkReach.addTransientModifier(Port.modifier(
                        SCALE_BLOCK_REACH_UUID, "Concept Scale Block Reach",
                        Math.min(4.5, (scale - 1.0) * 1.1), AttributeModifier.Operation.ADD_VALUE));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEntitySize(EntityEvent.Size event) {
        if (!(event.getEntity() instanceof LivingEntity living) || living.level() == null) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
        if (cap == null || LivingLiquefactionHandler.isActivelyLiquefied(cap)) {
            return;
        }
        float s = cap.getCustomScaleFactor();
        if (Math.abs(s - 1.0f) <= 0.01f) {
            return;
        }
        EntityDimensions cur = event.getNewSize();
        float nw = Mth.clamp(cur.width() * s, 0.15f, 10.0f);
        float nh = Mth.clamp(cur.height() * s, 0.20f, 12.0f);
        event.setNewSize(EntityDimensions.scalable(nw, nh));
        event.setNewSize(event.getNewSize().withEyeHeight(Mth.clamp(event.getNewSize().eyeHeight() * s, 0.15f, nh * 0.92f)));
    }

    // ==================== #11 HOSTILITY & HATRED MAGNET ====================

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof LivingEntity living)) {
            return;
        }
        SeveredCapabilityProvider.get(living).ifPresent(cap -> {
            float s = cap.getCustomScaleFactor();
            if (Math.abs(s - 1.0f) > 0.01f) {
                refreshScaleAttributes(living, s);
                living.refreshDimensions();
            }
        });
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity mob = event.getEntity();
        if (mob.level().isClientSide) {
            return;
        }
        if (NativeMobMechanicEngine.hasSeveredBio(mob, BIO_HOSTILITY)) {
            event.setCanceled(true);
            if (mob instanceof Mob m) {
                m.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
                m.getBrain().eraseMemory(MemoryModuleType.ANGRY_AT);
            }
        }
    }

    public static void pacifyEntityPermanently(Mob mob) {
        mob.setTarget(null);
        mob.setLastHurtByMob(null);
        mob.getNavigation().stop();
        mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        mob.getBrain().eraseMemory(MemoryModuleType.ANGRY_AT);
        if (mob instanceof NeutralMob neutral) {
            neutral.stopBeingAngry();
        }
    }

    // ==================== #12 MOBILE LIVING RESPAWN ANCHOR ====================

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerSetSpawn(PlayerSetSpawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || event.getNewSpawn() == null) {
            return;
        }
        ServerLevel sl = sp.serverLevel();
        BlockPos pos = event.getNewSpawn();
        if (BlockMechanicManager.hasFlag(sl, pos, BlockMechanicManager.BLOCK_RESPAWN_ANCHOR)) {
            event.setCanceled(true);
            if (ConceptSight.canSee(sp)) {
                sp.displayClientMessage(Component.literal("✦ 该方块的重生锚定法则已被切除，无法设置重生点！")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerRespawnToLivingAnchor(PlayerEvent.PlayerRespawnEvent event) {
        if (event.isEndConquered() || !(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        if (SKIP_LIVING_ANCHOR_ONCE.remove(sp.getUUID())) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(sp).orElse(null);
        if (cap == null || cap.getRespawnAnchorEntityUuid() == null) {
            return;
        }
        MinecraftServer server = sp.getServer();
        if (server == null) {
            return;
        }
        UUID anchorUuid = cap.getRespawnAnchorEntityUuid();
        Entity liveAnchor = null;
        ServerLevel destLevel = null;
        ServerPlayer playerAnchor = server.getPlayerList().getPlayer(anchorUuid);
        if (playerAnchor != null && playerAnchor.isAlive()) {
            liveAnchor = playerAnchor;
            destLevel = playerAnchor.serverLevel();
        } else {
            for (ServerLevel lvl : server.getAllLevels()) {
                Entity candidate = lvl.getEntity(anchorUuid);
                if (candidate != null && candidate.isAlive()) {
                    liveAnchor = candidate;
                    destLevel = lvl;
                    break;
                }
            }
        }
        double tx;
        double ty;
        double tz;
        if (liveAnchor != null && destLevel != null) {
            tx = liveAnchor.getX();
            ty = liveAnchor.getY() + 0.15;
            tz = liveAnchor.getZ();
            if (ty < destLevel.getMinBuildHeight() + 1) {
                clearDeadLivingAnchor(sp, cap, "✦ 绑定的活体灵魂重生锚坠入虚空，重生锚点已自动解除。");
                return;
            }
            BlockPos footPos = findSafeLandingSpot(destLevel, BlockPos.containing(tx, ty, tz));
            if (footPos != null) {
                tx = footPos.getX() + 0.5;
                ty = footPos.getY() + 0.1;
                tz = footPos.getZ() + 0.5;
            }
            cap.setRespawnAnchorDim(destLevel.dimension().location().toString());
            cap.setRespawnAnchorLastPos(tx, ty, tz);
            SeveredCapabilityProvider.syncToPersistentData(sp, cap);
        } else {
            ResourceLocation rl = ResourceLocation.tryParse(cap.getRespawnAnchorDim());
            destLevel = rl != null ? server.getLevel(ResourceKey.create(Registries.DIMENSION, rl)) : sp.serverLevel();
            if (destLevel == null) {
                destLevel = sp.serverLevel();
            }
            tx = cap.getRespawnAnchorLastX();
            ty = cap.getRespawnAnchorLastY();
            tz = cap.getRespawnAnchorLastZ();
            BlockPos lastBlock = BlockPos.containing(tx, ty, tz);
            if ((destLevel.isPositionEntityTicking(lastBlock) && destLevel.getEntity(anchorUuid) == null)
                    || ty < destLevel.getMinBuildHeight() + 1) {
                clearDeadLivingAnchor(sp, cap, "✦ 绑定的活体灵魂重生锚已消逝，重生锚点已自动解除。");
                return;
            }
            if (destLevel.isLoaded(lastBlock)) {
                BlockPos safe = findSafeLandingSpot(destLevel, lastBlock);
                if (safe != null) {
                    tx = safe.getX() + 0.5;
                    ty = safe.getY() + 0.1;
                    tz = safe.getZ() + 0.5;
                }
            }
        }
        com.abovethememe.network.ModNetwork.safeTeleport(sp, destLevel, tx, ty, tz, sp.getYRot(), sp.getXRot());
        sp.fallDistance = 0.0f;
        destLevel.sendParticles(ParticleTypes.PORTAL, tx, ty + 0.8, tz, 25, 0.4, 0.5, 0.4, 0.1);
        destLevel.playSound(null, BlockPos.containing(tx, ty, tz), SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.PLAYERS, 1.0f, 1.25f);
        ConceptSight.tell(sp, Component.literal("✦ 你已跟随「绑定生物重生锚」在活体锚点身边苏醒！")
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    @Nullable
    private static BlockPos findSafeLandingSpot(ServerLevel level, BlockPos base) {
        if (level.getBlockState(base).getCollisionShape(level, base).isEmpty()
                && level.getBlockState(base.above()).getCollisionShape(level, base.above()).isEmpty()) {
            return null;
        }
        for (var dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos side = base.relative(dir);
            if (level.getBlockState(side).getCollisionShape(level, side).isEmpty()
                    && level.getBlockState(side.above()).getCollisionShape(level, side.above()).isEmpty()) {
                return side;
            }
        }
        BlockPos above1 = base.above();
        BlockPos above2 = base.above(2);
        if (level.getBlockState(above1).getCollisionShape(level, above1).isEmpty()
                && level.getBlockState(above2).getCollisionShape(level, above2).isEmpty()) {
            return above1;
        }
        return null;
    }

    private static void clearDeadLivingAnchor(ServerPlayer sp, ISeveredCapability cap, String msg) {
        cap.setRespawnAnchorEntityUuid(null);
        cap.setRespawnAnchorDim("");
        ConceptKnifeDispatcher.syncAndPersist(sp, cap);
        ConceptSight.tell(sp, Component.literal(msg).withStyle(ChatFormatting.YELLOW), true);
    }

    // ==================== #13 SOUND & SCULK STEALTH ====================

    public static boolean isSilentFootstepsActive(@Nullable Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
        return (cap != null && cap.hasSeveredKey("bio:" + BIO_SILENT_FOOTSTEPS))
                || NativeMobMechanicEngine.hasBioPassiveOrGrafted(living, cap, BIO_SILENT_FOOTSTEPS);
    }

    public static String resolveEntitySignatureSound(LivingEntity target) {
        if (target == null) {
            return "";
        }
        if (target instanceof Player) {
            return "minecraft:entity.player.hurt";
        }
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        String ns = id != null ? id.getNamespace() : "minecraft";
        String path = id != null ? id.getPath() : "";

        // Iconic signature sounds (e.g. Creeper hiss, Warden roar, Ender Dragon growl)
        if ("minecraft".equals(ns) || !path.isEmpty()) {
            String directOverride = SIGNATURE_SOUND_OVERRIDES.get(path);
            if ("minecraft".equals(ns) && directOverride != null
                    && ("creeper".equals(path) || "ender_dragon".equals(path) || "warden".equals(path)
                    || "ghast".equals(path) || "iron_golem".equals(path) || "enderman".equals(path))) {
                return directOverride;
            }
        }

        // Dynamic reflection query for ANY vanilla or modded Mob#getAmbientSound()
        if (target instanceof Mob mob) {
            SoundEvent ambient = invokeMobAmbientSound(mob);
            if (ambient != null) {
                ResourceLocation sndKey = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getKey(ambient);
                if (sndKey != null) {
                    return sndKey.toString();
                }
            }
        }

        String tableMatch = SIGNATURE_SOUND_OVERRIDES.get(path);
        if (tableMatch != null && "minecraft".equals(ns)) {
            return tableMatch;
        }

        // Dynamic registry probe for modded/silent mobs
        if (!path.isEmpty()) {
            String[] suffixes = {"ambient", "idle", "roar", "scream", "chirp", "growl", "hurt", "death"};
            for (String suf : suffixes) {
                ResourceLocation candidate = ResourceLocation.tryBuild(ns, "entity." + path + "." + suf);
                if (candidate != null && net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.containsKey(candidate)) {
                    return candidate.toString();
                }
            }
            for (String suf : suffixes) {
                ResourceLocation candidate = ResourceLocation.tryBuild(ns, "entity." + path + "_" + suf);
                if (candidate != null && net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.containsKey(candidate)) {
                    return candidate.toString();
                }
            }
        }
        return tableMatch != null ? tableMatch : "";
    }

    @Nullable
    private static SoundEvent invokeMobAmbientSound(Mob mob) {
        Class<?> cls = mob.getClass();
        if (Boolean.TRUE.equals(AMBIENT_SOUND_MISSING_CACHE.get(cls))) {
            return null;
        }
        Method m = AMBIENT_SOUND_METHOD_CACHE.get(cls);
        if (m == null) {
            Class<?> cur = cls;
            while (cur != null && cur != LivingEntity.class && cur != Object.class) {
                try {
                    for (Method dm : cur.getDeclaredMethods()) {
                        String n = dm.getName();
                        if (("getAmbientSound".equals(n) || "m_7515_".equals(n)) && dm.getParameterCount() == 0) {
                            dm.setAccessible(true);
                            m = dm;
                            break;
                        }
                    }
                } catch (Throwable ignored) {
                }
                if (m != null) {
                    break;
                }
                cur = cur.getSuperclass();
            }
            if (m == null) {
                AMBIENT_SOUND_MISSING_CACHE.put(cls, Boolean.TRUE);
                return null;
            }
            AMBIENT_SOUND_METHOD_CACHE.put(cls, m);
        }
        try {
            Object res = m.invoke(mob);
            return res instanceof SoundEvent se ? se : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onVanillaGameEvent(VanillaGameEvent event) {
        var ge = event.getVanillaEvent();
        if ((ge == GameEvent.SHRIEK || ge == GameEvent.SCULK_SENSOR_TENDRILS_CLICKING)
                && event.getLevel() instanceof ServerLevel sl
                && BlockMechanicManager.hasFlag(sl, BlockPos.containing(event.getEventPosition()), BlockMechanicManager.BLOCK_SOUND_EMIT)) {
            event.setCanceled(true);
            return;
        }
        Entity src = event.getCause();
        if (src == null) {
            return;
        }
        if ((ge == GameEvent.STEP || ge == GameEvent.HIT_GROUND || ge == GameEvent.SWIM
                || ge == GameEvent.FLAP || ge == GameEvent.SPLASH
                || ge == GameEvent.EQUIP || ge == GameEvent.EAT || ge == GameEvent.SHEAR)
                && isSilentFootstepsActive(src)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onSoundBlockLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        Player p = event.getEntity();
        ItemStack held = p.getItemInHand(event.getHand());
        if (ConceptBladeAttachment.isConceptBlade(held) || held.getItem() instanceof JsonTraitPaperItem) {
            return;
        }
        BlockPos pos = event.getPos();
        if (BlockMechanicManager.hasFlag(sl, pos, BlockMechanicManager.BLOCK_SOUND_EMIT)
                && sl.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.NoteBlock) {
            event.setCanceled(true);
            if (p instanceof ServerPlayer sp && ConceptSight.canSee(sp)) {
                sp.displayClientMessage(Component.literal("✦ 该方块的发声概念已被静音切除。")
                        .withStyle(ChatFormatting.GRAY), true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onSoundBlockRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        Player p = event.getEntity();
        ItemStack held = p.getItemInHand(event.getHand());
        if (ConceptBladeAttachment.isConceptBlade(held) || held.getItem() instanceof JsonTraitPaperItem) {
            return;
        }
        BlockPos pos = event.getPos();
        if (BlockMechanicManager.hasFlag(sl, pos, BlockMechanicManager.BLOCK_SOUND_EMIT)
                && !(sl.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.JukeboxBlock)) {
            event.setCanceled(true);
            if (p instanceof ServerPlayer sp && ConceptSight.canSee(sp)) {
                sp.displayClientMessage(Component.literal("✦ 该方块的发声概念已被静音切除。")
                        .withStyle(ChatFormatting.GRAY), true);
            }
            return;
        }
        if (BlockMechanicManager.hasGraftFlag(sl, pos, BlockMechanicManager.GRAFT_SOUND_TRAP)) {
            playGraftedSoundAt(sl, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, BlockMechanicManager.getBlockSoundTrap(sl, pos));
        }
    }

    public static void playGraftedSoundAt(ServerLevel sl, double x, double y, double z, String soundId) {
        playGraftedSoundAt(sl, x, y, z, soundId, false);
    }

    public static void playGraftedSoundAt(ServerLevel sl, double x, double y, double z, String soundId, boolean preview) {
        ResourceLocation rl = ResourceLocation.tryParse(soundId);
        SoundEvent se = rl != null ? net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(rl) : null;
        if (se == null) {
            se = SoundEvents.NOTE_BLOCK_PLING.value();
        }
        float pitch = 0.92f + sl.random.nextFloat() * 0.16f;
        if (preview) {
            ConceptSight.sound(sl, x, y, z, se, SoundSource.NEUTRAL, 1.4f, pitch);
            ConceptSight.particles(sl, ParticleTypes.NOTE, x, y + 0.9, z, 6, 0.3, 0.2, 0.3, 0.5);
            return;
        }
        PLAYING_GRAFTED_SOUND.set(Boolean.TRUE);
        try {
            sl.playSound(null, x, y, z, se, SoundSource.NEUTRAL, 1.4f, pitch);
        } finally {
            PLAYING_GRAFTED_SOUND.set(Boolean.FALSE);
        }
        sl.sendParticles(ParticleTypes.NOTE, x, y + 0.9, z, 6, 0.3, 0.2, 0.3, 0.5);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlaySoundAtEntity(PlayLevelSoundEvent.AtEntity event) {
        if (Boolean.TRUE.equals(PLAYING_GRAFTED_SOUND.get())) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity living) || living.level().isClientSide) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
        if (cap == null || !cap.hasSeveredKey("bio:" + BIO_VOICE)) {
            return;
        }
        SoundSource src = event.getSource();
        if (src == SoundSource.NEUTRAL || src == SoundSource.HOSTILE || src == SoundSource.VOICE) {
            event.setCanceled(true);
            return;
        }
        if (src == SoundSource.PLAYERS && event.getSound() != null) {
            String p = event.getSound().unwrapKey().map(k -> k.location().getPath()).orElse("");
            if (p.contains("player.hurt") || p.contains("player.death") || p.contains("burp") || p.contains("eat")) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlaySoundAtPosition(PlayLevelSoundEvent.AtPosition event) {
        if (Boolean.TRUE.equals(PLAYING_GRAFTED_SOUND.get())) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel sl) || event.getSource() != SoundSource.PLAYERS || event.getSound() == null) {
            return;
        }
        String p = event.getSound().unwrapKey().map(k -> k.location().getPath()).orElse("");
        if (!p.contains("player.hurt") && !p.contains("player.death") && !p.contains("burp") && !p.contains("eat")) {
            return;
        }
        net.minecraft.world.phys.Vec3 pos = event.getPosition();
        for (ServerPlayer sp : sl.players()) {
            if (sp.distanceToSqr(pos) <= 2.25) {
                ISeveredCapability cap = SeveredCapabilityProvider.get(sp).orElse(null);
                if (cap != null && cap.hasSeveredKey("bio:" + BIO_VOICE)) {
                    event.setCanceled(true);
                    return;
                }
            }
        }
    }

    // ==================== #15 PERSONAL KEEP INVENTORY & FORCE DROP ====================

    public static boolean keepsInventoryOnDeath(Player player) {
        return player.getPersistentData().getBoolean(TAG_HAS_KEPT_INV);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerDeathSaveKeepInv(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide || event.isCanceled()) {
            return;
        }
        if (sp.isSpectator() || sp.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(sp).orElse(null);
        LivingEntity killer = event.getSource().getEntity() instanceof LivingEntity k ? k : null;
        if ((cap != null && cap.hasSeveredKey("rule:drop_lock"))
                || (killer != null && killer != sp && NativeMobMechanicEngine.hasBioPassiveOrGrafted(killer, BIO_FORCE_DROP))) {
            return;
        }
        if (!NativeMobMechanicEngine.hasBioPassiveOrGrafted(sp, BIO_KEEP_INVENTORY)) {
            return;
        }
        CompoundTag pd = sp.getPersistentData();
        ListTag items = new ListTag();
        sp.getInventory().save(items);
        pd.put(TAG_KEPT_INV_TEMP, items);
        pd.putInt(TAG_KEPT_XP_LEVEL, sp.experienceLevel);
        pd.putFloat(TAG_KEPT_XP_PROG, sp.experienceProgress);
        pd.putInt(TAG_KEPT_XP_TOTAL, HudConceptHandler.computeExactPlayerXpPoints(sp));
        pd.putBoolean(TAG_HAS_KEPT_INV, true);
        pd.putBoolean(TAG_KEPT_INV_HAS_KNIFE, ConceptKnifeDispatcher.hasDeathBladeInInventory(sp));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingExperienceDrop(LivingExperienceDropEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && sp.getPersistentData().getBoolean(TAG_HAS_KEPT_INV)) {
            event.setDroppedExperience(0);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onPlayerCloneRestoreKeepInv(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) {
            return;
        }
        CompoundTag oldPd = event.getOriginal().getPersistentData();
        boolean hasKept = oldPd.getBoolean(TAG_HAS_KEPT_INV);
        boolean hadKnife = oldPd.getBoolean(TAG_KEPT_INV_HAS_KNIFE);
        ListTag items = oldPd.getList(TAG_KEPT_INV_TEMP, Tag.TAG_COMPOUND);
        int lvl = oldPd.getInt(TAG_KEPT_XP_LEVEL);
        float prog = oldPd.getFloat(TAG_KEPT_XP_PROG);
        int totalPts = oldPd.getInt(TAG_KEPT_XP_TOTAL);
        clearKeptInventoryTags(oldPd);
        if (!hasKept) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer sp) {
            clearKeptInventoryTags(sp.getPersistentData());
            if (hadKnife) {
                sp.getPersistentData().putBoolean(TAG_KEPT_INV_HAS_KNIFE, true);
            }
            sp.getInventory().load(items);
            if (!HudConceptHandler.isXpSevered(sp)) {
                sp.experienceLevel = lvl;
                sp.experienceProgress = prog;
                sp.totalExperience = totalPts;
            }
        }
    }

    private static void clearKeptInventoryTags(CompoundTag pd) {
        pd.remove(TAG_HAS_KEPT_INV);
        pd.remove(TAG_KEPT_INV_TEMP);
        pd.remove(TAG_KEPT_XP_LEVEL);
        pd.remove(TAG_KEPT_XP_PROG);
        pd.remove(TAG_KEPT_XP_TOTAL);
        pd.remove(TAG_KEPT_INV_HAS_KNIFE);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDropsHighest(LivingDropsEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && sp.getPersistentData().getBoolean(TAG_HAS_KEPT_INV)) {
            event.getDrops().clear();
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDropsLowestForceDrop(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || event.isCanceled()) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(victim).orElse(null);
        LivingEntity killer = event.getSource().getEntity() instanceof LivingEntity k ? k : null;
        boolean killerForceDrop = killer != null && killer != victim
                && NativeMobMechanicEngine.hasBioPassiveOrGrafted(killer, BIO_FORCE_DROP);
        boolean hasDropLockKey = cap != null && cap.hasSeveredKey("rule:drop_lock");
        if (victim instanceof Player && (victim.getPersistentData().getBoolean(TAG_HAS_KEPT_INV)
                || (!hasDropLockKey && !killerForceDrop && victim.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)))) {
            return;
        }
        boolean forceDrop = killerForceDrop || NativeMobMechanicEngine.hasBioPassiveOrGrafted(victim, cap, BIO_FORCE_DROP) || hasDropLockKey;
        if (!forceDrop) {
            return;
        }
        Collection<ItemEntity> drops = event.getDrops();
        List<ItemEntity> dropSnapshot = new java.util.ArrayList<>(drops);
        boolean[] matched = new boolean[dropSnapshot.size()];
        for (EquipmentSlot slot : NativeMobMechanicEngine.ALL_EQUIPMENT_SLOTS) {
            ItemStack eq = victim.getItemBySlot(slot);
            if (eq.isEmpty()) {
                continue;
            }
            boolean alreadyDropped = false;
            for (int di = 0; di < dropSnapshot.size(); di++) {
                if (!matched[di] && ItemStack.isSameItemSameComponents(dropSnapshot.get(di).getItem(), eq)) {
                    matched[di] = true;
                    alreadyDropped = true;
                    break;
                }
            }
            if (!alreadyDropped) {
                ItemEntity ie = new ItemEntity(victim.level(), victim.getX(), victim.getY() + 0.5, victim.getZ(), eq.copy());
                ie.setDefaultPickUpDelay();
                drops.add(ie);
            }
            victim.setItemSlot(slot, ItemStack.EMPTY);
        }
    }

    // ==================== PERIODIC TICK: CLOUDS, CLIMATE, HATRED MAGNET, RESPAWN TRACK, HUD DEBUFFS ====================

    @SubscribeEvent
    public static void onLivingTickRules(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity living = Port.living(event);
        if (!(living.level() instanceof ServerLevel sl) || !living.isAlive()) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
        if (cap == null) {
            return;
        }

        // Clear any stale keep-inventory / knife snapshot on living players
        if (living instanceof ServerPlayer sp
                && (sp.getPersistentData().getBoolean(TAG_HAS_KEPT_INV)
                || sp.getPersistentData().getBoolean(TAG_KEPT_INV_HAS_KNIFE))) {
            clearKeptInventoryTags(sp.getPersistentData());
        }

        int phase = living.tickCount + living.getId();

        // Personal Storm Cloud (#6)
        String cloud = cap.getPersonalCloudMode();
        if (cloud == null || cloud.isEmpty()) {
            cloud = ConceptItemGrafting.getGraftedWeatherMode(living);
        }
        if (cloud != null && !cloud.isEmpty() && phase % 5 == 0) {
            int cloudStep = phase / 5;
            WorldConceptHandler.tickStormCloudAt(sl, living.getX(), living.getY() + living.getBbHeight() + 1.35, living.getZ(),
                    "thunder".equals(cloud), living, cloudStep);
        }

        // Mobile Biome Climate (#9) — evaluate both independently so dual-climate never shadows
        if (phase % 10 == 0) {
            if (NativeMobMechanicEngine.hasBioPassiveOrGrafted(living, cap, BIO_CLIMATE_NETHER)) {
                WorldConceptHandler.tickClimateEffectAt(sl, living.blockPosition(), 3, true, true);
            }
            if (NativeMobMechanicEngine.hasBioPassiveOrGrafted(living, cap, BIO_CLIMATE_COLD)) {
                WorldConceptHandler.tickClimateEffectAt(sl, living.blockPosition(), 3, false, true);
            }
        }

        // Hatred Magnet (#11): pull nearby mobs/bosses to fight this victim!
        if (phase % 10 == 0 && NativeMobMechanicEngine.hasBioPassiveOrGrafted(living, cap, BIO_HATRED_MAGNET)) {
            List<Mob> nearby = sl.getEntitiesOfClass(Mob.class, living.getBoundingBox().inflate(24.0),
                    m -> m != living && m.isAlive()
                            && !NativeMobMechanicEngine.hasSeveredBio(m, BIO_HOSTILITY)
                            && !(SeveredCapabilityProvider.get(m).map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_AI_GOALS)).orElse(false))
                            && !(m instanceof TamableAnimal ta && ta.isTame() && living.getUUID().equals(ta.getOwnerUUID())));
            for (Mob m : nearby) {
                if (m.getTarget() != living) {
                    m.setTarget(living);
                }
                m.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, living);
                if (m instanceof NeutralMob neutral) {
                    neutral.setPersistentAngerTarget(living.getUUID());
                    neutral.startPersistentAngerTimer();
                }
            }
            if (phase % 20 == 0) {
                ConceptSight.particles(sl, ParticleTypes.ANGRY_VILLAGER, living.getX(), living.getY() + living.getBbHeight() + 0.4, living.getZ(),
                        3, 0.3, 0.2, 0.3, 0.02);
            }
        }

        // Sound Trap block step check (#13)
        if (phase % 10 == 0
                && living.getDeltaMovement().horizontalDistanceSqr() > 0.002
                && BlockMechanicManager.hasAnyGraftInLevel(sl, BlockMechanicManager.GRAFT_SOUND_TRAP)) {
            BlockPos under = living.getOnPosLegacy();
            if (BlockMechanicManager.hasGraftFlag(sl, under, BlockMechanicManager.GRAFT_SOUND_TRAP)) {
                playGraftedSoundAt(sl, living.getX(), living.getY() + 0.4, living.getZ(), BlockMechanicManager.getBlockSoundTrap(sl, under));
            }
        }

        // Grafted Mob Ambient Voice (#13)
        if (((living instanceof Mob && !(living instanceof Player) && phase % 100 == 0)
                || (living instanceof Player && phase % 160 == 0))
                && cap.getGraftedSoundId() != null && !cap.getGraftedSoundId().isEmpty()
                && sl.random.nextFloat() < 0.65f) {
            playGraftedSoundAt(sl, living.getX(), living.getY() + living.getBbHeight() * 0.7, living.getZ(), cap.getGraftedSoundId());
        }

        // Live Respawn Anchor coordinate update (#12)
        if (living instanceof ServerPlayer sp && cap.getRespawnAnchorEntityUuid() != null && (sp.tickCount + sp.getId()) % 20 == 0) {
            MinecraftServer server = sp.getServer();
            if (server != null) {
                ServerPlayer playerAnchor = server.getPlayerList().getPlayer(cap.getRespawnAnchorEntityUuid());
                if (playerAnchor != null && playerAnchor.isAlive()) {
                    ServerLevel lvl = playerAnchor.serverLevel();
                    cap.setRespawnAnchorDim(lvl.dimension().location().toString());
                    cap.setRespawnAnchorLastPos(playerAnchor.getX(), playerAnchor.getY() + 0.15, playerAnchor.getZ());
                    ConceptSight.particles(lvl, ParticleTypes.END_ROD, playerAnchor.getX(), playerAnchor.getY() + playerAnchor.getBbHeight() + 0.3, playerAnchor.getZ(),
                            1, 0.15, 0.1, 0.15, 0.01);
                } else {
                    for (ServerLevel lvl : server.getAllLevels()) {
                        Entity anchor = lvl.getEntity(cap.getRespawnAnchorEntityUuid());
                        if (anchor != null && anchor.isAlive()) {
                            cap.setRespawnAnchorDim(lvl.dimension().location().toString());
                            cap.setRespawnAnchorLastPos(anchor.getX(), anchor.getY() + 0.15, anchor.getZ());
                            ConceptSight.particles(lvl, ParticleTypes.END_ROD, anchor.getX(), anchor.getY() + anchor.getBbHeight() + 0.3, anchor.getZ(),
                                    1, 0.15, 0.1, 0.15, 0.01);
                            break;
                        }
                    }
                }
            }
        }

        // Combat-Law Concept Enforcement (#Attack / #Defense / #Invuln)
        if (phase % 5 == 0 && cap.hasSeveredKey(KEY_SEVERED_DEFENSE)) {
            if (living.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE)) {
                living.removeEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE);
            }
            if (living.getAbsorptionAmount() > 0.0f) {
                living.setAbsorptionAmount(0.0f);
            }
        }
        if (cap.hasSeveredKey(KEY_SEVERED_INVULN)) {
            living.invulnerableTime = 0;
            living.setInvulnerable(false);
            if (phase % 10 == 0 && living instanceof Player tp && ModMechanicSeverHandler.isArcaneProtectedPlayer(tp)) {
                ModMechanicSeverHandler.suppressArcaneProtection(tp, 40L, tp.getHealth(), false);
            }
        }

        // Offensive Starvation & Dry Suffocation ticks (#14)
        boolean spectatorVictim = living instanceof Player p && p.isSpectator();
        if (cap.getStarvationDrainTicks() > 0) {
            cap.setStarvationDrainTicks(cap.getStarvationDrainTicks() - 1);
            if (!spectatorVictim && (living.tickCount + living.getId()) % 20 == 0) {
                if (living instanceof Player p) {
                    p.getFoodData().setFoodLevel(Math.max(0, p.getFoodData().getFoodLevel() - 2));
                }
                var starveSrc = sl.damageSources().starve();
                ModMechanicSeverHandler.executeConceptBypassHit(
                        living, starveSrc, 1.5f,
                        () -> living.hurt(starveSrc, 1.5f), true);
            }
        }
        if (cap.getDrySuffocateTicks() > 0) {
            cap.setDrySuffocateTicks(cap.getDrySuffocateTicks() - 1);
            if (!spectatorVictim && !living.isInWaterRainOrBubble() && (living.tickCount + living.getId()) % 20 == 0) {
                living.setAirSupply(0);
                var drownSrc = sl.damageSources().drown();
                ModMechanicSeverHandler.executeConceptBypassHit(
                        living, drownSrc, 2.0f,
                        () -> living.hurt(drownSrc, 2.0f), true);
                sl.sendParticles(ParticleTypes.BUBBLE, living.getX(), living.getY() + living.getEyeHeight(), living.getZ(), 5, 0.25, 0.2, 0.25, 0.04);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttackCombatLaw(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        ISeveredCapability victimCap = SeveredCapabilityProvider.get(victim).orElse(null);
        if (victimCap != null && victimCap.hasSeveredKey(KEY_SEVERED_INVULN)) {
            // Clear i-frames before LivingEntity#hurt evaluates invulnerableTime > 10
            victim.invulnerableTime = 0;
            victim.setInvulnerable(false);
        }
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        Entity src = event.getSource().getEntity();
        if (src instanceof LivingEntity attacker) {
            ISeveredCapability atkCap = SeveredCapabilityProvider.get(attacker).orElse(null);
            if (atkCap != null && atkCap.hasSeveredKey(KEY_SEVERED_ATTACK)) {
                event.setCanceled(true);
                if (victim.level() instanceof ServerLevel sl && (attacker.tickCount + victim.getId()) % 4 == 0) {
                    sl.sendParticles(ParticleTypes.SMOKE, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5,
                            victim.getZ(), 4, 0.2, 0.2, 0.2, 0.01);
                    sl.playSound(null, attacker.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.NEUTRAL, 0.45f, 1.8f);
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurtGraftedSound(LivingIncomingDamageEvent event) {
        LivingEntity living = event.getEntity();
        if (!(living.level() instanceof ServerLevel sl)) {
            return;
        }
        boolean metaBypass = event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
        Entity src = event.getSource().getEntity();

        // 1. Combat-Law Attack / Defense / Invuln enforcement
        if (src instanceof LivingEntity attacker) {
            ISeveredCapability atkCap = SeveredCapabilityProvider.get(attacker).orElse(null);
            if (!metaBypass && atkCap != null && atkCap.hasSeveredKey(KEY_SEVERED_ATTACK)) {
                event.setAmount(0.0f);
                event.setCanceled(true);
                return;
            }
            if (NativeMobMechanicEngine.hasBioPassiveOrGrafted(attacker, atkCap, BIO_CONCEPT_ATTACK_SURGE)) {
                event.setAmount(event.getAmount() * 1.8f);
            }
        }
        if (cap != null) {
            if (cap.hasSeveredKey(KEY_SEVERED_DEFENSE)) {
                event.setAmount(event.getAmount() * 2.5f);
                living.setAbsorptionAmount(0.0f);
            } else if (!metaBypass && NativeMobMechanicEngine.hasBioPassiveOrGrafted(living, cap, BIO_CONCEPT_DEFENSE_AEGIS)) {
                event.setAmount(event.getAmount() * 0.4f);
            }
            if (cap.hasSeveredKey(KEY_SEVERED_INVULN)) {
                living.invulnerableTime = 0;
                cap.setBypassDamageCapUntilTick(sl.getGameTime() + 4L);
            } else if (!metaBypass && NativeMobMechanicEngine.hasBioPassiveOrGrafted(living, cap, BIO_CONCEPT_INVULN_FRAME)) {
                living.invulnerableTime = Math.max(living.invulnerableTime, 35);
            }
        }

        if (cap != null && cap.getGraftedSoundId() != null && !cap.getGraftedSoundId().isEmpty()) {
            playGraftedSoundAt(sl, living.getX(), living.getY() + living.getBbHeight() * 0.6, living.getZ(), cap.getGraftedSoundId());
        }
        if (src instanceof LivingEntity attacker) {
            long now = sl.getGameTime();
            long nextOk = attacker.getPersistentData().getLong(TAG_GRAFTED_SOUND_ATK_CD);
            if (now >= nextOk) {
                String atkSound = "";
                ISeveredCapability atkCap = SeveredCapabilityProvider.get(attacker).orElse(null);
                if (atkCap != null && atkCap.getGraftedSoundId() != null && !atkCap.getGraftedSoundId().isEmpty()) {
                    atkSound = atkCap.getGraftedSoundId();
                } else {
                    atkSound = ConceptItemGrafting.getGraftedSoundId(attacker.getMainHandItem());
                }
                if (!atkSound.isEmpty()) {
                    attacker.getPersistentData().putLong(TAG_GRAFTED_SOUND_ATK_CD, now + 6L);
                    playGraftedSoundAt(sl, living.getX(), living.getY() + living.getBbHeight() * 0.6, living.getZ(), atkSound);
                }
            }
        }
    }
}
