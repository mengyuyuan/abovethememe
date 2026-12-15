package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;

/** Normal terrain and structure placement. Locate only finds a site. No template or loot injection. */
final class NaturalVisitGameTest {
    private static int phase,age,timeout;
    private static volatile String failure;
    private static boolean started;
    private static volatile boolean pending;
    private static BlockPos pos;
    private static Direction facing;
    private static UUID witness,photo;
    private static void check(boolean condition,String why) {
        if (!condition) throw new IllegalStateException(why);
    }
    private static void locate(ServerPlayer p,boolean studio) {
        ServerLevel sl=p.serverLevel();
        String name=studio?"photo_studio":"silent_site";
        var key=ResourceKey.create(Registries.STRUCTURE,ResourceLocation.fromNamespaceAndPath("abovethememe",name));
        var holder=sl.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolderOrThrow(key);
        var result=sl.getChunkSource().getGenerator().findNearestMapStructure(sl,HolderSet.direct(holder),p.blockPosition(),75,false);
        check(result!=null,"Missing structure "+name);
        var start=new ChunkPos(result.getFirst());
        for (int i=-1;i<=1;i++) for (int j=-1;j<=1;j++) {
            var chunk=sl.getChunk(start.x+i,start.z+j);
            for (var at:chunk.getBlockEntitiesPos()) {
                if (!(chunk.getBlockEntity(at) instanceof BarrelBlockEntity barrel) || !barrel.hasCustomName() ||
                        !barrel.getCustomName().getString().startsWith(studio?"留影馆":"失效收容台")) continue;
                pos=at;
                if (studio) facing=barrel.getBlockState().getValue(BarrelBlock.FACING);
                else {
                    facing=Direction.SOUTH;
                    for (var dir:Direction.Plane.HORIZONTAL) if (sl.isEmptyBlock(at.relative(dir,4).below())) { facing=dir; break; }
                }
                System.out.println("SITES-FOUND "+name+" "+pos+" "+facing);
                var feet=studio?pos.below().relative(facing.getCounterClockWise(),3):pos.below().relative(facing,3);
                p.connection.teleport(feet.getX()+.5,feet.getY()+.1,feet.getZ()+.5,facing.getOpposite().toYRot(),studio?3:-15);
                return;
            }
        }
        throw new IllegalStateException("Missing barrel at "+start);
    }
    private static void advance(Minecraft mc,java.util.function.Consumer<ServerPlayer> task) {
        pending=true;
        mc.getSingleplayerServer().execute(()->{
            try { task.accept(Photos.current.server.getPlayerList().getPlayers().get(0)); }
            catch (Throwable e) { e.printStackTrace(); failure=e.toString(); }
            finally { pending=false; }
        });
        phase++; age=0;
    }
    private static void photo(Minecraft mc,String label) {
        Screenshot.grab(mc.gameDirectory,"sites-"+label+".png",mc.getMainRenderTarget(),c->{});
    }
    private static BarrelBlockEntity barrel(ServerPlayer p) {
        return (BarrelBlockEntity)p.level().getBlockEntity(pos);
    }
    static void tick(Minecraft mc) {
        if (pending) return;
        try {
            if (failure!=null || ++timeout>1800) throw new IllegalStateException(failure==null?"timeout":failure);
            if (!started) {
                if (mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
                if (!(mc.screen instanceof TitleScreen)) return;
                started=true;
                mc.options.pauseOnLostFocus=false;
                mc.options.renderDistance().set(5);
                String save="Sites-"+System.currentTimeMillis();
                var settings=new LevelSettings(save,GameType.SURVIVAL,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel(save,settings,new WorldOptions(20261216L,true,false),
                        r -> r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL).createWorldDimensions());
                return;
            }
            if (mc.level==null || mc.player==null || mc.getSingleplayerServer()==null || mc.screen instanceof ReceivingLevelScreen) return;
            int t=++age;
            if (t%160==0) System.out.println("SITES-STATE "+phase+" "+t+" "+mc.screen);
            switch (phase) {
                case 0 -> { if (t>25) advance(mc,p->locate(p,true)); }
                case 1 -> {
                    if (t<65) return;
                    photo(mc,"empty");
                    advance(mc,p->{
                        var b=barrel(p);
                        check(b.getPersistentData().hasUUID("StudioPrint"),"No print before opening");
                        photo=b.getPersistentData().getUUID("StudioPrint");
                        var frames=p.level().getEntitiesOfClass(ItemFrame.class,new AABB(pos).inflate(10),e->photo.equals(PhotoCatalog.id(e.getItem())));
                        check(frames.size()==1 && !b.getPersistentData().getBoolean("Wiped"),"Incorrect wall");
                        p.openMenu(b);
                    });
                }
                case 2 -> {
                    if (t<6) return;
                    advance(mc,p->{
                        p.closeContainer();
                        var b=barrel(p);
                        boolean camera=false,held=false;
                        for (int i=0;i<b.getContainerSize();i++) {
                            if (b.getItem(i).is(ModItems.MEMORY_CAMERA.get())) camera=true;
                            if (photo.equals(PhotoCatalog.id(b.getItem(i)))) {
                                p.setItemInHand(InteractionHand.MAIN_HAND,b.removeItem(i,1));
                                held=true;
                            }
                        }
                        check(held && camera && b.getPersistentData().getBoolean("Wiped"),"Missing studio loot");
                    });
                }
                case 3 -> {
                    if (t==15) photo(mc,"wipe");
                    if (t<52) return;
                    photo(mc,"glass");
                    check(Viewer.wallFigures()>0,"Villager missing on client");
                    advance(mc,p->PhotoActions.open(p,p.getMainHandItem()));
                }
                case 4 -> {
                    if (t==31) photo(mc,"step");
                    if (t<68) return;
                    if (mc.screen instanceof PhotoScreen) mc.screen.onClose();
                    advance(mc,p->{
                        var f=Photos.current.album.get(photo);
                        var villagers=p.level().getEntitiesOfClass(Villager.class,new AABB(pos).inflate(12),
                                e->e.getPersistentData().hasUUID("OobOriginal"));
                        check(villagers.size()==1 && f.list("Live").isEmpty() && !f.data.getBoolean("FirstVisit"),"First release failed");
                        System.out.println("SITES-PORTRAIT frame=1 camera=true released="+villagers.size());
                    });
                }
                case 5 -> {
                    if (t<22) return;
                    photo(mc,"outside");
                    advance(mc,p->locate(p,false));
                }
                case 6 -> {
                    if (t<60) return;
                    photo(mc,"still");
                    advance(mc,p->{
                        var b=barrel(p);
                        check(b.getPersistentData().hasUUID("Witness"),"Absent before opening");
                        witness=b.getPersistentData().getUUID("Witness");
                        var v=(Villager)p.serverLevel().getEntity(witness);
                        check(v!=null && v.isNoAi() && v.isSilent(),"Not quiet");
                        p.openMenu(b);
                    });
                }
                case 7 -> {
                    if (t<10) return;
                    advance(mc,p->{
                        var b=barrel(p);
                        for (int i=0;i<b.getContainerSize();i++) if (b.getItem(i).is(ModItems.NIETZSCHE_FINGER.get())) {
                            p.setItemInHand(InteractionHand.MAIN_HAND,b.removeItem(i,1));
                            break;
                        }
                        p.closeContainer();
                    });
                }
                case 8 -> {
                    if (t<28) return;
                    photo(mc,"awake");
                    advance(mc,p->{
                        var v=(Villager)p.serverLevel().getEntity(witness);
                        check(p.getMainHandItem().is(ModItems.NIETZSCHE_FINGER.get()) && v!=null && !v.isNoAi() && !v.isSilent() &&
                                barrel(p).getPersistentData().getBoolean("Disturbed"),"Same witness failed to wake");
                        System.out.println("SITES-PASS same witness="+witness);
                    });
                }
                case 9 -> mc.stop();
            }
        } catch (Throwable e) {
            System.out.println("SITES-FAILED phase="+phase+" "+e);
            e.printStackTrace(); mc.stop();
        }
    }
}
