package com.abovethememe.photo;

import com.abovethememe.mixin.client.PhotoSeatAccess;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.horse.*;
import net.minecraft.world.entity.vehicle.*;
import net.minecraft.world.phys.Vec3;

/** Resolve just the visible actors in one clock packet. No world lookup or ticking vehicles. */
final class RideDisplay {
    private static final Minecraft mc=Minecraft.getInstance();
    private record Role(int take,UUID id) {}
    private record Part(CompoundTag row,Vec3 offset) {
        boolean active(double t) {
            double dt=t-row.getInt("T");
            return dt>=0 && dt<row.getInt("Span")+1;
        }
    }
    private final ListTag vehicles=new ListTag();
    private final Map<Role,Link> links=new HashMap<>();

    RideDisplay(CompoundTag packet,ListTag actors) {
        for (var raw:packet.getList(PhotoProps.KEY,10))
            if (((CompoundTag)raw).getInt("Kind")>=PhotoRide.BOAT && ((CompoundTag)raw).getInt("Kind")<=PhotoRide.HORSE)
                vehicles.add(raw);
        if (vehicles.isEmpty()) return;
        for (var raw:actors) {
            var actor=(CompoundTag)raw;
            if (actor.hasUUID("Key") && actor.contains("Moment"))
                links.put(new Role(PhotoRide.take(actor),PhotoRide.key(actor)),new Link(vehicles));
        }
        for (var raw:vehicles) {
            var row=(CompoundTag)raw;
            int take=row.getInt("Take");
            var mount=links.get(new Role(take,row.getUUID("Object")));
            if (mount!=null && row.getInt("Kind")==PhotoRide.HORSE) mount.parts.add(new Part(row,null));
            for (var seat:PhotoRide.read(row).seats()) {
                var rider=links.get(new Role(take,seat.actor()));
                if (rider==null) continue;
                rider.parts.add(new Part(row,seat.local()));
                // A rider can be in the frame even if the horse itself was outside the lens.
                if (mount==null && row.getInt("Kind")==PhotoRide.HORSE) row.putBoolean("DrawMount",true);
            }
        }
    }
    Link link(CompoundTag actor) {
        if (links.isEmpty() || !actor.contains("Moment")) return null;
        var result=links.get(new Role(PhotoRide.take(actor),PhotoRide.key(actor)));
        return result==null || result.parts.isEmpty()?null:result;
    }
    static void detach(LivingEntity actor) {
        if (actor.getVehicle()!=null) ((PhotoSeatAccess)actor).abovethememe$photoSeat(null);
        if (actor instanceof FilmHorse horse) { horse.style=horse.coat; horse.state=0; }
    }
    static final class Link {
        final ListTag vehicles;
        final List<Part> parts=new ArrayList<>();
        Link(ListTag vehicles) { this.vehicles=vehicles; }

        void position(LivingEntity actor,double t,CompoundTag low,CompoundTag high) {
            detach(actor);
            for (var part:parts) {
                if (!part.active(t)) continue;
                var row=part.row;
                var pose=PhotoProps.pose(vehicles,row,t);
                if (part.offset==null) {
                    if (actor instanceof FilmHorse) configure(actor,row,pose);
                    continue;
                }
                Vec3 offset=part.offset;
                // A rearing horse lifts the seat. Blend it only on the same mount.
                if (t>row.getInt("T")+row.getInt("Span")) {
                    for (var next:parts) {
                        if (next.offset==null || next.row.getInt("T")!=Math.floor(t)+1
                                || !next.row.getUUID("Object").equals(row.getUUID("Object"))) continue;
                        if (offset.distanceToSqr(next.offset)<.25)
                            offset=offset.lerp(next.offset,t-Math.floor(t));
                        break;
                    }
                }
                actor.setPos(PhotoRide.Seat.world(pose,offset));
                actor.walkAnimation.setSpeed(0);
                ((PhotoSeatAccess)actor).abovethememe$photoSeat(PropDisplay.vehicle(row,pose));
                return;
            }
            // A free animal must not ease towards its next seat before the actual mount tick.
            if (high!=low && t<high.getInt("T")) for (var part:parts) {
                if (part.offset!=null && part.active(high.getInt("T"))) {
                    actor.setPos(low.getDouble("X"),low.getDouble("Y"),low.getDouble("Z"));
                    break;
                }
            }
        }
    }

    private static float paddle(int state,int side) {
        return ((state>>>(side*16))&65535)*(float)(2*Math.PI/65536);
    }
    private static final class FilmBoat extends Boat {
        int state;
        FilmBoat() { super(EntityType.BOAT,mc.level); }
        @Override public float getRowingTime(int side,float partial) { return paddle(state,side); }
    }
    private static final class FilmChestBoat extends ChestBoat {
        int state;
        FilmChestBoat() { super(EntityType.CHEST_BOAT,mc.level); }
        @Override public float getRowingTime(int side,float partial) { return paddle(state,side); }
    }
    static final class FilmHorse extends Horse {
        int coat,style,state;
        FilmHorse() { super(EntityType.HORSE,mc.level); }
        @Override public Variant getVariant() { return Variant.byId(style&15); }
        @Override public Markings getMarkings() { return Markings.byId(style>>4&15); }
        @Override public boolean isSaddled() { return (style&PhotoRide.SADDLE)!=0; }
        @Override public float getStandAnim(float partial) { return (state&255)/255f; }
        @Override public float getEatAnim(float partial) { return (state>>8&255)/255f; }
    }
    static Entity create(int key) {
        return switch (key) {
            case PhotoRide.BOAT -> new FilmBoat();
            case PhotoRide.BOAT+10 -> new FilmChestBoat();
            case PhotoRide.HORSE -> new FilmHorse();
            // Rail lookups against a visitor's world would shift the replay away from the seat.
            case PhotoRide.CART -> new Minecart(EntityType.MINECART,mc.level) {
                @Override public Vec3 getPos(double x,double y,double z) { return null; }
            };
            default -> throw new IllegalArgumentException("Unknown photo vehicle");
        };
    }
    static void configure(Entity e,CompoundTag row,PhotoProps.Pose pose) {
        int style=row.getInt("Style");
        if (e instanceof Boat boat) {
            boat.setVariant(Boat.Type.byId(style&255));
            if (e instanceof FilmBoat b) b.state=pose.state();
            if (e instanceof FilmChestBoat b) b.state=pose.state();
        }
        if (e instanceof FilmHorse horse) {
            horse.style=style; horse.state=pose.state();
            horse.setPos(pose.at());
            horse.yBodyRotO=horse.yBodyRot=pose.yaw();
            horse.yHeadRotO=horse.yHeadRot=pose.yaw()+(pose.state()>>16)/128f;
            horse.setYRot(horse.yRotO=horse.yHeadRot);
            horse.setXRot(horse.xRotO=pose.pitch());
        }
    }
}
