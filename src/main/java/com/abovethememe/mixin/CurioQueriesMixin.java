package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.CurioInheritance;
import com.abovethememe.core.conceptknife.CurioQueries;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** Keep physical storage intact. Curios' item overloads, isEquipped, and
 * CuriosHelper all delegate to these predicate methods in Curios 5.14. */
@Pseudo
@Mixin(targets = "top.theillusivec4.curios.common.capability.CurioInventoryCapability$CurioInventoryWrapper",
        remap = false)
public abstract class CurioQueriesMixin {
    @Shadow public abstract LivingEntity getWearer();

    // Skip the severed stack before the test, so the next real match can win.
    @WrapOperation(method = {"findFirstCurio(Ljava/util/function/Predicate;)Ljava/util/Optional;",
            "findCurios(Ljava/util/function/Predicate;)Ljava/util/List;"},
            at = @At(value = "INVOKE", target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z"),
            require = 0)
    private boolean abovethememe$active(Predicate<?> filter, Object candidate, Operation<Boolean> test) {
        return (!(candidate instanceof ItemStack stack) || !CurioInheritance.severed(stack))
                && test.call(filter, candidate);
    }

    @ModifyReturnValue(method = "findFirstCurio(Ljava/util/function/Predicate;)Ljava/util/Optional;",
            at = @At("RETURN"), require = 0)
    private Optional<Object> abovethememe$first(Optional<Object> actual, Predicate<ItemStack> filter) {
        return actual.isPresent() ? actual : CurioQueries.first(getWearer(), filter);
    }

    @ModifyReturnValue(method = "findCurios(Ljava/util/function/Predicate;)Ljava/util/List;",
            at = @At("RETURN"), require = 0)
    private List<Object> abovethememe$all(List<Object> actual, Predicate<ItemStack> filter) {
        return CurioQueries.all(getWearer(), actual, filter);
    }

    @ModifyReturnValue(method = "findCurios([Ljava/lang/String;)Ljava/util/List;",
            at = @At("RETURN"), require = 0)
    private List<Object> abovethememe$slots(List<Object> actual, String[] identifiers) {
        return CurioQueries.slots(getWearer(), actual, identifiers);
    }

    @ModifyReturnValue(method = "findCurio(Ljava/lang/String;I)Ljava/util/Optional;",
            at = @At("RETURN"), require = 0)
    private Optional<Object> abovethememe$slot(Optional<Object> actual, String id, int index) {
        return CurioQueries.slot(getWearer(), actual, id, index);
    }

    @ModifyReturnValue(method = "getFortuneLevel", at = @At("RETURN"), require = 0)
    private int abovethememe$fortune(int actual, LootContext loot) {
        return actual + CurioQueries.fortune(getWearer(), loot);
    }

    @ModifyReturnValue(method = "getLootingLevel", at = @At("RETURN"), require = 0)
    private int abovethememe$looting(int actual, DamageSource source, LivingEntity target, int level) {
        return actual + CurioQueries.looting(getWearer(), source, target, level);
    }
}
