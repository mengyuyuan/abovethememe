package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;

/** Isolated changing-weather exposure. No settings or times in a user's world are touched. */
final class SkyTest {
    private static volatile int phase=-2;
    private static int previous,wait,launch,blast;
    private static Sheep subject;
    private static Photo film;
    private static Object playing;
    private static int blasts,thunder;
    static void sound(String name) {
        if (phase<6 || !PhotoSky.active()) return;
        if ("minecraft:entity.generic.explode".equals(name)) blasts++;
        if ("minecraft:entity.lightning_bolt.thunder".equals(name)) thunder++;
    }
    private static void check(boolean valid,String msg) {
        if (!valid) throw new AssertionError("SKY-FAIL "+phase+" "+msg);
    }
    static void tick(Minecraft mc,int tick) {
        if (tick>720 || phase>=12) {
            System.out.println(phase==12?"SKY-PASS":"SKY-FAIL stopped in "+phase);
            mc.stop();
            return;
        }
        int step=phase;
        if (step!=previous) { previous=step;wait=0; }
        int time=++wait;
        if (time==17) mc.getToasts().clear();
        if (step==8 && time==25) {
            var server=mc.getSingleplayerServer();
            server.execute(()->{
                var resume=new CompoundTag();
                resume.putUUID("Id",film.id); resume.putBoolean("Playing",true);
                PhotoActions.request(server.getPlayerList().getPlayers().get(0),"play",resume);
            });
        }
        if (step==8 && time==34 && playing!=null) {
            try {
                var held=PhotoRain.class.getDeclaredField("held");
                held.setAccessible(true);
                check(!held.getBoolean(playing) && mc.getSoundManager().isActive((PhotoRain)playing),"channel did not resume");
                System.out.println("SKY-RESUMED same channel");
            } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        }
        if (time==24 && step>=6) {
            try {
                var field=Viewer.class.getDeclaredField("clock");
                field.setAccessible(true);
                var packet=(CompoundTag)field.get(null);
                var state=PhotoWeather.sample(packet.getLongArray(PhotoWeather.KEY),packet.getInt("Time"));
                var audio=PhotoRain.class.getDeclaredField("loop");
                audio.setAccessible(true);
                var loop=(PhotoRain)audio.get(null);
                boolean active=loop!=null && mc.getSoundManager().isActive(loop);
                var held=PhotoRain.class.getDeclaredField("held");
                held.setAccessible(true);
                System.out.println("SKY-VIEW step="+step+" at="+packet.getInt("Time")+" levelDay="+mc.level.getDayTime()
                        +" levelRain="+mc.level.getRainLevel(1)+" state="+state+" active="+active+" held="+(loop!=null && held.getBoolean(loop)));
                if (step<=9) {
                    check(state!=null && state.day()==15500 && mc.level.getDayTime()==15500 && mc.level.dayTime()==15500 && mc.level.getRainLevel(1)>.98,
                            "recorded storm absent");
                    check(PhotoSky.type(packet.getIntArray(PhotoWeather.GRID),mc.player.getBlockX(),mc.player.getBlockZ())==1,
                            "print inherited void biome");
                }
                if (step==7) {
                    if (mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER)>0 &&
                            mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.WEATHER)>0)
                        check(loop!=null,"no rain loop");
                    if (active) playing=loop;
                }
                if (step==8 && playing!=null) check(playing==loop && held.getBoolean(loop),"rain channel did not freeze");
                if (step==10) check(state!=null && mc.level.getDayTime()==6000 && mc.level.dayTime()==6000 && mc.level.getRainLevel(1)==0 && loop==null,
                        "storm remained after seek");
                if (step==10) {
                    System.out.println("SKY-ACCENTS blasts="+blasts+" thunder="+thunder);
                    if (playing!=null) check(blasts==1 && thunder==1,"lost or repeated seek audio");
                }
                if (step==11) check(!PhotoSky.active() && state!=null && state.rain()>.98f && mc.level.getRainLevel(1)==0
                        && mc.level.getDayTime()==6000 && mc.screen instanceof PhotoScreen,"sky leaked into other dimension");
                Screenshot.grab(mc.gameDirectory,"sky-"+step+".png",mc.getMainRenderTarget(),msg->{});
            } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        }
        if (time<36) return;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            if (phase!=step) return;
            try {
                advance(server.getPlayerList().getPlayers().get(0));
                System.out.println("SKY-STEP "+phase+(film==null?"":" time="+film.time+" markers="+film.markers));
                phase++;
            } catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }
    private static int cue(String kind) {
        for (var e:film.cues.entrySet()) for (var row:e.getValue()) if (kind.equals(row.getString("Cue"))) return e.getKey();
        throw new AssertionError("Missing "+kind);
    }
    private static void advance(ServerPlayer p) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        var packet=new CompoundTag();
        if (film!=null) packet.putUUID("Id",film.id);
        switch (phase) {
            case -2 -> {
                sl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,m.server);
                sl.setDayTime(23000);
                meadow(sl);
                p.connection.teleport(8.5,-60,5.5,0,8);
                subject=EntityType.SHEEP.create(sl);
                subject.moveTo(8.5,-60,10.6,110,0);
                subject.yBodyRot=110; subject.setYHeadRot(110); subject.setNoAi(true);
                sl.addFreshEntity(subject);
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",1);
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            }
            case -1 -> sl.setDayTime(6000);
            case 0 -> PhotoActions.begin(p,p.getMainHandItem(),false,null);
            case 1 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(subject.getUUID())).findFirst().orElseThrow();
                check(film.data.getByteArray("Print").length==4*PhotoCatalog.BYTES,"missing exposure");
                film.data.putString("Title","雨过村口");
                p.getInventory().selected=4;
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(4));
                sl.setDayTime(12500);
                sl.setWeatherParameters(0,1200,true,true);
            }
            case 2 -> {
                sl.setDayTime(15500);
                sl.setRainLevel(1); sl.setThunderLevel(.7f);
                sl.broadcastEntityEvent(subject,(byte)10);
                var arrow=EntityType.ARROW.create(sl);
                arrow.setPos(5.8,-58.95,9.5); arrow.setOwner(p);
                arrow.shoot(1,.29,0,.68f,0);
                sl.addFreshEntity(arrow);
                sl.playSound(null,arrow.blockPosition(),net.minecraft.sounds.SoundEvents.ARROW_SHOOT,
                        net.minecraft.sounds.SoundSource.PLAYERS,1,1);
            }
            case 3 -> {
                var bolt=EntityType.LIGHTNING_BOLT.create(sl);
                bolt.setVisualOnly(true); bolt.setPos(6.5,-60,12.5);
                sl.addFreshEntity(bolt);
                sl.explode(null,10.75,-59.25,9.5,1f,Level.ExplosionInteraction.NONE);
                var item=new ItemEntity(sl,10.65,-59,9.5,new ItemStack(Items.COPPER_INGOT,2));
                item.setDeltaMovement(-.07,.24,-.01); sl.addFreshEntity(item);
                sl.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME,10.75,-59,9.5,18,.4,.55,.25,.04);
            }
            case 4 -> {
                sl.setDayTime(6000);
                sl.setWeatherParameters(1200,0,false,false);
                sl.setRainLevel(0); sl.setThunderLevel(0);
            }
            case 5 -> {
                launch=cue("Launch"); blast=cue("Burst");
                check(cue("Bolt")==blast && cue("Graze")==launch && cue("Impact")>launch && cue("Drop")==blast,"signals");
                m.seek(film,launch+4);
                m.enter(p,film,new Vec3(8.5,-60,5.5),false);
            }
            case 6 -> {
                check(m.inside(p)==film && sl.getDayTime()==6000 && sl.getRainLevel(1)==0,"server time leaked");
                packet.putInt("Speed",1);
                PhotoActions.request(p,"speed",packet);
            }
            case 7 -> {
                check(film.time>launch+4 && film.time<blast,"quarter speed");
                packet.putBoolean("Playing",false);
                PhotoActions.request(p,"play",packet);
            }
            case 8 -> {
                packet.putInt("Time",blast);
                PhotoActions.request(p,"seek",packet);
            }
            case 9 -> {
                packet.putInt("Time",0);
                PhotoActions.request(p,"seek",packet);
                for (Entity e:m.studio().getAllEntities()) check(!(e instanceof LightningBolt) && !PropHistory.eligible(e),
                        "weather replay created a real entity");
            }
            case 10 -> {
                m.leave(p,film);
                m.seek(film,launch+4);
                var paper=PhotoCatalog.paper(film.card());
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,paper);
                PhotoActions.open(p,paper);
            }
            case 11 -> {
                var path=m.album.export(film);
                var read=new Photo(PhotoPort.read(path),90);
                var out=new CompoundTag();
                read.time=launch+4;
                read.weather.window(read,PhotoLens.from(read).eye(),out);
                var at=PhotoWeather.sample(out.getLongArray(PhotoWeather.KEY),read.time);
                check(at!=null && at.day()==15500 && at.rain()>.98 && read.markers.containsKey(blast),"portable weather");
                check(read.markers.equals(film.markers),"labels changed after export");
                var bytes=new java.io.ByteArrayOutputStream();
                NbtIo.write(out,new java.io.DataOutputStream(bytes));
                System.out.println("SKY-FILE "+path.toAbsolutePath()+" launch="+launch+" blast="+blast+" weather-nbt="+bytes.size()
                        +" track-longs="+read.list(PhotoWeather.KEY).getCompound(0).getLongArray("Keys").length);
                subject.discard();
            }
        }
    }
    private static void at(ServerLevel sl,int x,int y,int z,Block block) {
        sl.setBlock(new BlockPos(x,y-60,z),block.defaultBlockState(),2);
    }
    private static void meadow(ServerLevel sl) {
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            at(sl,x,-1,z,Blocks.GRASS_BLOCK);
            if (z>=8 && z<=14 && (x*3+z*7)%11==0 && (x<7 || x>9))
                at(sl,x,0,z,x%2==0?Blocks.OXEYE_DAISY:Blocks.POPPY);
            if (z==14) at(sl,x,0,z,Blocks.OAK_FENCE);
        }
        for (int x:new int[]{2,13}) {
            for (int y=0;y<5;y++) at(sl,x,y,13,Blocks.OAK_LOG);
            for (int y=3;y<=6;y++) for (int i=-2;i<=2;i++) for (int j=-2;j<=2;j++)
                if (Math.abs(i)+Math.abs(j)+Math.max(0,y-4)<=3 && (i!=0 || j!=0 || y>4))
                    sl.setBlock(new BlockPos(x+i,y-60,13+j),Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true),2);
        }
        for (int x:new int[]{5,11}) {
            for (int y=0;y<3;y++) at(sl,x,y,10,Blocks.SPRUCE_FENCE);
            at(sl,x,3,10,Blocks.LANTERN);
            at(sl,x,0,9,Blocks.OAK_PLANKS);
            at(sl,x,1,9,x==11?Blocks.TARGET:Blocks.LANTERN);
        }
        for (int x:new int[]{6,10}) at(sl,x,1,14,Blocks.LANTERN);
    }
}
