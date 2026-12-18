package com.abovethememe.entity;

import com.abovethememe.core.longji.DragonSpine;
import com.abovethememe.core.longji.SpineForm;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import com.abovethememe.core.longji.SpineBody;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** One non-persistent origin for the whole cast, including viewers entering tracking range mid-shot. */
public final class SpineProjection extends Entity {
    private static final EntityDataAccessor<Byte> FORM =
            SynchedEntityData.defineId(SpineProjection.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> START =
            SynchedEntityData.defineId(SpineProjection.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Vector3f> VECTOR =
            SynchedEntityData.defineId(SpineProjection.class,EntityDataSerializers.VECTOR3);

    private static final EntityDataAccessor<Float> LIMIT =
            SynchedEntityData.defineId(SpineProjection.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> RUN =
            SynchedEntityData.defineId(SpineProjection.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> BEARER =
            SynchedEntityData.defineId(SpineProjection.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> CHARGED =
            SynchedEntityData.defineId(SpineProjection.class,EntityDataSerializers.BOOLEAN);
    private DragonSpine cast;

    public SpineProjection(EntityType<?> type, Level level) {
        super(type,level);
        noPhysics=true;
        setNoGravity(true);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(FORM,(byte)0);
        builder.define(START,0L);
        builder.define(VECTOR,new Vector3f());
        builder.define(LIMIT,1.2f);
        builder.define(RUN,0f);
        builder.define(BEARER,-1);
        builder.define(CHARGED,false);
    }

    public void start(DragonSpine cast,SpineForm form,LivingEntity actor,Vec3 origin,Vec3 direction) {
        entityData.set(BEARER,actor.getId());
        entityData.set(CHARGED,SpineBody.charged(actor));
        if(form==SpineForm.NINE) {
            // Respect a low ceiling without denying the ritual in a tunnel.
            int steps=12;
            while(steps>0 && !level().noCollision(actor,actor.getBoundingBox().expandTowards(0,steps*.1,0))) steps--;
            entityData.set(LIMIT,steps*.1f);
            Vec3 forward=new Vec3(direction.x,0,direction.z).normalize();
            var envelope=actor.getBoundingBox().expandTowards(0,steps*.1,0);
            int reach=13;
            while(reach>0 && !level().noCollision(actor,envelope.expandTowards(forward.scale(reach*.25)))) reach--;
            entityData.set(RUN,reach*.25f);
        }
        this.cast=cast;
        setPos(origin.x,origin.y,origin.z);
        entityData.set(FORM,(byte)form.ordinal());
        entityData.set(START,level().getGameTime());
        entityData.set(VECTOR,direction.toVector3f());
    }

    public SpineForm form() { return SpineForm.decode(entityData.get(FORM)); }
    public long age() { return level().getGameTime()-entityData.get(START); }
    public Vec3 vector() { return new Vec3(entityData.get(VECTOR)); }

    public int bearerId() { return entityData.get(BEARER); }
    public boolean charged() { return entityData.get(CHARGED); }
    public double lift(double time) { return Math.min(entityData.get(LIMIT),SpineForm.lift(time)); }

    public double advance(double time) { return entityData.get(RUN)*SpineForm.advance(time); }
    private Vec3 seat() {
        Vec3 v=vector();
        long t=age();
        return position().add(new Vec3(v.x,0,v.z).normalize().scale(advance(t))).add(0,lift(t),0);
    }

    @Override protected boolean canAddPassenger(Entity rider) {
        return form()==SpineForm.NINE && rider.getId()==bearerId() && getPassengers().isEmpty();
    }

    @Override public Vec3 getPassengerRidingPosition(Entity passenger) { return seat(); }

    @Override protected void positionRider(Entity rider,MoveFunction move) {
        if(!hasPassenger(rider)) return;
        Vec3 pos=seat();
        move.accept(rider,pos.x,pos.y,pos.z);
        rider.fallDistance=0;
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        if(level().noCollision(rider,rider.getBoundingBox().move(position().subtract(rider.position()))))
            return position();
        return super.getDismountLocationForPassenger(rider);
    }

    public void dismiss() {
        if(isRemoved()) return;
        var rider=getFirstPassenger();
        ejectPassengers();
        if(cast!=null) cast.finish(getUUID());
        if(rider instanceof Player p) SpineBody.update(p);
        discard();
    }

    @Override public void tick() {
        super.tick();
        if(level().isClientSide) return;
        long t=age();
        if(cast==null || t<0 || t>=form().duration || !cast.tick(this,(int)t)) {
            dismiss();
        }
    }

    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance<128*128; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
