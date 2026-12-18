package com.abovethememe.client.longji;

import com.abovethememe.core.longji.SpineBody;
import com.abovethememe.core.longji.SpineForm;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;

/** Bound vertebrae follow the player's own torso, including swimming and crouching. */
public final class SpineLayer<T extends LivingEntity,M extends EntityModel<T>> extends RenderLayer<T,M> {
    public SpineLayer(RenderLayerParent<T,M> parent) { super(parent); }

    @Override public void render(PoseStack stack,MultiBufferSource buffers,int light,T host,float swing,float amount,
                                 float partial,float age,float headYaw,float pitch) {
        if(!(host instanceof Player p) || !SpineBody.visible(p) || p.isInvisible() || p.isSpectator()
                || !(getParentModel() instanceof HumanoidModel<?> model)) return;
        var cast=SpineLens.find(p);
        double t=cast==null?0:cast.age()+partial;
        boolean fuse=cast!=null && cast.form()==SpineForm.FUSE;
        boolean active=cast!=null && cast.form()==SpineForm.DRAGON;
        stack.pushPose();
        try {
            model.body.translateAndRotate(stack);
            Vector3f eye=new Matrix4f(stack.last().pose()).invert().transformPosition(new Vector3f());
            if(!eye.isFinite() || eye.z<.12 || eye.lengthSquared()>42*42) return;
            var out=SpineRenderer.vertices(stack,buffers.getBuffer(RenderType.entityTranslucentCull(SpineRenderer.ATLAS)));
            Cuboids back=new Cuboids(new GhostMesh(out,eye,1));
            double z=p.getItemBySlot(EquipmentSlot.CHEST).isEmpty()?.152:.209;
            for(int i=0;i<9;i++) {
                double q=fuse?ease(t,4+3*i,6+3*i):1;
                if(q<.001) continue;
                double flare=active?ease(t,1+i,5+i)*(1-ease(t,18+i,23+i)):.23+.16*Math.cos(age*.12-i*.62);
                int amber=mix(0xa75c2d,0xffef8e,flare);
                Cuboids bone=back.at("fused",0,.69-.078*i,z).size(.79+.21*q);
                bone.box(0,0,0,.103,.065,.038,0x412d31,BRONZE);
                bone.box(0,0,.014,.082,.059,.034,amber,GLYPH);
                bone.light(0,0,.031,.021+.024*flare,.033,.014,amber);
                for(int s=-1;s<=1;s+=2) bone.at(s*.045,0,-.002).roll(-s*24)
                        .box(s*.028,0,0,.084,.024,.02,amber,METAL);
            }
        } finally {
            stack.popPose();
        }
    }
}
