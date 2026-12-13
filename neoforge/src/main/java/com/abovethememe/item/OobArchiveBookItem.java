package com.abovethememe.item;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class OobArchiveBookItem extends Item {
    public OobArchiveBookItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.9f, 1.0f);
            Port.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.abovethememe.client.ClientHooks.openOobArchiveScreen());
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".oob_archive_book.desc")
                .withStyle(ChatFormatting.GOLD));
    }
}
