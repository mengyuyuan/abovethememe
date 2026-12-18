package com.abovethememe.client.longji;

import com.abovethememe.client.slice.PaperPlayer;
import com.abovethememe.core.longji.SpineForm;
import com.abovethememe.entity.SpineProjection;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** The server sends a projection, never a skin. Each client resolves the actual passenger through its own skin cache. */
final class SpineVisual {
    private static final PlayerModelPart[] PARTS=PlayerModelPart.values();
    private static final ResourceLocation FIRE=ResourceLocation.fromNamespaceAndPath("abovethememe",
            "textures/entity/longji/fire.png");
    private SpineVisual() {}

    static void draw(SpineProjection e,float partial,PoseStack stack,MultiBufferSource buffers,Vec3 cameraPosition) {
        var mc=Minecraft.getInstance();
        SpineForm form=e.form();
        double t=e.age()+partial, visibility=SpineScene.opacity(form,t);
        var rider=e.getFirstPassenger() instanceof AbstractClientPlayer p && form==SpineForm.NINE ? p : null;
        if(visibility<.002 && rider==null) return;
        Vec3 base=e.getPosition(partial), direction=e.vector();
        Vec3 origin=base;
        float angle=(float)Math.atan2(direction.x,direction.z);
        if(form==SpineForm.FUSE && e.level().getEntity(e.bearerId()) instanceof AbstractClientPlayer p) {
            origin=p.getPosition(partial);
            angle=(float)Math.toRadians(-net.minecraft.util.Mth.rotLerp(partial,p.yBodyRotO,p.yBodyRot));
        }
        Vec3 view=cameraPosition.subtract(origin);
        Vector3f eye=view.toVector3f().rotateY(-angle);
        double lift=e.lift(t), shift=form==SpineForm.NINE ? e.advance(t) : 0;
        stack.pushPose();
        try {
            stack.translate(origin.x-base.x,origin.y-base.y,origin.z-base.z);
            stack.mulPose(Axis.YP.rotation(angle));
            stack.translate(0,0,shift);
            eye.z-=(float)shift;
            var detail=SpineScene.Detail.at(view.length());
            if(rider!=null && !rider.isInvisibleTo(mc.player)) {
                int layers=0;
                for(var part:PARTS) if(rider.isModelPartShown(part)) layers|=part.getMask();
                var skin=SpineRenderer.vertices(stack,buffers.getBuffer(RenderType.entityCutout(PaperPlayer.surface(rider))));
                RiderRig.skin(new SkinMesh(skin,PaperPlayer.slim(rider),layers),t,lift);
            }
            var ghosts=SpineRenderer.vertices(stack,buffers.getBuffer(RenderType.entityTranslucentCull(SpineRenderer.ATLAS)));
            SpineGlow glow=detail==SpineScene.Detail.CLOSE?new SpineGlow():null;
            var mesh=new GhostMesh(ghosts,eye,visibility,glow);
            double forward=direction.horizontalDistance()-shift;
            if(form==SpineForm.PUNCH) {
                var bearer=e.level().getEntity(e.bearerId());
                boolean left=bearer instanceof AbstractClientPlayer p
                        && p.getMainArm()==net.minecraft.world.entity.HumanoidArm.LEFT;
                boolean first=bearer==mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
                SpineRush.fist(new Cuboids(mesh),t,forward,direction.y,detail,left,first);
            } else SpineScene.draw(mesh,form,t,forward,direction.y,detail,lift,e.charged());
            if(rider!=null && !rider.isInvisibleTo(mc.player))
                RiderRig.ornament(new GhostMesh(ghosts,eye,1),t,lift);
            if(glow!=null && glow.any())
                glow.emit(SpineRenderer.vertices(stack,buffers.getBuffer(RenderType.eyes(FIRE))),eye);
            if(form==SpineForm.NINE && rider!=mc.player && view.lengthSqr()<64*64)
                SpineNames.world(stack,buffers,eye,t);
        } finally {
            stack.popPose();
        }
    }
}
