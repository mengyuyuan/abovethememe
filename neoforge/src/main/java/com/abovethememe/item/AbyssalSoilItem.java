package com.abovethememe.item;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.impostor.ImpostorManager;
import com.abovethememe.registry.ModBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Abyssal Soil condensed from 5 melted OOB-Impostors:
 * - While kept in any player's inventory, suppresses natural world Impostor wave spawns.
 * - Right-click any living entity to plant the Impostor meme onto it (non-consumable).
 * - Sneak + Right-click to scatter it completely (area meme bloom + wave burst).
 * - Place on ground or seal directly into an empty Containment Box to complete MEME-007 containment.
 */
public class AbyssalSoilItem extends BlockItem {

    public AbyssalSoilItem() {
        super(ModBlocks.ABYSSAL_SOIL.get(), new Item.Properties()
                .stacksTo(1)
                .rarity(Rarity.EPIC)
                .fireResistant());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (player == null || target == null) {
            return InteractionResult.PASS;
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResult.FAIL;
        }
        if (player.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl) {
            if (ImpostorManager.plantImpostorMemeOnEntity(sl, sp, target)) {
                sp.getCooldowns().addCooldown(this, 10);
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.FAIL;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        if (player != null && player.isShiftKeyDown()) {
            InteractionResultHolder<ItemStack> res = scatterFromUse(ctx.getLevel(), player, ctx.getItemInHand());
            return res.getResult();
        }
        return super.useOn(ctx);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            return scatterFromUse(level, player, stack);
        }
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".abyssal_soil.usage_hint")
                    .withStyle(ChatFormatting.DARK_PURPLE), true);
        }
        return InteractionResultHolder.pass(stack);
    }

    private InteractionResultHolder<ItemStack> scatterFromUse(Level level, Player player, ItemStack stack) {
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        if (player instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl) {
            sp.getCooldowns().addCooldown(this, 20);
            ImpostorManager.scatterAbyssalSoilCompletely(sl, sp, stack);
            return InteractionResultHolder.success(stack);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".abyssal_soil.desc1")
                .withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".abyssal_soil.desc2")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".abyssal_soil.desc3")
                .withStyle(ChatFormatting.GRAY));
    }
}
