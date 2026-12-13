package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.EnchantmentInheritance;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EnchantmentHelper.class)
public abstract class EnchantmentHelperMixin {
    @ModifyReturnValue(method="getEnchantmentLevel(Lnet/minecraft/core/Holder;Lnet/minecraft/world/entity/LivingEntity;)I",at=@At("RETURN"))
    private static int abovethememe$ownerLevel(int current, net.minecraft.core.Holder<Enchantment> enchantment, LivingEntity owner) {
        return EnchantmentInheritance.level(current,enchantment.value(),owner);
    }

    @ModifyReturnValue(method="getItemEnchantmentLevel",at=@At("RETURN"))
    private static int abovethememe$useLevel(int current, net.minecraft.core.Holder<Enchantment> enchantment, ItemStack stack) {
        return EnchantmentInheritance.onUse(current,enchantment.value(),stack);
    }

    @org.spongepowered.asm.mixin.injection.Inject(method="runIterationOnEquipment",at=@At("HEAD"),cancellable=true)
    private static void abovethememe$callbacks(LivingEntity owner, EnchantmentHelper.EnchantmentInSlotVisitor visitor,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        var slots=net.minecraft.world.entity.EquipmentSlot.values();
        var physical=java.util.Arrays.stream(slots).map(owner::getItemBySlot).toList();
        var view=EnchantmentInheritance.slots(owner,physical);
        if(view==physical) return;
        int i=0;
        for(var item:view) {
            if(i<slots.length) EnchantmentHelper.runIterationOnItem(item,slots[i++],owner,visitor);
            else EnchantmentHelper.runIterationOnItem(item,(entry,amount)-> {
                for(var slot:slots) if(entry.value().matchingSlot(slot)) {
                    visitor.accept(entry,amount,new net.minecraft.world.item.enchantment.EnchantedItemInUse(item,slot,owner));
                    break;
                }
            });
        }
        ci.cancel();
    }

    @WrapOperation(method = "doPostAttackEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getWeaponItem()Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack above$postAttack(LivingEntity attacker, Operation<ItemStack> original) {
        return EnchantmentInheritance.tool(attacker, original.call(attacker), true);
    }

}
