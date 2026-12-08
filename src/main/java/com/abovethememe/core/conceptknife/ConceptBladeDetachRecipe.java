package com.abovethememe.core.conceptknife;

import com.abovethememe.registry.ModItems;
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

public class ConceptBladeDetachRecipe extends CustomRecipe {

    public ConceptBladeDetachRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer inv, Level level) {
        int found = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty()) {
                if (!ConceptBladeAttachment.isAttached(st)) {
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
    public ItemStack assemble(CraftingContainer inv, RegistryAccess access) {
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (ConceptBladeAttachment.isAttached(st)) {
                return new ItemStack(ModItems.CONCEPT_KNIFE.get());
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer inv) {
        NonNullList<ItemStack> rem = NonNullList.withSize(inv.getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < inv.getContainerSize(); i++) {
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
