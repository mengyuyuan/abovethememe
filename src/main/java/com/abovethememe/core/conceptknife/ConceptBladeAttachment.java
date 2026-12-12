package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.ConceptKnifeItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.event.entity.player.AnvilRepairEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class ConceptBladeAttachment {
    public static final String TAG_CONCEPT_BLADE = "abovethememe:concept_blade";
    private static final String TAG_ANVIL_NAMED_TRANSFER = "abovethememe:anvil_named_transfer";

    private ConceptBladeAttachment() {
    }

    public static boolean isAttached(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return false;
        }
        CompoundTag tag = stack.getTag();
        return tag != null && tag.getBoolean(TAG_CONCEPT_BLADE);
    }

    public static boolean isConceptBlade(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return stack.getItem() instanceof ConceptKnifeItem && !BladeRules.lacks(stack,"identity") || isAttached(stack);
    }

    public static boolean canAttachTo(ItemStack target) {
        return target != null
                && !target.isEmpty()
                && !(target.getItem() instanceof ConceptKnifeItem)
                && !ConceptRules.special(target) && !isAttached(target);
    }

    public static void attach(ItemStack target) {
        if (target == null || target.isEmpty()) {
            return;
        }
        target.getOrCreateTag().putBoolean(TAG_CONCEPT_BLADE, true);
    }

    public static void detach(ItemStack target) {
        if (target == null || target.isEmpty() || !target.hasTag()) {
            return;
        }
        CompoundTag tag = target.getTag();
        if (tag != null) {
            tag.remove(TAG_CONCEPT_BLADE);
            tag.remove(TAG_ANVIL_NAMED_TRANSFER);
            if (tag.isEmpty()) {
                target.setTag(null);
            }
        }
    }

    public static int findStandaloneKnifeSlot(Player player) {
        if (player == null) {
            return -1;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).getItem() instanceof ConceptKnifeItem
                    && !BladeRules.altered(player.getInventory().getItem(i))) {
                return i;
            }
        }
        return -1;
    }

    @SubscribeEvent
    public static void onAnvilUpdate(AnvilUpdateEvent event) {
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();
        if (left.isEmpty() || left.getCount() != 1 || !canAttachTo(left)) {
            return;
        }

        // Method A: Combine any item + standalone 「刀」 in Anvil
        if (right.getItem() instanceof ConceptKnifeItem && !BladeRules.altered(right)) {
            ItemStack out = left.copyWithCount(1);
            attach(out);
            String customName = event.getName();
            if (customName != null && !customName.isBlank()) {
                out.setHoverName(Component.literal(customName));
            }
            event.setOutput(out);
            event.setCost(1);
            event.setMaterialCost(1);
            return;
        }

        // Method B: "名之为刀" — rename any item to include "刀" or "Blade" while carrying 「刀」
        if (right.isEmpty()) {
            String customName = event.getName();
            if (customName != null && (customName.contains("刀")
                    || customName.toLowerCase(Locale.ROOT).contains("blade"))) {
                Player player = event.getPlayer();
                if (findStandaloneKnifeSlot(player) >= 0) {
                    ItemStack out = left.copyWithCount(1);
                    out.setHoverName(Component.literal(customName));
                    attach(out);
                    out.getOrCreateTag().putBoolean(TAG_ANVIL_NAMED_TRANSFER, true);
                    event.setOutput(out);
                    event.setCost(1);
                    event.setMaterialCost(0);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onAnvilRepair(AnvilRepairEvent event) {
        ItemStack out = event.getOutput();
        if (out.isEmpty() || !out.hasTag()) {
            return;
        }
        CompoundTag tag = out.getTag();
        if (tag == null || !tag.getBoolean(TAG_ANVIL_NAMED_TRANSFER)) {
            return;
        }
        tag.remove(TAG_ANVIL_NAMED_TRANSFER);
        Player player = event.getEntity();
        int slot = findStandaloneKnifeSlot(player);
        if (slot >= 0) {
            player.getInventory().getItem(slot).shrink(1);
        } else {
            detach(out);
        }
    }
}
