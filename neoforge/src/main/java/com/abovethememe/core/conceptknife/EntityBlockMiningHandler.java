package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.KindnessSwordItem;
import com.abovethememe.item.MinedEntityBlockItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SeverSyncPacket;
import com.abovethememe.util.EntityUtils;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.core.dispenser.DispenseItemBehavior;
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
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BeetrootBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.FrostedIceBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.DropperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Real Block Embodiment & Entity-Mining Engine:
 * - Entities with pasted block hardness can be genuinely mined with tools and drop a 3D Block shaped like themselves!
 * - Plants ("plant_growth"): Sunlight photosynthesis + Bone Meal blooming into real crops.
 * - Food Blocks ("edible_block"): Other players or self can bite a piece off for hunger & saturation.
 * - Redstone / Light / FE Generator / Furnace / Hopper / Crafting / TNT run authentic world mechanics.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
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
            Block b = rl != null ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(rl).orElse(null) : null;
            if (b != null && b != Blocks.AIR) {
                return b.defaultBlockState();
            }
        }
        return Blocks.STONE.defaultBlockState();
    }

    public static ItemStack resolveCropDrop(@Nullable String blockId) {
        var srv = ServerLifecycleHooks.getCurrentServer();
        return resolveCropDrop(srv != null ? srv.overworld() : null, blockId);
    }

    public static ItemStack resolveCropDrop(@Nullable ServerLevel sl, @Nullable String blockId) {
        ResourceLocation rl = (blockId != null && !blockId.isEmpty()) ? ResourceLocation.tryParse(blockId) : null;
        Block b = rl != null ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(rl).orElse(null) : null;
        if (b == null || b == Blocks.AIR) {
            return ItemStack.EMPTY;
        }
        BlockState mature = b.defaultBlockState();
        if (b instanceof CropBlock crop) {
            mature = crop.getStateForAge(crop.getMaxAge());
        } else if (b instanceof NetherWartBlock && mature.hasProperty(NetherWartBlock.AGE)) {
            mature = mature.setValue(NetherWartBlock.AGE, NetherWartBlock.MAX_AGE);
        } else if (b instanceof CocoaBlock && mature.hasProperty(CocoaBlock.AGE)) {
            mature = mature.setValue(CocoaBlock.AGE, CocoaBlock.MAX_AGE);
        } else if (b instanceof SweetBerryBushBlock && mature.hasProperty(SweetBerryBushBlock.AGE)) {
            mature = mature.setValue(SweetBerryBushBlock.AGE, SweetBerryBushBlock.MAX_AGE);
        }
        if (sl != null && sl.getServer() != null) {
            ResourceLocation lootId = b.getLootTable().location();
            if (lootId != null) {
                LootTable table = sl.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,lootId));
                LootParams params = new LootParams.Builder(sl)
                        .withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                        .withParameter(LootContextParams.BLOCK_STATE, mature)
                        .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                        .create(LootContextParamSets.BLOCK);
                List<ItemStack> drops = table.getRandomItems(params);
                ItemStack first = ItemStack.EMPTY;
                for (ItemStack drop : drops) {
                    if (drop.isEmpty()) {
                        continue;
                    }
                    if (first.isEmpty()) {
                        first = drop;
                    }
                    if (!drop.is(Items.WHEAT_SEEDS) && !drop.is(Items.BEETROOT_SEEDS)) {
                        return drop;
                    }
                }
                if (!first.isEmpty()) {
                    return first;
                }
            }
        }
        return b.asItem() != Items.AIR ? new ItemStack(b.asItem()) : ItemStack.EMPTY;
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
    public static void onMobAttackHardnessEntity(LivingIncomingDamageEvent event) {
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
    public static void onLivingHurtHardness(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(victim).orElse(null);
        if (cap!=null && cap.getBorrowedBioPassives().contains(MiningException.IMMUNE)
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && event.getSource().getDirectEntity() instanceof Player attacker
                && !ConceptKnifeDispatcher.isUsingConceptKnife(attacker)) {
            var tool=attacker.getMainHandItem();
            if (tool.is(net.minecraft.tags.ItemTags.PICKAXES) || tool.is(net.minecraft.tags.ItemTags.SHOVELS)) {
                event.setCanceled(true);
                return;
            }
        }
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
                ConceptSight.tell(miner, Component.literal("⛏ 目标具备基岩不可破坏硬度！").withStyle(ChatFormatting.DARK_GRAY), true);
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

    private static boolean canAct(ServerPlayer miner) {
        return miner != null && miner.isAlive() && !miner.isSpectator() && !WorldConceptHandler.isActionFrozen(miner);
    }

    public static boolean allowMinePulsePacket(ServerPlayer miner) {
        if (!canAct(miner)) {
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
        if (!canAct(miner)) {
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
        if (!target.isAlive() || target.isRemoved() || (miner != null && !canAct(miner))) {
            return false;
        }
        if (target instanceof Player tp && PlayerBlockCaptivityManager.isPlayerCaptive(tp)) {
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
        if (cap.getBorrowedBioPassives().contains(MiningException.IMMUNE)) return false;
        float hardness = cap.getBorrowedBlockHardness();
        BlockState mimic = resolveMimicState(cap.getBorrowedBlockId());
        if (hardness < 0.0f) {
            level.playSound(null, target.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5f, 1.9f);
            level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                    6, 0.3, 0.3, 0.3, 0.05);
            if (miner != null) {
                ConceptSight.tell(miner, Component.literal("⛏ 基岩级硬度，常规工具无法挖掘！").withStyle(ChatFormatting.DARK_GRAY), true);
            }
            return false;
        }

        float speed = Math.max(1.0f, tool.getDestroySpeed(mimic));
        int eff = EnchantmentHelper.getItemEnchantmentLevel(com.abovethememe.port.Port.enchantments().getHolderOrThrow(Enchantments.EFFICIENCY), tool);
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
            ConceptSight.tell(miner, progressMsg, true);
        }
        if (target instanceof ServerPlayer sp && sp != miner) {
            ConceptSight.tell(sp, progressMsg, true);
        }

        if (next >= 1.0f) {
            completeEntityMining(level, target, miner);
            return true;
        }
        return false;
    }

    public static void completeEntityMining(ServerLevel level, LivingEntity target, @Nullable ServerPlayer miner) {
        if (target instanceof Player tp && PlayerBlockCaptivityManager.isPlayerCaptive(tp)) {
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
            CompoundTag bet = StackData.getOrCreateTagElement(droppedBlock, "BlockEntityTag");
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
                ConceptSight.tell(miner, Component.literal("⛏ 成功将「" + target.getDisplayName().getString() + "」完整挖成了 3D 实体方块！")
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
        Player player = event.getEntity();
        LivingEntity target = EntityUtils.unwrapLiving(event.getTarget());
        if (!player.level().isClientSide && event.getHand() == InteractionHand.MAIN_HAND
                && target != null && target.isAlive()
                && player.getMainHandItem().getItem() instanceof com.abovethememe.item.JsonTraitPaperItem) {
            capturePendingPaperMetadata(target, player.getMainHandItem(), player.level().getGameTime());
        }
        tryHandleEntityBlockInteract(event, target);
    }

    static boolean tryHandleEntityBlockInteract(PlayerInteractEvent event, @javax.annotation.Nullable LivingEntity target) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND || ConceptKnifeDispatcher.isUsingConceptKnife(player)) {
            return false;
        }
        if (target == null || !target.isAlive()) {
            return false;
        }
        ItemStack held = player.getMainHandItem();
        if (player.level().isClientSide) {
            if (held.is(Items.BONE_MEAL) && hasBlockSpecial(target, "plant_growth")) {
                ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
                com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
                return true;
            }
            if (held.isEmpty() && (hasBlockSpecial(target, "edible_block")
                    || hasBlockSpecial(target, "chest") || hasBlockSpecial(target, "hopper")
                    || hasBlockSpecial(target, "ender_chest") || hasBlockSpecial(target, "crafting_table")
                    || hasBlockSpecial(target, "anvil") || hasBlockSpecial(target, "stonecutter")
                    || hasBlockSpecial(target, "enchanting_table") || hasBlockSpecial(target, "grindstone")
                    || hasBlockSpecial(target, "loom")
                    || SeveredCapabilityProvider.get(target).map(c -> c.getBorrowedActiveSkills().stream().anyMatch(s -> s.startsWith("open_grafted_ui|"))).orElse(false))) {
                ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
                com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
                return true;
            }
            return false;
        }
        if (!(player instanceof ServerPlayer sp)) {
            return false;
        }
        ServerLevel sl = sp.serverLevel();

        // A. Bone Meal on a plant-trait entity -> instant growth & crop harvest!
        if (held.is(Items.BONE_MEAL) && hasBlockSpecial(target, "plant_growth")) {
            triggerBoneMealGrowth(sl, target, sp, held);
            ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
            com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
            return true;
        }

        // B. Empty-hand right-click on an edible-block entity -> take a bite!
        if (held.isEmpty() && hasBlockSpecial(target, "edible_block")) {
            triggerEdibleBite(sl, sp, target);
            ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
            com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
            return true;
        }

        // C. Open portable chest / ender chest / crafting / anvil / enchanting / stonecutter / grindstone / loom on entity
        if (held.isEmpty()) {
            if (hasBlockSpecial(target, "chest") || hasBlockSpecial(target, "hopper")) {
                openPortableChestMenu(sp, target);
                ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
                com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
                return true;
            }
            if (hasBlockSpecial(target, "ender_chest")) {
                openPortableEnderChestMenu(sp);
                ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
                com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
                return true;
            }
            if (hasBlockSpecial(target, "crafting_table")) {
                openPortableCraftingMenu(sp);
                ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
                com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
                return true;
            }
            if (hasBlockSpecial(target, "anvil")) {
                openPortableAnvilMenu(sp);
                ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
                com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
                return true;
            }
            if (hasBlockSpecial(target, "stonecutter")) {
                openPortableStonecutterMenu(sp);
                ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
                com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
                return true;
            }
            if (hasBlockSpecial(target, "enchanting_table")) {
                openPortableEnchantingMenu(sp);
                ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
                com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
                return true;
            }
            if (hasBlockSpecial(target, "grindstone")) {
                openPortableGrindstoneMenu(sp);
                ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
                com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
                return true;
            }
            if (hasBlockSpecial(target, "loom")) {
                openPortableLoomMenu(sp);
                ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
                com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
                return true;
            }
            if (target.getPersistentData().contains(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI, net.minecraft.nbt.Tag.TAG_COMPOUND)
                    && PlayerUniversalTraitHandler.openEntityGraftedUi(sl, sp, target)) {
                ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
                com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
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
        if (held.getItem() instanceof com.abovethememe.item.JsonTraitPaperItem) {
            capturePendingPaperMetadata(sp, held, sp.serverLevel().getGameTime());
        }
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
        String blockId = resolveBlockSpecialSourceId(target, cap, "plant_growth");
        if (blockId.isEmpty()) {
            blockId = "minecraft:wheat";
        }
        ItemStack crop = resolveCropDrop(sl, blockId);
        if (crop.isEmpty()) {
            crop = new ItemStack(Items.WHEAT);
        }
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
        ConceptSight.tell(applier, Component.literal("🌱 骨粉催熟「" + target.getDisplayName().getString()
                + "」结出了 " + crop.getHoverName().getString() + " x" + count + "！").withStyle(ChatFormatting.GREEN), true);
    }

    private static final String TAG_EDIBLE_BITES_LEFT = "abovethememe:edible_bites_left";
    private static final String TAG_PORTABLE_BED_CD = "abovethememe:portable_bed_cd";
    private static final String TAG_BEACON_LEVELS = "abovethememe:beacon_levels";
    private static final String TAG_BEACON_PRIMARY = "abovethememe:beacon_primary";
    private static final String TAG_BEACON_SECONDARY = "abovethememe:beacon_secondary";
    private static final String TAG_PENDING_BEACON_TICK = "abovethememe:pending_beacon_tick";
    private static final String TAG_PENDING_BEACON_LEVELS = "abovethememe:pending_beacon_levels";
    private static final String TAG_PENDING_BEACON_PRIMARY = "abovethememe:pending_beacon_primary";
    private static final String TAG_PENDING_BEACON_SECONDARY = "abovethememe:pending_beacon_secondary";
    private static final java.lang.reflect.Method DISPENSER_GET_METHOD = resolveDispenserGetMethod();

    private static void capturePendingPaperMetadata(LivingEntity target, ItemStack paper, long gameTime) {
        CompoundTag tag = StackData.getTag(paper);
        if (tag == null) {
            return;
        }
        int traitBit = tag.getInt(com.abovethememe.item.JsonTraitPaperItem.TAG_TRAIT_BIT);
        if (traitBit != ISeveredCapability.TRAIT_BLOCK_SPECIAL) {
            return;
        }
        String keyId = tag.getString(com.abovethememe.item.JsonTraitPaperItem.TAG_KEY_ID);
        if ("beacon".equals(keyId)) {
            CompoundTag pData = target.getPersistentData();
            pData.putLong(TAG_PENDING_BEACON_TICK, gameTime + 2L);
            pData.putInt(TAG_PENDING_BEACON_LEVELS, Math.max(0, tag.getInt("beacon_levels")));
            pData.putInt(TAG_PENDING_BEACON_PRIMARY, tag.contains("beacon_primary", Tag.TAG_INT) ? tag.getInt("beacon_primary") : -1);
            pData.putInt(TAG_PENDING_BEACON_SECONDARY, tag.contains("beacon_secondary", Tag.TAG_INT) ? tag.getInt("beacon_secondary") : -1);
        }
    }

    private static java.lang.reflect.Method resolveDispenserGetMethod() {
        for (String name : new String[]{"m_7216_", "getDispenseMethod"}) {
            try {
                java.lang.reflect.Method m = DispenserBlock.class.getDeclaredMethod(name, ItemStack.class);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    private static DispenseItemBehavior resolveDispenseBehavior(DispenserBlock block, ItemStack stack) {
        if (DISPENSER_GET_METHOD != null) {
            try {
                Object res = DISPENSER_GET_METHOD.invoke(block, stack);
                if (res instanceof DispenseItemBehavior behavior) {
                    return behavior;
                }
            } catch (Throwable ignored) {
            }
        }
        return new DefaultDispenseItemBehavior();
    }

    public static void triggerEdibleBite(ServerLevel sl, ServerPlayer eater, LivingEntity foodEntity) {
        if (!eater.canEat(false)) {
            ConceptSight.tell(eater, Component.literal("🍰 当前饱食度已满，暂时吃不下！")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(foodEntity).orElse(null);
        String srcBlock = resolveBlockSpecialSourceId(foodEntity, cap, "edible_block");
        String low = srcBlock.toLowerCase(Locale.ROOT);
        ItemStack particleItem = low.contains("cake") || srcBlock.isEmpty()
                ? new ItemStack(Items.CAKE)
                : resolveCropDrop(sl, srcBlock);
        if (particleItem.isEmpty()) {
            particleItem = new ItemStack(Items.CAKE);
        }

        int maxBites = 4;
        int nutrition = 2;
        float sat = 0.1f;
        if (low.contains("cake") || srcBlock.isEmpty()) {
            maxBites = 7;
            nutrition = 2;
            sat = 0.1f;
        } else if (low.contains("sweet_berry")) {
            maxBites = 4;
            nutrition = 2;
            sat = 0.1f;
        } else if (low.contains("melon")) {
            maxBites = 9;
            nutrition = 2;
            sat = 0.3f;
        } else if (low.contains("hay")) {
            maxBites = 9;
            nutrition = 1;
            sat = 0.2f;
        } else if (StackData.isEdible(particleItem) && particleItem.getFoodProperties(eater) != null) {
            var fp = particleItem.getFoodProperties(eater);
            nutrition = Math.max(1, fp.nutrition());
            sat = Math.max(0.05f, com.abovethememe.port.Port.saturationModifier(fp));
        }

        Block srcBlockObj = null;
        if (!srcBlock.isEmpty()) {
            ResourceLocation srcRl = ResourceLocation.tryParse(srcBlock);
            if (srcRl != null) {
                srcBlockObj = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(srcRl).orElse(null);
            }
        }
        String foodLabel = (srcBlockObj != null && srcBlockObj != Blocks.AIR)
                ? srcBlockObj.getName().getString()
                : (low.contains("cake") || srcBlock.isEmpty() ? "蛋糕切片" : particleItem.getHoverName().getString());

        CompoundTag pData = foodEntity.getPersistentData();
        int bitesLeft = pData.contains(TAG_EDIBLE_BITES_LEFT, Tag.TAG_INT)
                ? pData.getInt(TAG_EDIBLE_BITES_LEFT)
                : maxBites;
        if (bitesLeft <= 0) {
            bitesLeft = maxBites;
        }

        bitesLeft--;
        eater.getFoodData().eat(nutrition, sat);
        eater.awardStat(Stats.EAT_CAKE_SLICE);
        sl.gameEvent(eater, GameEvent.EAT, foodEntity.blockPosition());
        if (eater != foodEntity) {
            foodEntity.hurt(sl.damageSources().generic(), 1.0f);
        }
        sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, particleItem),
                foodEntity.getX(), foodEntity.getY() + foodEntity.getBbHeight() * 0.6, foodEntity.getZ(),
                10, 0.25, 0.25, 0.25, 0.06);
        sl.playSound(null, foodEntity.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 1.0f, 1.0f);

        if (bitesLeft > 0) {
            pData.putInt(TAG_EDIBLE_BITES_LEFT, bitesLeft);
        } else {
            pData.remove(TAG_EDIBLE_BITES_LEFT);
            if (cap != null && cap.hasBorrowedBlockSpecial("edible_block")) {
                cap.removeBorrowedBlockSpecial("edible_block");
                for (String s : List.copyOf(cap.getBorrowedActiveSkills())) {
                    if (s.startsWith("eat_self_bite|")) {
                        cap.removeBorrowedActiveSkill(s);
                    }
                }
                if (cap.getBorrowedBlockSpecials().isEmpty()) {
                    cap.removeBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL);
                }
                SeveredCapabilityProvider.syncToPersistentData(foodEntity, cap);
                ConceptKnifeDispatcher.syncSever(foodEntity);
            } else {
                for (EquipmentSlot slot : EquipmentSlot.values()) {
                    ItemStack slotStack = foodEntity.getItemBySlot(slot);
                    if (!slotStack.isEmpty() && ConceptItemGrafting.hasGraftedBlockSpecial(slotStack, "edible_block")) {
                        if (slotStack.isDamageableItem()) {
                            slotStack.hurtAndBreak(Math.max(1, slotStack.getMaxDamage() / 4), foodEntity, slot);
                        } else {
                            slotStack.shrink(1);
                        }
                        break;
                    }
                }
            }
        }

        String msg = eater == foodEntity
                ? "🍰 吃下 1 份「" + foodLabel + "」（+" + nutrition + " 饱食度，剩余 " + bitesLeft + " 份）"
                : "🍰 咬了一口「" + foodEntity.getDisplayName().getString() + "」的" + foodLabel + "（+" + nutrition + " 饱食度，剩余 " + bitesLeft + " 份）";
        ConceptSight.tell(eater, Component.literal(msg).withStyle(ChatFormatting.GOLD), true);
    }

    private static SimpleContainer getOrCreatePortableChest(LivingEntity host, ISeveredCapability cap) {
        return SHARED_PORTABLE_CHESTS.computeIfAbsent(host.getUUID(), id -> {
            SimpleContainer c = new SimpleContainer(27);
            CompoundTag saved = cap.getBorrowedContainerTag();
            if (saved.contains("Items", Tag.TAG_LIST)) {
                c.fromTag(saved.getList("Items", Tag.TAG_COMPOUND),com.abovethememe.port.Port.registries());
            }
            c.addListener(changed -> {
                CompoundTag out = new CompoundTag();
                out.put("Items", c.createTag(com.abovethememe.port.Port.registries()));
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
                ConceptSight.canSee(viewer)
                        ? Component.literal(host == viewer ? "随身方块箱子 (27格)" : host.getDisplayName().getString() + " 的体内箱子")
                        : Component.translatable("container.chest")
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
            if (!sp.isShiftKeyDown()) {
                ConceptSight.tell(sp, Component.literal("🛏 非自然维度无法设置重生点（潜行按 G 将在当前位置触发原版「刻意的游戏设计」爆炸！）")
                        .withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
            BlockPos pos = sp.blockPosition();
            if (!sp.mayBuild() || !sl.mayInteract(sp, pos)) {
                return false;
            }
            long now = sl.getGameTime();
            long cdEnd = sp.getPersistentData().getLong(TAG_PORTABLE_BED_CD);
            if (!sp.isCreative() && now < cdEnd) {
                long sec = Math.max(1L, (cdEnd - now + 19L) / 20L);
                ConceptSight.tell(sp, Component.literal("🛏 便携床爆炸冷却中（剩余 " + sec + "s）")
                        .withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
            if (!sp.isCreative()) {
                sp.getPersistentData().putLong(TAG_PORTABLE_BED_CD, now + 200L);
            }
            Vec3 center = Vec3.atCenterOf(pos);
            sl.explode(null, sl.damageSources().badRespawnPointExplosion(center), null,
                    center.x, center.y, center.z, 5.0F, true, Level.ExplosionInteraction.BLOCK);
            return true;
        }
        sp.setRespawnPosition(sl.dimension(), sp.blockPosition(), sp.getYRot(), true, true);
        sl.playSound(null, sp.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    public static boolean firePortableDispenser(ServerLevel sl, ServerPlayer sp) {
        ISeveredCapability cap = SeveredCapabilityProvider.get(sp).orElse(null);
        String srcBlock = resolveBlockSpecialSourceId(sp, cap, "dispenser");
        boolean isDropper = srcBlock.toLowerCase(Locale.ROOT).contains("dropper");
        DispenserBlock dispenserBlock = (DispenserBlock) (isDropper ? Blocks.DROPPER : Blocks.DISPENSER);

        int chosenSlot = -1;
        boolean useOffhand = false;
        ItemStack offhand = sp.getOffhandItem();
        int selectedSlot = sp.getInventory().selected;

        if (!isDropper) {
            if (!offhand.isEmpty() && !(offhand.getItem() instanceof KindnessSwordItem)
                    && resolveDispenseBehavior(dispenserBlock, offhand).getClass() != DefaultDispenseItemBehavior.class) {
                useOffhand = true;
            } else {
                for (int i = 9; i < sp.getInventory().items.size(); i++) {
                    ItemStack st = sp.getInventory().items.get(i);
                    if (!st.isEmpty() && !(st.getItem() instanceof KindnessSwordItem)
                            && resolveDispenseBehavior(dispenserBlock, st).getClass() != DefaultDispenseItemBehavior.class) {
                        chosenSlot = i;
                        break;
                    }
                }
                if (chosenSlot < 0) {
                    for (int i = 0; i < 9; i++) {
                        if (i == selectedSlot) {
                            continue;
                        }
                        ItemStack st = sp.getInventory().items.get(i);
                        if (!st.isEmpty() && !(st.getItem() instanceof KindnessSwordItem)
                                && resolveDispenseBehavior(dispenserBlock, st).getClass() != DefaultDispenseItemBehavior.class) {
                            chosenSlot = i;
                            break;
                        }
                    }
                }
            }
        }
        if (!useOffhand && chosenSlot < 0) {
            if (!offhand.isEmpty() && !(offhand.getItem() instanceof KindnessSwordItem)) {
                useOffhand = true;
            } else {
                for (int i = 9; i < sp.getInventory().items.size(); i++) {
                    ItemStack st = sp.getInventory().items.get(i);
                    if (!st.isEmpty() && !(st.getItem() instanceof KindnessSwordItem)) {
                        chosenSlot = i;
                        break;
                    }
                }
            }
        }
        if (!useOffhand && chosenSlot < 0) {
            ConceptSight.tell(sp, Component.literal(isDropper
                            ? "📦 副手或背包内没有可投掷的物品！"
                            : "🏹 副手或背包内没有可发射的物品！")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }

        BlockPos origin = BlockPos.containing(sp.getEyePosition());
        Direction facing = Direction.orderedByNearest(sp)[0];
        if (!sp.mayBuild() || !sl.mayInteract(sp, origin.relative(facing))) {
            return false;
        }
        BlockState virtualState = dispenserBlock.defaultBlockState().setValue(DispenserBlock.FACING, facing);
        DispenserBlockEntity virtualEntity = isDropper
                ? new DropperBlockEntity(origin, virtualState)
                : new DispenserBlockEntity(origin, virtualState);
        virtualEntity.setLevel(sl);

        BlockSource source = new BlockSource(sl,origin,virtualState,virtualEntity);

        ItemStack original = useOffhand ? sp.getOffhandItem() : sp.getInventory().items.get(chosenSlot);
        ItemStack working = sp.isCreative() ? original.copyWithCount(1) : original.copy();
        DispenseItemBehavior behavior = resolveDispenseBehavior(dispenserBlock, working);
        final ItemStack remaining;
        try {
            remaining = behavior.dispense(source, working);
        } catch (Throwable t) {
            AboveTheMemeMod.LOGGER.warn("Portable dispenser failed for item {}", working.getItem(), t);
            return false;
        }

        if (!sp.isCreative()) {
            if (useOffhand) {
                sp.setItemInHand(InteractionHand.OFF_HAND, remaining);
            } else {
                sp.getInventory().setItem(chosenSlot, remaining);
            }
            for (int k = 0; k < virtualEntity.getContainerSize(); k++) {
                ItemStack extra = virtualEntity.getItem(k);
                if (!extra.isEmpty()) {
                    virtualEntity.setItem(k, ItemStack.EMPTY);
                    if (!sp.getInventory().add(extra)) {
                        sp.drop(extra, false);
                    }
                }
            }
        }
        sl.gameEvent(sp, GameEvent.BLOCK_ACTIVATE, origin);
        return true;
    }

    public static boolean playPortableNoteBlock(ServerLevel sl, ServerPlayer sp) {
        int note = Mth.clamp(Math.round((90.0f - sp.getXRot()) / 180.0f * 24.0f), 0, 24);
        BlockState below = sl.getBlockState(sp.blockPosition().below());
        NoteBlockInstrument instrument = below.instrument();
        float pitch = instrument.isTunable() ? NoteBlock.getPitchFromNote(note) : 1.0F;
        sl.playSeededSound(null, sp.getX(), sp.getY(), sp.getZ(),
                instrument.getSoundEvent(), SoundSource.RECORDS, 3.0F, pitch, sl.random.nextLong());
        sl.sendParticles(ParticleTypes.NOTE, sp.getX(), sp.getY() + sp.getBbHeight() + 0.2, sp.getZ(),
                1, 0.0, 0.0, 0.0, note / 24.0);
        sl.gameEvent(sp, GameEvent.NOTE_BLOCK_PLAY, sp.blockPosition());
        return true;
    }

    public static boolean ringPortableBell(ServerLevel sl, ServerPlayer sp) {
        BlockPos pos = sp.blockPosition();
        sl.playSound(null, pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, 1.0F);
        sl.gameEvent(sp, GameEvent.BLOCK_CHANGE, pos);

        long gameTime = sl.getGameTime();
        for (Villager villager : sl.getEntitiesOfClass(Villager.class, sp.getBoundingBox().inflate(32.0), LivingEntity::isAlive)) {
            if (pos.closerToCenterThan(villager.position(), 32.0)) {
                villager.getBrain().setMemory(MemoryModuleType.HEARD_BELL_TIME, gameTime);
            }
        }

        List<LivingEntity> candidates = sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(48.0),
                m -> m != sp && m.isAlive() && (m instanceof Raider || m.getType().is(EntityTypeTags.RAIDERS)));
        boolean anyWithinResonance = false;
        for (LivingEntity raider : candidates) {
            if (pos.closerToCenterThan(raider.position(), 32.0)) {
                anyWithinResonance = true;
                break;
            }
        }

        int highlighted = 0;
        if (anyWithinResonance) {
            sl.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 1.0F, 1.0F);
            for (LivingEntity raider : candidates) {
                if (pos.closerToCenterThan(raider.position(), 48.0)) {
                    raider.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, true, false));
                    highlighted++;
                }
            }
        }

        ConceptSight.tell(sp, Component.literal(highlighted > 0
                        ? "🔔 钟声共鸣：高亮了 48 格内 " + highlighted + " 名袭击者！"
                        : "🔔 钟声清脆地敲响了。")
                .withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    public static boolean usePortablePortal(ServerLevel sl, ServerPlayer sp) {
        ISeveredCapability cap = SeveredCapabilityProvider.get(sp).orElse(null);
        String srcBlock = resolveBlockSpecialSourceId(sp, cap, "portal");
        String low = srcBlock.toLowerCase(Locale.ROOT);
        boolean isEndPortal = low.contains("end_portal") || low.contains("end_gateway");

        if (isEndPortal) {
            ResourceKey<Level> targetDim = sl.dimension() == Level.END ? Level.OVERWORLD : Level.END;
            ServerLevel destLevel = sl.getServer().getLevel(targetDim);
            if (destLevel == null) {
                return false;
            }
            var travel = ((net.minecraft.world.level.block.EndPortalBlock)net.minecraft.world.level.block.Blocks.END_PORTAL)
                    .getPortalDestination(sl,sp,sp.blockPosition());
            if (travel == null || sp.changeDimension(travel) == null) return false;
            sp.level().playSound(null, sp.blockPosition(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.8f, 1.0f);
            return true;
        }

        ResourceKey<Level> targetDim = sl.dimension() == Level.NETHER ? Level.OVERWORLD : Level.NETHER;
        ServerLevel destLevel = sl.getServer().getLevel(targetDim);
        if (destLevel == null) {
            return false;
        }
        var travel = ((net.minecraft.world.level.block.NetherPortalBlock)net.minecraft.world.level.block.Blocks.NETHER_PORTAL)
                .getPortalDestination(sl,sp,sp.blockPosition());
        if (travel == null || sp.changeDimension(travel) == null) return false;
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.8f, 1.0f);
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
        boolean hasSlimeBounce = hasBlockSpecial(entity, "slime")
                || NativeMobMechanicEngine.hasBioPassiveOrGrafted(entity, NativeMobMechanicEngine.BIO_SLIME_BOUNCE);
        if (hasSlimeBounce) {
            event.setCanceled(true);
            event.setDamageMultiplier(0.0f);
            if (dist > 1.2f && !entity.isShiftKeyDown()) {
                double bounceY = Math.min(1.55, Math.max(0.48, Math.sqrt(dist) * 0.34));
                Vec3 v = entity.getDeltaMovement();
                entity.setDeltaMovement(v.x, bounceY, v.z);
                entity.hurtMarked = true;
                entity.fallDistance = 0.0f;
                sl.playSound(null, entity.blockPosition(), SoundEvents.SLIME_BLOCK_FALL, SoundSource.BLOCKS, 1.0f, 1.0f);
                sl.sendParticles(ParticleTypes.ITEM_SLIME, entity.getX(), entity.getY() + 0.1, entity.getZ(), 14, 0.35, 0.08, 0.35, 0.05);
            }
        }
    }

    // =========================================================================
    // 3. CONTINUOUS WORLD TICK: LIGHT, REDSTONE, FE POWER GEN, PHOTOSYNTHESIS, FURNACE, HOPPER, TNT
    // =========================================================================

    @SubscribeEvent
    public static void onLivingTickWorldEmbodiment(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity entity = Port.living(event);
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

        CompoundTag pData = entity.getPersistentData();
        long gameTime = sl.getGameTime();
        if (cap != null && pData.contains(TAG_PENDING_BEACON_TICK, Tag.TAG_LONG)) {
            long exp = pData.getLong(TAG_PENDING_BEACON_TICK);
            if (gameTime <= exp && cap.hasBorrowedBlockSpecial("beacon")) {
                pData.putInt(TAG_BEACON_LEVELS, pData.getInt(TAG_PENDING_BEACON_LEVELS));
                pData.putInt(TAG_BEACON_PRIMARY, pData.getInt(TAG_PENDING_BEACON_PRIMARY));
                pData.putInt(TAG_BEACON_SECONDARY, pData.getInt(TAG_PENDING_BEACON_SECONDARY));
                pData.remove(TAG_PENDING_BEACON_TICK);
                pData.remove(TAG_PENDING_BEACON_LEVELS);
                pData.remove(TAG_PENDING_BEACON_PRIMARY);
                pData.remove(TAG_PENDING_BEACON_SECONDARY);
            } else if (gameTime > exp) {
                pData.remove(TAG_PENDING_BEACON_TICK);
                pData.remove(TAG_PENDING_BEACON_LEVELS);
                pData.remove(TAG_PENDING_BEACON_PRIMARY);
                pData.remove(TAG_PENDING_BEACON_SECONDARY);
            }
        }

        // A. FE Energy Generation every tick when borrowedEnergyPerTick > 0
        if (cap != null && cap.getBorrowedEnergyPerTick() > 0) {
            cap.setBorrowedEnergyStored(Math.min(200_000, cap.getBorrowedEnergyStored() + cap.getBorrowedEnergyPerTick()));
        }

        // B. Light & Redstone world projection every 4 ticks
        if ((entity.tickCount + entity.getId()) % 4 == 0) {
            boolean hasLight = ModMechanicSeverHandler.hasActiveTraitOrGrafted(entity, ISeveredCapability.TRAIT_BLOCK_LIGHT);
            int lightLvl = 0;
            if (hasLight) {
                int capLight = cap != null && cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_LIGHT)
                        ? net.minecraft.util.Mth.clamp((int) Math.round(cap.getBorrowedCustomAttributes().getOrDefault("block:light", 15.0)), 1, 15)
                        : 0;
                int graftedLight = ConceptItemGrafting.getGraftedBlockLightLevel(entity);
                lightLvl = Math.max(capLight, graftedLight);
                if (lightLvl <= 0) {
                    lightLvl = 15;
                }
            }
            BlockMechanicManager.updateEntityDynamicLight(sl, entity, lightLvl);

            boolean hasRedstone = hasBlockSpecial(entity, "redstone");
            BlockMechanicManager.updateEntityDynamicRedstone(sl, entity, hasRedstone);
        }

        // C. FE Power Distribution (adjacent machines/cables + player inventory FE items) every 5 ticks
        if ((entity.tickCount + entity.getId()) % 5 == 0
                && ((cap != null && (cap.getBorrowedEnergyStored() > 0 || cap.getBorrowedEnergyPerTick() > 0))
                || hasGraftedEnergyGen(entity))) {
            distributeEnergy(sl, entity, cap);
            if (cap != null && entity instanceof ServerPlayer sp && (sp.tickCount + sp.getId()) % 20 == 0) {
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
                ServerPlayer spEntity = entity instanceof ServerPlayer sp ? sp : null;
                for (LivingEntity other : sl.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(2.0),
                        m -> m != entity && m.isAlive() && !entity.isAlliedTo(m)
                                && (hostileHolder ? !(m instanceof Enemy) && (!(m instanceof Player p) || ConceptKnifeDispatcher.canPlayerConceptAttack(null, p))
                                : (m instanceof Enemy || (m instanceof Player && ConceptKnifeDispatcher.canPlayerConceptAttack(spEntity, m)))))) {
                    Vec3 v = other.getDeltaMovement();
                    other.setDeltaMovement(v.x * 0.25, Math.min(v.y, 0.05) * 0.2, v.z * 0.25);
                    other.hurtMarked = true;
                }
            }
            if (hasBlockSpecial(entity, "honey")) {
                boolean hostileHolder = entity instanceof Enemy;
                ServerPlayer spEntity = entity instanceof ServerPlayer sp ? sp : null;
                for (LivingEntity other : sl.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(2.0),
                        m -> m != entity && m.isAlive() && !entity.isAlliedTo(m)
                                && (hostileHolder ? !(m instanceof Enemy) && (!(m instanceof Player p) || ConceptKnifeDispatcher.canPlayerConceptAttack(null, p))
                                : (m instanceof Enemy || (m instanceof Player && ConceptKnifeDispatcher.canPlayerConceptAttack(spEntity, m)))))) {
                    other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2, true, false));
                    Vec3 v = other.getDeltaMovement();
                    double ny = v.y > 0.05 ? 0.0 : (v.y < -0.13 ? -0.05 : v.y);
                    other.setDeltaMovement(v.x * 0.4, ny, v.z * 0.4);
                    other.hurtMarked = true;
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
                if ((entity.tickCount + entity.getId()) % 480 == 0) {
                    ItemStack fruit = resolveCropDrop(sl, resolveBlockSpecialSourceId(entity, cap, "plant_growth"));
                    if (!fruit.isEmpty()) {
                        sl.addFreshEntity(new ItemEntity(sl, entity.getX(), entity.getY() + 0.5, entity.getZ(), fruit));
                    }
                }
            }

            if (hasBlockSpecial(entity, "beacon")) {
                tickBeaconOrConduitAura(sl, entity, cap);
            }

            if (hasBlockSpecial(entity, "furnace")) {
                RecipeType<? extends AbstractCookingRecipe> recipeType = resolveFurnaceRecipeType(entity, cap);
                if (entity instanceof ServerPlayer sp) {
                    smeltOneInventoryItem(sl, sp, recipeType);
                } else {
                    smeltGroundItemsForMob(sl, entity, recipeType);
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

    private static void tickBeaconOrConduitAura(ServerLevel sl, LivingEntity entity, @Nullable ISeveredCapability cap) {
        String beaconSrc = resolveBlockSpecialSourceId(entity, cap, "beacon");
        boolean isConduit = beaconSrc.toLowerCase(Locale.ROOT).contains("conduit");
        if (isConduit) {
            sl.sendParticles(ParticleTypes.NAUTILUS, entity.getX(), entity.getY() + 2.2, entity.getZ(), 4, 0.1, 1.5, 0.1, 0.01);
            for (Player ally : sl.getEntitiesOfClass(Player.class, entity.getBoundingBox().inflate(16.0), Entity::isAlive)) {
                if (ally.isInWaterOrRain()) {
                    ally.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 100, 0, true, false));
                }
            }
            return;
        }

        CompoundTag pData = entity.getPersistentData();
        int levels = pData.getInt(TAG_BEACON_LEVELS);
        int primaryId = pData.contains(TAG_BEACON_PRIMARY, Tag.TAG_INT) ? pData.getInt(TAG_BEACON_PRIMARY) : -1;
        int secondaryId = pData.contains(TAG_BEACON_SECONDARY, Tag.TAG_INT) ? pData.getInt(TAG_BEACON_SECONDARY) : -1;
        if (levels <= 0) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack st = entity.getItemBySlot(slot);
                if (st.isEmpty() || !StackData.hasTag(st)) {
                    continue;
                }
                ListTag list = ConceptItemGrafting.getGraftedTraitsTag(st);
                for (int i = 0; i < list.size(); i++) {
                    CompoundTag entry = list.getCompound(i);
                    if (!"beacon".equals(entry.getString("keyId")) || !entry.contains("paperTag", Tag.TAG_COMPOUND)) {
                        continue;
                    }
                    CompoundTag pt = entry.getCompound("paperTag");
                    int l = pt.getInt("beacon_levels");
                    if (l > levels) {
                        levels = l;
                        primaryId = pt.contains("beacon_primary", Tag.TAG_INT) ? pt.getInt("beacon_primary") : -1;
                        secondaryId = pt.contains("beacon_secondary", Tag.TAG_INT) ? pt.getInt("beacon_secondary") : -1;
                    }
                }
            }
        }
        MobEffect primary = (levels > 0 && primaryId >= 0) ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.byId(primaryId) : null;
        MobEffect secondary = (levels > 0 && secondaryId >= 0) ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.byId(secondaryId) : null;
        sl.sendParticles(ParticleTypes.END_ROD, entity.getX(), entity.getY() + 2.2, entity.getZ(), 4, 0.1, 1.5, 0.1, 0.01);
        if (levels > 0 && (primary != null || secondary != null)) {
            double range = 10.0 + levels * 10.0;
            int duration = (9 + levels * 2) * 20;
            int primaryAmp = (levels >= 4 && primary != null && primary == secondary) ? 1 : 0;
            AABB box = entity.getBoundingBox().inflate(range);
            if (entity instanceof Enemy) {
                for (Mob allyMob : sl.getEntitiesOfClass(Mob.class, box, m -> m.isAlive() && m instanceof Enemy)) {
                    if (primary != null) {
                        allyMob.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(primary), duration, primaryAmp, true, true));
                    }
                    if (levels >= 4 && secondary != null && secondary != primary) {
                        allyMob.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(secondary), duration, 0, true, true));
                    }
                }
            } else {
                for (Player ally : sl.getEntitiesOfClass(Player.class, box, Entity::isAlive)) {
                    if (primary != null) {
                        ally.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(primary), duration, primaryAmp, true, true));
                    }
                    if (levels >= 4 && secondary != null && secondary != primary) {
                        ally.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(secondary), duration, 0, true, true));
                    }
                }
            }
        } else if (entity instanceof Enemy) {
            for (Mob allyMob : sl.getEntitiesOfClass(Mob.class, entity.getBoundingBox().inflate(16.0),
                    m -> m.isAlive() && m instanceof Enemy)) {
                allyMob.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 100, 0, true, false));
                allyMob.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, true, false));
            }
        } else {
            for (Player ally : sl.getEntitiesOfClass(Player.class, entity.getBoundingBox().inflate(16.0), Entity::isAlive)) {
                ally.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 100, 0, true, false));
                ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, true, false));
            }
        }
    }

    private static boolean hasGraftedEnergyGen(LivingEntity entity) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack st = entity.getItemBySlot(slot);
            if (st.isEmpty() || !StackData.hasTag(st)) {
                continue;
            }
            ListTag list = ConceptItemGrafting.getGraftedTraitsTag(st);
            for (int i = 0; i < list.size(); i++) {
                if ("energy_gen".equals(list.getCompound(i).getString("keyId"))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int transferToAdjacentAndInventory(ServerLevel sl, LivingEntity entity, int budget) {
        if (budget <= 0) {
            return 0;
        }
        int remaining = budget;
        BlockPos center = entity.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            if (remaining <= 0) {
                break;
            }
            BlockEntity be = sl.getBlockEntity(p);
            if (be == null) {
                continue;
            }
            for (Direction dir : Direction.values()) {
                var opt = Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, dir);
                if (opt.isPresent()) {
                    var storage = opt.orElseThrow(IllegalStateException::new);
                    if (storage.canReceive()) {
                        int sent = storage.receiveEnergy(Math.min(remaining, 2000), false);
                        if (sent > 0) {
                            remaining -= sent;
                            break;
                        }
                    }
                }
            }
        }
        if (remaining > 0 && entity instanceof ServerPlayer sp) {
            for (int i = 0; i < sp.getInventory().getContainerSize() && remaining > 0; i++) {
                ItemStack st = sp.getInventory().getItem(i);
                if (st.isEmpty()) {
                    continue;
                }
                var opt = java.util.Optional.ofNullable(st.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.ITEM));
                if (opt.isPresent()) {
                    var storage = opt.orElseThrow(IllegalStateException::new);
                    if (storage.canReceive()) {
                        int sent = storage.receiveEnergy(Math.min(remaining, 1000), false);
                        remaining -= sent;
                    }
                }
            }
        }
        return budget - remaining;
    }

    private static void distributeEnergy(ServerLevel sl, LivingEntity entity, @Nullable ISeveredCapability cap) {
        if (cap != null && cap.getBorrowedEnergyStored() > 0) {
            int stored = cap.getBorrowedEnergyStored();
            int spent = transferToAdjacentAndInventory(sl, entity, stored);
            if (spent > 0) {
                cap.setBorrowedEnergyStored(Math.max(0, stored - spent));
            }
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack st = entity.getItemBySlot(slot);
            if (st.isEmpty() || !StackData.hasTag(st)) {
                continue;
            }
            ListTag list = ConceptItemGrafting.getGraftedTraitsTag(st);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                if (!"energy_gen".equals(entry.getString("keyId"))) {
                    continue;
                }
                int rate = 80;
                if (entry.contains("paperTag", Tag.TAG_COMPOUND)) {
                    CompoundTag pt = entry.getCompound("paperTag");
                    if (pt.contains(com.abovethememe.item.JsonTraitPaperItem.TAG_BLOCK_FE_RATE, Tag.TAG_INT)) {
                        rate = Mth.clamp(pt.getInt(com.abovethememe.item.JsonTraitPaperItem.TAG_BLOCK_FE_RATE), 20, 500);
                    }
                }
                transferToAdjacentAndInventory(sl, entity, rate * 5);
            }
        }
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
                bp.pickupBlock(null,sl, p, bs);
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

    private static String resolveBlockSpecialSourceId(LivingEntity entity, @Nullable ISeveredCapability cap, String specialKind) {
        String src = cap != null ? cap.getBorrowedBlockSpecialSourceId(specialKind) : "";
        if (src == null || src.isEmpty()) {
            src = ConceptItemGrafting.getGraftedBlockSourceId(entity, specialKind);
        }
        return src != null ? src : "";
    }

    private static RecipeType<? extends AbstractCookingRecipe> resolveFurnaceRecipeType(LivingEntity entity, @Nullable ISeveredCapability cap) {
        String src = resolveBlockSpecialSourceId(entity, cap, "furnace");
        String low = src.toLowerCase(Locale.ROOT);
        if (low.contains("blast_furnace")) {
            return RecipeType.BLASTING;
        }
        if (low.contains("smoker")) {
            return RecipeType.SMOKING;
        }
        return RecipeType.SMELTING;
    }

    private static void smeltGroundItemsForMob(ServerLevel sl, LivingEntity entity, RecipeType<? extends AbstractCookingRecipe> recipeType) {
        for (ItemEntity ie : sl.getEntitiesOfClass(ItemEntity.class, entity.getBoundingBox().inflate(2.5), e -> e.isAlive())) {
            ItemStack st = ie.getItem();
            if (st.isEmpty() || st.isDamageableItem() || st.isEnchanted()
                    || st.getItem() instanceof ArmorItem || st.getItem() instanceof TieredItem) {
                continue;
            }
            var match = sl.getRecipeManager()
                    .getRecipeFor(recipeType, new net.minecraft.world.item.crafting.SingleRecipeInput(st.copyWithCount(1)), sl);
            if (match.isPresent()) {
                ItemStack res = match.get().value().assemble(new net.minecraft.world.item.crafting.SingleRecipeInput(st.copyWithCount(1)), sl.registryAccess());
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

    private static void smeltOneInventoryItem(ServerLevel sl, ServerPlayer sp, RecipeType<? extends AbstractCookingRecipe> recipeType) {
        for (int i = 0; i < 36; i++) {
            ItemStack st = sp.getInventory().getItem(i);
            if (st.isEmpty() || st.isDamageableItem() || st.isEnchanted()
                    || st.getItem() instanceof ArmorItem || st.getItem() instanceof TieredItem) {
                continue;
            }
            var match = sl.getRecipeManager()
                    .getRecipeFor(recipeType, new net.minecraft.world.item.crafting.SingleRecipeInput(st.copyWithCount(1)), sl);
            if (match.isPresent()) {
                ItemStack res = match.get().value().assemble(new net.minecraft.world.item.crafting.SingleRecipeInput(st.copyWithCount(1)), sl.registryAccess());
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
                            sc.fromTag(saved.getList("Items", Tag.TAG_COMPOUND),com.abovethememe.port.Port.registries());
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
