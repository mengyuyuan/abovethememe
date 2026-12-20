package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.core.anomaly.AnomalyDepth;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.kindness.KindnessManager;
import com.abovethememe.core.kindness.KindnessStageHandler;
import com.abovethememe.world.KindnessWorldData;
import com.abovethememe.core.impostor.ImpostorManager;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.entity.SpatialRiftEntity;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.item.BitterPotatoItem;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.item.KindnessSwordItem;
import com.abovethememe.item.MadubiaoBadgeItem;
import com.abovethememe.item.SeveredHealthBarItem;
import com.abovethememe.item.SeveredHudBarItem;
import com.abovethememe.network.BossBarSplitPacket;
import com.abovethememe.network.ConceptSlashPacket;
import com.abovethememe.network.DesktopActionPacket;
import com.abovethememe.network.DesktopMobSyncPacket;
import com.abovethememe.network.DesktopWalkStatePacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.RealityBreakPacket;
import com.abovethememe.network.SeverSyncPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModItems;
import com.abovethememe.util.EntityUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.PolarBear;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.Evoker;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.MerchantResultSlot;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class ConceptKnifeDispatcher {
    private static final UUID BISECT_HP_UUID = UUID.fromString("a81e2c52-88a1-4b0e-9415-2f3e8c010001");
    private static final UUID SEVER_ARMOR_UUID = UUID.fromString("a81e2c52-88a1-4b0e-9415-2f3e8c010002");
    private static final UUID SEVER_FOLLOW_UUID = UUID.fromString("a81e2c52-88a1-4b0e-9415-2f3e8c010003");
    private static final UUID SEVER_ATK_UUID = UUID.fromString("a81e2c52-88a1-4b0e-9415-2f3e8c010004");
    private static final UUID SEVER_SPEED_UUID = UUID.fromString("a81e2c52-88a1-4b0e-9415-2f3e8c010005");
    private static final UUID SEVER_TOUGH_UUID = UUID.fromString("a81e2c52-88a1-4b0e-9415-2f3e8c010006");
    private static final UUID SEVER_KB_UUID = UUID.fromString("a81e2c52-88a1-4b0e-9415-2f3e8c010007");
    private static final String TAG_DEATH_DIM = "abovethememe:death_dim";
    private static final String TAG_DEATH_X = "abovethememe:death_x";
    private static final String TAG_DEATH_Y = "abovethememe:death_y";
    private static final String TAG_DEATH_Z = "abovethememe:death_z";
    public static final String TAG_KEEP_KNIFE_ON_RESPAWN = "abovethememe:keep_knife_respawn";
    private static final String TAG_KEPT_BLADE_STACKS = "abovethememe:kept_blade_stacks";
    public static final String TAG_DEATH_KNIFE_AVAILABLE = "abovethememe:death_knife_available";
    private static final String TAG_HEALTH_BAR_CD = "abovethememe:health_bar_cd";

    private record ExternalDissectSession(int rawSlotIdx, net.minecraft.world.Container container,
                                          int containerSlotIndex, @Nullable BlockPos blockPos,
                                          ResourceKey<Level> dim) {}

    private static final Map<UUID, ExternalDissectSession> EXTERNAL_DISSECT_SESSIONS = new ConcurrentHashMap<>();

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        EXTERNAL_DISSECT_SESSIONS.clear();
    }

    public enum BorrowedForm {
        LONG_REACH,
        PAPER_WIDE,
        PROJECTILE_RAY,
        SHEARS_PRECISE,
        BARE_HAND,
        DEFAULT
    }

    public static BorrowedForm detectForm(Player player) {
        ItemStack main = player.getMainHandItem();
        if (main.isEmpty()) {
            return BorrowedForm.BARE_HAND;
        }
        Item item = main.getItem();
        if (item instanceof ShearsItem) {
            return BorrowedForm.SHEARS_PRECISE;
        }
        if (item instanceof SwordItem || item instanceof TridentItem || item instanceof FishingRodItem
                || main.is(Items.STICK) || main.is(Items.BAMBOO) || main.is(Items.SUGAR_CANE)) {
            return BorrowedForm.LONG_REACH;
        }
        if (main.is(Items.PAPER) || main.is(Items.BOOK) || main.is(Items.WRITABLE_BOOK)
                || main.is(Items.MAP) || main.is(Items.FILLED_MAP)) {
            return BorrowedForm.PAPER_WIDE;
        }
        if (main.is(Items.FEATHER) || main.is(Items.SNOWBALL) || main.is(Items.ARROW) || main.is(Items.ENDER_PEARL)) {
            return BorrowedForm.PROJECTILE_RAY;
        }
        return BorrowedForm.DEFAULT;
    }

    public static boolean isUsingConceptKnife(Player player) {
        if (ConceptBladeAttachment.isConceptBlade(player.getMainHandItem())) {
            return true;
        }
        if (player.getMainHandItem().getItem() instanceof AuthorBrushItem) {
            return false;
        }
        if (ConceptBladeAttachment.isConceptBlade(player.getOffhandItem())) {
            return true;
        }
        if (player.getOffhandItem().getItem() instanceof AuthorBrushItem) {
            return false;
        }
        boolean override = SeveredCapabilityProvider.get(player).map(ISeveredCapability::isConceptOverrideActive).orElse(false);
        return override && hasConceptKnifeInInventory(player);
    }

    public static boolean isConceptOverrideOnlyActive(Player player) {
        if (ConceptBladeAttachment.isConceptBlade(player.getMainHandItem())
                || ConceptBladeAttachment.isConceptBlade(player.getOffhandItem())) {
            return false;
        }
        return SeveredCapabilityProvider.get(player).map(ISeveredCapability::isConceptOverrideActive).orElse(false)
                && hasConceptKnifeInInventory(player);
    }

    public static boolean hasConceptKnifeInInventory(Player player) {
        if (player.containerMenu != null && ConceptBladeAttachment.isConceptBlade(player.containerMenu.getCarried())) {
            return true;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (ConceptBladeAttachment.isConceptBlade(player.getInventory().getItem(i))) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasConceptKnifeOrBrush(@Nullable Player player) {
        return player != null && (hasConceptKnifeInInventory(player)
                || com.abovethememe.item.AuthorBrushItem.hasAuthorBrushInInventory(player));
    }

    public static void syncAndPersist(LivingEntity entity, ISeveredCapability cap) {
        if (entity == null || cap == null) {
            return;
        }
        CompoundTag serialized = cap.serializeNBT();
        entity.getPersistentData().put("abovethememe:severed", serialized);
        if (!entity.level().isClientSide) {
            CompoundTag syncTag = serialized.copy();
            syncTag.remove("borrowedContainerTag");
            ModNetwork.sendToTracking(entity, new SeverSyncPacket(entity.getId(), syncTag));
        }
    }

    public static void syncSever(LivingEntity entity) {
        if (!entity.level().isClientSide) {
            SeveredCapabilityProvider.get(entity).ifPresent(cap -> {
                net.minecraft.nbt.CompoundTag tag = cap.serializeNBT();
                tag.remove("cutSources");
                tag.remove("borrowedContainerTag");
                ModNetwork.sendToTracking(entity, new SeverSyncPacket(entity.getId(), tag));
            });
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer sp && event.getTarget() instanceof LivingEntity living) {
            SeveredCapabilityProvider.get(living).ifPresent(cap -> {
                if (cap.getSliceHalfSign() != 0 || cap.getPigment() >= 0 || cap.getSeveredJsonMask() != 0
                        || cap.getTimeFreezeTicks() > 0 || cap.getSplitDepth() > 0 || cap.getDesktopWalkTicks() > 0
                        || !cap.getBorrowedDisguiseEntityId().isEmpty()
                        || !cap.getBorrowedBlockSpecials().isEmpty()
                        || !cap.getBorrowedBioPassives().isEmpty()
                        || !cap.getSeveredKeys().isEmpty()
                        || Math.abs(cap.getCustomScaleFactor() - 1.0f) > 0.01f
                        || (cap.getPersonalCloudMode() != null && !cap.getPersonalCloudMode().isEmpty())
                        || cap.getLiquidSolidifyTicks() > 0
                        || !cap.getBorrowedTraits().isEmpty()
                        || cap.getNoGravityOverrideTicks() > 0
                        || cap.getPhaseWalkTicks() > 0
                        || cap.getHalfDeadTicks() > 0
                        || !cap.getCarriedBlockStateId().isEmpty()
                        || !cap.getBorrowedBlockId().isEmpty()
                        || cap.getEntityMineProgress() > 0.0f
                        || !cap.getGraftedSoundId().isEmpty()
                        || cap.getMaxHealthCutFactor() < 0.999
                        || !cap.getBorrowedCustomAttributes().isEmpty()
                        || !cap.getBorrowedPermanentEffects().isEmpty()
                        || !cap.getBorrowedSkillKeys().isEmpty()
                        || !cap.getBorrowedActiveSkills().isEmpty()
                        || !cap.getBorrowedNativeOnHitEntities().isEmpty()
                        || !cap.getBorrowedFactionNamespaces().isEmpty()) {
                    net.minecraft.nbt.CompoundTag tag = cap.serializeNBT();
                    tag.remove("borrowedContainerTag");
                    ModNetwork.sendToPlayer(sp, new SeverSyncPacket(living.getId(), tag));
                }
            });
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        if (WorldConceptHandler.isActionFrozen(sp)) {
            event.setCanceled(true);
            return;
        }
        if (!isUsingConceptKnife(sp) || (sp.getMainHandItem().getItem() instanceof ConceptKnifeItem
                && ConceptBladeAttachment.isConceptBlade(sp.getMainHandItem()))) {
            return;
        }
        event.setCanceled(true);
        handleEntityLeftClick(sp, event.getTarget());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        Player p = event.getEntity();
        LivingEntity target = EntityUtils.unwrapLiving(event.getTarget());
        if (target == null || target == p || !target.isAlive()) {
            return;
        }
        boolean isMainHand = event.getHand() == InteractionHand.MAIN_HAND;
        boolean mainIsBlockedForOffhand = ConceptBladeAttachment.isConceptBlade(p.getMainHandItem())
                || p.getMainHandItem().getItem() instanceof AuthorBrushItem
                || p.getMainHandItem().getItem() instanceof JsonTraitPaperItem;
        if (isMainHand) {
            boolean holdingPaper = p.getMainHandItem().getItem() instanceof JsonTraitPaperItem
                    || p.getOffhandItem().getItem() instanceof JsonTraitPaperItem;
            boolean mainIsConceptBlade = ConceptBladeAttachment.isConceptBlade(p.getMainHandItem());
            boolean mainIsAttached = ConceptBladeAttachment.isAttached(p.getMainHandItem());
            boolean overrideOnly = !holdingPaper && isConceptOverrideOnlyActive(p);
            boolean shouldDissectEntity = (mainIsConceptBlade && !p.isShiftKeyDown())
                    || (overrideOnly && p.isShiftKeyDown());
            if (shouldDissectEntity) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                if (p instanceof ServerPlayer sp) {
                    openTraitDissectionScreen(sp, target);
                }
                return;
            }
            if (mainIsConceptBlade && p.isShiftKeyDown()) {
                if (p.getOffhandItem().isEmpty() && target instanceof net.minecraft.world.entity.Mob
                        && LandingWindow.descending(target)) {
                    event.setCanceled(true);
                    event.setCancellationResult(InteractionResult.SUCCESS);
                    if (p instanceof ServerPlayer sp) LandingWindow.quick(sp,target);
                    return;
                }
                if (!p.getOffhandItem().isEmpty() && isDissectableItemStack(p.getOffhandItem())) {
                    event.setCanceled(true);
                    event.setCancellationResult(InteractionResult.CONSUME);
                    if (p instanceof ServerPlayer sp) {
                        openOffhandDissection(sp);
                    }
                    return;
                }
                if (mainIsAttached) {
                    event.setCanceled(true);
                    event.setCancellationResult(InteractionResult.CONSUME);
                    return;
                }
            }
        } else if (!mainIsBlockedForOffhand && ConceptBladeAttachment.isAttached(p.getOffhandItem()) && !p.isShiftKeyDown()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (p instanceof ServerPlayer sp) {
                openTraitDissectionScreen(sp, target);
            }
            return;
        }

        ItemStack held = event.getItemStack();
        if (held.getItem() instanceof JsonTraitPaperItem paperItem) {
            InteractionResult res = paperItem.interactLivingEntity(held, p, target, event.getHand());
            if (res.consumesAction()) {
                event.setCanceled(true);
                event.setCancellationResult(res);
                return;
            }
        }

        if (event.getTarget() != target || EntityUtils.isModelDeadCorpse(target)) {
            if (held.is(Items.BUCKET)
                    && !LivingLiquefactionHandler.shouldYieldToConceptKnife(p)
                    && LivingLiquefactionHandler.tryHandleBucketScoop(event, target)) {
                return;
            }
            if (event.getHand() == InteractionHand.MAIN_HAND && !isUsingConceptKnife(p)) {
                EntityBlockMiningHandler.tryHandleEntityBlockInteract(event, target);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (ConceptRules.special(event.getItemStack()) && event.getTarget() instanceof LivingEntity living) {
            event.setCanceled(true);
            event.setCancellationResult(ConceptRules.touch(event.getEntity(),event.getItemStack(),living));
            return;
        }
        Player p = event.getEntity();
        LivingEntity target = EntityUtils.unwrapLiving(event.getTarget());
        if (target == null || target == p || !target.isAlive()) {
            return;
        }
        if (event.getHand() == InteractionHand.OFF_HAND) {
            boolean mainBlocksOffhand = ConceptBladeAttachment.isConceptBlade(p.getMainHandItem())
                    || p.getMainHandItem().getItem() instanceof AuthorBrushItem
                    || p.getMainHandItem().getItem() instanceof JsonTraitPaperItem;
            if (!mainBlocksOffhand && ConceptBladeAttachment.isAttached(p.getOffhandItem()) && !p.isShiftKeyDown()) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                if (p instanceof ServerPlayer sp) {
                    openTraitDissectionScreen(sp, target);
                }
            }
            return;
        }
        boolean holdingPaper = p.getMainHandItem().getItem() instanceof JsonTraitPaperItem
                || p.getOffhandItem().getItem() instanceof JsonTraitPaperItem;
        boolean mainIsConceptBlade = ConceptBladeAttachment.isConceptBlade(p.getMainHandItem());
        boolean mainIsAttached = ConceptBladeAttachment.isAttached(p.getMainHandItem());
        boolean overrideOnly = !holdingPaper && isConceptOverrideOnlyActive(p);
        boolean shouldDissectEntity = (mainIsConceptBlade && !p.isShiftKeyDown())
                || (overrideOnly && p.isShiftKeyDown());
        if (shouldDissectEntity) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (p instanceof ServerPlayer sp) {
                openTraitDissectionScreen(sp, target);
            }
            return;
        }
        if (mainIsConceptBlade && p.isShiftKeyDown()) {
            if (p.getOffhandItem().isEmpty() && target instanceof net.minecraft.world.entity.Mob
                    && LandingWindow.descending(target)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                if (p instanceof ServerPlayer sp) LandingWindow.quick(sp,target);
                return;
            }
            if (!p.getOffhandItem().isEmpty() && isDissectableItemStack(p.getOffhandItem())) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
                if (p instanceof ServerPlayer sp) {
                    openOffhandDissection(sp);
                }
                return;
            }
            if (mainIsAttached) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onStealthSlipItemToPlayer(PlayerInteractEvent.EntityInteract event) {
        if (event.isCanceled() || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Player actorPlayer = event.getEntity();
        if (actorPlayer == null || !actorPlayer.isShiftKeyDown()) {
            return;
        }
        if (!(event.getTarget() instanceof Player recipientPlayer) || recipientPlayer == actorPlayer
                || !recipientPlayer.isAlive() || recipientPlayer.isSpectator()) {
            return;
        }
        if (!hasConceptKnifeInInventory(actorPlayer)) {
            return;
        }
        ItemStack held = actorPlayer.getMainHandItem();
        if (held.isEmpty() || ConceptBladeAttachment.isAttached(held)
                || held.getItem() instanceof ConceptKnifeItem
                || held.getItem() instanceof JsonTraitPaperItem
                || held.getItem() instanceof SeveredHudBarItem
                || held.getItem() instanceof SeveredHealthBarItem
                || held.getItem() instanceof MadubiaoBadgeItem
                || held.getItem() instanceof BitterPotatoItem
                || held.getItem() instanceof KindnessSwordItem
                || held.getItem() instanceof ContainmentBoxItem
                || held.getItem() instanceof AuthorBrushItem) {
            return;
        }
        if (actorPlayer.level().isClientSide) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        if (!(actorPlayer instanceof ServerPlayer actor) || !(recipientPlayer instanceof ServerPlayer recipient)) {
            return;
        }
        String itemName = held.getHoverName().getString();
        ItemStack toSlip = held.copy();
        EquipmentSlot eqSlot = recipient.getEquipmentSlotForItem(toSlip);
        if (eqSlot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && recipient.getItemBySlot(eqSlot).isEmpty()) {
            recipient.setItemSlot(eqSlot, toSlip.split(1));
        }
        var inv = recipient.getInventory();
        for (int s = 0; s < 36 && !toSlip.isEmpty(); s++) {
            if (HudConceptHandler.isInventorySlotSevered(recipient, s)) {
                continue;
            }
            ItemStack existing = inv.getItem(s);
            if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, toSlip)
                    && existing.getCount() < existing.getMaxStackSize()) {
                int add = Math.min(toSlip.getCount(), existing.getMaxStackSize() - existing.getCount());
                existing.grow(add);
                toSlip.shrink(add);
            }
        }
        for (int s = 0; s < 36 && !toSlip.isEmpty(); s++) {
            if (HudConceptHandler.isInventorySlotSevered(recipient, s)) {
                continue;
            }
            if (inv.getItem(s).isEmpty()) {
                inv.setItem(s, toSlip.copy());
                toSlip.setCount(0);
                break;
            }
        }
        int slippedCount = held.getCount() - toSlip.getCount();
        if (slippedCount > 0) {
            held.shrink(slippedCount);
            recipient.inventoryMenu.broadcastChanges();
            actor.inventoryMenu.broadcastChanges();
            ConceptSight.tell(actor, Component.literal("✦ 已悄悄将「" + itemName + " x" + slippedCount + "」塞回「"
                            + recipient.getDisplayName().getString() + "」的背包/装备栏！（对方无察觉）")
                    .withStyle(ChatFormatting.AQUA), true);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (GraftWeave.sheet(event.getItemStack())) {
            var result = BlockReturn.apply(event.getLevel(), event.getPos(), event.getEntity(), event.getItemStack(), true);
            if (result != InteractionResult.PASS) {
                event.setCanceled(true);
                event.setCancellationResult(result);
                return;
            }
        }
        if (ConceptRules.special(event.getItemStack())
                || !event.getEntity().isShiftKeyDown() && MagneticBlocks.supports(event.getItemStack())) {
            // Bypass the creative-mode stack restoration in useItemOn. The cut is unique.
            event.setCanceled(true);
            event.setCancellationResult(ConceptRules.place(new net.minecraft.world.item.context.UseOnContext(
                    event.getEntity(),event.getHand(),event.getHitVec())));
            return;
        }
        Player p = event.getEntity();
        if (event.getHand() == InteractionHand.OFF_HAND) {
            boolean mainBlocksOffhand = ConceptBladeAttachment.isConceptBlade(p.getMainHandItem())
                    || p.getMainHandItem().getItem() instanceof AuthorBrushItem
                    || p.getMainHandItem().getItem() instanceof JsonTraitPaperItem;
            if (!mainBlocksOffhand && ConceptBladeAttachment.isAttached(p.getOffhandItem()) && !p.isShiftKeyDown()) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                if (p instanceof ServerPlayer sp) {
                    openAimedDissection(sp,event.getPos());
                }
            }
            return;
        }
        if (ConceptBladeAttachment.isConceptBlade(p.getMainHandItem())) {
            if (!p.isShiftKeyDown()) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                if (p instanceof ServerPlayer sp) {
                    openAimedDissection(sp,event.getPos());
                }
            } else if (!p.getOffhandItem().isEmpty() && isDissectableItemStack(p.getOffhandItem())) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
                if (p instanceof ServerPlayer sp) {
                    openOffhandDissection(sp);
                }
            } else {
                event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);
                if (ConceptBladeAttachment.isAttached(p.getMainHandItem())) {
                    event.setUseItem(net.neoforged.neoforge.common.util.TriState.FALSE);
                }
            }
            return;
        }
        boolean holdingPaper = p.getMainHandItem().getItem() instanceof JsonTraitPaperItem
                || p.getOffhandItem().getItem() instanceof JsonTraitPaperItem;
        if (!holdingPaper && isConceptOverrideOnlyActive(p) && p.isShiftKeyDown()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (p instanceof ServerPlayer sp) {
                openAimedDissection(sp,event.getPos());
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (ConceptRules.special(event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(ConceptRules.use(event.getEntity(),event.getHand()).getResult());
            return;
        }
        Player p = event.getEntity();
        if (event.getHand() == InteractionHand.OFF_HAND) {
            boolean mainBlocksOffhand = ConceptBladeAttachment.isConceptBlade(p.getMainHandItem())
                    || p.getMainHandItem().getItem() instanceof AuthorBrushItem
                    || p.getMainHandItem().getItem() instanceof JsonTraitPaperItem;
            if (!mainBlocksOffhand && ConceptBladeAttachment.isAttached(p.getOffhandItem()) && !p.isShiftKeyDown()) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.sidedSuccess(p.level().isClientSide));
                if (p instanceof ServerPlayer sp) {
                    handleRightClick(sp);
                }
            }
            return;
        }
        if (p.getMainHandItem().getItem() instanceof ConceptKnifeItem) {
            return;
        }
        if (ConceptBladeAttachment.isAttached(p.getMainHandItem())) {
            event.setCanceled(true);
            if (!p.isShiftKeyDown()) {
                event.setCancellationResult(InteractionResult.sidedSuccess(p.level().isClientSide));
                if (p instanceof ServerPlayer sp) {
                    handleRightClick(sp);
                }
            } else {
                event.setCancellationResult(InteractionResult.CONSUME);
                if (p instanceof ServerPlayer sp && !sp.getOffhandItem().isEmpty() && isDissectableItemStack(sp.getOffhandItem())) {
                    openOffhandDissection(sp);
                }
            }
            return;
        }
        if (!(p instanceof ServerPlayer sp)) {
            return;
        }
        boolean holdingPaper = sp.getMainHandItem().getItem() instanceof JsonTraitPaperItem
                || sp.getOffhandItem().getItem() instanceof JsonTraitPaperItem;
        if (!holdingPaper && isConceptOverrideOnlyActive(sp) && sp.isShiftKeyDown()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            handleRightClick(sp);
        }
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        Player player = event.getEntity();
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        if (isUsingConceptKnife(sp)) {
            event.setCanceled(true);
            if (BladeRules.intercept(sp)) return;
            long now = sp.level().getGameTime();
            long last = sp.getPersistentData().getLong("abovethememe:last_block_slice_tick");
            if (now - last >= 4L) {
                sp.getPersistentData().putLong("abovethememe:last_block_slice_tick", now);
                BlockSliceProcessor.sliceBlocksAlongPlane(sp.serverLevel(), sp, event.getPos(), detectForm(sp), sp.isShiftKeyDown());
            }
            return;
        }
        // Anomaly acquisition: hitting unbreakable blocks with bare hands/normal tools
        float destroySpeed = sp.level().getBlockState(event.getPos()).getDestroySpeed(sp.level(), event.getPos());
        if (destroySpeed < 0.0f) {
            recordResonanceHit(sp, Vec3.atCenterOf(event.getPos()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingDamageForResonance(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (event.getSource().getEntity() instanceof ServerPlayer sp && !hasConceptKnifeInInventory(sp)) {
            LivingEntity victim = event.getEntity();
            if (event.getNewDamage() <= 0.1f || (victim.getMaxHealth() >= 500.0f && event.getNewDamage() <= victim.getMaxHealth() * 0.01f)) {
                recordResonanceHit(sp, victim.position().add(0, victim.getBbHeight() * 0.5, 0));
            }
        }
    }

    private static void recordResonanceHit(ServerPlayer sp, Vec3 pos) {
        if (hasConceptKnifeInInventory(sp)) {
            return;
        }
        SeveredCapabilityProvider.get(sp).ifPresent(cap -> {
            int hits = cap.getResonanceHits() + 1;
            cap.setResonanceHits(hits);
            if (hits >= ServerConfig.ACQUIRE_RESONANCE_THRESHOLD.get()) {
                cap.setResonanceHits(0);
                ServerLevel sl = sp.serverLevel();
                sl.sendParticles(ParticleTypes.PORTAL, pos.x, pos.y, pos.z, 35, 0.4, 0.6, 0.4, 0.15);
                sl.playSound(null, sp.blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 0.8f, 1.8f);
                ItemEntity drop = new ItemEntity(sl, pos.x, pos.y, pos.z, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                drop.setPickUpDelay(5);
                sl.addFreshEntity(drop);
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.acquired")
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD), true);
            }
        });
    }

    /**
     * Concept Knife direct cuts slice through Creative / invulnerable protection (concept > invincibility),
     * while still respecting Spectator mode and (optionally) server PvP rules against other players.
     */
    public static boolean canConceptKnifeCut(@Nullable ServerPlayer actor, @Nullable LivingEntity target) {
        if (target == null || !target.isAlive() || target.isRemoved()
                || (target instanceof ImpostorEntity imp && imp.isMelting())) {
            return false;
        }
        if (target instanceof Player tp) {
            if (tp.isSpectator()) {
                return false;
            }
            if (actor != null && actor != tp && ServerConfig.RESPECT_VANILLA_PVP_FOR_CONCEPT_EFFECTS.get()
                    && !actor.canHarmPlayer(tp)) {
                return false;
            }
        }
        return true;
    }

    public static boolean canPlayerConceptAttack(@Nullable ServerPlayer actor, @Nullable LivingEntity target) {
        if (target == null || !target.isAlive() || target.isRemoved()) {
            return false;
        }
        if (target instanceof Player tp) {
            if (tp.isSpectator()) {
                return false;
            }
            if (actor != null && actor != tp && ServerConfig.RESPECT_VANILLA_PVP_FOR_CONCEPT_EFFECTS.get()
                    && !actor.canHarmPlayer(tp)) {
                return false;
            }
        }
        return true;
    }

    public static void handleAirLeftClick(ServerPlayer player) {
        if (BladeRules.intercept(player)) return;
        if (!player.isCreative() && !consumeActionCooldown(player, "abovethememe:air_slash_cd", 4)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        BorrowedForm form = detectForm(player);
        double reach = switch (form) {
            case LONG_REACH -> 20.0;
            case PROJECTILE_RAY -> 26.0;
            case BARE_HAND -> 7.0;
            default -> 14.0;
        };

        if (com.abovethememe.core.authorbrush.VoidPrisonManager.tryBreakOwnPrisonWithMeta(player, "OOB-概念刀")) {
            emitSlashVisual(level, player, reach);
            return;
        }

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(reach));

        // 1. Wide spatial slash cleave + direct raycast priority
        AABB searchBox = player.getBoundingBox().expandTowards(look.scale(reach)).inflate(form == BorrowedForm.PAPER_WIDE ? 4.5 : 3.2);
        List<Entity> hits = level.getEntities(player, searchBox, e -> e.isAlive() && e != player
                && !(e instanceof Player p && p.isSpectator()));

        int cleaved = 0;
        Entity primaryDirect = null;
        double bestDist = reach + 1.0;
        for (Entity cand : hits) {
            AABB box = cand.getBoundingBox().inflate(0.65);
            if (box.clip(eye, end).isPresent()) {
                double d = cand.distanceTo(player);
                if (d < bestDist) {
                    bestDist = d;
                    primaryDirect = cand;
                }
            }
        }
        if (primaryDirect != null && dispatchLeftClickTarget(player, primaryDirect, form)) {
            cleaved++;
        } else if (primaryDirect == null) {
            // Direct crosshair hit on giant / super-boss up to 96m takes priority over ambient cone debris/projectiles
            LivingEntity giantTarget = findAimedGiantLiving(level, player, 96.0);
            if (giantTarget != null && dispatchLeftClickTarget(player, giantTarget, form)) {
                Vec3 mid = eye.add(look.scale(Math.min(18.0, Math.max(4.0, giantTarget.distanceTo(player) * 0.4))));
                ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                        mid.x, mid.y, mid.z,
                        (float) look.x, (float) look.y, (float) look.z,
                        0.0f, 1.0f, 0.0f,
                        7.5f, 0xFFFF44CC, ConceptSlashPacket.STYLE_WORLD_LAW_CUT
                ));
                return;
            }
        }

        double minCos = Math.cos(Math.toRadians(form == BorrowedForm.PAPER_WIDE ? 85.0 : 60.0));
        int maxTargets = form == BorrowedForm.PAPER_WIDE ? 8 : 6;
        for (Entity cand : hits) {
            if (cand == primaryDirect || cleaved >= maxTargets) {
                continue;
            }
            Vec3 dir = cand.position().add(0, cand.getBbHeight() * 0.5, 0).subtract(eye);
            if (dir.length() <= reach && dir.lengthSqr() > 1e-4 && look.dot(dir.normalize()) >= minCos) {
                if (dispatchLeftClickTarget(player, cand, form)) {
                    cleaved++;
                }
            }
        }

        // 2. If sneaking with no target in front, sever player UI curses & cooldowns
        if (player.isShiftKeyDown() && cleaved == 0) {
            severPlayerUiCurseAndCooldown(player);
        }

        if (cleaved > 0) {
            emitSlashVisual(level, player, reach);
            return;
        }

        if (com.abovethememe.core.authorbrush.VoidPrisonManager.tryBreakPrisonByMetaRay(player, reach, "OOB-概念刀")) {
            emitSlashVisual(level, player, reach);
            return;
        }

        // 3. Slice nearby enemy projectiles
        for (Entity cand : hits) {
            if (cand instanceof Projectile proj && proj.getOwner() != player) {
                level.sendParticles(ParticleTypes.END_ROD, proj.getX(), proj.getY(), proj.getZ(), 6, 0.2, 0.2, 0.2, 0.04);
                proj.discard();
            }
        }
        emitSlashVisual(level, player, reach);
    }

    public static void handleEntityLeftClick(ServerPlayer player, Entity rawTarget) {
        if (BladeRules.intercept(player)) return;
        BorrowedForm form = detectForm(player);
        dispatchLeftClickTarget(player, rawTarget, form);
        emitSlashVisual(player.serverLevel(), player, 10.0);
    }

    private static boolean dispatchLeftClickTarget(ServerPlayer player, Entity rawTarget, BorrowedForm form) {
        ServerLevel level = player.serverLevel();
        Entity unwrapped = EntityUtils.unwrapPart(rawTarget);
        if (unwrapped == null || !unwrapped.isAlive()) {
            return false;
        }
        if (unwrapped instanceof ItemEntity itemEntity) {
            return ConceptRecipeSplitter.trySplitItemEntity(level, itemEntity);
        }
        if (unwrapped instanceof SpatialRiftEntity rift) {
            severSpatialRift(level, player, rift);
            return true;
        }
        if (unwrapped instanceof com.abovethememe.entity.DayunTruckEntity truck) {
            com.abovethememe.core.dayun.DayunManager.forceFoldTruckByKnife(level, truck, player);
            return true;
        }
        // A shell still has a living host. Only MEME-007 itself is subject to execution.
        if (unwrapped instanceof LivingEntity living && !(living instanceof ImpostorEntity)) {
            var mCap = MimicryCapabilityProvider.get(living).orElse(null);
            if (mCap != null && mCap.isShell() && !mCap.isExposed()) {
                ImpostorManager.markShellExposed(level, living, mCap);
                player.displayClientMessage(Component.literal("✦ 概念刀斩开了空壳生物的虚假外衣！已强制标为 [已证伪]。")
                        .withStyle(ChatFormatting.AQUA), true);
                return true;
            }
        }
        if (unwrapped instanceof EndCrystal crystal) {
            if (!crystal.getPersistentData().getBoolean(BlockPhysicsTraitHandler.TAG_SEVERED_EXPLOSIVE)) {
                severEndCrystalExplosive(level, player, crystal);
                return true;
            }
            level.sendParticles(ParticleTypes.END_ROD, crystal.getX(), crystal.getY() + 0.5, crystal.getZ(), 20, 0.4, 0.4, 0.4, 0.08);
            crystal.discard();
            level.playSound(null, crystal.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0f, 1.4f);
            return true;
        }
        if (unwrapped instanceof Projectile proj) {
            level.sendParticles(ParticleTypes.END_ROD, proj.getX(), proj.getY(), proj.getZ(), 6, 0.15, 0.15, 0.15, 0.03);
            proj.discard();
            return true;
        }
        if (unwrapped instanceof LivingEntity living) {
            bisectAndSeverLiving(player, living, form);
            return true;
        }
        return false;
    }

    public static void bisectAndSeverLiving(ServerPlayer player, LivingEntity target, BorrowedForm form) {
        // MEME-002 (10+) cuts through MEME-007 (5). Calling markExposed first would
        // refill the disguise to 30 HP and change the value of the severed bar.
        if (WorldConceptHandler.isActionFrozen(player) || !canConceptKnifeCut(player, target)) return;
        boolean impostor = target instanceof ImpostorEntity;
        boolean boss = !impostor && KnifeBossTargets.executes(target);
        boolean metaExecute = boss || player.isShiftKeyDown()
                || (impostor && AnomalyDepth.CONCEPT_KNIFE.outranks(AnomalyDepth.IMPOSTOR));
        target.invulnerableTime = 0;
        float cutFrac = metaExecute ? 1.0f : 0.5f;
        boolean split = !impostor && !boss;
        float cutHp = cutEntityHealthBar(player, target, form, cutFrac, split, split);
        if (cutHp > 0.0f && (split || !metaExecute)) showBisect(player, target, metaExecute);
    }

    private static void showBisect(ServerPlayer player, LivingEntity target, boolean metaExecute) {
        Vec3 look = player.getLookAngle().normalize();
        float rad = Math.max(2.6f, target.getBbWidth() * 2.4f);
        ModNetwork.sendToTracking(target.isRemoved() ? player : target, new ConceptSlashPacket(
                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                (float) look.x, 0.0f, (float) look.z,
                0.0f, 1.0f, 0.0f,
                metaExecute ? rad * 1.45f : rad,
                metaExecute ? 0xFFFF3366 : 0xFF77EEFF,
                ConceptSlashPacket.STYLE_BISECT_EXECUTION
        ));
        if (metaExecute) {
            player.serverLevel().playSound(null, target.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 1.1f, 1.55f);
            player.displayClientMessage(Component.literal("✦ [概念抹杀·绝斩] 已一刀切断「")
                    .append(target instanceof ImpostorEntity ? target.getType().getDescription() : Component.literal(target.getDisplayName().getString()))
                    .append("」的存在线！").withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
    }

    /** Resolve the original cut once. No new aim/attack check or health sampling on thaw. */
    static float executeFullCut(ServerLevel level, LivingEntity target, @Nullable ServerPlayer cutter,
                                float hp, float max) {
        if (target instanceof Player || !target.isAlive()
                || (target instanceof ImpostorEntity imp && imp.isMelting())) return 0;
        target.setLastHurtByPlayer(cutter);
        ModMechanicSeverHandler.forceConceptKill(target, cutter != null
                ? level.damageSources().playerAttack(cutter) : level.damageSources().generic());
        if (target.isAlive()) return 0;
        dropHealthBar(level, target, 1.0f, hp, max, 0);
        if (cutter != null) showBisect(cutter, target, true);
        return hp;
    }

    public static float cutEntityHealthBar(ServerPlayer player, LivingEntity target, BorrowedForm form,
                                           float cutFraction, boolean allowSplit, boolean allowAutoPeel) {
        if (!Float.isFinite(cutFraction) || WorldConceptHandler.isActionFrozen(player) || !canConceptKnifeCut(player, target)) {
            return 0.0f;
        }
        ServerLevel level = player.serverLevel();
        ISeveredCapability cap = SeveredCapabilityProvider.get(target).orElse(null);

        float clampedFrac = Math.max(0.05f, Math.min(1.0f, cutFraction));
        float beforeMax = Math.max(1.0f, target.getMaxHealth());
        float beforeHp = target.getHealth();
        float selected = SeveredHealthBarItem.previewCut(beforeHp, clampedFrac);
        if (selected <= 0) return 0;
        boolean execute = selected >= beforeHp
                && (target instanceof ImpostorEntity || KnifeBossTargets.executes(target));

        // An execution reserves a single bar. Ordinary cuts accumulate damage until thaw.
        if (cap != null && (cap.getTimeFreezeTicks() > 0 || WorldConceptHandler.isInsideActiveTimeStop(level, target))) {
            if (target.getPersistentData().hasUUID(WorldConceptHandler.TAG_FROZEN_EXECUTION)) return 0;
            float pending = allowSplit ? Math.max(4.0f, beforeHp * clampedFrac) : selected;
            cap.addDelayedBurstDamage(pending);
            if (execute) WorldConceptHandler.rememberExecution(target, player);
            level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 10, 0.3, 0.3, 0.3, 0.05);
            level.playSound(null, target.blockPosition(), SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.9f, 1.8f);
            return pending;
        }

        if (execute) {
            return executeFullCut(level, target, player, beforeHp, beforeMax);
        }

        // Physical bisection halves both pools. A precision cut removes the selected
        // amount from each, even if only a sliver of the target's health remains.
        float afterHp = allowSplit ? beforeHp * (1.0f - clampedFrac) : beforeHp - selected;
        if (allowSplit && (clampedFrac >= 0.99f || beforeHp <= 2.0f || afterHp <= 0.5f)) afterHp = 0;
        if (cap != null) {
            cap.setBypassDamageCapUntilTick(level.getGameTime() + 3);
            double keepRatio = allowSplit ? 1.0 - clampedFrac : 1.0 - (double) selected / beforeMax;
            double factor = afterHp <= 0 ? 0.005 : Math.max(0.005, cap.getMaxHealthCutFactor() * keepRatio);
            cap.setMaxHealthCutFactor(factor);
            applyHealthModifier(target.getAttribute(Attributes.MAX_HEALTH), factor);
        }

        final float finalAfterHp = Math.min(target.getMaxHealth(), afterHp);
        ModMechanicSeverHandler.runWithArcaneBypass(target, () -> {
            target.setLastHurtByPlayer(player);
            if (finalAfterHp <= 0.0f) {
                ModMechanicSeverHandler.forceConceptKill(target, level.damageSources().playerAttack(player));
            } else {
                target.setHealth(finalAfterHp);
                if (target instanceof Player tp && ModMechanicSeverHandler.isArcaneProtectedPlayer(tp)) {
                    ModMechanicSeverHandler.suppressArcaneProtection(tp, 100L, finalAfterHp, false);
                }
            }
        });

        float afterMaxNow = Math.max(1.0f, target.getMaxHealth());
        float realCutHp = allowSplit
                ? Math.max(1.0f, Math.max(beforeHp - finalAfterHp, beforeMax - afterMaxNow))
                : selected;
        dropHealthBar(level, target, clampedFrac, realCutHp, beforeMax, afterMaxNow);

        if (allowAutoPeel && cap != null && (form == BorrowedForm.SHEARS_PRECISE || level.random.nextFloat() < 0.75f)) {
            int chosen = nextAvailableTraitBit(cap);
            if (chosen != 0) {
                peelSpecificJsonTrait(level, target, cap, chosen, null);
            }
        }

        if (allowSplit && cap != null && target.isAlive()) {
            EntitySliceProcessor.handleLivingPhysicalSplit(level, player, target, cap, form);
        }

        if (cap != null) {
            SeveredCapabilityProvider.syncToPersistentData(target, cap);
            syncSever(target);
        }

        Vec3 slashNorm = BlockSliceProcessor.computeCutNormal(player, form);
        Vec3 lookDir = player.getLookAngle().normalize();
        ModNetwork.sendToTracking(target, new ConceptSlashPacket(
                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                (float) lookDir.x, (float) lookDir.y, (float) lookDir.z,
                (float) slashNorm.x, (float) slashNorm.y, (float) slashNorm.z,
                Math.max(2.2f, target.getBbWidth() * 2.0f),
                0xFFFF55CC
        ));
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 2, 0.2, 0.2, 0.2, 0.0);
        level.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 1.5f);
        return realCutHp;
    }

    private static void dropHealthBar(ServerLevel level, LivingEntity target, float clampedFrac, float realCutHp,
                                      float beforeMax, float afterMaxNow) {
        boolean isBoss = com.abovethememe.core.sin.SinScoreTracker.isBossEntity(target);
        int barColor = isBoss ? 0xCC22FF : (beforeMax >= 100.0f ? 0xFFAA22 : 0xE5253A);

        // A slain impostor's bar belongs to MEME-007, never the player it copied.
        String sourceName = target.getDisplayName().getString();
        if (target instanceof ImpostorEntity imp && !imp.isAlive()) {
            imp.revealOnConceptDeath(level);
            sourceName = imp.getType().getDescription().getString();
        }
        ItemStack barStack = SeveredHealthBarItem.create(sourceName, realCutHp, beforeMax, barColor);
        ItemEntity barDrop = new ItemEntity(level, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), barStack);
        barDrop.setPickUpDelay(5);
        barDrop.setDeltaMovement((level.random.nextDouble() - 0.5) * 0.28, 0.34, (level.random.nextDouble() - 0.5) * 0.28);
        level.addFreshEntity(barDrop);

        ModNetwork.sendToTracking(target, new BossBarSplitPacket(
                target.getId(), sourceName, clampedFrac, realCutHp, afterMaxNow, barColor
        ));
    }

    public static float restoreHealthBarCut(LivingEntity target, float restoreHp) {
        if (target == null || !target.isAlive() || restoreHp <= 0.0f) {
            return 0.0f;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(target).orElse(null);
        if (cap == null || cap.getMaxHealthCutFactor() >= 1.0) {
            return 0.0f;
        }
        AttributeInstance maxHpAttr = target.getAttribute(Attributes.MAX_HEALTH);
        if (maxHpAttr == null) {
            return 0.0f;
        }
        // Older resurrection snapshots could keep the coefficient but lose its transient modifier.
        if (Port.getModifier(maxHpAttr, BISECT_HP_UUID) == null) {
            cap.setMaxHealthCutFactor(1.0);
            syncAndPersist(target, cap);
            return 0.0f;
        }
        double curFactor = Math.max(0.005, cap.getMaxHealthCutFactor());
        // Vanilla clamps MAX_HEALTH to at least 1. Reading the clamped maximum and
        // dividing by the factor would turn a 2 HP body cut to 25% into a 4 HP one.
        Port.removeModifier(maxHpAttr, BISECT_HP_UUID);
        double origMax = Math.max(1.0, target.getMaxHealth());
        double curMax = origMax * curFactor;
        double missingHp = Math.max(0.0, origMax - curMax);
        float usedForCut = (float) Math.min(restoreHp, missingHp);
        double nextFactor = Math.min(1.0, (curMax + usedForCut) / origMax);
        if (missingHp - usedForCut < 0.0001) nextFactor = 1.0;
        applyHealthModifier(maxHpAttr, nextFactor);
        cap.setMaxHealthCutFactor(nextFactor);
        syncAndPersist(target, cap);
        target.heal(usedForCut);
        return usedForCut;
    }

    static int nextAvailableTraitBit(ISeveredCapability cap) {
        int[] order = {
                ISeveredCapability.TRAIT_IMMUNITIES,
                ISeveredCapability.TRAIT_PHYSICS,
                ISeveredCapability.TRAIT_ATTRIBUTES,
                ISeveredCapability.TRAIT_LOOT_TABLE,
                ISeveredCapability.TRAIT_AI_GOALS,
                ISeveredCapability.TRAIT_MODEL_TEXTURE
        };
        for (int bit : order) {
            if (!cap.hasSeveredTrait(bit)) {
                return bit;
            }
        }
        return 0;
    }

    static boolean peelSpecificJsonTrait(ServerLevel level, LivingEntity target, ISeveredCapability cap,
                                                 int chosen, @Nullable ServerPlayer receiver) {
        if (chosen == 0 || cap.hasSeveredTrait(chosen)) {
            return false;
        }
        if (chosen == ISeveredCapability.TRAIT_PHYSICS) EntityReturn.rememberBody(target, "core:" + chosen);
        cap.addSeveredTrait(chosen);

        ItemStack paper;
        if (chosen == ISeveredCapability.TRAIT_ATTRIBUTES) {
            double stolenAtk = 0.0;
            AttributeInstance atkAttr = target.getAttribute(Attributes.ATTACK_DAMAGE);
            if (atkAttr != null) {
                stolenAtk = Math.max(0.0, atkAttr.getValue());
                if (Port.getModifier(atkAttr, SEVER_ATK_UUID) == null) {
                    atkAttr.addTransientModifier(Port.modifier(SEVER_ATK_UUID, "Severed Attack", -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                }
            }
            double stolenArmor = 0.0;
            AttributeInstance armor = target.getAttribute(Attributes.ARMOR);
            if (armor != null) {
                stolenArmor = Math.max(0.0, armor.getValue());
                if (Port.getModifier(armor, SEVER_ARMOR_UUID) == null) {
                    armor.addTransientModifier(Port.modifier(SEVER_ARMOR_UUID, "Severed Armor", -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                }
            }
            AttributeInstance tough = target.getAttribute(Attributes.ARMOR_TOUGHNESS);
            if (tough != null && Port.getModifier(tough, SEVER_TOUGH_UUID) == null) {
                tough.addTransientModifier(Port.modifier(SEVER_TOUGH_UUID, "Severed Toughness", -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
            AttributeInstance kb = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
            if (kb != null && Port.getModifier(kb, SEVER_KB_UUID) == null) {
                kb.addTransientModifier(Port.modifier(SEVER_KB_UUID, "Severed KnockbackRes", -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
            double stolenSpeed = 0.0;
            AttributeInstance speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) {
                stolenSpeed = Math.max(0.0, speed.getValue() * 0.65);
                if (Port.getModifier(speed, SEVER_SPEED_UUID) == null) {
                    double speedDelta = target instanceof Player ? -0.80 : -1.0;
                    speed.addTransientModifier(Port.modifier(SEVER_SPEED_UUID, "Severed Speed", speedDelta, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                }
            }
            AttributeInstance follow = target.getAttribute(Attributes.FOLLOW_RANGE);
            if (follow != null && Port.getModifier(follow, SEVER_FOLLOW_UUID) == null) {
                follow.addTransientModifier(Port.modifier(SEVER_FOLLOW_UUID, "Severed Follow", -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
            paper = JsonTraitPaperItem.createStatTraitPaper(target.getDisplayName().getString(), stolenAtk, stolenArmor, stolenSpeed);
            CompoundTag statTag = StackData.getOrCreateTag(paper);
            statTag.putDouble(JsonTraitPaperItem.TAG_STEAL_ATK, Math.max(0.0, Math.min(200.0, stolenAtk)));
            statTag.putDouble(JsonTraitPaperItem.TAG_STEAL_ARMOR, Math.max(0.0, Math.min(40.0, stolenArmor)));
            statTag.putDouble(JsonTraitPaperItem.TAG_STEAL_SPEED, Math.max(0.0, Math.min(0.18, stolenSpeed)));
        } else if (chosen == ISeveredCapability.TRAIT_MODEL_TEXTURE) {
            ResourceLocation typeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
            paper = JsonTraitPaperItem.createModelTexturePaper(
                    typeId, target.getDisplayName().getString(), JsonTraitPaperItem.extractSafeAppearanceNbt(target));
        } else if (chosen == ISeveredCapability.TRAIT_IMMUNITIES) {
            paper = JsonTraitPaperItem.createImmunityTraitPaper(
                    target.getDisplayName().getString(), detectEntityImmunityFlags(target));
        } else {
            if (chosen == ISeveredCapability.TRAIT_AI_GOALS && target instanceof Mob mob) {
                mob.setTarget(null);
                mob.getNavigation().stop();
                ResourceLocation lootId = mob.getLootTable().location();
                paper = JsonTraitPaperItem.createTraitPaper(chosen, target.getDisplayName().getString(), lootId);
            } else if (chosen == ISeveredCapability.TRAIT_PHYSICS) {
                boolean wasFlier = isZeroGOrFlyingEntity(target);
                target.setNoGravity(false);
                ResourceLocation lootId = target instanceof Mob mob ? mob.getLootTable().location() : target.getType().getDefaultLootTable().location();
                if (wasFlier) {
                    paper = JsonTraitPaperItem.createTraitPaper(chosen, target.getDisplayName().getString(), lootId);
                    StackData.getOrCreateTag(paper).putString(JsonTraitPaperItem.TAG_KEY_ID, "physics_zero_g");
                    StackData.getOrCreateTag(paper).putString(JsonTraitPaperItem.TAG_DISPLAY_LABEL, "无重力浮空 (Zero-G Hover)");
                } else {
                    paper = JsonTraitPaperItem.createGenericConceptPaper(
                            ISeveredCapability.TRAIT_PHYSICS, "physics_gravity",
                            "重力概念 (Gravity)", target.getDisplayName().getString());
                    DirectionRules.transferGravity(target,paper);
                }
                if (target instanceof Player pl) {
                    if (wasFlier) {
                        pl.getAbilities().flying = false;
                        pl.getAbilities().mayfly = false;
                        pl.onUpdateAbilities();
                        pl.getPersistentData().putBoolean("abovethememe:severed_flight", true);
                        Vec3 dv = pl.getDeltaMovement();
                        pl.setDeltaMovement(dv.x, -0.35, dv.z);
                        pl.hurtMarked = true;
                    } else {
                        pl.getPersistentData().remove("abovethememe:severed_flight");
                        AttributeInstance grav = pl.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.GRAVITY);
                        if (grav != null && Port.getModifier(grav, SpaceTimeSeverHandler.PLAYER_ZERO_G_UUID) == null) {
                            grav.addTransientModifier(Port.modifier(
                                    SpaceTimeSeverHandler.PLAYER_ZERO_G_UUID, "Concept Knife ZeroG", -0.92, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                        }
                    }
                }
            } else {
                ResourceLocation lootId = target instanceof Mob mob ? mob.getLootTable().location() : target.getType().getDefaultLootTable().location();
                paper = JsonTraitPaperItem.createTraitPaper(chosen, target.getDisplayName().getString(), lootId);
            }
        }
        giveOrDrop(level, target, receiver, EntityReturn.core(paper, target, chosen));
        ConceptSight.particles(level, ParticleTypes.ENCHANT, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 14, 0.4, 0.4, 0.4, 0.1);
        return true;
    }

    public static void restoreSeveredCoreTrait(LivingEntity target, ISeveredCapability cap, int traitBit) {
        if (target == null || cap == null) return;
        cap.removeSeveredTrait(traitBit);
        if (traitBit == ISeveredCapability.TRAIT_ATTRIBUTES) {
            for (var entry : new java.util.AbstractMap.SimpleEntry[]{
                    new java.util.AbstractMap.SimpleEntry<>(Attributes.ATTACK_DAMAGE, SEVER_ATK_UUID),
                    new java.util.AbstractMap.SimpleEntry<>(Attributes.ARMOR, SEVER_ARMOR_UUID),
                    new java.util.AbstractMap.SimpleEntry<>(Attributes.ARMOR_TOUGHNESS, SEVER_TOUGH_UUID),
                    new java.util.AbstractMap.SimpleEntry<>(Attributes.KNOCKBACK_RESISTANCE, SEVER_KB_UUID),
                    new java.util.AbstractMap.SimpleEntry<>(Attributes.MOVEMENT_SPEED, SEVER_SPEED_UUID),
                    new java.util.AbstractMap.SimpleEntry<>(Attributes.FOLLOW_RANGE, SEVER_FOLLOW_UUID)
            }) {
                AttributeInstance inst = target.getAttribute(com.abovethememe.port.Port.attribute((net.minecraft.world.entity.ai.attributes.Attribute) entry.getKey()));
                if (inst != null) {
                    Port.removeModifier(inst, (UUID) entry.getValue());
                }
            }
        } else if (traitBit == ISeveredCapability.TRAIT_PHYSICS) {
            target.getPersistentData().remove("abovethememe:severed_flight");
            if (target instanceof Player pl && pl.isCreative()) {
                pl.getAbilities().mayfly = true;
                pl.onUpdateAbilities();
            }
            AttributeInstance grav = target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.GRAVITY);
            if (grav != null) {
                Port.removeModifier(grav, SpaceTimeSeverHandler.PLAYER_ZERO_G_UUID);
            }
        }
        SeveredCapabilityProvider.syncToPersistentData(target, cap);
        syncSever(target);
    }

    private static void applyHealthModifier(@Nullable AttributeInstance attr, double factor) {
        if (attr == null) return;
        if (Port.getModifier(attr, BISECT_HP_UUID) != null) Port.removeModifier(attr, BISECT_HP_UUID);
        if (factor < 1.0) {
            attr.addTransientModifier(Port.modifier(BISECT_HP_UUID, "Concept Knife Bisect",
                    Math.max(-0.995, factor - 1.0), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    public static void reapplyHealthBarCut(LivingEntity target, ISeveredCapability cap) {
        if (cap.getSplitDepth()>0 && cap.getSliceHalfSign()!=0) EntitySliceProcessor.halveAttackDamage(target);
        double factor = cap.getMaxHealthCutFactor();
        if (factor >= 1.0) return;
        AttributeInstance max = target.getAttribute(Attributes.MAX_HEALTH);
        if (max == null) return;
        // Older resurrected bodies saved full health together with the lethal coefficient.
        if (factor <= 0.005 && Port.getModifier(max, BISECT_HP_UUID) == null
                && target.getHealth() >= target.getMaxHealth() && target.getMaxHealth() > 1) {
            cap.setMaxHealthCutFactor(1.0);
            SeveredCapabilityProvider.syncToPersistentData(target, cap);
            return;
        }
        applyHealthModifier(max, factor);
        if (target.getHealth() > target.getMaxHealth()) target.setHealth(target.getMaxHealth());
    }

    public static void reapplySeveredTransientAttributes(LivingEntity target) {
        if (target == null || target.level().isClientSide) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(target).orElse(null);
        if (cap == null) {
            return;
        }
        reapplyHealthBarCut(target, cap);
        if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_ATTRIBUTES)) {
            double speedDelta = target instanceof Player ? -0.80 : -1.0;
            reapplyTransientZeroMod(target.getAttribute(Attributes.ATTACK_DAMAGE), SEVER_ATK_UUID, "Severed Attack", -1.0);
            reapplyTransientZeroMod(target.getAttribute(Attributes.ARMOR), SEVER_ARMOR_UUID, "Severed Armor", -1.0);
            reapplyTransientZeroMod(target.getAttribute(Attributes.ARMOR_TOUGHNESS), SEVER_TOUGH_UUID, "Severed Toughness", -1.0);
            reapplyTransientZeroMod(target.getAttribute(Attributes.KNOCKBACK_RESISTANCE), SEVER_KB_UUID, "Severed KnockbackRes", -1.0);
            reapplyTransientZeroMod(target.getAttribute(Attributes.MOVEMENT_SPEED), SEVER_SPEED_UUID, "Severed Speed", speedDelta);
            reapplyTransientZeroMod(target.getAttribute(Attributes.FOLLOW_RANGE), SEVER_FOLLOW_UUID, "Severed Follow", -1.0);
        }
        if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS) && target instanceof Player pl
                && !pl.getPersistentData().getBoolean("abovethememe:severed_flight")) {
            reapplyTransientZeroMod(pl.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.GRAVITY),
                    SpaceTimeSeverHandler.PLAYER_ZERO_G_UUID, "Concept Knife ZeroG", -0.92);
        }
        for (String key : cap.getSeveredKeys()) {
            if (key.startsWith("attr:")) {
                ResourceLocation id = ResourceLocation.tryParse(key.substring(5));
                net.minecraft.world.entity.ai.attributes.Attribute attr = id != null
                        ? net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.get(id) : null;
                if (attr != null && target.getAttributes().hasAttribute(com.abovethememe.port.Port.attribute(attr))) {
                    UUID modUuid = UUID.nameUUIDFromBytes(
                            ("abovethememe:sever_mod_attr:" + id).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    reapplyTransientZeroMod(target.getAttribute(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attr)), modUuid, "Severed Mod Attribute", -1.0);
                }
            }
        }
    }

    private static void reapplyTransientZeroMod(@Nullable AttributeInstance inst, UUID id, String name, double amount) {
        if (inst != null && Port.getModifier(inst, id) == null) {
            inst.addTransientModifier(Port.modifier(id, name, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    static void giveOrDrop(ServerLevel level, LivingEntity source, @Nullable ServerPlayer receiver, ItemStack item) {
        giveOrDrop(level,source,receiver,item,-1);
    }

    // The food callback returns before vanilla replaces the held stack with its remainder.
    static void returnFromMeal(ServerLevel level, LivingEntity eater, ItemStack item) {
        var receiver=eater instanceof ServerPlayer player && player.isAlive() ? player : null;
        giveOrDrop(level,eater,receiver,item,receiver==null ? -1 : receiver.getInventory().selected);
    }

    private static void giveOrDrop(ServerLevel level,LivingEntity source,@Nullable ServerPlayer receiver,
                                   ItemStack item,int reserved) {
        if (item.isEmpty()) {
            return;
        }
        ItemStack remaining = item.copy();
        if (receiver != null) {
            if (GraftWeave.sheet(item) && CutOrigin.read(ConceptRules.data(item))!=null)
                com.abovethememe.yulong.FieldLog.cut(receiver);
            // Skip any severed inventory slots so items never vanish into Void-locked slots
            var inv = receiver.getInventory();
            for (int s = 0; s < 36 && !remaining.isEmpty(); s++) {
                if (s==reserved || HudConceptHandler.isInventorySlotSevered(receiver, s)) continue;
                ItemStack existing = inv.getItem(s);
                if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, remaining)
                        && existing.getCount() < existing.getMaxStackSize()) {
                    int take = Math.min(remaining.getCount(), existing.getMaxStackSize() - existing.getCount());
                    existing.grow(take);
                    remaining.shrink(take);
                }
            }
            for (int s = 0; s < 36 && !remaining.isEmpty(); s++) {
                if (s==reserved || HudConceptHandler.isInventorySlotSevered(receiver, s)) continue;
                if (inv.getItem(s).isEmpty()) {
                    inv.setItem(s, remaining.copy());
                    remaining.setCount(0);
                    break;
                }
            }
            if (remaining.isEmpty()) {
                return;
            }
            if (receiver.getOffhandItem().isEmpty()) {
                receiver.setItemInHand(InteractionHand.OFF_HAND, remaining);
                return;
            }
        }
        ItemEntity drop = new ItemEntity(level, source.getX(), source.getY() + source.getBbHeight() * 0.6, source.getZ(), remaining);
        drop.setPickUpDelay(4);
        drop.setDeltaMovement((level.random.nextDouble() - 0.5) * 0.25, 0.34, (level.random.nextDouble() - 0.5) * 0.25);
        level.addFreshEntity(drop);
    }

    private static boolean safeCanBeAffected(LivingEntity target, MobEffectInstance eff) {
        try {
            return target.canBeAffected(eff);
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static boolean safeIsInvulnerableTo(LivingEntity target, net.minecraft.world.damagesource.DamageSource source) {
        try {
            return target.isInvulnerableTo(source);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static String detectEntityImmunityFlags(LivingEntity target) {
        if (target == null) {
            return "none";
        }
        List<String> flags = new ArrayList<>();
        if (target.fireImmune() || safeIsInvulnerableTo(target, target.damageSources().inFire())) {
            flags.add("fire");
        }
        if (target.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD) || target instanceof Spider
                || target instanceof WitherBoss || target instanceof EnderDragon
                || !safeCanBeAffected(target, new MobEffectInstance(MobEffects.POISON, 20))) {
            flags.add("poison");
        }
        if (target instanceof WitherBoss || target instanceof WitherSkeleton || target instanceof EnderDragon
                || !safeCanBeAffected(target, new MobEffectInstance(MobEffects.WITHER, 20))) {
            flags.add("wither");
        }
        if (target.canBreatheUnderwater() || target instanceof Drowned
                || target instanceof Guardian || target instanceof WaterAnimal
                || safeIsInvulnerableTo(target, target.damageSources().drown())) {
            flags.add("drown");
        }
        if (target.getType().is(net.minecraft.tags.EntityTypeTags.FALL_DAMAGE_IMMUNE)
                || target instanceof IronGolem || target instanceof SnowGolem || target instanceof Blaze
                || target instanceof Chicken || target instanceof Cat || target instanceof FlyingMob
                || target instanceof EnderDragon
                || target instanceof net.minecraft.world.entity.monster.MagmaCube
                || target.getAttributes().hasAttribute(Attributes.FLYING_SPEED)
                || safeIsInvulnerableTo(target, target.damageSources().fall())) {
            flags.add("fall");
        }
        if (target instanceof Witch || safeIsInvulnerableTo(target, target.damageSources().magic())) {
            flags.add("magic");
        }
        if (target.getType().is(net.minecraft.tags.EntityTypeTags.FREEZE_IMMUNE_ENTITY_TYPES)
                || target instanceof Stray || target instanceof SnowGolem || target instanceof PolarBear
                || safeIsInvulnerableTo(target, target.damageSources().freeze())) {
            flags.add("freeze");
        }
        if (target instanceof Warden || target instanceof IronGolem
                || (target.getAttributes().hasAttribute(Attributes.KNOCKBACK_RESISTANCE)
                && target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) >= 0.99)) {
            flags.add("knockback");
        }
        if (!(target instanceof WitherBoss) && !(target instanceof EnderDragon)
                && safeIsInvulnerableTo(target, target.damageSources().explosion(null, null))) {
            flags.add("explosion");
        }
        if (safeIsInvulnerableTo(target, target.damageSources().arrow(null, null))) {
            flags.add("projectile");
        }
        return flags.isEmpty() ? "none" : String.join(",", flags);
    }

    public static String describeImmunityFlags(String flags) {
        if (flags == null || flags.isEmpty() || "none".equals(flags)) {
            return "无特殊免疫（剥离后仍可破除无敌帧）";
        }
        List<String> names = new ArrayList<>();
        for (String f : flags.split(",")) {
            switch (f.trim()) {
                case "fire" -> names.add("防火/熔岩");
                case "poison" -> names.add("免剧毒");
                case "wither" -> names.add("免凋零");
                case "drown" -> names.add("水下不溺水");
                case "fall" -> names.add("免摔落");
                case "magic" -> names.add("85%魔抗");
                case "freeze" -> names.add("免冻伤");
                case "knockback" -> names.add("完全抗击退");
                case "explosion" -> names.add("防爆");
                case "projectile" -> names.add("防弹射物");
                default -> {
                }
            }
        }
        return names.isEmpty() ? "无特殊免疫" : String.join(" · ", names);
    }

    public static void openTraitDissectionScreen(ServerPlayer sp, LivingEntity target) {
        if (BladeRules.blind(sp)) return;
        if (BladeRules.inward(sp)) { openSelfDissectionScreen(sp); return; }
        ModNetwork.sendToPlayer(sp,describeTarget(sp,target));
    }

    static OpenTraitSeverScreenPacket describeTarget(ServerPlayer sp, LivingEntity target) {
        ISeveredCapability cap = SeveredCapabilityProvider.get(target).orElse(null);
        ResourceLocation regId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        String ns = regId != null ? regId.getNamespace() : "minecraft";
        float maxHp = Math.max(1.0f, target.getMaxHealth());
        float hp = Math.max(0.0f, target.getHealth());
        double cutFactor = cap != null ? cap.getMaxHealthCutFactor() : 1.0;
        boolean isBoss = com.abovethememe.core.sin.SinScoreTracker.isBossEntity(target);
        int barColor = isBoss ? 0xCC22FF : (maxHp >= 100.0f ? 0xFFAA22 : 0xE5253A);

        List<OpenTraitSeverScreenPacket.TraitEntry> entries = new ArrayList<>();

        entries.addAll(LivingEnchantments.entries(target));
        // 0a. Borrowed / Grafted Traits currently attached to this entity (including Block Traits!)
        if (cap != null) {
            appendBorrowedTraitEntries(target,cap, entries);
            // Transferred combat skills have their own validated, compact entries below.
            entries.removeIf(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_SELF_BORROWED
                    && ((e.keyId().startsWith("active_skill:") && !e.keyId().startsWith("active_skill:open_grafted_ui|"))
                    || e.keyId().startsWith("transfer_skill|")));
        }

        // 0a-2. Core Combat-Law Concepts (Attack / Defense / Invulnerability)
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0, "combat_law:attack",
                "[概念法则] 攻击概念 (Attack Power)",
                "切下令目标一切攻击伤害归零（无法造伤）；贴给自身/武器获得 +80% 伤害增幅！",
                cap != null && cap.hasSeveredKey(EntityConceptRulesHandler.KEY_SEVERED_ATTACK)));
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0, "combat_law:defense",
                "[概念法则] 防御概念 (Defense Shield)",
                "切下令目标承受 2.5 倍伤害并丧失抗性/吸收盾；贴给自身/护甲减伤 60%！",
                cap != null && cap.hasSeveredKey(EntityConceptRulesHandler.KEY_SEVERED_DEFENSE)));
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0, "combat_law:invuln",
                "[概念法则] 无敌帧概念 (I-Frames)",
                "切下令目标永久丧失受击无敌帧与伤害上限；贴给自身/护甲大幅延长无敌帧！",
                cap != null && cap.hasSeveredKey(EntityConceptRulesHandler.KEY_SEVERED_INVULN)));

        // 0b. Universal Modded Mechanics, Attributes, AI Goals & NBT Laws!
        entries.addAll(ModMechanicInspector.collectModTraitEntries(target, cap));

        // 1. 6 Core Entity JSON Traits
        String detectedImmFlags = detectEntityImmunityFlags(target);
        boolean playerCreativeInvuln = target instanceof Player p && (p.isCreative() || p.getAbilities().invulnerable);
        boolean showImm = !"none".equals(detectedImmFlags)
                || target.isInvulnerable()
                || playerCreativeInvuln
                || com.abovethememe.core.sin.SinScoreTracker.isBossEntity(target)
                || (cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES));
        if (showImm) {
            String immDetail = describeImmunityFlags(detectedImmFlags)
                    + ((target.isInvulnerable() || playerCreativeInvuln) ? " · 无敌帧/护盾" : "");
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_CORE_JSON, ISeveredCapability.TRAIT_IMMUNITIES, "",
                    "免疫判定 (Immunities)", immDetail,
                    cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES)));
        }

        boolean isFlier = isZeroGOrFlyingEntity(target);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_CORE_JSON, ISeveredCapability.TRAIT_PHYSICS, "",
                isFlier ? "无重力浮空 (Zero-G Hover)" : "重力受引 (Gravity)",
                isFlier ? "切下令飞行/浮空目标坠落地面 · 得到的「无重力浮空」纸贴身获真失重浮空（空格升/潜行降）"
                        : "切下令目标失去重力失重飘浮 · 得到的「重力概念」纸贴身恢复重力，贴给飞行生物将其重压坠地！",
                cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS)));

        double atkVal = target.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE) ? target.getAttributeValue(Attributes.ATTACK_DAMAGE) : 0.0;
        double armorVal = target.getAttributes().hasAttribute(Attributes.ARMOR) ? target.getAttributeValue(Attributes.ARMOR) : 0.0;
        double spdVal = target.getAttributes().hasAttribute(Attributes.MOVEMENT_SPEED) ? target.getAttributeValue(Attributes.MOVEMENT_SPEED) : 0.0;
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_CORE_JSON, ISeveredCapability.TRAIT_ATTRIBUTES, "",
                "数值属性 (Attributes)",
                String.format(Locale.ROOT, "攻击 %.1f · 护甲 %.1f · 移速 %.2f", atkVal, armorVal, spdVal),
                cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_ATTRIBUTES)));

        ResourceLocation lootId = target instanceof Mob m ? m.getLootTable().location() : target.getType().getDefaultLootTable().location();
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_CORE_JSON, ISeveredCapability.TRAIT_LOOT_TABLE, "",
                "战利品表 (LootTable)", lootId != null ? lootId.toString() : "default",
                cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_LOOT_TABLE)));

        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_CORE_JSON, ISeveredCapability.TRAIT_MODEL_TEXTURE, "",
                "贴图材质 (Model/Texture)", "目标变缺失贴图故障体；贴上套用外观皮肤",
                cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE)));

        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_CORE_JSON, ISeveredCapability.TRAIT_AI_GOALS, "",
                "AI 仇恨核心 (AI Goals)", "切下定身；贴身免被怪主动仇恨，且按 [G] 释放「AI 支配」令群怪内讧/集火！",
                cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_AI_GOALS)));

        // 2. Active Potion / Buff Effects
        for (MobEffectInstance inst : target.getActiveEffects()) {
            ResourceLocation effId = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(inst.getEffect().value());
            if (effId != null && !DoseMemory.renewal(target,effId.toString(),inst)) {
                String effTitle = "药水状态：" + inst.getEffect().value().getDisplayName().getString();
                String effDetail = "Lv." + (inst.getAmplifier() + 1) + " · 剩余 " + (inst.getDuration() / 20) + "s";
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ACTIVE_EFFECT, inst.getAmplifier(), effId.toString(),
                        effTitle, effDetail, false));
            }
        }

        if (target instanceof ServerPlayer tp) {
            String curModeName = tp.gameMode.getGameModeForPlayer().getName();
            String modeCn = com.abovethememe.item.SeveredHudBarItem.formatGameModeChinese(curModeName);
            boolean modeSevered = cap != null && cap.hasSeveredKey(HudConceptHandler.KEY_HUD_GAMEMODE);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_GAMEMODE,
                    "[玩家本质] 游戏模式：" + (modeSevered ? "已切下 · 当前" + modeCn : modeCn),
                    "切下创造后进入生存，其他模式切下后进入冒险。贴回模式核心可恢复。",
                    modeSevered));
            boolean bpSevered = cap != null && cap.hasSeveredKey(HudConceptHandler.KEY_HUD_BACKPACK);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_BACKPACK,
                    "[背包概念] 整片主背包空间 (27格)",
                    "直接切下全部 27 格主背包及内含物品封存进随身实体，并物理锁死背包格子！",
                    bpSevered));
            boolean hbSevered = cap != null && cap.hasSeveredKey(HudConceptHandler.KEY_HUD_HOTBAR_ALL);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_HOTBAR_ALL,
                    "[物品栏概念] 整条快捷物品栏 (9格)",
                    "直接切下整条 9 格快捷栏与其中物品，快捷栏彻底消失直至缝回！",
                    hbSevered));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_HUNGER,
                    "[HUD 规则] 实体化饥饿条", "剥离或强贴饥饿条",
                    cap != null && cap.hasSeveredKey(HudConceptHandler.KEY_HUD_HUNGER)));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_AIR,
                    "[HUD 规则] 实体化氧气条", "剥离目标氧气条或将旱地窒息状态强贴给目标",
                    cap != null && cap.hasSeveredKey(HudConceptHandler.KEY_HUD_AIR)));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_XP,
                    "[HUD 规则] 实体化经验条", "剥离封存所有经验值",
                    cap != null && cap.hasSeveredKey(HudConceptHandler.KEY_HUD_XP)));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_HOTBAR_SLOT,
                    "[物品栏概念] 当前手持快捷栏格 (#" + (tp.getInventory().selected + 1) + ")",
                    "直接切下目标当前选中的单个快捷栏格及其中物品，并将该格物理锁死！",
                    cap != null && cap.hasSeveredKey(HudConceptHandler.SLOT_KEYS[Math.max(0, Math.min(8, tp.getInventory().selected))])));
        }

        // 3. Real Equipped Gear / Held Weapons (skip cosmetic-only Impostor mimicry to avoid item duping)
        if (!(target instanceof com.abovethememe.entity.ImpostorEntity)) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack eq = target.getItemBySlot(slot);
                if (!eq.isEmpty()) {
                    entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                            OpenTraitSeverScreenPacket.KIND_EQUIPMENT, slot.ordinal(), slot.getName(),
                            "装备 [" + slot.getName() + "]：" + eq.getHoverName().getString(),
                            "数量 x" + eq.getCount() + "（切下直接缴械入手）", false));
                }
            }
        }

        return new OpenTraitSeverScreenPacket(
                target.getId(), target.getDisplayName().getString(), ns,
                hp, maxHp, cutFactor, barColor, ConceptRules.extend(ConceptRules.entity(sp,target),entries)
        );
    }

    // RightClickBlock normally names the solid floor behind a pool. Test the source
    // in front of that floor too, using the same line of sight as the item-use path.
    private static BlockPos aimedSource(ServerPlayer sp,BlockPos fallback) {
        var portal = LivingGate.aimed(sp);
        if (portal != null) return portal;
        Vec3 eye=sp.getEyePosition();
        var level=sp.serverLevel();
        var hit=level.clip(new ClipContext(eye,eye.add(sp.getLookAngle().scale(6.5)),
                ClipContext.Block.OUTLINE,ClipContext.Fluid.SOURCE_ONLY,sp));
        if (hit.getType()!=HitResult.Type.BLOCK) return fallback;
        BlockPos pos=hit.getBlockPos();
        if (pos.equals(BlockPos.containing(eye)) || pos.equals(fallback)) return fallback;
        var state=level.getBlockState(pos);
        return state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock
                && FluidBody.source(state.getFluidState().getType())!=null ? pos : fallback;
    }

    // Dropped items are not normally pickable. A click on the ground behind one must hit the
    // same item that the threads are attached to. Explicit block refreshes still use their position.
    private static void openAimedDissection(ServerPlayer player, BlockPos fallback) {
        var focus = KnifeFocus.pick(player);
        if (focus != null && focus.mode() == OpenTraitSeverScreenPacket.MODE_ITEM_ENTITY
                && player.serverLevel().getEntity(focus.id()) instanceof ItemEntity drop) {
            openItemDissectionScreen(player,drop.getItem(),focus.mode(),focus.id());
            return;
        }
        openBlockDissectionScreen(player,aimedSource(player,fallback));
    }

    public static void openBlockDissectionScreen(ServerPlayer sp, BlockPos pos) {
        if (BladeRules.blind(sp)) return;
        if (BladeRules.inward(sp)) { openSelfDissectionScreen(sp); return; }
        ServerLevel level = sp.serverLevel();
        var state = level.getBlockState(pos);
        if (state.isAir() && level.getFluidState(pos).isEmpty()) {
            return;
        }
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        String ns = id != null ? id.getNamespace() : "minecraft";
        ItemStack preview = new ItemStack(state.getBlock().asItem());
        if (preview.isEmpty()) {
            var fs = level.getFluidState(pos);
            var source=FluidBody.source(fs.getType());
            if (source!=null) {
                preview = new ItemStack(source.getBucket());
            } else if (fs.is(net.minecraft.tags.FluidTags.WATER)) {
                preview = new ItemStack(Items.WATER_BUCKET);
            } else if (fs.is(net.minecraft.tags.FluidTags.LAVA)) {
                preview = new ItemStack(Items.LAVA_BUCKET);
            } else if (state.getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock) {
                preview = new ItemStack(Items.FLINT_AND_STEEL);
            }
        }
        List<OpenTraitSeverScreenPacket.TraitEntry> entries = BlockMechanicManager.collectBlockEntries(level, pos);
        ModNetwork.sendToPlayer(sp, new OpenTraitSeverScreenPacket(
                OpenTraitSeverScreenPacket.MODE_BLOCK, -1, pos, preview,
                FluidBody.fluid(preview)!=null ? FluidBody.name(FluidBody.key(FluidBody.fluid(preview)))
                        : state.getBlock().getName().getString(), ns,
                20.0f, 20.0f, 1.0, 0xFFDD55, ConceptRules.extend(ConceptRules.block(sp,pos),entries)
        ));
    }

    public static void openItemDissectionScreen(ServerPlayer sp, ItemStack stack, int mode, int itemEntityId) {
        if (BladeRules.blind(sp)) return;
        if (BladeRules.inward(sp)) { openSelfDissectionScreen(sp); return; }
        if (stack == null || stack.isEmpty()) {
            return;
        }
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        String ns = id != null ? id.getNamespace() : "minecraft";
        List<OpenTraitSeverScreenPacket.TraitEntry> entries = stack.getItem() instanceof JsonTraitPaperItem
                ? List.of() : ItemMechanicInspector.collectItemEntries(stack);
        ModNetwork.sendToPlayer(sp, new OpenTraitSeverScreenPacket(
                mode, itemEntityId, BlockPos.ZERO, stack.copyWithCount(1),
                stack.getHoverName().getString(), ns,
                20.0f, 20.0f, 1.0, 0xFFCC44, ConceptRules.extend(ConceptRules.item(sp,mode,stack),entries)
        ));
    }

    public static void openSelfDissectionScreen(ServerPlayer sp) {
        if (BladeRules.blind(sp)) {
            var recovery=ConceptRules.entries(ConceptRules.self(sp)).stream().filter(r->BladeRules.recoveryKey(r.keyId())).toList();
            if (!recovery.isEmpty())
                ModNetwork.sendToPlayer(sp,new OpenTraitSeverScreenPacket(OpenTraitSeverScreenPacket.MODE_SELF,
                        sp.getId(),BlockPos.ZERO,ItemStack.EMPTY,"原刀","player",sp.getHealth(),sp.getMaxHealth(),1,0x66CCFF,recovery));
            else ModNetwork.sendToPlayer(sp,new OpenTraitSeverScreenPacket(-1,"","",0,0,0,0,List.of()));
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(sp).orElse(null);
        List<OpenTraitSeverScreenPacket.TraitEntry> entries = new ArrayList<>();
        entries.addAll(LivingEnchantments.entries(sp));
        entries.addAll(DynamicModBehaviorSniffer.collectObservedEntries(sp, cap));
        PlayerMeleeSkill.appendEntries(entries, sp, cap);
        IKindnessCapability kCap = KindnessCapabilityProvider.get(sp).orElse(null);
        boolean kAscInterruptible = kCap != null && KindnessStageHandler.isAscensionInterruptible(sp);
        if (kCap != null && ((!kCap.isFullyTransformed() && (kCap.isInfected() || kCap.isSwordHost())) || kAscInterruptible)) {
            String kTitle = kAscInterruptible
                    ? "[模因污染·MEME-001] 善良过载飞升倒计时 (Stage 3)"
                    : "[模因污染·MEME-001] 善良模因" + (kCap.isSwordHost() ? "宿主绑定" : "感染")
                    + " (Stage " + kCap.getStage() + ")";
            String kDetail = kAscInterruptible
                    ? "过载飞升倒计时中 · 可切下强行打断飞升并使异化进度回落"
                    : "进度 " + Math.round(kCap.getKindnessProgress())
                    + "%（完全异化前可切下剥离并消除）";
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "kindness_meme:self",
                    kTitle, kDetail, false
            ));
        } else if (kCap != null && kCap.isFullyTransformed()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "locked:kindness_irreversible",
                    "[模因污染·MEME-001] 善良模因彻底感化 (完全异化)",
                    "已完全异化（100%），可尝试用作者之笔改写", true
            ));
        }
        var mCap = com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(sp).orElse(null);
        if (mCap != null && !mCap.isFullyTransformed() && (mCap.hasBadge() || mCap.getProgress() > 0.0f)) {
            String mTitle = "[模因融合·MEME-003] OOB-马騳骉 (Stage " + mCap.getStage() + ")";
            String mDetail = "异化进度 " + Math.round(mCap.getProgress())
                    + "%（完全异化前可切下剥离并消除）";
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "madubiao_meme:self",
                    mTitle, mDetail, false
            ));
        } else if (mCap != null && mCap.isFullyTransformed()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "locked:madubiao_irreversible",
                    "[模因融合·MEME-003] OOB-马騳骉彻底化马 (Stage 3)",
                    "已完全异化（100%），可尝试用作者之笔改写", true
            ));
        }
        var bCap = com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider.get(sp).orElse(null);
        if (bCap != null && !bCap.isFullyTransformed() && (bCap.isAfflicted() || bCap.getProgress() > 0.0f)) {
            String bTitle = "[模因侵蚀·MEME-004] OOB-苦闷马铃薯 (Stage " + bCap.getStage() + ")";
            String bDetail = "抑郁异化 " + Math.round(bCap.getProgress())
                    + "%（完全异化前可切下剥离并消除）";
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "bitter_melancholy:self",
                    bTitle, bDetail, false
            ));
        } else if (bCap != null && bCap.isFullyTransformed()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "locked:bitter_potato_irreversible",
                    "[模因侵蚀·MEME-004] OOB-苦闷马铃薯彻底抑郁 (完全异化)",
                    "已完全异化（100%），可尝试用作者之笔改写", true
            ));
        }
        var flatCap = com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(sp).orElse(null);
        if (flatCap != null && flatCap.is2d()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "flat2d_meme:self",
                    "[物理降维·MEME-006] 二维纸片态",
                    "可随时切下恢复三维肉体（贴纸可让其他实体进入二维）", false
            ));
        }
        var impCap = com.abovethememe.capability.mimicry.MimicryCapabilityProvider.get(sp).orElse(null);
        if (impCap != null && !impCap.isFullyTransformed() && (impCap.isAfflicted() || impCap.getProgress() > 0.0f)) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "impostor_meme:self",
                    "[认知同化·MEME-007] OOB-伪人 (Stage " + impCap.getStage() + ")",
                    "认知同化 " + Math.round(impCap.getProgress()) + "%（100% 前可切下剥离救回）", false
            ));
        } else if (impCap != null && impCap.isFullyTransformed()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "locked:impostor_irreversible",
                    "[认知同化·MEME-007] OOB-伪人身份替代 (Stage 4)",
                    "已完全异化（100%），可尝试用作者之笔改写", true
            ));
        }
        if (cap != null) {
            appendBorrowedTraitEntries(sp,cap, entries);
            String curModeName = sp.gameMode.getGameModeForPlayer().getName();
            String modeCn = com.abovethememe.item.SeveredHudBarItem.formatGameModeChinese(curModeName);
            boolean modeSevered = cap.hasSeveredKey(HudConceptHandler.KEY_HUD_GAMEMODE);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_GAMEMODE,
                    "[玩家本质] 游戏模式：" + (modeSevered ? "已切下 · 当前" + modeCn : modeCn),
                    "切下创造后进入生存，其他模式切下后进入冒险。核心可贴回或交给其他玩家和生物。",
                    modeSevered
            ));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_BACKPACK,
                    "[背包概念] 切下整个主背包 (27格)",
                    "把 27 格主背包及其中全部物品打包成可携带的实体背包！背包格位将彻底锁死禁止放入。",
                    cap.hasSeveredKey(HudConceptHandler.KEY_HUD_BACKPACK)
            ));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_HOTBAR_ALL,
                    "[物品栏概念] 切下整条快捷栏 (9格)",
                    "把整条 9 格快捷物品栏直接从界面抹去并封存入副手，快捷栏完全隐去！",
                    cap.hasSeveredKey(HudConceptHandler.KEY_HUD_HOTBAR_ALL)
            ));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_HUNGER,
                    "[HUD 规则 #14] 实体化饥饿条 (Hunger Bar)",
                    "切下冻结饱食度与自然回血；获得的饥饿条可缝回自己或贴给敌人令其活活饿死！",
                    cap.hasSeveredKey(HudConceptHandler.KEY_HUD_HUNGER)
            ));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_AIR,
                    "[HUD 规则 #14] 实体化氧气条 (Air Bar)",
                    "切下永不溺水憋气；获得的氧气条可贴给陆地敌人强行旱地窒息！",
                    cap.hasSeveredKey(HudConceptHandler.KEY_HUD_AIR)
            ));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_XP,
                    "[HUD 规则 #14] 实体化经验条 (XP Bar)",
                    "切下把当前经验封存进物品（且暂不拾取经验）；缝回即返还，贴怪引发经验过载冲击！",
                    cap.hasSeveredKey(HudConceptHandler.KEY_HUD_XP)
            ));
            int nextSlot = HudConceptHandler.findNextSeverableHotbarSlot(sp, cap);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, Math.max(0, nextSlot), HudConceptHandler.KEY_HUD_HOTBAR_SLOT,
                    "[HUD 规则 #14] 切下快捷栏单格口袋 (#" + (nextSlot >= 0 ? (nextSlot + 1) : 9) + ")",
                    "把单格快捷栏连同其中物品切下来做成便携口袋，右键随时缝回！",
                    nextSlot < 0
            ));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS,
                    "[声学法则 #13] 脚步震动声源 (Footstep Vibration)",
                    "切下令自身彻底失去脚步声与幽匿震动（静音潜行）；得到的「脚步震动声源」纸贴给方块/生物制造声源，贴回自身恢复脚步声！",
                    cap.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS)
            ));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_CORE_JSON, ISeveredCapability.TRAIT_PHYSICS, "",
                    "[自身物理] 重力受引 (Gravity)",
                    "切下后自身失去重力陷入失重漂浮；把切出的「重力概念」纸贴给自己可立即恢复正常重力，贴给飞行怪可将其压落地面！",
                    cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS)
            ));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_CORE_JSON, ISeveredCapability.TRAIT_ATTRIBUTES, "",
                    "[自身属性] 体能/攻防/移速 (Attributes)",
                    "切下后自身攻防归零、极度虚弱迟缓，可贴还或强贴回属性纸恢复！",
                    cap.hasSeveredTrait(ISeveredCapability.TRAIT_ATTRIBUTES)
            ));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_CORE_JSON, ISeveredCapability.TRAIT_MODEL_TEXTURE, "",
                    "[自身外观] 玩家模型与贴图 (Model/Texture)",
                    "切下后自身化作紫黑缺失贴图故障体！",
                    cap.hasSeveredTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE)
            ));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, "world:open",
                    "[世界与时空法则] 打开天穹/规则裁切面板 (#6-#9/#15)",
                    "直接检视并切割天气雷暴、局部时停力场、群系气候与死亡不掉落规则（也可仰望天空右键开启）",
                    false
            ));
        }
        ModNetwork.sendToPlayer(sp, new OpenTraitSeverScreenPacket(
                OpenTraitSeverScreenPacket.MODE_SELF, sp.getId(), BlockPos.ZERO, ItemStack.EMPTY,
                sp.getDisplayName().getString(), "player",
                sp.getHealth(), sp.getMaxHealth(), 1.0, 0xFF66EE, ConceptRules.extend(ConceptRules.self(sp),entries)
        ));
    }

    private static void appendBorrowedTraitEntries(LivingEntity owner, ISeveredCapability cap, List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
        for (var e : cap.getBorrowedTraits().entrySet()) {
            int bit = e.getKey();
            if (e.getValue() <= 0) {
                continue;
            }
            if (bit == ISeveredCapability.TRAIT_BLOCK_SPECIAL && !cap.getBorrowedBlockSpecials().isEmpty()) {
                continue;
            }
            String extra = e.getValue() >= 1_000_000_000 ? "永久生效" : ("剩余 " + (e.getValue() / 20) + "s");
            if (bit == ISeveredCapability.TRAIT_MODEL_TEXTURE && !cap.getBorrowedDisguiseEntityId().isEmpty()) {
                extra += " · 外观: " + cap.getBorrowedDisguiseEntityId();
            } else if (bit == ISeveredCapability.TRAIT_INFECTION_AURA && !cap.getBorrowedInfectionEffectId().isEmpty()) {
                extra += " · 效果: " + cap.getBorrowedInfectionEffectId();
            } else if (bit == ISeveredCapability.TRAIT_IMMUNITIES && !cap.getBorrowedImmunityFlags().isEmpty()) {
                extra += " · " + describeImmunityFlags(String.join(",", cap.getBorrowedImmunityFlags()));
            }
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, bit, "bit:" + bit,
                    "[已贴法则] " + JsonTraitPaperItem.getTraitDisplayKey(bit).getString(),
                    extra + "（切下即可无损取回特性纸）", false
            ));
        }
        for (var spEntry : cap.getBorrowedBlockSpecials().entrySet()) {
            String spKind = spEntry.getKey();
            String srcBlk = spEntry.getValue();
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_sp:" + spKind,
                    FluidBody.matches(spKind) ? "[流体化身] "+FluidBody.name(spKind) : "[方块实体化] " + spKind + (srcBlk.isEmpty() ? "" : " (" + srcBlk + ")"),
                    BlockMechanicManager.describeBlockSpecialDetail(spKind) + "（切下单独取回）", false
            ));
        }
        LivingAttributes.appendEntries(cap, entries);
        for (var e : cap.getBorrowedPermanentEffects().entrySet()) {
            ResourceLocation rl = ResourceLocation.tryParse(e.getKey());
            MobEffect eff = rl != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(rl) : null;
            String name = eff != null ? eff.getDisplayName().getString() : e.getKey();
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, e.getValue(), "eff:" + e.getKey(),
                    "[永久药水] " + name + " Lv." + (e.getValue() + 1),
                    "切下取回为特性纸", false
            ));
        }
        for (String skill : cap.getBorrowedSkillKeys()) {
            String title = "[永久战技] " + skill;
            String detail = "切下取回为特性纸";
            if (skill.startsWith(LoomPattern.KEY)) {
                title="[织布图案] "+skill.substring(LoomPattern.KEY.length());
                var known=LoomPattern.learned(owner);
                for (int i=0;i<known.size();i++) {
                    var data=known.getCompound(i);
                    if (!skill.equals(data.getString(JsonTraitPaperItem.TAG_KEY_ID))) continue;
                    title="[织布图案] "+data.getString(JsonTraitPaperItem.TAG_SOURCE_NAME);
                    break;
                }
                detail="图案槽留空时可用 · 切下取回图案纸";
            } else if (skill.startsWith(UpgradePart.KEY)) {
                title="[升级组件] "+skill.substring(UpgradePart.KEY.length());
                var known=UpgradePart.learned(owner);
                for (int i=0;i<known.size();i++) {
                    var data=known.getCompound(i);
                    if (!skill.equals(data.getString(JsonTraitPaperItem.TAG_KEY_ID))) continue;
                    title="[升级组件] "+data.getString(JsonTraitPaperItem.TAG_SOURCE_NAME);
                    detail=UpgradePart.hint(data)+"\n切下取回组件纸";
                    break;
                }
            } else if (skill.startsWith(MountArmor.KEY)) {
                title="[坐骑护甲] "+skill.substring(MountArmor.KEY.length());
                var known=MountArmor.learned(owner);
                for (int i=0;i<known.size();i++) {
                    var data=known.getCompound(i);
                    if (!skill.equals(data.getString(JsonTraitPaperItem.TAG_KEY_ID))) continue;
                    title="[坐骑护甲] "+data.getString(JsonTraitPaperItem.TAG_SOURCE_NAME);
                    detail=MountArmor.hint(data)+"\n切下取回护甲纸";
                    break;
                }
            } else if (skill.startsWith(ArmorShell.KEY)) {
                title="[原生护甲] "+skill.substring(ArmorShell.KEY.length());
                var armor=ArmorShell.learned(owner);
                for (int i=0;i<armor.size();i++) {
                    var data=armor.getCompound(i);
                    if (!skill.equals(data.getString(JsonTraitPaperItem.TAG_KEY_ID))) continue;
                    title="[原生护甲] "+data.getString(JsonTraitPaperItem.TAG_SOURCE_NAME);
                    detail=ArmorShell.hint(data)+"\n切回保留当前损耗";
                    break;
                }
            } else if (skill.startsWith(PlacementPower.KEY)) {
                String id = skill.substring(PlacementPower.KEY.length());
                var sourceId = ResourceLocation.tryParse(id);
                var source = sourceId==null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(sourceId).orElse(null);
                title = "[原生放置] " + (source instanceof net.minecraft.world.item.BlockItem ? source.getDescription().getString() : id+"（未加载）");
                detail = "潜行右键方块 · 成功放置一次后耗尽\n"+id+" · 切下取回";
            } else if (skill.startsWith("item_power:")) {
                String id = skill.substring("item_power:".length());
                var item = ItemPowerActivation.resolve(id);
                title = "[物品权能] " + (item == null ? id + "（未加载）" : item.getDescription().getString());
                var powers = owner.getPersistentData().getList(PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS,Tag.TAG_COMPOUND);
                String hints = ItemCallbacks.describe(item);
                for (int i=0; i<powers.size(); ++i) {
                    var stored = powers.getCompound(i);
                    if (!id.equals(stored.getString("itemId"))) continue;
                    String current = ItemPowerActivation.loanHint(item,stored.getCompound("itemNbt"));
                    if (!current.isBlank()) hints = current;
                    break;
                }
                detail = hints + "\n" + id + " · 切下取回当前状态";
            }
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "skill:" + skill, title, detail, false,
                    skill.startsWith(UpgradePart.KEY) ? skill.substring(UpgradePart.KEY.length()) :
                    skill.startsWith(MountArmor.KEY) ? skill.substring(MountArmor.KEY.length()) :
                    skill.startsWith(LoomPattern.KEY) ? skill.substring(LoomPattern.KEY.length()) : ""
            ));
        }
        for (String entId : cap.getBorrowedNativeOnHitEntities()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "native_hit:" + entId,
                    "[原生攻击] " + entId,
                    "切下取回为特性纸", false
            ));
        }
        for (String activeSkill : cap.getBorrowedActiveSkills()) {
            if (isAutoBundledActiveSkill(cap, activeSkill)) {
                continue;
            }
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, activeSkill.length() > 243
                            ? ModMechanicInspector.transferKey(activeSkill) : "active_skill:" + activeSkill,
                    "[已学技能] " + NativeMobMechanicEngine.extractSkillLabel(activeSkill),
                    activeSkill.startsWith(KnifeCombatMemory.VOLLEY + "|")
                            ? activeSkill.substring(KnifeCombatMemory.VOLLEY.length() + 1).split("[;|]", 2)[0]
                            + " · V 切换 · G 释放 · 切下可取回" : "按 V 切换，按 G 释放，切下可取回", false
            ));
        }
        for (String bio : cap.getBorrowedBioPassives()) {
            String bioDetail = NativeMobMechanicEngine.BIO_SPORE_EVOLUTION.equals(bio)
                    ? "当前进化点: " + cap.getEvolutionPoints() + "（切下取回特性纸）"
                    : "切下取回为特性纸";
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "bio:" + bio,
                    NativeMobMechanicEngine.describeBioPassiveTitle(bio),
                    bioDetail, false
            ));
        }
        for (String faction : cap.getBorrowedFactionNamespaces()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "faction:" + faction,
                    NativeMobMechanicEngine.describeFactionTitle(faction),
                    "切下取回为特性纸", false
            ));
        }
        if (Math.abs(cap.getCustomScaleFactor() - 1.0f) > 0.01f) {
            boolean freeScale = cap.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_SCALE);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "self:scale",
                    String.format(Locale.ROOT, "[已贴法则 #10] 物理体型缩放 (×%.2f)", cap.getCustomScaleFactor()),
                    freeScale ? "切下恢复正常体型（曾自切体型，不返还体型纸）" : "切下恢复正常体型并取回体型法则纸", false
            ));
        }
        if (cap.getPersonalCloudMode() != null && !cap.getPersonalCloudMode().isEmpty()) {
            boolean thunder = "thunder".equals(cap.getPersonalCloudMode());
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "self:cloud",
                    thunder ? "[已贴法则 #6] 随身雷暴乌云" : "[已贴法则 #6] 随身降雨乌云",
                    "切下驱散头顶乌云并取回天气法则纸", false
            ));
        }
        if (cap.getRespawnAnchorEntityUuid() != null) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "self:respawn_anchor",
                    "[已贴法则 #12] 活体生物灵魂重生锚",
                    "切下解除移动生物绑定并取回绑定纸", false
            ));
        }
        if (cap.getGraftedSoundId() != null && !cap.getGraftedSoundId().isEmpty()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "self:sound",
                    "[已贴法则 #13] 声音印记 (" + cap.getGraftedSoundId() + ")",
                    "切下取回声音纸", false
            ));
        }
    }

    private static boolean isMutableNonResultSlot(Slot slot, Player player) {
        return slot != null
                && slot.allowModification(player)
                && !(slot instanceof ResultSlot)
                && !(slot instanceof MerchantResultSlot)
                && (!(slot.getItem().getItem() instanceof ConceptKnifeItem) || ConceptItemGrafting.hasAnyGraft(slot.getItem()));
    }

    private static boolean matchesCollectedEntry(List<OpenTraitSeverScreenPacket.TraitEntry> allowed,
                                                 int kind, int intParam, String strParam) {
        String key = strParam == null ? "" : strParam;
        for (OpenTraitSeverScreenPacket.TraitEntry e : allowed) {
            if (e.kind() == kind && e.traitBit() == intParam && key.equals(e.keyId())) {
                return true;
            }
        }
        return false;
    }

    // Portable piston parts have their own rule sheet and exactly one recovery action.
    static boolean isAutoBundledActiveSkill(ISeveredCapability cap, String spec) {
        if (SignalGrants.skill(spec) || PistonDrive.skill(spec) || ActionRoutes.skill(spec) || UseGrants.skill(spec)) return true;
        if (cap == null || spec == null || spec.isEmpty()) {
            return false;
        }
        if (cap.hasBorrowedTrait(ISeveredCapability.TRAIT_AI_GOALS)
                && "ai_dominate|minecraft:zombie|AI 仇恨支配".equals(spec)) {
            return true;
        }
        if (cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_PHASE)
                && "phase_ghost|minecraft:vex|相位穿墙虚化".equals(spec)) {
            return true;
        }
        var passives = cap.getBorrowedBioPassives();
        if (passives.contains(NativeMobMechanicEngine.BIO_CHICKEN_EGG)
                && "lay_egg|minecraft:chicken|鸡·产蛋/投蛋".equals(spec)) return true;
        if (passives.contains(NativeMobMechanicEngine.BIO_ENDERMAN_CARRY)
                && "enderman_carry|minecraft:enderman|末影徒手搬运方块".equals(spec)) return true;
        if (passives.contains(NativeMobMechanicEngine.BIO_VILLAGER_TRADE)
                && "villager_trade|minecraft:villager|随身村民交易".equals(spec)) return true;
        if (passives.contains(NativeMobMechanicEngine.BIO_SNOW_TRAIL)
                && "snow_volley|minecraft:snow_golem|冰霜雪球三连发".equals(spec)) return true;
        if (passives.contains(NativeMobMechanicEngine.BIO_WITHER_STORM_TRACTOR)
                && "wither_storm_tractor|witherstormmod:wither_storm|凋灵风暴·牵引光束".equals(spec)) return true;
        if (passives.contains(NativeMobMechanicEngine.BIO_WITHER_STORM_DEVOUR)
                && "wither_storm_devour|witherstormmod:wither_storm|凋灵风暴·方块簇吞噬轰击".equals(spec)) return true;
        for (String spKind : cap.getBorrowedBlockSpecials().keySet()) {
            if (spec.equals(JsonTraitPaperItem.resolveActiveSkillForBlockSpecial(spKind))) {
                return true;
            }
        }
        if (spec.startsWith("item_power_cast|")) {
            String rest = spec.substring("item_power_cast|".length());
            int bar = rest.indexOf('|');
            String itemId = bar >= 0 ? rest.substring(0, bar) : rest;
            if (!itemId.isEmpty() && cap.getBorrowedSkillKeys().contains("item_power:" + itemId)) {
                return true;
            }
        }
        if (spec.startsWith("contagion_pulse|")) {
            String rest = spec.substring("contagion_pulse|".length());
            int bar = rest.indexOf('|');
            String ruleKey = bar >= 0 ? rest.substring(0, bar) : rest;
            if (!ruleKey.isEmpty() && passives.contains(PlayerUniversalTraitHandler.BIO_RULE_CONTAGION_PREFIX + ruleKey)) {
                return true;
            }
        }
        return spec.startsWith("voice_mimic|")
                && cap.getGraftedSoundId() != null && !cap.getGraftedSoundId().isEmpty();
    }

    private static boolean isSingleCoreTraitBit(int bits) {
        int validCore = ISeveredCapability.TRAIT_IMMUNITIES | ISeveredCapability.TRAIT_PHYSICS
                | ISeveredCapability.TRAIT_ATTRIBUTES | ISeveredCapability.TRAIT_LOOT_TABLE
                | ISeveredCapability.TRAIT_MODEL_TEXTURE | ISeveredCapability.TRAIT_AI_GOALS;
        return (bits & validCore) == bits && Integer.bitCount(bits) == 1;
    }

    private static void severObservedEffect(ServerLevel level, ServerPlayer sp, LivingEntity target,
                                              @Nullable ISeveredCapability cap, SeverTraitRequestPacket msg) {
        if (!msg.strParam().startsWith(KnifeCombatMemory.EFFECT_PREFIX)) return;
        String key = msg.strParam().substring(KnifeCombatMemory.EFFECT_PREFIX.length());
        ResourceLocation id = ResourceLocation.tryParse(key);
        MobEffect effect = id != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id) : null;
        if (cap == null || id == null || effect == null || !id.toString().equals(key)
                || cap.hasSeveredKey(msg.strParam())) return;
        MobEffectInstance sample = DynamicModBehaviorSniffer.observedEffects(target).stream()
                .filter(it -> it.getEffect() == effect).findFirst().orElse(null);
        if (sample == null) return;
        cap.addSeveredKey(msg.strParam());
        SeveredCapabilityProvider.syncToPersistentData(target, cap);
        syncSever(target);
        ItemStack paper = JsonTraitPaperItem.createEffectTraitPaper(id, sample, target.getDisplayName().getString());
        giveOrDrop(level, target, sp, EntityReturn.mark(paper, target, msg.strParam()));
    }

    public static void handleTraitSeverRequest(ServerPlayer sp, SeverTraitRequestPacket msg) {
        com.abovethememe.photo.PhotoBlade.observe(sp,msg,()->dispatchTraitRequest(sp,msg));
    }

    private static void dispatchTraitRequest(ServerPlayer sp, SeverTraitRequestPacket msg) {
        if (WorldConceptHandler.isActionFrozen(sp)) return;
        if (msg.targetMode()==OpenTraitSeverScreenPacket.MODE_CLICK_CHOICE) {
            RightClickChoices.respond(sp,msg);
            return;
        }
        boolean retrieveEyes = msg.targetMode()==OpenTraitSeverScreenPacket.MODE_SELF
                && msg.actionKind()==SeverTraitRequestPacket.ACTION_RULE && BladeRules.recoveryKey(msg.strParam());
        boolean retrieveEdge = msg.actionKind()==SeverTraitRequestPacket.ACTION_RULE && "blade:drops".equals(msg.strParam());
        if (!retrieveEyes && (BladeRules.blind(sp) || BladeRules.inward(sp)
                && (msg.targetMode()!=OpenTraitSeverScreenPacket.MODE_SELF
                    || msg.actionKind()==SeverTraitRequestPacket.ACTION_OPEN_CONTAINER_SLOT)
                || !retrieveEdge && BladeRules.lacks(BladeRules.active(sp),"edge")
                    && msg.actionKind()!=SeverTraitRequestPacket.ACTION_SWITCH_SELF
                    && msg.actionKind()!=SeverTraitRequestPacket.ACTION_OPEN_CONTAINER_SLOT)) return;
        if (!sp.isAlive() || sp.isSpectator() || (!isUsingConceptKnife(sp) && !hasConceptKnifeInInventory(sp))) {
            return;
        }
        if (msg.actionKind() == SeverTraitRequestPacket.ACTION_SWITCH_SELF) {
            openSelfDissectionScreen(sp);
            return;
        }
        ServerLevel level = sp.serverLevel();
        if (msg.actionKind() == SeverTraitRequestPacket.ACTION_OPEN_CONTAINER_SLOT) {
            boolean isPlayerInv = msg.intParam() == 1;
            int rawIdx = msg.entityId();
            if (isPlayerInv) {
                if (rawIdx >= 0 && rawIdx < sp.getInventory().getContainerSize()) {
                    ItemStack st = sp.getInventory().getItem(rawIdx);
                    if (isDissectableItemStack(st)) {
                        openItemDissectionScreen(sp, st, OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT, 100000 + rawIdx);
                    }
                }
            } else if (sp.containerMenu != null && sp.containerMenu != sp.inventoryMenu
                    && rawIdx >= 0 && rawIdx < sp.containerMenu.slots.size()) {
                Slot slot = sp.containerMenu.getSlot(rawIdx);
                if (isMutableNonResultSlot(slot, sp) && isDissectableItemStack(slot.getItem())) {
                    BlockPos bePos = slot.container instanceof net.minecraft.world.level.block.entity.BlockEntity be
                            ? be.getBlockPos().immutable() : null;
                    EXTERNAL_DISSECT_SESSIONS.put(sp.getUUID(), new ExternalDissectSession(
                            rawIdx, slot.container, slot.getSlotIndex(), bePos, level.dimension()));
                    openItemDissectionScreen(sp, slot.getItem(), OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT, rawIdx);
                }
            }
            return;
        }
        if (msg.actionKind() == SeverTraitRequestPacket.ACTION_PEEL_ALL_SELF) {
            ISeveredCapability selfCap = SeveredCapabilityProvider.get(sp).orElse(null);
            List<OpenTraitSeverScreenPacket.TraitEntry> selfEntries = new ArrayList<>();
            selfEntries.addAll(LivingEnchantments.entries(sp));
            if (selfCap != null) {
                appendBorrowedTraitEntries(sp,selfCap, selfEntries);
            }
            for (OpenTraitSeverScreenPacket.TraitEntry e : selfEntries) {
                severBorrowedTrait(level, sp, sp, e.keyId());
            }
            IKindnessCapability kCap = KindnessCapabilityProvider.get(sp).orElse(null);
            if (kCap != null && ((!kCap.isFullyTransformed() && (kCap.isInfected() || kCap.isSwordHost()))
                    || KindnessStageHandler.isAscensionInterruptible(sp))) {
                severBorrowedTrait(level, sp, sp, "kindness_meme:self");
            }
            var mCap = com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(sp).orElse(null);
            if (mCap != null && !mCap.isFullyTransformed() && (mCap.hasBadge() || mCap.getProgress() > 0.0f)) {
                severBorrowedTrait(level, sp, sp, "madubiao_meme:self");
            }
            var bCap = com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider.get(sp).orElse(null);
            if (bCap != null && !bCap.isFullyTransformed() && (bCap.isAfflicted() || bCap.getProgress() > 0.0f)) {
                severBorrowedTrait(level, sp, sp, "bitter_melancholy:self");
            }
            var fCap = com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(sp).orElse(null);
            if (fCap != null && fCap.is2d()) {
                severBorrowedTrait(level, sp, sp, "flat2d_meme:self");
            }
            var iCap = com.abovethememe.capability.mimicry.MimicryCapabilityProvider.get(sp).orElse(null);
            if (iCap != null && !iCap.isFullyTransformed() && (iCap.isAfflicted() || iCap.getProgress() > 0.0f)) {
                severBorrowedTrait(level, sp, sp, "impostor_meme:self");
            }
            openSelfDissectionScreen(sp);
            return;
        }
        BorrowedForm form = detectForm(sp);

        if (msg.targetMode() == OpenTraitSeverScreenPacket.MODE_BLOCK) {
            BlockPos pos = msg.targetPos();
            if (pos.distToCenterSqr(sp.position()) <= 100.0 && sp.mayBuild() && level.mayInteract(sp, pos)) {
                if (msg.actionKind() == SeverTraitRequestPacket.ACTION_RULE) {
                    if (level.hasChunkAt(pos) && ConceptRules.cut(ConceptRules.block(sp,pos),msg)) openBlockDissectionScreen(sp,pos);
                    return;
                }
                List<OpenTraitSeverScreenPacket.TraitEntry> allowed = BlockMechanicManager.collectBlockEntries(level, pos);
                if (matchesCollectedEntry(allowed, msg.actionKind(), msg.intParam(), msg.strParam())
                        && BlockMechanicManager.severBlockTrait(level, pos, msg.intParam(), msg.strParam(), sp)) {
                    if (level.getBlockState(pos).isAir()) {
                        ModNetwork.sendToPlayer(sp, new OpenTraitSeverScreenPacket(-1, "", "", 0.0f, 0.0f, 0.0, 0, List.of()));
                    } else {
                        openBlockDissectionScreen(sp, pos);
                    }
                }
            }
            return;
        }

        if (msg.targetMode() == OpenTraitSeverScreenPacket.MODE_ITEM_ENTITY) {
            Entity ent = level.getEntity(msg.entityId());
            if (ent instanceof ItemEntity ie && ie.isAlive() && ie.distanceToSqr(sp) <= 100.0) {
                ItemStack stack = ie.getItem().copy();
                if (msg.actionKind() == SeverTraitRequestPacket.ACTION_RULE) {
                    if (isDissectableItemStack(stack) && ConceptRules.cut(ConceptRules.item(sp,msg.targetMode(),stack),msg)) {
                        ie.setItem(stack);
                        openItemDissectionScreen(sp,stack,msg.targetMode(),ie.getId());
                    }
                    return;
                }
                if (stack.getItem() instanceof JsonTraitPaperItem || !isDissectableItemStack(stack)
                        || !matchesCollectedEntry(ItemMechanicInspector.collectItemEntries(stack), msg.actionKind(), msg.intParam(), msg.strParam())) {
                    return;
                }
                boolean wasStacked = stack.getCount() > 1;
                ItemStack targetOne = wasStacked ? stack.copyWithCount(1) : stack;
                ItemStack extracted = ItemMechanicInspector.severItemTrait(sp,targetOne, msg.actionKind(), msg.intParam(), msg.strParam());
                if (!extracted.isEmpty()) {
                    if (targetOne.isEmpty() && FluidBody.paper(StackData.getTag(extracted))) targetOne=new ItemStack(Items.BUCKET);
                    if (wasStacked) {
                        stack.shrink(1);
                        ie.setItem(stack);
                        giveOrDrop(level, sp, sp, targetOne);
                    } else {
                        ie.setItem(targetOne);
                    }
                    giveOrDrop(level, sp, sp, extracted);
                    ConceptSight.sound(level, ie.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.5f);
                    openItemDissectionScreen(sp, wasStacked ? stack : targetOne, OpenTraitSeverScreenPacket.MODE_ITEM_ENTITY, ie.getId());
                }
            }
            return;
        }

        if (msg.targetMode() == OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM) {
            ItemStack off = sp.getOffhandItem();
            if (isDissectableItemStack(off)) {
                if (msg.actionKind() == SeverTraitRequestPacket.ACTION_RULE) {
                    if (ConceptRules.cut(ConceptRules.item(sp,msg.targetMode(),off),msg)) {
                        openItemDissectionScreen(sp,off,msg.targetMode(),msg.entityId());
                    }
                    return;
                }
                if (off.getItem() instanceof JsonTraitPaperItem) return;
                if (!matchesCollectedEntry(ItemMechanicInspector.collectItemEntries(off), msg.actionKind(), msg.intParam(), msg.strParam())) {
                    return;
                }
                boolean wasStacked = off.getCount() > 1;
                ItemStack targetOne = wasStacked ? off.copyWithCount(1) : off;
                ItemStack extracted = ItemMechanicInspector.severItemTrait(sp,targetOne, msg.actionKind(), msg.intParam(), msg.strParam());
                if (!extracted.isEmpty()) {
                    if (targetOne.isEmpty() && FluidBody.paper(StackData.getTag(extracted))) {
                        targetOne=new ItemStack(Items.BUCKET);
                        if (!wasStacked) {
                            sp.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,targetOne);
                            off=targetOne;
                        }
                    }
                    if (wasStacked) {
                        off.shrink(1);
                        giveOrDrop(level, sp, sp, targetOne);
                    }
                    sp.inventoryMenu.broadcastChanges();
                    giveOrDrop(level, sp, sp, extracted);
                    ConceptSight.sound(level, sp.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.5f);
                    openItemDissectionScreen(sp, off, OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM, -1);
                }
            }
            return;
        }

        if (msg.targetMode() == OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT) {
            boolean isPlayerInv = msg.entityId() >= 100000;
            int slotIdx = msg.entityId() % 100000;
            Slot externalSlot = null;
            net.minecraft.world.Container externalContainer = null;
            BlockPos externalBlockPos = null;
            ItemStack slotStack = ItemStack.EMPTY;
            if (isPlayerInv) {
                if (slotIdx >= 0 && slotIdx < sp.getInventory().getContainerSize()) {
                    ItemStack st = sp.getInventory().getItem(slotIdx);
                    if (isDissectableItemStack(st)) {
                        slotStack = st;
                    }
                }
            } else if (sp.containerMenu != null && sp.containerMenu != sp.inventoryMenu
                    && slotIdx >= 0 && slotIdx < sp.containerMenu.slots.size()) {
                Slot cand = sp.containerMenu.getSlot(slotIdx);
                if (isMutableNonResultSlot(cand, sp) && isDissectableItemStack(cand.getItem())) {
                    externalSlot = cand;
                    slotStack = cand.getItem();
                }
            } else {
                ExternalDissectSession sess = EXTERNAL_DISSECT_SESSIONS.get(sp.getUUID());
                if (sess != null && sess.rawSlotIdx() == slotIdx && sess.dim().equals(level.dimension())) {
                    boolean validAccess = true;
                    if (sess.container() instanceof net.minecraft.world.level.block.entity.BlockEntity be && be.isRemoved()) {
                        validAccess = false;
                    }
                    if (validAccess && sess.blockPos() != null) {
                        validAccess = level.isLoaded(sess.blockPos())
                                && sp.distanceToSqr(Vec3.atCenterOf(sess.blockPos())) <= 100.0
                                && level.mayInteract(sp, sess.blockPos());
                    }
                    if (validAccess && sess.containerSlotIndex() >= 0
                            && sess.containerSlotIndex() < sess.container().getContainerSize()) {
                        ItemStack st = sess.container().getItem(sess.containerSlotIndex());
                        if (isDissectableItemStack(st)) {
                            externalContainer = sess.container();
                            externalBlockPos = sess.blockPos();
                            slotStack = st;
                        }
                    }
                }
            }
            if (!slotStack.isEmpty()) {
                if (msg.actionKind() == SeverTraitRequestPacket.ACTION_RULE) {
                    if (ConceptRules.cut(ConceptRules.item(sp,msg.targetMode(),slotStack),msg)) {
                        if (externalSlot!=null) externalSlot.setChanged();
                        if (externalContainer!=null) externalContainer.setChanged();
                        openItemDissectionScreen(sp,slotStack,msg.targetMode(),msg.entityId());
                    }
                    return;
                }
                if (slotStack.getItem() instanceof JsonTraitPaperItem) return;
                if (!matchesCollectedEntry(ItemMechanicInspector.collectItemEntries(slotStack), msg.actionKind(), msg.intParam(), msg.strParam())) {
                    return;
                }
                boolean wasStacked = slotStack.getCount() > 1;
                ItemStack targetOne = wasStacked ? slotStack.copyWithCount(1) : slotStack;
                ItemStack extracted = ItemMechanicInspector.severItemTrait(sp,targetOne, msg.actionKind(), msg.intParam(), msg.strParam());
                if (!extracted.isEmpty()) {
                    if (targetOne.isEmpty() && FluidBody.paper(StackData.getTag(extracted))) {
                        targetOne=new ItemStack(Items.BUCKET);
                        if (!wasStacked) giveOrDrop(level,sp,sp,targetOne);
                    }
                    if (wasStacked) {
                        slotStack.shrink(1);
                        giveOrDrop(level, sp, sp, targetOne);
                    }
                    if (externalSlot != null) {
                        externalSlot.setChanged();
                    }
                    if (externalContainer != null) {
                        externalContainer.setChanged();
                        if (externalBlockPos != null && level.isLoaded(externalBlockPos)) {
                            var bst = level.getBlockState(externalBlockPos);
                            level.sendBlockUpdated(externalBlockPos, bst, bst, 3);
                        }
                    }
                    sp.getInventory().setChanged();
                    if (sp.containerMenu != null) {
                        sp.containerMenu.broadcastChanges();
                    }
                    giveOrDrop(level, sp, sp, extracted);
                    ConceptSight.sound(level, sp.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.5f);
                    if (slotStack.isEmpty())
                        ModNetwork.sendToPlayer(sp,new OpenTraitSeverScreenPacket(-1,"","",0,0,0,0,List.of()));
                    else openItemDissectionScreen(sp, slotStack, OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT, msg.entityId());
                }
            }
            return;
        }

        if (msg.targetMode() == OpenTraitSeverScreenPacket.MODE_WORLD) {
            if (msg.actionKind() == SeverTraitRequestPacket.ACTION_RULE) {
                if (ConceptRules.cut(ConceptRules.world(sp),msg)) WorldConceptHandler.openWorldDissectionScreen(sp);
                return;
            }
            WorldConceptHandler.handleWorldSeverRequest(sp, msg);
            return;
        }

        if (msg.targetMode() == OpenTraitSeverScreenPacket.MODE_SELF) {
            if (msg.actionKind() == SeverTraitRequestPacket.ACTION_RULE) {
                if (ConceptRules.cut(ConceptRules.self(sp),msg)) openSelfDissectionScreen(sp);
                return;
            }
            if (msg.actionKind() == SeverTraitRequestPacket.ACTION_NATIVE_ACTIVE_SKILL
                    || msg.actionKind() == SeverTraitRequestPacket.ACTION_ACTIVE_EFFECT) {
                var selfCap = SeveredCapabilityProvider.get(sp).orElse(null);
                if (selfCap == null) return;
                var allowed = DynamicModBehaviorSniffer.collectObservedEntries(sp, selfCap);
                PlayerMeleeSkill.appendEntries(allowed, sp, selfCap);
                if (!matchesCollectedEntry(allowed, msg.actionKind(), msg.intParam(), msg.strParam())) return;
                if (msg.actionKind() == SeverTraitRequestPacket.ACTION_ACTIVE_EFFECT) {
                    severObservedEffect(level, sp, sp, selfCap, msg);
                } else if (ModMechanicInspector.severNativeActiveSkill(level, sp, selfCap, msg.strParam(), sp)) {
                    SeveredCapabilityProvider.syncToPersistentData(sp, selfCap);
                    syncSever(sp);
                }
                openSelfDissectionScreen(sp);
                return;
            }
            if ("world:open".equals(msg.strParam())) {
                WorldConceptHandler.openWorldDissectionScreen(sp);
                return;
            }
            if (msg.actionKind() == SeverTraitRequestPacket.ACTION_HEALTH_BAR) {
                long now = level.getGameTime();
                if (!sp.isCreative() && now < sp.getPersistentData().getLong(TAG_HEALTH_BAR_CD)) {
                    return;
                }
                sp.getPersistentData().putLong(TAG_HEALTH_BAR_CD, now + 10L);
                cutEntityHealthBar(sp, sp, form, msg.floatParam(), false, false);
                if (sp.isAlive()) openSelfDissectionScreen(sp);
                return;
            }
            if (msg.actionKind() == SeverTraitRequestPacket.ACTION_CORE_JSON) {
                ISeveredCapability selfCap = SeveredCapabilityProvider.get(sp).orElse(null);
                if (selfCap != null && isSingleCoreTraitBit(msg.intParam())
                        && peelSpecificJsonTrait(level, sp, selfCap, msg.intParam(), sp)) {
                    SeveredCapabilityProvider.syncToPersistentData(sp, selfCap);
                    syncSever(sp);
                }
                openSelfDissectionScreen(sp);
                return;
            }
            if (msg.actionKind() == SeverTraitRequestPacket.ACTION_HUD_TRAIT) {
                ISeveredCapability selfCap = SeveredCapabilityProvider.get(sp).orElse(null);
                if (selfCap != null) {
                    if (EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS.equals(msg.strParam())) {
                        String fk = "bio:" + EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS;
                        if (!selfCap.hasSeveredKey(fk)) {
                            selfCap.addSeveredKey(fk);
                            SeveredCapabilityProvider.syncToPersistentData(sp, selfCap);
                            syncSever(sp);
                            ItemStack fp = JsonTraitPaperItem.createSoundConceptPaper(
                                    "minecraft:block.stone.step", sp.getDisplayName().getString());
                            StackData.getOrCreateTag(fp).putString(JsonTraitPaperItem.TAG_DISPLAY_LABEL, "脚步震动声源 (Footstep Vibration)");
                            giveOrDrop(level, sp, sp, EntityReturn.mark(fp, sp, fk));
                            ConceptSight.sound(level, sp.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.5f);
                        }
                    } else {
                        ItemStack hudItem = HudConceptHandler.severHudTrait(level, sp, selfCap, msg.strParam());
                        if (!hudItem.isEmpty()) {
                            if (HudConceptHandler.KEY_HUD_HOTBAR_ALL.equals(msg.strParam()) && sp.getOffhandItem().isEmpty()) {
                                sp.setItemInHand(InteractionHand.OFF_HAND, hudItem);
                            } else {
                                giveOrDrop(level, sp, sp, hudItem);
                            }
                            ConceptSight.sound(level, sp.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.5f);
                        }
                    }
                }
                openSelfDissectionScreen(sp);
                return;
            }
            severSelfBorrowedTrait(level, sp, msg.strParam());
            openSelfDissectionScreen(sp);
            return;
        }

        Entity raw = level.getEntity(msg.entityId());
        LivingEntity target = EntityUtils.unwrapLiving(raw);
        if (target == null || target == sp || !target.isAlive()) {
            return;
        }
        Vec3 eyePos = sp.getEyePosition();
        Vec3 closestAimPt = findClosestBoxPoint(eyePos, target.getBoundingBox());
        double edgeDistSq = eyePos.distanceToSqr(closestAimPt);
        if (target.isMultipartEntity() && target.getParts() != null) {
            for (var part : target.getParts()) {
                if (part != null) {
                    Vec3 partPt = findClosestBoxPoint(eyePos, part.getBoundingBox());
                    double partDistSq = eyePos.distanceToSqr(partPt);
                    if (partDistSq < edgeDistSq) {
                        edgeDistSq = partDistSq;
                        closestAimPt = partPt;
                    }
                }
            }
        }
        double maxDissectReach = com.abovethememe.core.sin.SinScoreTracker.isBossEntity(target)
                || target.getBbHeight() >= 4.0f || target.getBbWidth() >= 4.0f || target.isMultipartEntity()
                ? 96.0 : 12.0;
        if (edgeDistSq > maxDissectReach * maxDissectReach) {
            return;
        }
        if (edgeDistSq > 16.0 && !sp.hasLineOfSight(target)
                && !ModEntityDeepInspector.isWitherStorm(target)) {
            var clipHit = level.clip(new net.minecraft.world.level.ClipContext(
                    eyePos, closestAimPt,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, sp));
            if (clipHit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                    && clipHit.getLocation().distanceToSqr(eyePos) + 1.0 < edgeDistSq) {
                return;
            }
        }
        if (target instanceof net.minecraft.world.entity.decoration.ArmorStand
                || target instanceof net.minecraft.world.entity.npc.AbstractVillager) {
            if (!level.mayInteract(sp, target.blockPosition())) {
                return;
            }
        }
        if (target instanceof net.minecraft.world.entity.OwnableEntity ownable
                && ownable.getOwnerUUID() != null && !ownable.getOwnerUUID().equals(sp.getUUID())) {
            sp.displayClientMessage(Component.literal("✦ 无法解构他人驯服的宠物或契约生物！")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        if (target instanceof ImpostorEntity imp && imp.isMelting()) return;
        if (target instanceof ServerPlayer otherPlayer && !canConceptKnifeCut(sp, otherPlayer)) {
            sp.displayClientMessage(Component.literal("✦ 目标玩家处于旁观或受服务器 PvP 保护状态，无法解构！")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }

        ISeveredCapability cap = SeveredCapabilityProvider.get(target).orElse(null);
        if (msg.actionKind() == SeverTraitRequestPacket.ACTION_RULE) {
            if (msg.targetMode() == OpenTraitSeverScreenPacket.MODE_ENTITY
                    && ConceptRules.cut(ConceptRules.entity(sp,target),msg)) openTraitDissectionScreen(sp,target);
            return;
        }
        boolean isCombatLawSever = msg.actionKind() == SeverTraitRequestPacket.ACTION_BIO_PASSIVE
                && ("combat_law:attack".equals(msg.strParam())
                        || "combat_law:defense".equals(msg.strParam())
                        || "combat_law:invuln".equals(msg.strParam()));

        // Validate entity sever action against freshly collected server-authoritative entries
        if (!isCombatLawSever
                && msg.actionKind() >= SeverTraitRequestPacket.ACTION_MOD_MECHANIC
                && msg.actionKind() <= SeverTraitRequestPacket.ACTION_FACTION_AFFINITY
                && msg.actionKind() != SeverTraitRequestPacket.ACTION_SELF_BORROWED
                && msg.actionKind() != SeverTraitRequestPacket.ACTION_BLOCK_TRAIT) {
            List<OpenTraitSeverScreenPacket.TraitEntry> allowedMod = ModMechanicInspector.collectModTraitEntries(target, cap);
            if (!matchesCollectedEntry(allowedMod, msg.actionKind(), msg.intParam(), msg.strParam())) {
                return;
            }
        }

        if (msg.actionKind() == SeverTraitRequestPacket.ACTION_WORLD_TRAIT) {
            return;
        }
        if (msg.actionKind() == SeverTraitRequestPacket.ACTION_HUD_TRAIT) {
            if (target instanceof ServerPlayer otherPlayer && cap != null) {
                ItemStack hudItem = HudConceptHandler.severHudTrait(level, otherPlayer, cap, msg.strParam());
                if (!hudItem.isEmpty()) {
                    giveOrDrop(level, otherPlayer, sp, hudItem);
                    ConceptSight.sound(level, otherPlayer.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.9f, 1.45f);
                }
                openTraitDissectionScreen(sp, otherPlayer);
            }
            return;
        }

        switch (msg.actionKind()) {
            case SeverTraitRequestPacket.ACTION_HEALTH_BAR -> {
                long now = level.getGameTime();
                if (!sp.isCreative() && now < sp.getPersistentData().getLong(TAG_HEALTH_BAR_CD)) {
                    return;
                }
                sp.getPersistentData().putLong(TAG_HEALTH_BAR_CD, now + 10L);
                cutEntityHealthBar(sp, target, form, msg.floatParam(), false, false);
            }
            case SeverTraitRequestPacket.ACTION_CORE_JSON -> {
                if (cap != null && isSingleCoreTraitBit(msg.intParam())
                        && peelSpecificJsonTrait(level, target, cap, msg.intParam(), sp)) {
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    syncSever(target);
                }
            }
            case SeverTraitRequestPacket.ACTION_ACTIVE_EFFECT -> {
                boolean observed = msg.strParam().startsWith(KnifeCombatMemory.EFFECT_PREFIX);
                String key = observed ? msg.strParam().substring(KnifeCombatMemory.EFFECT_PREFIX.length()) : msg.strParam();
                ResourceLocation id = ResourceLocation.tryParse(key);
                MobEffect effect = id != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id) : null;
                if (observed) {
                    severObservedEffect(level, sp, target, cap, msg);
                } else if (effect != null && target.hasEffect(com.abovethememe.port.Port.effect(effect))) {
                    MobEffectInstance inst = target.getEffect(com.abovethememe.port.Port.effect(effect));
                    if (inst == null || DoseMemory.renewal(target,id.toString(),inst) || !target.removeEffect(com.abovethememe.port.Port.effect(effect))) return;
                    ItemStack paper = JsonTraitPaperItem.createEffectTraitPaper(id, inst, target.getDisplayName().getString());
                    giveOrDrop(level, target, sp, EntityReturn.mark(paper, target, "effect:" + id));
                } else {
                    return;
                }
            }
            case SeverTraitRequestPacket.ACTION_EQUIPMENT -> {
                if (target instanceof com.abovethememe.entity.ImpostorEntity) {
                    break;
                }
                EquipmentSlot[] slots = EquipmentSlot.values();
                if (msg.intParam() >= 0 && msg.intParam() < slots.length) {
                    EquipmentSlot slot = slots[msg.intParam()];
                    ItemStack eq = target.getItemBySlot(slot);
                    if (!eq.isEmpty()) {
                        ItemStack taken = eq.copy();
                        target.setItemSlot(slot, ItemStack.EMPTY);
                        giveOrDrop(level, target, sp, taken);
                    }
                }
            }
            case SeverTraitRequestPacket.ACTION_MOD_MECHANIC -> {
                if (cap != null && ModMechanicInspector.severModMechanic(level, target, cap, msg.intParam(), msg.strParam(), sp)) {
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    syncSever(target);
                }
            }
            case SeverTraitRequestPacket.ACTION_MOD_ATTRIBUTE -> {
                if (cap != null && ModMechanicInspector.severModAttribute(level, target, cap, msg.strParam(), sp)) {
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    syncSever(target);
                }
            }
            case SeverTraitRequestPacket.ACTION_MOD_AI_GOAL -> {
                if (cap != null && ModMechanicInspector.severModAiGoal(level, target, cap, msg.strParam(), sp)) {
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    syncSever(target);
                }
            }
            case SeverTraitRequestPacket.ACTION_MOD_NBT_TRAIT -> {
                if (cap != null && ModMechanicInspector.severModNbtKey(level, target, cap, msg.strParam(), sp)) {
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    syncSever(target);
                }
            }
            case SeverTraitRequestPacket.ACTION_NATIVE_ON_HIT -> {
                if (cap != null && ModMechanicInspector.severNativeOnHit(level, target, cap, msg.strParam(), sp)) {
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    syncSever(target);
                }
            }
            case SeverTraitRequestPacket.ACTION_NATIVE_ACTIVE_SKILL -> {
                if (cap != null && ModMechanicInspector.severNativeActiveSkill(level, target, cap, msg.strParam(), sp)) {
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    syncSever(target);
                }
            }
            case SeverTraitRequestPacket.ACTION_SELF_BORROWED -> severBorrowedTrait(level, sp, target, msg.strParam());
            case SeverTraitRequestPacket.ACTION_BIO_PASSIVE -> {
                if ("combat_law:attack".equals(msg.strParam()) || "combat_law:defense".equals(msg.strParam()) || "combat_law:invuln".equals(msg.strParam())) {
                    if (cap != null && severCombatLawConcept(level, target, cap, msg.strParam(), sp)) {
                        SeveredCapabilityProvider.syncToPersistentData(target, cap);
                        syncSever(target);
                    }
                } else if (cap != null && ModMechanicInspector.severBioPassive(level, target, cap, msg.strParam(), sp)) {
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    syncSever(target);
                }
            }
            case SeverTraitRequestPacket.ACTION_FACTION_AFFINITY -> {
                if (cap != null && ModMechanicInspector.severFactionAffinity(level, target, cap, msg.strParam(), sp)) {
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    syncSever(target);
                }
            }
            default -> {
            }
        }

        if (target.isAlive()) {
            Vec3 slashNorm = BlockSliceProcessor.computeCutNormal(sp, form);
            Vec3 lookDir = sp.getLookAngle().normalize();
            com.abovethememe.core.resonance.RuleEcho.extract(level, sp, target, msg.strParam());
            int ruleColor = switch (msg.strParam()) {
                case "combat_law:attack" -> 0xFFFF2244;
                case "combat_law:defense" -> 0xFFFFBB22;
                case "combat_law:invuln" -> 0xFFCC44FF;
                default -> 0xFF66EEFF;
            };
            ModNetwork.sendToTracking(target, new ConceptSlashPacket(
                    target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                    (float) lookDir.x, (float) lookDir.y, (float) lookDir.z,
                    (float) slashNorm.x, (float) slashNorm.y, (float) slashNorm.z,
                    Math.max(2.8f, target.getBbWidth() * 2.2f), ruleColor, ConceptSlashPacket.STYLE_RULE_SEVER
            ));
            ConceptSight.sound(level, target.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.45f);
            openTraitDissectionScreen(sp, target);
        } else {
            ConceptSight.sound(level, target.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0f, 1.6f);
            ModNetwork.sendToPlayer(sp, new OpenTraitSeverScreenPacket(-1, "", "", 0.0f, 0.0f, 0.0, 0, List.of()));
        }
    }

    private static void severSelfBorrowedTrait(ServerLevel level, ServerPlayer sp, String keySpec) {
        severBorrowedTrait(level, sp, sp, keySpec);
    }

    public static void severBorrowedTrait(ServerLevel level, ServerPlayer receiver, LivingEntity target, String keySpec) {
        if (keySpec != null && keySpec.startsWith(LivingEnchantments.PREFIX)) {
            ItemStack paper = LivingEnchantments.take(target, keySpec);
            if (!paper.isEmpty()) {
                giveOrDrop(level, target, receiver, paper);
                ConceptSight.sound(level, target.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.55f);
            }
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(target).orElse(null);
        if (cap == null || keySpec == null || keySpec.isEmpty()) {
            return;
        }
        String srcName = target.getDisplayName().getString();
        ItemStack backPaper = ItemStack.EMPTY;
        if ("kindness_meme:self".equals(keySpec)) {
            IKindnessCapability kCap = KindnessCapabilityProvider.get(target).orElse(null);
            if (kCap != null && KindnessStageHandler.isAscensionInterruptible(target)) {
                KindnessStageHandler.interruptAscension(level, target, kCap);
            } else if (kCap != null && !kCap.isFullyTransformed() && (kCap.isInfected() || kCap.isSwordHost())) {
                if (KindnessManager.cureKindness(level, target)) {
                    backPaper = JsonTraitPaperItem.createBioPassivePaper(
                            NativeMobMechanicEngine.BIO_KINDNESS_MEME, srcName);
                }
            } else if (kCap != null && kCap.isFullyTransformed() && receiver != null) {
                receiver.displayClientMessage(Component.translatable(
                        "message." + AboveTheMemeMod.MOD_ID + ".kindness.irreversible")
                        .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
            }
        } else if ("madubiao_meme:self".equals(keySpec)) {
            var mCap = com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(target).orElse(null);
            if (mCap != null && !mCap.isFullyTransformed() && (mCap.hasBadge() || mCap.getProgress() > 0.0f)) {
                if (com.abovethememe.core.madubiao.MadubiaoManager.cureAndReverse(level, target)) {
                    backPaper = JsonTraitPaperItem.createBioPassivePaper(
                            NativeMobMechanicEngine.BIO_MADUBIAO_MEME, srcName);
                }
            } else if (mCap != null && mCap.isFullyTransformed() && receiver != null) {
                receiver.displayClientMessage(Component.translatable(
                        "message." + AboveTheMemeMod.MOD_ID + ".madubiao.irreversible")
                        .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
            }
        } else if ("bitter_melancholy:self".equals(keySpec)) {
            var bCap = com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider.get(target).orElse(null);
            if (bCap != null && !bCap.isFullyTransformed() && (bCap.isAfflicted() || bCap.getProgress() > 0.0f)) {
                if (com.abovethememe.core.bitter.BitterPotatoManager.cureMelancholy(level, target)) {
                    backPaper = JsonTraitPaperItem.createBioPassivePaper(
                            NativeMobMechanicEngine.BIO_BITTER_MELANCHOLY, srcName);
                }
            } else if (bCap != null && bCap.isFullyTransformed() && receiver != null) {
                receiver.displayClientMessage(Component.translatable(
                        "message." + AboveTheMemeMod.MOD_ID + ".bitter_potato.irreversible")
                        .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
            }
        } else if ("flat2d_meme:self".equals(keySpec)) {
            if (com.abovethememe.core.dayun.DayunManager.restoreEntityTo3d(level, target)) {
                backPaper = JsonTraitPaperItem.createBioPassivePaper(
                        NativeMobMechanicEngine.BIO_FLAT_2D, srcName);
            }
        } else if ("impostor_meme:self".equals(keySpec)) {
            var iCap = com.abovethememe.capability.mimicry.MimicryCapabilityProvider.get(target).orElse(null);
            if (iCap != null && !iCap.isFullyTransformed() && (iCap.isAfflicted() || iCap.getProgress() > 0.0f)) {
                iCap.resetCurableProgress();
                com.abovethememe.capability.mimicry.MimicryCapabilityEvents.syncToClient(target);
                backPaper = JsonTraitPaperItem.createBioPassivePaper(
                        NativeMobMechanicEngine.BIO_IMPOSTOR_MIMICRY, srcName);
            } else if (iCap != null && iCap.isFullyTransformed() && receiver != null) {
                receiver.displayClientMessage(Component.literal("⚠ 已完成伪人 100% 身份替代，可尝试用作者之笔改写！")
                        .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
            }
        } else if (keySpec.startsWith("block_sp:")) {
            String spKind = keySpec.substring(9);
            if (cap.hasBorrowedBlockSpecial(spKind)) {
                if (("fluid_flow_water".equals(spKind) || FluidBody.matches(spKind))
                        && !SteamPhase.canStand(level,target)) return;
                String srcBlk = cap.getBorrowedBlockSpecialSourceId(spKind);
                int fe = "energy_gen".equals(spKind) ? cap.getBorrowedEnergyPerTick() : 0;
                backPaper = JsonTraitPaperItem.createBlockTraitPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, spKind, srcName,
                        srcBlk, 1.5f, fe);
                cap.removeBorrowedBlockSpecial(spKind);
                if ("energy_gen".equals(spKind)) {
                    cap.setBorrowedEnergyPerTick(0);
                } else if (FluidBody.matches(spKind) || "fluid_flow_water".equals(spKind) || "fluid_flow_lava".equals(spKind)
                        || "fluid_flow_fire".equals(spKind) || "lava_burn".equals(spKind) || "water_extinguish".equals(spKind)) {
                    cap.setLiquidSolidifyTicks(0);
                }
                String autoSkill = JsonTraitPaperItem.resolveActiveSkillForBlockSpecial(spKind);
                if (!autoSkill.isEmpty()) {
                    cap.removeBorrowedActiveSkill(autoSkill);
                }
                if (cap.getBorrowedBlockSpecials().isEmpty()) {
                    cap.removeBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL);
                }
            }
        } else if (keySpec.startsWith("bit:")) {
            try {
                int bit = Integer.parseInt(keySpec.substring(4));
                if (cap.hasBorrowedTrait(bit)) {
                    if (bit == ISeveredCapability.TRAIT_MODEL_TEXTURE) {
                        ResourceLocation rl = ResourceLocation.tryParse(cap.getBorrowedDisguiseEntityId());
                        backPaper = JsonTraitPaperItem.createModelTexturePaper(rl, srcName, cap.getBorrowedDisguiseNbt());
                    } else if (bit == ISeveredCapability.TRAIT_IMMUNITIES) {
                        String fl = cap.getBorrowedImmunityFlags().isEmpty() ? "fire" : String.join(",", cap.getBorrowedImmunityFlags());
                        backPaper = JsonTraitPaperItem.createImmunityTraitPaper(srcName, fl);
                    } else if (bit == ISeveredCapability.TRAIT_INFECTION_AURA) {
                        backPaper = JsonTraitPaperItem.createModMechanicPaper(bit, cap.getBorrowedInfectionEffectId(), srcName);
                    } else if (bit == ISeveredCapability.TRAIT_BLOCK_HARDNESS) {
                        backPaper = JsonTraitPaperItem.createBlockTraitPaper(
                                bit, "", srcName,
                                cap.getBorrowedBlockId(), cap.getBorrowedBlockHardness(), 0);
                        cap.setEntityMineProgress(0.0f);
                    } else if (bit == ISeveredCapability.TRAIT_BLOCK_SPECIAL) {
                        String firstSp = cap.getBorrowedBlockSpecialKind();
                        if (("fluid_flow_water".equals(firstSp) || FluidBody.matches(firstSp))
                                && !SteamPhase.canStand(level,target)) return;
                        String srcBlk = cap.getBorrowedBlockSpecialSourceId(firstSp);
                        int fe = "energy_gen".equals(firstSp) ? cap.getBorrowedEnergyPerTick() : 0;
                        backPaper = JsonTraitPaperItem.createBlockTraitPaper(
                                bit, firstSp, srcName,
                                srcBlk, 1.5f, fe);
                        if ("energy_gen".equals(firstSp)) {
                            cap.setBorrowedEnergyPerTick(0);
                        }
                        if (FluidBody.matches(firstSp) || "fluid_flow_lava".equals(firstSp) || "fluid_flow_water".equals(firstSp) || "fluid_flow_fire".equals(firstSp)) {
                            cap.setLiquidSolidifyTicks(0);
                        }
                        String autoSkill = JsonTraitPaperItem.resolveActiveSkillForBlockSpecial(firstSp);
                        if (!autoSkill.isEmpty()) {
                            cap.removeBorrowedActiveSkill(autoSkill);
                        }
                        cap.removeBorrowedBlockSpecial(firstSp);
                    } else if (bit == ISeveredCapability.TRAIT_ATTRIBUTES) {
                        double atk = cap.getBorrowedCustomAttributes().getOrDefault("core:atk", 6.0);
                        double arm = cap.getBorrowedCustomAttributes().getOrDefault("core:armor", 12.0);
                        double spd = cap.getBorrowedCustomAttributes().getOrDefault("core:speed", 0.04);
                        cap.removeBorrowedCustomAttribute("core:atk");
                        cap.removeBorrowedCustomAttribute("core:armor");
                        cap.removeBorrowedCustomAttribute("core:speed");
                        backPaper = JsonTraitPaperItem.createStatTraitPaper(srcName, atk, arm, spd);
                    } else if (bit == ISeveredCapability.TRAIT_AI_GOALS) {
                        cap.removeBorrowedActiveSkill("ai_dominate|minecraft:zombie|AI 仇恨支配");
                        backPaper = JsonTraitPaperItem.createTraitPaper(bit, srcName, null);
                    } else if (bit == ISeveredCapability.TRAIT_BLOCK_PHASE) {
                        cap.removeBorrowedActiveSkill("phase_ghost|minecraft:vex|相位穿墙虚化");
                        backPaper = JsonTraitPaperItem.createTraitPaper(bit, srcName, null);
                    } else if (bit == ISeveredCapability.TRAIT_BLOCK_LIGHT) {
                        int lightLvl = (int) Math.round(cap.getBorrowedCustomAttributes().getOrDefault("block:light", 15.0));
                        cap.removeBorrowedCustomAttribute("block:light");
                        backPaper = JsonTraitPaperItem.createBlockTraitPaper(bit, "", srcName, "", 1.5f, 0);
                        StackData.getOrCreateTag(backPaper).putInt(JsonTraitPaperItem.TAG_BLOCK_LIGHT, Math.max(1, Math.min(15, lightLvl)));
                    } else {
                        backPaper = JsonTraitPaperItem.createTraitPaper(bit, srcName, null);
                    }
                    if (bit != ISeveredCapability.TRAIT_BLOCK_SPECIAL || cap.getBorrowedBlockSpecials().isEmpty()) {
                        cap.removeBorrowedTrait(bit);
                    }
                }
            } catch (NumberFormatException ignored) {
            }
        } else if (keySpec.startsWith("attr:")) {
            backPaper = LivingAttributes.take(cap, keySpec.substring(5), srcName);
        } else if (keySpec.startsWith("eff:")) {
            backPaper = DoseMemory.take(target, cap, keySpec.substring(4));
        } else if (keySpec.startsWith("skill:")) {
            String skillKey = keySpec.substring(6);
            if (cap.getBorrowedSkillKeys().contains(skillKey)) {
                if (skillKey.startsWith(LoomPattern.KEY)) {
                    backPaper=LoomPattern.take(target,skillKey);
                    if (backPaper.isEmpty()) return;
                } else if (skillKey.startsWith(UpgradePart.KEY)) {
                    backPaper=UpgradePart.take(target,skillKey);
                    if (backPaper.isEmpty()) return;
                } else if (skillKey.startsWith(MountArmor.KEY)) {
                    backPaper=MountArmor.take(target,skillKey);
                    if (backPaper.isEmpty()) return;
                } else if (skillKey.startsWith(ArmorShell.KEY)) {
                    backPaper=ArmorShell.take(target,skillKey);
                    if (backPaper.isEmpty()) return;
                } else if (skillKey.startsWith("item_power:") || skillKey.startsWith(PlacementPower.KEY)) {
                    String itemIdStr = skillKey.substring(skillKey.indexOf(':')+1);
                    CompoundTag savedPower = PlayerUniversalTraitHandler.consumeStoredItemPower(target, itemIdStr);
                    if (savedPower == null) return;
                    cap.removeBorrowedSkillKey(skillKey);
                    cap.getBorrowedActiveSkills().removeIf(s -> s.startsWith("item_power_cast|" + itemIdStr + "|"));
                    ResourceLocation srcRl = ResourceLocation.tryParse(itemIdStr);
                    CompoundTag srcNbt = savedPower.contains("itemNbt", Tag.TAG_COMPOUND)
                            ? savedPower.getCompound("itemNbt") : null;
                    String powerLabel = !savedPower.getString("label").isEmpty()
                            ? savedPower.getString("label") : itemIdStr;
                    backPaper = JsonTraitPaperItem.createItemSpecialPaper(skillKey, powerLabel, srcName, srcRl, srcNbt);
                    if (skillKey.startsWith(PlacementPower.KEY)) PlacementPower.copyLosses(savedPower,StackData.getOrCreateTag(backPaper));
                    if (savedPower.contains("source_item_caps", Tag.TAG_COMPOUND)) {
                        StackData.getOrCreateTag(backPaper).put("source_item_caps", savedPower.getCompound("source_item_caps").copy());
                    }
                    if (savedPower.contains("power_ready", Tag.TAG_LONG)) {
                        StackData.getOrCreateTag(backPaper).putLong("power_ready", savedPower.getLong("power_ready"));
                    }
                } else {
                    cap.removeBorrowedSkillKey(skillKey);
                    String skillLabel = switch (skillKey) {
                        case "skill:totem" -> "不死图腾替死机制";
                        case "skill:elytra" -> "鞘翅浮空滑翔翼";
                        default -> skillKey;
                    };
                    backPaper = JsonTraitPaperItem.createItemSpecialPaper(skillKey, skillLabel, srcName);
                }
            }
        } else if (keySpec.startsWith("native_hit:")) {
            String entId = keySpec.substring(11);
            if (cap.getBorrowedNativeOnHitEntities().contains(entId)) {
                cap.removeBorrowedNativeOnHitEntity(entId);
                backPaper = JsonTraitPaperItem.createNativeOnHitPaper(entId, srcName);
            }
        } else if (keySpec.startsWith("active_skill:") || keySpec.startsWith("transfer_skill|")) {
            String spec = keySpec.startsWith("active_skill:") ? keySpec.substring(13) :
                    cap.getBorrowedActiveSkills().stream().filter(s -> ModMechanicInspector.transferKey(s).equals(keySpec))
                            .findFirst().orElse("");
            if (spec.startsWith("open_grafted_ui|") && BlockUiGraftManager.isPortableOpen(target)) return;
            if (cap.getBorrowedActiveSkills().contains(spec) && !isAutoBundledActiveSkill(cap, spec)) {
                cap.removeBorrowedActiveSkill(spec);
                if (spec.startsWith("open_grafted_ui|")
                        && target.getPersistentData().contains(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI, Tag.TAG_COMPOUND)) {
                    CompoundTag uiTag = target.getPersistentData()
                            .getCompound(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI).copy();
                    target.getPersistentData().remove(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI);
                    backPaper = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
                    StackData.setTag(backPaper, uiTag);
                } else {
                    backPaper = JsonTraitPaperItem.createNativeSkillPaper(spec, srcName);
                }
            }
        } else if (keySpec.startsWith("bio:")) {
            String bio = keySpec.substring(4);
            if (cap.getBorrowedBioPassives().contains(bio)) {
                cap.removeBorrowedBioPassive(bio);
                if (target instanceof Player tp && NativeMobMechanicEngine.BIO_FLIGHT.equals(bio)
                        && !tp.isCreative() && !tp.isSpectator()) {
                    tp.getAbilities().mayfly = false;
                    tp.getAbilities().flying = false;
                    tp.onUpdateAbilities();
                }
                if (NativeMobMechanicEngine.BIO_CHICKEN_EGG.equals(bio)) {
                    cap.removeBorrowedActiveSkill("lay_egg|minecraft:chicken|鸡·产蛋/投蛋");
                } else if (NativeMobMechanicEngine.BIO_ENDERMAN_CARRY.equals(bio)) {
                    cap.removeBorrowedActiveSkill("enderman_carry|minecraft:enderman|末影徒手搬运方块");
                } else if (NativeMobMechanicEngine.BIO_VILLAGER_TRADE.equals(bio)) {
                    cap.removeBorrowedActiveSkill("villager_trade|minecraft:villager|随身村民交易");
                } else if (NativeMobMechanicEngine.BIO_SNOW_TRAIL.equals(bio)) {
                    cap.removeBorrowedActiveSkill("snow_volley|minecraft:snow_golem|冰霜雪球三连发");
                } else if (NativeMobMechanicEngine.BIO_WITHER_STORM_TRACTOR.equals(bio)) {
                    cap.removeBorrowedActiveSkill("wither_storm_tractor|witherstormmod:wither_storm|凋灵风暴·牵引光束");
                } else if (NativeMobMechanicEngine.BIO_WITHER_STORM_DEVOUR.equals(bio)) {
                    cap.removeBorrowedActiveSkill("wither_storm_devour|witherstormmod:wither_storm|凋灵风暴·方块簇吞噬轰击");
                } else if (bio.startsWith(PlayerUniversalTraitHandler.BIO_RULE_CONTAGION_PREFIX)) {
                    String ruleKey = bio.substring(PlayerUniversalTraitHandler.BIO_RULE_CONTAGION_PREFIX.length());
                    if (!ruleKey.isEmpty()) {
                        cap.getBorrowedActiveSkills().removeIf(s -> s.startsWith("contagion_pulse|" + ruleKey + "|"));
                    }
                }
                NativeMobMechanicEngine.refreshEvolutionAttributes(target);
                backPaper = createConceptOrBioPaper(bio, srcName);
                if (PlayerUniversalTraitHandler.BIO_ITEM_STACK_MAGNET.equals(bio)) DirectionRules.recoverDrop(target,backPaper);
                if (PlayerUniversalTraitHandler.BIO_GRAVITY_SLAM.equals(bio)) {
                    String gravKey = target.getPersistentData().getString(PlayerUniversalTraitHandler.TAG_GRAVITY_SLAM_KEY);
                    target.getPersistentData().remove(PlayerUniversalTraitHandler.TAG_GRAVITY_SLAM_KEY);
                    if (gravKey.startsWith("gravity:") && !backPaper.isEmpty()) {
                        StackData.getOrCreateTag(backPaper).putString(JsonTraitPaperItem.TAG_KEY_ID, gravKey);
                    }
                }
                if (NativeMobMechanicEngine.BIO_VILLAGER_TRADE.equals(bio)) {
                    CompoundTag savedOffers = cap.getBorrowedVillagerOffers();
                    if (savedOffers != null && !savedOffers.isEmpty() && !backPaper.isEmpty()) {
                        StackData.getOrCreateTag(backPaper).put("villager_offers", savedOffers.copy());
                    }
                    cap.setBorrowedVillagerOffers(new CompoundTag());
                    NativeMobMechanicEngine.invalidatePortableMerchantCache(target.getUUID());
                }
            }
        } else if (keySpec.startsWith("faction:")) {
            String faction = keySpec.substring(8);
            if (cap.getBorrowedFactionNamespaces().contains(faction)) {
                cap.removeBorrowedFactionNamespace(faction);
                backPaper = JsonTraitPaperItem.createFactionPaper(faction, srcName);
            }
        } else if ("self:scale".equals(keySpec)) {
            float sc = cap.getCustomScaleFactor();
            if (Math.abs(sc - 1.0f) > 0.01f) {
                float currentH = EntityConceptRulesHandler.computeRealEntityHeight(target);
                EntityConceptRulesHandler.applyCustomScale(target, 1.0f);
                float after = cap.getCustomScaleFactor();
                if (Math.abs(after - 1.0f) > 0.01f) {
                    if (receiver != null) {
                        receiver.displayClientMessage(Component.literal("✦ 头顶空间不足，无法还原体型并剥离体型概念！")
                                .withStyle(ChatFormatting.YELLOW), true);
                    }
                    return;
                }
                boolean wasSelfSevered = cap.getSeveredKeys().remove("bio:" + EntityConceptRulesHandler.BIO_SCALE);
                if (!wasSelfSevered) {
                    backPaper = JsonTraitPaperItem.createScaleConceptPaper(sc, currentH, srcName);
                }
            }
        } else if ("self:cloud".equals(keySpec)) {
            String cm = cap.getPersonalCloudMode();
            if (cm != null && !cm.isEmpty()) {
                cap.setPersonalCloudMode("");
                boolean thunder = "thunder".equals(cm);
                backPaper = JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL,
                        thunder ? "weather:thunder" : "weather:rain",
                        thunder ? "雷暴乌云天气" : "降雨乌云天气", srcName);
            }
        } else if ("self:respawn_anchor".equals(keySpec)) {
            if (cap.getRespawnAnchorEntityUuid() != null) {
                cap.setRespawnAnchorEntityUuid(null);
                cap.setRespawnAnchorDim("");
                backPaper = JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, "respawn_bind",
                        "活体生物重生锚绑定", srcName);
            }
        } else if ("self:sound".equals(keySpec)) {
            String sid = cap.getGraftedSoundId();
            if (sid != null && !sid.isEmpty()) {
                cap.setGraftedSoundId("");
                cap.getBorrowedActiveSkills().removeIf(s -> s.startsWith("voice_mimic|"));
                backPaper = JsonTraitPaperItem.createSoundConceptPaper(sid, srcName);
            }
        }

        if (!backPaper.isEmpty()) {
            ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(target);
            target.refreshDimensions();
            EntityReturn.reissue(cap, keySpec, backPaper);
            SeveredCapabilityProvider.syncToPersistentData(target, cap);
            syncSever(target);
            giveOrDrop(level, target, receiver, backPaper);
            ConceptSight.sound(level, target.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.55f);
        }
    }

    private static ItemStack createConceptOrBioPaper(String bio, String srcName) {
        if (bio != null && bio.startsWith(PlayerUniversalTraitHandler.BIO_RULE_CONTAGION_PREFIX)) {
            String ruleKey = bio.substring(PlayerUniversalTraitHandler.BIO_RULE_CONTAGION_PREFIX.length());
            return JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, ruleKey, describeContagionRuleLabel(ruleKey), srcName);
        }
        return switch (bio == null ? "" : bio) {
            case EntityConceptRulesHandler.BIO_CLIMATE_NETHER -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_BLOCK_SPECIAL, "climate_nether", "下界炽热蒸发气候 (Nether Heat)", srcName);
            case EntityConceptRulesHandler.BIO_CLIMATE_COLD -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_BLOCK_SPECIAL, "climate_cold", "极寒暴雪冻冰气候 (Arctic Cold)", srcName);
            case EntityConceptRulesHandler.BIO_TRANSPARENT_BODY -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_transparent", "透明透光性 (Transparency)", srcName);
            case EntityConceptRulesHandler.BIO_EXPLOSIVE_BODY -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_explosive", "引爆爆炸法则 (Explosive)", srcName);
            case EntityConceptRulesHandler.BIO_HATRED_MAGNET -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_AI_GOALS, EntityConceptRulesHandler.BIO_HATRED_MAGNET, "敌意与仇恨磁铁 (Hostility)", srcName);
            case EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_PHYSICS, EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS, "脚步震动隐匿 (Silent Steps)", srcName);
            case EntityConceptRulesHandler.BIO_KEEP_INVENTORY -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, EntityConceptRulesHandler.BIO_KEEP_INVENTORY, "死亡不掉落法则", srcName);
            case EntityConceptRulesHandler.BIO_FORCE_DROP -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, EntityConceptRulesHandler.BIO_FORCE_DROP, "死亡全爆出法则 (Force Drop)", srcName);
            case EntityConceptRulesHandler.BIO_HEAVY_GRAVITY -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_PHYSICS, "physics_gravity", "重力概念 (Gravity)", srcName);
            case PlayerUniversalTraitHandler.BIO_RULE_NO_MOB_SPAWN -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, WorldConceptHandler.KEY_MOB_SPAWNING, "自然刷怪法则", srcName);
            case PlayerUniversalTraitHandler.BIO_RULE_NO_INSOMNIA -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, WorldConceptHandler.KEY_INSOMNIA, "失眠幻翼法则", srcName);
            case PlayerUniversalTraitHandler.BIO_RULE_FAST_GROWTH -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, WorldConceptHandler.KEY_RANDOM_TICK_SPEED, "世界演化刻速法则", srcName);
            case PlayerUniversalTraitHandler.BIO_RULE_BONUS_DROPS -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, WorldConceptHandler.KEY_MOB_LOOT, "生物击杀掉落法则", srcName);
            case PlayerUniversalTraitHandler.BIO_RULE_ANTI_GRIEF_AURA -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, WorldConceptHandler.KEY_MOB_GRIEFING, "生物破坏地形法则", srcName);
            case PlayerUniversalTraitHandler.BIO_RULE_TILE_FORTUNE -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, WorldConceptHandler.KEY_TILE_DROPS, "挖掘方块掉落法则", srcName);
            case PlayerUniversalTraitHandler.BIO_RULE_NATURAL_REGEN -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, WorldConceptHandler.KEY_NATURAL_REGEN, "饱食自然回血法则", srcName);
            case PlayerUniversalTraitHandler.BIO_RULE_SOLAR_RADIANCE -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, WorldConceptHandler.KEY_SUN_DAY, "白昼烈日法则", srcName);
            case PlayerUniversalTraitHandler.BIO_RULE_LUNAR_SHADOW -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, WorldConceptHandler.KEY_MOON_NIGHT, "幽暗夜月法则", srcName);
            case PlayerUniversalTraitHandler.BIO_RULE_CONTAGION_IMMUNE -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_IMMUNITIES, WorldContagionRuleHandler.KEY_WORLD_VIRUS, "万毒不侵·全局传染免疫法则", srcName);
            case PlayerUniversalTraitHandler.BIO_ITEM_UNBREAKABLE -> JsonTraitPaperItem.createItemUnbreakablePaper(srcName);
            case PlayerUniversalTraitHandler.BIO_ITEM_FRAGILE -> JsonTraitPaperItem.createItemSpecialPaper(
                    "item_prop:fragile", "脆裂诅咒（易伤折损）", srcName);
            case PlayerUniversalTraitHandler.BIO_ALWAYS_EAT -> JsonTraitPaperItem.createItemSpecialPaper(
                    "food_always_eat", "无限食欲（随时进食转化护盾）", srcName);
            case PlayerUniversalTraitHandler.BIO_ITEM_FOIL -> JsonTraitPaperItem.createItemSpecialPaper(
                    "item_prop:foil", "附魔辉光身躯（经验加成+幸运）", srcName);
            case PlayerUniversalTraitHandler.BIO_ITEM_FIRE_RESISTANT -> JsonTraitPaperItem.createItemSpecialPaper(
                    "item_prop:fire_resistant", "防火耐岩浆体质", srcName);
            case PlayerUniversalTraitHandler.BIO_ITEM_STACK_MAGNET -> JsonTraitPaperItem.createItemSpecialPaper(
                    "item_prop:max_stack:64", "高堆叠吸物磁场", srcName);
            case PlayerUniversalTraitHandler.BIO_ITEM_STACK_HEAVY -> JsonTraitPaperItem.createItemSpecialPaper(
                    "item_prop:max_stack:1", "独一排斥重击体", srcName);
            case PlayerUniversalTraitHandler.BIO_ITEM_FUEL -> JsonTraitPaperItem.createItemSpecialPaper(
                    "item_prop:burn_time:1600", "熔炉燃魂体（随身熔炼+引燃攻击）", srcName);
            case PlayerUniversalTraitHandler.BIO_PEARL_RECOIL -> JsonTraitPaperItem.createItemSpecialPaper(
                    "pearl:recoil", "末影空间反伤（受击反震）", srcName);
            case PlayerUniversalTraitHandler.BIO_GRAVITY_SLAM -> JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_PHYSICS, "gravity:anvil", "重力坍缩体质（坠地重砸冲击）", srcName);
            default -> JsonTraitPaperItem.createBioPassivePaper(bio, srcName);
        };
    }

    private static String describeContagionRuleLabel(String key) {
        return switch (key == null ? "" : key) {
            case WorldContagionRuleHandler.KEY_WORLD_VIRUS -> "全局病毒与瘟疫法则";
            case WorldContagionRuleHandler.KEY_WORLD_PARASITISM -> "生物寄生与破体夺舍法则";
            case WorldContagionRuleHandler.KEY_ZOMBIE_INFECTION -> "尸化传染转化法则";
            case WorldContagionRuleHandler.KEY_MEME_CONTAGION -> "模因全球感染法则";
            case WorldContagionRuleHandler.KEY_INF_SCULKHORDE -> "幽匿虫巢全球蔓生法则";
            case WorldContagionRuleHandler.KEY_INF_SPORE -> "孢子真菌侵染法则";
            case WorldContagionRuleHandler.KEY_INF_PHAYRIOSIS -> "寄生噬变演化法则";
            case WorldContagionRuleHandler.KEY_INF_SRPSYSTEM -> "SRP 寄生群落传染法则";
            case WorldContagionRuleHandler.KEY_INF_MUTATIONCRAFT -> "突变异变狂潮法则";
            case WorldContagionRuleHandler.KEY_INF_WITHERSTORM -> "凋灵枯萎瘟疫法则";
            default -> "世界传染法则";
        };
    }

    public static boolean isZeroGOrFlyingEntity(LivingEntity target) {
        return target instanceof FlyingMob
                || target.getAttributes().hasAttribute(Attributes.FLYING_SPEED)
                || target.isNoGravity()
                || (target instanceof Player pl && (pl.getAbilities().flying || pl.getAbilities().mayfly))
                || NativeMobMechanicEngine.hasBioPassiveOrGrafted(target, NativeMobMechanicEngine.BIO_FLIGHT)
                || target.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION);
    }

    public static void handleRightClick(ServerPlayer player) {
        if (WorldConceptHandler.isActionFrozen(player) || BladeRules.blind(player)) return;
        if (BladeRules.inward(player)) { openSelfDissectionScreen(player); return; }
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();

        // 1. Sneak + offhand dissectable item -> Offhand Item Mechanic Dissection GUI
        if (player.isShiftKeyDown()) {
            ItemStack offhand = player.getOffhandItem();
            if (isDissectableItemStack(offhand)) {
                openItemDissectionScreen(player, offhand, OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM, -1);
                return;
            }
        }

        // 2. Aimed LivingEntity within 8.0m (or giant/boss within 96.0m) -> Entity Trait Dissection GUI
        LivingEntity aimed = findAimedLiving(level, player, 8.0);
        if (aimed == null) {
            aimed = findAimedGiantLiving(level, player, 96.0);
        }
        if (aimed != null) {
            openTraitDissectionScreen(player, aimed);
            return;
        }

        // 2b. Aimed EndCrystal within 6.5m -> sever explosive property directly (with block LOS check)
        AABB crystalBox = player.getBoundingBox().expandTowards(look.scale(6.5)).inflate(0.8);
        for (EndCrystal ec : level.getEntitiesOfClass(EndCrystal.class, crystalBox, Entity::isAlive)) {
            Vec3 crystalEnd = ec.getBoundingBox().getCenter();
            if (ec.getBoundingBox().inflate(0.35).clip(eye, eye.add(look.scale(6.5))).isPresent()
                    && !ec.getPersistentData().getBoolean(BlockPhysicsTraitHandler.TAG_SEVERED_EXPLOSIVE)) {
                BlockHitResult losHit = level.clip(new ClipContext(eye, crystalEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                if (losHit.getType() != HitResult.Type.BLOCK
                        || losHit.getLocation().distanceToSqr(eye) >= crystalEnd.distanceToSqr(eye)) {
                    severEndCrystalExplosive(level, player, ec);
                    return;
                }
            }
        }

        // 3. Aimed dropped ItemEntity within 6.5m -> Dropped Item Mechanic Dissection GUI
        Vec3 itemEnd = eye.add(look.scale(6.5));
        AABB itemBox = player.getBoundingBox().expandTowards(look.scale(6.5)).inflate(0.8);
        ItemEntity aimedItem = null;
        double bestItemDist = 7.0;
        for (ItemEntity ie : level.getEntitiesOfClass(ItemEntity.class, itemBox, Entity::isAlive)) {
            if (isDissectableItemStack(ie.getItem()) && ie.getBoundingBox().inflate(0.45).clip(eye, itemEnd).isPresent()) {
                double d = ie.distanceTo(player);
                if (d < bestItemDist) {
                    bestItemDist = d;
                    aimedItem = ie;
                }
            }
        }
        if (aimedItem != null) {
            openItemDissectionScreen(player, aimedItem.getItem(), OpenTraitSeverScreenPacket.MODE_ITEM_ENTITY, aimedItem.getId());
            return;
        }

        // 4. Aimed Fluid or Block within 6.5m -> Block/Fluid/Spawner Dissection GUI
        var portal = LivingGate.aimed(player);
        if (portal != null) {
            openBlockDissectionScreen(player,portal);
            return;
        }
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(6.5)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        BlockHitResult fluidHit = level.clip(new ClipContext(eye, eye.add(look.scale(6.5)), ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
        BlockPos eyePos = BlockPos.containing(eye);
        if (fluidHit.getType() == HitResult.Type.BLOCK
                && !level.getFluidState(fluidHit.getBlockPos()).isEmpty()
                && (!fluidHit.getBlockPos().equals(eyePos) || hit.getType() != HitResult.Type.BLOCK)) {
            openBlockDissectionScreen(player, fluidHit.getBlockPos());
            return;
        }
        if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().distToCenterSqr(eye) <= 44.0) {
            openBlockDissectionScreen(player, hit.getBlockPos());
            return;
        }

        // 5. Looking up at the sky with nothing aimed -> World & Space-Time Dissection GUI
        if (player.getXRot() < -30.0f) {
            WorldConceptHandler.openWorldDissectionScreen(player);
            return;
        }

        if (com.abovethememe.core.authorbrush.VoidPrisonManager.tryBreakOwnPrisonWithMeta(player, "OOB-概念刀")) {
            return;
        }

        // 5b. 2D Paper-state fallback: right-clicking open air opens Self-Dissection panel directly
        if (com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(player)
                .map(com.abovethememe.capability.flat2d.IFlat2dCapability::is2d)
                .orElse(false)) {
            openSelfDissectionScreen(player);
            return;
        }

        // 6. Open air (nothing aimed) -> remind [X] keybind or look up at sky
        player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.no_dissect_target")
                .withStyle(ChatFormatting.GRAY), true);
    }

    private static void severEndCrystalExplosive(ServerLevel level, ServerPlayer actor, EndCrystal crystal) {
        if (!BladeRules.permitsShortcut(actor)) return;
        crystal.getPersistentData().putBoolean(BlockPhysicsTraitHandler.TAG_SEVERED_EXPLOSIVE, true);
        ItemStack paper = JsonTraitPaperItem.createGenericConceptPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_explosive", "引爆爆炸法则 (Explosive)", "末影水晶");
        giveOrDrop(level, actor, actor, paper);
        ConceptSight.particles(level, ParticleTypes.ENCHANT, crystal.getX(), crystal.getY() + 0.8, crystal.getZ(), 20, 0.35, 0.4, 0.35, 0.08);
        ConceptSight.sound(level, crystal.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.9f, 1.45f);
        ConceptSight.tell(actor, Component.literal("✦ 已切断「末影水晶」的爆炸特性！它不再会引爆，并已提取「触发爆破法则纸」。")
                .withStyle(ChatFormatting.AQUA), true);
    }

    public static boolean isDissectableItemStack(ItemStack stack) {
        return stack != null && !stack.isEmpty() && !FluidBody.occupied(stack);
    }

    public static void openOffhandDissection(ServerPlayer player) {
        ItemStack offhand = player.getOffhandItem();
        if (isDissectableItemStack(offhand)) {
            openItemDissectionScreen(player, offhand, OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM, -1);
        } else {
            player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.no_offhand_item")
                    .withStyle(ChatFormatting.YELLOW), true);
        }
    }

    private static boolean consumeActionCooldown(ServerPlayer player, String tagKey, int cooldownTicks) {
        long now = player.serverLevel().getGameTime();
        if (now < player.getPersistentData().getLong(tagKey)) {
            return false;
        }
        player.getPersistentData().putLong(tagKey, now + cooldownTicks);
        return true;
    }

    public static void triggerTimeFreeze(ServerPlayer player) {
        if (WorldConceptHandler.isActionFrozen(player)) return;
        if (!consumeActionCooldown(player, "abovethememe:cd_freeze", 20)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        LivingEntity aimed = findAimedLiving(level, player, 24.0);
        if (aimed == null) {
            player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.no_time_target")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        int freezeTicks = ServerConfig.TIME_FREEZE_DURATION_SEC.get() * 20;
        AABB zoneBox = aimed.getBoundingBox().inflate(10.0);
        int frozenCount = 0;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, zoneBox,
                ent -> ent.isAlive() && ent != player && (ent == aimed || canConceptKnifeCut(player, ent)))) {
            SeveredCapabilityProvider.get(e).ifPresent(cap -> {
                cap.extendTimeFreeze(freezeTicks);
                SeveredCapabilityProvider.syncToPersistentData(e, cap);
                syncSever(e);
            });
            frozenCount++;
        }
        for (Projectile proj : level.getEntitiesOfClass(Projectile.class, zoneBox, Entity::isAlive)) {
            WorldConceptHandler.freezeProjectile(proj, freezeTicks);
        }
        Vec3 look = player.getLookAngle().normalize();
        ModNetwork.sendToTracking(aimed, new ConceptSlashPacket(
                aimed.getX(), aimed.getY() + aimed.getBbHeight() * 0.5, aimed.getZ(),
                (float) look.x, 0.0f, (float) look.z,
                0.0f, 1.0f, 0.0f,
                Math.max(4.8f, aimed.getBbWidth() * 2.5f), 0xFF44FFEE,
                ConceptSlashPacket.STYLE_TIME_FREEZE
        ));
        level.sendParticles(ParticleTypes.END_ROD, aimed.getX(), aimed.getY() + aimed.getBbHeight() * 0.5, aimed.getZ(), 24, 0.5, 0.7, 0.5, 0.05);
        level.playSound(null, aimed.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0f, 1.6f);
        if (frozenCount > 1) {
            player.displayClientMessage(Component.literal("⏱ [时间概念斩断] 已冻结「"
                    + aimed.getDisplayName().getString() + "」等 " + frozenCount + " 个目标！")
                    .withStyle(ChatFormatting.AQUA), true);
        } else {
            player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.time_freeze",
                    aimed.getDisplayName(), ServerConfig.TIME_FREEZE_DURATION_SEC.get()).withStyle(ChatFormatting.AQUA), true);
        }
    }

    public static void triggerTimeRewind(ServerPlayer player) {
        if (WorldConceptHandler.isActionFrozen(player)) return;
        Vec3 beforePos = player.position();
        Vec3 look = player.getLookAngle().normalize();
        if (SpaceTimeSeverHandler.rewindPlayerTwoSeconds(player)) {
            ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                    beforePos.x, beforePos.y + 1.0, beforePos.z,
                    (float) look.x, 0.0f, (float) look.z, 0.0f, 1.0f, 0.0f,
                    3.8f, 0xFF99EEFF, ConceptSlashPacket.STYLE_TIME_FREEZE
            ));
            ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    (float) look.x, 0.0f, (float) look.z, 0.0f, 1.0f, 0.0f,
                    4.2f, 0xFF44FFEE, ConceptSlashPacket.STYLE_TIME_FREEZE
            ));
        }
    }

    public static void triggerSpaceWarp(ServerPlayer player) {
        if (WorldConceptHandler.isActionFrozen(player)) return;
        if (!consumeActionCooldown(player, "abovethememe:cd_warp", 12)) {
            return;
        }
        com.abovethememe.core.authorbrush.VoidPrisonManager.tryBreakOwnPrisonWithMeta(player, "OOB-概念刀·空间裁切");
        ServerLevel level = player.serverLevel();
        Vec3 startPos = player.position();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(24.0)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        Vec3 dest = hit.getType() == HitResult.Type.BLOCK
                ? Vec3.atBottomCenterOf(hit.getBlockPos().relative(hit.getDirection()))
                : eye.add(look.scale(12.0));
        var wb = level.getWorldBorder();
        double minX = wb.getMinX() + 0.6, maxX = wb.getMaxX() - 0.6;
        double minZ = wb.getMinZ() + 0.6, maxZ = wb.getMaxZ() - 0.6;
        double cx = Math.max(minX, Math.min(maxX, dest.x));
        double cz = Math.max(minZ, Math.min(maxZ, dest.z));
        BlockPos destPos = BlockPos.containing(cx, dest.y, cz);
        if (!hasSafeWarpRoom(level, destPos, player.getBbHeight())) {
            if (hasSafeWarpRoom(level, destPos.above(), player.getBbHeight())) {
                destPos = destPos.above();
            } else {
                player.displayClientMessage(Component.literal("✦ 目标落点被实体方块阻挡，空间折叠受阻！").withStyle(ChatFormatting.YELLOW), true);
                return;
            }
        }
        dest = Vec3.atBottomCenterOf(destPos);
        ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                startPos.x, startPos.y + 1.1, startPos.z,
                (float) look.x, (float) look.y, (float) look.z, 0.0f, 1.0f, 0.0f,
                4.0f, 0xFFBB66FF, ConceptSlashPacket.STYLE_SPACE_FOLD
        ));
        // Iaido path slash across entities along the spatial fold corridor
        AABB pathBox = new AABB(startPos, dest).inflate(2.5);
        int pathHits = 0;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, pathBox,
                ent -> ent != player && ent.isAlive() && canConceptKnifeCut(player, ent))) {
            cutEntityHealthBar(player, e, detectForm(player), 0.35f, false, false);
            pathHits++;
            if (pathHits >= 4) {
                break;
            }
        }
        level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.3, 0.6, 0.3, 0.1);
        player.teleportTo(level, dest.x, dest.y, dest.z, player.getYRot(), player.getXRot());
        player.fallDistance = 0.0f;
        ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                dest.x, dest.y + 1.1, dest.z,
                (float) look.x, (float) look.y, (float) look.z, 0.0f, 1.0f, 0.0f,
                4.4f, 0xFF66EEFF, ConceptSlashPacket.STYLE_SPACE_FOLD
        ));
        level.sendParticles(ParticleTypes.END_ROD, dest.x, dest.y + 1.0, dest.z, 20, 0.3, 0.6, 0.3, 0.1);
        level.playSound(null, BlockPos.containing(dest), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.4f);
    }

    private static boolean hasSafeWarpRoom(ServerLevel level, BlockPos feet, float entityHeight) {
        if (!level.isInWorldBounds(feet) || !level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()) {
            return false;
        }
        return entityHeight <= 1.05f || (level.isInWorldBounds(feet.above())
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty());
    }

    public static void triggerRiftShield(ServerPlayer player) {
        if (WorldConceptHandler.isActionFrozen(player)) return;
        if (!consumeActionCooldown(player, "abovethememe:cd_rift", 20)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        int nearbyRifts = level.getEntitiesOfClass(SpatialRiftEntity.class, player.getBoundingBox().inflate(24.0),
                r -> r.isAlive() && r.getRiftType() == SpatialRiftEntity.TYPE_DEFLECT_SHIELD).size();
        if (nearbyRifts >= 6) {
            return;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 riftPos = eye.add(look.scale(2.5));
        SpatialRiftEntity rift = new SpatialRiftEntity(ModEntities.SPATIAL_RIFT.get(), level);
        rift.setPos(riftPos.x, riftPos.y - 1.0, riftPos.z);
        rift.setOwner(player);
        rift.setRiftType(SpatialRiftEntity.TYPE_DEFLECT_SHIELD);
        rift.setRiftYaw(player.getYRot());
        rift.setLifeTicks(100);
        level.addFreshEntity(rift);
        level.playSound(null, BlockPos.containing(riftPos), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.8f, 1.6f);
    }

    public static void triggerSkyTear(ServerPlayer player) {
        if (WorldConceptHandler.isActionFrozen(player)) return;
        if (!consumeActionCooldown(player, "abovethememe:cd_skytear", 40)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        boolean sunMode = level.isNight();
        SpaceTimeSeverHandler.addSkyTear(level, player.position(), sunMode);
        Vec3 look = player.getLookAngle().normalize();
        ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                player.getX(), player.getY() + 16.0, player.getZ(),
                (float) look.x, 0.0f, (float) look.z, 0.0f, 1.0f, 0.0f,
                14.0f, sunMode ? 0xFFFFDD66 : 0xFF9966FF,
                ConceptSlashPacket.STYLE_WORLD_LAW_CUT
        ));
        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 10.0, player.getZ(), 35, 3.0, 0.5, 3.0, 0.08);
        level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.9f, 1.5f);
        player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.sky_tear")
                .withStyle(ChatFormatting.YELLOW), true);
    }

    public static void toggleConceptOverrideAndSilence(ServerPlayer player) {
        if (!consumeActionCooldown(player, "abovethememe:cd_override", 10)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        SeveredCapabilityProvider.get(player).ifPresent(cap -> {
            boolean next = !cap.isConceptOverrideActive();
            cap.setConceptOverrideActive(next);
            SeveredCapabilityProvider.syncToPersistentData(player, cap);
            syncSever(player);
            player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.override_toggle",
                    next ? "ON" : "OFF").withStyle(next ? ChatFormatting.GREEN : ChatFormatting.RED), true);
        });
        SpaceTimeSeverHandler.addSilenceZone(level, player.position());
        Vec3 look = player.getLookAngle().normalize();
        ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                player.getX(), player.getY() + 1.2, player.getZ(),
                (float) look.x, 0.0f, (float) look.z, 0.0f, 1.0f, 0.0f,
                9.0f, 0xFFFF4488, ConceptSlashPacket.STYLE_WORLD_LAW_CUT
        ));
        level.sendParticles(ParticleTypes.SONIC_BOOM, player.getX(), player.getY() + 1.0, player.getZ(), 1, 0, 0, 0, 0);
    }

    public static void severPlayerUiCurseAndCooldown(ServerPlayer player) {
        if (WorldConceptHandler.isActionFrozen(player)) return;
        if (!consumeActionCooldown(player, "abovethememe:cd_uisever", 20)) {
            return;
        }
        com.abovethememe.core.authorbrush.VoidPrisonManager.tryBreakOwnPrisonWithMeta(player, "OOB-概念刀");
        List<MobEffectInstance> bad = new ArrayList<>();
        for (MobEffectInstance inst : player.getActiveEffects()) {
            if (inst.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                bad.add(inst);
            }
        }
        for (MobEffectInstance eff : bad) {
            player.removeEffect(eff.getEffect());
        }
        // Reset active item cooldowns in hotbar/hands
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (!st.isEmpty() && player.getCooldowns().isOnCooldown(st.getItem())) {
                player.getCooldowns().removeCooldown(st.getItem());
            }
        }
        player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.ui_severed")
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    public static void triggerRealityBreak(ServerPlayer player) {
        if (BladeRules.intercept(player)) return;
        if (!consumeActionCooldown(player, "abovethememe:cd_rbreak", 20)) {
            return;
        }
        com.abovethememe.core.authorbrush.VoidPrisonManager.tryBreakOwnPrisonWithMeta(player, "OOB-概念刀");
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
        if (right.lengthSqr() > 1e-4) {
            right = right.normalize();
        }
        // Temporarily freeze / exile hostile mobs or rival players in the right half of the player's view
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(24.0),
                ent -> ent != player && ent.isAlive() && canConceptKnifeCut(player, ent))) {
            Vec3 dir = e.position().subtract(eye);
            if (dir.dot(look) > 0.0 && dir.dot(right) >= 0.0) {
                SeveredCapabilityProvider.get(e).ifPresent(cap -> {
                    cap.extendTimeFreeze(80);
                    SeveredCapabilityProvider.syncToPersistentData(e, cap);
                    syncSever(e);
                });
            }
        }

        // Check if an interactive Desktop Portal Rift is already nearby -> trigger 2nd-stage Desktop Split
        player.getPersistentData().putLong("abovethememe:reality_break_grant_until", level.getGameTime() + 600L);
        boolean hasNearbyPortal = !level.getEntitiesOfClass(SpatialRiftEntity.class, player.getBoundingBox().inflate(8.0),
                r -> r.isAlive() && r.getRiftType() == SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ENTRY).isEmpty();
        if (hasNearbyPortal) {
            level.sendParticles(ParticleTypes.END_ROD, eye.x + look.x * 2.5, eye.y + look.y * 2.5, eye.z + look.z * 2.5, 24, 0.6, 0.8, 0.6, 0.1);
            level.playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.2f, 0.65f);
            ModNetwork.sendToPlayer(player, new RealityBreakPacket(true));
            return;
        }

        List<SpatialRiftEntity> ownPortals = level.getEntitiesOfClass(SpatialRiftEntity.class, player.getBoundingBox().inflate(64.0),
                r -> r.isAlive() && r.getRiftType() == SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ENTRY
                        && player.getUUID().equals(r.getOwnerUuid()));
        while (ownPortals.size() >= 16) {
            SpatialRiftEntity oldest = ownPortals.remove(0);
            oldest.discard();
        }

        // Spawn physical walk-in Desktop Portal Rift directly in front of the player (desktop reveals inside the rift!)
        Vec3 horizLook = new Vec3(look.x, 0.0, look.z);
        if (horizLook.lengthSqr() < 1e-4) {
            horizLook = new Vec3(0.0, 0.0, 1.0);
        } else {
            horizLook = horizLook.normalize();
        }
        Vec3 portalPos = player.position().add(horizLook.scale(2.6));
        BlockHitResult floorCheck = level.clip(new ClipContext(
                portalPos.add(0.0, 2.0, 0.0),
                portalPos.add(0.0, -4.0, 0.0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double portalY = floorCheck.getType() == HitResult.Type.BLOCK ? floorCheck.getLocation().y : player.getY();

        SpatialRiftEntity entryRift = new SpatialRiftEntity(ModEntities.SPATIAL_RIFT.get(), level);
        entryRift.setPos(portalPos.x, portalY, portalPos.z);
        entryRift.setOwner(player);
        entryRift.setRiftType(SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ENTRY);
        entryRift.setRiftYaw(player.getYRot());
        entryRift.setLifeTicks(600);
        entryRift.setPersistentRift(true);
        entryRift.setCustomName(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.portal_entry_label")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        entryRift.setCustomNameVisible(true);
        level.addFreshEntity(entryRift);

        ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                eye.x + look.x * 2.2, eye.y + look.y * 2.2, eye.z + look.z * 2.2,
                (float) look.x, (float) look.y, (float) look.z,
                (float) right.x, 0.3f, (float) right.z,
                5.5f,
                0xFF66EEFF
        ));
        level.sendParticles(ParticleTypes.END_ROD, portalPos.x, portalY + 1.4, portalPos.z, 32, 0.6, 1.1, 0.6, 0.08);
        level.playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.2f, 0.7f);
        level.playSound(null, BlockPos.containing(portalPos), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 0.75f, 1.5f);
        player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".reality_break.portal_opened")
                .withStyle(ChatFormatting.AQUA), true);
    }

    public static void severSpatialRift(ServerLevel level, ServerPlayer player, SpatialRiftEntity rift) {
        UUID riftId = rift.getUUID();
        // Recall any host/visitor currently inside this rift's shared desktop room
        SharedDesktopRoomManager.recallAllInRift(level, riftId);
        for (ServerPlayer sp : level.players()) {
            if (sp.getPersistentData().hasUUID("abovethememe:desktop_anchor_rift")
                    && riftId.equals(sp.getPersistentData().getUUID("abovethememe:desktop_anchor_rift"))) {
                forceExitDesktopWalk(sp, true);
            }
        }
        ModNetwork.sendToTracking(rift, new ConceptSlashPacket(
                rift.getX(), rift.getY() + 1.5, rift.getZ(),
                0.0f, 0.0f, 1.0f, 1.0f, 0.4f, 0.0f, 4.5f, 0xFF66EEFF
        ));
        ModNetwork.sendToTracking(rift, new ConceptSlashPacket(
                rift.getX(), rift.getY() + 1.5, rift.getZ(),
                1.0f, 0.0f, 0.0f, -0.5f, 0.7f, 0.3f, 4.5f, 0xFFFF55FF
        ));
        level.sendParticles(ParticleTypes.END_ROD, rift.getX(), rift.getY() + 1.4, rift.getZ(), 36, 0.6, 1.0, 0.6, 0.12);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, rift.getX(), rift.getY() + 1.4, rift.getZ(), 24, 0.5, 0.9, 0.5, 0.1);
        level.playSound(null, rift.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.2f, 0.75f);
        level.playSound(null, rift.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.7f);
        rift.discard();
        player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.rift_severed")
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    public static void enterDesktopWalkFromPortal(ServerPlayer player, SpatialRiftEntity portal) {
        if (!player.isAlive() || player.isSpectator()) {
            return;
        }
        boolean alreadyWalking = SeveredCapabilityProvider.get(player).map(c -> c.getDesktopWalkTicks() > 0).orElse(false);
        if (alreadyWalking) {
            return;
        }
        ServerLevel level = player.serverLevel();
        UUID hostUuid = portal.getOwnerUuid() != null ? portal.getOwnerUuid() : player.getUUID();
        ServerPlayer host = resolveServerPlayer(level, hostUuid);
        if (host == null && portal.getCachedOwnerPlayer() != null
                && portal.getCachedOwnerPlayer().getUUID().equals(hostUuid)) {
            host = portal.getCachedOwnerPlayer();
        }
        if (host == null || !host.isAlive()) {
            player.getPersistentData().putLong("abovethememe:desktop_reenter_grace", level.getGameTime() + 40L);
            player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.host_offline")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }

        if (!activateDesktopWalk(player, host, portal, true)) {
            return;
        }
        boolean visitingRemote = !host.getUUID().equals(player.getUUID());
        int maxSec = ServerConfig.DESKTOP_WALK_MAX_SEC.get();
        int clientDurationTicks = maxSec <= 0 ? 0 : maxSec * 20;
        if (player.connection != null) {
            ModNetwork.sendToPlayer(player, new DesktopWalkStatePacket(
                    true, clientDurationTicks, host.getUUID(), host.getName().getString(), visitingRemote));
        }
        SharedDesktopRoomManager.joinRoom(player, host, portal);
        if (visitingRemote) {
            player.displayClientMessage(Component.translatable(
                    "message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.visiting_notice",
                    host.getName().getString()).withStyle(ChatFormatting.AQUA), true);
        }
    }

    @Nullable
    private static ServerPlayer resolveServerPlayer(ServerLevel level, UUID uuid) {
        if (level.getServer() != null) {
            ServerPlayer listed = level.getServer().getPlayerList().getPlayer(uuid);
            if (listed != null) {
                return listed;
            }
            for (ServerLevel lvl : level.getServer().getAllLevels()) {
                var p = lvl.getPlayerByUUID(uuid);
                if (p instanceof ServerPlayer sp) {
                    return sp;
                }
            }
        }
        return null;
    }

    public static void setDesktopWalkState(ServerPlayer player, boolean active) {
        ServerLevel level = player.serverLevel();
        long nowTick = level.getGameTime();
        if (active) {
            if (nowTick < player.getPersistentData().getLong("abovethememe:desktop_toggle_cd")) {
                return;
            }
            player.getPersistentData().putLong("abovethememe:desktop_toggle_cd", nowTick + 20L);
            if (!player.isAlive() || player.isSpectator() || !hasConceptKnifeInInventory(player)) {
                return;
            }
            boolean hasPortalOrGrant = nowTick <= player.getPersistentData().getLong("abovethememe:reality_break_grant_until")
                    || !level.getEntitiesOfClass(SpatialRiftEntity.class, player.getBoundingBox().inflate(24.0),
                    sr -> sr.isAlive() && (sr.getRiftType() == SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ENTRY
                            || sr.getRiftType() == SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ANCHOR)).isEmpty();
            if (!hasPortalOrGrant) {
                return;
            }
            SpatialRiftEntity marker = findOrReuseAnchorRift(player, level);
            if (marker == null) {
                marker = new SpatialRiftEntity(ModEntities.SPATIAL_RIFT.get(), level);
                marker.setPos(player.getX(), player.getY(), player.getZ());
                marker.setOwner(player);
                marker.setRiftYaw(player.getYRot());
                marker.setLifeTicks(600);
                level.addFreshEntity(marker);
            }
            if (!activateDesktopWalk(player, player, marker, false)) {
                return;
            }
            SharedDesktopRoomManager.joinRoom(player, player, marker);
        } else {
            boolean wasWalking = SeveredCapabilityProvider.get(player).map(c -> c.getDesktopWalkTicks() > 0).orElse(false);
            if (!wasWalking) {
                return;
            }
            forceExitDesktopWalk(player, true);
        }
    }

    @Nullable
    private static SpatialRiftEntity findOrReuseAnchorRift(ServerPlayer player, ServerLevel level) {
        if (player.getPersistentData().hasUUID("abovethememe:desktop_anchor_rift")) {
            Entity existing = level.getEntity(player.getPersistentData().getUUID("abovethememe:desktop_anchor_rift"));
            if (existing instanceof SpatialRiftEntity sr && sr.isAlive()) {
                return sr;
            }
        }
        List<SpatialRiftEntity> nearbyEntries = level.getEntitiesOfClass(SpatialRiftEntity.class, player.getBoundingBox().inflate(16.0),
                sr -> sr.isAlive() && (sr.getRiftType() == SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ENTRY
                        || sr.getRiftType() == SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ANCHOR));
        return nearbyEntries.isEmpty() ? null : nearbyEntries.get(0);
    }

    private static boolean activateDesktopWalk(ServerPlayer player, ServerPlayer host,
                                               @Nullable SpatialRiftEntity marker, boolean allowWithoutKnife) {
        if (!player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (!allowWithoutKnife && !hasConceptKnifeInInventory(player)) {
            return false;
        }
        boolean alreadyWalking = SeveredCapabilityProvider.get(player).map(c -> c.getDesktopWalkTicks() > 0).orElse(false);
        if (alreadyWalking) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        int maxSec = ServerConfig.DESKTOP_WALK_MAX_SEC.get();
        boolean unlimited = maxSec <= 0;
        int capTicks = unlimited ? (Integer.MAX_VALUE / 2) : (maxSec * 20);

        SeveredCapabilityProvider.get(player).ifPresent(cap -> {
            cap.setDesktopWalkTicks(capTicks);
            SeveredCapabilityProvider.syncToPersistentData(player, cap);
            syncSever(player);
        });
        player.setInvisible(true);
        player.invulnerableTime = unlimited ? 72000 : capTicks;
        player.getPersistentData().putDouble("abovethememe:desktop_anchor_x", player.getX());
        player.getPersistentData().putDouble("abovethememe:desktop_anchor_y", player.getY());
        player.getPersistentData().putDouble("abovethememe:desktop_anchor_z", player.getZ());
        player.getPersistentData().putString("abovethememe:desktop_anchor_dim", level.dimension().location().toString());
        player.getPersistentData().putUUID("abovethememe:desktop_room_host", host.getUUID());

        if (marker != null) {
            marker.setRiftType(SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ANCHOR);
            marker.setPersistentRift(true);
            marker.setCustomName(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.rift_label",
                    host.getName().getString()).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
            marker.setCustomNameVisible(true);
            player.getPersistentData().putUUID("abovethememe:desktop_anchor_rift", marker.getUUID());
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, marker.getX(), marker.getY() + 1.2, marker.getZ(), 36, 0.5, 1.0, 0.5, 0.12);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.5f);
        return true;
    }

    public static void forceExitDesktopWalk(ServerPlayer player, boolean notifyClient) {
        ServerLevel level = player.serverLevel();
        SharedDesktopRoomManager.leaveRoom(player, level.getServer());

        SeveredCapabilityProvider.get(player).ifPresent(cap -> {
            cap.setDesktopWalkTicks(0);
            SeveredCapabilityProvider.syncToPersistentData(player, cap);
            syncSever(player);
        });
        player.setInvisible(false);
        player.invulnerableTime = notifyClient ? 30 : 0;
        if (notifyClient) {
            player.getPersistentData().putLong("abovethememe:desktop_reenter_grace", level.getGameTime() + 50L);
        }

        String anchorDim = player.getPersistentData().getString("abovethememe:desktop_anchor_dim");
        boolean sameDimAnchor = anchorDim.isEmpty() || anchorDim.equals(level.dimension().location().toString());
        boolean teleportedToRift = false;
        if (player.getPersistentData().hasUUID("abovethememe:desktop_anchor_rift")) {
            UUID riftId = player.getPersistentData().getUUID("abovethememe:desktop_anchor_rift");
            Entity rift = sameDimAnchor ? level.getEntity(riftId) : null;
            if (rift instanceof SpatialRiftEntity sr && sr.isAlive()) {
                if (player.isAlive()) {
                    player.teleportTo(level, sr.getX(), sr.getY(), sr.getZ(), player.getYRot(), player.getXRot());
                    teleportedToRift = true;
                }
                if (SharedDesktopRoomManager.hasRemainingMembersInRift(riftId)) {
                    sr.setRiftType(SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ANCHOR);
                    SharedDesktopRoomManager.refreshRiftLabelIfPresent(sr);
                } else {
                    sr.setRiftType(SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ENTRY);
                    sr.setPersistentRift(true);
                    sr.setCustomName(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.portal_entry_label")
                            .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
                    sr.setCustomNameVisible(true);
                }
            }
            player.getPersistentData().remove("abovethememe:desktop_anchor_rift");
        }
        if (!teleportedToRift && player.isAlive() && sameDimAnchor && player.getPersistentData().contains("abovethememe:desktop_anchor_x")) {
            double ax = player.getPersistentData().getDouble("abovethememe:desktop_anchor_x");
            double ay = player.getPersistentData().getDouble("abovethememe:desktop_anchor_y");
            double az = player.getPersistentData().getDouble("abovethememe:desktop_anchor_z");
            player.teleportTo(level, ax, ay, az, player.getYRot(), player.getXRot());
        }
        player.getPersistentData().remove("abovethememe:desktop_anchor_x");
        player.getPersistentData().remove("abovethememe:desktop_anchor_y");
        player.getPersistentData().remove("abovethememe:desktop_anchor_z");
        player.getPersistentData().remove("abovethememe:desktop_anchor_dim");
        player.getPersistentData().remove("abovethememe:desktop_room_host");

        if (notifyClient) {
            level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.1, player.getZ(), 28, 0.4, 0.8, 0.4, 0.08);
            level.playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.9f, 1.5f);
            if (player.connection != null) {
                ModNetwork.sendToPlayer(player, new DesktopWalkStatePacket(false, 0));
            }
        }
    }

    @SubscribeEvent
    public static void onContainerClose(net.neoforged.neoforge.event.entity.player.PlayerContainerEvent.Close event) {
        EXTERNAL_DISSECT_SESSIONS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        EXTERNAL_DISSECT_SESSIONS.remove(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer sp) {
            SharedDesktopRoomManager.onHostLoggedOut(sp);
            boolean walking = SeveredCapabilityProvider.get(sp).map(c -> c.getDesktopWalkTicks() > 0).orElse(false);
            if (walking || sp.getPersistentData().contains("abovethememe:desktop_anchor_x")
                    || sp.getPersistentData().hasUUID("abovethememe:desktop_anchor_rift")
                    || SharedDesktopRoomManager.getRoomHost(sp.getUUID()) != null) {
                forceExitDesktopWalk(sp, false);
            }
        }
    }

    private static boolean canUseDesktopBlade(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && hasConceptKnifeInInventory(player)
                && BladeRules.permitsShortcut(player);
    }

    private static boolean checkDesktopActionAuth(ServerPlayer player) {
        if (!canUseDesktopBlade(player)) {
            return false;
        }
        boolean walking = SeveredCapabilityProvider.get(player).map(c -> c.getDesktopWalkTicks() > 0).orElse(false);
        if (!walking) {
            return false;
        }
        long now = player.serverLevel().getGameTime();
        if (now < player.getPersistentData().getLong("abovethememe:desktop_action_cd")) {
            return false;
        }
        player.getPersistentData().putLong("abovethememe:desktop_action_cd", now + 6L);
        return true;
    }

    public static void handleDesktopCounterAttack(ServerPlayer player, boolean throwTnt) {
        if (!checkDesktopActionAuth(player)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        LivingEntity target = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(24.0),
                        e -> e != player && e.isAlive() && canConceptKnifeCut(player, e))
                .stream()
                .min(java.util.Comparator.comparingDouble(player::distanceToSqr))
                .orElse(null);
        if (target == null) {
            return;
        }
        if (throwTnt) {
            level.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 2, 0.2, 0.2, 0.2, 0.0);
            level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.8f, 1.3f);
            ModMechanicSeverHandler.executeConceptBypassHit(
                    target, level.damageSources().playerAttack(player), 16.0f,
                    () -> target.hurt(level.damageSources().playerAttack(player), 16.0f), true);
        } else {
            bisectAndSeverLiving(player, target, detectForm(player));
        }
    }

    public static void handleDesktopAction(ServerPlayer player, DesktopActionPacket.Action action, int entityId, float power) {
        if (action == DesktopActionPacket.Action.RETURN_SKY_DROP) {
            boolean walking = SeveredCapabilityProvider.get(player).map(c -> c.getDesktopWalkTicks() > 0).orElse(false);
            if (!walking) {
                return;
            }
            ServerLevel level = player.serverLevel();
            boolean canStrike = canUseDesktopBlade(player);
            forceExitDesktopWalk(player, true);
            if (canStrike) {
                ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                        player.getX(), player.getY() + 1.0, player.getZ(),
                        0.0f, 0.0f, 1.0f, 0.0f, 1.0f, 0.0f, 7.5f, 0xFF66EEFF
                ));
                ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                        player.getX(), player.getY() + 1.2, player.getZ(),
                        1.0f, 0.0f, 0.0f, 0.5f, 0.86f, 0.0f, 7.5f, 0xFFFF55FF
                ));
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(10.0),
                        ent -> ent != player && ent.isAlive() && canConceptKnifeCut(player, ent))) {
                    bisectAndSeverLiving(player, e, BorrowedForm.PAPER_WIDE);
                    Vec3 away = e.position().subtract(player.position());
                    Vec3 dir = away.lengthSqr() < 1e-4 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(away.x, 0.0, away.z).normalize();
                    e.setDeltaMovement(dir.x * 1.4, 0.75, dir.z * 1.4);
                    e.hurtMarked = true;
                }
                level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, player.getX(), player.getY() + 0.5, player.getZ(), 1, 0, 0, 0, 0);
                level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 1.0f, 1.3f);
                player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.sky_drop")
                        .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
            }
            return;
        }
        if (action == DesktopActionPacket.Action.SLASH_WINDOW) {
            handleDesktopCounterAttack(player, false);
            return;
        }
        if (action == DesktopActionPacket.Action.EXPLODE_WINDOW) {
            handleDesktopCounterAttack(player, true);
            return;
        }
        if (!checkDesktopActionAuth(player)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        switch (action) {
            case SHAKE_WINDOW -> {
                float safePower = Float.isFinite(power) ? power : 1.0f;
                float impulse = Math.max(0.5f, Math.min(2.2f, safePower));
                int tossed = 0;
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(18.0),
                        ent -> ent != player && ent.isAlive() && canConceptKnifeCut(player, ent))) {
                    double dx = (level.random.nextDouble() - 0.5) * 1.8 * impulse;
                    double dz = (level.random.nextDouble() - 0.5) * 1.8 * impulse;
                    e.setDeltaMovement(dx, 0.55 * impulse, dz);
                    e.hurtMarked = true;
                    ModMechanicSeverHandler.executeConceptBypassHit(
                            e, level.damageSources().playerAttack(player), 5.0f * impulse,
                            () -> e.hurt(level.damageSources().playerAttack(player), 5.0f * impulse), true);
                    tossed++;
                }
                for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(16.0))) {
                    item.setDeltaMovement((level.random.nextDouble() - 0.5) * 0.8 * impulse, 0.45 * impulse, (level.random.nextDouble() - 0.5) * 0.8 * impulse);
                    item.hurtMarked = true;
                }
                if (tossed > 0) {
                    level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.65f, 1.2f);
                    player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.window_shaken", tossed)
                            .withStyle(ChatFormatting.GOLD), true);
                }
            }
            case SPLIT_WINDOW -> {
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(18.0),
                        ent -> ent != player && ent.isAlive() && canConceptKnifeCut(player, ent))) {
                    SeveredCapabilityProvider.get(e).ifPresent(cap -> {
                        cap.extendTimeFreeze(100);
                        SeveredCapabilityProvider.syncToPersistentData(e, cap);
                        syncSever(e);
                    });
                }
                ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                        player.getX(), player.getY() + 1.4, player.getZ(),
                        0.0f, 0.0f, 1.0f, 1.0f, 0.0f, 0.0f, 6.0f, 0xFF66EEFF
                ));
                level.playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.1f, 0.8f);
                player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.window_split")
                        .withStyle(ChatFormatting.AQUA), true);
            }
            case YANK_MOB -> {
                LivingEntity target = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(24.0),
                                e -> e != player && e.isAlive() && canConceptKnifeCut(player, e))
                        .stream()
                        .min(java.util.Comparator.comparingDouble(player::distanceToSqr))
                        .orElse(null);
                if (target != null) {
                    player.getPersistentData().putUUID("abovethememe:desktop_yanked_uuid", target.getUUID());
                    net.minecraft.nbt.ListTag yankedList = player.getPersistentData().getList("abovethememe:desktop_yanked_uuids", net.minecraft.nbt.Tag.TAG_STRING);
                    String targetStr = target.getUUID().toString();
                    for (int yi = yankedList.size() - 1; yi >= 0; yi--) {
                        if (targetStr.equals(yankedList.getString(yi))) {
                            yankedList.remove(yi);
                        }
                    }
                    while (yankedList.size() >= 4) {
                        yankedList.remove(0);
                    }
                    yankedList.add(net.minecraft.nbt.StringTag.valueOf(targetStr));
                    player.getPersistentData().put("abovethememe:desktop_yanked_uuids", yankedList);
                    SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                        cap.extendTimeFreeze(240);
                        SeveredCapabilityProvider.syncToPersistentData(target, cap);
                        syncSever(target);
                    });
                    level.sendParticles(ParticleTypes.REVERSE_PORTAL, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 24, 0.4, 0.6, 0.4, 0.12);
                    level.playSound(null, target.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 1.6f);
                    ModNetwork.sendToPlayer(player, new DesktopMobSyncPacket(target.getId()));
                    player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.mob_yanked", target.getDisplayName())
                            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                }
            }
            case DELETE_MOB -> {
                Entity found = level.getEntity(entityId);
                boolean isYanked = found != null && player.getPersistentData().hasUUID("abovethememe:desktop_yanked_uuid")
                        && found.getUUID().equals(player.getPersistentData().getUUID("abovethememe:desktop_yanked_uuid"));
                if (!isYanked && found != null && player.getPersistentData().contains("abovethememe:desktop_yanked_uuids", net.minecraft.nbt.Tag.TAG_LIST)) {
                    net.minecraft.nbt.ListTag yankedList = player.getPersistentData().getList("abovethememe:desktop_yanked_uuids", net.minecraft.nbt.Tag.TAG_STRING);
                    String fStr = found.getUUID().toString();
                    for (int yi = 0; yi < yankedList.size(); yi++) {
                        if (fStr.equals(yankedList.getString(yi))) {
                            isYanked = true;
                            break;
                        }
                    }
                }
                if (found instanceof LivingEntity target && target != player && target.isAlive()
                        && canConceptKnifeCut(player, target)
                        && !(target instanceof net.minecraft.world.entity.OwnableEntity own && own.getOwnerUUID() != null && !own.getOwnerUUID().equals(player.getUUID()))
                        && (isYanked || (target.distanceToSqr(player) <= 24.0 * 24.0 && player.hasLineOfSight(target)))) {
                    if (player.getPersistentData().hasUUID("abovethememe:desktop_yanked_uuid")
                            && target.getUUID().equals(player.getPersistentData().getUUID("abovethememe:desktop_yanked_uuid"))) {
                        player.getPersistentData().remove("abovethememe:desktop_yanked_uuid");
                    }
                    if (player.getPersistentData().contains("abovethememe:desktop_yanked_uuids", net.minecraft.nbt.Tag.TAG_LIST)) {
                        net.minecraft.nbt.ListTag yankedList = player.getPersistentData().getList("abovethememe:desktop_yanked_uuids", net.minecraft.nbt.Tag.TAG_STRING);
                        String tStr = target.getUUID().toString();
                        for (int yi = yankedList.size() - 1; yi >= 0; yi--) {
                            if (tStr.equals(yankedList.getString(yi))) {
                                yankedList.remove(yi);
                            }
                        }
                    }
                    target.setLastHurtByPlayer(player);
                    ModMechanicSeverHandler.forceConceptKill(target, level.damageSources().playerAttack(player));
                    if (target.getHealth() > 0.0f) {
                        target.getPersistentData().remove("abovethememe:sever_killed");
                    } else {
                        net.minecraft.world.entity.ExperienceOrb.award(level, target.position(), 25);
                    }
                    level.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 32, 0.5, 0.7, 0.5, 0.12);
                    level.playSound(null, target.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0f, 1.7f);
                    player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.mob_deleted", target.getDisplayName())
                            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
                }
            }
            case RECYCLE_BIN -> {
                severPlayerUiCurseAndCooldown(player);
                ItemStack main = player.getMainHandItem();
                if (!ConceptBladeAttachment.isAttached(main)
                        && ((main.getItem() instanceof JsonTraitPaperItem && !ConceptRules.special(main))
                        || main.getItem() instanceof SeveredHealthBarItem)) {
                    main.shrink(1);
                    player.giveExperiencePoints(60);
                    player.setHealth(player.getMaxHealth());
                    level.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.9f, 1.3f);
                }
                player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.recycle_bin")
                        .withStyle(ChatFormatting.GREEN), true);
            }
            case RETURN_SKY_DROP -> {
            }
        }
    }

    private static Vec3 findClosestBoxPoint(Vec3 eyePos, AABB box) {
        return new Vec3(
                net.minecraft.util.Mth.clamp(eyePos.x, box.minX, box.maxX),
                net.minecraft.util.Mth.clamp(eyePos.y, box.minY, box.maxY),
                net.minecraft.util.Mth.clamp(eyePos.z, box.minZ, box.maxZ)
        );
    }

    private static java.util.Optional<Vec3> clipEntityOrParts(Entity e, LivingEntity liv, Vec3 eye, Vec3 end, double inflate) {
        var bounds = e.getBoundingBox().inflate(inflate);
        if (bounds.contains(eye)) return java.util.Optional.of(eye);
        java.util.Optional<Vec3> direct = bounds.clip(eye, end);
        if (direct.isPresent()) {
            return direct;
        }
        if (liv.isMultipartEntity() && liv.getParts() != null) {
            Vec3 bestHit = null;
            double bestSq = Double.MAX_VALUE;
            for (var part : liv.getParts()) {
                if (part != null) {
                    java.util.Optional<Vec3> pHit = part.getBoundingBox().inflate(inflate).clip(eye, end);
                    if (pHit.isPresent()) {
                        double sq = eye.distanceToSqr(pHit.get());
                        if (sq < bestSq) {
                            bestSq = sq;
                            bestHit = pHit.get();
                        }
                    }
                }
            }
            if (bestHit != null) {
                return java.util.Optional.of(bestHit);
            }
        }
        return java.util.Optional.empty();
    }

    @Nullable
    public static LivingEntity findAimedLiving(ServerLevel level, ServerPlayer player, double maxRange) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(maxRange));
        AABB box = player.getBoundingBox().expandTowards(look.scale(maxRange)).inflate(1.2);
        LivingEntity best = null;
        double bestDist = maxRange + 1.0;
        for (Entity e : level.getEntities(player, box, ent -> ent.isAlive() && ent != player)) {
            LivingEntity liv = EntityUtils.unwrapLiving(e);
            if (liv != null && canConceptKnifeCut(player, liv)) {
                java.util.Optional<Vec3> hit = clipEntityOrParts(e, liv, eye, end, 0.5);
                if (hit.isPresent()) {
                    double d = hit.get().distanceTo(eye);
                    if (d < bestDist) {
                        bestDist = d;
                        best = liv;
                    }
                }
            }
        }
        return best;
    }

    @Nullable
    public static LivingEntity findAimedGiantLiving(ServerLevel level, ServerPlayer player, double maxRange) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(maxRange));
        AABB box = player.getBoundingBox().expandTowards(look.scale(maxRange)).inflate(6.0);
        LivingEntity best = null;
        double bestDist = maxRange + 1.0;
        for (Entity e : level.getEntities(player, box, ent -> ent.isAlive() && ent != player)) {
            LivingEntity liv = EntityUtils.unwrapLiving(e);
            if (liv == null || !canConceptKnifeCut(player, liv)) {
                continue;
            }
            boolean isGiantOrBoss = liv.getBbWidth() >= 3.5f || liv.getBbHeight() >= 3.5f
                    || liv.getMaxHealth() >= 200.0f || liv.isMultipartEntity()
                    || KnifeBossTargets.isBoss(liv);
            if (!isGiantOrBoss) {
                continue;
            }
            java.util.Optional<Vec3> hit = clipEntityOrParts(e, liv, eye, end, 1.8);
            if (hit.isPresent()) {
                double d = hit.get().distanceTo(eye);
                if (d < bestDist) {
                    bestDist = d;
                    best = liv;
                }
            }
        }
        return best;
    }

    private static boolean severCombatLawConcept(ServerLevel level, LivingEntity target, ISeveredCapability cap,
                                                 String lawId, @Nullable ServerPlayer receiver) {
        String key;
        String bioId;
        String title;
        switch (lawId) {
            case "combat_law:attack" -> {
                key = EntityConceptRulesHandler.KEY_SEVERED_ATTACK;
                bioId = EntityConceptRulesHandler.BIO_CONCEPT_ATTACK_SURGE;
                title = "攻击概念已被抹除 · 攻击力增幅纸";
            }
            case "combat_law:defense" -> {
                key = EntityConceptRulesHandler.KEY_SEVERED_DEFENSE;
                bioId = EntityConceptRulesHandler.BIO_CONCEPT_DEFENSE_AEGIS;
                title = "防御概念已被抹除 · 概念护壁纸";
                if (cap.hasSeveredKey(key)) return false;
                EntityReturn.remember(target, key).putFloat("absorption", target.getAbsorptionAmount());
                target.setAbsorptionAmount(0.0f);
                target.removeEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE);
            }
            case "combat_law:invuln" -> {
                key = EntityConceptRulesHandler.KEY_SEVERED_INVULN;
                bioId = EntityConceptRulesHandler.BIO_CONCEPT_INVULN_FRAME;
                title = "无敌帧概念已被抹除 · 无敌帧延长纸";
                if (cap.hasSeveredKey(key)) return false;
                EntityReturn.remember(target, key).putBoolean("invulnerable", target.isInvulnerable());
                target.invulnerableTime = 0;
                target.setInvulnerable(false);
            }
            default -> {
                return false;
            }
        }
        if (cap.hasSeveredKey(key)) {
            return false;
        }
        cap.addSeveredKey(key);
        ItemStack paper = JsonTraitPaperItem.createBioPassivePaper(bioId, target.getDisplayName().getString());
        StackData.getOrCreateTag(paper).putString(JsonTraitPaperItem.TAG_DISPLAY_LABEL, title);
        giveOrDrop(level, target, receiver, EntityReturn.mark(paper, target, key));
        return true;
    }

    private static void emitSlashVisual(ServerLevel level, ServerPlayer player, double reach) {
        Vec3 look = player.getLookAngle().normalize();
        Vec3 p = player.getEyePosition().add(look.scale(Math.min(3.8, reach * 0.45)));
        Vec3 normal = BlockSliceProcessor.computeCutNormal(player, detectForm(player));
        boolean metaExec = player.isShiftKeyDown();
        ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                p.x, p.y, p.z,
                (float) look.x, (float) look.y, (float) look.z,
                (float) normal.x, (float) normal.y, (float) normal.z,
                (float) Math.min(9.5, Math.max(4.2, reach * 0.55)),
                metaExec ? 0xFFFF4477 : 0xFF66EEFF,
                metaExec ? ConceptSlashPacket.STYLE_BISECT_EXECUTION : ConceptSlashPacket.STYLE_SPATIAL_CLEAVE
        ));
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9f, metaExec ? 1.25f : 1.7f);
        level.playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.45f, 1.85f);
    }

    // Track death position & allow DeathScreen "You Died!" slash revival
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CompoundTagUtil.saveDeathOrigin(player);
            if (SharedDesktopRoomManager.getRemoteVisitorCount(player.getUUID()) > 0) {
                SharedDesktopRoomManager.onHostLoggedOut(player);
            }
            boolean walking = SeveredCapabilityProvider.get(player).map(c -> c.getDesktopWalkTicks() > 0).orElse(false);
            if (walking || SharedDesktopRoomManager.getRoomHost(player.getUUID()) != null) {
                forceExitDesktopWalk(player, true);
            }
        }
    }

    public static void sendDeathKnifeStatus(ServerPlayer player, boolean available) {
        if (player == null || player.level().isClientSide) {
            return;
        }
        CompoundTag tag = SeveredCapabilityProvider.get(player)
                .map(ISeveredCapability::serializeNBT)
                .orElse(null);
        if (tag == null) {
            tag = new CompoundTag();
            tag.putBoolean("abovethememe:death_knife_only", true);
        } else {
            tag.remove("borrowedContainerTag");
        }
        tag.putBoolean(TAG_DEATH_KNIFE_AVAILABLE, available);
        ModNetwork.sendToPlayer(player, new SeverSyncPacket(player.getId(), tag));
    }

    public static boolean hasDeathBladeInInventory(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (BladeRules.canCutOutward(player.getInventory().getItem(i))) return true;
        }
        return false;
    }

    private static boolean hasSavedItem(CompoundTag data, String key, java.util.function.Predicate<ItemStack> matches) {
        ListTag stacks = data.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < stacks.size(); i++) {
            if (matches.test(StackData.load(stacks.getCompound(i)))) return true;
        }
        return false;
    }

    // Both death actions can be granted by the same physical stack, regardless of
    // which event retained it. Old flags are only hints, never proof of ownership.
    public static boolean hasRetainedDeathItem(ServerPlayer player, java.util.function.Predicate<ItemStack> matches) {
        CompoundTag data = player.getPersistentData();
        return hasSavedItem(data, TAG_KEPT_BLADE_STACKS, matches)
                || EntityConceptRulesHandler.keepsInventoryOnDeath(player)
                    && hasSavedItem(data, EntityConceptRulesHandler.TAG_KEPT_INV_TEMP, matches)
                || hasSavedItem(data, com.abovethememe.core.authorbrush.AuthorAnnotationManager.TAG_SOULBOUND_VAULT, matches)
                || hasSavedItem(data, com.abovethememe.core.authorbrush.AuthorBrushEvents.TAG_SAVED_BRUSH_LIST, matches)
                || data.contains(com.abovethememe.core.authorbrush.AuthorBrushEvents.TAG_SAVED_BRUSH_NBT, Tag.TAG_COMPOUND)
                    && matches.test(StackData.load(data.getCompound(
                            com.abovethememe.core.authorbrush.AuthorBrushEvents.TAG_SAVED_BRUSH_NBT)));
    }

    public static boolean canSeverDeath(ServerPlayer player) {
        return hasDeathBladeInInventory(player) || hasRetainedDeathItem(player, BladeRules::canCutOutward);
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            sendDeathKnifeStatus(sp, sp.isDeadOrDying() && canSeverDeath(sp));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW, receiveCanceled = true)
    public static void syncDeathBladeAfterDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            boolean available = canSeverDeath(player);
            player.getPersistentData().putBoolean(TAG_KEEP_KNIFE_ON_RESPAWN, available);
            sendDeathKnifeStatus(player, available);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
    public static void onLivingDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ListTag keptList = new ListTag();
            if (!event.isCanceled()) {
                Iterator<ItemEntity> it = event.getDrops().iterator();
                while (it.hasNext()) {
                    ItemStack st = it.next().getItem();
                    // An attached brush is saved once by AuthorBrushEvents and grants both actions.
                    if (!(st.getItem() instanceof AuthorBrushItem) && ConceptBladeAttachment.isConceptBlade(st)) {
                        keptList.add(StackData.save(st, new CompoundTag()));
                        it.remove();
                    }
                }
                if (!keptList.isEmpty()) {
                    player.getPersistentData().put(TAG_KEPT_BLADE_STACKS, keptList);
                }
            }
            if (!event.isCanceled()
                    && SeveredCapabilityProvider.get(player).map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_LOOT_TABLE)).orElse(false)) {
                event.getDrops().removeIf(drop -> !(drop.getItem().getItem() instanceof AuthorBrushItem));
            }
        } else if (!event.isCanceled()) {
            LivingEntity victim = event.getEntity();
            if (SeveredCapabilityProvider.get(victim).map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_LOOT_TABLE)).orElse(false)) {
                event.getDrops().clear();
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            CompoundTag data = sp.getPersistentData();
            ListTag kept = data.getList(TAG_KEPT_BLADE_STACKS, Tag.TAG_COMPOUND);
            data.remove(TAG_KEPT_BLADE_STACKS);
            data.remove(TAG_KEEP_KNIFE_ON_RESPAWN);
            data.remove(EntityConceptRulesHandler.TAG_KEPT_INV_HAS_KNIFE);
            for (int i = 0; i < kept.size(); i++) {
                ConceptBladeAttachment.returnKeptItem(sp, StackData.load(kept.getCompound(i)));
            }
            sendDeathKnifeStatus(sp, false);
        }
    }

    public static void trySeverDeathAndRevive(ServerPlayer player) {
        if (!player.isDeadOrDying() || !canSeverDeath(player)) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(player).orElse(null);
        long now = player.serverLevel().getGameTime();
        if (cap != null && now < cap.getSeverDeathCooldownEndTick()) {
            return;
        }

        InPlaceReviveHelper.DeathOrigin origin = InPlaceReviveHelper.resolveDeathOrigin(player);
        ServerPlayer revived = InPlaceReviveHelper.respawnInPlace(player, origin, true);
        ServerLevel destLevel = origin.level();

        revived.invulnerableTime = 60;
        SeveredCapabilityProvider.get(revived).ifPresent(newCap -> {
            newCap.setHalfDeadTicks(600); // 30s half max health penalty
            newCap.setSeverDeathCooldownEndTick(revived.serverLevel().getGameTime() + ServerConfig.SEVER_DEATH_COOLDOWN_SEC.get() * 20L);
            SeveredCapabilityProvider.syncToPersistentData(revived, newCap);
            syncSever(revived);
        });
        sendDeathKnifeStatus(revived, false);
        revived.setHealth(Math.max(1.0f, revived.getMaxHealth() * 0.5f));
        destLevel.sendParticles(ParticleTypes.END_ROD, revived.getX(), revived.getY() + 1.0, revived.getZ(), 40, 0.6, 0.9, 0.6, 0.12);
        destLevel.playSound(null, revived.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0f, 1.4f);
        ConceptSight.tell(revived, Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.death_severed")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
    }

    private static final class CompoundTagUtil {
        static void saveDeathOrigin(ServerPlayer player) {
            player.getPersistentData().putString(TAG_DEATH_DIM, player.serverLevel().dimension().location().toString());
            player.getPersistentData().putDouble(TAG_DEATH_X, player.getX());
            player.getPersistentData().putDouble(TAG_DEATH_Y, player.getY());
            player.getPersistentData().putDouble(TAG_DEATH_Z, player.getZ());
        }
    }
}
