package com.abovethememe.entity;

import com.abovethememe.capability.flat2d.Flat2dCapabilityEvents;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.abovethememe.core.dayun.DayunAmbush;
import com.abovethememe.core.dayun.Flat2dPhysicsHandler;
import com.abovethememe.core.dayun.SurfaceSeams;
import com.abovethememe.core.dayun.SurfaceMotion;
import com.abovethememe.core.dayun.FoldMap;
import org.joml.Vector3f;
import com.abovethememe.core.dayun.PlaneBody;
import com.abovethememe.core.dayun.Flat2dSurfaceMatrix;
import com.abovethememe.core.dayun.Flat2dSurfaceMatrix.SurfaceCategory;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SyncDayunTrailPacket;
import com.abovethememe.registry.ModItems;
import com.abovethememe.world.DayunWorldData;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * MEME-006 Direction-B entity: Overworld 2D sub-layer surface-clinging truck.
 * Only visible and interactive to 2D players; tamed via right-click riding (0% -> 100%).
 */
public class DayunFlatEntity extends Entity {

    private static final EntityDataAccessor<Integer> DATA_FACE_3D =
            SynchedEntityData.defineId(DayunFlatEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> DATA_SUPPORT_POS =
            SynchedEntityData.defineId(DayunFlatEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Integer> DATA_TAME_PROGRESS =
            SynchedEntityData.defineId(DayunFlatEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_TAMED =
            SynchedEntityData.defineId(DayunFlatEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_BUCK_TELEGRAPH =
            SynchedEntityData.defineId(DayunFlatEntity.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Boolean> DATA_APPROACH =
            SynchedEntityData.defineId(DayunFlatEntity.class, EntityDataSerializers.BOOLEAN);
    // Vanilla positions are displaced from the actual wall/ceiling to fit
    // the passenger. Send contact and the two independent directions together.
    private static final EntityDataAccessor<Vector3f> DATA_CONTACT =
            SynchedEntityData.defineId(DayunFlatEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> DATA_FORWARD =
            SynchedEntityData.defineId(DayunFlatEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_STEER =
            SynchedEntityData.defineId(DayunFlatEntity.class, EntityDataSerializers.FLOAT);
    @Nullable private DayunAmbush approach;

    public boolean isApproaching() {
        return entityData.get(DATA_APPROACH);
    }

    public void startApproach(DayunAmbush approach) {
        this.approach = approach;
        entityData.set(DATA_APPROACH,true);
    }

    private int rodeoTicks = 0;
    private int nextBuckAt = 34;
    private boolean steadyPulseThisBuck = false;
    private float passiveProgressCarry = 0.0f;
    private final com.abovethememe.core.dayun.SurfaceDrive drive=new com.abovethememe.core.dayun.SurfaceDrive();
    private float swimHeading = 0.0f;
    private int boostTicks = 0;
    private int boostCooldownTicks = 0;

    public DayunFlatEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.blocksBuilding = false;
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        builder.define(DATA_FACE_3D, Direction.UP.get3DDataValue());
        builder.define(DATA_SUPPORT_POS, BlockPos.ZERO);
        builder.define(DATA_TAME_PROGRESS, 0);
        builder.define(DATA_TAMED, false);
        builder.define(DATA_APPROACH, false);
        builder.define(DATA_BUCK_TELEGRAPH, 0);
        builder.define(DATA_CONTACT,new Vector3f());
        builder.define(DATA_FORWARD,0f);
        builder.define(DATA_STEER,180f);
    }

    public FoldMap.Pose drivePose() {
        var p=entityData.get(DATA_CONTACT);
        return new FoldMap.Pose(p.x(),p.y(),entityData.get(DATA_FORWARD),false,false,p.z());
    }

    public float screenYaw() { return entityData.get(DATA_STEER); }

    public Direction getAttachedFace() {
        return Direction.from3DDataValue(this.entityData.get(DATA_FACE_3D));
    }

    public BlockPos getSupportPos() {
        return this.entityData.get(DATA_SUPPORT_POS);
    }

    public int getTameProgress() {
        return this.entityData.get(DATA_TAME_PROGRESS);
    }

    public boolean isTamed() {
        return this.entityData.get(DATA_TAMED);
    }

    public int getBuckTelegraph() {
        return this.entityData.get(DATA_BUCK_TELEGRAPH);
    }

    public void attachToSurface(BlockPos support, Direction face, float yaw, int tameProgress, boolean tamed) {
        this.entityData.set(DATA_SUPPORT_POS, support.immutable());
        this.entityData.set(DATA_FACE_3D, (face != null ? face : Direction.UP).get3DDataValue());
        this.entityData.set(DATA_TAME_PROGRESS, Mth.clamp(tameProgress, 0, 100));
        this.entityData.set(DATA_TAMED, tamed);
        drive.reset();
        this.setXRot(0);
        this.swimHeading = yaw;
        this.setYRot(yaw);
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) { return position().add(0,getPassengersRidingOffset(),0); }
    public double getPassengersRidingOffset() {
        return riderOffsetForFace(getAttachedFace());
    }

    /** Keep the seated player's full server hitbox below a ceiling, including on the crossing tick. */
    public double riderOffsetForFace(Direction face) {
        Entity rider = getFirstPassenger();
        if (face == Direction.UP && rider!=null) return Math.max(.25, .01 + rider.getVehicleAttachmentPoint(this).y);
        if (face != Direction.DOWN) return .25;
        return rider == null ? -.35 : .06 - rider.getBbHeight() + rider.getVehicleAttachmentPoint(this).y;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return this.getPassengers().isEmpty();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (this.level().isClientSide) {
            boolean playerIs2d = Flat2dCapabilityProvider.get(player).map(IFlat2dCapability::is2d).orElse(false);
            return playerIs2d ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }
        boolean playerIs2d = Flat2dCapabilityProvider.get(sp).map(IFlat2dCapability::is2d).orElse(false);
        if (!playerIs2d) {
            sp.displayClientMessage(Component.literal("✦ 你的视线在三维表面滑过，什么也没有触碰到……")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
            return InteractionResult.PASS;
        }

        ItemStack held = sp.getItemInHand(hand);
        if (held.getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(held) && isTamed()) {
            return trySealIntoBox(sp, held) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        }

        if (sp.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (this.getPassengers().isEmpty()) {
            if (!SurfaceMotion.canMount(sp,this)) return InteractionResult.FAIL;
            Flat2dCapabilityProvider.get(sp).ifPresent(cap -> {
                if (cap.is2d() && cap.getSurfaceMode() != IFlat2dCapability.SurfaceMode.STANDING_PAPER) {
                    cap.setSurfaceMode(IFlat2dCapability.SurfaceMode.STANDING_PAPER);
                    cap.setSplatTicks(0);
                    Flat2dPhysicsHandler.clearManagedNoGravity(sp);
                    sp.refreshDimensions();
                    Flat2dCapabilityEvents.syncToClient(sp);
                }
            });
            sp.startRiding(this, true);
            this.rodeoTicks = 0;
            this.nextBuckAt = 16;
            this.steadyPulseThisBuck = false;
            this.passiveProgressCarry = 0.0f;
            int sec = ServerConfig.SPEC.isLoaded() ? ServerConfig.DAYUN_FLAT_TAME_SECONDS.get() : 3;
            sp.displayClientMessage(Component.literal(isTamed()
                            ? "✦ 已跨上已驯服的【OOB-大运（二维本体）】，可在方块全表面自由兜风！"
                            : "✦ 已骑上【OOB-大运（二维本体）】！稳坐 " + sec + " 秒自动驯满 100%（闪橙按 Space 可立即提速驯服）")
                    .withStyle(ChatFormatting.AQUA), true);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    public boolean trySealIntoBox(ServerPlayer sp, ItemStack boxStack) {
        if (!this.isAlive() || this.isRemoved() || !isTamed() || ContainmentBoxItem.isSealed(boxStack)) {
            return false;
        }
        if (!Flat2dCapabilityProvider.get(sp).map(IFlat2dCapability::is2d).orElse(false)) {
            return false;
        }
        ContainmentBoxItem.sealDayun(boxStack);
        sp.getCooldowns().addCooldown(ModItems.CONTAINMENT_BOX.get(), 15);
        ServerLevel sl = sp.serverLevel();
        DayunWorldData.get(sl.getServer()).setContained(true);
        sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.3, this.getZ(), 20, 0.4, 0.3, 0.4, 0.06);
        sl.playSound(null, this.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.PLAYERS, 1.0f, 1.4f);
        sl.playSound(null, this.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 0.9f);
        RealityLogLedger.appendEntry(
                RealityLogEntry.Category.ANOMALY,
                "[DAYUN_CONTAINED] " + sp.getName().getString() + " 于二维夹层驯服并收容了 MEME-006 OOB-大运",
                false, sl.dimension().location().toString(), this.blockPosition(),
                List.of(sp.getUUID(), this.getUUID()), new CompoundTag());
        if (sl.getServer() != null) {
            for (ServerPlayer p : sl.getServer().getPlayerList().getPlayers()) {
                ModNetwork.sendToPlayer(p, new SyncDayunTrailPacket(0, 0, 0, 0, 0, true));
            }
        }
        sp.displayClientMessage(Component.literal("✦ 已将【MEME-006 OOB-大运】整张从二维夹层揭下并安全封入收容盒！")
                .withStyle(ChatFormatting.GOLD), false);
        List<Entity> riders = List.copyOf(this.getPassengers());
        this.ejectPassengers();
        if (getAttachedFace() == Direction.DOWN) {
            BlockPos sup = getSupportPos();
            for (Entity r : riders) {
                if (r instanceof ServerPlayer rp) {
                    double safeY = sup.getY() - rp.getBbHeight() - 0.05;
                    net.minecraft.world.phys.AABB box = rp.getDimensions(rp.getPose()).makeBoundingBox(this.getX(), safeY, this.getZ());
                    if (sl.noCollision(rp, box)) {
                        rp.teleportTo(this.getX(), safeY, this.getZ());
                    }
                    rp.fallDistance = 0.0f;
                }
            }
        }
        this.discard();
        return true;
    }

    public void onRiderSteadyPulse(ServerPlayer rider) {
        if (this.level().isClientSide || !this.getPassengers().contains(rider)) {
            return;
        }
        if (isTamed()) {
            if (ServerConfig.SPEC.isLoaded() && !ServerConfig.DAYUN_ALLOW_TAMED_JOYRIDE.get()) {
                return;
            }
            if (this.boostCooldownTicks <= 0 && this.level() instanceof ServerLevel sl) {
                this.boostTicks = 16;
                this.boostCooldownTicks = 34;
                sl.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH,
                        SoundSource.PLAYERS, 0.8f, 1.5f);
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 0.3, this.getZ(),
                        12, 0.4, 0.2, 0.4, 0.06);
            }
            return;
        }
        if (getBuckTelegraph() > 0 && !steadyPulseThisBuck) {
            this.steadyPulseThisBuck = true;
            addTameProgress(rider, 25);
            rider.displayClientMessage(Component.literal("✦ 加速稳住车身！驯服度 +25%（" + getTameProgress() + "%）")
                    .withStyle(ChatFormatting.GREEN), true);
            this.level().playSound(null, this.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.PLAYERS, 0.7f, 1.5f);
        }
    }

    private void addTameProgress(@Nullable ServerPlayer rider, int delta) {
        int next = Mth.clamp(getTameProgress() + delta, 0, 100);
        this.entityData.set(DATA_TAME_PROGRESS, next);
        if (!this.level().isClientSide && this.level() instanceof ServerLevel sl) {
            DayunWorldData.get(sl.getServer()).setFlatTameProgress(next);
        }
        if (next >= 100 && !isTamed()) {
            this.entityData.set(DATA_TAMED, true);
            this.entityData.set(DATA_BUCK_TELEGRAPH, 0);
            if (!this.level().isClientSide && this.level() instanceof ServerLevel sl) {
                DayunWorldData.get(sl.getServer()).setFlatTamed(true);
                sl.playSound(null, this.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(),
                        SoundSource.HOSTILE, 1.1f, 1.5f);
                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 0.5, this.getZ(),
                        14, 0.5, 0.3, 0.5, 0.05);
            }
            if (rider != null) {
                rider.displayClientMessage(Component.literal(
                                "✦ 【MEME-006】二维本体驯服 100%！不用下车，直接持空【异常收容盒】右键即可一键封存！")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), false);
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide || !(this.level() instanceof ServerLevel sl)) {
            return;
        }
        DayunWorldData data = DayunWorldData.get(sl.getServer());
        if (data.isContained() || data.getActiveTruckUuid()!=null || (data.getActiveFlatUuid() != null && !this.getUUID().equals(data.getActiveFlatUuid()))) {
            this.ejectPassengers();
            this.discard();
            return;
        }
        this.fallDistance = 0.0f;
        if (this.boostCooldownTicks > 0) {
            this.boostCooldownTicks--;
        }

        if (approach!=null) {
            if (approach.advance(sl,this,data)) {
                data.updateFlatPosition(sl.dimension().location().toString(),blockPosition());
                return;
            }
            approach = null;
            entityData.set(DATA_APPROACH,false);
            if (isRemoved()) return;
        }

        Entity passenger = this.getPassengers().isEmpty() ? null : this.getPassengers().get(0);
        if (passenger==null || !isTamed()) drive.reset();
        if (passenger instanceof ServerPlayer rider) {
            if (!Flat2dCapabilityProvider.get(rider).map(IFlat2dCapability::is2d).orElse(false)) {
                this.boostTicks = 0;
                rider.stopRiding();
                return;
            }
            if (!isTamed()) {
                this.boostTicks = 0;
                tickRodeoTaming(sl, rider);
            } else if (!ServerConfig.SPEC.isLoaded() || ServerConfig.DAYUN_ALLOW_TAMED_JOYRIDE.get()) {
                tickTamedJoyride(sl, rider);
            } else {
                this.boostTicks = 0;
            }
        } else {
            this.boostTicks = 0;
            this.entityData.set(DATA_BUCK_TELEGRAPH, 0);
            if (!isTamed()) {
                tickWildFleeGlide(sl);
            }
        }

        DayunWorldData.get(sl.getServer()).updateFlatPosition(sl.dimension().location().toString(), this.blockPosition());
        if (this.tickCount % 50 == 0 && !isTamed()) {
            sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_AMBIENT, SoundSource.HOSTILE, 0.55f, 1.75f);
        }
    }

    private void tickRodeoTaming(ServerLevel sl, ServerPlayer rider) {
        this.rodeoTicks++;
        int sec = ServerConfig.SPEC.isLoaded() ? ServerConfig.DAYUN_FLAT_TAME_SECONDS.get() : 3;
        int passiveTicks = Math.max(20, sec * 20);
        this.passiveProgressCarry += 100.0f / passiveTicks;
        int gain = (int) this.passiveProgressCarry;
        if (gain > 0) {
            this.passiveProgressCarry -= gain;
            addTameProgress(rider, gain);
        }
        if (this.rodeoTicks >= passiveTicks && !isTamed()) {
            addTameProgress(rider, 100 - getTameProgress());
        }
        if (isTamed()) {
            return;
        }

        int buckTel = getBuckTelegraph();
        if (buckTel > 0) {
            buckTel--;
            this.entityData.set(DATA_BUCK_TELEGRAPH, buckTel);
            sl.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.3, this.getZ(), 3, 0.3, 0.1, 0.3, 0.02);
            if (buckTel == 0) {
                this.swimHeading = (this.swimHeading + 90.0f + sl.random.nextFloat() * 60.0f) % 360.0f;
                sl.playSound(null, this.blockPosition(), SoundEvents.PISTON_CONTRACT, SoundSource.HOSTILE, 0.8f, 1.5f);
            }
        } else if (this.rodeoTicks >= this.nextBuckAt) {
            this.entityData.set(DATA_BUCK_TELEGRAPH, 12);
            this.steadyPulseThisBuck = false;
            this.nextBuckAt = this.rodeoTicks + 24 + sl.random.nextInt(10);
            sl.playSound(null, this.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 0.6f, 1.8f);
        }

        glideAlongSurface(sl, 0.28f);
    }

    private void tickTamedJoyride(ServerLevel sl, ServerPlayer rider) {
        boolean boosting = this.boostTicks > 0;
        if (boosting) {
            this.boostTicks--;
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 0.25, this.getZ(),
                    3, 0.25, 0.1, 0.25, 0.04);
            sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.2, this.getZ(),
                    2, 0.2, 0.1, 0.2, 0.02);
        }
        Vec3 velocity=drive.steer(getAttachedFace(),rider.getYRot(),rider.getXRot(),rider.zza,rider.xxa,boosting);
        this.swimHeading=drive.yaw(this.swimHeading);
        this.setYRot(this.swimHeading);
        this.setXRot(drive.pitch());
        if (velocity.lengthSqr()>.0001) {
            glideAlongSurface(sl, (float)velocity.length(),velocity);
            for (Entity raw : sl.getEntities(this, this.getBoundingBox().inflate(1.35), Entity::isAlive)) {
                LivingEntity bumped = com.abovethememe.util.EntityUtils.unwrapLiving(raw);
                if (bumped != null && bumped.isAlive() && bumped != rider && !bumped.isSpectator()
                        && PlaneBody.touches(this,bumped)
                        && !(bumped instanceof OwnableEntity oe && rider.getUUID().equals(oe.getOwnerUUID()))
                        && !Flat2dCapabilityProvider.get(bumped).map(IFlat2dCapability::is2d).orElse(false)) {
                    BlockPos wallCheck = bumped.blockPosition().relative(getAttachedFace().getOpposite());
                    Direction splatFace = Flat2dSurfaceMatrix.isAttachableSurface(sl, wallCheck) ? getAttachedFace() : null;
                    com.abovethememe.core.dayun.DayunManager.flattenEntityTo2d(sl, bumped, splatFace, false);
                }
            }
        }
        var contact=SurfaceMotion.contact(this,getSupportPos(),getAttachedFace());
        var pose=FoldMap.Pose.at(contact,drive.forward());
        entityData.set(DATA_CONTACT,new Vector3f(pose.x(),pose.y(),pose.depth()));
        entityData.set(DATA_FORWARD,pose.angle());
        entityData.set(DATA_STEER,drive.screenYaw());
    }

    private void tickWildFleeGlide(ServerLevel sl) {
        ServerPlayer chaser = null;
        double bestDist = 12.0 * 12.0;
        for (ServerPlayer sp : sl.players()) {
            if (sp.isAlive() && !sp.isSpectator()
                    && Flat2dCapabilityProvider.get(sp).map(IFlat2dCapability::is2d).orElse(false)) {
                double d = sp.distanceToSqr(this);
                if (d < bestDist) {
                    bestDist = d;
                    chaser = sp;
                }
            }
        }
        if (chaser != null) {
            double dx = this.getX() - chaser.getX();
            double dz = this.getZ() - chaser.getZ();
            this.swimHeading = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
            glideAlongSurface(sl, 0.20f);
        } else if (this.tickCount % 3 == 0) {
            this.swimHeading += (sl.random.nextFloat() - 0.5f) * 28.0f;
            glideAlongSurface(sl, 0.11f);
        }
    }

    private void glideAlongSurface(ServerLevel sl, float baseSpeed) {
        glideAlongSurface(sl,baseSpeed,null);
    }

    private void glideAlongSurface(ServerLevel sl, float baseSpeed, @Nullable Vec3 wheel) {
        BlockPos support = getSupportPos();
        Direction face = getAttachedFace();
        if (!Flat2dSurfaceMatrix.isAttachableSurface(sl, support)) {
            BlockPos fallback = findNearestAttachable(sl, this.blockPosition());
            if (fallback != null) {
                support = fallback;
                face = Direction.UP;
                this.entityData.set(DATA_SUPPORT_POS, support);
                this.entityData.set(DATA_FACE_3D, face.get3DDataValue());
            } else {
                return;
            }
        }
        BlockState supState = sl.getBlockState(support);
        SurfaceCategory cat = Flat2dSurfaceMatrix.classify(sl, support, supState);
        float mult = Flat2dSurfaceMatrix.getSpeedMultiplier(cat, false);
        float speed = baseSpeed * mult;

        float rad = this.swimHeading * ((float) Math.PI / 180.0f);
        Vec3 rawDir = new Vec3(-Math.sin(rad), Math.cos(rad) * (face.getAxis() != Direction.Axis.Y ? 0.35 : 0.0), Math.cos(rad));
        Vec3 n = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
        Vec3 tangent = rawDir.subtract(n.scale(rawDir.dot(n)));
        if (wheel!=null) tangent=wheel;
        if (tangent.lengthSqr() < 1e-4) tangent=com.abovethememe.core.dayun.FoldMap.vertical(face);
        tangent = tangent.normalize().scale(speed);

        var result=SurfaceMotion.trace(sl,this,support,face,tangent,wheel==null?null:drive.nose());
        if (result.portal()!=null && SurfaceSeams.crossTruck(sl,this,result.portal())) return;
        var contact=result.point();
        var destination=SurfaceMotion.feet(sl,this,contact);
        if (getFirstPassenger() instanceof ServerPlayer rider
                && com.abovethememe.core.authorbrush.VoidPrisonManager.shouldBlockDirectTeleport(
                rider,destination.x,destination.y,destination.z,sl.dimension())) return;
        face=contact.face();
        this.entityData.set(DATA_SUPPORT_POS,contact.block().immutable());
        this.entityData.set(DATA_FACE_3D,face.get3DDataValue());
        SurfaceMotion.place(this,contact,destination);
        if (wheel!=null) {
            drive.arrive(result);
            this.swimHeading=drive.yaw(this.swimHeading);
            this.setXRot(drive.pitch());
        }
        if (result.blocked() && !this.isVehicle()) this.swimHeading=(this.swimHeading+90.0f)%360;
        this.setYRot(this.swimHeading);

        if (this.tickCount % 3 == 0) {
            // Tracks need the in-plane angle. On a wall both side wheels share one contact line.
            float trailAngle = this.swimHeading;
            if (face.getAxis().isHorizontal()) {
                trailAngle = isTamed()?getXRot():0;
            }
            SyncDayunTrailPacket trail = new SyncDayunTrailPacket(
                    (float) this.getX(), (float) this.getY(), (float) this.getZ(),
                    face.get3DDataValue(), trailAngle, false);
            for (ServerPlayer sp : sl.players()) {
                if (sp.distanceToSqr(this) <= 64.0 * 64.0
                        && Flat2dCapabilityProvider.get(sp).map(IFlat2dCapability::is2d).orElse(false)) {
                    ModNetwork.sendToPlayer(sp, trail);
                }
            }
        }
    }

    @Nullable
    private static BlockPos findNearestAttachable(ServerLevel sl, BlockPos from) {
        for (int dy = 1; dy >= -6; dy--) {
            BlockPos p = from.offset(0, dy, 0);
            if (Flat2dSurfaceMatrix.isAttachableSurface(sl, p)) {
                return p;
            }
        }
        return null;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("face")) {
            this.entityData.set(DATA_FACE_3D, tag.getInt("face"));
        }
        if (tag.contains("supportPos")) {
            this.entityData.set(DATA_SUPPORT_POS, BlockPos.of(tag.getLong("supportPos")));
        }
        this.entityData.set(DATA_TAME_PROGRESS, tag.getInt("tameProgress"));
        this.entityData.set(DATA_TAMED, tag.getBoolean("tamed"));
        this.swimHeading = tag.getFloat("swimHeading");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("face", this.entityData.get(DATA_FACE_3D));
        tag.putLong("supportPos", this.entityData.get(DATA_SUPPORT_POS).asLong());
        tag.putInt("tameProgress", getTameProgress());
        tag.putBoolean("tamed", isTamed());
        tag.putFloat("swimHeading", this.swimHeading);
    }
}
