package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.UpgradePart;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="ironfurnaces.blocks.furnaces.BlockIronFurnaceBase", remap=false)
public abstract class IronFurnaceBlockMixin {
    // 4.x snapshots the main hand in both methods. Its final read shrinks the physical host.
    @ModifyExpressionValue(method={"useWithoutItem","interactAugment"}, at=@At(value="INVOKE",ordinal=0,
            target="Lnet/minecraft/world/entity/player/Player;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"),
            require=0,remap=false)
    private ItemStack abovethememe$selectSocket(ItemStack hand) {
        return UpgradePart.effective(hand);
    }

    @Inject(method="interactAugment",at=@At(value="INVOKE",ordinal=0,
            target="Lnet/minecraft/world/entity/player/Player;isCreative()Z"),cancellable=true,require=0,remap=false)
    private void abovethememe$protectHost(Level level,BlockPos pos,Player player,
                                         CallbackInfoReturnable<InteractionResult> result,
                                         @Local(ordinal=0) int socket) {
        if (player.isCreative() && level.getBlockEntity(pos) instanceof Container furnace
                && UpgradePart.has(furnace.getItem(socket))) {
            player.displayClientMessage(Component.literal("请先取出熔炉升级槽中的物品"),true);
            result.setReturnValue(InteractionResult.CONSUME);
        }
    }

    @WrapOperation(method="interactAugment",at=@At(value="INVOKE",ordinal=1,
            target="Lnet/minecraft/world/item/ItemStack;copyWithCount(I)Lnet/minecraft/world/item/ItemStack;"),
            require=0,remap=false)
    private ItemStack abovethememe$installHost(ItemStack selected,int count,Operation<ItemStack> copy,
                                              @Local(argsOnly=true) Player player) {
        var held=player.getMainHandItem();
        return UpgradePart.has(held)?held.copyWithCount(count):copy.call(selected,count);
    }
}
