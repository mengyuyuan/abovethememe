package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.UpgradePart;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** The four native animateTick implementations compare the installed item
 * directly with the registered smoking, blasting or generator augment. */
@Pseudo
@Mixin(targets={"ironfurnaces.blocks.furnaces.BlockIronFurnaceBase",
        "ironfurnaces.blocks.furnaces.BlockCrystalFurnace",
        "ironfurnaces.blocks.furnaces.BlockNetheriteFurnace",
        "ironfurnaces.blocks.furnaces.BlockMillionFurnace"}, remap=false)
public abstract class IronFurnaceAnimationMixin {
    @WrapOperation(method={"animateTick","m_214162_"}, at={
            @At(value="INVOKE", target="Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;"),
            @At(value="INVOKE", target="Lnet/minecraft/world/item/ItemStack;m_41720_()Lnet/minecraft/world/item/Item;")
    }, require=0, remap=false)
    private Item abovethememe$animateAugment(ItemStack socket, Operation<Item> read) {
        return read.call(UpgradePart.effective(socket));
    }
}
