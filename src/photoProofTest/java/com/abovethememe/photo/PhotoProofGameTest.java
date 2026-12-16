package com.abovethememe.photo;

import com.abovethememe.registry.*;
import com.abovethememe.core.egg.EggBond;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;
import java.nio.file.*;

/** This fixture creates two isolated stores and returns to the first through the normal world loader. */
@Mod.EventBusSubscriber(modid="abovethememe",value=Dist.CLIENT)
public final class PhotoProofGameTest {
    private static final String saveA="ArchiveA-"+System.currentTimeMillis();
    private static final BlockPos chest=new BlockPos(8,-60,6);
    private static volatile BlockPos replica;
    private static int previousEnd;
    private static final BlockPos floor=new BlockPos(11,-61,9);
    private static int round,age,timeout,step;
    private static boolean starting,transition,confirmed;
    private static volatile boolean done;
    private static volatile UUID nativeId,first,second;
    private static volatile String failed;
    private static void check(boolean value,String why) {
        if (!value) throw new IllegalStateException(why);
    }
    private static void server(Minecraft mc,Runnable work) {
        mc.getSingleplayerServer().execute(()->{
            try { work.run(); }
            catch (Throwable t) { t.printStackTrace(); failed=t.toString(); }
        });
    }
    static void fresh(Minecraft mc,String name) {
        var settings=new LevelSettings(name,GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name,settings,new WorldOptions(4,false,false),
                r -> r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).createWorldDimensions());
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        var mc=Minecraft.getInstance();
        if (event.phase!=TickEvent.Phase.END || mc.getOverlay()!=null) return;
        if (Boolean.getBoolean("oob.naturalVisit")) { NaturalVisitGameTest.tick(mc); return; }
        if (System.getenv("OOB_QA_ALBUM")!=null) { AlbumVisitorGameTest.tick(mc); return; }
        if (failed!=null || ++timeout>1700) {
            System.out.println("EXCHANGE-FAILED round="+round+" step="+step+" "+failed);
            mc.stop();
            return;
        }
        try {
            if (done) {
                done=false;
                if (round==2) {
                    System.out.println("EXCHANGE-PASS A-B-A");
                    mc.stop();
                    return;
                }
                round++;
                step=age=0;
                transition=true;
                mc.level.disconnect();
                mc.clearLevel(new TitleScreen());
                return;
            }
            if (timeout%300==0) System.out.println("EXCHANGE-STATE round="+round+" step="+step+" age="+age+" screen="+mc.screen);
            if (transition) {
                if (mc.getSingleplayerServer()!=null || !(mc.screen instanceof TitleScreen) || ++age<20) return;
                age=0;
                starting=false;
                transition=false;
            }
            if (!starting) {
                if (mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
                if (!(mc.screen instanceof TitleScreen)) return;
                starting=true;
                mc.options.pauseOnLostFocus=false;
                if (round==2) mc.createWorldOpenFlows().loadLevel(mc.screen,saveA);
                else fresh(mc,round==0?saveA:saveA+"-B");
                return;
            }
            // Modded dimensions trigger the vanilla experimental-world prompt when reopening our own fresh fixture.
            if (round==2 && mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen prompt) {
                for (var child:prompt.children()) if (child instanceof net.minecraft.client.gui.components.Button button && button.active) {
                    System.out.println("EXCHANGE-REOPEN "+prompt.getTitle().getString()+" / "+button.getMessage().getString());
                    button.onPress();
                    break;
                }
                return;
            }
            if (round==2 && !confirmed && mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen prompt) {
                for (var child:prompt.children()) if (child instanceof net.minecraft.client.gui.components.Button button &&
                        button.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents label &&
                        label.getKey().equals("selectWorld.backupJoinConfirmButton")) {
                    confirmed=true;
                    System.out.println("EXCHANGE-REOPEN "+label.getKey());
                    button.onPress();
                    break;
                }
                return;
            }
            if (mc.level==null || mc.player==null || mc.getSingleplayerServer()==null ||
                    mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen) return;
            int t=++age;
            if (round==0 && step==0) {
                if (t==25) server(mc,PhotoProofGameTest::stage);
                if (t>=27 && t<=47) server(mc,()->walk(t));
                if (t==55 || t==68 || t==86 || t==100 || t==108) server(mc,()->exchange(t));
                if (t==134) server(mc,()->{
                    var p=Photos.current.server.getPlayerList().getPlayers().get(0);
                    PhotoActions.begin(p,p.getMainHandItem(),false,null);
                });
                if (t==176) server(mc,PhotoProofGameTest::export);
                if (t>=190 && second!=null && PhotoCatalog.cards.containsKey(second)) { step=1; age=0; }
                return;
            }
            if (step==0) {
                if (t>40 && PhotoCatalog.cards.containsKey(first) && PhotoCatalog.cards.containsKey(second)) {
                    step=1;
                    age=0;
                }
                return;
            }
            if (step==1) {
                if (t==2) {
                    var screen=new CreativeModeInventoryScreen(mc.player,mc.level.enabledFeatures(),true);
                    mc.setScreen(screen);
                    var select=CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab",CreativeModeTab.class);
                    select.setAccessible(true);
                    select.invoke(screen,ModCreativeTabs.PHOTOS.get());
                }
                if (t==16) Screenshot.grab(mc.gameDirectory,"album-"+round+".png",mc.getMainRenderTarget(),c->{});
                if (t==22) {
                    var screen=(CreativeModeInventoryScreen)mc.screen;
                    var slots=screen.getMenu().slots.subList(0,45);
                    var chosen=slots.stream().map(s -> s.getItem()).filter(i -> first.equals(PhotoCatalog.id(i))).findFirst().orElseThrow().copy();
                    check(slots.stream().anyMatch(s -> second.equals(PhotoCatalog.id(s.getItem()))),"Missing second print in actual creative slots");
                    System.out.println("EXCHANGE-TAB round="+round+" items="+PhotoCatalog.cards.size());
                    mc.setScreen(null);
                    mc.player.getInventory().selected=0;
                    mc.player.getInventory().setItem(0,chosen);
                    mc.gameMode.handleCreativeModeItemAdd(chosen,36);
                }
                if (t==39) {
                    var packet=new CompoundTag();
                    packet.putUUID("Id",first);
                    Viewer.send("enter",packet);
                    step=2;
                    age=0;
                }
                return;
            }
            if (step==2) {
                if (mc.level.dimension()!=Photos.STUDIO) { age=0; return; }
                if (t==8) server(mc,()->{
                    var m=Photos.current;
                    var f=m.album.get(first);
                    var at=f.frames.entrySet().stream().filter(e->e.getValue().stream().anyMatch(row -> row.contains("Lid")))
                            .findFirst().orElseThrow().getKey();
                    replica=f.toWorld(chest);
                    m.seek(f,at);
                });
                if (t==25) {
                    if (round==1) check(mc.level.isEmptyBlock(replica),"Moved chest returned after world switch");
                    else check(replica!=null && mc.level.getBlockEntity(replica) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity box &&
                            box.getOpenNess(1)>.5f,"Client did not animate the recorded chest");
                    check(mc.screen==null,"Playback opened the visitor inventory");
                    System.out.println("EXCHANGE-LID round="+round+" animated="+(round!=1)+" menu=false");
                    server(mc,()->witness(true));
                }
                if (t==34) server(mc,PhotoProofGameTest::walkAway);
                if (t==48) {
                    Screenshot.grab(mc.gameDirectory,"turn-"+round+".png",mc.getMainRenderTarget(),c->{});
                    server(mc,()->witness(false));
                }
                if (t==66) {
                    check(mc.screen==null && Math.abs(mc.player.getYRot()-11)<1,"Projection took control of the camera");
                    Screenshot.grab(mc.gameDirectory,"loot-"+round+".png",mc.getMainRenderTarget(),c->{});
                    server(mc,()->Photos.current.seek(Photos.current.album.get(first),0));
                }
                if (t==79) {
                    Screenshot.grab(mc.gameDirectory,"world-"+round+".png",mc.getMainRenderTarget(),c->{});
                    server(mc,PhotoProofGameTest::visit);
                }
                if (t==88 && round==1) mc.player.connection.sendCommand("oobphoto reset");
                if (t==110) server(mc,PhotoProofGameTest::verify);
                if (t==119 && round==1) server(mc,()->{
                    var p=Photos.current.server.getPlayerList().getPlayers().get(0);
                    check(!p.getPersistentData().getBoolean(Photos.LOST) && !p.getPersistentData().contains("OobLostAt"),
                            "Stale lost state survived a newer reset");
                    System.out.println("WITNESS-LATE restored=true");
                });
                if (t==121) {
                    step=3;
                    age=0;
                    mc.player.connection.sendCommand("oobphoto exit");
                }
                return;
            }
            if (step==3 && t>42 && mc.level.dimension()==Level.OVERWORLD) {
                step=4;
                server(mc,()->{
                var m=Photos.current;
                var p=m.server.getPlayerList().getPlayers().get(0);
                var nativePhoto=m.album.get(nativeId);
                if (round==1) previousEnd=nativePhoto.end;
                if (round==2) {
                    check(nativePhoto.end>previousEnd,"Development did not resume on returning to A");
                    System.out.println("EXCHANGE-RESUMED "+previousEnd+" -> "+nativePhoto.end);
                }
                var snapshot=m.album.get(first);
                check(snapshot.loaded.isEmpty() && snapshot.terrain.get(snapshot.key(floor)).contains("Now"),"Last exit missed its checkpoint");
                if (round==0) check(snapshot.list("Live").stream().noneMatch(row->row.toString().contains("chest_minecart")),"Stale cart on exit");
                var copy=m.album.get(second);
                int diamonds=p.getInventory().countItem(Items.DIAMOND);
                check(diamonds==(round==1?0:4),"Unexpected personal inventory "+diamonds);
                check(copy.edited.isEmpty() && copy.loaded.isEmpty(),"The sibling print was changed");
                if (round!=1) {
                    var original=m.server.overworld().getEntitiesOfClass(MinecartChest.class,new net.minecraft.world.phys.AABB(6,-62,6,15,-56,15));
                    check(((net.minecraft.world.Container)m.server.overworld().getBlockEntity(chest)).getItem(0).is(Items.DIAMOND),
                            "Original chest was touched");
                    check(original.size()==1 && original.get(0).getItem(0).getCount()==3,"Source cart was touched");
                }
                System.out.println("EXCHANGE-OUTSIDE round="+round+" diamonds="+diamonds+" sibling=unchanged");
                done=true;
                });
            }
        } catch (Throwable e) { e.printStackTrace(); failed=e.toString(); }
    }

    private static final BlockPos bridge=new BlockPos(11,-61,5);
    private static volatile int lookTick,takeTick;
    private static void walk(int tick) {
        var m=Photos.current;
        var p=m.server.getPlayerList().getPlayers().get(0);
        float yaw=tick<37?90:tick<43?-90:45;
        p.connection.teleport(13.5-(tick-27)*.2,-60,5.5,yaw,0);
        p.setYHeadRot(yaw);
    }
    private static void exchange(int tick) {
        var m=Photos.current;
        var p=m.server.getPlayerList().getPlayers().get(0);
        var box=(net.minecraft.world.level.block.entity.ChestBlockEntity)m.server.overworld().getBlockEntity(chest);
        if (tick==55) p.openMenu(box);
        if (tick==68) p.getInventory().setItem(7,box.removeItem(0,1));
        if (tick==86) box.setItem(0,p.getInventory().removeItemNoUpdate(7));
        if (tick==100) p.closeContainer();
        if (tick==108) {
            // Shoot from the side so the witness is not between the lens and the chest.
            if ("1".equals(System.getenv("OOB_QA_VIEW"))) p.connection.teleport(5.5,-60,6.5,-90,12);
            else p.connection.teleport(10.5,-60,4.5,0,0);
        }
    }
    private static int find(Photo f,java.util.function.Predicate<CompoundTag> test) {
        return f.frames.entrySet().stream().filter(e->e.getValue().stream().anyMatch(test))
                .findFirst().orElseThrow().getKey();
    }
    private static void witness(boolean turn) {
        var m=Photos.current;
        var p=m.server.getPlayerList().getPlayers().get(0);
        var f=m.inside(p);
        var sl=m.studio();
        if (round==0 && turn) {
            var source=f.toWorld(chest);
            var box=(net.minecraft.world.level.block.entity.ChestBlockEntity)sl.getBlockEntity(source);
            var contents=box.removeItemNoUpdate(0);
            check(contents.is(Items.DIAMOND) && p.getInventory().add(contents),"Missing historical diamond");
            sl.setBlockAndUpdate(source,Blocks.AIR.defaultBlockState());
            sl.setBlockAndUpdate(source.west(2),Blocks.CHEST.defaultBlockState());
            sl.setBlockAndUpdate(f.toWorld(bridge),Blocks.AIR.defaultBlockState());
        }
        m.seek(f,turn?lookTick:takeTick);
        if (round<2) check(sl.isEmptyBlock(f.toWorld(bridge)) && sl.isEmptyBlock(f.toWorld(chest)) &&
                sl.getBlockState(f.toWorld(chest.west(2))).is(Blocks.CHEST),"Rewind altered the moved chest or missing bridge");
        var poses=FrameHistory.poses(f);
        var row=poses.getCompound(0);
        if (turn) {
            check(!f.playing && row.getFloat("Yaw")==-90 && Math.abs(row.getDouble("X")-f.dx-11.5)<.51,
                    "Recorded turn depended on present bridge or viewer");
            // Stand inside the projected body. The real visitor must still be able to walk away.
            p.connection.teleport(row.getDouble("X"),-60,row.getDouble("Z"),-30,20);
        } else {
            check("minecraft:diamond".equals(row.getString("Exchange")) && row.getBoolean("Taking") &&
                    row.getLong("ExchangeAt")==f.toWorld(chest).asLong() && row.getInt("Reach")>=4,"Wrong transfer pose");
            // On the second visit to A the cart's three diamonds are also in the bag.
            int expected=round==0?1:round==1?0:4;
            check(p.getInventory().countItem(Items.DIAMOND)==expected,"Playback moved real loot");
            p.connection.teleport(f.dx+9.5,-60,f.dz+2.5,11,14);
        }
        System.out.println("WITNESS round="+round+" t="+f.time+" turn="+turn+" yaw="+row.getFloat("Yaw")+
                " exchange="+row.getString("Exchange")+" edited="+(round<2)+" held="+p.getInventory().countItem(Items.DIAMOND));
    }
    private static void walkAway() {
        var m=Photos.current;
        var p=m.server.getPlayerList().getPlayers().get(0);
        var f=m.inside(p);
        var row=FrameHistory.poses(f).getCompound(0);
        check(f.time==lookTick && row.getFloat("Yaw")==-90 && !f.playing,"Paused turn advanced");
        p.connection.teleport(f.dx+11.5,-60,f.dz+2.5,0,18);
    }

    private static void stage() {
        var m=Photos.current;
        var p=m.server.getPlayerList().getPlayers().get(0);
        var sl=m.server.overworld();
        p.connection.teleport(10.5,-60,4.5,0,0);
        var sheep=EntityType.SHEEP.create(sl);
        sheep.moveTo(9.5,-60,8.5,180,0);
        sheep.setNoAi(true);
        sl.addFreshEntity(sheep);
        var cart=new MinecartChest(sl,12.5,-60,9.5);
        cart.setItem(0,new ItemStack(Items.DIAMOND,3));
        sl.addFreshEntity(cart);
        sl.setBlockAndUpdate(floor,Blocks.WAXED_COPPER_BLOCK.defaultBlockState());
        check(EggBond.place(p,p,new ItemStack(ModItems.QUANTUM_EGG.get())),"Owner egg");
        check(EggBond.place(p,sheep,new ItemStack(ModItems.QUANTUM_EGG.get())),"Sheep egg");
        p.getInventory().selected=0;
        p.getInventory().setItem(0,new ItemStack(ModItems.MEMORY_CAMERA.get()));
        PhotoPort.edit(p.getMainHandItem()).putBoolean("OobPhotoSeal",true);
        sl.setBlockAndUpdate(chest,Blocks.CHEST.defaultBlockState());
        var box=(net.minecraft.world.level.block.entity.ChestBlockEntity)sl.getBlockEntity(chest);
        box.setItem(0,new ItemStack(Items.DIAMOND));
        for (int x=9;x<=13;x++) sl.setBlockAndUpdate(new BlockPos(x,-61,5),Blocks.OAK_PLANKS.defaultBlockState());
        System.out.println("EXCHANGE-SCENE ready");
    }
    private static void export() {
        try {
            var m=Photos.current;
            var p=m.server.getPlayerList().getPlayers().get(0);
            var f=m.album.active.values().stream().filter(s -> s.data.hasUUID("Origin") &&
                    s.data.getUUID("Origin").equals(m.origin) && !s.flat()).findFirst().orElseThrow();
            nativeId=f.id;
            check(f.data.contains("Print") && !f.frames.isEmpty(),"Recording is empty");
            long key=f.key(floor);
            check(f.terrain.containsKey(key),"Cart column is missing");
            Scene.load(f,m.studio(),key);
            check(f.residents.values().stream().anyMatch(e -> e instanceof Sheep s && EggBond.wearing(s)),"Captured egg lost its host");
            Scene.retire(f,m.studio(),Set.of());
            Scene.load(f,m.studio(),key);
            check(f.residents.values().stream().anyMatch(e -> e instanceof Sheep s && EggBond.wearing(s)),"Reloaded sheep lost its egg");
            Scene.retire(f,m.studio(),Set.of());
            check(f.frames.values().stream().flatMap(Collection::stream).anyMatch(row->row.contains("Lid")),"No opening recorded");
            lookTick=find(f,r->r.getFloat("Yaw")==-90 && Math.abs(r.getDouble("X")-11.5)<.51);
            takeTick=find(f,r->r.getBoolean("Taking") && "minecraft:diamond".equals(r.getString("Exchange")) && r.getInt("Reach")>=4);
            int putTick=find(f,r->!r.getBoolean("Taking") && "minecraft:diamond".equals(r.getString("Exchange")));
            check(lookTick<takeTick && takeTick<putTick,"Action order changed");
            System.out.println("WITNESS-SOURCE turn="+lookTick+" take="+takeTick+" put="+putTick);
            var packageA=m.album.export(f);
            System.out.println("WITNESS-FILE "+packageA.getFileName());
            var a=PhotoPort.read(packageA);
            first=a.getUUID("Id");
            var b=a.copy();
            b.putUUID("Id",UUID.randomUUID());
            b.putLong("Day",a.getLong("Day")+1);
            second=b.getUUID("Id");
            Files.copy(packageA,PhotoPort.folder().resolve(first+".oobphoto"));
            Album.write(PhotoPort.folder().resolve(second+".oobphoto"),b);
            check(m.album.scan(),"Album scanner did not accept a valid export");
            check(m.album.get(first)!=null && m.album.get(second)!=null,"A valid print was quarantined");
            m.album.sync(p);
            m.release(p,f,p.position().add(-1,0,0),false);
            check(m.server.overworld().getEntitiesOfClass(Sheep.class,p.getBoundingBox().inflate(4)).stream().anyMatch(EggBond::wearing),"Released animal lost its egg");
            System.out.println("EXCHANGE-PACKS first="+first+" second="+second+" nativeEgg=ok");
        } catch (Exception ex) { throw new RuntimeException(ex); }
    }
    private static void visit() {
        var m=Photos.current;
        var p=m.server.getPlayerList().getPlayers().get(0);
        var f=m.inside(p);
        check(f!=null && first.equals(f.id),"Wrong photo");
        check(f.residents.values().stream().noneMatch(e -> e instanceof Sheep s && EggBond.wearing(s)),"An exported animal acquired a live egg");
        check(EggBond.wearing(p)==(round!=1),"Player shell crossed world saves");
        var carts=f.residents.values().stream().filter(e -> e instanceof MinecartChest).map(e->(MinecartChest)e).toList();
        var pos=f.toWorld(floor);
        var sl=m.studio();
        if (round==0) {
            check(carts.size()==1,"Cart absent or duplicated");
            var cart=carts.get(0);
            var stack=cart.removeItem(0,3);
            check(stack.is(Items.DIAMOND) && stack.getCount()==3 && p.getInventory().add(stack),"Missing loot");
            cart.discard();
            sl.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
            check(p.getInventory().add(new ItemStack(Items.CHEST_MINECART)),"No room for cart");
        }
        if (round!=2) m.seek(f,-f.before());
        System.out.println("EXCHANGE-CHECK round="+round+" at="+f.time+" edits="+f.edited.size()+" carts="+carts.size()+" state="+sl.getBlockState(pos)+" cursor="+f.terrain.get(f.key(floor)).contains("Now"));
        if (round!=2) check(sl.getBlockState(pos).isAir(),"Rewinding regenerated edited floor");
        if (round==1) check(carts.isEmpty(),"Removed cart came back on world switch");
        System.out.println("EXCHANGE-ENTER round="+round+" carts="+carts.size()+" floor="+sl.getBlockState(pos)+" t="+f.time);
    }
    private static void verify() {
        var m=Photos.current;
        var p=m.server.getPlayerList().getPlayers().get(0);
        var f=m.inside(p);
        if (round==0) return;
        if (round==1) {
            check(p.getPersistentData().getLong("OobPhotoReset")==1,"Reset was not acknowledged");
            // Reproduce the old pre-reset player tag seen on a late login.
            p.getPersistentData().remove("OobPhotoReset");
            Photos.lose(p,f);
        }
        var carts=f.residents.values().stream().filter(e -> e instanceof MinecartChest).map(e->(MinecartChest)e).toList();
        check(m.studio().getBlockState(f.toWorld(floor)).is(Blocks.WAXED_COPPER_BLOCK) && carts.size()==1 &&
                carts.get(0).getItem(0).getCount()==3,"The restored floor or minecart did not survive");
        check(round!=1 || f.time==0 && !f.playing,"Reset did not stop at zero");
        check(p.getInventory().countItem(Items.CHEST_MINECART)==(round==1?0:1),"Carried cart changed");
        System.out.println("EXCHANGE-RESTORED round="+round+" inventory="+p.getInventory().countItem(Items.DIAMOND));
    }
}
