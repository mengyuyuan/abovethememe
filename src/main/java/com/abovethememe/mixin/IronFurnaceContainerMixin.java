package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.UpgradePart;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="ironfurnaces.container.furnaces.BlockIronFurnaceContainerBase", remap=false)
public abstract class IronFurnaceContainerMixin {
    // Native shift-click tests recipes and fuel before augments. A grafted stick
    // or ore would be burned/smelted, including when its socket is already full.
    @Inject(method={"quickMoveStack","m_7648_"}, at=@At("HEAD"), cancellable=true, require=0)
    private void abovethememe$shiftAugment(Player player, int index, CallbackInfoReturnable<ItemStack> result) {
        AbstractContainerMenu menu=(AbstractContainerMenu)(Object)this;
        // Iron Furnaces appends the player's 36 slots via InvWrapper after
        // machine slots 0-18, so Slot.container is a dummy container.
        if (index<19 || index>=55 || index>=menu.slots.size()) return;
        Slot from=menu.getSlot(index);
        if (!from.hasItem() || !from.mayPickup(player)) return;
        ItemStack physical=from.getItem();
        if (!UpgradePart.has(physical)) return;
        for (int i=3; i<=5; i++) {
            Slot socket=menu.getSlot(i);
            if (!socket.mayPlace(physical)) continue;
            if (socket.hasItem()) {
                result.setReturnValue(ItemStack.EMPTY);
                return;
            }
            ItemStack before=physical.copy();
            ItemStack moved=from.remove(1);
            if (moved.isEmpty()) {
                result.setReturnValue(ItemStack.EMPTY);
                return;
            }
            socket.set(moved);
            from.onTake(player, from.getItem());
            result.setReturnValue(before);
            return;
        }
    }
}
