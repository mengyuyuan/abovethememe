package com.abovethememe.client.slice;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.FluidBody;
import com.abovethememe.core.conceptknife.SteamPhase;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import org.joml.Vector3f;

import static com.abovethememe.core.conceptknife.LivingLiquefactionHandler.*;

public final class SteamMist {
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(
            AboveTheMemeMod.MOD_ID,"textures/misc/white.png");
    private SteamMist() {}

    // The vapor rises above the unchanged liquid hitbox. Clip inspection to the first solid block.
    private static LivingEntity inspected(Minecraft mc) {
        if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity e
                && e.distanceTo(mc.player)<6 && !e.isInvisibleTo(mc.player)) return e;
        var eye=mc.player.getEyePosition();
        var end=eye.add(mc.player.getLookAngle().scale(6));
        if (mc.hitResult!=null && mc.hitResult.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK
                && eye.distanceToSqr(mc.hitResult.getLocation())<36) end=mc.hitResult.getLocation();
        double nearest=36;
        LivingEntity result=mc.player;
        for (var other : mc.level.players()) {
            if (other==mc.player || other.distanceToSqr(mc.player)>49 || other.isInvisibleTo(mc.player)) continue;
            var cap=SeveredCapabilityProvider.get(other).orElse(null);
            if (!SteamPhase.active(cap)) continue;
            var hit=other.getBoundingBox().inflate(.14,0,.14).expandTowards(0,cap.isHeavySteam()?.15:1.15,0).clip(eye,end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < nearest) {
                result=other;
                nearest=eye.distanceToSqr(hit.get());
            }
        }
        return result;
    }

    /** Called only from the blade holder's overlay. */
    public static void inspect(Minecraft mc, GuiGraphics graphics) {
        LivingEntity e = inspected(mc);
        var cap = SeveredCapabilityProvider.get(e).orElse(null);
        int form = getLiquidForm(cap);
        if (form!=LIQUID_WATER && form!=LIQUID_MODDED) return;
        int clock=cap.getSteamTicks();
        var fluid=form==LIQUID_MODDED ? FluidBody.fluid(e) : null;
        boolean water=form==LIQUID_WATER || fluid!=null && fluid.is(FluidTags.WATER);
        if (clock==0 && e==mc.player && !e.isShiftKeyDown()) return;
        String origin = fluid==null ? "原生水" : water ? "流体 · 水标签" : "流体 · 无水标签";
        String reason = !water ? "无法汽化"
                : SteamPhase.active(cap) ? cap.isHeavySteam() ? "铁砧重力 · 贴地雾" : "蒸汽上升 · 潜行凝结"
                : clock>0 ? "强热 · 即将汽化" : clock<0 ? "凝结 · 暂停汽化"
                : cap.getLiquidSolidifyTicks()>0 ? "结晶 · 加热融化" : "站在岩浆块上，松开潜行";
        int x=mc.getWindow().getGuiScaledWidth()/2;
        graphics.drawCenteredString(mc.font,origin+"  ·  "+reason,x,mc.getWindow().getGuiScaledHeight()-67,0xFFD0F8FF);
    }

    /** Camera-facing soft lobes seeded by body identity. No extra entities, texture captures or particle traffic. */
    static void draw(LivingEntity e, ISeveredCapability cap, float pt, PoseStack stack, MultiBufferSource buffers) {
        if (e.isInvisible()) return;
        var mc=Minecraft.getInstance();
        var camera=mc.gameRenderer.getMainCamera();
        var vc=buffers.getBuffer(RenderType.entityTranslucent(WHITE,false));
        boolean steam=SteamPhase.active(cap), low=cap.isHeavySteam();
        int color=cap.getPigment()<0 ? 0xD0E9F1 : cap.getPigment();
        int red=68+((color>>16)&255)*187/255, green=68+((color>>8)&255)*187/255, blue=68+(color&255)*187/255;
        int count=steam ? 34 : 12;
        float clock=(e.tickCount+pt) + (e.getId()&31)*23;
        Vector3f right=new Vector3f(1,0,0).rotate(camera.rotation());
        Vector3f up=new Vector3f(0,1,0).rotate(camera.rotation());
        var pose=stack.last();
        for (int i=0; i<count; i++) {
            float phase=clock*(.014f+.002f*(i%5)) + i*.618034f;
            float f=phase-Mth.floor(phase);
            float a=i*2.39996f+f*(i%2==0 ? 1.64f : -1.35f);
            float rho=steam ? (low ? .14f+.87f*f : .08f+.29f*f+.095f*(i%3)) : .57f+.18f*f;
            float x=Mth.cos(a)*rho,z=Mth.sin(a)*rho;
            float y=low ? .07f+.14f*f : .06f+f*(steam ? 1.25f : .46f);
            float radius=(.14f+.34f*f)*(steam ? 1 : .46f);
            int alpha=(int)((steam ? 136 : 90)*Mth.sin(f*Mth.PI));
            for (int k=0;k<12;k++) {
                GateRenderer.vertex(vc,pose,x,y,z,.5f,.5f,red,green,blue,alpha);
                GateRenderer.vertex(vc,pose,x,y,z,.5f,.5f,red,green,blue,alpha);
                for (int j=k;j<=k+1;j++) {
                    float u=Mth.cos(j*Mth.TWO_PI/12)*radius;
                    float v=Mth.sin(j*Mth.TWO_PI/12)*radius*(low ? .41f : 1.14f);
                    GateRenderer.vertex(vc,pose,x+right.x*u+up.x*v,y+right.y*u+up.y*v,z+right.z*u+up.z*v,
                            .5f,.5f,red,green,blue,0);
                }
            }
        }
    }
}
