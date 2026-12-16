package com.abovethememe.entity;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.abovethememe.core.conceptknife.BladeRules;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.core.dayun.DayunManager;
import com.abovethememe.core.dayun.DayunMotion;
import com.abovethememe.photo.PhotoDayun;
import com.abovethememe.item.ContainmentBoxItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class DayunTruckEntity extends Entity {

    public static final int STATE_TELEGRAPH = 0;
    public static final int STATE_TRUCK_CHARGE = 1;
    public static final int STATE_MECH_TRANSFORM = 2;
    public static final int STATE_MECH_CHASE_SMASH = 3;
    public static final int STATE_FOLD_INTO_2D = 4;

    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(DayunTruckEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICKS =
            SynchedEntityData.defineId(DayunTruckEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> DATA_TARGET_UUID =
            SynchedEntityData.defineId(DayunTruckEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Float> DATA_LOCKED_YAW =
            SynchedEntityData.defineId(DayunTruckEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_MECH_PROGRESS =
            SynchedEntityData.defineId(DayunTruckEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_SMASH_TICKS =
            SynchedEntityData.defineId(DayunTruckEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_SMASH_REACH =
            SynchedEntityData.defineId(DayunTruckEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_SMASH_RISE =
            SynchedEntityData.defineId(DayunTruckEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_STRIDE_PHASE =
            SynchedEntityData.defineId(DayunTruckEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_STRIDE_WEIGHT =
            SynchedEntityData.defineId(DayunTruckEntity.class, EntityDataSerializers.FLOAT);

    private final com.abovethememe.core.dayun.DayunCoast coast=new com.abovethememe.core.dayun.DayunCoast();

    public boolean clearCoastingPath(LivingEntity target) {
        return level() instanceof ServerLevel sl && visible(sl,position(),target.position());
    }

    public float wheelRotation(float partial) {
        return com.abovethememe.photo.Finger.quiet(this,5)?coast.rotation(partial):(getStateTicks()+partial)*169.9f;
    }

    private int stakeout;
    private boolean naturalProjection;

    public void markNaturalProjection() {
        naturalProjection = true;
    }

    // Old worlds may have saved a truck already in the stationary stakeout.
    public void lieInWait() {
        naturalProjection=true;
        stakeout=180;
    }

    private boolean hitPrimaryTarget = false;
    private int stalledChargeTicks = 0;
    private int smashCooldown = 0;
    private Vec3 plantedAt = Vec3.ZERO;
    private boolean struckGround;
    private int detourTicks;
    private float detourYaw;
    private float beforePhase, currentPhase, beforeWeight, currentWeight;
    private int loseTargetTicks = 0;
    private Vec3 chargeStartPos = Vec3.ZERO;
    private double targetStartProj = 0.0;
    private boolean passedTarget = false;
    @Nullable
    private LivingEntity cachedPrimaryTarget = null;

    public DayunTruckEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.blocksBuilding = false;

    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        builder.define(DATA_STATE, STATE_TELEGRAPH);
        builder.define(DATA_STATE_TICKS, 0);
        builder.define(DATA_TARGET_UUID, Optional.empty());
        builder.define(DATA_LOCKED_YAW, 0.0f);
        builder.define(DATA_MECH_PROGRESS, 0.0f);
        builder.define(DATA_SMASH_TICKS, 0);
        builder.define(DATA_SMASH_REACH, 2.2f);
        builder.define(DATA_SMASH_RISE, 0.0f);
        builder.define(DATA_STRIDE_PHASE, 0.0f);
        builder.define(DATA_STRIDE_WEIGHT, 0.0f);
    }

    public int getDayunState() {
        return this.entityData.get(DATA_STATE);
    }

    public int getStateTicks() {
        return this.entityData.get(DATA_STATE_TICKS);
    }

    public float getMechProgress() {
        return this.entityData.get(DATA_MECH_PROGRESS);
    }

    public float getSmashWindup() {
        var pose = DayunMotion.pose(getSmashTicks());
        return pose.lift() * (1 - pose.swing());
    }

    public int getSmashTicks() { return entityData.get(DATA_SMASH_TICKS); }
    public float getSmashReach() { return entityData.get(DATA_SMASH_REACH); }
    public float getSmashRise() { return entityData.get(DATA_SMASH_RISE); }

    public float smashTime(float partialTick) {
        int t = getSmashTicks();
        return t == 0 ? 0 : Math.min(DayunMotion.END,t+Mth.clamp(partialTick,0f,1f));
    }

    public float stridePhase(float partialTick) {
        return level().isClientSide ? Mth.lerp(partialTick,beforePhase,currentPhase) : entityData.get(DATA_STRIDE_PHASE);
    }

    public float strideWeight(float partialTick) {
        return level().isClientSide ? Mth.lerp(partialTick,beforeWeight,currentWeight) : entityData.get(DATA_STRIDE_WEIGHT);
    }

    public void beginAmbush(@Nullable LivingEntity target, float yaw) {
        this.entityData.set(DATA_STATE, STATE_TELEGRAPH);
        this.entityData.set(DATA_STATE_TICKS, 0);
        this.entityData.set(DATA_LOCKED_YAW, yaw);
        this.entityData.set(DATA_MECH_PROGRESS, 0.0f);
        this.entityData.set(DATA_SMASH_TICKS, 0);
        this.entityData.set(DATA_SMASH_REACH, 2.2f);
        this.entityData.set(DATA_SMASH_RISE, 0.0f);
        this.entityData.set(DATA_STRIDE_PHASE, 0.0f);
        this.entityData.set(DATA_STRIDE_WEIGHT, 0.0f);
        this.entityData.set(DATA_TARGET_UUID, target != null ? Optional.of(target.getUUID()) : Optional.empty());
        this.setYRot(yaw);
        this.yRotO = yaw;
        this.hitPrimaryTarget = false;
        this.passedTarget = false;
        this.stalledChargeTicks = 0;
        this.smashCooldown = 0;
        this.struckGround = false;
        this.detourTicks = 0;
        this.setDeltaMovement(Vec3.ZERO);
        this.loseTargetTicks = 0;
        this.cachedPrimaryTarget = target;
        this.chargeStartPos = this.position();
        if (target != null) {
            Vec3 fwd = directionFromYaw(yaw);
            this.targetStartProj = target.position().subtract(this.chargeStartPos).dot(fwd);
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        int st = getDayunState();
        float prog = getMechProgress();
        if (st == STATE_FOLD_INTO_2D) {
            return EntityDimensions.scalable(2.4f, 0.25f);
        }
        if (st == STATE_MECH_CHASE_SMASH || st == STATE_MECH_TRANSFORM) {
            float t = st == STATE_MECH_CHASE_SMASH ? 1f : DayunMotion.smooth(prog);
            return EntityDimensions.scalable(Mth.lerp(t,2.6f,1.8f), Mth.lerp(t,2.9f,3.8f));
        }
        return super.getDimensions(pose);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_STATE.equals(key) || DATA_MECH_PROGRESS.equals(key)) {
            Vec3 feet = position();
            this.refreshDimensions();
            // The paper hitbox widens while it shrinks. Vanilla tries to recenter it at the
            // old torso height, which made the entire rig and resulting item jump upwards.
            if (getDayunState() == STATE_FOLD_INTO_2D) setPos(feet.x, feet.y, feet.z);
        }
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide && this.level() instanceof ServerLevel sl) {
            Entity attacker = source.getEntity();
            if (attacker instanceof LivingEntity le && source.getDirectEntity() == le
                    && (!(le instanceof ServerPlayer sp) || (!sp.isSpectator() && !WorldConceptHandler.isActionFrozen(sp)))) {
                if (BladeRules.canCutOutward(le.getMainHandItem())) {
                    DayunManager.forceFoldTruckByKnife(sl, this, le instanceof Player p ? p : null);
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!this.level().isClientSide && player instanceof ServerPlayer sp) {
            ItemStack held = sp.getItemInHand(hand);
            if (held.getItem() instanceof ContainmentBoxItem) {
                sp.displayClientMessage(Component.literal(
                                "✦ 【MEME-006】当前仅为三维投射残影！需先变成二维纸片，在主世界方块表层「二维夹层」找到本体右键骑乘驯服后再收容！")
                        .withStyle(ChatFormatting.YELLOW), true);
                return InteractionResult.FAIL;
            }
        }
        return InteractionResult.PASS;
    }

    @Override
    public void tick() {
        super.tick();
        int state = getDayunState();
        if (this.level().isClientSide) {
            beforePhase = currentPhase;
            beforeWeight = currentWeight;
            currentPhase = entityData.get(DATA_STRIDE_PHASE);
            currentWeight = entityData.get(DATA_STRIDE_WEIGHT);
            if (Math.abs(currentPhase-beforePhase)>1.6f) beforePhase = currentPhase;
            coast.clientTick(this);
            if (!com.abovethememe.photo.Finger.quiet(this,5)) spawnClientStateEffects(state, this.tickCount);
            return;
        }
        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }
        if (naturalProjection) {
            var world=com.abovethememe.world.DayunWorldData.get(sl.getServer());
            if (world.isContained() || !getUUID().equals(world.getActiveTruckUuid())) {
                discard();
                return;
            }
        }
        long quiet=com.abovethememe.photo.Finger.remaining(this,5);
        if (quiet>0) {
            coast.coast(this,sl,fallSpeed(),quiet);
            return;
        }
        coast.powered();
        if (stakeout>0) {
            tickStakeout(sl);
            return;
        }
        int stTicks = getStateTicks() + 1;
        this.entityData.set(DATA_STATE_TICKS, stTicks);

        LivingEntity primary = resolvePrimaryTarget(sl);
        if (primary == null && state == STATE_TELEGRAPH && stTicks <= 2) {
            ServerPlayer nearestSp = sl.getNearestPlayer(this, 48.0) instanceof ServerPlayer sp && !sp.isSpectator() ? sp : null;
            if (nearestSp != null) {
                double dx = nearestSp.getX() - this.getX();
                double dz = nearestSp.getZ() - this.getZ();
                float aimYaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
                beginAmbush(nearestSp, aimYaw);
                primary = nearestSp;
            }
        }
        switch (state) {
            case STATE_TELEGRAPH -> tickTelegraph(sl, primary, stTicks);
            case STATE_TRUCK_CHARGE -> tickTruckCharge(sl, primary, stTicks);
            case STATE_MECH_TRANSFORM -> tickMechTransform(sl, primary, stTicks);
            case STATE_MECH_CHASE_SMASH -> tickMechChaseSmash(sl, primary, stTicks);
            case STATE_FOLD_INTO_2D -> tickFoldInto2d(sl, stTicks);
            default -> {
                DayunManager.foldTruckInto2d(sl, this);
                this.discard();
            }
        }
    }

    private void tickStakeout(ServerLevel sl) {
        LivingEntity target=resolvePrimaryTarget(sl);
        if (stakeout==180) sl.playSound(null,blockPosition(),SoundEvents.PISTON_CONTRACT,SoundSource.HOSTILE,1.1f,.5f);
        --stakeout;
        if (target==null || !canContact(target) || target.distanceToSqr(this)>23*23 || stakeout==0) {
            stakeout=0;
            enterState(STATE_FOLD_INTO_2D);
            return;
        }
        if (stakeout%5!=0 || stakeout>140) return;
        if (stakeout>60 && target instanceof ServerPlayer p
                && !com.abovethememe.core.dayun.DayunHunt.distracted(p)) return;
        if (com.abovethememe.core.dayun.DayunHunt.watched(sl,position())
                || !com.abovethememe.core.dayun.DayunHunt.lane(sl,position(),target.position())) return;
        stakeout=0;
        beginAmbush(target,aim(target));
    }

    private void tickTelegraph(ServerLevel sl, @Nullable LivingEntity primary, int stTicks) {
        if (stTicks == 1) {
            sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 2.0f, 1.55f);
            sl.playSound(null, this.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.HOSTILE, 1.4f, 0.5f);
        } else if (stTicks == 10) {
            sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 2.0f, 1.75f);
        }
        if (stTicks >= 20) {
            this.chargeStartPos = this.position();
            Vec3 fwd = directionFromYaw(this.entityData.get(DATA_LOCKED_YAW));
            if (primary != null) {
                this.targetStartProj = primary.position().subtract(this.chargeStartPos).dot(fwd);
            }
            enterState(STATE_TRUCK_CHARGE);
        }
    }

    private void tickTruckCharge(ServerLevel sl, @Nullable LivingEntity primary, int stTicks) {
        float yaw = this.entityData.get(DATA_LOCKED_YAW);
        Vec3 fwd = directionFromYaw(yaw);
        this.setYRot(yaw);
        double speed = 1.55;
        Vec3 before = this.position();
        AABB beforeBox = this.getBoundingBox();
        this.setDeltaMovement(fwd.scale(speed).add(0.0,fallSpeed(),0.0));
        this.move(MoverType.SELF, this.getDeltaMovement());
        double movedHoriz = Math.hypot(this.getX() - before.x, this.getZ() - before.z);

        if (movedHoriz > .05) {
            Vec3 rearAxle = position().subtract(fwd.scale(2.36));
            Vec3 halfTrack = sideOf(fwd).scale(.96);
            dust(sl,rearAxle.add(halfTrack),4,.16);
            dust(sl,rearAxle.subtract(halfTrack),4,.16);
        }

        if (ServerConfig.SPEC.isLoaded() && ServerConfig.DAYUN_BREAK_SOFT_PLANTS.get()) {
            clearSoftPlants();
        }

        // Swept collision against all entities (including multi-part & small mobs) along full motion segment
        AABB hitBox = beforeBox.minmax(this.getBoundingBox()).expandTowards(fwd.scale(0.65)).inflate(0.4,0.2,0.4);
        Set<LivingEntity> victims = new LinkedHashSet<>();
        for (Entity raw : sl.getEntities(this, hitBox, Entity::isAlive)) {
            LivingEntity le = com.abovethememe.util.EntityUtils.unwrapLiving(raw);
            if (canContact(le) && visible(sl,this.position(),raw.position())) {
                victims.add(le);
            }
        }
        // A freshly joined player can be resolved by UUID before appearing in the spatial index.
        if (canContact(primary) && primary.level()==sl && hitBox.intersects(primary.getBoundingBox())
                && visible(sl,position(),primary.position())) victims.add(primary);
        Direction splatFace = Direction.getNearest(fwd.x, 0.0, fwd.z).getOpposite();
        for (LivingEntity le : victims) {
            PhotoDayun.crash(this,le);
            boolean already2d = Flat2dCapabilityProvider.get(le).map(IFlat2dCapability::is2d).orElse(false);
            Direction wallFace = hasSolidWallAhead(sl, le, fwd) ? splatFace : null;
            if (!already2d) {
                Vec3 push = fwd.scale(1.65).add(0.0, 0.45, 0.0);
                le.setDeltaMovement(push);
                le.hurtMarked = true;
                DayunManager.flattenEntityTo2d(sl, le, wallFace, false);
            } else {
                DayunManager.reknock2dEntity(sl, le, fwd.scale(1.85).add(0.0, 0.50, 0.0), wallFace);
            }
            if (primary != null && le == primary) {
                this.hitPrimaryTarget = true;
            }
        }

        if (this.hitPrimaryTarget) {
            if (stTicks >= 22) {
                enterState(STATE_FOLD_INTO_2D);
            }
            return;
        }

        if (movedHoriz < 0.22) {
            this.stalledChargeTicks++;
        } else {
            this.stalledChargeTicks = 0;
        }

        // Dodge check: did the truck pass the still-3D primary target or stall on a wall while target is nearby?
        if (primary != null && primary.isAlive()) {
            boolean targetIs2d = Flat2dCapabilityProvider.get(primary).map(IFlat2dCapability::is2d).orElse(false);
            if (!targetIs2d) {
                double truckProj = this.position().subtract(this.chargeStartPos).dot(fwd);
                if (truckProj >= this.targetStartProj + 2.6 && stTicks >= 8) {
                    this.passedTarget = true;
                }
                if (this.passedTarget || (this.stalledChargeTicks >= 4 && this.distanceToSqr(primary) <= 24.0 * 24.0)) {
                    enterState(STATE_MECH_TRANSFORM);
                    return;
                }
            }
        }

        if (stTicks >= 35) {
            if (primary != null && primary.isAlive()
                    && !Flat2dCapabilityProvider.get(primary).map(IFlat2dCapability::is2d).orElse(false)
                    && this.distanceToSqr(primary) <= 28.0 * 28.0) {
                enterState(STATE_MECH_TRANSFORM);
            } else {
                enterState(STATE_FOLD_INTO_2D);
            }
        }
    }

    private void tickMechTransform(ServerLevel sl, @Nullable LivingEntity primary, int stTicks) {
        if (stTicks == 1) {
            sl.playSound(null, this.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.HOSTILE, 1.5f, 0.65f);
            sl.playSound(null, this.blockPosition(), SoundEvents.PISTON_EXTEND, SoundSource.HOSTILE, 1.5f, 0.55f);
            sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.3f, 1.25f);
            if (primary instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal(
                                "✦ 【MEME-006】躲过初撞——大运已急刹变形为【汽车人形态】追拍而来！")
                        .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
            }
            RealityLogLedger.appendEntry(
                    RealityLogEntry.Category.ANOMALY,
                    "[DAYUN_MECH] OOB-大运被规避后急刹变形为汽车人形态追击",
                    false, sl.dimension().location().toString(), this.blockPosition(),
                    List.of(this.getUUID()), new CompoundTag());
        } else if (stTicks == 8 || stTicks == 16) {
            sl.playSound(null, this.blockPosition(), SoundEvents.PISTON_EXTEND, SoundSource.HOSTILE, 1.2f, stTicks == 8 ? 0.75f : 0.95f);
            sl.playSound(null, this.blockPosition(), SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.HOSTILE, 1.2f, 0.6f);
        } else if (stTicks == 23) {
            sl.playSound(null, this.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.3f, 0.8f);
        }
        float prog = Mth.clamp(stTicks / (float)DayunMotion.TRANSFORM_TICKS, 0.0f, 1.0f);
        this.entityData.set(DATA_MECH_PROGRESS, prog);
        this.setDeltaMovement(0,fallSpeed(),0);
        this.move(MoverType.SELF,getDeltaMovement());
        if (primary != null) {
            turnTowards(aim(primary),12f);
        }
        if (stTicks<=4 || stTicks==23) {
            Vec3 side = sideOf(directionFromYaw(getYRot())).scale(.8);
            dust(sl,position().add(side),4,.21);
            dust(sl,position().subtract(side),4,.21);
        }

        if (stTicks >= DayunMotion.TRANSFORM_TICKS) {
            enterState(STATE_MECH_CHASE_SMASH);
        }
    }

    private void tickMechChaseSmash(ServerLevel sl, @Nullable LivingEntity primary, int stTicks) {
        entityData.set(DATA_MECH_PROGRESS,1f);
        int maxTicks = ServerConfig.SPEC.isLoaded() ? ServerConfig.DAYUN_MECH_CHASE_TICKS.get() : 160;
        if (getSmashTicks()>0) {
            // Complete a committed swing even if the target disappears. It never tracks a
            // second target, and the impact frame must not repeat after a chunk reload.
            tickSmash(sl,primary,stTicks>=maxTicks);
            return;
        }
        // On reload the truck can start ticking before the original target is indexed.
        // Use the same loss window as a distant target, without switching to a bystander.
        boolean pending = primary == null && entityData.get(DATA_TARGET_UUID).isPresent();
        if (stTicks>=maxTicks || (!pending && !canContact(primary))) {
            enterState(STATE_FOLD_INTO_2D);
            return;
        }
        if (pending || distanceToSqr(primary)>42*42) {
            if (++loseTargetTicks>=30) {
                enterState(STATE_FOLD_INTO_2D);
                return;
            }
            if (pending) {
                setDeltaMovement(0,fallSpeed(),0);
                move(MoverType.SELF,getDeltaMovement());
                walk(sl,0);
                return;
            }
        } else loseTargetTicks = 0;

        if (smashCooldown>0) smashCooldown--;
        double range = primary.position().subtract(position()).horizontalDistance();
        float aim = aim(primary);
        if (smashCooldown==0 && range>=.55 && range<=3.05 && Math.abs(Mth.wrapDegrees(aim-getYRot()))<=9
                && tryPlant(sl,primary,aim,range)) return;

        double rise = primary.getY()-getY();
        boolean jump = onGround() && rise>1.1 && rise<=2.3 && range<6 && range>1.4
                && sl.noCollision(this,getBoundingBox().move(0,2.45,0));
        if (horizontalCollision && onGround() && !jump && detourTicks==0) chooseDetour(sl,aim);
        float desired = detourTicks>0 ? detourYaw : aim;
        if (detourTicks>0) detourTicks--;
        double previousSpeed = getDeltaMovement().horizontalDistance();
        turnTowards(desired, (float)(16-7*Math.min(1,previousSpeed/DayunMotion.SPEED)));
        double speed = DayunMotion.speed(previousSpeed,detourTicks>0 ? 5 : range,Mth.wrapDegrees(desired-getYRot()));
        // Create room to swing if someone steps under the cab instead of turning in place.
        if (range<1.1 && detourTicks==0) speed=-.14;
        Vec3 velocity = directionFromYaw(getYRot()).scale(speed);
        double vy = jump ? .63 : fallSpeed();
        Vec3 start = position();
        AABB prior = getBoundingBox();
        setDeltaMovement(velocity.x,vy,velocity.z);
        move(MoverType.SELF,getDeltaMovement());
        double travel = position().subtract(start).horizontalDistance();
        walk(sl,onGround() ? travel : 0);

        if (travel>.015 || start.y-getY()>.15) {
            // Only feet sweep bystanders. The raised arms and the gap between the torso
            // and the ground don't damage someone on another floor or behind cover.
            AABB feet = prior.minmax(getBoundingBox()).setMaxY(getY()+1.05);
            for (Entity raw : sl.getEntities(this,feet,Entity::isAlive)) {
                var bystander = com.abovethememe.util.EntityUtils.unwrapLiving(raw);
                if (bystander != primary && canContact(bystander) && visible(sl,position(),raw.position())
                        && !Flat2dCapabilityProvider.get(bystander).map(IFlat2dCapability::is2d).orElse(false)) {
                    DayunManager.flattenEntityTo2d(sl,bystander,Direction.UP,true);
                }
            }
        }
    }

    private void chooseDetour(ServerLevel sl, float aim) {
        // A short commitment prevents left/right oscillation at pillars. Never steer by
        // teleporting through a wall or requesting a path in an unloaded chunk.
        int sign = (getId() & 1)==0 ? 1 : -1;
        for (int angle : new int[]{55*sign,-55*sign,90*sign,-90*sign}) {
            Vec3 offset = directionFromYaw(aim+angle).scale(1.35);
            if (sl.hasChunkAt(BlockPos.containing(position().add(offset)))
                    && sl.noCollision(this,getBoundingBox().move(offset))
                    && ground(sl,position().add(offset),1.05)!=null) {
                detourYaw = aim+angle;
                detourTicks = 10;
                return;
            }
        }
    }

    private void walk(ServerLevel sl, double travel) {
        float phase = entityData.get(DATA_STRIDE_PHASE);
        float next = DayunMotion.advance(phase,travel);
        float weight = Mth.approach(entityData.get(DATA_STRIDE_WEIGHT),
                Mth.clamp((float)travel/DayunMotion.SPEED,0,1),.32f);
        entityData.set(DATA_STRIDE_WEIGHT,weight);
        entityData.set(DATA_STRIDE_PHASE,next);
        int step = (int)(next/Math.PI);
        if (step==(int)(phase/Math.PI)) return;
        Vec3 foot = position().add(sideOf(directionFromYaw(getYRot())).scale((step & 1)==0 ? .5 : -.5));
        sl.playSound(null,BlockPos.containing(foot),SoundEvents.IRON_GOLEM_STEP,SoundSource.HOSTILE,.45f+.6f*weight,
                (step & 1)==0 ? .65f : .72f);
        sl.playSound(null,BlockPos.containing(foot),SoundEvents.CHAIN_STEP,SoundSource.HOSTILE,.32f,.61f);
        dust(sl,foot,3,.16);
    }

    private boolean tryPlant(ServerLevel sl, LivingEntity target, float yaw, double distance) {
        if (Math.abs(target.getY()-getY())>1.05 || ground(sl,position(),.13)==null
                || !visible(sl,position(),target.position())) return false;
        float reach = Mth.clamp((float)distance,DayunMotion.MIN_REACH,DayunMotion.MAX_REACH);
        Vec3 projected = position().add(directionFromYaw(yaw).scale(reach));
        var floor = ground(sl,projected,1.05);
        if (floor==null || Math.abs(floor.getLocation().y-target.getY())>.64) return false;
        Vec3 center = floor.getLocation();
        if (!visible(sl,position(),center) || !clear(sl,center.add(0,2.3,0),center.add(0,.08,0))) return false;

        plantedAt = position();
        setDeltaMovement(Vec3.ZERO);
        setYRot(yaw);
        entityData.set(DATA_LOCKED_YAW,yaw);
        entityData.set(DATA_SMASH_REACH,reach);
        entityData.set(DATA_SMASH_RISE,(float)(center.y-getY()));
        entityData.set(DATA_SMASH_TICKS,1);
        struckGround = false;
        detourTicks = 0;
        walk(sl,0);
        sl.playSound(null,blockPosition(),SoundEvents.PISTON_EXTEND,SoundSource.HOSTILE,1.1f,.58f);
        sl.playSound(null,blockPosition(),SoundEvents.IRON_TRAPDOOR_OPEN,SoundSource.HOSTILE,.9f,.71f);
        preview(sl,center);
        return true;
    }

    /** Frozen at the beginning of lift, not recomputed from the victim during the swing. */
    public Vec3 smashCenter() {
        Vec3 base = level().isClientSide ? position() : plantedAt;
        return base.add(directionFromYaw(entityData.get(DATA_LOCKED_YAW)).scale(getSmashReach()))
                .add(0,getSmashRise(),0);
    }

    private void tickSmash(ServerLevel sl, @Nullable LivingEntity primary, boolean expired) {
        int t = getSmashTicks()+1;
        if (t>DayunMotion.END) {
            entityData.set(DATA_SMASH_TICKS,0);
            if (expired || hitPrimaryTarget || (primary != null && !canContact(primary))) enterState(STATE_FOLD_INTO_2D);
            else smashCooldown = 6;
            return;
        }
        if (position().distanceToSqr(plantedAt)>.04 || ground(sl,position(),.15)==null) {
            entityData.set(DATA_SMASH_TICKS,0);
            smashCooldown = 6;
            if (hitPrimaryTarget) enterState(STATE_FOLD_INTO_2D);
            return;
        }
        entityData.set(DATA_SMASH_TICKS,t);
        setDeltaMovement(Vec3.ZERO);
        setYRot(entityData.get(DATA_LOCKED_YAW));
        walk(sl,0);
        Vec3 center = smashCenter();
        if (t==6) {
            preview(sl,center);
            sl.playSound(null,blockPosition(),SoundEvents.IRON_TRAPDOOR_CLOSE,SoundSource.HOSTILE,.94f,.61f);
        } else if (t==DayunMotion.LIFT_END) {
            preview(sl,center);
            sl.playSound(null,blockPosition(),SoundEvents.IRON_GOLEM_ATTACK,SoundSource.HOSTILE,1.35f,.7f);
        } else if (t==DayunMotion.IMPACT) {
            struckGround = executeMechOverheadSmash(sl,primary,center);
        } else if (t==DayunMotion.HOLD_END+1) {
            sl.playSound(null,blockPosition(),SoundEvents.PISTON_CONTRACT,SoundSource.HOSTILE,.82f,.58f);
        }
        if (struckGround && t>=DayunMotion.IMPACT && t<=DayunMotion.HOLD_END)
            dustWave(sl,center,t-DayunMotion.IMPACT);
    }

    private void preview(ServerLevel sl, Vec3 center) {
        Vec3 side = sideOf(directionFromYaw(getYRot())).scale(DayunMotion.FIST_OFFSET);
        dust(sl,center.add(side),3,.12);
        dust(sl,center.subtract(side),3,.12);
    }

    private boolean executeMechOverheadSmash(ServerLevel sl, @Nullable LivingEntity primary, Vec3 center) {
        Vec3 side = sideOf(directionFromYaw(getYRot())).scale(DayunMotion.FIST_OFFSET);
        if (ground(sl,center,.2)==null || !visible(sl,position(),center)) return false;
        Set<LivingEntity> victims = new LinkedHashSet<>();
        boolean contact = false;
        for (Vec3 fist : List.of(center.add(side),center.subtract(side))) {
            // Check the block surfaces again. A bridge may have gone away or a shield
            // wall been built since the warning. Either hand can independently miss.
            if (ground(sl,fist,.32)==null || !visible(sl,position(),fist)
                    || !clear(sl,fist.add(0,2.3,0),fist.add(0,.08,0))) continue;
            contact = true;
            dust(sl,fist,14,.3);
            AABB area = new AABB(fist,fist).inflate(DayunMotion.FIST_RADIUS,.96,DayunMotion.FIST_RADIUS);
            for (var raw : sl.getEntities(this,area,Entity::isAlive)) {
                var entity = com.abovethememe.util.EntityUtils.unwrapLiving(raw);
                if (canContact(entity) && overlaps(sl,fist,raw)) victims.add(entity);
            }
            // A cached player may not yet be in the chunk entity index. Apply the exact
            // same shape and visibility test, never a special radius for the target.
            if (canContact(primary) && overlaps(sl,fist,primary)) victims.add(primary);
        }
        if (!contact) return false;
        PhotoDayun.contact(this,center,PhotoDayun.Contact.SLAM);
        sl.playSound(null,BlockPos.containing(center),SoundEvents.ANVIL_LAND,SoundSource.HOSTILE,1.55f,.53f);
        sl.playSound(null,BlockPos.containing(center),SoundEvents.IRON_GOLEM_STEP,SoundSource.HOSTILE,1.65f,.51f);
        for (LivingEntity victim : victims) {
            var press = new Vec3(0,-.35,0);
            if (Flat2dCapabilityProvider.get(victim).map(IFlat2dCapability::is2d).orElse(false)) {
                DayunManager.reknock2dEntity(sl,victim,press,Direction.UP);
            } else {
                victim.setDeltaMovement(press);
                victim.hurtMarked = true;
                DayunManager.flattenEntityTo2d(sl,victim,Direction.UP,true);
            }
            if (victim==primary) hitPrimaryTarget = true;
        }
        return true;
    }

    private boolean overlaps(ServerLevel sl, Vec3 fist, Entity part) {
        AABB box = part.getBoundingBox();
        if (box.minY>fist.y+.84 || box.minY<fist.y-.6 || box.maxY<fist.y+.02) return false;
        double x = Mth.clamp(fist.x,box.minX,box.maxX);
        double z = Mth.clamp(fist.z,box.minZ,box.maxZ);
        double dx = x-fist.x, dz = z-fist.z;
        return dx*dx+dz*dz<=DayunMotion.FIST_RADIUS*DayunMotion.FIST_RADIUS
                && visible(sl,fist,new Vec3(x,box.minY,z)) && visible(sl,position(),part.position());
    }

    private static boolean canContact(@Nullable LivingEntity target) {
        return com.abovethememe.core.dayun.DayunAmbush.canContact(target);
    }

    private static Vec3 sideOf(Vec3 direction) { return new Vec3(direction.z,0,-direction.x); }

    private boolean clear(ServerLevel sl, Vec3 from, Vec3 to) {
        return sl.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this))
                .getType()==HitResult.Type.MISS;
    }

    private boolean visible(ServerLevel sl, Vec3 from, Vec3 to) {
        double y = Math.max(from.y,to.y)+.35;
        return clear(sl,new Vec3(from.x,y,from.z),new Vec3(to.x,y,to.z));
    }

    @Nullable private BlockHitResult ground(ServerLevel sl, Vec3 point, double tolerance) {
        if (!sl.hasChunkAt(BlockPos.containing(point))) return null;
        var hit = sl.clip(new ClipContext(point.add(0,tolerance,0),point.add(0,-tolerance,0),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
        return hit.getType()==HitResult.Type.BLOCK && hit.getDirection()==Direction.UP ? hit : null;
    }

    private void dust(ServerLevel sl, Vec3 at, int count, double spread) {
        var hit = ground(sl,at,.38);
        if (hit==null) return;
        var debris = new BlockParticleOption(ParticleTypes.BLOCK,sl.getBlockState(hit.getBlockPos()));
        sl.sendParticles(debris,at.x,hit.getLocation().y+.06,at.z,count,spread,.055,spread,.09);
    }

    private void dustWave(ServerLevel sl, Vec3 center, int age) {
        double radius = .52 + age*.48;
        for (int i=0;i<10;i++) {
            double angle = i*(Math.PI*.2)+age*.29;
            Vec3 point = center.add(radius*Math.cos(angle),0,radius*Math.sin(angle));
            if (visible(sl,center,point)) dust(sl,point,3,.11);
        }
    }

    private void tickFoldInto2d(ServerLevel sl, int stTicks) {
        if (stTicks==1) sl.playSound(null,blockPosition(),SoundEvents.BOOK_PAGE_TURN,SoundSource.HOSTILE,1.4f,.57f);
        sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 0.3, this.getZ(), 6, 0.8, 0.15, 0.8, 0.03);
        if (stTicks >= DayunMotion.FOLD_TICKS) {
            DayunManager.foldTruckInto2d(sl, this);
            this.discard();
        }
    }

    private void enterState(int newState) {
        this.setDeltaMovement(Vec3.ZERO);
        this.entityData.set(DATA_SMASH_TICKS, 0);
        this.entityData.set(DATA_STRIDE_WEIGHT, 0f);
        this.entityData.set(DATA_STATE, newState);
        this.entityData.set(DATA_STATE_TICKS, 0);
    }

    @Nullable
    private LivingEntity resolvePrimaryTarget(ServerLevel sl) {
        UUID uid = this.entityData.get(DATA_TARGET_UUID).orElse(null);
        if (uid == null) {
            return null;
        }
        Entity e = sl.getEntity(uid);
        if (e instanceof LivingEntity le) {
            return le;
        }
        if (sl.getServer() != null) {
            ServerPlayer sp = sl.getServer().getPlayerList().getPlayer(uid);
            if (sp != null && sp.level() == sl) {
                return sp;
            }
        }
        if (cachedPrimaryTarget != null && cachedPrimaryTarget.isAlive()
                && cachedPrimaryTarget.level() == sl && uid.equals(cachedPrimaryTarget.getUUID())) {
            return cachedPrimaryTarget;
        }
        return null;
    }

    private float aim(LivingEntity target) {
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        return dx*dx+dz*dz<1e-6 ? getYRot() : (float)(Mth.atan2(dz,dx)*(180.0/Math.PI))-90f;
    }

    private void turnTowards(float yaw, float limit) {
        setYRot(getYRot()+Mth.clamp(Mth.wrapDegrees(yaw-getYRot()),-limit,limit));
    }

    private double fallSpeed() {
        return onGround() ? -.08 : Math.max(-.95,(getDeltaMovement().y-.08)*.98);
    }

    private static Vec3 directionFromYaw(float yawDeg) {
        float rad = yawDeg * ((float) Math.PI / 180.0f);
        return new Vec3(-Math.sin(rad), 0.0, Math.cos(rad)).normalize();
    }

    private static boolean hasSolidWallAhead(ServerLevel sl, LivingEntity victim, Vec3 fwd) {
        BlockPos probe = BlockPos.containing(victim.getX() + fwd.x * 1.4, victim.getY() + 0.6, victim.getZ() + fwd.z * 1.4);
        return !sl.getBlockState(probe).getCollisionShape(sl, probe).isEmpty();
    }

    private void clearSoftPlants() {
        AABB box = this.getBoundingBox().inflate(0.2);
        BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
        for (BlockPos p : BlockPos.betweenClosed(min, max)) {
            var st = this.level().getBlockState(p);
            if (!st.isAir() && st.getFluidState().isEmpty()
                    && (st.getBlock() instanceof net.minecraft.world.level.block.BushBlock
                            || st.is(net.minecraft.tags.BlockTags.FLOWERS)
                            || st.is(net.minecraft.tags.BlockTags.REPLACEABLE_BY_TREES))) {
                this.level().destroyBlock(p, true);
            }
        }
    }

    private void spawnClientStateEffects(int state, int stTicks) {
        if (state == STATE_TELEGRAPH && stTicks % 5 == 0) {
            Vec3 fwd = directionFromYaw(getYRot());
            // Twin stacks just behind the cab. The headlamp beams already mark the charge lane.
            Vec3 top = position().add(fwd.scale(.75)).add(0, 2.84, 0);
            for (int side=-1; side<=1; side+=2)
                level().addParticle(ParticleTypes.SMOKE, top.x + side * .92 * fwd.z, top.y,
                        top.z - side * .92 * fwd.x, -.015*fwd.x, .068, -.015*fwd.z);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        stakeout=Mth.clamp(tag.getInt("stakeout"),0,180);
        naturalProjection=tag.getBoolean("naturalProjection");
        if (tag.contains("state")) {
            this.entityData.set(DATA_STATE, tag.getInt("state"));
        }
        if (tag.contains("stateTicks")) {
            this.entityData.set(DATA_STATE_TICKS, tag.getInt("stateTicks"));
        }
        if (tag.hasUUID("targetUuid")) {
            this.entityData.set(DATA_TARGET_UUID, Optional.of(tag.getUUID("targetUuid")));
        }
        this.entityData.set(DATA_LOCKED_YAW, tag.getFloat("lockedYaw"));
        this.entityData.set(DATA_MECH_PROGRESS, tag.getFloat("mechProgress"));
        this.hitPrimaryTarget = tag.getBoolean("hitPrimaryTarget");
        entityData.set(DATA_SMASH_TICKS,Mth.clamp(tag.getInt("smashFrame"),0,DayunMotion.END));
        entityData.set(DATA_SMASH_RISE,Mth.clamp(tag.getFloat("smashRise"),-1.05f,1.05f));
        if (tag.contains("smashReach")) entityData.set(DATA_SMASH_REACH,
                Mth.clamp(tag.getFloat("smashReach"),DayunMotion.MIN_REACH,DayunMotion.MAX_REACH));
        entityData.set(DATA_STRIDE_PHASE,tag.getFloat("stride"));
        entityData.set(DATA_STRIDE_WEIGHT,Mth.clamp(tag.getFloat("strideWeight"),0f,1f));
        plantedAt = tag.contains("plantX") ? new Vec3(tag.getDouble("plantX"),tag.getDouble("plantY"),tag.getDouble("plantZ"))
                : position();
        struckGround = tag.getBoolean("struckGround");
        smashCooldown = tag.getInt("smashCooldown");
        loseTargetTicks = tag.getInt("lostTicks");
        stalledChargeTicks = tag.getInt("stalled");
        passedTarget = tag.getBoolean("passed");
        chargeStartPos = tag.contains("startX") ? new Vec3(tag.getDouble("startX"),tag.getDouble("startY"),tag.getDouble("startZ"))
                : position();
        targetStartProj = tag.getDouble("startProjection");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("stakeout",stakeout);
        tag.putBoolean("naturalProjection",naturalProjection);
        tag.putInt("state", getDayunState());
        tag.putInt("stateTicks", getStateTicks());
        this.entityData.get(DATA_TARGET_UUID).ifPresent(u -> tag.putUUID("targetUuid", u));
        tag.putFloat("lockedYaw", this.entityData.get(DATA_LOCKED_YAW));
        tag.putFloat("mechProgress", getMechProgress());
        tag.putBoolean("hitPrimaryTarget", hitPrimaryTarget);
        tag.putInt("smashFrame",getSmashTicks());
        tag.putFloat("smashReach",getSmashReach());
        tag.putFloat("smashRise",getSmashRise());
        tag.putFloat("stride",entityData.get(DATA_STRIDE_PHASE));
        tag.putFloat("strideWeight",entityData.get(DATA_STRIDE_WEIGHT));
        tag.putDouble("plantX",plantedAt.x);
        tag.putDouble("plantY",plantedAt.y);
        tag.putDouble("plantZ",plantedAt.z);
        tag.putBoolean("struckGround",struckGround);
        tag.putInt("smashCooldown",smashCooldown);
        tag.putInt("lostTicks",loseTargetTicks);
        tag.putInt("stalled",stalledChargeTicks);
        tag.putBoolean("passed",passedTarget);
        tag.putDouble("startX",chargeStartPos.x);
        tag.putDouble("startY",chargeStartPos.y);
        tag.putDouble("startZ",chargeStartPos.z);
        tag.putDouble("startProjection",targetStartProj);
    }
    @Override public float maxUpStep() { return 1.05f; }
}
