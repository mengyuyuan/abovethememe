package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ToolUsers;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = "net.darkhax.botanypots.common.impl.Helpers", remap = false)
public abstract class BotanyPotMixin {
    @ModifyExpressionValue(method = {"getRequiredGrowthTicks", "getTotalYield"}, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/darkhax/botanypots/common/api/context/BotanyPotContext;getHarvestItem()Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack above$harvest(ItemStack tool, @Coerce Object context, Level level) {
        return ToolUsers.harvest(context, level, tool);
    }
}
