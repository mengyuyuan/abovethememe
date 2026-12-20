package com.abovethememe.client.longji;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.longji.SpineForm;
import com.abovethememe.entity.SpineProjection;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class SpineRenderer extends EntityRenderer<SpineProjection> {
    static final ResourceLocation ATLAS=ResourceLocation.fromNamespaceAndPath(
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
        SpineVisual.draw(e,partial,stack,buffers,entityRenderDispatcher.camera.getPosition());
    }

    static void ripple(float[] v,int grid) {
        var b=Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
        for(int row=0;row<grid;row++) for(int col=0;col<grid;col++) {
            int base=row*(grid+1)+col;
            for(int i=0;i<4;i++) {
                int k=5*(base+(i==1 || i==2?1:0)+(i>=2?grid+1:0));
                b.vertex(v[k],v[k+1],v[k+2]).uv(v[k+3],v[k+4]).endVertex();
            }
        }
        BufferUploader.drawWithShader(b.end());
    }

    static GhostMesh.Vertex vertices(PoseStack stack,VertexConsumer vc) {
        return vertices(stack,vc,0xf000f0);
    }

    static GhostMesh.Vertex vertices(PoseStack stack,VertexConsumer vc,int light) {
        var pose=stack.last();
        return (x,y,z,r,g,b,a,u,v,nx,ny,nz)->vc.vertex(pose.pose(),x,y,z).color(r,g,b,a)
                .uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(pose.normal(),nx,ny,nz).endVertex();
    }
}
