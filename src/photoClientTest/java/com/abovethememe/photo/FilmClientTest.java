package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.nio.file.*;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** Two separate game directories and two different registries. Only the exported negative is copied. */
final class FilmClientTest {
    private static final boolean source="source".equals(System.getenv("OOB_QA_FILM"));
    private static final boolean forge="1.20.1".equals(PhotoPort.VERSION);
    private static final ResourceLocation type=key(forge?"alexsmobs:grizzly_bear":"mutantmonsters:mutant_snow_golem");
    private static final ResourceLocation item=key(forge?"alexsmobs:banana":"mutantmonsters:creeper_shard");
    private static final ResourceLocation block=key(forge?"alexsmobs:bison_fur_block":"ironfurnaces:diamond_furnace");
    private static final BlockPos chest=new BlockPos(6,-60,9),stand=new BlockPos(10,-60,9);
    private static volatile boolean done;
    private static final boolean hull="1".equals(System.getenv("OOB_QA_HULL"));
    private static volatile FilmArt[] samples;
    private static Photo film;
    private static Mob mob;
    private static ResourceLocation key(String id) { return ResourceLocation.tryParse(id); }
    private static void check(boolean ok,String why) { if (!ok) throw new AssertionError("FILM-FAIL "+why); }

    static void tick(Minecraft mc,int t) {
        if (done || t>245) { mc.stop();return; }
        if (source && hull && t==78) {
            try {
                var subject=(Mob)mc.level.getEntity(mob.getId());
                check(subject!=null,"no client subject");
                var forms=new FilmArt[]{FilmStudio.actor(subject),FilmStudio.block(mc.level.getBlockState(stand)),
                        FilmStudio.item(new ItemStack(BuiltInRegistries.ITEM.get(item)))};
                for (int i=0;i<forms.length;i++) {
                    var art=forms[i];
                    check(art!=null,"empty view "+i);
                    int count=art.frames().get(0).faces().size();
                    int bytes=art.bytes().length;
                    System.out.println("HULL-ART "+i+" faces="+count+" bytes="+bytes+" layers="+art.ink().size());
                    check(FilmArt.read(art.bytes())!=null && (i==2?bytes<=FilmArt.ITEM:count>=6),"incomplete view "+i);
                    if (i!=1) check((i==2 || count>6) && java.util.Arrays.stream(art.ink().get(0).rgba())
                            .anyMatch(c->c>>>24==0),"lost transparent background "+i);
                }
                var triangles=new java.util.ArrayList<FilmArt.Quad>();
                var stream=new FilmFaces(triangles);
                for (var mode:java.util.List.of(com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLES,
                        com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLE_FAN,com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLE_STRIP)) {
                    stream.layer(0,mode);
                    for (int i=0;i<4;i++) {
                        stream.points[stream.index*5]=(short)i; stream.open=true; stream.finish();
                    }
                }
                check(triangles.size()==5 && triangles.get(4).points()[0]==2 && triangles.get(4).points()[5]==1 &&
                        triangles.get(4).points()[15]==3,"triangle winding");
                samples=forms;
            } catch (Throwable error) { error.printStackTrace();done=true;return; }
        }
        if (source && t==62) {
            mc.options.keyUse.setDown(true);
            mc.gameMode.useItem(mc.player,net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        if (source && t==95) {
            mc.options.keyUse.setDown(false);
            if (mc.player.isUsingItem()) mc.gameMode.releaseUsingItem(mc.player);
        }
        if (source && t==84 || !source && (t==82 || t==124 || t==156)) {
            Screenshot.grab(mc.gameDirectory,"film-"+t+".png",mc.getMainRenderTarget(),s->{});
        }
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            try {
                var p=server.getPlayerList().getPlayers().get(0);
                if (source) source(p,t); else reader(p,t);
            } catch (Throwable failure) { failure.printStackTrace(); done=true; }
        });
    }
    private static void source(ServerPlayer p,int t) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        if (t==20) {
            check(BuiltInRegistries.ENTITY_TYPE.containsKey(type) && BuiltInRegistries.BLOCK.containsKey(block) &&
                    BuiltInRegistries.ITEM.containsKey(item),"source registries");
            p.getInventory().clearContent();
            p.getInventory().setItem(0,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            p.getPersistentData().putInt("OobBefore",1);
            p.getPersistentData().putInt("OobAfter",0);
            sl.setDayTime(1000);
            for (int x=0;x<16;x++) for (int z=0;z<16;z++)
                sl.setBlock(new BlockPos(x,-61,z),Blocks.SMOOTH_STONE.defaultBlockState(),2);
            sl.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);
            ((ChestBlockEntity)sl.getBlockEntity(chest)).setItem(5,new ItemStack(BuiltInRegistries.ITEM.get(item),forge?3:1));
            sl.setBlock(stand,BuiltInRegistries.BLOCK.get(block).defaultBlockState(),3);
            mob=(Mob)BuiltInRegistries.ENTITY_TYPE.get(type).create(sl);
            mob.moveTo(8.5,-60,8.5,140,0);
            mob.setNoAi(true);
            sl.addFreshEntity(mob);
            p.connection.teleport(8.5,-60,3.5,0,6);
        }
        if (mob!=null && !mob.isRemoved() && t>30 && t<95) {
            mob.teleportTo(7.7+(t-30)*.02,-60,8.5);
            mob.setYHeadRot(90+t);
            mob.setYBodyRot(145);
        }
        if (t==159) {
            film=m.album.active.values().stream().filter(f->f.subjects.contains(mob.getUUID())).findFirst().orElseThrow();
            var file=m.album.export(film);
            var copy=PhotoPort.read(file);
            var art=copy.getCompound(FilmArt.KEY);
            int poses=0;
            for (String k:art.getAllKeys()) {
                var model=FilmArt.read(art.getByteArray(k));
                System.out.println("FILM-ART "+k+" size="+art.getByteArray(k).length+" poses="+model.frames().size()+
                        " faces="+model.frames().get(0).faces().size()+" layers="+model.ink().size());
                if (k.startsWith("e/")) {
                    poses=model.frames().size();
                    check(forge || model.ink().size()>1,"lost pumpkin layer");
                }
            }
            check(poses>1 && art.contains("i/"+item) && art.getAllKeys().stream().anyMatch(k->k.startsWith("b/"+block)),"art "+art.getAllKeys());
            check(film.frames.values().stream().flatMap(java.util.Collection::stream).anyMatch(r->r.getBoolean("FilmTrack")),"motion");
            if (hull) {
                check(samples!=null,"missing six-view sample");
                // Force only the local test export down the fallback path, even when raw quads worked.
                for (String k:art.getAllKeys()) art.putByteArray(k,samples[k.startsWith("e/")?0:k.startsWith("b/")?1:2].bytes());
                PhotoPort.write(copy,Path.of("hull.oobphoto"));
                System.out.println("HULL-PASS "+Files.size(Path.of("hull.oobphoto")));
            } else Files.copy(file,Path.of("source.oobphoto"),StandardCopyOption.REPLACE_EXISTING);
            System.out.println("FILM-PASS SOURCE "+file);
            done=true;
        }
    }
    private static void reader(ServerPlayer p,int t) throws Exception {
        var m=Photos.current;
        if (t==30) {
            check(!BuiltInRegistries.ENTITY_TYPE.containsKey(type) && !BuiltInRegistries.ITEM.containsKey(item)
                    && !BuiltInRegistries.BLOCK.containsKey(block),"dependency leaked into reader");
            var path=PhotoPort.folder().resolve("source.oobphoto");
            var data=PhotoPort.read(path);
            film=m.album.get(data.getUUID("Id"));
            check(film!=null,"import");
            Scene.reset(film,m.studio());
            p.connection.teleport(8.5,-60,3.5,0,6);
            m.enter(p,film,null,false);
            check(m.inside(p)==film && m.studio().getBlockState(film.toWorld(stand)).getBlock() instanceof FilmBlock,"stage");
            var container=(ChestBlockEntity)m.studio().getBlockEntity(film.toWorld(chest));
            var stack=container.removeItem(5,3);
            check(stack.is(ModItems.FILM_ITEM.get()) && stack.getCount()==(forge?3:1) && PhotoPort.tag(stack).contains("FilmMesh"),"chest "+stack);
            p.getInventory().setItem(0,stack);
            check(!FrameHistory.poses(film).isEmpty(),"initial pose");
        }
        if (t==58) p.connection.teleport(film.dx+8.5,-60,film.dz+3.5,0,6);
        if (t==95) {
            m.seek(film,-12);
            check(FrameHistory.poses(film).stream().anyMatch(r->((net.minecraft.nbt.CompoundTag)r).getBoolean("FilmTrack")),"rewind");
            p.connection.teleport(film.dx+4.5,-60,film.dz+6,-58,7);
        }
        if (t==134) {
            m.seek(film,0);
            p.connection.teleport(film.dx+8.5,-60,film.dz+13.5,180,6);
        }
        if (t==175) {
            Scene.store(film,m.studio());
            var copy=PhotoPort.read(m.album.export(film));
            check(new PhotoContents(copy).missing.contains(type.toString()) && new PhotoContents(copy).missing.contains(block.toString()),"checkpoint");
            m.leave(p,film);
            check(p.getInventory().getItem(0).is(ModItems.FILM_ITEM.get()),"carry");
            System.out.println("FILM-PASS READER "+type+" "+item+" "+block);
            done=true;
        }
    }
}
