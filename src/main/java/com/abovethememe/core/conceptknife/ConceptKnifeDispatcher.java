package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.kindness.KindnessManager;
import com.abovethememe.world.KindnessWorldData;
import com.abovethememe.entity.SpatialRiftEntity;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.item.SeveredHealthBarItem;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobType;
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
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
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
    private static final String TAG_KEEP_KNIFE_ON_RESPAWN = "abovethememe:keep_knife_respawn";
    private static final String TAG_KEPT_BLADE_STACKS = "abovethememe:kept_blade_stacks";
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
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (ConceptBladeAttachment.isConceptBlade(player.getInventory().getItem(i))) {
                return true;
            }
        }
        return false;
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
                tag.remove("borrowedContainerTag");
                ModNetwork.sendToTracking(entity, new SeverSyncPacket(entity.getId(), tag));
            });
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer sp && event.getTarget() instanceof LivingEntity living) {
            SeveredCapabilityProvider.get(living).ifPresent(cap -> {
                if (cap.getSliceHalfSign() != 0 || cap.getSeveredJsonMask() != 0
                        || cap.getTimeFreezeTicks() > 0 || cap.getSplitDepth() > 0 || cap.getDesktopWalkTicks() > 0
                        || !cap.getBorrowedDisguiseEntityId().isEmpty()
                        || !cap.getBorrowedBlockSpecials().isEmpty()
                        || !cap.getBorrowedBioPassives().isEmpty()
                        || !cap.getSeveredKeys().isEmpty()
                        || Math.abs(cap.getCustomScaleFactor() - 1.0f) > 0.01f
                        || (cap.getPersonalCloudMode() != null && !cap.getPersonalCloudMode().isEmpty())
                        || cap.getLiquidSolidifyTicks() > 0
                        || !cap.getBorrowedTraits().isEmpty()
                        || cap.getMaxHealthCutFactor() < 0.999) {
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
        if (!isUsingConceptKnife(sp) || sp.getMainHandItem().getItem() instanceof ConceptKnifeItem) {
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
        if (event.getHand() == InteractionHand.MAIN_HAND) {
            boolean mainIsStandaloneKnife = p.getMainHandItem().getItem() instanceof ConceptKnifeItem;
            boolean mainIsAttached = ConceptBladeAttachment.isAttached(p.getMainHandItem());
            boolean overrideOnly = isConceptOverrideOnlyActive(p);
            boolean shouldDissectEntity = (mainIsStandaloneKnife && !p.isShiftKeyDown())
                    || ((mainIsAttached || overrideOnly) && p.isShiftKeyDown());
            if (shouldDissectEntity) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                if (p instanceof ServerPlayer sp) {
                    openTraitDissectionScreen(sp, target);
                }
                return;
            }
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
            if (held.is(Items.BUCKET) && target instanceof Mob mob
                    && !LivingLiquefactionHandler.shouldYieldToConceptKnife(p)
                    && LivingLiquefactionHandler.tryHandleBucketScoop(event, mob)) {
                return;
            }
            if (event.getHand() == InteractionHand.MAIN_HAND && !isUsingConceptKnife(p)) {
                EntityBlockMiningHandler.tryHandleEntityBlockInteract(event, target);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Player p = event.getEntity();
        boolean mainIsStandaloneKnife = p.getMainHandItem().getItem() instanceof ConceptKnifeItem;
        boolean mainIsAttached = ConceptBladeAttachment.isAttached(p.getMainHandItem());
        boolean overrideOnly = isConceptOverrideOnlyActive(p);
        boolean shouldDissectEntity = (mainIsStandaloneKnife && !p.isShiftKeyDown())
                || ((mainIsAttached || overrideOnly) && p.isShiftKeyDown());
        if (shouldDissectEntity) {
            LivingEntity target = EntityUtils.unwrapLiving(event.getTarget());
            if (target != null && target != p && target.isAlive()) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                if (p instanceof ServerPlayer sp) {
                    openTraitDissectionScreen(sp, target);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer sp)
                || sp.getMainHandItem().getItem() instanceof ConceptKnifeItem) {
            return;
        }
        if (ConceptBladeAttachment.isAttached(sp.getMainHandItem())) {
            if (sp.isShiftKeyDown()) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
                if (!sp.getOffhandItem().isEmpty() && !(sp.getOffhandItem().getItem() instanceof ConceptKnifeItem)) {
                    openOffhandDissection(sp);
                }
            }
            return;
        }
        if (isConceptOverrideOnlyActive(sp) && sp.isShiftKeyDown()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            handleRightClick(sp);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer sp)
                || sp.getMainHandItem().getItem() instanceof ConceptKnifeItem) {
            return;
        }
        if (ConceptBladeAttachment.isAttached(sp.getMainHandItem())) {
            if (sp.isShiftKeyDown()) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
                if (!sp.getOffhandItem().isEmpty() && !(sp.getOffhandItem().getItem() instanceof ConceptKnifeItem)) {
                    openOffhandDissection(sp);
                }
            }
            return;
        }
        if (isConceptOverrideOnlyActive(sp) && sp.isShiftKeyDown()) {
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
    public static void onLivingDamageForResonance(LivingDamageEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (event.getSource().getEntity() instanceof ServerPlayer sp && !hasConceptKnifeInInventory(sp)) {
            LivingEntity victim = event.getEntity();
            if (event.getAmount() <= 0.1f || (victim.getMaxHealth() >= 500.0f && event.getAmount() <= victim.getMaxHealth() * 0.01f)) {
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
     * while still respecting Spectator mode and server PvP rules against other players.
     */
    public static boolean canConceptKnifeCut(@Nullable ServerPlayer actor, @Nullable LivingEntity target) {
        if (target == null || !target.isAlive() || target.isRemoved()) {
            return false;
        }
        if (target instanceof Player tp) {
            if (tp.isSpectator()) {
                return false;
            }
            if (actor != null && actor != tp && !actor.canHarmPlayer(tp)) {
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
            if (tp.isSpectator() || tp.isCreative() || tp.getAbilities().invulnerable) {
                return false;
            }
            if (actor != null && actor != tp && !actor.canHarmPlayer(tp)) {
                return false;
            }
        }
        return true;
    }

    public static void handleAirLeftClick(ServerPlayer player) {
        if (!player.isCreative() && !consumeActionCooldown(player, "abovethememe:air_slash_cd", 4)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        BorrowedForm form = detectForm(player);
        double reach = switch (form) {
            case LONG_REACH -> 12.0;
            case PROJECTILE_RAY -> 18.0;
            case BARE_HAND -> 4.5;
            default -> 6.5;
        };

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(reach));

        // 1. Check raycast for entities (including ItemEntity, EndCrystal, LivingEntity), excluding spectators
        AABB searchBox = player.getBoundingBox().expandTowards(look.scale(reach)).inflate(form == BorrowedForm.PAPER_WIDE ? 3.5 : 1.5);
        List<Entity> hits = level.getEntities(player, searchBox, e -> e.isAlive() && e != player
                && !(e instanceof Player p && p.isSpectator()));

        if (form == BorrowedForm.PAPER_WIDE) {
            // Wide cleave hits up to 5 targets in a 160-degree cone (concept slashes cleave through obstacles)
            int cleaved = 0;
            double minCos = Math.cos(Math.toRadians(80.0));
            for (Entity cand : hits) {
                Vec3 dir = cand.position().add(0, cand.getBbHeight() * 0.5, 0).subtract(eye);
                if (dir.length() <= reach && look.dot(dir.normalize()) >= minCos) {
                    if (dispatchLeftClickTarget(player, cand, form)) {
                        cleaved++;
                    }
                    if (cleaved >= 5) {
                        break;
                    }
                }
            }
            if (cleaved > 0) {
                emitSlashVisual(level, player, reach);
                return;
            }
        } else {
            Entity best = null;
            double bestDist = reach + 1.0;
            for (Entity cand : hits) {
                AABB box = cand.getBoundingBox().inflate(0.5);
                if (box.clip(eye, end).isPresent()) {
                    double d = cand.distanceTo(player);
                    if (d < bestDist) {
                        bestDist = d;
                        best = cand;
                    }
                }
            }
            if (best != null) {
                dispatchLeftClickTarget(player, best, form);
                emitSlashVisual(level, player, reach);
                return;
            }
        }

        // 2. If sneaking with no target in front, sever player UI curses & cooldowns
        if (player.isShiftKeyDown()) {
            severPlayerUiCurseAndCooldown(player);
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
        BorrowedForm form = detectForm(player);
        dispatchLeftClickTarget(player, rawTarget, form);
        emitSlashVisual(player.serverLevel(), player, 5.0);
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
        cutEntityHealthBar(player, target, form, 0.5f, true, true);
    }

    public static float cutEntityHealthBar(ServerPlayer player, LivingEntity target, BorrowedForm form,
                                           float cutFraction, boolean allowSplit, boolean allowAutoPeel) {
        if (!Float.isFinite(cutFraction) || !canConceptKnifeCut(player, target)) {
            return 0.0f;
        }
        ServerLevel level = player.serverLevel();
        ISeveredCapability cap = SeveredCapabilityProvider.get(target).orElse(null);

        // If target is time-frozen, accumulate delayed burst damage instead of immediate finish!
        if (cap != null && cap.getTimeFreezeTicks() > 0) {
            float half = Math.max(4.0f, target.getHealth() * Math.max(0.05f, Math.min(1.0f, cutFraction)));
            cap.addDelayedBurstDamage(half);
            level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 10, 0.3, 0.3, 0.3, 0.05);
            level.playSound(null, target.blockPosition(), SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.9f, 1.8f);
            return half;
        }

        float clampedFrac = Math.max(0.05f, Math.min(1.0f, cutFraction));
        float beforeMax = Math.max(1.0f, target.getMaxHealth());
        float beforeHp = Math.max(0.0f, target.getHealth());
        double keepRatio = Math.max(0.0, 1.0 - clampedFrac);

        if (cap != null) {
            cap.setBypassDamageCapUntilTick(level.getGameTime() + 3);
        }

        float afterHp;
        if (clampedFrac >= 0.99f || beforeHp <= 2.0f) {
            afterHp = 0.0f;
            if (cap != null) {
                cap.setMaxHealthCutFactor(0.005);
                AttributeInstance maxHpAttr = target.getAttribute(Attributes.MAX_HEALTH);
                if (maxHpAttr != null) {
                    maxHpAttr.removeModifier(BISECT_HP_UUID);
                    maxHpAttr.addTransientModifier(new AttributeModifier(
                            BISECT_HP_UUID, "Concept Knife Bisect", -0.995, AttributeModifier.Operation.MULTIPLY_TOTAL));
                }
            }
        } else {
            if (cap != null) {
                double nextFactor = Math.max(0.005, cap.getMaxHealthCutFactor() * keepRatio);
                cap.setMaxHealthCutFactor(nextFactor);
                AttributeInstance maxHpAttr = target.getAttribute(Attributes.MAX_HEALTH);
                if (maxHpAttr != null) {
                    maxHpAttr.removeModifier(BISECT_HP_UUID);
                    maxHpAttr.addTransientModifier(new AttributeModifier(
                            BISECT_HP_UUID, "Concept Knife Bisect", nextFactor - 1.0, AttributeModifier.Operation.MULTIPLY_TOTAL));
                }
            }
            float afterMax = Math.max(1.0f, target.getMaxHealth());
            afterHp = Math.min(afterMax, Math.max(0.0f, beforeHp * (float) keepRatio));
            if (afterHp <= 0.5f) {
                afterHp = 0.0f;
            }
        }

        target.setLastHurtByPlayer(player);
        target.setHealth(afterHp);

        float afterMaxNow = Math.max(1.0f, target.getMaxHealth());
        float realCutHp = Math.max(1.0f, Math.max(beforeHp - afterHp, beforeMax - afterMaxNow));
        boolean isBoss = com.abovethememe.core.sin.SinScoreTracker.isBossEntity(target);
        int barColor = isBoss ? 0xCC22FF : (beforeMax >= 100.0f ? 0xFFAA22 : 0xE5253A);

        // Always drop a REAL Severed Health Bar carrying the exact severed HP!
        ItemStack barStack = SeveredHealthBarItem.create(target.getDisplayName().getString(), realCutHp, beforeMax, barColor);
        ItemEntity barDrop = new ItemEntity(level, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), barStack);
        barDrop.setPickUpDelay(5);
        barDrop.setDeltaMovement((level.random.nextDouble() - 0.5) * 0.28, 0.34, (level.random.nextDouble() - 0.5) * 0.28);
        level.addFreshEntity(barDrop);

        ModNetwork.sendToTracking(target, new BossBarSplitPacket(
                target.getId(), target.getDisplayName().getString(), clampedFrac, realCutHp, afterMaxNow, barColor
        ));

        if (afterHp <= 0.0f && target.isAlive()) {
            target.die(level.damageSources().playerAttack(player));
        }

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

    private static int nextAvailableTraitBit(ISeveredCapability cap) {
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

    private static boolean peelSpecificJsonTrait(ServerLevel level, LivingEntity target, ISeveredCapability cap,
                                                 int chosen, @Nullable ServerPlayer receiver) {
        if (chosen == 0 || cap.hasSeveredTrait(chosen)) {
            return false;
        }
        cap.addSeveredTrait(chosen);

        ItemStack paper;
        if (chosen == ISeveredCapability.TRAIT_ATTRIBUTES) {
            double stolenAtk = 0.0;
            AttributeInstance atkAttr = target.getAttribute(Attributes.ATTACK_DAMAGE);
            if (atkAttr != null) {
                stolenAtk = Math.max(2.0, atkAttr.getValue());
                if (atkAttr.getModifier(SEVER_ATK_UUID) == null) {
                    atkAttr.addTransientModifier(new AttributeModifier(SEVER_ATK_UUID, "Severed Attack", -1.0, AttributeModifier.Operation.MULTIPLY_TOTAL));
                }
            }
            double stolenArmor = 4.0;
            AttributeInstance armor = target.getAttribute(Attributes.ARMOR);
            if (armor != null) {
                stolenArmor = Math.max(4.0, armor.getValue());
                if (armor.getModifier(SEVER_ARMOR_UUID) == null) {
                    armor.addTransientModifier(new AttributeModifier(SEVER_ARMOR_UUID, "Severed Armor", -1.0, AttributeModifier.Operation.MULTIPLY_TOTAL));
                }
            }
            AttributeInstance tough = target.getAttribute(Attributes.ARMOR_TOUGHNESS);
            if (tough != null && tough.getModifier(SEVER_TOUGH_UUID) == null) {
                tough.addTransientModifier(new AttributeModifier(SEVER_TOUGH_UUID, "Severed Toughness", -1.0, AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
            AttributeInstance kb = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
            if (kb != null && kb.getModifier(SEVER_KB_UUID) == null) {
                kb.addTransientModifier(new AttributeModifier(SEVER_KB_UUID, "Severed KnockbackRes", -1.0, AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
            double stolenSpeed = 0.03;
            AttributeInstance speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) {
                stolenSpeed = Math.max(0.03, speed.getValue() * 0.65);
                if (speed.getModifier(SEVER_SPEED_UUID) == null) {
                    double speedDelta = target instanceof Player ? -0.80 : -1.0;
                    speed.addTransientModifier(new AttributeModifier(SEVER_SPEED_UUID, "Severed Speed", speedDelta, AttributeModifier.Operation.MULTIPLY_TOTAL));
                }
            }
            AttributeInstance follow = target.getAttribute(Attributes.FOLLOW_RANGE);
            if (follow != null && follow.getModifier(SEVER_FOLLOW_UUID) == null) {
                follow.addTransientModifier(new AttributeModifier(SEVER_FOLLOW_UUID, "Severed Follow", -1.0, AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
            paper = JsonTraitPaperItem.createStatTraitPaper(target.getDisplayName().getString(), stolenAtk, stolenArmor, stolenSpeed);
        } else if (chosen == ISeveredCapability.TRAIT_MODEL_TEXTURE) {
            ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
            paper = JsonTraitPaperItem.createModelTexturePaper(
                    typeId, target.getDisplayName().getString(), JsonTraitPaperItem.extractSafeAppearanceNbt(target));
        } else if (chosen == ISeveredCapability.TRAIT_IMMUNITIES) {
            paper = JsonTraitPaperItem.createImmunityTraitPaper(
                    target.getDisplayName().getString(), detectEntityImmunityFlags(target));
        } else {
            if (chosen == ISeveredCapability.TRAIT_AI_GOALS && target instanceof Mob mob) {
                mob.setTarget(null);
                mob.getNavigation().stop();
                ResourceLocation lootId = mob.getLootTable();
                paper = JsonTraitPaperItem.createTraitPaper(chosen, target.getDisplayName().getString(), lootId);
            } else if (chosen == ISeveredCapability.TRAIT_PHYSICS) {
                boolean wasFlier = isZeroGOrFlyingEntity(target);
                target.setNoGravity(false);
                ResourceLocation lootId = target instanceof Mob mob ? mob.getLootTable() : target.getType().getDefaultLootTable();
                if (wasFlier) {
                    paper = JsonTraitPaperItem.createTraitPaper(chosen, target.getDisplayName().getString(), lootId);
                    paper.getOrCreateTag().putString(JsonTraitPaperItem.TAG_KEY_ID, "physics_zero_g");
                    paper.getOrCreateTag().putString(JsonTraitPaperItem.TAG_DISPLAY_LABEL, "无重力浮空 (Zero-G Hover)");
                } else {
                    paper = JsonTraitPaperItem.createGenericConceptPaper(
                            ISeveredCapability.TRAIT_PHYSICS, "physics_gravity",
                            "重力概念 (Gravity)", target.getDisplayName().getString());
                }
            } else {
                ResourceLocation lootId = target instanceof Mob mob ? mob.getLootTable() : target.getType().getDefaultLootTable();
                paper = JsonTraitPaperItem.createTraitPaper(chosen, target.getDisplayName().getString(), lootId);
            }
        }

        if (chosen == ISeveredCapability.TRAIT_PHYSICS && target instanceof Player) {
            AttributeInstance grav = target.getAttribute(net.minecraftforge.common.ForgeMod.ENTITY_GRAVITY.get());
            if (grav != null && grav.getModifier(SpaceTimeSeverHandler.PLAYER_ZERO_G_UUID) == null) {
                grav.addTransientModifier(new AttributeModifier(
                        SpaceTimeSeverHandler.PLAYER_ZERO_G_UUID, "Concept Knife ZeroG", -0.92, AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
        }
        giveOrDrop(level, target, receiver, paper);
        level.sendParticles(ParticleTypes.ENCHANT, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 14, 0.4, 0.4, 0.4, 0.1);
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
                AttributeInstance inst = target.getAttribute((net.minecraft.world.entity.ai.attributes.Attribute) entry.getKey());
                if (inst != null) {
                    inst.removeModifier((UUID) entry.getValue());
                }
            }
        } else if (traitBit == ISeveredCapability.TRAIT_PHYSICS) {
            AttributeInstance grav = target.getAttribute(net.minecraftforge.common.ForgeMod.ENTITY_GRAVITY.get());
            if (grav != null) {
                grav.removeModifier(SpaceTimeSeverHandler.PLAYER_ZERO_G_UUID);
            }
        }
        SeveredCapabilityProvider.syncToPersistentData(target, cap);
        syncSever(target);
    }

    private static void giveOrDrop(ServerLevel level, LivingEntity source, @Nullable ServerPlayer receiver, ItemStack item) {
        if (item.isEmpty()) {
            return;
        }
        ItemStack remaining = item.copy();
        if (receiver != null) {
            // Skip any severed inventory slots so items never vanish into Void-locked slots
            var inv = receiver.getInventory();
            for (int s = 0; s < 36 && !remaining.isEmpty(); s++) {
                if (HudConceptHandler.isInventorySlotSevered(receiver, s)) continue;
                ItemStack existing = inv.getItem(s);
                if (!existing.isEmpty() && ItemStack.isSameItemSameTags(existing, remaining)
                        && existing.getCount() < existing.getMaxStackSize()) {
                    int take = Math.min(remaining.getCount(), existing.getMaxStackSize() - existing.getCount());
                    existing.grow(take);
                    remaining.shrink(take);
                }
            }
            for (int s = 0; s < 36 && !remaining.isEmpty(); s++) {
                if (HudConceptHandler.isInventorySlotSevered(receiver, s)) continue;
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

    public static String detectEntityImmunityFlags(LivingEntity target) {
        if (target == null) {
            return "none";
        }
        List<String> flags = new ArrayList<>();
        if (target.fireImmune()) {
            flags.add("fire");
        }
        if (target.getMobType() == MobType.UNDEAD || target instanceof Spider) {
            flags.add("poison");
        }
        if (target instanceof WitherBoss || target instanceof WitherSkeleton) {
            flags.add("wither");
        }
        if (target.canBreatheUnderwater() || target instanceof Drowned || target instanceof Guardian || target instanceof WaterAnimal) {
            flags.add("drown");
        }
        if (target instanceof IronGolem || target instanceof SnowGolem || target instanceof Blaze
                || target instanceof Chicken || target instanceof Cat || target instanceof FlyingMob
                || target.getAttributes().hasAttribute(Attributes.FLYING_SPEED)) {
            flags.add("fall");
        }
        if (target instanceof Witch || target instanceof Evoker) {
            flags.add("magic");
        }
        if (target instanceof Stray || target instanceof SnowGolem || target instanceof PolarBear || target instanceof Warden) {
            flags.add("freeze");
        }
        if (target instanceof Warden || target instanceof IronGolem || target instanceof Ravager) {
            flags.add("knockback");
        }
        if (target instanceof WitherBoss || target instanceof EnderDragon) {
            flags.add("explosion");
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
                default -> {
                }
            }
        }
        return names.isEmpty() ? "无特殊免疫" : String.join(" · ", names);
    }

    public static void openTraitDissectionScreen(ServerPlayer sp, LivingEntity target) {
        ISeveredCapability cap = SeveredCapabilityProvider.get(target).orElse(null);
        ResourceLocation regId = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
        String ns = regId != null ? regId.getNamespace() : "minecraft";
        float maxHp = Math.max(1.0f, target.getMaxHealth());
        float hp = Math.max(0.0f, target.getHealth());
        double cutFactor = cap != null ? cap.getMaxHealthCutFactor() : 1.0;
        boolean isBoss = com.abovethememe.core.sin.SinScoreTracker.isBossEntity(target);
        int barColor = isBoss ? 0xCC22FF : (maxHp >= 100.0f ? 0xFFAA22 : 0xE5253A);

        List<OpenTraitSeverScreenPacket.TraitEntry> entries = new ArrayList<>();

        // 0a. Borrowed / Grafted Traits currently attached to this entity (including Block Traits!)
        if (cap != null) {
            appendBorrowedTraitEntries(cap, entries);
        }

        // 0b. Universal Modded Mechanics, Attributes, AI Goals & NBT Laws!
        entries.addAll(ModMechanicInspector.collectModTraitEntries(target, cap));

        // 1. 6 Core Entity JSON Traits
        String detectedImmFlags = detectEntityImmunityFlags(target);
        boolean showImm = !"none".equals(detectedImmFlags)
                || target.isInvulnerable()
                || com.abovethememe.core.sin.SinScoreTracker.isBossEntity(target)
                || (cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES));
        if (showImm) {
            String immDetail = describeImmunityFlags(detectedImmFlags)
                    + (target.isInvulnerable() ? " · 无敌帧/护盾" : "");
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

        ResourceLocation lootId = target instanceof Mob m ? m.getLootTable() : target.getType().getDefaultLootTable();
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
            ResourceLocation effId = ForgeRegistries.MOB_EFFECTS.getKey(inst.getEffect());
            if (effId != null) {
                String effTitle = "药水状态：" + inst.getEffect().getDisplayName().getString();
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
                    "[玩家本质] 游戏模式：" + (modeSevered ? "已剥离 (锁定冒险)" : modeCn),
                    "切下将把目标强行锁定为无建造权限的冒险态，掉落实体化【" + modeCn + "】核心！",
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
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_XP,
                    "[HUD 规则] 实体化经验条", "剥离封存所有经验值",
                    cap != null && cap.hasSeveredKey(HudConceptHandler.KEY_HUD_XP)));
        }

        // 3. Real Equipped Gear / Held Weapons
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack eq = target.getItemBySlot(slot);
            if (!eq.isEmpty()) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_EQUIPMENT, slot.ordinal(), slot.getName(),
                        "装备 [" + slot.getName() + "]：" + eq.getHoverName().getString(),
                        "数量 x" + eq.getCount() + "（切下直接缴械入手）", false));
            }
        }

        ModNetwork.sendToPlayer(sp, new OpenTraitSeverScreenPacket(
                target.getId(), target.getDisplayName().getString(), ns,
                hp, maxHp, cutFactor, barColor, entries
        ));
    }

    public static void openBlockDissectionScreen(ServerPlayer sp, BlockPos pos) {
        ServerLevel level = sp.serverLevel();
        var state = level.getBlockState(pos);
        if (state.isAir() && level.getFluidState(pos).isEmpty()) {
            return;
        }
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        String ns = id != null ? id.getNamespace() : "minecraft";
        ItemStack preview = new ItemStack(state.getBlock().asItem());
        if (preview.isEmpty()) {
            var fs = level.getFluidState(pos);
            if (fs.is(net.minecraft.tags.FluidTags.WATER)) {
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
                state.getBlock().getName().getString(), ns,
                20.0f, 20.0f, 1.0, 0xFFDD55, entries
        ));
    }

    public static void openItemDissectionScreen(ServerPlayer sp, ItemStack stack, int mode, int itemEntityId) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        String ns = id != null ? id.getNamespace() : "minecraft";
        List<OpenTraitSeverScreenPacket.TraitEntry> entries = ItemMechanicInspector.collectItemEntries(stack);
        ModNetwork.sendToPlayer(sp, new OpenTraitSeverScreenPacket(
                mode, itemEntityId, BlockPos.ZERO, stack.copyWithCount(1),
                stack.getHoverName().getString(), ns,
                20.0f, 20.0f, 1.0, 0xFFCC44, entries
        ));
    }

    public static void openSelfDissectionScreen(ServerPlayer sp) {
        ISeveredCapability cap = SeveredCapabilityProvider.get(sp).orElse(null);
        List<OpenTraitSeverScreenPacket.TraitEntry> entries = new ArrayList<>();
        IKindnessCapability kCap = KindnessCapabilityProvider.get(sp).orElse(null);
        if (kCap != null && !kCap.isFullyTransformed() && (kCap.isInfected() || kCap.isSwordHost())) {
            String kTitle = "[模因污染·MEME-001] 善良模因" + (kCap.isSwordHost() ? "宿主绑定" : "感染")
                    + " (Stage " + kCap.getStage() + ")";
            String kDetail = "进度 " + Math.round(kCap.getKindnessProgress())
                    + "%（完全异化前可切下剥离并消除）";
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "kindness_meme:self",
                    kTitle, kDetail, false
            ));
        } else if (kCap != null && kCap.isFullyTransformed()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "locked:kindness_irreversible",
                    "[模因污染·MEME-001] 善良模因彻底感化 (完全异化)",
                    "已完全异化（100%），不可逆，无法消除", true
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
                    "已完全异化（100%），不可逆，无法消除", true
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
                    "已完全异化（100%），不可逆，无法消除", true
            ));
        }
        if (cap != null) {
            appendBorrowedTraitEntries(cap, entries);
            String curModeName = sp.gameMode.getGameModeForPlayer().getName();
            String modeCn = com.abovethememe.item.SeveredHudBarItem.formatGameModeChinese(curModeName);
            boolean modeSevered = cap.hasSeveredKey(HudConceptHandler.KEY_HUD_GAMEMODE);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_HUD_TRAIT, 0, HudConceptHandler.KEY_HUD_GAMEMODE,
                    "[玩家本质] 游戏模式：" + (modeSevered ? "已剥离 (锁定冒险)" : modeCn),
                    "切下自己的游戏模式做成核心：可贴回恢复，或强贴给怪物/玩家（创造飞免 / 旁观穿墙）！",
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
                sp.getHealth(), sp.getMaxHealth(), 1.0, 0xFF66EE, entries
        ));
    }

    private static void appendBorrowedTraitEntries(ISeveredCapability cap, List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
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
                    "[方块实体化] " + spKind + (srcBlk.isEmpty() ? "" : " (" + srcBlk + ")"),
                    BlockMechanicManager.describeBlockSpecialDetail(spKind) + "（切下单独取回）", false
            ));
        }
        for (var e : cap.getBorrowedCustomAttributes().entrySet()) {
            String attrKey = e.getKey();
            if (attrKey.startsWith("core:")) {
                continue;
            }
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "attr:" + attrKey,
                    "[永久属性] " + attrKey,
                    String.format(Locale.ROOT, "当前加成 %+.2f（切下提取回特性纸）", e.getValue()), false
            ));
        }
        for (var e : cap.getBorrowedPermanentEffects().entrySet()) {
            ResourceLocation rl = ResourceLocation.tryParse(e.getKey());
            MobEffect eff = rl != null ? ForgeRegistries.MOB_EFFECTS.getValue(rl) : null;
            String name = eff != null ? eff.getDisplayName().getString() : e.getKey();
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, e.getValue(), "eff:" + e.getKey(),
                    "[永久药水] " + name + " Lv." + (e.getValue() + 1),
                    "切下取回为特性纸", false
            ));
        }
        for (String skill : cap.getBorrowedSkillKeys()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "skill:" + skill,
                    "[永久战技] " + skill,
                    "切下取回为特性纸", false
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
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "active_skill:" + activeSkill,
                    "[主动绝技] " + NativeMobMechanicEngine.extractSkillLabel(activeSkill),
                    "切下取回为特性纸", false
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
                && !(slot.getItem().getItem() instanceof ConceptKnifeItem);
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

    private static boolean isAutoBundledActiveSkill(ISeveredCapability cap, String spec) {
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
        if (cap.getBorrowedSkillKeys().contains("skill:buff")
                && "concept_surge|minecraft:nether_star|异界权能共鸣爆发".equals(spec)) {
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
        return false;
    }

    private static boolean isSingleCoreTraitBit(int bits) {
        int validCore = ISeveredCapability.TRAIT_IMMUNITIES | ISeveredCapability.TRAIT_PHYSICS
                | ISeveredCapability.TRAIT_ATTRIBUTES | ISeveredCapability.TRAIT_LOOT_TABLE
                | ISeveredCapability.TRAIT_MODEL_TEXTURE | ISeveredCapability.TRAIT_AI_GOALS;
        return (bits & validCore) == bits && Integer.bitCount(bits) == 1;
    }

    public static void handleTraitSeverRequest(ServerPlayer sp, SeverTraitRequestPacket msg) {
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
            if (selfCap != null) {
                appendBorrowedTraitEntries(selfCap, selfEntries);
            }
            for (OpenTraitSeverScreenPacket.TraitEntry e : selfEntries) {
                severBorrowedTrait(level, sp, sp, e.keyId());
            }
            IKindnessCapability kCap = KindnessCapabilityProvider.get(sp).orElse(null);
            if (kCap != null && !kCap.isFullyTransformed() && (kCap.isInfected() || kCap.isSwordHost())) {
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
            openSelfDissectionScreen(sp);
            return;
        }
        BorrowedForm form = detectForm(sp);

        if (msg.targetMode() == OpenTraitSeverScreenPacket.MODE_BLOCK) {
            BlockPos pos = msg.targetPos();
            if (pos.distToCenterSqr(sp.position()) <= 100.0 && sp.mayBuild() && level.mayInteract(sp, pos)) {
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
                if (!isDissectableItemStack(stack)
                        || !matchesCollectedEntry(ItemMechanicInspector.collectItemEntries(stack), msg.actionKind(), msg.intParam(), msg.strParam())) {
                    return;
                }
                boolean wasStacked = stack.getCount() > 1;
                ItemStack targetOne = wasStacked ? stack.copyWithCount(1) : stack;
                ItemStack extracted = ItemMechanicInspector.severItemTrait(targetOne, msg.actionKind(), msg.intParam(), msg.strParam());
                if (!extracted.isEmpty()) {
                    if (wasStacked) {
                        stack.shrink(1);
                        ie.setItem(stack);
                        giveOrDrop(level, sp, sp, targetOne);
                    } else {
                        ie.setItem(targetOne);
                    }
                    giveOrDrop(level, sp, sp, extracted);
                    level.playSound(null, ie.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.5f);
                    openItemDissectionScreen(sp, wasStacked ? stack : targetOne, OpenTraitSeverScreenPacket.MODE_ITEM_ENTITY, ie.getId());
                }
            }
            return;
        }

        if (msg.targetMode() == OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM) {
            ItemStack off = sp.getOffhandItem();
            if (isDissectableItemStack(off)) {
                if (!matchesCollectedEntry(ItemMechanicInspector.collectItemEntries(off), msg.actionKind(), msg.intParam(), msg.strParam())) {
                    return;
                }
                boolean wasStacked = off.getCount() > 1;
                ItemStack targetOne = wasStacked ? off.copyWithCount(1) : off;
                ItemStack extracted = ItemMechanicInspector.severItemTrait(targetOne, msg.actionKind(), msg.intParam(), msg.strParam());
                if (!extracted.isEmpty()) {
                    if (wasStacked) {
                        off.shrink(1);
                        giveOrDrop(level, sp, sp, targetOne);
                    }
                    sp.inventoryMenu.broadcastChanges();
                    giveOrDrop(level, sp, sp, extracted);
                    level.playSound(null, sp.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.5f);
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
                if (!matchesCollectedEntry(ItemMechanicInspector.collectItemEntries(slotStack), msg.actionKind(), msg.intParam(), msg.strParam())) {
                    return;
                }
                boolean wasStacked = slotStack.getCount() > 1;
                ItemStack targetOne = wasStacked ? slotStack.copyWithCount(1) : slotStack;
                ItemStack extracted = ItemMechanicInspector.severItemTrait(targetOne, msg.actionKind(), msg.intParam(), msg.strParam());
                if (!extracted.isEmpty()) {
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
                    level.playSound(null, sp.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.5f);
                    openItemDissectionScreen(sp, slotStack, OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT, msg.entityId());
                }
            }
            return;
        }

        if (msg.targetMode() == OpenTraitSeverScreenPacket.MODE_WORLD) {
            WorldConceptHandler.handleWorldSeverRequest(sp, msg);
            return;
        }

        if (msg.targetMode() == OpenTraitSeverScreenPacket.MODE_SELF) {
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
                            fp.getOrCreateTag().putString(JsonTraitPaperItem.TAG_DISPLAY_LABEL, "脚步震动声源 (Footstep Vibration)");
                            giveOrDrop(level, sp, sp, fp);
                            level.playSound(null, sp.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.5f);
                        }
                    } else {
                        ItemStack hudItem = HudConceptHandler.severHudTrait(level, sp, selfCap, msg.strParam());
                        if (!hudItem.isEmpty()) {
                            if (HudConceptHandler.KEY_HUD_HOTBAR_ALL.equals(msg.strParam()) && sp.getOffhandItem().isEmpty()) {
                                sp.setItemInHand(InteractionHand.OFF_HAND, hudItem);
                            } else {
                                giveOrDrop(level, sp, sp, hudItem);
                            }
                            level.playSound(null, sp.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.5f);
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
        if (target == null || target == sp || !target.isAlive() || target.distanceToSqr(sp) > 10.0 * 10.0) {
            return;
        }
        if (target.distanceToSqr(sp) > 16.0 && !sp.hasLineOfSight(target)) {
            return;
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
        if (WorldConceptHandler.isInsideActiveTimeStop(level, sp)) {
            return;
        }
        if (target instanceof ServerPlayer otherPlayer) {
            if (otherPlayer.isSpectator() || !level.getServer().isPvpAllowed()) {
                return;
            }
        }

        ISeveredCapability cap = SeveredCapabilityProvider.get(target).orElse(null);

        // Validate entity sever action against freshly collected server-authoritative entries
        if (msg.actionKind() >= SeverTraitRequestPacket.ACTION_MOD_MECHANIC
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
                    level.playSound(null, otherPlayer.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.9f, 1.45f);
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
                ResourceLocation id = ResourceLocation.tryParse(msg.strParam());
                MobEffect effect = id != null ? ForgeRegistries.MOB_EFFECTS.getValue(id) : null;
                if (effect != null && target.hasEffect(effect)) {
                    MobEffectInstance inst = target.getEffect(effect);
                    int amp = inst != null ? inst.getAmplifier() : 0;
                    int dur = inst != null ? inst.getDuration() : 200;
                    target.removeEffect(effect);
                    ItemStack paper = JsonTraitPaperItem.createEffectTraitPaper(id, amp, dur, target.getDisplayName().getString());
                    giveOrDrop(level, target, sp, paper);
                } else if (effect != null && id != null && removeObservedEffectTag(target, id.toString())) {
                    if (cap != null) {
                        cap.addSeveredKey("obs_eff:" + id);
                        SeveredCapabilityProvider.syncToPersistentData(target, cap);
                        syncSever(target);
                    }
                    ItemStack paper = JsonTraitPaperItem.createEffectTraitPaper(id, 0, 200, target.getDisplayName().getString());
                    giveOrDrop(level, target, sp, paper);
                }
            }
            case SeverTraitRequestPacket.ACTION_EQUIPMENT -> {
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
                if (cap != null && ModMechanicInspector.severBioPassive(level, target, cap, msg.strParam(), sp)) {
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
            ModNetwork.sendToTracking(target, new ConceptSlashPacket(
                    target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                    (float) lookDir.x, (float) lookDir.y, (float) lookDir.z,
                    (float) slashNorm.x, (float) slashNorm.y, (float) slashNorm.z,
                    Math.max(2.0f, target.getBbWidth() * 1.8f), 0xFF66EEFF
            ));
            level.playSound(null, target.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.45f);
            openTraitDissectionScreen(sp, target);
        } else {
            level.playSound(null, target.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0f, 1.6f);
            ModNetwork.sendToPlayer(sp, new OpenTraitSeverScreenPacket(-1, "", "", 0.0f, 0.0f, 0.0, 0, List.of()));
        }
    }

    private static boolean removeObservedEffectTag(LivingEntity target, String effId) {
        net.minecraft.nbt.CompoundTag data = target.getPersistentData();
        if (!data.contains(DynamicModBehaviorSniffer.TAG_OBS_EFFECT, net.minecraft.nbt.Tag.TAG_LIST)) {
            return false;
        }
        net.minecraft.nbt.ListTag list = data.getList(DynamicModBehaviorSniffer.TAG_OBS_EFFECT, net.minecraft.nbt.Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            if (effId.equals(list.getString(i))) {
                list.remove(i);
                data.put(DynamicModBehaviorSniffer.TAG_OBS_EFFECT, list);
                return true;
            }
        }
        return false;
    }

    private static void severSelfBorrowedTrait(ServerLevel level, ServerPlayer sp, String keySpec) {
        severBorrowedTrait(level, sp, sp, keySpec);
    }

    public static void severBorrowedTrait(ServerLevel level, ServerPlayer receiver, LivingEntity target, String keySpec) {
        ISeveredCapability cap = SeveredCapabilityProvider.get(target).orElse(null);
        if (cap == null || keySpec == null || keySpec.isEmpty()) {
            return;
        }
        String srcName = target.getDisplayName().getString();
        ItemStack backPaper = ItemStack.EMPTY;
        if ("kindness_meme:self".equals(keySpec)) {
            IKindnessCapability kCap = KindnessCapabilityProvider.get(target).orElse(null);
            if (kCap != null && !kCap.isFullyTransformed() && (kCap.isInfected() || kCap.isSwordHost())) {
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
        } else if (keySpec.startsWith("block_sp:")) {
            String spKind = keySpec.substring(9);
            if (cap.hasBorrowedBlockSpecial(spKind)) {
                String srcBlk = cap.getBorrowedBlockSpecialSourceId(spKind);
                int fe = "energy_gen".equals(spKind) ? cap.getBorrowedEnergyPerTick() : 0;
                backPaper = JsonTraitPaperItem.createBlockTraitPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, spKind, srcName,
                        srcBlk, 1.5f, fe);
                cap.removeBorrowedBlockSpecial(spKind);
                if ("energy_gen".equals(spKind)) {
                    cap.setBorrowedEnergyPerTick(0);
                } else if ("fluid_flow_water".equals(spKind) || "fluid_flow_lava".equals(spKind)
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
                        String srcBlk = cap.getBorrowedBlockSpecialSourceId(firstSp);
                        int fe = "energy_gen".equals(firstSp) ? cap.getBorrowedEnergyPerTick() : 0;
                        backPaper = JsonTraitPaperItem.createBlockTraitPaper(
                                bit, firstSp, srcName,
                                srcBlk, 1.5f, fe);
                        if ("energy_gen".equals(firstSp)) {
                            cap.setBorrowedEnergyPerTick(0);
                        }
                        if ("fluid_flow_lava".equals(firstSp) || "fluid_flow_water".equals(firstSp) || "fluid_flow_fire".equals(firstSp)) {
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
                        backPaper.getOrCreateTag().putInt(JsonTraitPaperItem.TAG_BLOCK_LIGHT, Math.max(1, Math.min(15, lightLvl)));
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
            String attrId = keySpec.substring(5);
            if (!attrId.startsWith("core:")) {
                Double val = cap.getBorrowedCustomAttributes().get(attrId);
                if (val != null) {
                    cap.removeBorrowedCustomAttribute(attrId);
                    var attrObj = ForgeRegistries.ATTRIBUTES.getValue(ResourceLocation.tryParse(attrId));
                    String attrLabel = attrObj != null ? Component.translatable(attrObj.getDescriptionId()).getString() : attrId;
                    backPaper = JsonTraitPaperItem.createModAttributePaper(attrId, val, attrLabel, srcName);
                }
            }
        } else if (keySpec.startsWith("eff:")) {
            String effId = keySpec.substring(4);
            Integer amp = cap.getBorrowedPermanentEffects().get(effId);
            if (amp != null) {
                cap.removeBorrowedPermanentEffect(effId);
                ResourceLocation rl = ResourceLocation.tryParse(effId);
                if (rl != null) {
                    backPaper = JsonTraitPaperItem.createEffectTraitPaper(rl, amp, 400, srcName);
                }
            }
        } else if (keySpec.startsWith("skill:")) {
            String skillKey = keySpec.substring(6);
            if (cap.getBorrowedSkillKeys().contains(skillKey)) {
                cap.removeBorrowedSkillKey(skillKey);
                if ("skill:buff".equals(skillKey)) {
                    cap.removeBorrowedActiveSkill("concept_surge|minecraft:nether_star|异界权能共鸣爆发");
                }
                String skillLabel = switch (skillKey) {
                    case "skill:totem" -> "不死图腾替死机制";
                    case "skill:elytra" -> "鞘翅浮空滑翔翼";
                    case "skill:buff" -> "异界权能共鸣";
                    default -> skillKey;
                };
                backPaper = JsonTraitPaperItem.createItemSpecialPaper(skillKey, skillLabel, srcName);
            }
        } else if (keySpec.startsWith("native_hit:")) {
            String entId = keySpec.substring(11);
            if (cap.getBorrowedNativeOnHitEntities().contains(entId)) {
                cap.removeBorrowedNativeOnHitEntity(entId);
                backPaper = JsonTraitPaperItem.createNativeOnHitPaper(entId, srcName);
            }
        } else if (keySpec.startsWith("active_skill:")) {
            String spec = keySpec.substring(13);
            if (cap.getBorrowedActiveSkills().contains(spec) && !isAutoBundledActiveSkill(cap, spec)) {
                cap.removeBorrowedActiveSkill(spec);
                backPaper = JsonTraitPaperItem.createNativeSkillPaper(spec, srcName);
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
                }
                NativeMobMechanicEngine.refreshEvolutionAttributes(target);
                backPaper = createConceptOrBioPaper(bio, srcName);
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
                EntityConceptRulesHandler.applyCustomScale(target, 1.0f);
                if (!cap.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_SCALE)) {
                    backPaper = JsonTraitPaperItem.createScaleConceptPaper(sc, srcName);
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
                backPaper = JsonTraitPaperItem.createSoundConceptPaper(sid, srcName);
            }
        }

        if (!backPaper.isEmpty()) {
            ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(target);
            target.refreshDimensions();
            SeveredCapabilityProvider.syncToPersistentData(target, cap);
            syncSever(target);
            giveOrDrop(level, target, receiver, backPaper);
            level.playSound(null, target.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.55f);
        }
    }

    private static ItemStack createConceptOrBioPaper(String bio, String srcName) {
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
            default -> JsonTraitPaperItem.createBioPassivePaper(bio, srcName);
        };
    }

    public static boolean isZeroGOrFlyingEntity(LivingEntity target) {
        return target instanceof FlyingMob
                || target.getAttributes().hasAttribute(Attributes.FLYING_SPEED)
                || target.isNoGravity()
                || target.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION);
    }

    public static void handleRightClick(ServerPlayer player) {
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

        // 2. Aimed LivingEntity within 8.0m -> Entity Trait Dissection GUI
        LivingEntity aimed = findAimedLiving(level, player, 8.0);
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

        // 6. Open air (nothing aimed) -> remind [X] keybind or look up at sky
        player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.no_dissect_target")
                .withStyle(ChatFormatting.GRAY), true);
    }

    private static void severEndCrystalExplosive(ServerLevel level, ServerPlayer actor, EndCrystal crystal) {
        crystal.getPersistentData().putBoolean(BlockPhysicsTraitHandler.TAG_SEVERED_EXPLOSIVE, true);
        ItemStack paper = JsonTraitPaperItem.createGenericConceptPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_explosive", "引爆爆炸法则 (Explosive)", "末影水晶");
        giveOrDrop(level, actor, actor, paper);
        level.sendParticles(ParticleTypes.ENCHANT, crystal.getX(), crystal.getY() + 0.8, crystal.getZ(), 20, 0.35, 0.4, 0.35, 0.08);
        level.playSound(null, crystal.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.9f, 1.45f);
        actor.displayClientMessage(Component.literal("✦ 已切断「末影水晶」的爆炸特性！它不再会引爆，并已提取「触发爆破法则纸」。")
                .withStyle(ChatFormatting.AQUA), true);
    }

    private static boolean isDissectableItemStack(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && !(stack.getItem() instanceof ConceptKnifeItem)
                && !(stack.getItem() instanceof JsonTraitPaperItem);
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
        if (!consumeActionCooldown(player, "abovethememe:cd_freeze", 20)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        LivingEntity aimed = findAimedLiving(level, player, 16.0);
        if (aimed == null) {
            player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.no_time_target")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        int freezeTicks = ServerConfig.TIME_FREEZE_DURATION_SEC.get() * 20;
        SeveredCapabilityProvider.get(aimed).ifPresent(cap -> {
            cap.setTimeFreezeTicks(freezeTicks);
            cap.setNoGravityOverrideTicks(freezeTicks);
            SeveredCapabilityProvider.syncToPersistentData(aimed, cap);
            syncSever(aimed);
        });
        level.sendParticles(ParticleTypes.END_ROD, aimed.getX(), aimed.getY() + aimed.getBbHeight() * 0.5, aimed.getZ(), 24, 0.5, 0.7, 0.5, 0.05);
        level.playSound(null, aimed.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0f, 1.6f);
        player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.time_freeze",
                aimed.getDisplayName(), ServerConfig.TIME_FREEZE_DURATION_SEC.get()).withStyle(ChatFormatting.AQUA), true);
    }

    public static void triggerTimeRewind(ServerPlayer player) {
        SpaceTimeSeverHandler.rewindPlayerTwoSeconds(player);
    }

    public static void triggerSpaceWarp(ServerPlayer player) {
        if (!consumeActionCooldown(player, "abovethememe:cd_warp", 12)) {
            return;
        }
        ServerLevel level = player.serverLevel();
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
        level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.3, 0.6, 0.3, 0.1);
        player.teleportTo(level, dest.x, dest.y, dest.z, player.getYRot(), player.getXRot());
        player.fallDistance = 0.0f;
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
        if (!consumeActionCooldown(player, "abovethememe:cd_skytear", 40)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        boolean sunMode = level.isNight();
        SpaceTimeSeverHandler.addSkyTear(level, player.position(), sunMode);
        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 10.0, player.getZ(), 35, 3.0, 0.5, 3.0, 0.08);
        level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.9f, 1.5f);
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
        level.sendParticles(ParticleTypes.SONIC_BOOM, player.getX(), player.getY() + 1.0, player.getZ(), 1, 0, 0, 0, 0);
    }

    public static void severPlayerUiCurseAndCooldown(ServerPlayer player) {
        if (!consumeActionCooldown(player, "abovethememe:cd_uisever", 20)) {
            return;
        }
        List<MobEffectInstance> bad = new ArrayList<>();
        for (MobEffectInstance inst : player.getActiveEffects()) {
            if (inst.getEffect().getCategory() == MobEffectCategory.HARMFUL) {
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
        if (!consumeActionCooldown(player, "abovethememe:cd_rbreak", 20)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
        if (right.lengthSqr() > 1e-4) {
            right = right.normalize();
        }
        // Temporarily freeze / exile hostile mobs in the right half of the player's view
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(24.0),
                ent -> ent != player && ent.isAlive() && !(ent instanceof Player))) {
            Vec3 dir = e.position().subtract(eye);
            if (dir.dot(look) > 0.0 && dir.dot(right) >= 0.0) {
                SeveredCapabilityProvider.get(e).ifPresent(cap -> cap.setTimeFreezeTicks(80));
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

    private static boolean checkDesktopActionAuth(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !hasConceptKnifeInInventory(player)) {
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
                        e -> e != player && e.isAlive() && !(e instanceof Player))
                .stream()
                .min(java.util.Comparator.comparingDouble(player::distanceToSqr))
                .orElse(null);
        if (target == null) {
            return;
        }
        if (throwTnt) {
            level.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 2, 0.2, 0.2, 0.2, 0.0);
            level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.8f, 1.3f);
            target.hurt(level.damageSources().playerAttack(player), 16.0f);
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
            forceExitDesktopWalk(player, true);
            if (player.isAlive() && !player.isSpectator() && hasConceptKnifeInInventory(player)) {
                ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                        player.getX(), player.getY() + 1.0, player.getZ(),
                        0.0f, 0.0f, 1.0f, 0.0f, 1.0f, 0.0f, 7.5f, 0xFF66EEFF
                ));
                ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                        player.getX(), player.getY() + 1.2, player.getZ(),
                        1.0f, 0.0f, 0.0f, 0.5f, 0.86f, 0.0f, 7.5f, 0xFFFF55FF
                ));
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(10.0),
                        ent -> ent != player && ent.isAlive() && !(ent instanceof Player))) {
                    bisectAndSeverLiving(player, e, BorrowedForm.PAPER_WIDE);
                    Vec3 away = e.position().subtract(player.position());
                    Vec3 dir = away.lengthSqr() < 1e-4 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(away.x, 0.0, away.z).normalize();
                    e.setDeltaMovement(dir.x * 1.4, 0.75, dir.z * 1.4);
                    e.hurtMarked = true;
                }
                level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, player.getX(), player.getY() + 0.5, player.getZ(), 1, 0, 0, 0, 0);
                level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 1.0f, 1.3f);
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
                        ent -> ent != player && ent.isAlive() && !(ent instanceof Player))) {
                    double dx = (level.random.nextDouble() - 0.5) * 1.8 * impulse;
                    double dz = (level.random.nextDouble() - 0.5) * 1.8 * impulse;
                    e.setDeltaMovement(dx, 0.55 * impulse, dz);
                    e.hurtMarked = true;
                    e.hurt(level.damageSources().playerAttack(player), 5.0f * impulse);
                    tossed++;
                }
                for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(16.0))) {
                    item.setDeltaMovement((level.random.nextDouble() - 0.5) * 0.8 * impulse, 0.45 * impulse, (level.random.nextDouble() - 0.5) * 0.8 * impulse);
                }
                if (tossed > 0) {
                    level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.65f, 1.2f);
                    player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.window_shaken", tossed)
                            .withStyle(ChatFormatting.GOLD), true);
                }
            }
            case SPLIT_WINDOW -> {
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(18.0),
                        ent -> ent != player && ent.isAlive() && !(ent instanceof Player))) {
                    SeveredCapabilityProvider.get(e).ifPresent(cap -> {
                        cap.setTimeFreezeTicks(100);
                        cap.setNoGravityOverrideTicks(100);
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
                                e -> e != player && e.isAlive() && !(e instanceof Player))
                        .stream()
                        .min(java.util.Comparator.comparingDouble(player::distanceToSqr))
                        .orElse(null);
                if (target != null) {
                    player.getPersistentData().putUUID("abovethememe:desktop_yanked_uuid", target.getUUID());
                    SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                        cap.setTimeFreezeTicks(240);
                        cap.setNoGravityOverrideTicks(240);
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
                if (found instanceof LivingEntity target && target.isAlive() && !(target instanceof Player)
                        && !(target instanceof net.minecraft.world.entity.OwnableEntity own && own.getOwnerUUID() != null && !own.getOwnerUUID().equals(player.getUUID()))
                        && (isYanked || (target.distanceToSqr(player) <= 24.0 * 24.0 && player.hasLineOfSight(target)))) {
                    player.getPersistentData().remove("abovethememe:desktop_yanked_uuid");
                    SeveredCapabilityProvider.get(target).ifPresent(cap -> cap.setBypassDamageCapUntilTick(level.getGameTime() + 4));
                    target.getPersistentData().putBoolean("abovethememe:sever_killed", true);
                    target.setLastHurtByPlayer(player);
                    target.setHealth(0.0f);
                    target.die(level.damageSources().playerAttack(player));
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
                if (main.getItem() instanceof JsonTraitPaperItem || main.getItem() instanceof SeveredHealthBarItem) {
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
            if (liv != null && canConceptKnifeCut(player, liv)
                    && e.getBoundingBox().inflate(0.5).clip(eye, end).isPresent()) {
                double d = e.distanceTo(player);
                if (d < bestDist) {
                    bestDist = d;
                    best = liv;
                }
            }
        }
        return best;
    }

    private static void emitSlashVisual(ServerLevel level, ServerPlayer player, double reach) {
        Vec3 look = player.getLookAngle().normalize();
        Vec3 p = player.getEyePosition().add(look.scale(Math.min(2.6, reach * 0.45)));
        Vec3 normal = BlockSliceProcessor.computeCutNormal(player, detectForm(player));
        ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                p.x, p.y, p.z,
                (float) look.x, (float) look.y, (float) look.z,
                (float) normal.x, (float) normal.y, (float) normal.z,
                (float) Math.min(4.8, Math.max(2.0, reach * 0.45)),
                0xFF99EEFF
        ));
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8f, 1.7f);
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

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ListTag keptList = new ListTag();
            Iterator<ItemEntity> it = event.getDrops().iterator();
            while (it.hasNext()) {
                ItemStack st = it.next().getItem();
                if (ConceptBladeAttachment.isConceptBlade(st)) {
                    keptList.add(st.save(new CompoundTag()));
                    it.remove();
                    player.getPersistentData().putBoolean(TAG_KEEP_KNIFE_ON_RESPAWN, true);
                }
            }
            if (!keptList.isEmpty()) {
                player.getPersistentData().put(TAG_KEPT_BLADE_STACKS, keptList);
            }
        } else {
            LivingEntity victim = event.getEntity();
            if (SeveredCapabilityProvider.get(victim).map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_LOOT_TABLE)).orElse(false)) {
                event.getDrops().clear();
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            boolean keepFlag = sp.getPersistentData().getBoolean(TAG_KEEP_KNIFE_ON_RESPAWN);
            boolean keptInvKnife = sp.getPersistentData().getBoolean(EntityConceptRulesHandler.TAG_KEPT_INV_HAS_KNIFE);
            sp.getPersistentData().remove(EntityConceptRulesHandler.TAG_KEPT_INV_HAS_KNIFE);
            if (keepFlag) {
                sp.getPersistentData().remove(TAG_KEEP_KNIFE_ON_RESPAWN);
                if (keptInvKnife) {
                    sp.getPersistentData().remove(TAG_KEPT_BLADE_STACKS);
                    return;
                }
                if (sp.getPersistentData().contains(TAG_KEPT_BLADE_STACKS, Tag.TAG_LIST)) {
                    ListTag kept = sp.getPersistentData().getList(TAG_KEPT_BLADE_STACKS, Tag.TAG_COMPOUND);
                    for (int i = 0; i < kept.size(); i++) {
                        ItemStack st = ItemStack.of(kept.getCompound(i));
                        if (!st.isEmpty()) {
                            sp.getInventory().add(st);
                        }
                    }
                    sp.getPersistentData().remove(TAG_KEPT_BLADE_STACKS);
                } else if (!hasConceptKnifeInInventory(sp)) {
                    sp.getInventory().add(new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                }
            }
        }
    }

    public static void trySeverDeathAndRevive(ServerPlayer player) {
        if (!player.isDeadOrDying()) {
            return;
        }
        boolean hasKnife = hasConceptKnifeInInventory(player)
                || player.getPersistentData().getBoolean(TAG_KEEP_KNIFE_ON_RESPAWN)
                || player.getPersistentData().getBoolean(EntityConceptRulesHandler.TAG_KEPT_INV_HAS_KNIFE);
        if (!hasKnife) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(player).orElse(null);
        long now = player.serverLevel().getGameTime();
        if (cap != null && now < cap.getSeverDeathCooldownEndTick()) {
            return;
        }

        String dimStr = player.getPersistentData().getString(TAG_DEATH_DIM);
        double dx = player.getPersistentData().getDouble(TAG_DEATH_X);
        double dy = player.getPersistentData().getDouble(TAG_DEATH_Y);
        double dz = player.getPersistentData().getDouble(TAG_DEATH_Z);
        float yRot = player.getYRot();
        float xRot = player.getXRot();

        EntityConceptRulesHandler.markSkipLivingAnchorOnce(player.getUUID());
        ServerPlayer revived;
        try {
            revived = player.server.getPlayerList().respawn(player, false);
        } finally {
            EntityConceptRulesHandler.clearSkipLivingAnchorOnce(player.getUUID());
        }
        player.connection.player = revived;

        ResourceLocation parsedDim = dimStr.isEmpty() ? null : ResourceLocation.tryParse(dimStr);
        ResourceKey<Level> targetDim = parsedDim == null ? Level.OVERWORLD
                : ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, parsedDim);
        ServerLevel destLevel = revived.server.getLevel(targetDim);
        if (destLevel == null) {
            destLevel = revived.server.overworld();
        }
        if (dx != 0.0 || dy != 0.0 || dz != 0.0) {
            revived.teleportTo(destLevel, dx, dy, dz, yRot, xRot);
        }

        revived.getPersistentData().remove(EntityConceptRulesHandler.TAG_KEPT_INV_HAS_KNIFE);
        if (!hasConceptKnifeInInventory(revived)) {
            revived.getInventory().add(new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        }

        revived.invulnerableTime = 60;
        SeveredCapabilityProvider.get(revived).ifPresent(newCap -> {
            newCap.setHalfDeadTicks(600); // 30s half max health penalty
            newCap.setSeverDeathCooldownEndTick(revived.serverLevel().getGameTime() + ServerConfig.SEVER_DEATH_COOLDOWN_SEC.get() * 20L);
            SeveredCapabilityProvider.syncToPersistentData(revived, newCap);
            syncSever(revived);
        });
        revived.setHealth(Math.max(1.0f, revived.getMaxHealth() * 0.5f));
        destLevel.sendParticles(ParticleTypes.END_ROD, revived.getX(), revived.getY() + 1.0, revived.getZ(), 40, 0.6, 0.9, 0.6, 0.12);
        destLevel.playSound(null, revived.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0f, 1.4f);
        revived.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.death_severed")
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
