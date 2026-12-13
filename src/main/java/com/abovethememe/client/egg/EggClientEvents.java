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
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class EggClientEvents {
    @SubscribeEvent public static void keys(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) EggHud.step();
    }
    @SubscribeEvent public static void overlay(RenderGuiOverlayEvent.Post event) {
        if (VanillaGuiOverlay.HOTBAR.id().equals(event.getOverlay().id())) EggHud.draw(event.getGuiGraphics());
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
