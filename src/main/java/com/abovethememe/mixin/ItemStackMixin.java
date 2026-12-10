package com.abovethememe.mixin;

import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.OobFrameConcept;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;
import java.util.List;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {

    @Unique
    private static final ThreadLocal<Boolean> ABOVE_IN_STEALTH_TOOLTIP = ThreadLocal.withInitial(() -> Boolean.FALSE);
    @Unique
    private static final ThreadLocal<Boolean> ABOVE_IN_STEALTH_FOIL = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Inject(method = "getTooltipLines", at = @At("HEAD"), cancellable = true)
    private void abovethememe$stealthModifiedTooltip(@Nullable Player pPlayer, TooltipFlag pIsAdvanced,
                                                   CallbackInfoReturnable<List<Component>> cir) {
        if (Boolean.TRUE.equals(ABOVE_IN_STEALTH_TOOLTIP.get())) {
            return;
        }
        ItemStack self = (ItemStack) (Object) this;
        if (ConceptItemGrafting.isStealthModifiedItem(self)
                && !ConceptItemGrafting.canViewerSeeItemModifications(pPlayer)) {
            ABOVE_IN_STEALTH_TOOLTIP.set(Boolean.TRUE);
            try {
                ItemStack disguise = ConceptItemGrafting.createStealthTooltipCopy(self);
                cir.setReturnValue(disguise.getTooltipLines(pPlayer, pIsAdvanced));
            } finally {
                ABOVE_IN_STEALTH_TOOLTIP.set(Boolean.FALSE);
            }
        }
    }

    @Inject(method = "hasFoil", at = @At("HEAD"), cancellable = true)
    private void abovethememe$conceptBladeGlint(CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (ConceptItemGrafting.hasGraftedFoil(self)) {
            cir.setReturnValue(true);
            return;
        }
        if (ItemMechanicInspector.isFoilSevered(self)) {
            cir.setReturnValue(false);
            return;
        }
        if (FMLEnvironment.dist == Dist.CLIENT
                && Boolean.FALSE.equals(ABOVE_IN_STEALTH_FOIL.get())
                && !OobFrameConcept.isNativeOobItem(self)
                && self.hasTag()
                && (self.getTag().getBoolean(ItemMechanicInspector.TAG_ORIG_ENCHS_SAVED) || ConceptBladeAttachment.isAttached(self))
                && !ConceptItemGrafting.canActiveClientSeeItemModifications()) {
            ABOVE_IN_STEALTH_FOIL.set(Boolean.TRUE);
            try {
                ItemStack disguise = ConceptItemGrafting.createStealthTooltipCopy(self);
                cir.setReturnValue(self.getItem().isFoil(disguise));
            } finally {
                ABOVE_IN_STEALTH_FOIL.set(Boolean.FALSE);
            }
            return;
        }
        if (ConceptBladeAttachment.isAttached(self)) {
            cir.setReturnValue(true);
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
        boolean foodPriority = ConceptItemGrafting.shouldGraftedFoodTakePriority(self, player);
        if (foodPriority) {
            ConceptItemGrafting.markActiveGraftedFoodUse(player, self);
        }
        if (!foodPriority
                && !ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)) {
            InteractionResultHolder<ItemStack> res = ConceptItemGrafting.executeGraftedUse(level, player, hand, self);
            if (res.getResult().consumesAction() || player.isUsingItem()) {
                cir.setReturnValue(res);
                return;
            }
        }
        if (self.isEdible() && !ItemMechanicInspector.isFoodSevered(self)) {
            if (ConceptItemGrafting.hasGraftedAlwaysEat(self)
                    || (!ItemMechanicInspector.isAlwaysEatSevered(self) && !ConceptItemGrafting.getGraftedEffectSpecs(self).isEmpty())) {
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
        boolean foodPriority = !ConceptItemGrafting.hasActiveProxyUse(self)
                && ConceptItemGrafting.shouldGraftedFoodTakePriority(self, entity);
        ConceptItemGrafting.clearActiveGraftedFoodUse(entity);
        if (!foodPriority
                && !ConceptItemGrafting.isInItemPowerProxy()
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
        boolean foodPriority = !ConceptItemGrafting.hasActiveProxyUse(self)
                && ConceptItemGrafting.shouldGraftedFoodTakePriority(self, entity);
        if (!foodPriority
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
        boolean severed = ItemMechanicInspector.isSpecialSevered(self);
        float proxySpeed = 1.0f;
        if (!ConceptItemGrafting.isInItemPowerProxy() && ConceptItemGrafting.hasGraftedItemPower(self)) {
            proxySpeed = ConceptItemGrafting.executeGraftedGetDestroySpeed(self, state);
        }
        if (severed) {
            cir.setReturnValue(proxySpeed > 1.0f ? proxySpeed : 1.0f);
            return;
        }
        if (proxySpeed > 1.0f) {
            float nativeSpeed = self.getItem().getDestroySpeed(self, state);
            if (proxySpeed > nativeSpeed) {
                cir.setReturnValue(proxySpeed);
            }
        }
    }

    @Inject(method = "isCorrectToolForDrops", at = @At("HEAD"), cancellable = true)
    private void abovethememe$neutralizeSeveredCorrectTool(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)
                && ConceptItemGrafting.executeGraftedIsCorrectToolForDrops(self, state)) {
            cir.setReturnValue(true);
            return;
        }
        if (ItemMechanicInspector.isSpecialSevered(self)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "mineBlock", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockOrProxyMineBlock(Level level, BlockState state, BlockPos pos, Player player, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (!ConceptItemGrafting.isInItemPowerProxy() && ConceptItemGrafting.hasGraftedItemPower(self)) {
            ConceptItemGrafting.executeGraftedMineBlock(level, state, pos, player, self);
        }
        if (ItemMechanicInspector.isSpecialSevered(self)) {
            ci.cancel();
        }
    }

    @Inject(method = "canPerformAction", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void abovethememe$blockOrProxyCanPerformAction(ToolAction toolAction, CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)
                && ConceptItemGrafting.executeGraftedCanPerformAction(self, toolAction)) {
            cir.setReturnValue(true);
            return;
        }
        if (ItemMechanicInspector.isSpecialSevered(self)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "onArmorTick", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void abovethememe$blockSeveredArmorTick(Level level, Player player, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (ItemMechanicInspector.isSpecialSevered(self)) {
            ci.cancel();
        }
    }

    @Inject(method = "isEdible", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockSeveredIsEdible(CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (ItemMechanicInspector.isFoodSevered(self) && !ConceptItemGrafting.hasGraftedFood(self)) {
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
        if (ConceptItemGrafting.hasActiveProxyUse(self)
                && !ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)) {
            UseAnim anim = ConceptItemGrafting.getGraftedProxyUseAnim(self);
            if (anim != UseAnim.NONE) {
                cir.setReturnValue(anim);
                return;
            }
        }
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
        if (ConceptItemGrafting.hasActiveProxyUse(self)
                && !ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)) {
            int dur = ConceptItemGrafting.getGraftedProxyUseDuration(self);
            if (dur > 0) {
                cir.setReturnValue(dur);
                return;
            }
        }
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
            if (!level.isClientSide) {
                ConceptItemGrafting.applyAllGraftedEffectsOnConsume(level, entity, self);
            }
            cir.setReturnValue(AuthorAnnotationManager.finishEatingAnnotatedItem(level, entity, self));
            return;
        }
        if (!ConceptItemGrafting.hasActiveProxyUse(self)
                && ConceptItemGrafting.shouldGraftedFoodTakePriority(self, entity)
                && entity instanceof Player player) {
            ConceptItemGrafting.clearActiveGraftedFoodUse(entity);
            cir.setReturnValue(ConceptItemGrafting.finishEatingGraftedFood(level, player, self));
            return;
        }
        ConceptItemGrafting.clearActiveGraftedFoodUse(entity);
        if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)
                && ConceptItemGrafting.getGraftedProxyUseDuration(self) > 0) {
            cir.setReturnValue(ConceptItemGrafting.executeGraftedFinishUsing(level, entity, self));
        } else if (ItemMechanicInspector.isSpecialSevered(self)) {
            cir.setReturnValue(self);
        }
    }
}
