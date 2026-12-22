package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Isolated -PphotoClientTest fixture. Run the source with the real YSM release installed.
 * Only the resulting photograph crosses to the separate reader directory. */
@Mod.EventBusSubscriber(modid="abovethememe",value=Dist.CLIENT)
public final class AvatarTrial {
    static final String role=System.getenv("OOB_AVATAR");
    static final boolean source="source".equals(role);
    static final boolean automatic="1".equals(System.getenv("OOB_AVATAR_AUTO"));
    static final boolean skinTrial=System.getenv("OOB_AVATAR_SKIN")!=null;
    static final boolean extraTrial="1".equals(System.getenv("OOB_AVATAR_EXTRA"));
    static boolean checkedModel;
    static int frame;
    static boolean started;
    static volatile boolean done;
    static Photo film;
    static final ArrayList<Long> timings=new ArrayList<>();
    static long last,heap;
    static int wink,wave;
    static volatile byte[] background;
    @SubscribeEvent public static void render(net.minecraftforge.client.event.RenderLevelStageEvent e) {
        if (role==null || e.getStage()!=net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        if ("pasture".equals(role)) {
            if (frame>45 && frame<177) inspectPasture();
            return;
        }
        if ("smooth".equals(role)) {
            if (frame>58 && frame<160) inspectMotion();
            return;
        }
        if (source) {
            if (frame>=62 && frame<70 && background==null) {
                try (var src=Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
                    background=Viewer.exposure(src);
                }
            }
            return;
        }
        if (frame>90 && frame<=1290 || frame>1410 && frame<=1610) {
            var vm=Runtime.getRuntime();
            heap=Math.max(heap,vm.totalMemory()-vm.freeMemory());
            long now=System.nanoTime();
            if (last!=0) timings.add(now-last);
            last=now;
        }
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        var mc=Minecraft.getInstance();
        if (role==null || event.phase!=TickEvent.Phase.END || mc.getOverlay()!=null) return;
        if (done) { mc.stop();return; }
        if (!started) {
            if (mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
            if (!(mc.screen instanceof TitleScreen)) return;
            started=true;
            mc.options.pauseOnLostFocus=false;
            var settings=new LevelSettings("AvatarTest",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("AvatarQA-"+System.currentTimeMillis(),settings,new WorldOptions(4,false,false),
                    r -> r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).createWorldDimensions());
            return;
        }
        var server=mc.getSingleplayerServer();
        if (mc.level==null || mc.player==null || server==null || mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen) return;
        int t=++frame;
        boolean sample="sample".equals(role);
        if (source && t==310) FilmCapture.authorize(true);
        if (source && extraTrial && (t==170 || t==173)) {
            var action=Arrays.stream(mc.options.keyMappings)
                    .filter(k->k.getName().equals("key.yes_steve_model.extra_animation.1.desc"))
                    .findFirst().orElseThrow();
            action.setDown(t==170);
        }
        if (skinTrial) inspectSkin(mc,t);
        if (!skinTrial && automatic && "reader".equals(role) && t==87) {
            var actors=ghosts();
            checkedModel=actors.values().stream().anyMatch(a->a instanceof net.minecraft.world.entity.LivingEntity e && AvatarPlayer.ready(e));
            System.out.println("AVATAR-RENDERED "+checkedModel);
        }
        if (sample && t==76) mc.setScreen(null);
        if (!source && t==(sample?80:42)) mc.options.hideGui=true;
        if (sample && (t==72 || t==116 || t==150 || t==176 || t==200))
            Screenshot.grab(mc.gameDirectory,"sample-"+t+".png",mc.getMainRenderTarget(),s->{});
        if (source && t==30) mc.options.hideGui=true;
        if (source && t==70) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if (source && (t==208 || t==276) || !source && (t==87 || t==1300 || t==1330 || t==1360 || t==1390))
            Screenshot.grab(mc.gameDirectory,"avatar-"+t+".png",mc.getMainRenderTarget(),s->{});
        if ((t==1291 || t==1611) && !timings.isEmpty()) {
            timings.sort(null);
            int n=timings.size();
            System.out.println("AVATAR-"+(t==1291?"TIMES":"BASE")+" heapMiB="+(heap>>20)+" frames="+n+" p95="+timings.get(n*95/100)/1e6+" p99="+timings.get(n*99/100)/1e6+
                    " max="+timings.get(n-1)/1e6+" over50="+timings.stream().filter(v->v>50000000).count());
        }
        if (!source && t==1400) {
            AvatarPlayer.clear();
            timings.clear();
            last=heap=0;
        }
        server.execute(()->{
            try {
                if (server.getPlayerList().getPlayers().isEmpty() || done) return;
                var player=server.getPlayerList().getPlayers().get(0);
                if (skinTrial) skin(player,t);
                else if ("pasture".equals(role)) pasture(player,t);
                else if ("smooth".equals(role)) smooth(player,t);
                else if (source) capture(player,t); else if (sample) sample(player,t); else view(player,t);
            } catch (Throwable failure) { failure.printStackTrace();System.out.println("AVATAR-FAIL "+failure);done=true; }
        });
    }
    private static void require(boolean value,String why) { if (!value) throw new AssertionError(why); }
    private static void cmd(ServerPlayer p,String s) {
        p.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4),s);
    }
    // Run once with a skin provider and once from an empty instance with just the exported photograph.
    private static volatile byte[] liveSkin;
    private static void inspectSkin(Minecraft mc,int t) {
        if (source && t==84) {
            liveSkin=SkinExposure.capture(mc.player);
            var surface=FilmCapture.sample(mc.player);
            System.out.println("AVATAR-SKIN "+com.abovethememe.client.slice.PaperPlayer.surface(mc.player)
                    +" body="+(surface!=null && surface.body())+" faces="+(surface==null?0:surface.mesh().size()));
            FilmCapture.authorize(true);
        }
        if (!source && t==87) {
            var actor=ghosts().values().stream().filter(com.abovethememe.client.slice.PhotoDouble.class::isInstance)
                    .map(com.abovethememe.client.slice.PhotoDouble.class::cast).findFirst().orElseThrow();
            liveSkin=SkinExposure.capture(actor);
        }
    }
    private static void skin(ServerPlayer p,int t) throws Exception {
        var m=Photos.current;
        if (source && t==25) {
            p.getInventory().clearContent();
            p.getPersistentData().putInt("OobBefore",1);
            p.getPersistentData().putInt("OobAfter",1);
            p.connection.teleport(8.5,-60,8.5,180,0);
        }
        if (source && t==40 && "gear".equals(System.getenv("OOB_AVATAR_SKIN"))) {
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,new ItemStack(net.minecraft.world.item.Items.GOLDEN_HELMET));
        }
        if (source && t==85) {
            var lens=new PhotoLens(new Vec3(8.5,-58.38,5.2),0,10,.70,16.0/9);
            m.shoot(p,new ItemStack(ModItems.MEMORY_CAMERA.get()),true,null,background,lens);
            film=m.album.active.values().stream().filter(f->f.subjects.contains(p.getUUID())).findFirst().orElseThrow();
        }
        if (!source && t==20) {
            var data=PhotoPort.read(PhotoPort.folder().resolve("avatar.oobphoto"));
            film=m.album.get(data.getUUID("Id"));
            require(film!=null && !film.subjects.contains(p.getUUID()),"import to a different player");
            m.enter(p,film,null,false);
            m.seek(film,0);
        }
        if (!source && t==40) p.connection.teleport(film.dx+8.5,-60,5.2,0,10);
        if (t!=(source?142:96)) return;
        UUID who=film.subjects.iterator().next();
        var art=film.film.art();
        var body=FilmArt.read(art.getByteArray(FilmObjects.mobKey("minecraft:player",who)));
        require(liveSkin!=null && Arrays.equals(liveSkin,art.getByteArray("s/"+who)),"live skin != archived pixels");
        if (source) Files.copy(m.album.export(film),Path.of("avatar.oobphoto"),StandardCopyOption.REPLACE_EXISTING);
        if ("3d".equals(System.getenv("OOB_AVATAR_SKIN")) || "gear".equals(System.getenv("OOB_AVATAR_SKIN")))
            require(body!=null && body.shape()==FilmArt.PLAYER_BODY,"skin renderer lost 3D mesh");
        if ("gear".equals(System.getenv("OOB_AVATAR_SKIN")))
            require(body.ink().size()>=3,"body replacement lost helmet or held sword");
        System.out.println("AVATAR-PASS SKIN "+role+" "+AvatarData.hash(liveSkin)+" mesh="+(body==null?0:FilmPose.base(body).size()));
        done=true;
    }
    private static void capture(ServerPlayer p,int t) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        String who=p.getGameProfile().getName();
        if (t==25 || t==80) {
            p.getInventory().clearContent();
            p.getPersistentData().putInt("OobBefore",1);
            p.getPersistentData().putInt("OobAfter",1);
            sl.setDayTime(1000);
            sl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,m.server);
            if (t==25) {
                p.connection.teleport(8.5,-60,5.2,0,10);
                cmd(p,"fill 7 -61 7 9 -61 20 minecraft:oak_planks");
                for (int x:new int[]{6,10}) for (int z:new int[]{8,12,16,20}) {
                    cmd(p,"setblock "+x+" -60 "+z+" minecraft:spruce_fence");
                    cmd(p,"setblock "+x+" -59 "+z+" minecraft:lantern");
                }
                for (int x:new int[]{3,13}) for (int z:new int[]{10,16,22}) {
                    cmd(p,"fill "+(x-2)+" -57 "+(z-2)+" "+(x+2)+" -55 "+(z+2)+" minecraft:cherry_leaves[persistent=true]");
                    cmd(p,"fill "+(x-1)+" -54 "+(z-1)+" "+(x+1)+" -54 "+(z+1)+" minecraft:cherry_leaves[persistent=true]");
                    cmd(p,"fill "+x+" -60 "+z+" "+x+" -56 "+z+" minecraft:cherry_log");
                    cmd(p,"setblock "+(x<8?5:11)+" -60 "+(z-1)+" minecraft:pink_tulip");
                }
            } else p.connection.teleport(8.5,-60,8.5,180,0);
            if (automatic) {
                try (var models=Files.list(PhotoPort.folder().resolve("models"))) {
                    require(models.findAny().isEmpty(),"auto test requires an empty manual model directory");
                }
            }
            String name=System.getenv().getOrDefault("OOB_AVATAR_NAME","mowei_softsmile.zip");
            String start="ysm model set "+who+" ";
            if (automatic) {
                var dispatcher=p.getServer().getCommands().getDispatcher();
                var parse=dispatcher.parse(start,p.createCommandSourceStack().withPermission(4));
                var ids=dispatcher.getCompletionSuggestions(parse).get(2,java.util.concurrent.TimeUnit.SECONDS).getList().stream()
                        .map(s->s.getText()).filter(id->id.contains("mowei_softsmile")).toList();
                System.out.println("AVATAR-OPTIONS "+ids);
                if (!ids.isEmpty()) name=ids.get(0);
            }
            cmd(p,start+com.mojang.brigadier.arguments.StringArgumentType.escapeIfRequired(name.replace("\"",""))+" -");
        }
        if (t==105) System.out.println("AVATAR-INFO "+PhotoPort.avatar(p).getString("model_id"));
        if (t>=130 && t<164) {
            p.connection.teleport(8.5,-60,18.4-(t-130)*.30,180,0);
            p.setSprinting(true);
            p.setOnGround(true);
        }
        if (t==165) p.setSprinting(false);
        if (t==192) cmd(p,"ysm play "+who+" snow_wink");
        if (t==250) cmd(p,"ysm play "+who+" moon_wave");
        if (t==315) {
            require(background!=null,"missing landscape exposure");
            var lens=new PhotoLens(new Vec3(8.5,-58.38,5.2),0,10,.70,16.0/9);
            m.shoot(p,new ItemStack(ModItems.MEMORY_CAMERA.get()),true,null,background,lens);
            require(m.inside(p)==null && p.level()==m.server.overworld(),"shutter took the player");
            film=m.album.active.values().stream().filter(f->f.subjects.contains(p.getUUID()) &&
                    f.data.getLong("Taken")==m.now()).findFirst().orElseThrow();
        }
        if (t==346) {
            var data=film.data.getCompound(AvatarData.KEY);
            var keys=new TreeSet<String>();
            for (String key:data.getAllKeys()) keys.addAll(data.getCompound(key).getCompound("Clips").getAllKeys());
            System.out.println("AVATAR-SOURCE "+keys+" size="+film.avatarBytes+" duration="+film.before()+"+"+film.end);
            require(keys.containsAll(List.of("run","+snow_wink","+moon_wave","idle")),"missing tracks "+keys);
            if (extraTrial) require(keys.contains("+extra1"),"extra animation binding");
            require(film.end>0 && film.before()>=200,"window");
            var file=m.album.export(film);
            Files.copy(file,Path.of("avatar.oobphoto"),StandardCopyOption.REPLACE_EXISTING);
            // Keep the original for round-trip tests. The ten-second demo opens mid-wave.
            int zero=cue("+moon_wave",23)+200;
            var paper=PhotoReel.cut(film,-200,0);
            var strip=m.album.get(PhotoPort.tag(paper).getUUID("OobWindowId"));
            var copy=strip.data.copy();
            copy.putString("Title","墨尾 · 樱花道上的招手");
            copy.putInt("DayTime",1000);
            copy.putInt("Before",zero);
            copy.putInt("After",200-zero);
            copy.putInt("End",200-zero);
            for (String key:List.of("Frames","Changes")) for (var t0:copy.getList(key,10)) {
                var row=(CompoundTag)t0;
                row.putInt("T",row.getInt("T")-zero);
            }
            for (var col:copy.getList("Chunks",10)) ((CompoundTag)col).putInt("BaseTime",-zero);
            var demo=new Photo(copy,0);
            require(demo.end+demo.before()==200 && !FrameHistory.poses(demo).isEmpty(),"empty demo");
            Files.copy(m.album.export(demo),Path.of("sample.oobphoto"),StandardCopyOption.REPLACE_EXISTING);
            System.out.println("AVATAR-PASS SOURCE "+file);
            done=true;
        }
    }
    private static int cue(String name,int offset) {
        return film.frames.entrySet().stream().filter(e->e.getValue().stream().anyMatch(v->name.equals(v.getString(AvatarData.ACTION))))
            .findFirst().orElseThrow().getKey()+offset;
    }
    // Count actual changes in the rendered old photo, separately from raw GPU frames.
    static final Set<Double> places=new HashSet<>(),items=new HashSet<>(),paused=new HashSet<>();
    static final Set<Float> steps=new HashSet<>(),lids=new HashSet<>(),angles=new HashSet<>();
    static int movingFrames;
    static net.minecraft.core.BlockPos box;
    private static Map<?,?> ghosts() {
        try { return (Map<?,?>)field("ghosts"); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
    private static Object field(String name) throws Exception {
        var f=Viewer.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }
    private static void inspectMotion() {
        try {
            var figures=(Map<?,?>)field("ghosts");
            if (figures.isEmpty()) return;
            var actor=(net.minecraft.world.entity.LivingEntity)figures.values().iterator().next();
            var head=(PhotoPlayhead)field("timeline");
            if (frame>=147) { paused.add(actor.getX());return; }
            if (head.playing() && head.frame>=-106 && head.frame< -86) {
                movingFrames++;
                places.add(actor.getX());
                steps.add(actor.walkAnimation.position(AvatarPlayer.partial(actor)));
                angles.add(actor.yBodyRot);
            }
            if (box!=null && Minecraft.getInstance().level.getBlockEntity(box) instanceof
                    net.minecraft.world.level.block.entity.ChestBlockEntity chest) lids.add(chest.getOpenNess(1));
            for (var transfer:(List<?>)field("transfers")) {
                var at=transfer.getClass().getDeclaredMethod("at",double.class);
                at.setAccessible(true);
                var prop=at.invoke(transfer,head.frame);
                var point=prop.getClass().getDeclaredMethod("point");
                point.setAccessible(true);
                items.add(((Vec3)point.invoke(prop)).y);
            }
        } catch (Exception bad) { throw new AssertionError(bad); }
    }
    private static final int[] starts={-17998,-96,17964};
    private static final int[] draws=new int[3],sheepDraws=new int[3];
    private static final List<Set<Float>> legs=List.of(new HashSet<>(),new HashSet<>(),new HashSet<>());
    private static final List<Set<Float>> pigSteps=List.of(new HashSet<>(),new HashSet<>(),new HashSet<>());
    private static final List<Set<Vec3>> people=List.of(new HashSet<>(),new HashSet<>(),new HashSet<>());
    private static final Set<Vec3> walkingSheep=new HashSet<>();
    private static final List<Set<Vec3>> pigs=List.of(new HashSet<>(),new HashSet<>(),new HashSet<>());
    private static void inspectPasture() {
        try {
            var head=(PhotoPlayhead)field("timeline");
            if (!head.playing()) return;
            for (int i=0;i<starts.length;i++) if (head.frame>=starts[i] && head.frame<starts[i]+20) {
                draws[i]++;
                for (var actor:((Map<?,?>)field("ghosts")).values()) {
                    var past=(com.abovethememe.client.slice.PhotoDouble)actor;
                    people.get(i).add(past.position());
                    var renderer=Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(past);
                    if (renderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer player)
                        legs.get(i).add(player.getModel().rightLeg.xRot);
                }
                for (var actor:((Map<?,?>)field("animals")).values()) {
                    if (actor instanceof net.minecraft.world.entity.animal.Pig pig) {
                        pigs.get(i).add(pig.position());
                        var walk=pig.walkAnimation;
                        float part=AvatarPlayer.partial(pig);
                        if (walk.speed(part)>.01f) pigSteps.get(i).add(walk.position(part));
                    }
                    if (actor instanceof net.minecraft.world.entity.animal.Sheep sheep) {
                        sheepDraws[i]++;
                        if (i==0) walkingSheep.add(sheep.position());
                    }
                }
            }
        } catch (Exception bad) { throw new AssertionError(bad); }
    }
    private static void pasture(ServerPlayer p,int t) throws Exception {
        var m=Photos.current;
        if (t==20) {
            var data=PhotoPort.read(PhotoPort.folder().resolve("avatar.oobphoto"));
            film=m.album.get(data.getUUID("Id"));
            require(film!=null && film.before()==18000 && film.end==18000,"long import");
            m.enter(p,film,null,false);
        }
        if (t==42) p.connection.teleport(film.dx+8.5,-60,film.dz+.6,0,8);
        for (int i=0;i<starts.length;i++) if (t==55+i*43) {
            m.seek(film,starts[i]);
            film.playing=true;
        }
        if (t==177) {
            for (int i=0;i<starts.length;i++) {
                System.out.println("AVATAR-PASTURE t="+starts[i]+" frames="+draws[i]+" player="+people.get(i).size()
                        +" pig="+pigs.get(i).size()+" sheep="+sheepDraws[i]+" legAngles="+legs.get(i).size()
                        +" pigSteps="+pigSteps.get(i).size());
                require(legs.get(i).size()>draws[i]*.8 && pigSteps.get(i).size()>draws[i]*.85,
                        "Feet sliding in pasture segment "+i);
                require(draws[i]>20 && people.get(i).size()>draws[i]*.85 && pigs.get(i).size()>draws[i]*.85
                        && (i<2?sheepDraws[i]>draws[i]*.85:sheepDraws[i]==0),"pasture playback "+i);
            }
            System.out.println("AVATAR-SHEEP first="+walkingSheep.size());
            require(walkingSheep.size()>draws[0]*.85,"sheep motion not interpolated");
            require(film.residents.values().stream().anyMatch(e->e instanceof net.minecraft.world.entity.animal.Sheep),
                    "live sheep missing");
            System.out.println("AVATAR-PASS PASTURE");
            done=true;
        }
    }
    private static void smooth(ServerPlayer p,int t) throws Exception {
        var m=Photos.current;
        if (t==20) {
            var data=PhotoPort.read(PhotoPort.folder().resolve("avatar.oobphoto"));
            film=m.album.get(data.getUUID("Id"));
            require(film!=null,"old photo missing");
            m.enter(p,film,null,false);
            box=film.toWorld(net.minecraft.core.BlockPos.of(film.frames.get(-64).get(0).getLong("Lid")));
            m.seek(film,-106);
        }
        if (t==42) p.connection.teleport(film.dx+10.5,-60,film.dz+1.5,0,9);
        if (t==60) film.playing=true;
        if (t==140) { film.playing=false;m.seek(film,-101); }
        if (t==161) {
            System.out.println("AVATAR-FRAMES rendered="+movingFrames+" positions="+places.size()+" strides="+steps.size()+
                    " angles="+angles.size()+" lid="+lids.size()+" exchange="+items.size()+" paused="+paused.size());
            require(movingFrames>20 && places.size()>movingFrames*.85 && steps.size()>movingFrames*.85 &&
                    angles.size()>4 && lids.size()>8 && items.size()>12 && paused.size()==1,"motion continuity");
            System.out.println("AVATAR-PASS SMOOTH");
            done=true;
        }
    }
    private static void sample(ServerPlayer p,int t) throws Exception {
        var m=Photos.current;
        if (t==20) {
            var data=PhotoPort.read(PhotoPort.folder().resolve("avatar.oobphoto"));
            film=m.album.get(data.getUUID("Id"));
            require(film!=null && film.avatarBytes>0 && film.before()+film.end==200,"demo import");
            m.seek(film,0);
            PhotoActions.open(p,PhotoCatalog.paper(film.card()));
        }
        if (t==80) m.enter(p,film,null,false);
        if (t==95) p.connection.teleport(film.dx+8.5,-60,film.dz+5.2,0,10);
        if (t==118) m.seek(film,cue("+snow_wink",16));
        if (t==151) m.seek(film,-film.before()+37);
        if (t==177) { m.seek(film,0);p.connection.teleport(film.dx+5.5,-60,film.dz+8.5,-90,10); }
        if (t==202) {
            System.out.println("AVATAR-PASS DEMO "+film.before()+"+"+film.end);
            done=true;
        }
    }
    private static void view(ServerPlayer p,int t) throws Exception {
        var m=Photos.current;
        if (t==20) {
            var data=PhotoPort.read(PhotoPort.folder().resolve("avatar.oobphoto"));
            film=m.album.get(data.getUUID("Id"));
            require(film!=null && film.avatarBytes>0,"portable import");
            Scene.reset(film,m.studio());
            m.enter(p,film,null,false);
            wink=cue("+snow_wink",16);wave=cue("+moon_wave",23);
            m.seek(film,wave);
        }
        if (t==40) p.connection.teleport(film.dx+8.5,-60,film.dz+5.2,0,10);
        if (automatic && t==90) {
            require(checkedModel && !PhotoPort.ysm(),"reader must draw the imported rig without YSM");
            m.seek(film,wink);
        }
        if (!automatic && t>=90 && t<=1290 && (t-90)%200==0) { m.seek(film,-200);film.playing=true; }
        if (t==1291) { film.playing=false;m.seek(film,wink); }
        if (t==1310) { m.seek(film,wave);p.connection.teleport(film.dx+5.5,-60,film.dz+8.5,-90,10); }
        if (t==1340) p.connection.teleport(film.dx+8.5,-60,film.dz+11.5,180,10);
        if (t==1370) p.connection.teleport(film.dx+8.5,-60,film.dz+5.2,0,10);
        if (t==1410) { m.seek(film,-200);film.playing=true; }
        if (t==1612 || automatic && t==108) {
            film.playing=false;
            var strip=PhotoReel.cut(film,wave,wave+15);
            require(!strip.isEmpty() && PhotoReel.gap(film,wave),"cut");
            var reel=m.album.get(PhotoPort.tag(strip).getUUID("OobWindowId"));
            require(reel!=null && reel.avatarBytes>0 && !reel.data.getCompound(AvatarData.KEY).getAllKeys().isEmpty(),"strip model");
            require(reel.frames.containsKey(0) && reel.frames.get(0).stream().anyMatch(r->"+moon_wave".equals(r.getString(AvatarData.ACTION)) &&
                    r.getInt(AvatarData.AGE)>=23),"initial phase");
            var again=PhotoPort.read(m.album.export(reel)).getCompound(AvatarData.KEY);
            var group=again.getCompound(again.getAllKeys().iterator().next());
            require(group.getCompound("Clips").contains("+moon_wave") && !group.getCompound("Clips").contains("+snow_wink"),"cut scope");
            System.out.println("AVATAR-PASS READER "+reel.avatarBytes);
            done=true;
        }
    }
}
