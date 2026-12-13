package com.abovethememe.item;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.ClientHooks;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.BladeRules;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class ConceptKnifeItem extends Item {
    public static final int REALITY_BREAK_CHARGE_TICKS = 30;

    public ConceptKnifeItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity entity) {
        if (BladeRules.lacks(stack,"identity")) return false;
        if (player instanceof ServerPlayer sp) {
            ConceptKnifeDispatcher.handleEntityLeftClick(sp, entity);
        }
        return true;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity living) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (BladeRules.lacks(stack,"identity")) return InteractionResultHolder.pass(stack);
        boolean canChargeRealityBreak = player.isShiftKeyDown() && player.getOffhandItem().isEmpty();
        if (!canChargeRealityBreak) {
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                ConceptKnifeDispatcher.handleRightClick(sp);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity living, int timeLeft) {
        if (!(living instanceof ServerPlayer sp)) {
            return;
        }
        int heldTicks = getUseDuration(stack,living) - timeLeft;
        if (heldTicks >= REALITY_BREAK_CHARGE_TICKS && sp.isShiftKeyDown() && sp.getOffhandItem().isEmpty()) {
            ConceptKnifeDispatcher.triggerRealityBreak(sp);
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level instanceof net.minecraft.server.level.ServerLevel server) BladeRules.tickIdentity(stack,server);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return !BladeRules.lacks(stack,"identity");
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack conceptStack, Slot slot, ClickAction action, Player player) {
        if (BladeRules.altered(conceptStack) || action != ClickAction.SECONDARY || !slot.allowModification(player)) {
            return false;
        }
        ItemStack target = slot.getItem();
        if (!ConceptBladeAttachment.canAttachTo(target)) {
            return false;
        }
        ItemStack candidate = target.copyWithCount(1);
        ConceptBladeAttachment.attach(candidate, conceptStack);
        if (target.getCount() == 1 && !slot.mayPlace(candidate)) {
            return false;
        }
        ItemStack infused;
        if (target.getCount() == 1) {
            infused = candidate;
            // A crafting grid recomputes its preview from setItem, not setChanged.
            slot.set(infused);
        } else {
            infused = target.split(1);
            ConceptBladeAttachment.attach(infused, conceptStack);
            slot.set(target);
            if (!player.getInventory().add(infused)) {
                player.drop(infused, false);
            }
        }
        conceptStack.shrink(1);
        if (player.level().isClientSide) {
            player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f, 1.4f);
        } else if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable(
                    "message." + AboveTheMemeMod.MOD_ID + ".concept_blade.infused",
                    infused.getHoverName()).withStyle(ChatFormatting.AQUA), true);
        }
        return true;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack conceptStack, ItemStack other, Slot slot,
                                            ClickAction action, Player player, SlotAccess access) {
        if (com.abovethememe.core.conceptknife.ConceptRules.special(other))
            return com.abovethememe.core.conceptknife.ConceptRules.attach(other,slot,action,player);
        if (BladeRules.altered(conceptStack) || action != ClickAction.SECONDARY || !slot.allowModification(player)) {
            return false;
        }
        if (!ConceptBladeAttachment.canAttachTo(other)) {
            return false;
        }
        ItemStack infused = other.copyWithCount(1);
        ConceptBladeAttachment.attach(infused, conceptStack);
        if (conceptStack.getCount() == 1) {
            if (!slot.mayPlace(infused)) {
                return false;
            }
            other.shrink(1);
            slot.set(infused);
            access.set(other);
        } else {
            other.shrink(1);
            conceptStack.shrink(1);
            slot.set(conceptStack);
            access.set(other);
            if (!player.getInventory().add(infused)) {
                player.drop(infused, false);
            }
        }
        if (player.level().isClientSide) {
            player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f, 1.4f);
        } else if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable(
                    "message." + AboveTheMemeMod.MOD_ID + ".concept_blade.infused",
                    infused.getHoverName()).withStyle(ChatFormatting.AQUA), true);
        }
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        BladeRules.tooltip(stack,tooltip);
        int cycle = (int) ((System.currentTimeMillis() / 1200L) % 4L);
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".concept_knife.morph." + cycle)
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".concept_knife.desc")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".concept_knife.controls")
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".concept_knife.reality_break")
                .withStyle(ChatFormatting.LIGHT_PURPLE));

        if (net.neoforged.fml.loading.FMLEnvironment.dist == Dist.CLIENT) {
            Port.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.appendConceptOverride(tooltip));
        }
    }
}
