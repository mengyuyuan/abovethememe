package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.MountArmor;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractHorse.class)
public abstract class HorseFeedingMixin {
    // Feeding normally takes priority over armor in Horse.mobInteract. An apple carrying
    // horse armor must reach the equipment branch without being eaten or firing meal effects.
    @Inject(method="isFood",at=@At("HEAD"),cancellable=true)
    private void abovethememe$keepArmor(ItemStack host,CallbackInfoReturnable<Boolean> cir) {
        if ((Object)this instanceof Horse horse && MountArmor.has(host) && horse.isBodyArmorItem(host))
            cir.setReturnValue(false);
    }

    @WrapOperation(method="mobInteract",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;interactLivingEntity(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult abovethememe$preferArmor(ItemStack host,Player player,LivingEntity target,InteractionHand hand,
                                                        Operation<InteractionResult> original) {
        if (target instanceof Horse horse && MountArmor.has(host) && horse.isBodyArmorItem(host))
            return InteractionResult.PASS;
        return original.call(host,player,target,hand);
    }
}
