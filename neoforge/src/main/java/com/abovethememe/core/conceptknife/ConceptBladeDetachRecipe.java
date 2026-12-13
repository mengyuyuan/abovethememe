package com.abovethememe.core.conceptknife;

import com.abovethememe.registry.ModRecipes;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public class ConceptBladeDetachRecipe extends CustomRecipe {

    public ConceptBladeDetachRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput inv, Level level) {
        int found = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty()) {
                if (ConceptBladeAttachment.storedBlade(st).isEmpty()) {
                    return false;
                }
                found++;
                if (found > 1) {
                    return false;
                }
            }
        }
        return found == 1;
    }

    @Override
    public ItemStack assemble(CraftingInput inv, net.minecraft.core.HolderLookup.Provider access) {
        for (int i = 0; i < inv.size(); i++) {
            ItemStack st = inv.getItem(i);
            if (ConceptBladeAttachment.isAttached(st)) {
                return ConceptBladeAttachment.storedBlade(st);
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput inv) {
        NonNullList<ItemStack> rem = NonNullList.withSize(inv.size(), ItemStack.EMPTY);
        for (int i = 0; i < inv.size(); i++) {
            ItemStack st = inv.getItem(i);
            if (ConceptBladeAttachment.isAttached(st)) {
                ItemStack clean = st.copyWithCount(1);
                ConceptBladeAttachment.detach(clean);
                rem.set(i, clean);
                break;
            }
        }
        return rem;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.CONCEPT_BLADE_DETACH.get();
    }
}
