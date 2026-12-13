package com.abovethememe.item;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.bitter.BitterPotatoManager;
import com.abovethememe.network.CreativeSealContainmentPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.world.BitterPotatoWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * MEME-004: OOB-Bitter Potato (苦闷马铃薯).
 * - Unnaturally dry (hydrophobic, floats untouched by water).
 * - Unbreakable / un-cullable: burning to ash, destroying, or eating regrows it in nearby potato crop roots.
 * - Eating inflicts fatal, progressive melancholy (reversible until 100%, then irreversible until death).
 */
public class BitterPotatoItem extends Item {
    private static final FoodProperties BITTER_FOOD = new FoodProperties.Builder()
            .nutrition(1)
            .saturationModifier(0.1f)
            .alwaysEdible()
            .build();

    private final int cookStage; // 0 = raw, 1 = cooked, 2 = charred

    public BitterPotatoItem(int cookStage) {
        super(new Properties().stacksTo(1).rarity(Rarity.UNCOMMON).food(BITTER_FOOD));
        this.cookStage = cookStage;
    }

    public int getCookStage() {
        return cookStage;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity livingEntity) {
        if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
            BitterPotatoManager.onEatenBy(serverLevel, livingEntity, cookStage);
        }
        return super.finishUsingItem(stack, level, livingEntity);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (target == player || !target.isAlive()) {
            return InteractionResult.PASS;
        }
        if (target instanceof Player tp && tp.isSpectator()) {
            return InteractionResult.CONSUME;
        }
        if (player.level().isClientSide || !(player.level() instanceof ServerLevel sl)) {
            return InteractionResult.sidedSuccess(player.level().isClientSide);
        }
        if (!BitterPotatoManager.isEligibleTarget(target)) {
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("✦ 目标无法食用苦闷马铃薯！").withStyle(ChatFormatting.RED), true);
            }
            return InteractionResult.CONSUME;
        }
        if (player instanceof ServerPlayer sp
                && !com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.canConceptKnifeCut(sp, target)) {
            sp.displayClientMessage(Component.literal("✦ 目标处于受保护或关PvP状态，无法投喂！").withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }
        BitterPotatoManager.onEatenBy(sl, target, cookStage);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        sl.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 0.85f, 0.72f);
        sl.sendParticles(ParticleTypes.FALLING_WATER, target.getX(), target.getY() + target.getBbHeight() * 0.8, target.getZ(),
                8, 0.25, 0.25, 0.25, 0.02);
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".bitter_potato.fed",
                    target.getDisplayName()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (level.isClientSide || !(entity instanceof ServerPlayer sp) || !(level instanceof ServerLevel sl)) {
            return;
        }
        boolean heldInHand = isSelected || sp.getOffhandItem() == stack;
        if (!sp.isSpectator() && heldInHand) {
            if (sp.tickCount % 40 == 0) {
                sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0, true, false, false));
                sl.sendParticles(ParticleTypes.ASH, sp.getX(), sp.getY() + 1.1, sp.getZ(), 2, 0.25, 0.25, 0.25, 0.01);
            }
            if (sp.tickCount % 120 == 0) {
                sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".bitter_potato.touch_sorrow")
                        .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
                BitterPotatoManager.playFaintWeepAt(sl, sp.getX(), sp.getEyeY(), sp.getZ(), 0.25f);
            }
        }
        if (sl.isNight() && (sp.tickCount + slotId * 37) % 240 == 0) {
            BitterPotatoManager.playFaintWeepAt(sl, sp.getX(), sp.getY() + 1.0, sp.getZ(), 0.18f);
        }
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        Level level = entity.level();
        BlockState state = level.getBlockState(entity.blockPosition());
        // Hydrophobic: floats bone-dry on top of water without absorbing a single drop
        if (entity.isInWater() || level.getFluidState(entity.blockPosition()).is(FluidTags.WATER)) {
            Vec3 d = entity.getDeltaMovement();
            entity.setDeltaMovement(d.x * 0.96, Math.max(d.y, 0.055), d.z * 0.96);
            if (!level.isClientSide && level instanceof ServerLevel sl && entity.tickCount % 12 == 0) {
                sl.sendParticles(ParticleTypes.ASH, entity.getX(), entity.getY() + 0.25, entity.getZ(),
                        2, 0.14, 0.05, 0.14, 0.01);
            }
        }
        if (!level.isClientSide && level instanceof ServerLevel sl) {
            boolean burningOrVoid = entity.isOnFire()
                    || entity.isInLava()
                    || state.is(BlockTags.FIRE)
                    || (state.is(BlockTags.CAMPFIRES) && state.getOptionalValue(CampfireBlock.LIT).orElse(false))
                    || entity.getY() < level.getMinBuildHeight() - 16;
            if (burningOrVoid) {
                BitterPotatoManager.handleDestroyedOrBurned(sl, entity.blockPosition(), true);
                entity.discard();
                return true;
            }
            if (sl.isNight() && entity.tickCount % 180 == 0) {
                sl.sendParticles(ParticleTypes.FALLING_WATER, entity.getX(), entity.getY() + 0.35, entity.getZ(),
                        3, 0.12, 0.1, 0.12, 0.01);
                BitterPotatoManager.playFaintWeepAt(sl, entity.getX(), entity.getY() + 0.35, entity.getZ(), 0.26f);
            }
        }
        return false;
    }

    @Override
    public void onDestroyed(ItemEntity itemEntity, DamageSource damageSource) {
        if (!itemEntity.level().isClientSide && itemEntity.level() instanceof ServerLevel sl) {
            BitterPotatoManager.handlePotatoItemDestroyed(sl, itemEntity.blockPosition());
        }
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack stack, Slot slot, ClickAction action, Player player) {
        if (action == ClickAction.SECONDARY) {
            ItemStack other = slot.getItem();
            if (other.getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(other)) {
                if (!player.level().isClientSide || player.getAbilities().instabuild) {
                    ContainmentBoxItem.sealBitterPotato(other, cookStage);
                    stack.shrink(1);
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
        }
        return false;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack stack, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess access) {
        if (action == ClickAction.SECONDARY && other.getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(other)) {
            if (!player.level().isClientSide || player.getAbilities().instabuild) {
                ContainmentBoxItem.sealBitterPotato(other, cookStage);
                stack.shrink(1);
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
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        String stateKey = switch (cookStage) {
            case 1 -> "tooltip." + AboveTheMemeMod.MOD_ID + ".bitter_potato.stage_cooked";
            case 2 -> "tooltip." + AboveTheMemeMod.MOD_ID + ".bitter_potato.stage_charred";
            default -> "tooltip." + AboveTheMemeMod.MOD_ID + ".bitter_potato.stage_raw";
        };
        tooltip.add(Component.translatable(stateKey).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".bitter_potato.desc")
                .withStyle(ChatFormatting.RED));
    }
}
