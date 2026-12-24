package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlinkTransfer;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.EntityBlockMiningHandler;
import com.abovethememe.core.conceptknife.EntityConceptRulesHandler;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Unique private int above$igniteDepth;

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="igniteForSeconds")
    private void above$hitFire(float seconds,Operation<Void> original) {
        if (com.abovethememe.core.conceptknife.HitEffects.fire((Entity)(Object)this,seconds)) return;
        above$igniteDepth++;
        try { original.call(seconds); }
        finally { above$igniteDepth--; }
    }

    @Inject(method="setRemainingFireTicks",at=@At("HEAD"),cancellable=true)
    private void above$directBurn(int ticks,CallbackInfo ci) {
        if (above$igniteDepth==0 && com.abovethememe.core.conceptknife.FlightImpact.burn((Entity)(Object)this,ticks))
            ci.cancel();
    }


    @Shadow
    public float fallDistance;

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="move")
    private void above$useTravel(net.minecraft.world.entity.MoverType kind,Vec3 delta,Operation<Void> original) {
        var entity=(Entity)(Object)this;
        if (com.abovethememe.core.dayun.SurfaceMotion.move(entity,kind,delta)) return;
        var motion=kind==net.minecraft.world.entity.MoverType.SELF
                ? com.abovethememe.core.conceptknife.HitEffects.motion(entity) : null;
        if (motion==null) original.call(kind,delta);
        else motion.travel(entity,delta,rest->original.call(kind,rest));
    }

    @org.spongepowered.asm.mixin.injection.ModifyVariable(
            method="setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V",at=@At("HEAD"),argsOnly=true)
    private Vec3 above$hitVelocity(Vec3 next) {
        var entity=(Entity)(Object)this;
        var motion=com.abovethememe.core.conceptknife.HitEffects.motion(entity);
        return motion==null ? next : motion.write(entity,next);
    }

    @WrapOperation(method={"push(DDD)V","addDeltaMovement"},at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private void above$addHitVelocity(Entity entity,Vec3 next,Operation<Void> original) {
        var motion=com.abovethememe.core.conceptknife.HitEffects.motion(entity);
        if (motion==null) original.call(entity,next);
        else motion.addition(()->original.call(entity,next));
    }

    // Entity.playSound becomes a positional event. Keep its actual emitter
    // for the duration of the call, even when two mobs overlap.
    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="playSound(Lnet/minecraft/sounds/SoundEvent;FF)V")
    private void above$hitEmitter(net.minecraft.sounds.SoundEvent sound,float volume,float pitch,Operation<Void> original) {
        var media=com.abovethememe.core.conceptknife.HitEffects.media();
        if (media==null) {
            original.call(sound,volume,pitch);
            return;
        }
        var old=media.swapEmitter((Entity)(Object)this);
        try { original.call(sound,volume,pitch); }
        finally { media.swapEmitter(old); }
    }

    @Unique
    private float abovethememe$savedWaterFallDist = -1.0f;

    @Unique
    private int abovethememe$waterFallDepth = 0;

    @WrapOperation(
            method = {"baseTick", "lavaHurt"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;fireImmune()Z")
    )
    private boolean abovethememe$bypassFireImmuneCheck(Entity instance, Operation<Boolean> original) {
        if (instance instanceof LivingEntity living && SeveredCapabilityProvider.get(living)
                .map(cap -> cap.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES))
                .orElse(false)) {
            return false;
        }
        return original.call(instance);
    }

    @Inject(method = "fireImmune", at = @At("HEAD"), cancellable = true)
    private void abovethememe$overrideFireImmune(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof LivingEntity living) {
            ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
            if (cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES)) {
                cir.setReturnValue(false);
                return;
            }
            if (cap != null && cap.hasBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES)) {
                var flags = cap.getBorrowedImmunityFlags();
                if (flags.isEmpty() || flags.contains("fire")) {
                    cir.setReturnValue(true);
                    return;
                }
            }
            for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                net.minecraft.world.item.ItemStack st = living.getItemBySlot(slot);
                if (!st.isEmpty() && com.abovethememe.core.conceptknife.ConceptItemGrafting.hasGraftedImmunityFlag(st, "fire")) {
                    cir.setReturnValue(true);
                    return;
                }
            }
        }
    }

    @Unique
    private boolean abovethememe$savingGravity;

    // Save vanilla/other mods' gravity, not our temporary view of it. Timers and traits
    // are serialized by their own capabilities and may expire after reload or rebirth.
    @WrapOperation(method = "saveWithoutId",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isNoGravity()Z"))
    private boolean abovethememe$saveBaseGravity(Entity entity, Operation<Boolean> original) {
        if (!(entity instanceof LivingEntity)) return original.call(entity);
        boolean wasSaving = abovethememe$savingGravity;
        abovethememe$savingGravity = true;
        try {
            return original.call(entity);
        } finally {
            abovethememe$savingGravity = wasSaving;
        }
    }

    @Inject(method="isInWall",at=@At("HEAD"),cancellable=true)
    private void above$surfaceIsNotSolidVolume(CallbackInfoReturnable<Boolean> cir) {
        if (com.abovethememe.core.dayun.SurfaceMotion.canOccupyFace((Entity)(Object)this))
            cir.setReturnValue(false);
    }

    @Inject(method = "isNoGravity", at = @At("HEAD"), cancellable = true)
    private void abovethememe$overrideNoGravity(CallbackInfoReturnable<Boolean> cir) {
        if (abovethememe$savingGravity) return;
        if ((Object) this instanceof LivingEntity living) {
            if (com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(living)
                    .map(c -> c.is2d()
                            && (c.getSurfaceMode() == com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.WALL_SPLAT
                            || (c.getSurfaceMode() == com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.SURFACE_CLING
                            && c.getAttachedFace() != net.minecraft.core.Direction.UP)))
                    .orElse(false)) {
                cir.setReturnValue(true);
                return;
            }
            boolean hasGraftedZeroG = false;
            for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                net.minecraft.world.item.ItemStack st = living.getItemBySlot(slot);
                if (!st.isEmpty() && com.abovethememe.core.conceptknife.ConceptItemGrafting.hasGraftedZeroGravityPhysics(st)) {
                    hasGraftedZeroG = true;
                    break;
                }
            }
            ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
            if (cap != null) {
                if (cap.getTimeFreezeTicks() > 0 || cap.getNoGravityOverrideTicks() > 0
                        || cap.hasBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS)
                        || hasGraftedZeroG) {
                    cir.setReturnValue(true);
                    return;
                }
                if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS)) {
                    cir.setReturnValue(false);
                }
            } else if (hasGraftedZeroG) {
                cir.setReturnValue(true);
            }
        }
    }

    @Inject(method = "makeStuckInBlock", at = @At("HEAD"), cancellable = true)
    private void abovethememe$bypassCobwebStuck(BlockState state, Vec3 multiplier, CallbackInfo ci) {
        if ((Object) this instanceof LivingEntity living) {
            if (state.is(Blocks.COBWEB) && EntityBlockMiningHandler.hasBlockSpecial(living, "cobweb")) {
                ci.cancel();
                return;
            }
            if (state.is(Blocks.POWDER_SNOW)
                    && com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(living)
                            .map(com.abovethememe.capability.flat2d.IFlat2dCapability::is2d)
                            .orElse(false)) {
                ci.cancel();
            }
        }
    }

    @Inject(method = "dampensVibrations()Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$flat2dWoolSculkMute(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof LivingEntity living) {
            var flatCap = com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(living).orElse(null);
            if (flatCap != null && flatCap.is2d()
                    && flatCap.getSurfaceMode() == com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.SURFACE_CLING
                    && com.abovethememe.core.dayun.Flat2dSurfaceMatrix.blocksSculkVibration(
                            living.level(), flatCap.getAttachedBlockPos())) {
                cir.setReturnValue(true);
            }
        }
    }

    @Inject(method = "isInvulnerableTo", at = @At("HEAD"), cancellable = true)
    private void abovethememe$overrideInvulnerable(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof LivingEntity living && living.isAlive() && !living.isRemoved()) {
            if (living instanceof Player p && (p.isSpectator() || p.isCreative() || p.getAbilities().invulnerable)) {
                return;
            }
            SeveredCapabilityProvider.get(living).ifPresent(cap -> {
                if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES)) {
                    cir.setReturnValue(false);
                }
            });
        }
    }

    @Inject(method = "lavaHurt()V", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severLavaBurn(CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        AABB box = self.getBoundingBox().inflate(0.05);
        if (BlockMechanicManager.hasFlagInBox(self.level(), box, BlockMechanicManager.BLOCK_BURN)) {
            ci.cancel();
            return;
        }
        if (self instanceof ItemEntity && BlockMechanicManager.hasFlagInBox(self.level(), box, BlockMechanicManager.BLOCK_LAVA_DESTROY_ITEMS)) {
            ci.cancel();
        }
    }

    @Inject(method = "extinguishFire()V", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severWaterExtinguishSound(CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        AABB box = self.getBoundingBox().inflate(0.05);
        if (self.isInWaterRainOrBubble()
                && (BlockMechanicManager.hasFlagInBox(self.level(), box, BlockMechanicManager.BLOCK_WATER_EXTINGUISH)
                || BlockMechanicManager.hasGraftFlagInBox(self.level(), box, BlockMechanicManager.GRAFT_BURN))) {
            ci.cancel();
        }
    }

    @Inject(method = "clearFire()V", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severWaterExtinguish(CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (!self.isInWater() || self.fireImmune() || !self.isAlive()) {
            return;
        }
        if (self instanceof LivingEntity le && LivingLiquefactionHandler.getLiquidForm(le) == LivingLiquefactionHandler.LIQUID_WATER) {
            return;
        }
        AABB box = self.getBoundingBox().inflate(0.05);
        if (BlockMechanicManager.hasFlagInBox(self.level(), box, BlockMechanicManager.BLOCK_WATER_EXTINGUISH)
                || BlockMechanicManager.hasGraftFlagInBox(self.level(), box, BlockMechanicManager.GRAFT_BURN)) {
            ci.cancel();
        }
    }

    @Unique
    private void abovethememe$pushWaterFallGuard() {
        Entity self = (Entity) (Object) this;
        if (this.abovethememe$waterFallDepth == 0) {
            if (this.fallDistance > 0.0f
                    && BlockMechanicManager.hasFlagInBox(self.level(), self.getBoundingBox().inflate(0.05), BlockMechanicManager.BLOCK_WATER_CUSHION)) {
                this.abovethememe$savedWaterFallDist = this.fallDistance;
            } else {
                this.abovethememe$savedWaterFallDist = -1.0f;
            }
        }
        this.abovethememe$waterFallDepth++;
    }

    @Unique
    private void abovethememe$popWaterFallGuard() {
        if (this.abovethememe$savedWaterFallDist > 0.0f) {
            this.fallDistance = Math.max(this.fallDistance, this.abovethememe$savedWaterFallDist);
        }
        this.abovethememe$waterFallDepth = Math.max(0, this.abovethememe$waterFallDepth - 1);
        if (this.abovethememe$waterFallDepth == 0) {
            this.abovethememe$savedWaterFallDist = -1.0f;
        }
    }

    @Inject(method = "updateInWaterStateAndDoFluidPushing()Z", at = @At("HEAD"))
    private void abovethememe$preFluidPush(CallbackInfoReturnable<Boolean> cir) {
        abovethememe$pushWaterFallGuard();
    }

    @Inject(method = "updateInWaterStateAndDoFluidPushing()Z", at = @At("RETURN"))
    private void abovethememe$postFluidPush(CallbackInfoReturnable<Boolean> cir) {
        abovethememe$popWaterFallGuard();
    }

    @Inject(method = "updateInWaterStateAndDoWaterCurrentPushing()V", at = @At("HEAD"))
    private void abovethememe$preWaterCurrentPush(CallbackInfo ci) {
        abovethememe$pushWaterFallGuard();
    }

    @Inject(method = "updateInWaterStateAndDoWaterCurrentPushing()V", at = @At("RETURN"))
    private void abovethememe$postWaterCurrentPush(CallbackInfo ci) {
        abovethememe$popWaterFallGuard();
    }

    @WrapOperation(method = "push(Lnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;push(DDD)V"))
    private void above$witnessPush(Entity target,double x,double y,double z,Operation<Void> push,Entity other) {
        var before=target.getDeltaMovement();
        push.call(target,x,y,z);
        Entity self=(Entity)(Object)this;
        if (!target.level().isClientSide && target instanceof LivingEntity victim
                && (target==self?other:self) instanceof LivingEntity source)
            com.abovethememe.core.sin.KindnessHistory.contact(source,victim,before);
    }

    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void abovethememe$liquidPassThroughPush(Entity other, CallbackInfo ci) {
        if (((Object) this instanceof LivingEntity selfLiving && LivingLiquefactionHandler.isActivelyLiquefied(selfLiving))
                || (other instanceof LivingEntity otherLiving && LivingLiquefactionHandler.isActivelyLiquefied(otherLiving))) {
            ci.cancel();
        }
    }

    @Inject(method = "getBlockSpeedFactor", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severHoneySpeedFactor(CallbackInfoReturnable<Float> cir) {
        Entity self = (Entity) (Object) this;
        if (self.level() == null) {
            return;
        }
        BlockPos below = BlockPos.containing(self.getX(), self.getBoundingBox().minY - 0.5000001, self.getZ());
        if (BlockMechanicManager.hasFlag(self.level(), below, BlockMechanicManager.BLOCK_STICKY)
                || BlockMechanicManager.hasFlag(self.level(), self.getOnPos(), BlockMechanicManager.BLOCK_STICKY)
                || BlockMechanicManager.hasFlag(self.level(), self.blockPosition(), BlockMechanicManager.BLOCK_STICKY)) {
            cir.setReturnValue(1.0f);
            return;
        }
        // Severing Soul Sand BLOCK_SPECIAL removes Soul Sand slowdown
        if ((self.level().getBlockState(below).getBlock() instanceof net.minecraft.world.level.block.SoulSandBlock
                && BlockMechanicManager.hasFlag(self.level(), below, BlockMechanicManager.BLOCK_SPECIAL))
                || (self.level().getBlockState(self.getOnPos()).getBlock() instanceof net.minecraft.world.level.block.SoulSandBlock
                && BlockMechanicManager.hasFlag(self.level(), self.getOnPos(), BlockMechanicManager.BLOCK_SPECIAL))) {
            cir.setReturnValue(1.0f);
        }
    }

    @Inject(method = "getBlockJumpFactor", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severHoneyJumpFactor(CallbackInfoReturnable<Float> cir) {
        Entity self = (Entity) (Object) this;
        if (self.level() == null) {
            return;
        }
        BlockPos below = BlockPos.containing(self.getX(), self.getBoundingBox().minY - 0.5000001, self.getZ());
        if (BlockMechanicManager.hasFlag(self.level(), below, BlockMechanicManager.BLOCK_STICKY)
                || BlockMechanicManager.hasFlag(self.level(), self.getOnPos(), BlockMechanicManager.BLOCK_STICKY)
                || BlockMechanicManager.hasFlag(self.level(), self.blockPosition(), BlockMechanicManager.BLOCK_STICKY)) {
            cir.setReturnValue(1.0f);
        }
    }

    @Inject(method = "walkingStepSound", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severWalkingStepSound(net.minecraft.core.BlockPos pos, BlockState state, CallbackInfo ci) {
        if (EntityConceptRulesHandler.isSilentFootstepsActive((Entity) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "playStepSound", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severStepSound(net.minecraft.core.BlockPos pos, BlockState state, CallbackInfo ci) {
        if (EntityConceptRulesHandler.isSilentFootstepsActive((Entity) (Object) this)) {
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
    private void abovethememe$blockPrisonTeleportPos(double x, double y, double z, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (self.level() == null) {
            return;
        }
        if (VoidPrisonManager.shouldBlockDirectTeleport(self, x, y, z, self.level().dimension())) {
            ci.cancel();
        }
    }

    @Inject(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockPrisonTeleportLevel(net.minecraft.server.level.ServerLevel level,
                                                       double x, double y, double z,
                                                       java.util.Set<net.minecraft.world.entity.RelativeMovement> rel,
                                                       float yRot, float xRot,
                                                       CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (level == null && self.level() == null) {
            return;
        }
        // In 1.20.1 these arguments are absolute. Relative flags only affect client packet encoding.
        if (VoidPrisonManager.shouldBlockDirectTeleport(self, x, y, z,
                level != null ? level.dimension() : self.level().dimension())) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "changeDimension(Lnet/minecraft/world/level/portal/DimensionTransition;)Lnet/minecraft/world/entity/Entity;",
            at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void abovethememe$blockPrisonChangeDim(net.minecraft.world.level.portal.DimensionTransition transition,
                                                   CallbackInfoReturnable<Entity> cir) {
        Entity self = (Entity) (Object) this;
        if (self.level() != null && !self.level().isClientSide && self.isAlive() && !VoidPrisonManager.isInternalClamp()
                && VoidPrisonManager.isImprisoned(self.getUUID())) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "canChangeDimensions(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/Level;)Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockPrisonCanChangeDim(CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (self.level() != null && !self.level().isClientSide && self.isAlive() && !VoidPrisonManager.isInternalClamp()
                && VoidPrisonManager.isImprisoned(self.getUUID())) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "setPos(DDD)V", at = @At("TAIL"))
    private void abovethememe$clampPrisonSetPos(double x, double y, double z, CallbackInfo ci) {
        if (VoidPrisonManager.hasActivePrisons()) {
            VoidPrisonManager.onEntitySetPos((Entity) (Object) this, x, y, z);
        }
    }

    @org.spongepowered.asm.mixin.injection.ModifyVariable(method="load",at=@At("HEAD"),argsOnly=true)
    private net.minecraft.nbt.CompoundTag abovethememe$legacyData(net.minecraft.nbt.CompoundTag saved) {
        return com.abovethememe.port.Attachments.upgradeEntity(saved);
    }
}
