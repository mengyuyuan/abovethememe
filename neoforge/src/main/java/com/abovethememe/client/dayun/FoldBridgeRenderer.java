package com.abovethememe.client.dayun;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.core.dayun.FoldBridge;
import com.abovethememe.network.FoldBridgePacket;
import com.abovethememe.network.ModNetwork;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import com.abovethememe.network.SurfaceEdges;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.LinkedHashMap;

/** Survey marks are private until the server locks the sightline. No client-side travel or raycast. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class FoldBridgeRenderer {
    private FoldBridgeRenderer() {}

    private static final int BRASS = 0xffefc88a, GLASS = 0xff9bdbe0, IVORY = 0xfff6f1de;
    private static final int LOCK = 0xffade6c4, DANGER = 0xffffb083, MUTED = 0xffadbbc1;
    private static final LinkedHashMap<Integer, Sight> SIGHTS = new LinkedHashMap<>();
    private static boolean attackDown;

    private record Sight(FoldBridgePacket packet, long end) {
        boolean locked() { return packet.phase()==3; }
        double distance(Vec3 eye) {
            return Math.min(packet.a().distToCenterSqr(eye),packet.b().distToCenterSqr(eye));
        }
    }

    public static void accept(FoldBridgePacket packet) {
        var mc = Minecraft.getInstance();
        int id = packet.ownerId();
        if (packet.phase()==0) {
            SIGHTS.remove(id);
            return;
        }
        if (mc.level==null || mc.player==null || packet.phase()<1 || packet.phase()>3
                || (packet.phase()!=3 && id!=mc.player.getId())) return;
        long now = mc.level.getGameTime();
        long end = now + (packet.phase()==3 ? Mth.clamp(packet.ticks(),0,600) : 1200);
        Sight previous = SIGHTS.get(id);
        // A progress update does not grant another minute to aim.
        if (previous!=null && packet.phase()==2 && previous.packet.phase()==2
                && packet.a().equals(previous.packet.a()) && packet.b().equals(previous.packet.b()))
            end = previous.end;
        SIGHTS.put(id,new Sight(packet,end));
        if (SIGHTS.size()>64) SIGHTS.remove(SIGHTS.keySet().iterator().next());
    }

    private static SurfaceEdges cuts = SurfaceEdges.EMPTY;
    private static final int[] DYES = {0xffffb15d,0xff89edf2,0xffaca7ff,0xff80ffbf,0xffebaafe,
            0xff7ac7ff,0xffff86aa,0xff9bf3dc,0xffd5e37c};

    static java.util.List<SurfaceEdges.Stroke> banks() { return cuts.edges(); }

    static boolean cut(com.abovethememe.core.dayun.SurfaceGrid.Edge e) {
        for (var stroke:cuts.edges()) if (stroke.block().equals(e.block()) && stroke.face()==e.face()
                && stroke.out()==e.out()) return true;
        return false;
    }

    public static void cuts(SurfaceEdges snapshot) { cuts = snapshot; }

    private static void reset() {
        cuts = SurfaceEdges.EMPTY;
        SIGHTS.clear();
        attackDown = false;
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { reset(); }
    @SubscribeEvent public static void clonePlayer(ClientPlayerNetworkEvent.Clone event) { reset(); }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level && level.isClientSide) reset();
    }

    private static boolean equipped(Minecraft mc) {
        var paper = mc.player.getOffhandItem();
        return mc.player.getMainHandItem().is(Items.SPYGLASS) && paper.is(Items.PAPER) && !StackData.hasTag(paper);
    }

    @SubscribeEvent
    public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        boolean down = mc.options.keyAttack.isDown();
        boolean clicked = down && !attackDown;
        attackDown = down;
        if (mc.level==null || mc.player==null) return;
        if (!SIGHTS.isEmpty()) {
            long now = mc.level.getGameTime();
            SIGHTS.values().removeIf(s -> s.end<=now);
        }
        if (clicked && mc.screen==null && mc.getOverlay()==null && !mc.isPaused()
                && mc.getCameraEntity()==mc.player && mc.player.isAlive() && !mc.player.isSpectator()
                && equipped(mc) && mc.player.isScoping())
            ModNetwork.sendToServer(new FoldBridgePacket.Mark());
    }

    private static boolean visible(Minecraft mc) {
        return mc.level!=null && mc.player!=null && mc.player.isAlive() && mc.screen==null
                && !mc.options.hideGui && !mc.getDebugOverlay().showDebugScreen() && mc.getCameraEntity()==mc.player;
    }

    private static Vec3 top(BlockPos block) {
        return Vec3.atBottomCenterOf(block).add(0,1.018,0);
    }

    // Subtract the camera in doubles before submitting vertices, including near the world border.
    // Use the regular depth-tested line buffer so occluding walls still hide the route.
    @SubscribeEvent
    public static void world(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (Flat2dView.window()!=null) {
            var output=Minecraft.getInstance().renderBuffers().bufferSource();
            Flat2dView.window().draw(event.getPoseStack(),output,event.getPartialTick().getGameTimeDeltaPartialTick(false));
            output.endBatch();
            return;
        }
        if (Flat2dView.rendering()) {
            var layer=Minecraft.getInstance().renderBuffers().bufferSource();
            SurfaceCursor.draw(event.getPoseStack(),layer,event.getCamera().getPosition(),false);
            layer.endBatch();
        }
        if (SIGHTS.isEmpty() && cuts.edges().isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level==null || mc.player==null || mc.getCameraEntity()!=mc.player) return;
        var buffer = mc.renderBuffers().bufferSource();
        var pose = event.getPoseStack().last();
        Vec3 cam = event.getCamera().getPosition();
        VertexConsumer lines = null;
        for (var edge : cuts.edges()) {
            if (!mc.level.hasChunkAt(edge.block())) continue;
            Vec3 n=Vec3.atLowerCornerOf(edge.face().getNormal());
            Vec3 out=Vec3.atLowerCornerOf(edge.out().getNormal());
            Vec3 at=Vec3.atCenterOf(edge.block()).subtract(cam).add(n.scale(.517)).add(out.scale(.494));
            if (at.dot(n)>.04) continue;
            if (lines==null) lines=buffer.getBuffer(RenderType.lines());
            incision(pose,lines,at,n.cross(out),out,edge.dye(),mc.level.getGameTime()%48+event.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
        if (visible(mc)) for (Sight sight : SIGHTS.values()) {
            var p = sight.packet;
            if ((!sight.locked() && !equipped(mc)) || sight.distance(cam)>96*96
                    || !mc.level.hasChunkAt(p.a()) || !mc.level.hasChunkAt(p.b())) continue;
            if (lines==null) lines = buffer.getBuffer(RenderType.lines());
            Vec3 a = top(p.a()).subtract(cam), b = top(p.b()).subtract(cam);
            Vec3 axis = b.subtract(a).normalize();
            int alpha = (int) Mth.clamp((sight.end-mc.level.getGameTime())*12,0,226);
            mark(pose,lines,a,axis,BRASS,alpha);
            if (p.phase()==1) continue;
            mark(pose,lines,b,axis.scale(-1),GLASS,alpha);
            if (sight.locked() || (mc.player.isScoping() && p.ticks()>=0
                    && Math.abs(FoldBridge.offset(p.a(),p.b(),mc.player.getYRot()))<=0.7)) {
                // A single fine seam and a glint: the space below stays visibly empty.
                line(pose,lines,a,b,IVORY,alpha/2);
                double t = ((mc.level.getGameTime()%66)+event.getPartialTick().getGameTimeDeltaPartialTick(false))/66.0;
                double travel = 1-Math.abs(2*t-1);
                Vec3 point = a.lerp(b,travel);
                line(pose,lines,point,point.add(axis.scale(0.35)),LOCK,alpha);
            }
        }
        if (lines!=null) buffer.endBatch(RenderType.lines());
    }

    // One world-space line per grid edge. Both banks meet at corners, without floating dust.
    static void incision(PoseStack.Pose pose,VertexConsumer lines,Vec3 at,Vec3 along,Vec3 out,int dye,float time) {
        int tint=DYES[Math.min(dye,DYES.length-1)];
        Vec3 a=at.subtract(along.scale(.5)),b=at.add(along.scale(.5));
        Vec3 lip=out.scale(.022);
        line(pose,lines,a,b,0xff180e1c,245);
        line(pose,lines,a.subtract(lip),b.subtract(lip),tint,230);
        line(pose,lines,a.add(lip),b.add(lip),tint,144);
        double phase=(time%48)/48.0;
        Vec3 glint=at.add(along.scale(.81*phase-.405)).subtract(lip);
        line(pose,lines,glint.subtract(along.scale(.083)),glint.add(along.scale(.083)),IVORY,245);
        for (int i=-1;i<=1;i+=2) {
            Vec3 v=at.add(along.scale(i*.42));
            line(pose,lines,v.subtract(lip),v.subtract(out.scale(.075)).add(along.scale(i*.055)),tint,204);
        }
        if (dye!=0) {
            Vec3 tip=at.subtract(out.scale(.16));
            for (int i=-1;i<=1;i+=2)
                line(pose,lines,at.add(along.scale(.11*i)).subtract(lip),tip,tint,238);
        }
    }

    private static void mark(PoseStack.Pose pose, VertexConsumer out, Vec3 at, Vec3 axis, int color, int alpha) {
        for (int x=-1;x<=1;x+=2) for (int z=-1;z<=1;z+=2) {
            Vec3 corner = at.add(.48*x,0,.48*z);
            line(pose,out,corner,corner.add(-.28*x,0,0),color,alpha);
            line(pose,out,corner,corner.add(0,0,-.28*z),color,alpha);
            line(pose,out,corner,corner.add(0,.105,0),color,alpha/2);
        }
        if (axis.lengthSqr()<.5) return;
        Vec3 tip = at.add(axis.scale(.28));
        Vec3 side = new Vec3(-axis.z,0,axis.x).scale(.18);
        line(pose,out,at.subtract(side),tip,color,alpha);
        line(pose,out,at.add(side),tip,color,alpha);
    }

    private static void line(PoseStack.Pose pose, VertexConsumer out, Vec3 a, Vec3 b, int color, int alpha) {
        Vec3 n = b.subtract(a).normalize();
        int argb = (alpha<<24) | (color & 0xffffff);
        Meshes.vertex(out, pose.pose(),(float)a.x,(float)a.y,(float)a.z).setColor(argb)
                .setNormal(pose,(float)n.x,(float)n.y,(float)n.z);
        Meshes.vertex(out, pose.pose(),(float)b.x,(float)b.y,(float)b.z).setColor(argb)
                .setNormal(pose,(float)n.x,(float)n.y,(float)n.z);
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!visible(mc)) return;
        boolean kit = equipped(mc) && !mc.player.isSpectator();
        if (!kit && SIGHTS.isEmpty()) return;
        GuiGraphics g = event.getGuiGraphics();
        Sight mine = SIGHTS.get(mc.player.getId());
        boolean scope = kit && mc.player.isScoping();
        if (scope) {
            // The vanilla spyglass hides the normal crosshair while selecting a block.
            int x = g.guiWidth()/2, y = g.guiHeight()/2;
            g.fill(x-1,y-1,x+2,y+2,0x8d111718);
            g.fill(x,y,x+1,y+1,IVORY);
        }
        if (kit && mine!=null && !mine.locked()) {
            if (mine.packet.phase()==2 && scope) measure(mc,g,mine.packet);
            else if (mine.packet.phase()==1) strip(mc,g,BRASS,"A 已标记","举镜左键标记同高的 B 点",null,0);
            else strip(mc,g,GLASS,"A  /  B","退到桥头外，举镜对齐两端",null,0);
            return;
        }
        Sight nearest = null;
        double best = 64*64;
        for (Sight sight : SIGHTS.values()) {
            if (!sight.locked()) continue;
            double distance = sight.distance(mc.player.position());
            if (distance<best) { nearest=sight; best=distance; }
        }
        if (nearest!=null) {
            guide(mc,g,nearest);
        } else if (kit) {
            strip(mc,g,BRASS,"折景桥","举镜左键标两端 · 对空左键清除",null,0);
        }
    }

    private static void guide(Minecraft mc, GuiGraphics g, Sight sight) {
        Vec3 a = top(sight.packet.a()), b = top(sight.packet.b()), at = mc.player.position();
        boolean fromA = a.distanceToSqr(at)<=b.distanceToSqr(at);
        Vec3 near = fromA ? a : b;
        var flat = Flat2dCapabilityProvider.get(mc.player).orElse(null);
        boolean paper = flat!=null && flat.is2d();
        boolean here = paper && flat.getSurfaceMode()==IFlat2dCapability.SurfaceMode.SURFACE_CLING
                && flat.getAttachedFace()==Direction.UP
                && (fromA ? sight.packet.a() : sight.packet.b()).equals(flat.getAttachedBlockPos());
        Vec3 dir = (here ? (fromA ? b : a) : near).subtract(at);
        float angle = (float)Math.toDegrees(Math.atan2(-dir.x,dir.z)) - mc.gameRenderer.getMainCamera().getYRot();
        long seconds = Math.max(1,(sight.end-mc.level.getGameTime()+19)/20);
        String end = fromA ? "A" : "B";
        String hint = !paper ? end+" 端 · 二维贴地通行"
                : here ? (fromA ? "朝 B 走过边缘" : "朝 A 走过边缘")
                : near.distanceToSqr(at)<1.1 ? "在 "+end+" 端贴地" : "前往 "+end+" 端";
        String ends = fromA ? "A  /  B" : "B  /  A";
        strip(mc,g,seconds<=5 ? DANGER : LOCK,ends,hint,seconds+" 秒",angle);
    }

    private static void strip(Minecraft mc, GuiGraphics g, int color, String label, String hint,
                              String time, float yaw) {
        var font = mc.font;
        int width = font.width(label)+font.width(hint)+34+(time==null ? 0 : font.width(time)+28);
        panel(g,width,20);
        try {
            int left = 8;
            if (time!=null) {
                var pose = g.pose();
                pose.pushPose();
                pose.translate(12,10,0);
                pose.mulPose(Axis.ZP.rotationDegrees(yaw));
                for (int i=0;i<4;i++) {
                    g.fill(-i,i-4,1-i,i-2,color);
                    g.fill(i,i-4,1+i,i-2,color);
                }
                g.fill(0,-3,1,5,color);
                pose.popPose();
                left += 14;
                g.drawString(font,time,width-font.width(time)-8,6,color,false);
            }
            g.drawString(font,label,left,6,color,false);
            left += font.width(label)+8;
            g.fill(left,5,left+1,15,0x6679878c);
            g.drawString(font,hint,left+8,6,IVORY,false);
        } finally {
            g.pose().popPose();
        }
    }

    private static void measure(Minecraft mc, GuiGraphics g, FoldBridgePacket p) {
        float yaw = mc.player.getYRot();
        double offset = FoldBridge.offset(p.a(),p.b(),yaw);
        float turn = FoldBridge.turn(p.a(),p.b(),yaw);
        boolean aligned = Math.abs(offset)<=.7;
        int progress = Mth.clamp(p.ticks(),0,8);
        int color = p.ticks()<0 ? DANGER : aligned ? LOCK : GLASS;
        String distance = Math.round(Math.abs(offset)*100)/100d+" 格";
        String change = aligned ? (p.ticks()<0 ? "调整站位" : "保持方向")
                : (turn>0 ? "右转 " : "左转 ")+Math.round(Math.abs(turn)*10)/10f+"°";
        String hint = p.ticks()<0 ? "退到桥头外，让两端都在前方" : aligned ? "稳住镜头" : "对齐轮廓";
        String reading = Math.abs(offset)<.005 ? "已重合" : (offset<0 ? "B 偏左 " : "B 偏右 ")+distance;
        var font = mc.font;
        int width = Math.max(Math.max(176,font.width(hint)+66),font.width(reading)+font.width(change)+36);
        panel(g,width,44);
        try {
            g.drawString(font,reading,9,5,IVORY,false);
            g.drawString(font,change,width-9-font.width(change),5,color,false);
            int cx = width/2;
            // Rangefinder. At perfect registration the opposing silhouettes form one stroke.
            int shift = (int)Math.round(Mth.clamp(offset*7,-cx+18,cx-18));
            g.fill(9,19,width-9,20,0x7035444a);
            for (int i=-5;i<=5;i++) {
                int x = cx+12*i;
                g.fill(x,17,x+1,22,i==0 ? IVORY : 0x80819094);
            }
            g.fill(cx-5,18,cx+6,21,0x6659a37e);
            g.fill(cx-9,17,cx+1,19,BRASS);
            g.fill(cx,16,cx+1,23,BRASS);
            g.fill(cx+shift,20,cx+shift+10,22,color);
            g.fill(cx+shift,16,cx+shift+1,23,color);
            g.drawString(font,hint,9,29,color,false);
            int bars = width-9-8*5;
            for (int i=0;i<8;i++)
                g.fill(bars+5*i,30,bars+5*i+3,36,i<progress ? LOCK : 0xff415257);
        } finally {
            g.pose().popPose();
        }
    }

    private static void panel(GuiGraphics g, int w, int h) {
        float scale = Math.min(1f,(g.guiWidth()-16f)/w);
        g.pose().pushPose();
        g.pose().translate(Math.round((g.guiWidth()-scale*w)*.5f),Math.max(7,g.guiHeight()/20),0);
        g.pose().scale(scale,scale,1);
        g.fillGradient(0,0,w,h,0xe0091217,0xcf0b151b);
        g.fill(0,0,w,1,0x806d807f);
        g.fill(0,h-1,w,h,0x502d4346);
    }
}
