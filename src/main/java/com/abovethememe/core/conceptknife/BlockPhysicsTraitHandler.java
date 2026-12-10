package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * Authentic physical execution for Block Physics Traits #1-#5:
 * #1 Gravity (Falling Sand/Anvil sever & graft)
 * #2 Elastic Bounce (Slime Block sever/graft + Entity Pinball)
 * #3 Slippery & Sticky (Ice friction + Honey/Cobweb adhesion)
 * #4 Transparency / Opacity (X-ray stone & opaque glass)
 * #5 Explosives (Dud TNT/Bed/Anchor + Exploding Blocks/EndCrystals/Mobs)
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class BlockPhysicsTraitHandler {

    public static final String TAG_SEVERED_EXPLOSIVE = "abovethememe:severed_explosive";
    public static final String TAG_GRAFTED_GRAVITY = "abovethememe:grafted_gravity";
    public static final String TAG_GRAFTED_GRAVITY_KIND = "abovethememe:grafted_gravity_kind";
    private static final String TAG_GRAV_GRAFT_MASK = "abovethememe:grav_graft_mask";
    private static final String TAG_GRAV_SEVER_MASK = "abovethememe:grav_sever_mask";
    private static final String TAG_GRAV_HARDNESS = "abovethememe:grav_hardness";
    private static final String TAG_GRAV_LIGHT = "abovethememe:grav_light";
    private static final String TAG_GRAV_CROP_ID = "abovethememe:grav_crop_id";
    private static final String TAG_GRAV_FLOW_LVL = "abovethememe:grav_flow_lvl";
    private static final String TAG_GRAV_SOUND_TRAP = "abovethememe:grav_sound_trap";
    private static final String TAG_BIO_INVIS_APPLIED = "abovethememe:bio_invis_applied";
    public static final String TAG_PINBALL_BOUNCES = "abovethememe:pinball_bounces";
    public static final String TAG_EXPLOSIVE_CD = "abovethememe:explosive_cd";

    private BlockPhysicsTraitHandler() {
    }

    public static float getEffectiveBlockFriction(BlockState state, BlockGetter level, BlockPos pos,
                                                  @Nullable Entity entity, float original) {
        if (BlockMechanicManager.hasGraftFlag(level, pos, BlockMechanicManager.GRAFT_SLIPPERY)) {
            if (state.is(Blocks.BLUE_ICE)) {
                return 0.989f;
            }
            BlockMechanicManager.GraftEntry ge = BlockMechanicManager.getGraft(level, pos);
            if (ge != null && ge.cropBlockId().toLowerCase(java.util.Locale.ROOT).contains("blue_ice")) {
                return 0.989f;
            }
            return 0.98f;
        }
        if (entity instanceof LivingEntity living && EntityBlockMiningHandler.hasBlockSpecial(living, "ice")) {
            ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
            String iceSrc = cap != null ? cap.getBorrowedBlockSpecialSourceId("ice").toLowerCase(java.util.Locale.ROOT) : "";
            return iceSrc.contains("blue_ice") ? 0.989f : 0.98f;
        }
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_SLIPPERY)) {
            return 0.6f;
        }
        return original;
    }

    public static boolean canAcceptGravityGraft(ServerLevel sl, BlockPos pos, BlockState state) {
        if (state.isAir() || pos.getY() < sl.getMinBuildHeight()) {
            return false;
        }
        if (state.getDestroySpeed(sl, pos) < 0.0f || state.hasBlockEntity() || sl.getBlockEntity(pos) != null) {
            return false;
        }
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                || state.hasProperty(BlockStateProperties.BED_PART)
                || state.getBlock() instanceof PistonHeadBlock) {
            return false;
        }
        if (BlockMechanicManager.hasFlag(sl, pos, BlockMechanicManager.BLOCK_FLOW_CLONE)
                || BlockMechanicManager.hasGraftFlag(sl, pos, BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA)) {
            return false;
        }
        PushReaction push = state.getPistonPushReaction();
        return push != PushReaction.BLOCK && push != PushReaction.DESTROY;
    }

    public static boolean tryTriggerGraftedGravityAt(ServerLevel sl, BlockPos pos) {
        if (!sl.isLoaded(pos)) {
            return false;
        }
        BlockMechanicManager.GraftEntry ge = BlockMechanicManager.getGraft(sl, pos);
        if (ge == null || (ge.graftMask() & BlockMechanicManager.GRAFT_GRAVITY) == 0) {
            return false;
        }
        BlockState state = sl.getBlockState(pos);
        if (!canAcceptGravityGraft(sl, pos, state)) {
            return false;
        }
        if (!FallingBlock.isFree(sl.getBlockState(pos.below()))) {
            return false;
        }
        String gravKind = BlockMechanicManager.getBlockGravityKind(sl, pos);
        int savedSeverMask = BlockMechanicManager.getMask(sl, pos);
        int savedGraftMask = ge.graftMask();
        float savedHardness = ge.hardness();
        int savedLight = ge.light();
        String savedCrop = ge.cropBlockId();
        int savedFlow = ge.flowLevel();
        String savedSoundTrap = BlockMechanicManager.getBlockSoundTrap(sl, pos);

        boolean hadPortal = (savedGraftMask & BlockMechanicManager.GRAFT_PORTAL_LINK) != 0;
        savedGraftMask &= ~BlockMechanicManager.GRAFT_PORTAL_LINK;
        savedSeverMask &= ~BlockMechanicManager.BLOCK_PORTAL;

        BlockMechanicManager.clearBlockMask(sl, pos);
        if (hadPortal) {
            WorldConceptSavedData.onBlockRemovedOrCleared(sl, pos);
        }

        FallingBlockEntity falling = FallingBlockEntity.fall(sl, pos, state);
        if (state.getBlock().asItem() == Items.AIR || (savedSeverMask & BlockMechanicManager.BLOCK_FLOW_CLONE) != 0) {
            falling.dropItem = false;
        }
        if ("anvil".equals(gravKind)) {
            falling.setHurtsEntities(2.0f, 40);
        } else {
            falling.setHurtsEntities(0.8f, 16);
        }
        CompoundTag pd = falling.getPersistentData();
        pd.putBoolean(TAG_GRAFTED_GRAVITY, true);
        pd.putString(TAG_GRAFTED_GRAVITY_KIND, gravKind == null ? "" : gravKind);
        pd.putInt(TAG_GRAV_GRAFT_MASK, savedGraftMask);
        pd.putInt(TAG_GRAV_SEVER_MASK, savedSeverMask);
        pd.putFloat(TAG_GRAV_HARDNESS, savedHardness);
        pd.putInt(TAG_GRAV_LIGHT, savedLight);
        pd.putString(TAG_GRAV_CROP_ID, savedCrop == null ? "" : savedCrop);
        pd.putInt(TAG_GRAV_FLOW_LVL, savedFlow);
        pd.putString(TAG_GRAV_SOUND_TRAP, savedSoundTrap == null ? "" : savedSoundTrap);
        return true;
    }

    public static void onGraftedFallingBlockPlaced(ServerLevel sl, FallingBlockEntity fb, BlockPos landPos) {
        CompoundTag pd = fb.getPersistentData();
        int graftMask = pd.getInt(TAG_GRAV_GRAFT_MASK) & ~BlockMechanicManager.GRAFT_PORTAL_LINK;
        int severMask = pd.getInt(TAG_GRAV_SEVER_MASK) & ~BlockMechanicManager.BLOCK_PORTAL;
        if (graftMask == 0) {
            graftMask = BlockMechanicManager.GRAFT_GRAVITY;
        }
        String kind = pd.getString(TAG_GRAFTED_GRAVITY_KIND);
        float hardness = pd.contains(TAG_GRAV_HARDNESS) ? pd.getFloat(TAG_GRAV_HARDNESS) : 1.5f;
        int light = pd.getInt(TAG_GRAV_LIGHT);
        String cropId = pd.getString(TAG_GRAV_CROP_ID);
        int flowLvl = pd.getInt(TAG_GRAV_FLOW_LVL);
        String soundTrap = pd.getString(TAG_GRAV_SOUND_TRAP);

        BlockMechanicManager.clearBlockMask(sl, landPos);
        if (kind != null && !kind.isEmpty()) {
            BlockMechanicManager.setBlockGravityKind(sl, landPos, kind);
        }
        if (soundTrap != null && !soundTrap.isEmpty()) {
            BlockMechanicManager.setBlockSoundTrap(sl, landPos, soundTrap);
        }
        BlockMechanicManager.setBlockMaskAndGraft(sl, landPos, severMask, graftMask, hardness, light, cropId, flowLvl > 0 ? flowLvl : -1);
    }

    @SubscribeEvent
    public static void onServerLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel sl)) {
            return;
        }
        long gameTime = sl.getGameTime();
        if (gameTime % 4L == 0L
                && BlockMechanicManager.hasAnyGraftInLevel(sl, BlockMechanicManager.GRAFT_GRAVITY | BlockMechanicManager.GRAFT_EXPLOSIVE)) {
            Map<Long, BlockMechanicManager.GraftEntry> grafts = BlockMechanicManager.getServerGraftsView(sl);
            if (!grafts.isEmpty()) {
                for (Map.Entry<Long, BlockMechanicManager.GraftEntry> e : grafts.entrySet()) {
                    BlockMechanicManager.GraftEntry ge = e.getValue();
                    if (ge == null) {
                        continue;
                    }
                    int gm = ge.graftMask();
                    if ((gm & (BlockMechanicManager.GRAFT_GRAVITY | BlockMechanicManager.GRAFT_EXPLOSIVE)) == 0) {
                        continue;
                    }
                    BlockPos pos = BlockPos.of(e.getKey());
                    if (!sl.isLoaded(pos) || sl.getBlockState(pos).isAir()) {
                        continue;
                    }
                    if ((gm & BlockMechanicManager.GRAFT_GRAVITY) != 0) {
                        if (tryTriggerGraftedGravityAt(sl, pos)) {
                            continue;
                        }
                    }
                    if ((gm & BlockMechanicManager.GRAFT_EXPLOSIVE) != 0 && sl.hasNeighborSignal(pos)) {
                        detonateGraftedBlock(sl, pos);
                    }
                }
            }
        }
    }

    public static boolean handleCustomEntityBounceAfterFallOn(BlockGetter level, @Nullable Entity entity) {
        if (level == null || entity == null || entity.isSuppressingBounce()) {
            return false;
        }
        if (entity instanceof Player p && p.getAbilities().flying) {
            return false;
        }
        BlockPos below = entity.getOnPosLegacy();
        BlockPos sup = entity.getOnPos();
        BlockPos feetBelow = entity.blockPosition().below();
        boolean hasBlockBounce = BlockMechanicManager.hasGraftFlag(level, below, BlockMechanicManager.GRAFT_BOUNCE)
                || BlockMechanicManager.hasGraftFlag(level, sup, BlockMechanicManager.GRAFT_BOUNCE)
                || BlockMechanicManager.hasGraftFlag(level, feetBelow, BlockMechanicManager.GRAFT_BOUNCE);
        boolean hasEntityBounce = entity instanceof LivingEntity living
                && (NativeMobMechanicEngine.hasBioPassiveOrGrafted(living, NativeMobMechanicEngine.BIO_SLIME_BOUNCE)
                || EntityBlockMiningHandler.hasBlockSpecial(living, "slime"));
        if (!hasBlockBounce && !hasEntityBounce) {
            return false;
        }
        Vec3 vel = entity.getDeltaMovement();
        if (vel.y > 0.10D) {
            entity.fallDistance = 0.0F;
            return true;
        }
        if (vel.y >= -0.16D) {
            return false;
        }
        double factor = entity instanceof LivingEntity ? 0.92D : 0.80D;
        double bounceY = Mth.clamp(-vel.y * factor, 0.45D, 1.60D);
        entity.setDeltaMovement(vel.x, bounceY, vel.z);
        entity.fallDistance = 0.0F;
        if (level instanceof Level lvl) {
            if (lvl.isClientSide) {
                lvl.playLocalSound(entity.getX(), entity.getY(), entity.getZ(),
                        SoundEvents.SLIME_BLOCK_FALL, SoundSource.BLOCKS, 0.9f, 1.15f, false);
                for (int i = 0; i < 6; i++) {
                    lvl.addParticle(ParticleTypes.ITEM_SLIME,
                            entity.getX() + (lvl.random.nextDouble() - 0.5) * 0.5,
                            entity.getY() + 0.08,
                            entity.getZ() + (lvl.random.nextDouble() - 0.5) * 0.5,
                            0.0, 0.05, 0.0);
                }
            } else if (lvl instanceof ServerLevel sl) {
                entity.hurtMarked = true;
                if (!(entity instanceof Player)) {
                    sl.sendParticles(ParticleTypes.ITEM_SLIME, entity.getX(), entity.getY() + 0.1, entity.getZ(),
                            10, 0.25, 0.08, 0.25, 0.05);
                }
                sl.playSound(entity instanceof Player p ? p : null, entity.blockPosition(),
                        SoundEvents.SLIME_BLOCK_FALL, SoundSource.BLOCKS, 0.9f, 1.15f);
            }
        }
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingFall(LivingFallEvent event) {
        LivingEntity entity = event.getEntity();
        Level level = entity.level();
        BlockPos below = entity.getOnPosLegacy();
        BlockPos sup = entity.getOnPos();
        BlockPos feetBelow = entity.blockPosition().below();
        boolean hasBlockBounce = BlockMechanicManager.hasGraftFlag(level, below, BlockMechanicManager.GRAFT_BOUNCE)
                || BlockMechanicManager.hasGraftFlag(level, sup, BlockMechanicManager.GRAFT_BOUNCE)
                || BlockMechanicManager.hasGraftFlag(level, feetBelow, BlockMechanicManager.GRAFT_BOUNCE);
        boolean hasHoneyBlock = BlockMechanicManager.hasGraftFlag(level, below, BlockMechanicManager.GRAFT_STICKY_HONEY)
                || BlockMechanicManager.hasGraftFlag(level, sup, BlockMechanicManager.GRAFT_STICKY_HONEY)
                || BlockMechanicManager.hasGraftFlag(level, feetBelow, BlockMechanicManager.GRAFT_STICKY_HONEY);
        if (hasBlockBounce) {
            if (!entity.isSuppressingBounce()) {
                event.setCanceled(true);
                float dist = Math.max(0.5f, event.getDistance());
                double bounceY = Mth.clamp(Math.sqrt(dist) * 0.28 + 0.45, 0.58, 1.55);
                Vec3 vel = entity.getDeltaMovement();
                entity.setDeltaMovement(vel.x, bounceY, vel.z);
                entity.hurtMarked = true;
                entity.setOnGround(false);
                if (level instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.ITEM_SLIME, entity.getX(), entity.getY() + 0.1, entity.getZ(), 10, 0.3, 0.1, 0.3, 0.08);
                    sl.playSound(null, entity.blockPosition(), SoundEvents.SLIME_BLOCK_FALL, SoundSource.BLOCKS, 0.9f, 1.15f);
                }
            } else {
                event.setDamageMultiplier(0.2f);
            }
            return;
        }
        if (hasHoneyBlock) {
            event.setDamageMultiplier(0.2f);
        }
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        Level level = entity.level();
        if (level == null || !entity.isAlive()) {
            return;
        }

        BlockPos feet = entity.blockPosition();
        BlockPos under = entity.getOnPosLegacy();
        BlockPos sup = entity.getOnPos();
        AABB box = entity.getBoundingBox().inflate(0.12);

        // #3 Sticky Cobweb (grafted onto solid blocks or air-like blocks)
        if (BlockMechanicManager.hasAnyGraftInLevel(level, BlockMechanicManager.GRAFT_STICKY_COBWEB)
                && (BlockMechanicManager.hasGraftFlag(level, under, BlockMechanicManager.GRAFT_STICKY_COBWEB)
                || BlockMechanicManager.hasGraftFlag(level, sup, BlockMechanicManager.GRAFT_STICKY_COBWEB)
                || BlockMechanicManager.hasGraftFlagInBox(level, box, BlockMechanicManager.GRAFT_STICKY_COBWEB))) {
            entity.makeStuckInBlock(Blocks.COBWEB.defaultBlockState(), new Vec3(0.25, 0.05, 0.25));
            entity.fallDistance = 0.0f;
        }

        // #3 Sticky Honey (wall slide & heavy horizontal slowdown)
        if (BlockMechanicManager.hasAnyGraftInLevel(level, BlockMechanicManager.GRAFT_STICKY_HONEY)
                && (BlockMechanicManager.hasGraftFlag(level, under, BlockMechanicManager.GRAFT_STICKY_HONEY)
                || BlockMechanicManager.hasGraftFlag(level, sup, BlockMechanicManager.GRAFT_STICKY_HONEY)
                || BlockMechanicManager.hasGraftFlagInBox(level, box.inflate(0.1), BlockMechanicManager.GRAFT_STICKY_HONEY))) {
            Vec3 v = entity.getDeltaMovement();
            double ny = v.y < -0.05 ? -0.05 : v.y;
            entity.setDeltaMovement(v.x * 0.55, ny, v.z * 0.55);
            if (entity.horizontalCollision && v.y < -0.05) {
                entity.fallDistance = 0.0f;
            }
            if (!level.isClientSide && level instanceof ServerLevel sl && (entity.tickCount + entity.getId()) % 6 == 0) {
                sl.sendParticles(ParticleTypes.FALLING_HONEY, entity.getX(), entity.getY() + 0.5, entity.getZ(), 2, 0.25, 0.3, 0.25, 0.01);
            }
        }

        if (level.isClientSide || !(level instanceof ServerLevel sl)) {
            return;
        }

        // #2 Pinball entity bounce (entity with borrowed slime trait bouncing off surfaces after hit)
        int pinballLeft = entity.getPersistentData().getInt(TAG_PINBALL_BOUNCES);
        if (pinballLeft > 0 && EntityBlockMiningHandler.hasBlockSpecial(entity, "slime")) {
            if (entity.onGround() && entity.getDeltaMovement().y <= 0.02) {
                Vec3 vel = entity.getDeltaMovement();
                entity.setDeltaMovement(vel.x * 0.95, 0.62 + 0.08 * pinballLeft, vel.z * 0.95);
                entity.hurtMarked = true;
                entity.fallDistance = 0.0f;
                entity.getPersistentData().putInt(TAG_PINBALL_BOUNCES, pinballLeft - 1);
                sl.sendParticles(ParticleTypes.ITEM_SLIME, entity.getX(), entity.getY() + 0.1, entity.getZ(), 8, 0.25, 0.1, 0.25, 0.08);
                sl.playSound(null, entity.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.NEUTRAL, 0.85f, 1.25f);
            } else if (entity.horizontalCollision) {
                Vec3 vel = entity.getDeltaMovement();
                double rx = -vel.x * 1.05;
                double rz = -vel.z * 1.05;
                double hSq = rx * rx + rz * rz;
                if (hSq > 1.6 * 1.6) {
                    double s = 1.6 / Math.sqrt(hSq);
                    rx *= s;
                    rz *= s;
                }
                entity.setDeltaMovement(rx, Math.max(0.35, vel.y), rz);
                entity.hurtMarked = true;
                entity.getPersistentData().putInt(TAG_PINBALL_BOUNCES, pinballLeft - 1);
                sl.playSound(null, entity.blockPosition(), SoundEvents.SLIME_JUMP, SoundSource.NEUTRAL, 0.8f, 1.3f);
            }
        }

        // #4 Transparent body ("bio:transparent_body") -> keep true invisibility & clean up on removal
        if ((entity.tickCount + entity.getId()) % 10 == 0) {
            boolean hasBioInvis = NativeMobMechanicEngine.hasBioPassiveOrGrafted(entity, "bio:transparent_body");
            if (hasBioInvis) {
                entity.getPersistentData().putBoolean(TAG_BIO_INVIS_APPLIED, true);
                entity.setInvisible(true);
            } else if (entity.getPersistentData().getBoolean(TAG_BIO_INVIS_APPLIED)) {
                entity.getPersistentData().remove(TAG_BIO_INVIS_APPLIED);
                if (!entity.hasEffect(MobEffects.INVISIBILITY)) {
                    entity.setInvisible(false);
                }
            }
        }

        // #5 Explosive step trigger on GRAFT_EXPLOSIVE blocks
        if (entity.onGround()
                && !(entity instanceof Player p && (p.isSpectator() || (p.isCreative() && p.getAbilities().flying)))) {
            if (BlockMechanicManager.hasGraftFlag(sl, under, BlockMechanicManager.GRAFT_EXPLOSIVE)) {
                detonateGraftedBlock(sl, under);
            } else if (!sup.equals(under) && BlockMechanicManager.hasGraftFlag(sl, sup, BlockMechanicManager.GRAFT_EXPLOSIVE)) {
                detonateGraftedBlock(sl, sup);
            }
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        ItemStack held = event.getEntity().getItemInHand(event.getHand());
        if (held.getItem() instanceof com.abovethememe.item.ConceptKnifeItem
                || held.getItem() instanceof com.abovethememe.item.JsonTraitPaperItem) {
            return;
        }
        BlockPos pos = event.getPos();
        if (!event.getEntity().isShiftKeyDown()) {
            if (event.getLevel().isClientSide) {
                if (BlockMechanicManager.hasGraftFlag(event.getLevel(), pos, BlockMechanicManager.GRAFT_EDIBLE)) {
                    event.setCanceled(true);
                    event.setCancellationResult(InteractionResult.SUCCESS);
                    return;
                }
            } else if (event.getLevel() instanceof ServerLevel sl && event.getEntity() instanceof ServerPlayer sp
                    && BlockMechanicManager.hasGraftFlag(sl, pos, BlockMechanicManager.GRAFT_EDIBLE)
                    && BlockMechanicManager.consumeGraftedEdibleBite(sl, sp, pos)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return;
            }
        }
        if (!(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        if (BlockMechanicManager.hasGraftFlag(sl, pos, BlockMechanicManager.GRAFT_EXPLOSIVE)) {
            detonateGraftedBlock(sl, pos);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        if (EntityBlockMiningHandler.hasBlockSpecial(victim, "slime") && !(victim instanceof Player && victim.isShiftKeyDown())) {
            Vec3 knock = event.getSource().getSourcePosition() != null
                    ? victim.position().subtract(event.getSource().getSourcePosition()).normalize().scale(0.95)
                    : new Vec3(0.45, 0.0, 0.45);
            victim.setDeltaMovement(knock.x, 0.72, knock.z);
            victim.hurtMarked = true;
            victim.getPersistentData().putInt(TAG_PINBALL_BOUNCES, 3);
        }
        if (NativeMobMechanicEngine.hasBioPassiveOrGrafted(victim, "bio:explosive_body")) {
            long now = sl.getGameTime();
            if (now >= victim.getPersistentData().getLong(TAG_EXPLOSIVE_CD)) {
                victim.getPersistentData().putLong(TAG_EXPLOSIVE_CD, now + 60L);
                if (victim instanceof Player p) {
                    sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, p.getX(), p.getY() + 0.5, p.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
                    sl.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.85f, 1.05f);
                    var blastSrc = sl.damageSources().explosion(p, p);
                    for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(4.5),
                            e -> e != p && e.isAlive())) {
                        if (target.isAlliedTo(p)) {
                            continue;
                        }
                        if (target instanceof net.minecraft.world.entity.TamableAnimal ta && ta.isTame()
                                && p.getUUID().equals(ta.getOwnerUUID())) {
                            continue;
                        }
                        if (target instanceof net.minecraft.world.entity.OwnableEntity oe
                                && p.getUUID().equals(oe.getOwnerUUID())) {
                            continue;
                        }
                        if (p instanceof ServerPlayer sp && !ConceptKnifeDispatcher.canPlayerConceptAttack(sp, target)) {
                            continue;
                        }
                        target.hurt(blastSrc, 6.0f);
                        Vec3 delta = target.position().subtract(p.position());
                        double hLen = Math.hypot(delta.x, delta.z);
                        double kx = hLen > 1.0E-4 ? (delta.x / hLen) * 0.95 : 0.0;
                        double kz = hLen > 1.0E-4 ? (delta.z / hLen) * 0.95 : 0.0;
                        target.push(kx, 0.45, kz);
                        target.hurtMarked = true;
                    }
                } else {
                    sl.explode(victim, victim.getX(), victim.getY() + 0.5, victim.getZ(), 2.8f, Level.ExplosionInteraction.MOB);
                }
            }
        }
    }

    public static void detonateGraftedBlock(ServerLevel sl, BlockPos pos) {
        if (!sl.isLoaded(pos)) {
            return;
        }
        net.minecraft.world.level.block.Block blk = sl.getBlockState(pos).getBlock();
        boolean isBedOrAnchor = blk instanceof net.minecraft.world.level.block.BedBlock
                || blk instanceof net.minecraft.world.level.block.RespawnAnchorBlock;
        BlockMechanicManager.clearSpecificGraftFlag(sl, pos, BlockMechanicManager.GRAFT_EXPLOSIVE);
        sl.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                isBedOrAnchor ? 5.0f : 4.0f, isBedOrAnchor, Level.ExplosionInteraction.TNT);
    }

    public static boolean isEntityBodyInvisible(LivingEntity living) {
        return NativeMobMechanicEngine.hasBioPassiveOrGrafted(living, "bio:transparent_body");
    }
}
