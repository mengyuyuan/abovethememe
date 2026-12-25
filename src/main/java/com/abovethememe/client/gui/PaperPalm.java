package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.core.conceptknife.GraftWeave;
import com.abovethememe.core.conceptknife.PaperContent;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

import static com.abovethememe.client.gui.ThreadCanvas.*;

/** Third-person paper is attached to the animated wrist, in the player's model space. */
public final class PaperPalm {
    private PaperPalm() {}

    private static final WeakHashMap<Player,Hands> actors=new WeakHashMap<>();
    private static final float SCALE=2.20f;
    private static final int FOLD_MS=290, RETURN_MS=510;

    private static final class Hand {
        WeakReference<ItemStack> stack=new WeakReference<>(null);
        PaperTitle page;
        long checked,seen,release,raised;
        Vector3f anchor;
        boolean replacing;

        boolean folding(long now) {
            return page!=null && release!=0 && now-release<FOLD_MS;
        }
    }
    private static final class Hands {
        final Hand main=new Hand(), other=new Hand();
        Hand get(boolean off) { return off?other:main; }
    }

    static void clear() { actors.clear(); }

    static void release(Player holder,boolean off,long now) {
        Hands pair=actors.get(holder);
        if (pair==null) return;
        Hand h=pair.get(off);
        if (h.page!=null && now-h.seen<300) h.release=now;
    }

    static Vector3f anchor(Player holder,boolean off) {
        Hands pair=actors.get(holder);
        if (pair==null) return null;
        Hand h=pair.get(off);
        long now=clock();
        return now-h.seen<120 || h.release!=0 && now-h.release<620 ? h.anchor : null;
    }

    private static boolean visible(Player holder) {
        var mc=Minecraft.getInstance();
        var eye=mc.player;
        return eye!=null && holder.level()==mc.level && !holder.isSpectator() && !holder.isInvisible()
                && !com.abovethememe.photo.Viewer.backdrop()
                && ConceptSight.canSee(eye) && PaperTitle.available();
    }

    private static ItemStack sheet(Player holder,boolean off) {
        return off?holder.getOffhandItem():holder.getMainHandItem();
    }

    /** The arm motion is applied after vanilla locomotion and before the sleeves copy it. */
    public static void hold(HumanoidModel<?> model,Player holder,float partial) {
        boolean main=GraftWeave.sheet(holder.getMainHandItem());
        boolean other=GraftWeave.sheet(holder.getOffhandItem());
        if ((!main && !other && !actors.containsKey(holder)) || holder.isUsingItem() || holder.isSwimming()
                || holder.isFallFlying() || holder.isSleeping() || !visible(holder)) return;
        Hands pair=actors.get(holder);
        long now=clock();
        if (main || pair!=null && pair.main.folding(now)) lift(model,holder,partial,false);
        if (other || pair!=null && pair.other.folding(now)) lift(model,holder,partial,true);
    }

    private static void lift(HumanoidModel<?> model,Player holder,float partial,boolean off) {
        boolean right=(holder.getMainArm()==HumanoidArm.RIGHT)^off;
        var arm=right?model.rightArm:model.leftArm;
        float side=right?1:-1;
        float beat=sin((holder.tickCount+partial)*.096f);
        float swing=sin((float)Math.sqrt(Math.max(0,holder.getAttackAnim(partial)))*(float)Math.PI);
        arm.xRot=-.94f+.18f*clamp(arm.xRot+.32f,-1,1)+.07f*model.head.xRot-.035f*beat-.31f*swing;
        arm.yRot=side*(.48f+.025f*beat-.16f*swing)+.18f*arm.yRot;
        arm.zRot=side*(.14f+.075f*swing)+.21f*arm.zRot;
    }

    /** Called once per held-item layer, even when the server just consumed the last sheet. */
    public static boolean active(Player holder) {
        if (GraftWeave.sheet(holder.getMainHandItem()) || GraftWeave.sheet(holder.getOffhandItem())) return visible(holder);
        Hands pair=actors.get(holder);
        if (pair==null) return false;
        long now=clock();
        if (pair.main.folding(now) || pair.other.folding(now)) return visible(holder);
        if (now-Math.max(pair.main.seen,pair.other.seen)>650) actors.remove(holder);
        return false;
    }

    public static boolean replaced(Player holder,ItemStack stack,HumanoidArm arm) {
        if (!GraftWeave.sheet(stack)) return false;
        Hands pair=actors.get(holder);
        return pair!=null && pair.get(arm!=holder.getMainArm()).replacing && visible(holder);
    }

    public static void render(HumanoidModel<?> model,Player holder,PoseStack pose,MultiBufferSource out) {
        var pair=actors.computeIfAbsent(holder,k->new Hands());
        long now=clock();
        pair.main.replacing=draw(model,holder,pose,out,pair.main,now,false);
        pair.other.replacing=draw(model,holder,pose,out,pair.other,now,true);
    }

    // A nearby observer can see the seal, but never gets the owner-only heading or source.
    static PaperContent seal(int tone) {
        return new PaperContent("","","","","","",tone);
    }

    private static boolean draw(HumanoidModel<?> model,Player holder,PoseStack pose,MultiBufferSource out,
                                Hand hand,long now,boolean off) {
        var mc=Minecraft.getInstance();
        ItemStack stack=sheet(holder,off);
        boolean held=GraftWeave.sheet(stack);
        boolean folding=hand.folding(now);
        long elapsed=hand.release==0 ? 1000 : now-hand.release;
        if (!folding) {
            if (!held) return false;
            if (elapsed<RETURN_MS && stack==hand.stack.get()) return true;
            if (stack!=hand.stack.get() || now-hand.checked>=200) {
                hand.checked=now;
                if (stack!=hand.stack.get()) hand.stack=new WeakReference<>(stack);
                PaperContent data=mc.player==holder ? PaperContent.read(stack) : seal(GraftWeave.ink(stack));
                hand.page=PaperTitle.prepare(hand.page,data);
            }
        }
        if (hand.page==null) return false;
        if (hand.seen==0 || now-hand.seen>1000) hand.raised=now;
        hand.seen=now;
        float t=(now-hand.raised)*.001f;
        boolean right=(holder.getMainArm()==HumanoidArm.RIGHT)^off;
        int side=right?1:-1;
        var arm=right?model.rightArm:model.leftArm;
        Vector3f grip=new Vector3f();
        pose.pushPose();
        try {
            arm.translateAndRotate(pose);
            pose.last().pose().transformPosition(-side*.048f,.565f,-.015f,grip);
        } finally {
            pose.popPose();
        }
        if (!grip.isFinite()) return false;
        float progress=folding?smooth(elapsed/(float)FOLD_MS):0;
        float alpha=folding?1-smooth((elapsed-185)/105f):smooth((elapsed-RETURN_MS)/170f);
        float pitch=clamp(arm.xRot+1,-1,1);
        float roll=side*(.083f+.045f*sin(1.51f*t))+.22f*arm.zRot;
        // Take the wrist's position, not its full rotation. The sheet stays upright during a swing.
        float dx=-side*(.042f+.006f*sin(.91f*t));
        float dy=.213f+.011f*sin(1.92f*t);
        Matrix4f plane=new Matrix4f(pose.last().pose()).setTranslation(grip)
                .scale(SCALE,-SCALE,-SCALE).translate(dx+side*progress*.09f,dy,0)
                .rotateY(side*(.29f+.12f*sin(.96f*t))+.18f*arm.yRot)
                .rotateX(-.11f+.20f*pitch+.04f*sin(1.13f*t)).rotateZ(roll);
        // Read either side of the physical sheet. Its normal still follows the body, not the camera.
        if (plane.m20()*plane.m30()+plane.m21()*plane.m31()+plane.m22()*plane.m32()>0) {
            plane.rotateY((float)Math.PI);
            side=-side;
        }
        if (!plane.isFinite()) return false;
        Vector3f source=plane.transformPosition(side*.096f*(1-progress),0,0,new Vector3f());
        hand.anchor=ThreadMesh.paperPin(source);
        Vector3f local=new Matrix4f(plane).invert().transformPosition(grip);
        if (!local.isFinite()) return false;
        PaperFolio.world(out,hand.page,plane,t,side,alpha,progress,-local.x,-local.y,holder==mc.player && !mc.options.hideGui);
        return held;
    }
}
