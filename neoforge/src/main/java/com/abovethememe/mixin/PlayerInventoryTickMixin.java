package com.abovethememe.mixin;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Forge dispatches armor callbacks before ItemStack.inventoryTick and custom
 * onInventoryTick implementations may omit the vanilla callback altogether. */
@Mixin(Inventory.class)
public abstract class PlayerInventoryTickMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/world/item/ItemStack;inventoryTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;IZ)V"))
    private void abovethememe$sourceTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected,
                                         Operation<Void> original) {
        if (entity instanceof Player player && StackData.hasTag(stack) && StackData.getTag(stack).contains(ConceptItemGrafting.TAG_GRAFTED_TRAITS))
            ConceptItemGrafting.executeGraftedInventoryTick(level,player,stack,slot,selected);
        if (!ItemMechanicInspector.isSpecialSevered(stack)) {
            original.call(stack,level,entity,slot,selected);
        } else if (stack.getPopTime() > 0) {
            stack.setPopTime(stack.getPopTime()-1);
        }
    }
}
