package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.EnchantmentInheritance;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;

import com.abovethememe.core.conceptknife.RelationCuts;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ExperienceOrb.class)
public abstract class RelationOrbMixin implements com.abovethememe.core.dayun.SurfaceLoot.Attraction {
    @Shadow private Player followingPlayer;

    @Override public Player above$attractedTo() { return followingPlayer; }

    // After vanilla's periodic scan, before it applies acceleration. Pickup,
    // merging, age, XP value and Mending are untouched.
    @Inject(method="tick",at=@At(value="FIELD",
            target="Lnet/minecraft/world/entity/ExperienceOrb;followingPlayer:Lnet/minecraft/world/entity/player/Player;",
            ordinal=0))
    private void abovethememe$chooseXpEnd(CallbackInfo ci) {
        var orb=(ExperienceOrb)(Object)this;
        if (!orb.level().isClientSide) followingPlayer=RelationCuts.orbTarget(orb,followingPlayer);
    }

    @WrapOperation(method = "repairPlayerItems", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getRandomItemWith(Lnet/minecraft/core/component/DataComponentType;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Predicate;)Ljava/util/Optional;"))
    private Optional<EnchantedItemInUse> above$repairTarget(DataComponentType<?> effect, LivingEntity owner,
            Predicate<ItemStack> filter, Operation<Optional<EnchantedItemInUse>> original) {
        var selected = original.call(effect, owner, filter);
        if (selected.isPresent()) return selected;
        var loans = com.abovethememe.core.conceptknife.EquipmentLoans.active(owner);
        if (loans.isEmpty()) return selected;
        var candidates = new java.util.ArrayList<EnchantedItemInUse>();
        for (var slot : EquipmentSlot.values()) {
            var real = owner.getItemBySlot(slot);
            if (!real.isEmpty() && filter.test(real) && loans.keySet().stream().anyMatch(
                    ench -> ench.matchingSlot(slot) && ench.effects().has(effect)))
                candidates.add(new EnchantedItemInUse(real, slot, owner));
        }
        return net.minecraft.Util.getRandomSafe(candidates, owner.getRandom());
    }

    @WrapOperation(method = "repairPlayerItems", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;modifyDurabilityToRepairFromXp(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;I)I"))
    private int above$repairLevel(ServerLevel level, ItemStack gear, int xp, Operation<Integer> original,
                                  @Local(argsOnly = true) ServerPlayer owner) {
        return original.call(level, EnchantmentInheritance.tool(owner, gear, false), xp);
    }

}
