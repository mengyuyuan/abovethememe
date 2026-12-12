package com.abovethememe.entity;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.dayun.DayunManager;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.ContainmentBoxItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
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
    private static final EntityDataAccessor<Float> DATA_SMASH_WINDUP =
            SynchedEntityData.defineId(DayunTruckEntity.class, EntityDataSerializers.FLOAT);

    private boolean hitPrimaryTarget = false;
    private int stalledChargeTicks = 0;
    private int smashCooldown = 0;
    private int smashWindupTicks = 0;
    private int loseTargetTicks = 0;
    private Vec3 chargeStartPos = Vec3.ZERO;
    private double targetStartProj = 0.0;
    private boolean passedTarget = false;
    @Nullable
    private LivingEntity cachedPrimaryTarget = null;

    public DayunTruckEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.blocksBuilding = false;
        this.setMaxUpStep(2.2f);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_STATE, STATE_TELEGRAPH);
        this.entityData.define(DATA_STATE_TICKS, 0);
        this.entityData.define(DATA_TARGET_UUID, Optional.empty());
        this.entityData.define(DATA_LOCKED_YAW, 0.0f);
        this.entityData.define(DATA_MECH_PROGRESS, 0.0f);
        this.entityData.define(DATA_SMASH_WINDUP, 0.0f);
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
        return this.entityData.get(DATA_SMASH_WINDUP);
    }

    public void beginAmbush(@Nullable LivingEntity target, float yaw) {
        this.entityData.set(DATA_STATE, STATE_TELEGRAPH);
        this.entityData.set(DATA_STATE_TICKS, 0);
        this.entityData.set(DATA_LOCKED_YAW, yaw);
        this.entityData.set(DATA_MECH_PROGRESS, 0.0f);
        this.entityData.set(DATA_SMASH_WINDUP, 0.0f);
        this.entityData.set(DATA_TARGET_UUID, target != null ? Optional.of(target.getUUID()) : Optional.empty());
        this.setYRot(yaw);
        this.yRotO = yaw;
        this.hitPrimaryTarget = false;
        this.passedTarget = false;
        this.stalledChargeTicks = 0;
        this.smashCooldown = 0;
        this.smashWindupTicks = 0;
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
        if (st == STATE_MECH_CHASE_SMASH || prog > 0.5f) {
            return EntityDimensions.scalable(1.8f, 3.8f);
        }
        if (st == STATE_FOLD_INTO_2D) {
            return EntityDimensions.scalable(2.4f, 0.25f);
        }
        return super.getDimensions(pose);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_STATE.equals(key) || DATA_MECH_PROGRESS.equals(key)) {
            this.refreshDimensions();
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
            if (attacker instanceof LivingEntity le) {
                ItemStack held = le.getMainHandItem();
                if (held.getItem() instanceof ConceptKnifeItem || ConceptBladeAttachment.isAttached(held)) {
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
            spawnClientStateEffects(state, this.tickCount);
            return;
        }
        if (!(this.level() instanceof ServerLevel sl)) {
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

    private void tickTelegraph(ServerLevel sl, @Nullable LivingEntity primary, int stTicks) {
        if (stTicks == 1) {
            sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 2.0f, 1.55f);
            sl.playSound(null, this.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.HOSTILE, 1.4f, 0.5f);
        } else if (stTicks == 10) {
            sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 2.0f, 1.75f);
        }
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.5, this.getZ(), 4, 0.9, 0.3, 0.9, 0.03);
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
        this.setDeltaMovement(fwd.scale(speed).add(0.0, this.onGround() ? 0.0 : -0.18, 0.0));
        this.move(MoverType.SELF, this.getDeltaMovement());
        double movedHoriz = Math.hypot(this.getX() - before.x, this.getZ() - before.z);

        sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, this.getX(), this.getY() + 0.3, this.getZ(), 4, 0.7, 0.2, 0.7, 0.02);
        sl.sendParticles(ParticleTypes.FLAME, this.getX() - fwd.x * 1.4, this.getY() + 2.4, this.getZ() - fwd.z * 1.4,
                2, 0.15, 0.1, 0.15, 0.01);

        if (ServerConfig.SPEC.isLoaded() && ServerConfig.DAYUN_BREAK_SOFT_PLANTS.get()) {
            clearSoftPlants();
        }

        // Swept collision against all entities (including multi-part & small mobs) along full motion segment
        AABB hitBox = beforeBox.minmax(this.getBoundingBox()).expandTowards(fwd.scale(0.95)).inflate(0.75, 0.85, 0.75);
        Set<LivingEntity> victims = new LinkedHashSet<>();
        for (Entity raw : sl.getEntities(this, hitBox, Entity::isAlive)) {
            LivingEntity le = com.abovethememe.util.EntityUtils.unwrapLiving(raw);
            if (le != null && le.isAlive() && !(le instanceof Player p && p.isSpectator())) {
                victims.add(le);
            }
        }
        Direction splatFace = Direction.getNearest(fwd.x, 0.0, fwd.z).getOpposite();
        for (LivingEntity le : victims) {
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
        float prog = Mth.clamp(stTicks / 24.0f, 0.0f, 1.0f);
        this.entityData.set(DATA_MECH_PROGRESS, prog);
        this.refreshDimensions();
        if (primary != null) {
            faceEntity(primary);
        }
        sl.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.4, this.getZ(), 4, 0.7, 0.2, 0.7, 0.04);
        sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.2, this.getZ(), 5, 0.9, 0.15, 0.9, 0.02);

        if (stTicks >= 24) {
            enterState(STATE_MECH_CHASE_SMASH);
        }
    }

    private void tickMechChaseSmash(ServerLevel sl, @Nullable LivingEntity primary, int stTicks) {
        this.entityData.set(DATA_MECH_PROGRESS, 1.0f);
        int maxTicks = ServerConfig.SPEC.isLoaded() ? ServerConfig.DAYUN_MECH_CHASE_TICKS.get() : 160;
        if (this.smashCooldown > 0) {
            this.smashCooldown--;
        }

        if (primary == null || !primary.isAlive() || (primary instanceof ServerPlayer sp && sp.isSpectator())) {
            enterState(STATE_FOLD_INTO_2D);
            return;
        }
        double distSqr = this.distanceToSqr(primary);
        if (distSqr > 42.0 * 42.0) {
            this.loseTargetTicks++;
            if (this.loseTargetTicks >= 30) {
                enterState(STATE_FOLD_INTO_2D);
                return;
            }
        } else {
            this.loseTargetTicks = 0;
        }

        faceEntity(primary);
        if (this.smashWindupTicks > 0) {
            this.smashWindupTicks++;
            this.entityData.set(DATA_SMASH_WINDUP, Mth.clamp(this.smashWindupTicks / 9.0f, 0.0f, 1.0f));
            if (this.smashWindupTicks >= 9) {
                executeMechOverheadSmash(sl, primary);
                this.smashWindupTicks = 0;
                this.entityData.set(DATA_SMASH_WINDUP, 0.0f);
                this.smashCooldown = 16;
                enterState(STATE_FOLD_INTO_2D);
            }
            return;
        }

        if (distSqr <= 3.85 * 3.85 && this.smashCooldown <= 0) {
            this.smashWindupTicks = 1;
            sl.playSound(null, this.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 1.4f, 0.65f);
            return;
        }

        Vec3 toTarget = primary.position().subtract(this.position());
        Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
        double hLen = horiz.length();
        Vec3 stepDir = hLen > 1e-4 ? horiz.scale(1.0 / hLen) : Vec3.ZERO;
        double chaseSpeed = 0.38;
        double vy = this.onGround() ? 0.0 : Math.max(-0.6, this.getDeltaMovement().y - 0.08);
        if (this.horizontalCollision && this.onGround()) {
            vy = 0.56;
        } else if (primary.getY() > this.getY() + 1.2 && this.onGround() && hLen < 7.0) {
            vy = 0.52;
        }
        AABB beforeBox = this.getBoundingBox();
        this.setDeltaMovement(stepDir.x * chaseSpeed, vy, stepDir.z * chaseSpeed);
        this.move(MoverType.SELF, this.getDeltaMovement());

        // Trample non-primary bystanders on contact during Mech pursuit
        AABB trampleBox = beforeBox.minmax(this.getBoundingBox()).inflate(0.55);
        for (Entity raw : sl.getEntities(this, trampleBox, Entity::isAlive)) {
            LivingEntity le = com.abovethememe.util.EntityUtils.unwrapLiving(raw);
            if (le != null && le != primary && le.isAlive() && !(le instanceof Player p && p.isSpectator())) {
                if (!Flat2dCapabilityProvider.get(le).map(IFlat2dCapability::is2d).orElse(false)) {
                    DayunManager.flattenEntityTo2d(sl, le, Direction.UP, true);
                }
            }
        }

        if (stTicks % 6 == 0) {
            sl.playSound(null, this.blockPosition(), SoundEvents.IRON_GOLEM_STEP, SoundSource.HOSTILE, 1.1f, 0.55f);
        }
        if (stTicks >= maxTicks) {
            enterState(STATE_FOLD_INTO_2D);
        }
    }

    private void executeMechOverheadSmash(ServerLevel sl, LivingEntity primary) {
        Vec3 center = this.position().add(directionFromYaw(this.getYRot()).scale(1.6)).add(0.0, 0.8, 0.0);
        AABB smashArea = new AABB(center, center).inflate(2.4);
        sl.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y, center.z, 2, 0.3, 0.2, 0.3, 0.0);
        sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, center.x, center.y - 0.4, center.z, 18, 1.4, 0.2, 1.4, 0.06);
        sl.playSound(null, this.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.6f, 0.55f);
        sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 1.1f, 0.85f);

        Set<LivingEntity> hitSet = new LinkedHashSet<>();
        for (Entity raw : sl.getEntities(this, smashArea, Entity::isAlive)) {
            LivingEntity le = com.abovethememe.util.EntityUtils.unwrapLiving(raw);
            if (le != null && le.isAlive() && !(le instanceof Player p && p.isSpectator())) {
                hitSet.add(le);
            }
        }
        if (primary != null && primary.isAlive() && this.distanceToSqr(primary) <= 4.6 * 4.6
                && !(primary instanceof Player p && p.isSpectator())) {
            hitSet.add(primary);
        }
        for (LivingEntity le : hitSet) {
            le.setDeltaMovement(0.0, -0.35, 0.0);
            le.hurtMarked = true;
            DayunManager.flattenEntityTo2d(sl, le, Direction.UP, true);
        }
    }

    private void tickFoldInto2d(ServerLevel sl, int stTicks) {
        this.entityData.set(DATA_MECH_PROGRESS, 0.0f);
        sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 0.3, this.getZ(), 6, 0.8, 0.15, 0.8, 0.03);
        if (stTicks >= 10) {
            DayunManager.foldTruckInto2d(sl, this);
            this.discard();
        }
    }

    private void enterState(int newState) {
        this.entityData.set(DATA_STATE, newState);
        this.entityData.set(DATA_STATE_TICKS, 0);
        this.refreshDimensions();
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

    private void faceEntity(LivingEntity target) {
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        float yaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        this.setYRot(yaw);
        this.yRotO = yaw;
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
        if (state == STATE_TELEGRAPH && stTicks % 2 == 0) {
            Vec3 fwd = directionFromYaw(this.entityData.get(DATA_LOCKED_YAW));
            Vec3 beam = this.position().add(fwd.scale(2.2)).add(0, 1.0, 0);
            this.level().addParticle(ParticleTypes.END_ROD, beam.x, beam.y, beam.z, fwd.x * 0.25, 0.0, fwd.z * 0.25);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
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
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("state", getDayunState());
        tag.putInt("stateTicks", getStateTicks());
        this.entityData.get(DATA_TARGET_UUID).ifPresent(u -> tag.putUUID("targetUuid", u));
        tag.putFloat("lockedYaw", this.entityData.get(DATA_LOCKED_YAW));
        tag.putFloat("mechProgress", getMechProgress());
        tag.putBoolean("hitPrimaryTarget", hitPrimaryTarget);
    }
}
