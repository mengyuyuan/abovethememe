package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.UpgradePart;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Keep the actual inventory, NBT, drops, fuel and recipe inputs physical. Only
 * the machine's read-only augment checks see the borrowed item. */
@Pseudo
@Mixin(targets="ironfurnaces.tileentity.furnaces.BlockIronFurnaceTileBase", remap=false)
public abstract class IronFurnaceTileMixin {
    @ModifyVariable(method="getAugment", at=@At("HEAD"), argsOnly=true, require=0)
    private ItemStack abovethememe$augmentType(ItemStack stack) {
        return UpgradePart.effective(stack);
    }

    @ModifyVariable(method="isItemAugment", at=@At("HEAD"), argsOnly=true, require=0)
    private static ItemStack abovethememe$augmentColor(ItemStack stack) {
        return UpgradePart.effective(stack);
    }

    // Slots 3-5 are the red, green and blue sockets in all three machine modes.
    // tick also reads and consumes fuel in slots 1 and 6, and factory inputs at 7+.
    @WrapOperation(method={"checkRecipeType", "getStateType", "getCookTime", "getFactoryCookTime",
            "getGeneration", "getGeneratorBurn", "IisItemValidForSlot", "tick"}, at={
            @At(value="INVOKE", target="Lironfurnaces/tileentity/furnaces/BlockIronFurnaceTileBase;getItem(I)Lnet/minecraft/world/item/ItemStack;"),
            @At(value="INVOKE", target="Lironfurnaces/tileentity/furnaces/BlockIronFurnaceTileBase;m_8020_(I)Lnet/minecraft/world/item/ItemStack;")
    }, require=0, remap=false)
    private static ItemStack abovethememe$readSocket(@Coerce Object furnace, int slot, Operation<ItemStack> read) {
        ItemStack stack=read.call(furnace, slot);
        return slot>=3 && slot<=5 ? UpgradePart.effective(stack) : stack;
    }
}
