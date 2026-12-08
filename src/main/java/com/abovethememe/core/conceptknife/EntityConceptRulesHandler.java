package com.abovethememe.core.conceptknife;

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
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerSetSpawnEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Handles Entity & Rules Concepts (#10-#13, #15 + mobile weather/climate/HUD debuffs):
 * #10 Physical Scale scaling (dimensions, eyeHeight, step height, speed/knockback modifiers)
 * #11 Hostility severing (pacify forever) & Hatred Magnet (force mob/boss infighting)
 * #12 Mobile Living Respawn Anchor (sever Bed spawn + bind respawn to moving animal/mob)
 * #13 Sound & Sculk Vibration stealth (cancel VanillaGameEvent + step sound + voice/sound traps)
 * #15 Personal keepInventory & Force Drop all equipped gear on kill
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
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

    private static final UUID SCALE_STEP_UUID = UUID.fromString("92f01c2a-51c2-437b-a3e8-19f8c2a00101");
    private static final UUID SCALE_SPEED_UUID = UUID.fromString("92f01c2a-51c2-437b-a3e8-19f8c2a00102");
    private static final UUID SCALE_KB_UUID = UUID.fromString("92f01c2a-51c2-437b-a3e8-19f8c2a00103");

    private static final String TAG_KEPT_INV_TEMP = "abovethememe:kept_inv_snapshot";
    private static final String TAG_KEPT_XP_LEVEL = "abovethememe:kept_xp_level";
    private static final String TAG_KEPT_XP_PROG = "abovethememe:kept_xp_prog";
    private static final String TAG_KEPT_XP_TOTAL = "abovethememe:kept_xp_total";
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

    public static float computeSeveredScalePayload(LivingEntity source) {
        float h = source.getType().getDimensions().height;
        if (h >= 1.85f) {
            return Mth.clamp(h * 0.95f, 1.75f, 2.8f);
        }
        if (h <= 1.15f) {
            return Mth.clamp(h * 0.65f, 0.35f, 0.55f);
        }
        return 1.55f;
    }

    public static float computeSourceRemainingScale(LivingEntity source) {
        float h = source.getType().getDimensions().height;
        return h <= 1.15f ? 1.55f : 0.48f;
    }

    public static void applyCustomScale(LivingEntity target, float scale) {
        final float clamped = Float.isFinite(scale) && scale > 0.0f ? Mth.clamp(scale, 0.25f, 3.5f) : 1.0f;
        SeveredCapabilityProvider.get(target).ifPresent(cap -> {
            float targetScale = clamped;
            float prev = cap.getCustomScaleFactor();
            if (targetScale > prev && !cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_PHASE)) {
                float baseH = target.getType().getDimensions().height;
                float newH = Math.min(8.0f, baseH * targetScale);
                int minCheckY = Math.max(target.getBlockY() + 1, Mth.floor(target.getY() + baseH * prev - 0.05));
                int maxCheckY = Mth.floor(target.getY() + newH - 0.05);
                for (int y = minCheckY; y <= maxCheckY; y++) {
                    BlockPos checkPos = new BlockPos(target.getBlockX(), y, target.getBlockZ());
                    if (target.level().isLoaded(checkPos)
                            && target.level().getBlockState(checkPos).isSuffocating(target.level(), checkPos)) {
                        float availH = (float) (y - target.getY());
                        targetScale = Mth.clamp(availH / Math.max(0.25f, baseH), 0.25f, targetScale);
                        break;
                    }
                }
            }
            cap.setCustomScaleFactor(targetScale);
            refreshScaleAttributes(target, targetScale);
            target.refreshDimensions();
            ConceptKnifeDispatcher.syncAndPersist(target, cap);
        });
    }

    public static void refreshScaleAttributes(LivingEntity target, float scale) {
        AttributeInstance step = target.getAttribute(ForgeMod.STEP_HEIGHT_ADDITION.get());
        if (step != null) {
            step.removeModifier(SCALE_STEP_UUID);
            if (scale > 1.05f) {
                step.addTransientModifier(new AttributeModifier(
                        SCALE_STEP_UUID, "Concept Scale Step",
                        Math.min(1.5, (scale - 1.0f) * 0.65), AttributeModifier.Operation.ADDITION));
            }
        }
        AttributeInstance spd = target.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spd != null) {
            spd.removeModifier(SCALE_SPEED_UUID);
            if (Math.abs(scale - 1.0f) > 0.05f) {
                double mult = scale > 1.0f ? Math.min(0.45, (scale - 1.0f) * 0.18) : -0.15;
                spd.addTransientModifier(new AttributeModifier(
                        SCALE_SPEED_UUID, "Concept Scale Speed", mult, AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
        }
        AttributeInstance kb = target.getAttribute(Attributes.ATTACK_KNOCKBACK);
        if (kb != null) {
            kb.removeModifier(SCALE_KB_UUID);
            if (scale > 1.05f) {
                kb.addTransientModifier(new AttributeModifier(
                        SCALE_KB_UUID, "Concept Scale Knockback",
                        Math.min(3.0, (scale - 1.0f) * 1.1), AttributeModifier.Operation.ADDITION));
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
        float nw = Mth.clamp(cur.width * s, 0.20f, 6.0f);
        float nh = Mth.clamp(cur.height * s, 0.25f, 8.0f);
        event.setNewSize(EntityDimensions.scalable(nw, nh));
        event.setNewEyeHeight(Mth.clamp(event.getNewEyeHeight() * s, 0.20f, nh * 0.92f));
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
            sp.displayClientMessage(Component.literal("✦ 该方块的重生锚定法则已被切除，无法设置重生点！")
                    .withStyle(ChatFormatting.YELLOW), true);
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
        for (ServerLevel lvl : server.getAllLevels()) {
            Entity candidate = lvl.getEntity(anchorUuid);
            if (candidate != null && candidate.isAlive()) {
                liveAnchor = candidate;
                destLevel = lvl;
                break;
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
        if (sp.connection != null && !(sp instanceof net.minecraftforge.common.util.FakePlayer)) {
            sp.teleportTo(destLevel, tx, ty, tz, sp.getYRot(), sp.getXRot());
        } else {
            sp.moveTo(tx, ty, tz, sp.getYRot(), sp.getXRot());
        }
        sp.fallDistance = 0.0f;
        destLevel.sendParticles(ParticleTypes.PORTAL, tx, ty + 0.8, tz, 25, 0.4, 0.5, 0.4, 0.1);
        destLevel.playSound(null, BlockPos.containing(tx, ty, tz), SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.PLAYERS, 1.0f, 1.25f);
        sp.displayClientMessage(Component.literal("✦ 你已跟随「绑定生物重生锚」在活体锚点身边苏醒！")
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
        BlockPos above2 = base.above(2);
        if (level.getBlockState(above2).getCollisionShape(level, above2).isEmpty()) {
            return base.above();
        }
        return null;
    }

    private static void clearDeadLivingAnchor(ServerPlayer sp, ISeveredCapability cap, String msg) {
        cap.setRespawnAnchorEntityUuid(null);
        cap.setRespawnAnchorDim("");
        ConceptKnifeDispatcher.syncAndPersist(sp, cap);
        sp.displayClientMessage(Component.literal(msg).withStyle(ChatFormatting.YELLOW), true);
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
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
        String path = id != null ? id.getPath() : "";
        if (path.contains("ender_dragon")) return "minecraft:entity.ender_dragon.growl";
        if (path.contains("warden")) return "minecraft:entity.warden.roar";
        if (path.contains("ghast")) return "minecraft:entity.ghast.scream";
        if (path.contains("creeper")) return "minecraft:entity.creeper.primed";
        if (path.contains("wolf")) return "minecraft:entity.wolf.ambient";
        if (path.contains("cat")) return "minecraft:entity.cat.ambient";
        if (path.contains("cow")) return "minecraft:entity.cow.ambient";
        if (path.contains("villager")) return "minecraft:entity.villager.ambient";
        if (path.contains("blaze")) return "minecraft:entity.blaze.ambient";
        if (path.contains("zombie")) return "minecraft:entity.zombie.ambient";
        if (path.contains("skeleton")) return "minecraft:entity.skeleton.ambient";
        if (path.contains("iron_golem")) return "minecraft:entity.iron_golem.hurt";
        return "minecraft:block.note_block.harp";
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onVanillaGameEvent(VanillaGameEvent event) {
        GameEvent ge = event.getVanillaEvent();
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
        if (held.getItem() instanceof com.abovethememe.item.ConceptKnifeItem || held.getItem() instanceof JsonTraitPaperItem) {
            return;
        }
        BlockPos pos = event.getPos();
        if (BlockMechanicManager.hasFlag(sl, pos, BlockMechanicManager.BLOCK_SOUND_EMIT)
                && sl.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.NoteBlock) {
            event.setCanceled(true);
            if (p instanceof ServerPlayer sp) {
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
        if (held.getItem() instanceof com.abovethememe.item.ConceptKnifeItem || held.getItem() instanceof JsonTraitPaperItem) {
            return;
        }
        BlockPos pos = event.getPos();
        if (BlockMechanicManager.hasFlag(sl, pos, BlockMechanicManager.BLOCK_SOUND_EMIT)) {
            event.setCanceled(true);
            if (p instanceof ServerPlayer sp) {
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
        ResourceLocation rl = ResourceLocation.tryParse(soundId);
        SoundEvent se = rl != null ? ForgeRegistries.SOUND_EVENTS.getValue(rl) : null;
        if (se == null) {
            se = SoundEvents.NOTE_BLOCK_PLING.value();
        }
        sl.playSound(null, x, y, z, se, SoundSource.BLOCKS, 1.6f, 1.0f);
        sl.sendParticles(ParticleTypes.NOTE, x, y + 1.0, z, 6, 0.3, 0.2, 0.3, 0.5);
    }

    // ==================== #15 PERSONAL KEEP INVENTORY & FORCE DROP ====================

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerDeathSaveKeepInv(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide || event.isCanceled()) {
            return;
        }
        if (sp.isSpectator() || sp.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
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
        pd.putBoolean(TAG_KEPT_INV_HAS_KNIFE, ConceptKnifeDispatcher.hasConceptKnifeInInventory(sp));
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
        if (victim instanceof Player && (victim.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)
                || victim.getPersistentData().getBoolean(TAG_HAS_KEPT_INV))) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(victim).orElse(null);
        boolean forceDrop = NativeMobMechanicEngine.hasBioPassiveOrGrafted(victim, cap, BIO_FORCE_DROP)
                || (cap != null && cap.hasSeveredKey("rule:drop_lock"));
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
                if (!matched[di] && ItemStack.isSameItemSameTags(dropSnapshot.get(di).getItem(), eq)) {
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
    public static void onLivingTickRules(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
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
                sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, living.getX(), living.getY() + living.getBbHeight() + 0.4, living.getZ(),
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

        // Live Respawn Anchor coordinate update (#12)
        if (living instanceof ServerPlayer sp && cap.getRespawnAnchorEntityUuid() != null && (sp.tickCount + sp.getId()) % 20 == 0) {
            MinecraftServer server = sp.getServer();
            if (server != null) {
                for (ServerLevel lvl : server.getAllLevels()) {
                    Entity anchor = lvl.getEntity(cap.getRespawnAnchorEntityUuid());
                    if (anchor != null && anchor.isAlive()) {
                        cap.setRespawnAnchorDim(lvl.dimension().location().toString());
                        cap.setRespawnAnchorLastPos(anchor.getX(), anchor.getY() + 0.15, anchor.getZ());
                        lvl.sendParticles(ParticleTypes.END_ROD, anchor.getX(), anchor.getY() + anchor.getBbHeight() + 0.3, anchor.getZ(),
                                1, 0.15, 0.1, 0.15, 0.01);
                        break;
                    }
                }
            }
        }

        // Offensive Starvation & Dry Suffocation ticks (#14)
        if (cap.getStarvationDrainTicks() > 0) {
            cap.setStarvationDrainTicks(cap.getStarvationDrainTicks() - 1);
            if ((living.tickCount + living.getId()) % 20 == 0) {
                if (living instanceof Player p) {
                    p.getFoodData().setFoodLevel(Math.max(0, p.getFoodData().getFoodLevel() - 2));
                }
                living.hurt(sl.damageSources().starve(), 1.5f);
            }
        }
        if (cap.getDrySuffocateTicks() > 0) {
            cap.setDrySuffocateTicks(cap.getDrySuffocateTicks() - 1);
            if (!living.isInWaterRainOrBubble() && (living.tickCount + living.getId()) % 20 == 0) {
                living.setAirSupply(0);
                living.hurt(sl.damageSources().drown(), 2.0f);
                sl.sendParticles(ParticleTypes.BUBBLE, living.getX(), living.getY() + living.getEyeHeight(), living.getZ(), 5, 0.25, 0.2, 0.25, 0.04);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingHurtGraftedSound(LivingHurtEvent event) {
        LivingEntity living = event.getEntity();
        if (!(living.level() instanceof ServerLevel sl)) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
        if (cap != null && cap.getGraftedSoundId() != null && !cap.getGraftedSoundId().isEmpty()) {
            playGraftedSoundAt(sl, living.getX(), living.getY() + 0.6, living.getZ(), cap.getGraftedSoundId());
        }
    }
}
