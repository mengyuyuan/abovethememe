package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.MountArmor;
import com.google.common.collect.Multimap;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class HorseSourceMixin {
    // A mod may use Forge attributes instead of HorseArmorItem.getProtection().
    @Inject(method="getAttributeModifiers",at=@At("HEAD"),cancellable=true)
    private void abovethememe$cutMountStats(EquipmentSlot slot,CallbackInfoReturnable<Multimap<Attribute,AttributeModifier>> cir) {
        var stack=(ItemStack)(Object)this;
        if (MountArmor.cut(stack)) cir.setReturnValue(ConceptItemGrafting.buildGraftedOnlyAttributeMap(stack,slot));
    }
}
