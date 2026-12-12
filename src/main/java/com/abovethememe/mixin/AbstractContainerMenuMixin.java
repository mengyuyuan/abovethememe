package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.HudConceptHandler;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin {

    @Shadow
    @Final
    public NonNullList<Slot> slots;

    @Inject(
            method = "stillValid(Lnet/minecraft/world/inventory/ContainerLevelAccess;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/block/Block;)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void abovethememe$allowProxiedBlockUi(ContainerLevelAccess access, Player player, Block targetBlock,
                                                         CallbackInfoReturnable<Boolean> cir) {
        if (BlockUiGraftManager.isPlayerInProxiedMenu(player)) {
            cir.setReturnValue(BlockUiGraftManager.isProxiedAnchorValid(player));
        }
    }

    @Inject(method = "broadcastChanges", at = @At("HEAD"))
    private void abovethememe$refreshLoom(CallbackInfo ci) {
        if ((Object)this instanceof com.abovethememe.core.conceptknife.LoomSession.Access access
                && access.abovethememe$loom()!=null) access.abovethememe$loom().refresh();
    }

    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockSeveredSlotClicks(int slotId, int button, ClickType clickType, Player player, CallbackInfo ci) {
        if ((Object)this instanceof com.abovethememe.core.conceptknife.LoomSession.Access access
                && access.abovethememe$loom()!=null) access.abovethememe$loom().refresh();
        if (player == null) {
            return;
        }
        if (slotId >= 0 && slotId < this.slots.size()) {
            Slot slot = this.slots.get(slotId);
            if (slot.container == player.getInventory()
                    && HudConceptHandler.isInventorySlotSevered(player, slot.getContainerSlot())) {
                ci.cancel();
                return;
            }
            if (clickType == ClickType.QUICK_MOVE
                    && slot.container != player.getInventory()
                    && HudConceptHandler.isBackpackSevered(player)
                    && HudConceptHandler.isHotbarAllSevered(player)) {
                ci.cancel();
                return;
            }
        }
        if (clickType == ClickType.SWAP && button >= 0 && button < 9
                && HudConceptHandler.isInventorySlotSevered(player, button)) {
            ci.cancel();
        }
    }
}
