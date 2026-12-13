package com.abovethememe.block;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.EntityBlockMiningHandler;
import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import com.abovethememe.core.conceptknife.MovingBody;
import com.abovethememe.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;

import javax.annotation.Nullable;
import java.util.List;

public class MinedEntityBlock extends BaseEntityBlock {

    private static final VoxelShape SHAPE = Block.box(2.0, 0.0, 2.0, 14.0, 16.0, 14.0);
    private static final VoxelShape SMALL_SHAPE = Block.box(4.0, 0.0, 4.0, 12.0, 10.0, 12.0);

    public MinedEntityBlock() {
        super(BlockBehaviour.Properties.of()
                .strength(1.5f, 6.0f)
                .noOcclusion()
                .sound(SoundType.STONE));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (level != null && level.getBlockEntity(pos) instanceof MinedEntityBlockEntity be && be.getModelScale() < 0.65f) {
            return SMALL_SHAPE;
        }
        return SHAPE;
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (level != null && level.getBlockEntity(pos) instanceof MinedEntityBlockEntity be && !be.isSolidCollision()) {
            return Shapes.empty();
        }
        return getShape(state, level, pos, context);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MinedEntityBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.getBlockEntity(pos) instanceof MinedEntityBlockEntity be) {
            CompoundTag bet = com.abovethememe.port.StackData.blockEntityData(stack);
            if (bet != null) {
                be.loadEntityDataFromTag(bet);
            } else if (placer != null) {
                be.setEntityType(placer instanceof Player ? "minecraft:player"
                        : String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(placer.getType())));
                be.setEntityName(placer.getDisplayName().getString());
                if (placer instanceof Player p) {
                    be.setPlayerName(p.getGameProfile().getName());
                    be.setPlayerUuid(p.getUUID());
                }
                be.setFacingYaw(placer.getYRot());
            }
            be.setChanged();
            level.getChunkSource().getLightEngine().checkBlock(pos);
            level.sendBlockUpdated(pos, state, state, 3);
            if (level instanceof ServerLevel sl && be.getCapturedPlayerToken() != null) {
                PlayerBlockCaptivityManager.onTokenPlacedAsBlock(sl, pos, be);
            }
        }
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState prior, boolean piston) {
        if (!level.isClientSide) level.scheduleTick(pos, this, 2);
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor,
                                BlockPos from, boolean piston) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof MinedEntityBlockEntity body && body.isLoose())
            level.scheduleTick(pos, this, 2);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        MovingBody.fall(level, pos);
    }

    private BlockState resolveMimic(BlockGetter level, BlockPos pos) {
        if (level != null && level.getBlockEntity(pos) instanceof MinedEntityBlockEntity be) {
            BlockState mimic = EntityBlockMiningHandler.resolveMimicState(be.getMimicBlockId());
            if (mimic != null && mimic.getBlock() != this && !mimic.isAir()) {
                return mimic;
            }
        }
        return Blocks.STONE.defaultBlockState();
    }

    @Override
    @SuppressWarnings("deprecation")
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        BlockState mimic = resolveMimic(level, pos);
        if (mimic.hasBlockEntity()) {
            return super.getDestroyProgress(state, player, level, pos);
        }
        try {
            return mimic.getDestroyProgress(player, level, pos);
        } catch (Throwable ignored) {
            return super.getDestroyProgress(state, player, level, pos);
        }
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        BlockState mimic = resolveMimic(level, pos);
        if (mimic.hasBlockEntity()) {
            return super.getExplosionResistance(state, level, pos, explosion);
        }
        try {
            return mimic.getExplosionResistance(level, pos, explosion);
        } catch (Throwable ignored) {
            return super.getExplosionResistance(state, level, pos, explosion);
        }
    }

    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        BlockState mimic = resolveMimic(level, pos);
        try {
            return mimic.hasBlockEntity() ? mimic.getSoundType() : mimic.getSoundType(level, pos, entity);
        } catch (Throwable ignored) {
            return super.getSoundType(state, level, pos, entity);
        }
    }

    @Override
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        BlockState mimic = resolveMimic(level, pos);
        if (mimic.hasBlockEntity()) {
            return mimic.getLightEmission();
        }
        try {
            return mimic.getLightEmission(level, pos);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        BlockState mimic = resolveMimic(level, pos);
        if (!mimic.isSignalSource() || mimic.hasBlockEntity()) {
            return 0;
        }
        try {
            return mimic.getSignal(level, pos, direction);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof MinedEntityBlockEntity be) {
            return 1 + ((Math.round(be.getFacingYaw() / 45.0f) % 8 + 8) % 8);
        }
        return 1;
    }

    public static boolean tryReleaseEntity(ServerLevel sl, BlockPos pos, MinedEntityBlockEntity be, @Nullable Player player) {
        String typeStr = be.getEntityType();
        if ("minecraft:player".equals(typeStr)) {
            return PlayerBlockCaptivityManager.releasePlayerFromBlock(sl, pos, be, player);
        }
        if (typeStr.isEmpty()) {
            return false;
        }
        ResourceLocation rl = ResourceLocation.tryParse(typeStr);
        EntityType<?> type = rl != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null) : null;
        if (type == null) {
            return false;
        }
        try {
            Entity spawned = type.create(sl);
            if (spawned != null) {
                CompoundTag fullNbt = be.getFullEntityNbt();
                if (fullNbt != null && !fullNbt.isEmpty()) {
                    try {
                        CompoundTag safe = fullNbt.copy();
                        safe.remove("UUID");
                        safe.remove("Pos");
                        safe.remove("Motion");
                        safe.remove("Rotation");
                        if (safe.contains("NeoForgeData", Tag.TAG_COMPOUND)) {
                            safe.getCompound("NeoForgeData").remove("abovethememe:sever_killed");
                        }
                        spawned.load(safe);
                    } catch (Throwable ignored) {
                    }
                }
                spawned.refreshDimensions();
                spawned.moveTo(pos.getX() + 0.5, pos.getY() + 0.05, pos.getZ() + 0.5, be.getFacingYaw(), 0.0f);
                if (spawned instanceof LivingEntity liv) {
                    liv.getPersistentData().remove("abovethememe:sever_killed");
                    if (com.abovethememe.util.EntityUtils.isModelDeadCorpse(liv)) {
                        liv.setHealth(0.0f);
                    } else if (liv.getHealth() <= 0.0f) {
                        liv.setHealth(Math.max(1.0f, liv.getMaxHealth()));
                    }
                    SeveredCapabilityProvider.get(liv).ifPresent(sc -> {
                        sc.removeBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS);
                        sc.setEntityMineProgress(0.0f);
                        SeveredCapabilityProvider.syncToPersistentData(liv, sc);
                    });
                }
                if (spawned instanceof Mob mob) {
                    mob.setPersistenceRequired();
                }
                sl.addFreshEntity(spawned);
                if (spawned instanceof LivingEntity liv) {
                    ConceptKnifeDispatcher.syncSever(liv);
                }
                MovingBody.refund(sl, pos, be);
                sl.removeBlock(pos, false);
                sl.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                        20, 0.35, 0.45, 0.35, 0.08);
                sl.playSound(null, pos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.9f, 1.3f);
                if (player != null) {
                    ConceptSight.tell(player, Component.literal("✦ 已切掉「" + be.getEntityName() + "」的方块化特性，使其重新恢复为活体生物！")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (ConceptKnifeDispatcher.isUsingConceptKnife(player)) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown()) {
            if (player.getMainHandItem().getItem() instanceof BlockItem) {
                return InteractionResult.PASS;
            }
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            if (!(level instanceof ServerLevel sl) || !(level.getBlockEntity(pos) instanceof MinedEntityBlockEntity be)) {
                return InteractionResult.PASS;
            }
            boolean hasTool = ConceptSight.canSee(player);
            boolean isMobStatue = !"minecraft:player".equals(be.getEntityType()) && !be.getEntityType().isEmpty();
            if (isMobStatue) {
                if (hasTool) {
                    ConceptSight.tell(player, Component.literal("✦ 「" + be.getEntityName() + "」已完全化为方块！持【OOB-概念刀】右键切掉其「方块化特性」可恢复为活体生物")
                            .withStyle(ChatFormatting.GOLD), true);
                }
                return InteractionResult.CONSUME;
            }
            int nextPose = (be.getPoseIndex() + 1) % 4;
            be.setPoseIndex(nextPose);
            be.setChanged();
            sl.sendBlockUpdated(pos, state, state, 3);
            String poseName = switch (nextPose) {
                case 1 -> "挥手致意";
                case 2 -> "潜行警戒";
                case 3 -> "仰望敬礼";
                default -> "标准站立";
            };
            sl.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8f, 1.25f + nextPose * 0.1f);
            boolean isLivePlayer = PlayerBlockCaptivityManager.isLiveCapturedPlayerBlock(sl, be);
            String hint = (isLivePlayer && hasTool)
                    ? "✦ 玩家「" + be.getEntityName() + "」正被活体封在此方块内（姿势：[" + poseName + "]）！持【OOB-概念刀】右键切掉方块特性可立即释放"
                    : "✦ 雕像「" + be.getEntityName() + "」切换展示姿势：[" + poseName + "]（直接右键可调整大小/底座/朝向）";
            ConceptSight.tell(player, Component.literal(hint)
                    .withStyle((isLivePlayer && hasTool) ? ChatFormatting.AQUA : ChatFormatting.GOLD), true);
            return InteractionResult.CONSUME;
        }

        if (level.isClientSide) {
            Port.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.abovethememe.client.ClientHooks.openMinedEntityConfigScreen(pos));
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.CONSUME;
    }

    @Override
    @SuppressWarnings("deprecation")
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        ItemStack drop = new ItemStack(ModItems.MINED_ENTITY_BLOCK.get());
        BlockEntity be = builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be instanceof MinedEntityBlockEntity me) {
            CompoundTag bet = new CompoundTag();
            me.saveEntityDataToTag(bet);
            StackData.addTagElement(drop, "BlockEntityTag", bet);
        }
        return List.of(drop);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState state) {
        ItemStack copy = new ItemStack(ModItems.MINED_ENTITY_BLOCK.get());
        if (level.getBlockEntity(pos) instanceof MinedEntityBlockEntity me) {
            CompoundTag bet = new CompoundTag();
            me.saveEntityDataToTag(bet);
            bet.remove("addedGravity");
            bet.remove(PlayerBlockCaptivityManager.TAG_CAPTURED_TOKEN);
            bet.remove(PlayerBlockCaptivityManager.TAG_LIVE_CAPTURED_PLAYER);
            StackData.addTagElement(copy, "BlockEntityTag", bet);
        }
        return copy;
    }
    private static final com.mojang.serialization.MapCodec<MinedEntityBlock> CODEC = simpleCodec(properties -> new MinedEntityBlock());
    @Override protected com.mojang.serialization.MapCodec<MinedEntityBlock> codec() { return CODEC; }
}
