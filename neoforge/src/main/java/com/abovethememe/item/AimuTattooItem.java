package com.abovethememe.item;

import com.abovethememe.core.aimu.AimuTattoo;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import javax.annotation.Nullable;
import java.util.List;

public final class AimuTattooItem extends Item {
    public AimuTattooItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.RARE));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack patch=player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp && !AimuTattoo.wear(sp,sp,patch))
            return InteractionResultHolder.fail(patch);
        return InteractionResultHolder.sidedSuccess(patch,level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack patch, net.minecraft.world.item.Item.TooltipContext level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.abovethememe.aimu.story").withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("tooltip.abovethememe.aimu.wear").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.abovethememe.aimu.remove").withStyle(ChatFormatting.DARK_AQUA));
    }
}
