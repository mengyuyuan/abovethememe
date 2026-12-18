package com.abovethememe.fabric.client;

import com.abovethememe.client.render.MinedEntityItemRenderer;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.fabric.*;
import com.abovethememe.fabric.Events.*;
import com.abovethememe.fabric.Events.TickEvent.Phase;
import com.abovethememe.fabric.client.ClientEvents.*;
import com.abovethememe.fabric.client.ClientEvents.RenderLevelStageEvent.Stage;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.photo.FilmItemRenderer;
import com.abovethememe.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackType;
import org.joml.Matrix4f;

public final class ClientInit implements ClientModInitializer {
    private static final Bus BUS=Platform.EVENT_BUS;
    @Override public void onInitializeClient() {
        for (var module : com.abovethememe.yulong.ModuleType.values()) {
            boolean cutout=switch (module) {
                case GATE, GLASS, HATCH, FILM -> true;
                default -> module.portal();
            };
            if (!cutout) continue;
            net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE.putBlock(
                    com.abovethememe.registry.ModBlocks.station(module), net.minecraft.client.renderer.RenderType.cutout());
        }
        ClientConfig.SPEC.load(Platform.Paths.CONFIGDIR.get().resolve("abovethememe-client.json"));
        BUS.install("client");
        ModNetwork.CHANNEL.initClient();
        BUS.post(new RegisterKeyMappingsEvent());
        BUS.post(new FMLClientSetupEvent());
        BUS.post(new EntityRenderersEvent.RegisterRenderers());
        BUS.post(new RegisterClientTooltipComponentFactoriesEvent());
        BUS.post(new RegisterClientReloadListenersEvent(listener->Reload.register(PackType.CLIENT_RESOURCES,listener)));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,access)->BUS.post(new RegisterClientCommandsEvent(dispatcher)));
        CoreShaderRegistrationCallback.EVENT.register(ctx -> BUS.post(new RegisterShadersEvent(ctx)));
        BuiltinItemRendererRegistry.INSTANCE.register(ModItems.MINED_ENTITY_BLOCK.get(),
                (stack,mode,poses,buffers,light,overlay)->MinedEntityItemRenderer.getInstance().renderByItem(stack,mode,poses,buffers,light,overlay));
        BuiltinItemRendererRegistry.INSTANCE.register(ModItems.FILM_ITEM.get(),
                (stack,mode,poses,buffers,light,overlay)->FilmItemRenderer.instance().renderByItem(stack,mode,poses,buffers,light,overlay));
        ClientPlayConnectionEvents.DISCONNECT.register((net,mc)->BUS.post(new ClientPlayerNetworkEvent.LoggingOut()));
        ClientEntityEvents.ENTITY_LOAD.register((entity,world)->BUS.post(new EntityJoinLevelEvent(entity,false)));
        ClientEntityEvents.ENTITY_UNLOAD.register((entity,world)->BUS.post(new EntityLeaveLevelEvent(entity)));
        if (!GameVersion.MODERN) {
            ClientTickEvents.START_CLIENT_TICK.register(mc-> BUS.post(new TickEvent.ClientTickEvent(Phase.START)));
            ClientTickEvents.START_WORLD_TICK.register(world-> BUS.post(new TickEvent.LevelTickEvent(world,Phase.START)));
        }
        ClientTickEvents.END_CLIENT_TICK.register(mc-> BUS.post(new TickEvent.ClientTickEvent(Phase.END)));
        ClientTickEvents.END_WORLD_TICK.register(world-> BUS.post(new TickEvent.LevelTickEvent(world,Phase.END)));
        WorldRenderEvents.AFTER_SETUP.register(ctx->world(ctx,Stage.AFTER_SKY));
        WorldRenderEvents.BEFORE_ENTITIES.register(ctx-> world(ctx,Stage.AFTER_SOLID_BLOCKS));
        WorldRenderEvents.AFTER_ENTITIES.register(ctx-> world(ctx,Stage.AFTER_ENTITIES));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ctx-> world(ctx,Stage.AFTER_TRANSLUCENT_BLOCKS));
        WorldRenderEvents.LAST.register(ctx-> {
            world(ctx,Stage.AFTER_PARTICLES);
            world(ctx,Stage.AFTER_LEVEL);
        });
        WorldRenderEvents.BEFORE_BLOCK_OUTLINE.register((ctx,hit)-> !(hit instanceof net.minecraft.world.phys.BlockHitResult block)
                || !BUS.post(new RenderHighlightEvent.Block(block)));
        ScreenEvents.AFTER_INIT.register((mc,screen,w,h)->{
            ScreenKeyboardEvents.allowKeyPress(screen).register((s,k,sc,m)->!BUS.post(new ScreenEvent.KeyPressed.Pre(s,k,sc)));
            ScreenKeyboardEvents.allowKeyRelease(screen).register((s,k,sc,m)->!BUS.post(new ScreenEvent.KeyReleased.Pre(s,k,sc)));
            ScreenMouseEvents.allowMouseClick(screen).register((s,x,y,b)->!BUS.post(new ScreenEvent.MouseButtonPressed.Pre(s,x,y,b)));
            ScreenMouseEvents.allowMouseRelease(screen).register((s,x,y,b)->!BUS.post(new ScreenEvent.MouseButtonReleased.Pre(s,x,y,b)));
            ScreenMouseEvents.allowMouseScroll(screen).register((s,x,y,horiz,vert)->!BUS.post(new ScreenEvent.MouseScrolled.Pre(s,x,y,vert)));
        });
        ClientVersion.install();
    }

    public static void world(WorldRenderContext ctx,Stage stage) {
        if (ctx==null || Minecraft.getInstance().level==null) return;
        var pose=ctx.matrixStack();
        if (pose==null) pose=new PoseStack();
        var view=ClientVersion.view(ctx,pose);
        pose.pushPose();
        try {
            BUS.post(new RenderLevelStageEvent(stage,ctx.camera(),pose,ctx.projectionMatrix(),view,
                    ctx.frustum(),ClientVersion.partial(ctx)));
        } finally { pose.popPose(); }
    }
}
