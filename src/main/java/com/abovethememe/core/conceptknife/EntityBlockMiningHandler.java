package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.KindnessSwordItem;
import com.abovethememe.item.MinedEntityBlockItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SeverSyncPacket;
import com.abovethememe.util.EntityUtils;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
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
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.FrostedIceBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Real Block Embodiment & Entity-Mining Engine:
 * - Entities with pasted block hardness can be genuinely mined with tools and drop a 3D Block shaped like themselves!
 * - Plants ("plant_growth"): Sunlight photosynthesis + Bone Meal blooming into real crops.
 * - Food Blocks ("edible_block"): Other players or self can bite a piece off for hunger & saturation.
 * - Redstone / Light / FE Generator / Furnace / Hopper / Crafting / TNT run authentic world mechanics.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class EntityBlockMiningHandler {

    private static final String TAG_TNT_COOLDOWN = "abovethememe:tnt_cd";
    private static final String TAG_MOB_MINE_CD = "abovethememe:mob_mine_cd";
    private static final java.util.Map<LivingEntity, Long> LAST_MINE_TICK = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<java.util.UUID, Long> MINE_PULSE_LAST_TICK = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<java.util.UUID, SimpleContainer> SHARED_PORTABLE_CHESTS = new java.util.concurrent.ConcurrentHashMap<>();

    public static boolean canMineEntityWith(Player miner, ItemStack held) {
        if (miner == null || ConceptKnifeDispatcher.isUsingConceptKnife(miner)) {
            return false;
        }
        Item item = held.getItem();
        if (item instanceof KindnessSwordItem) {
            return false;
        }
        if (item instanceof DiggerItem) {
            return true;
        }
        if (miner.isShiftKeyDown()) {
            return true;
        }
        return !(item instanceof SwordItem || item instanceof TridentItem || item instanceof ProjectileWeaponItem);
    }

    private EntityBlockMiningHandler() {
    }

    public static BlockState resolveMimicState(@Nullable String blockId) {
        if (blockId != null && !blockId.isEmpty()) {
            ResourceLocation rl = ResourceLocation.tryParse(blockId);
            Block b = rl != null ? ForgeRegistries.BLOCKS.getValue(rl) : null;
            if (b != null && b != Blocks.AIR) {
                return b.defaultBlockState();
            }
        }
        return Blocks.STONE.defaultBlockState();
    }

    public static ItemStack resolveCropDrop(@Nullable String blockId) {
        if (blockId == null || blockId.isEmpty()) {
            return new ItemStack(Items.WHEAT);
        }
        String low = blockId.toLowerCase(Locale.ROOT);
        if (low.contains("wheat")) return new ItemStack(Items.WHEAT);
        if (low.contains("carrot")) return new ItemStack(Items.CARROT);
        if (low.contains("potato")) return new ItemStack(Items.POTATO);
        if (low.contains("beetroot")) return new ItemStack(Items.BEETROOT);
        if (low.contains("sweet_berry") || low.contains("berry")) return new ItemStack(Items.SWEET_BERRIES);
        if (low.contains("melon")) return new ItemStack(Items.MELON_SLICE);
        if (low.contains("pumpkin")) return new ItemStack(Items.PUMPKIN);
        if (low.contains("sugar_cane") || low.contains("reeds")) return new ItemStack(Items.SUGAR_CANE);
        if (low.contains("cactus")) return new ItemStack(Items.CACTUS);
        if (low.contains("bamboo")) return new ItemStack(Items.BAMBOO);
        if (low.contains("nether_wart")) return new ItemStack(Items.NETHER_WART);
        if (low.contains("cocoa")) return new ItemStack(Items.COCOA_BEANS);
        if (low.contains("sapling") || low.contains("leaves")) return new ItemStack(Items.APPLE);
        if (low.contains("brown_mushroom")) return new ItemStack(Items.BROWN_MUSHROOM);
        if (low.contains("mushroom")) return new ItemStack(Items.RED_MUSHROOM);
        ResourceLocation rl = ResourceLocation.tryParse(blockId);
        Block b = rl != null ? ForgeRegistries.BLOCKS.getValue(rl) : null;
        if (b != null && b.asItem() != Items.AIR) {
            return new ItemStack(b.asItem());
        }
        return new ItemStack(Items.WHEAT);
    }

    public static boolean hasBlockSpecial(LivingEntity entity, String kind) {
        if (entity == null || kind == null || kind.isEmpty()) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap != null && cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL)
                && cap.hasBorrowedBlockSpecial(kind)) {
            return true;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack st = entity.getItemBySlot(slot);
            if (!st.isEmpty() && ConceptItemGrafting.hasGraftedBlockSpecial(st, kind)) {
                return true;
            }
        }
        return false;
    }

    // =========================================================================
    // 1. REAL HARDNESS & ENTITY MINING -> ENTITY-SHAPED BLOCK DROP
    // =========================================================================

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMobAttackHardnessEntity(LivingAttackEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        Entity src = event.getSource().getEntity();
        if (!(src instanceof LivingEntity attacker) || attacker instanceof Player) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(victim).orElse(null);
        if (cap == null || !cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS)) {
            return;
        }
        // In creative mode, mobs attacking a hardness-bearing player still visibly mine them!
        if (victim instanceof ServerPlayer sp && sp.isCreative()) {
            long now = sl.getGameTime();
            if (now >= victim.getPersistentData().getLong(TAG_MOB_MINE_CD)) {
                victim.getPersistentData().putLong(TAG_MOB_MINE_CD, now + 6L);
                advanceMining(sl, null, victim, attacker.getMainHandItem(), 0.9f);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurtHardness(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(victim).orElse(null);
        if (cap == null || !cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS)) {
            return;
        }
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        Entity src = event.getSource().getEntity();
        if (src instanceof Player p && ConceptKnifeDispatcher.isUsingConceptKnife(p)) {
            return;
        }

        float h = cap.getBorrowedBlockHardness();
        if (h < 0.0f) {
            event.setAmount(0.0f);
            event.setCanceled(true);
            sl.playSound(null, victim.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.65f, 1.8f);
            if (src instanceof ServerPlayer miner) {
                miner.displayClientMessage(Component.literal("⛏ 目标具备基岩不可破坏硬度！").withStyle(ChatFormatting.DARK_GRAY), true);
            }
            return;
        }

        boolean isMinerAttack = (src instanceof Player p && canMineEntityWith(p, p.getMainHandItem()));
        if (!isMinerAttack) {
            if (h >= 20.0f) {
                event.setAmount(event.getAmount() * 0.25f);
            } else if (h >= 1.5f) {
                event.setAmount(event.getAmount() * 0.65f);
            }
            if (src instanceof LivingEntity attacker) {
                long now = sl.getGameTime();
                if (now >= victim.getPersistentData().getLong(TAG_MOB_MINE_CD)) {
                    victim.getPersistentData().putLong(TAG_MOB_MINE_CD, now + 6L);
                    advanceMining(sl, null, victim, attacker.getMainHandItem(), 0.9f);
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onToolLeftClickEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        ItemStack tool = sp.getMainHandItem();
        if (!canMineEntityWith(sp, tool)) {
            return;
        }
        LivingEntity victim = EntityUtils.unwrapLiving(event.getTarget());
        if (victim == null || !victim.isAlive()) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(victim).orElse(null);
        if (cap == null || !cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS)) {
            return;
        }
        event.setCanceled(true);
        advanceMining(sp.serverLevel(), sp, victim, tool, 1.0f);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLeftClickBlockWhileSelfMining(PlayerInteractEvent.LeftClickBlock event) {
        Player player = event.getEntity();
        if (!player.isShiftKeyDown() || player.getXRot() <= 45.0f || !canMineEntityWith(player, player.getMainHandItem())) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(player).orElse(null);
        if (cap != null && cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS)) {
            event.setCanceled(true);
        }
    }

    public static boolean allowMinePulsePacket(ServerPlayer miner) {
        if (miner == null || !miner.isAlive() || miner.isSpectator()) {
            return false;
        }
        long now = miner.serverLevel().getGameTime();
        Long prev = MINE_PULSE_LAST_TICK.get(miner.getUUID());
        if (prev != null && now - prev < 2L) {
            return false;
        }
        MINE_PULSE_LAST_TICK.put(miner.getUUID(), now);
        return true;
    }

    public static void handleMinePulse(ServerPlayer miner, int targetEntityId, boolean selfMine) {
        if (!miner.isAlive() || miner.isSpectator()) {
            return;
        }
        ServerLevel level = miner.serverLevel();
        LivingEntity target;
        if (selfMine) {
            if (!miner.isShiftKeyDown() || miner.getXRot() <= 45.0f
                    || !canMineEntityWith(miner, miner.getMainHandItem())) {
                return;
            }
            target = miner;
        } else {
            if (!canMineEntityWith(miner, miner.getMainHandItem())) {
                return;
            }
            LivingEntity liv = EntityUtils.unwrapLiving(level.getEntity(targetEntityId));
            if (liv == null || !liv.isAlive()
                    || liv.distanceToSqr(miner) > 49.0
                    || !ConceptKnifeDispatcher.canPlayerConceptAttack(miner, liv)) {
                return;
            }
            target = liv;
        }
        advanceMining(level, miner, target, miner.getMainHandItem(), 1.0f);
    }

    public static boolean advanceMining(ServerLevel level, @Nullable ServerPlayer miner,
                                        LivingEntity target, ItemStack tool, float pulseScale) {
        if (!target.isAlive() || target.isRemoved()) {
            return false;
        }
        if (target instanceof Player tp && PlayerBlockCaptivityManager.isPlayerBlockified(tp)) {
            return false;
        }
        if (miner != null && target instanceof net.minecraft.world.entity.OwnableEntity own
                && own.getOwnerUUID() != null && !own.getOwnerUUID().equals(miner.getUUID())) {
            return false;
        }
        if (miner != null && miner != target && !ConceptKnifeDispatcher.canPlayerConceptAttack(miner, target)) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(target).orElse(null);
        if (cap == null || !cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS)) {
            return false;
        }
        float hardness = cap.getBorrowedBlockHardness();
        BlockState mimic = resolveMimicState(cap.getBorrowedBlockId());
        if (hardness < 0.0f) {
            level.playSound(null, target.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5f, 1.9f);
            level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                    6, 0.3, 0.3, 0.3, 0.05);
            if (miner != null) {
                miner.displayClientMessage(Component.literal("⛏ 基岩级硬度，常规工具无法挖掘！").withStyle(ChatFormatting.DARK_GRAY), true);
            }
            return false;
        }

        float speed = Math.max(1.0f, tool.getDestroySpeed(mimic));
        int eff = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.BLOCK_EFFICIENCY, tool);
        if (eff > 0 && speed > 1.0f) {
            speed += eff * eff + 1.0f;
        }
        if (miner != null && miner.hasEffect(MobEffects.DIG_SPEED)) {
            int amp = miner.getEffect(MobEffects.DIG_SPEED).getAmplifier();
            speed *= 1.0f + 0.2f * (amp + 1);
        }
        float step = (3.2f * pulseScale) / Math.max(3.5f, Math.max(0.25f, hardness) * 20.0f / speed);
        float next = Math.min(1.0f, cap.getEntityMineProgress() + step);
        cap.setEntityMineProgress(next);
        LAST_MINE_TICK.put(target, level.getGameTime());
        ConceptKnifeDispatcher.syncSever(target);

        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, mimic),
                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                14, target.getBbWidth() * 0.45, target.getBbHeight() * 0.45, target.getBbWidth() * 0.45, 0.09);
        if (miner != null && miner != target) {
            Vec3 toMiner = miner.getEyePosition().subtract(target.position().add(0.0, target.getBbHeight() * 0.5, 0.0)).normalize().scale(0.18);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, mimic),
                    target.getX() + toMiner.x * 1.5, target.getY() + target.getBbHeight() * 0.55, target.getZ() + toMiner.z * 1.5,
                    5, 0.15, 0.2, 0.15, 0.08);
        }
        level.playSound(null, target.blockPosition(), mimic.getSoundType().getHitSound(), SoundSource.BLOCKS,
                0.85f, 0.85f + next * 0.35f);
        if (next > 0.65f) {
            level.playSound(null, target.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.BLOCKS,
                    0.35f, 1.3f + next * 0.3f);
        }

        int pct = Math.min(100, Math.round(next * 100.0f));
        int bars = Math.round(next * 10.0f);
        String barStr = "█".repeat(bars) + "░".repeat(10 - bars);
        Component progressMsg = Component.literal(String.format(Locale.ROOT,
                (miner == null ? "⛏ 正在被其他生物挖掘「%s」[%s] %s %d%%" : "⛏ 挖掘「%s」[%s] %s %d%%"),
                target.getDisplayName().getString(), mimic.getBlock().getName().getString(), barStr, pct))
                .withStyle(ChatFormatting.GOLD);
        if (miner != null) {
            miner.displayClientMessage(progressMsg, true);
        }
        if (target instanceof ServerPlayer sp && sp != miner) {
            sp.displayClientMessage(progressMsg, true);
        }

        if (next >= 1.0f) {
            completeEntityMining(level, target, miner);
            return true;
        }
        return false;
    }

    public static void completeEntityMining(ServerLevel level, LivingEntity target, @Nullable ServerPlayer miner) {
        if (target instanceof Player tp && PlayerBlockCaptivityManager.isPlayerBlockified(tp)) {
            return;
        }
        LAST_MINE_TICK.remove(target);
        ISeveredCapability cap = SeveredCapabilityProvider.get(target).orElse(null);
        String blockId = cap != null ? cap.getBorrowedBlockId() : "minecraft:stone";
        if (cap != null) {
            cap.setEntityMineProgress(0.0f);
            SeveredCapabilityProvider.syncToPersistentData(target, cap);
            ConceptKnifeDispatcher.syncSever(target);
        }
        BlockState mimic = resolveMimicState(blockId);
        int blockStateId = Block.getId(mimic);
        level.levelEvent(2001, target.blockPosition(), blockStateId);
        if (target.getBbHeight() > 1.2f) {
            level.levelEvent(2001, target.blockPosition().above(), blockStateId);
        }
        level.playSound(null, target.blockPosition(), mimic.getSoundType().getBreakSound(), SoundSource.BLOCKS, 1.15f, 0.95f);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, mimic),
                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                36, Math.max(0.35, target.getBbWidth() * 0.5), Math.max(0.45, target.getBbHeight() * 0.5),
                Math.max(0.35, target.getBbWidth() * 0.5), 0.14);
        level.sendParticles(ParticleTypes.CLOUD,
                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                12, 0.35, 0.45, 0.35, 0.06);

        ItemStack droppedBlock = MinedEntityBlockItem.createFromEntity(target, blockId);
        UUID capturedToken = null;
        if (target instanceof ServerPlayer sp) {
            capturedToken = UUID.randomUUID();
            CompoundTag bet = droppedBlock.getOrCreateTagElement("BlockEntityTag");
            bet.putUUID(PlayerBlockCaptivityManager.TAG_CAPTURED_TOKEN, capturedToken);
            bet.putBoolean(PlayerBlockCaptivityManager.TAG_LIVE_CAPTURED_PLAYER, true);
        }
        ItemEntity ie = new ItemEntity(level, target.getX(), target.getY() + 0.4, target.getZ(), droppedBlock);
        ie.setPickUpDelay((target instanceof ServerPlayer sp && (miner == null || miner == sp)) ? 20 : 5);
        ie.setDeltaMovement(0.0, 0.28, 0.0);
        level.addFreshEntity(ie);

        if (target instanceof ServerPlayer sp && capturedToken != null) {
            PlayerBlockCaptivityManager.beginCaptivity(level, sp, miner, ie, capturedToken, blockId);
        } else {
            if (miner != null) {
                miner.displayClientMessage(Component.literal("⛏ 成功将「" + target.getDisplayName().getString() + "」完整挖成了 3D 实体方块！")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            }
            target.stopRiding();
            target.ejectPassengers();
            target.discard();
        }
    }

    // =========================================================================
    // 2. PLANT GROWTH (BONE MEAL + PHOTOSYNTHESIS), EDIBLE BLOCK BITING & CRAFTING INTERACT
    // =========================================================================

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteractBlockTraits(PlayerInteractEvent.EntityInteract event) {
        tryHandleEntityBlockInteract(event, EntityUtils.unwrapLiving(event.getTarget()));
    }

    static boolean tryHandleEntityBlockInteract(PlayerInteractEvent event, @javax.annotation.Nullable LivingEntity target) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND || ConceptKnifeDispatcher.isUsingConceptKnife(player)) {
            return false;
        }
        if (!(player instanceof ServerPlayer sp) || target == null || !target.isAlive()) {
            return false;
        }
        ServerLevel sl = sp.serverLevel();
        ItemStack held = sp.getMainHandItem();

        // A. Bone Meal on a plant-trait entity -> instant growth & crop harvest!
        if (held.is(Items.BONE_MEAL) && hasBlockSpecial(target, "plant_growth")) {
            triggerBoneMealGrowth(sl, target, sp, held);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return true;
        }

        // B. Empty-hand / non-tool right-click on an edible-block entity -> take a bite!
        if ((held.isEmpty() || !held.isEdible()) && !held.is(Items.BONE_MEAL) && hasBlockSpecial(target, "edible_block")) {
            triggerEdibleBite(sl, sp, target);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return true;
        }

        // C. Open portable chest / ender chest / crafting / anvil / enchanting / stonecutter / grindstone / loom on entity
        if (held.isEmpty()) {
            if (hasBlockSpecial(target, "chest") || hasBlockSpecial(target, "hopper")) {
                openPortableChestMenu(sp, target);
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return true;
            }
            if (hasBlockSpecial(target, "ender_chest")) {
                openPortableEnderChestMenu(sp);
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return true;
            }
            if (hasBlockSpecial(target, "crafting_table")) {
                openPortableCraftingMenu(sp);
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return true;
            }
            if (hasBlockSpecial(target, "anvil")) {
                openPortableAnvilMenu(sp);
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return true;
            }
            if (hasBlockSpecial(target, "stonecutter")) {
                openPortableStonecutterMenu(sp);
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return true;
            }
            if (hasBlockSpecial(target, "enchanting_table")) {
                openPortableEnchantingMenu(sp);
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return true;
            }
            if (hasBlockSpecial(target, "grindstone")) {
                openPortableGrindstoneMenu(sp);
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return true;
            }
            if (hasBlockSpecial(target, "loom")) {
                openPortableLoomMenu(sp);
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onPlayerRightClickSelfBlockTrait(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        ItemStack held = event.getItemStack();
        if (sp.isShiftKeyDown() && held.is(Items.BONE_MEAL) && hasBlockSpecial(sp, "plant_growth")) {
            triggerBoneMealGrowth(sp.serverLevel(), sp, sp, held);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent
    public static void onPlayerSneakEmptyRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        if (sp.isShiftKeyDown() && sp.getMainHandItem().isEmpty()
                && !ConceptKnifeDispatcher.isUsingConceptKnife(sp)
                && hasBlockSpecial(sp, "edible_block")
                && sp.getFoodData().needsFood()) {
            triggerEdibleBite(sp.serverLevel(), sp, sp);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    private static void triggerBoneMealGrowth(ServerLevel sl, LivingEntity target, ServerPlayer applier, ItemStack boneMeal) {
        if (!applier.isCreative()) {
            boneMeal.shrink(1);
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(target).orElse(null);
        String blockId = cap != null ? cap.getBorrowedBlockSpecialSourceId("plant_growth") : "minecraft:wheat";
        ItemStack crop = resolveCropDrop(blockId);
        int count = 2 + sl.random.nextInt(3);
        crop.setCount(count);

        sl.addFreshEntity(new ItemEntity(sl, target.getX(), target.getY() + target.getBbHeight() * 0.7, target.getZ(), crop));
        target.heal(4.0f);
        if (target instanceof Player tp) {
            tp.getFoodData().eat(4, 0.5f);
        }
        sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                18, 0.45, 0.5, 0.45, 0.05);
        sl.playSound(null, target.blockPosition(), SoundEvents.BONE_MEAL_USE, SoundSource.PLAYERS, 1.0f, 1.15f);
        applier.displayClientMessage(Component.literal("🌱 骨粉催熟「" + target.getDisplayName().getString()
                + "」结出了 " + crop.getHoverName().getString() + " x" + count + "！").withStyle(ChatFormatting.GREEN), true);
    }

    public static void triggerEdibleBite(ServerLevel sl, ServerPlayer eater, LivingEntity foodEntity) {
        ISeveredCapability cap = SeveredCapabilityProvider.get(foodEntity).orElse(null);
        String srcBlock = cap != null ? cap.getBorrowedBlockSpecialSourceId("edible_block") : "";
        String low = srcBlock.toLowerCase(Locale.ROOT);
        int nutrition = low.contains("cake") ? 4 : (low.contains("honey") || low.contains("bee") ? 6 : 5);
        float sat = low.contains("honey") || low.contains("bee") ? 0.9f : 0.7f;
        ItemStack particleItem = resolveCropDrop(srcBlock.isEmpty() ? "minecraft:cake" : srcBlock);
        if (particleItem.isEmpty()) {
            particleItem = new ItemStack(Items.CAKE);
        }

        eater.getFoodData().eat(nutrition, sat);
        if (eater != foodEntity) {
            foodEntity.hurt(sl.damageSources().generic(), 1.0f);
        }
        sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, particleItem),
                foodEntity.getX(), foodEntity.getY() + foodEntity.getBbHeight() * 0.6, foodEntity.getZ(),
                10, 0.25, 0.25, 0.25, 0.06);
        sl.playSound(null, foodEntity.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 1.0f, 1.0f);
        String msg = eater == foodEntity
                ? "🍰 从自己身上掰下一块吃掉了（+" + nutrition + " 饱食度）！"
                : "🍰 咬了一口「" + foodEntity.getDisplayName().getString() + "」（+" + nutrition + " 饱食度）！";
        eater.displayClientMessage(Component.literal(msg).withStyle(ChatFormatting.GOLD), true);
    }

    private static SimpleContainer getOrCreatePortableChest(LivingEntity host, ISeveredCapability cap) {
        return SHARED_PORTABLE_CHESTS.computeIfAbsent(host.getUUID(), id -> {
            SimpleContainer c = new SimpleContainer(27);
            CompoundTag saved = cap.getBorrowedContainerTag();
            if (saved.contains("Items", Tag.TAG_LIST)) {
                c.fromTag(saved.getList("Items", Tag.TAG_COMPOUND));
            }
            c.addListener(changed -> {
                CompoundTag out = new CompoundTag();
                out.put("Items", c.createTag());
                cap.setBorrowedContainerTag(out);
                SeveredCapabilityProvider.syncToPersistentData(host, cap);
            });
            return c;
        });
    }

    public static void openPortableChestMenu(ServerPlayer viewer, LivingEntity host) {
        ISeveredCapability cap = SeveredCapabilityProvider.get(host).orElse(null);
        if (cap == null) {
            return;
        }
        SimpleContainer container = getOrCreatePortableChest(host, cap);
        viewer.openMenu(new SimpleMenuProvider(
                (id, inv, p) -> new ChestMenu(net.minecraft.world.inventory.MenuType.GENERIC_9x3, id, inv, container, 3) {
                    @Override
                    public boolean stillValid(Player checkPlayer) {
                        return host.isAlive() && !host.isRemoved()
                                && host.level() == checkPlayer.level()
                                && (checkPlayer == host || checkPlayer.distanceToSqr(host) <= 64.0);
                    }
                },
                Component.literal(host == viewer ? "随身方块箱子 (27格)" : host.getDisplayName().getString() + " 的体内箱子")
        ));
    }

    public static void openPortableEnderChestMenu(ServerPlayer sp) {
        sp.openMenu(new SimpleMenuProvider(
                (id, inv, p) -> ChestMenu.threeRows(id, inv, sp.getEnderChestInventory()),
                Component.translatable("container.enderchest")
        ));
    }

    public static void openPortableCraftingMenu(ServerPlayer sp) {
        sp.openMenu(new SimpleMenuProvider(
                (id, inv, player) -> new CraftingMenu(id, inv, ContainerLevelAccess.create(sp.level(), sp.blockPosition())) {
                    @Override
                    public boolean stillValid(Player p) {
                        return true;
                    }
                },
                Component.translatable("container.crafting")
        ));
    }

    public static void openPortableAnvilMenu(ServerPlayer sp) {
        sp.openMenu(new SimpleMenuProvider(
                (id, inv, player) -> new AnvilMenu(id, inv, ContainerLevelAccess.create(sp.level(), sp.blockPosition())) {
                    @Override
                    public boolean stillValid(Player p) {
                        return true;
                    }
                },
                Component.translatable("container.repair")
        ));
    }

    public static void openPortableStonecutterMenu(ServerPlayer sp) {
        sp.openMenu(new SimpleMenuProvider(
                (id, inv, player) -> new StonecutterMenu(id, inv, ContainerLevelAccess.create(sp.level(), sp.blockPosition())) {
                    @Override
                    public boolean stillValid(Player p) {
                        return true;
                    }
                },
                Component.translatable("container.stonecutter")
        ));
    }

    public static void openPortableEnchantingMenu(ServerPlayer sp) {
        sp.openMenu(new SimpleMenuProvider(
                (id, inv, player) -> new EnchantmentMenu(id, inv, ContainerLevelAccess.create(sp.level(), sp.blockPosition())) {
                    @Override
                    public boolean stillValid(Player p) {
                        return true;
                    }
                },
                Component.translatable("container.enchant")
        ));
    }

    public static void openPortableGrindstoneMenu(ServerPlayer sp) {
        sp.openMenu(new SimpleMenuProvider(
                (id, inv, player) -> new GrindstoneMenu(id, inv, ContainerLevelAccess.create(sp.level(), sp.blockPosition())) {
                    @Override
                    public boolean stillValid(Player p) {
                        return true;
                    }
                },
                Component.translatable("container.grindstone_title")
        ));
    }

    public static void openPortableLoomMenu(ServerPlayer sp) {
        sp.openMenu(new SimpleMenuProvider(
                (id, inv, player) -> new LoomMenu(id, inv, ContainerLevelAccess.create(sp.level(), sp.blockPosition())) {
                    @Override
                    public boolean stillValid(Player p) {
                        return true;
                    }
                },
                Component.translatable("container.loom")
        ));
    }

    public static boolean usePortableBed(ServerLevel sl, ServerPlayer sp) {
        if (!sl.dimensionType().bedWorks()) {
            Vec3 eye = sp.getEyePosition();
            Vec3 look = sp.getLookAngle().normalize();
            Vec3 target = eye.add(look.scale(4.0));
            if (sp.isShiftKeyDown()) {
                if (!sp.mayBuild() || !sl.mayInteract(sp, BlockPos.containing(target))) {
                    return false;
                }
                sl.explode(sp, target.x, target.y, target.z, 4.5f, true, Level.ExplosionInteraction.BLOCK);
                return true;
            }
            sp.displayClientMessage(Component.literal("🛏 非主世界无法入睡（潜行按 G 可在前方触发「刻意的游戏设计」床爆炸！）")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        sp.setRespawnPosition(sl.dimension(), sp.blockPosition(), sp.getYRot(), true, false);
        sp.heal(6.0f);
        if (sl.isNight() || sl.isThundering()) {
            long time = sl.getDayTime();
            long nextDay = ((time / 24000L) + 1L) * 24000L;
            sl.setDayTime(nextDay);
            if (sl.isRaining() || sl.isThundering()) {
                sl.setWeatherParameters(6000, 0, false, false);
            }
            sp.displayClientMessage(Component.literal("🛏 随身睡眠完成：已设重生点并跳过黑夜！").withStyle(ChatFormatting.AQUA), true);
        } else {
            sp.displayClientMessage(Component.literal("🛏 已将当前位置设为你的重生点！").withStyle(ChatFormatting.GREEN), true);
        }
        sl.playSound(null, sp.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 1.0f, 1.1f);
        return true;
    }

    public static boolean firePortableDispenser(ServerLevel sl, ServerPlayer sp) {
        Vec3 eye = sp.getEyePosition();
        Vec3 look = sp.getLookAngle().normalize();
        for (int i = 0; i < sp.getInventory().getContainerSize(); i++) {
            ItemStack st = sp.getInventory().getItem(i);
            if (st.isEmpty()) {
                continue;
            }
            if (st.getItem() instanceof ArrowItem arrowItem) {
                AbstractArrow arrow = arrowItem.createArrow(sl, st, sp);
                arrow.setPos(eye.x + look.x * 0.8, eye.y + look.y * 0.8, eye.z + look.z * 0.8);
                arrow.shoot(look.x, look.y, look.z, 2.2f, 1.0f);
                arrow.setBaseDamage(3.5);
                sl.addFreshEntity(arrow);
                if (!sp.isCreative()) st.shrink(1);
                sl.playSound(null, sp.blockPosition(), SoundEvents.DISPENSER_LAUNCH, SoundSource.PLAYERS, 1.0f, 1.0f);
                return true;
            }
            if (st.is(Items.FIRE_CHARGE)) {
                SmallFireball fb = new SmallFireball(sl, sp, look.x, look.y, look.z);
                fb.setPos(eye.x + look.x * 0.9, eye.y + look.y * 0.9, eye.z + look.z * 0.9);
                sl.addFreshEntity(fb);
                if (!sp.isCreative()) st.shrink(1);
                sl.playSound(null, sp.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.0f, 1.0f);
                return true;
            }
            if (st.is(Items.SNOWBALL)) {
                Snowball sb = new Snowball(sl, sp);
                sb.setItem(st);
                sb.setPos(eye.x + look.x * 0.8, eye.y + look.y * 0.8, eye.z + look.z * 0.8);
                sb.shoot(look.x, look.y, look.z, 1.6f, 1.0f);
                sl.addFreshEntity(sb);
                if (!sp.isCreative()) st.shrink(1);
                sl.playSound(null, sp.blockPosition(), SoundEvents.DISPENSER_LAUNCH, SoundSource.PLAYERS, 1.0f, 1.2f);
                return true;
            }
            if (st.is(Items.EGG)) {
                ThrownEgg egg = new ThrownEgg(sl, sp);
                egg.setItem(st);
                egg.setPos(eye.x + look.x * 0.8, eye.y + look.y * 0.8, eye.z + look.z * 0.8);
                egg.shoot(look.x, look.y, look.z, 1.6f, 1.0f);
                sl.addFreshEntity(egg);
                if (!sp.isCreative()) st.shrink(1);
                sl.playSound(null, sp.blockPosition(), SoundEvents.DISPENSER_LAUNCH, SoundSource.PLAYERS, 1.0f, 1.2f);
                return true;
            }
            if (st.is(Items.SPLASH_POTION) || st.is(Items.LINGERING_POTION)) {
                ThrownPotion pot = new ThrownPotion(sl, sp);
                pot.setItem(st);
                pot.setPos(eye.x + look.x * 0.8, eye.y + look.y * 0.8, eye.z + look.z * 0.8);
                pot.shoot(look.x, look.y, look.z, 1.2f, 1.5f);
                sl.addFreshEntity(pot);
                if (!sp.isCreative()) st.shrink(1);
                sl.playSound(null, sp.blockPosition(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS, 1.0f, 1.0f);
                return true;
            }
            if (st.is(Items.TNT)) {
                PrimedTnt tnt = new PrimedTnt(sl, eye.x + look.x, eye.y + look.y, eye.z + look.z, sp);
                tnt.setDeltaMovement(look.scale(1.15));
                tnt.setFuse(50);
                sl.addFreshEntity(tnt);
                if (!sp.isCreative()) st.shrink(1);
                sl.playSound(null, sp.blockPosition(), SoundEvents.TNT_PRIMED, SoundSource.PLAYERS, 1.0f, 1.0f);
                return true;
            }
            if (st.is(Items.FIREWORK_ROCKET)) {
                FireworkRocketEntity fw = new FireworkRocketEntity(sl, st.copyWithCount(1), sp,
                        eye.x + look.x, eye.y + look.y, eye.z + look.z, true);
                fw.shoot(look.x, look.y, look.z, 1.5f, 1.0f);
                sl.addFreshEntity(fw);
                if (!sp.isCreative()) st.shrink(1);
                sl.playSound(null, sp.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.0f, 1.0f);
                return true;
            }
        }
        sp.displayClientMessage(Component.literal("🏹 背包内没有可发射弹药（支持箭/火焰弹/雪球/鸡蛋/药水/TNT/烟花）！")
                .withStyle(ChatFormatting.YELLOW), true);
        return false;
    }

    public static boolean playPortableNoteBlock(ServerLevel sl, ServerPlayer sp) {
        int note = Math.max(0, Math.min(24, Math.round((90.0f - sp.getXRot()) / 180.0f * 24.0f)));
        float pitch = (float) Math.pow(2.0, (note - 12) / 12.0);
        sl.playSound(null, sp.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.RECORDS, 1.8f, pitch);
        sl.sendParticles(ParticleTypes.NOTE, sp.getX(), sp.getY() + 1.8, sp.getZ(), 10, 1.0, 0.4, 1.0, note / 24.0);
        sp.heal(2.0f);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(7.0), e -> e != sp && e.isAlive())) {
            if (e instanceof Player ally) {
                ally.heal(3.0f);
                ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 100, 0, true, false));
            } else if (e instanceof Enemy) {
                Vec3 push = e.position().subtract(sp.position()).normalize().scale(1.1);
                e.push(push.x, 0.35, push.z);
                e.hurt(sl.damageSources().magic(), 4.0f);
            }
        }
        return true;
    }

    public static boolean ringPortableBell(ServerLevel sl, ServerPlayer sp) {
        sl.playSound(null, sp.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0f, 1.0f);
        sl.sendParticles(ParticleTypes.SONIC_BOOM, sp.getX(), sp.getY() + 1.2, sp.getZ(), 1, 0, 0, 0, 0);
        int found = 0;
        for (Mob m : sl.getEntitiesOfClass(Mob.class, sp.getBoundingBox().inflate(32.0), m -> m.isAlive() && m instanceof Enemy)) {
            m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0, true, false));
            found++;
        }
        sp.displayClientMessage(Component.literal("🔔 钟声回响：高亮标注了 32 格内 " + found + " 个敌对目标！").withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    public static boolean usePortablePortal(ServerLevel sl, ServerPlayer sp) {
        if (sp.isShiftKeyDown()) {
            ResourceKey<Level> targetDim = sl.dimension() == Level.NETHER ? Level.OVERWORLD : Level.NETHER;
            ServerLevel destLevel = sl.getServer().getLevel(targetDim);
            if (destLevel == null) {
                return false;
            }
            double scale = targetDim == Level.NETHER ? 0.125 : 8.0;
            var border = destLevel.getWorldBorder();
            int tx = (int) Math.round(net.minecraft.util.Mth.clamp(sp.getX() * scale, border.getMinX() + 8.0, border.getMaxX() - 8.0));
            int tz = (int) Math.round(net.minecraft.util.Mth.clamp(sp.getZ() * scale, border.getMinZ() + 8.0, border.getMaxZ() - 8.0));
            int ty = targetDim == Level.NETHER ? 72 : Math.max(66, Math.min(200, (int) sp.getY()));
            BlockPos foot = new BlockPos(tx, ty - 1, tz);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos floorPos = foot.offset(dx, 0, dz);
                    if (sp.mayBuild() && destLevel.mayInteract(sp, floorPos)) {
                        if (destLevel.getBlockState(floorPos).isAir() || !destLevel.getFluidState(floorPos).isEmpty()) {
                            destLevel.setBlockAndUpdate(floorPos, Blocks.OBSIDIAN.defaultBlockState());
                        }
                        for (int h = 1; h <= 2; h++) {
                            BlockPos clearPos = floorPos.above(h);
                            BlockState existing = destLevel.getBlockState(clearPos);
                            if (!existing.isAir() && existing.getDestroySpeed(destLevel, clearPos) >= 0.0f
                                    && destLevel.getBlockEntity(clearPos) == null) {
                                destLevel.setBlockAndUpdate(clearPos, Blocks.AIR.defaultBlockState());
                            }
                        }
                    }
                }
            }
            sp.teleportTo(destLevel, tx + 0.5, ty, tz + 0.5, sp.getYRot(), sp.getXRot());
            destLevel.playSound(null, foot.above(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.8f, 1.0f);
            return true;
        }
        Vec3 eye = sp.getEyePosition();
        Vec3 look = sp.getLookAngle().normalize();
        BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(look.scale(18.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
        Vec3 dest = hit.getType() == HitResult.Type.BLOCK
                ? Vec3.atBottomCenterOf(hit.getBlockPos().relative(hit.getDirection()))
                : eye.add(look.scale(14.0));
        BlockPos feetPos = BlockPos.containing(dest);
        if (!sl.getBlockState(feetPos.above()).getCollisionShape(sl, feetPos.above()).isEmpty()) {
            dest = dest.subtract(look.scale(1.0));
        }
        sl.sendParticles(ParticleTypes.PORTAL, sp.getX(), sp.getY() + 1.0, sp.getZ(), 20, 0.3, 0.6, 0.3, 0.1);
        sp.teleportTo(sl, dest.x, dest.y, dest.z, sp.getYRot(), sp.getXRot());
        sp.fallDistance = 0.0f;
        sl.playSound(null, BlockPos.containing(dest), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 1.1f);
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onSlimeOrAnvilFall(LivingFallEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel sl)) {
            return;
        }
        float dist = event.getDistance();
        if (dist > 2.5f && hasBlockSpecial(entity, "anvil")) {
            float dmg = Math.min(20.0f, (dist - 1.5f) * 2.4f);
            int hits = 0;
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(2.5),
                    t -> t != entity && t.isAlive())) {
                e.hurt(sl.damageSources().anvil(entity), dmg);
                hits++;
            }
            if (hits > 0) {
                sl.playSound(null, entity.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.1f, 0.9f);
                sl.sendParticles(ParticleTypes.CRIT, entity.getX(), entity.getY() + 0.3, entity.getZ(), 18, 1.2, 0.2, 1.2, 0.1);
                event.setDamageMultiplier(0.25f);
            }
        }
        if (dist > 1.2f && hasBlockSpecial(entity, "slime") && !entity.isShiftKeyDown()) {
            event.setCanceled(true);
            double bounceY = Math.min(1.45, Math.max(0.48, Math.sqrt(dist) * 0.34));
            Vec3 v = entity.getDeltaMovement();
            entity.setDeltaMovement(v.x, bounceY, v.z);
            entity.hurtMarked = true;
            entity.fallDistance = 0.0f;
            sl.playSound(null, entity.blockPosition(), SoundEvents.SLIME_BLOCK_FALL, SoundSource.BLOCKS, 1.0f, 1.0f);
            sl.sendParticles(ParticleTypes.ITEM_SLIME, entity.getX(), entity.getY() + 0.1, entity.getZ(), 14, 0.35, 0.08, 0.35, 0.05);
        }
    }

    // =========================================================================
    // 3. CONTINUOUS WORLD TICK: LIGHT, REDSTONE, FE POWER GEN, PHOTOSYNTHESIS, FURNACE, HOPPER, TNT
    // =========================================================================

    @SubscribeEvent
    public static void onLivingTickWorldEmbodiment(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel sl) || !entity.isAlive()) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);

        // 0. Reset stale mining cracks cleanly if the target has not been mined for >2.5s
        if (cap != null && cap.getEntityMineProgress() > 0.0f && (entity.tickCount + entity.getId()) % 10 == 0) {
            long lastTick = LAST_MINE_TICK.getOrDefault(entity, 0L);
            if (sl.getGameTime() - lastTick > 50L) {
                cap.setEntityMineProgress(0.0f);
                LAST_MINE_TICK.remove(entity);
                ConceptKnifeDispatcher.syncSever(entity);
            }
        }

        // A. FE Energy Generation every tick when borrowedEnergyPerTick > 0
        if (cap != null && cap.getBorrowedEnergyPerTick() > 0) {
            cap.setBorrowedEnergyStored(cap.getBorrowedEnergyStored() + cap.getBorrowedEnergyPerTick());
        }

        // B. Light & Redstone world projection every 4 ticks
        if ((entity.tickCount + entity.getId()) % 4 == 0) {
            boolean hasLight = ModMechanicSeverHandler.hasActiveTraitOrGrafted(entity, ISeveredCapability.TRAIT_BLOCK_LIGHT);
            int lightLvl = 0;
            if (hasLight) {
                lightLvl = cap != null
                        ? net.minecraft.util.Mth.clamp((int) Math.round(cap.getBorrowedCustomAttributes().getOrDefault("block:light", 15.0)), 1, 15)
                        : 15;
            }
            BlockMechanicManager.updateEntityDynamicLight(sl, entity, lightLvl);

            boolean hasRedstone = hasBlockSpecial(entity, "redstone");
            BlockMechanicManager.updateEntityDynamicRedstone(sl, entity, hasRedstone);
        }

        // C. FE Power Distribution (adjacent machines/cables + player inventory FE items) every 5 ticks
        if (cap != null && (cap.getBorrowedEnergyStored() > 0 || cap.getBorrowedEnergyPerTick() > 0)
                && (entity.tickCount + entity.getId()) % 5 == 0) {
            distributeEnergy(sl, entity, cap);
            if (entity instanceof ServerPlayer sp && (sp.tickCount + sp.getId()) % 20 == 0) {
                CompoundTag syncTag = cap.serializeNBT();
                syncTag.remove("borrowedContainerTag");
                ModNetwork.sendToPlayer(sp, new SeverSyncPacket(sp.getId(), syncTag));
            }
        }

        // D. Human & Mob Vacuum Hopper every 10 ticks
        if ((entity.tickCount + entity.getId()) % 10 == 0 && hasBlockSpecial(entity, "hopper")) {
            AABB pullBox = entity.getBoundingBox().inflate(5.0);
            SimpleContainer mobChest = (entity instanceof ServerPlayer || cap == null) ? null : getOrCreatePortableChest(entity, cap);
            for (ItemEntity ie : sl.getEntitiesOfClass(ItemEntity.class, pullBox, e -> e.isAlive() && !e.hasPickUpDelay())) {
                Vec3 dir = entity.position().add(0, 0.5, 0).subtract(ie.position());
                if (dir.lengthSqr() < 1.8) {
                    ItemStack st = ie.getItem();
                    if (entity instanceof ServerPlayer sp) {
                        sp.getInventory().add(st);
                    } else if (mobChest != null && mobChest.canAddItem(st)) {
                        st = mobChest.addItem(st);
                    } else {
                        continue;
                    }
                    if (st.isEmpty()) {
                        ie.discard();
                    } else {
                        ie.setItem(st);
                    }
                } else {
                    ie.setDeltaMovement(dir.normalize().scale(0.35));
                }
            }
        }

        // E. Sunlight Photosynthesis + Auto-Smelting Furnace + Sponge Water Absorption + Beacon Aura every 10/40 ticks
        if ((entity.tickCount + entity.getId()) % 10 == 0 && hasBlockSpecial(entity, "sponge")) {
            drainNearbyWater(sl, entity);
        }
        if ((entity.tickCount + entity.getId()) % 4 == 0) {
            if (hasBlockSpecial(entity, "ice")) {
                freezeWaterUnderfoot(sl, entity);
            }
            if (hasBlockSpecial(entity, "cobweb")) {
                boolean hostileHolder = entity instanceof Enemy;
                for (LivingEntity other : sl.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(2.0),
                        m -> m != entity && m.isAlive() && !entity.isAlliedTo(m)
                                && (hostileHolder ? !(m instanceof Enemy) && !(m instanceof Player p && (p.isCreative() || p.isSpectator()))
                                : (m instanceof Enemy)))) {
                    Vec3 v = other.getDeltaMovement();
                    other.setDeltaMovement(v.x * 0.25, Math.min(v.y, 0.05) * 0.2, v.z * 0.25);
                    other.hurtMarked = true;
                }
            }
            if (hasBlockSpecial(entity, "honey")) {
                boolean hostileHolder = entity instanceof Enemy;
                for (LivingEntity other : sl.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(2.0),
                        m -> m != entity && m.isAlive() && !entity.isAlliedTo(m)
                                && (hostileHolder ? !(m instanceof Enemy) && !(m instanceof Player p && (p.isCreative() || p.isSpectator()))
                                : (m instanceof Enemy)))) {
                    other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2, true, false));
                    if (other.getDeltaMovement().y > 0.05) {
                        other.setDeltaMovement(other.getDeltaMovement().x * 0.4, 0.0, other.getDeltaMovement().z * 0.4);
                        other.hurtMarked = true;
                    }
                }
            }
        }
        if ((entity.tickCount + entity.getId()) % 40 == 0) {
            if (hasBlockSpecial(entity, "plant_growth") && sl.isDay() && sl.canSeeSky(entity.blockPosition().above())) {
                if (entity.getHealth() < entity.getMaxHealth()) {
                    entity.heal(0.5f);
                }
                if (entity instanceof ServerPlayer sp && sp.getFoodData().needsFood()) {
                    sp.getFoodData().eat(1, 0.2f);
                }
                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, entity.getX(), entity.getY() + entity.getBbHeight(),
                        entity.getZ(), 3, 0.35, 0.25, 0.35, 0.02);
                // Every ~24s in sunlight, produce 1 natural fruit/crop item!
                if ((entity.tickCount + entity.getId()) % 480 == 0 && cap != null) {
                    ItemStack fruit = resolveCropDrop(cap.getBorrowedBlockSpecialSourceId("plant_growth"));
                    sl.addFreshEntity(new ItemEntity(sl, entity.getX(), entity.getY() + 0.5, entity.getZ(), fruit));
                }
            }

            if (hasBlockSpecial(entity, "beacon")) {
                sl.sendParticles(ParticleTypes.END_ROD, entity.getX(), entity.getY() + 2.2, entity.getZ(), 4, 0.1, 1.5, 0.1, 0.01);
                if (entity instanceof Enemy) {
                    for (Mob allyMob : sl.getEntitiesOfClass(Mob.class, entity.getBoundingBox().inflate(16.0),
                            m -> m.isAlive() && m instanceof Enemy)) {
                        allyMob.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 100, 0, true, false));
                        allyMob.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, true, false));
                    }
                } else {
                    for (Player ally : sl.getEntitiesOfClass(Player.class, entity.getBoundingBox().inflate(16.0), Entity::isAlive)) {
                        ally.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 100, 0, true, false));
                        ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, true, false));
                        if (ally.isInWater()) {
                            ally.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 100, 0, true, false));
                        }
                    }
                }
            }

            if (hasBlockSpecial(entity, "furnace")) {
                if (entity instanceof ServerPlayer sp) {
                    smeltOneInventoryItem(sl, sp);
                } else {
                    smeltGroundItemsForMob(sl, entity);
                }
            }
        }

        // F. Living TNT detonation when burning or on powered redstone
        if ((entity.tickCount + entity.getId()) % 10 == 0 && hasBlockSpecial(entity, "tnt")) {
            long now = sl.getGameTime();
            long cdUntil = entity.getPersistentData().getLong(TAG_TNT_COOLDOWN);
            if (now >= cdUntil && (entity.isOnFire() || sl.hasNeighborSignal(entity.blockPosition()))) {
                entity.getPersistentData().putLong(TAG_TNT_COOLDOWN, now + 80L);
                Level.ExplosionInteraction mode = (entity instanceof Player) ? Level.ExplosionInteraction.NONE : Level.ExplosionInteraction.MOB;
                sl.explode(entity, entity.getX(), entity.getY() + 0.5, entity.getZ(), 3.0f, false, mode);
            }
        }
    }

    private static void distributeEnergy(ServerLevel sl, LivingEntity entity, ISeveredCapability cap) {
        int stored = cap.getBorrowedEnergyStored();
        if (stored <= 0) {
            return;
        }
        // 1. Push FE into adjacent machines/batteries/cables
        BlockPos center = entity.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            if (stored <= 0) {
                break;
            }
            BlockEntity be = sl.getBlockEntity(p);
            if (be == null) {
                continue;
            }
            for (Direction dir : Direction.values()) {
                var opt = be.getCapability(ForgeCapabilities.ENERGY, dir);
                if (opt.isPresent()) {
                    var storage = opt.orElseThrow(IllegalStateException::new);
                    if (storage.canReceive()) {
                        int sent = storage.receiveEnergy(Math.min(stored, 2000), false);
                        if (sent > 0) {
                            stored -= sent;
                            break;
                        }
                    }
                }
            }
        }

        // 2. Charge FE items in player inventory
        if (stored > 0 && entity instanceof ServerPlayer sp) {
            for (int i = 0; i < sp.getInventory().getContainerSize() && stored > 0; i++) {
                ItemStack st = sp.getInventory().getItem(i);
                if (st.isEmpty()) {
                    continue;
                }
                var opt = st.getCapability(ForgeCapabilities.ENERGY);
                if (opt.isPresent()) {
                    var storage = opt.orElseThrow(IllegalStateException::new);
                    if (storage.canReceive()) {
                        int sent = storage.receiveEnergy(Math.min(stored, 1000), false);
                        stored -= sent;
                    }
                }
            }
        }
        cap.setBorrowedEnergyStored(stored);
    }

    private static void drainNearbyWater(ServerLevel sl, LivingEntity entity) {
        if (entity instanceof Player p && !p.mayBuild()) {
            return;
        }
        BlockPos center = entity.blockPosition();
        int drained = 0;
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-3, -2, -3), center.offset(3, 2, 3))) {
            if (drained >= 32) {
                break;
            }
            if (entity instanceof Player pl && !sl.mayInteract(pl, p)) {
                continue;
            }
            FluidState fs = sl.getFluidState(p);
            if (!fs.is(FluidTags.WATER)) {
                continue;
            }
            BlockState bs = sl.getBlockState(p);
            if (bs.getBlock() instanceof BucketPickup bp && !(bs.getBlock() instanceof LiquidBlock)) {
                bp.pickupBlock(sl, p, bs);
                drained++;
            } else if (bs.hasProperty(BlockStateProperties.WATERLOGGED) && bs.getValue(BlockStateProperties.WATERLOGGED)) {
                sl.setBlock(p, bs.setValue(BlockStateProperties.WATERLOGGED, false), 3);
                drained++;
            } else if (bs.getBlock() instanceof LiquidBlock) {
                sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                drained++;
            }
        }
        if (drained > 0) {
            sl.playSound(null, center, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.85f, 1.15f);
            sl.sendParticles(ParticleTypes.SPLASH, entity.getX(), entity.getY() + 0.5, entity.getZ(), 12, 0.6, 0.4, 0.6, 0.1);
        }
    }

    private static void freezeWaterUnderfoot(ServerLevel sl, LivingEntity entity) {
        if (!entity.onGround() && !entity.isInWater()) {
            return;
        }
        if (entity instanceof Player p && !p.mayBuild()) {
            return;
        }
        BlockPos base = entity.blockPosition();
        BlockState frosted = Blocks.FROSTED_ICE.defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-2, -1, -2), base.offset(2, -1, 2))) {
            if (entity instanceof Player pl && !sl.mayInteract(pl, p)) {
                continue;
            }
            BlockState st = sl.getBlockState(p);
            if (st.is(Blocks.WATER) && st.getFluidState().isSource() && sl.getBlockState(p.above()).isAir()
                    && frosted.canSurvive(sl, p)) {
                sl.setBlockAndUpdate(p, frosted);
                sl.scheduleTick(p, Blocks.FROSTED_ICE, 60 + sl.random.nextInt(40));
            }
        }
    }

    private static void smeltGroundItemsForMob(ServerLevel sl, LivingEntity entity) {
        for (ItemEntity ie : sl.getEntitiesOfClass(ItemEntity.class, entity.getBoundingBox().inflate(2.5), e -> e.isAlive())) {
            ItemStack st = ie.getItem();
            if (st.isEmpty() || st.isDamageableItem() || st.isEnchanted()
                    || st.getItem() instanceof ArmorItem || st.getItem() instanceof TieredItem) {
                continue;
            }
            Optional<SmeltingRecipe> match = sl.getRecipeManager()
                    .getRecipeFor(RecipeType.SMELTING, new SimpleContainer(st.copyWithCount(1)), sl);
            if (match.isPresent()) {
                ItemStack res = match.get().assemble(new SimpleContainer(st.copyWithCount(1)), sl.registryAccess());
                if (!res.isEmpty()) {
                    st.shrink(1);
                    if (st.isEmpty()) {
                        ie.discard();
                    } else {
                        ie.setItem(st);
                    }
                    sl.addFreshEntity(new ItemEntity(sl, entity.getX(), entity.getY() + 0.5, entity.getZ(), res));
                    sl.sendParticles(ParticleTypes.FLAME, entity.getX(), entity.getY() + 0.7, entity.getZ(), 6, 0.25, 0.3, 0.25, 0.02);
                    sl.playSound(null, entity.blockPosition(), SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.NEUTRAL, 0.7f, 1.1f);
                    return;
                }
            }
        }
    }

    private static void smeltOneInventoryItem(ServerLevel sl, ServerPlayer sp) {
        for (int i = 0; i < 36; i++) {
            ItemStack st = sp.getInventory().getItem(i);
            if (st.isEmpty() || st.isDamageableItem() || st.isEnchanted()
                    || st.getItem() instanceof ArmorItem || st.getItem() instanceof TieredItem) {
                continue;
            }
            Optional<SmeltingRecipe> match = sl.getRecipeManager()
                    .getRecipeFor(RecipeType.SMELTING, new SimpleContainer(st.copyWithCount(1)), sl);
            if (match.isPresent()) {
                ItemStack res = match.get().assemble(new SimpleContainer(st.copyWithCount(1)), sl.registryAccess());
                if (!res.isEmpty()) {
                    st.shrink(1);
                    if (!sp.getInventory().add(res) && !res.isEmpty()) {
                        sl.addFreshEntity(new ItemEntity(sl, sp.getX(), sp.getY() + 0.5, sp.getZ(), res));
                    }
                    sl.sendParticles(ParticleTypes.FLAME, sp.getX(), sp.getY() + 1.0, sp.getZ(), 6, 0.25, 0.3, 0.25, 0.02);
                    sl.playSound(null, sp.blockPosition(), SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.PLAYERS, 0.7f, 1.1f);
                    return;
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEntityDeathCleanup(LivingDeathEvent event) {
        if (!event.isCanceled() && event.getEntity().level() instanceof ServerLevel sl) {
            LivingEntity dead = event.getEntity();
            if (!(dead instanceof Player)) {
                SimpleContainer cont = SHARED_PORTABLE_CHESTS.remove(dead.getUUID());
                if (cont != null) {
                    net.minecraft.world.Containers.dropContents(sl, dead.blockPosition(), cont);
                    cont.clearContent();
                    SeveredCapabilityProvider.get(dead).ifPresent(cap -> cap.setBorrowedContainerTag(new CompoundTag()));
                } else {
                    SeveredCapabilityProvider.get(dead).ifPresent(cap -> {
                        CompoundTag saved = cap.getBorrowedContainerTag();
                        if (saved.contains("Items", Tag.TAG_LIST)) {
                            SimpleContainer sc = new SimpleContainer(27);
                            sc.fromTag(saved.getList("Items", Tag.TAG_COMPOUND));
                            net.minecraft.world.Containers.dropContents(sl, dead.blockPosition(), sc);
                            sc.clearContent();
                            cap.setBorrowedContainerTag(new CompoundTag());
                        }
                    });
                }
            } else {
                SHARED_PORTABLE_CHESTS.remove(dead.getUUID());
            }
            BlockMechanicManager.updateEntityDynamicLight(sl, dead, 0);
            BlockMechanicManager.updateEntityDynamicRedstone(sl, dead, false);
            LAST_MINE_TICK.remove(dead);
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveCleanup(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof LivingEntity liv && event.getLevel() instanceof ServerLevel sl) {
            BlockMechanicManager.updateEntityDynamicLight(sl, liv, 0);
            BlockMechanicManager.updateEntityDynamicRedstone(sl, liv, false);
            LAST_MINE_TICK.remove(liv);
            SHARED_PORTABLE_CHESTS.remove(liv.getUUID());
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        MINE_PULSE_LAST_TICK.remove(event.getEntity().getUUID());
        LAST_MINE_TICK.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        MINE_PULSE_LAST_TICK.clear();
        LAST_MINE_TICK.clear();
        SHARED_PORTABLE_CHESTS.clear();
    }
}
