package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.UseEmissions;
import com.abovethememe.core.conceptknife.ToolWork;
import com.abovethememe.core.conceptknife.PlacementPower;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Isolate the native item calls from the surrounding loader events. */
@Mixin(CommonHooks.class)
public abstract class PlacementSurfaceMixin {
    // AttackEntityEvent has already run and may have cancelled or changed the hand.
    @WrapOperation(method="onPlayerAttackTarget",remap=false,at=@At(value="INVOKE",remap=false,
            target="Lnet/minecraft/world/item/Item;onLeftClickEntity(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)Z"))
    private static boolean above$observeLeft(Item item,ItemStack stack,Player player,Entity target,Operation<Boolean> original) {
        return UseEmissions.gesture(stack,player,UseEmissions.Gesture.LEFT,target,null,
                ()->original.call(item,stack,player,target));
    }

    @WrapOperation(method="fireBlockBreak",remap=false,at=@At(value="INVOKE",remap=true,
            target="Lnet/minecraft/world/item/Item;canAttackBlock(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)Z"))
    private static boolean above$observeCheck(Item item,BlockState state,Level level,BlockPos pos,Player player,
                                              Operation<Boolean> original) {
        return UseEmissions.gesture(player.getMainHandItem(),player,UseEmissions.Gesture.CHECK,null,pos,
                ()->original.call(item,state,level,pos,player));
    }

    @WrapOperation(method="onPlaceItemIntoWorld",remap=false,at=@At(value="INVOKE",remap=true,
            target="Lnet/minecraft/world/item/Item;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"))
    private static InteractionResult abovethememe$surface(Item source, UseOnContext context, Operation<InteractionResult> original) {
        if (PlacementPower.surfaceCall(context))
            return source.use(context.getLevel(),context.getPlayer(),context.getHand()).getResult();
        var host=context.getItemInHand();
        if (ToolWork.installed(host)) {
            var work=ToolWork.held(context);
            if (work!=InteractionResult.PASS || ToolWork.blocked(host)) return work;
        }
        return original.call(source,context);
    }
}
