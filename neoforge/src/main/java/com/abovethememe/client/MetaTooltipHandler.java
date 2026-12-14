package com.abovethememe.client;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.item.KindnessSwordItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.List;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public class MetaTooltipHandler {

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        List<Component> lines = event.getToolTip();
        if (stack.getItem() instanceof com.abovethememe.item.QuantumEggItem)
            com.abovethememe.client.egg.EggHud.shellTooltip(stack, lines);

        // Concept [刀] attachment tooltip only shows when viewer has Concept Knife / Concept Blade in inventory
        if (ConceptBladeAttachment.isAttached(stack) && !lines.isEmpty()
                && ConceptSight.canSee(event.getEntity())) {
            lines.set(0, lines.get(0).copy()
                    .append(Component.literal(" ·「刀」").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)));
            lines.add(1, Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".concept_blade.attached")
                    .withStyle(ChatFormatting.AQUA));
            lines.add(2, Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".concept_blade.detach_hint")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }

        if (ClientConfig.SPEC.isLoaded() && !ClientConfig.ENABLE_TOOLTIP_POLLUTION.get()) {
            return;
        }
        Player player = event.getEntity();
        if (player == null) {
            return;
        }
        IKindnessCapability cap = KindnessCapabilityProvider.get(player).orElse(null);
        if (cap == null || (!cap.isSwordHost() && !cap.isInfected())) {
            return;
        }
        if (stack.getItem() instanceof KindnessSwordItem) {
            return;
        }
        if (stack.getItem() instanceof SwordItem || stack.getItem() instanceof AxeItem
                || stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem
                || stack.getItem() instanceof TridentItem) {
            if (!lines.isEmpty()) {
                Component originalTitle = lines.get(0);
                lines.set(0, originalTitle.copy().withStyle(ChatFormatting.STRIKETHROUGH, ChatFormatting.RED));
                int stage = cap.getStage();
                String key = stage >= 3
                        ? "tooltip." + AboveTheMemeMod.MOD_ID + ".kindness_sword.pollution_note.stage3"
                        : (stage == 2
                        ? "tooltip." + AboveTheMemeMod.MOD_ID + ".kindness_sword.pollution_note.stage2"
                        : "tooltip." + AboveTheMemeMod.MOD_ID + ".kindness_sword.pollution_note");
                lines.add(1, Component.translatable(key).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
            }
        }
    }
}
