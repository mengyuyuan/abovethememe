package com.abovethememe.mixin;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.core.conceptknife.WorldConceptSavedData;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import com.abovethememe.core.dayun.SurfaceMotion;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.MerchantMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {

    @Shadow
    public ServerPlayer player;

    // Keep vanilla packet dispatch (including item and PvP checks). Only the
    // range test sees the projected bounds of the chosen live entity.
    @WrapOperation(method="handleInteract",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private net.minecraft.world.phys.AABB above$touchTarget(net.minecraft.world.entity.Entity target,
            Operation<net.minecraft.world.phys.AABB> vanilla) {
        return com.abovethememe.core.dayun.SurfaceSpace.reachBox(player,target,vanilla.call(target));
    }

    // Keep vanilla validation, look and teleport acknowledgements. Coordinates for a clinging
    // player come only from the face walk, even in F5 or with a delayed vanilla move packet.
    @WrapOperation(method="handleMovePlayer",at=@At(value="INVOKE",ordinal=1,
            target="Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;getX(D)D"))
    private double above$planeX(ServerboundMovePlayerPacket packet,double fallback,Operation<Double> vanilla) {
        return SurfaceMotion.controlled(player) ? player.getX() : vanilla.call(packet,fallback);
    }

    @WrapOperation(method="handleMovePlayer",at=@At(value="INVOKE",ordinal=1,
            target="Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;getY(D)D"))
    private double above$planeY(ServerboundMovePlayerPacket packet,double fallback,Operation<Double> vanilla) {
        return SurfaceMotion.controlled(player) ? player.getY() : vanilla.call(packet,fallback);
    }

    @WrapOperation(method="handleMovePlayer",at=@At(value="INVOKE",ordinal=1,
            target="Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;getZ(D)D"))
    private double above$planeZ(ServerboundMovePlayerPacket packet,double fallback,Operation<Double> vanilla) {
        return SurfaceMotion.controlled(player) ? player.getZ() : vanilla.call(packet,fallback);
    }

    @Shadow
    private int aboveGroundTickCount;

    @Shadow
    private boolean clientIsFloating;

    @Inject(method = "tick", at = @At("HEAD"))
    private void abovethememe$resetFloatingTickForModStates(CallbackInfo ci) {
        if (this.player == null || this.player.isRemoved()) {
            return;
        }
        if (this.aboveGroundTickCount <= 0 && !this.clientIsFloating) {
            return;
        }
        ServerLevel sl = this.player.serverLevel();
        boolean lowGrav = WorldConceptSavedData.hasAnyLowGravityDim()
                && WorldConceptSavedData.get(sl.getServer()).isLowGravityDim(sl.dimension().location().toString());
        boolean exempt = this.player.isNoGravity()
                || com.abovethememe.core.conceptknife.GravityAxis.state(this.player)!=0
                || this.player.getVehicle() instanceof com.abovethememe.entity.DayunFlatEntity
                || com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(this.player)
                        .map(com.abovethememe.capability.flat2d.IFlat2dCapability::is2d)
                        .orElse(false)
                || PlayerBlockCaptivityManager.isPlayerCaptive(this.player)
                || VoidPrisonManager.isImprisoned(this.player.getUUID())
                || WorldConceptHandler.isInsideActiveTimeStop(sl, this.player)
                || lowGrav
                || SeveredCapabilityProvider.get(this.player).map(c ->
                        c.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS)
                                || c.hasBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS)
                                || c.getNoGravityOverrideTicks() > 0
                                || c.getDesktopWalkTicks() > 0
                                || c.getTimeFreezeTicks() > 0).orElse(false);
        if (exempt) {
            this.aboveGroundTickCount = 0;
            this.clientIsFloating = false;
        }
    }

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

    @org.spongepowered.asm.mixin.injection.Inject(
            method = "teleport(DDDFFLjava/util/Set;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void abovethememe$blockPrisonPacketTeleport(double x, double y, double z,
                                                        float yRot, float xRot,
                                                        java.util.Set<net.minecraft.world.entity.RelativeMovement> rel,
                                                        org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (this.player != null) {
            // In 1.20.1 these arguments are absolute. Relative flags only affect client packet encoding.
            if (VoidPrisonManager.shouldBlockDirectTeleport(
                    this.player, x, y, z, this.player.level().dimension())) {
                ci.cancel();
            }
        }
    }
}
