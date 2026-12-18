package com.abovethememe.fabric.client;

import com.abovethememe.fabric.Events;
import com.abovethememe.fabric.Platform;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

final class ClientVersion {
    static float frameTime() { return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false); }
    static void install() {
        ItemTooltipCallback.EVENT.register((stack,ctx,flags,lines)->
            Platform.EVENT_BUS.post(new Events.ItemTooltipEvent(Minecraft.getInstance().player,stack,lines)));
        HudRenderCallback.EVENT.register((gui,t)->Platform.EVENT_BUS.post(
            new ClientEvents.RenderGuiEvent.Post(gui,t.getGameTimeDeltaPartialTick(false))));
    }
    static Matrix4f view(WorldRenderContext ctx,PoseStack pose) { return new Matrix4f(ctx.positionMatrix()); }
    static float partial(WorldRenderContext ctx) { return ctx.tickCounter().getGameTimeDeltaPartialTick(false); }
}
