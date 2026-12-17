package com.abovethememe.item;

import com.abovethememe.core.longji.DragonSpine;
import com.abovethememe.core.longji.SpineForm;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

public final class DragonSpineItem extends Item {
    public DragonSpineItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.EPIC));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        ItemStack stack=player.getItemInHand(hand);
        SpineForm mode=SpineForm.choose(hand==InteractionHand.OFF_HAND,player.isShiftKeyDown());
        if(!level.isClientSide && !DragonSpine.cast(player,mode,player.getLookAngle()))
            return InteractionResultHolder.fail(stack);
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.abovethememe.spine.story").withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("tooltip.abovethememe.spine.nine").withStyle(ChatFormatting.YELLOW));
        lines.add(Component.translatable("tooltip.abovethememe.spine.dragon").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.abovethememe.spine.frog").withStyle(ChatFormatting.DARK_AQUA));
    }
}
