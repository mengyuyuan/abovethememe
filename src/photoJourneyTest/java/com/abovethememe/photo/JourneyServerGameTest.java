package com.abovethememe.photo;

import net.minecraft.core.BlockPos;
import com.abovethememe.registry.ModItems;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import com.abovethememe.network.ModNetwork;

@Mod.EventBusSubscriber(modid="abovethememe",value=Dist.DEDICATED_SERVER)
public final class JourneyServerGameTest {
    static ItemStack sealingCamera() {
        var stack=new ItemStack(ModItems.MEMORY_CAMERA.get());
        PhotoPort.edit(stack).putBoolean("OobPhotoSeal",true);
        return stack;
    }
    private static int age,phase,due;
    private static final boolean appendOnly="1".equals(System.getenv("OOB_JOURNEY_APPEND"));
    private static Photo film,group,original;
    private static ItemStack kept;
    private static boolean has(Photo f,ServerPlayer p) {
        return f.list("Portrait").stream().anyMatch(n -> p.getUUID().equals(((CompoundTag)n).getUUID("Key")));
    }
    private static final BlockPos tree=new BlockPos(40,100,39),chest=new BlockPos(92,100,92);
    private static ItemFrame frame;
    private static ItemEntity drop;
    private static void next(int delay) { phase++; due=age+delay; }
    private static boolean lost(ServerPlayer p) { return p.getPersistentData().getBoolean(Photos.LOST); }
    private static boolean gems(ServerPlayer p) {
        return p.getInventory().getItem(6).is(Items.DIAMOND) && p.getInventory().countItem(Items.DIAMOND)==3;
    }
    private static boolean visible(Photos m,ServerPlayer p) {
        return PhotoPortrait.display(group,m.studio()).stream().anyMatch(n->p.getUUID().equals(((CompoundTag)n).getUUID("Key")));
    }
    private static Entity pig(Photo f) {
        return f.residents.values().stream().filter(e->e.getType()==EntityType.PIG).findFirst().orElse(null);
    }
    private static boolean captured(Photo f) {
        return f.list("Live").stream().anyMatch(n->((CompoundTag)n).getBoolean("Captured"));
    }
    private static int countPig(ServerLevel level) {
        int count=0;
        for (var e:level.getAllEntities()) if (e.isAlive() && e.getType()==EntityType.PIG && e.getPersistentData().getBoolean("JourneyPig")) count++;
        return count;
    }
    private static void deck(ServerLevel sl,int cx,int cz) {
        for (int x=cx-8;x<cx+8;x++) for (int z=cz-8;z<cz+8;z++) {
            sl.setBlock(new BlockPos(x,99,z),Blocks.STONE.defaultBlockState(),2);
            if (sl.dimension()==Level.NETHER) for (int y=100;y<124;y++)
                sl.setBlock(new BlockPos(x,y,z),(y==123||x==cx-8||x==cx+7||z==cz-8||z==cz+7?Blocks.STONE:Blocks.AIR).defaultBlockState(),2);
        }
    }
    private static ItemStack shoot(Photos m,ServerPlayer a,ServerPlayer b) {
        if (age==due) {
            PhotoActions.begin(a,a.getMainHandItem(),false,null);
            return ItemStack.EMPTY;
        }
        group=m.inside(b);
        if (group==null && age<due+60) return ItemStack.EMPTY;
        check(group!=null && group.data.getBoolean("Background"),"Missing client exposure");
        var inv=a.getInventory();
        for (int i=0;i<inv.getContainerSize();i++) if (group.id.equals(PhotoCatalog.id(inv.getItem(i)))) return inv.removeItemNoUpdate(i);
        throw new IllegalStateException("Missing paper");
    }
    private static boolean reset;
    private static void check(boolean ok,String problem) {
        if (!ok) throw new IllegalStateException(problem);
    }
    @SubscribeEvent public static void run(TickEvent.ServerTickEvent e) {
        if (e.phase!=TickEvent.Phase.END || phase<0) return;
        var m=Photos.current;
        if (m==null || !m.server.isDedicatedServer() || !m.server.getWorldData().getLevelName().startsWith("PhotoJourneyQA")) return;
        try {
            if ("1".equals(System.getenv("OOB_QA_SHUTTER"))) {
                if (++age==1) System.out.println("SHUTTER-READY");
                if (age>3800) throw new IllegalStateException("Shutter test timeout");
                if (ShutterServerGameTest.tick(m)) {
                    phase=-1;
                    m.server.halt(false);
                }
                return;
            }
            if ("1".equals(System.getenv("OOB_QA_PRESSURE"))) {
                if (++age==1) System.out.println("PRESSURE-READY");
                if (age>3800) throw new IllegalStateException("Pressure test timeout");
                if (PressureServerGameTest.tick(m)) {
                    phase=-1;
                    m.server.halt(false);
                }
                return;
            }
            if ("1".equals(System.getenv("OOB_QA_ECHO"))) {
                if (++age==1) System.out.println("ECHO-READY");
                if (age>3800) throw new IllegalStateException("Egg test timeout");
                if (EchoServerGameTest.tick(m)) {
                    phase=-1;
                    m.server.halt(false);
                }
                return;
            }
            if ("1".equals(System.getenv("OOB_QA_GUESTS"))) {
                if (++age==1) System.out.println("GUEST-READY");
                if (age>5200) throw new IllegalStateException("Guest test timeout");
                if (GuestServerGameTest.tick(m)) {
                    phase=-1;
                    m.server.halt(false);
                }
                return;
            }
            if ("1".equals(System.getenv("OOB_QA_DIAL"))) {
                if (++age==1) System.out.println("DIAL-READY");
                if (age>4700) throw new IllegalStateException("Camera test timeout");
                if (DialServerGameTest.tick(m)) {
                    phase=-1;
                    m.server.halt(false);
                }
                return;
            }
            if (++age==1) {
                if (m.album.active.isEmpty()) try (var dir=java.nio.file.Files.newDirectoryStream(PhotoPort.folder(),"*.oobphoto")) {
                    for (var file:dir) m.album.get(PhotoPort.read(file).getUUID("Id"));
                }
                check(m.album.active.size()==1,"Seed exactly one new photo package in the isolated server");
                film=m.album.active.values().iterator().next();
                film.lastUse=m.now();
                check(film.loaded.isEmpty(),"Album woke up a room with no visitors");
                System.out.println("JOURNEY-READY id="+film.id);
            }
            if (age>5350) throw new IllegalStateException("Timed out at "+phase);
            if (age<due) return;
            ServerPlayer a=m.server.getPlayerList().getPlayerByName("ReaderA");
            ServerPlayer b=m.server.getPlayerList().getPlayerByName("ReaderB");
            if ("1".equals(System.getenv("OOB_QA_VIEW"))) {
                if (a!=null && b!=null && Math.min(a.tickCount,b.tickCount)>65 && SharedServerGameTest.tick(m,m.album.get(film.id),a,b)) {
                    phase=-1;
                    m.server.halt(false);
                }
                return;
            }
            var c=m.server.getPlayerList().getPlayerByName("ReaderC");
            if (c==null || (phase!=12 && a==null) || b==null) return;
            var sl=m.server.overworld();
            var nether=m.server.getLevel(Level.NETHER);
            if (phase==0) {
                var visiting=m.inside(a);
                if (visiting==null || !visiting.id.equals(film.id) || m.inside(b)!=visiting) return;
                film=visiting; // the idle in-memory entry may have been evicted before the readers joined
                check(film.id.equals(PhotoCatalog.id(a.getMainHandItem())) &&
                        film.id.equals(PhotoCatalog.id(b.getMainHandItem())),"Readers did not use the shared album item");
                check(film.residents.values().stream().anyMatch(r -> r instanceof MinecartChest cart && cart.getItem(0).is(Items.DIAMOND)),
                        "The server did not receive a playable cart");
                System.out.println("JOURNEY-SHARED two=true cart=true chunks="+film.terrain.size());
                phase=1;
                due=age+40;
            } else if (phase==1) {
                m.studio().setBlockAndUpdate(film.toWorld(new BlockPos(11,-61,9)),Blocks.DIRT.defaultBlockState());
                var pos=film.toWorld(film.center.east(16));
                while (film.contains(pos)) pos=pos.east(16);
                b.connection.teleport(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
                phase=2;
                due=age+35;
            } else if (phase==2) {
                check(b.getPersistentData().getBoolean(Photos.LOST) && !a.getPersistentData().getBoolean(Photos.LOST),"Individual lost state was mixed up");
                reset=PhotoActions.command(a,"reset")==1;
                check(reset && !b.getPersistentData().getBoolean(Photos.LOST) && m.inside(a)==film && m.inside(b)==film &&
                        m.studio().getBlockState(film.toWorld(new BlockPos(11,-61,9))).is(Blocks.COPPER_BLOCK),"Shared reset did not restore the ground and both players");
                System.out.println("JOURNEY-RESET lost=true found=true restored=true");
                phase=3;
                due=age+25;
            } else if (phase==3) {
                PhotoActions.command(a,"exit");
                PhotoActions.command(b,"exit");
                phase=4;
                due=age+18;
            } else if (phase==4) {
                check(a.level()==m.server.overworld() && b.level()==m.server.overworld(),"Visitors failed to return");
                check(PhotoActions.command(a,"reset")==0,"Reset was accepted outside the print");
                check(film.loaded.isEmpty() && m.album.active.size()==1,"Private print uploaded or studio still awake");
                System.out.println("JOURNEY-ALBUM outside=true outsideReset=false dormant=true albumSize=1");
                if (appendOnly) {
                    deck(sl,40,40);
                    a.getInventory().clearContent();
                    b.getInventory().clearContent();
                    b.getInventory().setItem(6,new ItemStack(Items.DIAMOND,3));
                    a.getPersistentData().putInt("OobBefore",0);
                    a.getPersistentData().putInt("OobAfter",0);
                }
                phase=appendOnly?26:5;
                due=age+12;
            } else if (phase==5) {
                deck(sl,40,40);
                deck(nether,90,90);
                deck(sl,140,140);
                a.getInventory().clearContent();
                b.getInventory().clearContent();
                b.getInventory().setItem(6,new ItemStack(Items.DIAMOND,3));
                c.connection.teleport(39.5,100,33.5,0,0);
                a.connection.teleport(40.5,100,35.5,0,0);
                b.connection.teleport(38.5,100,42.5,180,0);
                for (int y=0;y<4;y++) sl.setBlockAndUpdate(tree.above(y),Blocks.OAK_LOG.defaultBlockState());
                var pig=EntityType.PIG.create(sl);
                pig.moveTo(43.5,100,42.5,180,0);
                pig.setNoAi(true);
                pig.getPersistentData().putBoolean("JourneyPig",true);
                sl.addFreshEntity(pig);
                a.getPersistentData().putInt("OobBefore",0);
                a.getPersistentData().putInt("OobAfter",0);
                a.setItemInHand(InteractionHand.MAIN_HAND,JourneyServerGameTest.sealingCamera());
                next(48);
            } else if (phase==6) {
                var paper=shoot(m,a,b);
                if (paper.isEmpty()) return;
                check(group.terrain.size()==1,"Capturing two subjects in one chunk saved an extra chunk");
                check(pig(group)!=null && visible(m,b),"Missing subject");
                c.setItemInHand(InteractionHand.MAIN_HAND,paper);
                PhotoActions.open(c,paper);
                for (int y=0;y<4;y++) sl.setBlockAndUpdate(tree.above(y),Blocks.AIR.defaultBlockState());
                next(53);
            } else if (phase==7) {
                check(m.studio().getBlockState(group.toWorld(tree)).is(Blocks.OAK_LOG) && sl.isEmptyBlock(tree),"Tree crossed worlds");
                b.connection.teleport(group.dx+40.5,100,group.dz+42.5,180,0);
                pig(group).moveTo(group.dx+42.3,100,group.dz+42.5,0,0);
                next(55);
            } else if (phase==8) {
                check(!visible(m,b) && PhotoPortrait.display(group,m.studio()).stream().anyMatch(n->
                        ((CompoundTag)n).getString("Mob").equals("minecraft:pig")),"Tree failed to hide only the player");
                System.out.println("JOURNEY-TREE independent=true blocked=true pig=true");
                var paper=c.getMainHandItem();
                c.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                var wall=new BlockPos(35,101,36);
                sl.setBlockAndUpdate(wall.south(),Blocks.STONE.defaultBlockState());
                frame=new ItemFrame(sl,wall,Direction.NORTH);
                frame.setItem(paper);
                check(sl.addFreshEntity(frame),"Missing frame");
                next(15);
            } else if (phase==9) {
                check(m.exits.current(group.id).pos().distanceTo(frame.position())<.01,"Stale frame location");
                var paper=frame.getItem().copy();
                frame.discard();
                a.setItemInHand(InteractionHand.MAIN_HAND,paper);
                ModNetwork.safeTeleport(a,nether,86.5,100,86.5,0,0);
                next(30);
            } else if (phase==10) {
                check(a.level()==nether && m.exits.current(group.id).level()==nether,"Carrier did not change dimension");
                nether.setBlockAndUpdate(chest,Blocks.CHEST.defaultBlockState());
                var paper=a.getMainHandItem();
                a.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                ((Container)nether.getBlockEntity(chest)).setItem(0,paper);
                next(15);
            } else if (phase==11) {
                var exit=m.exits.current(group.id);
                check(exit.level()==nether && exit.pos().distanceTo(Vec3.atBottomCenterOf(chest.above()))<.1,"Chest missed "+exit);
                a.connection.disconnect(Component.literal("QA reconnect"));
                var edge=new CompoundTag();
                group.edge.write(m,group,b,edge);
                b.connection.teleport(edge.getDouble("EdgeX"),edge.getDouble("EdgeY"),edge.getDouble("EdgeZ"),180,0);
                next(12);
            } else if (phase==12) {
                if (m.inside(b)!=null) {
                    if (age-due>150) throw new IllegalStateException("No exit after pushing the edge");
                    if ((age-due)%3==0) PhotoActions.request(b,"push",new CompoundTag());
                    return;
                }
                check(age-due>=119 && a==null && b.level()==nether && chest.distToCenterSqr(b.position())<9 && gems(b),
                        "The traveller did not follow the chest "+b.position()+" duration="+(age-due));
                check(countPig(sl)==0 && countPig(nether)==0 && captured(group),"Pig left with the player");
                System.out.println("JOURNEY-EXIT frame=true chest=true offline=true ticks="+(age-due)+" items=3 pigInside=true");
                next(5);
            } else if (phase==13) {
                var contents=(Container)nether.getBlockEntity(chest);
                var paper=contents.removeItemNoUpdate(0);
                check(group.id.equals(PhotoCatalog.id(paper)),"Missing print after reconnect");
                a.setItemInHand(InteractionHand.MAIN_HAND,paper);
                ModNetwork.safeTeleport(a,sl,140.5,100,140.5,0,0);
                ModNetwork.safeTeleport(b,sl,38.5,100,42.5,180,0);
                next(38);
            } else if (phase==14) {
                check(m.exits.current(group.id).level()==sl,"Print did not follow its carrier home");
                m.release(a,group,a.position(),false);
                check(countPig(sl)==1 && countPig(nether)==0 && !captured(group),"Pig lost or duplicated");
                System.out.println("JOURNEY-RELEASE remotePig=1");
                a.setItemInHand(InteractionHand.MAIN_HAND,JourneyServerGameTest.sealingCamera());
                a.connection.teleport(40.5,100,35.5,0,0);
                next(38);
            } else if (phase==15) {
                var paper=shoot(m,a,b);
                if (paper.isEmpty()) return;
                a.setItemInHand(InteractionHand.MAIN_HAND,paper);
                check(group.terrain.size()==1,"Unexpected terrain footprint in second shot");
                b.connection.teleport(group.dx+47.5,100,group.dz+40.5,0,0);
                next(15);
            } else if (phase==16) {
                check(!lost(b),"Reached over edge");
                b.setSprinting(true);
                b.move(MoverType.SELF,new Vec3(1,0,0));
                check(lost(b),"Sprint did not trigger immediately");
                next(18);
            } else if (phase==17) {
                check(lost(b) && group.contains(b.blockPosition()),"Lost anchor drifted");
                b.connection.disconnect(Component.literal("QA reconnect"));
                next(25);
            } else if (phase==18) {
                check(m.inside(b)==group && lost(b) && gems(b) && Math.abs(b.getX()-group.dx-47.5)<.25,"Lost state after reconnect");
                var tag=new CompoundTag();
                tag.putUUID("Id",group.id);
                PhotoActions.request(a,"seek",tag);
                check(!lost(b),"Outside rewind failed");
                b.getAbilities().flying=true;
                b.onUpdateAbilities();
                b.connection.teleport(group.dx+47.6,103,group.dz+40.5,0,0);
                next(16);
            } else if (phase==19) {
                check(b.getAbilities().flying && !lost(b),"Flight preparation failed");
                b.move(MoverType.SELF,new Vec3(1,0,0));
                check(lost(b),"Flight did not trigger immediately");
                next(12);
            } else if (phase==20) {
                PhotoActions.command(b,"reset");
                check(!lost(b),"Inside reset failed");
                b.getAbilities().flying=false;
                b.onUpdateAbilities();
                b.connection.teleport(group.dx+47.5,100,group.dz+40.5,0,0);
                next(16);
            } else if (phase==21) {
                var mount=EntityType.PIG.create(m.studio());
                mount.moveTo(b.getX(),100,b.getZ(),0,0);
                mount.setNoAi(true);
                m.studio().addFreshEntity(mount);
                check(b.startRiding(mount,true),"Unable to mount");
                mount.move(MoverType.SELF,new Vec3(1,0,0));
                mount.positionRider(b);
                check(lost(b),"Riding did not trigger immediately");
                next(12);
            } else if (phase==22) {
                check(lost(b) && !b.isPassenger() && group.terrain.size()==1,"Riding changed the footprint");
                System.out.println("JOURNEY-GREY sprint=true relog=true outsideSeek=true flight=true insideReset=true riding=true columns=1");
                m.seek(group,0);
                ModNetwork.safeTeleport(a,nether,86.5,100,86.5,0,0);
                next(30);
            } else if (phase==23) {
                var paper=a.getMainHandItem();
                a.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                drop=PhotoLens.setDown(nether,new Vec3(90.5,100,85.5),paper,200);
                next(16);
            } else if (phase==24) {
                var at=m.exits.current(group.id);
                check(at.level()==nether && at.pos().distanceTo(drop.position())<.15,"Drop location stale");
                // Away from the last solid floor, over an empty shaft.
                drop.moveTo(92.5,119,92.5,0,0);
                drop.setNoGravity(true);
                next(10);
            } else if (phase==25) {
                drop.hurt(nether.damageSources().onFire(),100);
                check(drop.isRemoved(),"Fire did not destroy the print");
                next(20);
            } else if (phase==26) {
                if (!appendOnly) {
                    check(m.inside(b)==null && b.level()==nether && b.position().distanceTo(new Vec3(90.5,100,85.5))<2.0 && gems(b),
                            "Lost emergency return "+b.level()+" "+b.position());
                    System.out.println("JOURNEY-FIRE fallback=true returned=true diamonds=3");
                }
                ModNetwork.safeTeleport(a,sl,40.5,100,35.5,0,0);
                ModNetwork.safeTeleport(b,sl,38.5,100,42.5,180,0);
                c.connection.teleport(39.5,100,33.5,0,0);
                a.setItemInHand(InteractionHand.MAIN_HAND,JourneyServerGameTest.sealingCamera());
                for (int y=0;y<4;y++) sl.setBlockAndUpdate(tree.above(y),Blocks.OAK_LOG.defaultBlockState());
                var sheep=EntityType.SHEEP.create(sl);
                sheep.moveTo(43.5,100,42.5,180,0);
                sheep.setNoAi(true);
                sl.addFreshEntity(sheep);
                next(40);
            } else if (phase==27) {
                var paper=shoot(m,a,b);
                if (paper.isEmpty()) return;
                original=group;
                a.setItemInHand(InteractionHand.OFF_HAND,paper);
                c.connection.teleport(42.5,100,42.5,180,0);
                for (int y=0;y<4;y++) sl.setBlockAndUpdate(tree.above(y),Blocks.AIR.defaultBlockState());
                next(28);
            } else if (phase==28) {
                var paper=shoot(m,a,c);
                if (paper.isEmpty()) return;
                check(group!=original && m.inside(b)==original && m.studio().isEmptyBlock(group.toWorld(tree))
                        && m.studio().getBlockState(original.toWorld(tree)).is(Blocks.OAK_LOG),"Normal shot replaced the old scene");
                a.getInventory().add(paper);
                PhotoActions.command(c,"exit");
                // C came out at the print in A's hands. Step back into the shot.
                c.connection.teleport(42.5,100,42.5,180,0);
                next(28);
            } else if (phase==29) {
                check(PhotoLens.of(a).sees(sl,c),"The second subject is outside the camera");
                PhotoActions.request(a,"append",new CompoundTag());
                next(38);
            } else if (phase==30) {
                group=original;
                check(m.inside(b)==group && m.inside(c)==group && group.takes.size()==2 && group.terrain.size()==1
                        && m.studio().getBlockState(group.toWorld(tree)).is(Blocks.OAK_LOG)
                        && group.residents.values().stream().anyMatch(e1->e1.getType()==EntityType.SHEEP),"Failed to join old shutter");
                System.out.println("JOURNEY-APPEND newSeparate=true travellers=2 sheep=true tree=true takes=2");
                b.connection.teleport(group.dx+40.5,100,group.dz+42.5,180,0);
                var camera=a.getMainHandItem();
                kept=a.getOffhandItem();
                a.setItemInHand(InteractionHand.OFF_HAND,camera);
                a.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                Finger.attach(a,true);
                Finger.touch(a,-1);
                check(PhotoPort.tag(camera).getLong("QuietUntil")>m.now() && m.inside(c)==original && original.suppressed<=m.now(),
                        "Pressing camera disabled the old photo");
                a.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
                a.setItemInHand(InteractionHand.MAIN_HAND,camera);
                next(15);
            } else if (phase==31) {
                PhotoActions.begin(a,a.getMainHandItem(),false,null);
                next(39);
            } else if (phase==32) {
                var flat=m.album.active.values().stream().filter(f -> f.flat() && f.data.contains("Print")).findFirst().orElseThrow();
                check(m.inside(c)==original && original.suppressed<=m.now(),"Quiet shot released earlier subjects");
                a.setItemInHand(InteractionHand.MAIN_HAND,PhotoCatalog.paper(flat.card()));
                PhotoActions.open(a,a.getMainHandItem());
                next(32);
            } else if (phase==33) {
                a.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                a.setItemInHand(InteractionHand.OFF_HAND,kept);
                Finger.touch(a,-1);
                check(original.suppressed>m.now() && m.inside(b)==null && m.inside(c)==null && gems(b),"Suppression failed to return both people");
                next(8);
            } else if (phase==34) {
                if (original.saves.get()>0) return;
                var file=PhotoPort.folder().resolve("library").resolve(original.id+".nbt");
                var stored=new Photo(PhotoPort.read(file),22);
                check(has(stored,c) && !has(stored,b) && stored.takes.size()==2,"Portrait lost occlusion or supplementary exposure");
                PhotoActions.open(a,kept);
                next(52);
            } else {
                System.out.println("JOURNEY-PASS quiet=true previousAlive=true frozen=true portrait=visibleOnly disk=true");
                phase=-1;
                m.server.halt(false);
            }
        } catch (Throwable problem) {
            System.out.println("JOURNEY-FAIL phase="+phase+" "+problem);
            problem.printStackTrace();
            phase=-1;
            m.server.halt(false);
        }
    }
}
