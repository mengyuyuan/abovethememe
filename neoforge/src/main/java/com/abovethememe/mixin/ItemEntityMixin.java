package com.abovethememe.mixin;

import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.core.conceptknife.ActionCustody;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockPhysicsTraitHandler;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void above$eggShell(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (com.abovethememe.core.egg.EggBond.protectedItem(((ItemEntity)(Object)this).getItem()))
            cir.setReturnValue(false);
    }

    @org.spongepowered.asm.mixin.Shadow private int health;

    @Inject(method="hurt", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;onDestroyed(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/damagesource/DamageSource;)V"),
            cancellable=true)
    private void abovethememe$borrowRoot(DamageSource source,float amount,CallbackInfoReturnable<Boolean> cir) {
        if (com.abovethememe.core.anomaly.SeedReturn.rescueItem((ItemEntity)(Object)this)) {
            health=5;
            cir.setReturnValue(true);
        }
    }

    // Only after expiry extensions and damage rescues. Never on unloading, merging or pickup.
    @Inject(method="tick", at=@At(value="INVOKE", ordinal=1,
            target="Lnet/minecraft/world/entity/item/ItemEntity;discard()V"))
    private void above$expired(CallbackInfo ci) {
        var self=(ItemEntity)(Object)this;
        ActionCustody.destroyed(self,ActionCustody.watch(self.getItem()));
    }

    @Inject(method="hurt", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/item/ItemEntity;discard()V"))
    private void above$destroyed(DamageSource source,float amount,CallbackInfoReturnable<Boolean> cir) {
        var self=(ItemEntity)(Object)this;
        ActionCustody.destroyed(self,ActionCustody.watch(self.getItem()));
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void abovethememe$rescueSoulboundFromVoid(CallbackInfo ci) {
        ItemEntity self = (ItemEntity) (Object) this;
        ActionCustody.dropped(self);
        com.abovethememe.core.conceptknife.FollowMotion.dropped(self);
        if (com.abovethememe.core.egg.EggBond.protectedItem(self.getItem())) {
            self.setUnlimitedLifetime();
            if (self.level() instanceof net.minecraft.server.level.ServerLevel sl && self.getY() < sl.getMinBuildHeight() - 8) {
                self.setPos(self.getX(), sl.getMinBuildHeight() - 8, self.getZ());
                self.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            }
        }
        if (self.level() instanceof net.minecraft.server.level.ServerLevel world)
            com.abovethememe.core.anomaly.Reliquary.drift(self,world);
        if (self.level() instanceof net.minecraft.server.level.ServerLevel sl
                && AuthorAnnotationManager.isSoulbound(self.getItem())
                && self.getY() < sl.getMinBuildHeight() - 4) {
            AuthorAnnotationManager.rescueSoulboundFromVoid(sl, self);
        }
    }

    @Inject(method = "fireImmune()Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$itemFireImmune(CallbackInfoReturnable<Boolean> cir) {
        ItemEntity self = (ItemEntity) (Object) this;
        ItemStack st = self.getItem();
        if (self.getPersistentData().getBoolean(PlayerUniversalTraitHandler.TAG_FIRE_IMMUNE_DROP)
                || AuthorAnnotationManager.isSoulbound(st)
                || ConceptItemGrafting.hasGraftedFireResistant(st)) {
            cir.setReturnValue(true);
            return;
        }
        AABB box = self.getBoundingBox().inflate(0.05);
        if (BlockMechanicManager.hasFlagInBox(self.level(), box, BlockMechanicManager.BLOCK_LAVA_DESTROY_ITEMS | BlockMechanicManager.BLOCK_BURN)) {
            cir.setReturnValue(true);
            return;
        }
        if (ItemMechanicInspector.isFireResistantSevered(st)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$itemFireHurt(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        ItemEntity selfCheck = (ItemEntity) (Object) this;
        if (AuthorAnnotationManager.isSoulbound(selfCheck.getItem())) {
            cir.setReturnValue(false);
            return;
        }
        if (!source.is(DamageTypeTags.IS_FIRE)) {
            return;
        }
        ItemEntity self = (ItemEntity) (Object) this;
        ItemStack st = self.getItem();
        if (self.getPersistentData().getBoolean(PlayerUniversalTraitHandler.TAG_FIRE_IMMUNE_DROP)
                || ConceptItemGrafting.hasGraftedFireResistant(st)) {
            cir.setReturnValue(false);
            return;
        }
        AABB box = self.getBoundingBox().inflate(0.05);
        if (BlockMechanicManager.hasFlagInBox(self.level(), box, BlockMechanicManager.BLOCK_LAVA_DESTROY_ITEMS | BlockMechanicManager.BLOCK_BURN)) {
            cir.setReturnValue(false);
        }
    }

    @WrapOperation(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFriction(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;)F", remap = false),
            require = 0
    )
    private float abovethememe$wrapItemFriction(BlockState state, LevelReader level, BlockPos pos,
                                                @javax.annotation.Nullable Entity entity, Operation<Float> original) {
        return BlockPhysicsTraitHandler.getEffectiveBlockFriction(state, level, pos, entity, original.call(state, level, pos, entity));
    }

    @WrapOperation(
            method = "hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;canBeHurtBy(Lnet/minecraft/world/damagesource/DamageSource;)Z")
    )
    private boolean abovethememe$bypassSeveredFireResist(ItemStack item, DamageSource source, Operation<Boolean> original) {
        if (source.is(DamageTypeTags.IS_FIRE)) {
            ItemEntity self = (ItemEntity) (Object) this;
            ItemStack st = self.getItem();
            if (ItemMechanicInspector.isFireResistantSevered(st)
                    && !self.getPersistentData().getBoolean(PlayerUniversalTraitHandler.TAG_FIRE_IMMUNE_DROP)
                    && !ConceptItemGrafting.hasGraftedFireResistant(st)) {
                return true;
            }
        }
        return original.call(item, source);
    }

    @Inject(method="playerTouch",at=@At("HEAD"),cancellable=true)
    private void above$beforeCarrierPickup(net.minecraft.world.entity.player.Player player,CallbackInfo ci) {
        if (com.abovethememe.core.dayun.SurfaceCarrier.beforePickup((ItemEntity)(Object)this,player)) ci.cancel();
    }

    @Inject(method="playerTouch",at=@At("RETURN"))
    private void above$afterCarrierPickup(net.minecraft.world.entity.player.Player player,CallbackInfo ci) {
        com.abovethememe.core.dayun.SurfaceCarrier.afterPickup((ItemEntity)(Object)this,player);
    }
}
