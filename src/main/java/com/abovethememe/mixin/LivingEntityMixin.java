package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlinkTransfer;

import com.abovethememe.core.conceptknife.HitEffects;
import com.abovethememe.core.conceptknife.HitMotion;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;

import com.abovethememe.core.conceptknife.FlightInheritance;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;

import com.abovethememe.core.conceptknife.BorrowedEquipment;

import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockPhysicsTraitHandler;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.BorrowedUseAccess;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.KnifeCombatMemory;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.conceptknife.UseEmissions;
import com.abovethememe.core.kindness.KindnessDamageGuard;
import com.abovethememe.registry.ModDamageTypes;
import com.abovethememe.util.LivingEntityJumpAccessor;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin implements LivingEntityJumpAccessor, BorrowedUseAccess {
    @org.spongepowered.asm.mixin.injection.ModifyConstant(method="getJumpPower",
            constant=@org.spongepowered.asm.mixin.injection.Constant(floatValue=.42f))
    private float oob$jumpStrength(float vanilla) {
        if ((Object)this instanceof net.minecraft.world.entity.player.Player player) {
            var jump = player.getAttribute(com.abovethememe.core.authorbrush.WrittenMotion.JUMP);
            if (jump != null) return (float)jump.getValue();
        }
        return vanilla;
    }

    @WrapMethod(method="randomTeleport(DDDZ)Z")
    private boolean above$randomBlink(double x,double y,double z,boolean particles,Operation<Boolean> original) {
        return BlinkTransfer.random((LivingEntity)(Object)this,x,y,z,particles,()->original.call(x,y,z,particles));
    }

    @WrapMethod(method="heal")
    private void above$directHeal(float amount,Operation<Void> original) {
        HitEffects.heal((LivingEntity)(Object)this,amount,()->original.call(amount));
    }

    @WrapMethod(method="knockback")
    private void above$hitPush(double strength,double x,double z,Operation<Void> original) {
        var entity=(LivingEntity)(Object)this;
        int sign=HitEffects.pushSign(entity,strength,x,z);
        if (sign==0) return;
        var motion=HitEffects.motion(entity);
        if (motion==null) original.call(strength,sign*x,sign*z);
        else motion.knockback(()->original.call(strength,sign*x,sign*z));
    }

    @WrapMethod(method="hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z")
    private boolean above$afterHitMotion(DamageSource source,float damage,Operation<Boolean> original) {
        var victim=(LivingEntity)(Object)this;
        return HitEffects.damage(victim,source,damage,()->HitMotion.damage(victim,source,()->original.call(source,damage)));
    }

    @Inject(method="die", at=@At("TAIL"))
    private void above$passOnLivingEntity(net.minecraft.world.damagesource.DamageSource source,CallbackInfo ci) {
        com.abovethememe.core.conceptknife.ActionInheritance.died((LivingEntity)(Object)this);
    }

    // A locally animated item can predict another status on the same frame as
    // the server removes it. Keep effect mutations authoritative without disabling
    // the source mod's render, sound, and particle callbacks.
    @com.llamalad7.mixinextras.injector.ModifyReturnValue(method="getMainHandItem",at=@At("RETURN"))
    private ItemStack above$combatItem(ItemStack held) {
        return com.abovethememe.core.conceptknife.PlayerMeleeSkill.eventHand((LivingEntity)(Object)this,held);
    }

    @Inject(method="addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at=@At("HEAD"),cancellable=true)
    private void abovethememe$serverStatus(MobEffectInstance effect, Entity source, CallbackInfoReturnable<Boolean> cir) {
        if (BorrowedEquipment.clientCallback() || HitEffects.blockStatus((LivingEntity)(Object)this,effect,source))
            cir.setReturnValue(false);
    }

    @Inject(method="addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at=@At("RETURN"))
    private void above$learnStatus(MobEffectInstance effect,Entity source,CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) HitEffects.applied((LivingEntity)(Object)this,effect,source,false);
    }

    @Inject(method="forceAddEffect",at=@At("HEAD"),cancellable=true)
    private void abovethememe$serverForcedStatus(MobEffectInstance effect,Entity source,CallbackInfo ci) {
        if (BorrowedEquipment.clientCallback() || HitEffects.blockStatus((LivingEntity)(Object)this,effect,source))
            ci.cancel();
    }

    @Inject(method="forceAddEffect",at=@At("RETURN"))
    private void above$learnForcedStatus(MobEffectInstance effect,Entity source,CallbackInfo ci) {
        LivingEntity recipient=(LivingEntity)(Object)this;
        if (recipient.getEffect(effect.getEffect())==effect) HitEffects.applied(recipient,effect,source,true);
    }

    @Inject(method={"removeEffect","removeAllEffects"},at=@At("HEAD"),cancellable=true)
    private void abovethememe$serverStatusRemoval(CallbackInfoReturnable<Boolean> cir) {
        if (BorrowedEquipment.clientCallback()) cir.setReturnValue(false);
    }

    @Inject(method="removeEffectNoUpdate",at=@At("HEAD"),cancellable=true)
    private void abovethememe$serverSilentRemoval(CallbackInfoReturnable<MobEffectInstance> cir) {
        if (BorrowedEquipment.clientCallback()) cir.setReturnValue(null);
    }

    @org.spongepowered.asm.mixin.injection.ModifyArg(method="getDamageAfterMagicAbsorb", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getDamageProtection(Ljava/lang/Iterable;Lnet/minecraft/world/damagesource/DamageSource;)I"),index=0)
    private Iterable<ItemStack> abovethememe$enchantedArmor(Iterable<ItemStack> armor) {
        return com.abovethememe.core.conceptknife.EnchantmentInheritance.slots((LivingEntity)(Object)this,armor);
    }

    @Shadow protected ItemStack useItem;
    @Shadow protected int useItemRemaining;
    @Shadow protected abstract void setLivingEntityFlag(int mask, boolean value);
    @Shadow protected abstract void updateUsingItem(ItemStack stack);

    // A purely cosmetic hold gives an inert stack a starting countdown only.
    // Report elapsed ticks to both the standard arm model and other renderers.
    @Inject(method="getTicksUsingItem",at=@At("RETURN"),cancellable=true)
    private void above$poseTime(CallbackInfoReturnable<Integer> cir) {
        if (useItemRemaining>0 && cir.getReturnValueI()==-useItemRemaining
                && com.abovethememe.core.conceptknife.ItemLooks.styled(useItem,(LivingEntity)(Object)this))
            cir.setReturnValue(Math.max(0,72000-useItemRemaining));
    }

    @Override
    public void abovethememe$useStack(ItemStack stack) {
        useItem = stack;
    }

    @Override
    public void abovethememe$channel(ItemStack stack, int remaining) {
        useItem = stack;
        useItemRemaining = remaining;
        setLivingEntityFlag(2, false);
        setLivingEntityFlag(1, !stack.isEmpty());
    }

    @Override
    public void abovethememe$advanceChannel() {
        updateUsingItem(useItem);
    }

    @Shadow
    public abstract float getHealth();

    @Shadow
    protected boolean jumping;

    @Override
    public boolean abovethememe$isJumping() {
        return this.jumping;
    }

    @WrapOperation(
            method = "travel",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFriction(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;)F", remap = false),
            require = 0
    )
    private float abovethememe$wrapBlockFriction(net.minecraft.world.level.block.state.BlockState state,
                                                 net.minecraft.world.level.LevelReader level,
                                                 net.minecraft.core.BlockPos pos,
                                                 @javax.annotation.Nullable Entity entity,
                                                 Operation<Float> original) {
        return BlockPhysicsTraitHandler.getEffectiveBlockFriction(state, level, pos, entity, original.call(state, level, pos, entity));
    }

    @Inject(method = "travel", at = @At("HEAD"))
    private void abovethememe$weightlessPhysicsControl(Vec3 travelVector, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof Player player && !player.getAbilities().flying) {
            if (!player.isInWater() && !player.isInLava() && !player.onGround()) {
                boolean hasPhys = SeveredCapabilityProvider.get(player)
                        .map(c -> c.hasBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS))
                        .orElse(false);
                if (!hasPhys) {
                    for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                        ItemStack st = player.getItemBySlot(slot);
                        if (!st.isEmpty() && ConceptItemGrafting.hasGraftedZeroGravityPhysics(st)) {
                            hasPhys = true;
                            break;
                        }
                    }
                }
                if (hasPhys) {
                    player.fallDistance = 0.0f;
                    if (player.level().isClientSide) {
                        Vec3 v = player.getDeltaMovement();
                        double nextY;
                        if (this.jumping) {
                            nextY = Math.min(0.32, Math.max(v.y, 0.22));
                        } else if (player.isShiftKeyDown()) {
                            nextY = Math.max(-0.32, Math.min(v.y, -0.22));
                        } else {
                            nextY = Math.abs(v.y) < 0.025 ? 0.0 : v.y * 0.72;
                        }
                        player.setDeltaMovement(v.x, nextY, v.z);
                    }
                }
            }
            if (player.isInLava() && LivingLiquefactionHandler.getLiquidForm(player) == LivingLiquefactionHandler.LIQUID_LAVA
                    && LivingLiquefactionHandler.isActivelyLiquefied(player)) {
                Vec3 v = player.getDeltaMovement();
                double ny = this.jumping ? Math.max(v.y, 0.14) : (player.isShiftKeyDown() ? Math.min(v.y, -0.10) : v.y);
                player.setDeltaMovement(Math.max(-0.42, Math.min(0.42, v.x * 1.15)), ny, Math.max(-0.42, Math.min(0.42, v.z * 1.15)));
            }
        }
    }

    @WrapOperation(
            method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;canBeAffected(Lnet/minecraft/world/effect/MobEffectInstance;)Z")
    )
    private boolean abovethememe$bypassCanBeAffected(LivingEntity instance, MobEffectInstance effect,
            Operation<Boolean> original, MobEffectInstance incoming, @javax.annotation.Nullable Entity source) {
        if (KnifeCombatMemory.deniedBySource(instance, effect, source)) return false;
        if (SeveredCapabilityProvider.get(instance)
                .map(cap -> cap.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES))
                .orElse(false)) {
            return true;
        }
        if (source == null || instance.level().isClientSide || instance.getLastHurtByMob() == null) {
            return original.call(instance, effect);
        }
        var previous = KnifeCombatMemory.enterAttributedEffect(effect);
        try {
            return original.call(instance, effect);
        } finally {
            KnifeCombatMemory.restoreAttributedEffect(previous);
        }
    }

    @WrapOperation(
            method = "aiStep()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isSensitiveToWater()Z"),
            require = 0
    )
    private boolean abovethememe$wrapWaterSensitive(LivingEntity instance, Operation<Boolean> original) {
        if (!instance.isInWaterRainOrBubble()) {
            return false;
        }
        if (NativeMobMechanicEngine.hasSeveredBio(instance, NativeMobMechanicEngine.BIO_WATER_SENSITIVE)) {
            return false;
        }
        if (NativeMobMechanicEngine.hasBioPassiveOrGrafted(instance, NativeMobMechanicEngine.BIO_WATER_SENSITIVE)) {
            return true;
        }
        return original.call(instance);
    }

    @Inject(method = "canBreatheUnderwater()Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$overrideUnderwaterBreath(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (NativeMobMechanicEngine.hasSeveredBio(self, NativeMobMechanicEngine.BIO_AQUATIC)) {
            cir.setReturnValue(false);
        } else if (NativeMobMechanicEngine.hasBioPassiveOrGrafted(self, NativeMobMechanicEngine.BIO_AQUATIC)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "isPushable()Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$liquidNonPushableLiving(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (LivingLiquefactionHandler.isActivelyLiquefied(self)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "doPush(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void abovethememe$liquidNoDoPush(Entity other, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (LivingLiquefactionHandler.isActivelyLiquefied(self)
                || (other instanceof LivingEntity otherLiving && LivingLiquefactionHandler.isActivelyLiquefied(otherLiving))) {
            ci.cancel();
        }
    }

    @Inject(method = "onClimbable()Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severNonSpiderClimber(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof Player) && NativeMobMechanicEngine.hasSeveredBio(self, NativeMobMechanicEngine.BIO_WALL_CLIMB)) {
            cir.setReturnValue(false);
            return;
        }
        if (BlockMechanicManager.hasFlag(self.level(), self.blockPosition(), BlockMechanicManager.BLOCK_SPECIAL)) {
            net.minecraft.world.level.block.state.BlockState feetState = self.level().getBlockState(self.blockPosition());
            if (feetState.is(net.minecraft.tags.BlockTags.CLIMBABLE)) {
                cir.setReturnValue(false);
            }
        }
    }

    @Inject(method = "canBeAffected", at = @At("HEAD"), cancellable = true)
    private void abovethememe$overridePotionImmunity(MobEffectInstance effect, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        SeveredCapabilityProvider.get(self).ifPresent(cap -> {
            if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES)) {
                cir.setReturnValue(true);
            }
        });
    }

    @Inject(method = "actuallyHurt", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockKindnessHurt(DamageSource source, float amount, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level() == null || self.level().isClientSide) {
            return;
        }
        if (SeveredCapabilityProvider.get(self).map(c -> c.getDesktopWalkTicks() > 0).orElse(false)) {
            ci.cancel();
            return;
        }
        if (source.typeHolder().unwrapKey().map(k -> k.equals(ModDamageTypes.OVER_KINDNESS)).orElse(false)) {
            return;
        }
        if (KindnessDamageGuard.isKindnessAttacker(source.getEntity(), source.getDirectEntity())) {
            KindnessCapabilityProvider.get(self).ifPresent(cap -> cap.setProtectHurtUntilTick(self.level().getGameTime() + 2));
            ci.cancel();
        }
    }

    @Inject(method = "setHealth", at = @At("HEAD"), cancellable = true)
    private void abovethememe$guardSetHealthWindow(float newHealth, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level() == null || self.level().isClientSide) {
            return;
        }
        if (newHealth > 0.0f && self.getPersistentData().getBoolean("abovethememe:sever_killed")) {
            ci.cancel();
            return;
        }
        boolean allowSeverBypass = SeveredCapabilityProvider.get(self)
                .map(cap -> self.level().getGameTime() <= cap.getBypassDamageCapUntilTick())
                .orElse(false);
        if (allowSeverBypass) {
            return;
        }
        if (newHealth < this.getHealth() && SeveredCapabilityProvider.get(self).map(c -> c.getDesktopWalkTicks() > 0).orElse(false)) {
            ci.cancel();
            return;
        }
        if (newHealth < this.getHealth()) {
            KindnessCapabilityProvider.get(self).ifPresent(cap -> {
                if (!cap.isAllowOverKindnessDeath() && self.level().getGameTime() <= cap.getProtectHurtUntilTick()) {
                    ci.cancel();
                }
            });
        }
    }

    @WrapOperation(method="updateFallFlying", at=@At(value="INVOKE",remap=false,
            target="Lnet/minecraft/world/item/ItemStack;canElytraFly(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean abovethememe$wrapCanElytraFly(ItemStack chest, LivingEntity pilot, Operation<Boolean> op,
                                                 @Share("flight") LocalRef<FlightInheritance> flight) {
        if (op.call(chest,pilot)) return true;
        flight.set(FlightInheritance.select(pilot));
        return flight.get()!=null;
    }

    @WrapOperation(method="updateFallFlying", at=@At(value="INVOKE",remap=false,
            target="Lnet/minecraft/world/item/ItemStack;elytraFlightTick(Lnet/minecraft/world/entity/LivingEntity;I)Z"))
    private boolean abovethememe$wrapElytraFlightTick(ItemStack chest, LivingEntity pilot, int flightTicks,
                                                    Operation<Boolean> op, @Share("flight") LocalRef<FlightInheritance> flight) {
        return flight.get()==null ? op.call(chest,pilot,flightTicks) : flight.get().tick(flightTicks);
    }

    @Inject(method="swing(Lnet/minecraft/world/InteractionHand;Z)V",at=@At("HEAD"),cancellable=true)
    private void abovethememe$virtualSwing(net.minecraft.world.InteractionHand hand, boolean broadcast, CallbackInfo ci) {
        if (com.abovethememe.core.conceptknife.BorrowedItemCallbacks.swing((LivingEntity)(Object)this,hand)) ci.cancel();
    }

    @WrapOperation(
            method = "swing(Lnet/minecraft/world/InteractionHand;Z)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;onEntitySwing(Lnet/minecraft/world/entity/LivingEntity;)Z", remap = false),
            require = 0
    )
    private boolean abovethememe$bypassSeveredEntitySwing(ItemStack stack, LivingEntity entity, Operation<Boolean> original) {
        if (!ConceptItemGrafting.isInItemPowerProxy() && ConceptItemGrafting.hasGraftedItemPower(stack)) {
            if (ConceptItemGrafting.executeGraftedEntitySwing(entity, stack)) {
                return true;
            }
        }
        if (ItemMechanicInspector.isSpecialSevered(stack)) {
            return false;
        }
        return UseEmissions.gesture(stack,entity,UseEmissions.Gesture.SWING,null,null,
                ()->original.call(stack, entity));
    }

    @Inject(method = "addEatEffect(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$filterSeveredFoodEffects(ItemStack stack, Level level, LivingEntity living, CallbackInfo ci) {
        boolean hasGraftedEffs = !ConceptItemGrafting.getGraftedEffectSpecs(stack).isEmpty();
        if (!ItemMechanicInspector.hasSeveredFoodEffects(stack)) {
            if (hasGraftedEffs && !level.isClientSide && stack.isEdible()) {
                ConceptItemGrafting.applyAllGraftedEffectsOnConsume(level, living, stack);
            }
            return;
        }
        ci.cancel();
        if (level.isClientSide || !stack.isEdible()) {
            return;
        }
        FoodProperties food = stack.getFoodProperties(living);
        if (food != null) {
            java.util.Set<Integer> severedIdx = ItemMechanicInspector.getSeveredFoodEffectIndices(stack);
            var list = food.getEffects();
            for (int i = 0; i < list.size(); i++) {
                if (severedIdx.contains(i)) {
                    continue;
                }
                var pair = list.get(i);
                MobEffectInstance inst = pair.getFirst();
                if (inst != null && level.random.nextFloat() < pair.getSecond()) {
                    living.addEffect(new MobEffectInstance(inst));
                }
            }
        }
        if (hasGraftedEffs) {
            ConceptItemGrafting.applyAllGraftedEffectsOnConsume(level, living, stack);
        }
    }

    @Inject(method = "randomTeleport(DDDZ)Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockPrisonRandomTeleport(double x, double y, double z, boolean showParticles,
                                                        CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level() != null && VoidPrisonManager.shouldBlockDirectTeleport(self, x, y, z, self.level().dimension())) {
            cir.setReturnValue(false);
        }
    }
}
