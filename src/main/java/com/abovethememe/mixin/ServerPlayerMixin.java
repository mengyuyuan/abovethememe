package com.abovethememe.mixin;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.HudConceptHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {

    @WrapOperation(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;stillValid(Lnet/minecraft/world/entity/player/Player;)Z")
    )
    private boolean abovethememe$wrapServerProxiedStillValid(AbstractContainerMenu menu, Player player, Operation<Boolean> original) {
        if (BlockUiGraftManager.isProxiedMenuInstance(player, menu)) {
            return BlockUiGraftManager.isProxiedAnchorValid(player);
        }
        return original.call(menu, player);
    }

    @Inject(method = "setGameMode", at = @At("TAIL"))
    private void abovethememe$clearSeveredModeOnExplicitCommand(GameType gameType, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue() && !HudConceptHandler.isInternalGameModeChange()) {
            ServerPlayer self = (ServerPlayer) (Object) this;
            SeveredCapabilityProvider.get(self).ifPresent(cap -> {
                if (cap.getSeveredKeys().remove(HudConceptHandler.KEY_HUD_GAMEMODE)) {
                    ConceptKnifeDispatcher.syncAndPersist(self, cap);
                }
            });
        }
    }
}
