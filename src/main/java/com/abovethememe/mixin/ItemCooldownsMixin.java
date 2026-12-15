package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.CooldownTransfer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemCooldowns.class)
public abstract class ItemCooldownsMixin {
    @Inject(method="addCooldown(Lnet/minecraft/world/item/Item;I)V",at=@At("HEAD"),cancellable=true)
    private void above$cooldown(Item item,int ticks,CallbackInfo ci) {
        if (CooldownTransfer.intercept((ItemCooldowns)(Object)this,item,ticks)) ci.cancel();
    }
}
