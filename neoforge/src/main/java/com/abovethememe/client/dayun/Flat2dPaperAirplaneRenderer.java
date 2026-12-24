package com.abovethememe.client.dayun;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.dayun.Flat2dPhysicsHandler;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Replaces the flattened 2D player silhouette with a crisp, watertight 6-panel Origami Paper Airplane
 * folded directly from the player's own 64x64 skin texture (opaque head/torso/leg UV panels).
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class Flat2dPaperAirplaneRenderer {

    private Flat2dPaperAirplaneRenderer() {
    }

    private enum Fold { NONE, BOAT, PLANE }

    // A fast boat also satisfies the old glide speed heuristic. Decide on one
    // shape before handling speed or local glide memory, including for observers.
    private static Fold fold(Player player) {
        int recorded=com.abovethememe.photo.Viewer.origami(player);
        if (recorded>=0) return recorded==1?Fold.BOAT:recorded==2?Fold.PLANE:Fold.NONE;
        if (player == null || player.isSpectator() || player.isPassenger()) return Fold.NONE;
        var cap = Flat2dCapabilityProvider.get(player).orElse(null);
        if (cap == null || !cap.is2d() || cap.getSurfaceMode() != SurfaceMode.STANDING_PAPER) return Fold.NONE;
        if (cap.ridingSurface()) return Fold.NONE;
        if (player!=Minecraft.getInstance().player)
            return cap.origami()==1?Fold.BOAT:cap.origami()==2?Fold.PLANE:Fold.NONE;
        if (Flat2dPhysicsHandler.onPaperWater(player)) return Fold.BOAT;
        if (player.onGround()) return Fold.NONE;
        return Flat2dCameraHandler.isLocalPaperAirplaneActive()?Fold.PLANE:Fold.NONE;
    }

    public static boolean isPaperAirplaneActive(Player player) {
        return fold(player) == Fold.PLANE;
    }

    public static boolean isPaperBoatActive(Player player) {
        return fold(player) == Fold.BOAT;
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (com.abovethememe.client.gui.TraitSeverScreen.isRenderingEntityPreview()) return;
        Player player = event.getEntity();
        Fold shape = fold(player);
        var flat=Flat2dCapabilityProvider.existing(player);
        if (flat!=null && flat.is2d() && player instanceof AbstractClientPlayer clientPlayer
                && !player.isSpectator() && !player.isPassenger()
                && com.abovethememe.photo.Viewer.origami(player)<0) {
            if (flat.ridingSurface()) {
                PaperMotion.clear(player);
                event.setCanceled(true);
                if (flat.carrierKind()!=com.abovethememe.core.dayun.SurfaceCarrier.PACK)
                    folding(clientPlayer,event.getPoseStack(),event.getMultiBufferSource(),
                            event.getPartialTick(),event.getPackedLight(),flat,null);
                return;
            }
            var blend=PaperMotion.sample(player,shape.ordinal(),event.getPartialTick());
            if (blend.folded()>.0001 && blend.boat()<.9999 && blend.plane()<.9999) {
                event.setCanceled(true);
                folding(clientPlayer,event.getPoseStack(),event.getMultiBufferSource(),
                        event.getPartialTick(),event.getPackedLight(),flat,blend);
                return;
            }
        } else PaperMotion.clear(player);
        if (shape == Fold.BOAT) {
            event.setCanceled(true);
            renderOrigamiPaperBoat(player, event.getPoseStack(), event.getMultiBufferSource(),
                    event.getPartialTick(), event.getPackedLight());
            return;
        }
        if (shape != Fold.PLANE) {
            return;
        }
        event.setCanceled(true);

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        float partialTick = event.getPartialTick();
        int light = event.getPackedLight();

        Minecraft mc = Minecraft.getInstance();
        double velY = (player == mc.player) ? player.getDeltaMovement().y : (player.getY() - player.yo);
        float yaw = Mth.rotLerp(partialTick, player.yRotO, player.getYRot());
        float yawDelta = Mth.wrapDegrees(player.getYRot() - player.yRotO);
        float bankRoll = Mth.clamp(-yawDelta * 2.4f, -32.0f, 32.0f);
        float pitch = Mth.clamp((float) (velY * 55.0), -20.0f, 22.0f);
        float flutter = Mth.sin((player.tickCount + partialTick) * 0.35f) * 2.0f;

        poseStack.pushPose();
        try {
            poseStack.translate(0.0, 0.56, 0.0);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
            poseStack.mulPose(Axis.ZP.rotationDegrees(bankRoll + flutter));

            ResourceLocation skinTex = (player instanceof AbstractClientPlayer acp)
                    ? acp.getSkin().texture()
                    : DefaultPlayerSkin.get(player.getUUID()).texture();
            VertexConsumer vc = buffer.getBuffer(RenderType.entitySolid(skinTex));
            PoseStack.Pose p = poseStack.last();

            // Shared origami vertices (nose along -Z, tail along +Z)
            float nlx = 0.02f, nrx = -0.02f, ny = 0.02f, nz = -0.95f;
            float nlOutX = 0.055f, nrOutX = -0.055f, nOutY = 0.024f, nOutZ = -0.92f;
            float nkx = 0.0f, nky = -0.025f, nkz = -0.91f;

            float flx = 0.14f, frx = -0.14f, fy = 0.04f, fz = 0.72f;
            float wlx = 0.72f, wrx = -0.72f, wy = 0.11f, wz = 0.68f;
            float kx = 0.0f, ky = -0.24f, kz = 0.58f;

            float tMid = 0.44f;
            float fmlx = Mth.lerp(tMid, nlx, flx), fmly = Mth.lerp(tMid, ny, fy), fmlz = Mth.lerp(tMid, nz, fz);
            float wmlx = Mth.lerp(tMid, nlOutX, wlx), wmly = Mth.lerp(tMid, nOutY, wy), wmlz = Mth.lerp(tMid, nOutZ, wz);
            float fmrx = Mth.lerp(tMid, nrx, frx), fmry = Mth.lerp(tMid, ny, fy), fmrz = Mth.lerp(tMid, nz, fz);
            float wmrx = Mth.lerp(tMid, nrOutX, wrx), wmry = Mth.lerp(tMid, nOutY, wy), wmrz = Mth.lerp(tMid, nOutZ, wz);

            // 1. Front Left Nose Panel (Head Face left half on top, Head Back on bottom)
            quadDoubleSided(vc, p,
                    nlx, ny, nz,
                    nlOutX, nOutY, nOutZ,
                    wmlx, wmly, wmlz,
                    fmlx, fmly, fmlz,
                    12.0f / 64.0f, 8.0f / 64.0f, 8.0f / 64.0f, 16.0f / 64.0f,
                    28.0f / 64.0f, 8.0f / 64.0f, 24.0f / 64.0f, 16.0f / 64.0f,
                    -0.12f, 0.99f, 0.0f,
                    255, 255, 255, 220, 224, 232, light);

            // 2. Front Right Nose Panel (Head Face right half on top, Head Back on bottom)
            quadDoubleSided(vc, p,
                    nrx, ny, nz,
                    nrOutX, nOutY, nOutZ,
                    wmrx, wmry, wmrz,
                    fmrx, fmry, fmrz,
                    12.0f / 64.0f, 8.0f / 64.0f, 16.0f / 64.0f, 16.0f / 64.0f,
                    28.0f / 64.0f, 8.0f / 64.0f, 32.0f / 64.0f, 16.0f / 64.0f,
                    0.12f, 0.99f, 0.0f,
                    246, 248, 252, 214, 218, 226, light);

            // 3. Rear Left Main Wing (Torso Front left half on top, Torso Back on bottom)
            quadDoubleSided(vc, p,
                    fmlx, fmly, fmlz,
                    wmlx, wmly, wmlz,
                    wlx, wy, wz,
                    flx, fy, fz,
                    24.0f / 64.0f, 20.0f / 64.0f, 20.0f / 64.0f, 32.0f / 64.0f,
                    36.0f / 64.0f, 20.0f / 64.0f, 32.0f / 64.0f, 32.0f / 64.0f,
                    -0.12f, 0.99f, 0.0f,
                    255, 255, 255, 220, 224, 232, light);

            // 4. Rear Right Main Wing (Torso Front right half on top, Torso Back on bottom)
            quadDoubleSided(vc, p,
                    fmrx, fmry, fmrz,
                    wmrx, wmry, wmrz,
                    wrx, wy, wz,
                    frx, fy, fz,
                    24.0f / 64.0f, 20.0f / 64.0f, 28.0f / 64.0f, 32.0f / 64.0f,
                    36.0f / 64.0f, 20.0f / 64.0f, 40.0f / 64.0f, 32.0f / 64.0f,
                    0.12f, 0.99f, 0.0f,
                    242, 244, 248, 212, 216, 224, light);

            // 5. Left Central V-Keel Wall (Leg/Pants front outer, Leg back inner)
            quadDoubleSided(vc, p,
                    nlx, ny, nz,
                    nkx, nky, nkz,
                    kx, ky, kz,
                    flx, fy, fz,
                    4.0f / 64.0f, 20.0f / 64.0f, 8.0f / 64.0f, 32.0f / 64.0f,
                    12.0f / 64.0f, 20.0f / 64.0f, 16.0f / 64.0f, 32.0f / 64.0f,
                    0.88f, -0.47f, 0.0f,
                    206, 212, 222, 186, 192, 204, light);

            // 6. Right Central V-Keel Wall (Leg/Pants front outer, Leg back inner)
            quadDoubleSided(vc, p,
                    nrx, ny, nz,
                    nkx, nky, nkz,
                    kx, ky, kz,
                    frx, fy, fz,
                    4.0f / 64.0f, 20.0f / 64.0f, 8.0f / 64.0f, 32.0f / 64.0f,
                    12.0f / 64.0f, 20.0f / 64.0f, 16.0f / 64.0f, 32.0f / 64.0f,
                    -0.88f, -0.47f, 0.0f,
                    206, 212, 222, 186, 192, 204, light);
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderOrigamiPaperBoat(Player player, PoseStack poseStack, MultiBufferSource buffer,
                                               float partialTick, int light) {
        float yaw = Mth.rotLerp(partialTick, player.yRotO, player.getYRot());
        float age = player.tickCount + partialTick;
        float bobY = Mth.sin(age * 0.16f) * 0.035f;
        float roll = Mth.cos(age * 0.13f) * 3.2f;

        poseStack.pushPose();
        try {
            // PaperWater holds the feet .07 below the surface. Let the keel sit
            // just below the waterline even at the highest point of the bob.
            poseStack.translate(0.0, 0.11 + bobY, 0.0);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - yaw));
            poseStack.mulPose(Axis.ZP.rotationDegrees(roll));

            ResourceLocation skinTex = (player instanceof AbstractClientPlayer acp)
                    ? acp.getSkin().texture()
                    : DefaultPlayerSkin.get(player.getUUID()).texture();
            VertexConsumer vc = buffer.getBuffer(RenderType.entitySolid(skinTex));
            PoseStack.Pose p = poseStack.last();

            // Tapered origami paper-boat hull (bow at -Z, stern at +Z, peak sail at y=0.58)
            float bowZ = -0.78f, sternZ = 0.78f;
            float topW = 0.42f, botW = 0.24f;
            float hullTopY = 0.22f, hullBotY = -0.10f;
            float sailTopY = 0.62f, sailBaseY = 0.02f;

            // 1. Left & Right Outward Boat Hull Side Walls (Torso UV)
            quadDoubleSided(vc, p,
                    0.0f, hullTopY, bowZ,
                    topW, hullTopY, 0.0f,
                    botW, hullBotY, 0.0f,
                    0.0f, hullBotY, bowZ * 0.76f,
                    20.0f / 64.0f, 20.0f / 64.0f, 28.0f / 64.0f, 32.0f / 64.0f,
                    32.0f / 64.0f, 20.0f / 64.0f, 40.0f / 64.0f, 32.0f / 64.0f,
                    0.85f, 0.35f, -0.35f,
                    245, 245, 250, 215, 220, 228, light);
            quadDoubleSided(vc, p,
                    topW, hullTopY, 0.0f,
                    0.0f, hullTopY, sternZ,
                    0.0f, hullBotY, sternZ * 0.76f,
                    botW, hullBotY, 0.0f,
                    20.0f / 64.0f, 20.0f / 64.0f, 28.0f / 64.0f, 32.0f / 64.0f,
                    32.0f / 64.0f, 20.0f / 64.0f, 40.0f / 64.0f, 32.0f / 64.0f,
                    0.85f, 0.35f, 0.35f,
                    240, 242, 248, 210, 216, 224, light);
            quadDoubleSided(vc, p,
                    0.0f, hullTopY, bowZ,
                    -topW, hullTopY, 0.0f,
                    -botW, hullBotY, 0.0f,
                    0.0f, hullBotY, bowZ * 0.76f,
                    20.0f / 64.0f, 20.0f / 64.0f, 28.0f / 64.0f, 32.0f / 64.0f,
                    32.0f / 64.0f, 20.0f / 64.0f, 40.0f / 64.0f, 32.0f / 64.0f,
                    -0.85f, 0.35f, -0.35f,
                    245, 245, 250, 215, 220, 228, light);
            quadDoubleSided(vc, p,
                    -topW, hullTopY, 0.0f,
                    0.0f, hullTopY, sternZ,
                    0.0f, hullBotY, sternZ * 0.76f,
                    -botW, hullBotY, 0.0f,
                    20.0f / 64.0f, 20.0f / 64.0f, 28.0f / 64.0f, 32.0f / 64.0f,
                    32.0f / 64.0f, 20.0f / 64.0f, 40.0f / 64.0f, 32.0f / 64.0f,
                    -0.85f, 0.35f, 0.35f,
                    240, 242, 248, 210, 216, 224, light);

            // 2. Boat Deck Floor (Leg UV)
            quadDoubleSided(vc, p,
                    0.0f, hullBotY + 0.02f, bowZ * 0.76f,
                    botW, hullBotY + 0.02f, 0.0f,
                    0.0f, hullBotY + 0.02f, sternZ * 0.76f,
                    -botW, hullBotY + 0.02f, 0.0f,
                    4.0f / 64.0f, 20.0f / 64.0f, 8.0f / 64.0f, 32.0f / 64.0f,
                    12.0f / 64.0f, 20.0f / 64.0f, 16.0f / 64.0f, 32.0f / 64.0f,
                    0.0f, 1.0f, 0.0f,
                    215, 220, 228, 185, 190, 200, light);

            // 3. Central Triangular Origami Sail Peak (Head Face UV)
            quadDoubleSided(vc, p,
                    0.0f, sailBaseY, -0.38f,
                    0.02f, sailTopY, -0.02f,
                    0.02f, sailTopY, 0.02f,
                    0.0f, sailBaseY, 0.38f,
                    8.0f / 64.0f, 8.0f / 64.0f, 16.0f / 64.0f, 16.0f / 64.0f,
                    24.0f / 64.0f, 8.0f / 64.0f, 32.0f / 64.0f, 16.0f / 64.0f,
                    1.0f, 0.0f, 0.0f,
                    255, 255, 255, 232, 234, 240, light);
        } finally {
            poseStack.popPose();
        }
    }

    private static void folding(AbstractClientPlayer acp,PoseStack stack,MultiBufferSource out,
                                float partial,int light,com.abovethememe.capability.flat2d.IFlat2dCapability cap,
                                PaperMotion.Blend w) {
        stack.pushPose();
        try {
            var vc=out.getBuffer(RenderType.entitySolid(acp.getSkin().texture()));
            var pose=stack.last();
            PaperMotion.Sheet sheet=(a,b,c,d,u0,v0,u1,v1)->{
                var normal=b.subtract(a).cross(d.subtract(a)).normalize();
                if (normal.lengthSqr()<.5) normal=c.subtract(b).cross(a.subtract(b)).normalize();
                if (normal.lengthSqr()<.5) return;
                quadDoubleSided(vc,pose,(float)a.x,(float)a.y,(float)a.z,(float)b.x,(float)b.y,(float)b.z,
                        (float)c.x,(float)c.y,(float)c.z,(float)d.x,(float)d.y,(float)d.z,
                        u0/64f,v0/64f,u1/64f,v1/64f,u0/64f,v0/64f,u1/64f,v1/64f,
                        (float)normal.x,(float)normal.y,(float)normal.z,255,255,255,224,226,235,light);
            };
            if (w==null) {
                var host=acp.level().getEntity(cap.carrierId());
                if (cap.carrierKind()==com.abovethememe.core.dayun.SurfaceCarrier.ARMOUR && host instanceof net.minecraft.world.entity.LivingEntity wearer) {
                    var delta=wearer.getPosition(partial).subtract(acp.getPosition(partial));
                    stack.translate(delta.x,delta.y+wearer.getBbHeight()*.62,delta.z);
                    stack.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(partial,wearer.yBodyRotO,wearer.yBodyRot)));
                    if (wearer.isCrouching()) stack.mulPose(Axis.XP.rotationDegrees(-26));
                    stack.translate(0,0,wearer.getBbWidth()*.39);
                    stack.mulPose(Axis.XP.rotationDegrees(90));
                    stack.scale(.28f,.28f,.28f);
                } else if (cap.carrierKind()==com.abovethememe.core.dayun.SurfaceCarrier.DROP && host instanceof net.minecraft.world.entity.item.ItemEntity drop) {
                    var delta=drop.getPosition(partial).subtract(acp.getPosition(partial));
                    float age=drop.tickCount+partial;
                    stack.translate(delta.x,delta.y+.23+Math.sin(age*.1)*.065,delta.z);
                    stack.mulPose(Axis.YP.rotationDegrees(age*2.865f));
                    stack.translate(0,0,.045);
                    stack.mulPose(Axis.XP.rotationDegrees(90));
                    stack.scale(.14f,.14f,.14f);
                } else {
                    var face=cap.getAttachedFace();
                    stack.mulPose(face.getRotation());
                    stack.scale(.52f,.52f,.52f);
                }
                PaperMotion.figure(sheet);
                return;
            }
            double vel=acp==Minecraft.getInstance().player?acp.getDeltaMovement().y:acp.getY()-acp.yo;
            float yaw=Mth.rotLerp(partial,acp.yRotO,acp.getYRot());
            float tilt=Mth.clamp(-Mth.wrapDegrees(acp.getYRot()-acp.yRotO)*2.4f,-32,32);
            float age=acp.tickCount+partial;
            boolean resting=cap.getSurfaceMode()==SurfaceMode.SURFACE_CLING;
            double h=(resting?.035:.94)*w.sheet()+(.11+Math.sin(age*.16)*.035)*w.boat()+.56*w.plane();
            stack.translate(0,h,0);
            stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
            stack.mulPose(Axis.XP.rotationDegrees((float)((resting?0:90)*w.sheet()+Mth.clamp(vel*55,-20,22)*w.plane())));
            stack.mulPose(Axis.ZP.rotationDegrees((float)((tilt+Math.sin(age*.35)*2)*w.plane()
                    +Math.cos(age*.13)*3.2*w.boat())));
            PaperMotion.fold(w,sheet);
        } finally { stack.popPose(); }
    }

    private static void quadDoubleSided(VertexConsumer vc, PoseStack.Pose p,
                                        float x0, float y0, float z0,
                                        float x1, float y1, float z1,
                                        float x2, float y2, float z2,
                                        float x3, float y3, float z3,
                                        float tu0, float tv0, float tu1, float tv1,
                                        float bu0, float bv0, float bu1, float bv1,
                                        float nx, float ny, float nz,
                                        int tr, int tg, int tb,
                                        int br, int bg, int bb, int light) {
        float e1x = x1 - x0, e1y = y1 - y0, e1z = z1 - z0;
        float e2x = x2 - x0, e2y = y2 - y0, e2z = z2 - z0;
        float gx = e1y * e2z - e1z * e2y;
        float gy = e1z * e2x - e1x * e2z;
        float gz = e1x * e2y - e1y * e2x;
        float dot = gx * nx + gy * ny + gz * nz;

        if (dot >= 0.0f) {
            emitQuad(vc, p,
                    x0, y0, z0, tu0, tv0,
                    x1, y1, z1, tu1, tv0,
                    x2, y2, z2, tu1, tv1,
                    x3, y3, z3, tu0, tv1,
                    nx, ny, nz, tr, tg, tb, light);
            emitQuad(vc, p,
                    x0, y0, z0, bu0, bv0,
                    x3, y3, z3, bu0, bv1,
                    x2, y2, z2, bu1, bv1,
                    x1, y1, z1, bu1, bv0,
                    -nx, -ny, -nz, br, bg, bb, light);
        } else {
            emitQuad(vc, p,
                    x0, y0, z0, tu0, tv0,
                    x3, y3, z3, tu0, tv1,
                    x2, y2, z2, tu1, tv1,
                    x1, y1, z1, tu1, tv0,
                    nx, ny, nz, tr, tg, tb, light);
            emitQuad(vc, p,
                    x0, y0, z0, bu0, bv0,
                    x1, y1, z1, bu1, bv0,
                    x2, y2, z2, bu1, bv1,
                    x3, y3, z3, bu0, bv1,
                    -nx, -ny, -nz, br, bg, bb, light);
        }
    }

    private static void emitQuad(VertexConsumer vc, PoseStack.Pose p,
                                 float x0, float y0, float z0, float u0, float v0,
                                 float x1, float y1, float z1, float u1, float v1,
                                 float x2, float y2, float z2, float u2, float v2,
                                 float x3, float y3, float z3, float u3, float v3,
                                 float nx, float ny, float nz,
                                 int r, int g, int b, int light) {
        Matrix4f m4 = p.pose();
        Matrix3f m3 = p.normal();
        Meshes.normal(Meshes.vertex(vc, m4, x0, y0, z0).setColor(r, g, b, 255).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m4, x1, y1, z1).setColor(r, g, b, 255).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m4, x2, y2, z2).setColor(r, g, b, 255).setUv(u2, v2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m4, x3, y3, z3).setColor(r, g, b, 255).setUv(u3, v3).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
    }
}
