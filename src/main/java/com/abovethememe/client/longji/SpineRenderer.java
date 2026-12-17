package com.abovethememe.client.longji;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.longji.SpineForm;
import com.abovethememe.entity.SpineProjection;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class SpineRenderer extends EntityRenderer<SpineProjection> {
    private static final ResourceLocation ATLAS=ResourceLocation.fromNamespaceAndPath(
            AboveTheMemeMod.MOD_ID,"textures/entity/dragon_spine.png");

    public SpineRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=0;
    }

    @Override public ResourceLocation getTextureLocation(SpineProjection entity) { return ATLAS; }

    @Override public boolean shouldRender(SpineProjection e,Frustum frustum,double x,double y,double z) {
        if(!e.shouldRenderAtSqrDistance(e.distanceToSqr(x,y,z))) return false;
        Vec3 p=e.position();
        AABB bounds=e.form()==SpineForm.NINE ? new AABB(p,p).inflate(26)
                : new AABB(p,p.add(e.vector())).inflate(6);
        return frustum.isVisible(bounds);
    }

    @Override public void render(SpineProjection e,float yaw,float partial,PoseStack stack,
                                 MultiBufferSource buffers,int light) {
        SpineForm form=e.form();
        double t=e.age()+partial;
        double visibility=SpineScene.opacity(form,t);
        if(visibility<.002) return;
        Vec3 view=entityRenderDispatcher.camera.getPosition().subtract(e.position()),v=e.vector();
        float angle=(float)Math.atan2(v.x,v.z);
        Vector3f camera=view.toVector3f().rotateY(-angle);
        stack.pushPose();
        try {
            stack.mulPose(Axis.YP.rotation(angle));
            var pose=stack.last();
            VertexConsumer vc=buffers.getBuffer(RenderType.entityTranslucentCull(ATLAS));
            var mesh=new GhostMesh((x,y,z,r,g,b,a,u,w,nx,ny,nz)->
                    vc.vertex(pose.pose(),x,y,z).color(r,g,b,a).uv(u,w)
                            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xf000f0)
                            .normal(pose.normal(),nx,ny,nz).endVertex(),camera,visibility);
            SpineScene.draw(mesh,form,t,v.horizontalDistance(),v.y,SpineScene.Detail.at(view.length()));
        } finally {
            stack.popPose();
        }
    }
}
