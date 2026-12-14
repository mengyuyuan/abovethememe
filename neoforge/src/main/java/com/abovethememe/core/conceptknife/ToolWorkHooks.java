package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class ToolWorkHooks {
    private ToolWorkHooks() {}

    static boolean supports(ItemStack source,String name) {
        return source.getItem().canPerformAction(source,ItemAbility.get(name));
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void modify(BlockEvent.BlockToolModificationEvent event) {
        if (ToolWork.deny(event.getHeldItemStack(),event.getItemAbility().name())) event.setCanceled(true);
    }
}
