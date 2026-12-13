package com.abovethememe.client.egg;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.UseAnim;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class EggClientEvents {
    @SubscribeEvent public static void keys(ClientTickEvent.Post event) {
        EggHud.step();
    }
    @SubscribeEvent public static void overlay(RenderGuiLayerEvent.Post event) {
        if (VanillaGuiLayers.HOTBAR.equals(event.getName())) EggHud.draw(event.getGuiGraphics());
    }
    @SubscribeEvent public static void mouth(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() != Minecraft.getInstance().player || !EggHud.wearing()) return;
        var anim = event.getItem().getUseAnimation();
        if (anim == UseAnim.EAT || anim == UseAnim.DRINK) event.setCanceled(true);
    }
    @SubscribeEvent public static void quit(ClientPlayerNetworkEvent.LoggingOut event) {
        EggHud.leave();
    }
}
