package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.UseEmissions;
import com.abovethememe.core.conceptknife.ToolWork;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.extensions.IForgeItemStack;
import org.spongepowered.asm.mixin.Mixin;

/** In 47.4 these are inherited interface defaults. A HEAD injection on ItemStack
 * itself would have no bytecode to intercept. Repeat Forge's direct Item calls here because Mixin rewrites interface invokespecial. */
@Mixin(value = ItemStack.class, remap = false)
public abstract class ItemToolActionMixin implements IForgeItemStack {
    @Override
    public net.minecraft.world.food.FoodProperties getFoodProperties(net.minecraft.world.entity.LivingEntity user) {
        var stack=(ItemStack)(Object)this;
        if (stack.hasTag()) {
            var meal=com.abovethememe.core.conceptknife.NativeMeal.preview(stack);
            if (!meal.isEmpty()) return meal.getFoodProperties(user);
            if (com.abovethememe.core.conceptknife.NativeMeal.cut(stack)) return null;
        }
        return stack.getItem().getFoodProperties(stack,user);
    }

    @Override
    public boolean canElytraFly(net.minecraft.world.entity.LivingEntity owner) {
        var stack = (ItemStack)(Object)this;
        return !ItemMechanicInspector.isSpecialSevered(stack) && stack.getItem().canElytraFly(stack,owner);
    }

    @Override
    public boolean elytraFlightTick(net.minecraft.world.entity.LivingEntity owner, int ticks) {
        var stack = (ItemStack)(Object)this;
        if (com.abovethememe.core.conceptknife.CurioApiBridge.forwardedFlight(stack)) return true;
        return !ItemMechanicInspector.isSpecialSevered(stack) && stack.getItem().elytraFlightTick(stack,owner,ticks);
    }

    @Override
    public boolean canPerformAction(ToolAction action) {
        ItemStack stack = (ItemStack)(Object)this;
        if (stack.hasTag()) {
            if (ConceptItemGrafting.executeGraftedCanPerformAction(stack, action)) return true;
            Boolean split=ToolWork.override(stack,action.name());
            if (split!=null) return split;
            if (ItemMechanicInspector.isSpecialSevered(stack)) return false;
        }
        return stack.getItem().canPerformAction(stack, action);
    }

    @Override
    public boolean onBlockStartBreak(BlockPos pos, Player player) {
        ItemStack stack = (ItemStack)(Object)this;
        if (stack.hasTag()) {
            Boolean decision = ConceptItemGrafting.executeGraftedStartBreak(stack, pos, player);
            if (decision != null) return decision;
            if (ItemMechanicInspector.isSpecialSevered(stack)) return false;
        }
        return !stack.isEmpty() && UseEmissions.gesture(stack,player,UseEmissions.Gesture.START,null,pos,
                ()->stack.getItem().onBlockStartBreak(stack,pos,player));
    }
}
