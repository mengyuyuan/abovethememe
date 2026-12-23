package com.abovethememe.photo;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/** A photograph held up to the world. The viewing eye, not the recording, moves. */
public final class PhotoPane {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final int LIGHT=0xf000f0;
    private static final Map<UUID,Integer> polls=new HashMap<>();
    private static final List<Player> visible=new ArrayList<>();
    private static UUID current;
    private static int enterUntil=-1;
    private static int ticks,lastDial,swing,shakeAt;
    private static float direction;
    private static net.minecraft.client.multiplayer.ClientLevel level;
    private static boolean raised,playKey;
    private static float height,turn,lean,tilt,prevYaw,prevPitch;
    private static long frame;
    private static double seconds;

    static void clear() {
        current=null;
        enterUntil=-1;
        level=null;
        polls.clear();
        visible.clear();
        height=turn=lean=tilt=0;
        raised=playKey=false;
        frame=0;
        ticks=lastDial=0;
    }

    // Use the very same list as the world renderer. Leave distant players, off hands,
    // inventory previews and recorded actors on the normal equipment path.
    public static boolean presenting(Player p) {
        if (mc.screen!=null || !visible.contains(p) || PhotoPass.busy() || Viewer.backdrop()) return false;
        var held=p.getMainHandItem();
        if (!(held.getItem() instanceof PhotoPaper)) return false;
        var card=PhotoCatalog.cards.get(PhotoCatalog.id(held));
        return card!=null && card.getByteArray("Cover").length==PhotoCatalog.BYTES;
    }

    public static void hold(net.minecraft.client.model.HumanoidModel<?> model,Player p,float pt) {
        if (p.isUsingItem() || !presenting(p)) return;
        boolean right=p.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT;
        for (int side=0;side<2;side++) {
            if (side==1 && !p.getOffhandItem().isEmpty()) continue;
            boolean useRight=(side==0)==right;
            var hand=useRight?model.rightArm:model.leftArm;
            float sign=useRight?1:-1;
            hand.xRot=-1.21f+model.head.xRot*.88f+.014f*(float)Math.sin((p.tickCount+pt)*.13f);
            hand.yRot=model.head.yRot*.91f+sign*.085f;
            hand.zRot=-sign*.045f;
        }
    }

    static boolean replaces(ItemStack stack) {
        if (mc.player==null || mc.level==null || mc.level.dimension()==Photos.STUDIO || mc.options.hideGui
                || !(stack.getItem() instanceof PhotoPaper) || mc.player.getMainHandItem()!=stack) return false;
        var card=PhotoCatalog.cards.get(PhotoCatalog.id(stack));
        return card!=null && card.getByteArray("Cover").length==PhotoCatalog.BYTES;
    }

    private static boolean down(int key) {
        long window=mc.getWindow().getWindow();
        return InputConstants.isKeyDown(window, key);
    }

    static boolean listening(CompoundTag n) {
        return raised && current!=null && mc.screen==null && n.getBoolean("Hand") && n.hasUUID("Id") && current.equals(n.getUUID("Id"));
    }

    // Use the usual held-print request, so pending imports and the first-view
    // rules still run on the server before the crossing starts.
    static boolean walkIn() {
        if (!raised || current==null || PhotoPass.busy()) return false;
        var card=PhotoCatalog.cards.get(current);
        if (card==null || card.getBoolean("Ordinary") || card.contains("Waiting")) return false;
        if (enterUntil<ticks) {
            enterUntil=ticks+40;
            Viewer.send("held",new CompoundTag());
        }
        return true;
    }
    static boolean requested(CompoundTag card) {
        if (enterUntil<ticks || current==null || !card.hasUUID("Id") || !current.equals(card.getUUID("Id"))
                || card.contains("Frame") || card.contains("Mount") || card.contains("Waiting")) return false;
        enterUntil=-1;
        return mc.player!=null && current.equals(PhotoCatalog.id(mc.player.getMainHandItem()));
    }
    static boolean wheel(double delta) {
        if (current==null || !raised || delta==0 || mc.screen!=null || mc.player==null ||
                !current.equals(PhotoCatalog.id(mc.player.getMainHandItem()))) return false;
        var n=new CompoundTag();
        n.putUUID("Id",current);
        int step=Screen.hasControlDown()?1:Screen.hasShiftDown()?100:10;
        n.putInt("Delta",step*(delta<0?-1:1));
        Viewer.send("dial",n);
        mc.player.playSound(SoundEvents.TRIPWIRE_CLICK_ON,.23f,delta<0?.83f:1.12f);
        polls.remove(current);
        lastDial=ticks;
        return true;
    }

    static void tick() {
        var p=mc.player;
        if (mc.level!=level) {
            clear();
            Viewer.forgetWalls();
            level=mc.level;
        }
        if (mc.level==null || p==null || mc.level.dimension()==Photos.STUDIO) {
            if (current!=null || !visible.isEmpty()) clear();
            return;
        }
        visible.clear();
        var next=mc.screen==null && replaces(p.getMainHandItem())?PhotoCatalog.id(p.getMainHandItem()):null;
        boolean up=next!=null && Screen.hasAltDown();
        if (!Objects.equals(current,next)) {
            current=next; enterUntil=-1; ticks=0; lastDial=-80; swing=0; shakeAt=-40; direction=p.getYRot();
            height=turn=lean=tilt=0;
            prevYaw=p.getYRot(); prevPitch=p.getXRot(); frame=0;
            if (current!=null) polls.remove(current);
        }
        if (up!=raised) {
            raised=up;
            if (current!=null) {
                polls.remove(current);
                p.playSound(SoundEvents.BOOK_PAGE_TURN,.24f,up?1.15f:.89f);
            }
        }
        // A quick reversal is a physical shake, a normal pan or turn is not.
        float flick=Mth.wrapDegrees(p.getYRot()-direction);
        direction=p.getYRot();
        if (raised && Math.abs(flick)>13 && ticks-shakeAt>12) {
            int side=flick<0?-1:1;
            if (swing*side<0 && ticks-Math.abs(swing)<=6) {
                var action=new CompoundTag();
                action.putUUID("Id",current);
                action.putString("Touch","shake");
                action.putFloat("U",side<0?.9f:.1f);
                action.putFloat("V",.5f);
                Viewer.send("paper",action);
                shakeAt=ticks;
                swing=0;
            } else swing=side*ticks;
        }
        if (!raised) swing=0;
        boolean play=raised && down(GLFW.GLFW_KEY_K);
        if (play && !playKey) {
            var n=new CompoundTag();
            n.putUUID("Id",current);
            var view=Viewer.optics(current);
            if (view!=null) n.putBoolean("Playing",!view.getBoolean("Playing"));
            Viewer.send("play",n);
            polls.remove(current);
        }
        playKey=play;
        ticks++;
        polls.values().removeIf(at->p.tickCount-at>40 || at>p.tickCount);
        if (mc.screen!=null || PhotoPass.busy() || Viewer.backdrop()) return;
        if (current!=null) request(p,current);
        for (var holder:mc.level.players()) {
            if (holder==p || !holder.isAlive() || holder.isSpectator() || holder.isInvisibleTo(p)
                    || holder.distanceToSqr(p)>174 || !(holder.getMainHandItem().getItem() instanceof PhotoPaper)) continue;
            var id=PhotoCatalog.id(holder.getMainHandItem());
            if (id!=null && PhotoCatalog.cards.containsKey(id) && p.hasLineOfSight(holder)) request(holder,id);
        }
    }

    private static void request(Player holder,UUID id) {
        visible.add(holder);
        var n=Viewer.optics(id);
        int interval=n==null?10:n.getBoolean("Playing")?3:holder==mc.player && raised?4:10;
        if (mc.player.tickCount-polls.getOrDefault(id,-50)<interval) return;
        polls.put(id,mc.player.tickCount);
        var request=new CompoundTag();
        request.putUUID("Id",id);
        request.putInt("Holder",holder.getId());
        if (n==null || !n.contains("Depth")) request.putBoolean("Develop",true);
        if (holder==mc.player && raised) request.putBoolean("Raised",true);
        Viewer.send("pane",request);
    }

    static void inherit(CompoundTag n,CompoundTag previous) {
        if (previous==null) return;
        for (String key:List.of("Depth","Print"))
            if (!n.contains(key) && previous.contains(key)) n.put(key,previous.get(key));
        if (!n.getBoolean("Hand")) for (String key:List.of("OffsetX","OffsetZ","Gone"))
            if (previous.contains(key)) n.put(key,previous.get(key));
    }

    private static Vec3 lens(CompoundTag n) {
        return new Vec3(n.getDouble("EyeX"),n.getDouble("EyeY"),n.getDouble("EyeZ"));
    }
    private static Vec3 site(CompoundTag n,Vec3 eye) {
        if (n==null || !n.contains("OffsetX")) return null;
        var at=lens(n).add(-n.getInt("OffsetX"),0,-n.getInt("OffsetZ"));
        return at.distanceToSqr(eye)<24*24?at:null;
    }

    private static float sheetWidth() { return .365f+height*.49f; }
    private static double sheetX() { return -.276+.27*height+.025*lean; }
    private static double sheetY() { return -.191+.19*height+.003*Math.sin(seconds*2.6); }
    private static double sheetZ() { return .52-.018*height; }

    // Some renderers submit see-through name tags after the world. Test the
    // tag anchor against the raised paper, leaving the rest of the world alone.
    public static boolean coversTag(Vec3 at) {
        if (current==null || height<.65f || mc.player==null || mc.screen!=null || mc.options.hideGui
                || !mc.options.getCameraType().isFirstPerson() || PhotoPass.busy()) return false;
        var eye=mc.player.getEyePosition();
        var n=Viewer.optics(current);
        if (site(n,eye)!=null && !n.getBoolean("Gap") && !n.contains("Glass") && !n.getBoolean("Inverted")) return false;
        var camera=mc.gameRenderer.getMainCamera();
        var aim=Vec3.directionFromRotation(camera.getXRot(),camera.getYRot());
        var right=Vec3.directionFromRotation(0,camera.getYRot()+90);
        var delta=at.subtract(eye);
        double z=delta.dot(aim);
        if (z<sheetZ()) return false;
        double x=-delta.dot(right)*sheetZ()/z, y=delta.dot(right.cross(aim))*sheetZ()/z;
        return Math.abs(x-sheetX())<.468*sheetWidth() && Math.abs(y-sheetY())<.268*sheetWidth();
    }
    static void hud(GuiGraphics g,int width,int height) {
        if (current==null) return;
        var card=PhotoCatalog.cards.get(current);
        if (card==null || card.getBoolean("Ordinary") || card.contains("Waiting")) return;
        int x=width/2,y=height-65;
        if (!raised) {
            if (ticks<60) g.drawCenteredString(mc.font,"Alt 举起     右键 细看",width/3,y,0xfff1ebda);
            return;
        }
        var n=Viewer.optics(current);
        if (n==null) return;
        boolean here=site(n,mc.player.getEyePosition())!=null && !n.getBoolean("Gap") && !n.contains("Glass");
        String label=here?"原址重叠":"手中放映";
        String at=PhotoScreen.precise(Viewer.wallTime(current));
        int size=mc.font.width(at)/2;
        int color=ticks-lastDial<10?0xffffdc96:0xfff9efda;
        g.drawCenteredString(mc.font,at,x,y,color);
        for (int side:new int[]{-1,1}) for (int i=0;i<9;i++) {
            int u=x+side*(size+7+4*i);
            g.fill(u,y+4-(i%4==0?3:1),u+1,y+5+(i%4==0?3:1),(180-14*i)<<24|0xfcebd2);
        }
        if (ticks<120 || ticks-lastDial<40) {
            String key=com.abovethememe.client.ClientSetup.PHOTO_VIEW.getTranslatedKeyMessage().getString();
            String hint=label+"   滚轮 拨时   K "+(n.getBoolean("Playing")?"暂停":"播放")+"   "+key+" 走入";
            if (here) g.drawCenteredString(mc.font,hint,x,y+13,0xffdee7e4);
            else g.drawString(mc.font,hint,x-mc.font.width(hint)/2,y+13,0xff26383c,false);
        }
    }

    private static void animate() {
        long now=System.nanoTime();
        float dt=frame==0?0:Math.min(.08f,(now-frame)*1e-9f);
        frame=now;
        if (mc.isPaused()) return;
        seconds+=dt;
        float catchUp=1-(float)Math.exp(-dt*12);
        height+=((raised?1:0)-height)*catchUp;
        var n=Viewer.optics(current);
        turn+=((n!=null && n.getBoolean("Inverted")?1:0)-turn)*catchUp;
        var camera=mc.gameRenderer.getMainCamera();
        lean=Mth.clamp(lean*(1-catchUp)+Mth.wrapDegrees(camera.getYRot()-prevYaw)*.017f,-.29f,.29f);
        tilt=Mth.clamp(tilt*(1-catchUp)+(camera.getXRot()-prevPitch)*.014f,-.2f,.2f);
        prevYaw=camera.getYRot(); prevPitch=camera.getXRot();
    }

    record View(float x,float y,float z,boolean overlap) {
        Vec3 shift(Vec3 lens,Vec3 aim,Vec3 right) {
            return lens.add(right.scale(x)).add(right.cross(aim).scale(y)).add(aim.scale(z));
        }
    }

    static void render(PoseStack pose,Vec3 eye,float partial) {
        if (visible.isEmpty() || mc.screen!=null || mc.player==null || mc.level==null || mc.level.dimension()==Photos.STUDIO ||
                PhotoPass.busy() || Viewer.backdrop()) return;
        animate();
        var out=mc.renderBuffers().bufferSource();
        for (var p:visible) {
            if (p.isRemoved() || p.level()!=mc.level) continue;
            var id=PhotoCatalog.id(p.getMainHandItem());
            if (id==null) continue;
            var card=PhotoCatalog.cards.get(id);
            if (card==null || card.getByteArray("Cover").length!=PhotoCatalog.BYTES) continue;
            var n=Viewer.optics(id);
            boolean self=p==mc.player && mc.options.getCameraType().isFirstPerson();
            if (self && mc.options.hideGui) continue;
            var at=self?site(n,eye):null;
            boolean here=at!=null && height>.55 && !card.getBoolean("Ordinary") && !n.getBoolean("Gap")
                    && !n.contains("Glass") && !n.getBoolean("Inverted");
            pose.pushPose();
            try {
                View view;
                if (here) {
                    Vec3 delta=eye.subtract(at);
                    float yaw=n.getFloat("Yaw"),pitch=n.getFloat("Pitch");
                    var aim=Vec3.directionFromRotation(pitch,yaw);
                    var right=Vec3.directionFromRotation(0,yaw+90);
                    // Stand beside the original photographer: pin the measured surfaces
                    // to the source blocks, including when looking back at them from the side.
                    if (delta.lengthSqr()>.64 || aim.dot(mc.player.getViewVector(1))<.61) {
                        Viewer.echoes(id,delta.add(lens(n)),pose,out);
                        if (n.contains("Depth")) {
                            pose.translate(-delta.x,-delta.y,-delta.z);
                            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
                            pose.mulPose(Axis.XP.rotationDegrees(pitch));
                            var image=n.contains("Print")?Viewer.texture(n,"Print",256,144):Viewer.texture(card,"Cover",128,72);
                            relief(n,image,pose,out);
                        }
                        continue;
                    }
                    pose.mulPose(Axis.YP.rotationDegrees(-yaw));
                    pose.mulPose(Axis.XP.rotationDegrees(pitch));
                    float distance=.33f;
                    float sy=(float)(distance*n.getDouble("Tangent")/.253125);
                    float sx=(float)(distance*n.getDouble("Tangent")*n.getDouble("Aspect")/.45);
                    pose.translate(0,0,distance);
                    pose.scale(sx,sy,.018f);
                    view=new View((float)delta.dot(right),(float)delta.dot(right.cross(aim)),(float)delta.dot(aim),true);
                } else if (self) {
                    float h=height;
                    float bob=(float)Math.sin(seconds*2.6);
                    var camera=mc.gameRenderer.getMainCamera();
                    pose.mulPose(Axis.YP.rotationDegrees(-camera.getYRot()));
                    pose.mulPose(Axis.XP.rotationDegrees(camera.getXRot()));
                    pose.translate(sheetX(),sheetY(),sheetZ());
                    pose.mulPose(Axis.YP.rotationDegrees((1-h)*-11+lean*15));
                    pose.mulPose(Axis.XP.rotationDegrees((1-h)*-12+tilt*12));
                    pose.mulPose(Axis.ZP.rotationDegrees((1-h)*-4+180*turn+.55f*bob));
                    float w=sheetWidth();
                    pose.scale(w,w,.1f);
                    view=new View(lean+.028f*bob,tilt+.019f*(float)Math.cos(seconds*2.13),0,false);
                } else {
                    var aim=p.getViewVector(partial);
                    float yaw=p.getViewYRot(partial),pitch=p.getViewXRot(partial);
                    var right=Vec3.directionFromRotation(0,yaw+90);
                    double sway=.009*Math.sin((p.tickCount+partial)*.13);
                    var center=p.getEyePosition(partial).add(aim.scale(.605)).add(0,-.30+sway,0);
                    var delta=center.subtract(eye);
                    pose.translate(delta.x,delta.y,delta.z);
                    pose.mulPose(Axis.YP.rotationDegrees(-yaw));
                    pose.mulPose(Axis.XP.rotationDegrees(pitch-15));
                    if (n!=null && n.getBoolean("Inverted")) pose.mulPose(Axis.ZP.rotationDegrees(180));
                    float flip=aim.dot(delta)<0?-1:1;
                    pose.scale(.87f*flip,.87f,.23f*flip);
                    var gaze=delta.normalize();
                    view=new View((float)-gaze.dot(right)*.4f*flip,(float)-gaze.dot(right.cross(aim))*.25f,0,false);
                }
                Viewer.print(id,card,pose,out,LIGHT,view);
                if (!here) PhotoRipple.paper(n,pose,out,seconds);
            } finally { pose.popPose(); }
        }
        out.endBatch();
    }

    private static final float[] gridX=new float[(PhotoDepth.W+1)*(PhotoDepth.H+1)];
    private static final float[] gridY=new float[gridX.length];

    static void background(CompoundTag n,ResourceLocation image,int color,int light,View view,PoseStack pose,MultiBufferSource out) {
        boolean compare=view!=null && view.overlap;
        var v=out.getBuffer(compare?RenderType.entityTranslucent(image):RenderType.entityCutoutNoCull(image));
        if (compare) color=0x94000000|(color&0xffffff);
        byte[] grid=n==null || view==null?null:n.getByteArray("Depth");
        if (grid==null || grid.length!=gridX.length) {
            PhotoClient.weather(v,pose,.45f,-.253125f,-.008f,0,1,color,light);
            PhotoClient.weather(v,pose,-.45f,-.253125f,-.008f,1,1,color,light);
            PhotoClient.weather(v,pose,-.45f,.253125f,-.008f,1,0,color,light);
            PhotoClient.weather(v,pose,.45f,.253125f,-.008f,0,0,color,light);
            return;
        }
        int w=PhotoDepth.W,h=PhotoDepth.H;
        float sy=(float)(.253125/Math.max(.1,n.getDouble("Tangent")));
        float sx=(float)(.45/Math.max(.1,n.getDouble("Tangent")*n.getDouble("Aspect")));
        for (int i=0;i<grid.length;i++) {
            int x=i%(w+1),y=i/(w+1);
            float px=.45f-x*(.9f/w),py=.253125f-y*(.50625f/h);
            float dist=(grid[i]&255)/6f;
            float k=dist==0?0:1/Math.max(1,dist-view.z);
            // Keep the four edges attached to the emulsion. A bounded warp avoids
            // tearing near the skyline and exposes no unrecorded pixels.
            float dx=(view.x*sx+px*view.z)*k;
            float dy=(-view.y*sy+py*view.z)*k;
            float cap=compare?.13f:.041f;
            gridX[i]=px+Mth.clamp(dx,-cap,cap)*Math.min(1,Math.min(x,w-x)*.34f);
            gridY[i]=py+Mth.clamp(dy,-cap,cap)*Math.min(1,Math.min(y,h-y)*.34f);
        }
        var holes=compare?BitSet.valueOf(n.getByteArray("Gone")):null;
        for (int y=0;y<h;y++) for (int x=0;x<w;x++) {
            int i=y*(w+1)+x;
            if (holes!=null && holes.get(i)) continue;
            float u=x/(float)w,r=(x+1)/(float)w,t=y/(float)h,b=(y+1)/(float)h;
            PhotoClient.weather(v,pose,gridX[i+w+1],gridY[i+w+1],-.008f,u,b,color,light);
            PhotoClient.weather(v,pose,gridX[i+w+2],gridY[i+w+2],-.008f,r,b,color,light);
            PhotoClient.weather(v,pose,gridX[i+1],gridY[i+1],-.008f,r,t,color,light);
            PhotoClient.weather(v,pose,gridX[i],gridY[i],-.008f,u,t,color,light);
        }
    }

    private static void relief(CompoundTag n,ResourceLocation image,PoseStack pose,MultiBufferSource out) {
        byte[] depth=n.getByteArray("Depth");
        if (depth.length!=gridX.length) return;
        var holes=BitSet.valueOf(n.getByteArray("Gone"));
        var v=out.getBuffer(RenderType.entityTranslucent(image));
        float sy=(float)n.getDouble("Tangent"),sx=sy*(float)n.getDouble("Aspect");
        int w=PhotoDepth.W,h=PhotoDepth.H;
        for (int y=0;y<h;y++) for (int x=0;x<w;x++) {
            int i=y*(w+1)+x;
            int a=depth[i]&255,b=depth[i+1]&255,c=depth[i+w+1]&255,d=depth[i+w+2]&255;
            if (a==0 || holes.get(i)) continue;
            // A silhouette must not stretch across the sky or a doorway.
            float z=a/6f;
            float br=b==0 || Math.abs(a-b)>6?z:b/6f;
            float bl=c==0 || Math.abs(a-c)>6?z:c/6f;
            float end=d==0 || Math.abs(a-d)>6?z:d/6f;
            float u=x/(float)w,r=(x+1)/(float)w,t=y/(float)h,q=(y+1)/(float)h;
            float left=(1-u*2)*sx,right=(1-r*2)*sx,top=(1-t*2)*sy,bottom=(1-q*2)*sy;
            int color=0x99f4faff;
            PhotoClient.weather(v,pose,left*bl,bottom*bl,bl,u,q,color,LIGHT);
            PhotoClient.weather(v,pose,right*end,bottom*end,end,r,q,color,LIGHT);
            PhotoClient.weather(v,pose,right*br,top*br,br,r,t,color,LIGHT);
            PhotoClient.weather(v,pose,left*z,top*z,z,u,t,color,LIGHT);
        }
    }
}
