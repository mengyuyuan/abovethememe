package com.abovethememe.mixin;

import com.abovethememe.core.authorbrush.InkVillage;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractVillager.class)
public abstract class BrushVillagerMixin {
    @Inject(method="notifyTrade",at=@At("RETURN"))
    private void above$lastSale(MerchantOffer offer,CallbackInfo ci) {
        if ((Object)this instanceof Villager shop) InkVillage.bought(shop,offer);
    }
}
