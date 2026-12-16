package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import java.util.*;

final class MistTest {
    static final boolean enabled="1".equals(System.getenv("OOB_QA_MIST"));
    static int sounds;
    static volatile int step;
    static int last,wait,hit;
    static Photo film;
    static LivingEntity cow;
    static final Vec3 EYE=new Vec3(8.5,-60,4.5);
    static final int RGB=0x24d6e0;
    static void check(boolean ok,String label) {
        if (!ok) throw new AssertionError("MIST-FAIL "+step+" "+label);
    }
    static void tick(Minecraft mc,int tick) {
        int n=step;
        if (n>=11 || tick>460) {
            System.out.println(n==11?"MIST-PASS":"MIST-FAIL exit "+n);
            mc.stop();return;
        }
        if (n!=last) { last=n;wait=0; }
        if (++wait==17 && n>=6) {
            var clock=Viewer.clock();
            int t=clock.getInt("Time");
            var sprites=new ArrayList<String>();
            PhotoPlayback.sample(clock,t,EYE.add(film.dx,0,film.dz),(id,d,r,c)->{
                check(mc.getResourceManager().getResource(id).isPresent(),"missing texture "+id);
                sprites.add(id+" "+Integer.toHexString(c)+" "+d);
            });
            System.out.println("MIST-VIEW step="+n+" at="+t+" audio="+sounds+" sprites="+sprites.size()+" "+sprites.stream().distinct().limit(4).toList());
            Screenshot.grab(mc.gameDirectory,"mist-"+n+".png",mc.getMainRenderTarget(),msg->{});
            check(t==film.time && sounds==(n==6?0:1),"seek/audio");
            if (n>=8) check(sprites.stream().anyMatch(s->s.contains("24d6e0 ")),"missing color");
            if (n==8) paused=sprites;
            if (n==10) check(paused.equals(sprites),"drift on rewind");
            if (n==8) check(sprites.stream().anyMatch(s->s.contains("cherry")),"unlisted sprite");
            if (n==9) check(clock.getList("Poses",10).stream().anyMatch(a->((CompoundTag)a).contains(PhotoAlchemy.AURA)),"cow aura");
        }
        if (wait!=25) return;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            try { run(server.getPlayerList().getPlayers().get(0),n); step++; }
            catch (Throwable ex) { ex.printStackTrace();step=99; }
        });
    }
    static List<String> paused;
    static void run(ServerPlayer p,int n) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        if (n==0) {
            sl.setDayTime(1000);
            for (int x=0;x<16;x++) for (int z=0;z<16;z++) sl.setBlock(new BlockPos(x,-61,z),Blocks.GRASS_BLOCK.defaultBlockState(),2);
            p.connection.teleport(EYE.x,EYE.y,EYE.z,0,8);
            cow=EntityType.COW.create(sl);
            cow.moveTo(8.5,-60,11,175,0);
            ((Mob)cow).setNoAi(true);sl.addFreshEntity(cow);
            p.getPersistentData().putInt("OobBefore",1);p.getPersistentData().putInt("OobAfter",1);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
        }
        if (n==1 || n==3) {
            Item item=n==1?Items.SPLASH_POTION:Items.LINGERING_POTION;
            var stack=net.minecraft.world.item.alchemy.PotionUtils.setPotion(new ItemStack(item),Potions.SWIFTNESS);
            PhotoPort.tint(stack,n==1?0xea5f7d:RGB);
            var vial=EntityType.POTION.create(sl);
            vial.setItem(stack);vial.setPos(n==1?10:7.5,-57.5,9.8);sl.addFreshEntity(vial);
            sl.sendParticles(ParticleTypes.CHERRY_LEAVES,9,-58.5,9,9,.7,.4,.5,.015);
            sl.sendParticles(new DustColorTransitionOptions(new org.joml.Vector3f(1,0,0),new org.joml.Vector3f(0,0,1),1),9,-59,9,8,.6,.2,.2,.01);
        }
        if (n==2) PhotoActions.begin(p,p.getMainHandItem(),false,null);
        if (n==5) {
            film=m.album.active.values().stream().filter(f->f.subjects.contains(cow.getUUID())).findFirst().orElseThrow();
            film.data.putString("Title","瓶中云");
            film.cues.forEach((t,rows)->rows.forEach(r->{if ("Lingering".equals(r.getString("Cue"))) hit=t;}));
            System.out.println("MIST-EVENTS "+film.markers);
            check(hit>0 && film.markers.containsValue("喷溅药水破碎"),"missing hit");
            m.seek(film,hit-4);m.enter(p,film,EYE,false);
        }
        if (n>=6 && n<=9) {
            var req=new CompoundTag();req.putUUID("Id",film.id);
            req.putInt("Time",hit+new int[]{0,4,26,4}[n-6]);PhotoActions.request(p,"seek",req);
        }
        if (n==10) {
            check(p.getActiveEffects().isEmpty(),"visitor");
            for (var e:m.studio().getAllEntities()) check(!(e instanceof AreaEffectCloud),"live mist");
            var file=m.album.export(film);
            var copy=new Photo(PhotoPort.read(file),51);copy.time=hit+26;
            var packet=new CompoundTag();copy.props.window(copy,EYE.add(copy.dx,0,copy.dz),packet);
            check(packet.getBoolean("Mist"),"portable cloud");
            System.out.println("MIST-EXPORT bytes="+java.nio.file.Files.size(file));
        }
    }
}
