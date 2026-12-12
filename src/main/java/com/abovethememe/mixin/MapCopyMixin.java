package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.GraftCopies;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CartographyTableMenu.class)
public abstract class MapCopyMixin {
    @Shadow @Final private ResultContainer resultContainer;

    @Inject(method="setupResultSlot",at=@At("HEAD"),cancellable=true)
    private void abovethememe$preventCopy(ItemStack map,ItemStack material,ItemStack previous,CallbackInfo ci) {
        if (!material.is(Items.MAP) || !GraftCopies.attached(map) && !GraftCopies.attached(material)) return;
        if (!previous.isEmpty()) {
            resultContainer.removeItemNoUpdate(CartographyTableMenu.RESULT_SLOT);
            ((CartographyTableMenu)(Object)this).broadcastChanges();
        }
        ci.cancel();
    }
}
