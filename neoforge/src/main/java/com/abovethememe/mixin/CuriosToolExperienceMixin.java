package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BorrowedMining;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Curios recomputes the break XP after Forge. Keep its own bonus, only substituting
 * the base enchantment reads. No event cancellation or listener priority changes. */
@Pseudo
@Mixin(targets="top.theillusivec4.curios.common.event.CuriosEventHandler", remap=false)
public abstract class CuriosToolExperienceMixin {
    @WrapOperation(method="onBreakBlock", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;getEnchantmentLevel(Lnet/minecraft/world/item/enchantment/Enchantment;)I"),
            require=0)
    private int abovethememe$curios(ItemStack hand, Enchantment enchantment, Operation<Integer> original,
                                   BlockEvent.BreakEvent event, @Share("tool") LocalRef<ItemStack> snapshot) {
        if (snapshot.get()==null) snapshot.set(BorrowedMining.experience(event.getPlayer(),event.getState(),hand));
        return original.call(snapshot.get(),enchantment);
    }
}
