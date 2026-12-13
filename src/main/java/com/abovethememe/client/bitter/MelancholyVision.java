package com.abovethememe.client.bitter;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.shader.ShaderCompatBridge;
import com.mojang.math.Axis;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Screen-local colour grading, with a separate observer-only shiver. No changes to weather, player input or light. */
@Mod.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID, value=Dist.CLIENT)
public final class MelancholyVision {
    private MelancholyVision() {}

    private static PostChain owned;
    private static int loadedStage;
    private static int failedStage;
    private static long chestUntil;
    private static int chestId = -1;
    static void openChest(long now, int id) {
        chestUntil=now+240;
        chestId=id;
    }

    private static void release() {
        var renderer = Minecraft.getInstance().gameRenderer;
        if (owned != null && renderer != null && renderer.currentEffect() == owned) renderer.shutdownEffect();
        owned = null;
        loadedStage = 0;
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        release();
        chestUntil = 0;
        failedStage = 0;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        int stage = BitterRootRenderer.stage(mc.player);
        if (mc.level!=null && mc.player!=null && mc.player.containerMenu.containerId==chestId
                && mc.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen
                && mc.level.getGameTime()<chestUntil) stage=Math.max(stage,2);
        if (stage == 0 || mc.level == null || mc.getCameraEntity() != mc.player || ShaderCompatBridge.isShaderPackActive()) {
            if (owned != null) release();
            failedStage = 0;
            return;
        }
        var renderer = mc.gameRenderer;
        var active = renderer.currentEffect();
        if (active != owned) {
            owned = null;
            loadedStage = 0;
            if (active != null) return;
        }
        if (stage == loadedStage || stage == failedStage) return;
        release();
        var id = ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID,
                "shaders/post/bitter_" + stage + ".json");
        renderer.loadEffect(id);
        var effect = renderer.currentEffect();
        if (effect == null) {
            failedStage = stage;
            return;
        }
        owned = effect;
        loadedStage = stage;
        failedStage = 0;
    }

    @SubscribeEvent
    public static void shadeInventory(ScreenEvent.Render.Post event) {
        var mc=Minecraft.getInstance();
        if (owned==null || mc.level==null || mc.player==null || mc.gameRenderer.currentEffect()!=owned
                || mc.player.containerMenu.containerId!=chestId || mc.level.getGameTime()>=chestUntil
                || !(event.getScreen() instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen)) return;
        // Vanilla grades the world before GUI rendering. The marked chest must also touch
        // the actual contents, so grade its finished frame without replacing the active pass.
        event.getGuiGraphics().flush();
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        try {
            owned.process(event.getPartialTick());
        } finally {
            mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.setShaderColor(1,1,1,1);
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableBlend();
        }
    }

    @SubscribeEvent
    public static void fog(ViewportEvent.ComputeFogColor event) {
        int stage = BitterRootRenderer.stage(Minecraft.getInstance().player);
        if (stage == 0) return;
        float weight = .12f * stage;
        float mean = .3f*event.getRed() + .59f*event.getGreen() + .11f*event.getBlue();
        event.setRed(Mth.lerp(weight, event.getRed(), mean*.46f));
        event.setGreen(Mth.lerp(weight, event.getGreen(), mean*.53f));
        event.setBlue(Mth.lerp(weight, event.getBlue(), mean*.65f));
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void shiver(RenderPlayerEvent.Pre event) {
        var p = event.getEntity();
        if (p == Minecraft.getInstance().player || p.getPose() != Pose.STANDING || p.isPassenger()) return;
        int stage = BitterRootRenderer.stage(p);
        if (stage == 0) return;
        float t = (p.tickCount + Math.floorMod(p.getId(),150)) % 150 + event.getPartialTick();
        if (t > 45) return;
        float weight = Mth.sin(t*Mth.PI/45);
        // The dispatcher supplies a per-entity pose. Do not alter the player's actual yaw or hitbox.
        var pose = event.getPoseStack();
        pose.translate(.008*stage*weight*Mth.sin(t*1.9f),0,0);
        pose.mulPose(Axis.YP.rotationDegrees(-p.yBodyRot));
        pose.mulPose(Axis.XP.rotationDegrees(2.1f*stage*weight));
        pose.mulPose(Axis.YP.rotationDegrees(p.yBodyRot));
    }
}
