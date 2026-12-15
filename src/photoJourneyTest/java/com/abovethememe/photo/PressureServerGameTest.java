package com.abovethememe.photo;

import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.core.aimu.AimuTattoo;
import com.abovethememe.core.bitter.BitterPotatoManager;
import com.abovethememe.entity.DayunTruckEntity;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/** Two real clients. Keep both clocks running for their entire 600 and 240 ticks. */
final class PressureServerGameTest {
    private static final String NEXT="abovethememe:aimu_next";
    private static int step,age;
    private static float frozen;
    private static DayunTruckEntity truck;

    private static void check(boolean ok,String message) {
        if (!ok) throw new IllegalStateException("PRESS-FAIL "+step+"/"+age+" "+message);
    }
    private static void next(String message) {
        System.out.println("PRESS-"+message+" age="+age);
        step++;
        age=0;
    }

    static boolean tick(Photos m) {
        var list=m.server.getPlayerList();
        var a=list.getPlayerByName("ReaderA");
        var b=list.getPlayerByName("ReaderB");
        if (a==null || b==null || Math.min(a.tickCount,b.tickCount)<30) return false;
        var sl=m.server.overworld();
        long now=sl.getGameTime();
        var data=b.getPersistentData();
        var grief=BitterMelancholyCapabilityProvider.get(b).orElseThrow();
        check(++age<720,"timeout");
        switch (step) {
            case 0 -> {
                for (var p:java.util.List.of(a,b)) {
                    p.getInventory().clearContent();
                    p.setGameMode(GameType.SURVIVAL);
                }
                sl.setDayTime(1000);
                for (int x=32;x<=60;x++) for (int z=32;z<=52;z++)
                    sl.setBlock(new BlockPos(x,99,z),Blocks.BIRCH_PLANKS.defaultBlockState(),2);
                for (int x=36;x<=45;x++) for (int y=100;y<105;y++)
                    sl.setBlock(new BlockPos(x,y,47),Blocks.BLUE_WOOL.defaultBlockState(),2);
                a.connection.teleport(40.5,100,35.5,0,10);
                b.connection.teleport(40.5,100,39.5,180,7);
                next("JOIN");
            }
            case 1 -> {
                if (age<24) return false;
                Finger.attach(a,true);
                check(AimuTattoo.wear(a,b,new ItemStack(ModItems.AIMU_TATTOO.get())),"patch");
                check(BitterPotatoManager.afflictEntity(sl,b,70),"grief");
                next("MARK");
            }
            case 2 -> {
                if (data.getLong(NEXT)>now+450) next("INVITE");
            }
            case 3 -> {
                if (age<20) return false;
                Finger.touch(a,b.getId());
                frozen=grief.getProgress();
                check(Finger.remaining(b,3)==600 && Finger.remaining(b,4)==600,"pressure");
                data.putLong(NEXT,now-1);
                check(!AimuTattoo.invite(b,a),"active during silence");
                next("QUIET "+frozen);
            }
            case 4 -> {
                if (age<600) check(grief.getProgress()==frozen,"progress leaked");
                check(AimuTattoo.marked(b) && data.getLong(NEXT)<now,"missing patch or stray invite");
                if (age==560) a.connection.teleport(55.5,100,35.5,75,5);
                if (age<630) return false;
                check(!Finger.quiet(b,3) && grief.getProgress()>frozen,"no recovery");
                a.connection.teleport(40.5,100,35.5,0,10);
                next("RESUME "+grief.getProgress());
            }
            case 5 -> {
                if (data.getLong(NEXT)>now+450) next("FRESH-INVITE");
            }
            case 6 -> {
                if (age<43) return false;
                AimuTattoo.replace(b,ItemStack.EMPTY);
                b.setGameMode(GameType.CREATIVE);
                a.connection.teleport(45,100,40.5,90,3);
                b.connection.teleport(40.5,100,41.5,180,3);
                next("ROAD");
            }
            case 7 -> {
                if (age<20) return false;
                truck=ModEntities.DAYUN_TRUCK.get().create(sl);
                truck.moveTo(40.5,100,36.5,0,0);
                truck.setOnGround(true);
                truck.beginAmbush(b,0);
                sl.addFreshEntity(truck);
                next("AMBUSH");
            }
            case 8 -> {
                if (truck.getDayunState()!=DayunTruckEntity.STATE_TRUCK_CHARGE || truck.getStateTicks()!=1) return false;
                Finger.touch(a,truck.getId());
                check(Finger.remaining(truck,5)==240,"moving truck");
                next("COAST "+truck.getZ());
            }
            case 9 -> {
                check(!truck.isRemoved() && truck.getZ()<47,"wall");
                if (age<240) check(truck.getStateTicks()==1,"engine advancing");
                if (age==32) {
                    check(b.isCreative() && b.getZ()>41.75 && !Flat2dCapabilityProvider.get(b).orElseThrow().is2d(),
                            "creative push z="+b.getZ());
                    System.out.println("PRESS-PUSH "+b.getZ()+" truck="+truck.getZ());
                    // Leave the lane, but stay within audible range of the engine.
                    b.connection.teleport(50.5,100,41.5,67,5);
                }
                if (age<240) return false;
                check(truck.getStateTicks()>1,"engine failed to restart");
                next("POWER");
            }
            case 10 -> {
                if (age<4) return false;
                truck.discard();
                next("PASS");
            }
            case 11 -> { return age>12; }
        }
        return false;
    }
}
