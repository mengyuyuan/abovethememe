package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.WearTransfer;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;

import com.abovethememe.core.conceptknife.ToolWork;
import com.abovethememe.port.*;

import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.core.conceptknife.DeathMeal;
import com.abovethememe.core.conceptknife.FoodEffectTransfer;
import com.abovethememe.core.conceptknife.NativeMeal;
import com.abovethememe.core.conceptknife.NativeMealUse;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.ToolRatings;
import com.abovethememe.core.conceptknife.UseEmissions;
import com.abovethememe.core.conceptknife.PlacementPower;
import com.abovethememe.core.conceptknife.OobFrameConcept;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;
import java.util.List;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin implements StackData.TagOwner {
    @Unique private net.minecraft.world.item.component.CustomData above$ownedTag;
    @org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final
    private net.minecraft.core.component.PatchedDataComponentMap components;

    @Override
    public net.minecraft.nbt.CompoundTag above$transferData() {
        // The anvil shift-click callback receives the emptied source. Its public component view is already empty.
        var data = components.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return data == null ? null : data.copyTag();
    }

    @Override
    public net.minecraft.nbt.CompoundTag above$mutableData(boolean create) {
        ItemStack self = (ItemStack)(Object)this;
        var type = net.minecraft.core.component.DataComponents.CUSTOM_DATA;
        var data = self.get(type);
        if (data == null && !create) return null;
        if (data == null || data != above$ownedTag) {
            above$ownedTag = net.minecraft.world.item.component.CustomData.of(
                    data == null ? new net.minecraft.nbt.CompoundTag() : data.getUnsafe());
            self.set(type, above$ownedTag);
        }
        return above$ownedTag.getUnsafe();
    }

    @Inject(method = "copy", at = @At("RETURN"))
    private void above$detachTag(CallbackInfoReturnable<ItemStack> cir) {
        if (above$ownedTag != null && !cir.getReturnValue().isEmpty())
            StackData.getTag(cir.getReturnValue());
    }


    @Unique
    private static final ThreadLocal<Boolean> ABOVE_IN_STEALTH_TOOLTIP = ThreadLocal.withInitial(() -> Boolean.FALSE);
    @Unique
    private static final ThreadLocal<Boolean> ABOVE_IN_STEALTH_FOIL = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Inject(method = "getTooltipLines", at = @At("HEAD"), cancellable = true)
    private void abovethememe$stealthModifiedTooltip(net.minecraft.world.item.Item.TooltipContext context,@Nullable Player pPlayer, TooltipFlag pIsAdvanced,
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
                cir.setReturnValue(StackData.getTooltipLines(disguise, pPlayer, pIsAdvanced));
            } finally {
                ABOVE_IN_STEALTH_TOOLTIP.set(Boolean.FALSE);
            }
        }
    }

    @Inject(method = "hasFoil", at = @At("HEAD"), cancellable = true)
    private void abovethememe$conceptBladeGlint(CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack) (Object) this;
        boolean grafted = ConceptItemGrafting.hasGraftedFoil(self);
        boolean severed = ItemMechanicInspector.isFoilSevered(self);
        if (FMLEnvironment.dist == Dist.CLIENT
                && Boolean.FALSE.equals(ABOVE_IN_STEALTH_FOIL.get())
                && !OobFrameConcept.isNativeOobItem(self)
                && StackData.hasTag(self)
                && (StackData.getTag(self).getBoolean(ItemMechanicInspector.TAG_ORIG_ENCHS_SAVED) || ConceptBladeAttachment.isAttached(self)
                    || grafted || severed)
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
        if (grafted) {
            cir.setReturnValue(true);
            return;
        }
        if (severed) {
            cir.setReturnValue(false);
            return;
        }
        if (ConceptBladeAttachment.isAttached(self)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getMaxStackSize()I", at = @At("HEAD"), cancellable = true)
    private void abovethememe$overrideMaxStackSize(CallbackInfoReturnable<Integer> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (DeathMeal.has(self) || NativeMeal.has(self) || NativeMeal.cut(self)
                || com.abovethememe.core.conceptknife.UpgradePart.has(self)
                || com.abovethememe.core.conceptknife.UpgradePart.cut(self)
                || com.abovethememe.core.conceptknife.MountArmor.has(self)
                || com.abovethememe.core.conceptknife.MountArmor.cut(self)
                || com.abovethememe.core.conceptknife.LoomPattern.has(self)
                || com.abovethememe.core.conceptknife.LoomPattern.cut(self)) {
            cir.setReturnValue(1);
            return;
        }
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
        if (com.abovethememe.core.conceptknife.ItemPowerActivation.restoredCooling(self,level)) {
            cir.setReturnValue(InteractionResultHolder.fail(self));
            return;
        }
        if (NativeMeal.has(self)) {
            cir.setReturnValue(NativeMealUse.start(player,hand,self));
            return;
        }
        if (NativeMeal.cut(self) && !ConceptItemGrafting.hasGraftedFood(self)
                && !ConceptItemGrafting.hasGraftedAirUse(self)) {
            cir.setReturnValue(InteractionResultHolder.pass(self));
            return;
        }
        if (StackData.hasTag(self)) {
            var placement = PlacementPower.useSurface(self,player,hand);
            if (placement!=InteractionResult.PASS) {
                cir.setReturnValue(new InteractionResultHolder<>(placement,self));
                return;
            }
        }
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
                && ConceptItemGrafting.hasGraftedAirUse(self)) {
            InteractionResultHolder<ItemStack> res = ConceptItemGrafting.executeGraftedUse(level, player, hand, self);
            if (res.getResult().consumesAction() || player.isUsingItem()) {
                cir.setReturnValue(res);
                return;
            }
        }
        if (StackData.isEdible(self) && !ItemMechanicInspector.isFoodSevered(self)) {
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
        if (com.abovethememe.core.conceptknife.ItemPowerActivation.restoredCooling(self,context.getLevel())) {
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
        if (StackData.hasTag(self)) {
            InteractionResult placement = PlacementPower.held(self,context);
            if (placement != InteractionResult.PASS) {
                cir.setReturnValue(placement);
                return;
            }
        }
        if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)
                && context.getPlayer() != null) {
            InteractionResult res = ConceptItemGrafting.executeGraftedUseOn(context, self);
            if (res.consumesAction() || res == InteractionResult.FAIL) {
                cir.setReturnValue(res);
                return;
            }
        }
        if (ToolWork.installed(self)) {
            // The server enters through PlacementSurfaceMixin, inside the loader's
            // cancellation/rollback boundary. Client prediction has no such hook.
            if (!context.getLevel().isClientSide) return;
            var work=ToolWork.held(context);
            if (work!=InteractionResult.PASS) {
                cir.setReturnValue(work);
                return;
            }
        }
        if (ToolWork.blocked(self)) cir.setReturnValue(InteractionResult.PASS);
    }

    @Inject(method = "onItemUseFirst", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void abovethememe$blockSeveredUseFirst(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (com.abovethememe.core.conceptknife.ItemPowerActivation.restoredCooling(self,context.getLevel())) {
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
        if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)
                && context.getPlayer() != null) {
            InteractionResult res = ConceptItemGrafting.executeGraftedUseFirst(context, self);
            if (res.consumesAction() || res == InteractionResult.FAIL) {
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
        if (com.abovethememe.core.conceptknife.ItemPowerActivation.restoredCooling(self,player.level())) {
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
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

    @WrapMethod(method="hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",remap=false)
    private void above$wear(int amount,net.minecraft.server.level.ServerLevel level,LivingEntity actor,
                            java.util.function.Consumer<net.minecraft.world.item.Item> onBroken,Operation<Void> original) {
        WearTransfer.charge((ItemStack)(Object)this,amount,()->{
            original.call(amount,level,actor,onBroken);
            return false;
        });
    }

    @WrapMethod(method="postHurtEnemy")
    private void above$postHit(LivingEntity target,Player user,Operation<Void> original) {
        var stack=(ItemStack)(Object)this;
        if (ItemMechanicInspector.isSpecialSevered(stack) || ToolRatings.hitMissing(stack)) return;
        com.abovethememe.core.conceptknife.HitEffects.call(stack,user,target,true,()->{
            original.call(target,user);
            return true;
        });
    }

    @WrapMethod(method="setDamageValue")
    private void above$directWear(int value,Operation<Void> original) {
        var stack=(ItemStack)(Object)this;
        if (value<=0 || !WearTransfer.watching(stack) || value<=stack.getDamageValue()) {
            original.call(value);
            return;
        }
        WearTransfer.charge(stack,value-stack.getDamageValue(),()->{
            original.call(value);
            return false;
        });
    }

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="hurtEnemy",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/item/Item;hurtEnemy(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean above$observeHit(net.minecraft.world.item.Item item,ItemStack stack,LivingEntity target,
                                      LivingEntity user,com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
        return com.abovethememe.core.conceptknife.HitEffects.call(stack,user,target,true,
                ()->original.call(item,stack,target,user));
    }

    @Inject(method = "hurtEnemy", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockSeveredHurtEnemy(LivingEntity target, Player attacker, CallbackInfoReturnable<Boolean> ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)) {
            ConceptItemGrafting.executeGraftedHurtEnemy(target, attacker, self);
        }
        if (ItemMechanicInspector.isSpecialSevered(self) || ToolRatings.hitMissing(self)) {
            ci.setReturnValue(false);
        }
    }

    @Inject(method = "inventoryTick", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockSeveredInventoryTick(Level level, Entity entity, int slotId, boolean isSelected, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (StackData.hasTag(self) && StackData.getTag(self).contains(ConceptItemGrafting.TAG_GRAFTED_TRAITS)) {
            ConceptItemGrafting.executeGraftedInventoryTick(level,entity,self,slotId,isSelected);
        }
        if (ItemMechanicInspector.isSpecialSevered(self)) {
            if (self.getPopTime() > 0) self.setPopTime(self.getPopTime()-1);
            ci.cancel();
        }
    }

    @Inject(method = "getDestroySpeed", at = @At("HEAD"), cancellable = true)
    private void abovethememe$neutralizeSeveredDestroySpeed(BlockState state, CallbackInfoReturnable<Float> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!StackData.hasTag(self)) return;
        boolean severed = ItemMechanicInspector.isSpecialSevered(self);
        ItemStack tool = ConceptItemGrafting.graftedTool(self, state);
        if (!tool.isEmpty()) {
            cir.setReturnValue(ToolRatings.speed(self,state,tool.getDestroySpeed(state)));
        } else if (severed || ToolRatings.missing(self,true)) {
            cir.setReturnValue(ToolRatings.speed(self,state,1.0f));
        }
    }

    @Inject(method = "getDestroySpeed", at = @At("RETURN"), cancellable = true)
    private void above$extraSpeed(BlockState state, CallbackInfoReturnable<Float> cir) {
        float base=cir.getReturnValueF();
        float next=ToolRatings.speed((ItemStack)(Object)this,state,base);
        if (next!=base) cir.setReturnValue(next);
    }

    @Inject(method = "isCorrectToolForDrops", at = @At("HEAD"), cancellable = true)
    private void abovethememe$neutralizeSeveredCorrectTool(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!StackData.hasTag(self)) return;
        ItemStack tool = ConceptItemGrafting.graftedTool(self, state);
        if (!tool.isEmpty()) {
            cir.setReturnValue(ToolRatings.harvest(self,state,tool.isCorrectToolForDrops(state)));
        } else if (ItemMechanicInspector.isSpecialSevered(self) || ToolRatings.missing(self,false)) {
            cir.setReturnValue(ToolRatings.harvest(self,state,false));
        }
    }

    @Inject(method = "isCorrectToolForDrops", at = @At("RETURN"), cancellable = true)
    private void above$extraHarvest(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && ToolRatings.harvest((ItemStack)(Object)this,state,false))
            cir.setReturnValue(true);
    }

    @WrapOperation(method="mineBlock",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/Item;mineBlock(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean above$observeMine(Item item,ItemStack stack,Level level,BlockState state,BlockPos pos,
                                      LivingEntity owner,Operation<Boolean> original) {
        return UseEmissions.gesture(stack,owner,UseEmissions.Gesture.MINE,null,pos,
                ()->original.call(item,stack,level,state,pos,owner));
    }

    @Inject(method = "mineBlock", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockOrProxyMineBlock(Level level, BlockState state, BlockPos pos, Player player, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (StackData.hasTag(self) && (ConceptItemGrafting.executeGraftedMineBlock(level, state, pos, player, self)
                || ItemMechanicInspector.isSpecialSevered(self))) {
            ci.cancel();
        }
    }

    @Inject(method = "forEachModifier(Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$stripSeveredAttributeModifiers(EquipmentSlot slot,
            java.util.function.BiConsumer<net.minecraft.core.Holder<Attribute>,AttributeModifier> action,CallbackInfo ci) {
        ItemStack self=(ItemStack)(Object)this;
        if (ItemMechanicInspector.isSpecialSevered(self) || com.abovethememe.core.conceptknife.ArmorShell.disabled(self,slot)) {
            ConceptItemGrafting.buildGraftedOnlyAttributeMap(self,slot).forEach((a,m)->action.accept(com.abovethememe.port.Port.attribute(a),m));
            ci.cancel();
        }
    }

    @Inject(method = "getDrinkingSound", at = @At("HEAD"), cancellable = true)
    private void abovethememe$mealDrink(CallbackInfoReturnable<net.minecraft.sounds.SoundEvent> cir) {
        var meal=NativeMeal.preview((ItemStack)(Object)this);
        if (!meal.isEmpty()) cir.setReturnValue(meal.getDrinkingSound());
    }

    @Inject(method = "getEatingSound", at = @At("HEAD"), cancellable = true)
    private void abovethememe$mealEat(CallbackInfoReturnable<net.minecraft.sounds.SoundEvent> cir) {
        var meal=NativeMeal.preview((ItemStack)(Object)this);
        if (!meal.isEmpty()) cir.setReturnValue(meal.getEatingSound());
    }

    @Inject(method = "useOnRelease", at = @At("HEAD"), cancellable = true)
    private void abovethememe$mealRelease(CallbackInfoReturnable<Boolean> cir) {
        var meal=NativeMeal.preview((ItemStack)(Object)this);
        if (!meal.isEmpty()) cir.setReturnValue(meal.useOnRelease());
    }

    @Inject(method = "getUseAnimation", at = @At("HEAD"), cancellable = true)
    private void abovethememe$graftedFoodUseAnim(CallbackInfoReturnable<UseAnim> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (NativeMeal.has(self)) {
            var meal=NativeMeal.preview(self);
            cir.setReturnValue(meal.isEmpty() ? UseAnim.NONE : meal.getUseAnimation());
            return;
        }
        if (NativeMeal.cut(self) && !ConceptItemGrafting.hasGraftedFood(self)
                && !ConceptItemGrafting.hasGraftedItemPower(self)) {
            cir.setReturnValue(UseAnim.NONE);
            return;
        }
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
            if (!FoodEffectTransfer.nativeMeal(self)) cir.setReturnValue(UseAnim.EAT);
        } else if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)) {
            UseAnim anim = ConceptItemGrafting.getGraftedProxyUseAnim(self);
            if (anim != UseAnim.NONE) {
                cir.setReturnValue(anim);
            }
        }
    }

    @Inject(method = "getUseDuration", at = @At("RETURN"), cancellable = true)
    private void above$durationForHeldPiece(CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI()==0 && com.abovethememe.core.conceptknife.UseGrants.canHold((ItemStack)(Object)this))
            cir.setReturnValue(72000);
    }

    @Inject(method = "getUseDuration", at = @At("HEAD"), cancellable = true)
    private void abovethememe$graftedFoodUseDuration(CallbackInfoReturnable<Integer> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (NativeMeal.has(self)) {
            var meal=NativeMeal.preview(self);
            cir.setReturnValue(meal.isEmpty() ? 0 : meal.getUseDuration(null));
            return;
        }
        if (NativeMeal.cut(self) && !ConceptItemGrafting.hasGraftedFood(self)
                && !ConceptItemGrafting.hasGraftedItemPower(self)) {
            cir.setReturnValue(0);
            return;
        }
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
            if (!FoodEffectTransfer.nativeMeal(self)) cir.setReturnValue(24);
        } else if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(self)) {
            int dur = ConceptItemGrafting.getGraftedProxyUseDuration(self);
            if (dur > 0) {
                cir.setReturnValue(dur);
            } else if (NativeMeal.cut(self)) {
                cir.setReturnValue(0);
            }
        }
    }

    @Inject(method = "finishUsingItem", at = @At("HEAD"), cancellable = true)
    private void abovethememe$graftedFoodFinishUse(Level level, LivingEntity entity, CallbackInfoReturnable<ItemStack> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (NativeMeal.has(self)) {
            NativeMealUse.direct(entity,self);
            cir.setReturnValue(self);
            return;
        }
        if (NativeMeal.cut(self) && !ConceptItemGrafting.hasGraftedFood(self)
                && !ConceptItemGrafting.hasActiveProxyUse(self)) {
            cir.setReturnValue(self);
            return;
        }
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
            if (!FoodEffectTransfer.nativeMeal(self))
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
