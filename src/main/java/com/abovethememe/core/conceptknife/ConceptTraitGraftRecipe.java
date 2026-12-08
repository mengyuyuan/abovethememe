package com.abovethememe.core.conceptknife;

import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModRecipes;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Shapeless recipe: [Any Target Item] + [JsonTraitPaperItem] -> permanently grafts the severed concept onto the item.
 */
public class ConceptTraitGraftRecipe extends CustomRecipe {

    public ConceptTraitGraftRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer inv, Level level) {
        int paperCount = 0;
        int targetCount = 0;
        ItemStack paper = ItemStack.EMPTY;
        ItemStack target = ItemStack.EMPTY;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) {
                continue;
            }
            if (st.getItem() instanceof JsonTraitPaperItem) {
                paperCount++;
                paper = st;
                if (paperCount > 1) {
                    return false;
                }
            } else if (!(st.getItem() instanceof ConceptKnifeItem)) {
                targetCount++;
                target = st;
                if (targetCount > 1) {
                    return false;
                }
            } else {
                return false;
            }
        }
        return paperCount == 1 && targetCount == 1 && ConceptItemGrafting.canGraft(target, paper);
    }

    @Override
    public ItemStack assemble(CraftingContainer inv, RegistryAccess access) {
        ItemStack paper = ItemStack.EMPTY;
        ItemStack target = ItemStack.EMPTY;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) {
                continue;
            }
            if (st.getItem() instanceof JsonTraitPaperItem) {
                paper = st;
            } else if (!(st.getItem() instanceof ConceptKnifeItem)) {
                target = st;
            }
        }
        if (paper.isEmpty() || target.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack out = target.copyWithCount(1);
        return ConceptItemGrafting.graftTraitOntoItem(out, paper) ? out : ItemStack.EMPTY;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer inv) {
        return NonNullList.withSize(inv.getContainerSize(), ItemStack.EMPTY);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.CONCEPT_TRAIT_GRAFT.get();
    }
}
