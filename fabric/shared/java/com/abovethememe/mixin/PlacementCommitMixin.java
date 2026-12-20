package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.PlacementPower;
import com.abovethememe.core.conceptknife.PlacementSnapshots;
import com.abovethememe.core.conceptknife.ToolWork;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
public abstract class PlacementCommitMixin {
    @WrapOperation(method="useOn",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/Item;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult oob$place(Item item,UseOnContext ctx,Operation<InteractionResult> nativeUse) {
        return PlacementSnapshots.wrap(ctx,()->{
            if (PlacementPower.surfaceCall(ctx))
                return item.use(ctx.getLevel(),ctx.getPlayer(),ctx.getHand()).getResult();
            var host=ctx.getItemInHand();
            if (!ctx.getLevel().isClientSide && ToolWork.installed(host)) {
                var work=ToolWork.held(ctx);
                if (work!=InteractionResult.PASS || ToolWork.blocked(host)) return work;
            }
            return nativeUse.call(item,ctx);
        });
    }
}
