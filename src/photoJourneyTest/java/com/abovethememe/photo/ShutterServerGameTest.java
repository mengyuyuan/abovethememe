package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

final class ShutterServerGameTest {
    private static int step,age;
    private static Mob pig,villager;

    private static void check(boolean ok,String message) {
        if (!ok) throw new IllegalStateException("LENS-FAIL "+step+"/"+age+" "+message);
    }
    private static void next(String message) {
        System.out.println("LENS-"+message+" age="+age);
        step++;
        age=0;
    }

    static boolean tick(Photos m) {
        var list=m.server.getPlayerList();
        var a=list.getPlayerByName("ReaderA");
        var b=list.getPlayerByName("ReaderB");
        if (a==null || b==null || Math.min(a.tickCount,b.tickCount)<30) return false;
        var sl=m.server.overworld();
        check(++age<=240,"timeout");
        switch (step) {
            case 0 -> {
                for (var p:java.util.List.of(a,b)) {
                    p.getInventory().clearContent();
                    p.getInventory().selected=0;
                    p.setGameMode(GameType.CREATIVE);
                }
                sl.setDayTime(1700);
                for (int x=32;x<=48;x++) for (int z=32;z<=48;z++)
                    sl.setBlock(new BlockPos(x,99,z),Blocks.BIRCH_PLANKS.defaultBlockState(),2);
                for (int x=35;x<=45;x++) for (int y=100;y<104;y++)
                    sl.setBlock(new BlockPos(x,y,45),Blocks.BLUE_WOOL.defaultBlockState(),2);
                for (int x=36;x<=38;x++) for (int y=100;y<103;y++)
                    sl.setBlock(new BlockPos(x,y,40),Blocks.BRICKS.defaultBlockState(),2);
                a.connection.teleport(40.5,100,35.5,0,9);
                b.connection.teleport(42,100,39,157,4);
                a.getPersistentData().putInt("OobBefore",0);
                a.getPersistentData().putInt("OobAfter",0);
                pig=EntityType.PIG.create(sl);
                villager=EntityType.VILLAGER.create(sl);
                pig.moveTo(40,100,40,165,0);
                villager.moveTo(41.85,100,41,168,0);
                for (var e:java.util.List.of(pig,villager)) {
                    e.setNoAi(true); e.setPersistenceRequired(); sl.addFreshEntity(e);
                }
                var camera=new ItemStack(ModItems.MEMORY_CAMERA.get());
                PhotoPort.edit(camera).putLong("QuietUntil",sl.getGameTime()+1000);
                a.getInventory().setItem(0,camera);
                next("JOIN");
            }
            case 1 -> {
                if (age<30) return false;
                PhotoActions.begin(a,a.getMainHandItem(),false,null);
                next("FLAT");
            }
            case 2 -> {
                var id=PhotoCatalog.id(a.getInventory().getItem(1));
                if (id==null || age<55) return false;
                var f=m.album.get(id);
                check(f.flat() && f.data.contains("Print") && m.inside(b)==null && !pig.isRemoved(),"flat");
                PhotoPort.edit(a.getMainHandItem()).remove("QuietUntil");
                next("AIM");
            }
            case 3 -> {
                if (!a.isUsingItem()) return false;
                next("FOCUS");
            }
            case 4 -> {
                if (age<20) return false;
                b.connection.teleport(37.5,100,41.5,210,3);
                next("HIDE");
            }
            case 5 -> {
                var id=PhotoCatalog.id(a.getInventory().getItem(2));
                if (id==null) return false;
                var f=m.album.get(id);
                check(!f.flat() && f.data.contains("Print") && f.subjects.contains(pig.getUUID()) &&
                        f.subjects.contains(villager.getUUID()) && f.subjects.size()==2 &&
                        m.inside(b)==null && pig.isRemoved() && villager.isRemoved(),"wrong pack "+f.subjects);
                next("CAPTURED");
            }
            case 6 -> {
                if (age<55) return false;
                next("PASS");
                return true;
            }
        }
        return false;
    }
}
