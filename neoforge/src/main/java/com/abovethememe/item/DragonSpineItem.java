package com.abovethememe.item;

import com.abovethememe.core.longji.SpineBody;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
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
        if(!level.isClientSide && !SpineBody.fuse(player,stack))
            return InteractionResultHolder.fail(stack);
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }

    @Override public InteractionResult interactLivingEntity(ItemStack stack,Player giver,LivingEntity target,InteractionHand hand) {
        if(!(target instanceof Player receiver)) return InteractionResult.PASS;
        if(!giver.level().isClientSide && !SpineBody.fuse(receiver,stack))
            return InteractionResult.FAIL;
        return InteractionResult.sidedSuccess(giver.level().isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.abovethememe.spine.story").withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("tooltip.abovethememe.spine.nine",Component.keybind("key.abovethememe.dragon_nine")).withStyle(ChatFormatting.YELLOW));
        lines.add(Component.translatable("tooltip.abovethememe.spine.drive",Component.keybind("key.abovethememe.dragon_drive")).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("tooltip.abovethememe.spine.inch").withStyle(ChatFormatting.YELLOW));
        lines.add(Component.translatable("tooltip.abovethememe.spine.dragon",Component.keybind("key.abovethememe.dragon_rush")).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.abovethememe.spine.stomp").withStyle(ChatFormatting.DARK_AQUA));
        lines.add(Component.translatable("tooltip.abovethememe.spine.duel").withStyle(ChatFormatting.AQUA));
    }
}
