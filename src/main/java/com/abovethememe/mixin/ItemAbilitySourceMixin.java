package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.AbilitySource;
import com.abovethememe.core.resonance.ActionMedia;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

/** Bind an emission to the stack actually executing its callback, even for an offhand cast. */
@Mixin(ItemStack.class)
public abstract class ItemAbilitySourceMixin {
    @WrapMethod(method = "hurtAndBreak")
    private void abovethememe$wear(int amount, LivingEntity owner, java.util.function.Consumer<LivingEntity> onBreak,
                                   Operation<Void> original) {
        try (var scope = AbilitySource.enter(owner,(ItemStack)(Object)this,-1)) {
            original.call(amount,owner,onBreak);
        }
    }

    @WrapMethod(method = "use")
    private InteractionResultHolder<ItemStack> abovethememe$sourceUse(Level level, Player player, InteractionHand hand,
                                                                      Operation<InteractionResultHolder<ItemStack>> original) {
        if (level.isClientSide) return original.call(level, player, hand);
        AbilitySource context = AbilitySource.enter(player, (ItemStack)(Object)this, -1);
        try (var use = new ActionMedia.ItemUse(player, -1)) {
            return original.call(level, player, hand);
        } finally {
            context.close();
        }
    }

    @WrapMethod(method = {"releaseUsing", "onUseTick"})
    private void abovethememe$sourceTick(Level level, LivingEntity owner, int remaining, Operation<Void> original) {
        if (level.isClientSide) {
            original.call(level, owner, remaining);
            return;
        }
        AbilitySource context = AbilitySource.enter(owner, (ItemStack)(Object)this, remaining);
        try (var use = new ActionMedia.ItemUse(owner, remaining)) {
            original.call(level, owner, remaining);
        } finally {
            context.close();
        }
    }
}
