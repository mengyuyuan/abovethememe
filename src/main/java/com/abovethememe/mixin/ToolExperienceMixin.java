package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BorrowedMining;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.level.BlockEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Forge reads Silk Touch and Fortune before the start callback and before loot.
 * Supply the same enchantments here, leaving event listeners free to override XP. */
@Mixin(value = BlockEvent.BreakEvent.class, remap = false)
public abstract class ToolExperienceMixin {
    @WrapOperation(method="<init>", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;getEnchantmentLevel(Lnet/minecraft/world/item/enchantment/Enchantment;)I"))
    private int abovethememe$xp(ItemStack hand, Enchantment enchantment, Operation<Integer> original,
                                 Level level, BlockPos pos, BlockState state, Player player,
                                 @Share("tool") LocalRef<ItemStack> snapshot) {
        if (snapshot.get()==null) snapshot.set(BorrowedMining.experience(player,state,hand));
        return original.call(snapshot.get(),enchantment);
    }
}
