package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

/** Optional normal-speed run. Never compiled into a regular client, jar or short GameTest run. */
@Mod.EventBusSubscriber(modid="abovethememe",value=Dist.CLIENT)
public final class PhotoDurationGameTest {
    private static final String save="PhotoDurationQA-"+System.currentTimeMillis();
    private static final boolean restart="1".equals(System.getenv("OOB_PHOTO_RESTART"));
    private static volatile int stage;
    private static int delay;
    private static boolean started;
    private static final String replay=System.getenv("OOB_REPLAY_PHOTO");
    private static volatile boolean ready,done;
    private static final BlockPos door=new BlockPos(12,-60,9);
    private static final Set<Integer> changes=Set.of(-18001,-18000,-17999,-2,0,2,5999,6000,17999,18000,18001);
    private static long shutter,wall;
    private static UUID id;
    private static final List<String> errors=new ArrayList<>();
    private static int settle;
    @SubscribeEvent public static void render(net.minecraftforge.client.event.RenderLevelStageEvent e) {
        if (PhotoPasture.posed && PhotoPasture.backdrop==null &&
                e.getStage()==net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL && ++settle>45) {
            try (var image=net.minecraft.client.Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
                PhotoPasture.backdrop=Viewer.exposure(image);
            }
        }
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        var mc=Minecraft.getInstance();
        if (event.phase!=TickEvent.Phase.END || mc.getOverlay()!=null) return;
        if (done) { mc.stop(); return; }
        if (stage==1) {
            stage=2;
            mc.level.disconnect();
            mc.clearLevel(new TitleScreen());
            return;
        }
        if (stage==2) {
            if (mc.screen instanceof TitleScreen && mc.getSingleplayerServer()==null && ++delay>=20) {
                stage=3;
                mc.createWorldOpenFlows().loadLevel(mc.screen,save);
            }
            return;
        }
        if (stage==3 && (mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen ||
                mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen)) {
            // Only reopening the fresh test world above.
            for (var child:mc.screen.children()) if (child instanceof net.minecraft.client.gui.components.Button button && button.active) {
                button.onPress();
                break;
            }
            return;
        }
        if (!started) {
            if (mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
            if (!(mc.screen instanceof TitleScreen)) return;
            started=true;
            mc.options.pauseOnLostFocus=false;
            mc.options.framerateLimit().set(30);
            var settings=new LevelSettings("PhotoDurationQA",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(save,settings,new WorldOptions(4,false,false),
                    r -> r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).createWorldDimensions());
        }
        if (mc.level!=null && mc.player!=null && mc.screen==null && mc.player.tickCount>50) {
            if (stage==3) stage=4;
            ready=true;
        }
    }
    private static void testClock(Photos m) {
        m.history.timing=new PhotoHistoryTiming();
        // Only the new disposable PhotoDurationQA world calls this. A Dayun
        // ambush can otherwise displace the tripod halfway through the recording.
        com.abovethememe.config.ServerConfig.ENABLE_DAYUN_ANOMALY.set(false);
        if (PhotoPasture.enabled) com.abovethememe.config.ServerConfig.MADUBIAO_ENABLED.set(false);
        if ("1".equals(System.getenv("OOB_PHOTO_FAST"))) {
            var server=m.server;
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"tick rate 60");
        }
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void change(TickEvent.ServerTickEvent e) {
        if (!ready || done || e.phase!=TickEvent.Phase.END || Photos.current==null) return;
        var m=Photos.current;
        var sl=m.server.overworld();
        if (sl.players().isEmpty() || !"PhotoDurationQA".equals(m.server.getWorldData().getLevelName())) return;
        if (replay!=null) {
            if (shutter==0) {
                id=UUID.fromString(replay);
                shutter=m.now();
                System.out.println("DURATION-REOPEN id="+id);
            }
            return;
        }
        if (shutter==0) {
            testClock(m);
            var p=sl.players().get(0);
            if (PhotoPasture.enabled) {
                if (!PhotoPasture.posed) PhotoPasture.build(sl,p);
                if (PhotoPasture.backdrop==null) return;
                PhotoPasture.start(sl,p);
            } else {
                p.connection.teleport(10.5,-60,4.5,0,0);
                var sheep=EntityType.SHEEP.create(sl);
                sheep.moveTo(10.5,-60,10.5,0,0);
                sheep.setNoAi(true);
                sl.addFreshEntity(sheep);
            }
            sl.setBlock(door,Blocks.OAK_TRAPDOOR.defaultBlockState(),2);
            shutter=m.now()+18100;
            wall=System.nanoTime();
            System.out.println("DURATION-BEGIN tick="+m.now()+" shutter="+shutter);
        }
        int delta=(int)(m.now()-shutter);
        if (PhotoPasture.enabled) PhotoPasture.move(sl,sl.players().get(0),delta);
        if (changes.contains(delta)) {
            sl.setBlock(door,sl.getBlockState(door).cycle(TrapDoorBlock.OPEN),2);
            System.out.println("DURATION-DOOR t="+delta+" open="+sl.getBlockState(door).getValue(TrapDoorBlock.OPEN));
        }
    }
    private static void check(boolean ok,String what) {
        if (!ok) { errors.add(what); System.out.println("DURATION-MISMATCH "+what); }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void inspect(TickEvent.ServerTickEvent e) {
        if (!ready || done || e.phase!=TickEvent.Phase.END || shutter==0 || Photos.current==null) return;
        var m=Photos.current;
        var sl=m.server.overworld();
        // Reopen a fully recorded file independently of the elapsed time in the new world.
        int t=replay==null?(int)(m.now()-shutter):18010;
        if (t%1200==0) System.out.println("DURATION-PROGRESS t="+t+" age="+m.history.age+" seconds="+(System.nanoTime()-wall)/1000000000);
        if (t<0) return;
        try {
            if (t==0) {
                var player=sl.players().get(0);
                if (!PhotoPasture.enabled) player.connection.teleport(10.5,-60,4.5,0,0);
                var camera=new ItemStack(ModItems.MEMORY_CAMERA.get());
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,camera);
                if (PhotoPasture.enabled) m.shoot(player,camera,true,null,PhotoPasture.backdrop,PhotoPasture.tripod);
                else m.shoot(player,camera,false,null);
                id=m.album.active.values().stream().filter(f->f.data.getLong("Taken")==shutter && m.origin.equals(f.data.getUUID("Origin"))).findFirst().orElseThrow().id;
            }
            if (PhotoPasture.enabled && t==0) {
                var player=sl.players().get(0);
                var shot=m.album.get(id);
                check(m.inside(player)==null && shot.subjects.contains(player.getUUID()) &&
                        FrameHistory.poses(shot).stream().anyMatch(raw->player.getUUID().equals(((net.minecraft.nbt.CompoundTag)raw).getUUID("Key"))),
                        "player missing from source or shutter");
            }
            if (stage==4) {
                testClock(m);
                var resumed=m.album.get(id);
                check(resumed!=null && resumed.end>=6000 && resumed.end<=t &&
                        (resumed.frames.containsKey(-18000) || resumed.frames.containsKey(-17999)),"history after restart");
                System.out.println("DURATION-RESUMED t="+t+" end="+resumed.end+" first="+resumed.frames.firstKey());
                stage=5;
            }
            if (t!=0 && t!=6000 && t!=18000 && t!=18010) return;
            Photo f=m.album.get(id);
            check(f.before()==18000 && f.end==Math.min(t,18000) && f.time==0,"exposure at "+t);
            var recorded=new TreeSet<Integer>();
            f.changes.forEach((at,rows)->{
                for (var row:rows) if (row.getLong("Pos")==door.asLong()) recorded.add(at);
            });
            var expected=new TreeSet<Integer>();
            for (int at:changes) if (at>=-18000 && at<=Math.min(18000,t)) expected.add(at);
            check(recorded.equals(expected),"door at "+t+" -> "+recorded);
            check(f.loaded.isEmpty(),"dormant chunk at "+t);
            m.seek(f,50000);
            check(f.time==Math.min(t,18000),"future at "+t);
            m.seek(f,0);
            System.out.println("DURATION-OBSERVED t="+t+" end="+f.end+" events="+recorded+" frames="+f.frames.size());
            if (t==0 && f.frames.isEmpty()) throw new IllegalStateException("Test scene missing from shutter");
            if (t==6000 && restart && stage==0) {
                ready=false;
                stage=1;
            }
            if (t==18010) {
                Scene.load(f,m.studio(),f.key(door));
                for (int at:new int[]{-18000,-17999,0,5999,6000,18000,-2,0}) {
                    m.seek(f,at);
                    boolean open=changes.stream().filter(i->i<=at).count()%2==1;
                    check(m.studio().getBlockState(f.toWorld(door)).getValue(TrapDoorBlock.OPEN)==open,"play at "+at);
                }
                Scene.retire(f,m.studio(),Set.of());
                if (restart) {
                    check(stage==5 && f.frames.firstKey()<=-17999 && f.frames.lastKey()>=17999,"missing boundaries");
                    check(f.frames.keySet().stream().allMatch(at->at>=-18000 && at<=18000),"samples outside recording");
                    for (int at=f.frames.firstKey();at<=18000;at+=2) if (!f.frames.containsKey(at))
                        check(at>=6000 && at<=6100,"unexpected missing sample "+at);
                } else check(f.frames.size()>=17999,"missing player samples");
                if (PhotoPasture.enabled) f.data.putString("Title","牧场半小时");
                var file=m.album.export(f);
                var portable=new Photo(PhotoPort.read(file),0);
                check(portable.frames.size()==f.frames.size() && portable.end==18000 && portable.before()==18000,"partial export");
                if (PhotoPasture.enabled) PhotoPasture.inspect(portable,file);
                if (replay!=null)
                    System.out.println("DURATION-REPLAY-END frames="+portable.frames.size()+" events="+recorded+" errors="+errors);
                else System.out.println("DURATION-END ticks="+(t+18100)+" seconds="+(System.nanoTime()-wall)/1000000000+" errors="+errors);
                if (m.history.timing instanceof PhotoHistoryTiming report) report.flush();
                done=true;
            }
        } catch (Exception | AssertionError ex) { ex.printStackTrace(); System.out.println("DURATION-FAILED "+ex); done=true; }
    }
}
