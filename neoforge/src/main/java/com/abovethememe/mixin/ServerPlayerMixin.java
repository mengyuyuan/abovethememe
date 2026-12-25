package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlinkTransfer;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.HudConceptHandler;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @Inject(method="readAdditionalSaveData", at=@At("TAIL"))
    private void above$recoverInventoryBeforeTracking(CallbackInfo ci) {
        var player=(ServerPlayer)(Object)this;
        com.abovethememe.core.conceptknife.PaperCargo.prepareMenu(player,player.inventoryMenu);
    }

    @Inject(method="initMenu", at=@At("HEAD"))
    private void above$recoverMachinePaper(AbstractContainerMenu menu, CallbackInfo ci) {
        com.abovethememe.core.conceptknife.PaperCargo.prepareMenu((ServerPlayer)(Object)this,menu);
    }

    @Inject(method="die", at=@At("TAIL"))
    private void above$passOnServerPlayer(net.minecraft.world.damagesource.DamageSource source,CallbackInfo ci) {
        com.abovethememe.core.conceptknife.ActionInheritance.died((ServerPlayer)(Object)this);
    }


    @Inject(method = "setPlayerInput", at = @At("TAIL"))
    private void abovethememe$wireControls(float strafe, float ahead, boolean jump, boolean sneak, CallbackInfo ci) {
        if (((ServerPlayer)(Object)this).getVehicle() instanceof com.abovethememe.entity.WirePulseEntity pulse)
            pulse.drive(strafe,ahead,jump);
        if (((ServerPlayer)(Object)this).getVehicle() instanceof com.abovethememe.entity.DragonCarriage cart)
            cart.drive(strafe,ahead,jump);
    }

    @WrapOperation(method = "doCloseContainer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;removed(Lnet/minecraft/world/entity/player/Player;)V"))
    private void abovethememe$closeMachine(AbstractContainerMenu menu, Player player, Operation<Void> original) {
        BlockUiGraftManager.removeMenu(player, menu, () -> original.call(menu, player));
    }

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
                    HudConceptHandler.forgetModeCut(self);
                    ConceptKnifeDispatcher.syncAndPersist(self, cap);
                }
            });
        }
    }

    @Inject(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDFF)V", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockPrisonPlayerTeleportTo(net.minecraft.server.level.ServerLevel level,
                                                          double x, double y, double z,
                                                          float yaw, float pitch,
                                                          org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if ((level != null || self.level() != null)
                && VoidPrisonManager.shouldBlockDirectTeleport(self, x, y, z, level != null ? level.dimension() : self.level().dimension())) {
            ci.cancel();
        }
    }

    @WrapMethod(method="teleportTo(DDD)V")
    private void above$blink(double x,double y,double z,Operation<Void> original) {
        BlinkTransfer.direct((Entity)(Object)this,x,y,z,()->{
            original.call(x,y,z);
            return true;
        });
    }

    @WrapMethod(method="teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z")
    private boolean above$blinkRelative(net.minecraft.server.level.ServerLevel level,double x,double y,double z,
                                         java.util.Set<net.minecraft.world.entity.RelativeMovement> flags,
                                         float yaw,float pitch,Operation<Boolean> original) {
        var self=(Entity)(Object)this;
        if (level!=self.level()) return original.call(level,x,y,z,flags,yaw,pitch);
        return BlinkTransfer.direct(self,x,y,z,()->original.call(level,x,y,z,flags,yaw,pitch));
    }

    @WrapMethod(method="teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDFF)V")
    private void above$blinkPlayer(net.minecraft.server.level.ServerLevel level,double x,double y,double z,
                                    float yaw,float pitch,Operation<Void> original) {
        var self=(Entity)(Object)this;
        if (level!=self.level()) {
            original.call(level,x,y,z,yaw,pitch);
            return;
        }
        BlinkTransfer.direct(self,x,y,z,()->{
            original.call(level,x,y,z,yaw,pitch);
            return true;
        });
    }

    // 1.21 pearls also use a dimension transition for same-level arrivals.
    @WrapMethod(method="changeDimension(Lnet/minecraft/world/level/portal/DimensionTransition;)Lnet/minecraft/world/entity/Entity;")
    private Entity above$transitionBlink(net.minecraft.world.level.portal.DimensionTransition transition,Operation<Entity> original) {
        var self=(Entity)(Object)this;
        if (transition.newLevel()!=self.level()) return original.call(transition);
        var pos=transition.pos();
        Entity[] result={self};
        BlinkTransfer.direct(self,pos.x,pos.y,pos.z,()->{
            result[0]=original.call(transition);
            return result[0]!=null;
        });
        return result[0];
    }

    @Inject(method = "teleportTo(DDD)V", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockPrisonPlayerTeleportPos(double x, double y, double z,
                                                           org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (self.level() != null && VoidPrisonManager.shouldBlockDirectTeleport(self, x, y, z, self.level().dimension())) {
            ci.cancel();
        }
    }

    @Inject(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockPrisonPlayerTeleportRel(net.minecraft.server.level.ServerLevel level,
                                                           double x, double y, double z,
                                                           java.util.Set<RelativeMovement> rel,
                                                           float yRot, float xRot,
                                                           CallbackInfoReturnable<Boolean> cir) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (level == null && self.level() == null) {
            return;
        }
        // In 1.20.1 these arguments are absolute. Relative flags only affect client packet encoding.
        if (VoidPrisonManager.shouldBlockDirectTeleport(self, x, y, z,
                level != null ? level.dimension() : self.level().dimension())) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "setCamera", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockPrisonSpectateCamera(Entity entity, CallbackInfo ci) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (self.level() != null && !self.level().isClientSide && entity != null && entity != self
                && VoidPrisonManager.isImprisoned(self.getUUID())
                && !VoidPrisonManager.isEntityInsidePrison(self.getUUID(), entity)) {
            ci.cancel();
        }
    }

    @Inject(method = "changeDimension(Lnet/minecraft/world/level/portal/DimensionTransition;)Lnet/minecraft/world/entity/Entity;",
            at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void abovethememe$blockPrisonPlayerChangeDim(net.minecraft.world.level.portal.DimensionTransition transition,
                                                         CallbackInfoReturnable<net.minecraft.world.entity.Entity> cir) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (self.level() != null && !self.level().isClientSide && self.isAlive() && !VoidPrisonManager.isInternalClamp()
                && VoidPrisonManager.isImprisoned(self.getUUID())) {
            cir.setReturnValue(null);
        }
    }
    @Inject(method="findRespawnPositionAndUseSpawnBlock",at=@At("HEAD"),cancellable=true)
    private void abovethememe$forceInPlaceReviveSpot(boolean keep,
            net.minecraft.world.level.portal.DimensionTransition.PostDimensionTransition post,
            CallbackInfoReturnable<net.minecraft.world.level.portal.DimensionTransition> cir) {
        var pos=com.abovethememe.core.conceptknife.InPlaceReviveHelper.getPendingInPlacePos();
        var self=(ServerPlayer)(Object)this;
        if (pos!=null) cir.setReturnValue(new net.minecraft.world.level.portal.DimensionTransition(self.serverLevel(),
                pos,net.minecraft.world.phys.Vec3.ZERO,self.getYRot(),self.getXRot(),post));
    }
    @org.spongepowered.asm.mixin.injection.ModifyArg(method="getEnchantedDamage",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/enchantment/EnchantmentHelper;modifyDamage(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;F)F"),index=1)
    private net.minecraft.world.item.ItemStack abovethememe$enchantedTool(net.minecraft.world.item.ItemStack stack) {
        return com.abovethememe.core.conceptknife.EnchantmentInheritance.tool((ServerPlayer)(Object)this,stack,true);
    }
}
