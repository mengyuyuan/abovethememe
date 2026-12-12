package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.MountArmor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets="com.github.alexthe666.iceandfire.entity.EntityHippogryph",remap=false)
public abstract class HippogryphArmorMixin {
    @ModifyVariable(method="getIntFromArmor",at=@At("HEAD"),argsOnly=true,require=0,remap=false)
    private static ItemStack abovethememe$mountArmor(ItemStack stack) {
        return MountArmor.effective(stack);
    }
}
