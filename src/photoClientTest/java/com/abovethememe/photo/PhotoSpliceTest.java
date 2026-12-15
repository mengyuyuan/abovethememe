package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.util.Map;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The camera fixture supplies a quiet print. Click the actual two endpoints and keep the same reader open. */
final class PhotoSpliceTest {
    private static volatile int phase;
    private static int prev,age;
    private static Photo source,strip;
    private static PhotoScreen reader;
    private static void check(boolean ok,String why) {
        if (!ok) throw new AssertionError("Cut "+phase+" "+why);
    }
    private static void next(String what) {
        System.out.println("CUT-STEP "+phase+" "+what);
        phase++;
    }
    private static Object read(Object obj,String field) throws Exception {
        var f=(obj==null?Viewer.class:obj.getClass()).getDeclaredField(field);
        f.setAccessible(true);
        return f.get(obj);
    }
    static void tick(Minecraft mc,int ticks) {
        if (ticks>500 || phase>=8) {
            if (phase!=8) System.out.println("CUT-FAIL "+phase);
            mc.stop();
            return;
        }
        if (prev!=phase) { prev=phase;age=0; }
        int t=++age,step=phase;
        try {
            if (step>=1 && step<=5 && t==15) {
                if (step==1) reader=(PhotoScreen)mc.screen;
                check(reader!=null && mc.screen==reader,"screen replaced");
                int x=reader.width/2,y=reader.height/2;
                var card=(CompoundTag)read(reader,"card");
                if (step==1) {
                    check(reader.mouseClicked(x-59,y+38,0),"scrub from");
                    check(reader.mouseClicked(x+12,y+92,0),"mark");
                    check(reader.mouseClicked(x+59,y+38,0),"scrub to");
                } else if (step==2) {
                    check((int)read(reader,"startMark")==-80 && (int)read(reader,"time")==40,"endpoints");
                    shot(mc,step);
                    check(reader.mouseClicked(x+86,y+92,0),"splice");
                } else {
                    check(card.getList("Cuts",10).size()==(step==4?0:1),"edition");
                    check(read(reader,"startMark")==null,"mark");
                    check((boolean)read(reader,"gap")== (step!=4),"gap");
                    shot(mc,step);
                    if (step==5) reader.onClose();
                }
            }
            if (step>=6 && t==33) {
                var wall=((Map<?,?>)read(null,"walls")).get(source.id);
                check(wall!=null && ((CompoundTag)read(wall,"optics")).getBoolean("Gap")== (step==6),"display frame");
                check(Viewer.wallFigures()==(step==6?0:1),"actors");
                shot(mc,step);
            }
        } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        if (t<(step>=6?42:23)) return;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            if (step!=phase) return;
            try { run(server.getPlayerList().getPlayers().get(0)); }
            catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }
    private static void shot(Minecraft mc,int n) {
        Screenshot.grab(mc.gameDirectory,"splice-view-"+n+".png",mc.getMainRenderTarget(),s->{});
        System.out.println("CUT-CLIENT "+n);
    }
    private static void run(ServerPlayer p) {
        var m=Photos.current;
        var sl=m.server.overworld();
        switch (phase) {
            case 0 -> {
                p.getInventory().clearContent();
                source=PhotoWalkTest.print(m,Blocks.BIRCH_PLANKS);
                var data=source.data;
                data.putInt("Before",160);
                data.putInt("After",80);
                source.end=80;
                new PhotoLens(new Vec3(8.5,-58.38,8.5),0,8,.7,16./9).save(data);
                byte[] cover=new byte[PhotoCatalog.BYTES];
                for (int i=0;i<cover.length;i+=2) { cover[i]=0x23;cover[i+1]=(byte)0x57; }
                data.putByteArray("Cover",cover);
                var row=FrameHistory.describe(p,p.getUUID(),p.getGameProfile().getName());
                row.putDouble("X",8.5);row.putDouble("Y",-60);row.putDouble("Z",12.5);
                row.putFloat("Yaw",180);row.putFloat("Body",180);
                row.putString("Hand","minecraft:apple");
                source.append(true,0,row);
                var base=new BlockPos(8,-59,8);
                sl.setBlockAndUpdate(base,Blocks.SPRUCE_PLANKS.defaultBlockState());
                PhotoWalkTest.mount(sl,source,base);
                p.connection.teleport(8.5,-60,5.5,0,3);
                p.setItemInHand(InteractionHand.MAIN_HAND,PhotoCatalog.paper(source.card()));
                p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                PhotoActions.card(p,source);
                PhotoActions.open(p,p.getMainHandItem());
                next("reader");
            }
            case 1 -> next("marked");
            case 2 -> {
                var cut=source.list("Cuts").getCompound(0);
                check(cut.getInt("In")==-80 && cut.getInt("Out")==40,"wrong cut");
                for (var stack:p.getInventory().items) if (PhotoPort.tag(stack).hasUUID("OobWindowId"))
                    strip=m.album.get(PhotoPort.tag(stack).getUUID("OobWindowId"));
                check(strip!=null && strip.end==120 && strip.frames.containsKey(80),"new reel");
                next("six seconds");
            }
            case 3 -> { m.reset(source);next("another reader reset"); }
            case 4 -> {
                // Simulate a second viewer moving the shared clock after the cutter pressed the button.
                m.seek(source,70);
                var message=new CompoundTag();
                message.putUUID("Id",source.id);
                message.putInt("Start",20);
                message.putInt("Time",-40);
                PhotoActions.request(p,"splice",message);
                var cut=source.list("Cuts").getCompound(0);
                check(cut.getInt("In")==-40 && cut.getInt("Out")==20 && source.time==70,"server cursor stole endpoint");
                m.seek(source,0);
                m.sync(p,source);
                next("reverse cut at remote cursor");
            }
            case 5 -> next("look at frame");
            case 6 -> { m.reset(source);next("restore"); }
            case 7 -> {
                check(strip.end==120 && strip.frames.containsKey(80) && source.loaded.isEmpty(),"damaged strip or woke room");
                next("CUT-PASS 120 ticks independent, frame restored");
            }
        }
    }
}
