package com.abovethememe.item;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.madubiao.MadubiaoManager;
import com.abovethememe.network.CreativeSealContainmentPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.registry.ModItems;
import com.abovethememe.world.MadubiaoWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * MEME-003: OOB-Madubiao Horse-Sigil Badge.
 * Melts into bare hands after holding for a few seconds unless sealed into ContainmentBoxItem!
 */
public class MadubiaoBadgeItem extends Item {
    public static final String TAG_EMBED_TICKS = "embed_ticks";

    public MadubiaoBadgeItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.RARE));
    }

    public static ItemStack createFresh() {
        ItemStack stack = new ItemStack(ModItems.MADUBIAO_BADGE.get());
        StackData.getOrCreateTag(stack).putInt(TAG_EMBED_TICKS, 0);
        return stack;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (level.isClientSide || !(level instanceof ServerLevel serverLevel) || !(entity instanceof ServerPlayer sp)) {
            return;
        }
        if (sp.isSpectator() || MadubiaoManager.isWorldContained(serverLevel)) {
            return;
        }
        boolean inHands = isSelected || sp.getOffhandItem() == stack;
        if (!inHands && sp.tickCount % 3 != 0) {
            return;
        }
        CompoundTag tag = StackData.getOrCreateTag(stack);
        int ticks = tag.getInt(TAG_EMBED_TICKS) + 1;
        int limit = ServerConfig.MADUBIAO_BARE_HAND_EMBED_TICKS.get();
        if (ticks >= limit) {
            stack.shrink(1);
            if (!MadubiaoManager.attachBadgeToEntity(sp, false)) {
                MadubiaoManager.handleBadgeItemDestroyed(serverLevel, sp.blockPosition());
            }
            return;
        }
        tag.putInt(TAG_EMBED_TICKS, ticks);
        int warnPeriod = 20;
        if (ticks % warnPeriod == 0) {
            int remTicks = Math.max(1, limit - ticks);
            if (!inHands) {
                remTicks *= 3;
            }
            int remSec = Math.max(1, (remTicks + 19) / 20);
            sp.displayClientMessage(Component.translatable(
                    "message." + AboveTheMemeMod.MOD_ID + (inHands ? ".madubiao.bare_hand_warning" : ".madubiao.pack_warning"), remSec)
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        Level level = entity.level();
        if (!level.isClientSide && level instanceof ServerLevel sl && !entity.isRemoved()) {
            if (entity.isOnFire() || entity.isInLava() || entity.getY() < level.getMinBuildHeight() - 16) {
                MadubiaoManager.handleBadgeItemDestroyed(sl, entity.blockPosition());
                entity.discard();
                return true;
            }
        }
        return false;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && level instanceof ServerLevel sl) {
            if (MadubiaoManager.isEligibleTarget(player) && MadubiaoManager.attachBadgeFromItem(sl, player, false)) {
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                sl.playSound(null, player.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 0.7f, 0.85f);
                return InteractionResultHolder.consume(stack);
            }
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("✦ 徽章已嵌入或目标已化马").withStyle(ChatFormatting.GOLD), true);
            }
            return InteractionResultHolder.pass(stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity interactionTarget, InteractionHand hand) {
        if (interactionTarget instanceof Player tp && tp.isSpectator()) {
            return InteractionResult.CONSUME;
        }
        if (!player.level().isClientSide && interactionTarget.level() instanceof ServerLevel sl) {
            if (player instanceof ServerPlayer sp
                    && !com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.canConceptKnifeCut(sp, interactionTarget)) {
                sp.displayClientMessage(Component.literal("✦ 目标处于受保护或关PvP状态，无法植入马騳骉徽章！")
                        .withStyle(ChatFormatting.RED), true);
                return InteractionResult.CONSUME;
            }
            if (MadubiaoManager.isEligibleTarget(interactionTarget) && MadubiaoManager.attachBadgeFromItem(sl, interactionTarget, true)) {
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.translatable(
                            "message." + AboveTheMemeMod.MOD_ID + ".madubiao.implanted",
                            interactionTarget.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
                }
                return InteractionResult.CONSUME;
            }
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("✦ 徽章已嵌入或目标已化马").withStyle(ChatFormatting.GOLD), true);
            }
            return InteractionResult.CONSUME;
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    @Override
    public void onDestroyed(ItemEntity itemEntity, DamageSource damageSource) {
        if (!itemEntity.level().isClientSide && itemEntity.level() instanceof ServerLevel sl) {
            MadubiaoManager.handleBadgeItemDestroyed(sl, itemEntity.blockPosition());
        }
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack stack, Slot slot, ClickAction action, Player player) {
        if (action != ClickAction.SECONDARY) {
            return false;
        }
        ItemStack other = slot.getItem();
        if (other.getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(other)) {
            if (!player.level().isClientSide || player.getAbilities().instabuild) {
                ContainmentBoxItem.sealMadubiao(other);
                stack.shrink(1);
            }
            if (player.level().isClientSide && player.getAbilities().instabuild) {
                ModNetwork.sendToServer(new CreativeSealContainmentPacket(
                        CreativeSealContainmentPacket.AnomalyType.MADUBIAO));
            } else if (!player.level().isClientSide && player.level() instanceof ServerLevel sl) {
                MadubiaoWorldData.get(sl.getServer()).setContained();
                sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.35f);
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.translatable(
                            "message." + AboveTheMemeMod.MOD_ID + ".containment.sealed_madubiao")
                            .withStyle(ChatFormatting.AQUA), true);
                }
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack stack, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess access) {
        if (action == ClickAction.SECONDARY && other.getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(other)) {
            if (!player.level().isClientSide || player.getAbilities().instabuild) {
                ContainmentBoxItem.sealMadubiao(other);
                stack.shrink(1);
            }
            if (player.level().isClientSide && player.getAbilities().instabuild) {
                ModNetwork.sendToServer(new CreativeSealContainmentPacket(
                        CreativeSealContainmentPacket.AnomalyType.MADUBIAO));
            } else if (!player.level().isClientSide && player.level() instanceof ServerLevel sl) {
                MadubiaoWorldData.get(sl.getServer()).setContained();
                sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.35f);
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.translatable(
                            "message." + AboveTheMemeMod.MOD_ID + ".containment.sealed_madubiao")
                            .withStyle(ChatFormatting.AQUA), true);
                }
            }
            return true;
        }
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".madubiao_badge.desc")
                .withStyle(ChatFormatting.GOLD));
        int limit = ServerConfig.SPEC.isLoaded() ? ServerConfig.MADUBIAO_BARE_HAND_EMBED_TICKS.get() : 120;
        int left = Math.max(1, limit - (StackData.hasTag(stack) ? StackData.getTag(stack).getInt(TAG_EMBED_TICKS) : 0));
        tooltip.add(Component.literal("嵌入前剩余约 " + (left+19)/20 + " 秒（手持）或 " + (left*3+19)/20
                + " 秒（背包）。换槽不会重置。").withStyle(ChatFormatting.RED));
    }
}
