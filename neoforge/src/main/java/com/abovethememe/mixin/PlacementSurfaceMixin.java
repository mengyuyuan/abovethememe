package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ToolWork;
import com.abovethememe.core.conceptknife.PlacementPower;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keep native water-surface use inside the same Forge snapshot transaction. */
@Mixin(CommonHooks.class)
public abstract class PlacementSurfaceMixin {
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
