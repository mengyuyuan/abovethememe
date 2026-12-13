package com.abovethememe.item;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.bitter.BitterPotatoManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Ephemeral ash produced by 3rd-stage over-roasting of Charred OOB-Bitter Potato.
 * Immediately dissolves into ash and regrows the Bitter Potato inside nearby potato roots.
 */
public class BitterPotatoAshItem extends Item {
    public BitterPotatoAshItem() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (!level.isClientSide && level instanceof ServerLevel sl && entity instanceof ServerPlayer sp && !stack.isEmpty()) {
            stack.setCount(0);
            BitterPotatoManager.handleDestroyedOrBurned(sl, sp.blockPosition(), true);
            sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".bitter_potato.burned_to_ash")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide && entity.level() instanceof ServerLevel sl && !entity.isRemoved() && !stack.isEmpty()) {
            stack.setCount(0);
            BitterPotatoManager.handleDestroyedOrBurned(sl, entity.blockPosition(), true);
            entity.discard();
            return true;
        }
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".bitter_potato_ash.desc")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
