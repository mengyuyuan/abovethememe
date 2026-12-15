package com.abovethememe.photo;

import com.abovethememe.core.egg.*;
import com.abovethememe.network.EggAction;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static com.abovethememe.core.egg.EchoProbeGameTest.*;

final class EchoServerGameTest {
    private static int phase,age,session;
    private static Photo photo,animal;
    private static final BlockPos box=new BlockPos(34,100,37);
    private static void check(boolean yes,String msg) {
        if (!yes) throw new IllegalStateException("Echo "+phase+" "+msg);
    }
    private static void next(String msg) {
        System.out.println("ECHO-STEP "+phase+" "+msg);
        phase++;age=0;
    }
    private static void equip(ServerPlayer p,ItemStack stack) {
        p.setItemInHand(InteractionHand.MAIN_HAND,stack);
        p.containerMenu.broadcastChanges();
    }
    private static ItemStack take(ServerPlayer p,net.minecraft.world.item.Item item) {
        var bag=p.getInventory();
        for (int i=0;i<bag.getContainerSize();i++)
            if (bag.getItem(i).is(item)) return bag.removeItemNoUpdate(i);
        throw new IllegalStateException("No "+item);
    }
    static boolean tick(Photos m) {
        var list=m.server.getPlayerList();
        var a=list.getPlayerByName("ReaderA");
        var b=list.getPlayerByName("ReaderB");
        if (a==null || b==null || Math.min(a.tickCount,b.tickCount)<30) return false;
        check(++age<700,"timeout");
        var sl=m.server.overworld();
        switch (phase) {
            case 0 -> {
                for (var p:java.util.List.of(a,b)) {
                    p.getInventory().clearContent();
                    p.getInventory().selected=0;
                    p.setGameMode(GameType.SURVIVAL);
                }
                for (int x=32;x<48;x++) for (int z=32;z<48;z++)
                    sl.setBlock(new BlockPos(x,99,z),Blocks.BIRCH_PLANKS.defaultBlockState(),2);
                for (int x=34;x<=46;x++) for (int y=100;y<105;y++)
                    sl.setBlock(new BlockPos(x,y,45),Blocks.BLUE_WOOL.defaultBlockState(),2);
                a.connection.teleport(40.5,100,35.5,0,1);
                b.connection.teleport(40.5,100,39.5,0,7);
                a.getPersistentData().putInt("OobBefore",1);
                a.getPersistentData().putInt("OobAfter",0);
                b.getInventory().setItem(6,new ItemStack(Items.DIAMOND,3));
                next("ready");
            }
            case 1 -> {
                if (age<30) return false;
                equip(a,new ItemStack(ModItems.QUANTUM_EGG.get()));
                check(EggBond.place(a,a,a.getMainHandItem()),"first shell");
                EggBond.act(a,new EggAction(epoch(a),EggAction.TOGGLE_PRESET,0,""));
                check(EggBond.preset(a.getMainHandItem()) && EggBond.place(a,b,a.getMainHandItem()),"preset");
                session=epoch(a);
                check(sends(a) && !sends(b),"wrong preset direction");
                next("watch=B");
            }
            case 2 -> {
                if (!granted(a) || !granted(b) || delivered(a)<2) return false;
                check(serial(b)==0,"watcher sent video");
                equip(a,new ItemStack(ModItems.MEMORY_CAMERA.get()));
                next("UI granted A to B, reverse=0");
            }
            case 3 -> {
                if (age<10) return false;
                PhotoActions.begin(a,a.getMainHandItem(),false,null);
                next("shutter");
            }
            case 4 -> {
                photo=m.inside(b);
                if (photo==null) return false;
                check(photo.data.contains("Print") && !sends(b) && session==epoch(b) && granted(b),"broken link");
                for (int x=34;x<=46;x++) for (int y=100;y<105;y++)
                    sl.setBlock(new BlockPos(x,y,45),Blocks.RED_WOOL.defaultBlockState(),2);
                equip(a,take(a,ModItems.LIVING_PHOTO.get()));
                PhotoActions.open(a,a.getMainHandItem());
                next("B inside blue, print open A");
            }
            case 5 -> {
                if (!sends(b) || delivered(b)<2) return false;
                check(m.inside(b)==photo && granted(a) && granted(b),"lost grants");
                next("dual video acknowledged A="+delivered(a)+" B="+delivered(b));
            }
            case 6 -> {
                if (sends(b)) return false;
                check(session==epoch(a),"direction changed session");
                next("watch again");
            }
            case 7 -> {
                if (age<28) return false;
                b.connection.disconnect(net.minecraft.network.chat.Component.literal("QA reconnect"));
                next("disconnect");
            }
            case 8 -> {
                if (age<40) return false;
                check(m.inside(b)==photo && session!=epoch(b) && !sends(b) && !granted(a) && !granted(b)
                        && serial(a)==0 && serial(b)==0,"rejoin direction or permissions");
                check(b.getInventory().countItem(Items.DIAMOND)==3,"bag");
                PhotoActions.command(b,"exit");
                check(m.inside(b)==null && EggBond.wearing(b) && !sends(b),"exit");
                next("rejoin session renewed, UI off, B watch, diamonds=3");
            }
            case 9 -> {
                if (age<25) return false;
                b.connection.teleport(34.5,100,33.5,0,0);
                equip(a,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                EggBond.act(a,new EggAction(epoch(a),EggAction.SEVER,-1,""));
                check(!EggBond.wearing(b),"sever failed");
                equip(a,take(a,ModItems.QUANTUM_EGG.get()));
                check(EggBond.paired(a.getMainHandItem()) && EggBond.place(a,a,a.getMainHandItem()),"second bond");
                var sheep=EntityType.SHEEP.create(sl);
                sheep.moveTo(40.5,100,39.5,0,0);
                sheep.setNoAi(true);
                check(sl.addFreshEntity(sheep) && EggBond.place(a,sheep,a.getMainHandItem()),"sheep");
                a.connection.teleport(40.5,100,35.5,0,9);
                equip(a,new ItemStack(ModItems.MEMORY_CAMERA.get()));
                next("bond with sheep");
            }
            case 10 -> {
                if (age<25) return false;
                m.shoot(a,a.getMainHandItem(),false,null);
                var card=take(a,ModItems.LIVING_PHOTO.get());
                animal=m.album.get(PhotoCatalog.id(card));
                check(animal!=photo && animal.loaded.isEmpty() && !animal.list("Creatures").isEmpty(),"no animal");
                sl.setBlockAndUpdate(box,Blocks.CHEST.defaultBlockState());
                var chest=(ChestBlockEntity)sl.getBlockEntity(box);
                chest.setItem(0,card);
                chest.setChanged();
                equip(a,ItemStack.EMPTY);
                a.connection.teleport(40.5,100,35.5,73,10);
                next("sheep asleep");
            }
            case 11 -> {
                if (age<75) return false;
                check(animal.loaded.isEmpty() && Photos.printTrail(a,animal.id).pos().equals(box.above()),"wake/exit");
                m.enter(b,animal,null,false);
                next("paper found, room dormant");
            }
            case 12 -> {
                if (age<38) return false;
                check(m.inside(b)==animal && m.studio().getEntitiesOfClass(Sheep.class,b.getBoundingBox().inflate(16))
                        .stream().anyMatch(EggBond::wearing),"missing sheep or contract");
                m.enter(a,animal,null,false);
                next("both inside");
            }
            case 13 -> {
                if (age<68) return false;
                m.leave(a,animal);
                m.leave(b,animal);
                m.release(a,animal,new Vec3(42.5,100,40.5),false);
                next("release");
            }
            case 14 -> {
                if (age<35) return false;
                check(sl.getEntitiesOfClass(Sheep.class,new AABB(box).inflate(22)).stream().filter(EggBond::wearing).count()==1
                        && EggBond.wearing(a),"lost or duplicate shell");
                System.out.println("ECHO-PASS linked=true sheep=1");
                return true;
            }
        }
        return false;
    }
}
