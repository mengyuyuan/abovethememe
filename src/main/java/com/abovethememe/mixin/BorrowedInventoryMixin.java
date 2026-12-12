package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BorrowedEquipment;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;

@Mixin(Inventory.class)
public abstract class BorrowedInventoryMixin {
    @Shadow @Final public Player player;
    @Shadow public int selected;

    // Inventory.getDestroySpeed reads items[selected] directly, bypassing getSelected.
    @Inject(method="getDestroySpeed",at=@At("HEAD"),cancellable=true)
    private void abovethememe$dig(net.minecraft.world.level.block.state.BlockState state,
                                  CallbackInfoReturnable<Float> cir) {
        var scope = BorrowedEquipment.current(player,selected);
        if (scope != null) cir.setReturnValue(scope.result().getDestroySpeed(state));
    }

    // Vanilla mutates the index to a compartment-relative offset, e.g. 39 -> 3.
    @Inject(method="getItem",at=@At("HEAD"),cancellable=true)
    private void abovethememe$read(int index, CallbackInfoReturnable<ItemStack> cir) {
        var scope = BorrowedEquipment.current(player,index);
        if (scope != null) cir.setReturnValue(scope.result());
    }

    @ModifyReturnValue(method="getArmor",at=@At("RETURN"))
    private ItemStack abovethememe$armor(ItemStack actual, int index) {
        var scope = BorrowedEquipment.current(player,36+index);
        return scope == null ? actual : scope.result();
    }

    @ModifyReturnValue(method="getSelected",at=@At("RETURN"))
    private ItemStack abovethememe$held(ItemStack actual) {
        var scope = BorrowedEquipment.current(player,selected);
        return scope == null ? actual : scope.result();
    }

    @Inject(method="setItem",at=@At("HEAD"),cancellable=true)
    private void abovethememe$write(int index, ItemStack stack, CallbackInfo ci) {
        var scope = BorrowedEquipment.current(player,index);
        if (scope != null) {
            scope.replace(stack);
            ci.cancel();
        }
    }

    @Inject(method="removeItem(II)Lnet/minecraft/world/item/ItemStack;",at=@At("HEAD"),cancellable=true)
    private void abovethememe$take(int index, int count, CallbackInfoReturnable<ItemStack> cir) {
        var scope = BorrowedEquipment.current(player,index);
        if (scope != null) cir.setReturnValue(scope.remove(count));
    }

    @Inject(method="removeItemNoUpdate",at=@At("HEAD"),cancellable=true)
    private void abovethememe$clear(int index, CallbackInfoReturnable<ItemStack> cir) {
        var scope = BorrowedEquipment.current(player,index);
        if (scope != null) cir.setReturnValue(scope.remove(Integer.MAX_VALUE));
    }

    @Inject(method="removeFromSelected",at=@At("HEAD"),cancellable=true)
    private void abovethememe$drop(boolean all, CallbackInfoReturnable<ItemStack> cir) {
        var scope = BorrowedEquipment.current(player,selected);
        if (scope != null) cir.setReturnValue(scope.remove(all ? Integer.MAX_VALUE : 1));
    }
}
