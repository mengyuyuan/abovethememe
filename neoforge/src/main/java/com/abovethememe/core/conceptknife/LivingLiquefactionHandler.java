package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.util.EntityUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.furnace.FurnaceFuelBurnTimeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.UUID;

/**
 * Physical Living Liquefaction: creatures/players grafted with fluid_flow_water / fluid_flow_lava / fluid_flow_fire
 * flatten into liquid puddles (hitbox + render), slide under 1-block gaps, flow downhill, extinguish/hydrate/cool,
 * solidify when molten lava meets water, and can be scooped into / poured out of vanilla buckets.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class LivingLiquefactionHandler {
    public static final int LIQUID_NONE = 0;
    public static final int LIQUID_WATER = 1;
    public static final int LIQUID_LAVA = 2;
    public static final int LIQUID_FIRE = 3;
    public static final int LIQUID_MODDED = 4;

    public static final float LIQUID_HITBOX_HEIGHT = 0.22f;
    public static final float LIQUID_EYE_HEIGHT = 0.16f;

    public static final String TAG_LIQUID_MOB_ID = "abovethememe:liquid_mob_id";
    public static final String TAG_LIQUID_MOB_NBT = "abovethememe:liquid_mob_nbt";
    public static final String TAG_LIQUID_MOB_FORM = "abovethememe:liquid_mob_form";
    public static final String TAG_LIQUID_MOB_NAME = "abovethememe:liquid_mob_name";

    public static final String TAG_LIQUID_PLAYER_TOKEN = "abovethememe:liquid_player_token";
    public static final String TAG_LIQUID_PLAYER_UUID = "abovethememe:liquid_player_uuid";
    public static final String TAG_LIQUID_PLAYER_NAME = "abovethememe:liquid_player_name";

    private static final int MAX_BUCKET_NBT_BYTES = 65_536;

    private static final Direction[] CARDINALS = {
            Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
    };

    private static boolean dispenserBehaviorsRegistered = false;

    private LivingLiquefactionHandler() {
    }

    public static boolean isLiquidMobBucket(ItemStack stack) {
        return !stack.isEmpty()
                && StackData.hasTag(stack)
                && (stack.is(Items.WATER_BUCKET) || stack.is(Items.LAVA_BUCKET) || FluidBody.fluid(stack)!=null)
                && StackData.getTag(stack).contains(TAG_LIQUID_MOB_ID);
    }

    public static boolean isLiquidPlayerBucket(ItemStack stack) {
        return !stack.isEmpty()
                && StackData.hasTag(stack)
                && (stack.is(Items.WATER_BUCKET) || stack.is(Items.LAVA_BUCKET) || FluidBody.fluid(stack)!=null)
                && StackData.getTag(stack).hasUUID(TAG_LIQUID_PLAYER_TOKEN);
    }

    @Nullable
    public static UUID extractLiquidPlayerToken(ItemStack stack) {
        if (!isLiquidPlayerBucket(stack)) {
            return null;
        }
        return StackData.getTag(stack).getUUID(TAG_LIQUID_PLAYER_TOKEN);
    }

    public static int getLiquidForm(@Nullable ISeveredCapability cap) {
        if (cap == null || !cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL)) {
            return LIQUID_NONE;
        }
        if (cap.hasBorrowedBlockSpecial("fluid_flow_lava")) {
            return LIQUID_LAVA;
        }
        if (cap.hasBorrowedBlockSpecial("fluid_flow_water")) {
            return LIQUID_WATER;
        }
        if (cap.hasBorrowedBlockSpecial("fluid_flow_fire")) {
            return LIQUID_FIRE;
        }
        return FluidBody.from(cap)!=null ? LIQUID_MODDED : LIQUID_NONE;
    }

    public static int getLiquidForm(@Nullable LivingEntity entity) {
        if (entity == null) {
            return LIQUID_NONE;
        }
        return SeveredCapabilityProvider.get(entity)
                .map(LivingLiquefactionHandler::getLiquidForm)
                .orElse(LIQUID_NONE);
    }

    public static boolean isActivelyLiquefied(@Nullable ISeveredCapability cap) {
        return cap != null && getLiquidForm(cap) != LIQUID_NONE && cap.getLiquidSolidifyTicks() <= 0;
    }

    public static boolean isEntitySleepingSafe(@Nullable LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        try {
            java.util.Optional<BlockPos> sleepPos = entity.getSleepingPos();
            return sleepPos != null && sleepPos.isPresent();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isActivelyLiquefied(@Nullable LivingEntity entity) {
        if (entity == null || entity.isPassenger() || entity instanceof EnderDragon) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (!isActivelyLiquefied(cap)) {
            return false;
        }
        return !isEntitySleepingSafe(entity);
    }

    public static boolean canScoopEntity(@Nullable LivingEntity target, @Nullable Player actor) {
        if (target != null && SteamPhase.active(target)) return false;
        if (target instanceof Mob mob) {
            return canScoopMob(mob, actor);
        }
        if (target instanceof Player tp) {
            if (!tp.isAlive() || tp.isDeadOrDying() || tp.isRemoved() || tp.isSpectator() || tp.isVehicle()) {
                return false;
            }
            if (actor == tp) {
                return false;
            }
            if (PlayerBlockCaptivityManager.isPlayerCaptive(tp)
                    || VoidPrisonManager.isImprisoned(tp.getUUID())
                    || PlayerBlockCaptivityManager.isCarrierOfAnyCaptive(tp.getUUID())) {
                return false;
            }
            if (actor instanceof ServerPlayer sp && !ConceptKnifeDispatcher.canConceptKnifeCut(sp, tp)) {
                return false;
            }
            ISeveredCapability cap = SeveredCapabilityProvider.get(tp).orElse(null);
            int form = getLiquidForm(cap);
            return isActivelyLiquefied(cap) && (form == LIQUID_WATER || form == LIQUID_LAVA || form == LIQUID_MODDED);
        }
        return false;
    }

    public static ItemStack tryScoopLiquefiedPlayerEssence(ServerLevel sl, ServerPlayer victim, @Nullable ServerPlayer actor) {
        return actor != null ? tryScoopLiquefiedPlayer(sl, victim, actor) : ItemStack.EMPTY;
    }

    public static ItemStack tryScoopLiquefiedPlayer(ServerLevel sl, ServerPlayer victim, ServerPlayer actor) {
        if (actor == null || !canScoopEntity(victim, actor)) {
            return ItemStack.EMPTY;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(victim).orElse(null);
        int form = getLiquidForm(cap);
        if (form != LIQUID_WATER && form != LIQUID_LAVA && form != LIQUID_MODDED) {
            return ItemStack.EMPTY;
        }
        UUID token = UUID.randomUUID();
        var nativeFluid = form==LIQUID_MODDED ? FluidBody.from(cap) : null;
        if (form==LIQUID_MODDED && nativeFluid==null) return ItemStack.EMPTY;
        ItemStack bucket = new ItemStack(nativeFluid!=null ? nativeFluid.getBucket() : form == LIQUID_LAVA ? Items.LAVA_BUCKET : Items.WATER_BUCKET);
        CompoundTag bTag = StackData.getOrCreateTag(bucket);
        bTag.putUUID(TAG_LIQUID_PLAYER_TOKEN, token);
        bTag.putUUID(TAG_LIQUID_PLAYER_UUID, victim.getUUID());
        bTag.putString(TAG_LIQUID_PLAYER_NAME, victim.getDisplayName().getString());
        bTag.putInt(TAG_LIQUID_MOB_FORM, form);
        String prefix = nativeFluid!=null ? "["+FluidBody.name(FluidBody.key(nativeFluid))+" · 液态] " : form == LIQUID_LAVA ? "[岩浆桶装液态玩家] " : "[水桶装液态玩家] ";
        StackData.setHoverName(bucket, Component.literal(prefix + victim.getDisplayName().getString())
                .withStyle(form == LIQUID_LAVA ? ChatFormatting.GOLD : ChatFormatting.AQUA));
        if (form!=LIQUID_MODDED) {
            sl.playSound(null, victim.blockPosition(),
                    form == LIQUID_LAVA ? SoundEvents.BUCKET_FILL_LAVA : SoundEvents.BUCKET_FILL,
                    SoundSource.PLAYERS, 0.95f, 1.05f);
            sl.sendParticles(form == LIQUID_LAVA ? ParticleTypes.LAVA : ParticleTypes.SPLASH,
                    victim.getX(), victim.getY() + 0.15, victim.getZ(), 14, 0.25, 0.1, 0.25, 0.05);
        }
        PlayerBlockCaptivityManager.beginBucketCaptivity(sl, victim, actor, token, form);
        return bucket;
    }

    public static boolean tryPourLiquefiedPlayer(ServerLevel sl, ItemStack bucket, Vec3 pos, @Nullable Player actor) {
        UUID token = extractLiquidPlayerToken(bucket);
        if (token == null) {
            return false;
        }
        return PlayerBlockCaptivityManager.releaseBucketedPlayer(sl, token, pos, actor);
    }

    public static boolean canScoopMob(@Nullable Mob mob, @Nullable Player actor) {
        if (mob != null && SteamPhase.active(mob)) return false;
        if (mob == null || !mob.isAlive() || mob.isDeadOrDying() || mob.isRemoved()) {
            return false;
        }
        if (mob instanceof EnderDragon || mob instanceof WitherBoss || mob.getMaxHealth() >= 200.0f) {
            return false;
        }
        if (mob.isVehicle()) {
            return false;
        }
        if (actor != null && mob instanceof OwnableEntity own && own.getOwnerUUID() != null
                && !own.getOwnerUUID().equals(actor.getUUID())) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(mob).orElse(null);
        int form = getLiquidForm(cap);
        return isActivelyLiquefied(cap) && (form == LIQUID_WATER || form == LIQUID_LAVA || form == LIQUID_MODDED);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onEntitySize(EntityEvent.Size event) {
        if (!(event.getEntity() instanceof LivingEntity living) || living.level() == null) {
            return;
        }
        if (living instanceof Player p && PlayerBlockCaptivityManager.isPlayerCaptive(p)) {
            return;
        }
        if (LiquidReactions.ice(SeveredCapabilityProvider.get(living).orElse(null))) {
            event.setNewSize(EntityDimensions.scalable(LiquidReactions.EDGE, LiquidReactions.EDGE));
            event.setNewSize(event.getNewSize().withEyeHeight(.61f));
            return;
        }
        if (!isActivelyLiquefied(living)) {
            return;
        }
        EntityDimensions orig = event.getNewSize();
        float newW = orig.width() <= 0.85f
                ? Math.min(0.88f, Math.max(0.68f, orig.width() * 1.28f))
                : Mth.clamp(orig.width() * 1.35f, 0.88f, 2.2f);
        event.setNewSize(EntityDimensions.scalable(newW, LIQUID_HITBOX_HEIGHT));
        event.setNewSize(event.getNewSize().withEyeHeight(LIQUID_EYE_HEIGHT));
    }

    @SubscribeEvent
    public static void onEntityJoinSyncDimensions(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof LivingEntity living)) return;
        if (LiquidReactions.ice(SeveredCapabilityProvider.get(living).orElse(null))
                || isActivelyLiquefied(living) && (Math.abs(living.getBbHeight() - LIQUID_HITBOX_HEIGHT) > 0.02f
                || Math.abs(living.getEyeHeight() - LIQUID_EYE_HEIGHT) > 0.02f)) {
            living.refreshDimensions();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEntityMount(net.neoforged.neoforge.event.entity.EntityMountEvent event) {
        if (!event.isCanceled() && event.getEntityMounting() instanceof LivingEntity living && living.isAlive()) {
            if (getLiquidForm(living) != LIQUID_NONE) {
                living.refreshDimensions();
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiquidFall(LivingFallEvent event) {
        LivingEntity entity = event.getEntity();
        int form = getLiquidForm(entity);
        if (form == LIQUID_NONE || !isActivelyLiquefied(entity)) {
            return;
        }
        // The liquid handler cancels the vanilla fall, including lower-priority gravity listeners.
        // Consume its kinetic energy once here before suppressing self-damage.
        if (entity.level() instanceof ServerLevel level) LiquidReactions.impact(level, entity, form, event.getDistance());
        event.setDamageMultiplier(0.0f);
        event.setCanceled(true);
        if (form!=LIQUID_MODDED && entity.level() instanceof ServerLevel sl && event.getDistance() > 2.5f) {
            SoundSource src = entity instanceof Player ? SoundSource.PLAYERS : SoundSource.NEUTRAL;
            if (form == LIQUID_WATER) {
                sl.sendParticles(ParticleTypes.SPLASH, entity.getX(), entity.getY() + 0.12, entity.getZ(),
                        18, 0.4, 0.08, 0.4, 0.12);
                sl.sendParticles(ParticleTypes.FALLING_WATER, entity.getX(), entity.getY() + 0.18, entity.getZ(),
                        12, 0.35, 0.1, 0.35, 0.04);
                sl.playSound(null, entity.blockPosition(), SoundEvents.PLAYER_SPLASH, src, 0.85f, 1.05f);
            } else {
                sl.sendParticles(ParticleTypes.LAVA, entity.getX(), entity.getY() + 0.12, entity.getZ(),
                        12, 0.35, 0.08, 0.35, 0.06);
                sl.sendParticles(ParticleTypes.FLAME, entity.getX(), entity.getY() + 0.16, entity.getZ(),
                        14, 0.35, 0.1, 0.35, 0.05);
                sl.playSound(null, entity.blockPosition(), SoundEvents.BUCKET_EMPTY_LAVA, src, 0.85f, 1.0f);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onSolidifySuffocationGuard(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (event.getSource().is(DamageTypes.HOT_FLOOR) && SteamPhase.absorbsHeat(victim)) {
            event.setAmount(0);
            event.setCanceled(true);
            return;
        }
        if (event.getSource().is(DamageTypes.IN_WALL)
                && SeveredCapabilityProvider.get(victim)
                .map(c -> c.getLiquidSolidifyTicks() > 0)
                .orElse(false)) {
            event.setAmount(0.0f);
            event.setCanceled(true);
            return;
        }
        // Physical liquid impact dampening + splash burst on melee/projectile hit
        int form = getLiquidForm(victim);
        if (form != LIQUID_NONE && isActivelyLiquefied(victim)
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            Entity src = event.getSource().getEntity();
            if (!(src instanceof Player p && ConceptKnifeDispatcher.isUsingConceptKnife(p))) {
                event.setAmount(event.getAmount() * 0.75f);
                if (form!=LIQUID_MODDED && victim.level() instanceof ServerLevel sl) {
                    sl.sendParticles(form == LIQUID_LAVA ? ParticleTypes.LAVA
                                    : (form == LIQUID_FIRE ? ParticleTypes.FLAME : ParticleTypes.SPLASH),
                            victim.getX(), victim.getY() + 0.16, victim.getZ(), 14, 0.35, 0.12, 0.35, 0.08);
                    sl.playSound(null, victim.blockPosition(),
                            form == LIQUID_WATER ? SoundEvents.PLAYER_SPLASH : SoundEvents.LAVA_POP,
                            SoundSource.NEUTRAL, 0.75f, 1.15f);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity entity = Port.living(event);
        if (!entity.isAlive()) {
            return;
        }
        if (entity instanceof Player p && PlayerBlockCaptivityManager.isPlayerCaptive(p)) {
            return;
        }
        if (entity.level().isClientSide) {
            ISeveredCapability cCap = SeveredCapabilityProvider.get(entity).orElse(null);
            if (cCap != null && getLiquidForm(cCap) != LIQUID_NONE) {
                if (entity.isControlledByLocalInstance()) SteamPhase.move(entity,cCap);
                boolean active = isActivelyLiquefied(entity);
                boolean isFlatNow = Math.abs(entity.getBbHeight() - LIQUID_HITBOX_HEIGHT) <= 0.02f;
                if (active != isFlatNow || LiquidReactions.ice(cCap)
                        && Math.abs(entity.getBbHeight() - LiquidReactions.EDGE) > .02f) {
                    entity.refreshDimensions();
                }
            }
            return;
        }
        if (!(entity.level() instanceof ServerLevel sl)) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        int form = getLiquidForm(cap);
        if (form == LIQUID_NONE || cap == null) {
            if (cap != null && cap.getSteamTicks() != 0) SteamPhase.reset(entity);
            if (cap != null && cap.getLiquidSolidifyTicks() > 0) {
                cap.setLiquidSolidifyTicks(0);
                entity.refreshDimensions();
                SeveredCapabilityProvider.syncToPersistentData(entity, cap);
                ConceptKnifeDispatcher.syncSever(entity);
            }
            return;
        }

        if (LiquidReactions.tick(sl, entity, cap, form)) return;
        int solidify = cap.getLiquidSolidifyTicks();
        if (solidify > 0) {
            if (form == LIQUID_LAVA && entity.isInWater()) {
                // Hold solidified obsidian crust silently while submerged in water (prevents 3s snap loop)
                if (solidify <= 2) {
                    cap.setLiquidSolidifyTicks(2);
                } else {
                    cap.setLiquidSolidifyTicks(solidify - 1);
                }
                if ((entity.tickCount + entity.getId()) % 20 == 0) {
                    entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2, true, false));
                    entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 40, 2, true, false));
                    sl.sendParticles(ParticleTypes.SMOKE, entity.getX(), entity.getY() + entity.getBbHeight() * 0.55,
                            entity.getZ(), 2, 0.2, 0.25, 0.2, 0.01);
                }
                return;
            }
            int nextSolidify = solidify - 1;
            if (nextSolidify <= 0) {
                // Check vertical clearance before snapping upright -> puddle is shrinking (safe!),
                // so simply clear solidify ticks and re-flatten
                cap.setLiquidSolidifyTicks(0);
                entity.refreshDimensions();
                SeveredCapabilityProvider.syncToPersistentData(entity, cap);
                ConceptKnifeDispatcher.syncSever(entity);
                sl.playSound(null, entity.blockPosition(), SoundEvents.LAVA_POP, SoundSource.NEUTRAL, 0.8f, 1.15f);
                sl.sendParticles(ParticleTypes.LAVA, entity.getX(), entity.getY() + 0.35, entity.getZ(),
                        10, 0.25, 0.2, 0.25, 0.03);
            } else {
                cap.setLiquidSolidifyTicks(nextSolidify);
                if (nextSolidify % 10 == 0) {
                    sl.sendParticles(ParticleTypes.SMOKE, entity.getX(), entity.getY() + entity.getBbHeight() * 0.55,
                            entity.getZ(), 2, 0.2, 0.25, 0.2, 0.01);
                }
            }
            return;
        }

        // Keep flat liquid hitbox synced even across chunk reloads / pose switches / tiny mobs
        if (!entity.isPassenger() && !isEntitySleepingSafe(entity) && !(entity instanceof EnderDragon)
                && (Math.abs(entity.getBbHeight() - LIQUID_HITBOX_HEIGHT) > 0.02f
                || Math.abs(entity.getEyeHeight() - LIQUID_EYE_HEIGHT) > 0.02f)) {
            entity.refreshDimensions();
        }

        // Lava liquefaction touching water -> temporarily solidify upright in Obsidian crust!
        if (form == LIQUID_LAVA && entity.isInWater()) {
            solidifyLavaEntityToObsidian(sl, entity, cap);
            return;
        }

        // Suppress kangaroo-hopping so liquefied mobs glide low across the ground instead of leaping
        if (entity instanceof Mob mob && !mob.isInWater() && !mob.isInLava() && !mob.isPassenger() && !mob.isNoAi()) {
            Vec3 vel = mob.getDeltaMovement();
            if (vel.y > 0.14) {
                mob.setDeltaMovement(vel.x, 0.0, vel.z);
                mob.hurtMarked = true;
            }
        }

        // Downhill gravity flow for liquefied mobs every 2 ticks
        int phaseTick = entity.tickCount + entity.getId();
        if (entity instanceof Mob mob && mob.onGround() && phaseTick % 2 == 0
                && !mob.isNoAi() && !mob.isPassenger() && !mob.isVehicle()
                && !mob.isLeashed() && !isEntitySleepingSafe(mob)
                && !(mob instanceof TamableAnimal t && t.isInSittingPose())) {
            tryFlowDownhill(sl, mob, form);
        }

        if (form==LIQUID_MODDED) {
            var fluid=FluidBody.from(cap);
            if (fluid!=null) FluidBody.contact(sl,entity,fluid);
            return;
        }

        // Physical liquid wading contact reactions & item interactions every 4 ticks
        if (phaseTick % 4 == 0) {
            for (LivingEntity other : sl.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(0.25),
                    o -> o != entity && o.isAlive())) {
                int otherForm = getLiquidForm(other);
                if (form == LIQUID_WATER) {
                    if (otherForm == LIQUID_LAVA && isActivelyLiquefied(other)) {
                        SeveredCapabilityProvider.get(other).ifPresent(otherCap ->
                                solidifyLavaEntityToObsidian(sl, other, otherCap));
                        Vec3 pushDir = other.position().subtract(entity.position());
                        double horizLen = Math.hypot(pushDir.x, pushDir.z);
                        if (horizLen > 0.01) {
                            other.push((pushDir.x / horizLen) * 0.25, 0.0, (pushDir.z / horizLen) * 0.25);
                            other.hurtMarked = true;
                        }
                    }
                    if (other.isOnFire()) {
                        other.clearFire();
                        sl.playSound(null, other.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL, 0.7f, 1.2f);
                    }
                    sl.sendParticles(ParticleTypes.SPLASH, other.getX(), other.getY() + 0.15, other.getZ(),
                            3, 0.22, 0.08, 0.22, 0.04);
                } else {
                    if (form == LIQUID_LAVA && otherForm == LIQUID_WATER && isActivelyLiquefied(other)) {
                        solidifyLavaEntityToObsidian(sl, entity, cap);
                        return;
                    }
                    boolean canAttack = !entity.isAlliedTo(other)
                            && (!(entity instanceof ServerPlayer sp) || ConceptKnifeDispatcher.canPlayerConceptAttack(sp, other))
                            && !(other instanceof OwnableEntity own && own.getOwnerUUID() != null && own.getOwnerUUID().equals(entity.getUUID()));
                    if (canAttack) {
                        other.igniteForSeconds(4);
                        if (phaseTick % 12 == 0) {
                            other.hurt(form == LIQUID_LAVA ? sl.damageSources().lava() : sl.damageSources().inFire(), 2.0f);
                            sl.sendParticles(form == LIQUID_LAVA ? ParticleTypes.LAVA : ParticleTypes.FLAME,
                                    other.getX(), other.getY() + 0.35, other.getZ(), 5, 0.25, 0.15, 0.25, 0.03);
                        }
                    }
                }
            }

            if (form == LIQUID_WATER) {
                double moveX = entity.getX() - entity.xo;
                double moveZ = entity.getZ() - entity.zo;
                for (ItemEntity item : sl.getEntitiesOfClass(ItemEntity.class, entity.getBoundingBox().inflate(0.55),
                        ItemEntity::isAlive)) {
                    double px = moveX * 0.65;
                    double pz = moveZ * 0.65;
                    if (px * px + pz * pz < 1e-4) {
                        Vec3 out = item.position().subtract(entity.position());
                        double len = Math.max(0.1, Math.hypot(out.x, out.z));
                        px = (out.x / len) * 0.06;
                        pz = (out.z / len) * 0.06;
                    }
                    item.setDeltaMovement(item.getDeltaMovement().add(px, 0.015, pz));
                    item.hasImpulse = true;
                }
            } else if (form == LIQUID_LAVA) {
                for (ItemEntity item : sl.getEntitiesOfClass(ItemEntity.class, entity.getBoundingBox().inflate(0.30),
                        ItemEntity::isAlive)) {
                    ItemStack st = item.getItem();
                    if (!st.isEmpty() && !item.fireImmune()
                            && !(st.getItem() instanceof JsonTraitPaperItem)
                            && !ConceptBladeAttachment.isConceptBlade(st)
                            && !isLiquidMobBucket(st)
                            && !isLiquidPlayerBucket(st)) {
                        sl.sendParticles(ParticleTypes.LAVA, item.getX(), item.getY() + 0.15, item.getZ(),
                                8, 0.15, 0.1, 0.15, 0.04);
                        sl.sendParticles(ParticleTypes.SMOKE, item.getX(), item.getY() + 0.2, item.getZ(),
                                6, 0.12, 0.1, 0.12, 0.02);
                        sl.playSound(null, item.blockPosition(), SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.65f, 1.2f);
                        item.discard();
                    }
                }
            }
        }

        // Ambient liquid surface particles, world reactions & subtle authentic fluid audio
        if (form == LIQUID_WATER) {
            entity.setAirSupply(entity.getMaxAirSupply());
            if (entity.isOnFire()) {
                entity.clearFire();
            }
            if (phaseTick % 6 == 0) {
                sl.sendParticles(ParticleTypes.FALLING_WATER, entity.getX(), entity.getY() + 0.03, entity.getZ(),
                        3, 0.55, 0.015, 0.55, 0.01);
                sl.sendParticles(ParticleTypes.SPLASH, entity.getX(), entity.getY() + 0.03, entity.getZ(),
                        3, 0.58, 0.02, 0.58, 0.02);
            }
            if (phaseTick % 32 == 0) {
                double dx = entity.getX() - entity.xo;
                double dz = entity.getZ() - entity.zo;
                if (dx * dx + dz * dz > 0.004) {
                    sl.playSound(null, entity.blockPosition(), SoundEvents.PLAYER_SWIM, SoundSource.NEUTRAL,
                            0.25f, 1.05f + sl.random.nextFloat() * 0.2f);
                }
            }
            if (phaseTick % 10 == 0) {
                applyWaterEnvironmentReactions(sl, entity);
            }
        } else if (form == LIQUID_LAVA) {
            if (phaseTick % 4 == 0) {
                sl.sendParticles(ParticleTypes.DRIPPING_LAVA, entity.getX(), entity.getY() + 0.04, entity.getZ(),
                        3, 0.54, 0.015, 0.54, 0.01);
                sl.sendParticles(ParticleTypes.LAVA, entity.getX(), entity.getY() + 0.05, entity.getZ(),
                        1, 0.48, 0.02, 0.48, 0.02);
                sl.sendParticles(ParticleTypes.FLAME, entity.getX(), entity.getY() + 0.06, entity.getZ(),
                        2, 0.50, 0.03, 0.50, 0.015);
                sl.sendParticles(ParticleTypes.SMOKE, entity.getX(), entity.getY() + 0.08, entity.getZ(),
                        1, 0.45, 0.02, 0.45, 0.01);
            }
            if (phaseTick % 36 == 0) {
                sl.playSound(null, entity.blockPosition(), SoundEvents.LAVA_POP, SoundSource.NEUTRAL,
                        0.35f, 0.9f + sl.random.nextFloat() * 0.25f);
            }
            if (phaseTick % 8 == 0) {
                applyLavaEnvironmentReactions(sl, entity);
            }
        } else if (form == LIQUID_FIRE && phaseTick % 6 == 0) {
            sl.sendParticles(ParticleTypes.FLAME, entity.getX(), entity.getY() + 0.04, entity.getZ(),
                    4, 0.52, 0.05, 0.52, 0.02);
        }
    }

    private static void solidifyLavaEntityToObsidian(ServerLevel sl, LivingEntity entity, ISeveredCapability cap) {
        cap.setLiquidSolidifyTicks(60);
        entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2, true, false));
        entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 2, true, false));
        float scale = Mth.clamp(cap.getCustomScaleFactor(), EntityConceptRulesHandler.MIN_SCALE, EntityConceptRulesHandler.MAX_SCALE);
        EntityDimensions baseDims = entity.getType().getDimensions();
        EntityDimensions standingDims = EntityDimensions.scalable(
                Mth.clamp(baseDims.width() * scale, 0.15f, 10.0f),
                Mth.clamp(baseDims.height() * scale, 0.20f, 12.0f));
        AABB standingBox = standingDims.makeBoundingBox(entity.position());
        if (sl.noCollision(entity, standingBox)) {
            entity.refreshDimensions();
        }
        SeveredCapabilityProvider.syncToPersistentData(entity, cap);
        ConceptKnifeDispatcher.syncSever(entity);
        sl.playSound(null, entity.blockPosition(), SoundEvents.LAVA_EXTINGUISH, SoundSource.NEUTRAL, 0.9f, 1.0f);
        sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, entity.getX(), entity.getY() + 0.4, entity.getZ(),
                10, 0.3, 0.2, 0.3, 0.03);
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, entity.getX(), entity.getY() + 0.3, entity.getZ(),
                8, 0.25, 0.2, 0.25, 0.02);
    }

    private static void tryFlowDownhill(ServerLevel sl, Mob mob, int form) {
        BlockPos pos = mob.blockPosition();
        Direction bestDir = null;
        int bestScore = 0;

        for (Direction dir : CARDINALS) {
            AABB stepBox = mob.getBoundingBox().move(dir.getStepX() * 0.45, 0.0, dir.getStepZ() * 0.45);
            if (!sl.noCollision(mob, stepBox)) {
                continue;
            }
            for (int step = 1; step <= 4; step++) {
                BlockPos nb = pos.relative(dir, step);
                if (!sl.getBlockState(nb).getCollisionShape(sl, nb).isEmpty()) {
                    break;
                }
                if (isHazardousDropPos(sl, nb, form)) {
                    break;
                }
                int dropDepth = 0;
                boolean safeLanding = false;
                for (int dy = 1; dy <= 16; dy++) {
                    BlockPos downPos = nb.below(dy);
                    if (downPos.getY() <= sl.getMinBuildHeight()) {
                        safeLanding = false;
                        break;
                    }
                    if (isHazardousDropPos(sl, downPos, form)) {
                        safeLanding = false;
                        break;
                    }
                    if (sl.getBlockState(downPos).getCollisionShape(sl, downPos).isEmpty()) {
                        dropDepth++;
                    } else {
                        safeLanding = true;
                        break;
                    }
                }
                if (!safeLanding) {
                    break;
                }
                if (dropDepth >= 1) {
                    int score = (6 - step) * 4 + Math.min(4, dropDepth);
                    if (score > bestScore) {
                        bestScore = score;
                        bestDir = dir;
                    }
                    break;
                }
            }
        }

        if (bestDir != null) {
            double speed = form == LIQUID_LAVA ? 0.13 : (form == LIQUID_FIRE ? 0.22 : 0.24);
            Vec3 cur = mob.getDeltaMovement();
            double vx = Mth.clamp(cur.x * 0.5 + bestDir.getStepX() * speed, -0.35, 0.35);
            double vz = Mth.clamp(cur.z * 0.5 + bestDir.getStepZ() * speed, -0.35, 0.35);
            if (Math.abs(vx - cur.x) > 0.02 || Math.abs(vz - cur.z) > 0.02) {
                mob.setDeltaMovement(vx, cur.y, vz);
                mob.hurtMarked = true;
            }
            if (form == LIQUID_WATER) {
                sl.sendParticles(ParticleTypes.SPLASH, mob.getX(), mob.getY() + 0.08, mob.getZ(),
                        2, 0.18, 0.02, 0.18, 0.02);
            } else if (form!=LIQUID_MODDED) {
                sl.sendParticles(ParticleTypes.LAVA, mob.getX(), mob.getY() + 0.08, mob.getZ(),
                        1, 0.15, 0.02, 0.15, 0.01);
            }
        }
    }

    private static boolean isHazardousDropPos(ServerLevel sl, BlockPos pos, int form) {
        FluidState fs = sl.getFluidState(pos);
        BlockState st = sl.getBlockState(pos);
        if (form != LIQUID_LAVA && form != LIQUID_FIRE) {
            if (fs.is(FluidTags.LAVA) || st.getBlock() instanceof BaseFireBlock || st.is(Blocks.MAGMA_BLOCK)) {
                return true;
            }
        }
        if (form == LIQUID_LAVA && fs.is(FluidTags.WATER)) {
            return true;
        }
        return st.is(Blocks.SWEET_BERRY_BUSH) || st.is(Blocks.WITHER_ROSE) || st.is(Blocks.POWDER_SNOW);
    }

    private static boolean canModifyBlock(ServerLevel sl, LivingEntity actor, BlockPos pos) {
        if (actor instanceof Player p) {
            return p.mayBuild() && sl.mayInteract(p, pos);
        }
        return EventHooks.canEntityGrief(sl, actor);
    }

    private static void applyWaterEnvironmentReactions(ServerLevel sl, LivingEntity entity) {
        BlockPos center = entity.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            BlockState st = sl.getBlockState(p);
            if (st.getBlock() instanceof BaseFireBlock && canModifyBlock(sl, entity, p)) {
                BlockMechanicManager.clearBlockMask(sl, p);
                sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                sl.sendParticles(ParticleTypes.SMOKE, p.getX() + 0.5, p.getY() + 0.3, p.getZ() + 0.5,
                        5, 0.18, 0.12, 0.18, 0.02);
                sl.playSound(null, p, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.65f, 1.2f);
            } else if (st.is(Blocks.FARMLAND) && st.hasProperty(FarmBlock.MOISTURE)
                    && st.getValue(FarmBlock.MOISTURE) < 7 && canModifyBlock(sl, entity, p)) {
                sl.setBlock(p, st.setValue(FarmBlock.MOISTURE, 7), 2);
            } else if (sl.getFluidState(p).is(FluidTags.LAVA) && canModifyBlock(sl, entity, p)) {
                boolean isSrc = sl.getFluidState(p).isSource();
                BlockMechanicManager.clearBlockMask(sl, p);
                sl.setBlock(p, isSrc ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState(), 3);
                sl.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX() + 0.5, p.getY() + 0.9, p.getZ() + 0.5,
                        6, 0.22, 0.15, 0.22, 0.02);
                sl.playSound(null, p, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.7f, 1.0f);
            }
        }
    }

    private static void applyLavaEnvironmentReactions(ServerLevel sl, LivingEntity entity) {
        BlockPos center = entity.blockPosition();
        boolean allowFireTick = sl.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK);
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            BlockState st = sl.getBlockState(p);
            if (!canModifyBlock(sl, entity, p)) {
                continue;
            }
            if (st.is(Blocks.SNOW) || st.is(Blocks.SNOW_BLOCK)) {
                BlockMechanicManager.clearBlockMask(sl, p);
                sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                sl.sendParticles(ParticleTypes.SMOKE, p.getX() + 0.5, p.getY() + 0.25, p.getZ() + 0.5,
                        5, 0.18, 0.08, 0.18, 0.02);
            } else if (st.is(Blocks.ICE) || st.is(Blocks.FROSTED_ICE)) {
                BlockMechanicManager.clearBlockMask(sl, p);
                sl.setBlock(p, Blocks.WATER.defaultBlockState(), 3);
                sl.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX() + 0.5, p.getY() + 0.85, p.getZ() + 0.5,
                        6, 0.2, 0.12, 0.2, 0.02);
                sl.playSound(null, p, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.65f, 1.15f);
            } else if (st.getBlock() instanceof TntBlock
                    && !BlockMechanicManager.hasFlag(sl, p, BlockMechanicManager.BLOCK_EXPLOSIVE)) {
                BlockMechanicManager.clearBlockMask(sl, p);
                sl.removeBlock(p, false);
                TntBlock.explode(sl, p);
            } else if (p.getX() == center.getX() && p.getZ() == center.getZ() && p.getY() == center.getY() - 1
                    && st.is(Blocks.GRASS_BLOCK) && sl.random.nextFloat() < 0.25f) {
                sl.setBlock(p, Blocks.COARSE_DIRT.defaultBlockState(), 3);
                sl.sendParticles(ParticleTypes.SMOKE, p.getX() + 0.5, p.getY() + 1.02, p.getZ() + 0.5,
                        4, 0.2, 0.05, 0.2, 0.01);
            } else if (allowFireTick && p.getY() >= center.getY() && st.isAir()
                    && Blocks.FIRE.defaultBlockState().canSurvive(sl, p)
                    && sl.getBlockState(p.below()).isFlammable(sl, p.below(), Direction.UP)
                    && sl.random.nextFloat() < 0.18f) {
                sl.setBlock(p, Blocks.FIRE.defaultBlockState(), 3);
            }
        }
    }

    // =========================================================================
    // Bucket Scooping & Pouring of Liquefied Mobs (+ NBT Bomb & Furnace/Dispenser Guards)
    // =========================================================================

    private static boolean containsNestedLiquidMobTag(@Nullable Tag tag, int depth) {
        if (tag == null || depth > 16) {
            return depth > 16;
        }
        if (tag instanceof CompoundTag c) {
            if (c.contains(TAG_LIQUID_MOB_ID) || c.contains(TAG_LIQUID_PLAYER_TOKEN)) {
                return true;
            }
            for (String key : c.getAllKeys()) {
                if (containsNestedLiquidMobTag(c.get(key), depth + 1)) {
                    return true;
                }
            }
        } else if (tag instanceof ListTag list) {
            for (Tag el : list) {
                if (containsNestedLiquidMobTag(el, depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static ItemStack tryScoopLiquefiedMob(ServerLevel sl, Mob mob, @Nullable Player player) {
        if (!canScoopMob(mob, player)) {
            return ItemStack.EMPTY;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(mob).orElse(null);
        if (cap == null) {
            return ItemStack.EMPTY;
        }
        int form = getLiquidForm(cap);
        ResourceLocation typeKey = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (typeKey == null) {
            return ItemStack.EMPTY;
        }

        // Validate snapshot BEFORE detaching rider/leash so failed scoops never dismount/unleash
        SeveredCapabilityProvider.syncToPersistentData(mob, cap);
        CompoundTag mobNbt = new CompoundTag();
        mob.saveWithoutId(mobNbt);
        mobNbt.remove("UUID");
        mobNbt.remove("Pos");
        mobNbt.remove("Motion");
        mobNbt.remove("Rotation");
        mobNbt.remove("SleepingX");
        mobNbt.remove("SleepingY");
        mobNbt.remove("SleepingZ");
        mobNbt.remove("Leash");
        mobNbt.remove("Passengers");
        mobNbt.remove("PortalCooldown");
        mobNbt.remove("DeathTime");
        mobNbt.remove("HurtTime");

        if (containsNestedLiquidMobTag(mobNbt, 0)) {
            if (player != null) {
                player.displayClientMessage(Component.literal("✖ 该生物体内已携带桶装液态生物，禁止套娃舀起！")
                        .withStyle(ChatFormatting.RED), true);
            }
            return ItemStack.EMPTY;
        }

        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream dos = new DataOutputStream(baos);
            NbtIo.write(mobNbt, dos);
            dos.flush();
            if (baos.size() > MAX_BUCKET_NBT_BYTES) {
                if (player != null) {
                    player.displayClientMessage(Component.literal("✖ 目标生物数据过大，无法安全装桶！")
                            .withStyle(ChatFormatting.RED), true);
                }
                return ItemStack.EMPTY;
            }
        } catch (Throwable ignored) {
            return ItemStack.EMPTY;
        }

        mob.stopRiding();
        if (mob.isLeashed()) {
            mob.dropLeash(true, player == null || !player.getAbilities().instabuild);
        }

        var nativeFluid = form==LIQUID_MODDED ? FluidBody.from(cap) : null;
        if (form==LIQUID_MODDED && nativeFluid==null) return ItemStack.EMPTY;
        ItemStack bucket = new ItemStack(nativeFluid!=null ? nativeFluid.getBucket() : form == LIQUID_LAVA ? Items.LAVA_BUCKET : Items.WATER_BUCKET);
        CompoundTag bTag = StackData.getOrCreateTag(bucket);
        bTag.putString(TAG_LIQUID_MOB_ID, typeKey.toString());
        bTag.put(TAG_LIQUID_MOB_NBT, mobNbt);
        bTag.putInt(TAG_LIQUID_MOB_FORM, form);
        String mobName = mob.getDisplayName().getString();
        bTag.putString(TAG_LIQUID_MOB_NAME, mobName);

        String prefix = nativeFluid!=null ? "["+FluidBody.name(FluidBody.key(nativeFluid))+" · 液态] " : form == LIQUID_LAVA ? "[岩浆桶装液态] " : "[水桶装液态] ";
        StackData.setHoverName(bucket, Component.literal(prefix + mobName)
                .withStyle(form == LIQUID_LAVA ? ChatFormatting.GOLD : ChatFormatting.AQUA));

        if (form!=LIQUID_MODDED) {
            SoundSource src = player != null ? SoundSource.PLAYERS : SoundSource.NEUTRAL;
            sl.playSound(null, mob.blockPosition(),
                    form == LIQUID_LAVA ? SoundEvents.BUCKET_FILL_LAVA : SoundEvents.BUCKET_FILL,
                    src, 0.95f, 1.05f);
            sl.sendParticles(form == LIQUID_LAVA ? ParticleTypes.LAVA : ParticleTypes.SPLASH,
                    mob.getX(), mob.getY() + 0.15, mob.getZ(), 14, 0.25, 0.1, 0.25, 0.05);
        }
        mob.discard();
        return bucket;
    }

    @Nullable
    public static Mob tryPourLiquefiedMob(ServerLevel sl, ItemStack bucket, Vec3 pos, @Nullable Player player) {
        if (!isLiquidMobBucket(bucket)) {
            return null;
        }
        CompoundTag bTag = StackData.getTag(bucket);
        if (bTag == null) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(bTag.getString(TAG_LIQUID_MOB_ID));
        EntityType<?> type = id != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null) : null;
        if (type == null) {
            return null;
        }
        Entity created = com.abovethememe.util.EntityFactory.create(type,sl);
        if (!(created instanceof Mob mob)) {
            return null;
        }
        if (bTag.contains(TAG_LIQUID_MOB_NBT, Tag.TAG_COMPOUND)) {
            CompoundTag safe = bTag.getCompound(TAG_LIQUID_MOB_NBT).copy();
            safe.remove("UUID");
            safe.remove("Pos");
            safe.remove("Motion");
            safe.remove("Rotation");
            safe.remove("Leash");
            safe.remove("Passengers");
            safe.remove("DeathTime");
            safe.remove("HurtTime");
            try {
                mob.load(safe);
            } catch (Throwable ignored) {
            }
        }
        if (mob.getHealth() <= 0.0f) {
            mob.setHealth(Math.min(1.0f, Math.max(1.0f, mob.getMaxHealth())));
        }

        int savedForm = bTag.getInt(TAG_LIQUID_MOB_FORM);
        var stored=FluidBody.fluid(bucket);
        if ((savedForm==LIQUID_MODDED)!=(stored!=null)) return null;
        SeveredCapabilityProvider.get(mob).ifPresent(cap -> {
            if (getLiquidForm(cap) == LIQUID_NONE
                    && mob.getPersistentData().contains("abovethememe:severed", Tag.TAG_COMPOUND)) {
                cap.deserializeNBT(mob.getPersistentData().getCompound("abovethememe:severed"));
            }
            if (getLiquidForm(cap) == LIQUID_NONE) {
                String key = stored!=null ? FluidBody.key(stored) : savedForm == LIQUID_LAVA ? "fluid_flow_lava" : "fluid_flow_water";
                cap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL, ISeveredCapability.PERMANENT_DURATION);
                cap.addBorrowedBlockSpecial(key, stored!=null ? "" : savedForm == LIQUID_LAVA ? "minecraft:lava" : "minecraft:water");
            }
            cap.setLiquidSolidifyTicks(0);
            SeveredCapabilityProvider.syncToPersistentData(mob, cap);
        });
        if (stored!=FluidBody.fluid(mob)) return null;

        float yaw = player != null ? Mth.wrapDegrees(player.getYRot()) : 0.0f;
        mob.moveTo(pos.x, pos.y, pos.z, yaw, 0.0f);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.refreshDimensions();

        if (!sl.noCollision(mob, mob.getBoundingBox())) {
            Vec3 nudged = findSafePourSpot(sl, mob, pos);
            if (nudged == null) {
                mob.discard();
                return null;
            }
            mob.moveTo(nudged.x, nudged.y, nudged.z, yaw, 0.0f);
        }

        if (!sl.addFreshEntity(mob)) {
            return null;
        }
        mob.refreshDimensions();
        ConceptKnifeDispatcher.syncSever(mob);

        if (savedForm!=LIQUID_MODDED) {
            SoundSource src = player != null ? SoundSource.PLAYERS : SoundSource.NEUTRAL;
            sl.playSound(null, mob.blockPosition(),
                    savedForm == LIQUID_LAVA ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY,
                    src, 0.95f, 1.0f);
            sl.sendParticles(savedForm == LIQUID_LAVA ? ParticleTypes.LAVA : ParticleTypes.SPLASH,
                    mob.getX(), mob.getY() + 0.15, mob.getZ(), 20, 0.35, 0.12, 0.35, 0.06);
        }
        return mob;
    }

    @Nullable
    private static Vec3 findSafePourSpot(ServerLevel sl, Mob mob, Vec3 base) {
        double[] offsets = {0.0, 0.35, -0.35, 0.6, -0.6};
        for (double dy : new double[]{0.0, 0.35}) {
            for (double dx : offsets) {
                for (double dz : offsets) {
                    Vec3 candidate = base.add(dx, dy, dz);
                    mob.setPos(candidate.x, candidate.y, candidate.z);
                    if (sl.noCollision(mob, mob.getBoundingBox())) {
                        return candidate;
                    }
                }
            }
        }
        return null;
    }

    static boolean shouldYieldToConceptKnife(Player player) {
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (ConceptBladeAttachment.isConceptBlade(main) || ConceptBladeAttachment.isConceptBlade(off)) {
            return true;
        }
        return player.isShiftKeyDown() && ConceptKnifeDispatcher.isConceptOverrideOnlyActive(player);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteractBucket(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (shouldYieldToConceptKnife(player)) {
            return;
        }
        LivingEntity living = EntityUtils.unwrapLiving(event.getTarget());
        if (living != null) {
            tryHandleBucketScoop(event, living);
        }
    }

    static boolean tryHandleBucketScoop(PlayerInteractEvent event, @javax.annotation.Nullable LivingEntity entity) {
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        if (!held.is(Items.BUCKET) || entity == null) {
            return false;
        }
        if (!canScoopEntity(entity, player)) {
            return false;
        }
        if (event.getLevel().isClientSide) {
            ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
            com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
            return true;
        }
        if (player instanceof ServerPlayer sp) {
            ItemStack filled = entity instanceof Mob mob
                    ? tryScoopLiquefiedMob(sp.serverLevel(), mob, sp)
                    : (entity instanceof ServerPlayer targetPlayer
                    ? tryScoopLiquefiedPlayer(sp.serverLevel(), targetPlayer, sp)
                    : ItemStack.EMPTY);
            if (!filled.isEmpty()) {
                if (!sp.getAbilities().instabuild || entity instanceof Player) {
                    if (held.getCount() == 1) {
                        sp.setItemInHand(event.getHand(), filled);
                    } else {
                        if (!sp.getAbilities().instabuild) {
                            held.shrink(1);
                        }
                        if (!sp.getInventory().add(filled)) {
                            sp.drop(filled, false);
                        }
                    }
                } else if (!sp.getInventory().add(filled)) {
                    sp.drop(filled, false);
                }
                ConceptSight.tell(sp, Component.literal(entity instanceof Player ? "成功将液态玩家装桶：" : "成功舀起液化生物：")
                        .append(filled.getHoverName()).withStyle(ChatFormatting.AQUA), true);
                ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
                com.abovethememe.port.Port.interactionResult(event, InteractionResult.SUCCESS);
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlockBucket(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        if (ConceptBladeAttachment.isConceptBlade(held)) {
            return;
        }
        if (held.is(Items.BUCKET) && !shouldYieldToConceptKnife(event.getEntity())) {
            BlockPos clicked = event.getPos();
            Direction face = event.getFace() != null ? event.getFace() : Direction.UP;
            BlockPos spawnPos = event.getLevel().getBlockState(clicked).canBeReplaced() ? clicked : clicked.relative(face);
            AABB searchBox = new AABB(spawnPos).inflate(0.45);
            LivingEntity best = null;
            double bestDistSq = Double.MAX_VALUE;
            boolean bestIsPlayer = false;
            for (Entity raw : event.getLevel().getEntities(event.getEntity(), searchBox)) {
                LivingEntity le = EntityUtils.unwrapLiving(raw);
                if (le != null && canScoopEntity(le, event.getEntity())) {
                    boolean isPl = le instanceof Player;
                    double dSq = le.distanceToSqr(event.getEntity());
                    if (best == null || (isPl && !bestIsPlayer) || (isPl == bestIsPlayer && dSq < bestDistSq)) {
                        best = le;
                        bestDistSq = dSq;
                        bestIsPlayer = isPl;
                    }
                }
            }
            if (best != null && tryHandleBucketScoop(event, best)) {
                return;
            }
        }
        boolean playerBucket = isLiquidPlayerBucket(held);
        if (!playerBucket && !isLiquidMobBucket(held)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        ServerLevel sl = sp.serverLevel();
        BlockPos clicked = event.getPos();
        Direction face = event.getFace() != null ? event.getFace() : Direction.UP;
        BlockPos spawnPos = sl.getBlockState(clicked).canBeReplaced() ? clicked : clicked.relative(face);
        if (!sp.mayBuild() || !sl.mayInteract(sp, spawnPos)) {
            sp.displayClientMessage(Component.literal(playerBucket ? "✖ 无权在此处倒出液态玩家！" : "✖ 无权在此处倒出液化生物！")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        if (!sl.getBlockState(spawnPos).getCollisionShape(sl, spawnPos).isEmpty()) {
            BlockPos alt = clicked.relative(face);
            if (sl.getBlockState(alt).getCollisionShape(sl, alt).isEmpty()) {
                spawnPos = alt;
            }
        }
        Vec3 pourPos = Vec3.atBottomCenterOf(spawnPos).add(0.0, 0.05, 0.0);
        if (playerBucket) {
            boolean poured = tryPourLiquefiedPlayer(sl, held, pourPos, sp);
            if (!poured) {
                ConceptSight.tell(sp, Component.literal("✦ 该桶中的玩家已脱离或离线，桶已清空！")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            ItemStack emptyBucket = new ItemStack(Items.BUCKET);
            if (held.getCount() == 1) {
                sp.setItemInHand(event.getHand(), emptyBucket);
            } else {
                held.shrink(1);
                if (!sp.getInventory().add(emptyBucket)) {
                    sp.drop(emptyBucket, false);
                }
            }
            return;
        }
        Mob poured = tryPourLiquefiedMob(sl, held, pourPos, sp);
        if (poured == null) {
            sp.displayClientMessage(Component.literal("✖ 空间受阻或生物无法在此处倒出！")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (!sp.getAbilities().instabuild) {
            ItemStack emptyBucket = new ItemStack(Items.BUCKET);
            if (held.getCount() == 1) {
                sp.setItemInHand(event.getHand(), emptyBucket);
            } else {
                held.shrink(1);
                if (!sp.getInventory().add(emptyBucket)) {
                    sp.drop(emptyBucket, false);
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItemBucket(PlayerInteractEvent.RightClickItem event) {
        if (ConceptBladeAttachment.isConceptBlade(event.getItemStack())) {
            return;
        }
        if (isLiquidMobBucket(event.getItemStack()) || isLiquidPlayerBucket(event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.PASS);
        }
    }

    @SubscribeEvent
    public static void onFurnaceFuel(FurnaceFuelBurnTimeEvent event) {
        if (isLiquidMobBucket(event.getItemStack()) || isLiquidPlayerBucket(event.getItemStack())) {
            event.setBurnTime(0);
        }
    }

    @SuppressWarnings("unchecked")
    public static void registerDispenserBehaviors() {
        if (dispenserBehaviorsRegistered) {
            return;
        }
        dispenserBehaviorsRegistered = true;
        Map<Item, DispenseItemBehavior> registry = findDispenserRegistry();
        wrapDispenserBucket(registry, Items.WATER_BUCKET);
        wrapDispenserBucket(registry, Items.LAVA_BUCKET);
        // Preserve each mod's original dispenser behavior for ordinary buckets.
        if (registry!=null) for (var f:net.minecraft.core.registries.BuiltInRegistries.FLUID.stream().toList())
            if (FluidBody.source(f)==f) wrapDispenserBucket(registry,f.getBucket());
    }

    @SuppressWarnings("unchecked")
    @Nullable
    private static Map<Item, DispenseItemBehavior> findDispenserRegistry() {
        for (Field f : DispenserBlock.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) && Map.class.isAssignableFrom(f.getType())) {
                try {
                    f.setAccessible(true);
                    Object val = f.get(null);
                    if (val instanceof Map<?, ?> map) {
                        return (Map<Item, DispenseItemBehavior>) map;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static void wrapDispenserBucket(@Nullable Map<Item, DispenseItemBehavior> registry, Item bucketItem) {
        DispenseItemBehavior fallback = registry != null ? registry.get(bucketItem) : null;
        DispenseItemBehavior base = fallback != null ? fallback : new DefaultDispenseItemBehavior();
        DispenserBlock.registerBehavior(bucketItem, new DispenseItemBehavior() {
            @Override
            public ItemStack dispense(BlockSource source, ItemStack stack) {
                boolean playerBucket = isLiquidPlayerBucket(stack);
                if (!playerBucket && !isLiquidMobBucket(stack)) {
                    return base.dispense(source, stack);
                }
                Direction facing = source.state().getValue(DispenserBlock.FACING);
                BlockPos target = source.pos().relative(facing);
                Vec3 pourPos = Vec3.atBottomCenterOf(target).add(0.0, 0.05, 0.0);
                if (playerBucket) {
                    if (!tryPourLiquefiedPlayer(source.level(), stack, pourPos, null)) return stack;
                } else {
                    Mob poured = tryPourLiquefiedMob(source.level(), stack, pourPos, null);
                    if (poured == null) {
                        return stack;
                    }
                }
                source.level().levelEvent(1000, source.pos(), 0);
                source.level().levelEvent(2000, source.pos(), facing.get3DDataValue());
                ItemStack emptyBucket = new ItemStack(Items.BUCKET);
                if (stack.getCount() <= 1) {
                    return emptyBucket;
                }
                stack.shrink(1);
                var dbe = source.blockEntity();
                if (dbe != null) {
                    if (!dbe.insertItem(emptyBucket).isEmpty()) {
                        new DefaultDispenseItemBehavior().dispense(source, emptyBucket);
                    }
                } else {
                    new DefaultDispenseItemBehavior().dispense(source, emptyBucket);
                }
                return stack;
            }
        });
    }
}
