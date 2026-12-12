package com.abovethememe.core.conceptknife;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;

/** A deliberate secondary use. Forge has already approved item use at the clicked
 * location. Preserve the exact face, sub-block coordinates and player rotation. */
final class BorrowedInteraction {
    private final Player user;
    private final BlockHitResult hit;
    InteractionResult result = InteractionResult.PASS;

    BorrowedInteraction(Player player, UseOnContext context) {
        user = player;
        hit = new BlockHitResult(context.getClickLocation(),context.getClickedFace(),
                context.getClickedPos(),context.isInside());
    }

    InteractionResult place(net.minecraft.nbt.CompoundTag state, boolean learned) {
        result = PlacementPower.place(user,InteractionHand.MAIN_HAND,hit,state,learned);
        return result;
    }

    boolean invoke(ItemStack stack, BorrowedEquipment equipment) {
        var item = stack.getItem();
        if (user.getCooldowns().isOnCooldown(item) || !item.isEnabled(user.level().enabledFeatures())) return false;
        int count = stack.getCount();
        int wear = stack.getDamageValue();
        var state = user.level().getBlockState(hit.getBlockPos());
        var use = new UseOnContext(user,InteractionHand.MAIN_HAND,hit);
        if (ItemCallbacks.firstUse(item)) result = stack.onItemUseFirst(use);
        if (result == InteractionResult.PASS && equipment.result()==stack && !stack.isEmpty()
                && stack.getCount()==count && stack.getDamageValue()==wear
                && user.level().getBlockState(hit.getBlockPos())==state && !user.getCooldowns().isOnCooldown(item)) {
            result = stack.useOn(use);
        }
        if (result == InteractionResult.PASS && (equipment.result()!=stack || stack.getCount()!=count
                || stack.getDamageValue()!=wear || user.level().getBlockState(hit.getBlockPos())!=state
                || user.getCooldowns().isOnCooldown(item))) {
            result = InteractionResult.sidedSuccess(user.level().isClientSide);
        }
        return result != InteractionResult.PASS;
    }
}
