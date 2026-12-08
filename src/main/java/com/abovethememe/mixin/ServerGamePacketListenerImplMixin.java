package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.MerchantMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {

    @Shadow
    public ServerPlayer player;

    @WrapOperation(
            method = {
                    "handleContainerClick",
                    "handleContainerButtonClick",
                    "handlePlaceRecipe",
                    "handleSetBeaconPacket"
            },
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;stillValid(Lnet/minecraft/world/entity/player/Player;)Z")
    )
    private boolean abovethememe$wrapPacketMenuStillValid(AbstractContainerMenu menu, Player actor, Operation<Boolean> original) {
        if (BlockUiGraftManager.isProxiedMenuInstance(actor, menu)) {
            return BlockUiGraftManager.isProxiedAnchorValid(actor);
        }
        return original.call(menu, actor);
    }

    @WrapOperation(
            method = "handleRenameItem",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/AnvilMenu;stillValid(Lnet/minecraft/world/entity/player/Player;)Z")
    )
    private boolean abovethememe$wrapPacketAnvilStillValid(AnvilMenu menu, Player actor, Operation<Boolean> original) {
        if (BlockUiGraftManager.isProxiedMenuInstance(actor, menu)) {
            return BlockUiGraftManager.isProxiedAnchorValid(actor);
        }
        return original.call(menu, actor);
    }

    @WrapOperation(
            method = "handleSelectTrade",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/MerchantMenu;stillValid(Lnet/minecraft/world/entity/player/Player;)Z")
    )
    private boolean abovethememe$wrapPacketMerchantStillValid(MerchantMenu menu, Player actor, Operation<Boolean> original) {
        if (BlockUiGraftManager.isProxiedMenuInstance(actor, menu)) {
            return BlockUiGraftManager.isProxiedAnchorValid(actor);
        }
        return original.call(menu, actor);
    }
}
