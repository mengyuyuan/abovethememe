package com.abovethememe.entity;

import com.abovethememe.core.longji.DragonSpine;
import com.abovethememe.core.longji.SpineForm;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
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
    }

    public void start(DragonSpine cast,SpineForm form,Vec3 origin,Vec3 direction) {
        this.cast=cast;
        setPos(origin.x,origin.y,origin.z);
        entityData.set(FORM,(byte)form.ordinal());
        entityData.set(START,level().getGameTime());
        entityData.set(VECTOR,direction.toVector3f());
    }

    public SpineForm form() { return SpineForm.decode(entityData.get(FORM)); }
    public long age() { return level().getGameTime()-entityData.get(START); }
    public Vec3 vector() { return new Vec3(entityData.get(VECTOR)); }

    @Override public void tick() {
        super.tick();
        if(level().isClientSide) return;
        long t=age();
        if(cast==null || t<0 || t>=form().duration || !cast.tick(this,(int)t)) {
            if(cast!=null) cast.finish(getUUID());
            discard();
        }
    }

    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance<128*128; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
