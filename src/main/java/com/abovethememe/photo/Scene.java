package com.abovethememe.photo;

import com.abovethememe.core.egg.EggBond;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.*;
import java.util.*;
import java.io.IOException;
import it.unimi.dsi.fastutil.ints.IntArrayList;

/** A column is palette-compressed in horizontal runs. No raw registry numbers survive a restart. */
final class Scene {
    static final int LOW=-64, HIGH=320, CELLS=256*(HIGH-LOW);
    private static final Set<String> UNSAFE=Set.of("minecraft:command_block","minecraft:repeating_command_block",
            "minecraft:chain_command_block","minecraft:structure_block","minecraft:jigsaw","minecraft:command_block_minecart");

    // The package can be opened by another server. Never transfer functional control blocks.
    static void makePortable(CompoundTag root) {
        for (Tag t:root.getList("Chunks",10)) {
            var base=((CompoundTag)t).getCompound("Base");
            for (Tag state:base.getList("Palette",10)) inert((CompoundTag)state);
            base.getList("Blocks",10).removeIf(be -> UNSAFE.contains(((CompoundTag)be).getString("id")));
        }
        for (Tag t:root.getList("Changes",10)) {
            var change=(CompoundTag)t;
            for (var k:List.of("From","To")) inert(change.getCompound(k));
            for (var k:List.of("Prev","Next"))
                if (UNSAFE.contains(change.getCompound(k).getString("id"))) change.remove(k);
        }
    }
    private static void inert(CompoundTag state) {
        if (UNSAFE.contains(state.getString("Name"))) {
            state.putString("Name","minecraft:polished_blackstone");
            state.remove("Properties");
        }
    }
    static void validate(Photo f) throws IOException {
        if (Math.abs((long)f.center.getX())>30000000 || Math.abs((long)f.center.getZ())>30000000)
            throw new IOException("Bad location");
        for (var c:f.terrain.values()) {
            CompoundTag b=c.getCompound("Base");
            ListTag palette=b.getList("Palette",10);
            for (Tag e:palette) {
                String key=((CompoundTag)e).getString("Name");
                var id=ResourceLocation.tryParse(key);
                if (id==null || UNSAFE.contains(key))
                    throw new IOException("Unavailable block "+key);
            }
            check(b);
            if (c.contains("Now")) throw new IOException("Unexpected runtime state");
        }
        for (var entries:f.frames.values()) for (var row:entries) {
            String mob=row.getString("Mob");
            boolean validAppearance=row.hasUUID("Skin") || (!mob.isEmpty() && ResourceLocation.tryParse(mob)!=null);
            if (!row.hasUUID("Key") || !validAppearance || row.getString("Name").length()>64 ||
                    !Double.isFinite(row.getDouble("X")+row.getDouble("Y")+row.getDouble("Z")))
                throw new IOException("Invalid actor");
        }
        if (f.before()<0 || f.end<0 || f.before()>1728000 || f.end>1728000 || f.data.getString("Title").length()>256)
            throw new IOException("Invalid photo header");
        if (!f.flat() && !f.terrain.containsKey(f.key(f.center))) throw new IOException("Missing landing");
        inspect(f.data);
    }
    private static void inspect(Tag t) throws IOException {
        if (t instanceof CompoundTag c) {
            if (c.contains("Command") || c.contains("command") || UNSAFE.contains(c.getString("id")) ||
                    UNSAFE.contains(c.getString("Name"))) throw new IOException("Executable photo content");
            for (String k:c.getAllKeys()) inspect(c.get(k));
        } else if (t instanceof ListTag l) {
            for (var child:l) inspect(child);
        }
    }
    private static void check(CompoundTag b) throws IOException {
        int[] runs=b.getIntArray("Runs");
        int count=b.getList("Palette",10).size();
        long sum=0;
        if (runs.length%2!=0) throw new IOException("Incomplete runs");
        for (int i=0;i<runs.length;i+=2) {
            if (runs[i]<0 || runs[i]>=count || runs[i+1]<=0) throw new IOException("Bad block run");
            sum+=runs[i+1];
        }
        if (sum!=CELLS) throw new IOException("Incomplete column");
    }

    // Keep only scratch space. The exact-sized array published in the column is never reused.
    private static final ThreadLocal<IntArrayList> runBuffer=new ThreadLocal<>();
    static CompoundTag capture(LevelChunk chunk) {
        CompoundTag out=new CompoundTag();
        ListTag palette=new ListTag(), blocks=new ListTag();
        // Keep the appearance of an unreadable block without creating a live, empty machine on replay.
        BitSet missing=null;
        for (BlockEntity be:new ArrayList<>(chunk.getBlockEntities().values())) {
            if (be.isRemoved()) continue;
            CompoundTag tag=PhotoPort.save(be);
            if (tag==null) {
                var at=be.getBlockPos();
                if (at.getY()>=LOW && at.getY()<HIGH) {
                    if (missing==null) missing=new BitSet();
                    missing.set(((at.getY()-LOW)<<8)|((at.getZ()&15)<<4)|(at.getX()&15));
                }
                continue;
            }
            tag.putInt("x",be.getBlockPos().getX()&15);
            tag.putInt("z",be.getBlockPos().getZ()&15);
            blocks.add(tag);
        }
        var ids=new IdentityHashMap<BlockState,Integer>();
        var inert=missing==null?null:new IdentityHashMap<BlockState,Integer>();
        var runs=runBuffer.get();
        if (runs==null) runs=new IntArrayList();
        else runBuffer.remove(); // A mod callback can capture another column on this thread.
        BlockState last=null;
        boolean lastInert=false;
        int len=0;
        for (int y=LOW;y<HIGH;y+=16) {
            int index=chunk.getSectionIndex(y);
            var section=index>=0 && index<chunk.getSections().length?chunk.getSection(index):null;
            boolean empty=section==null || section.hasOnlyAir();
            for (int i=0;i<4096;i+=empty?4096:1) {
                BlockState state=empty?Blocks.AIR.defaultBlockState():section.getBlockState(i&15,i>>8,(i>>4)&15);
                boolean unavailable=missing!=null && missing.get(((y-LOW)<<8)+i);
                if (state!=last || unavailable!=lastInert) {
                    if (last!=null) runs.add(len);
                    lastInert=unavailable;
                    runs.add((unavailable?inert:ids).computeIfAbsent(state,s -> {
                        var entry=NbtUtils.writeBlockState(s);
                        if (unavailable) entry.putBoolean("SnapshotUnavailable",true);
                        palette.add(entry);
                        return palette.size()-1;
                    }).intValue());
                    last=state;
                    len=0;
                }
                len+=empty?4096:1;
            }
        }
        runs.add(len);
        int[] packed=runs.toIntArray();
        if (runs.elements().length<=32768) {
            runs.clear();
            runBuffer.set(runs);
        }
        out.put("Palette",palette);
        out.putIntArray("Runs",packed);
        out.put("Blocks",blocks);
        PhotoTicks.capture(chunk,out);
        return out;
    }

    static void add(Photo f, ServerLevel level, long key) {
        long source=key;
        key=f.atlas.place(PhotoAtlas.name(level),source);
        if (key==PhotoAtlas.NONE || f.terrain.containsKey(key)) return;
        ChunkPos pos=new ChunkPos(ChunkPos.getX(source),ChunkPos.getZ(source));
        var m=Photos.current;
        var cached=m==null?null:m.history(level).footprints.find(level,pos);
        var c=cached==null?new CompoundTag():PhotoSegments.column(cached);
        c.putInt("X",ChunkPos.getX(key));
        c.putInt("Z",ChunkPos.getZ(key));
        if (cached==null) {
            var chunk=level.getChunk(pos.x,pos.z);
            if (m!=null) m.history.step("getChunk");
            terrain(c,chunk,f.center.getY());
            if (m!=null) m.history.step("capture");
        }
        PhotoContents.imprint(c.getCompound("Base").get("Blocks"));
        f.data.getCompound("Rim").remove(Long.toString(key));
        f.list("Chunks").add(c);
        f.terrain.put(key,c);
        f.atlas.register(level,source,key,c);
        captureObjects(f,level,pos,PhotoAtlas.dx(key,source),PhotoAtlas.dz(key,source));
        if (m!=null) m.history.step(cached==null?"objects":"snapshot");
        f.dirty=true;
    }
    static void terrain(CompoundTag column,LevelChunk chunk,int fallback) {
        column.put("Base",capture(chunk));
        column.putIntArray("Outline",PhotoRelief.outline(chunk,fallback));
        column.putInt(PhotoWeather.GRID,PhotoWeather.grid(chunk));
    }

    // A neighbouring column contributes only a small height silhouette, never its block data.
    static void landscape(Photo f,ServerLevel sl) {
        if (!f.data.contains("Skyline") && PhotoAtlas.name(sl).equals(f.atlas.home))
            f.data.putIntArray("Skyline",PhotoRelief.skyline(sl,f.center));
        CompoundTag rim=f.data.getCompound("Rim");
        String dim=PhotoAtlas.name(sl);
        for (long key:f.terrain.keySet()) if (dim.equals(f.atlas.dimension(key))) border(f,sl,key,rim);
        f.data.put("Rim",rim);
    }
    // Crossing another boundary changes only the eight neighbours of the new footprint.
    static void extendLandscape(Photo f,ServerLevel sl,long key) {
        if (!f.data.contains("Rim")) { landscape(f,sl);return; }
        border(f,sl,key,f.data.getCompound("Rim"));
    }
    private static void border(Photo f,ServerLevel sl,long key,CompoundTag rim) {
        var m=Photos.current;
        for (int i=-1;i<=1;i++) for (int j=-1;j<=1;j++) {
            if (i==0 && j==0) continue;
            int x=ChunkPos.getX(key)+i,z=ChunkPos.getZ(key)+j;
            long k=ChunkPos.asLong(x,z);
            if (f.terrain.containsKey(k)) continue;
            String name=Long.toString(k);
            if (rim.contains(name)) continue;
            long source=f.atlas.source(key);
            int sx=ChunkPos.getX(source)+i,sz=ChunkPos.getZ(source)+j;
            var chunk=sl.getChunkSource().getChunkNow(sx,sz);
            int[] surface=chunk!=null?PhotoRelief.outline(chunk,f.center.getY()):
                    m!=null?m.history(sl).relief.copy(ChunkPos.asLong(sx,sz),f.center.getY()):null;
            if (surface!=null) rim.putIntArray(name,surface);
        }
    }
    static CompoundTag rim(Photo f,int x,int z) {
        CompoundTag out=new CompoundTag(),rim=f.data.getCompound("Rim");
        for (int i=-5;i<=5;i++) for (int j=-5;j<=5;j++) {
            long key=ChunkPos.asLong(x+i-(f.dx>>4),z+j-(f.dz>>4));
            int[] heights=f.terrain.containsKey(key)?f.terrain.get(key).getIntArray("Outline"):rim.getIntArray(Long.toString(key));
            if (PhotoRelief.valid(heights)) out.putIntArray(Long.toString(ChunkPos.asLong(x+i,z+j)),heights);
        }
        var profile=f.data.getIntArray("Skyline");
        if (profile.length==PhotoRelief.RAYS*PhotoRelief.BANDS) {
            out.putIntArray("Skyline",profile);
            out.putLong("Center",f.toWorld(f.center).asLong());
        }
        return out;
    }

    // Old photos may predate the missing-snapshot marker. Some mods throw while
    // constructing a default block entity, before any saved tag can be restored.
    static void projectBlock(Photo f,LevelChunk chunk,BlockPos pos,BlockState target,boolean sync) {
        try {
            FrameHistory.project(chunk,pos,target,sync);
        } catch (RuntimeException | LinkageError | StackOverflowError failure) {
            if (!target.hasBlockEntity() || chunk.getLevel().dimension()!=Photos.STUDIO) throw failure;
            BlockSnapshots.warn(target.getBlock().getClass().getName(),pos,"create",failure);
            projectInert(f,chunk,pos,target,sync);
        }
    }

    private static void projectInert(Photo f,LevelChunk chunk,BlockPos pos,BlockState target,boolean sync) {
        var state=NbtUtils.writeBlockState(target);
        state.putBoolean("SnapshotUnavailable",true);
        FrameHistory.project(chunk,pos,f.film.resolve(chunk.getLevel(),state),sync);
    }

    static void restoreBe(Photo f,LevelChunk chunk, BlockPos pos, CompoundTag saved) {
        var state=chunk.getBlockState(pos);
        if (!state.hasBlockEntity()) return;
        try {
            var be=chunk.getBlockEntity(pos);
            if (be==null || !BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()).toString().equals(saved.getString("id"))) return;
            CompoundTag copy=saved.copy();
            f.film.inventory(copy);
            copy.putInt("x",pos.getX());
            copy.putInt("y",pos.getY());
            copy.putInt("z",pos.getZ());
            PhotoPort.restore(be,copy);
        } catch (RuntimeException | LinkageError | StackOverflowError failure) {
            BlockSnapshots.warn(state.getBlock().getClass().getName(),pos,"load",failure);
            if (chunk.getLevel().dimension()==Photos.STUDIO) projectInert(f,chunk,pos,state,true);
            return;
        }
        chunk.setUnsaved(true);
        if (chunk.getLevel() instanceof ServerLevel sl) sl.getChunkSource().blockChanged(pos);
    }
    static void paste(Photo f,ServerLevel level, LevelChunk chunk, CompoundTag data) {
        int x=chunk.getPos().getMinBlockX(), z=chunk.getPos().getMinBlockZ();
        var box=new BoundingBox(x,LOW,z,x+15,HIGH-1,z+15);
        level.getBlockTicks().clearArea(box);
        level.getFluidTicks().clearArea(box);
        var states=new ArrayList<BlockState>();
        for (Tag t:data.getList("Palette",10)) states.add(f.film.resolve(level,(CompoundTag)t));
        int[] runs=data.getIntArray("Runs");
        BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos();
        int i=0;
        for (int r=0;r<runs.length;r+=2) {
            BlockState state=states.get(runs[r]);
            int until=i+runs[r+1];
            for (;i<until;i++) {
                int y=LOW+(i>>8);
                if (state.isAir() && (i&4095)==0 && until-i>=4096 && chunk.getSection(chunk.getSectionIndex(y)).hasOnlyAir()) {
                    i+=4095;
                    continue;
                }
                pos.set(x+(i&15),y,z+((i>>4)&15));
                BlockState old=chunk.getBlockState(pos);
                var target=state;
                if (state.is(Blocks.MOVING_PISTON) && PhotoPistons.projected(f,f.toSource(pos)))
                    target=Blocks.AIR.defaultBlockState();
                if (old!=target) {
                    projectBlock(f,chunk,pos.immutable(),target,false);
                }
            }
        }
        for (Tag t:data.getList("Blocks",10)) {
            CompoundTag be=(CompoundTag)t;
            int y=be.getInt("y");
            if (y>=LOW && y<HIGH) restoreBe(f,chunk,new BlockPos(x+(be.getInt("x")&15),y,z+(be.getInt("z")&15)),be);
        }
        PhotoTicks.restore(level,chunk,data);
        chunk.setUnsaved(true);
        var watching=level.getChunkSource().chunkMap.getPlayers(chunk.getPos(),false);
        if (!watching.isEmpty()) {
            var packet=new ClientboundLevelChunkWithLightPacket(chunk,level.getChunkSource().getLightEngine(),null,null);
            for (var p:watching) p.connection.send(packet);
        }
    }

    // Capture the loose contents of a new real column exactly once. These are part of
    // the scene and never become subjects whose movement expands the footprint.
    private static void captureObjects(Photo f,ServerLevel level,ChunkPos column,int dx,int dz) {
        var bounds=new AABB(column.getMinBlockX(),LOW,column.getMinBlockZ(),
                column.getMinBlockX()+16,HIGH,column.getMinBlockZ()+16);
        for (var e:level.getEntities((Entity)null,bounds,entity -> entity.isAlive() &&
                column.equals(entity.chunkPosition()) && (
                entity instanceof net.minecraft.world.entity.vehicle.AbstractMinecart ||
                entity instanceof net.minecraft.world.entity.vehicle.Boat ||
                entity instanceof net.minecraft.world.entity.decoration.HangingEntity ||
                entity instanceof net.minecraft.world.entity.item.ItemEntity))) {
            if (e.getType()==EntityType.COMMAND_BLOCK_MINECART || e.getPersistentData().getBoolean("OobShutterStand")) continue;
            // A moving vehicle may visit several newly exposed columns. Its live inventory is unique.
            boolean vehicle=PhotoRide.kind(e)!=0;
            if (vehicle && f.list("Creatures").stream().anyMatch(raw->{
                var a=(CompoundTag)raw;
                return a.hasUUID("Role") && a.getUUID("Role").equals(e.getUUID());
            })) continue;
            var saved=animal(e,dx,dz,false);
            if (saved==null) continue;
            if (vehicle) saved.putUUID("Role",e.getUUID());
            f.list("Creatures").add(saved);
            if (f.data.contains("Live")) f.list("Live").add(saved.copy());
        }
    }

    static CompoundTag animal(Entity e,int dx,int dz,boolean captive) {
        CompoundTag c=new CompoundTag(), body=new CompoundTag();
        try {
            if (!e.saveAsPassenger(body)) return null;
        } catch (RuntimeException | LinkageError | StackOverflowError failure) {
            com.abovethememe.util.EntityFactory.warn(e.getType(),failure);
            return null;
        }
        body.remove("UUID");
        body.remove("Passengers");
        if (!captive && e.level().dimension()!=Photos.STUDIO) PhotoContents.imprint(body);
        body.remove("Leash");
        body.remove("leash");
        if (e instanceof net.minecraft.world.entity.decoration.HangingEntity hanging) {
            var pos=hanging.getPos();
            c.putLong("Attachment",pos.offset(-dx,0,-dz).asLong());
        }
        if (!(e instanceof LivingEntity)) c.putBoolean("Prop",true);
        var role=e.getPersistentData();
        c.putUUID("Role",e.level().dimension()==Photos.STUDIO && role.hasUUID("OobPhotoRole") ?
                role.getUUID("OobPhotoRole"):UUID.randomUUID());
        c.put("Body",body);
        if (FilmObjects.foreign(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()))) {
            c.putUUID("FilmId",e.level().dimension()==Photos.STUDIO && role.hasUUID("OobFilmId")?
                    role.getUUID("OobFilmId"):e.getUUID());
            c.putFloat("Width",e.getBbWidth());
            c.putFloat("Height",e.getBbHeight());
        }
        if (e instanceof com.abovethememe.entity.ImpostorEntity imp) PhotoFace.sleep(c,imp);
        c.putDouble("X",e.getX()-dx);
        c.putDouble("Y",e.getY());
        c.putDouble("Z",e.getZ()-dz);
        c.putBoolean("Captured",captive);
        if (captive) c.putUUID("Original",e.getPersistentData().hasUUID("OobOriginal")?
                e.getPersistentData().getUUID("OobOriginal"):e.getUUID());
        return c;
    }
    static Entity spawn(Photo film,ServerLevel sl,CompoundTag row,Vec3 pos,boolean inside) {
        CompoundTag body=row.getCompound("Body").copy();
        if (FilmObjects.missingMob(body)) return null;
        film.film.inventory(body);
        body.remove("UUID");
        body.remove("Passengers");
        if (row.contains("Attachment")) {
            var point=film.toWorld(BlockPos.of(row.getLong("Attachment")));
            body.putInt("TileX",point.getX());
            body.putInt("TileY",point.getY());
            body.putInt("TileZ",point.getZ());
            body.putIntArray("block_pos",new int[]{point.getX(),point.getY(),point.getZ()});
        }
        Entity entity;
        try {
            entity=EntityType.create(body,sl).orElse(null);
        } catch (RuntimeException | LinkageError | StackOverflowError failure) {
            var id=net.minecraft.resources.ResourceLocation.tryParse(body.getString("id"));
            if (id!=null) com.abovethememe.util.EntityFactory.warn(BuiltInRegistries.ENTITY_TYPE.get(id),failure);
            return null;
        }
        if (entity==null || entity instanceof Player || entity.getType()==EntityType.COMMAND_BLOCK_MINECART) return null;
        entity.setUUID(UUID.randomUUID());
        if (!inside) {
            // A horse needs a wider exit than the person holding the paper.
            var clear=Photos.landing(sl,pos,entity);
            if (clear!=null) pos=clear;
        }
        entity.moveTo(pos.x,pos.y,pos.z,entity.getYRot(),entity.getXRot());
        entity.getPersistentData().putBoolean("OobInFrame",inside && row.getBoolean("Captured"));
        if (row.hasUUID("Original")) entity.getPersistentData().putUUID("OobOriginal",row.getUUID("Original"));
        if (entity instanceof Mob mob) mob.setPersistenceRequired();
        if (!row.hasUUID("Role")) row.putUUID("Role",UUID.randomUUID());
        UUID role=row.getUUID("Role");
        entity.getPersistentData().remove("OobFilmId");
        if (inside) {
            if (row.hasUUID("FilmId")) entity.getPersistentData().putUUID("OobFilmId",row.getUUID("FilmId"));
            entity.getPersistentData().putUUID("OobPhotoRole",role);
            entity.getPersistentData().putUUID("OobPhotoRoom",film.id);
        } else {
            entity.getPersistentData().remove("OobPhotoRole");
            entity.getPersistentData().remove("OobPhotoRoom");
        }
        if (!sl.addFreshEntity(entity)) return null;
        if (entity instanceof LivingEntity living) EggBond.arriveFromPhoto(living,film.id,role,!inside);
        return entity;
    }

    static LevelChunk chunk(Photo f,ServerLevel sl,long key) {
        ChunkPos cp=new ChunkPos(key);
        return sl.getChunk(cp.x+(f.dx>>4),cp.z+(f.dz>>4));
    }
    static void load(Photo f,ServerLevel sl,long key) {
        if (!f.terrain.containsKey(key) || !f.loaded.add(key)) return;
        f.writing=true;
        try {
            LevelChunk c=chunk(f,sl,key);
            CompoundTag col=f.terrain.get(key);
            var area=new AABB(c.getPos().getMinBlockX(),LOW,c.getPos().getMinBlockZ(),
                    c.getPos().getMinBlockX()+16,HIGH,c.getPos().getMinBlockZ()+16);
            for (Entity e:sl.getEntities((Entity)null,area,e -> !(e instanceof Player) && e.chunkPosition().equals(c.getPos()))) {
                if (!f.residents.containsKey(e.getUUID())) e.discard();
            }
            paste(f,sl,c,col.getCompound(col.contains("Now")?"Now":"Base"));
            for (Tag t:f.list(f.data.contains("Live")?"Live":"Creatures")) {
                CompoundTag a=(CompoundTag)t;
                Vec3 at=new Vec3(a.getDouble("X"),a.getDouble("Y"),a.getDouble("Z"));
                if (Double.isFinite(at.x+at.y+at.z) && f.key(BlockPos.containing(at))==key) {
                    addResident(f,sl,a,at.add(f.dx,0,f.dz));
                }
            }
            int from=col.contains("Cursor")?col.getInt("Cursor"):col.getInt("BaseTime");
            FrameHistory.seekBlocks(f,sl,from,f.time,key);
        } finally { f.writing=false; }
    }

    // A nearby column is authoritative until checkpointed. Never ask the engine to
    // generate or force-load a distant column just to save it.
    static void addResident(Photo f,ServerLevel sl,CompoundTag row,Vec3 position) {
        var e=spawn(f,sl,row,position,true);
        var identity=FilmObjects.identity(row);
        if (e==null) f.unavailableResidents.add(identity);
        else {
            f.unavailableResidents.remove(identity);
            f.residents.put(e.getUUID(),e);
            f.lastGround.put(e.getUUID(),e.position());
        }
    }

    // Entity sections can still be hidden between addFreshEntity and the first player tick.
    // Keep newly placed animals visible to the checkpoint even during that interval.
    private static Collection<Entity> current(Photo f,ServerLevel sl) {
        f.residents.values().removeIf(e -> e.isRemoved() || e.level()!=sl);
        for (Entity e:sl.getAllEntities()) {
            if (!(e instanceof Player) && !e.isRemoved() && f.loaded.contains(f.key(f.toSource(e.blockPosition()))))
                f.residents.put(e.getUUID(),e);
        }
        return List.copyOf(f.residents.values());
    }

    static void store(Photo f,ServerLevel sl) {
        checkpoint(f,sl,new HashSet<>(f.loaded),false);
    }

    static void retire(Photo f,ServerLevel sl,Set<Long> keep) {
        var retiring=new HashSet<>(f.loaded);
        retiring.removeAll(keep);
        checkpoint(f,sl,retiring,true);
    }

    private static void checkpoint(Photo f,ServerLevel sl,Set<Long> keys,boolean retire) {
        if (keys.isEmpty() || sl==null) return;
        var it=keys.iterator();
        while (it.hasNext()) {
            long key=it.next();
            var cp=new ChunkPos(key);
            var chunk=sl.getChunkSource().getChunkNow(cp.x+(f.dx>>4),cp.z+(f.dz>>4));
            if (chunk==null) {
                // If the engine unloaded it first, retain the last known checkpoint.
                it.remove();
                f.loaded.remove(key);
                continue;
            }
            CompoundTag col=f.terrain.get(key);
            var snapshot=capture(chunk);
            f.film.restorePalette(snapshot);
            col.put("Now",snapshot);
            col.putInt("Cursor",f.time);
        }
        if (keys.isEmpty()) return;
        ListTag live=new ListTag();
        Set<UUID> migrated=new HashSet<>();
        Set<UUID> failedSaves=new HashSet<>();
        List<Entity> sleep=new ArrayList<>();
        for (Entity e:current(f,sl)) {
            long current=f.key(f.toSource(e.blockPosition()));
            if (!f.loaded.contains(current)) continue;
            var saved=animal(e,f.dx,f.dz,e.getPersistentData().getBoolean("OobInFrame"));
            if (saved==null) {
                var tag=e.getPersistentData();
                if (tag.hasUUID("OobPhotoRole")) failedSaves.add(tag.getUUID("OobPhotoRole"));
                continue;
            }
            // Rewrite all current residents together, including animals crossing from a
            // resting column into one that is staying awake.
            if (e instanceof LivingEntity living) {
                living.getPersistentData().putUUID("OobPhotoRole",saved.getUUID("Role"));
                EggBond.enterPhoto(living,f.id,saved.getUUID("Role"));
            }
            saved.putUUID("Resident",e.getUUID());
            migrated.add(e.getUUID());
            live.add(saved);
            if (retire && keys.contains(current)) sleep.add(e);
        }
        for (Tag t:f.list(f.data.contains("Live")?"Live":"Creatures")) {
            CompoundTag a=(CompoundTag)t;
            long at=f.key(BlockPos.containing(a.getDouble("X"),0,a.getDouble("Z")));
            if (FilmObjects.missingMob(a.getCompound("Body")) || f.unavailableResidents.contains(FilmObjects.identity(a))
                    || a.hasUUID("Role") && failedSaves.contains(a.getUUID("Role"))
                    || !f.loaded.contains(at) && (!a.hasUUID("Resident") || !migrated.contains(a.getUUID("Resident")))) live.add(a);
        }
        f.data.put("Live",live);
        f.data.putBoolean("VisitSnapshot",true);
        for (Entity e:sleep) {
            f.residents.remove(e.getUUID());
            f.lastGround.remove(e.getUUID());
            e.discard();
        }
        if (retire) f.loaded.removeAll(keys);
        f.dirty=true;
    }

    static void followResidents(Photo f,ServerLevel sl) {
        var entering=new HashSet<Long>();
        var present=new HashSet<UUID>();
        for (Entity e:current(f,sl)) {
            long key=f.key(f.toSource(e.blockPosition()));
            var previous=f.lastGround.get(e.getUUID());
            if (previous==null && !f.loaded.contains(key)) continue;
            present.add(e.getUUID());
            if (f.terrain.containsKey(key)) {
                f.lastGround.put(e.getUUID(),e.position());
                if (!f.loaded.contains(key)) entering.add(key);
            } else if (previous!=null) {
                e.teleportTo(previous.x,previous.y,previous.z);
                e.setDeltaMovement(Vec3.ZERO);
            }
        }
        f.residents.keySet().retainAll(present);
        f.lastGround.keySet().retainAll(present);
        for (long key:entering) load(f,sl,key);
    }

    static boolean sameCaptive(CompoundTag original,CompoundTag live) {
        if (!original.getBoolean("Captured") || !live.getBoolean("Captured")) return false;
        String key=original.hasUUID("Role") && live.hasUUID("Role")?"Role":"Original";
        return original.hasUUID(key) && live.hasUUID(key) && original.getUUID(key).equals(live.getUUID(key));
    }

    // Prior versions only removed released captives from Live. Never recapture them on upgrade.
    static void migrateCaptives(Photo f) {
        if (f.data.getBoolean("VisitSnapshot") || !f.data.contains("Live")) return;
        var live=f.list("Live");
        f.list("Creatures").removeIf(raw -> {
            var row=(CompoundTag)raw;
            return row.getBoolean("Captured") && live.stream().noneMatch(t -> sameCaptive(row,(CompoundTag)t));
        });
        f.data.putBoolean("VisitSnapshot",true);
        f.dirty=true;
    }

    // An explicit entrance starts a new visit only when this particular print is empty.
    // Sleeping columns, joining a friend and reconnecting inside keep their checkpoints.
    static void beginVisit(Photo f,ServerLevel level) {
        for (var player:level.players()) if (Photos.inPrint(player,f.id)) return;
        if (f.loaded.isEmpty() && !f.data.contains("Live") && f.edited.isEmpty() &&
                f.terrain.values().stream().noneMatch(c -> c.contains("Now"))) return;
        restoreWorld(f,level);
        f.safe.clear();
        com.abovethememe.core.authorbrush.RealityLogLedger.resetPhoto(Photos.page(f));
        f.data.putLong("Reset",f.data.getLong("Reset")+1);
    }

    static void reset(Photo f,ServerLevel level) {
        f.time=0;
        f.playing=false;
        f.fraction=0;
        for (var key:List.of("Portrait","Cuts")) {
            if (f.data.contains("Initial"+key)) f.data.put(key,f.data.get("Initial"+key).copy());
            else f.data.remove(key);
        }
        var keys=new ArrayList<>(f.loaded);
        restoreWorld(f,level);
        for (long key:keys) load(f,level,key);
    }

    private static void restoreWorld(Photo f,ServerLevel level) {
        f.gait.changed(Integer.MIN_VALUE);
        f.edited.clear();
        for (long k:f.data.getLongArray("InitialEdits")) f.edited.add(k);
        f.data.remove("Live");
        f.data.remove("VisitSnapshot");
        for (var c:f.terrain.values()) { c.remove("Now"); c.remove("Cursor"); }
        if (!f.loaded.isEmpty()) current(f,level).forEach(Entity::discard);
        else f.residents.values().forEach(Entity::discard);
        f.loaded.clear();
        f.residents.clear();
        f.lastGround.clear();
        f.dirty=true;
    }
}
