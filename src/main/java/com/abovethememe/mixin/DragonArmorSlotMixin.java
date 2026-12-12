package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.MountArmor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets={"com.github.alexthe666.iceandfire.inventory.ContainerDragon$2",
        "com.github.alexthe666.iceandfire.inventory.ContainerDragon$3",
        "com.github.alexthe666.iceandfire.inventory.ContainerDragon$4",
        "com.github.alexthe666.iceandfire.inventory.ContainerDragon$5"},remap=false)
public abstract class DragonArmorSlotMixin {
    @ModifyVariable(method={"mayPlace","m_5857_"},at=@At("HEAD"),argsOnly=true,require=0,remap=false)
    private ItemStack abovethememe$mountArmor(ItemStack stack) {
        return MountArmor.effective(stack);
    }
}
