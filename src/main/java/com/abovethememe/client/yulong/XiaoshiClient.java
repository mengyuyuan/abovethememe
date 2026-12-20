package com.abovethememe.client.yulong;

import com.abovethememe.client.ClientSetup;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.XiaoshiPacket;
import com.abovethememe.registry.ModItems;
import net.minecraft.client.gui.Font;
import com.abovethememe.yulong.Briefing;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The only state rendered here is the local player's last server reply. */
public final class XiaoshiClient {
    private XiaoshiClient() {}
    private static final ResourceLocation BEAM=ResourceLocation.fromNamespaceAndPath("abovethememe","textures/misc/yulong_beam.png");
    static final int MINT=0xff83ffcf, PAPER=0xffe7faf8, GRAY=0xff9bbbc1, AMBER=0xffffc067;
    static CompoundTag state=new CompoundTag();
    private static String message="";
    private static int life, glow;
    private static BlockPos source;
    private static Vec3 preview;
    private static int scan=PatientScan.ITEM;
    private static Object world;
    private static ItemStack hologram=ItemStack.EMPTY;
    private static String panel="";
    private static java.util.List<net.minecraft.util.FormattedCharSequence> readout=java.util.List.of();

    static void request(int action) { ModNetwork.sendToServer(new XiaoshiPacket.Call(action)); }

    static ItemStack sample(Briefing job) {
        return new ItemStack(switch(job) {
            case SHIFT -> ModItems.MADUBIAO_BADGE.get();
            case ECHO -> ModItems.CONCEPT_KNIFE.get();
            case PHOTO -> ModItems.MEMORY_CAMERA.get();
            case BOX -> ModItems.CONTAINMENT_BOX.get();
        });
    }

    /** Cast a file into the reader's world, independently of bases, entities and progression. */
    public static void exhibit(String key,String title,ItemStack example) {
        var mc=Minecraft.getInstance();
        if (mc.level==null || mc.player==null) return;
        var eye=mc.player.getEyePosition();
        var direction=mc.player.getLookAngle();
        double range=mc.hitResult==null?2.9:Math.min(2.9,Math.max(.85,mc.hitResult.getLocation().distanceTo(eye)-.65));
        preview=eye.add(direction.scale(range)).add(0,-.49,0);
        source=null;
        world=mc.level;
        glow=158;
        panel=title;
        life=0;
        readout=java.util.List.of();
        scan=switch (key) {
            case "impostor" -> PatientScan.DOUBLE;
            case "madubiao" -> 0;
            case "dayun_truck" -> PatientScan.LORRY;
            default -> PatientScan.ITEM;
        };
        hologram=example.copy();
        mc.setScreen(null);
    }

    public static void receive(CompoundTag next) {
        var mc=Minecraft.getInstance();
        if (mc.player==null || mc.level==null) return;
        if (next.contains("Archive")) {
            com.abovethememe.client.gui.OobArchiveScreen.deliver(next);
            return;
        }
        state=next;
        String type=next.getString("Panel");
        if (!next.getString("Text").isEmpty() && !next.getBoolean("Open")) {
            message=next.getString("Text");
            // A device speaks in place only. Portable messages live in the visor.
            life=next.contains("Projector")?0:122;
        }
        if (next.contains("Projector")) {
            preview=null;
            source=BlockPos.of(next.getLong("Projector"));
            scan="scan".equals(type)?Mth.clamp(next.getInt("ScanPct"),0,100):"saved".equals(type)?0:PatientScan.ITEM;
            world=mc.level;
            glow=158;
            panel=switch(type) {
                case "read" -> "交班单  /  D-017";
                case "scan" -> "同化读数  /  D-017";
                case "saved" -> "复原回执  /  D-017";
                default -> "玉龙  /  已接入";
            };
            readout=mc.font.split(Component.literal(message),168);
            hologram=sample(Briefing.of(next.getInt("Job")));
        }
        if (next.getBoolean("Open") && mc.screen==null) {
            life=0;
            mc.setScreen(new DispatchScreen());
        } else if (!next.getBoolean("Open") && mc.screen instanceof DispatchScreen && !next.getString("Text").isEmpty()) {
            mc.setScreen(null);
        }
    }

    static void tick() {
        var mc=Minecraft.getInstance();
        YulongOptics.tick(mc.level);
        if (mc.player==null) {
            if (!state.isEmpty()) state=new CompoundTag();
            world=null; preview=null; source=null; glow=life=0; hologram=ItemStack.EMPTY;
            return;
        }
        if (world!=null && (world!=mc.level || --glow<=0)) {
            world=null; preview=null; source=null; glow=0; hologram=ItemStack.EMPTY;
        }
        if (life>0 && mc.screen==null) life--;
        while (ClientSetup.XIAOSHI.consumeClick()) if (mc.screen==null) request(Briefing.OPEN);
    }

    private static void signal(GuiGraphics g,int x,int y,int tick) {
        int radius=4+tick/6%4;
        g.fill(x-2,y-2,x+2,y+2,MINT);
        for(int dx:new int[]{-1,1}) for(int dy:new int[]{-1,1}) {
            int a=x+dx*radius,b=y+dy*radius;
            g.fill(a,b,a-dx*3,b-dy,MINT);
            g.fill(a,b,a-dx,b-dy*3,MINT);
        }
    }

    static void hud(GuiGraphics g) {
        var mc=Minecraft.getInstance();
        if (mc.player==null || mc.options.hideGui || mc.screen!=null) return;
        var font=mc.font;
        int w=g.guiWidth();
        if (life>0) {
            int width=Math.min(234,w-22);
            var key=ClientSetup.XIAOSHI.getTranslatedKeyMessage().getString();
            var lines=font.split(Component.literal(message),width-20);
            int x=(w-width)/2,y=g.guiHeight()-66-11*lines.size();
            y-=Math.max(0,life-115)/2;
            g.fillGradient(x,y,x+width,y+24+11*lines.size(),0xf00a1a23,0xdd091921);
            g.fill(x,y,x+2,y+24+11*lines.size(),MINT);
            signal(g,x+18,y+10,life);
            g.drawString(font,"小时",x+34,y+5,MINT,false);
            String shortcut="["+key+"]  值勤";
            g.drawString(font,shortcut,x+width-10-font.width(shortcut),y+5,GRAY,false);
            for (int i=0;i<lines.size();i++) g.drawString(font,lines.get(i),x+10,y+18+11*i,PAPER,false);
            g.fill(x,y+23+11*lines.size(),x+(int)(width*life/122f),y+24+11*lines.size(),0x666dffdc);
        }
        if (!state.contains("Target") || !mc.level.dimension().location().toString().equals(state.getString("World"))) return;
        var target=BlockPos.of(state.getLong("Target"));
        double dx=target.getX()+.5-mc.player.getX(), dz=target.getZ()+.5-mc.player.getZ();
        double delta=Mth.wrapDegrees(Math.toDegrees(Math.atan2(-dx,dz))-mc.player.getYRot());
        String line=state.getString("Waypoint")+"    "+Math.round(Math.hypot(dx,dz))+" m";
        if (state.getBoolean("Aligned")) {
            int dy=target.getY()+1-mc.player.getBlockY();
            if (Math.abs(dy)>2) line+=(dy>0?"   上方 ":"   下方 ")+Math.abs(dy)+" m";
        }
        int x=w/2;
        g.fill(x-69,6,x+69,30,0xca091a22);
        g.drawCenteredString(font,line,x,9,PAPER);
        for (int k=-5;k<=5;k++) g.fill(x+12*k,22,x+12*k+1,24+(k%5==0?3:0),GRAY);
        int at=x+(int)Mth.clamp(delta*2/3,-60,60);
        for (int i=0;i<4;i++) g.fill(at-3+i,21+i,at+4-i,22+i,MINT);
        if (Math.abs(delta)>90) g.drawString(font,delta<0?"<":">",x+(delta<0?-67:63),9,MINT,false);
    }

    static void world(PoseStack ps,Vec3 eye,float fraction) {
        var mc=Minecraft.getInstance();
        YulongProjection.render(ps,eye,fraction,BEAM);
        if (glow<=0 || world!=mc.level || world==null || mc.options.hideGui) return;
        if (preview==null && source==null) return;
        Vec3 offset=(preview!=null ? preview : Vec3.atBottomCenterOf(source.above())).subtract(eye);
        if (offset.lengthSqr()>32*32 || (preview==null &&
                !(mc.level.getBlockState(source).getBlock() instanceof com.abovethememe.yulong.StationBlock))) return;
        float t=158-glow+fraction;
        float size=Math.min(1,Math.min((t+.5f)*.12f,(glow-fraction)*.09f));
        if (com.abovethememe.client.gui.AnomalyHud.reduced()) t=0;
        float y=.55f+.042f*Mth.sin(t*.096f);
        var buffers=mc.renderBuffers().bufferSource();
        ps.pushPose();
        ps.translate(offset.x,offset.y,offset.z);
        ps.scale(size,size,size);
        if (scan==PatientScan.ITEM) {
            ps.pushPose();
            ps.translate(0,y,0);
            ps.mulPose(mc.gameRenderer.getMainCamera().rotation());
            ps.mulPose(Axis.YP.rotationDegrees(180+Mth.sin(t*.06f)*27));
            ps.scale(.68f,.68f,.68f);
            mc.getItemRenderer().renderStatic(hologram,ItemDisplayContext.FIXED,LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,ps,buffers,mc.level,0);
            ps.popPose();
            buffers.endBatch();
        }
        var layer=RenderType.entityTranslucentEmissive(BEAM,false);
        var vertices=buffers.getBuffer(layer);
        if (scan!=PatientScan.ITEM) PatientScan.draw(ps,vertices,scan,t);
        for (int i=0;i<48;i++) {
            float a=i*Mth.TWO_PI/48,b=(i+1)*Mth.TWO_PI/48;
            float x=Mth.cos(a),z=Mth.sin(a),u=Mth.cos(b),v=Mth.sin(b);
            for (int k=0;k<4;k++) {
                boolean far=(k==1 || k==2),high=k>=2;
                float r=high?.42f:.146f;
                StationDisplay.vertex(ps,vertices,(far?u:x)*r,high?.92f:.01f,(far?v:z)*r,high?0:77);
            }
            if ((i+((int)(t*.4)))%12<3) continue;
            float h=.13f+.84f*(t%44/44);
            for (int k=0;k<4;k++) {
                boolean far=k==1 || k==2;
                StationDisplay.vertex(ps,vertices,(far?u:x)*.43f,h+(k<2?0:.011f),(far?v:z)*.43f,155);
            }
        }
        buffers.endBatch(layer);
        // Billboard the same server reply in the world. Normal depth testing keeps
        // the private projection behind walls and turns it with the observer.
        ps.translate(0,preview==null?.96f:1.03f,0);
        ps.mulPose(mc.gameRenderer.getMainCamera().rotation());
        float em=Mth.clamp((float)offset.length()*.0046f,.008f,.021f);
        ps.scale(-em,-em,em);
        var font=mc.font;
        String title="小时  /  "+panel;
        int half=Math.max(preview==null?72:46,Math.max(font.width(title)+18,readout.stream().mapToInt(font::width).max().orElse(0))/2+9);
        int top=(preview==null?-26:-19)-12*readout.size();
        var glass=buffers.getBuffer(layer);
        plate(ps,glass,-half,top,half,0,0x031819,222);
        buffers.endBatch(layer);
        glass=buffers.getBuffer(layer);
        plate(ps,glass,-half,top,-half+2,0,MINT,252);
        plate(ps,glass,-half+8,top+15,half-7,top+16,0x2c7466,230);
        plate(ps,glass,half-21,top+6,half-5,top+8,MINT,105);
        plate(ps,glass,half-21,top+6,half-21+(int)(16*glow/158f),top+8,MINT,250);
        buffers.endBatch(layer);
        ps.translate(0,0,.25f);
        font.drawInBatch(title,-half+8,top+4,MINT,false,ps.last().pose(),buffers,
                Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
        for(int i=0;i<readout.size();i++) {
            font.drawInBatch(readout.get(i),-half+8,top+20+12*i,PAPER,false,ps.last().pose(),
                    buffers,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
        }
        buffers.endBatch();
        ps.popPose();
    }

    private static void plate(PoseStack ps,com.mojang.blaze3d.vertex.VertexConsumer vc,
                              int left,int top,int right,int bottom,int rgb,int alpha) {
        StationDisplay.pixel(ps,vc,left,top,0,rgb,alpha);
        StationDisplay.pixel(ps,vc,right,top,0,rgb,alpha);
        StationDisplay.pixel(ps,vc,right,bottom,0,rgb,alpha);
        StationDisplay.pixel(ps,vc,left,bottom,0,rgb,alpha);
    }
}
