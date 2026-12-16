package com.abovethememe.photo;

import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.phys.Vec3;

/** A piston stroke consists of a head and zero or more moving cells. Only its appearance travels. */
final class PhotoPistons {
    static final String KEY="Strokes";
    static final int SPAN=3;

    static void record(PistonMovingBlockEntity piston) {
        if (!(piston.getLevel() instanceof ServerLevel sl)) return;
        var history=PhotoCues.recording(sl);
        if (history==null || piston.isRemoved() || piston.getDirection()==null ||
                piston.getMovedState()==null || piston.getMovedState().isAir()) return;
        var pos=piston.getBlockPos();
        if (!sl.isPositionEntityTicking(pos)) return;
        var row=PhotoCues.at(piston.isExtending()?"Extend":"Retract",Vec3.atLowerCornerOf(pos));
        row.put("Moved",NbtUtils.writeBlockState(piston.getMovedState()));
        row.putInt("Facing",piston.getDirection().get3DDataValue());
        row.putBoolean("Head",piston.isSourcePiston());
        history.cue(sl.getGameTime(),row);
    }

    static boolean stroke(String kind) {
        return "Extend".equals(kind) || "Retract".equals(kind);
    }
    private static BlockPos cell(CompoundTag row) {
        return BlockPos.containing(row.getDouble("X"),row.getDouble("Y"),row.getDouble("Z"));
    }

    // The final state may arrive before the usual third tick, e.g. with a short pulse.
    static int stop(Photo f,CompoundTag row) {
        int start=row.getInt("T"),end=start+SPAN-row.getInt("Age");
        if (end<=start) return start;
        long pos=cell(row).asLong();
        for (var entry:f.changes.subMap(start,true,end,false).entrySet()) {
            var changes=entry.getValue();
            for (int i=changes.size()-1;i>=0;i--) {
                var event=changes.get(i);
                if (event.getLong("Pos")!=pos || !event.contains("To")) continue;
                if (!"minecraft:moving_piston".equals(event.getCompound("To").getString("Name")))
                    return entry.getKey();
                break;
            }
        }
        return end;
    }

    static boolean projected(Photo f,BlockPos src) {
        if (f.edited.contains(src.asLong())) return false;
        var col=f.terrain.get(f.key(src));
        if (col==null) return false;
        int t=col.getInt(col.contains("Cursor")?"Cursor":"BaseTime");
        for (var rows:f.cues.subMap(t-SPAN,false,t,true).values()) for (var row:rows)
            if (stroke(row.getString("Cue")) && src.equals(cell(row)) && t<stop(f,row)) return true;
        return false;
    }

    // Retain only the state used by the block renderer. No item or block entity payload.
    static CompoundTag appearance(CompoundTag state,boolean portable) {
        String name=state.getString("Name");
        var id=name.length()<=192?ResourceLocation.tryParse(name):null;
        if (id==null) return null;
        var clean=new CompoundTag();
        clean.putString("Name",name);
        var props=new CompoundTag();
        var original=state.getCompound("Properties");
        if (BuiltInRegistries.BLOCK.containsKey(id)) {
            for (var property:BuiltInRegistries.BLOCK.get(id).getStateDefinition().getProperties()) {
                String key=property.getName(),value=original.getString(key);
                if (!value.isEmpty() && value.length()<=128 && property.getValue(value).isPresent()) props.putString(key,value);
            }
        } else {
            // A missing block can still have a baked mesh in the portable art library.
            if (!portable || original.size()>32) return null;
            for (String key:original.getAllKeys()) {
                if (key.length()>64 || !original.contains(key,Tag.TAG_STRING) || original.getString(key).length()>128)
                    return null;
                props.putString(key,original.getString(key));
            }
        }
        if (!props.isEmpty()) clean.put("Properties",props);
        return clean;
    }

    // Include the next two server updates to keep a short stroke visible between clock packets.
    static void window(Photo f,Vec3 eye,CompoundTag clock) {
        if (f.cues.isEmpty() || PhotoReel.gap(f,f.time)) return;
        var list=new ListTag();
        for (var rows:f.cues.subMap(f.time-4,true,f.time+4,true).values()) for (var r:rows) {
            String kind=r.getString("Cue");
            if (!stroke(kind)) continue;
            int t=r.getInt("T"),age=r.getInt("Age"),face=r.getInt("Facing");
            if (age<0 || age>=SPAN || face<0 || face>=6 ||
                    !PhotoReel.intact(f.data,Math.min(t,f.time),Math.max(t,f.time))) continue;
            var src=cell(r);
            var dest=f.toWorld(src);
            if (f.edited.contains(src.asLong()) || !f.terrain.containsKey(f.key(src)) ||
                    eye.distanceToSqr(Vec3.atCenterOf(dest))>96*96) continue;
            int stop=stop(f,r);
            if (stop<=t || stop<=f.time-2) continue;
            var clean=appearance(r.getCompound("Moved"),false);
            if (clean==null) continue;
            var out=new CompoundTag();
            out.putLong("Cell",dest.asLong());
            out.putInt("Start",t-age);
            out.putInt("In",t);
            out.putInt("Stop",stop);
            out.putInt("Facing",face);
            out.putBoolean("Pull","Retract".equals(kind));
            out.putBoolean("Head",r.getBoolean("Head"));
            out.put("Moved",clean);
            list.add(out);
        }
        if (!list.isEmpty()) clock.put(KEY,list);
    }
}
