package com.abovethememe.mixin;

import com.abovethememe.core.authorbrush.InkVillage;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MerchantOffer.class)
public interface BrushOfferAccess extends InkVillage.Uses {
    @Override @Accessor("uses") void above$adjustUses(int count);
}
