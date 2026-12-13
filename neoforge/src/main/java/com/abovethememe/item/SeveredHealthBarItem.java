package com.abovethememe.item;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptSight;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class SeveredHealthBarItem extends Item {
    public static final double UNLIMITED_HP_CAP = 1.0E30D;
    public static final UUID BONUS_HP_UUID = UUID.fromString("4d66b3a1-9870-4c91-b03e-52f9f8e1a201");
    public static final String TAG_EXPIRE_TICK = "abovethememe:health_bar_expire";
    public static final String TAG_SEVERED_HP = "severed_hp";
    public static final String TAG_SOURCE_NAME = "source_name";
    public static final String TAG_SOURCE_MAX_HP = "source_max_hp";
    public static final String TAG_BAR_COLOR = "bar_color";

    public SeveredHealthBarItem() {
        super(new Properties().stacksTo(16).rarity(Rarity.RARE));
    }

    /** Both panel preview and settlement use current HP. Never mint a whole point from a fraction. */
    public static float previewCut(float currentHp, float fraction) {
        if (!Float.isFinite(currentHp) || !Float.isFinite(fraction) || currentHp <= 0) return 0;
        if (fraction >= 0.99f) return currentHp;
        return Math.min(currentHp, Math.max(1.0f, currentHp * Math.max(0.05f, fraction)));
    }

    private static float validAmount(float hp) {
        return Float.isFinite(hp) && hp > 0 ? hp : 1.0f;
    }

    public static ItemStack create(String sourceName, float severedHp, float sourceMaxHp, int barColor) {
        ItemStack stack = new ItemStack(com.abovethememe.registry.ModItems.SEVERED_HEALTH_BAR.get());
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        tag.putFloat(TAG_SEVERED_HP, validAmount(severedHp));
        tag.putFloat(TAG_SOURCE_MAX_HP, Math.max(validAmount(severedHp), validAmount(sourceMaxHp)));
        tag.putInt(TAG_BAR_COLOR, barColor & 0xFFFFFF);
        return stack;
    }

    public static float getSeveredHp(ItemStack stack) {
        if (StackData.hasTag(stack) && StackData.getTag(stack).contains(TAG_SEVERED_HP)) {
            return validAmount(StackData.getTag(stack).getFloat(TAG_SEVERED_HP));
        }
        return 10.0f;
    }

    public static String getSourceName(ItemStack stack) {
        return StackData.hasTag(stack) ? StackData.getTag(stack).getString(TAG_SOURCE_NAME) : "";
    }

    public static float getSourceMaxHp(ItemStack stack) {
        if (StackData.hasTag(stack) && StackData.getTag(stack).contains(TAG_SOURCE_MAX_HP)) {
            return Math.max(getSeveredHp(stack), StackData.getTag(stack).getFloat(TAG_SOURCE_MAX_HP));
        }
        return Math.max(20.0f, getSeveredHp(stack) * 2.0f);
    }

    public static int getBarColorRgb(ItemStack stack) {
        if (StackData.hasTag(stack) && StackData.getTag(stack).contains(TAG_BAR_COLOR)) {
            return StackData.getTag(stack).getInt(TAG_BAR_COLOR) & 0xFFFFFF;
        }
        return 0xDD1144;
    }

    private static String formatHp(float hp) {
        return String.format(Locale.ROOT, "%.1f", hp);
    }

    @Override
    public Component getName(ItemStack stack) {
        String source = getSourceName(stack);
        if (!source.isEmpty()) {
            return Component.translatable("item." + AboveTheMemeMod.MOD_ID + ".severed_health_bar.named",
                    source, formatHp(getSeveredHp(stack)));
        }
        return super.getName(stack);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        float ratio = getSeveredHp(stack) / Math.max(1.0f, getSourceMaxHp(stack));
        return Math.max(1, Math.min(13, Math.round(13.0f * ratio)));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return getBarColorRgb(stack);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide || !(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        float gainHp = getSeveredHp(stack);
        AttributeInstance attr = sp.getAttribute(Attributes.MAX_HEALTH);
        if (attr != null) {
            double currentBonus = 0.0;
            AttributeModifier existing = Port.getModifier(attr, BONUS_HP_UUID);
            if (existing != null) {
                currentBonus = existing.amount();
                Port.removeModifier(attr, BONUS_HP_UUID);
            }
            double nextBonus = Math.min(UNLIMITED_HP_CAP, currentBonus + gainHp);
            attr.addPermanentModifier(Port.modifier(BONUS_HP_UUID, "Severed Health Bar Feast", nextBonus, AttributeModifier.Operation.ADD_VALUE));
            sp.heal(gainHp);
            sp.getPersistentData().remove(TAG_EXPIRE_TICK);
            ConceptSight.particles(sl, ParticleTypes.HEART, sp.getX(), sp.getY() + 1.2, sp.getZ(), 10, 0.4, 0.4, 0.4, 0.05);
            sl.playSound(null, sp.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 1.0f, 1.1f);
            ConceptSight.tell(sp, Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".health_bar.consumed",
                    formatHp((float) nextBonus)).withStyle(ChatFormatting.RED), true);
        }

        if (!sp.isCreative()) {
            stack.shrink(1);
        }
        return InteractionResultHolder.success(stack);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!target.isAlive() || (target instanceof Player tp && tp.isSpectator())) {
            return InteractionResult.CONSUME;
        }
        if (player.level().isClientSide || !(player.level() instanceof ServerLevel sl)) {
            return InteractionResult.sidedSuccess(player.level().isClientSide);
        }
        float gainHp = getSeveredHp(stack);
        float restoredCut = com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.restoreHealthBarCut(target, gainHp);
        float leftover = gainHp - restoredCut;
        if (leftover > 0.05f) {
            AttributeInstance attr = target.getAttribute(Attributes.MAX_HEALTH);
            if (attr != null) {
                double currentBonus = 0.0;
                AttributeModifier existing = Port.getModifier(attr, BONUS_HP_UUID);
                if (existing != null) {
                    currentBonus = existing.amount();
                    Port.removeModifier(attr, BONUS_HP_UUID);
                }
                double nextBonus = Math.min(UNLIMITED_HP_CAP, currentBonus + leftover);
                attr.addPermanentModifier(Port.modifier(BONUS_HP_UUID, "Pasted Severed Health Bar", nextBonus, AttributeModifier.Operation.ADD_VALUE));
                target.heal(leftover);
                target.getPersistentData().remove(TAG_EXPIRE_TICK);
            }
        }
        if (target instanceof ServerPlayer && player.isShiftKeyDown()) {
            if (player instanceof ServerPlayer sp) {
                ConceptSight.tell(sp, Component.literal("✦ 已悄悄将血条 (+" + formatHp(gainHp) + " HP) 缝还给「"
                                + target.getDisplayName().getString() + "」！（对方无察觉）")
                        .withStyle(ChatFormatting.AQUA), true);
            }
        } else {
            ConceptSight.particles(sl, ParticleTypes.END_ROD, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 16, 0.4, 0.4, 0.4, 0.04);
            ConceptSight.sound(sl, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9f, 1.35f);
            if (player instanceof ServerPlayer sp) {
                ConceptSight.tell(sp, Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".health_bar.pasted",
                        target.getDisplayName(), formatHp(gainHp)).withStyle(ChatFormatting.GOLD), true);
            }
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        String source = getSourceName(stack);
        if (!source.isEmpty()) {
            tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".severed_health_bar.source",
                    source, formatHp(getSeveredHp(stack)), formatHp(getSourceMaxHp(stack)))
                    .withStyle(ChatFormatting.GOLD));
        }
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".severed_health_bar")
                .withStyle(ChatFormatting.RED));
    }
}
