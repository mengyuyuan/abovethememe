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
    // A mod may use Forge attributes instead of AnimalArmorItem.getProtection().
    @Inject(method="forEachModifier(Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V",at=@At("HEAD"),cancellable=true)
    private void abovethememe$cutMountStats(EquipmentSlot slot,
            java.util.function.BiConsumer<net.minecraft.core.Holder<Attribute>,AttributeModifier> action,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        var stack=(ItemStack)(Object)this;
        if (!MountArmor.cut(stack)) return;
        ConceptItemGrafting.buildGraftedOnlyAttributeMap(stack,slot).forEach((a,m)->action.accept(com.abovethememe.port.Port.attribute(a),m));
        ci.cancel();
    }
}
