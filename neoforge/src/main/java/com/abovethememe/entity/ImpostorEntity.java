package com.abovethememe.entity;

import com.abovethememe.port.*;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.impostor.ImpostorManager;
import com.abovethememe.core.impostor.DoubleEncounter;
import com.abovethememe.core.impostor.ImpostorMemory;
import com.abovethememe.core.impostor.ImpostorCourier;
import com.abovethememe.core.impostor.ImpostorRoute;
import com.abovethememe.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * MEME-007 [OOB-Impostor] uncanny mimic entity.
 * Blends 90% naturally into vanilla herds/villages/teammates and triggers 6 anatomical organ
 * mutations strictly through 5 logical cause-and-effect conditions instead of random jumpscares.
 */
public class ImpostorEntity extends PathfinderMob {

    public enum BehaviorMode {
        STALK_PEEK,
        MIMIC_PLAYER,
        FAKE_AFK_DECOY,
        EXPOSED_FROZEN,
        SELF_CONTAINING
    }

    // Anatomical mutation bitmasks
    public static final int MUT_NONE = 0;
    public static final int MUT_JAW_UNHINGE = 1 << 0;
    public static final int MUT_MULTI_EYES = 1 << 1;
    public static final int MUT_ELONGATED_NECK = 1 << 2;
    public static final int MUT_HYPER_ARMS = 1 << 3;
    public static final int MUT_RIBCAGE_SPLIT = 1 << 4;
    public static final int MUT_ANIMAL_BIPEDAL = 1 << 5;
    public static final int MUT_PETAL_MAW = 1 << 6;
    public static final int MUT_DARK_EYES = 1 << 7;

    private static final BlockParticleOption BLOOD_BLOCK_PARTICLE =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState());
    private static final DustParticleOptions BLOOD_MIST_PARTICLE =
            new DustParticleOptions(new Vector3f(0.52f, 0.02f, 0.04f), 0.95f);

    private static final EntityDataAccessor<String> DATA_MODE =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_MIMIC_UUID =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_MIMIC_NAME =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_GROUP_ID =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> DATA_NECK_TILT_DEG =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_GAZE_FREEZE_TICKS =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> FINGER_EXPOSED =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_EXPOSED =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<ItemStack> DATA_HELD_ITEM =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Boolean> DATA_CROUCH_MIMIC =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> DATA_DISGUISE_KIND =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> DATA_LOCKED_BODY_YAW =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_MUTATION_MASK =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_MUTATION_PROGRESS =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_DECOY_LURE =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_SILENT_MUTATION =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_VILLAGER_VARIANT =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_MELT_TICKS =
            SynchedEntityData.defineId(ImpostorEntity.class, EntityDataSerializers.INT);

    private boolean identityInitialized = false;
    private int gazeWatchTicks = 0;
    private int backTurnedTicks = 0;
    private int darkLurkTicks = 0;
    private int backStalkCooldownTicks = 300;
    private int panicFleeTicks = 0;
    private int silentHealDelayTicks = 0;
    @Nullable
    private LivingEntity panicThreat = null;
    private int peekSpotTicks = 0;
    private int soulExposeTicks = 0;
    private int doorTrickCooldownTicks = 420;
    private int assimilationCooldownTicks = 50;

    // Causal mutation runtime controller
    private int targetMutationMask = MUT_NONE;
    private int mutationRemainTicks = 0;
    private boolean fastRetracting = false;
    private boolean silentMutationActive = false;
    private boolean darkLurkActive = false;
    private int lookAwayDelayTicks = 0;
    private boolean pendingOutOfSightVanish = false;
    private boolean decoyRevealed = false;
    private int decoyRevealRemainTicks = 0;
    private static final int PROBE_WINDOW = 400;
    private int interactProbeCount = 0;
    private int interactProbeDecayTicks = 0;
    private int attackProbeCount = 0;
    private int attackProbeDecayTicks = 0;

    // Crouch-greeting counter (2 natural echoes, 3rd overloads into jaw/arm mutation)
    private boolean prevNearestShift = false;
    @Nullable
    private UUID prevShiftPlayerUuid = null;
    private int crouchWaveCount = 0;
    private int crouchWindowTicks = 0;
    private int scheduledEchoCrouchDelay = 0;
    private int echoCrouchHoldTicks = 0;

    // 90% natural disguise maintenance timers
    private int heldSyncCooldownTicks = 30;
    private ImpostorManager.PlayerActivityKind learnedWork;
    private final java.util.Map<UUID,Long> witnesses = new java.util.HashMap<>();
    private UUID accuser;
    private long accusationUntil;
    private int retreatTicks;
    private int suspicionTicks;
    private int learnedPulses;
    private int replyPulses;
    private int greetingPause;
    private UUID greetingFrom;
    private int giveWayTicks;
    private int fakeWorkSwingCooldownTicks = 90;
    private int ambientQuirkCooldownTicks = 140;
    private int containerPrankCooldownTicks = 260;
    private int containerPrankTicks = 0;
    @Nullable
    private BlockPos containerPrankPos = null;
    private int torchPrankCooldownTicks = 600;
    private int knockCooldownTicks = 500;
    private int pendingSecondKnockTicks = 0;
    @Nullable
    private BlockPos pendingKnockPos = null;
    private int grazeTicks = 0;
    private int grazeCooldownTicks = 180;
    private int shellSwapCooldownTicks = 900;
    private int soulTwitchTicks = 0;

    @Nullable
    private BlockPos silentContainTargetPos;

    public ImpostorEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.xpReward = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            this.setDropChance(slot, 0.0f);
        }
    }

    @Override
    public boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    protected void dropCustomDeathLoot(net.minecraft.server.level.ServerLevel level, DamageSource source, boolean recentlyHit) {
        // Unkillable uncanny mimicry never drops real copies of player gear or loot
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        if (isMelting()) {
            return false;
        }
        if (!(this.level() instanceof ServerLevel sl)) {
            return false;
        }
        if (source.getEntity() instanceof ServerPlayer) {
            // LivingEntity.hurt posts the Forge event that cancels lethal damage
            // and drives the four-stage probe, subject to earlier attack vetoes.
            return super.hurt(source, amount);
        }
        // Environmental / mob damage: play authentic hurt feedback in disguise without letting hazards kill it
        if (isExposed() || this.hurtTime > 0) {
            return false;
        }
        float nextHp = Math.max(2.0f, this.getHealth() - Math.min(4.0f, Math.max(1.0f, amount)));
        this.setHealth(Math.min(this.getHealth(), nextHp));
        this.hurtTime = 10;
        this.hurtDuration = 10;
        sl.getChunkSource().broadcast(this, new ClientboundHurtAnimationPacket(this));
        resetSilentHealDelay(100);
        ImpostorManager.playAuthenticDisguiseHurtSound(sl, this);
        if (source.getEntity() instanceof LivingEntity attacker) {
            this.knockback(0.35, attacker.getX() - this.getX(), attacker.getZ() - this.getZ());
            this.triggerNaturalPanicFlee(attacker, 30);
        }
        return false;
    }

    public static ItemStack sanitizeCosmeticCopy(@Nullable ItemStack src) {
        if (src == null || src.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack out = new ItemStack(src.getItem());
        if (StackData.hasTag(src)) {
            CompoundTag srcTag = StackData.getTag(src);
            CompoundTag dst = new CompoundTag();
            if (srcTag.contains("display", Tag.TAG_COMPOUND)) {
                dst.put("display", srcTag.getCompound("display").copy());
            }
            if (srcTag.contains("Trim", Tag.TAG_COMPOUND)) {
                dst.put("Trim", srcTag.getCompound("Trim").copy());
            }
            if (srcTag.contains("CustomModelData", Tag.TAG_INT)) {
                dst.putInt("CustomModelData", srcTag.getInt("CustomModelData"));
            }
            if (srcTag.contains("SkullOwner")) {
                dst.put("SkullOwner", srcTag.get("SkullOwner").copy());
            }
            if (src.getItem() instanceof ShieldItem && srcTag.contains("BlockEntityTag", Tag.TAG_COMPOUND)) {
                CompoundTag bet = srcTag.getCompound("BlockEntityTag");
                CompoundTag safeBet = new CompoundTag();
                if (bet.contains("Base")) {
                    safeBet.put("Base", bet.get("Base").copy());
                }
                if (bet.contains("Patterns", Tag.TAG_LIST)) {
                    safeBet.put("Patterns", bet.getList("Patterns", Tag.TAG_COMPOUND).copy());
                }
                if (!safeBet.isEmpty()) {
                    dst.put("BlockEntityTag", safeBet);
                }
            }
            if (src.hasFoil()) {
                ListTag foil = new ListTag();
                CompoundTag fakeEnch = new CompoundTag();
                fakeEnch.putString("id", "abovethememe:cosmetic_glint");
                fakeEnch.putShort("lvl", (short) 1);
                foil.add(fakeEnch);
                dst.put("Enchantments", foil);
            }
            if (!dst.isEmpty()) {
                StackData.setTag(out, dst);
            }
        }
        return out;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 30.0)
                .add(Attributes.MOVEMENT_SPEED, 0.24)
                .add(Attributes.FOLLOW_RANGE, 44.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.45);
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MODE, BehaviorMode.STALK_PEEK.name());
        builder.define(DATA_MIMIC_UUID, "");
        builder.define(DATA_MIMIC_NAME, "Player");
        builder.define(DATA_GROUP_ID, "impostor_swarm");
        builder.define(DATA_NECK_TILT_DEG, 0.0f);
        builder.define(DATA_GAZE_FREEZE_TICKS, 0);
        builder.define(DATA_EXPOSED, false);
        builder.define(FINGER_EXPOSED,false);
        builder.define(DATA_HELD_ITEM, ItemStack.EMPTY);
        builder.define(DATA_CROUCH_MIMIC, false);
        builder.define(DATA_DISGUISE_KIND, "minecraft:villager");
        builder.define(DATA_LOCKED_BODY_YAW, 0.0f);
        builder.define(DATA_MUTATION_MASK, MUT_NONE);
        builder.define(DATA_MUTATION_PROGRESS, 0.0f);
        builder.define(DATA_DECOY_LURE, false);
        builder.define(DATA_SILENT_MUTATION, false);
        builder.define(DATA_VILLAGER_VARIANT, 0);
        builder.define(DATA_MELT_TICKS, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new TemptGoal(this, 1.05, Ingredient.of(Items.WHEAT), false) {
            @Override
            public boolean canUse() {
                if (isExposed() || isPlayerDisguise() || !isQuadrupedAnimalDisguise()
                        || getMutationMask() != MUT_NONE || getGazeFreezeTicks() > 0 || panicFleeTicks > 0) {
                    return false;
                }
                return super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                if (isExposed() || isPlayerDisguise() || !isQuadrupedAnimalDisguise()
                        || getMutationMask() != MUT_NONE || getGazeFreezeTicks() > 0 || panicFleeTicks > 0) {
                    return false;
                }
                return super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.72) {
            @Override
            public boolean canUse() {
                if (isExposed() || getGazeFreezeTicks() > 0 || isDecoyLure()
                        || retreatTicks > 0 || panicFleeTicks > 0
                        || getBehaviorMode() == BehaviorMode.SELF_CONTAINING
                        || getBehaviorMode() == BehaviorMode.FAKE_AFK_DECOY
                        || (getMutationMask() & MUT_ANIMAL_BIPEDAL) != 0) {
                    return false;
                }
                return super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                if (isExposed() || getGazeFreezeTicks() > 0 || isDecoyLure()
                        || panicFleeTicks > 0
                        || getBehaviorMode() == BehaviorMode.SELF_CONTAINING
                        || (getMutationMask() & MUT_ANIMAL_BIPEDAL) != 0) {
                    return false;
                }
                return super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 7.0f, 0.02f) {
            @Override
            public boolean canUse() {
                if (isDecoyLure() && !decoyRevealed) {
                    return false;
                }
                if (lookAwayDelayTicks > 0 || panicFleeTicks > 0) {
                    return false;
                }
                return super.canUse();
            }
        });
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    public BehaviorMode getBehaviorMode() {
        try {
            return BehaviorMode.valueOf(this.entityData.get(DATA_MODE));
        } catch (Exception ignored) {
            return BehaviorMode.STALK_PEEK;
        }
    }

    public void setBehaviorMode(BehaviorMode mode) {
        BehaviorMode m = mode != null ? mode : BehaviorMode.STALK_PEEK;
        this.entityData.set(DATA_MODE, m.name());
        if (m == BehaviorMode.EXPOSED_FROZEN) {
            this.entityData.set(DATA_EXPOSED, true);
        }
    }

    @Nullable
    public UUID getMimicProfileUuid() {
        String s = this.entityData.get(DATA_MIMIC_UUID);
        if (s == null || s.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public String getDisguiseKind() {
        String s = this.entityData.get(DATA_DISGUISE_KIND);
        return (s == null || s.isEmpty()) ? "minecraft:villager" : s;
    }

    public void setDisguiseKind(String entityTypeId) {
        String safe = (entityTypeId == null || entityTypeId.isEmpty()) ? "minecraft:villager" : entityTypeId;
        this.entityData.set(DATA_DISGUISE_KIND, safe);
        this.identityInitialized = true;
        this.refreshDimensions();
    }

    public static int clampVillagerVariant(int variant) {
        return ImpostorManager.clampVillagerVariant(variant);
    }

    public int getVillagerVariant() {
        return this.entityData != null ? clampVillagerVariant(this.entityData.get(DATA_VILLAGER_VARIANT)) : 0;
    }

    public void setVillagerVariant(int variant) {
        if (this.entityData != null) {
            this.entityData.set(DATA_VILLAGER_VARIANT, clampVillagerVariant(variant));
        }
    }

    public static EntityDimensions resolveDisguiseDimensions(@Nullable String kind, boolean exposed, boolean crouching) {
        float[] sz = ImpostorManager.resolveDisguiseSize(kind, exposed, crouching);
        return EntityDimensions.scalable(sz[0], sz[1]);
    }

    public static double resolveDisguiseMaxHealth(@Nullable String kind, boolean exposed) {
        return ImpostorManager.resolveDisguiseMaxHealth(kind, exposed);
    }

    public void syncDisguiseHealth(@Nullable String kind, boolean exposed) {
        syncDisguiseHealth(kind, exposed, Float.NaN);
    }

    private void syncDisguiseHealth(@Nullable String kind, boolean exposed, float savedHealth) {
        double targetMax = resolveDisguiseMaxHealth(kind, exposed);
        var attr = this.getAttribute(Attributes.MAX_HEALTH);
        double prevMax = attr != null ? attr.getBaseValue() : 20.0;
        if (attr != null && Math.abs(prevMax - targetMax) > 0.05) {
            attr.setBaseValue(targetMax);
        }
        // Loading a disguise is not a fresh spawn or an exposure, even at tick zero.
        if (Float.isFinite(savedHealth)) {
            this.setHealth(savedHealth);
        } else if (exposed || this.getHealth() > (float) targetMax || this.tickCount <= 2
                || this.getHealth() >= (float) prevMax - 0.5f) {
            this.setHealth((float) targetMax);
        }
    }

    @Override
    protected Component getTypeName() {
        if (this.entityData != null && !isExposed() && !isPlayerDisguise()) {
            try {
                ResourceLocation rl = ResourceLocation.tryParse(getDisguiseKind());
                EntityType<?> et = rl != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null) : null;
                if (et != null && et != ModEntities.IMPOSTOR.get()) {
                    return et.getDescription();
                }
            } catch (Exception ignored) {
            }
        }
        return super.getTypeName();
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        if (this.entityData == null) {
            return super.getDefaultDimensions(pose);
        }
        var size = resolveDisguiseDimensions(getDisguiseKind(), isExposed(), isCrouchMimicking());
        return size.withEyeHeight(getStandingEyeHeight(pose, size));
    }

    private float getStandingEyeHeight(Pose pose, EntityDimensions size) {
        if (this.entityData == null || isExposed()) {
            return Math.min(size.height() * 0.88f, 1.62f);
        }
        String k = getDisguiseKind();
        if ("minecraft:player".equals(k)) {
            return isCrouchMimicking() ? 1.27f : 1.62f;
        }
        if (k.contains("villager") || k.contains("wandering_trader")) {
            return 1.62f;
        }
        if (k.contains("iron_golem")) {
            return 2.25f;
        }
        return Math.max(0.45f, size.height() * 0.85f);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_HELD_ITEM.equals(key) && level().isClientSide)
            setItemSlot(EquipmentSlot.MAINHAND,getSyncedHeldItem().copy());
        if (DATA_DISGUISE_KIND.equals(key) || DATA_CROUCH_MIMIC.equals(key) || DATA_EXPOSED.equals(key)) {
            this.refreshDimensions();
        }
    }

    public void triggerNaturalPanicFlee(@Nullable LivingEntity threat, int ticks) {
        this.panicFleeTicks = Math.max(this.panicFleeTicks, Math.max(1, ticks));
        this.panicThreat = threat;
        if (threat != null) {
            Vec3 away = this.position().subtract(threat.position());
            Vec3 flat = new Vec3(away.x, 0.0, away.z);
            if (flat.lengthSqr() < 1.0e-4) {
                flat = new Vec3(1.0, 0.0, 0.0);
            }
            flat = flat.normalize();
            this.getNavigation().moveTo(getX() + flat.x * 8.0, getY(), getZ() + flat.z * 8.0, 1.22);
        }
    }

    public void resetSilentHealDelay(int ticks) {
        this.silentHealDelayTicks = Math.max(this.silentHealDelayTicks, ticks);
    }

    public boolean isPlayerDisguise() {
        return "minecraft:player".equals(getDisguiseKind());
    }

    public boolean isVillagerDisguise() {
        String k = getDisguiseKind();
        return k.contains("villager") || k.contains("wandering_trader");
    }

    public boolean isQuadrupedAnimalDisguise() {
        String k = getDisguiseKind();
        return k.contains("sheep") || k.contains("cow") || k.contains("pig")
                || k.contains("wolf") || k.contains("cat");
    }

    public float getLockedBodyYaw() {
        return this.entityData.get(DATA_LOCKED_BODY_YAW);
    }

    public int getMutationMask() {
        return this.entityData.get(DATA_MUTATION_MASK);
    }

    public boolean hasMutation(int bit) {
        return (getMutationMask() & bit) != 0;
    }

    public float getMutationProgress() {
        return this.entityData.get(DATA_MUTATION_PROGRESS);
    }

    public boolean isDecoyLure() {
        return this.entityData.get(DATA_DECOY_LURE);
    }

    public void setDecoyLure(boolean lure) {
        this.entityData.set(DATA_DECOY_LURE, lure);
        if (lure) {
            this.decoyRevealed = false;
            this.decoyRevealRemainTicks = 0;
            this.pendingOutOfSightVanish = false;
        }
    }

    public int getMeltTicks() {
        return this.entityData != null ? this.entityData.get(DATA_MELT_TICKS) : 0;
    }

    public boolean isMelting() {
        return getMeltTicks() > 0;
    }

    public float getMeltProgress() {
        return Mth.clamp(getMeltTicks() / 20.0f, 0.0f, 1.0f);
    }

    public void startMeltingIntoMud(@Nullable ServerPlayer actor, @Nullable ItemStack canStack) {
        if (this.level().isClientSide || !(this.level() instanceof ServerLevel sl) || isMelting()) {
            return;
        }
        this.entityData.set(DATA_MELT_TICKS, 1);
        this.getNavigation().stop();
        this.setDeltaMovement(0.0, -0.04, 0.0);
        sl.playSound(null, blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 0.85f, 0.55f);
        sl.playSound(null, blockPosition(), SoundEvents.MUD_STEP, SoundSource.HOSTILE, 0.9f, 0.72f);
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
                getX(), getY() + getBbHeight() * 0.65, getZ(), 14, 0.28, 0.35, 0.28, 0.06);
        com.abovethememe.item.ImpostorWateringCanItem.recordMeltedImpostor(sl, actor, canStack);
    }

    public int computeFullExposureMutationMask() {
        int mask = MUT_JAW_UNHINGE | MUT_MULTI_EYES | MUT_ELONGATED_NECK | MUT_HYPER_ARMS | MUT_RIBCAGE_SPLIT;
        if (isQuadrupedAnimalDisguise()) {
            mask |= MUT_PETAL_MAW;
        }
        return mask;
    }

    public void triggerCausalMutation(int mask, int durationTicks, boolean fastRetract) {
        triggerCausalMutation(mask, durationTicks, fastRetract, false);
    }

    public void triggerCausalMutation(int mask, int durationTicks, boolean fastRetract, boolean silent) {
        if (mask == MUT_NONE) {
            clearTemporaryMutation(fastRetract);
            return;
        }
        int prevMask = this.targetMutationMask;
        this.targetMutationMask = (mask == MUT_DARK_EYES)
                ? (this.targetMutationMask | mask)
                : ((this.targetMutationMask & ~MUT_DARK_EYES) | mask);
        this.mutationRemainTicks = Math.max(this.mutationRemainTicks, Math.max(4, durationTicks));
        this.fastRetracting = fastRetract;
        boolean nextSilent = silent && (prevMask == MUT_NONE || this.silentMutationActive);
        this.silentMutationActive = nextSilent;
        this.entityData.set(DATA_SILENT_MUTATION, nextSilent);
        this.darkLurkActive = false;
        this.entityData.set(DATA_MUTATION_MASK, this.targetMutationMask);
        if (this.entityData.get(DATA_MUTATION_PROGRESS) < 0.08f) {
            this.entityData.set(DATA_MUTATION_PROGRESS, 0.08f);
        }
        this.entityData.set(DATA_LOCKED_BODY_YAW, this.yBodyRot);
        int visceralBurst = MUT_JAW_UNHINGE | MUT_RIBCAGE_SPLIT | MUT_PETAL_MAW | MUT_HYPER_ARMS;
        if (!silent && (mask & visceralBurst) != 0 && (prevMask & mask) != mask && this.level() instanceof ServerLevel sl) {
            emitBloodSplatter(sl, 16, true);
        }
    }

    public int recordInteractProbe() {
        if (this.interactProbeDecayTicks <= 0) {
            this.interactProbeCount = 0;
        }
        this.interactProbeDecayTicks = PROBE_WINDOW;
        return ++this.interactProbeCount;
    }

    public int recordAttackProbe() {
        if (this.attackProbeDecayTicks <= 0) {
            this.attackProbeCount = 0;
        }
        this.attackProbeDecayTicks = PROBE_WINDOW;
        return ++this.attackProbeCount;
    }

    public void setSubtleHeadTilt(float deg) {
        this.entityData.set(DATA_NECK_TILT_DEG, Mth.clamp(deg, -180.0f, 180.0f));
        if (Math.abs(deg) > 0.5f) {
            this.soulTwitchTicks = Math.max(this.soulTwitchTicks, 12);
        }
    }

    public boolean isViscerallyRuptured() {
        if (isExposed()) {
            return true;
        }
        if (this.entityData.get(DATA_SILENT_MUTATION)) {
            return false;
        }
        return (getMutationMask() & (MUT_RIBCAGE_SPLIT | MUT_PETAL_MAW | MUT_JAW_UNHINGE)) != 0
                && getMutationProgress() > 0.55f;
    }

    private void emitBloodSplatter(ServerLevel sl, int count, boolean burstSound) {
        double cy = getY() + getBbHeight() * 0.65;
        sl.sendParticles(BLOOD_BLOCK_PARTICLE, getX(), cy, getZ(), count, 0.24, 0.30, 0.24, 0.08);
        sl.sendParticles(BLOOD_MIST_PARTICLE, getX(), cy, getZ(), Math.max(4, count / 2), 0.28, 0.25, 0.28, 0.03);
        if (burstSound) {
            sl.playSound(null, blockPosition(), SoundEvents.BONE_BLOCK_BREAK, SoundSource.HOSTILE, 0.65f, 0.52f);
            sl.playSound(null, blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 0.45f, 0.38f);
        }
    }

    public void clearTemporaryMutation(boolean fastRetract) {
        if (isExposed()) {
            return;
        }
        this.targetMutationMask = MUT_NONE;
        this.mutationRemainTicks = 0;
        this.darkLurkActive = false;
        this.fastRetracting = fastRetract;
        this.entityData.set(DATA_NECK_TILT_DEG, 0.0f);
    }

    public void snapBackMutationImmediately() {
        if (isExposed()) {
            return;
        }
        this.targetMutationMask = MUT_NONE;
        this.mutationRemainTicks = 0;
        this.darkLurkActive = false;
        this.fastRetracting = false;
        this.silentMutationActive = false;
        this.entityData.set(DATA_SILENT_MUTATION, false);
        this.entityData.set(DATA_MUTATION_MASK, MUT_NONE);
        this.entityData.set(DATA_MUTATION_PROGRESS, 0.0f);
        this.entityData.set(DATA_NECK_TILT_DEG, 0.0f);
    }

    public void oldHabitWitnessedBy(ServerPlayer witness) {
        if (witness == null || witness.isSpectator() || !ImpostorMemory.sees(witness,this,20,.7)) return;
        long now = level().getGameTime();
        witnesses.values().removeIf(time -> time < now);
        witnesses.put(witness.getUUID(), now + 600);
    }

    public void hearDoubt(ServerPlayer speaker, boolean named) {
        if (!(level() instanceof ServerLevel sl) || !isPlayerDisguise() || isExposed() || isMelting()
                || speaker.isSpectator() || !ImpostorMemory.sees(speaker,this,24,.70)
                || getBehaviorMode() == BehaviorMode.SELF_CONTAINING) return;
        suspicionTicks = 24;
        getLookControl().setLookAt(speaker,36,24);
        if (!named) return;
        long now = sl.getGameTime();
        UUID profile = getMimicProfileUuid();
        ServerPlayer real = profile == null ? null : sl.getServer().getPlayerList().getPlayer(profile);
        boolean twins = speaker.getUUID().equals(profile) || (real != null && !real.isSpectator()
                && ImpostorMemory.sees(speaker,real,32,0.12));
        boolean corroborated = accuser != null && !speaker.getUUID().equals(accuser) && now <= accusationUntil;
        if (twins || corroborated || witnesses.getOrDefault(speaker.getUUID(),-1L) >= now) {
            com.abovethememe.core.impostor.Counterfeit.record(speaker,this,learnedPulses);
            markExposed(sl,"当面点名证伪");
        } else {
            accuser = speaker.getUUID();
            accusationUntil = now + 200;
        }
    }

    // Learn one short greeting as a unit. A changed signal receives the obsolete answer.
    public void observeGreeting(ServerPlayer nearest) {
        boolean down = nearest.isShiftKeyDown();
        UUID id = nearest.getUUID();
        if (!id.equals(prevShiftPlayerUuid)) {
            prevShiftPlayerUuid = id;
            prevNearestShift = down;
            greetingPause = crouchWaveCount = 0;
            return;
        }
        boolean rising = down && !prevNearestShift;
        prevNearestShift = down;
        if (rising && !nearest.isSpectator() && ImpostorMemory.sees(nearest,this,12,.97)
                && ImpostorMemory.sees(this,nearest,12,.6)) {
            greetingFrom = id;
            crouchWaveCount = Math.min(4,crouchWaveCount + 1);
            greetingPause = 13;
        } else if (greetingPause > 0 && --greetingPause == 0) {
            if (id.equals(greetingFrom) && !down && ImpostorMemory.sees(nearest,this,12,.85)
                    && ImpostorMemory.sees(this,nearest,12,.40)) {
                if (learnedPulses == 0) learnedPulses = Math.min(3,crouchWaveCount);
                else if (crouchWaveCount != learnedPulses) oldHabitWitnessedBy(nearest);
                replyPulses = learnedPulses - 1;
                scheduledEchoCrouchDelay = 2 + random.nextInt(5);
            }
            crouchWaveCount = 0;
        }
    }

    private void advanceGreeting(boolean immersive) {
        if (scheduledEchoCrouchDelay > 0) {
            scheduledEchoCrouchDelay--;
            if (scheduledEchoCrouchDelay == 0) {
                this.entityData.set(DATA_CROUCH_MIMIC, true);
                this.setShiftKeyDown(true);
                this.echoCrouchHoldTicks = 7;
            }
        } else if (echoCrouchHoldTicks > 0) {
            echoCrouchHoldTicks--;
            if (echoCrouchHoldTicks == 0) {
                this.entityData.set(DATA_CROUCH_MIMIC, false);
                this.setShiftKeyDown(false);
                if (replyPulses > 0 && immersive) {
                    replyPulses--;
                    scheduledEchoCrouchDelay = 3 + random.nextInt(4);
                }
            }
        }
    }

    private void stepAway(ServerPlayer real) {
        var exit = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(this,10,3,real.position());
        if (exit == null || !level().isLoaded(BlockPos.containing(exit))
                || !getNavigation().moveTo(exit.x,exit.y,exit.z,1.08)) {
            getLookControl().setLookAt(real,24,16);
        }
    }

    private boolean retreatOnReunion(ServerLevel sl,boolean immersive) {
        var id = getMimicProfileUuid();
        if (id == null) return false;
        var real = sl.getServer().getPlayerList().getPlayer(id);
        boolean together = real != null && real.level()==sl && real.isAlive()
                && !real.isSpectator() && !real.isInvisible() && distanceToSqr(real)<=22*22;
        if (!immersive) return together && tickCount % 5 == 0 && vanishOutOfSight(sl,real,true);
        boolean returning = DoubleEncounter.retreat(sl,this,real);
        if (!returning && retreatTicks == 0 && real != null) return false;
        if (retreatTicks == 0) {
            ImpostorCourier.release(this);
            retreatTicks = 120;
            pendingOutOfSightVanish = false;
            getNavigation().stop();
            entityData.set(DATA_CROUCH_MIMIC,false);
            setShiftKeyDown(false);
        }
        // Leave at the first break in sight. A second observer can still hold the double here.
        if ((retreatTicks == 120 || tickCount % 5 == 0) && ImpostorMemory.canLeaveUnseen(sl,this)) {
            discard();
            return true;
        }
        advanceGreeting(true);
        if (returning) {
            if (together) observeGreeting(real);
            if (suspicionTicks > 0 && together) getLookControl().setLookAt(real,25,15);
            else if (suspicionTicks <= 0 && retreatTicks % 20 == 0) DoubleEncounter.walkAway(sl,this,real);
        }
        if (suspicionTicks > 0) suspicionTicks--;
        if (--retreatTicks == 0 && returning) retreatTicks = 80;
        return true;
    }

    private boolean giveWayTo(ServerPlayer nearest,double distance) {
        if (giveWayTicks > 0) {
            giveWayTicks--;
            return true;
        }
        if (distance > 3.2 || !ImpostorMemory.sees(nearest,this,4,.60) || !hasLineOfSight(nearest)) return false;
        Vec3 dir = nearest.getLookAngle().multiply(1,0,1).normalize();
        Vec3 side = new Vec3(-dir.z,0,dir.x);
        if (position().subtract(nearest.position()).dot(side) < 0) side = side.scale(-1);
        for (int sign : new int[]{1,-1}) {
            Vec3 move = side.scale(sign * 1.15);
            var feet = BlockPos.containing(position().add(move));
            if (level().isLoaded(feet) && level().getFluidState(feet).isEmpty()
                    && level().getBlockState(feet.below()).isFaceSturdy(level(),feet.below(),net.minecraft.core.Direction.UP)
                    && level().noCollision(this,getBoundingBox().move(move))
                    && getNavigation().moveTo(getX()+move.x,getY(),getZ()+move.z,.86)) {
                giveWayTicks = 20;
                return true;
            }
        }
        return false;
    }

    public void recordCrouchGreetingFrom(ServerPlayer sp) {
        if (isExposed()) {
            return;
        }
        if (this.crouchWindowTicks <= 0) {
            this.crouchWaveCount = 0;
        }
        this.crouchWindowTicks = 80;
        this.crouchWaveCount++;
        if (this.crouchWaveCount <= 2) {
            this.scheduledEchoCrouchDelay = 8;
        } else {
            // 3rd consecutive crouch greeting triggers mimic overload: jaw unhinges + long arms!
            this.crouchWaveCount = 0;
            this.crouchWindowTicks = 0;
            this.entityData.set(DATA_CROUCH_MIMIC, false);
            this.setShiftKeyDown(false);
            triggerCausalMutation(MUT_JAW_UNHINGE | MUT_HYPER_ARMS, 36, false);
            this.setGazeFreezeTicks(20);
            this.pendingOutOfSightVanish = true;
            if (this.level() instanceof ServerLevel sl) {
                sl.playSound(null, blockPosition(), SoundEvents.BONE_BLOCK_STEP, SoundSource.HOSTILE, 0.55f, 0.42f);
            }
        }
    }

    private static int mapVillagerProfessionToVariant(@Nullable VillagerProfession prof) {
        if (prof == VillagerProfession.FARMER) return 1;
        if (prof == VillagerProfession.LIBRARIAN) return 2;
        if (prof == VillagerProfession.CLERIC) return 3;
        if (prof == VillagerProfession.WEAPONSMITH || prof == VillagerProfession.TOOLSMITH || prof == VillagerProfession.ARMORER) return 4;
        if (prof == VillagerProfession.BUTCHER || prof == VillagerProfession.LEATHERWORKER) return 5;
        if (prof == VillagerProfession.CARTOGRAPHER) return 6;
        return 0;
    }

    public String pickNaturalMobDisguise(ServerLevel sl, BlockPos pos) {
        List<Mob> nearby = sl.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(26.0),
                m -> m.isAlive() && !(m instanceof ImpostorEntity)
                        && (m instanceof Villager || m instanceof IronGolem || m instanceof Sheep
                        || m instanceof Cow || m instanceof Wolf || m instanceof Cat));
        if (!nearby.isEmpty()) {
            Mob chosen = nearby.get(sl.random.nextInt(nearby.size()));
            if (chosen instanceof Villager v) {
                setVillagerVariant(mapVillagerProfessionToVariant(v.getVillagerData().getProfession()));
            }
            ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(chosen.getType());
            if (key != null) {
                return key.toString();
            }
        }
        float r = sl.random.nextFloat();
        if (pos.getY() < 20) {
            return r < 0.55f ? "minecraft:sheep" : "minecraft:villager";
        }
        if (r < 0.60f) return "minecraft:villager";
        if (r < 0.78f) return "minecraft:sheep";
        if (r < 0.90f) return "minecraft:cow";
        return "minecraft:wandering_trader";
    }

    public void setMobDisguise(String mobTypeId, String disguiseLabel) {
        int defaultVar = (mobTypeId != null && mobTypeId.contains("villager") && !mobTypeId.contains("wandering_trader")
                && getVillagerVariant() > 0) ? getVillagerVariant() : -1;
        setMobDisguise(mobTypeId, disguiseLabel, defaultVar);
    }

    public void setMobDisguise(String mobTypeId, String disguiseLabel, int explicitVillagerVariant) {
        setDisguiseKind(mobTypeId);
        learnedWork = null;
        witnesses.clear();
        learnedPulses = 0;
        if (mobTypeId != null && mobTypeId.contains("villager") && !mobTypeId.contains("wandering_trader")) {
            if (explicitVillagerVariant >= 0) {
                setVillagerVariant(explicitVillagerVariant);
            } else if (this.level() instanceof ServerLevel sl) {
                setVillagerVariant(sl.random.nextInt(7));
            }
        } else {
            setVillagerVariant(0);
        }
        this.entityData.set(DATA_MIMIC_UUID, "");
        this.entityData.set(DATA_MIMIC_NAME, disguiseLabel != null && !disguiseLabel.isEmpty() ? disguiseLabel : "Villager");
        this.entityData.set(DATA_HELD_ITEM, ItemStack.EMPTY);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            this.setItemSlot(slot, ItemStack.EMPTY);
            this.setDropChance(slot, 0.0f);
        }
        this.setCustomName(null);
        this.setCustomNameVisible(false);
        syncDisguiseHealth(getDisguiseKind(), isExposed());
        this.refreshDimensions();
    }

    public void setMimicIdentity(@Nullable UUID profileUuid, String mimicName, ItemStack held) {
        setDisguiseKind("minecraft:player");
        setVillagerVariant(0);
        this.entityData.set(DATA_MIMIC_UUID, profileUuid != null ? profileUuid.toString() : "");
        String safe = mimicName != null && !mimicName.isEmpty() ? mimicName : "Player";
        this.entityData.set(DATA_MIMIC_NAME, safe);
        ItemStack cosmeticHeld = sanitizeCosmeticCopy(held);
        this.entityData.set(DATA_HELD_ITEM, cosmeticHeld.copy());
        this.setItemSlot(EquipmentSlot.MAINHAND, cosmeticHeld);
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0f);
        this.setCustomName(Component.literal(safe));
        this.setCustomNameVisible(true);
        syncDisguiseHealth("minecraft:player", isExposed());
        this.refreshDimensions();
    }

    public void copyFullAppearanceFrom(@Nullable ServerPlayer source, String mimicName) {
        if (source == null) {
            setMimicIdentity(null, mimicName, ItemStack.EMPTY);
            return;
        }
        if (ImpostorMemory.enabled()) {
            learnedWork = ImpostorMemory.disguise(this,source,mimicName);
            return;
        }
        setMimicIdentity(source.getGameProfile().getId(), mimicName, source.getMainHandItem());
        this.setItemSlot(EquipmentSlot.OFFHAND, sanitizeCosmeticCopy(source.getOffhandItem()));
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            this.setItemSlot(slot, sanitizeCosmeticCopy(source.getItemBySlot(slot)));
            this.setDropChance(slot, 0.0f);
        }
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0f);
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0f);
    }

    public String getMimicName() {
        return this.entityData.get(DATA_MIMIC_NAME);
    }

    public String getGroupId() {
        return this.entityData.get(DATA_GROUP_ID);
    }

    public void setGroupId(String groupId) {
        this.entityData.set(DATA_GROUP_ID, groupId != null ? groupId : "impostor_swarm");
    }

    public float getNeckTiltDeg() {
        return this.entityData.get(DATA_NECK_TILT_DEG);
    }

    public int getGazeFreezeTicks() {
        return this.entityData.get(DATA_GAZE_FREEZE_TICKS);
    }

    public void setGazeFreezeTicks(int ticks) {
        this.entityData.set(DATA_GAZE_FREEZE_TICKS, Math.max(0, ticks));
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide) {
            boolean exposed=com.abovethememe.photo.Finger.quiet(this,5);
            if (!exposed && this.entityData.get(FINGER_EXPOSED) && !isExposed())
                com.abovethememe.photo.PhotoGesture.restored(this);
            this.entityData.set(FINGER_EXPOSED,exposed);
        }
    }

    public boolean isExposed() {
        if (level().isClientSide && this.entityData.get(FINGER_EXPOSED)) return true;
        return this.entityData.get(DATA_EXPOSED) || getBehaviorMode() == BehaviorMode.EXPOSED_FROZEN;
    }

    private int inspectionTicks;

    public void pretendInspect() {
        inspectionTicks=35;
        this.entityData.set(DATA_HELD_ITEM,new ItemStack(com.abovethememe.registry.ModItems.IMPOSTOR_WATERING_CAN.get()));
    }

    public ItemStack getSyncedHeldItem() {
        return this.entityData.get(DATA_HELD_ITEM);
    }

    /** Only the detached photographic double receives these sampled channels. */
    public void animatePhoto(float tilt,float locked,float mutation) {
        if (!level().isClientSide) return;
        getEntityData().set(DATA_NECK_TILT_DEG,tilt);
        getEntityData().set(DATA_LOCKED_BODY_YAW,locked);
        getEntityData().set(DATA_MUTATION_PROGRESS,mutation);
    }

    /** Set only the appearance of an unspawned client-side photographic figure. */
    public void showPhotoPose(CompoundTag row) {
        if (!level().isClientSide || !row.contains("Shape")) return;
        var data=getEntityData();
        data.set(DATA_DISGUISE_KIND,row.getString("Shape"));
        data.set(DATA_MIMIC_UUID,row.hasUUID("Skin")?row.getUUID("Skin").toString():"");
        data.set(DATA_MIMIC_NAME,row.getString("Name"));
        boolean showName=isPlayerDisguise() && !row.getString("Name").isBlank();
        setCustomName(showName?Component.literal(row.getString("Name")):null);
        setCustomNameVisible(showName);
        data.set(DATA_EXPOSED,row.getBoolean("Revealed"));
        data.set(DATA_CROUCH_MIMIC,row.getBoolean("Crouch"));
        data.set(DATA_NECK_TILT_DEG,row.getFloat("Tilt"));
        data.set(DATA_LOCKED_BODY_YAW,row.getFloat("Locked"));
        data.set(DATA_MUTATION_MASK,row.getInt("Mask"));
        data.set(DATA_MUTATION_PROGRESS,row.getFloat("Progress"));
        data.set(DATA_GAZE_FREEZE_TICKS,row.getInt("Gaze"));
        data.set(DATA_MELT_TICKS,row.getInt("Melt"));
        data.set(DATA_VILLAGER_VARIANT,clampVillagerVariant(row.getInt("Variant")));
        data.set(DATA_HELD_ITEM,getMainHandItem());
    }

    public boolean isCrouchMimicking() {
        return this.entityData.get(DATA_CROUCH_MIMIC);
    }

    public int addSoulExposeTicks(int delta) {
        this.soulExposeTicks = Math.max(0, this.soulExposeTicks + delta);
        return this.soulExposeTicks;
    }

    public void resetSoulExposeTicks() {
        this.soulExposeTicks = 0;
    }

    public void startSelfContainWalk(BlockPos anchorPos) {
        ImpostorCourier.release(this);
        setShiftKeyDown(false);
        this.silentContainTargetPos = anchorPos;
        this.setBehaviorMode(BehaviorMode.SELF_CONTAINING);
        this.entityData.set(DATA_CROUCH_MIMIC, false);
        this.entityData.set(DATA_NECK_TILT_DEG, 0.0f);
        this.entityData.set(DATA_GAZE_FREEZE_TICKS, 0);
        this.setDecoyLure(false);
        clearTemporaryMutation(true);
    }

    /** Break the mask for the death animation without entering live containment or resetting HP. */
    public void revealOnConceptDeath(ServerLevel sl) {
        if (isAlive() || isMelting() || isExposed()) return;
        ImpostorCourier.release(this);
        entityData.set(DATA_LOCKED_BODY_YAW, yBodyRot);
        entityData.set(DATA_MUTATION_MASK, MUT_MULTI_EYES | (isQuadrupedAnimalDisguise() ? MUT_PETAL_MAW : MUT_JAW_UNHINGE));
        entityData.set(DATA_MUTATION_PROGRESS, 1.0f);
        ImpostorManager.onImpostorExposedRipple(sl, this);
    }

    public void markExposed(ServerLevel sl, String reason) {
        ImpostorCourier.release(this);
        setShiftKeyDown(false);
        if (isMelting()) {
            return;
        }
        boolean newlyExposed = !this.isExposed();
        this.entityData.set(DATA_EXPOSED, true);
        this.setBehaviorMode(BehaviorMode.EXPOSED_FROZEN);
        this.entityData.set(DATA_CROUCH_MIMIC, false);
        this.entityData.set(DATA_NECK_TILT_DEG, isVillagerDisguise() ? 82.0f : 28.0f);
        this.entityData.set(DATA_LOCKED_BODY_YAW, this.yBodyRot);
        int fullMask = computeFullExposureMutationMask();
        this.targetMutationMask = fullMask;
        this.mutationRemainTicks = 999999;
        this.fastRetracting = false;
        this.silentMutationActive = false;
        this.entityData.set(DATA_SILENT_MUTATION, false);
        this.entityData.set(DATA_MUTATION_MASK, fullMask);
        this.entityData.set(DATA_MUTATION_PROGRESS, 1.0f);
        this.syncDisguiseHealth(getDisguiseKind(), true);
        this.refreshDimensions();
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.containerPrankPos = null;
        this.containerPrankTicks = 0;
        this.setCustomName(Component.literal(isPlayerDisguise() ? ("[已证伪] " + getMimicName()) : "[已证伪]"));
        this.setCustomNameVisible(true);
        if (newlyExposed && sl != null) {
            emitBloodSplatter(sl, 24, true);
            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 1.0, getZ(), 18, 0.35, 0.65, 0.35, 0.04);
            sl.playSound(null, blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 0.7f, 0.55f);
            sl.playSound(null, blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 0.7f, 0.62f);
            sl.playSound(null, blockPosition(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.HOSTILE, 0.45f, 0.65f);
            for (BlockPos bp : BlockPos.betweenClosed(blockPosition().offset(-12, -4, -12), blockPosition().offset(12, 4, 12))) {
                if (!sl.isLoaded(bp)) {
                    continue;
                }
                BlockState bs = sl.getBlockState(bp);
                if (bs.is(Blocks.TORCH) || bs.is(Blocks.WALL_TORCH) || bs.is(Blocks.LANTERN)) {
                    sl.sendParticles(ParticleTypes.SMOKE, bp.getX() + 0.5, bp.getY() + 0.7, bp.getZ() + 0.5,
                            4, 0.1, 0.1, 0.1, 0.01);
                }
            }
            ImpostorManager.onImpostorExposedRipple(sl, this);
        }
    }

    @Override
    public boolean isPushable() {
        return !isExposed() && !isMelting() && getBehaviorMode() != BehaviorMode.EXPOSED_FROZEN;
    }

    @Override
    public boolean removeWhenFarAway(double distSq) {
        return false;
    }

    @Override
    protected void customServerAiStep() {
        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }
        int mt = getMeltTicks();
        if (mt > 0) {
            this.getNavigation().stop();
            this.setDeltaMovement(0.0, -0.08, 0.0);
            if (mt % 2 == 0) {
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
                        getX(), getY() + Math.max(0.15, getBbHeight() * (1.0f - getMeltProgress())), getZ(),
                        6, 0.25, 0.12, 0.25, 0.04);
                sl.sendParticles(ParticleTypes.BUBBLE_POP, getX(), getY() + 0.18, getZ(), 2, 0.2, 0.05, 0.2, 0.02);
            }
            if (mt >= 20) {
                sl.playSound(null, blockPosition(), SoundEvents.MUD_BREAK, SoundSource.HOSTILE, 0.9f, 0.68f);
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
                        getX(), getY() + 0.18, getZ(), 22, 0.4, 0.1, 0.4, 0.08);
                this.discard();
            } else {
                this.entityData.set(DATA_MELT_TICKS, mt + 1);
            }
            return;
        }
        super.customServerAiStep();
        if (inspectionTicks>0 && --inspectionTicks==0)
            this.entityData.set(DATA_HELD_ITEM,sanitizeCosmeticCopy(getMainHandItem()));
        if (!identityInitialized && this.tickCount <= 10) {
            identityInitialized = true;
            ServerPlayer nearestPlayer = sl.getNearestPlayer(this, 64.0) instanceof ServerPlayer sp ? sp : null;
            List<ServerPlayer> absentTeammates = ImpostorManager.findAbsentTeammates(
                    sl, this.position(), nearestPlayer != null ? nearestPlayer.getUUID() : null, 32.0);
            ServerPlayer teammate = ImpostorManager.chooseIdentity(sl,absentTeammates,position());
            if (teammate != null && sl.random.nextFloat() < 0.75f) {
                copyFullAppearanceFrom(teammate, teammate.getGameProfile().getName());
                if (ImpostorMemory.enabled()) setBehaviorMode(BehaviorMode.MIMIC_PLAYER);
            } else {
                String natMob = pickNaturalMobDisguise(sl, blockPosition());
                setMobDisguise(natMob, natMob);
            }
            ImpostorManager.convertNearbyMobsToShells(sl, this.position(), getGroupId());
        }

        // Advance smooth mutation progress toward target mask
        stepMutationAnimation();
        if (this.backStalkCooldownTicks > 0) {
            this.backStalkCooldownTicks--;
        }
        if (this.silentHealDelayTicks > 0) {
            this.silentHealDelayTicks--;
        } else if (!isExposed() && this.hurtTime == 0 && this.getHealth() < this.getMaxHealth() && this.tickCount % 20 == 0) {
            this.setHealth(Math.min(this.getMaxHealth(), this.getHealth() + 1.0f));
        }
        if (this.interactProbeDecayTicks > 0 && --this.interactProbeDecayTicks == 0) {
            this.interactProbeCount = 0;
        }
        if (this.attackProbeDecayTicks > 0 && --this.attackProbeDecayTicks == 0) {
            this.attackProbeCount = 0;
        }

        BehaviorMode mode = getBehaviorMode();

        boolean immersive = ImpostorMemory.enabled();
        if (isPlayerDisguise() && !isExposed() && mode != BehaviorMode.SELF_CONTAINING
                && retreatOnReunion(sl,immersive)) return;

        if (mode == BehaviorMode.SELF_CONTAINING && silentContainTargetPos != null) {
            this.getNavigation().moveTo(
                    silentContainTargetPos.getX() + 0.5,
                    silentContainTargetPos.getY() + 0.1,
                    silentContainTargetPos.getZ() + 0.5,
                    0.85
            );
            this.getLookControl().setLookAt(
                    silentContainTargetPos.getX() + 0.5,
                    silentContainTargetPos.getY() + 0.5,
                    silentContainTargetPos.getZ() + 0.5
            );
            if (blockPosition().distSqr(silentContainTargetPos) <= 4.5) {
                this.getNavigation().stop();
                this.setDeltaMovement(Vec3.ZERO);
            }
            return;
        }

        ServerPlayer nearest = findNearestActivePlayer(sl, 48.0);

        if (mode != BehaviorMode.SELF_CONTAINING && isViscerallyRuptured()) {
            if (this.tickCount % 4 == 0) {
                double dripY = getY() + 0.85 + sl.random.nextDouble() * 0.60;
                sl.sendParticles(BLOOD_BLOCK_PARTICLE, getX(), dripY, getZ(), 2, 0.16, 0.12, 0.16, 0.02);
                sl.sendParticles(BLOOD_MIST_PARTICLE, getX(), dripY, getZ(), 1, 0.14, 0.10, 0.14, 0.01);
            }
            if (nearest != null && nearest.distanceToSqr(this) <= 14.0 * 14.0
                    && (isExposed() || (getMutationMask() & (MUT_JAW_UNHINGE | MUT_RIBCAGE_SPLIT | MUT_PETAL_MAW)) != 0)) {
                if (this.tickCount % 28 == 0) {
                    sl.playSound(null, blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 0.55f, 0.62f);
                }
                if (this.tickCount % 56 == 0) {
                    sl.playSound(null, blockPosition(), SoundEvents.SLIME_SQUISH_SMALL, SoundSource.HOSTILE, 0.25f, 0.35f);
                }
            }
        }

        if (isExposed() || mode == BehaviorMode.EXPOSED_FROZEN) {
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
            if (nearest != null) {
                this.getLookControl().setLookAt(nearest.getX(), nearest.getEyeY(), nearest.getZ(), 180.0f, 90.0f);
            }
            return;
        }

        // Legacy mode retains live equipment mirroring.
        if (!immersive && isPlayerDisguise() && --heldSyncCooldownTicks <= 0) {
            heldSyncCooldownTicks = 40;
            UUID mimicId = getMimicProfileUuid();
            if (mimicId != null && sl.getServer() != null) {
                ServerPlayer real = sl.getServer().getPlayerList().getPlayer(mimicId);
                if (real != null) {
                    ItemStack realMain = sanitizeCosmeticCopy(real.getMainHandItem());
                    this.entityData.set(DATA_HELD_ITEM, realMain.copy());
                    this.setItemSlot(EquipmentSlot.MAINHAND, realMain);
                    this.setItemSlot(EquipmentSlot.OFFHAND, sanitizeCosmeticCopy(real.getOffhandItem()));
                    for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                        this.setItemSlot(slot, sanitizeCosmeticCopy(real.getItemBySlot(slot)));
                        this.setDropChance(slot, 0.0f);
                    }
                    this.setDropChance(EquipmentSlot.MAINHAND, 0.0f);
                    this.setDropChance(EquipmentSlot.OFFHAND, 0.0f);
                }
            }
        }

        if (lookAwayDelayTicks > 0) {
            lookAwayDelayTicks--;
            if (lookAwayDelayTicks == 0) {
                // Pretend to casually look back down at the ground after getting caught peeking
                Vec3 fwd = this.getLookAngle();
                this.getLookControl().setLookAt(getX() + fwd.x * 3.0, getY() + 0.15, getZ() + fwd.z * 3.0);
            }
        }
        if (crouchWindowTicks > 0) {
            crouchWindowTicks--;
        }
        advanceGreeting(immersive);

        if (pendingOutOfSightVanish && nearest != null) {
            if (vanishOutOfSight(sl, nearest, isDecoyLure())) {
                pendingOutOfSightVanish = false;
                if (!this.isAlive()) {
                    return;
                }
            }
        }

        int freezeTicks = getGazeFreezeTicks();
        if (freezeTicks > 0) {
            setGazeFreezeTicks(freezeTicks - 1);
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
            if (nearest != null) {
                this.getLookControl().setLookAt(nearest.getX(), nearest.getEyeY(), nearest.getZ(), 180.0f, 90.0f);
            }
            if (freezeTicks == 1) {
                this.pendingOutOfSightVanish = true;
            }
            return;
        } else if (this.targetMutationMask == MUT_NONE) {
            this.entityData.set(DATA_LOCKED_BODY_YAW, this.yBodyRot);
        }

        if (this.panicFleeTicks > 0) {
            this.panicFleeTicks--;
            if (this.panicFleeTicks % 10 == 0 && this.panicThreat != null && this.panicThreat.isAlive()) {
                Vec3 away = this.position().subtract(this.panicThreat.position());
                Vec3 flat = new Vec3(away.x, 0.0, away.z);
                if (flat.lengthSqr() > 1.0e-4) {
                    flat = flat.normalize();
                    this.getNavigation().moveTo(getX() + flat.x * 7.5, getY(), getZ() + flat.z * 7.5, 1.22);
                }
            }
            if (this.panicFleeTicks == 0) {
                this.panicThreat = null;
            }
            return;
        }

        boolean occupied = false;
        if (immersive && !isDecoyLure() && mode != BehaviorMode.FAKE_AFK_DECOY) {
            if (nearest != null && isPlayerDisguise() && !nearest.isInvisible())
                occupied = ImpostorCourier.tick(sl,this,nearest);
            if (!occupied && nearest!=null && !nearest.isInvisible())
                com.abovethememe.core.impostor.Counterfeit.anticipate(sl,this,nearest);
            if (!occupied) occupied = ImpostorRoute.tick(sl,this,nearest);
        }
        if (nearest == null) {
            return;
        }

        Vec3 look = nearest.getLookAngle().normalize();
        Vec3 toMe = this.getEyePosition().subtract(nearest.getEyePosition());
        double dist = Math.max(0.01, toMe.length());
        Vec3 dirToMe = toMe.scale(1.0 / dist);
        double viewDot = look.dot(dirToMe);
        boolean hasLos = nearest.hasLineOfSight(this);

        // Cause 5B: Fake-coordinate decoy lure (stands facing wall until player walks within 6 blocks)
        if (isDecoyLure()) {
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
            if (!decoyRevealed) {
                if (this.tickCount > 2400 && vanishOutOfSight(sl, nearest, true)) {
                    return;
                }
                // Keep facing away from player
                Vec3 awayTarget = position().add(dirToMe.x * 4.0, getEyeHeight(), dirToMe.z * 4.0);
                this.getLookControl().setLookAt(awayTarget.x, awayTarget.y, awayTarget.z, 60.0f, 20.0f);
                this.entityData.set(DATA_LOCKED_BODY_YAW, this.yBodyRot);
                if (dist <= 6.0) {
                    this.decoyRevealed = true;
                    this.decoyRevealRemainTicks = 28;
                    triggerCausalMutation(MUT_ELONGATED_NECK | MUT_JAW_UNHINGE, 28, false);
                    this.entityData.set(DATA_NECK_TILT_DEG, 170.0f);
                    sl.playSound(null, blockPosition(), SoundEvents.BONE_BLOCK_STEP, SoundSource.HOSTILE, 0.55f, 0.48f);
                }
            } else {
                this.getLookControl().setLookAt(nearest.getX(), nearest.getEyeY(), nearest.getZ(), 12.0f, 18.0f);
                if (--decoyRevealRemainTicks <= 0) {
                    this.pendingOutOfSightVanish = true;
                }
            }
            return;
        }

        // Multiplayer-safe gaze & facing checks across ALL active players within 28 blocks
        boolean anyLookingAt = false;
        ServerPlayer staringPlayer = null;
        double bestStareDist = Double.MAX_VALUE;
        for (ServerPlayer viewer : sl.players()) {
            if (!viewer.isAlive() || viewer.isSpectator()) {
                continue;
            }
            Vec3 vToMe = this.getEyePosition().subtract(viewer.getEyePosition());
            double vd = vToMe.length();
            if (vd > 28.0 || vd < 0.01) {
                continue;
            }
            double vDot = viewer.getLookAngle().normalize().dot(vToMe.scale(1.0 / vd));
            boolean vLos = viewer.hasLineOfSight(this);
            if (vDot > 0.22 && vLos) {
                anyLookingAt = true;
            }
            if (vd > 1.5 && vd < 16.0 && vDot > 0.985 && vLos && vd < bestStareDist) {
                bestStareDist = vd;
                staringPlayer = viewer;
            }
        }

        // Cause 3A: Dark-cave distant pinhole eyes (block <= 2 && sky <= 2 at 9..26 blocks) -> eerie blinking pupils; snaps back in light or close gaze!
        BlockPos curPos = blockPosition();
        int blockLight = sl.getBrightness(LightLayer.BLOCK, curPos);
        int skyLight = sl.getBrightness(LightLayer.SKY, curPos);
        boolean pitchDarkInterior = (blockLight <= 2 && skyLight <= 2) && (curPos.getY() < 52 || blockLight <= 1);
        boolean tooCloseOrLit = blockLight >= 4 || skyLight >= 4 || dist < 7.5
                || (staringPlayer != null && bestStareDist < 10.0);
        if (pitchDarkInterior && !isExposed() && !tooCloseOrLit && dist >= 9.0 && dist <= 26.0) {
            darkLurkTicks++;
            if (darkLurkTicks >= 20 && this.targetMutationMask == MUT_NONE) {
                int darkMask = MUT_DARK_EYES;
                this.targetMutationMask = darkMask;
                this.mutationRemainTicks = 30;
                this.darkLurkActive = true;
                this.fastRetracting = true;
                this.silentMutationActive = true;
                this.entityData.set(DATA_SILENT_MUTATION, true);
                this.entityData.set(DATA_MUTATION_MASK, darkMask);
            } else if (this.darkLurkActive && this.targetMutationMask == MUT_DARK_EYES) {
                this.mutationRemainTicks = Math.max(this.mutationRemainTicks, 24);
            }
        } else {
            darkLurkTicks = Math.max(0, darkLurkTicks - 2);
            if (this.darkLurkActive && (tooCloseOrLit || isExposed())) {
                snapBackMutationImmediately();
            }
        }

        // Cause 1B: Direct sustained stare (5.5s subtle 5.5-deg tilt -> 11s brief 6-tick silent eye flicker & walk-away relocation)
        boolean staredAt = staringPlayer != null;
        if (staredAt) {
            gazeWatchTicks++;
            if (gazeWatchTicks >= 110 && gazeWatchTicks < 220 && this.targetMutationMask == MUT_NONE) {
                this.getNavigation().stop();
                this.entityData.set(DATA_LOCKED_BODY_YAW, this.yBodyRot);
                this.getLookControl().setLookAt(staringPlayer.getX(), staringPlayer.getEyeY(), staringPlayer.getZ(), 35.0f, 30.0f);
                if (Math.abs(getNeckTiltDeg()) < 1.0f) {
                    setSubtleHeadTilt(sl.random.nextBoolean() ? 5.5f : -5.5f);
                }
            } else if (gazeWatchTicks >= 220) {
                gazeWatchTicks = 0;
                this.backTurnedTicks = 0;
                setGazeFreezeTicks(10);
                triggerCausalMutation(MUT_MULTI_EYES, 6, true, true);
                this.entityData.set(DATA_NECK_TILT_DEG, sl.random.nextBoolean() ? 10.0f : -10.0f);
                this.pendingOutOfSightVanish = true;
                return;
            }
        } else {
            gazeWatchTicks = Math.max(0, gazeWatchTicks - 2);
            if (this.soulTwitchTicks > 0) {
                this.soulTwitchTicks--;
            }
            if (this.targetMutationMask == MUT_NONE && getGazeFreezeTicks() == 0
                    && Math.abs(getNeckTiltDeg()) > 0.5f && gazeWatchTicks == 0 && this.soulTwitchTicks == 0) {
                this.entityData.set(DATA_NECK_TILT_DEG, 0.0f);
            }
        }

        // Cause 1A: Back-turned stealth stalk (>= 6.0s when NO player is looking, gated by cooldown & cover/distance -> instant snap-back when caught!)
        boolean stalkLightOk = !sl.isDay() || skyLight <= 6 || dist >= 12.0;
        boolean playerFacingAway = !anyLookingAt && dist >= 7.0 && dist <= 22.0 && viewDot < -0.25 && stalkLightOk;
        boolean playerCaughtIt = anyLookingAt;
        if (playerFacingAway) {
            backTurnedTicks++;
            if (backTurnedTicks >= 120 && this.backStalkCooldownTicks <= 0 && !this.darkLurkActive && this.targetMutationMask == MUT_NONE) {
                int peekBit = isQuadrupedAnimalDisguise()
                        ? MUT_ANIMAL_BIPEDAL
                        : (isVillagerDisguise() ? MUT_HYPER_ARMS : MUT_ELONGATED_NECK);
                this.targetMutationMask = peekBit;
                this.mutationRemainTicks = 36;
                this.fastRetracting = true;
                this.silentMutationActive = true;
                this.backStalkCooldownTicks = 700 + sl.random.nextInt(500);
                this.entityData.set(DATA_SILENT_MUTATION, true);
                this.entityData.set(DATA_MUTATION_MASK, peekBit);
                this.entityData.set(DATA_LOCKED_BODY_YAW, this.yBodyRot);
                this.getLookControl().setLookAt(nearest.getX(), nearest.getEyeY(), nearest.getZ(), 45.0f, 30.0f);
            } else if (backTurnedTicks >= 120 && (this.targetMutationMask & (MUT_ANIMAL_BIPEDAL | MUT_HYPER_ARMS | MUT_ELONGATED_NECK)) != 0) {
                this.mutationRemainTicks = Math.max(this.mutationRemainTicks, 15);
                if (dist > 6.5) {
                    this.getNavigation().moveTo(nearest, 0.52);
                } else {
                    this.getNavigation().stop();
                }
                this.getLookControl().setLookAt(nearest.getX(), nearest.getEyeY(), nearest.getZ(), 45.0f, 30.0f);
            }
        } else {
            backTurnedTicks = 0;
            if (playerCaughtIt && this.silentMutationActive
                    && (this.targetMutationMask & (MUT_ANIMAL_BIPEDAL | MUT_HYPER_ARMS | MUT_ELONGATED_NECK)) != 0) {
                boolean wasAnimal = (this.targetMutationMask & MUT_ANIMAL_BIPEDAL) != 0;
                snapBackMutationImmediately();
                this.lookAwayDelayTicks = 8;
                if (wasAnimal && isQuadrupedAnimalDisguise()) {
                    sl.playSound(null, blockPosition(), SoundEvents.SHEEP_AMBIENT, SoundSource.NEUTRAL, 0.55f, 0.98f);
                }
            }
        }

        // Require a deliberate, mutual greeting. Crouching at a cliff is not a greeting.
        if (immersive && isPlayerDisguise()) {
            observeGreeting(nearest);
        } else {
            boolean shiftNow = nearest.isShiftKeyDown();
            if (isPlayerDisguise() && dist < 16.0 && shiftNow && (!prevNearestShift || !nearest.getUUID().equals(prevShiftPlayerUuid))) {
                recordCrouchGreetingFrom(nearest);
            }
            prevNearestShift = shiftNow;
            prevShiftPlayerUuid = nearest.getUUID();
        }

        // Blind-spot Shell-Swap: silently swap position & disguise with an unseen unexposed Shell nearby
        if (!isPlayerDisguise() && !anyLookingAt && this.targetMutationMask == MUT_NONE
                && dist >= 8.0 && dist <= 24.0 && --shellSwapCooldownTicks <= 0) {
            shellSwapCooldownTicks = 900 + sl.random.nextInt(400);
            tryBlindSpotShellSwap(sl);
        }

        // Blind-spot cave torch snuffing (deep cave behind player, respecting mobGriefing)
        if (!anyLookingAt && curPos.getY() < 40 && dist >= 10.0 && dist <= 28.0 && --torchPrankCooldownTicks <= 0) {
            torchPrankCooldownTicks = 600 + sl.random.nextInt(400);
            if (EventHooks.canEntityGrief(sl, this)) {
                for (BlockPos bp : BlockPos.betweenClosed(curPos.offset(-2, 0, -2), curPos.offset(2, 2, 2))) {
                    if (!sl.isLoaded(bp)) {
                        continue;
                    }
                    BlockState bs = sl.getBlockState(bp);
                    if (bs.is(Blocks.TORCH) || bs.is(Blocks.WALL_TORCH)) {
                        sl.destroyBlock(bp, true);
                        break;
                    }
                }
            }
        }

        // Nighttime door/window double knock while victim is indoors (humanoid/villager disguises only)
        if (pendingSecondKnockTicks > 0) {
            if (anyLookingAt) {
                pendingSecondKnockTicks = 0;
                pendingKnockPos = null;
                Vec3 strafe = new Vec3(-dirToMe.z, 0.0, dirToMe.x).scale(sl.random.nextBoolean() ? 5.0 : -5.0);
                this.getNavigation().moveTo(getX() + strafe.x, getY(), getZ() + strafe.z, 0.92);
            } else if (--pendingSecondKnockTicks == 0 && pendingKnockPos != null) {
                if (sl.isLoaded(pendingKnockPos)) {
                    BlockState kbs = sl.getBlockState(pendingKnockPos);
                    SoundEvent knockSnd = (kbs.is(Blocks.GLASS) || kbs.is(Blocks.GLASS_PANE))
                            ? SoundEvents.GLASS_HIT : SoundEvents.WOOD_HIT;
                    sl.playSound(null, pendingKnockPos, knockSnd, SoundSource.BLOCKS, 0.55f, 0.88f);
                }
                pendingKnockPos = null;
            }
        } else if (!isQuadrupedAnimalDisguise() && sl.isNight() && !anyLookingAt && dist >= 5.0 && dist <= 14.0
                && sl.getBrightness(LightLayer.SKY, nearest.blockPosition()) <= 4 && --knockCooldownTicks <= 0) {
            knockCooldownTicks = 500 + sl.random.nextInt(400);
            BlockPos doorOrGlass = findNearbyDoorOrGlass(sl, curPos);
            if (doorOrGlass != null) {
                this.getNavigation().stop();
                BlockState kbs = sl.getBlockState(doorOrGlass);
                SoundEvent knockSnd = (kbs.is(Blocks.GLASS) || kbs.is(Blocks.GLASS_PANE))
                        ? SoundEvents.GLASS_HIT : SoundEvents.WOOD_HIT;
                sl.playSound(null, doorOrGlass, knockSnd, SoundSource.BLOCKS, 0.55f, 0.88f);
                this.pendingKnockPos = doorOrGlass;
                this.pendingSecondKnockTicks = 6;
            }
        }

        // 90% natural behaviors per disguise & mode
        if (occupied) {
            // A delivery or a remembered turn owns movement. Keep gaze and assimilation ticking.
        } else if (immersive && isPlayerDisguise() && (suspicionTicks > 0 || giveWayTo(nearest,dist))) {
            if (suspicionTicks > 0) {
                suspicionTicks--;
                this.getNavigation().stop();
                var speaker = accuser == null ? nearest : sl.getPlayerByUUID(accuser);
                if (speaker != null) getLookControl().setLookAt(speaker,35,26);
            }
        } else if (mode == BehaviorMode.FAKE_AFK_DECOY) {
            this.getNavigation().stop();
            if (dist < 4.5) {
                this.getLookControl().setLookAt(nearest.getX(), nearest.getEyeY(), nearest.getZ(), 120.0f, 60.0f);
            }
        } else if (mode == BehaviorMode.STALK_PEEK && isPlayerDisguise()) {
            if (staredAt && dist > 8.0) {
                peekSpotTicks++;
                if (peekSpotTicks >= 35) {
                    peekSpotTicks = 0;
                    Vec3 strafe = new Vec3(-dirToMe.z, 0.0, dirToMe.x).scale(sl.random.nextBoolean() ? 6.0 : -6.0);
                    this.getNavigation().moveTo(getX() + strafe.x, getY(), getZ() + strafe.z, 0.95);
                    this.pendingOutOfSightVanish = true;
                }
            } else {
                peekSpotTicks = 0;
            }
            if (dist > 34.0) {
                this.getNavigation().moveTo(nearest, 0.85);
            } else if (dist < 14.0) {
                Vec3 away = position().subtract(nearest.position()).normalize();
                this.getNavigation().moveTo(getX() + away.x * 10.0, getY(), getZ() + away.z * 10.0, 0.95);
            } else {
                this.getNavigation().stop();
                this.getLookControl().setLookAt(nearest.getX(), nearest.getEyeY(), nearest.getZ(), 35.0f, 30.0f);
            }
        } else if (isPlayerDisguise()) {
            // MIMIC_PLAYER: fake container rummaging (walk up first, read-only audio prank), realistic block swings & casual jumps
            if (containerPrankPos != null) {
                if (!sl.isLoaded(containerPrankPos) || dist < 4.5) {
                    containerPrankPos = null;
                    containerPrankTicks = 0;
                } else if (containerPrankTicks > 0) {
                    this.getNavigation().stop();
                    this.getLookControl().setLookAt(containerPrankPos.getX() + 0.5, containerPrankPos.getY() + 0.5, containerPrankPos.getZ() + 0.5, 45.0f, 45.0f);
                    if (--containerPrankTicks == 0) {
                        BlockState cs = sl.getBlockState(containerPrankPos);
                        if (cs.is(Blocks.BARREL)) {
                            sl.playSound(null, containerPrankPos, SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.45f, 0.96f);
                        } else if (cs.is(Blocks.CHEST) || cs.is(Blocks.TRAPPED_CHEST)) {
                            sl.playSound(null, containerPrankPos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.45f, 0.96f);
                        }
                        containerPrankPos = null;
                    }
                } else if (blockPosition().distSqr(containerPrankPos) <= 6.25) {
                    this.getNavigation().stop();
                    this.containerPrankTicks = 25;
                    BlockState cs = sl.getBlockState(containerPrankPos);
                    if (cs.is(Blocks.BARREL)) {
                        sl.playSound(null, containerPrankPos, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.45f, 0.96f);
                    } else if (cs.is(Blocks.CHEST) || cs.is(Blocks.TRAPPED_CHEST)) {
                        sl.playSound(null, containerPrankPos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.45f, 0.96f);
                    }
                } else {
                    this.getNavigation().moveTo(containerPrankPos.getX() + 0.5, containerPrankPos.getY(), containerPrankPos.getZ() + 0.5, 0.84);
                    if (this.getNavigation().isDone()) {
                        containerPrankPos = null;
                    }
                }
            } else if (dist > 5.0 && dist < 24.0 && --containerPrankCooldownTicks <= 0) {
                containerPrankCooldownTicks = 260 + sl.random.nextInt(220);
                BlockPos cPos = findNearbyContainerBlock(sl, curPos);
                if (cPos != null) {
                    this.containerPrankPos = cPos;
                    this.containerPrankTicks = 0;
                    this.getNavigation().moveTo(cPos.getX() + 0.5, cPos.getY(), cPos.getZ() + 0.5, 0.84);
                }
            } else if (--fakeWorkSwingCooldownTicks <= 0) {
                ImpostorManager.RecentPlayerActivity activity = immersive
                        ? (learnedWork == null ? null : new ImpostorManager.RecentPlayerActivity(learnedWork,0,curPos))
                        : ImpostorManager.getRecentActivity(getMimicProfileUuid(), sl.getGameTime(), 1200L);
                boolean isMiner = activity != null && activity.kind() == ImpostorManager.PlayerActivityKind.MINING;
                boolean isBuilder = activity != null && activity.kind() == ImpostorManager.PlayerActivityKind.BUILDING;
                fakeWorkSwingCooldownTicks = isMiner
                        ? (45 + sl.random.nextInt(55))
                        : (isBuilder ? (55 + sl.random.nextInt(75)) : (90 + sl.random.nextInt(120)));
                if (dist > 7.0 && dist < 28.0) {
                    BlockPos workBlock = findNearbyWorkBlock(sl, activity);
                    if (workBlock != null) {
                        this.getLookControl().setLookAt(workBlock.getX() + 0.5, workBlock.getY() + 0.5, workBlock.getZ() + 0.5, 45.0f, 45.0f);
                        this.swing(InteractionHand.MAIN_HAND);
                        SoundType st = sl.getBlockState(workBlock).getSoundType();
                        sl.playSound(null, workBlock, isBuilder ? st.getPlaceSound() : st.getHitSound(),
                                SoundSource.BLOCKS, 0.50f, st.getPitch());
                    } else if (this.onGround() && sl.random.nextFloat() < 0.35f) {
                        this.getJumpControl().jump();
                    }
                }
            }
            if (containerPrankPos == null) {
                if (dist > 14.0) {
                    this.getNavigation().moveTo(nearest, 0.84);
                } else if (dist < 6.0) {
                    this.getNavigation().stop();
                    this.getLookControl().setLookAt(nearest.getX(), nearest.getEyeY(), nearest.getZ(), 35.0f, 30.0f);
                }
            }
        } else {
            // Native mob disguise: herbivore grass grazing, night village shelter, and natural ambient calls
            String mobKind = getDisguiseKind();
            boolean herbivoreGrazing = (mobKind.contains("sheep") || mobKind.contains("cow") || mobKind.contains("pig"));
            if (herbivoreGrazing) {
                if (grazeTicks > 0) {
                    grazeTicks--;
                    this.getNavigation().stop();
                    Vec3 fwd = this.getLookAngle();
                    this.getLookControl().setLookAt(getX() + fwd.x, getY() - 0.8, getZ() + fwd.z, 35.0f, 40.0f);
                } else if (--grazeCooldownTicks <= 0) {
                    grazeCooldownTicks = 180 + sl.random.nextInt(160);
                    if (sl.getBlockState(curPos.below()).is(Blocks.GRASS_BLOCK)) {
                        grazeTicks = 25;
                    }
                }
            } else if (isVillagerDisguise() && sl.isNight() && this.tickCount % 60 == 0) {
                BlockPos shelterDoor = findNearbyDoorOnly(sl, curPos);
                if (shelterDoor != null) {
                    this.getNavigation().moveTo(shelterDoor.getX() + 0.5, shelterDoor.getY(), shelterDoor.getZ() + 0.5, 0.72);
                }
            }
            if (--ambientQuirkCooldownTicks <= 0) {
                ambientQuirkCooldownTicks = 130 + sl.random.nextInt(150);
                if (dist < 18.0) {
                    playSubtleMobAmbient(sl);
                }
            }
        }

        // Quietly open/close nearby wooden door/trapdoor (villager/player disguises only; animals never open doors)
        if (!(immersive && isPlayerDisguise()) && !isQuadrupedAnimalDisguise() && --doorTrickCooldownTicks <= 0) {
            doorTrickCooldownTicks = 420 + sl.random.nextInt(360);
            tryToggleNearbyDoor(sl);
        }

        // Non-combat cognitive assimilation only on very close lingering or deliberate direct stare
        if (ServerConfig.SPEC.isLoaded() && ServerConfig.ENABLE_IMPOSTOR_ANOMALY.get()) {
            if (--assimilationCooldownTicks <= 0) {
                assimilationCooldownTicks = 50;
                for (ServerPlayer viewer : sl.players()) {
                    if (!viewer.isAlive() || viewer.isSpectator()) {
                        continue;
                    }
                    Vec3 vToMe = this.getEyePosition().subtract(viewer.getEyePosition());
                    double vd = vToMe.length();
                    if (vd > 12.0 || vd < 0.01) {
                        continue;
                    }
                    boolean vStare = viewer.getLookAngle().normalize().dot(vToMe.scale(1.0 / vd)) > 0.98
                            && viewer.hasLineOfSight(this);
                    if (vd < 4.0 || vStare) {
                        float gain = vd < 4.0 ? 1.2f : 0.8f;
                        ImpostorManager.addAssimilation(sl, viewer, gain);
                    }
                }
            }
        }
    }

    @Nullable
    private BlockPos findNearbyWorkBlock(ServerLevel sl, @Nullable ImpostorManager.RecentPlayerActivity activity) {
        BlockPos origin = blockPosition();
        BlockPos fallback = null;
        for (BlockPos bp : BlockPos.betweenClosed(origin.offset(-2, -1, -2), origin.offset(2, 2, 2))) {
            if (!sl.isLoaded(bp)) {
                continue;
            }
            BlockState bs = sl.getBlockState(bp);
            if (bs.isAir() || bs.liquid()) {
                continue;
            }
            if (activity != null && activity.kind() == ImpostorManager.PlayerActivityKind.MINING
                    && (bs.is(Blocks.STONE) || bs.is(Blocks.DEEPSLATE) || bs.is(net.neoforged.neoforge.common.Tags.Blocks.ORES))) {
                return bp.immutable();
            }
            if (activity != null && activity.kind() == ImpostorManager.PlayerActivityKind.FARMING
                    && (bs.getBlock() instanceof net.minecraft.world.level.block.CropBlock || bs.is(Blocks.FARMLAND))) {
                return bp.immutable();
            }
            if (fallback == null && bs.isSolidRender(sl, bp)) {
                fallback = bp.immutable();
            }
        }
        return fallback;
    }

    @Nullable
    private static BlockPos findNearbyContainerBlock(ServerLevel sl, BlockPos center) {
        for (BlockPos bp : BlockPos.betweenClosed(center.offset(-6, -2, -6), center.offset(6, 2, 6))) {
            if (!sl.isLoaded(bp)) {
                continue;
            }
            BlockState bs = sl.getBlockState(bp);
            if (bs.is(Blocks.CHEST) || bs.is(Blocks.TRAPPED_CHEST) || bs.is(Blocks.BARREL)
                    || bs.is(Blocks.FURNACE) || bs.is(Blocks.CRAFTING_TABLE)) {
                return bp.immutable();
            }
        }
        return null;
    }

    @Nullable
    private static BlockPos findNearbyDoorOrGlass(ServerLevel sl, BlockPos center) {
        for (BlockPos bp : BlockPos.betweenClosed(center.offset(-3, -1, -3), center.offset(3, 2, 3))) {
            if (!sl.isLoaded(bp)) {
                continue;
            }
            BlockState bs = sl.getBlockState(bp);
            if (bs.is(BlockTags.WOODEN_DOORS) || bs.is(Blocks.GLASS) || bs.is(Blocks.GLASS_PANE)) {
                return bp.immutable();
            }
        }
        return null;
    }

    @Nullable
    private static BlockPos findNearbyDoorOnly(ServerLevel sl, BlockPos center) {
        for (BlockPos bp : BlockPos.betweenClosed(center.offset(-10, -2, -10), center.offset(10, 3, 10))) {
            if (!sl.isLoaded(bp)) {
                continue;
            }
            if (sl.getBlockState(bp).is(BlockTags.WOODEN_DOORS)) {
                return bp.immutable();
            }
        }
        return null;
    }

    private void tryBlindSpotShellSwap(ServerLevel sl) {
        String currentKind = getDisguiseKind();
        Mob fallbackShell = null;
        for (Mob shell : sl.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(16.0))) {
            if (!shell.isAlive() || shell.isRemoved() || shell instanceof ImpostorEntity
                    || shell.isPassenger() || shell.isVehicle() || shell.isLeashed()
                    || shell.isSleeping() || shell.isBaby()) {
                continue;
            }
            var mCap = com.abovethememe.capability.mimicry.MimicryCapabilityProvider.get(shell).orElse(null);
            if (mCap == null || !mCap.isShell() || mCap.isExposed()) {
                continue;
            }
            ResourceLocation tk = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(shell.getType());
            if (tk == null) {
                continue;
            }
            boolean sameKind = tk.toString().equals(currentKind);
            if (!sameKind) {
                if (fallbackShell != null) {
                    continue;
                }
                if (!sl.noCollision(this, shell.getBoundingBox()) || !sl.noCollision(shell, this.getBoundingBox())) {
                    continue;
                }
            }
            boolean seen = false;
            for (ServerPlayer viewer : sl.players()) {
                if (!viewer.isAlive() || viewer.isSpectator() || viewer.distanceToSqr(shell) > 36.0 * 36.0) {
                    continue;
                }
                Vec3 toShell = shell.getEyePosition().subtract(viewer.getEyePosition());
                double len = toShell.length();
                if (len < 1.5 || (viewer.getLookAngle().normalize().dot(toShell.scale(1.0 / len)) > 0.35 && viewer.hasLineOfSight(shell))) {
                    seen = true;
                    break;
                }
            }
            if (seen) {
                continue;
            }
            if (sameKind) {
                performSilentShellSwap(sl, shell, tk.toString());
                return;
            }
            fallbackShell = shell;
        }
        if (fallbackShell != null) {
            ResourceLocation tk = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(fallbackShell.getType());
            if (tk != null) {
                performSilentShellSwap(sl, fallbackShell, tk.toString());
            }
        }
    }

    private void performSilentShellSwap(ServerLevel sl, Mob shell, String shellTypeKey) {
        double ox = this.getX(), oy = this.getY(), oz = this.getZ();
        float oYaw = this.getYRot();
        float oBody = this.yBodyRot;
        float oHead = this.yHeadRot;
        this.getNavigation().stop();
        shell.getNavigation().stop();
        this.teleportTo(shell.getX(), shell.getY(), shell.getZ());
        this.setYRot(shell.getYRot());
        this.yBodyRot = shell.yBodyRot;
        this.yHeadRot = shell.yHeadRot;
        shell.teleportTo(ox, oy, oz);
        shell.setYRot(oYaw);
        shell.yBodyRot = oBody;
        shell.yHeadRot = oHead;
        int variant = shell instanceof Villager v ? mapVillagerProfessionToVariant(v.getVillagerData().getProfession()) : 0;
        setMobDisguise(shellTypeKey, shellTypeKey, variant);
    }

    private void stepMutationAnimation() {
        if (isExposed()) {
            this.entityData.set(DATA_MUTATION_PROGRESS, 1.0f);
            this.silentMutationActive = false;
            this.entityData.set(DATA_SILENT_MUTATION, false);
            return;
        }
        if (this.mutationRemainTicks > 0) {
            this.mutationRemainTicks--;
            if (this.mutationRemainTicks == 0) {
                this.targetMutationMask = MUT_NONE;
                this.darkLurkActive = false;
                this.entityData.set(DATA_NECK_TILT_DEG, 0.0f);
            }
        }
        float cur = this.entityData.get(DATA_MUTATION_PROGRESS);
        if (this.targetMutationMask != MUT_NONE) {
            float next = Math.min(1.0f, cur + 0.12f);
            this.entityData.set(DATA_MUTATION_PROGRESS, next);
            this.entityData.set(DATA_MUTATION_MASK, this.targetMutationMask);
        } else if (cur > 0.0f) {
            float speed = this.fastRetracting ? 0.24f : 0.08f;
            float next = Math.max(0.0f, cur - speed);
            this.entityData.set(DATA_MUTATION_PROGRESS, next);
            if (next <= 0.0f) {
                this.entityData.set(DATA_MUTATION_MASK, MUT_NONE);
                this.fastRetracting = false;
                this.silentMutationActive = false;
                this.entityData.set(DATA_SILENT_MUTATION, false);
            }
        } else if (this.entityData.get(DATA_MUTATION_MASK) != MUT_NONE) {
            this.entityData.set(DATA_MUTATION_MASK, MUT_NONE);
            this.silentMutationActive = false;
            this.entityData.set(DATA_SILENT_MUTATION, false);
        }
    }

    private void playSubtleMobAmbient(ServerLevel sl) {
        boolean uncanny = sl.random.nextFloat() < 0.025f;
        String k = getDisguiseKind();
        if (uncanny) {
            if (isQuadrupedAnimalDisguise()) {
                SoundEvent odd = sl.random.nextBoolean() ? SoundEvents.VILLAGER_AMBIENT : SoundEvents.SHEEP_AMBIENT;
                sl.playSound(null, blockPosition(), odd, SoundSource.NEUTRAL, 0.45f, 0.78f);
            } else {
                sl.playSound(null, blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 0.65f, 0.78f);
            }
            return;
        }
        if (k.contains("sheep")) {
            sl.playSound(null, blockPosition(), SoundEvents.SHEEP_AMBIENT, SoundSource.NEUTRAL, 0.7f, 1.0f);
        } else if (k.contains("cow")) {
            sl.playSound(null, blockPosition(), SoundEvents.COW_AMBIENT, SoundSource.NEUTRAL, 0.7f, 1.0f);
        } else if (k.contains("pig")) {
            sl.playSound(null, blockPosition(), SoundEvents.PIG_AMBIENT, SoundSource.NEUTRAL, 0.7f, 1.0f);
        } else if (k.contains("wolf")) {
            sl.playSound(null, blockPosition(), SoundEvents.WOLF_AMBIENT, SoundSource.NEUTRAL, 0.7f, 1.0f);
        } else if (k.contains("cat")) {
            sl.playSound(null, blockPosition(), SoundEvents.CAT_AMBIENT, SoundSource.NEUTRAL, 0.6f, 1.0f);
        } else {
            sl.playSound(null, blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 0.7f, 1.0f);
        }
    }

    @Nullable
    private ServerPlayer findNearestActivePlayer(ServerLevel sl, double maxDist) {
        ServerPlayer nearest = null;
        double bestDistSq = maxDist * maxDist;
        for (ServerPlayer sp : sl.players()) {
            if (sp.isSpectator() || !sp.isAlive()) {
                continue;
            }
            double dSq = sp.distanceToSqr(this);
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                nearest = sp;
            }
        }
        return nearest;
    }

    private void tryToggleNearbyDoor(ServerLevel sl) {
        BlockPos origin = blockPosition();
        for (BlockPos bp : BlockPos.betweenClosed(origin.offset(-2, -1, -2), origin.offset(2, 2, 2))) {
            if (!sl.isLoaded(bp)) {
                continue;
            }
            BlockState state = sl.getBlockState(bp);
            if (state.is(BlockTags.WOODEN_DOORS) && state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand()) {
                boolean open = state.getValue(DoorBlock.OPEN);
                door.setOpen(this, sl, state, bp, !open);
                return;
            }
            if (state.is(BlockTags.WOODEN_TRAPDOORS) && state.getBlock() instanceof TrapDoorBlock && state.hasProperty(TrapDoorBlock.OPEN)) {
                boolean open = state.getValue(TrapDoorBlock.OPEN);
                sl.setBlock(bp, state.setValue(TrapDoorBlock.OPEN, !open), 3);
                sl.playSound(null, bp, open ? SoundEvents.WOODEN_TRAPDOOR_CLOSE : SoundEvents.WOODEN_TRAPDOOR_OPEN,
                        SoundSource.BLOCKS, 0.65f, 0.85f);
                return;
            }
        }
    }

    /**
     * Silent out-of-sight vanish or blind-spot relocation:
     * ZERO smoke particles and ZERO Enderman sound, active ONLY when no viewer sees it inside a 110-deg cone.
     */
    public boolean vanishOutOfSight(ServerLevel sl, @Nullable ServerPlayer anchor, boolean discardCompletely) {
        if (sl == null) {
            return false;
        }
        if (isPlayerDisguise() && ImpostorMemory.enabled()) {
            if (!ImpostorMemory.canLeaveUnseen(sl,this)) return false;
            if (discardCompletely) this.discard();
            else if (anchor != null) stepAway(anchor);
            return true;
        }
        for (ServerPlayer sp : sl.players()) {
            if (sp.isSpectator() || !sp.isAlive() || sp.distanceToSqr(this) > 42.0 * 42.0) {
                continue;
            }
            Vec3 look = sp.getLookAngle().normalize();
            Vec3 toMe = this.getEyePosition().subtract(sp.getEyePosition());
            double len = toMe.length();
            if (len < 2.2) {
                return false;
            }
            double dot = look.dot(toMe.scale(1.0 / len));
            if (dot > 0.57 && sp.hasLineOfSight(this)) {
                return false;
            }
        }
        if (discardCompletely) {
            this.discard();
            return true;
        }
        if (anchor == null) {
            return false;
        }
        Vec3 look = anchor.getLookAngle();
        Vec3 flatLook = new Vec3(look.x, 0.0, look.z);
        flatLook = flatLook.lengthSqr() < 1e-4 ? new Vec3(0.0, 0.0, 1.0) : flatLook.normalize();
        double dist = 16.0 + sl.random.nextDouble() * 8.0;
        double tx = anchor.getX() - flatLook.x * dist + (sl.random.nextDouble() - 0.5) * 6.0;
        double tz = anchor.getZ() - flatLook.z * dist + (sl.random.nextDouble() - 0.5) * 6.0;
        BlockPos probe = BlockPos.containing(tx, anchor.getY() + 2.0, tz);
        for (int dy = 0; dy >= -6; dy--) {
            BlockPos foot = probe.offset(0, dy, 0);
            if (sl.getBlockState(foot.below()).isFaceSturdy(sl, foot.below(), net.minecraft.core.Direction.UP)
                    && sl.getFluidState(foot).isEmpty()
                    && sl.getBlockState(foot).getCollisionShape(sl, foot).isEmpty()
                    && sl.getBlockState(foot.above()).getCollisionShape(sl, foot.above()).isEmpty()) {
                double destX = foot.getX() + 0.5;
                double destY = foot.getY();
                double destZ = foot.getZ() + 0.5;
                boolean visibleDest = false;
                Vec3 destEye = new Vec3(destX, destY + getEyeHeight(), destZ);
                for (ServerPlayer sp : sl.players()) {
                    if (sp.isSpectator() || !sp.isAlive() || sp.distanceToSqr(destX, destY, destZ) > 36.0 * 36.0) {
                        continue;
                    }
                    Vec3 toDest = destEye.subtract(sp.getEyePosition());
                    double len = toDest.length();
                    if (len < 2.2 || sp.getLookAngle().normalize().dot(toDest.scale(1.0 / len)) > 0.50) {
                        visibleDest = true;
                        break;
                    }
                }
                if (visibleDest) {
                    continue;
                }
                clearTemporaryMutation(true);
                this.teleportTo(destX, destY, destZ);
                return true;
            }
        }
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Mode", getBehaviorMode().name());
        if (learnedWork != null) tag.putString("WitnessedWork",learnedWork.name());
        if (learnedPulses > 0) tag.putInt("GreetingPulses",learnedPulses);
        tag.putString("DisguiseKind", getDisguiseKind());
        tag.putBoolean("IdentityInit", identityInitialized);
        tag.putString("MimicUuid", this.entityData.get(DATA_MIMIC_UUID));
        tag.putString("MimicName", getMimicName());
        tag.putString("GroupId", getGroupId());
        tag.putBoolean("Exposed", isExposed());
        tag.putFloat("NeckTiltDeg", getNeckTiltDeg());
        tag.putFloat("LockedBodyYaw", getLockedBodyYaw());
        tag.putInt("MutationMask", getMutationMask());
        tag.putInt("VillagerVariant", getVillagerVariant());
        tag.putBoolean("DecoyLure", isDecoyLure());
        if (attackProbeDecayTicks > 0 || interactProbeDecayTicks > 0 || silentHealDelayTicks > 0) {
            var probes = new CompoundTag();
            probes.putInt("Attack", attackProbeCount);
            probes.putInt("AttackTicks", attackProbeDecayTicks);
            probes.putInt("Interact", interactProbeCount);
            probes.putInt("InteractTicks", interactProbeDecayTicks);
            probes.putInt("HealDelay", silentHealDelayTicks);
            tag.put("DisguiseProbes", probes);
        }
        if (getMeltTicks() > 0) {
            tag.putInt("MeltTicks", getMeltTicks());
        }
        ItemStack held = inspectionTicks>0 ? getMainHandItem() : getSyncedHeldItem();
        if (!held.isEmpty()) {
            tag.put("MimicHeld", StackData.save(held, new CompoundTag()));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        learnedPulses = Math.max(0,Math.min(3,tag.getInt("GreetingPulses")));
        if (tag.contains("WitnessedWork")) {
            try { learnedWork = ImpostorManager.PlayerActivityKind.valueOf(tag.getString("WitnessedWork")); }
            catch (IllegalArgumentException ignored) { learnedWork = null; }
        }
        if (tag.contains("Mode")) {
            try {
                BehaviorMode parsed = BehaviorMode.valueOf(tag.getString("Mode"));
                if (parsed == BehaviorMode.SELF_CONTAINING && this.silentContainTargetPos == null) {
                    parsed = BehaviorMode.STALK_PEEK;
                }
                setBehaviorMode(parsed);
            } catch (IllegalArgumentException ignored) {
                setBehaviorMode(BehaviorMode.STALK_PEEK);
            }
        }
        if (tag.contains("DisguiseKind")) {
            this.entityData.set(DATA_DISGUISE_KIND, tag.getString("DisguiseKind"));
        }
        if (tag.contains("IdentityInit")) {
            this.identityInitialized = tag.getBoolean("IdentityInit");
        }
        if (tag.contains("MimicUuid")) {
            this.entityData.set(DATA_MIMIC_UUID, tag.getString("MimicUuid"));
        }
        if (tag.contains("MimicName")) {
            this.entityData.set(DATA_MIMIC_NAME, tag.getString("MimicName"));
        }
        if (tag.contains("GroupId")) {
            this.entityData.set(DATA_GROUP_ID, tag.getString("GroupId"));
        }
        this.entityData.set(DATA_EXPOSED, tag.getBoolean("Exposed"));
        if (tag.contains("NeckTiltDeg")) {
            this.entityData.set(DATA_NECK_TILT_DEG, tag.getFloat("NeckTiltDeg"));
        }
        if (tag.contains("LockedBodyYaw")) {
            this.entityData.set(DATA_LOCKED_BODY_YAW, tag.getFloat("LockedBodyYaw"));
        }
        this.silentMutationActive = false;
        this.entityData.set(DATA_SILENT_MUTATION, false);
        if (tag.contains("MutationMask") && isExposed()) {
            int m = tag.getInt("MutationMask");
            this.targetMutationMask = m;
            this.entityData.set(DATA_MUTATION_MASK, m);
            this.entityData.set(DATA_MUTATION_PROGRESS, 1.0f);
        } else {
            this.targetMutationMask = MUT_NONE;
            this.entityData.set(DATA_MUTATION_MASK, MUT_NONE);
            this.entityData.set(DATA_MUTATION_PROGRESS, 0.0f);
        }
        if (tag.contains("VillagerVariant")) {
            setVillagerVariant(tag.getInt("VillagerVariant"));
        }
        var probes = tag.getCompound("DisguiseProbes");
        attackProbeCount = Mth.clamp(probes.getInt("Attack"), 0, 4);
        attackProbeDecayTicks = Mth.clamp(probes.getInt("AttackTicks"), 0, PROBE_WINDOW);
        interactProbeCount = Mth.clamp(probes.getInt("Interact"), 0, 4);
        interactProbeDecayTicks = Mth.clamp(probes.getInt("InteractTicks"), 0, PROBE_WINDOW);
        silentHealDelayTicks = Mth.clamp(probes.getInt("HealDelay"), 0, 100);
        syncDisguiseHealth(getDisguiseKind(), isExposed(),
                tag.contains("Health", Tag.TAG_ANY_NUMERIC) ? tag.getFloat("Health") : Float.NaN);
        this.refreshDimensions();
        if (tag.contains("DecoyLure")) {
            this.entityData.set(DATA_DECOY_LURE, tag.getBoolean("DecoyLure"));
        }
        if (tag.contains("MimicHeld")) {
            ItemStack st = sanitizeCosmeticCopy(StackData.load(tag.getCompound("MimicHeld")));
            this.entityData.set(DATA_HELD_ITEM, st.copy());
            this.setItemSlot(EquipmentSlot.MAINHAND, st);
            this.setDropChance(EquipmentSlot.MAINHAND, 0.0f);
        }
        if (isExposed()) {
            this.setCustomName(Component.literal(isPlayerDisguise() ? ("[已证伪] " + getMimicName()) : "[已证伪]"));
            this.setCustomNameVisible(true);
            int fullMask = computeFullExposureMutationMask();
            this.targetMutationMask = fullMask;
            this.entityData.set(DATA_MUTATION_MASK, fullMask);
            this.entityData.set(DATA_MUTATION_PROGRESS, 1.0f);
            if (Math.abs(getNeckTiltDeg()) < 1.0f) {
                this.entityData.set(DATA_NECK_TILT_DEG, isVillagerDisguise() ? 82.0f : 28.0f);
            }
            if (!tag.contains("LockedBodyYaw")) {
                this.entityData.set(DATA_LOCKED_BODY_YAW, this.yBodyRot);
            }
        } else if (isPlayerDisguise()) {
            this.setCustomName(Component.literal(getMimicName()));
            this.setCustomNameVisible(true);
        } else {
            this.setCustomName(null);
            this.setCustomNameVisible(false);
        }
        this.pendingOutOfSightVanish = false;
        if (tag.getInt("MeltTicks") > 0) {
            this.entityData.set(DATA_MELT_TICKS, 20);
        }
    }
}
