package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

@Mixin(AvoidEntityGoal.class)
public abstract class AvoidEntityGoalMixin {

    @WrapOperation(
            method = "canUse()Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;")
    )
    private <T extends Entity> List<T> abovethememe$ignoreCatsWithoutRepel(
            Level level, Class<T> entityClass, AABB aabb, Predicate<? super T> filter, Operation<List<T>> original) {
        List<T> found = original.call(level, entityClass, aabb, filter);
        if (found.isEmpty() || !(Cat.class.isAssignableFrom(entityClass) || Ocelot.class.isAssignableFrom(entityClass))) {
            return found;
        }
        List<T> filtered = new ArrayList<>(found.size());
        for (T e : found) {
            if (e instanceof LivingEntity le && NativeMobMechanicEngine.hasSeveredBio(le, NativeMobMechanicEngine.BIO_CAT_REPEL)) {
                continue;
            }
            filtered.add(e);
        }
        return filtered;
    }
}
