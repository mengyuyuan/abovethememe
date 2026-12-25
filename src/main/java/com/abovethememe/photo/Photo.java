package com.abovethememe.photo;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** All coordinates in the file are source coordinates. Translation belongs to this session only. */
final class Photo {
    final CompoundTag data;
    final PhotoAtlas atlas;
    final FilmObjects film;
    final FilmMotion motion=new FilmMotion();
    final FilmDust dust;
    int avatarBytes;
    final List<PhotoTake> takes=new ArrayList<>();
    final PhotoEdge edge=new PhotoEdge();
    final PhotoSurface surface=new PhotoSurface();
    final PhotoProps props=new PhotoProps();
    final PhotoInk ink=new PhotoInk();
    final PhotoWeather weather=new PhotoWeather();
    final PhotoMotion.Gait gait=new PhotoMotion.Gait();
    final PhotoFocus focus=new PhotoFocus();
    final UUID id;
    final BlockPos center;
    final Map<Long, CompoundTag> terrain = new LinkedHashMap<>();
    final Set<Long> loaded = new HashSet<>();
    final Map<UUID,Vec3> lastGround = new HashMap<>();
    final Map<UUID,net.minecraft.world.entity.Entity> residents = new HashMap<>();
    // Keep original rows when a registered entity cannot be created in this installation.
    final Set<UUID> unavailableResidents = new HashSet<>();
    final Set<Long> edited = new HashSet<>();
    final NavigableMap<Integer,List<CompoundTag>> frames = new TreeMap<>(), changes = new TreeMap<>();
    final NavigableMap<Integer,List<CompoundTag>> cues=new TreeMap<>();
    final NavigableMap<Integer,List<CompoundTag>> bursts=new TreeMap<>();
    final NavigableMap<Integer,String> markers=new TreeMap<>();
    final NavigableMap<Integer,String> bladeMarks=new TreeMap<>();
    final Map<Integer,String> skyMarks=new HashMap<>();
    boolean hasBlade;
    final Set<UUID> subjects = new HashSet<>();
    final int dx, dz;
    int time, end, seekSerial;
    int speed=4, fraction; // Quarter-ticks, shared within a viewing session.
    int loopA,loopB;
    boolean looping() { return loopA<loopB; }
    void stopLoop() { loopA=loopB=0; }
    boolean playing, writing;
    volatile boolean dirty;
    final java.util.concurrent.atomic.AtomicInteger saves=new java.util.concurrent.atomic.AtomicInteger();
    long lastUse, suppressed, visitAt, wipeAt=-1;
    UUID visitor;
    final Map<UUID,Vec3> safe = new HashMap<>();

    Photo(CompoundTag tag, int slot) {
        data = tag;
        atlas=new PhotoAtlas(this);
        film=new FilmObjects(tag);
        id = tag.getUUID("Id");
        avatarBytes=AvatarData.size(tag.getCompound(AvatarData.KEY));
        center = BlockPos.of(tag.getLong("Center"));
        // Keep the studio islands separated even when the source was at the world border.
        dx = (((slot+200) % 400) - 200) * 131072 - (center.getX() & ~15);
        dz = (((slot / 400 + 200) % 400) - 200) * 131072 - (center.getZ() & ~15);
        time = tag.getInt("Time");
        end = tag.getInt("End");
        motion.load(this);
        for (Tag t : list("Chunks")) {
            CompoundTag chunk = (CompoundTag)t;
            int x = chunk.getInt("X"), z = chunk.getInt("Z");
            if (Math.abs(x - (long)(center.getX() >> 4)) >= 4094 || Math.abs(z - (long)(center.getZ() >> 4)) >= 4094)
                throw new IllegalArgumentException("Photo chunk outside studio region");
            if (terrain.put(ChunkPos.asLong(x,z),chunk)!=null) throw new IllegalArgumentException("Duplicate column");
            atlas.index(ChunkPos.asLong(x,z),chunk);
        }
        dust=new FilmDust(this);
        for (Tag t : list("Actors")) subjects.add(((CompoundTag)t).getUUID("Actor"));
        for (long key : tag.getLongArray("Edited")) edited.add(key);
        for (Tag t:tag.getList("Takes",10)) new PhotoTake(this,(CompoundTag)t);
        index("Frames",frames);
        index(PhotoCues.KEY,cues);
        props.load(this);
        cues.forEach((t,rows)->rows.forEach(row->PhotoCues.mark(this,t,row)));
        weather.load(this);
        // Older local negatives predate the imprint filter. Leave Now and Live intact.
        for (var column:terrain.values()) PhotoContents.imprint(column.getCompound("Base").get("Blocks"));
        for (Tag entry:tag.getList("Creatures",10)) {
            var row=(CompoundTag)entry;
            if (!row.getBoolean("Captured")) PhotoContents.imprint(row.get("Body"));
        }
        PhotoContents.imprint(tag.get("Changes"));
        index("Changes",changes);
        Scene.migrateCaptives(this);
    }

    ListTag list(String key) {
        if (!data.contains(key,Tag.TAG_LIST)) data.put(key,new ListTag());
        return data.getList(key,Tag.TAG_COMPOUND);
    }
    void index(String key, NavigableMap<Integer,List<CompoundTag>> map) {
        for (Tag t : list(key)) {
            CompoundTag row = (CompoundTag)t;
            if (map==frames) film.indexObject(row);
            map.computeIfAbsent(row.getInt("T"), k -> new ArrayList<>()).add(row);
        }
    }
    void append(boolean pose, int tick, CompoundTag record) {
        append(pose,tick,record,0);
    }
    void append(boolean pose,int tick,CompoundTag record,int take) {
        append(pose,tick,record,take,null);
    }
    void append(boolean pose,int tick,CompoundTag record,int take,CompoundTag library) {
        CompoundTag row = record.copy();
        if (!pose) {
            PhotoContents.imprint(row.get("Prev"));
            PhotoContents.imprint(row.get("Next"));
        }
        if (pose && take<takes.size() && takes.get(take).outside && takes.get(take).subjects.contains(row.getUUID("Key")))
            row.putBoolean("Outside",true);
        if (pose && row.contains(AvatarData.RIG)) PhotoMotion.attach(this,row,library);
        if (take>0) row.putInt("Take",take);
        row.putInt("T",tick);
        list(pose ? "Frames" : "Changes").add(row);
        (pose ? frames : changes).computeIfAbsent(tick,k -> new ArrayList<>()).add(row);
        if (pose) { gait.changed(tick); film.indexObject(row); }
        dirty = true;
    }
    void subject(UUID player) {
        if (!subjects.add(player)) return;
        CompoundTag entry = new CompoundTag();
        entry.putUUID("Actor",player);
        list("Actors").add(entry);
    }
    BlockPos toWorld(BlockPos pos) { return pos.offset(dx,0,dz); }
    BlockPos toSource(BlockPos pos) { return pos.offset(-dx,0,-dz); }
    long key(BlockPos pos) { return ChunkPos.asLong(pos.getX()>>4,pos.getZ()>>4); }
    boolean contains(BlockPos pos) { return terrain.containsKey(key(toSource(pos))); }
    boolean flat() { return data.getBoolean("Ordinary"); }
    int before() { return data.getInt("Before"); }
    int after() { return data.getInt("After"); }
    CompoundTag card() {
        var card=header(data,time,end,takes.size());
        card.putBoolean("Playing",playing);
        motion.describe(card);
        dust.describe(card);
        return card;
    }

    // Index repair must not decode actors, piston pages, animation tracks or terrain.
    // The live card adds playback diagnostics when the print is actually opened.
    static CompoundTag header(CompoundTag data,int time,int end,int takeCount) {
        CompoundTag card = new CompoundTag();
        for (String k : List.of("Id","Author","Title","Renamed","Cover","Mode","Ordinary","Before","After","Version","Day","DayTime","Date","Taken","Center","World"))
            if (data.contains(k)) card.put(k,data.get(k).copy());
        card.putBoolean("Imprint",data.contains("Portrait"));
        card.putBoolean("Gap",!PhotoReel.intact(data,time,time));
        if (data.contains("Cuts")) card.put("Cuts",data.get("Cuts").copy());
        card.putInt("TakeCount",takeCount);
        var models=data.getCompound(AvatarData.KEY);
        if (!models.isEmpty()) {
            int actions=0;
            for (String id:models.getAllKeys()) for (String key:models.getCompound(id).getCompound("Clips").getAllKeys())
                if (key.startsWith("+")) actions++;
            card.putInt("Characters",models.size());
            card.putInt("Expressions",actions);
        }
        card.putInt("Time",time);
        card.putInt("End",end);
        return card;
    }
    void commit() {
        motion.save(data);
        PhotoTake.save(this);
        props.save(data);
        weather.save(this);
        data.putInt("Time",time);
        data.putInt("End",end);
        data.putLongArray("Edited",edited.stream().mapToLong(Long::longValue).toArray());
    }
}
