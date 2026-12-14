package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.WearableRules;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import org.spongepowered.asm.mixin.Mixin;

/** These three methods are inherited interface defaults in Forge 47.4. Keep
 * direct stack queries local, even if the owner has a separate borrowed rule. */
@Mixin(value = ItemStack.class, remap = false)
public abstract class RuleStackMixin implements IItemStackExtension {
    @Override
    public boolean canWalkOnPowderedSnow(LivingEntity wearer) {
        ItemStack stack = (ItemStack)(Object)this;
        return !WearableRules.disabled(stack,WearableRules.Rule.SNOW) && stack.getItem().canWalkOnPowderedSnow(stack,wearer);
    }

    @Override
    public boolean makesPiglinsNeutral(LivingEntity wearer) {
        ItemStack stack = (ItemStack)(Object)this;
        return !WearableRules.disabled(stack,WearableRules.Rule.PIGLINS) && stack.getItem().makesPiglinsNeutral(stack,wearer);
    }

    @Override
    public boolean isEnderMask(Player player, EnderMan enderman) {
        ItemStack stack = (ItemStack)(Object)this;
        return !WearableRules.disabled(stack,WearableRules.Rule.MASK) && stack.getItem().isEnderMask(stack,player,enderman);
    }
}
