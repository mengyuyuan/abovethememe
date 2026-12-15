package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Isolated client verification only. Run with -PphotoClientTest -PvanillaOnly. */
@Mod.EventBusSubscriber(modid="abovethememe",value=Dist.CLIENT)
public final class PhotoClientGameTest {
    static int frame;
    static boolean started;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        var mc=Minecraft.getInstance();
        if (event.phase!=TickEvent.Phase.END || mc.getOverlay()!=null) return;
        if (!started) {
            if (mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
            if (!(mc.screen instanceof TitleScreen)) return;
            started=true;
            mc.options.pauseOnLostFocus=false;
            var settings=new LevelSettings("PhotoQA",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("PhotoQA-"+System.currentTimeMillis(),settings,new WorldOptions(4,false,false),
                    r -> r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).createWorldDimensions());
            return;
        }
        var s=mc.getSingleplayerServer();
        if (mc.level==null || mc.player==null || s==null || mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen) return;
        int t=++frame;
        if (System.getenv("OOB_QA_SITES")!=null) {
            if (t==20) s.execute(()->{
                var p=s.getPlayerList().getPlayers().get(0);
                var sl=s.overworld();
                for (int i=0;i<2;i++) {
                    var pos=new net.minecraft.core.BlockPos(2+i*16,-62,2);
                    var key=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("abovethememe",i==0?"photo_studio":"silent_site");
                    var template=sl.getStructureManager().get(key).orElseThrow();
                    template.placeInWorld(sl,pos,pos,new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),sl.getRandom(),2);
                }
                p.connection.teleport(7.5,-60,19.5,180,-4);
                Finger.attach(p,true);
            });
            if (t==70) snap(mc,"site");
            if (t==80) s.execute(()->{
                var p=s.getPlayerList().getPlayers().get(0);
                p.connection.teleport(7.5,-60,10.5,180,4);
                var sl=s.overworld();
                var barrel=(net.minecraft.world.level.block.entity.BarrelBlockEntity)sl.getBlockEntity(new net.minecraft.core.BlockPos(4,-59,9));
                PhotoSites.inspect(sl,barrel,true);
                for (int i=0;i<barrel.getContainerSize();i++) if (PhotoCatalog.id(barrel.getItem(i))!=null) {
                    p.getInventory().setItem(0,barrel.getItem(i).copy());
                    p.getInventory().selected=0;
                }
            });
            if (t==106) s.execute(()->{
                var p=s.getPlayerList().getPlayers().get(0);
                PhotoActions.open(p,p.getMainHandItem());
            });
            if (t==135) snap(mc,"gift");
            if (t==168) mc.setScreen(null);
            if (t==195) {
                System.out.println("QA-GIFT villagers="+mc.level.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class,
                        mc.player.getBoundingBox().inflate(6)).size());
                snap(mc,"released");
            }
            if (t==205) s.execute(()->{
                var p=s.getPlayerList().getPlayers().get(0);
                p.getInventory().selected=1;
                p.connection.teleport(23.5,-60,12.5,180,0);
            });
            if (t==239) snap(mc,"silent");
            if (t==244) mc.stop();
            return;
        }
        if (t==20) s.execute(() -> {
            var p=s.getPlayerList().getPlayers().get(0);
            p.getInventory().setItem(0,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            p.getInventory().selected=0;
            p.connection.teleport(10.5,-60,4.5,0,0);
            var sheep=EntityType.SHEEP.create(p.level());
            sheep.moveTo(10.5,-60,10.5,0,0);
            sheep.setNoAi(true);
            p.level().addFreshEntity(sheep);
        });
        if (t==80) s.execute(() -> {
            var p=s.getPlayerList().getPlayers().get(0);
            PhotoActions.begin(p,p.getMainHandItem(),false,null);
        });
        if (t==110) s.execute(() -> {
            var p=s.getPlayerList().getPlayers().get(0);
            var paper=p.getInventory().getItem(1);
            p.getInventory().setItem(0,paper.copy());
            p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            PhotoActions.open(p,paper);
        });
        if (t==135) snap(mc,"outside");
        if (t==136 && System.getenv("OOB_QA_RULES")!=null) {
            mc.setScreen(null);
            var id=PhotoCatalog.id(mc.player.getMainHandItem());
            var n=new CompoundTag();
            n.putUUID("Id",id);
            n.putInt("Start",-20);
            Viewer.send("splice",n);
            frame=620;
            return;
        }
        if (t==638) s.execute(()->{
            var p=s.getPlayerList().getPlayers().get(0);
            var id=PhotoCatalog.id(p.getMainHandItem());
            var f=Photos.current.album.get(id);
            System.out.println("QA-SPLICE gap="+PhotoReel.gap(f,0)+" items="+p.getInventory().items.stream()
                    .filter(stack->PhotoPort.tag(stack).hasUUID("OobWindowId")).count());
            p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new ItemStack(ModItems.AUTHOR_BRUSH.get()));
            PhotoActions.open(p,p.getMainHandItem());
        });
        if (t==650) snap(mc,"splice");
        if (t==655) {
            var n=new CompoundTag();
            n.putUUID("Id",PhotoCatalog.id(mc.player.getMainHandItem()));
            Viewer.send("roster",n);
        }
        if (t==665) {
            System.out.println("QA-ROSTER "+(mc.screen instanceof PhotoRosterScreen));
            snap(mc,"roster");
        }
        if (t==670) mc.stop();
        if (t==140 && System.getenv("OOB_QA_FRAME")!=null) {
            mc.setScreen(null);
            frame=564;
            return;
        }
        if (t==145) {
            mc.setScreen(null);
            var id=PhotoCatalog.id(mc.player.getMainHandItem());
            if (id!=null) {
                CompoundTag n=new CompoundTag();
                n.putUUID("Id",id);
                Viewer.send("enter",n);
            }
        }
        if (t==195) {
            System.out.println("QA-DIM "+mc.level.dimension()+" album="+PhotoCatalog.cards.size());
            snap(mc,"inside");
            mc.player.connection.sendCommand("oobphoto reset");
        }
        if (t==207 && System.getenv("OOB_QA_BURN")!=null) {
            s.execute(()->{
                var p=s.getPlayerList().getPlayers().get(0);
                var sl=s.overworld();
                var paper=new net.minecraft.world.entity.item.ItemEntity(sl,10,-60,5,p.getMainHandItem().copy());
                sl.addFreshEntity(paper);
                paper.hurt(sl.damageSources().inFire(),20);
                System.out.println("QA-DESTROYED "+paper.isRemoved());
            });
            frame=780;
            return;
        }
        if (t==815) {
            System.out.println("QA-RECOVERED "+(mc.level.dimension()==Level.OVERWORLD && PhotoCatalog.id(mc.player.getMainHandItem())!=null));
            mc.stop();
        }
        if (t==207 && System.getenv("OOB_QA_GRAY")!=null) {
            s.execute(()->{
                var p=s.getPlayerList().getPlayers().get(0);
                var f=Photos.current.inside(p);
                if (f!=null) {
                    var pos=f.toWorld(f.center.east(16));
                    p.connection.teleport(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
                }
            });
            frame=680;
            return;
        }
        if (t==716) {
            System.out.println("QA-LOST "+Viewer.lost());
            snap(mc,"gray");
        }
        if (t==725) s.execute(()->{
            var p=s.getPlayerList().getPlayers().get(0);
            var f=Photos.current.inside(p);
            System.out.println("QA-REAL-CHUNKS "+f.terrain.size());
            Photos.current.seek(f,0);
        });
        if (t==750) {
            System.out.println("QA-RESCUED "+!Viewer.lost());
            snap(mc,"found");
            mc.player.connection.sendCommand("oobphoto exit");
        }
        if (t==772) mc.stop();
        if (t==218) mc.player.connection.sendCommand("oobphoto exit");
        if (t==249) {
            System.out.println("QA-RETURN "+mc.level.dimension());
            mc.setScreen(new CreativeModeInventoryScreen(mc.player,mc.level.enabledFeatures(),true));
        }
        if (t==264) snap(mc,"tabs");
        if (t==280) {
            mc.setScreen(null);
            s.execute(() -> {
                var p=s.getPlayerList().getPlayers().get(0);
                p.getInventory().setItem(0,new ItemStack(ModItems.MEMORY_CAMERA.get()));
                p.getInventory().selected=0;
                p.connection.teleport(10.5,-60,4.5,0,0);
            });
        }
        if (t==295) Viewer.send("timer",new CompoundTag());
        if (t==319) s.execute(()->s.getPlayerList().getPlayers().get(0).connection.teleport(10.5,-60,10.5,180,0));
        if (t==390) s.execute(()->{
            var p=s.getPlayerList().getPlayers().get(0);
            var m=Photos.current;
            var f=m.inside(p);
            var drops=s.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(8,-61,2,13,-56,7));
            System.out.println("QA-TIMER inside="+(f!=null)+" camera="+drops.stream().anyMatch(e->PhotoCuts.camera(e.getItem()))+
                    " paper="+drops.stream().anyMatch(e->PhotoCatalog.id(e.getItem())!=null));
            if (f!=null) {
                var pos=f.toWorld(f.center.north(2));
                p.connection.teleport(pos.getX()+.5,pos.getY(),pos.getZ()+.5,180,0);
            }
        });
        if (t==407) snap(mc,"edge");
        if (t==411) Viewer.send("knock",new CompoundTag());
        if (t>=415 && t<=548 && t%3==0) Viewer.send("push",new CompoundTag());
        if (t==565) s.execute(()->{
            var p=s.getPlayerList().getPlayers().get(0);
            p.connection.teleport(10.5,-60,4.5,0,0);
            var wall=new net.minecraft.core.BlockPos(10,-59,8);
            var sl=s.overworld();
            sl.setBlockAndUpdate(wall,net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState());
            var frame=new net.minecraft.world.entity.decoration.ItemFrame(sl,wall.north(),net.minecraft.core.Direction.NORTH);
            frame.setItem(p.getInventory().getItem(1).copy());
            sl.addFreshEntity(frame);
        });
        if (t==600) {
            System.out.println("QA-WALL actors="+Viewer.wallFigures()+" target="+mc.hitResult);
            snap(mc,"wall");
        }
        if (t==608) {
            System.out.println("QA-EDGE-RETURN "+mc.level.dimension());
            mc.setScreen(null);
            mc.stop();
        }
    }
    private static void snap(Minecraft mc,String name) {
        Screenshot.grab(mc.gameDirectory,name+".png",mc.getMainRenderTarget(),m->{});
    }
}
