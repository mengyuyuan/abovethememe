package com.abovethememe.core.conceptknife;

import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.conceptknife.RelationBook.Edge;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.phys.Vec3;

/** Validate both endpoints while the original passenger list is still intact. */
public final class SeatTransfer {
    private static final ThreadLocal<LivingEntity> MOVING=new ThreadLocal<>();
    private SeatTransfer() {}

    public static boolean switching(Entity entity) { return MOVING.get()==entity; }

    static boolean vehicle(Entity e) { return e instanceof Boat || e instanceof Minecart; }

    private static boolean permitted(ServerPlayer actor,Entity mount) {
        if (!PairRelations.near(actor,mount) || mount.isPassenger() || VoidPrisonManager.isImprisoned(mount.getUUID())
                || WorldConceptHandler.isInsideActiveTimeStop(actor.serverLevel(),mount)) return false;
        if (vehicle(mount)) return true;
        if (!(mount instanceof LivingEntity living) || living.isBaby()) return false;
        if (mount instanceof AbstractHorse horse)
            return horse.isTamed() && actor.getUUID().equals(horse.getOwnerUUID()) && horse.isSaddled();
        return mount instanceof Saddleable saddled && saddled.isSaddled();
    }

    static boolean eligible(ServerPlayer actor,LivingEntity rider) {
        return rider.isPassenger() && !rider.isVehicle() && (!(rider instanceof Player) || actor==rider)
                && PairRelations.near(actor,rider) && !rider.isSleeping() && !WorldConceptHandler.isActionFrozen(actor)
                && !VoidPrisonManager.isImprisoned(rider.getUUID()) && !WorldConceptHandler.isInsideActiveTimeStop(actor.serverLevel(),rider)
                && permitted(actor,rider.getVehicle());
    }

    static boolean move(ServerPlayer actor,Edge edge,LivingEntity rider,Entity next) {
        if (!eligible(actor,rider) || !edge.data().hasUUID("Vehicle")
                || !rider.getVehicle().getUUID().equals(edge.data().getUUID("Vehicle"))
                || next==rider || next==rider.getVehicle() || !permitted(actor,next)
                || next.distanceToSqr(rider)>36 || next.isPassengerOfSameVehicle(rider)
                || next.getPassengers().stream().anyMatch(p -> p instanceof Player || p instanceof LivingEntity l && !PairRelations.near(actor,l))) return false;
        Vec3 pos=RelationCuts.seatPosition(next,rider);
        var bounds=rider.getBoundingBox().move(pos.subtract(rider.position()));
        // The vanilla seated foot offset can extend beneath a cart or boat.
        // Check the actual rider space above its base, including the head.
        if (vehicle(next) && bounds.minY<next.getY()) bounds=bounds.setMinY(next.getY());
        var level=actor.serverLevel();
        if (!level.getWorldBorder().isWithinBounds(bounds) || !level.mayInteract(actor,BlockPos.containing(pos))
                || level.getBlockCollisions(rider,bounds).iterator().hasNext()
                || !level.getEntities(rider,bounds,e->e!=next && !next.hasPassenger(e) && e.isAlive() && e.canBeCollidedWith()).isEmpty()
                || VoidPrisonManager.shouldBlockDirectTeleport(rider,pos.x,pos.y,pos.z,level.dimension())) return false;
        // Vanilla checks capacity and the mount event before it dismounts.
        // The mixin also respects a separate veto from the old vehicle.
        if (MOVING.get()!=null) return false;
        MOVING.set(rider);
        try {
            if (!rider.startRiding(next) || rider.getVehicle()!=next) return false;
            next.positionRider(rider);
            return true;
        } finally {
            MOVING.remove();
        }
    }
}
