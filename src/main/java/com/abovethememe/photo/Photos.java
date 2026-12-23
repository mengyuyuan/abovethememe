package com.abovethememe.photo;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.PhotoPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import java.nio.file.*;
import java.util.*;

public final class Photos {
    public static final ResourceKey<Level> STUDIO=ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("abovethememe","photo_studio"));
    static final String IN="OobCurrentPhoto", RETURN="OobReturn", LOST="OobLost";
    static Photos current;
    final MinecraftServer server;
    final UUID origin;
    final PhotoSites sites=new PhotoSites();
    final FrameHistory history=new FrameHistory();
    final PhotoJourney journey=new PhotoJourney(history);
    FrameHistory history(ServerLevel level) { return journey.source(level); }
    final PhotoMotion motion;
    final Album album;
    final PhotoMemory memory;
    final PhotoExits exits;
    private final Map<UUID,Long> viewers=new HashMap<>();
    private final Map<UUID,UUID> viewing=new HashMap<>();
    private record Horizon(UUID photo,long cell,int columns,int outlines) {}
    private final Map<ServerPlayer,Horizon> horizons=new WeakHashMap<>();


    Photos(MinecraftServer server,Path path,UUID origin) {
        this.server=server;
        this.origin=origin;
        motion=new PhotoMotion(path);
        album=new Album(path);
        album.open();
        album.resume(origin);
        memory=new PhotoMemory(this);
        exits=new PhotoExits(this,memory.exits);
    }
    public static void start(MinecraftServer server) {
        try {
            Path file=server.getWorldPath(LevelResource.ROOT).resolve("oob-photo-origin.txt");
            if (!Files.exists(file)) Files.writeString(file,UUID.randomUUID().toString());
            current=new Photos(server,PhotoPort.folder(),UUID.fromString(Files.readString(file).trim()));
            if (ServerConfig.PHOTO_BEFORE.get()>ServerConfig.PHOTO_MAX_BEFORE.get() ||
                    ServerConfig.PHOTO_AFTER.get()>ServerConfig.PHOTO_MAX_AFTER.get()) {
                AboveTheMemeMod.LOGGER.warn("留影相机默认分钟数超出上限，新拍照片将按快门前 {} 分钟、快门后 {} 分钟作为默认值",
                        Math.min(ServerConfig.PHOTO_BEFORE.get(),ServerConfig.PHOTO_MAX_BEFORE.get()),
                        Math.min(ServerConfig.PHOTO_AFTER.get(),ServerConfig.PHOTO_MAX_AFTER.get()));
            }
        } catch (Exception e) { AboveTheMemeMod.LOGGER.error("Cannot open photo library",e); }
    }
    public static void stop() {
        if (current==null) return;
        for (Photo f:current.album.active.values()) Scene.retire(f,current.studio(),Set.of());
        PhotoActions.clear();
        current.memory.close(current);
        current.album.close();
        current.motion.close();
        current=null;
    }
    ServerLevel studio() { return server.getLevel(STUDIO); }
    long now() { return server.overworld().getGameTime(); }
    Photo inside(ServerPlayer p) {
        var d=p.getPersistentData();
        return p.level().dimension()==STUDIO && d.hasUUID(IN)?album.get(d.getUUID(IN)):null;
    }
    // The coordinates of a print can be reused. A reset begins a new scene even
    // when its photograph, visitors and location are unchanged.
    static String page(Photo f) {
        return f==null?"":f.id+"/"+f.data.getLong("Reset");
    }
    public static String pageAt(BlockPos pos) {
        if (current!=null) for (Photo f:current.album.active.values())
            if (!f.writing && !f.loaded.isEmpty() && f.contains(pos)) return page(f);
        return "";
    }
    public static String pageOf(ServerPlayer visitor) {
        if (visitor==null || current==null || visitor.level().dimension()!=STUDIO) return "";
        var data=visitor.getPersistentData();
        return data.hasUUID(IN)?page(current.album.active.get(data.getUUID(IN))):"";
    }
    public static boolean inPrint(ServerPlayer p,UUID id) {
        var d=p.getPersistentData();
        return p.level().dimension()==STUDIO && d.hasUUID(IN) && id.equals(d.getUUID(IN));
    }
    public static String paperFeeling(ServerPlayer p) {
        if (p.level().dimension()!=STUDIO) return "";
        return p.getPersistentData().getBoolean(LOST)?"脚下的颜色消失了……我找不到路。":"好薄。伸手就碰得到纸的背面。";
    }
    // The egg belongs to a resident of the original film. Looking for the physical print
    // must not load the film, tick its residents, or disclose the studio's internal coordinates.
    public static com.abovethememe.network.EggSignal.Trail printTrail(ServerPlayer p,UUID id) {
        var m=current;
        if (m==null || m.server!=p.getServer()) return null;
        m.exits.flush();
        var at=m.exits.current(id);
        return at==null?null:new com.abovethememe.network.EggSignal.Trail(
                at.level().dimension().location().toString(),BlockPos.containing(at.pos()));
    }
    void edit(BlockPos pos) {
        for (Photo f:album.active.values()) if (!f.writing && !f.loaded.isEmpty() && f.contains(pos)) {
            f.focus.changed(pos);
            f.edited.add(f.toSource(pos).asLong());
            f.dirty=true;
        }
    }
    static void message(ServerPlayer p,String text) { p.displayClientMessage(Component.literal(text),true); }

    record Defaults(int before,int after,int radius) {
        static Defaults current() {
            return new Defaults(ServerConfig.PHOTO_BEFORE.get(),ServerConfig.PHOTO_AFTER.get(),ServerConfig.PHOTO_RADIUS.get());
        }
    }

    static int minutes(ServerPlayer p,boolean before) {
        return minutes(p,before,(before?ServerConfig.PHOTO_BEFORE:ServerConfig.PHOTO_AFTER).get());
    }
    private static int minutes(ServerPlayer p,boolean before,int n) {
        int cap=(before?ServerConfig.PHOTO_MAX_BEFORE:ServerConfig.PHOTO_MAX_AFTER).get();
        String key=before?"OobBefore":"OobAfter";
        if (ServerConfig.PHOTO_SELECT.get() && p.getPersistentData().contains(key)) n=p.getPersistentData().getInt(key);
        return Math.max(0,Math.min(cap,n));
    }

    void shoot(ServerPlayer p,ItemStack camera,boolean timed,Photo append) {
        shoot(p,camera,timed,append,null,PhotoLens.of(p));
    }
    void shoot(ServerPlayer p,ItemStack camera,boolean timed,Photo append,byte[] exposure,PhotoLens lens) {
        shoot(p,camera,timed,append,exposure,lens,Defaults.current());
    }
    void shoot(ServerPlayer p,ItemStack camera,boolean timed,Photo append,byte[] exposure,PhotoLens lens,Defaults defaults) {
        int before=minutes(p,true,defaults.before);
        int after=minutes(p,false,defaults.after);
        ServerLevel sl=p.serverLevel();
        if (sl.dimension()==STUDIO || studio()==null) {
            message(p,"请在相片外取景"); return;
        }
        var history=history(sl);
        boolean flat=PhotoPort.tag(camera).getLong("QuietUntil")>now();
        boolean seal=!flat && PhotoActions.sealing(camera);
        var subjects=lens.subjects(p,timed);
        history.step("lens");
        BlockPos center=subjects.isEmpty()?lens.scenery(p):subjects.get(0).blockPosition();
        Vec3 stand=lens.eye().add(0,-p.getEyeHeight(),0);
        sl.playSound(null,BlockPos.containing(stand),net.minecraft.sounds.SoundEvents.TRIPWIRE_CLICK_ON,
                net.minecraft.sounds.SoundSource.PLAYERS,1.1f,.82f);
        CompoundTag tag=new CompoundTag();
        tag.putUUID("Origin",origin);
        tag.putString("World",PhotoAtlas.name(sl));
        tag.putString("Author",p.getGameProfile().getName());
        tag.putUUID("Photographer",p.getUUID());
        tag.putString("Date",java.time.LocalDate.now().toString());
        tag.putLong("Day",sl.getDayTime()/24000+1);
        tag.putInt("DayTime",Math.floorMod(sl.getDayTime(),24000));
        tag.putLong("PrintDay",sl.getDayTime());
        tag.putInt("PrintRain",PhotoWeather.conditions(sl));
        tag.putLong("Taken",now());
        tag.putString("Title","留影 · "+p.getGameProfile().getName()+"  "+center.getX()+" / "+center.getZ()+"  #"+now());
        tag.putLong("Center",center.asLong());
        lens.save(tag);
        tag.putBoolean("Background",!flat && exposure!=null);
        tag.putBoolean("Ordinary",flat);
        if (!flat) tag.putString("Mode",seal?"seal":"record");
        if (exposure!=null) {
            tag.putByteArray("Print",exposure);
            byte[] thumb=new byte[PhotoCatalog.BYTES];
            for (int i=0;i<thumb.length/2;i++) {
                int offset=(i/128*2)*256+(i%128*2);
                thumb[i*2]=exposure[offset*2];
                thumb[i*2+1]=exposure[offset*2+1];
            }
            tag.putByteArray("Cover",thumb);
        }
        tag.putInt("Before",flat?0:Math.min(this.history.age,before*1200));
        tag.putInt("After",flat?0:after*1200);
        Photo f=(append==null || flat)?album.create(tag):append;
        exits.mark(f.id,sl,stand);
        f.lastUse=now();
        var result=new CompoundTag();
        result.putUUID("Id",f.id);
        result.putInt("Operator",p.getId());
        lens.save(result);
        history.step("header");
        // For a print the flash needs only the accepted photo id and lens. A seal must
        // additionally select visible figures inside the captured footprint first.
        if (!seal) PhotoActions.send(p,"shutter",result);
        history.step("flash");
        if (!flat) {
            var take=PhotoTake.start(f,tag,append!=null);
            if (subjects.isEmpty()) {
                ChunkPos cp=new ChunkPos(center);
                int radius=defaults.radius;
                for (int x=-radius;x<=radius;x++) for (int z=-radius;z<=radius;z++)
                    take.add(sl,ChunkPos.asLong(cp.x+x,cp.z+z),0);
            } else {
                for (var e:subjects) {
                    take.subject(e.getUUID());
                    take.add(sl,e.chunkPosition().toLong(),0);
                }
            }
            if (append!=null && !tag.getString("Mode").equals(f.data.getString("Mode"))) f.data.putString("Mode","mixed");
            take.outside=!seal;
            history.step("center");
            history.collect(take,sl);
            history.step("rows");
            Scene.landscape(f,sl);
            history.step("landscape");
            boolean scenery=subjects.isEmpty();
            // An empty view starts with the configured radius. A seal never takes
            // anyone behind the lens. Recording follows background animals from here.
            if (scenery) {
                for (var e:sl.getAllEntities()) if (e instanceof LivingEntity living && !(e instanceof ServerPlayer)
                        && living.isAlive() && take.owns(take.mapped(sl,e.chunkPosition().toLong()))) {
                    subjects.add(living);
                    if (!seal) take.subject(e.getUUID());
                }
            }
            if (seal) {
                if (!scenery) result.putIntArray("Figures",subjects.stream()
                        .filter(e->take.covers(sl,e.chunkPosition().toLong())).mapToInt(Entity::getId).toArray());
                ModNetwork.sendToTracking(p,new PhotoPacket("shutter",result));
                seal(p,take,subjects,scenery);
            } else {
                for (var e:subjects) if (take.covers(sl,e.chunkPosition().toLong()))
                    history.expose(take,e);
                history.step("actors");
                FilmLink.ask(p,f,false);
            }
        }
        history.step("signal");
        f.dirty=true;
        album.save(f);
        history.step("save");
        if (append==null || flat) {
            ItemStack paper=PhotoCatalog.paper(f.card());
            if (!timed || PhotoLens.setDown(sl,stand,paper,12)==null)
                if (!p.getInventory().add(paper)) p.drop(paper,false);
        }
        history.step("paper");
        for (ServerPlayer viewer:server.getPlayerList().getPlayers()) PhotoActions.card(viewer,f);
        if (seal) for (var e:subjects) if (e instanceof ServerPlayer victim) {
            long src=e.chunkPosition().toLong(),dst=f.atlas.key(PhotoAtlas.name(sl),src);
            if (dst!=PhotoAtlas.NONE)
                enter(victim,f,e.position().add(PhotoAtlas.dx(src,dst),0,PhotoAtlas.dz(src,dst)),true);
        }
    }

    private void seal(ServerPlayer p,PhotoTake take,List<LivingEntity> subjects,boolean scenery) {
        var f=take.film;
        var sl=p.serverLevel();
        var history=history(sl);
        var taken=new ArrayList<LivingEntity>();
        for (LivingEntity e:subjects) {
            if (e instanceof ServerPlayer || !take.covers(sl,e.chunkPosition().toLong())) continue;
            long src=e.chunkPosition().toLong(),dst=take.mapped(sl,src);
            int dx=PhotoAtlas.dx(src,dst),dz=PhotoAtlas.dz(src,dst);
            CompoundTag a=Scene.animal(e,-dx,-dz,!scenery);
            if (a==null) continue;
            if (!scenery) {
                a.putUUID("Original",e.getUUID());
                com.abovethememe.core.egg.EggBond.enterPhoto(e,f.id,a.getUUID("Role"));
            }
            var kind=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
            if (FilmObjects.foreign(kind)) f.append(true,0,FilmObjects.motion(e,kind.toString()),take.index);
            history.animals.capture(take,e,a);
            f.list("Creatures").add(a);
            if (f.data.contains("Live")) f.list("Live").add(a.copy());
            if (f.loaded.contains(dst))
                Scene.addResident(f,studio(),a,e.position().add(f.dx+dx,0,f.dz+dz));
            if (!scenery) taken.add(e);
        }
        FilmLink.ask(p,f,false);
        for (var e:taken) { e.stopRiding(); e.ejectPassengers(); e.discard(); }
    }

    private static CompoundTag anchor(ServerPlayer p) {
        CompoundTag n=new CompoundTag();
        n.putString("Dim",p.level().dimension().location().toString());
        n.putDouble("X",p.getX()); n.putDouble("Y",p.getY()); n.putDouble("Z",p.getZ());
        n.putFloat("Yaw",p.getYRot()); n.putFloat("Pitch",p.getXRot());
        n.putBoolean("Flying",p.getAbilities().flying);
        return n;
    }
    void nearby(Photo f,BlockPos src) {
        int x=src.getX()>>4,z=src.getZ()>>4;
        for (int i=-2;i<=2;i++) for (int j=-2;j<=2;j++) Scene.load(f,studio(),ChunkPos.asLong(x+i,z+j));
    }

    // Keep the synchronous landing area small. Outside it only populate recorded
    // columns that vanilla already has ready for this viewer. No overworld tickets.
    private void reveal(Photo f,ServerPlayer p,ListTag poses,int radius) {
        if (f.loaded.size()==f.terrain.size()) return;
        var here=p.chunkPosition();
        int x=here.x-(f.dx>>4),z=here.z-(f.dz>>4);
        // On a seek the animal may be well ahead of the body. Its ground goes first.
        int count=0;
        long start=System.nanoTime();
        for (var entry:poses) {
            var row=(CompoundTag)entry;
            if (!row.hasUUID("Key") || !f.subjects.contains(row.getUUID("Key"))) continue;
            var at=BlockPos.containing(row.getDouble("X"),0,row.getDouble("Z"));
            int u=(at.getX()-f.dx)>>4,v=(at.getZ()-f.dz)>>4;
            if (Math.abs(u-x)>radius || Math.abs(v-z)>radius) continue;
            if (revealColumn(f,p,u,v) && (++count==4 || System.nanoTime()-start>=3000000L)) return;
        }
        for (int r=0;r<=radius;r++) for (int i=-r;i<=r;i++) {
            int stride=Math.abs(i)==r?1:2*r;
            for (int j=-r;j<=r;j+=stride) {
                if (revealColumn(f,p,x+i,z+j) && (++count==4 || System.nanoTime()-start>=3000000L)) return;
            }
        }
    }
    private boolean revealColumn(Photo f,ServerPlayer p,int x,int z) {
        long key=ChunkPos.asLong(x,z);
        if (!f.terrain.containsKey(key) || f.loaded.contains(key)) return false;
        var source=p.serverLevel().getChunkSource();
        var cp=new ChunkPos(x+(f.dx>>4),z+(f.dz>>4));
        if (source.getChunkNow(cp.x,cp.z)==null || !source.chunkMap.getPlayers(cp,false).contains(p)) return false;
        Scene.load(f,p.serverLevel(),key);
        return true;
    }
    void enter(ServerPlayer p,Photo f,Vec3 src,boolean captured) {
        ServerLevel stage=studio();
        if (f.flat() || f.suppressed>now() || stage==null || p.level()==stage) return;
        if (src==null) {
            var camera=new Vec3(f.data.getDouble("EyeX"),f.data.getDouble("EyeY")-p.getEyeHeight(),f.data.getDouble("EyeZ"));
            Vec3 subject=Vec3.atBottomCenterOf(f.center);
            var backward=camera.subtract(subject).multiply(1,0,1).normalize();
            src=subject;
            for (int distance=4;distance>0;distance--) {
                var candidate=subject.add(backward.scale(distance));
                if (f.terrain.containsKey(f.key(BlockPos.containing(candidate)))) {
                    src=candidate;
                    break;
                }
            }
            if (camera.distanceToSqr(subject)<144 && camera.distanceToSqr(subject)>4 &&
                    f.terrain.containsKey(f.key(BlockPos.containing(camera)))) src=camera;
        }
        if (!f.terrain.containsKey(f.key(BlockPos.containing(src)))) return;
        Scene.beginVisit(f,stage);
        nearby(f,BlockPos.containing(src));
        f.edge.place(f,stage);
        Vec3 at=src.add(f.dx,0,f.dz);
        BlockPos pos=BlockPos.containing(at);
        if (captured && !stage.noCollision(p.getBoundingBox().move(at.subtract(p.position())))) {
            var safe=landing(stage,at,p);
            if (safe!=null && f.contains(BlockPos.containing(safe))) at=safe;
            else {
                int y=stage.getHeight(Heightmap.Types.MOTION_BLOCKING,pos.getX(),pos.getZ());
                if (y>Scene.LOW) at=new Vec3(at.x,y,at.z);
            }
        }
        if (!captured && (!stage.getBlockState(pos).getCollisionShape(stage,pos).isEmpty() ||
                stage.isEmptyBlock(pos.below()))) {
            int y=stage.getHeight(Heightmap.Types.MOTION_BLOCKING,pos.getX(),pos.getZ());
            if (y>Scene.LOW) at=new Vec3(at.x,y,at.z);
        }
        var data=p.getPersistentData();
        horizons.remove(p);
        data.put(RETURN,anchor(p));
        data.putUUID(IN,f.id);
        data.putBoolean("OobTaken",captured);
        data.putLong("OobPhotoReset",f.data.getLong("Reset"));
        data.putLong("OobPrintReceipt",memory.receipt(f.id,captured));
        data.remove(LOST);
        data.remove("OobLostAt");
        f.lastUse=now();
        data.putInt("OobStudioX",f.dx);
        data.putInt("OobStudioZ",f.dz);
        f.safe.put(p.getUUID(),at);
        p.stopRiding();
        p.fallDistance=0;
        for (var shot:f.takes) if (shot.running(origin)) shot.followOutside(server.overworld(),true);
        ModNetwork.safeTeleport(p,stage,at.x,at.y,at.z,
                captured?p.getYRot():f.data.getFloat("Yaw"),captured?p.getXRot():f.data.getFloat("Pitch"));
        if (p.level()!=stage) {
            // A dimension-change hook can refuse the transfer. No one entered the photograph.
            clearVisit(p,f);
            return;
        }
        if (f.data.contains("Portrait")) {
            f.data.remove("Portrait");
            f.dirty=true;
            for (var reader:server.getPlayerList().getPlayers()) PhotoActions.summary(f,reader);
        }
        sync(p,f);
    }

    static boolean safeSurface(ServerLevel sl,BlockPos feet,BlockPos floor) {
        return safeSurface(sl,feet,floor,false);
    }

    private static boolean safeSurface(ServerLevel sl,BlockPos feet,BlockPos floor,boolean flying) {
        if (floor.getY()<sl.getMinBuildHeight() || (!flying && sl.isOutsideBuildHeight(feet.above()))) return false;
        var ground=sl.getBlockState(floor);
        if (!flying && ground.getCollisionShape(sl,floor).isEmpty() && sl.getFluidState(feet).isEmpty()) return false;
        if (ground.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK) || ground.is(net.minecraft.world.level.block.Blocks.CACTUS)) return false;
        for (var point:List.of(feet,feet.above(),floor)) {
            var state=sl.getBlockState(point);
            if (state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA) || state.is(net.minecraft.tags.BlockTags.FIRE) ||
                    net.minecraft.world.level.block.CampfireBlock.isLitCampfire(state)) return false;
        }
        return true;
    }

    static Vec3 landing(ServerLevel sl,Vec3 at,Entity p) {
        return landing(sl,at,p,false);
    }

    static Vec3 landing(ServerLevel sl,Vec3 at,Entity p,boolean flying) {
        if (at==null || !Double.isFinite(at.x+at.y+at.z) || !sl.getWorldBorder().isWithinBounds(BlockPos.containing(at))) return null;
        var base=BlockPos.containing(at);
        Vec3 shared=null;
        for (var pos:BlockPos.withinManhattan(base,2,3,2)) {
            if ((!flying && sl.isOutsideBuildHeight(pos)) || !sl.getWorldBorder().isWithinBounds(pos)) continue;
            Vec3 point=pos.equals(base)?at:Vec3.atBottomCenterOf(pos);
            var bounds=p.getBoundingBox().move(p.position().scale(-1)).move(point);
            var floor=BlockPos.containing(point.add(0,-.1,0));
            if (!safeSurface(sl,pos,floor,flying) || !sl.noCollision(bounds) || !sl.getWorldBorder().isWithinBounds(bounds)) continue;
            if (sl.getEntities(p,bounds,e -> e instanceof LivingEntity && e.isAlive()).isEmpty()) return point;
            if (shared==null) shared=point;
        }
        return shared;
    }

    // Crossing dimensions drops the last player ticket. Once it is gone even a
    // still-visible column can be absent from getChunkNow on the next tick.
    void departing(ServerPlayer p,Photo f) {
        if (f!=null) f.focus.stop(f,p);
        if (f==null || f.loaded.isEmpty() || p.level()!=studio()) return;
        for (var other:studio().players()) if (other!=p && inside(other)==f) return;
        Scene.retire(f,studio(),Set.of());
        album.save(f);
    }

    void leave(ServerPlayer p,Photo f) { leave(p,f,null); }
    void leave(ServerPlayer p,Photo f,PhotoExits.Point selected) {
        CompoundTag data=p.getPersistentData(), back=data.getCompound(RETURN);
        exits.flush();
        // A captured person follows the physical paper. A voluntary visitor has
        // their own return ticket, even when another copy of the paper is moved.
        UUID follow=f!=null && data.getBoolean("OobTaken")?f.id:null;
        var perch=follow==null && selected==null?PhotoWalk.home(p,f,back):null;
        boolean flying=returnFlying(p,back);
        var point=perch!=null?perch.at():exits.resolve(follow,back,p,selected,flying);
        if (point==null) return;
        ServerLevel dest=point.level();
        Vec3 at=point.pos();
        p.stopRiding();
        departing(p,f);
        ModNetwork.safeTeleport(p,dest,at.x,at.y,at.z,back.getFloat("Yaw"),back.getFloat("Pitch"));
        if (p.level()!=dest) return;
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance=0;
        if (flying && p.getAbilities().mayfly && !p.getAbilities().flying) {
            p.getAbilities().flying=true;
            p.onUpdateAbilities();
        }
        clearVisit(p,f);
        if (perch!=null) perch.restore(p);
        ModNetwork.sendToPlayer(p,new PhotoPacket("outside",new CompoundTag()));
    }
    static boolean returnFlying(ServerPlayer p,CompoundTag back) {
        // Old visits did not record flight. Never grant permission from a saved ticket.
        var abilities=p.getAbilities();
        return p.isSpectator() || abilities.mayfly &&
                (back.contains("Flying")?back.getBoolean("Flying"):abilities.flying);
    }

    private void clearVisit(ServerPlayer p,Photo f) {
        if (f!=null) f.focus.stop(f,p);
        var data=p.getPersistentData();
        data.remove("OobStudioX"); data.remove("OobStudioZ"); data.remove("PhotoRimSent");
        data.remove("OobDriftX"); data.remove("OobDriftZ");
        horizons.remove(p); data.remove("OobRimCell");
        PhotoManuscript.clear(p);
        data.remove("OobPrintReceipt");
        data.remove("OobPhotoReset");
        data.remove("OobLostAt");
        data.remove(RETURN); data.remove(IN); data.remove(LOST); data.remove("OobTaken");
        if (f!=null) { f.safe.remove(p.getUUID()); f.edge.clear(p); f.surface.clear(p.getUUID()); }
        viewing.remove(p.getUUID());
        viewers.remove(p.getUUID());
    }
    void release(ServerPlayer p,Photo f,Vec3 pos,boolean all) {
        if (f.flat() || studio()==null) return;
        exits.flush();
        if (p.level()!=studio()) exits.mark(f.id,p.serverLevel(),pos);
        var destination=exits.resolve(f.id,p.getPersistentData().getCompound(RETURN),p);
        if (destination==null) return;
        f.visitor=null;
        f.data.remove("FirstVisit");
        boolean pressure=all && f.suppressed>now();
        memory.recall(f.id,all,pressure);
        var occupants=new ArrayList<>(studio().players());
        for (var e:occupants) if (inside(e)==f && (all || e.getPersistentData().getBoolean("OobTaken"))) {
            if (pressure && PhotoManuscript.kept(e,f)) acknowledge(e,f);
            else leave(e,f);
        }
        var out=destination.level();
        Scene.store(f,studio());
        if (!f.data.contains("Live")) f.data.put("Live",f.list("Creatures").copy());
        for (var iterator=f.list("Live").iterator();iterator.hasNext();) {
            CompoundTag a=(CompoundTag)iterator.next();
            if (!a.getBoolean("Captured")) continue;
            Entity returned=Scene.spawn(f,out,a,destination.pos(),false);
            if (returned==null) continue;
            if (returned instanceof net.minecraft.world.entity.npc.Villager v && out==server.overworld() &&
                    f.data.hasUUID("StudioOrigin") && f.data.getUUID("StudioOrigin").equals(origin) &&
                    f.center.distToCenterSqr(v.position())<196) {
                var facing=net.minecraft.core.Direction.fromYRot(f.data.getFloat("Yaw")).getOpposite();
                var desk=f.center.relative(facing,3).relative(facing.getCounterClockWise());
                v.getNavigation().moveTo(desk.getX()+.5,desk.getY(),desk.getZ()+.5,.55);
            }
            // Entity UUIDs are local to a world. Only the photo that recorded the source
            // follows its released form, and only until the original exposure ends.
            if (out==server.overworld() && a.hasUUID("Original"))
                for (var shot:f.takes) if (shot.running(origin) && shot.subjects.contains(a.getUUID("Original")))
                    shot.subject(returned.getUUID());
            if (a.hasUUID("Resident")) {
                UUID id=a.getUUID("Resident");
                var resident=f.residents.remove(id);
                if (resident!=null) resident.discard();
                f.lastGround.remove(id);
            }
            // A released captive no longer belongs to the print. Keep the recorded track.
            f.list("Creatures").removeIf(raw -> Scene.sameCaptive((CompoundTag)raw,a));
            iterator.remove();
        }
        f.dirty=true;
        album.save(f);
    }

    void acknowledge(ServerPlayer p,Photo f) {
        var d=p.getPersistentData();
        d.putLong("OobPrintReceipt",memory.receipt(f.id,d.getBoolean("OobTaken")));
    }

    void destroyed(ItemEntity paper) {
        if (!(paper.level() instanceof ServerLevel sl) || sl==studio() || sl.getServer()!=server) return;
        var id=PhotoCatalog.id(paper.getItem());
        if (id==null) return;
        memory.recall(id,true,false);
        if (exits.current(id)==null) exits.mark(id,sl,paper.position());
    }

    void seek(Photo f,int target) {
        f.fraction=0;
        int next=Math.max(-f.before(),Math.min(f.end,target));
        if (f.looping() && (next<f.loopA || next>f.loopB)) f.stopLoop();
        if (studio()!=null) FrameHistory.seekBlocks(f,studio(),f.time,next,null);
        f.time=next;
        f.dirty=true;
        if (next==0 && studio()!=null) for (var p:studio().players()) {
            if (inside(p)==f && p.getPersistentData().getBoolean(LOST)) rescue(p,f);
        }
    }
    // A grey road is client-side. Store one point in source coordinates so a
    // reconnect or a different studio slot cannot move the player down the road.
    static void lose(ServerPlayer p,Photo f) {
        var data=p.getPersistentData();
        data.putBoolean(LOST,true);
        if (data.contains("OobLostAt")) return;
        data.putDouble("OobDriftX",p.getX()); data.putDouble("OobDriftZ",p.getZ());
        var safe=f.safe.get(p.getUUID());
        if (safe==null && f.contains(p.blockPosition()) && p.getY()>=Scene.LOW) safe=p.position();
        if (safe==null) safe=Vec3.atBottomCenterOf(f.toWorld(f.center));
        var last=new CompoundTag();
        last.putDouble("X",safe.x-f.dx);
        last.putDouble("Y",safe.y);
        last.putDouble("Z",safe.z-f.dz);
        data.put("OobLostAt",last);
    }

    private void stayLost(ServerPlayer p,Photo f) {
        lose(p,f);
        var last=p.getPersistentData().getCompound("OobLostAt");
        var pos=new Vec3(last.getDouble("X")+f.dx,last.getDouble("Y"),last.getDouble("Z")+f.dz);
        if (!f.contains(BlockPos.containing(pos)) || pos.y<Scene.LOW) pos=Vec3.atBottomCenterOf(f.toWorld(f.center));
        if (!f.loaded.contains(f.key(f.toSource(BlockPos.containing(pos))))) nearby(f,f.toSource(BlockPos.containing(pos)));
        p.stopRiding();
        p.fallDistance=0;
        p.setDeltaMovement(Vec3.ZERO);
        if (!f.contains(p.blockPosition()) || p.position().distanceToSqr(pos)>.04)
            p.teleportTo(pos.x,pos.y,pos.z);
    }

    private void rescue(ServerPlayer p,Photo f) {
        var pos=f.toWorld(f.center);
        Scene.load(f,studio(),f.key(f.center));
        int height=studio().getHeight(Heightmap.Types.MOTION_BLOCKING,pos.getX(),pos.getZ());
        Vec3 at=new Vec3(pos.getX()+.5,height>Scene.LOW?height:pos.getY(),pos.getZ()+.5);
        // Leave room to see the subject or another returning visitor at the shutter.
        Vec3 back=Vec3.directionFromRotation(0,f.data.getFloat("Yaw")+180);
        for (int step=3;step>0;step--) {
            var test=at.add(back.scale(step));
            if (!f.contains(BlockPos.containing(test))) continue;
            var point=landing(studio(),test,p);
            if (point==null || !f.contains(BlockPos.containing(point))) continue;
            var box=p.getBoundingBox().move(point.subtract(p.position()));
            if (studio().getEntities(p,box,e -> e instanceof LivingEntity).isEmpty()) { at=point; break; }
        }
        p.teleportTo(at.x,at.y,at.z);
        p.fallDistance=0;
        p.getPersistentData().remove(LOST);
        p.getPersistentData().remove("OobLostAt");
        p.getPersistentData().remove("OobDriftX"); p.getPersistentData().remove("OobDriftZ");
        f.safe.put(p.getUUID(),at);
    }
    private void afterReset(ServerPlayer p,Photo f) {
        var data=p.getPersistentData();
        data.putLong("OobPhotoReset",f.data.getLong("Reset"));
        if (data.getBoolean(LOST) || !f.contains(p.blockPosition()) || p.getY()<Scene.LOW) {
            rescue(p,f);
            return;
        }
        nearby(f,f.toSource(p.blockPosition()));
        if (!studio().noCollision(p)) rescue(p,f);
    }

    void reset(Photo f) {
        Scene.reset(f,studio());
        com.abovethememe.core.authorbrush.RealityLogLedger.resetPhoto(Photos.page(f));
        f.data.putLong("Reset",f.data.getLong("Reset")+1);
        for (ServerPlayer p:studio().players()) if (inside(p)==f) {
            afterReset(p,f);
            sync(p,f);
        }
        album.save(f);
        for (var reader:server.getPlayerList().getPlayers()) PhotoActions.card(reader,f);
    }
    void watch(ServerPlayer p,Photo f) {
        viewing.put(p.getUUID(),f.id);
        viewers.put(p.getUUID(),now()+60);
        f.lastUse=now();
    }
    // The print, wall and studio use the same visual windows. A wall never carries audio.
    static void visuals(Photo f,Vec3 eye,CompoundTag tag,boolean blade,boolean wall) {
        f.props.window(f,eye,tag);
        f.ink.window(f,eye,tag);
        PhotoBlade.window(f,eye,tag,blade);
        f.weather.window(f,eye,tag);
        PhotoPistons.window(f,eye,tag);
        var events=PhotoCues.window(f,eye,!wall);
        if (!events.isEmpty()) tag.put(PhotoCues.KEY,events);
    }
    PhotoPacket sync(ServerPlayer p,Photo f) {
        var tag=new CompoundTag();
        tag.putUUID("Id",f.id);
        tag.putInt("Time",f.time);
        tag.putInt("TakeCount",f.takes.size());
        tag.putInt("Before",f.before());
        tag.putInt("After",f.after());
        tag.putInt("End",f.end);
        tag.putBoolean("Playing",f.playing);
        PhotoPlayhead.write(f,tag);
        boolean blade=PhotoBlade.visible(f,p);
        PhotoCues.marker(f,tag,blade);
        tag.putBoolean("Imprint",f.data.contains("Portrait"));
        tag.putInt("Quiet",(int)Math.max(0,f.suppressed-now()));
        tag.putBoolean("Gap",PhotoReel.gap(f,f.time));
        boolean inside=p.level()==studio();
        tag.putBoolean("Inside",inside);
        f.edge.write(this,f,p,tag);
        tag.putBoolean("Lost",inside && p.getPersistentData().getBoolean(LOST));
        if (tag.getBoolean("Lost")) {
            tag.putDouble("DriftX",p.getPersistentData().getDouble("OobDriftX"));
            tag.putDouble("DriftZ",p.getPersistentData().getDouble("OobDriftZ"));
        }
        var poses=inside?FrameHistory.poses(f):null;
        var eye=inside?f.focus.aim(p,f,poses,tag):PhotoLens.from(f).eye();
        if (!tag.getBoolean("Lost") && !f.flat() && f.suppressed<=now()) visuals(f,eye,tag,blade,false);
        if (inside) {
            tag.put("Poses",poses);
            if (f.data.contains("AnimalTracks") || tag.contains(PhotoProps.KEY)) {
                var past=new HashSet<UUID>();
                for (var raw:tag.getList(PhotoProps.KEY,10)) {
                    var row=(CompoundTag)raw;
                    int k=row.getInt("Kind"),t=row.getInt("T");
                    if ((k==PhotoRide.BOAT || k==PhotoRide.CART) && t<=f.time && f.time<=t+row.getInt("Span"))
                        past.add(row.getUUID("Object"));
                }
                for (var raw:poses) {
                    var row=(CompoundTag)raw;
                    if (row.getBoolean("PastAnimal")) past.add(row.getUUID("Key"));
                }
                if (!past.isEmpty()) tag.putIntArray("Replaced",f.residents.values().stream().filter(e->{
                    var data=e.getPersistentData();
                    return data.hasUUID("OobPhotoRole") && past.contains(data.getUUID("OobPhotoRole"));
                }).mapToInt(Entity::getId).toArray());
            }
            tag.put("Lids",FrameHistory.lids(f));
            int x=BlockPos.containing(eye).getX()>>4,z=BlockPos.containing(eye).getZ()>>4;
            tag.putLong("ViewCell",ChunkPos.asLong(x,z));
            int radius=server.getPlayerList().getViewDistance();
            if (!tag.getBoolean("Lost") && !tag.hasUUID("Focus")) reveal(f,p,poses,radius);
            var area=new ArrayList<Long>();
            for (long key:f.loaded) {
                int u=ChunkPos.getX(key)+(f.dx>>4),v=ChunkPos.getZ(key)+(f.dz>>4);
                if (Math.max(Math.abs(u-x),Math.abs(v-z))<=Math.max(3,radius))
                    area.add(ChunkPos.asLong(u,v));
            }
            Collections.sort(area);
            tag.putLongArray("Area",area);
            PhotoMargin.write(f,studio().players(),p,tag);
            tag.putInt("Horizon",f.center.getY());
            var view=new Horizon(f.id,ChunkPos.asLong(x,z),f.terrain.size(),f.data.getCompound("Rim").size());
            if (!view.equals(horizons.put(p,view))) tag.put("Rim",Scene.rim(f,x,z));
        }
        if (!inside) {
            if (!f.flat() && studio()!=null) {
                tag.put("Poses",PhotoPortrait.display(f,studio()));
                if (f.visitor!=null) tag.putInt("Footstep",(int)(52+now()-f.visitAt));
                PhotoLens.from(f).save(tag);
            }
        }
        FilmLink.show(p,f,tag,tag.getBoolean("Lost") || f.suppressed>now()?null:eye);
        var clock=new PhotoPacket("clock",tag);
        ModNetwork.sendToPlayer(p,clock);
        return clock;
    }
    void tick() {
        long tick=now();
        motion.tick(tick);
        exits.tick(tick);
        if (tick%5==0) sites.approach(server.overworld());
        var developing=album.active.values().stream().flatMap(f -> f.takes.stream()).filter(s -> s.running(origin)).toList();
        if (!developing.isEmpty()) {
            var visitors=new HashSet<UUID>();
            var stage=studio();
            if (stage!=null) for (var player:stage.players()) {
                var data=player.getPersistentData();
                if (data.hasUUID(IN)) visitors.add(data.getUUID(IN));
            }
            for (var shot:developing) shot.followOutside(server.overworld(),visitors.contains(shot.film.id));
        }
        journey.tick(this,developing);
        for (var shot:developing) if (shot.end==shot.after || tick%1200==0) album.save(shot.film);

        for (ServerPlayer p:List.copyOf(server.getPlayerList().getPlayers())) {
            PhotoActions.tick(p);
            Photo f=inside(p);
            if (p.level()==studio()) {
                if (f==null || (f.suppressed>tick && !PhotoManuscript.kept(p,f))) { leave(p,f); continue; }
                f.lastUse=tick;
                var data=p.getPersistentData();
                long previous=data.getLong("OobPrintReceipt");
                boolean captive=data.getBoolean("OobTaken");
                if (previous!=memory.receipt(f.id,captive)) {
                    if (PhotoManuscript.kept(p,f) && memory.onlyPressure(f.id,captive,previous)) acknowledge(p,f);
                    else { leave(p,f); continue; }
                }
                if (data.getInt("OobStudioX")!=f.dx || data.getInt("OobStudioZ")!=f.dz) {
                    var real=p.position().add(-data.getInt("OobStudioX"),0,-data.getInt("OobStudioZ"));
                    data.putInt("OobStudioX",f.dx);
                    data.putInt("OobStudioZ",f.dz);
                    horizons.remove(p);
                    nearby(f,BlockPos.containing(real));
                    p.teleportTo(real.x+f.dx,real.y,real.z+f.dz);
                }
                // A friend may have restored this print while the traveller was offline.
                if (data.getLong("OobPhotoReset")!=f.data.getLong("Reset")) afterReset(p,f);
                boolean wasLost=data.getBoolean(LOST);
                if (wasLost || p.getY()<Scene.LOW || PhotoMargin.depth(f,p.getX(),p.getZ())>PhotoMargin.LIMIT) {
                    if (!wasLost) {
                        // Send the road origin before the correction to the safe position.
                        lose(p,f);
                        sync(p,f);
                    }
                    stayLost(p,f);
                } else {
                    if (f.contains(p.blockPosition())) f.safe.put(p.getUUID(),p.position());
                    if (tick%5==0 || !f.loaded.contains(f.key(f.toSource(p.blockPosition()))) && f.contains(p.blockPosition()))
                        nearby(f,f.toSource(p.blockPosition()));
                }
                if (f.loaded.contains(f.key(f.center))) f.edge.place(f,studio());
                if (f.edge.step(this,f,p)) continue;
                f.surface.step(this,f,p);
                if (tick%2==0 && wasLost==data.getBoolean(LOST)) sync(p,f);
            }
            if (tick%2==0 && p.level()!=studio() && tick<=viewers.getOrDefault(p.getUUID(),-1L)) {
                Photo watched=album.get(viewing.get(p.getUUID()));
                if (watched!=null) {
                    if (watched.playing || tick%4==0) sync(p,watched);
                    watched.lastUse=tick;
                }
            }
        }
        for (var it=album.active.values().iterator();it.hasNext();) {
            Photo f=it.next();
            PhotoSites.tick(this,f);
            if (!f.loaded.isEmpty() && studio()!=null) {
                Scene.followResidents(f,studio());
                if (tick%10==0) {
                    var keep=new HashSet<Long>();
                    for (var player:studio().players()) {
                        var data=player.getPersistentData();
                        if (!data.hasUUID(IN) || !data.getUUID(IN).equals(f.id)) continue;
                        var cp=new ChunkPos(f.toSource(player.blockPosition()));
                        int radius=Math.max(3,server.getPlayerList().getViewDistance());
                        for (long key:f.loaded) {
                            int x=ChunkPos.getX(key),z=ChunkPos.getZ(key);
                            if (Math.max(Math.abs(x-cp.x),Math.abs(z-cp.z))>radius) continue;
                            if (Math.max(Math.abs(x-cp.x),Math.abs(z-cp.z))<=3 ||
                                    studio().getChunkSource().getChunkNow(x+(f.dx>>4),z+(f.dz>>4))!=null)
                                keep.add(key);
                        }
                    }
                    f.focus.keep(f,studio(),keep);
                    int was=f.loaded.size();
                    Scene.retire(f,studio(),keep);
                    if (was!=0 && f.loaded.isEmpty()) album.save(f);
                }
            }
            if (f.playing) {
                if (tick-f.lastUse>60 || !f.looping() && (f.speed>0?f.time>=f.end:f.time<=-f.before())) {
                    f.playing=false;
                    f.fraction=0;
                } else {
                    int ticks=f.fraction+f.speed;
                    if (ticks/4!=0) {
                        int target=f.time+ticks/4;
                        if (f.looping()) {
                            // Show both endpoints even at 4x. A wrap is a seek, never a sound crossing.
                            if (f.speed>0 && f.time==f.loopB) { target=f.loopA; f.seekSerial++; }
                            else if (f.speed<0 && f.time==f.loopA) { target=f.loopB; f.seekSerial++; }
                            else target=Math.max(f.loopA,Math.min(f.loopB,target));
                        }
                        seek(f,target);
                    }
                    f.fraction=ticks%4;
                }
            }
            boolean sleeping=tick-f.lastUse>60;
            if (sleeping) f.stopLoop();
            if (!f.loaded.isEmpty() && (sleeping || tick%1200==0)) {
                Scene.store(f,studio());
                if (sleeping) Scene.retire(f,studio(),Set.of());
                album.save(f);
            }
            if (sleeping && f.takes.stream().noneMatch(s -> s.running(origin)) && f.suppressed<=tick && tick-f.lastUse>1200) {
                album.save(f);
                if (f.saves.get()==0 && !f.dirty) it.remove();
            }
        }
    }
}
