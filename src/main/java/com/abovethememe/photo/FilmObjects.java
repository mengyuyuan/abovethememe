package com.abovethememe.photo;

import com.abovethememe.registry.ModBlocks;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

/** Interpret a negative at the point of use. The original palette, bodies and inventory rows stay intact. */
final class FilmObjects {
    private final CompoundTag data;
    private final Map<String,Integer> slots=new LinkedHashMap<>();
    private final Set<String> airborne=new HashSet<>();
    private final List<CompoundTag> originals=new ArrayList<>();
    private final Map<String,Integer> shapes=new HashMap<>();
    private final Map<String,ItemStack> items=new HashMap<>();
    int revision;
    final Set<String> extras=new HashSet<>();
    void indexObject(CompoundTag pose) {
        if (pose.getBoolean("FilmObject") && pose.hasUUID("Key") && extras.size()<FilmArt.COUNT)
            extras.add(mobKey(pose.getString("Mob"),actorId(pose)));
    }

    final SkinTrack skins;
    FilmObjects(CompoundTag data) { this.data=data; skins=new SkinTrack(data); }
    static boolean foreign(ResourceLocation key) {
        return key!=null && !key.getNamespace().equals("minecraft") && !key.getNamespace().equals("abovethememe");
    }
    private static final EquipmentSlot[] WORN=EquipmentSlot.values();
    static boolean foreignEquipment(Entity actor) {
        if (!(actor instanceof LivingEntity living)) return false;
        for (var slot:WORN) {
            var stack=living.getItemBySlot(slot);
            if (!stack.isEmpty() && foreign(BuiltInRegistries.ITEM.getKey(stack.getItem()))) return true;
        }
        return false;
    }
    static boolean absent(String id,net.minecraft.core.Registry<?> registry) {
        if (id.isEmpty()) return false;
        var key=ResourceLocation.tryParse(id);
        return key!=null && !registry.containsKey(key);
    }
    static boolean missingMob(CompoundTag body) {
        return absent(body.getString("id"),BuiltInRegistries.ENTITY_TYPE);
    }

    static String blockKey(CompoundTag state) {
        var name=new StringBuilder("b/").append(state.getString("Name"));
        var props=state.getCompound("Properties");
        for (String k:new TreeSet<>(props.getAllKeys())) name.append('/').append(k).append('=').append(props.getString(k));
        return name.toString();
    }
    static String mobKey(String type,UUID id) { return "e/"+type+"#"+id; }
    static UUID actorId(CompoundTag row) {
        // A resident gets a local role. Art is keyed to the original visible actor at exposure.
        return row.getUUID(row.hasUUID("CueActor")?"CueActor":"Key");
    }
    static UUID identity(CompoundTag row) {
        for (String key:List.of("Original","FilmId","Role","Key")) if (row.hasUUID(key)) return row.getUUID(key);
        return new UUID(0,BlockPos.containing(row.getDouble("X"),row.getDouble("Y"),row.getDouble("Z")).asLong());
    }

    CompoundTag art() { return data.getCompound(FilmArt.KEY); }
    void received(String key,byte[] bytes) {
        var art=art();
        art.putByteArray(key,bytes);
        data.put(FilmArt.KEY,art);
        items.clear();
        shapes.clear();
        revision++;
    }
    BlockState resolve(Level level,CompoundTag state) {
        if (!state.getBoolean("SnapshotUnavailable") && !absent(state.getString("Name"),BuiltInRegistries.BLOCK))
            return PhotoPort.block(level,state);
        String key=blockKey(state);
        Integer slot=slots.get(key);
        if (slot==null) {
            if (slots.size()>=127) return ModBlocks.FILM_BLOCK.get().defaultBlockState().setValue(FilmBlock.SHAPE,1);
            slot=slots.size()+1;
            slots.put(key,slot);
            originals.add(state.copy());
            revision++;
        }
        int shape=shapes.computeIfAbsent(key,k->{
            var model=FilmArt.read(art().getByteArray(k));
            return model==null?1:model.shape();
        });
        return ModBlocks.FILM_BLOCK.get().defaultBlockState().setValue(FilmBlock.SLOT,slot).setValue(FilmBlock.SHAPE,shape);
    }
    // A block may appear only in flight. A preview must not depend on loading a studio column.
    void inFlight(CompoundTag state) {
        if (airborne.size()>=FilmArt.COUNT || !absent(state.getString("Name"),BuiltInRegistries.BLOCK)) return;
        var key=blockKey(state);
        if (key.length()<=320 && !slots.containsKey(key) && airborne.add(key)) revision++;
    }
    boolean needsMesh(String key) { return slots.containsKey(key) || airborne.contains(key); }
    ListTag palette() {
        var list=new ListTag();
        for (String k:slots.keySet()) list.add(StringTag.valueOf(k));
        return list;
    }
    void restorePalette(CompoundTag snapshot) {
        var palette=snapshot.getList("Palette",10);
        for (int i=0;i<palette.size();i++) {
            var entry=palette.getCompound(i);
            if (!"abovethememe:film_block".equals(entry.getString("Name"))) continue;
            try {
                int slot=Integer.parseInt(entry.getCompound("Properties").getString("slot"));
                if (slot>0 && slot<=originals.size()) palette.set(i,originals.get(slot-1).copy());
            } catch (NumberFormatException ignored) {}
        }
    }

    static ItemStack imprint(String id,byte[] mesh) {
        var stack=new ItemStack(ModItems.FILM_ITEM.get());
        var art=FilmArt.read(mesh);
        var tag=PhotoPort.edit(stack);
        tag.putString("FilmSource",id);
        if (art!=null && mesh.length<=FilmArt.ITEM) tag.putByteArray("FilmMesh",mesh);
        PhotoPort.name(stack,Component.literal((art==null || art.label().isBlank()?id:art.label())+" · 显影"));
        return stack;
    }

    // Only touch actual item records, including nested containers. Preserve their slot and count,
    // never pass unrecognised private item data to the fallback's codec.
    void inventory(Tag value) {
        if (value instanceof ListTag rows) {
            for (var row:rows) inventory(row);
        } else if (value instanceof CompoundTag row) {
            String id=row.getString("id");
            if (row.contains("Count",99) || row.contains("count",99) || row.contains("components",10)) {
                if (absent(id,BuiltInRegistries.ITEM)) {
                    int n=row.contains("Count")?row.getInt("Count"):row.contains("count")?row.getInt("count"):1;
                    var stack=items.computeIfAbsent(id,k->imprint(k,art().getByteArray("i/"+k))).copy();
                    stack.setCount(Math.max(1,Math.min(64,n)));
                    var slot=row.get("Slot");
                    for (String k:new ArrayList<>(row.getAllKeys())) row.remove(k);
                    row.merge(PhotoPort.stack(stack));
                    if (slot!=null) row.put("Slot",slot);
                    return;
                }
                // A known vanilla stack can still carry a component supplied by an absent mod.
                var components=row.getCompound("components");
                for (String key:new ArrayList<>(components.getAllKeys()))
                    if (PhotoPort.missingComponent(key)) components.remove(key);
            }
            for (String k:row.getAllKeys()) inventory(row.get(k));
        }
    }

    static boolean extra(Entity e) {
        // Dedicated tracks already supply dropped items, arrows, vehicles and experience.
        return !(e instanceof LivingEntity) && !PropHistory.eligible(e) && PhotoRide.kind(e)==0 &&
                e.isAlive() && !e.isInvisible() && foreign(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()));
    }
    static float facing(Entity e) { return e instanceof LivingEntity living?living.yBodyRot:e.getYRot(); }
    static CompoundTag motion(Entity e,String type) {
        var row=new CompoundTag();
        row.putUUID("Skin",e.getUUID());
        row.putUUID("Key",e.getUUID());
        row.putString("Mob",type);
        row.putBoolean("FilmTrack",true);
        if (e instanceof LivingEntity living) {
            PhotoGesture.writeMouth(row,PhotoGesture.mouth(living));
            row.putFloat("Stride",living.walkAnimation.position()); row.putFloat("Pace",living.walkAnimation.speed());
        } else row.putBoolean("FilmObject",true);
        row.putDouble("X",e.getX()); row.putDouble("Y",e.getY()); row.putDouble("Z",e.getZ());
        row.putFloat("Body",facing(e)); row.putFloat("Yaw",e.getYHeadRot()); row.putFloat("Pitch",e.getXRot());
        row.putFloat("Width",e.getBbWidth()); row.putFloat("Height",e.getBbHeight());
        row.putBoolean("Ground",e.onGround());
        return row;
    }

    // Interpolate only between samples from the same take. Never bridge a cut, a teleport or a missing interval.
    static void between(Photo f,CompoundTag pose) {
        int start=pose.getInt("T");
        pose.putInt("T",f.time);
        if (start>=f.time || f.time>=start+4) return;
        for (var rows:f.frames.subMap(f.time,false,start+4,true).values()) for (var next:rows) {
            if (!next.getBoolean("FilmTrack") || !pose.getUUID("Key").equals(next.getUUID("Key"))
                    || pose.getInt("Take")!=next.getInt("Take")) continue;
            int end=next.getInt("T");
            if (!PhotoReel.intact(f.data,start,end)) return;
            double dx=next.getDouble("X")-pose.getDouble("X"),dy=next.getDouble("Y")-pose.getDouble("Y"),
                    dz=next.getDouble("Z")-pose.getDouble("Z");
            if (dx*dx+dy*dy+dz*dz>16) return;
            float t=(f.time-start)/(float)(end-start);
            pose.putDouble("X",pose.getDouble("X")+dx*t);
            pose.putDouble("Y",pose.getDouble("Y")+dy*t);
            pose.putDouble("Z",pose.getDouble("Z")+dz*t);
            for (String key:List.of("Yaw","Body","Pitch"))
                pose.putFloat(key,net.minecraft.util.Mth.rotLerp(t,pose.getFloat(key),next.getFloat(key)));
            return;
        }
    }

    // Missing resident types remain in the negative and never acquire a substitute AI.
    static void residents(Photo f,ListTag poses,Set<UUID> seen) {
        if (f.time<0) return;
        for (Tag t:f.list(f.data.contains("Live")?"Live":"Creatures")) {
            var row=(CompoundTag)t;
            var body=row.getCompound("Body");
            if (!missingMob(body) && !f.unavailableResidents.contains(identity(row))) continue;
            UUID id=identity(row);
            if (!seen.add(id)) continue;
            var pose=new CompoundTag();
            pose.putUUID("Key",id);
            pose.putString("Mob",body.getString("id"));
            pose.putDouble("X",row.getDouble("X")+f.dx);
            pose.putDouble("Y",row.getDouble("Y"));
            pose.putDouble("Z",row.getDouble("Z")+f.dz);
            pose.putFloat("Body",body.getList("Rotation",5).getFloat(0));
            pose.putFloat("Width",row.getFloat("Width"));
            pose.putFloat("Height",row.getFloat("Height"));
            pose.putInt("T",f.time);
            poses.add(pose);
        }
    }
}
