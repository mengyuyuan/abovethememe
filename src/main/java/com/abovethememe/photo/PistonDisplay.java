package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.piston.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.PistonType;
import net.minecraft.world.phys.Vec3;

/** Evaluate the same stroke at a fractional playhead in the studio, print and frame. */
final class PistonDisplay {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final Map<CompoundTag,BlockState> states=new WeakHashMap<>();
    static void clear() { states.clear(); }
    static BlockState state(CompoundTag tag) {
        return states.computeIfAbsent(tag,s->PhotoPort.block(mc.level,s));
    }

    interface Draw { void model(BlockState state,Vec3 corner); }

    static void sample(CompoundTag packet,double frame,Draw draw) {
        if (!packet.contains(PhotoPistons.KEY) || mc.level==null) return;
        for (var raw:packet.getList(PhotoPistons.KEY,10)) {
            var r=(CompoundTag)raw;
            if (frame<r.getInt("In") || frame>=r.getInt("Stop")) continue;
            var block=state(r.getCompound("Moved"));
            if (block.getRenderShape()!=RenderShape.MODEL) continue;
            var end=Vec3.atLowerCornerOf(BlockPos.of(r.getLong("Cell")));
            var facing=Direction.from3DDataValue(r.getInt("Facing"));
            double phase=Math.min(1,(frame-r.getInt("Start"))*.5);
            boolean pull=r.getBoolean("Pull");
            var at=end.relative(facing,pull?1-phase:phase-1);
            if (r.getBoolean("Head") && pull && (block.is(Blocks.PISTON) || block.is(Blocks.STICKY_PISTON))) {
                draw.model(block.setValue(PistonBaseBlock.EXTENDED,true),end);
                block=Blocks.PISTON_HEAD.defaultBlockState().setValue(PistonHeadBlock.FACING,facing)
                        .setValue(PistonHeadBlock.TYPE,block.is(Blocks.STICKY_PISTON)?PistonType.STICKY:PistonType.DEFAULT);
            }
            if (block.is(Blocks.PISTON_HEAD)) block=block.setValue(PistonHeadBlock.SHORT,pull?phase>=.5:phase<=.5);
            draw.model(block,at);
        }
    }

    static void world(CompoundTag packet,double frame,Vec3 eye,PoseStack pose,MultiBufferSource out) {
        if (!packet.contains(PhotoPistons.KEY)) return;
        sample(packet,frame,(state,at)->{
            var d=at.subtract(eye);
            var cell=BlockPos.containing(at.add(.5,.5,.5));
            if (d.lengthSqr()>98*98 || !mc.level.hasChunkAt(cell)) return;
            pose.pushPose();
            try {
                pose.translate(d.x,d.y,d.z);
                mc.getBlockRenderer().renderSingleBlock(state,pose,out,LevelRenderer.getLightColor(mc.level,cell),OverlayTexture.NO_OVERLAY);
            } finally { pose.popPose(); }
        });
    }

    static void project(CompoundTag packet,double frame,Vec3 eye,Vec3 aim,Vec3 right,PoseStack pose,
                        MultiBufferSource out,int light,boolean wall,int cx,int cy) {
        if (!packet.contains(PhotoPistons.KEY)) return;
        double halfX=wall?.45:117,halfY=wall?.253125:66;
        double sy=halfY/Math.max(.1,packet.getDouble("Tangent"));
        double sx=halfX/Math.max(.1,packet.getDouble("Tangent")*packet.getDouble("Aspect"));
        var up=right.cross(aim);
        sample(packet,frame,(state,at)->{
            var d=at.add(.5,.5,.5).subtract(eye);
            double depth=d.dot(aim);
            if (depth<.5 || depth>96) return;
            float scale=(float)(sy/depth);
            double x=d.dot(right)*sx/depth,y=d.dot(up)*sy/depth;
            if (wall && (Math.abs(x)+scale*.72>halfX || Math.abs(y)+scale*.72>halfY)) return;
            if (Math.abs(x)>halfX+scale || Math.abs(y)>halfY+scale) return;
            pose.pushPose();
            try {
                if (wall) {
                    pose.translate(-x,y,-.045);
                    pose.scale(scale,scale,.005f);
                } else {
                    pose.translate(cx+x,cy-y,202);
                    pose.scale(-scale,-scale,scale);
                }
                pose.mulPose(Axis.XP.rotationDegrees(-packet.getFloat("Pitch")));
                pose.mulPose(Axis.YP.rotationDegrees(packet.getFloat("Yaw")));
                pose.translate(-.5,-.5,-.5);
                mc.getBlockRenderer().renderSingleBlock(state,pose,out,light,OverlayTexture.NO_OVERLAY);
            } finally { pose.popPose(); }
        });
    }
}
