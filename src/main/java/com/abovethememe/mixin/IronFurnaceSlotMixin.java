package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.UpgradePart;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets={"ironfurnaces.container.slots.SlotIronFurnaceAugmentRed",
        "ironfurnaces.container.slots.SlotIronFurnaceAugmentGreen",
        "ironfurnaces.container.slots.SlotIronFurnaceAugmentBlue"}, remap=false)
public abstract class IronFurnaceSlotMixin {
    @ModifyVariable(method={"mayPlace","m_5857_"}, at=@At("HEAD"), argsOnly=true, require=0)
    private ItemStack abovethememe$acceptAugment(ItemStack stack) {
        return UpgradePart.effective(stack);
    }
}
