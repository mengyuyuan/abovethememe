package com.abovethememe.entity.slice;

import com.abovethememe.port.*;

import com.abovethememe.config.ServerConfig;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class SlicedBlockEntity extends Entity {
    private static final EntityDataAccessor<CompoundTag> DATA_BLOCK_STATE =
            SynchedEntityData.defineId(SlicedBlockEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Float> DATA_NX =
            SynchedEntityData.defineId(SlicedBlockEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_NY =
            SynchedEntityData.defineId(SlicedBlockEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_NZ =
            SynchedEntityData.defineId(SlicedBlockEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_HALF_SIGN =
            SynchedEntityData.defineId(SlicedBlockEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_FREEZE_TICKS =
            SynchedEntityData.defineId(SlicedBlockEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_SCULPTURE =
            SynchedEntityData.defineId(SlicedBlockEntity.class, EntityDataSerializers.BOOLEAN);

    private int lifeTicks = 0;
    // Server only. Null denotes a legacy slice with just its block state and ingredient marker.
    private ItemStack sliceDrop;

    public SlicedBlockEntity(EntityType<? extends SlicedBlockEntity> type, Level level) {
        super(type, level);
        this.blocksBuilding = true;
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        builder.define(DATA_BLOCK_STATE, NbtUtils.writeBlockState(Blocks.STONE.defaultBlockState()));
        builder.define(DATA_NX, 0.0f);
        builder.define(DATA_NY, 1.0f);
        builder.define(DATA_NZ, 0.0f);
        builder.define(DATA_HALF_SIGN, 1);
        builder.define(DATA_FREEZE_TICKS, 6);
        builder.define(DATA_SCULPTURE, false);
    }

    public void configure(BlockState state, Vec3 normal, int halfSign, boolean sculptureMode) {
        this.entityData.set(DATA_BLOCK_STATE, NbtUtils.writeBlockState(state));
        Vec3 n = normal.lengthSqr() > 1e-6 ? normal.normalize() : new Vec3(0, 1, 0);
        this.entityData.set(DATA_NX, (float) n.x);
        this.entityData.set(DATA_NY, (float) n.y);
        this.entityData.set(DATA_NZ, (float) n.z);
        this.entityData.set(DATA_HALF_SIGN, halfSign >= 0 ? 1 : -1);
        this.entityData.set(DATA_FREEZE_TICKS, 6); // 0.3s dramatic slash freeze
        this.entityData.set(DATA_SCULPTURE, sculptureMode);
        this.noPhysics = (halfSign < 0);
    }

    @SuppressWarnings("deprecation")
    public BlockState getBlockState() {
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), this.entityData.get(DATA_BLOCK_STATE));
    }

    public float getNx() {
        return this.entityData.get(DATA_NX);
    }

    public float getNy() {
        return this.entityData.get(DATA_NY);
    }

    public float getNz() {
        return this.entityData.get(DATA_NZ);
    }

    public int getHalfSign() {
        return this.entityData.get(DATA_HALF_SIGN);
    }

    public int getFreezeHoverTicks() {
        return this.entityData.get(DATA_FREEZE_TICKS);
    }

    public boolean isSculptureMode() {
        return this.entityData.get(DATA_SCULPTURE);
    }

    @Override
    public void tick() {
        super.tick();
        lifeTicks++;

        int freeze = getFreezeHoverTicks();
        if (freeze > 0) {
            if (!level().isClientSide) {
                this.entityData.set(DATA_FREEZE_TICKS, freeze - 1);
                if (freeze == 1 && getHalfSign() > 0) {
                    // Slide along the angled cut plane after 0.3s pause
                    Vec3 slide = new Vec3(getNx() * 0.12, -0.06, getNz() * 0.12);
                    setDeltaMovement(slide);
                }
            }
            return;
        }

        if (getHalfSign() > 0) {
            this.setDeltaMovement(this.getDeltaMovement().add(0.0, -0.045, 0.0).scale(0.96));
            this.move(MoverType.SELF, this.getDeltaMovement());
        }

        if (!level().isClientSide && level() instanceof ServerLevel sl) {
            if (isSculptureMode()) {
                // Keep sculpture halves around cleanly (can be punched/broken anytime)
                if (lifeTicks > 24000) {
                    if (sliceDrop!=null && !sliceDrop.isEmpty()) releaseDrop(sl);
                    discard();
                }
                return;
            }
            int shatterAt = getHalfSign() < 0 ? 12 : 28;
            if ((getHalfSign() > 0 && onGround() && lifeTicks > 14) || lifeTicks >= shatterAt) {
                shatterAndDrop(sl);
            }
        }
    }

    public void markIngredientCut() {
        getPersistentData().putBoolean("abovethememe:severed_ingredient",true);
    }

    private void shatterAndDrop(ServerLevel sl) {
        if (isRemoved()) return;
        BlockState state = getBlockState();
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), getX(), getY() + 0.4, getZ(), 14, 0.25, 0.25, 0.25, 0.08);
        sl.playSound(null, blockPosition(), state.getSoundType().getBreakSound(), SoundSource.BLOCKS, 0.7f, 1.1f);
        releaseDrop(sl);
        discard();
    }

    public void carryDrop(ItemStack stack) {
        if (getHalfSign()>0) sliceDrop=stack;
    }

    public void releaseDrop(ServerLevel sl) {
        if (getHalfSign()>0) {
            var drop=sliceDrop==null ? new ItemStack(getBlockState().getBlock().asItem()) : sliceDrop;
            sliceDrop=ItemStack.EMPTY; // Consume ownership before callbacks from spawning the item.
            if (!drop.isEmpty()) {
                if (getPersistentData().getBoolean("abovethememe:severed_ingredient"))
                    StackData.getOrCreateTag(drop).putBoolean("abovethememe:severed_ingredient",true);
                ItemEntity ie = new ItemEntity(sl, getX(), getY() + 0.25, getZ(), drop);
                ie.setPickUpDelay(5);
                sl.addFreshEntity(ie);
            }
        }
    }

    @Override
    public boolean canBeCollidedWith() {
        return isSculptureMode();
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && level() instanceof ServerLevel sl) {
            shatterAndDrop(sl);
        }
        return true;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!level().isClientSide && level() instanceof ServerLevel sl && player.isShiftKeyDown()) {
            shatterAndDrop(sl);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("blockState")) {
            this.entityData.set(DATA_BLOCK_STATE, tag.getCompound("blockState"));
        }
        this.entityData.set(DATA_NX, tag.getFloat("nx"));
        this.entityData.set(DATA_NY, tag.contains("ny") ? tag.getFloat("ny") : 1.0f);
        this.entityData.set(DATA_NZ, tag.getFloat("nz"));
        this.entityData.set(DATA_HALF_SIGN, tag.contains("halfSign") ? tag.getInt("halfSign") : 1);
        this.entityData.set(DATA_FREEZE_TICKS, tag.getInt("freezeTicks"));
        this.entityData.set(DATA_SCULPTURE, tag.getBoolean("sculpture"));
        this.lifeTicks = tag.getInt("lifeTicks");
        sliceDrop=tag.contains("sliceDrop") ? StackData.load(tag.getCompound("sliceDrop")) : null;
        this.noPhysics = getHalfSign() < 0;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("blockState", this.entityData.get(DATA_BLOCK_STATE));
        tag.putFloat("nx", getNx());
        tag.putFloat("ny", getNy());
        tag.putFloat("nz", getNz());
        tag.putInt("halfSign", getHalfSign());
        tag.putInt("freezeTicks", getFreezeHoverTicks());
        tag.putBoolean("sculpture", isSculptureMode());
        tag.putInt("lifeTicks", lifeTicks);
        if (sliceDrop!=null && !sliceDrop.isEmpty()) tag.put("sliceDrop",StackData.save(sliceDrop,new CompoundTag()));
    }
}
