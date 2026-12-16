package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.phys.Vec3;

/** One recording, two visits. Check real client frames as well as server inventories. */
final class PistonTest {
    private static final BlockPos BASE=new BlockPos(6,-60,9),NEAR=BASE.east(),FAR=NEAR.east(),
            BOX=new BlockPos(10,-60,9),BUILD=new BlockPos(9,-60,8);
    private static final Vec3 EYE=new Vec3(8.5,-60,5.5);
    private static volatile int phase=-1;
    private static int previous,wait,extend,pull;
    private static Cow subject;
    private static Photo film;
    private static void check(boolean ok,String msg) {
        if (!ok) throw new AssertionError("PISTON-FAIL step="+phase+" "+msg);
    }

    static void tick(Minecraft mc,int tick) {
        if (tick>520 || phase>=10) {
            System.out.println(phase==10?"PISTON-PASS":"PISTON-FAIL stopped in "+phase);
            mc.stop();
            return;
        }
        int step=phase;
        if (step!=previous) { previous=step;wait=0; }
        if (++wait==20 && step>=4 && step!=8) {
            try {
                var clock=Viewer.clock();
                check(clock.getBoolean("Inside"),"missing studio clock");
                if (step==4 || step==5) {
                    int t=(step==4?extend:pull)+1;
                    check(clock.getInt("Time")==t,"clock cursor");
                    int[] parts={0,0};
                    PistonDisplay.sample(clock,t,(state,corner)->{
                        if (state.is(Blocks.PISTON_HEAD)) parts[0]++;
                        if (state.is(Blocks.GOLD_BLOCK) &&
                                corner.distanceToSqr(Vec3.atLowerCornerOf(film.toWorld(NEAR)).add(.5,0,0))<.001) parts[1]++;
                    });
                    check(parts[0]==1 && parts[1]==1,"missing halfway head or gold "+clock.getList(PhotoPistons.KEY,10));
                    check(mc.level.getBlockState(film.toWorld(NEAR)).isAir() &&
                            mc.level.getBlockState(film.toWorld(FAR)).isAir(),"live moving cells");
                }
                if (step==7 || step==9) check(mc.level.getBlockState(film.toWorld(BUILD))
                        .is(step==7?Blocks.DIAMOND_BLOCK:Blocks.AIR),"client retained previous build");
                Screenshot.grab(mc.gameDirectory,"piston-"+step+".png",mc.getMainRenderTarget(),msg->{});
            } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        }
        if (wait<28) return;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            if (phase!=step) return;
            try {
                advance(server.getPlayerList().getPlayers().get(0));
                System.out.println("PISTON-STEP "+phase+(film==null?"":" time="+film.time+" end="+film.end));
                phase++;
            } catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }

    private static int stamp(String kind) {
        return film.cues.entrySet().stream().filter(e->e.getValue().stream().anyMatch(r->
                kind.equals(r.getString("Cue")) && "minecraft:gold_block".equals(r.getCompound("Moved").getString("Name"))))
                .findFirst().orElseThrow(()->new AssertionError("Missing "+kind)).getKey();
    }

    private static void advance(ServerPlayer p) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        var room=m.studio();
        switch (phase) {
            case -1 -> {
                sl.setDayTime(1000);
                for (int x=0;x<16;x++) for (int z=0;z<16;z++)
                    sl.setBlock(new BlockPos(x,-61,z),Blocks.GRASS_BLOCK.defaultBlockState(),2);
                p.connection.teleport(EYE.x,EYE.y,EYE.z,0,13);
                sl.setBlockAndUpdate(BASE,Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING,Direction.EAST));
                sl.setBlockAndUpdate(NEAR,Blocks.GOLD_BLOCK.defaultBlockState());
                sl.setBlockAndUpdate(BOX,Blocks.CHEST.defaultBlockState());
                ((ChestBlockEntity)sl.getBlockEntity(BOX)).setItem(0,new ItemStack(Items.DIAMOND,3));
                subject=EntityType.COW.create(sl);
                subject.moveTo(8.5,-60,12,170,0);
                subject.setNoAi(true);
                sl.addFreshEntity(subject);
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",1);
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            }
            case 0 -> PhotoActions.begin(p,p.getMainHandItem(),false,null);
            case 1 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(subject.getUUID())).findFirst().orElseThrow();
                film.data.putString("Title","会复原的房间");
                sl.setBlockAndUpdate(BASE.above(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            }
            case 2 -> {
                check(sl.getBlockState(FAR).is(Blocks.GOLD_BLOCK),"no extension");
                sl.setBlockAndUpdate(BASE.above(),Blocks.AIR.defaultBlockState());
            }
            case 3 -> {
                check(sl.getBlockState(NEAR).is(Blocks.GOLD_BLOCK),"no retraction");
                extend=stamp("Extend");
                pull=stamp("Retract");
                m.seek(film,extend+1);
                m.enter(p,film,EYE,false);
            }
            case 4 -> m.seek(film,pull+1);
            case 5 -> m.seek(film,pull+6);
            case 6 -> {
                check(m.inside(p)==film && room.getBlockState(film.toWorld(NEAR)).is(Blocks.GOLD_BLOCK),"missing gold");
                var chest=(ChestBlockEntity)room.getBlockEntity(film.toWorld(BOX));
                var loot=chest.removeItem(0,3);
                check(loot.getCount()==3 && p.getInventory().add(loot),"loot");
                room.setBlockAndUpdate(film.toWorld(BUILD),Blocks.DIAMOND_BLOCK.defaultBlockState());
                room.setBlockAndUpdate(film.toWorld(NEAR),Blocks.AIR.defaultBlockState());
                m.seek(film,0);
            }
            case 7 -> {
                check(room.getBlockState(film.toWorld(NEAR)).isAir() &&
                        ((ChestBlockEntity)room.getBlockEntity(film.toWorld(BOX))).isEmpty(),"seek reset the visit");
                m.leave(p,film);
            }
            case 8 -> {
                check(p.level()==sl && film.loaded.isEmpty(),"exit");
                m.seek(film,extend+5);
                m.enter(p,film,EYE,false);
            }
            case 9 -> {
                check(m.inside(p)==film && film.time==extend+5,"outside selection");
                check(room.getBlockState(film.toWorld(FAR)).is(Blocks.GOLD_BLOCK) &&
                        room.getBlockState(film.toWorld(BUILD)).isAir(),"world not restored");
                check(((ChestBlockEntity)room.getBlockEntity(film.toWorld(BOX))).getItem(0).getCount()==3 &&
                        ((ChestBlockEntity)sl.getBlockEntity(BOX)).getItem(0).getCount()==3 &&
                        p.getInventory().countItem(Items.DIAMOND)==3,"inventory, original or copy");
                m.leave(p,film);
                var file=m.album.export(film);
                var copy=new Photo(PhotoPort.read(file),44);
                check(copy.markers.containsKey(extend) && copy.markers.containsKey(pull) &&
                        "会复原的房间".equals(copy.data.getString("Title")),"portable marks or name");
                System.out.println("PISTON-EXPORT "+file+" bytes="+java.nio.file.Files.size(file));
            }
        }
    }
}
