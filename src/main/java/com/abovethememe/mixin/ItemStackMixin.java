package com.abovethememe.mixin;

import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {

    @Inject(method = "hasFoil", at = @At("HEAD"), cancellable = true)
    private void abovethememe$conceptBladeGlint(CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (ConceptBladeAttachment.isAttached(self) || ConceptItemGrafting.hasGraftedFoil(self)) {
            cir.setReturnValue(true);
        } else if (ItemMechanicInspector.isFoilSevered(self) || ItemMechanicInspector.isSpecialSevered(self)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getMaxStackSize()I", at = @At("HEAD"), cancellable = true)
    private void abovethememe$overrideMaxStackSize(CallbackInfoReturnable<Integer> cir) {
        ItemStack self = (ItemStack) (Object) this;
        int graftedMax = ConceptItemGrafting.getGraftedMaxStackSize(self);
        if (graftedMax > 0) {
            cir.setReturnValue(graftedMax);
            return;
        }
        if (ItemMechanicInspector.isMaxStackSevered(self)) {
            cir.setReturnValue(1);
        }
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockSeveredUse(Level level, Player player, InteractionHand hand,
                                              CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (AuthorAnnotationManager.isEdibleOverride(self)) {
            player.startUsingItem(hand);
            cir.setReturnValue(InteractionResultHolder.consume(self));
            return;
        }
        if (!ConceptItemGrafting.hasGraftedFood(self)
                && !ConceptItemGrafting.isInItemPowerProxy()
                && (ConceptItemGrafting.hasGraftedItemPower(self) || ConceptItemGrafting.hasLegacyBuffSpecial(self))) {
            InteractionResultHolder<ItemStack> res = ConceptItemGrafting.executeGraftedUse(level, player, hand, self);
            if (res.getResult().consumesAction() || player.isUsingItem()) {
                cir.setReturnValue(res);
                return;
            }
        }
        if (self.isEdible() && !ItemMechanicInspector.isFoodSevered(self)) {
            if (ConceptItemGrafting.hasGraftedAlwaysEat(self)) {
                player.startUsingItem(hand);
                cir.setReturnValue(InteractionResultHolder.consume(self));
                return;
            }
            if (ItemMechanicInspector.isAlwaysEatSevered(self) && !player.canEat(false)) {
                cir.setReturnValue(InteractionResultHolder.fail(self));
                return;
            }
        }
        if (ItemMechanicInspector.isSpecialSevered(self) && !ConceptItemGrafting.hasGraftedFood(self)) {
            cir.setReturnValue(InteractionResultHolder.pass(self));
        }
    }

    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockSeveredUseOn(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)
                && context.getPlayer() != null) {
            InteractionResult res = ConceptItemGrafting.executeGraftedUseOn(context, self);
            if (res.consumesAction()) {
                cir.setReturnValue(res);
                return;
            }
        }
        if (ItemMechanicInspector.isSpecialSevered(self)) {
            cir.setReturnValue(InteractionResult.PASS);
        }
    }

    @Inject(method = "onItemUseFirst", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void abovethememe$blockSeveredUseFirst(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)
                && context.getPlayer() != null) {
            InteractionResult res = ConceptItemGrafting.executeGraftedUseFirst(context, self);
            if (res.consumesAction()) {
                cir.setReturnValue(res);
                return;
            }
        }
        if (ItemMechanicInspector.isSpecialSevered(self)) {
            cir.setReturnValue(InteractionResult.PASS);
        }
    }

    @Inject(method = "interactLivingEntity", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockSeveredInteractLiving(Player player, LivingEntity entity, InteractionHand hand,
                                                         CallbackInfoReturnable<InteractionResult> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)) {
            InteractionResult res = ConceptItemGrafting.executeGraftedInteractLiving(player, entity, hand, self);
            if (res.consumesAction()) {
                cir.setReturnValue(res);
                return;
            }
        }
        if (ItemMechanicInspector.isSpecialSevered(self)) {
            cir.setReturnValue(InteractionResult.PASS);
        }
    }

    @Inject(method = "releaseUsing", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockSeveredReleaseUsing(Level level, LivingEntity entity, int timeLeft, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)
                && ConceptItemGrafting.getGraftedProxyUseDuration(self) > 0) {
            ConceptItemGrafting.executeGraftedReleaseUsing(level, entity, self, timeLeft);
            ci.cancel();
            return;
        }
        if (ItemMechanicInspector.isSpecialSevered(self)) {
            ci.cancel();
        }
    }

    @Inject(method = "onUseTick", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockSeveredUseTick(Level level, LivingEntity entity, int remainingTicks, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (!ConceptItemGrafting.hasGraftedFood(self)
                && !ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)
                && ConceptItemGrafting.getGraftedProxyUseDuration(self) > 0) {
            ConceptItemGrafting.executeGraftedUseTick(level, entity, self, remainingTicks);
            ci.cancel();
            return;
        }
        if (ItemMechanicInspector.isSpecialSevered(self) && !ConceptItemGrafting.hasGraftedFood(self)) {
            ci.cancel();
        }
    }

    @Inject(method = "hurtEnemy", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockSeveredHurtEnemy(LivingEntity target, Player attacker, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)) {
            ConceptItemGrafting.executeGraftedHurtEnemy(target, attacker, self);
        }
        if (ItemMechanicInspector.isSpecialSevered(self)) {
            ci.cancel();
        }
    }

    @Inject(method = "inventoryTick", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockSeveredInventoryTick(Level level, Entity entity, int slotId, boolean isSelected, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (self.hasTag() && self.getTag().contains(ConceptItemGrafting.TAG_GRAFTED_TRAITS)
                && !level.isClientSide
                && !ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)) {
            ConceptItemGrafting.executeGraftedInventoryTick(level, entity, self, slotId, isSelected);
        }
        if (ItemMechanicInspector.isSpecialSevered(self)) {
            ci.cancel();
        }
    }

    @Inject(method = "getDestroySpeed", at = @At("HEAD"), cancellable = true)
    private void abovethememe$neutralizeSeveredDestroySpeed(BlockState state, CallbackInfoReturnable<Float> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (ItemMechanicInspector.isSpecialSevered(self)) {
            cir.setReturnValue(1.0f);
        }
    }

    @Inject(method = "isCorrectToolForDrops", at = @At("HEAD"), cancellable = true)
    private void abovethememe$neutralizeSeveredCorrectTool(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (ItemMechanicInspector.isSpecialSevered(self)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getAttributeModifiers", at = @At("HEAD"), cancellable = true)
    private void abovethememe$stripSeveredAttributeModifiers(EquipmentSlot slot,
                                                             CallbackInfoReturnable<Multimap<Attribute, AttributeModifier>> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (ItemMechanicInspector.isSpecialSevered(self)) {
            cir.setReturnValue(ConceptItemGrafting.buildGraftedOnlyAttributeMap(self, slot));
        }
    }

    @Inject(method = "getUseAnimation", at = @At("HEAD"), cancellable = true)
    private void abovethememe$graftedFoodUseAnim(CallbackInfoReturnable<UseAnim> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (ConceptItemGrafting.hasGraftedFood(self) || AuthorAnnotationManager.isEdibleOverride(self)) {
            cir.setReturnValue(UseAnim.EAT);
        } else if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)) {
            UseAnim anim = ConceptItemGrafting.getGraftedProxyUseAnim(self);
            if (anim != UseAnim.NONE) {
                cir.setReturnValue(anim);
            }
        }
    }

    @Inject(method = "getUseDuration", at = @At("HEAD"), cancellable = true)
    private void abovethememe$graftedFoodUseDuration(CallbackInfoReturnable<Integer> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (ConceptItemGrafting.hasGraftedFood(self) || AuthorAnnotationManager.isEdibleOverride(self)) {
            cir.setReturnValue(24);
        } else if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)) {
            int dur = ConceptItemGrafting.getGraftedProxyUseDuration(self);
            if (dur > 0) {
                cir.setReturnValue(dur);
            }
        }
    }

    @Inject(method = "finishUsingItem", at = @At("HEAD"), cancellable = true)
    private void abovethememe$graftedFoodFinishUse(Level level, LivingEntity entity, CallbackInfoReturnable<ItemStack> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (AuthorAnnotationManager.isEdibleOverride(self)) {
            cir.setReturnValue(AuthorAnnotationManager.finishEatingAnnotatedItem(level, entity, self));
            return;
        }
        if (ConceptItemGrafting.hasGraftedFood(self) && entity instanceof Player player) {
            cir.setReturnValue(ConceptItemGrafting.finishEatingGraftedFood(level, player, self));
        } else if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)
                && ConceptItemGrafting.getGraftedProxyUseDuration(self) > 0) {
            cir.setReturnValue(ConceptItemGrafting.executeGraftedFinishUsing(level, entity, self));
        } else if (ItemMechanicInspector.isSpecialSevered(self)) {
            cir.setReturnValue(self);
        }
    }
}
