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
    @ModifyReturnValue(method="getEnchantmentLevel(Lnet/minecraft/world/item/enchantment/Enchantment;Lnet/minecraft/world/entity/LivingEntity;)I",at=@At("RETURN"))
    private static int abovethememe$ownerLevel(int current, Enchantment enchantment, LivingEntity owner) {
        return EnchantmentInheritance.level(current,enchantment,owner);
    }

    @ModifyReturnValue(method="getItemEnchantmentLevel",at=@At("RETURN"))
    private static int abovethememe$useLevel(int current, Enchantment enchantment, ItemStack stack) {
        return EnchantmentInheritance.onUse(current,enchantment,stack);
    }

    @WrapOperation(method={"doPostDamageEffects","doPostHurtEffects"},at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/LivingEntity;getAllSlots()Ljava/lang/Iterable;"))
    private static Iterable<ItemStack> abovethememe$callbacks(LivingEntity owner, Operation<Iterable<ItemStack>> original) {
        return EnchantmentInheritance.slots(owner,original.call(owner));
    }

    @WrapOperation(method="getRandomItemWith(Lnet/minecraft/world/item/enchantment/Enchantment;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Predicate;)Ljava/util/Map$Entry;",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getItemEnchantmentLevel(Lnet/minecraft/world/item/enchantment/Enchantment;Lnet/minecraft/world/item/ItemStack;)I"))
    private static int abovethememe$eligible(Enchantment enchant, ItemStack candidate, Operation<Integer> original,
                                             Enchantment requested, LivingEntity owner) {
        return EnchantmentInheritance.level(original.call(enchant,candidate),enchant,owner);
    }
}
