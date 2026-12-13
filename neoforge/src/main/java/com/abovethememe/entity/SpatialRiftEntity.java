package com.abovethememe.entity;

import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.kindness.KindnessDamageGuard;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.UUID;

public class SpatialRiftEntity extends Entity {
    public static final int TYPE_DEFLECT_SHIELD = 0;
    public static final int TYPE_DESKTOP_PORTAL_ENTRY = 1;
    public static final int TYPE_DESKTOP_PORTAL_ANCHOR = 2;

    private static final EntityDataAccessor<Integer> DATA_RIFT_TYPE =
            SynchedEntityData.defineId(SpatialRiftEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_RIFT_YAW =
            SynchedEntityData.defineId(SpatialRiftEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_LIFE_TICKS =
            SynchedEntityData.defineId(SpatialRiftEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_MAX_LIFE =
            SynchedEntityData.defineId(SpatialRiftEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_PERSISTENT =
            SynchedEntityData.defineId(SpatialRiftEntity.class, EntityDataSerializers.BOOLEAN);

    @Nullable
    private UUID ownerUuid;
    @Nullable
    private transient WeakReference<ServerPlayer> cachedOwnerPlayer;

    public SpatialRiftEntity(EntityType<? extends SpatialRiftEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public void setOwner(@Nullable Entity owner) {
        this.ownerUuid = owner != null ? owner.getUUID() : null;
        this.cachedOwnerPlayer = owner instanceof ServerPlayer sp ? new WeakReference<>(sp) : null;
    }

    @Nullable
    public ServerPlayer getCachedOwnerPlayer() {
        ServerPlayer sp = cachedOwnerPlayer != null ? cachedOwnerPlayer.get() : null;
        return (sp != null && sp.isAlive() && !sp.isRemoved()) ? sp : null;
    }

    @Nullable
    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public int getRiftType() {
        return this.entityData.get(DATA_RIFT_TYPE);
    }

    public void setRiftType(int riftType) {
        this.entityData.set(DATA_RIFT_TYPE, riftType);
    }

    public float getRiftYaw() {
        return this.entityData.get(DATA_RIFT_YAW);
    }

    public void setRiftYaw(float yaw) {
        this.entityData.set(DATA_RIFT_YAW, yaw);
    }

    public int getLifeTicks() {
        return this.entityData.get(DATA_LIFE_TICKS);
    }

    public void setLifeTicks(int ticks) {
        int safe = Math.max(1, ticks);
        this.entityData.set(DATA_LIFE_TICKS, safe);
        this.entityData.set(DATA_MAX_LIFE, Math.max(safe, this.entityData.get(DATA_MAX_LIFE)));
    }

    public int getMaxLifeTicks() {
        return Math.max(1, this.entityData.get(DATA_MAX_LIFE));
    }

    public boolean isPersistentRift() {
        return this.entityData.get(DATA_PERSISTENT);
    }

    public void setPersistentRift(boolean persistent) {
        this.entityData.set(DATA_PERSISTENT, persistent);
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isAttackable() {
        return true;
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        builder.define(DATA_RIFT_TYPE, TYPE_DEFLECT_SHIELD);
        builder.define(DATA_RIFT_YAW, 0.0f);
        builder.define(DATA_LIFE_TICKS, 100);
        builder.define(DATA_MAX_LIFE, 100);
        builder.define(DATA_PERSISTENT, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (!isPersistentRift()) {
            int life = getLifeTicks() - 1;
            if (!level().isClientSide) {
                this.entityData.set(DATA_LIFE_TICKS, life);
            }
            if (life <= 0) {
                if (!level().isClientSide) {
                    discard();
                }
                return;
            }
        }

        int riftType = getRiftType();
        if (level().isClientSide) {
            if (tickCount % 5 == 0) {
                double angle = tickCount * 0.18 + random.nextDouble() * 0.6;
                double rad = (riftType != TYPE_DEFLECT_SHIELD) ? 1.15 : 0.75;
                level().addParticle(
                        ParticleTypes.END_ROD,
                        getX() + Math.cos(angle) * rad,
                        getY() + 0.4 + random.nextDouble() * 2.3,
                        getZ() + Math.sin(angle) * rad,
                        -Math.cos(angle) * 0.025, 0.015, -Math.sin(angle) * 0.025
                );
            }
            return;
        }

        ServerLevel serverLevel = (ServerLevel) level();

        // Physical walk-in Desktop Portal Entry (type 1) or Active Host Anchor (type 2)
        if (riftType == TYPE_DESKTOP_PORTAL_ENTRY || riftType == TYPE_DESKTOP_PORTAL_ANCHOR) {
            AABB enterBox = new AABB(getX() - 1.35, getY() - 0.5, getZ() - 1.35,
                    getX() + 1.35, getY() + 2.8, getZ() + 1.35);
            List<ServerPlayer> walkers = serverLevel.getEntitiesOfClass(ServerPlayer.class, enterBox,
                    sp -> sp.isAlive() && !sp.isSpectator()
                            && !com.abovethememe.core.authorbrush.VoidPrisonManager.isImprisoned(sp.getUUID())
                            && !com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.isPlayerCaptive(sp));
            for (ServerPlayer sp : walkers) {
                boolean alreadyWalking = com.abovethememe.capability.sever.SeveredCapabilityProvider.get(sp)
                        .map(c -> c.getDesktopWalkTicks() > 0).orElse(false);
                if (alreadyWalking) {
                    continue;
                }
                long graceUntil = sp.getPersistentData().getLong("abovethememe:desktop_reenter_grace");
                if (serverLevel.getGameTime() >= graceUntil) {
                    ConceptKnifeDispatcher.enterDesktopWalkFromPortal(sp, this);
                    return;
                }
            }
        }

        // Deflect / slice hostile incoming projectiles
        AABB riftBox = getBoundingBox().inflate(1.2);
        List<Projectile> incoming = serverLevel.getEntitiesOfClass(Projectile.class, riftBox,
                p -> p.isAlive() && !p.getPersistentData().getBoolean(KindnessDamageGuard.KINDNESS_PROJECTILE_TAG));

        for (Projectile proj : incoming) {
            if (ownerUuid != null && proj.getOwner() != null && ownerUuid.equals(proj.getOwner().getUUID())) {
                continue;
            }
            serverLevel.sendParticles(ParticleTypes.END_ROD, proj.getX(), proj.getY(), proj.getZ(), 6, 0.15, 0.15, 0.15, 0.04);
            serverLevel.playSound(null, proj.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.4f, 1.8f);
            proj.discard();
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setRiftType(tag.getInt("riftType"));
        setRiftYaw(tag.getFloat("riftYaw"));
        if (tag.contains("maxLife")) {
            this.entityData.set(DATA_MAX_LIFE, Math.max(1, tag.getInt("maxLife")));
        }
        setLifeTicks(tag.contains("lifeTicks") ? tag.getInt("lifeTicks") : 100);
        setPersistentRift(tag.getBoolean("persistentRift"));
        ownerUuid = tag.hasUUID("ownerUuid") ? tag.getUUID("ownerUuid") : null;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("riftType", getRiftType());
        tag.putFloat("riftYaw", getRiftYaw());
        tag.putInt("lifeTicks", getLifeTicks());
        tag.putInt("maxLife", getMaxLifeTicks());
        tag.putBoolean("persistentRift", isPersistentRift());
        if (ownerUuid != null) {
            tag.putUUID("ownerUuid", ownerUuid);
        }
    }
}
