package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.UpgradePart;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="ironfurnaces.blocks.furnaces.BlockIronFurnaceBase", remap=false)
public abstract class IronFurnaceBlockMixin {
    // First hand read snapshots the physical stack. Only the second read decides
    // whether to dispatch to interactAugment.
    @ModifyExpressionValue(method={"use","m_6227_"}, at={
            @At(value="INVOKE", ordinal=1, target="Lnet/minecraft/world/entity/player/Player;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"),
            @At(value="INVOKE", ordinal=1, target="Lnet/minecraft/world/entity/player/Player;m_21120_(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;")
    }, require=0, remap=false)
    private ItemStack abovethememe$rightClick(ItemStack hand) {
        return UpgradePart.effective(hand);
    }

    // Stop before installation: the final hand read must shrink the real stack.
    @ModifyExpressionValue(method="interactAugment", at={
            @At(value="INVOKE", target="Lnet/minecraft/world/entity/player/Player;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"),
            @At(value="INVOKE", target="Lnet/minecraft/world/entity/player/Player;m_21120_(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;")
    }, slice=@Slice(to=@At(value="NEW", target="net/minecraft/world/item/ItemStack")), require=0, remap=false)
    private ItemStack abovethememe$selectSocket(ItemStack hand) {
        return UpgradePart.effective(hand);
    }

    // Native creative replacement silently discards the old socket contents.
    // Leave a grafted host in place so it can be retrieved from the menu.
    @Inject(method="interactAugment", at={
            @At(value="INVOKE", ordinal=0, target="Lnet/minecraft/world/entity/player/Player;isCreative()Z"),
            @At(value="INVOKE", ordinal=0, target="Lnet/minecraft/world/entity/player/Player;m_7500_()Z")
    }, cancellable=true, require=0, remap=false)
    private void abovethememe$protectHost(Level level, BlockPos pos, Player player, InteractionHand hand,
                                        ItemStack snapshot, CallbackInfoReturnable<InteractionResult> result,
                                        @Local(ordinal=0) int socket) {
        if (player.isCreative() && level.getBlockEntity(pos) instanceof Container furnace
                && UpgradePart.has(furnace.getItem(socket))) {
            player.displayClientMessage(Component.literal("请先从熔炉升级槽取出已嫁接的物品"),true);
            result.setReturnValue(InteractionResult.CONSUME);
        }
    }

    // Rebuilding from the item and its ordinary tag loses Forge capabilities.
    @WrapOperation(method="interactAugment", at=@At(value="NEW",
            target="(Lnet/minecraft/world/level/ItemLike;I)Lnet/minecraft/world/item/ItemStack;"), require=0, remap=false)
    private ItemStack abovethememe$installHost(ItemLike item, int count, Operation<ItemStack> create,
                                              @Local(argsOnly=true) ItemStack snapshot) {
        return UpgradePart.has(snapshot) ? snapshot.copyWithCount(count) : create.call(item, count);
    }
}
