package com.abovethememe.item;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.mimicry.IMimicryCapability;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.core.impostor.ImpostorManager;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.registry.ModItems;
import com.abovethememe.util.EntityUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Watering can that harmlessly splashes real creatures while melting OOB-Impostors and Shell parasites into mud.
 * Accumulating 5 melts yields Abyssal Soil for inventory-based suppression, meme planting, or final containment.
 */
public class ImpostorWateringCanItem extends Item {

    public static final String TAG_MELTED_COUNT = ImpostorManager.TAG_WATERING_CAN_MELTED;
    public static final int MELT_TARGET_COUNT = ImpostorManager.WATERING_CAN_MELT_TARGET;

    public ImpostorWateringCanItem() {
        super(new Item.Properties()
                .stacksTo(1)
                .rarity(Rarity.UNCOMMON));
    }

    public static int computeNextMeltCount(int currentCount) {
        return ImpostorManager.computeNextWateringMeltCount(currentCount);
    }

    public static int getMeltedCount(@Nullable ItemStack stack) {
        if (stack == null || !StackData.hasTag(stack)) {
            return 0;
        }
        return Mth.clamp(StackData.getTag(stack).getInt(TAG_MELTED_COUNT), 0, MELT_TARGET_COUNT);
    }

    public static void setMeltedCount(@Nullable ItemStack stack, int count) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        int clamped = Mth.clamp(count, 0, MELT_TARGET_COUNT);
        if (clamped <= 0) {
            StackData.removeTagKey(stack, TAG_MELTED_COUNT);
        } else {
            StackData.getOrCreateTag(stack).putInt(TAG_MELTED_COUNT, clamped);
        }
    }

    public static boolean recordMeltedImpostor(ServerLevel sl, @Nullable ServerPlayer actor, @Nullable ItemStack canStack) {
        ItemStack targetCan = canStack;
        if ((targetCan == null || !(targetCan.getItem() instanceof ImpostorWateringCanItem)) && actor != null) {
            if (actor.getMainHandItem().getItem() instanceof ImpostorWateringCanItem) {
                targetCan = actor.getMainHandItem();
            } else if (actor.getOffhandItem().getItem() instanceof ImpostorWateringCanItem) {
                targetCan = actor.getOffhandItem();
            } else {
                for (int i = 0; i < actor.getInventory().getContainerSize(); i++) {
                    ItemStack inv = actor.getInventory().getItem(i);
                    if (inv.getItem() instanceof ImpostorWateringCanItem) {
                        targetCan = inv;
                        break;
                    }
                }
            }
        }
        int next = computeNextMeltCount(getMeltedCount(targetCan));
        if (next >= MELT_TARGET_COUNT) {
            if (targetCan != null) {
                setMeltedCount(targetCan, 0);
            }
            if (actor != null) {
                ItemStack soil = new ItemStack(ModItems.ABYSSAL_SOIL.get());
                if (!actor.getInventory().add(soil)) {
                    actor.drop(soil, false);
                }
                sl.playSound(null, actor.blockPosition(), SoundEvents.MUD_BREAK, SoundSource.PLAYERS, 1.0f, 0.72f);
                sl.playSound(null, actor.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.75f, 1.35f);
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
                        actor.getX(), actor.getY() + 0.9, actor.getZ(), 18, 0.4, 0.4, 0.4, 0.08);
                actor.displayClientMessage(Component.translatable(
                                "message." + AboveTheMemeMod.MOD_ID + ".watering_can.soil_condensed")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
            }
            return true;
        }
        if (targetCan != null) {
            setMeltedCount(targetCan, next);
        }
        if (actor != null) {
            actor.displayClientMessage(Component.translatable(
                            "message." + AboveTheMemeMod.MOD_ID + ".watering_can.progress",
                            next, MELT_TARGET_COUNT)
                    .withStyle(ChatFormatting.AQUA), true);
        }
        return false;
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (player == null || target == null) {
            return InteractionResult.PASS;
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResult.FAIL;
        }
        if (player.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl) {
            performSpray(sl, sp, stack, target);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        if (player instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl) {
            performSpray(sl, sp, stack, null);
            return InteractionResultHolder.success(stack);
        }
        return InteractionResultHolder.pass(stack);
    }

    public void performSpray(ServerLevel sl, ServerPlayer sp, ItemStack stack, @Nullable LivingEntity directTarget) {
        sp.getCooldowns().addCooldown(this, 8);
        com.abovethememe.core.impostor.Counterfeit.witness(sl,sp);
        Vec3 eye = sp.getEyePosition();
        Vec3 look = sp.getLookAngle().normalize();

        sl.playSound(null, sp.blockPosition(), SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 0.55f, 1.45f);
        for (int step = 1; step <= 6; step++) {
            Vec3 pt = eye.add(look.scale(step * 0.95));
            sl.sendParticles(ParticleTypes.SPLASH, pt.x, pt.y - 0.1, pt.z, 5, 0.35, 0.25, 0.35, 0.08);
            sl.sendParticles(ParticleTypes.FALLING_WATER, pt.x, pt.y - 0.1, pt.z, 2, 0.30, 0.20, 0.30, 0.04);
        }

        AABB coneBox = sp.getBoundingBox().expandTowards(look.scale(6.5)).inflate(1.4);
        List<Entity> nearby = sl.getEntities(sp, coneBox, Entity::isAlive);
        Set<UUID> seen = new HashSet<>();
        if (directTarget != null && directTarget.isAlive()) {
            applySprayToTarget(sl, sp, stack, directTarget);
            seen.add(directTarget.getUUID());
        }
        for (Entity raw : nearby) {
            LivingEntity living = EntityUtils.unwrapLiving(raw);
            if (living == null || living == sp || !living.isAlive() || !seen.add(living.getUUID())) {
                continue;
            }
            AABB box = raw.getBoundingBox();
            Vec3 closest = new Vec3(
                    Mth.clamp(eye.x, box.minX, box.maxX),
                    Mth.clamp(eye.y, box.minY, box.maxY),
                    Mth.clamp(eye.z, box.minZ, box.maxZ));
            Vec3 toTarget = closest.subtract(eye);
            double distSq = toTarget.lengthSqr();
            if (distSq > 6.5 * 6.5) {
                continue;
            }
            if (distSq > 1.0e-5) {
                double dist = Math.sqrt(distSq);
                double dot = toTarget.scale(1.0 / dist).dot(look);
                if (dot < 0.72 && dist > 2.2) {
                    continue;
                }
            }
            boolean clearCenter = sl.clip(new ClipContext(
                    eye, living.getBoundingBox().getCenter(),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp)).getType() == HitResult.Type.MISS;
            boolean clearEye = sl.clip(new ClipContext(
                    eye, living.getEyePosition(),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp)).getType() == HitResult.Type.MISS;
            if (!clearCenter && !clearEye) {
                continue;
            }
            applySprayToTarget(sl, sp, stack, living);
        }
    }

    private static void applySprayToTarget(ServerLevel sl, ServerPlayer sp, ItemStack canStack, LivingEntity target) {
        if (target instanceof ImpostorEntity imp) {
            if (!imp.isMelting()) {
                imp.startMeltingIntoMud(sp, canStack);
            }
            return;
        }
        IMimicryCapability mCap = MimicryCapabilityProvider.get(target).orElse(null);
        if (mCap != null && mCap.isShell()) {
            ImpostorManager.meltShellParasite(sl, sp, target, mCap, canStack);
            return;
        }
        // Harmless splash on real creatures/players (also extinguishes fire cleanly)
        sl.sendParticles(ParticleTypes.SPLASH, target.getX(), target.getY() + target.getBbHeight() * 0.65, target.getZ(),
                8, 0.25, 0.25, 0.25, 0.06);
        if (target.isOnFire()) {
            target.clearFire();
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        int melted = getMeltedCount(stack);
        tooltip.add(Component.translatable(
                        "tooltip." + AboveTheMemeMod.MOD_ID + ".watering_can.progress",
                        melted, MELT_TARGET_COUNT)
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".watering_can.desc")
                .withStyle(ChatFormatting.GRAY));
    }
}
