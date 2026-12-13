package com.abovethememe.client;

import com.abovethememe.port.*;

import com.abovethememe.core.anomaly.Loan;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class BorrowedItemView {
    private BorrowedItemView() {}
    public static boolean draw(ItemEntity drop,float partial,PoseStack poses,MultiBufferSource buffers,int light) {
        var stack=drop.getItem();
        if (!StackData.hasTag(stack)) return false;
        int look=StackData.getTag(stack).getInt(Loan.LOOK);
        boolean flat=StackData.getTag(stack).getBoolean(Loan.THIN);
        if (look==0 && !flat) return false;
        ItemStack view=look>0 ? new ItemStack(Item.byId(look)) : stack;
        if (view.isEmpty()) return false;
        poses.pushPose();
        try {
            float age=drop.tickCount+partial;
            poses.translate(0,flat?.02:.21+.05*Math.sin(age*.12),0);
            poses.mulPose(Axis.YP.rotationDegrees(flat ? drop.getId()*37 : age*3));
            if (flat) {
                poses.mulPose(Axis.XP.rotationDegrees(90));
                poses.scale(.8f,.8f,.025f);
            } else poses.scale(.52f,.52f,.52f);
            Minecraft.getInstance().getItemRenderer().renderStatic(view,ItemDisplayContext.FIXED,light,
                    OverlayTexture.NO_OVERLAY,poses,buffers,drop.level(),drop.getId());
        } finally { poses.popPose(); }
        return true;
    }
}
