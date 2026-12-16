package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.CollisionContext;

/** A print has a fixed viewpoint. Read sleeping columns directly, never ticket them to inspect a sight line. */
final class PhotoPortrait {
    private record Runs(int[] ends,int[] ids,ListTag palette) {
        static Runs read(CompoundTag column) {
            var base=column.getCompound(column.contains("Now")?"Now":"Base");
            int[] runs=base.getIntArray("Runs");
            int[] ends=new int[runs.length/2],ids=new int[ends.length];
            int n=0;
            for (int i=0;i<ends.length;i++) {
                ids[i]=runs[i*2];
                ends[i]=(n+=runs[i*2+1]);
            }
            return new Runs(ends,ids,base.getList("Palette",10));
        }
        BlockState state(Photo f,ServerLevel sl,BlockPos pos) {
            int i=((pos.getY()-Scene.LOW)<<8)|((pos.getZ()&15)<<4)|(pos.getX()&15);
            int n=Arrays.binarySearch(ends,i+1);
            return f.film.resolve(sl,palette.getCompound(ids[n<0?-n-1:n]));
        }
    }
    private final Photo f;
    private final PhotoLens lens;
    private final ServerLevel sl;
    private final Map<Long,Runs> sleeping=new HashMap<>();
    private final ListTag view=new ListTag();
    private final Set<UUID> real=new HashSet<>();

    PhotoPortrait(Photo f,ServerLevel sl) {
        this.f=f;
        this.sl=sl;
        lens=PhotoLens.from(f);
    }
    private boolean hidden(Vec3 target) {
        return BlockGetter.traverseBlocks(lens.eye(),target,sl,(level,pos)->{
            if (pos.getY()<Scene.LOW || pos.getY()>=Scene.HIGH) return null;
            long key=f.key(f.toSource(pos));
            var column=f.terrain.get(key);
            if (column==null) return null;
            var chunk=f.loaded.contains(key)?sl.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4):null;
            var state=chunk!=null?chunk.getBlockState(pos):sleeping.computeIfAbsent(key,k->Runs.read(column)).state(f,sl,pos);
            if (state.isAir() || state.getVisualShape(sl,pos,CollisionContext.empty()).isEmpty()) return null;
            return state.getVisualShape(sl,pos,CollisionContext.empty()).clip(lens.eye(),target,pos)==null?null:Boolean.TRUE;
        },level->Boolean.FALSE);
    }
    private void include(CompoundTag actor,double eyeHeight) {
        Vec3 base=new Vec3(actor.getDouble("X"),actor.getDouble("Y"),actor.getDouble("Z"));
        if (actor.getBoolean("Absent")) return;
        if (actor.contains("GateView") || actor.contains("FluidView")) {
            if (PhotoLens.surface(actor.getInt("GateView"),base,actor.getFloat("GateYaw"),
                    point->point.distanceToSqr(lens.eye())<=96*96 && lens.forward().dot(point.subtract(lens.eye()))>.12 &&
                            !hidden(point))) view.add(actor);
            return;
        }
        Vec3 eye=base.add(0,eyeHeight,0);
        if (eye.distanceToSqr(lens.eye())>96*96 || lens.forward().dot(eye.subtract(lens.eye()))<.12) return;
        if (hidden(eye) && hidden(base.add(0,.4*eyeHeight,0))) return;
        view.add(actor);
    }
    private void live(LivingEntity e) {
        real.add(e.getUUID());
        if (e instanceof com.abovethememe.entity.ImpostorEntity imp) {
            var face=PhotoFace.record(imp);
            face.putLong("LiveTick",e.level().getGameTime());
            include(face,e.getEyeHeight());
            return;
        }
        var row=FrameHistory.describe(e,e.getUUID(),e.getName().getString());
        row.putLong("LiveTick",e.level().getGameTime());
        if (e instanceof ServerPlayer player && Photos.current!=null) {
            Photos.current.motion.record(player,Photos.current.now(),row);
        }
        if (!(e instanceof ServerPlayer)) {
            row.putString("Mob",BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString());
            row.putBoolean("Baby",e.isBaby());
            if (e instanceof net.minecraft.world.entity.animal.Sheep sheep) {
                row.putInt("Color",sheep.getColor().getId());
                row.putBoolean("Sheared",sheep.isSheared());
            }
        }
        include(row,e.getEyeHeight());
    }
    private void sleeping(CompoundTag data,int index) {
        if (data.getBoolean("Prop") || FilmObjects.missingMob(data.getCompound("Body"))) return;
        var pos=new Vec3(data.getDouble("X"),data.getDouble("Y"),data.getDouble("Z"));
        if (f.loaded.contains(f.key(BlockPos.containing(pos)))) return;
        var body=data.getCompound("Body");
        if (body.getBoolean("Invisible")) return;
        var row=new CompoundTag();
        row.putUUID("Key",data.hasUUID("Original")?data.getUUID("Original"):new UUID(f.id.getLeastSignificantBits(),index));
        row.putString("Mob",body.getString("id"));
        row.putBoolean("Ground",body.getBoolean("OnGround"));
        row.putDouble("X",pos.x+f.dx); row.putDouble("Y",pos.y); row.putDouble("Z",pos.z+f.dz);
        row.putFloat("Yaw",body.getList("Rotation",5).getFloat(0));
        row.putFloat("Body",row.getFloat("Yaw"));
        row.putFloat("Pitch",body.getList("Rotation",5).getFloat(1));
        row.putBoolean("Baby",body.getInt("Age")<0 || body.getBoolean("IsBaby"));
        row.putInt("Color",body.getInt("Color"));
        row.putBoolean("Sheared",body.getBoolean("Sheared"));
        PhotoFace.sleeping(row,data,body);
        include(row,row.contains("Eye")?row.getFloat("Eye"):row.getBoolean("Baby")?.45:1.15);
    }
    ListTag capture(boolean snapshot) {
        for (ServerPlayer p:sl.players()) {
            var d=p.getPersistentData();
            if (d.hasUUID(Photos.IN) && f.id.equals(d.getUUID(Photos.IN)) && !d.getBoolean(Photos.LOST) && !p.isInvisible())
                live(p);
        }
        var poses=FrameHistory.poses(f);
        if (f.time>=0 || snapshot) {
            // After a cut, pre-shutter footage can start at zero on the new timeline.
            Set<UUID> projected=new HashSet<>();
            if (!snapshot) for (var raw:poses) {
                var p=(CompoundTag)raw;
                if (p.getBoolean("PastAnimal")) projected.add(p.getUUID("Key"));
            }
            for (var e:f.residents.values()) if (e instanceof LivingEntity l && l.isAlive() && !l.isInvisible()) {
                var tags=l.getPersistentData();
                if (!tags.hasUUID("OobPhotoRole") || !projected.contains(tags.getUUID("OobPhotoRole"))) live(l);
            }
            int i=0;
            for (var data:f.list(f.data.contains("Live")?"Live":"Creatures")) {
                var row=(CompoundTag)data;
                if (!row.hasUUID("Role") || !projected.contains(row.getUUID("Role"))) sleeping(row,i);
                i++;
            }
        }
        for (var t:poses) {
            var row=(CompoundTag)t;
            var id=row.getUUID("Key");
            boolean missing=FilmObjects.absent(row.getString("Mob"),BuiltInRegistries.ENTITY_TYPE);
            if (!row.getBoolean("Outside") && !missing && (snapshot || f.time==0 && (real.contains(id) || f.subjects.contains(id)))) continue;
            // A visitor can watch their earlier self. Give only the projected copy
            // its own render key, keeping the original skin, pose and recording.
            if (real.contains(id)) {
                if (!row.hasUUID("CueActor")) row.putUUID("CueActor",id);
                row.putUUID("Key",new UUID(id.getMostSignificantBits() ^ Long.MIN_VALUE,id.getLeastSignificantBits()));
            }
            include(row,row.contains("Eye")?row.getFloat("Eye"):1.55);
        }
        return view;
    }
    // Printed poses are stored in source coordinates. They remain valid in another save or studio slot.
    static void print(Photo f,ServerLevel sl) {
        var actors=new PhotoPortrait(f,sl).capture(true);
        for (var t:actors) {
            var a=(CompoundTag)t;
            for (String key:List.of("LiveTick","Moment","Moving","Ahead","Behind","Reverse")) a.remove(key);
            if (a.contains(AvatarData.RIG)) PhotoMotion.attach(f,a,null);
            a.putDouble("X",a.getDouble("X")-f.dx);
            a.putDouble("Z",a.getDouble("Z")-f.dz);
        }
        f.data.put("Portrait",actors);
        f.dirty=true;
    }
    static ListTag display(Photo f,ServerLevel sl) {
        if (PhotoReel.gap(f,f.time)) return new ListTag();
        if (f.time!=0 || !f.data.contains("Portrait")) return new PhotoPortrait(f,sl).capture(false);
        var actors=f.list("Portrait").copy();
        for (var t:actors) {
            var a=(CompoundTag)t;
            a.putDouble("X",a.getDouble("X")+f.dx);
            a.putDouble("Z",a.getDouble("Z")+f.dz);
        }
        return actors;
    }
}
