package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.Tools;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.WeatheringCopper;

@Mixin({AxeItem.class, HoeItem.class, ShovelItem.class})
abstract class ToolModificationMixin {
    @Inject(method="useOn", at=@At("HEAD"), cancellable=true)
    private void oob$beforeToolUse(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        var level=context.getLevel();
        var pos=context.getClickedPos();
        var state=level.getBlockState(pos);
        // Grafted tools call the donor tool on the actual host stack.
        String action;
        if ((Object)this instanceof HoeItem) action="till";
        else if ((Object)this instanceof ShovelItem) action=state.getBlock() instanceof CampfireBlock
                ? "shovel_douse" : "shovel_flatten";
        else if (WeatheringCopper.getPrevious(state).isPresent()) action="axe_scrape";
        else if (HoneycombItem.WAX_OFF_BY_BLOCK.get().containsKey(state.getBlock())) action="axe_wax_off";
        else action="axe_strip";
        if (Platform.EVENT_BUS.post(new BlockEvent.BlockToolModificationEvent(level,pos,context.getItemInHand(),
                Tools.Action.get(action)))) cir.setReturnValue(InteractionResult.PASS);
    }
}
