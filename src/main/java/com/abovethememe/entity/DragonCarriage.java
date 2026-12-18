package com.abovethememe.entity;

import com.abovethememe.core.longji.SpineBody;
import com.abovethememe.core.longji.CarriageMotion;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A single physical, server-driven vehicle. All nine spectral haulers and their chains
 * are articulated by the client. Only the rider and the bronze carriage collide with terrain. */
public abstract class DragonCarriage extends Entity {
    public record Toggle() {}
    public static final double SEAT=.73, TOP_SPEED=.92;
    private float side,forward;
    private long lastInput;
    private boolean jumpHeld,hop;
    private int steps;
    private Vec3 destination=Vec3.ZERO;
    private float heading;
    protected static final EntityDataAccessor<Long> START=SynchedEntityData.defineId(
            DragonCarriage.class,EntityDataSerializers.LONG);
    private final CarriageMotion motion=new CarriageMotion();

    protected DragonCarriage(EntityType<?> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }

    public static boolean toggle(ServerPlayer rider) {
        if(rider.getVehicle() instanceof DragonCarriage cart) {
            cart.dismiss();
            return true;
        }
        if(!SpineBody.active(rider)) return false;
        if(rider.getVehicle() instanceof SpineProjection seat) seat.dismiss();
        ServerLevel world=rider.serverLevel();
        DragonCarriage cart=new SpineCarriage(ModEntities.SPINE_CARRIAGE.get(),world);
        cart.getEntityData().set(START,world.getGameTime());
        cart.moveTo(rider.getX(),rider.getY(),rider.getZ(),rider.getYRot(),0);
        // Recheck with the rider's actual height, including the 1.8x form and other scale mods.
        if(!world.noCollision(cart,cart.getBoundingBox().expandTowards(0,SEAT+rider.getBbHeight()-cart.getBbHeight(),0)))
            return false;
        if(!world.addFreshEntity(cart)) return false;
        if(!rider.startRiding(cart,true)) {
            cart.discard();
            return false;
        }
        cart.refreshDimensions();
        cart.positionRider(rider);
        cart.clink(.63f,.68f);
        cart.playSound(ModSounds.DRAGON_HAUL.get(),1.27f,.96f+cart.random.nextFloat()*.07f);
        return true;
    }

    public void dismiss() {
        if(isRemoved()) return;
        clink(.68f,1.09f);
        ejectPassengers();
        discard();
    }

    private void clink(float volume,float pitch) {
        level().playSound(null,getX(),getY()+1,getZ(),SoundEvents.CHAIN_PLACE,SoundSource.PLAYERS,volume,pitch);
    }

    /** The ordinary riding input packet supplies intent, never positions or velocity. */
    public final void drive(float sideways,float ahead,boolean jump) {
        if(!Float.isFinite(sideways) || !Float.isFinite(ahead)) return;
        side=Mth.clamp(sideways,-1,1);
        forward=Mth.clamp(ahead,-1,1);
        if(jump && !jumpHeld) hop=true;
        jumpHeld=jump;
        lastInput=level().getGameTime();
    }

    public final CarriageMotion motion() { return motion; }
    public final double age(float partial) { return Math.max(0,level().getGameTime()-getEntityData().get(START)+partial); }
    public final float pace(float partial) { return (float)motion.frame(partial).pace(); }
    public final float bank(float partial) { return (float)motion.frame(partial).lean(); }

    protected final void glideTo(double x,double y,double z,float yaw) {
        destination=new Vec3(x,y,z);
        heading=yaw;
        steps=3;
        if(position().distanceToSqr(destination)>64) steps=1;
    }

    private void animate() {
        float before=getYRot();
        Vec3 previous=position();
        if(steps>0) {
            setPos(previous.lerp(destination,1.0/steps));
            setYRot(before+Mth.wrapDegrees(heading-before)/steps);
            --steps;
        }
        double speed=position().subtract(previous).horizontalDistance();
        motion.tick(getX(),getY(),getZ(),getYRot(),speed/TOP_SPEED,
                Mth.wrapDegrees(getYRot()-before)/7f,getY()-previous.y);
    }

    @Override public void tick() {
        super.tick();
        if(level().isClientSide) {
            animate();
            return;
        }
        if(!(getFirstPassenger() instanceof ServerPlayer rider) || rider.isRemoved()
                || rider.level()!=level() || !SpineBody.active(rider)) {
            dismiss();
            return;
        }
        if(Math.abs(getBbHeight()-SEAT-rider.getBbHeight())>.035) refreshDimensions();
        if(level().getGameTime()-lastInput>5) {
            side=forward=0;
            hop=jumpHeld=false;
        }
        Vec3 v=getDeltaMovement();
        double throttle=Math.min(1,Math.hypot(forward,side));
        boolean reverse=forward<-.01f;
        if(throttle>.01) {
            float wanted=rider.getYRot()-(float)Math.toDegrees(Math.atan2(reverse?-side:side,Math.abs(forward)));
            float turn=Mth.clamp(Mth.wrapDegrees(wanted-getYRot()),-8.5f,8.5f);
            setYRot(getYRot()+turn);
        }
        Vec3 axis=Vec3.directionFromRotation(0,getYRot());
        double target=throttle*(reverse?-.42:TOP_SPEED);
        double slip=throttle<.01?.22:(v.dot(axis)*target<0?.33:.15);
        Vec3 motion=v.multiply(1,0,1).lerp(axis.scale(target),slip);
        if(motion.horizontalDistanceSqr()<.000025) motion=Vec3.ZERO;

        BlockPos sample=BlockPos.containing(getX(),getY()-.11,getZ());
        var fluid=level().getFluidState(sample);
        boolean surface=fluid.is(FluidTags.WATER);
        // Float just above the bank. If summoned below the surface, pass each water block
        // instead of equilibrating at the seam between two fully submerged cells.
        double rise=Math.max(-2.7,(v.y-.08)*.98);
        if(surface) {
            double line=sample.getY()+fluid.getHeight(level(),sample)+.116;
            rise=level().getFluidState(sample.above()).is(FluidTags.WATER)
                    ? .29 : Mth.clamp((line-getY())*.68,-.16,.26);
        }
        if(hop && (onGround() || surface)) {
            rise=.61;
            clink(.51f,1.15f);
        }
        hop=false;
        Vec3 from=position();
        move(MoverType.SELF,motion.add(0,rise,0));
        Vec3 moved=position().subtract(from);
        setDeltaMovement(moved.x,verticalCollision?0:rise,moved.z);
        if(onGround() && v.y<-.29) playSound(ModSounds.DRAGON_LAND.get(),
                (float)Math.min(1.24,-v.y*1.83),.92f+random.nextFloat()*.11f);
        if(onGround()) fallDistance=0;
        if(moved.horizontalDistanceSqr()>.09 && tickCount%16==0)
            clink(.19f,.74f+random.nextFloat()*.15f);
    }

    @Override public EntityDimensions getDimensions(Pose pose) {
        Entity rider=getFirstPassenger();
        return rider==null ? super.getDimensions(pose) :
                EntityDimensions.scalable(1.66f,(float)SEAT+rider.getBbHeight());
    }
    @Override public float maxUpStep() { return 1.08f; }
    @Override protected boolean canAddPassenger(Entity p) { return getPassengers().isEmpty(); }

    @Override protected void positionRider(Entity rider,MoveFunction move) {
        if(!hasPassenger(rider)) return;
        move.accept(rider,getX(),getY()+SEAT,getZ());
        rider.fallDistance=0;
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        if(level().noCollision(rider,rider.getBoundingBox().move(position().subtract(rider.position()))))
            return position();
        return super.getDismountLocationForPassenger(rider);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
