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
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void shutterFrame(net.minecraftforge.client.event.RenderGuiEvent.Post e) {
        if (TrailTest.enabled) ShutterTiming.gui();
    }
    @SubscribeEvent public static void filmFrame(net.minecraftforge.client.event.RenderLevelStageEvent e) {
        if (TrailTest.enabled && e.getStage()==net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES)
            TrailTest.frame();
        if (e.getStage()==net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES
                && "1".equals(System.getenv("OOB_QA_FOLLOW"))) FollowTest.frame();
    }
    @SubscribeEvent public static void weatherSound(net.minecraftforge.client.event.sound.PlaySoundEvent e) {
        if (MistTest.enabled && e.getSound()!=null && "entity.splash_potion.break".equals(e.getSound().getLocation().getPath())
                && PhotoSky.active()) MistTest.sounds++;
        if ("1".equals(System.getenv("OOB_QA_GRAVITY")) && e.getSound()!=null)
            GravityTest.sound(e.getSound().getLocation().toString());
        if ("1".equals(System.getenv("OOB_QA_SKY")) && e.getSound()!=null)
            SkyTest.sound(e.getSound().getLocation().toString());
    }
    static int frame;
    static boolean started;
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void trailServer(TickEvent.ServerTickEvent e) {
        if (e.phase!=TickEvent.Phase.END || !TrailTest.enabled && !SheepVisitTest.enabled) return;
        if (SheepVisitTest.enabled) SheepVisitTest.server();
        else TrailTest.server();
    }
    @SubscribeEvent public static void dayunServer(TickEvent.ServerTickEvent e) {
        if (e.phase!=TickEvent.Phase.END || !"1".equals(System.getenv("OOB_QA_DAYUN"))) return;
        DayunTest.server();
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        var mc=Minecraft.getInstance();
        if (System.getenv("OOB_AVATAR")!=null) return;
        if (event.phase!=TickEvent.Phase.END || mc.getOverlay()!=null) return;
        if (TrailTest.enabled) { TrailTest.client(mc); return; }
        if ("1".equals(System.getenv("OOB_QA_LAND"))) { PhotoPanoramaTest.tick(mc); return; }
        if (!started) {
            if (mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
            if (!(mc.screen instanceof TitleScreen)) return;
            started=true;
            mc.options.pauseOnLostFocus=false;
            boolean village="1".equals(System.getenv("OOB_QA_VILLAGE"));
            if ((village || "1".equals(System.getenv("OOB_QA_CONTACT")) || "1".equals(System.getenv("OOB_QA_LAMB"))
                    || "1".equals(System.getenv("OOB_QA_ENCOUNTER")) || "1".equals(System.getenv("OOB_QA_PISTON"))
                    || "1".equals(System.getenv("OOB_QA_GRAVITY")) || MistTest.enabled || JournalTest.enabled || SheepVisitTest.enabled || ThresholdTest.enabled
                    || TrailViewTest.enabled || System.getenv("OOB_QA_FILM")!=null)
                    && "1".equals(System.getenv("OOB_QA_BACKGROUND")))
                org.lwjgl.glfw.GLFW.glfwHideWindow(mc.getWindow().getWindow());
            var settings=new LevelSettings("PhotoQA",GameType.CREATIVE,false,village?Difficulty.NORMAL:Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("PhotoQA-"+System.currentTimeMillis(),settings,new WorldOptions(4,false,false),
                    r -> r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).createWorldDimensions());
            return;
        }
        var s=mc.getSingleplayerServer();
        if (mc.level==null || mc.player==null || s==null || mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen) return;
        int t=++frame;
        if (MistTest.enabled) { MistTest.tick(mc,t); return; }
        if (JournalTest.enabled) { JournalTest.tick(mc,t); return; }
        if (SheepVisitTest.enabled) { SheepVisitTest.tick(mc,t); return; }
        if (ThresholdTest.enabled) { ThresholdTest.tick(mc,t); return; }
        if (TrailViewTest.enabled) { TrailViewTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_VILLAGE"))) { VillageTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_CONTACT"))) { ContactTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_DAYUN"))) { DayunTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_BLADE"))) { BladeTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_INK"))) { InkTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_RIDE"))) { RideTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_FOLLOW"))) { FollowTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_ENCOUNTER"))) { EncounterTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_PISTON"))) { PistonTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_GRAVITY"))) { GravityTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_LAMB"))) { LambTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_CUES"))) { PhotoCueTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_PROPS"))) { PropTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_SKY"))) { SkyTest.tick(mc,t); return; }
        if (System.getenv("OOB_QA_FILM")!=null) { FilmClientTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_BODY"))) { PhotoBodyTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_FACE"))) { PhotoFaceTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_SPLICE"))) { PhotoSpliceTest.tick(mc,t); return; }
        if ("1".equals(System.getenv("OOB_QA_WALK"))) { PhotoWalkTest.tick(mc,t); return; }
        if (touchTest) { touch(mc,t); return; }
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
        if ("1".equals(System.getenv("OOB_QA_MODES"))) {
            if (t==42) Viewer.send("settings",new CompoundTag());
            if (t==55) snap(mc,"modes");
            if (t==60) {
                var screen=(PhotoScreen)mc.screen;
                screen.mouseClicked(screen.width/2+55,screen.height/2-94,0);
                screen.onClose();
            }
            if (t==80) s.execute(()->{
                var p=s.getPlayerList().getPlayers().get(0);
                if (!PhotoActions.sealing(p.getMainHandItem())) throw new AssertionError("Mode not synchronized");
                var lens=new PhotoLens(new net.minecraft.world.phys.Vec3(10.5,-58.38,.5),0,8,.7,16./9);
                Photos.current.shoot(p,p.getMainHandItem(),true,null,null,lens);
            });
            if (t==124) Viewer.send("inside",new CompoundTag());
            if (t==135) snap(mc,"seal");
            if (t==140) {
                var screen=(PhotoScreen)mc.screen;
                screen.mouseClicked(screen.width/2+98,Math.max(0,screen.height/2-126)+9,0);
                for (char c:"合影里的小羊".toCharArray()) if (!screen.charTyped(c,0)) throw new AssertionError("Title lost focus");
            }
            if (t==146) snap(mc,"title");
            if (t==150) mc.screen.keyPressed(257,0,0);
            if (t==164) {
                snap(mc,"named");
                s.execute(()->{
                    var p=s.getPlayerList().getPlayers().get(0);
                    var f=Photos.current.inside(p);
                    if (f==null || !p.getPersistentData().getBoolean("OobTaken") || !"合影里的小羊".equals(f.data.getString("Title")) ||
                            f.residents.values().stream().noneMatch(e->e.getType()==EntityType.SHEEP))
                        throw new AssertionError("Sealed group or name lost");
                    System.out.println("PHOTO-MODES-PASS sealed player and sheep with renamed photo");
                });
            }
            if (t==175) mc.stop();
            return;
        }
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
                    var pos=f.toWorld(f.center.east(49));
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
            if (f!=null) throw new AssertionError("Timer moved photographer");
            f=drops.stream().map(e->PhotoCatalog.id(e.getItem())).filter(java.util.Objects::nonNull)
                    .map(m.album::get).filter(shot->shot.subjects.contains(p.getUUID())).findFirst().orElseThrow();
            m.enter(p,f,null,false);
            if (m.inside(p)==f) {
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
    private static net.minecraft.world.entity.npc.Villager partial,complete;
    private static volatile boolean changed,bounced,quiet,returned;
    private static boolean trade,breath,snapback;
    private static final boolean touchTest="1".equals(System.getenv("OOB_QA_TOUCH"));

    @SubscribeEvent public static void sound(net.minecraftforge.client.event.sound.PlaySoundEvent e) {
        if (!touchTest || e.getSound()==null) return;
        var name=e.getSound().getLocation().getPath();
        if (name.equals("entity.horse.breathe") && frame>=108 && frame<160) breath=true;
        if (name.equals("block.stone_button.click_off") && frame>=165 && frame<211) snapback=true;
    }

    private static void touch(Minecraft mc,int t) {
        var server=mc.getSingleplayerServer();
        if (t==15) server.execute(()->{
            var sl=server.overworld();
            var p=sl.players().get(0);
            p.connection.teleport(10.5,-60,4.5,0,4);
            Finger.attach(p,true);
            partial=EntityType.VILLAGER.create(sl);
            partial.setNoAi(true);
            partial.setVillagerData(partial.getVillagerData().setProfession(net.minecraft.world.entity.npc.VillagerProfession.FARMER));
            partial.moveTo(10.5,-60,6.7,180,0);
            sl.addFreshEntity(partial);
            complete=EntityType.VILLAGER.create(sl);
            complete.setNoAi(true);
            complete.moveTo(15.5,-60,6.7,180,0);
            sl.addFreshEntity(complete);
        });
        if (t==45 || t==79 || t==172 || t==210 || t==247) {
            System.out.println("TOUCH-AIM t="+t+" joined="+Viewer.joined+" hit="+mc.hitResult.getType());
            mc.options.keyUse.setDown(true);
        }
        if (t==48 || t==97 || t==190 || t==231 || t==265) mc.options.keyUse.setDown(false);
        if (t==65) {
            trade=mc.screen instanceof net.minecraft.client.gui.screens.inventory.MerchantScreen;
            System.out.println("TOUCH-TAP trade="+trade+" screen="+mc.screen);
            if (mc.screen!=null) mc.player.closeContainer();
        }
        if (t==76) server.execute(()->{
            var cap=com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(partial).orElseThrow();
            cap.setHasBadge(true);
            cap.setProgress(99);
            com.abovethememe.core.madubiao.MadubiaoManager.syncEntity(partial);
        });
        if (t==85) {
            snap(mc,"touch-reach");
            mc.player.setYRot(50); // Aim leaves the villager before contact.
        }
        if (t==96) mc.player.setYRot(0);
        if (t==105) server.execute(()->{
            var cap=com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(partial).orElseThrow();
            var sl=server.overworld();
            System.out.println("TOUCH-HOST held="+Finger.pause(partial,5)+" progress="+cap.getProgress());
            changed=Finger.pause(partial,5) && cap.getProgress()>=99 && !cap.isFullyTransformed() && !Finger.quiet(sl.players().get(0),5);
            com.abovethememe.core.madubiao.MadubiaoManager.reviseTransformation(sl,partial,cap,20);
            // Skip the silent middle, run the warning and expiry at normal speed.
            partial.getPersistentData().putLong("Nietzsche5",sl.getGameTime()+40);
            Finger.status(sl.players().get(0),partial);
        });
        if (t==125) snap(mc,"touch-quiet");
        if (t==153) server.execute(()->{
            var cap=com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(partial).orElseThrow();
            returned=!Finger.quiet(partial,5) && cap.getProgress()>=20 && cap.getProgress()<23;
            System.out.println("TOUCH-RETURN resumed="+returned+" progress="+cap.getProgress());
            var other=com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(complete).orElseThrow();
            other.setHasBadge(true);
            other.setProgress(100);
            com.abovethememe.core.madubiao.MadubiaoManager.syncEntity(complete);
            server.overworld().players().get(0).connection.teleport(15.5,-60,4.5,0,10);
        });
        if (t==185) snap(mc,"touch-bounce");
        if (t==198) server.execute(()->{
            bounced=Finger.quiet(complete,4) && !Finger.quiet(complete,5) &&
                com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(complete).orElseThrow().isFullyTransformed();
            var p=server.overworld().players().get(0);
            p.connection.teleport(15.5,-60,4.5,0,-50);
            p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
        });
        if (t==236) server.execute(()->{
            var p=server.overworld().players().get(0);
            quiet=PhotoPort.tag(p.getOffhandItem()).getLong("QuietUntil")>server.overworld().getGameTime() && !p.isUsingItem();
            p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,ItemStack.EMPTY);
        });
        if (t==241) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            // Face away from the first villager, still in creative reach on Forge.
            mc.player.setYRot(-65);
            mc.player.setXRot(0);
        }
        if (t==255) snap(mc,"touch-self");
        if (t==271) {
            boolean self=Finger.quiet(mc.player,5);
            System.out.println("TOUCH-RESULT trade="+trade+" partial="+changed+" resumed="+returned+" bounce="+bounced+
                    " offhand="+quiet+" self="+self+" breath="+breath+" click="+snapback);
            if (!(trade && changed && returned && bounced && quiet && self && breath && snapback))
                throw new IllegalStateException("Touch test failed, see TOUCH-RESULT");
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.stop();
        }
    }

    private static void snap(Minecraft mc,String name) {
        Screenshot.grab(mc.gameDirectory,name+".png",mc.getMainRenderTarget(),m->{});
    }
}
