package com.abovethememe.item;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.madubiao.IMadubiaoCapability;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.mimicry.IMimicryCapability;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.aimu.AimuTattoo;
import com.abovethememe.core.bitter.BitterPotatoManager;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.dayun.DayunManager;
import com.abovethememe.core.impostor.ImpostorManager;
import com.abovethememe.core.kindness.KindnessManager;
import com.abovethememe.core.madubiao.MadubiaoManager;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.entity.DayunTruckEntity;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.entity.KindnessSwordEntity;
import com.abovethememe.network.CreativeSealContainmentPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.util.EntityUtils;
import com.abovethememe.world.BitterPotatoWorldData;
import com.abovethememe.world.DayunWorldData;
import com.abovethememe.core.anomaly.Loan;
import com.abovethememe.core.anomaly.Reliquary;
import com.abovethememe.world.ImpostorWorldData;
import com.abovethememe.world.KindnessWorldData;
import com.abovethememe.world.MadubiaoWorldData;
import com.abovethememe.registry.ModBlocks;
import com.abovethememe.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class ContainmentBoxItem extends Item {
    public static final String TAG_HAS_SWORD = "has_kindness_sword";
    public static final String TAG_SEALED_ANOMALY = "sealed_anomaly";
    public static final String TAG_BITTER_COOK_STAGE = "bitter_cook_stage";
    public static final String TAG_SEALED_IMPOSTOR_COUNT = "sealed_impostor_count";
    public static final String SEALED_KINDNESS = "kindness_sword";
    public static final String SEALED_MADUBIAO = "madubiao";
    public static final String SEALED_BITTER_POTATO = "bitter_potato";
    public static final String SEALED_DAYUN = "dayun_truck";
    public static final String SEALED_AIMU = "aimu_tattoo";
    private static final String SEALED_SPINE = "dragon_spine", SPINE_STACK = "abovethememe:sealed_spine";
    public static final String SEALED_IMPOSTOR = "impostor";

    public ContainmentBoxItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    }

    public static String getSealedType(ItemStack stack) {
        if (stack == null || !StackData.hasTag(stack)) {
            return "";
        }
        CompoundTag tag = StackData.getTag(stack);
        String explicit = tag.getString(TAG_SEALED_ANOMALY);
        if (!explicit.isEmpty()) {
            return explicit;
        }
        return tag.getBoolean(TAG_HAS_SWORD) ? SEALED_KINDNESS : "";
    }

    public static boolean isSealed(ItemStack stack) {
        return !getSealedType(stack).isEmpty();
    }

    // Preserve the entire item including the name and any traits attached by the knife.
    private static boolean sealSpine(ItemStack box,ItemStack item) {
        if (box.getCount()!=1 || isSealed(box) || item.getCount()!=1
                || !(item.getItem() instanceof DragonSpineItem)) return false;
        var tag=StackData.getOrCreateTag(box);
        tag.put(SPINE_STACK,StackData.serializeNBT(item));
        tag.putString(TAG_SEALED_ANOMALY,SEALED_SPINE);
        item.shrink(1);
        return true;
    }

    private static ItemStack openSpine(ItemStack box) {
        if (!SEALED_SPINE.equals(getSealedType(box))) return ItemStack.EMPTY;
        var item=StackData.load(StackData.getTag(box).getCompound(SPINE_STACK));
        if (item.getCount()!=1 || !(item.getItem() instanceof DragonSpineItem)) return ItemStack.EMPTY;
        clearSeal(box);
        return item;
    }

    public static void sealKindnessSword(ItemStack stack) {
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putBoolean(TAG_HAS_SWORD, true);
        tag.putString(TAG_SEALED_ANOMALY, SEALED_KINDNESS);
    }

    public static void sealMadubiao(ItemStack stack) {
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putBoolean(TAG_HAS_SWORD, false);
        tag.putString(TAG_SEALED_ANOMALY, SEALED_MADUBIAO);
    }

    public static void sealBitterPotato(ItemStack stack) {
        sealBitterPotato(stack, 0);
    }

    public static void sealBitterPotato(ItemStack stack, int cookStage) {
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putBoolean(TAG_HAS_SWORD, false);
        tag.putString(TAG_SEALED_ANOMALY, SEALED_BITTER_POTATO);
        tag.putInt(TAG_BITTER_COOK_STAGE, Mth.clamp(cookStage, 0, 2));
    }

    public static int getSealedBitterCookStage(ItemStack stack) {
        if (stack == null || !StackData.hasTag(stack)) {
            return 0;
        }
        return Mth.clamp(StackData.getTag(stack).getInt(TAG_BITTER_COOK_STAGE), 0, 2);
    }

    public static void sealDayun(ItemStack stack) {
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putBoolean(TAG_HAS_SWORD, false);
        tag.putString(TAG_SEALED_ANOMALY, SEALED_DAYUN);
    }

    public static void sealImpostor(ItemStack stack, int count) {
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putBoolean(TAG_HAS_SWORD, false);
        tag.putString(TAG_SEALED_ANOMALY, SEALED_IMPOSTOR);
        tag.putInt(TAG_SEALED_IMPOSTOR_COUNT, Math.max(1, count));
    }

    public static int getSealedImpostorCount(ItemStack stack) {
        if (stack == null || !StackData.hasTag(stack)) {
            return 1;
        }
        return Math.max(1, StackData.getTag(stack).getInt(TAG_SEALED_IMPOSTOR_COUNT));
    }

    public static void clearSeal(ItemStack stack) {
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putBoolean(TAG_HAS_SWORD, false);
        tag.remove(TAG_SEALED_ANOMALY);
        tag.remove(SPINE_STACK);
        tag.remove(TAG_BITTER_COOK_STAGE);
        tag.remove(TAG_SEALED_IMPOSTOR_COUNT);
        tag.remove("abovethememe:casebook");
        AimuTattoo.clearBox(stack);
    }

    @Override
    public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx) {
        Player player = ctx.getPlayer();
        ItemStack stack = ctx.getItemInHand();
        Level level = ctx.getLevel();
        if (level.getBlockState(ctx.getClickedPos()).is(ModBlocks.ABYSSAL_SOIL.get())
                && getSealedType(stack).isEmpty()) {
            if (player == null || player.isSpectator() || !player.mayBuild()
                    || !level.mayInteract(player, ctx.getClickedPos())
                    || player.getCooldowns().isOnCooldown(this)) {
                return net.minecraft.world.InteractionResult.FAIL;
            }
            if (level.isClientSide) {
                return net.minecraft.world.InteractionResult.SUCCESS;
            }
            if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
                sl.removeBlock(ctx.getClickedPos(), false);
                ImpostorManager.containViaAbyssalSoil(sl, sp, stack);
                return net.minecraft.world.InteractionResult.SUCCESS;
            }
        }
        if (player instanceof ServerPlayer holder && isSealed(stack) && Loan.foreign(holder.serverLevel(),stack))
            return net.minecraft.world.InteractionResult.FAIL;
        if (player!=null && player.isShiftKeyDown() && isSealed(stack)
                && (Loan.lent(stack) || !SEALED_DAYUN.equals(getSealedType(stack)))) {
            if (player instanceof ServerPlayer sp && !sp.isSpectator() && !sp.getCooldowns().isOnCooldown(this)
                    && !Loan.intercept(sp,stack)) Reliquary.inspect(sp,stack);
            return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (player == null || !player.isShiftKeyDown() || !SEALED_DAYUN.equals(getSealedType(stack))) {
            return super.useOn(ctx);
        }
        if (level.isClientSide) {
            return player.getCooldowns().isOnCooldown(this)
                    ? net.minecraft.world.InteractionResult.FAIL
                    : net.minecraft.world.InteractionResult.SUCCESS;
        }
        if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
            if (sp.getCooldowns().isOnCooldown(this)) {
                return net.minecraft.world.InteractionResult.FAIL;
            }
            sp.getCooldowns().addCooldown(this, 60);
            DayunManager.toggle2dByBox(sl, sp);
            sl.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 1.35f);
            sl.sendParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 0.6, sp.getZ(),
                    14, 0.35, 0.35, 0.35, 0.04);
            return net.minecraft.world.InteractionResult.SUCCESS;
        }
        return super.useOn(ctx);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide || !(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        String sealedType = getSealedType(stack);
        if (sp.isSpectator() || sp.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        if (com.abovethememe.photo.Finger.box(sp,stack,sealedType)) return InteractionResultHolder.success(stack);
        if (com.abovethememe.core.egg.EggBond.SEALED.equals(sealedType)) {
            if (sp.isShiftKeyDown()) {
                sp.displayClientMessage(Component.literal("MEME-009 · 两枚鸡蛋均已封存。松开潜行右键放归。"), true);
                return InteractionResultHolder.success(stack);
            }
            return com.abovethememe.core.egg.EggBond.openCase(sp, stack)
                    ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
        }
        if (Loan.intercept(sp,stack)) return InteractionResultHolder.success(stack);
        if (SEALED_SPINE.equals(sealedType)) {
            ItemStack spine=openSpine(stack);
            if (spine.isEmpty()) return InteractionResultHolder.fail(stack);
            if (sp.getInventory().getFreeSlot()<0 || !sp.getInventory().add(spine)) sp.drop(spine,false);
            return InteractionResultHolder.success(stack);
        }
        if (sealedType.isEmpty()) {
            if (sp.isShiftKeyDown() && AimuTattoo.contain(sp,sp,stack)) return InteractionResultHolder.success(stack);
            if (sp.getVehicle() instanceof DayunFlatEntity ridingFlat) {
                if (ridingFlat.trySealIntoBox(sp, stack)) {
                    return InteractionResultHolder.success(stack);
                }
                sp.displayClientMessage(Component.literal(
                                "✦ 正在驯服二维大运（" + ridingFlat.getTameProgress() + "%），稳坐满 100% 后即可直接封存！")
                        .withStyle(ChatFormatting.YELLOW), true);
                return InteractionResultHolder.pass(stack);
            }
            // 1. Priority check: aimed ground Bitter Potato OR Madubiao Badge OR Abyssal Soil ItemEntity within 5.5 blocks (touch-free!)
            Vec3 eye = sp.getEyePosition();
            Vec3 look = sp.getLookAngle().normalize();
            AABB box = sp.getBoundingBox().expandTowards(look.scale(5.5)).inflate(1.2);
            ItemEntity aimedGroundAnomaly = null;
            double bestGroundDist = Double.MAX_VALUE;
            for (ItemEntity ie : serverLevel.getEntitiesOfClass(ItemEntity.class, box)) {
                Item groundItem = ie.getItem().getItem();
                if (ie.isAlive() && (groundItem instanceof BitterPotatoItem
                        || groundItem instanceof DragonSpineItem
                        || groundItem instanceof AimuTattooItem || groundItem instanceof MadubiaoBadgeItem
                        || groundItem instanceof KindnessSwordItem
                        || groundItem instanceof AbyssalSoilItem)
                        && ie.getBoundingBox().inflate(0.55).clip(eye, eye.add(look.scale(5.5))).isPresent()) {
                    if ((groundItem instanceof AimuTattooItem || groundItem instanceof DragonSpineItem)
                            && !AimuTattoo.canCollect(sp,ie)) continue;
                    double d = ie.distanceToSqr(sp);
                    if (d < bestGroundDist) {
                        bestGroundDist = d;
                        aimedGroundAnomaly = ie;
                    }
                }
            }
            if (aimedGroundAnomaly != null) {
                ItemEntity sealEnt = aimedGroundAnomaly;
                Item groundItem = sealEnt.getItem().getItem();
                if (groundItem instanceof AbyssalSoilItem) {
                    sealEnt.discard();
                    ImpostorManager.containViaAbyssalSoil(serverLevel, sp, stack);
                    return InteractionResultHolder.success(stack);
                }
                if (groundItem instanceof DragonSpineItem) {
                    if (!sealSpine(stack,sealEnt.getItem())) return InteractionResultHolder.fail(stack);
                    sealEnt.discard();
                    return InteractionResultHolder.success(stack);
                }
                String msgKey;
                if (groundItem instanceof AimuTattooItem) {
                    if (!AimuTattoo.seal(stack,sealEnt.getItem())) return InteractionResultHolder.fail(stack);
                    sealEnt.discard();
                    sp.getCooldowns().addCooldown(this,16);
                    msgKey = ".containment.sealed_aimu";
                } else if (groundItem instanceof KindnessSwordItem) {
                    ItemStack knife = ConceptBladeAttachment.storedBlade(sealEnt.getItem());
                    if (ConceptBladeAttachment.isAttached(sealEnt.getItem()) && knife.isEmpty())
                        return InteractionResultHolder.fail(stack);
                    KindnessManager.unbindPreviousWorldSwordHolder(serverLevel.getServer(), null);
                    if (knife.isEmpty()) sealEnt.discard();
                    else sealEnt.setItem(knife);
                    sealKindnessSword(stack);
                    KindnessWorldData.get(serverLevel.getServer()).setContained();
                    msgKey = ".containment.sealed";
                } else if (groundItem instanceof MadubiaoBadgeItem) {
                    MadubiaoManager.withSuppressWander(sealEnt::discard);
                    sealMadubiao(stack);
                    MadubiaoWorldData.get(serverLevel.getServer()).setContained();
                    msgKey = ".containment.sealed_madubiao";
                } else {
                    int cookStage = ((BitterPotatoItem) groundItem).getCookStage();
                    BitterPotatoManager.withSuppressRegrow(sealEnt::discard);
                    sealBitterPotato(stack, cookStage);
                    BitterPotatoWorldData.get(serverLevel.getServer()).setContained();
                    msgKey = ".containment.sealed_bitter_potato";
                }
                serverLevel.sendParticles(ParticleTypes.END_ROD, sealEnt.getX(), sealEnt.getY() + 0.35, sealEnt.getZ(),
                        16, 0.25, 0.25, 0.25, 0.03);
                serverLevel.playSound(null, sealEnt.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.35f);
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + msgKey)
                        .withStyle(ChatFormatting.AQUA), true);
                return InteractionResultHolder.success(stack);
            }

            // 2. Check aimed planted/flying KindnessSwordEntity directly within 5.5 blocks
            KindnessSwordEntity aimedSword = null;
            double bestDist = Double.MAX_VALUE;
            for (KindnessSwordEntity sw : serverLevel.getEntitiesOfClass(KindnessSwordEntity.class, box)) {
                if (sw.getBoundingBox().inflate(0.6).clip(eye, eye.add(look.scale(5.5))).isPresent()) {
                    double d = sw.distanceToSqr(sp);
                    if (d < bestDist) {
                        bestDist = d;
                        aimedSword = sw;
                    }
                }
            }
            if (aimedSword != null) {
                serverLevel.sendParticles(ParticleTypes.END_ROD, aimedSword.getX(), aimedSword.getY() + 0.8, aimedSword.getZ(),
                        20, 0.35, 0.5, 0.35, 0.05);
                serverLevel.playSound(null, aimedSword.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.4f);
                KindnessManager.containGroundSword(serverLevel, aimedSword);
                sealKindnessSword(stack);
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.sealed")
                        .withStyle(ChatFormatting.AQUA), true);
                return InteractionResultHolder.success(stack);
            }

            // 2b. Check aimed DayunTruckEntity (reject 3D shadow) or DayunFlatEntity (seal when 100% tamed)
            for (Entity cand : serverLevel.getEntities(sp, sp.getBoundingBox().expandTowards(look.scale(6.0)).inflate(1.5))) {
                if (!cand.isAlive() || cand.getBoundingBox().inflate(0.6).clip(eye, eye.add(look.scale(6.0))).isEmpty()) {
                    continue;
                }
                if (cand instanceof DayunTruckEntity) {
                    sp.displayClientMessage(Component.literal(
                                    "✦ 【MEME-006】当前仅为三维投射残影！需先进入二维纸片态，在主世界方块表层找到二维大运右键骑乘驯服后方可收容！")
                            .withStyle(ChatFormatting.YELLOW), true);
                    return InteractionResultHolder.fail(stack);
                }
                if (cand instanceof DayunFlatEntity flat) {
                    if (!Flat2dCapabilityProvider.get(sp).map(IFlat2dCapability::is2d).orElse(false)) {
                        continue;
                    }
                    if (flat.trySealIntoBox(sp, stack)) {
                        return InteractionResultHolder.success(stack);
                    }
                    sp.displayClientMessage(Component.literal(
                                    "✦ 二维大运驯服进度 " + flat.getTameProgress() + "%！靠近右键骑乘稳坐至 100% 后即可直接封存！")
                            .withStyle(ChatFormatting.YELLOW), true);
                    return InteractionResultHolder.fail(stack);
                }
                if (cand instanceof ImpostorEntity imp) {
                    ImpostorManager.tryBoxSwarmContainment(serverLevel, sp, stack, imp);
                    return InteractionResultHolder.success(stack);
                }
                LivingEntity candLiving = EntityUtils.unwrapLiving(cand);
                if (candLiving != null && MimicryCapabilityProvider.get(candLiving).map(IMimicryCapability::isShell).orElse(false)) {
                    ImpostorManager.tryBoxSwarmContainment(serverLevel, sp, stack, candLiving);
                    return InteractionResultHolder.success(stack);
                }
            }

            // 3. Check aimed bound host (mob/boss/player carrying the floating Sword of Kindness) OR Stage 3 Ascension Countdown
            LivingEntity aimedHost = null;
            LivingEntity aimedAscendTarget = null;
            LivingEntity aimedMadubiaoHost = null;
            double bestHostDist = Double.MAX_VALUE;
            double bestAscendDist = Double.MAX_VALUE;
            Vec3 reachEnd = eye.add(look.scale(6.0));
            for (Entity candidate : serverLevel.getEntities(sp, sp.getBoundingBox().expandTowards(look.scale(6.0)).inflate(1.2))) {
                LivingEntity living = EntityUtils.unwrapLiving(candidate);
                if (living == null || living == sp || !living.isAlive()) {
                    continue;
                }
                if (candidate.getBoundingBox().inflate(0.55).clip(eye, reachEnd).isEmpty()) {
                    continue;
                }
                boolean isHost = KindnessCapabilityProvider.get(living).map(IKindnessCapability::isSwordHost).orElse(false);
                if (isHost) {
                    double d = living.distanceToSqr(sp);
                    if (d < bestHostDist) {
                        bestHostDist = d;
                        aimedHost = living;
                    }
                } else if (com.abovethememe.core.kindness.KindnessStageHandler.isAscensionInterruptible(living)) {
                    double d = living.distanceToSqr(sp);
                    if (d < bestAscendDist) {
                        bestAscendDist = d;
                        aimedAscendTarget = living;
                    }
                } else if (aimedMadubiaoHost == null
                        && MadubiaoCapabilityProvider.get(living).map(IMadubiaoCapability::hasBadge).orElse(false)) {
                    aimedMadubiaoHost = living;
                }
            }
            if (aimedHost != null) {
                IKindnessCapability hostCap = KindnessCapabilityProvider.get(aimedHost).orElse(null);
                if (hostCap != null && com.abovethememe.core.kindness.KindnessStageHandler.isAscensionInterruptible(aimedHost)) {
                    com.abovethememe.core.kindness.KindnessStageHandler.interruptAscension(serverLevel, aimedHost, hostCap);
                }
                if (KindnessManager.containSwordFromHost(serverLevel, aimedHost)) {
                    sealKindnessSword(stack);
                    sp.displayClientMessage(Component.translatable(
                            "message." + AboveTheMemeMod.MOD_ID + ".containment.sealed_from_host",
                            aimedHost.getDisplayName()).withStyle(ChatFormatting.AQUA), true);
                    return InteractionResultHolder.success(stack);
                }
            }
            if (aimedAscendTarget != null) {
                IKindnessCapability targetCap = KindnessCapabilityProvider.get(aimedAscendTarget).orElse(null);
                if (targetCap != null && com.abovethememe.core.kindness.KindnessStageHandler.interruptAscension(
                        serverLevel, aimedAscendTarget, targetCap)) {
                    sp.displayClientMessage(Component.translatable(
                            "message." + AboveTheMemeMod.MOD_ID + ".kindness.ascension_interrupted")
                            .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
                    return InteractionResultHolder.success(stack);
                }
            }

            // 4. Player's own bound Sword of Kindness / active Stage 3 Ascension Countdown
            boolean selfAscensionInterrupted = false;
            if (com.abovethememe.core.kindness.KindnessStageHandler.isAscensionInterruptible(sp)) {
                IKindnessCapability selfCap = KindnessCapabilityProvider.get(sp).orElse(null);
                if (selfCap != null) {
                    selfAscensionInterrupted = com.abovethememe.core.kindness.KindnessStageHandler.interruptAscension(
                            serverLevel, sp, selfCap);
                }
            }
            if (KindnessManager.containSwordFromPlayer(sp)) {
                sealKindnessSword(stack);
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.sealed")
                        .withStyle(ChatFormatting.AQUA), true);
                return InteractionResultHolder.success(stack);
            }
            if (selfAscensionInterrupted) {
                return InteractionResultHolder.success(stack);
            }

            // 5. Fallback to inventory Madubiao badge, Abyssal Soil, or Bitter Potato (skip when sneaking to activate Silent Anchor)
            if (!sp.isShiftKeyDown()) {
                for (int i = 0; i < sp.getInventory().getContainerSize(); i++) {
                    ItemStack inv = sp.getInventory().getItem(i);
                    if (inv.getItem() instanceof MadubiaoBadgeItem) {
                        inv.shrink(1);
                        sealMadubiao(stack);
                        MadubiaoWorldData.get(serverLevel.getServer()).setContained();
                        serverLevel.sendParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1.0, sp.getZ(), 18, 0.3, 0.4, 0.3, 0.04);
                        serverLevel.playSound(null, sp.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.35f);
                        sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.sealed_madubiao")
                                .withStyle(ChatFormatting.AQUA), true);
                        return InteractionResultHolder.success(stack);
                    }
                    if (inv.getItem() instanceof AbyssalSoilItem) {
                        inv.shrink(1);
                        ImpostorManager.containViaAbyssalSoil(serverLevel, sp, stack);
                        return InteractionResultHolder.success(stack);
                    }
                    if (inv.getItem() instanceof BitterPotatoItem bpItem) {
                        int cookStage = bpItem.getCookStage();
                        inv.shrink(1);
                        sealBitterPotato(stack, cookStage);
                        BitterPotatoWorldData.get(serverLevel.getServer()).setContained();
                        serverLevel.sendParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1.0, sp.getZ(), 18, 0.3, 0.4, 0.3, 0.04);
                        serverLevel.playSound(null, sp.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.35f);
                        sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.sealed_bitter_potato")
                                .withStyle(ChatFormatting.AQUA), true);
                        return InteractionResultHolder.success(stack);
                    }
                }
            }

            // 6. Hint for attached Madubiao host, MEME-007 Silent Anchor, or Concept Knife/Brush rejection
            if (aimedMadubiaoHost != null) {
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.yank_madubiao_first")
                        .withStyle(ChatFormatting.GOLD), true);
                return InteractionResultHolder.pass(stack);
            }
            if (sp.isShiftKeyDown()
                    && (!ImpostorWorldData.get(serverLevel.getServer()).isContained()
                            || ImpostorManager.countActiveImpostors(serverLevel.getServer()) > 0)
                    && ImpostorManager.activateSilentAnchor(serverLevel, sp, sp.blockPosition())) {
                return InteractionResultHolder.success(stack);
            }
            InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            boolean hasAuthorBrush = sp.getItemInHand(otherHand).getItem() instanceof AuthorBrushItem
                    || sp.getInventory().items.stream().anyMatch(s -> s.getItem() instanceof AuthorBrushItem)
                    || !serverLevel.getEntitiesOfClass(ItemEntity.class, box,
                            ie -> ie.isAlive() && ie.getItem().getItem() instanceof AuthorBrushItem
                                    && ie.getBoundingBox().inflate(0.55).clip(eye, eye.add(look.scale(5.5))).isPresent()).isEmpty();
            if (hasAuthorBrush) {
                Vec3 inkPos = eye.add(look.scale(1.1));
                serverLevel.sendParticles(ParticleTypes.SQUID_INK, inkPos.x, inkPos.y, inkPos.z, 26, 0.32, 0.32, 0.32, 0.08);
                serverLevel.sendParticles(ParticleTypes.END_ROD, inkPos.x, inkPos.y, inkPos.z, 8, 0.25, 0.25, 0.25, 0.04);
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 0.85f, 0.75f);
                sp.getCooldowns().addCooldown(this, 20);
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.reject_author_brush")
                        .withStyle(ChatFormatting.DARK_RED), true);
                return InteractionResultHolder.fail(stack);
            }
            boolean hasConceptKnife = ConceptBladeAttachment.isConceptBlade(sp.getItemInHand(otherHand))
                    || sp.getInventory().items.stream().anyMatch(ConceptBladeAttachment::isConceptBlade);
            if (hasConceptKnife) {
                Vec3 sparkPos = eye.add(look.scale(1.1));
                serverLevel.sendParticles(ParticleTypes.PORTAL, sparkPos.x, sparkPos.y, sparkPos.z, 24, 0.3, 0.3, 0.3, 0.12);
                serverLevel.sendParticles(ParticleTypes.END_ROD, sparkPos.x, sparkPos.y, sparkPos.z, 10, 0.25, 0.25, 0.25, 0.05);
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.45f, 1.6f);
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 0.75f);
                sp.getCooldowns().addCooldown(this, 20);
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.reject_concept_knife")
                        .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                return InteractionResultHolder.fail(stack);
            }
            sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.empty")
                    .withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.pass(stack);
        } else if (SEALED_AIMU.equals(sealedType)) {
            if (sp.isShiftKeyDown()) {
                com.abovethememe.core.anomaly.Reliquary.inspect(sp,stack);
                return InteractionResultHolder.success(stack);
            }
            var patch=AimuTattoo.unpack(stack);
            if (patch.isEmpty()) return InteractionResultHolder.fail(stack);
            AimuTattoo.returnPatch(sp,patch);
            sp.getCooldowns().addCooldown(this,16);
            serverLevel.playSound(null,sp.blockPosition(),AimuTattoo.PEEL.get(),SoundSource.PLAYERS,.6f,.8f);
            return InteractionResultHolder.success(stack);
        } else if (SEALED_DAYUN.equals(sealedType)) {
            DayunWorldData dData = DayunWorldData.get(serverLevel.getServer());
            if (!dData.isContained() && !sp.getAbilities().instabuild) {
                clearSeal(stack);
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.5f);
                sp.displayClientMessage(Component.literal("✦ 当前世界已存在活跃的 OOB-大运，重复收容投影已消散。")
                        .withStyle(ChatFormatting.GOLD), true);
                return InteractionResultHolder.fail(stack);
            }
            if (sp.isShiftKeyDown()) {
                Vec3 ahead = sp.position().add(sp.getLookAngle().normalize().scale(2.5));
                if (DayunManager.releaseWildFlatFromBox(serverLevel, sp, ahead)==null)
                    return InteractionResultHolder.fail(stack);
            } else if (!DayunManager.spawnBlindSpotTruck(serverLevel, sp, dData)) {
                sp.displayClientMessage(Component.literal("背后没有足够宽的车道，封印保留。"),true);
                return InteractionResultHolder.fail(stack);
            }
            clearSeal(stack);
            sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID +
                    (sp.isShiftKeyDown()?".containment.released_dayun":".containment.released_truck"))
                    .withStyle(ChatFormatting.GOLD), true);
            return InteractionResultHolder.success(stack);
        } else if (SEALED_IMPOSTOR.equals(sealedType)) {
            ImpostorWorldData iData = ImpostorWorldData.get(serverLevel.getServer());
            if (!iData.isContained() && !sp.getAbilities().instabuild) {
                clearSeal(stack);
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.5f);
                sp.displayClientMessage(Component.literal("✦ 当前世界已存在游荡的 OOB-伪人集群，重复收容投影已消散。")
                        .withStyle(ChatFormatting.GOLD), true);
                return InteractionResultHolder.fail(stack);
            }
            if (sp.isShiftKeyDown()) {
                int releaseCount = Math.max(2, Math.min(4, getSealedImpostorCount(stack)));
                clearSeal(stack);
                ImpostorManager.spawnImpostorWaveNear(serverLevel, sp, releaseCount);
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 0.7f, 0.6f);
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.released_impostor")
                        .withStyle(ChatFormatting.GRAY), true);
            } else {
                clearSeal(stack);
                ItemStack soil = new ItemStack(ModItems.ABYSSAL_SOIL.get());
                if (!sp.getInventory().add(soil)) {
                    sp.drop(soil, false);
                }
                iData.setContained(false, 0);
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.85f, 1.15f);
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.released_impostor_soil")
                        .withStyle(ChatFormatting.DARK_PURPLE), true);
            }
            return InteractionResultHolder.success(stack);
        } else if (SEALED_MADUBIAO.equals(sealedType)) {
            MadubiaoWorldData mData = MadubiaoWorldData.get(serverLevel.getServer());
            if (mData.getState() != MadubiaoWorldData.AnomalyState.CONTAINED && !sp.getAbilities().instabuild) {
                clearSeal(stack);
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.5f);
                sp.displayClientMessage(Component.translatable(
                        "message." + AboveTheMemeMod.MOD_ID + ".containment.unique_already_exists_named",
                        ModItems.MADUBIAO_BADGE.get().getDescription())
                        .withStyle(ChatFormatting.GOLD), true);
                return InteractionResultHolder.fail(stack);
            }
            clearSeal(stack);
            if (sp.isShiftKeyDown()) {
                mData.setWandering(serverLevel.getGameTime() + 20L);
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.HORSE_ANGRY, SoundSource.NEUTRAL, 0.9f, 0.75f);
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.released_madubiao_wild")
                        .withStyle(ChatFormatting.GOLD), true);
            } else {
                ItemStack badge = MadubiaoBadgeItem.createFresh();
                if (!sp.getInventory().add(badge)) {
                    sp.drop(badge, false);
                }
                mData.setHeldAsItem();
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.85f, 1.3f);
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.released_madubiao_hand")
                        .withStyle(ChatFormatting.GOLD), true);
            }
            return InteractionResultHolder.success(stack);
        } else if (SEALED_BITTER_POTATO.equals(sealedType)) {
            BitterPotatoWorldData bpData = BitterPotatoWorldData.get(serverLevel.getServer());
            if (bpData.getState() != BitterPotatoWorldData.PotatoState.CONTAINED && !sp.getAbilities().instabuild) {
                clearSeal(stack);
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.5f);
                sp.displayClientMessage(Component.translatable(
                        "message." + AboveTheMemeMod.MOD_ID + ".containment.unique_already_exists_named",
                        ModItems.BITTER_POTATO.get().getDescription())
                        .withStyle(ChatFormatting.GOLD), true);
                return InteractionResultHolder.fail(stack);
            }
            int cookStage = getSealedBitterCookStage(stack);
            clearSeal(stack);
            if (sp.isShiftKeyDown()) {
                bpData.seekFrom(serverLevel, sp.blockPosition(), 20L);
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.GHAST_AMBIENT, SoundSource.AMBIENT, 0.4f, 0.6f);
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.released_bitter_potato_wild")
                        .withStyle(ChatFormatting.GRAY), true);
            } else {
                Item potatoItem = switch (cookStage) {
                    case 1 -> ModItems.COOKED_BITTER_POTATO.get();
                    case 2 -> ModItems.CHARRED_BITTER_POTATO.get();
                    default -> ModItems.BITTER_POTATO.get();
                };
                ItemStack potato = new ItemStack(potatoItem);
                if (!sp.getInventory().add(potato)) {
                    sp.drop(potato, false);
                }
                bpData.setActiveItem();
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.85f, 1.2f);
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.released_bitter_potato_hand")
                        .withStyle(ChatFormatting.GRAY), true);
            }
            return InteractionResultHolder.success(stack);
        } else {
            KindnessWorldData worldData = KindnessWorldData.get(serverLevel.getServer());
            if (ServerConfig.UNIQUE_WORLD_SWORD.get()
                    && worldData.getState() != KindnessWorldData.SwordState.CONTAINED
                    && !sp.getAbilities().instabuild) {
                clearSeal(stack);
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.5f);
                sp.displayClientMessage(Component.translatable(
                        "message." + AboveTheMemeMod.MOD_ID + ".containment.unique_already_exists")
                        .withStyle(ChatFormatting.GOLD), true);
                return InteractionResultHolder.fail(stack);
            }
            BlockPos dropPos = sp.blockPosition().relative(sp.getDirection(), 2);
            clearSeal(stack);
            KindnessManager.releaseSwordFromBox(serverLevel, sp, dropPos);
            sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.released")
                    .withStyle(ChatFormatting.GOLD), true);
            return InteractionResultHolder.success(stack);
        }
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack stack, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess access) {
        if (action == ClickAction.SECONDARY && !isSealed(stack)) {
            if (other.getItem() instanceof DragonSpineItem) {
                if (!slot.allowModification(player)) return false;
                if (!player.level().isClientSide || player.getAbilities().instabuild) return sealSpine(stack,other);
                return true;
            }
            if (other.getItem() instanceof AimuTattooItem) {
                if (!slot.allowModification(player)) return false;
                if (!player.level().isClientSide || player.getAbilities().instabuild) return AimuTattoo.seal(stack,other);
                return true;
            }
            if (other.getItem() instanceof KindnessSwordItem) {
                ItemStack knife = ConceptBladeAttachment.storedBlade(other);
                if (ConceptBladeAttachment.isAttached(other)
                        && (knife.isEmpty() || !slot.allowModification(player))) return false;
                if (!player.level().isClientSide || player.getAbilities().instabuild) {
                    if (!knife.isEmpty() && !access.set(knife)) return false;
                    sealKindnessSword(stack);
                    if (knife.isEmpty()) other.shrink(1);
                }
                if (player.level().isClientSide && player.getAbilities().instabuild) {
                    ModNetwork.sendToServer(new CreativeSealContainmentPacket(
                            CreativeSealContainmentPacket.AnomalyType.KINDNESS));
                } else if (!player.level().isClientSide && player.level() instanceof ServerLevel sl) {
                    if (KindnessManager.isBoundBySword(player) && player instanceof ServerPlayer sp) {
                        KindnessManager.containSwordFromPlayer(sp);
                    } else {
                        KindnessManager.unbindPreviousWorldSwordHolder(sl.getServer(), null);
                    }
                    KindnessWorldData.get(sl.getServer()).setContained();
                    sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.35f);
                    if (player instanceof ServerPlayer sp) {
                        sp.displayClientMessage(Component.translatable(
                                "message." + AboveTheMemeMod.MOD_ID + ".containment.sealed")
                                .withStyle(ChatFormatting.AQUA), true);
                    }
                }
                return true;
            }
            if (other.getItem() instanceof MadubiaoBadgeItem) {
                if (!player.level().isClientSide || player.getAbilities().instabuild) {
                    sealMadubiao(stack);
                    other.shrink(1);
                }
                if (player.level().isClientSide && player.getAbilities().instabuild) {
                    ModNetwork.sendToServer(new CreativeSealContainmentPacket(
                            CreativeSealContainmentPacket.AnomalyType.MADUBIAO));
                } else if (!player.level().isClientSide && player.level() instanceof ServerLevel sl) {
                    MadubiaoWorldData.get(sl.getServer()).setContained();
                    sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.35f);
                    if (player instanceof ServerPlayer sp) {
                        sp.displayClientMessage(Component.translatable(
                                "message." + AboveTheMemeMod.MOD_ID + ".containment.sealed_madubiao")
                                .withStyle(ChatFormatting.AQUA), true);
                    }
                }
                return true;
            }
            if (other.getItem() instanceof BitterPotatoItem bpItem) {
                if (!player.level().isClientSide || player.getAbilities().instabuild) {
                    sealBitterPotato(stack, bpItem.getCookStage());
                    other.shrink(1);
                }
                if (player.level().isClientSide && player.getAbilities().instabuild) {
                    ModNetwork.sendToServer(new CreativeSealContainmentPacket(
                            CreativeSealContainmentPacket.AnomalyType.BITTER_POTATO));
                } else if (!player.level().isClientSide && player.level() instanceof ServerLevel sl) {
                    BitterPotatoWorldData.get(sl.getServer()).setContained();
                    sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.35f);
                    if (player instanceof ServerPlayer sp) {
                        sp.displayClientMessage(Component.translatable(
                                "message." + AboveTheMemeMod.MOD_ID + ".containment.sealed_bitter_potato")
                                .withStyle(ChatFormatting.AQUA), true);
                    }
                }
                return true;
            }
            if (other.getItem() instanceof AbyssalSoilItem) {
                if (player.level().isClientSide && player.getAbilities().instabuild) {
                    sealImpostor(stack, 5);
                    other.shrink(1);
                    ModNetwork.sendToServer(new CreativeSealContainmentPacket(
                            CreativeSealContainmentPacket.AnomalyType.IMPOSTOR_SOIL));
                } else if (!player.level().isClientSide && player instanceof ServerPlayer sp && player.level() instanceof ServerLevel sl) {
                    other.shrink(1);
                    ImpostorManager.containViaAbyssalSoil(sl, sp, stack, true);
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (!level.isClientSide && entity instanceof ServerPlayer sp && level instanceof ServerLevel sl) {
            String sealed = getSealedType(stack);
            if (Loan.lent(stack)) return;
            if (SEALED_BITTER_POTATO.equals(sealed) && (sp.tickCount + slotId) % 20 == 0
                    && (sp.tickCount+slotId) % BitterPotatoManager.heartbeatPeriod(sp)==0) {
                sl.playSound(null, sp.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 0.22f, 1.25f);
                if (isSelected && sl.random.nextFloat() < 0.35f) {
                    sp.displayClientMessage(Component.translatable(
                            "message." + AboveTheMemeMod.MOD_ID + ".containment.bitter_heartbeat")
                            .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
                }
            } else if (SEALED_IMPOSTOR.equals(sealed)) {
                int mod = (sp.tickCount + slotId * 17) % 280;
                if (mod == 0 || mod == 6 || mod == 12) {
                    sl.playSound(null, sp.blockPosition(), SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 0.16f, 0.52f);
                }
            }
        }
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return isSealed(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        String sealedType = getSealedType(stack);
        if (Loan.lent(stack)) return;
        if (isSealed(stack) && !SEALED_DAYUN.equals(sealedType))
            tooltip.add(Component.translatable("tooltip.abovethememe.containment_box.inspect").withStyle(ChatFormatting.GOLD));
        if (SEALED_IMPOSTOR.equals(sealedType)) {
            tooltip.add(Component.translatable(
                    "tooltip." + AboveTheMemeMod.MOD_ID + ".containment_box.sealed_impostor",
                    getSealedImpostorCount(stack)).withStyle(ChatFormatting.AQUA));
            return;
        }
        String key = switch (sealedType) {
            case SEALED_KINDNESS -> "tooltip." + AboveTheMemeMod.MOD_ID + ".containment_box.sealed";
            case "nietzsche_finger" -> "item.abovethememe.nietzsche_finger";
            case SEALED_SPINE -> "item.abovethememe.dragon_spine";
            case com.abovethememe.core.egg.EggBond.SEALED -> "tooltip.abovethememe.containment_box.sealed_eggs";
            case SEALED_AIMU -> "tooltip.abovethememe.containment_box.sealed_aimu";
            case SEALED_MADUBIAO -> "tooltip." + AboveTheMemeMod.MOD_ID + ".containment_box.sealed_madubiao";
            case SEALED_BITTER_POTATO -> "tooltip." + AboveTheMemeMod.MOD_ID + ".containment_box.sealed_bitter_potato";
            case SEALED_DAYUN -> "tooltip." + AboveTheMemeMod.MOD_ID + ".containment_box.sealed_dayun";
            default -> "tooltip." + AboveTheMemeMod.MOD_ID + ".containment_box.empty";
        };
        tooltip.add(Component.translatable(key).withStyle(!sealedType.isEmpty() ? ChatFormatting.AQUA : ChatFormatting.GRAY));
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide && entity.level() instanceof ServerLevel sl && !entity.isRemoved() && isSealed(stack)) {
            if (entity.getY() <= sl.getMinBuildHeight() - 16) {
                handleSealedBoxDestroyed(sl, stack, entity.blockPosition());
                entity.discard();
                return true;
            }
        }
        return false;
    }

    @Override
    public void onDestroyed(ItemEntity itemEntity, net.minecraft.world.damagesource.DamageSource damageSource) {
        if (!itemEntity.level().isClientSide && itemEntity.level() instanceof ServerLevel sl) {
            handleSealedBoxDestroyed(sl, itemEntity.getItem(), itemEntity.blockPosition());
        }
    }

    public static void handleSealedBoxDestroyed(ServerLevel sl, ItemStack stack) {
        handleSealedBoxDestroyed(sl, stack, sl != null ? sl.getSharedSpawnPos() : BlockPos.ZERO);
    }

    public static void handleSealedBoxDestroyed(ServerLevel sl, ItemStack stack, BlockPos pos) {
        String sealedType = getSealedType(stack);
        if (sealedType.isEmpty()) {
            return;
        }
        if (Loan.foreign(sl,stack)) {
            clearSeal(stack);
            return;
        }
        Loan.recall(sl,stack);
        if (SEALED_SPINE.equals(sealedType)) {
            ItemStack spine=openSpine(stack);
            if (!spine.isEmpty()) net.minecraft.world.Containers.dropItemStack(sl,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,spine);
            return;
        }
        clearSeal(stack);
        if (SEALED_KINDNESS.equals(sealedType)) {
            KindnessWorldData kw = KindnessWorldData.get(sl.getServer());
            if (kw.getState() == KindnessWorldData.SwordState.CONTAINED) {
                kw.setDormant();
            }
        } else if (SEALED_MADUBIAO.equals(sealedType)) {
            MadubiaoWorldData mw = MadubiaoWorldData.get(sl.getServer());
            if (mw.getState() == MadubiaoWorldData.AnomalyState.CONTAINED) {
                net.minecraft.server.level.ServerLevel ow = sl.getServer() != null ? sl.getServer().overworld() : null;
                mw.setWandering((ow != null ? ow.getGameTime() : sl.getGameTime()) + ServerConfig.MADUBIAO_SPROUT_INTERVAL_TICKS.get());
            }
        } else if (SEALED_BITTER_POTATO.equals(sealedType)) {
            BitterPotatoWorldData bw = BitterPotatoWorldData.get(sl.getServer());
            if (bw.getState() == BitterPotatoWorldData.PotatoState.CONTAINED) {
                bw.setActiveItem();
                BitterPotatoManager.handleDestroyedOrBurned(sl, pos, true);
            }
        } else if (SEALED_DAYUN.equals(sealedType)) {
            DayunWorldData dw = DayunWorldData.get(sl.getServer());
            if (dw.isContained()) {
                dw.setContained(false);
                dw.setNextTriggerTick(sl.getGameTime() + 120L);
            }
        } else if (SEALED_IMPOSTOR.equals(sealedType)) {
            ImpostorWorldData iw = ImpostorWorldData.get(sl.getServer());
            if (iw.isContained()) {
                iw.setContained(false, 0);
                iw.setNextWaveTick(sl.getGameTime() + 120L);
            }
        }
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
    public static final class Events {
        @SubscribeEvent
        public static void onItemExpire(ItemExpireEvent event) {
            ItemEntity ent = event.getEntity();
            if (ent.level() instanceof ServerLevel sl && ent.getItem().getItem() instanceof ContainmentBoxItem
                    && isSealed(ent.getItem())) {
                handleSealedBoxDestroyed(sl, ent.getItem(), ent.blockPosition());
            }
        }

        @SubscribeEvent
        public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
            if (event.getLevel() instanceof ServerLevel sl
                    && event.getEntity() instanceof ItemEntity ent
                    && ent.getItem().getItem() instanceof ContainmentBoxItem
                    && isSealed(ent.getItem())
                    && ent.getRemovalReason() == Entity.RemovalReason.KILLED) {
                handleSealedBoxDestroyed(sl, ent.getItem(), ent.blockPosition());
            }
        }
    }
}
