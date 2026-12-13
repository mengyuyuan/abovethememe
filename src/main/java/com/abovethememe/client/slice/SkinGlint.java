package com.abovethememe.client.slice;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

/** One continuous portrait across the portal. The much softer reflection is reserved for liquids. */
final class SkinGlint {
    private SkinGlint() {}

    static void portal(AbstractClientPlayer player, PoseStack stack, MultiBufferSource buffers, float time, float w, float h) {
        draw(player,stack,buffers,time,w,h,true);
    }

    static void draw(AbstractClientPlayer player, PoseStack stack, MultiBufferSource buffers, float time, float w, float h,
                     boolean portal) {
        if (player.isInvisible()) return;
        var vc=buffers.getBuffer(RenderType.entityTranslucent(GateRenderer.skin(player),false));
        var pose=stack.last();
        boolean slim=GateRenderer.slim(player);
        for (int layer=0;layer<=1;layer++) {
            boolean outer=layer==1;
            for (var part : PARTS) {
                if (!part.visible(player,outer)) continue;
                int start=switch(part) {
                    case FACE -> 0;
                    case CHEST, LEFT, RIGHT -> 8;
                    default -> 20;
                };
                float left=switch(part) {
                    case RIGHT -> slim ? -.4375f : -.5f;
                    case LEFT -> .25f;
                    case LEFT_LEG -> 0;
                    default -> -.25f;
                };
                float right=switch(part) {
                    case RIGHT -> -.25f;
                    case LEFT -> slim ? .4375f : .5f;
                    case RIGHT_LEG -> 0;
                    default -> .25f;
                };
                for (int i=0;i<part.h;i++) {
                    for (int corner=0;corner<4;corner++) {
                        int row=i+(corner<2?1:0);
                        boolean east=corner==1||corner==2;
                        float f=(start+row)/32f;
                        float drift=.013f*Mth.sin(13*f+.09f*time)+.007f*Mth.sin(33*f-.13f*time);
                        float band=.5f+.5f*Mth.cos(16*f-.07f*time);
                        float fade=Mth.clamp(Math.min(.35f+f*7,(1-f)*7),0,1);
                        float opacity=portal ? .29f+.14f*band : .075f+.055f*band;
                        int alpha=Math.round(255*opacity*fade*(outer?.75f:1));
                        GateRenderer.vertex(vc,pose,((east?right:left)+drift)*w,(.5f-f)*h,outer?.001f:0,
                                part.u(outer,slim,east?1:0),part.v(outer,(float)row/part.h),236,239,255,alpha);
                    }
                }
            }
        }
    }

    private static final SkinPattern[] PARTS={SkinPattern.FACE,SkinPattern.CHEST,SkinPattern.RIGHT,SkinPattern.LEFT,
            SkinPattern.RIGHT_LEG,SkinPattern.LEFT_LEG};
}
