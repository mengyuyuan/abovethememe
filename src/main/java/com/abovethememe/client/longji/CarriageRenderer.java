package com.abovethememe.client.longji;

import com.abovethememe.core.longji.SpineBody;
import com.abovethememe.entity.SpineCarriage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector3f;

public final class CarriageRenderer extends EntityRenderer<SpineCarriage> {
    public CarriageRenderer(EntityRendererProvider.Context context) { super(context); }
    @Override public ResourceLocation getTextureLocation(SpineCarriage entity) { return SpineRenderer.ATLAS; }
    @Override public boolean shouldRender(SpineCarriage e,Frustum frustum,double x,double y,double z) {
        return e.distanceToSqr(x,y,z)<112*112 && frustum.isVisible(e.getBoundingBox().inflate(25));
    }

    @Override public void render(SpineCarriage cart,float yaw,float partial,PoseStack stack,
                                 MultiBufferSource buffers,int light) {
        float angle=(float)Math.toRadians(-Mth.rotLerp(partial,cart.yRotO,cart.getYRot()));
        var view=entityRenderDispatcher.camera.getPosition().subtract(cart.getPosition(partial));
        Vector3f eye=view.toVector3f().rotateY(-angle);
        var detail=SpineScene.Detail.at(view.length());
        boolean giant=cart.getFirstPassenger() instanceof Player p && SpineBody.giant(p);
        stack.pushPose();
        try {
            stack.mulPose(Axis.YP.rotation(angle));
            var vertices=SpineRenderer.vertices(stack,buffers.getBuffer(RenderType.entityTranslucentCull(SpineRenderer.ATLAS)));
            var glow=detail==SpineScene.Detail.CLOSE?new SpineGlow():null;
            var mesh=new GhostMesh(vertices,eye,1,glow);
            var frame=cart.motion().frame(partial);
            var wake=detail==SpineScene.Detail.FAR?null:new CarriageWake(eye,glow!=null);
            CarriageScene.draw(mesh,cart.age(partial),frame,giant,detail,wake);
            if(wake!=null) {
                var fire=SpineRenderer.vertices(stack,buffers.getBuffer(RenderType.eyes(SpineVisual.FIRE)));
                if(glow!=null) glow.emit(fire,eye);
                wake.emit(fire,cart.motion(),frame,partial,cart.age(partial),giant);
            }
        } finally {
            stack.popPose();
        }
    }
}
