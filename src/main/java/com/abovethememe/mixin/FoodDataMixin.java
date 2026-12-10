package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.HudConceptHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;

@Mixin(FoodData.class)
public abstract class FoodDataMixin {

    @Unique
    @Nullable
    private WeakReference<Player> abovethememe$owner;

    @Unique
    private boolean abovethememe$isSeveredOwner(@Nullable LivingEntity explicit) {
        if (explicit instanceof Player p) {
            return HudConceptHandler.isHungerSevered(p);
        }
        Player p = this.abovethememe$owner != null ? this.abovethememe$owner.get() : null;
        return p != null && HudConceptHandler.isHungerSevered(p);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void abovethememe$freezeSeveredHunger(Player player, CallbackInfo ci) {
        if (this.abovethememe$owner == null || this.abovethememe$owner.get() != player) {
            this.abovethememe$owner = new WeakReference<>(player);
        }
        if (HudConceptHandler.isHungerSevered(player)) {
            ci.cancel();
        }
    }

    @Inject(method = "needsFood", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockNeedsFoodWhenSevered(CallbackInfoReturnable<Boolean> cir) {
        if (abovethememe$isSeveredOwner(null)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "eat(IF)V", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockEatRawWhenSevered(int nutrition, float saturation, CallbackInfo ci) {
        if (abovethememe$isSeveredOwner(null)) {
            ci.cancel();
        }
    }

    @Inject(method = "eat(Lnet/minecraft/world/item/Item;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void abovethememe$blockEatItemWhenSevered(Item item, ItemStack stack, @Nullable LivingEntity entity, CallbackInfo ci) {
        if (abovethememe$isSeveredOwner(entity)) {
            ci.cancel();
        }
    }

    @Inject(method = "addExhaustion", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockExhaustionWhenSevered(float amount, CallbackInfo ci) {
        if (abovethememe$isSeveredOwner(null)) {
            ci.cancel();
        }
    }
}
