package com.abovethememe.item;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.client.ClientHooks;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.kindness.KindnessDamageGuard;
import com.abovethememe.core.kindness.KindnessManager;
import com.abovethememe.entity.KindnessSwordEntity;
import com.abovethememe.network.ConceptSlashPacket;
import com.abovethememe.network.CreativeSealContainmentPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.MonologueToastPacket;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.util.EntityUtils;
import com.abovethememe.world.KindnessWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class KindnessSwordItem extends Item {
    public KindnessSwordItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        if (player == null) {
            return InteractionResult.PASS;
        }
        if (KindnessManager.isBoundBySword(player) && !player.getAbilities().instabuild) {
            if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                serverLevel.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.PLAYERS, 0.65f, 1.45f);
                if (player instanceof ServerPlayer sp) {
                    ModNetwork.sendToPlayer(sp, new MonologueToastPacket(
                            "message." + AboveTheMemeMod.MOD_ID + ".kindness.cannot_plant_bound"));
                }
            }
            return InteractionResult.FAIL;
        }
        BlockPos pos = context.getClickedPos();
        Direction face = context.getClickedFace();
        BlockPos targetPos = face == Direction.UP ? pos.above() : pos.relative(face);
        if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
            for (int i = 0; i < 3 && targetPos.getY() > serverLevel.getMinBuildHeight(); i++) {
                BlockPos below = targetPos.below();
                if (!serverLevel.getBlockState(below).getCollisionShape(serverLevel, below).isEmpty()) {
                    break;
                }
                targetPos = below;
            }
            Vec3 spawnPos = Vec3.atBottomCenterOf(targetPos);
            deploySword(serverLevel, player, context.getItemInHand(), spawnPos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player.isShiftKeyDown() && !KindnessManager.isBoundBySword(player)) {
            if (!level.isClientSide && level instanceof ServerLevel) {
                KindnessManager.bindSwordToEntity(player, null);
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
        return InteractionResultHolder.pass(player.getItemInHand(hand));
    }

    private static void deploySword(ServerLevel serverLevel, Player player, ItemStack stack, Vec3 spawnPos) {
        KindnessWorldData worldData = KindnessWorldData.get(serverLevel.getServer());
        if (ServerConfig.UNIQUE_WORLD_SWORD.get()) {
            KindnessManager.unbindPreviousWorldSwordHolder(serverLevel.getServer(), player);
        }

        KindnessSwordEntity sword = new KindnessSwordEntity(ModEntities.KINDNESS_SWORD.get(), serverLevel);
        sword.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        sword.setDeployedMode(true);
        sword.setOwnerUuid(player.getUUID());
        sword.setAnchorPos(spawnPos.x, spawnPos.y, spawnPos.z);
        sword.setAnchorYaw(player.getYRot());
        sword.setBeamTicks(24);
        sword.setTargetYaw(player.getYRot());
        sword.setTargetPitch(0.0f);
        serverLevel.addFreshEntity(sword);

        if (KindnessManager.isBoundBySword(player)) {
            KindnessManager.unbindFromHost(player);
        } else if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        worldData.setActiveOnGround(sword.getUUID(), serverLevel.dimension().location().toString(), BlockPos.containing(spawnPos));

        serverLevel.sendParticles(ParticleTypes.END_ROD, spawnPos.x, spawnPos.y + 0.25, spawnPos.z, 20, 0.35, 0.45, 0.35, 0.03);
        serverLevel.playSound(null, BlockPos.containing(spawnPos), SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.95f, 1.0f);
        serverLevel.playSound(null, BlockPos.containing(spawnPos), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9f, 1.3f);
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".kindness.deployed")
                    .withStyle(ChatFormatting.GOLD), true);
        }
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity entity) {
        if (!player.level().isClientSide) {
            triggerSeraphimSwingVfx(player);
            LivingEntity victim = EntityUtils.unwrapLiving(entity);
            if (victim != null) {
                KindnessDamageGuard.applyKindnessTouch(victim, player);
            }
            KindnessDamageGuard.sliceMaliceInFront(player);
        }
        return true;
    }

    @Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity) {
        if (!entity.level().isClientSide) {
            triggerSeraphimSwingVfx(entity);
            KindnessDamageGuard.sliceMaliceInFront(entity);
        }
        return false;
    }

    private static void triggerSeraphimSwingVfx(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        CompoundTag pd = entity.getPersistentData();
        long tick = serverLevel.getGameTime();
        long lastTick = pd.getLong("abovethememe:kindness_last_slash_tick");
        if (tick - lastTick < 4L) {
            return;
        }
        pd.putLong("abovethememe:kindness_last_slash_tick", tick);
        boolean flip = !pd.getBoolean("abovethememe:kindness_slash_alt");
        pd.putBoolean("abovethememe:kindness_slash_alt", flip);

        Vec3 look = entity.getLookAngle();
        if (look.lengthSqr() < 1.0E-5) {
            look = new Vec3(0.0, 0.0, 1.0);
        } else {
            look = look.normalize();
        }
        Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
        Vec3 right = look.cross(worldUp);
        if (right.lengthSqr() < 1.0E-4) {
            right = new Vec3(1.0, 0.0, 0.0);
        } else {
            right = right.normalize();
        }
        Vec3 up = right.cross(look).normalize();

        double tiltRad = (flip ? 34.0 : -34.0) * Mth.DEG_TO_RAD;
        Vec3 planeNormal = up.scale(Math.cos(tiltRad)).add(right.scale(Math.sin(tiltRad))).normalize();
        Vec3 tangentU = right.scale(Math.cos(tiltRad)).subtract(up.scale(Math.sin(tiltRad))).normalize();

        Vec3 origin = entity.getEyePosition().add(look.scale(0.85));
        ModNetwork.sendToTracking(entity, new ConceptSlashPacket(
                origin.x, origin.y, origin.z,
                (float) look.x, (float) look.y, (float) look.z,
                (float) planeNormal.x, (float) planeNormal.y, (float) planeNormal.z,
                3.3f, 0xFFFFEB85
        ));

        for (int i = 0; i < 8; i++) {
            double theta = Mth.lerp(i / 7.0, -1.1, 1.1);
            Vec3 arcPos = origin.add(look.scale(Math.cos(theta) * 2.1)).add(tangentU.scale(Math.sin(theta) * 2.1));
            serverLevel.sendParticles(ParticleTypes.END_ROD, arcPos.x, arcPos.y, arcPos.z,
                    1, 0.03, 0.03, 0.03, 0.015);
            if (i % 2 == 0) {
                serverLevel.sendParticles(ParticleTypes.CHERRY_LEAVES, arcPos.x, arcPos.y, arcPos.z,
                        1, 0.12, 0.10, 0.12, 0.02);
            }
        }

        BlockPos pos = entity.blockPosition();
        serverLevel.playSound(null, pos, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.65f, 1.32f);
        serverLevel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.72f, 1.55f);
    }

    @Override
    public boolean onDroppedByPlayer(ItemStack item, Player player) {
        return !com.abovethememe.core.kindness.KindnessManager.isBoundBySword(player);
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        Level level = entity.level();
        if (!level.isClientSide && level instanceof ServerLevel sl && !entity.isRemoved()) {
            if (entity.getY() < level.getMinBuildHeight() - 16) {
                KindnessWorldData worldData = KindnessWorldData.get(sl.getServer());
                if (worldData.getState() == KindnessWorldData.SwordState.HELD_BY_PLAYER) {
                    worldData.setDormant();
                }
                entity.discard();
                return true;
            }
        }
        return false;
    }

    @Override
    public void onDestroyed(ItemEntity itemEntity, DamageSource damageSource) {
        if (!itemEntity.level().isClientSide && itemEntity.level() instanceof ServerLevel sl) {
            KindnessWorldData worldData = KindnessWorldData.get(sl.getServer());
            if (worldData.getState() == KindnessWorldData.SwordState.HELD_BY_PLAYER) {
                worldData.setDormant();
            }
        }
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack stack, Slot slot, ClickAction action, Player player) {
        if (action == ClickAction.SECONDARY) {
            ItemStack other = slot.getItem();
            if (other.getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(other)) {
                // Let the box use SlotAccess to replace a carried sword with its original knife.
                if (ConceptBladeAttachment.isAttached(stack)) return false;
                if (!player.level().isClientSide || player.getAbilities().instabuild) {
                    ContainmentBoxItem.sealKindnessSword(other);
                    stack.shrink(1);
                }
                if (player.level().isClientSide && player.getAbilities().instabuild) {
                    ModNetwork.sendToServer(new CreativeSealContainmentPacket(
                            CreativeSealContainmentPacket.AnomalyType.KINDNESS));
                } else if (!player.level().isClientSide && player.level() instanceof ServerLevel sl) {
                    if (KindnessManager.isBoundBySword(player) && player instanceof ServerPlayer sp) {
                        KindnessManager.containSwordFromPlayer(sp);
                    } else {
                        KindnessManager.unbindPreviousWorldSwordHolder(sl.getServer(), null);
                    }
                    KindnessWorldData.get(sl.getServer()).setContained();
                    sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.35f);
                    if (player instanceof ServerPlayer sp) {
                        sp.displayClientMessage(Component.translatable(
                                "message." + AboveTheMemeMod.MOD_ID + ".containment.sealed")
                                .withStyle(ChatFormatting.AQUA), true);
                    }
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack stack, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess access) {
        if (action == ClickAction.SECONDARY
                && other.getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(other)) {
            ItemStack knife = ConceptBladeAttachment.storedBlade(stack);
            if (ConceptBladeAttachment.isAttached(stack)
                    && (knife.isEmpty() || !slot.allowModification(player) || !slot.mayPlace(knife))) return false;
            if (!player.level().isClientSide || player.getAbilities().instabuild) {
                ContainmentBoxItem.sealKindnessSword(other);
                if (knife.isEmpty()) stack.shrink(1);
                else slot.set(knife);
            }
            if (player.level().isClientSide && player.getAbilities().instabuild) {
                ModNetwork.sendToServer(new CreativeSealContainmentPacket(
                        CreativeSealContainmentPacket.AnomalyType.KINDNESS));
            } else if (!player.level().isClientSide && player.level() instanceof ServerLevel sl) {
                if (KindnessManager.isBoundBySword(player) && player instanceof ServerPlayer sp) {
                    KindnessManager.containSwordFromPlayer(sp);
                } else {
                    KindnessManager.unbindPreviousWorldSwordHolder(sl.getServer(), null);
                }
                KindnessWorldData.get(sl.getServer()).setContained();
                sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.35f);
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.translatable(
                            "message." + AboveTheMemeMod.MOD_ID + ".containment.sealed")
                            .withStyle(ChatFormatting.AQUA), true);
                }
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".kindness_sword.fake_damage")
                .withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".kindness_sword.real_damage")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.STRIKETHROUGH));
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".kindness_sword.quote")
                .withStyle(ChatFormatting.WHITE, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".kindness_sword.deploy_hint")
                .withStyle(ChatFormatting.GOLD));

        if (net.neoforged.fml.loading.FMLEnvironment.dist == Dist.CLIENT) {
            Port.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.appendKindnessRadar(tooltip));
        }
    }
}
