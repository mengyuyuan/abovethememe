package com.abovethememe.photo;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import java.nio.file.Files;
import java.util.*;

/** -PphotoClientTest and OOB_QA_LAND=1. Both worlds are disposable. */
final class PhotoPanoramaTest {
    private static int age,phase,total,range,originalRadius;
    private static volatile boolean sent,checked;
    private static volatile UUID id;
    private static volatile String error;
    private static volatile int profile;
    private static void expect(boolean ok,String why) {
        if (!ok) throw new IllegalStateException(why);
    }
    private static void server(Minecraft mc,Runnable task) {
        mc.getSingleplayerServer().execute(()->{
            try { task.run(); }
            catch(Throwable e) { error=e.toString(); e.printStackTrace(); }
        });
    }
    private static void photograph(Minecraft mc,String title) {
        Screenshot.grab(mc.gameDirectory,"land-"+title+".png",mc.getMainRenderTarget(),m->{});
        System.out.println("LAND-VIEW "+title+" lost="+Viewer.lost()+" range="+mc.options.renderDistance().get());
    }

    static void tick(Minecraft mc) {
        if (error!=null || ++total>1600) {
            System.out.println("LAND-FAILED phase="+phase+" age="+age+" "+error);
            mc.stop();
            return;
        }
        if (phase==0 || phase==2) {
            if (mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
            if (!(mc.screen instanceof TitleScreen) || mc.getSingleplayerServer()!=null || ++age<14) return;
            if (phase==0) range=mc.options.renderDistance().get();
            mc.options.pauseOnLostFocus=false;
            mc.options.hideGui=true;
            var settings=new LevelSettings("Horizon",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("Horizon-"+System.currentTimeMillis(),settings,new WorldOptions(83,false,false),
                    r -> r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).createWorldDimensions());
            phase++; age=0;
            return;
        }
        if (mc.level==null || mc.player==null || mc.getSingleplayerServer()==null ||
                mc.screen instanceof ReceivingLevelScreen) return;
        int t=++age;
        if (phase==1) {
            if (t==22) server(mc,PhotoPanoramaTest::stage);
            if (t==96) photograph(mc,"original");
            if (t==100) server(mc,()->{
                var p=Photos.current.server.overworld().players().get(0);
                originalRadius=ServerConfig.PHOTO_RADIUS.get();
                ServerConfig.PHOTO_RADIUS.set(0);
                PhotoActions.begin(p,p.getMainHandItem(),false,null);
            });
            if (t==146) server(mc,PhotoPanoramaTest::pack);
            if (sent) {
                phase=2; age=0;
                mc.level.disconnect();
                mc.clearLevel(new TitleScreen());
            }
            return;
        }
        if (phase==3) {
            if (t==36) server(mc,PhotoPanoramaTest::enter);
            if (mc.level.dimension()==Photos.STUDIO) {
                phase=4; age=0;
                mc.options.renderDistance().set(4);
            }
            return;
        }
        if (t==24) look(mc,8.5,-60,11.2,0,7);
        if (t==60) photograph(mc,"road");
        if (t==64) look(mc,3,-54,8,-40,17);
        if (t==92) photograph(mc,"roof");
        if (t==94) mc.options.renderDistance().set(12);
        if (t==107) look(mc,11,-60,13.8,-9,22);
        if (t==135) photograph(mc,"water");
        if (t==138) look(mc,14.5,-52,14.5,-46,32);
        if (t==162) photograph(mc,"corner");
        if (t==166) look(mc,9.5,-53,4,167,13);
        if (t==195) photograph(mc,"back");
        if (t==199) look(mc,8,-15,9,-18,51);
        if (t==223) photograph(mc,"high");
        if (t==226) look(mc,5.5,-60,3.5,131,9);
        if (t==249) photograph(mc,"yard");
        if (t==251) look(mc,9,-60,15.97,0,35);
        if (t==267) server(mc,()->{
            var m=Photos.current;
            var p=m.studio().players().get(0);
            var f=m.inside(p);
            expect(!p.getPersistentData().getBoolean(Photos.LOST) && f.loaded.size()==1,"Lost before crossing");
            System.out.println("LAND-REACH hand="+p.getMainHandItem()+" real="+f.loaded.size()+" x="+(p.getX()-f.dx)+" z="+(p.getZ()-f.dz));
            p.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            expect(!p.getPersistentData().getBoolean(Photos.LOST),"Lost by reaching");
            p.connection.teleport(f.dx+9,-60,f.dz+16.01,0,35);
            expect(!p.getPersistentData().getBoolean(Photos.LOST),"Lost on first grey step");
            expect(PhotoMargin.depth(f,p.getX(),p.getZ())<.02,"Wrong edge distance");
            p.connection.teleport(f.dx+9,-60,f.dz+48.01,0,35);
            System.out.println("LAND-EDGE 16.01=safe 48.01=outside");
        });
        if (t==288) {
            photograph(mc,"lost");
            expect(Viewer.lost(),"Client missed lost state");
            server(mc,()->{
                var m=Photos.current;
                var p=m.studio().players().get(0);
                var f=m.inside(p);
                m.seek(f,0);
                expect(!p.getPersistentData().getBoolean(Photos.LOST) && f.contains(p.blockPosition()),"No rescue");
                expect(f.loaded.size()==1 && f.terrain.size()==1 && f.list("Chunks").size()==1,"View range grew the print");
                expect(FrameHistory.poses(f).stream().anyMatch(e->"minecraft:sheep".equals(((net.minecraft.nbt.CompoundTag)e).getString("Mob"))),"Missing sheep");
                var chest=(ChestBlockEntity)m.studio().getBlockEntity(f.toWorld(new BlockPos(3,-60,4)));
                expect(chest.getItem(0).getCount()==3,"Missing apples");
                expect(m.studio().getBlockState(f.toWorld(new BlockPos(12,-61,16))).isAir(),"Real river in grey neighbour");
                checked=true;
            });
        }
        if (t>=310 && checked) {
            expect(!Viewer.lost(),"Client stayed lost");
            mc.options.renderDistance().set(range);
            mc.options.hideGui=false;
            System.out.println("LAND-PASS one=1 restored=true inside=true sheep=true apples=3 waterOutside=false");
            mc.stop();
        }
    }

    private static void look(Minecraft mc,double x,double y,double z,float yaw,float pitch) {
        server(mc,()->{
            var m=Photos.current;
            var p=m.studio().players().get(0);
            var f=m.inside(p);
            expect(!p.getPersistentData().getBoolean(Photos.LOST),"Unexpected loss before view");
            p.getAbilities().flying=true;
            p.onUpdateAbilities();
            p.connection.teleport(x+f.dx,y,z+f.dz,yaw,pitch);
        });
    }
    private static void put(ServerLevel sl,int x,int y,int z,Block type) {
        sl.setBlock(new BlockPos(x,y,z),type.defaultBlockState(),18);
    }
    private static void stage() {
        var m=Photos.current;
        var sl=m.server.overworld();
        var p=sl.players().get(0);
        p.connection.teleport(8.5,-60,3.5,0,15);
        p.getPersistentData().putInt("OobBefore",0);
        p.getPersistentData().putInt("OobAfter",0);
        sl.setDayTime(3000);
        for (int z=-16;z<32;z++) {
            for (int x=7;x<=9;x++) put(sl,x,-61,z,Blocks.COBBLESTONE);
            for (int x=12;x<=14;x++) put(sl,x,-61,z,Blocks.WATER);
            for (int x=16;x<32;x++) {
                int h=(int)((x-15)*(.23+.2*Math.cos(z*.26)))+Math.max(0,(z-15)/3);
                for (int y=0;y<h;y++) put(sl,x,-60+y,z,y==h-1?Blocks.GRASS_BLOCK:Blocks.STONE);
            }
        }
        for (int x=0;x<=5;x++) for (int z=6;z<=11;z++) {
            if (x==0 || x==5 || z==6 || z==11)
                for (int y=0;y<3;y++) put(sl,x,-60+y,z,(x==0 || x==5)&&(z==6||z==11)?Blocks.OAK_LOG:
                        y==1?Blocks.GLASS:Blocks.BIRCH_PLANKS);
            put(sl,x,-57+Math.min(x,5-x),z,Blocks.SPRUCE_PLANKS);
        }
        for (int[] loc:new int[][]{{3,20},{-7,14},{-3,-5},{10,-11},{16,23},{4,27},{-11,26},{-4,8}}) {
            int x=loc[0],z=loc[1];
            for (int i=0;i<=5;i++) put(sl,x,-60+i,z,Blocks.OAK_LOG);
            for (int u=-2;u<=2;u++) for (int v=-2;v<=2;v++) for (int h=3;h<=6;h++)
                if (u*u+v*v<=(h==6?2:6) && (h==6||u!=0||v!=0)) put(sl,x+u,-60+h,z+v,Blocks.OAK_LEAVES);
        }
        // Separate ridge with a notch. Only a few distant height samples should survive the exposure.
        for (int x=-38;x<=47;x++) for (int z:new int[]{-37,-36,48,49,50,51}) {
            int h=10+(int)(6*Math.cos(x*.23))+Math.max(0,16-Math.abs(x-18));
            for (int i=0;i<h;i++) put(sl,x,-60+i,z,i>=21?Blocks.SNOW_BLOCK:Blocks.STONE);
        }
        put(sl,3,-60,4,Blocks.CHEST);
        var box=(ChestBlockEntity)sl.getBlockEntity(new BlockPos(3,-60,4));
        box.setItem(0,new ItemStack(net.minecraft.world.item.Items.APPLE,3));
        var sheep=EntityType.SHEEP.create(sl);
        sheep.moveTo(2.5,-60,3.5,120,0);
        sheep.setNoAi(true);
        sl.addFreshEntity(sheep);
        p.getInventory().setItem(0,new ItemStack(ModItems.MEMORY_CAMERA.get()));
        p.getInventory().selected=0;
        System.out.println("LAND-STAGE ready");
    }

    private static void pack() {
        var m=Photos.current;
        ServerConfig.PHOTO_RADIUS.set(originalRadius);
        var p=m.server.overworld().players().get(0);
        var f=m.album.active.values().stream().filter(v->v.data.hasUUID("Origin") && m.origin.equals(v.data.getUUID("Origin"))).findFirst().orElseThrow();
        expect(f.terrain.size()==1 && !f.subjects.contains(p.getUUID()) && f.loaded.isEmpty() && f.before()==0 && f.after()==0,"Not an empty radius 0 photo");
        expect(f.data.getByteArray("Print").length==PhotoCatalog.BYTES*4,"No exposure");
        expect(f.data.getCompound("Rim").size()==8,"Missing a corner");
        expect(f.data.getCompound("Rim").getAllKeys().stream().allMatch(k->f.data.getCompound("Rim").getIntArray(k).length==128),"Neighbour data");
        int[] line=f.data.getIntArray("Skyline");
        profile=Arrays.hashCode(line);
        expect(Arrays.stream(line).max().orElseThrow()>25,"Missing distant ridge");
        expect(p.level().getEntitiesOfClass(net.minecraft.world.entity.animal.Sheep.class,p.getBoundingBox().inflate(10)).size()==1,"Original animal removed");
        f.data.putString("Title","留影 · 河岸以外");
        try {
            var path=m.album.export(f);
            id=PhotoPort.read(path).getUUID("Id");
            Files.copy(path,PhotoPort.folder().resolve(path.getFileName()));
            System.out.println("LAND-PACK "+path.getFileName()+" real=1 rim=8 profile="+profile);
        } catch (java.io.IOException err) { throw new IllegalStateException(err); }
        sent=true;
    }
    private static void enter() {
        var m=Photos.current;
        var p=m.server.overworld().players().get(0);
        var f=m.album.get(id);
        expect(f!=null && !f.data.hasUUID("Origin") && f.terrain.size()==1 && Arrays.hashCode(f.data.getIntArray("Skyline"))==profile,"No portable ridge");
        p.getInventory().setItem(0,PhotoCatalog.paper(f.card()));
        m.enter(p,f,null,false);
        expect(p.level()==m.studio() && m.inside(p)==f,"No entry");
        System.out.println("LAND-IMPORT id="+id+" real="+f.loaded.size()+" dx="+f.dx+" dz="+f.dz);
    }
}
