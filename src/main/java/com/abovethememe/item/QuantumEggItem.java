package com.abovethememe.item;

import com.abovethememe.core.egg.EggBond;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Two shells share a slot until the first successful use. All authority belongs to the overworld ledger. */
public final class QuantumEggItem extends Item {
    public QuantumEggItem() {
        super(new Properties().stacksTo(1).fireResistant());
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var held = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server && !EggBond.place(server, server, held))
            return InteractionResultHolder.fail(held);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
