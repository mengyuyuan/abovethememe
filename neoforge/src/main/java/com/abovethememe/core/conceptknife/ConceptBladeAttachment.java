package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.player.AnvilRepairEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class ConceptBladeAttachment {
    public static final String TAG_CONCEPT_BLADE = "abovethememe:concept_blade";
    private static final String TAG_STORED_BLADE = "abovethememe:stored_blade";
    private static final String TAG_ANVIL_NAMED_TRANSFER = "abovethememe:anvil_named_transfer";

    private ConceptBladeAttachment() {
    }

    public static boolean isAttached(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
            return false;
        }
        CompoundTag tag = StackData.getTag(stack);
        return tag != null && tag.getBoolean(TAG_CONCEPT_BLADE);
    }

    public static boolean hasAttachment(CraftingInput grid) {
        for (int i = 0; i < grid.size(); i++) {
            if (isAttached(grid.getItem(i))) return true;
        }
        return false;
    }

    /** Only these operations preserve the embedded knife. Respect disabled recipes and alternate data pack IDs. */
    public static Optional<net.minecraft.world.item.crafting.RecipeHolder<CraftingRecipe>> attachedRecipe(RecipeManager manager, CraftingInput grid, Level level) {
        for (var holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            var recipe=holder.value();
            if ((recipe instanceof ConceptBladeDetachRecipe || recipe instanceof ConceptTraitGraftRecipe)
                    && recipe.matches(grid, level)) return Optional.of(holder);
        }
        return Optional.empty();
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
                // Papers are consumed by grafting. Knife + paper means graft onto the knife.
                && !(target.getItem() instanceof JsonTraitPaperItem)
                && !ConceptRules.special(target) && !isAttached(target);
    }

    public static void attach(ItemStack target) {
        if (target == null || target.isEmpty()) {
            return;
        }
        StackData.getOrCreateTag(target).putBoolean(TAG_CONCEPT_BLADE, true);
    }

    /** Keep the complete original stack, including grafts and Forge capabilities, separate from the host. */
    public static void attach(ItemStack target, ItemStack knife) {
        attach(target);
        StackData.getOrCreateTag(target).put(TAG_STORED_BLADE, StackData.save(knife.copyWithCount(1), new CompoundTag()));
    }

    public static ItemStack storedBlade(ItemStack target) {
        if (!isAttached(target)) return ItemStack.EMPTY;
        CompoundTag tag = StackData.getTag(target);
        if (tag.hasUUID(TAG_ANVIL_NAMED_TRANSFER)) return ItemStack.EMPTY;
        // Existing worlds only stored the attachment flag. Never substitute a fresh knife for malformed data.
        if (!tag.contains(TAG_STORED_BLADE)) return new ItemStack(ModItems.CONCEPT_KNIFE.get());
        ItemStack knife = StackData.load(tag.getCompound(TAG_STORED_BLADE).copy());
        return knife.getItem() instanceof ConceptKnifeItem && knife.getCount() == 1
                && !isAttached(knife) && !BladeRules.altered(knife) ? knife : ItemStack.EMPTY;
    }

    public static void detach(ItemStack target) {
        if (target == null || target.isEmpty() || !StackData.hasTag(target)) {
            return;
        }
        CompoundTag tag = StackData.getTag(target);
        if (tag != null) {
            tag.remove(TAG_CONCEPT_BLADE);
            tag.remove(TAG_STORED_BLADE);
            tag.remove(TAG_ANVIL_NAMED_TRANSFER);
            if (tag.isEmpty()) {
                StackData.setTag(target, null);
            }
        }
    }

    /** Inventory.add skips the offhand and can discard overflow in creative mode. */
    public static void returnKeptItem(Player player, ItemStack stack) {
        Inventory inventory = player.getInventory();
        while (!stack.isEmpty()) {
            int slot = inventory.getSlotWithRemainingSpace(stack);
            if (slot < 0) slot = inventory.getFreeSlot();
            if (slot < 0 && player.getOffhandItem().isEmpty()) slot = Inventory.SLOT_OFFHAND;
            if (slot < 0) {
                player.drop(stack, false);
                return;
            }
            ItemStack existing = inventory.getItem(slot);
            int room = Math.min(stack.getMaxStackSize(), inventory.getMaxStackSize()) - existing.getCount();
            int count = Math.min(stack.getCount(), room);
            if (count <= 0) {
                player.drop(stack, false);
                return;
            }
            if (existing.isEmpty()) {
                inventory.setItem(slot, stack.split(count));
            } else {
                existing.grow(count);
                stack.shrink(count);
                inventory.setChanged();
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
            attach(out, right);
            String customName = event.getName();
            if (customName != null && !customName.isBlank()) {
                StackData.setHoverName(out, Component.literal(customName));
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
                    StackData.setHoverName(out, Component.literal(customName));
                    attach(out);
                    // The selected knife can change before the player takes the result.
                    StackData.getOrCreateTag(out).putUUID(TAG_ANVIL_NAMED_TRANSFER, UUID.randomUUID());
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
        CompoundTag tag = out.isEmpty() ? ((StackData.TagOwner)(Object)out).above$transferData()
                : StackData.getTag(out);
        if (tag == null || !tag.hasUUID(TAG_ANVIL_NAMED_TRANSFER)) return;

        Player player = event.getEntity();
        // Shift-click moves the output into inventory before onTake; the event then
        // contains the zero-count source. Match only this preview's transferred copy.
        if (out.isEmpty()) {
            UUID transfer = tag.getUUID(TAG_ANVIL_NAMED_TRANSFER);
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack candidate = player.getInventory().getItem(i);
                if (isAttached(candidate) && StackData.getTag(candidate).hasUUID(TAG_ANVIL_NAMED_TRANSFER)
                        && transfer.equals(StackData.getTag(candidate).getUUID(TAG_ANVIL_NAMED_TRANSFER))) {
                    out = candidate;
                    break;
                }
            }
            if (out.isEmpty()) return;
        }
        StackData.removeTagKey(out, TAG_ANVIL_NAMED_TRANSFER);
        int slot = findStandaloneKnifeSlot(player);
        if (slot < 0) {
            detach(out);
            return;
        }
        ItemStack knife = player.getInventory().getItem(slot);
        attach(out, knife);
        knife.shrink(1);
    }
}
