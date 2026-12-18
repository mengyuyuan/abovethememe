package com.abovethememe.client.longji;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.longji.SpineBody;
import com.abovethememe.entity.SpineProjection;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SpineAction;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID,value=Dist.CLIENT)
public final class SpineClient {
    private SpineClient() {}

    @SubscribeEvent public static void join(EntityJoinLevelEvent event) {
        if(event.getLevel().isClientSide && event.getEntity() instanceof SpineProjection e) SpineLens.track(e);
    }
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if(event.getLevel().isClientSide && event.getEntity() instanceof SpineProjection e) SpineLens.untrack(e);
    }

    @SubscribeEvent public static void keys(ClientTickEvent.Post event) {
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

    @SubscribeEvent public static void frame(RenderGuiLayerEvent.Pre event) {
        var mc=Minecraft.getInstance();
        if(mc.player==null || !mc.options.getCameraType().isFirstPerson()) return;
        var layer=event.getName();
        if(layer.equals(VanillaGuiLayers.CROSSHAIR) && SpineLens.find(mc.player)!=null)
            event.setCanceled(true);
        if(layer.equals(VanillaGuiLayers.OVERLAY_MESSAGE) && mc.player.getVehicle() instanceof SpineProjection e
                && e.age()<61) event.setCanceled(true);
    }

    @SubscribeEvent public static void names(RenderGuiEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(mc.player!=null && !mc.options.hideGui && mc.player.getVehicle() instanceof SpineProjection seat)
            SpineNames.hud(event.getGuiGraphics(),seat.age()+event.getPartialTick().getGameTimeDeltaPartialTick(false));
    }
}
