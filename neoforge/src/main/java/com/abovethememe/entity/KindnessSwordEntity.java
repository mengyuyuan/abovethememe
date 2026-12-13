package com.abovethememe.entity;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.kindness.KindnessDamageGuard;
import com.abovethememe.core.kindness.KindnessManager;
import com.abovethememe.core.sin.SinScoreTracker;
import com.abovethememe.network.ConceptSlashPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.MonologueToastPacket;
import com.abovethememe.registry.ModItems;
import com.abovethememe.world.KindnessWorldData;
import net.minecraft.ChatFormatting;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public class KindnessSwordEntity extends Entity {
    public static final int STATE_IDLE_PLANTED = 0;
    public static final int STATE_HUNTING_FLY = 1;
    public static final int STATE_SLASHING = 2;
    public static final int STATE_RISING = 3;
    public static final int STATE_RETURNING = 4;
    public static final int STATE_ALERT = 5;

    private static final EntityDataAccessor<Integer> BEAM_TICKS =
            SynchedEntityData.defineId(KindnessSwordEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_DEPLOYED =
            SynchedEntityData.defineId(KindnessSwordEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
            SynchedEntityData.defineId(KindnessSwordEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SWING_TICKS =
            SynchedEntityData.defineId(KindnessSwordEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_RISE_TICKS =
            SynchedEntityData.defineId(KindnessSwordEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_TARGET_YAW =
            SynchedEntityData.defineId(KindnessSwordEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_TARGET_PITCH =
            SynchedEntityData.defineId(KindnessSwordEntity.class, EntityDataSerializers.FLOAT);

    @Nullable
    private UUID ownerUuid;
    @Nullable
    private UUID cachedTargetUuid;
    private double anchorX, anchorY, anchorZ;
    private float anchorYaw = 0.0f;
    private boolean hasAnchor = false;
    private int attackCooldownTicks = 0;

    public KindnessSwordEntity(EntityType<? extends KindnessSwordEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        builder.define(BEAM_TICKS, 0);
        builder.define(DATA_DEPLOYED, false);
        builder.define(DATA_ACTION_STATE, STATE_IDLE_PLANTED);
        builder.define(DATA_SWING_TICKS, 0);
        builder.define(DATA_RISE_TICKS, 0);
        builder.define(DATA_TARGET_YAW, 0.0f);
        builder.define(DATA_TARGET_PITCH, 0.0f);
    }

    public int getBeamTicks() {
        return this.entityData.get(BEAM_TICKS);
    }

    public void setBeamTicks(int ticks) {
        this.entityData.set(BEAM_TICKS, Math.max(0, ticks));
    }

    public boolean isDeployedMode() {
        return this.entityData.get(DATA_DEPLOYED);
    }

    public void setDeployedMode(boolean deployed) {
        this.entityData.set(DATA_DEPLOYED, deployed);
    }

    public int getActionState() {
        return this.entityData.get(DATA_ACTION_STATE);
    }

    public void setActionState(int state) {
        this.entityData.set(DATA_ACTION_STATE, state);
    }

    public int getSwingTicks() {
        return this.entityData.get(DATA_SWING_TICKS);
    }

    public void setSwingTicks(int ticks) {
        this.entityData.set(DATA_SWING_TICKS, Math.max(0, ticks));
    }

    public int getRiseTicks() {
        return this.entityData.get(DATA_RISE_TICKS);
    }

    public void setRiseTicks(int ticks) {
        this.entityData.set(DATA_RISE_TICKS, Math.max(0, ticks));
    }

    public void setAnchorYaw(float yaw) {
        this.anchorYaw = yaw;
    }

    public float getTargetYaw() {
        return this.entityData.get(DATA_TARGET_YAW);
    }

    public void setTargetYaw(float yaw) {
        this.entityData.set(DATA_TARGET_YAW, yaw);
    }

    public float getTargetPitch() {
        return this.entityData.get(DATA_TARGET_PITCH);
    }

    public void setTargetPitch(float pitch) {
        this.entityData.set(DATA_TARGET_PITCH, pitch);
    }

    public void setOwnerUuid(@Nullable UUID ownerUuid) {
        this.ownerUuid = ownerUuid;
    }

    public void setAnchorPos(double x, double y, double z) {
        this.anchorX = x;
        this.anchorY = y;
        this.anchorZ = z;
        this.hasAnchor = true;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player.getItemInHand(hand).getItem() instanceof com.abovethememe.item.ContainmentBoxItem) {
            return InteractionResult.PASS;
        }
        if (!level().isClientSide && level() instanceof ServerLevel serverLevel) {
            if (!isDeployedMode() && !player.isSpectator()) {
                if (SinScoreTracker.meetsPlayerInfectionThreshold(player)) {
                    KindnessManager.bindSwordToEntity(player, this);
                    return InteractionResult.sidedSuccess(false);
                }
                ItemStack stack = new ItemStack(ModItems.KINDNESS_SWORD.get());
                if (!player.getInventory().add(stack)) {
                    player.drop(stack, false);
                }
                KindnessWorldData worldData = KindnessWorldData.get(serverLevel.getServer());
                worldData.setHeldByPlayer(player.getUUID(), serverLevel.dimension().location().toString());
                serverLevel.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.9, getZ(), 14, 0.3, 0.4, 0.3, 0.04);
                serverLevel.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.75f, 1.35f);
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.translatable(
                                    "message." + AboveTheMemeMod.MOD_ID + ".kindness.calm_pickup")
                            .withStyle(ChatFormatting.GOLD), true);
                }
                discard();
                return InteractionResult.sidedSuccess(false);
            }
            boolean skipDuplicate = player.getAbilities().instabuild && hasSwordInInventory(player);
            if (!skipDuplicate) {
                ItemStack stack = new ItemStack(ModItems.KINDNESS_SWORD.get());
                if (!player.getInventory().add(stack)) {
                    player.drop(stack, false);
                }
            }
            KindnessWorldData worldData = KindnessWorldData.get(serverLevel.getServer());
            if (!skipDuplicate || hasSwordInInventory(player)) {
                worldData.setHeldByPlayer(player.getUUID(), serverLevel.dimension().location().toString());
            } else if (worldData.getState() == KindnessWorldData.SwordState.ACTIVE_ON_GROUND
                    && this.getUUID().equals(worldData.getSwordEntityUuid())) {
                worldData.setDormant();
            }
            serverLevel.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.9, getZ(), 20, 0.35, 0.5, 0.35, 0.06);
            serverLevel.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85f, 1.55f);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".kindness.recalled")
                        .withStyle(ChatFormatting.GOLD), true);
            }
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private static boolean hasSwordInInventory(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).getItem() == ModItems.KINDNESS_SWORD.get()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (getBeamTicks() > 0) {
            setBeamTicks(getBeamTicks() - 1);
        }

        if (level().isClientSide) {
            int state = getActionState();
            boolean resting = state == STATE_IDLE_PLANTED || state == STATE_ALERT;
            int rate = state == STATE_ALERT ? 4 : (resting ? 8 : 2);
            if (tickCount % rate == 0) {
                double py = resting
                        ? getY() + 0.15 + random.nextDouble() * 0.55
                        : getY() + 0.5 + random.nextDouble() * 0.85;
                level().addParticle(resting ? ParticleTypes.END_ROD : ParticleTypes.GLOW,
                        getX() + (random.nextDouble() - 0.5) * 0.5,
                        py,
                        getZ() + (random.nextDouble() - 0.5) * 0.5,
                        0.0, state == STATE_ALERT ? 0.03 : (resting ? 0.015 : 0.01), 0.0);
            }
            return;
        }

        ServerLevel serverLevel = (ServerLevel) level();
        if (tickCount % 10 == 0) {
            KindnessWorldData wd = KindnessWorldData.get(serverLevel.getServer());
            if (this.getUUID().equals(wd.getSwordEntityUuid())) {
                wd.updateTrackingPosition(blockPosition(), serverLevel.dimension().location().toString());
            }
        }
        if (isDeployedMode()) {
            tickDeployedHunter(serverLevel);
            return;
        }

        double radius = ServerConfig.ATTRACTION_RADIUS.get();
        LivingEntity activeTarget = null;
        if (cachedTargetUuid != null && serverLevel.getEntity(cachedTargetUuid) instanceof LivingEntity cached && cached.isAlive()
                && !SinScoreTracker.isExemptEntity(cached)
                && cached.distanceToSqr(this) <= (radius + 4.0) * (radius + 4.0)
                && (!(cached instanceof Player) || SinScoreTracker.meetsPlayerInfectionThreshold(cached))
                && !KindnessCapabilityProvider.get(cached).map(IKindnessCapability::isInfected).orElse(false)) {
            activeTarget = cached;
        }

        if ((tickCount + getId()) % 5 == 0 || activeTarget == null) {
            List<LivingEntity> candidates = serverLevel.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius),
                    e -> e.isAlive() && !SinScoreTracker.isExemptEntity(e)
                            && (!(e instanceof Player) || SinScoreTracker.meetsPlayerInfectionThreshold(e))
                            && !KindnessCapabilityProvider.get(e).map(IKindnessCapability::isInfected).orElse(false));

            LivingEntity worst = candidates.stream()
                    .max(Comparator.comparingDouble(SinScoreTracker::getSinScore))
                    .orElse(null);
            double worstSin = worst != null ? SinScoreTracker.getSinScore(worst) : 0.0;
            activeTarget = (worst != null && worstSin >= 20.0) ? worst : null;
            cachedTargetUuid = activeTarget != null ? activeTarget.getUUID() : null;

            final LivingEntity scannedTarget = activeTarget;
            for (LivingEntity nearby : serverLevel.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius + 12.0))) {
                if (nearby == scannedTarget) {
                    continue;
                }
                KindnessCapabilityProvider.get(nearby).ifPresent(cap -> {
                    if (this.getUUID().equals(cap.getAttractedToSwordUuid())) {
                        cap.setAttractedToSwordUuid(null);
                        KindnessCapabilityProvider.syncToPersistentData(nearby, cap);
                        KindnessManager.syncEntity(nearby);
                    }
                });
            }
        }

        final LivingEntity targetRef = activeTarget;
        if (targetRef != null) {
            KindnessCapabilityProvider.get(targetRef).ifPresent(cap -> {
                if (!this.getUUID().equals(cap.getAttractedToSwordUuid())) {
                    cap.setAttractedToSwordUuid(this.getUUID());
                    KindnessCapabilityProvider.syncToPersistentData(targetRef, cap);
                    KindnessManager.syncEntity(targetRef);
                }
            });
            if (activeTarget instanceof ServerPlayer player) {
                Vec3 diff = this.position().subtract(player.position());
                double dist = diff.length();
                if (dist > 2.0) {
                    Vec3 dir = diff.scale(1.0 / dist);
                    double pull = Mth.clamp(0.032 + (1.0 - dist / Math.max(1.0, radius)) * 0.042, 0.032, 0.074);
                    player.push(dir.x * pull, 0.0, dir.z * pull);
                    player.hurtMarked = true;
                }
                if ((tickCount + player.getId()) % 80 == 0) {
                    serverLevel.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                            SoundSource.PLAYERS, 0.55f, 1.25f);
                    ModNetwork.sendToPlayer(player, new MonologueToastPacket(
                            "message." + AboveTheMemeMod.MOD_ID + ".kindness.attraction_whisper"));
                }
                if (tickCount % 6 == 0) {
                    Vec3 p = position().add(0.0, 0.75, 0.0).lerp(player.getEyePosition(), 0.25);
                    serverLevel.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 2, 0.18, 0.18, 0.18, 0.02);
                }
            }
            if (activeTarget.distanceToSqr(this) <= 2.2 * 2.2) {
                KindnessManager.bindSwordToEntity(activeTarget, this);
                return;
            }
        }
    }

    public boolean isExtremeVillain(LivingEntity e) {
        if (e == null || !e.isAlive() || SinScoreTracker.isExemptEntity(e)) {
            return false;
        }
        if (ownerUuid != null && ownerUuid.equals(e.getUUID())) {
            return false;
        }
        IKindnessCapability cap = KindnessCapabilityProvider.get(e).orElse(null);
        if (cap != null && cap.isInfected()) {
            return false;
        }
        if (e instanceof NeutralMob neutral) {
            double bonus = cap != null ? cap.getSinScoreBonus() : 0.0;
            if (!neutral.isAngry() && bonus < 20.0) {
                return false;
            }
        }
        return SinScoreTracker.isBossEntity(e)
                || SinScoreTracker.getSinScore(e) >= ServerConfig.MANIFEST_SIN_THRESHOLD.get();
    }

    private void tickDeployedHunter(ServerLevel serverLevel) {
        if (attackCooldownTicks > 0) {
            attackCooldownTicks--;
        }
        int sw = getSwingTicks();
        if (sw > 0) {
            setSwingTicks(sw - 1);
            if (sw - 1 <= 0 && getActionState() == STATE_SLASHING) {
                setActionState(STATE_HUNTING_FLY);
            }
        }

        // Only deflect incoming projectiles once awakened from planted rest
        if (getActionState() != STATE_IDLE_PLANTED && getActionState() != STATE_ALERT) {
            List<Projectile> incoming = serverLevel.getEntitiesOfClass(Projectile.class, getBoundingBox().inflate(2.6),
                    p -> p.isAlive() && !p.getPersistentData().getBoolean(KindnessDamageGuard.KINDNESS_PROJECTILE_TAG));
            for (Projectile proj : incoming) {
                if (ownerUuid != null && proj.getOwner() != null && ownerUuid.equals(proj.getOwner().getUUID())) {
                    continue;
                }
                serverLevel.sendParticles(ParticleTypes.END_ROD, proj.getX(), proj.getY(), proj.getZ(), 6, 0.15, 0.15, 0.15, 0.03);
                serverLevel.playSound(null, proj.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.55f, 1.7f);
                proj.discard();
            }
        }

        double scanRadius = Math.max(32.0, ServerConfig.ATTRACTION_RADIUS.get());
        LivingEntity target = null;
        if (cachedTargetUuid != null && serverLevel.getEntity(cachedTargetUuid) instanceof LivingEntity cached
                && isExtremeVillain(cached)
                && cached.distanceToSqr(this) <= (scanRadius + 8.0) * (scanRadius + 8.0)) {
            target = cached;
        }
        if ((tickCount + getId()) % 5 == 0 || target == null) {
            List<LivingEntity> candidates = serverLevel.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(scanRadius),
                    this::isExtremeVillain);

            target = candidates.stream()
                    .max(Comparator.comparingDouble(SinScoreTracker::getSinScore))
                    .orElse(null);
            cachedTargetUuid = target != null ? target.getUUID() : null;
        }

        if (target != null) {
            Vec3 swordPos = new Vec3(getX(), getY() + 0.85, getZ());
            Vec3 targetPos = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ());
            Vec3 toTarget = targetPos.subtract(swordPos);
            double dist = toTarget.length();
            double horizLen = Math.hypot(toTarget.x, toTarget.z);
            float yaw = (float) (Math.atan2(-toTarget.x, toTarget.z) * Mth.RAD_TO_DEG);
            float pitch = (float) (-Math.atan2(toTarget.y, Math.max(0.001, horizLen)) * Mth.RAD_TO_DEG);
            setTargetYaw(yaw);
            setTargetPitch(pitch);

            if (getActionState() == STATE_IDLE_PLANTED || getActionState() == STATE_ALERT) {
                setActionState(STATE_RISING);
                setRiseTicks(16);
                setDeltaMovement(Vec3.ZERO);
                serverLevel.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.9f, 1.35f);
                serverLevel.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.45f);
                serverLevel.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.35, getZ(), 24, 0.3, 0.9, 0.3, 0.05);
                for (ServerPlayer nearby : serverLevel.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(32.0))) {
                    nearby.displayClientMessage(Component.translatable(
                                    "message." + AboveTheMemeMod.MOD_ID + ".kindness.awakened",
                                    target.getDisplayName())
                            .withStyle(ChatFormatting.GOLD), true);
                }
                return;
            }

            if (getActionState() == STATE_RISING) {
                int nextRise = getRiseTicks() - 1;
                setRiseTicks(nextRise);
                serverLevel.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.8, getZ(), 3, 0.15, 0.25, 0.15, 0.04);
                if (nextRise <= 0) {
                    setActionState(STATE_HUNTING_FLY);
                }
                return;
            }

            if (dist > 2.3) {
                if (getSwingTicks() <= 0) {
                    setActionState(STATE_HUNTING_FLY);
                }
                double speed = Math.min(0.68, Math.max(0.32, dist * 0.20));
                Vec3 step = toTarget.scale(speed / Math.max(0.001, dist));
                setDeltaMovement(step);
                setPos(getX() + step.x, getY() + step.y, getZ() + step.z);
                if (tickCount % 2 == 0) {
                    serverLevel.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.85, getZ(), 2, 0.08, 0.08, 0.08, 0.01);
                }
            } else {
                setDeltaMovement(Vec3.ZERO);
                if (attackCooldownTicks <= 0) {
                    setActionState(STATE_SLASHING);
                    setSwingTicks(10);
                    attackCooldownTicks = 12;

                    LivingEntity owner = (ownerUuid != null && serverLevel.getEntity(ownerUuid) instanceof LivingEntity le) ? le : null;
                    KindnessDamageGuard.applyKindnessTouch(target, owner);

                    Vec3 dir = toTarget.scale(1.0 / Math.max(0.001, dist));
                    ModNetwork.sendToTracking(this, new ConceptSlashPacket(
                            targetPos.x, targetPos.y, targetPos.z,
                            (float) dir.x, (float) dir.y, (float) dir.z,
                            0.15f, 1.0f, 0.2f, 2.0f, 0xFFFFE680
                    ));
                    serverLevel.playSound(null, blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.75f, 1.6f);
                    serverLevel.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85f, 1.35f);
                } else if (getSwingTicks() <= 0) {
                    setActionState(STATE_HUNTING_FLY);
                }
            }
        } else {
            if (getRiseTicks() > 0) {
                setRiseTicks(0);
            }
            if (hasAnchor) {
                Vec3 home = new Vec3(anchorX, anchorY, anchorZ);
                Vec3 toHome = home.subtract(position());
                double homeDist = toHome.length();
                if (homeDist > 0.25) {
                    if (getSwingTicks() <= 0) {
                        setActionState(STATE_RETURNING);
                    }
                    double horizLen = Math.hypot(toHome.x, toHome.z);
                    setTargetYaw((float) (Math.atan2(-toHome.x, toHome.z) * Mth.RAD_TO_DEG));
                    setTargetPitch((float) (-Math.atan2(toHome.y, Math.max(0.001, horizLen)) * Mth.RAD_TO_DEG));
                    double stepLen = Math.min(0.42, homeDist);
                    Vec3 step = toHome.scale(stepLen / homeDist);
                    setDeltaMovement(step);
                    setPos(getX() + step.x, getY() + step.y, getZ() + step.z);
                } else {
                    if (getActionState() != STATE_IDLE_PLANTED && getActionState() != STATE_ALERT) {
                        setPos(anchorX, anchorY, anchorZ);
                        setTargetYaw(anchorYaw);
                        setTargetPitch(0.0f);
                        setActionState(STATE_IDLE_PLANTED);
                        setDeltaMovement(Vec3.ZERO);
                        serverLevel.sendParticles(ParticleTypes.END_ROD, anchorX, anchorY + 0.15, anchorZ, 12, 0.35, 0.08, 0.35, 0.02);
                        serverLevel.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.25f);
                        serverLevel.playSound(null, blockPosition(), SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.85f, 1.1f);
                    } else {
                        setDeltaMovement(Vec3.ZERO);
                        if ((tickCount + getId()) % 10 == 0) {
                            boolean villainNear = !serverLevel.getEntitiesOfClass(
                                    LivingEntity.class, getBoundingBox().inflate(scanRadius + 16.0), this::isExtremeVillain).isEmpty();
                            if (villainNear) {
                                if (getActionState() != STATE_ALERT) {
                                    setActionState(STATE_ALERT);
                                }
                            } else if (getActionState() != STATE_IDLE_PLANTED) {
                                setActionState(STATE_IDLE_PLANTED);
                            }
                        }
                        if (getActionState() == STATE_ALERT && tickCount % 25 == 0) {
                            serverLevel.sendParticles(ParticleTypes.END_ROD, anchorX, anchorY + 0.15, anchorZ, 8, 0.65, 0.06, 0.65, 0.02);
                            serverLevel.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.55f, 1.35f);
                        }
                    }
                }
            } else {
                if (getSwingTicks() <= 0) {
                    setActionState(STATE_IDLE_PLANTED);
                }
                setTargetPitch(0.0f);
                setDeltaMovement(Vec3.ZERO);
            }
        }
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setBeamTicks(tag.getInt("beamTicks"));
        setDeployedMode(tag.getBoolean("deployed"));
        ownerUuid = tag.hasUUID("ownerUuid") ? tag.getUUID("ownerUuid") : null;
        if (tag.contains("anchorYaw")) {
            anchorYaw = tag.getFloat("anchorYaw");
            setTargetYaw(anchorYaw);
        }
        if (tag.getBoolean("hasAnchor")) {
            setAnchorPos(tag.getDouble("anchorX"), tag.getDouble("anchorY"), tag.getDouble("anchorZ"));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("beamTicks", getBeamTicks());
        tag.putBoolean("deployed", isDeployedMode());
        tag.putFloat("anchorYaw", anchorYaw);
        if (ownerUuid != null) {
            tag.putUUID("ownerUuid", ownerUuid);
        }
        tag.putBoolean("hasAnchor", hasAnchor);
        if (hasAnchor) {
            tag.putDouble("anchorX", anchorX);
            tag.putDouble("anchorY", anchorY);
            tag.putDouble("anchorZ", anchorZ);
        }
    }
}
