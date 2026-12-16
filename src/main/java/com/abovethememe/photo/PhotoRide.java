package com.abovethememe.photo;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;

/** One immutable seat layout per run. Seat coordinates rotate about the recorded chassis. */
record PhotoRide(int style,List<Seat> seats) {
    static final int BOAT=7,CART=8,HORSE=9;
    static final int CHEST=256,SADDLE=256;
    private static final int UNIT=512;
    static int kind(Entity e) {
        var type=e.getType();
        if (type==EntityType.BOAT || type==EntityType.CHEST_BOAT) return BOAT;
        if (type==EntityType.MINECART) return CART;
        return type==EntityType.HORSE?HORSE:0;
    }
    static float heading(Entity e) { return e instanceof Horse horse?horse.yBodyRot:e.getYRot(); }
    static boolean record(Entity e) {
        return !(e instanceof Horse horse) || horse.isSaddled() || horse.isVehicle();
    }
    static int drive(Entity e) {
        if (e instanceof Boat boat) return phase(boat,0) | phase(boat,1)<<16;
        if (e instanceof Horse horse) return Math.round(horse.getStandAnim(1)*255)
                | Math.round(horse.getEatAnim(1)*255)<<8
                | (Math.round(Mth.wrapDegrees(horse.getYHeadRot()-horse.yBodyRot)*128)&65535)<<16;
        return 0;
    }
    private static int phase(Boat boat,int side) {
        return Math.round(boat.getRowingTime(side,1)*(float)(65536/(2*Math.PI)))&65535;
    }
    record Seat(UUID actor,int x,int y,int z) {
        static Seat of(Entity vehicle,Entity passenger) {
            Vec3 d=passenger.position().subtract(vehicle.position()).yRot((float)Math.toRadians(heading(vehicle)));
            return new Seat(passenger.getUUID(),quantize(d.x),quantize(d.y),quantize(d.z));
        }
        private static int quantize(double v) { return Mth.clamp((int)Math.round(v*UNIT),-8*UNIT,8*UNIT); }
        Vec3 local() { return new Vec3(x,y,z).scale(1.0/UNIT); }
        static Vec3 world(PhotoProps.Pose p,Vec3 local) {
            return p.at().add(local.yRot((float)Math.toRadians(-p.yaw())));
        }
        CompoundTag save() {
            var row=new CompoundTag();
            row.putUUID("Actor",actor);
            row.putIntArray("Offset",new int[]{x,y,z});
            return row;
        }
    }
    static int coat(Horse horse) { return horse.getVariant().getId() | horse.getMarkings().getId()<<4; }
    static PhotoRide capture(Entity e,PhotoRide prev) {
        int style=0;
        if (e instanceof Boat boat) style=boat.getVariant().ordinal() | (e.getType()==EntityType.CHEST_BOAT?CHEST:0);
        if (e instanceof Horse horse) style=coat(horse) | (horse.isSaddled()?SADDLE:0);
        if (!e.isVehicle() && prev!=null && prev.style==style && prev.seats.isEmpty()) return prev;
        List<Seat> seats=List.of();
        if (e.isVehicle()) {
            var list=new ArrayList<Seat>(2);
            for (var passenger:e.getPassengers()) {
                if (!(passenger instanceof LivingEntity) || passenger.isInvisible()) continue;
                list.add(Seat.of(e,passenger));
                if (list.size()==2) break;
            }
            seats=List.copyOf(list);
        }
        return new PhotoRide(style,seats);
    }
    static PhotoRide read(CompoundTag row) {
        int style=row.getInt("Style");
        var list=row.getList("Seats",10);
        if (style<0 || style>511 || list.size()>(row.getInt("Kind")==BOAT?2:1)) return null;
        var seats=new ArrayList<Seat>(list.size());
        for (var raw:list) {
            var s=(CompoundTag)raw;
            var d=s.getIntArray("Offset");
            if (!s.hasUUID("Actor") || d.length!=3) return null;
            for (int v:d) if (v < -8*UNIT || v>8*UNIT) return null;
            var actor=s.getUUID("Actor");
            if (actor.equals(row.getUUID("Object")) || !seats.isEmpty() && seats.get(0).actor.equals(actor)) return null;
            seats.add(new Seat(actor,d[0],d[1],d[2]));
        }
        return new PhotoRide(style,List.copyOf(seats));
    }
    void write(CompoundTag row) {
        if (style!=0) row.putInt("Style",style);
        if (seats.isEmpty()) return;
        var list=new ListTag();
        for (var seat:seats) list.add(seat.save());
        row.put("Seats",list);
    }
    static UUID key(CompoundTag pose) { return pose.getUUID(pose.hasUUID("CueActor")?"CueActor":"Key"); }
    static int take(CompoundTag pose) { return pose.getInt(pose.contains("CueTake")?"CueTake":"Take"); }
}
