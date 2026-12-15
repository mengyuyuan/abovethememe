package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class FingerLayer<T extends LivingEntity,M extends EntityModel<T>> extends RenderLayer<T,M> {
    private ItemStack finger;
    public FingerLayer(RenderLayerParent<T,M> parent) { super(parent); }
    @Override public void render(PoseStack pose,MultiBufferSource out,int light,T host,float swing,float amount,
                                 float partial,float age,float headYaw,float pitch) {
        if (!(host instanceof Player) || !Viewer.fingers.contains(host.getUUID()) || host.isInvisible()
                || !(getParentModel() instanceof HumanoidModel<?> model)) return;
        if (finger==null) finger=new ItemStack(ModItems.NIETZSCHE_FINGER.get());
        pose.pushPose();
        model.rightArm.translateAndRotate(pose);
        pose.translate(-.022,.64,-.10);
        pose.mulPose(Axis.XP.rotationDegrees(180));
        pose.mulPose(Axis.ZP.rotationDegrees(-144));
        pose.scale(.255f,.255f,.255f);
        Minecraft.getInstance().getItemRenderer().renderStatic(finger,ItemDisplayContext.FIXED,light,
                OverlayTexture.NO_OVERLAY,pose,out,host.level(),host.getId());
        pose.popPose();
    }
}
