package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.UpgradePart;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Both the generator input slot and shift-click routing read the red socket
 * to select the smoking/blasting fuel rule. Leave the proposed fuel unchanged. */
@Pseudo
@Mixin(targets={"ironfurnaces.container.slots.SlotIronFurnaceInputGenerator",
        "ironfurnaces.container.furnaces.BlockIronFurnaceContainerBase"}, remap=false)
public abstract class IronFurnaceGeneratorSlotMixin {
    @ModifyExpressionValue(method={"mayPlace", "m_5857_", "quickMoveStack", "m_7648_"}, at={
            @At(value="INVOKE", target="Lironfurnaces/tileentity/furnaces/BlockIronFurnaceTileBase;getItem(I)Lnet/minecraft/world/item/ItemStack;"),
            @At(value="INVOKE", target="Lironfurnaces/tileentity/furnaces/BlockIronFurnaceTileBase;m_8020_(I)Lnet/minecraft/world/item/ItemStack;")
    }, require=0, remap=false)
    private ItemStack abovethememe$generatorRule(ItemStack socket) {
        return UpgradePart.effective(socket);
    }
}
