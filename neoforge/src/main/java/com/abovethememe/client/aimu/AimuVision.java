package com.abovethememe.client.aimu;

import com.abovethememe.port.Meshes;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Soft colour in the periphery below the HUD. No post chain or change to the camera FOV. */
final class AimuVision {
    private AimuVision() {}

    static void draw(GuiGraphics gui, float age, float pulse, float fade, int beats) {
        Matrix4f pose = gui.pose().last().pose();
        VertexConsumer out = gui.bufferSource().getBuffer(RenderType.gui());
        float w = gui.guiWidth() * .5f, h = gui.guiHeight() * .5f;
        float weight = fade * (.76f + .08f * beats);
        float crest = .935f - age * .011f - pulse * .055f;
        // Two soft gradients. The bright edge travels inward with the pulse.
        band(out, pose, w,h, crest - .26f, crest, 0, weight * (26 + pulse*35), 0xffcd7f);
        band(out, pose, w,h, crest, 1.28f, weight * (26 + pulse*35), weight * (64 + pulse*22), 0xfbae57);
        band(out, pose, w,h, .89f, 1.28f, 0, weight * 55, 0x852122);
        gui.flush();
    }

    private static void band(VertexConsumer out, Matrix4f pose, float w, float h,
                             float inner, float outer, float a0, float a1, int color) {
        // Rounded rectangle reached radially from the centre, with attenuated top and bottom.
        float px = 1, py = 0, p = 1;
        for (int i=1; i<=80; ++i) {
            float angle = Mth.TWO_PI * i / 80;
            float x = Mth.cos(angle), y = Mth.sin(angle);
            float value = .35f + .65f * x*x;
            float k = (float)(1 / Math.sqrt(Math.sqrt(x*x*x*x + y*y*y*y)));
            x *= k;
            y *= k;
            point(out,pose,w,h,px,py,inner,color,p*a0);
            point(out,pose,w,h,x,y,inner,color,value*a0);
            point(out,pose,w,h,x,y,outer,color,value*a1);
            point(out,pose,w,h,px,py,outer,color,p*a1);
            px=x;
            py=y;
            p=value;
        }
    }

    private static void point(VertexConsumer out, Matrix4f pose, float w, float h, float x, float y,
                              float r, int rgb, float alpha) {
        Meshes.vertex(out, pose, w*(1+x*r), h*(1+y*r), 0)
                .setColor(rgb >> 16, (rgb >> 8) & 255, rgb & 255, Math.round(alpha));
    }
}
