package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import static org.lwjgl.glfw.GLFW.*;

/** Two pigs in a flat isolated world. One disappears for a while, then jumps well
 * outside the vanilla view distance. Switch cameras without moving the visitor. */
final class FollowTest {
    static final int FAR=21*16;
    static volatile int phase=-2;
    static int previous,wait,hidden,distant;
    static Photo f;
    static Pig pig,other;
    static UUID key;
    static Vec3 body,frozen;
    static float yaw;
    static boolean clicked;
    static long previousFrame;
    static int frames;
    static double minZ=Double.MAX_VALUE,maxZ=-Double.MAX_VALUE,slowest;
    static void frame() {
        if (phase!=11 || wait<3 || wait>28 || !PhotoView.active()) return;
        var actor=Viewer.figure(key);
        if (actor==null) return;
        long now=System.nanoTime();
        if (previousFrame!=0) slowest=Math.max(slowest,(now-previousFrame)/1e6);
        previousFrame=now;
        minZ=Math.min(minZ,actor.getZ()); maxZ=Math.max(maxZ,actor.getZ());
        frames++;
    }
    static void verify(boolean b,String why) {
        if (!b) throw new AssertionError("FOLLOW-FAIL step="+phase+" "+why);
    }
    static void tick(Minecraft mc,int tick) {
        if (tick>840 || phase>=18) {
            System.out.println(phase==18?"FOLLOW-PASS":"FOLLOW-FAIL stopped in "+phase);
            mc.stop(); return;
        }
        int step=phase;
        if (step!=previous) { previous=step;wait=0; }
        int t=++wait;
        if (t==15) mc.getToasts().clear();
        var server=mc.getSingleplayerServer();
        if (step==1 && t>5 && t<20 || step==4 && t>1 && t<20) {
            server.execute(()->{
                if (phase!=step) return;
                pig.setPos(pig.getX(),-60,pig.getZ()+.075);
            });
        }
        if (step==5 && t==3) {
            var msg=new CompoundTag();
            Viewer.send("inside",msg);
        }
        if (step==5 && t==14 && mc.screen instanceof PhotoScreen screen) screen.find();
        try {
            if (step>=5 && t==25) {
                Screenshot.grab(mc.gameDirectory,"follow-"+step+".png",mc.getMainRenderTarget(),msg->{});
                inspect(mc,step);
            }
            if (t!=32) return;
            if (step==5) {
                var finder=(PhotoFinder)mc.screen;
                var list=PhotoFinder.class.getDeclaredField("data");
                list.setAccessible(true);
                var rows=((CompoundTag)list.get(finder)).getList("Roles",10);
                verify(rows.size()>=2,"missing other pig");
                for (int i=0;i<rows.size();i++) if (key.equals(rows.getCompound(i).getUUID("Subject"))) {
                    clicked=finder.mouseClicked(finder.width/2+32,finder.height/2-61+31*i,0);
                    break;
                }
                verify(clicked,"missing button");
            }
            if (step==6 || step==11) mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW_KEY_V,0,GLFW_PRESS,0);
            if (step==10) {
                verify(PhotoView.turn(45,-10) && PhotoView.scroll(1),"orbit ignored");
            }
            if (step==12) {
                mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW_KEY_G,0,GLFW_PRESS,0);
                verify(mc.player.getYRot()==yaw && !PhotoView.active(),"G changed body yaw or retained camera");
            }
            if (step==16) mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW_KEY_G,0,GLFW_PRESS,0);
            if (step==14) {
                var paper=(PhotoScreen)mc.screen;
                boolean hit=false;
                for (int y=paper.height/2-99;y<paper.height/2+31 && !hit;y++)
                    for (int x=paper.width/2-116;x<paper.width/2+116;x++) if (key.equals(Viewer.portrait(x,y))) {
                        hit=paper.mouseClicked(x,y,0);
                        break;
                    }
                verify(hit,"paper did not find pig");
            }
            server.execute(()->{
                if (phase!=step) return;
                try {
                    advance(server.getPlayerList().getPlayers().get(0));
                    phase++;
                } catch (Throwable ex) { ex.printStackTrace(); phase=99; }
            });
        } catch (Throwable failure) { failure.printStackTrace(); phase=99; }
    }

    private static void inspect(Minecraft mc,int step) {
        var cam=mc.gameRenderer.getMainCamera();
        var point=cam.getPosition();
        var actor=Viewer.figure(key);
        var clock=Viewer.clock();
        System.out.println("FOLLOW step="+step+" camera="+point+" body="+mc.player.position()+
                " actor="+(actor==null?"-":actor.position())+" time="+clock.getInt("Time")+" focus="+PhotoView.subject+
                " eyes="+PhotoView.eyes+" screen="+mc.screen);
        if (step==5) {
            verify(mc.screen instanceof PhotoFinder && actor!=null,"finder did not open");
            body=mc.player.position(); yaw=mc.player.getYRot();
        }
        if (step>=6 && step<=13) {
            verify(body.distanceTo(mc.player.position())<.01,"moved visitor");
            // After G, the player's mouse is live again. Check yaw while detached and at the actual keypress.
            if (step<13) verify(yaw==mc.player.getYRot(),"rotation "+yaw+" -> "+mc.player.getYRot());
            verify(!Viewer.lost(),"viewer lost");
        }
        if (step>=6 && step<=12 || step==15) verify(key.equals(PhotoView.subject) && PhotoView.detached(),"wrong target");
        if (step==6 || step==15) verify(!PhotoView.eyes && point.distanceTo(actor.getEyePosition())>2 &&
                point.distanceTo(actor.getEyePosition())<4.1,"not behind pig");
        if (step==7 || step==12) {
            verify(PhotoView.eyes && point.distanceTo(actor.getEyePosition())<.07,"wrong eye height");
            verify(Math.abs(actor.getYHeadRot()-cam.getYRot())<.1,"wrong rotation");
            frozen=point;
        }
        if (step==8) verify(actor==null && frozen.distanceTo(point)<.01,"did not hold last shot");
        if (step>=9 && step<=12) {
            var marker=new BlockPos(f.dx+FAR+9,-59,f.dz+13);
            verify(point.x-body.x>320 && point.distanceTo(actor.position())<5,"distant lens left behind");
            verify(PhotoWindow.get(mc.level.getChunkSource(),marker.getX()>>4,marker.getZ()>>4)!=null,"remote column not cached");
            verify(mc.level.getBlockState(marker).is(step==9?Blocks.GOLD_BLOCK:Blocks.EMERALD_BLOCK),"remote block");
            if (step==10) verify(point.distanceTo(actor.getEyePosition())<2.8,"camera ignored wall");
        }
        if (step==11) {
            // A successful block lookup does not imply that the terrain renderer built the distant garden.
            try (var image=Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                int green=0,gold=0;
                for (int y=image.getHeight()/10;y<image.getHeight()*4/5;y+=2)
                    for (int x=0;x<image.getWidth();x+=2) {
                        int rgb=image.getPixelRGBA(x,y);
                        int r=rgb&255,g=rgb>>8&255,b=rgb>>16&255;
                        if (g>r+10 && g>b+15) green++;
                        if (r>135 && g>95 && g>b+50 && r>b+65) gold++;
                    }
                System.out.println("FOLLOW-GARDEN green="+green+" gold="+gold);
                verify(green+gold>100,"missing visible distant garden");
            }
            System.out.println("FOLLOW-FRAMES speed=0.25 frames="+frames+" distance="+(maxZ-minZ)+" maxMs="+slowest);
            verify(frames>0 && maxZ>minZ,"distant projection did not advance");
        }
        if (step==13) {
            verify(!PhotoView.active() && point.distanceTo(mc.player.getEyePosition())<.1,"camera not restored");
            verify(PhotoWindow.get(mc.level.getChunkSource(),(f.dx+FAR)>>4,f.dz>>4)==null,"remote column retained");
            verify(PhotoRenderColumns.empty(),"remote render flags retained");
        }
        if (step==14) verify(mc.screen instanceof PhotoScreen && mc.level.dimension()==Level.OVERWORLD,"outside");
        if (step==16) {
            var past=PhotoView.firstPerson();
            verify(!cam.isDetached(),"visitor head in first person");
            verify(past!=null && past.getMainHandItem().is(net.minecraft.world.item.Items.CARROT)
                    && point.distanceTo(past.getEyePosition())<.02,"recorded hand or eye missing");
            verify(f.id.equals(PhotoCatalog.id(mc.player.getMainHandItem())),"viewer hand overwritten");
        }
        if (step==17) verify(!PhotoView.active() && f.id.equals(PhotoCatalog.id(mc.player.getMainHandItem())),"inventory on return");
    }
    private static Pig make(ServerLevel sl,double x,float angle) {
        var p=EntityType.PIG.create(sl);
        p.moveTo(x,-60,9.5,angle,0); p.yBodyRot=angle; p.setYHeadRot(angle);
        p.setNoAi(true); p.setPersistenceRequired(); sl.addFreshEntity(p);
        return p;
    }
    private static void advance(ServerPlayer p) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        var packet=new CompoundTag();
        if (f!=null) packet.putUUID("Id",f.id);
        switch (phase) {
            case -2 -> {
                sl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,m.server);
                sl.setDayTime(3200);
                sl.setChunkForced(FAR>>4,0,true);
                sl.getChunk(FAR>>4,0);
                garden(sl,0);
                p.connection.teleport(8.5,-60,4.5,0,10);
                pig=make(sl,7.25,0); other=make(sl,9.75,110);
                key=pig.getUUID();
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",1);
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            }
            case -1 -> garden(sl,FAR);
            case 0 -> PhotoActions.begin(p,p.getMainHandItem(),false,null);
            case 1 -> {
                f=m.album.active.values().stream().filter(a->a.subjects.contains(key)).findFirst().orElseThrow();
                verify(f.subjects.contains(other.getUUID()),"other not exposed");
                f.data.putString("Title","小猪去了哪里");
                hidden=f.end+12;
                pig.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,80,0,false,false));
                p.getInventory().selected=4;
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(net.minecraft.world.item.Items.CARROT));
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(4));
            }
            case 2 -> {
                pig.moveTo(FAR+7.25,-60,9,0,0); pig.yBodyRot=0; pig.setYHeadRot(0);
                pig.removeEffect(MobEffects.INVISIBILITY);
                distant=f.end+10;
            }
            case 3 -> sl.setBlock(new BlockPos(FAR+9,-59,13),Blocks.EMERALD_BLOCK.defaultBlockState(),2);
            case 4 -> {
                verify(f.terrain.containsKey(ChunkPos.asLong(FAR>>4,0)),"footprint not recorded");
                m.seek(f,8);
                m.enter(p,f,new Vec3(8.5,-60,4.5),false);
            }
            case 7 -> m.seek(f,hidden);
            case 8 -> {
                packet.putUUID("Subject",key); packet.putInt("Part",1);
                PhotoActions.request(p,"focus",packet);
                verify(f.time>hidden && f.time<=distant,"next part failed");
            }
            case 9 -> m.seek(f,distant+29);
            case 10 -> {
                packet.putInt("Speed",1);
                PhotoActions.request(p,"speed",packet);
            }
            case 11 -> {
                packet.putInt("Time",distant+33);
                PhotoActions.request(p,"seek",packet);
            }
            case 13 -> {
                verify(f.loaded.size()==1,"remote column did not retire "+f.loaded);
                m.leave(p,f); m.seek(f,8);
                PhotoActions.open(p,PhotoCatalog.paper(f.card()));
                for (int i=0;i<9;i++) if (f.id.equals(PhotoCatalog.id(p.getInventory().getItem(i)))) {
                    p.getInventory().selected=i;
                    p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(i)); break;
                }
            }
            case 15 -> {
                m.seek(f,hidden);
                packet.putUUID("Subject",p.getUUID());
                packet.putBoolean("Eyes",true);
                PhotoActions.request(p,"focus",packet);
            }
            case 17 -> {
                m.leave(p,f);
                m.seek(f,0);
                var path=m.album.export(f);
                var portable=new Photo(PhotoPort.read(path),37);
                verify(portable.focus.cast(portable).byId.get(key).next(hidden)>hidden,"lost track on import");
                System.out.println("FOLLOW-FILE "+path+" bytes="+java.nio.file.Files.size(path)+" hidden="+hidden+
                        " remote="+distant+" target="+portable.focus.cast(portable).byId.get(key).number);
                sl.setChunkForced(FAR>>4,0,false);
            }
        }
    }
    private static void garden(ServerLevel sl,int x) {
        for (int i=0;i<16;i++) for (int j=0;j<16;j++) {
            if (i<4 || i>11 || j>=14) sl.setBlock(new BlockPos(x+i,-60,j),j==14?Blocks.OAK_FENCE.defaultBlockState():
                    (i+5*j)%6==0?(x==0?Blocks.POPPY:Blocks.DANDELION).defaultBlockState():Blocks.AIR.defaultBlockState(),2);
        }
        for (int z:new int[]{2,13}) for (int a:new int[]{4,11}) {
            for (int i=0;i<4;i++) sl.setBlock(new BlockPos(x+a,-60+i,z),Blocks.OAK_LOG.defaultBlockState(),2);
            sl.setBlock(new BlockPos(x+a,-56,z),Blocks.LANTERN.defaultBlockState(),2);
        }
        for (int a=5;a<=10;a++) {
            sl.setBlock(new BlockPos(x+a,-57,13),(x==0?Blocks.RED_WOOL:Blocks.YELLOW_WOOL).defaultBlockState(),2);
            if (x>0) for (int y=-60;y<-57;y++) sl.setBlock(new BlockPos(x+a,y,7),Blocks.SPRUCE_PLANKS.defaultBlockState(),2);
        }
        sl.setBlock(new BlockPos(x+9,-60,13),Blocks.BARREL.defaultBlockState(),2);
        sl.setBlock(new BlockPos(x+9,-59,13),Blocks.GOLD_BLOCK.defaultBlockState(),2);
    }
}
