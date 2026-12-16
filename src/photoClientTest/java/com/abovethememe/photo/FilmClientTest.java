package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.entity.LivingEntity;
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
    private static final boolean tiles="1".equals(System.getenv("OOB_QA_TILES"));
    private static final boolean stitched=tiles || "1".equals(System.getenv("OOB_QA_ATLAS"));
    private static volatile FilmAtlasTest attachments;
    private static final boolean scrolling=stitched || "1".equals(System.getenv("OOB_QA_UV"));
    private static final boolean animated=scrolling || "1".equals(System.getenv("OOB_QA_PIXELS"));
    private static volatile short[] expectedUv;
    private static final boolean layers=animated || "1".equals(System.getenv("OOB_QA_LAYERS"));
    private static final boolean sparks=layers || "1".equals(System.getenv("OOB_QA_SPARKS"));
    private static final boolean variants=sparks || "1".equals(System.getenv("OOB_QA_FORMS"));
    private static final boolean motion=variants || "1".equals(System.getenv("OOB_QA_MOTION"));
    private static volatile String expectedForm;
    private static volatile int[] expectedColors;
    private static volatile java.util.UUID projection;
    private static volatile int at;
    private static volatile short[] expected;
    private static volatile int checked;
    private static long nanos;
    private static final long[] costs=new long[153];
    private static final boolean forge="1.20.1".equals(PhotoPort.VERSION);
    private static final ResourceLocation effect=key(forge?"alexsmobs:dna":"mutantmonsters:skull_spirit");
    private static volatile java.util.Map<Integer,FilmDust.Dot> expectedDust;
    private static long sparkCost;
    private static final long[] sparkTimes=new long[153];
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

    // A client-only effect with no particle registry entry and no third-party texture.
    private static final class DirectSpark extends net.minecraft.client.particle.TextureSheetParticle {
        DirectSpark(Minecraft mc) {
            super(mc.level,8.5,-58.5,7.4);
            var flame=mc.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.FLAME,8.5,-58.5,7.4,0,0,0);
            setSprite(((com.abovethememe.mixin.client.PhotoSpriteAccess)flame).above$photoSprite());
            setColor(19/255f,171/255f,174/255f);
            lifetime=8;
        }
        public net.minecraft.client.particle.ParticleRenderType getRenderType() {
            return net.minecraft.client.particle.ParticleRenderType.PARTICLE_SHEET_OPAQUE;
        }
    }

    private static boolean installed;
    private static final int BLUE=0xffef9a32;
    private static long badgeStart;
    private static volatile FilmPose.Span expectedImage;
    private static int pattern(long tick,int x,int y) {
        if (x==1 && y==0) return 0xff000000|(int)(tick&0xffffff);
        if (x==0 && y==0) return BLUE;
        int age=(int)(tick-badgeStart),dx=Math.abs(x-4),dy=Math.abs(y-4);
        if (age<54) return dx+dy<=3?-1:0xff315ee9;
        if (age<100) return dx<=1 || dy<=1?-1:0xff45a442;
        if (age<141) return dx==dy?-1:0xffbe39de;
        return dy<=1?-1:BLUE;
    }
    private static FilmArt.Ink image(FilmPose.Span span,byte[] pixels) {
        var decoded=FilmPixels.decode(span.surface.layers(),pixels);
        check(decoded!=null,"unreadable pixel patch");
        return decoded.stream().filter(i->i.width()==9 && i.height()==9).findFirst().orElseThrow();
    }
    private static void checkPixels(Photo portable) {
        var track=portable.motion.tracks.values().iterator().next();
        int tested=0;
        var colors=new java.util.HashSet<Integer>();
        for (var frame:track.entries.values()) {
            // The export contains relative time only. Compare it with the source shutter held by the server.
            long time=film.takes.get(0).taken+frame.start;
            var ink=image(frame,frame.pixels);
            for (int y=0;y<9;y++) for (int x=0;x<9;x++)
                check(ink.rgba()[y*9+x]==pattern(time,x,y),"texture differs at "+frame.start+" pixel "+x+","+y);
            colors.add(ink.rgba()[2]);
            tested++;
        }
        check(tested>25 && colors.size()==4 && portable.motion.pixelBytes>0,"incomplete texture history");
        System.out.println("PIXELS-WRITE checked="+tested+" colors="+colors.size()+" payload="+portable.motion.pixelBytes+
                " unique="+portable.card().getInt("MotionPixels"));
    }
    private static int cell(long tick) { return Math.floorMod((int)(tick-badgeStart)/40,4); }
    private static float scroll(long tick) { return Math.floorMod(tick-badgeStart,64)/64f; }
    private static void checkUv(Photo portable) {
        var track=portable.motion.tracks.values().iterator().next();
        var cells=new java.util.HashSet<Integer>();
        var layers=new java.util.IdentityHashMap<FilmPose.Base,Integer>();
        for (var frame:track.entries.values()) {
            int index=layers.computeIfAbsent(frame.surface,base->{
                String form=base.form().isEmpty()?portable.motion.tracks.keySet().iterator().next().key():base.form();
                var mesh=FilmPose.base(FilmArt.read(portable.film.art().getByteArray(form)));
                for (int i=0;i+1<mesh.size();i++) {
                    var ink=base.layers().get(mesh.get(i).material());
                    if (ink.width()==32 && ink.height()==8 && mesh.get(i+1).material()==mesh.get(i).material()) return 2*i;
                }
                throw new AssertionError("missing UV fixture");
            });
            long time=film.takes.get(0).taken+frame.start;
            var uv=frame.surface.uv();
            var delta=uv.decode(frame.uv);
            int u=uv.origin(index)+FilmUv.offset(delta,index);
            int s=uv.origin(index+2)+FilmUv.offset(delta,index+2);
            int v=uv.origin(index+3)+FilmUv.offset(delta,index+3);
            check(u==cell(time)*4096 && s==FilmOffset.unit(scroll(time)) && v==FilmOffset.unit(-scroll(time)),
                    "unexpected UV at "+frame.start+" "+u+"/"+s+"/"+v+" expected "+cell(time)+"/"+scroll(time));
            cells.add(u);
        }
        check(cells.size()==4 && portable.motion.uvBytes>0,"missing UV history");
        System.out.println("UV-WRITE checked="+track.entries.size()+" cells="+cells.size()+" payload="+portable.motion.uvBytes);
    }
    // QA alone adds these materials to a real renderer. The receiving client never creates them.
    private static <T extends LivingEntity,M extends EntityModel<T>> void badge(Minecraft mc,LivingEntityRenderer<T,M> renderer) {
        var icon=new FilmArt.Ink(16,16,new int[256]);
        var large=new FilmArt.Ink(256,256,new int[65536]);
        var test=new java.util.ArrayList<>(java.util.List.of(large,icon,large));
        int used=FilmCapture.fit(test);
        check(used<=65536 && used>64000 && test.get(1)==icon && test.get(0).width()>128 &&
                test.get(0).width()==test.get(2).width(),"layer budget");
        var texture=new DynamicTexture(9,9,true);
        for (int y=0;y<9;y++) for (int x=0;x<9;x++)
            texture.getPixels().setPixelRGBA(x,y,Math.abs(x-4)+Math.abs(y-4)<=2?-1:BLUE);
        texture.upload();
        badgeStart=mc.level.getGameTime();
        var id=mc.getTextureManager().register("photo_layer_test",texture);
        ResourceLocation atlas;
        if (scrolling) {
            var sheet=new DynamicTexture(32,8,true);
            int[] tint={0xffe4bc23,0xff4daaed,0xffe35aa3,0xff60bd4c};
            for (int y=0;y<8;y++) for (int x=0;x<32;x++) {
                int lid=Math.abs(2*y-7),column=x%8,stage=x/8;
                boolean eye=lid<=new int[]{5,3,1,3}[stage] && column>0 && column<7;
                int color=!eye?tint[stage]:column==3 || column==4?0xff221307:-1;
                sheet.getPixels().setPixelRGBA(x,y,color);
            }
            sheet.upload();
            atlas=mc.getTextureManager().register("photo_uv_test",sheet);
        } else atlas=null;
        if (stitched) attachments=new FilmAtlasTest(mc,item,block);
        installed=renderer.addLayer(new RenderLayer<T,M>(renderer) {
            long painted=Long.MIN_VALUE;
            @Override public void render(PoseStack pose,MultiBufferSource out,int light,T entity,float swing,
                                         float amount,float partial,float age,float yaw,float pitch) {
                if (animated && entity.level().getGameTime()!=painted) {
                    painted=entity.level().getGameTime();
                    for (int y=0;y<9;y++) for (int x=0;x<9;x++)
                        texture.getPixels().setPixelRGBA(x,y,pattern(painted,x,y));
                    texture.upload();
                }
                pose.pushPose();
                if (stitched) attachments.render(pose,out,light,painted);
                pose.translate(0,-1.15,0);
                square(pose,out,light,key("minecraft:textures/block/gold_block.png"),animated?.38f:.24f,0);
                square(pose,out,light,id,animated?.31f:.17f,-.012f);
                if (scrolling) {
                    card(pose,out,light,RenderType.entityCutoutNoCull(atlas),-.75f,cell(painted)*.25f,.25f);
                    float phase=scroll(painted);
                    card(pose,out,light,RenderType.energySwirl(atlas,phase,-phase),.75f,0,1);
                }
                pose.popPose();
            }
            private void card(PoseStack pose,MultiBufferSource out,int light,RenderType type,float x,float u,float width) {
                var v=out.getBuffer(type);
                PhotoClient.weather(v,pose,x-.3f,-.3f,0,u,0,-1,light);
                PhotoClient.weather(v,pose,x+.3f,-.3f,0,u+width,0,-1,light);
                PhotoClient.weather(v,pose,x+.3f,.3f,0,u+width,1,-1,light);
                PhotoClient.weather(v,pose,x-.3f,.3f,0,u,1,-1,light);
            }
            private void square(PoseStack pose,MultiBufferSource out,int light,ResourceLocation key,float r,float z) {
                var v=out.getBuffer(RenderType.entityCutoutNoCull(key));
                PhotoClient.weather(v,pose,-r,-r,z,0,0,-1,light);
                PhotoClient.weather(v,pose,r,-r,z,1,0,-1,light);
                PhotoClient.weather(v,pose,r,r,z,1,1,-1,light);
                PhotoClient.weather(v,pose,-r,r,z,0,1,-1,light);
            }
        });
    }
    private static void checkLayers(net.minecraft.nbt.CompoundTag art) {
        int count=0;
        for (String name:art.getAllKeys()) if (name.startsWith("e/") || name.startsWith("v/")) {
            var actor=FilmArt.read(art.getByteArray(name));
            int slot=-1;
            for (int i=0;i<actor.ink().size();i++) {
                var ink=actor.ink().get(i);
                if (ink.width()==9 && ink.height()==9 && ink.rgba()[0]==BLUE && ink.rgba()[40]==-1) slot=i;
            }
            check(slot>0 && actor.ink().get(slot-1).width()==16,"missing gold or runtime image "+name);
            for (var frame:actor.frames()) {
                int mask=0;
                for (var face:frame.faces()) {
                    if (face.material()==slot) mask|=1;
                    if (face.material()==slot-1) mask|=2;
                }
                check(mask==3,"missing badge geometry");
            }
            count++;
        }
        check(count>1,"missing layer variants");
        System.out.println("LAYERS-PASS forms="+count+" source="+source);
    }
    static void tick(Minecraft mc,int t) {
        if (done || t>245) { mc.stop();return; }
        if (layers && source && t==17) {
            try {
                var probe=BuiltInRegistries.ENTITY_TYPE.get(type).create(mc.level);
                if (probe instanceof LivingEntity living && mc.getEntityRenderDispatcher().getRenderer(living)
                        instanceof LivingEntityRenderer<?,?> renderer) badge(mc,renderer);
                check(installed,"no QA layer");
            } catch (Throwable error) { error.printStackTrace();done=true;return; }
        }
        if (sparks && source && t>=32 && t<=197 && t%2==0) {
            try {
                var kind=BuiltInRegistries.PARTICLE_TYPE.get(effect);
                if (t==42) mc.particleEngine.add(new DirectSpark(mc));
                check(kind instanceof net.minecraft.core.particles.ParticleOptions,"particle registration "+effect);
                for (int side=0;side<2;side++) {
                    double a=t*.17+side*Math.PI;
                    var mote=mc.particleEngine.createParticle((net.minecraft.core.particles.ParticleOptions)kind,
                            8.5+1.35*Math.cos(a),-58.65+Math.sin(a)*.88,7.4,.01*Math.cos(a),.02,0);
                    check(mote!=null,"factory "+effect);
                }
            } catch (Throwable error) { error.printStackTrace();done=true;return; }
        }
        if (motion && source && t>=50 && t<=202) {
            costs[t-50]=FilmObserver.workNanos-nanos;
            nanos=FilmObserver.workNanos;
            sparkTimes[t-50]=SparkRecorder.nanos-sparkCost;
            sparkCost=SparkRecorder.nanos;
            if (t==202) {
                if (sparks) {
                    java.util.Arrays.sort(sparkTimes,1,sparkTimes.length);
                    System.out.println("SPARK-COST p95us="+sparkTimes[145]/1000+" p99us="+sparkTimes[151]/1000+
                            " ring="+SparkRecorder.residentBytes()+" uploaded="+SparkRecorder.uploaded);
                }
                java.util.Arrays.sort(costs,1,costs.length);
                System.out.println("MOTION-LOCAL ticks=152 p95us="+costs[145]/1000+" p99us="+costs[151]/1000+
                        " ringEstimate="+FilmObserver.residentBytes()+" uploadedXYZ="+FilmObserver.uploaded+
                        " uploadedForms="+FilmObserver.uploadedForms+" uploadedPixels="+FilmObserver.uploadedPixels+
                        " uploadedUV="+FilmObserver.uploadedUv);
            }
        }
        if (motion && !source && (t==82 || t==124 || t==156 || variants && t==199)) {
            try {
                var actor=Viewer.figure(projection);
                check(actor!=null,"no projection "+projection);
                if (sparks) {
                    var clock=Viewer.clock();
                    var display=FilmDisplay.sparks(clock);
                    check(display!=null && clock.getInt("Time")==at,"missed spark window "+at);
                    var sample=new java.util.HashMap<Integer,FilmDust.Dot>();
                    display.sample(clock,at,(take,dot)->sample.put(dot.id(),dot));
                    check(!sample.isEmpty() && sample.equals(expectedDust),"different spark points "+at+" "+
                            sample.size()+"/"+expectedDust.size());
                    var mid=new java.util.HashMap<Integer,FilmDust.Dot>();
                    display.sample(clock,at+.5,(take,dot)->mid.put(dot.id(),dot));
                    check(!sample.equals(mid),"stationary sub-frame "+at);
                    var again=new java.util.HashMap<Integer,FilmDust.Dot>();
                    display.sample(clock,at,(take,dot)->again.put(dot.id(),dot));
                    check(again.equals(sample),"seek changed particle state");
                    System.out.println("SPARK-READ tick="+at+" particles="+sample.size()+" half="+mid.size());
                }
                float time=AvatarPlayer.time(actor,-999);
                var measured=FilmDisplay.poseAt(actor,time);
                check(measured!=null && Math.abs(time-at)<.01,"no decoded pose at "+at+" got "+time);
                if (stitched) FilmAtlasTest.checkReader(actor,expectedImage,measured,at);
                if (scrolling) {
                    var paused=FilmDisplay.poseAt(actor,time);
                    for (int i=0;i<expectedImage.surface.uv().size();i++) {
                        check(Math.abs(measured.shift(i)-FilmUv.offset(expectedUv,i))<=.51,"wrong UV "+i+" at "+at);
                        check(paused.shift(i)==measured.shift(i),"paused UV drift");
                    }
                    System.out.println("UV-READ tick="+at+" hash="+java.util.Arrays.hashCode(expectedUv));
                }
                if (animated) {
                    var present=image(expectedImage,measured.pixels());
                    var reference=image(expectedImage,expectedImage.pixels);
                    check(java.util.Arrays.equals(present.rgba(),reference.rgba()),"wrong texture in pose window");
                    check(java.util.Arrays.equals(FilmDisplay.poseAt(actor,time).pixels(),measured.pixels()),"paused texture drift");
                    System.out.println("PIXELS-READ tick="+at+" sampled="+expectedImage.start+
                            " color="+Integer.toHexString(present.rgba()[2])+" stamp="+(present.rgba()[1]&0xffffff));
                }
                if (variants) {
                    check(measured.form().equals(expectedForm) && measured.a().length==expected.length,"wrong form");
                    for (int i=0;i<expectedColors.length;i++) check(measured.color(i)==expectedColors[i],"lost tint "+i);
                    check(measured.form().isEmpty()==(t==82 || t==199),"wrong transition at "+at);
                    System.out.println("FORM-READ t="+time+" "+(measured.form().isEmpty()?"base":measured.form())+
                            " coordinates="+expected.length+" colors="+java.util.Arrays.hashCode(expectedColors));
                }
                for (int i=0;i<expected.length;i++)
                    check(Math.abs(measured.coord(i)-expected[i])<=.51,"wrong vertex "+i);
                System.out.println("MOTION-READ "+time+" XYZ="+expected.length+" hash="+java.util.Arrays.hashCode(expected));
                checked++;
            } catch (Throwable error) { error.printStackTrace();done=true;return; }
        }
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
        if (source && t==84 || !source && (t==82 || t==124 || t==156 || variants && t==199)) {
            Screenshot.grab(mc.gameDirectory,"film-"+t+".png",mc.getMainRenderTarget(),s->{});
        }
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            try {
                if (done || server.getPlayerList().getPlayers().isEmpty()) return;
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
            p.getPersistentData().putInt("OobAfter",motion?1:0);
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
        if (motion && t>98 && t<190 && mob!=null) {
            mob.setYHeadRot((float)(145+60*Math.sin(t*.14)));
            mob.setXRot((float)(35*Math.cos(t*.11)));
            mob.teleportTo(8.5+Math.sin(t*.09),-60,8.5);
        }
        // Only the fixture drives these mods' public state. Production sees no mod-specific classes.
        if (variants && mob!=null && t>=30) {
            boolean early=t<65,late=t>=117 && t<159;
            if (forge) {
                mob.getClass().getMethod("setHoneyed",boolean.class).invoke(mob,early);
                mob.getClass().getMethod("setSnowy",boolean.class).invoke(mob,late);
            } else mob.getClass().getMethod("setJackOLantern",boolean.class).invoke(mob,!early && !late);
        }
        if (t==(motion?208:159)) {
            film=m.album.active.values().stream().filter(f->f.subjects.contains(mob.getUUID())).findFirst().orElseThrow();
            var file=m.album.export(film);
            var copy=PhotoPort.read(file);
            var art=copy.getCompound(FilmArt.KEY);
            if (layers) checkLayers(art);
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
            if (motion) {
                var portable=new Photo(copy,0);
                if (animated) checkPixels(portable);
                if (scrolling) checkUv(portable);
                if (stitched) attachments.checkExport(portable);
                if (tiles) FilmAtlasTest.compare(portable,file);
                var card=portable.card();
                System.out.println("MOTION-WRITE "+type+" actors="+card.getInt("MotionActors")+" range="+card.getInt("MotionStart")+
                        ".."+card.getInt("MotionEnd")+" poses="+portable.motion.entries+" cost="+portable.motion.bytes+
                        " package="+Files.size(file));
                check(!portable.motion.damaged && card.getInt("MotionStart")< -10 && card.getInt("MotionEnd")>40 &&
                        portable.motion.entries>6,"recorded motion");
                if (variants) {
                    int count=card.getInt("MotionForms");
                    var movement=portable.motion.tracks.values().iterator().next();
                    long tints=movement.entries.values().stream().filter(s->s.delta[0]==2).count();
                    System.out.println("FORM-WRITE "+type+" unique="+count+" tints="+tints);
                    check(count==(forge?2:1),"expected form count, got "+count);
                    check(forge || tints>=10,"jack-o-lantern glow was lost");
                }
                if (sparks) {
                    var dust=portable.dust;
                    System.out.println("SPARK-WRITE "+effect+" frames="+dust.frames.size()+" data="+dust.bytes+
                            " icons="+dust.icons.size()+" package="+Files.size(file));
                    check(!dust.damaged && !dust.limited && dust.frames.size()>100 && !dust.icons.isEmpty() &&
                            dust.frames.firstKey()< -43 && dust.frames.lastKey()>83,"incomplete spark strip");
                    boolean direct=false;
                    for (var raw:portable.list(FilmDust.KEY)) {
                        var points=java.nio.ByteBuffer.wrap(((net.minecraft.nbt.CompoundTag)raw).getByteArray("Points"));
                        while (points.hasRemaining()) if (FilmDust.Dot.read(points).color()==0xff13abae) direct=true;
                    }
                    check(direct,"lost unregistered sprite with a vanilla texture");
                }
                Files.copy(file,Path.of(tiles?"tiles.oobphoto":stitched?"atlas.oobphoto":scrolling?"uv.oobphoto":animated?"pixels.oobphoto":layers?"layers.oobphoto":sparks?"sparks.oobphoto":variants?"forms.oobphoto":"motion.oobphoto"),StandardCopyOption.REPLACE_EXISTING);
            } else if (hull) {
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
            if (sparks) check(!BuiltInRegistries.PARTICLE_TYPE.containsKey(effect),"reader has original particle");
            check(!BuiltInRegistries.ENTITY_TYPE.containsKey(type) && !BuiltInRegistries.ITEM.containsKey(item)
                    && !BuiltInRegistries.BLOCK.containsKey(block),"dependency leaked into reader");
            var path=PhotoPort.folder().resolve("source.oobphoto");
            var data=PhotoPort.read(path);
            if (layers) checkLayers(data.getCompound(FilmArt.KEY));
            if (stitched) FilmAtlasTest.readerMaterials(data.getCompound(FilmArt.KEY),item);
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
        if (motion && (t==58 || t==95 || t==134 || variants && t==174)) {
            var track=film.motion.tracks.values().iterator().next();
            var start=track.entries.ceilingKey(t==58?8:t==95?(variants?-45:-20):t==134?46:80);
            check(start!=null,"observation");
            at=track.at(start+1)!=null?start+1:start;
            expected=track.at(at);
            if (scrolling) expectedUv=track.uvAt(at);
            if (animated) expectedImage=track.entries.floorEntry(at).getValue();
            expectedForm=track.entries.floorEntry(at).getValue().surface.form();
            expectedColors=track.colorsAt(at);
            if (sparks) {
                var expected=new java.util.HashMap<Integer,FilmDust.Dot>();
                for (var raw:film.list(FilmDust.KEY)) {
                    var row=(net.minecraft.nbt.CompoundTag)raw;
                    if (row.getInt("T")!=at) continue;
                    var points=java.nio.ByteBuffer.wrap(row.getByteArray("Points"));
                    while (points.hasRemaining()) {
                        var dot=FilmDust.Dot.read(points);
                        expected.put(dot.id(),dot);
                    }
                }
                expectedDust=expected;
            }
            m.seek(film,at);
            var rows=FrameHistory.poses(film);
            projection=java.util.stream.StreamSupport.stream(rows.spliterator(),false).map(r->(net.minecraft.nbt.CompoundTag)r)
                    .filter(r->r.getString("Mob").equals(type.toString())).findFirst().orElseThrow().getUUID("Key");
            p.connection.teleport(film.dx+8.5,-60,film.dz+3.5,0,6);
        }
        if (t==58 && !motion) p.connection.teleport(film.dx+8.5,-60,film.dz+3.5,0,6);
        if (t==95 && !motion) {
            m.seek(film,-12);
            check(FrameHistory.poses(film).stream().anyMatch(r->((net.minecraft.nbt.CompoundTag)r).getBoolean("FilmTrack")),"rewind");
            p.connection.teleport(film.dx+4.5,-60,film.dz+6,-58,7);
        }
        if (t==134 && !motion) {
            m.seek(film,0);
            p.connection.teleport(film.dx+8.5,-60,film.dz+13.5,180,6);
        }
        if (t==(variants?215:175)) {
            Scene.store(film,m.studio());
            var copy=PhotoPort.read(m.album.export(film));
            if (motion) check(checked==(variants?4:3) && new Photo(copy,1).motion.entries==film.motion.entries,"lost portable poses");
            if (variants) check(new Photo(copy,1).card().getInt("MotionForms")==film.card().getInt("MotionForms"),"lost forms");
            if (animated) {
                var reopened=new Photo(copy,1);
                check(!reopened.motion.damaged && reopened.motion.pixelBytes==film.motion.pixelBytes,"lost pixel library");
                for (var e:film.motion.tracks.entrySet()) for (var span:e.getValue().entries.values())
                    check(java.util.Arrays.equals(span.pixels,reopened.motion.tracks.get(e.getKey()).entries.get(span.start).pixels) &&
                            span.tiles.same(reopened.motion.tracks.get(e.getKey()).entries.get(span.start).tiles) &&
                            java.util.Arrays.equals(span.uv,reopened.motion.tracks.get(e.getKey()).entries.get(span.start).uv),
                            "re-export changed a tile, patch or UV");
            }
            if (sparks) check(copy.getList(FilmDust.KEY,10).equals(film.list(FilmDust.KEY)) &&
                    copy.getCompound(FilmDust.ICONS).equals(film.data.getCompound(FilmDust.ICONS)),"lost particles");
            check(new PhotoContents(copy).missing.contains(type.toString()) && new PhotoContents(copy).missing.contains(block.toString()),"checkpoint");
            m.leave(p,film);
            check(p.getInventory().getItem(0).is(ModItems.FILM_ITEM.get()),"carry");
            System.out.println("FILM-PASS READER "+type+" "+item+" "+block);
            done=true;
        }
    }
}
