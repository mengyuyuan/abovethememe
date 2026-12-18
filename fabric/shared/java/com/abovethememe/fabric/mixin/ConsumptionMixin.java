package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Shadow;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.Hooks;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import java.util.Map;

@Mixin(LivingEntity.class)
abstract class ConsumptionMixin {
    @Shadow protected int useItemRemaining;

    @Inject(method="startUsingItem",at=@At("HEAD"),cancellable=true)
    private void oob$begin(InteractionHand hand,CallbackInfo ci) {
        var user=(LivingEntity)(Object)this;
        var stack=user.getItemInHand(hand);
        if(!user.isUsingItem() && !stack.isEmpty()
                && Platform.EVENT_BUS.post(new LivingEntityUseItemEvent.Start(user,stack,com.abovethememe.fabric.GameVersion.duration(stack,user)))) ci.cancel();
    }

    @Inject(method="updateUsingItem",at=@At("HEAD"))
    private void oob$tick(ItemStack stack,CallbackInfo ci) {
        Platform.EVENT_BUS.post(new LivingEntityUseItemEvent.Tick((LivingEntity)(Object)this,stack,useItemRemaining));
    }

    @WrapOperation(method="completeUsingItem",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;finishUsingItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack oob$finish(ItemStack stack,Level level,LivingEntity user,Operation<ItemStack> next) {
        var before=stack.copy();
        return Hooks.onItemUseFinish(user,before,useItemRemaining,next.call(stack,level,user));
    }

    @WrapOperation(method="collectEquipmentChanges",at=@At(value="INVOKE",
            target="Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object oob$equip(Map<?,?> map,Object key,Object value,Operation<Object> next,
            @Local(ordinal=0) ItemStack previous) {
        Platform.EVENT_BUS.post(new LivingEquipmentChangeEvent((LivingEntity)(Object)this,(EquipmentSlot)key,previous,(ItemStack)value));
        return next.call(map,key,value);
    }
}
