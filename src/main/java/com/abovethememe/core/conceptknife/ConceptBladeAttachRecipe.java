package com.abovethememe.core.conceptknife;

import com.abovethememe.item.ConceptKnifeItem;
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

public class ConceptBladeAttachRecipe extends CustomRecipe {

    public ConceptBladeAttachRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer inv, Level level) {
        int knifeCount = 0;
        int targetCount = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) {
                continue;
            }
            if (st.getItem() instanceof ConceptKnifeItem) {
                if (BladeRules.altered(st)) return false;
                knifeCount++;
                if (knifeCount > 1) {
                    return false;
                }
            } else if (ConceptBladeAttachment.canAttachTo(st)) {
                targetCount++;
                if (targetCount > 1) {
                    return false;
                }
            } else {
                return false;
            }
        }
        return knifeCount == 1 && targetCount == 1;
    }

    @Override
    public ItemStack assemble(CraftingContainer inv, RegistryAccess access) {
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && !(st.getItem() instanceof ConceptKnifeItem) && ConceptBladeAttachment.canAttachTo(st)) {
                ItemStack out = st.copyWithCount(1);
                ConceptBladeAttachment.attach(out);
                return out;
            }
        }
        return ItemStack.EMPTY;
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
        return ModRecipes.CONCEPT_BLADE_ATTACH.get();
    }
}
