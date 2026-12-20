package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

@Mixin(AnvilMenu.class)
abstract class AnvilMixin extends ItemCombinerMenu {
    @Shadow @Final private DataSlot cost;
    @Shadow private int repairItemCountCost;
    @Shadow private String itemName;

    private AnvilMixin(MenuType<?> type,int id,Inventory inventory,ContainerLevelAccess access) {
        super(type,id,inventory,access);
    }

    @Inject(method="createResult",at=@At("HEAD"),cancellable=true)
    private void oob$combine(CallbackInfo ci) {
        var left=inputSlots.getItem(0);
        if(left.isEmpty()) return;
        var event=Platform.EVENT_BUS.fire(new AnvilUpdateEvent(player,left,inputSlots.getItem(1),itemName));
        if(!event.isCanceled() && event.output.isEmpty()) return;
        cost.set(event.isCanceled()?0:event.cost);
        repairItemCountCost=event.isCanceled()?0:event.material;
        resultSlots.setItem(0,event.isCanceled()?ItemStack.EMPTY:event.output);
        broadcastChanges();
        ci.cancel();
    }

    @Inject(method="onTake",at=@At("HEAD"))
    private void oob$take(Player player,ItemStack result,CallbackInfo ci) {
        Platform.EVENT_BUS.post(new AnvilRepairEvent(player,result));
    }
}
