package com.abovethememe.client.aimu;

import com.abovethememe.port.Meshes;

import com.abovethememe.mixin.client.AgeableHeadParts;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;

/** Project pigment into local head coordinates after model animation, including juvenile proportions. */
public final class AimuLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T,M> {
    public AimuLayer(RenderLayerParent<T,M> renderer) {
        super(renderer);
    }

    @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, T owner,
                                 float limb, float stride, float partial, float age, float yaw, float pitch) {
        var signal = AimuClient.visibleMark(owner);
        if (signal == null || !owner.isAlive() || owner.isInvisible() || owner.isSpectator()) return;
        var model = getParentModel();
        pose.pushPose();
        try {
            ModelPart head = null;
            if (model instanceof AgeableHeadParts group) {
                if (model.young) {
                    if (group.abovethememe$scaleHead()) {
                        float scale = 1.5f / group.abovethememe$babyHeadScale();
                        pose.scale(scale,scale,scale);
                    }
                    pose.translate(0,group.abovethememe$babyHeadY()/16f,group.abovethememe$babyHeadZ()/16f);
                }
                for (var part : group.abovethememe$heads()) {
                    head = part;
                    break;
                }
            } else if (model instanceof HierarchicalModel<?> tree && tree.root().hasChild("head")) {
                tree.root().translateAndRotate(pose);
                head = tree.root().getChild("head");
            } else if (model instanceof HeadedModel headed) {
                head = headed.getHead();
            }
            if (head == null || !head.visible) return;
            // Wolves have a separate roll joint and horses a neck joint.
            if (head.hasChild("real_head") || head.hasChild("head")) {
                head.translateAndRotate(pose);
                head = head.getChild(head.hasChild("real_head") ? "real_head" : "head");
            }
            if (!head.visible || head.skipDraw || head.isEmpty()) return;
            head.visit(pose, (local, path, index, box) -> {
                if (index == 0 && path.isEmpty()) draw(local,buffers,box,light,signal,partial);
            });
        } finally {
            pose.popPose();
        }
    }

    private static void draw(PoseStack.Pose local, MultiBufferSource buffers, ModelPart.Cube box, int light,
                             AimuClient.Signal signal, float partial) {
        float width=box.maxX-box.minX, height=box.maxY-box.minY;
        if (width < 2 || height < 2 || box.minX >= 0 || box.maxX <= 0) return;
        // A borrowed inversion cannot refill a physically empty sticker or make its outline pulse.
        boolean empty = signal.worn() && !signal.intact();
        float pulse = empty ? 0 : signal.pulse(partial);
        float strength = .25f + .25f*signal.beats();
        float x = (box.minX + box.maxX) * .5f;
        float y = box.minY + height*.285f;
        float z = box.minZ - .055f;
        float halfWidth = Math.min(width,height)*.46f * (1 + pulse*strength*.065f);
        float halfHeight = halfWidth*.5625f;
        AimuInk.prepare();
        var out = buffers.getBuffer(RenderType.entityTranslucent(AimuInk.ID));
        if (empty) {
            panel(out,local,x,y,z,halfWidth,halfHeight,light,2,220);
            return;
        }
        panel(out,local,x,y,z,halfWidth,halfHeight,light,0,250);
        int emissive = LightTexture.pack(Math.max(LightTexture.block(light),
                Math.round(6 + strength*(3+6*pulse))), LightTexture.sky(light));
        panel(out,local,x,y,z-.008f,halfWidth,halfHeight,emissive,1,
                Math.round(119+strength*(64+72*pulse)));
    }

    private static void panel(VertexConsumer out, PoseStack.Pose local, float x, float y, float z, float w, float h,
                              int light, int strip, int alpha) {
        float top = strip/3f, bottom = (strip+1)/3f;
        corner(out, local, x-w, y-h, z, 0, top, light, alpha);
        corner(out, local, x-w, y+h, z, 0, bottom, light, alpha);
        corner(out, local, x+w, y+h, z, 1, bottom, light, alpha);
        corner(out, local, x+w, y-h, z, 1, top, light, alpha);
    }

    private static void corner(VertexConsumer out, PoseStack.Pose local, float x,float y,float z,
                               float u, float v, int light, int alpha) {
        Meshes.vertex(out, local.pose(),x/16f,y/16f,z/16f).setColor(255,255,255,alpha).setUv(u,v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(local,0,0,-1);
    }
}
