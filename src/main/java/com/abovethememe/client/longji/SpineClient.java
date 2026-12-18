package com.abovethememe.client.longji;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.longji.SpineBody;
import com.abovethememe.entity.SpineProjection;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SpineAction;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID,value=Dist.CLIENT)
public final class SpineClient {
    private SpineClient() {}

    @SubscribeEvent public static void join(EntityJoinLevelEvent event) {
        if(event.getLevel().isClientSide && event.getEntity() instanceof SpineProjection e) SpineLens.track(e);
    }
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if(event.getLevel().isClientSide && event.getEntity() instanceof SpineProjection e) SpineLens.untrack(e);
    }

    @SubscribeEvent public static void keys(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END) return;
        var mc=Minecraft.getInstance();
        boolean ready=mc.screen==null && mc.player!=null && SpineBody.visible(mc.player);
        while(ClientSetup.DRAGON_RUSH.consumeClick()) if(ready) ModNetwork.sendToServer(new SpineAction(false));
        while(ClientSetup.DRAGON_NINE.consumeClick()) if(ready) ModNetwork.sendToServer(new SpineAction(true));
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void player(RenderPlayerEvent.Pre event) {
        if(event.getEntity().getVehicle() instanceof SpineProjection) event.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void hand(RenderHandEvent event) {
        var p=Minecraft.getInstance().player;
        if(p!=null && SpineLens.find(p)!=null) event.setCanceled(true);
    }

    @SubscribeEvent public static void frame(RenderGuiOverlayEvent.Pre event) {
        var mc=Minecraft.getInstance();
        if(mc.player==null || !mc.options.getCameraType().isFirstPerson()) return;
        var layer=event.getOverlay().id();
        if(layer.equals(VanillaGuiOverlay.CROSSHAIR.id()) && SpineLens.find(mc.player)!=null)
            event.setCanceled(true);
        if(layer.equals(VanillaGuiOverlay.RECORD_OVERLAY.id()) && mc.player.getVehicle() instanceof SpineProjection e
                && e.age()<61) event.setCanceled(true);
    }

    @SubscribeEvent public static void names(RenderGuiEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(mc.player!=null && !mc.options.hideGui && mc.player.getVehicle() instanceof SpineProjection seat)
            SpineNames.hud(event.getGuiGraphics(),seat.age()+event.getPartialTick());
    }
}
