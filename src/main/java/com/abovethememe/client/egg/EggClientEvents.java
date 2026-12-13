package com.abovethememe.client.egg;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.UseAnim;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class EggClientEvents {
    @SubscribeEvent public static void keys(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) EggHud.step();
    }
    @SubscribeEvent public static void start(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) EggLens.beginFrame();
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void chat(RenderGuiOverlayEvent.Pre event) {
        if (VanillaGuiOverlay.CHAT_PANEL.id().equals(event.getOverlay().id())
                && EggLens.beforeChat(event.getGuiGraphics(),Minecraft.getInstance().options.renderDebug)) event.setCanceled(true);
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
