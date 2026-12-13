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
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class EggClientEvents {
    @SubscribeEvent public static void keys(ClientTickEvent.Post event) {
        EggHud.step();
    }
    @SubscribeEvent public static void start(RenderFrameEvent.Pre event) {
        EggLens.beginFrame();
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void chat(RenderGuiLayerEvent.Pre event) {
        if (VanillaGuiLayers.CHAT.equals(event.getName())
                && EggLens.beforeChat(event.getGuiGraphics(),Minecraft.getInstance().getDebugOverlay().showDebugScreen())) event.setCanceled(true);
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void overlay(RenderGuiEvent.Post event) {
        EggHud.draw(event.getGuiGraphics());
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void menu(ScreenEvent.Render.Post event) {
        EggLens.afterMenu(event.getGuiGraphics(),event.getScreen());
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
