package com.abovethememe.client.slice;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.GateState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class GateRenderer {
    private static final String KIND = "abovethememe:gate_view", UNTIL = "abovethememe:gate_until";

    public static void receive(GateState state) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(state.entityId()) instanceof Player p)
                || !p.getUUID().equals(state.player())) return;
        var tag = p.getPersistentData();
        tag.putInt(KIND,state.kind());
        tag.putInt(UNTIL,p.tickCount + 60);
    }

    private static int kind(Player p) {
        if (p == null || !p.isAlive() || p.isSpectator() || p.isPassenger()) return 0;
        var tag = p.getPersistentData();
        return tag.getInt(UNTIL) > p.tickCount ? tag.getInt(KIND) : 0;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void body(RenderPlayerEvent.Pre e) {
        if (!(e.getEntity() instanceof AbstractClientPlayer p)) return;
        if (p instanceof PhotoDouble past && past.shaped()) {
            e.setCanceled(true);
            past.draw(e.getPoseStack(),e.getMultiBufferSource(),e.getPackedLight());
            return;
        }
        int kind = kind(p);
        if (kind == 0) return;
        e.setCanceled(true);
        var mc = Minecraft.getInstance();
        if (mc.player == null || p.isInvisibleTo(mc.player)) return;
        float pt = e.getPartialTick();
        float yaw = Mth.rotLerp(pt,p.yRotO,p.getYRot());
        var stack = e.getPoseStack();
        stack.pushPose();
        try {
            new GateMesh(stack,e.getMultiBufferSource()).draw(p,kind,p.tickCount+pt,yaw);
        } finally {
            stack.popPose();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hand(RenderHandEvent e) {
        if (kind(Minecraft.getInstance().player) != 0) e.setCanceled(true);
    }

    static net.minecraft.resources.ResourceLocation skin(AbstractClientPlayer p) {
        return p.getSkinTextureLocation();
    }

    static void position(VertexConsumer out, org.joml.Matrix4f matrix, float x, float y, float z) {
        out.vertex(matrix,x,y,z).endVertex();
    }

    static boolean slim(AbstractClientPlayer p) {
        return "slim".equals(p.getModelName());
    }

    static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z, float u, float v,
                       int r, int g, int b, int alpha) {
        vertex(out,pose,x,y,z,u,v,r,g,b,alpha,LightTexture.FULL_BRIGHT);
    }

    static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z, float u, float v,
                       int r, int g, int b, int alpha, int light) {
        out.vertex(pose.pose(),x,y,z).color(r,g,b,alpha).uv(u,v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(pose.normal(),0,1,0).endVertex();
    }
}
