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
        return inputs(inv) != null;
    }

    private record Inputs(ItemStack knife, ItemStack target) {}

    private static Inputs inputs(CraftingContainer inv) {
        ItemStack knife = ItemStack.EMPTY;
        ItemStack target = ItemStack.EMPTY;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) continue;
            if (st.getItem() instanceof ConceptKnifeItem) {
                if (!knife.isEmpty() || BladeRules.altered(st)) return null;
                knife = st;
            } else {
                if (!target.isEmpty() || !ConceptBladeAttachment.canAttachTo(st)) return null;
                target = st;
            }
        }
        return knife.isEmpty() || target.isEmpty() ? null : new Inputs(knife, target);
    }

    @Override
    public ItemStack assemble(CraftingContainer inv, RegistryAccess access) {
        Inputs pair = inputs(inv);
        if (pair == null) return ItemStack.EMPTY;
        ItemStack out = pair.target().copyWithCount(1);
        ConceptBladeAttachment.attach(out, pair.knife());
        return out;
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
