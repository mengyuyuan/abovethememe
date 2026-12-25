package com.abovethememe.core.conceptknife;

import com.abovethememe.core.authorbrush.AuthorCustomRecipe;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.crafting.IShapedRecipe;
import net.minecraftforge.common.util.RecipeMatcher;

import java.util.ArrayList;
import java.util.List;

/** Reproduce the selected recipe's per-slot inputs for assembly and remainders. */
public final class RecipeProjection {
    private RecipeProjection() {}

    // A rejected projected lookup must not retry an energy/capability predicate on the
    // original carrier under its alias. A clean copy can still supply its own recipe.
    static CraftingContainer carriers(CraftingContainer grid) {
        ItemStack[] items = new ItemStack[grid.getContainerSize()];
        for (int i = 0; i < items.length; i++) {
            ItemStack item = items[i] = grid.getItem(i).copy();
            if (!IngredientPower.altered(item)) continue;
            if (PlayerMaterials.imprint(item) != null) ConceptRules.clear(item, PlayerMaterials.STAMP);
            if (!InheritanceEngine.tagged(item)) continue;
            var rows = ConceptItemGrafting.getGraftedTraitsTag(item).copy();
            for (int r = rows.size() - 1; r >= 0; r--)
                if (rows.getCompound(r).getString("keyId").startsWith(IngredientPower.KEY)) rows.remove(r);
            if (rows.isEmpty()) ConceptRules.clear(item, ConceptItemGrafting.TAG_GRAFTED_TRAITS);
            else ConceptRules.write(item).put(ConceptItemGrafting.TAG_GRAFTED_TRAITS, rows);
        }
        return new Projection(grid, items);
    }

    /** Detach every stack so native recipes cannot mutate a live carrier while testing. */
    static CraftingContainer materials(CraftingContainer grid) {
        if (!IngredientPower.changed(grid)) return grid;
        ItemStack[] items = new ItemStack[grid.getContainerSize()];
        boolean replaced = false;
        for (int i = 0; i < items.length; i++) {
            ItemStack stack = grid.getItem(i);
            if (stack.getItem() instanceof com.abovethememe.item.JsonTraitPaperItem
                    || stack.getItem() instanceof com.abovethememe.item.ConceptKnifeItem) return grid;
            ItemStack source = IngredientPower.altered(stack) ? IngredientPower.primaryMaterial(stack) : ItemStack.EMPTY;
            if (source.isEmpty()) items[i] = stack.copy();
            else {
                source.setCount(stack.getCount());
                items[i] = source;
                replaced = true;
            }
        }
        return replaced ? new Projection(grid, items) : grid;
    }

    public static CraftingContainer project(CraftingRecipe recipe, CraftingContainer grid) {
        if (recipe instanceof MaterialRecipe || grid instanceof Projection || recipe instanceof ConceptTraitGraftRecipe
                || recipe instanceof ConceptBladeAttachRecipe || recipe instanceof ConceptBladeDetachRecipe
                || recipe instanceof AuthorCustomRecipe) return grid;

        int size = grid.getContainerSize();
        if (!IngredientPower.changed(grid) || (long) grid.getWidth() * grid.getHeight() != size) return grid;

        var ingredients = recipe.getIngredients();
        if (ingredients.isEmpty() || ingredients.size() > size) return grid;

        // Neither third-party predicates nor assembly code should see the live grid's stacks.
        ItemStack[] inputs = new ItemStack[size];
        for (int slot = 0; slot < size; slot++) inputs[slot] = grid.getItem(slot).copy();
        ItemStack[] chosen = inputs.clone();
        boolean matched = recipe instanceof IShapedRecipe<?> shape
                ? shaped(shape, ingredients, grid.getWidth(), grid.getHeight(), inputs, chosen)
                : shapeless(ingredients, inputs, chosen);
        if (matched) {
            for (int slot = 0; slot < size; slot++) {
                if (chosen[slot] != inputs[slot]) return new Projection(grid, chosen);
            }
        }
        return grid;
    }

    private static boolean shaped(IShapedRecipe<?> shape, List<Ingredient> ingredients, int width, int height,
                                  ItemStack[] inputs, ItemStack[] chosen) {
        int w = shape.getRecipeWidth(), h = shape.getRecipeHeight();
        if (w <= 0 || h <= 0 || (long) w * h != ingredients.size()) return false;
        // ShapedRecipe.matches tries X offsets first, then Y, mirrored before normal.
        for (int x = 0; x <= width - w; x++) {
            for (int y = 0; y <= height - h; y++) {
                if (at(ingredients, width, x, y, w, h, true, inputs, chosen)
                        || at(ingredients, width, x, y, w, h, false, inputs, chosen)) return true;
            }
        }
        return false;
    }

    private static boolean at(List<Ingredient> ingredients, int width, int x, int y, int w, int h,
                              boolean mirror, ItemStack[] inputs, ItemStack[] chosen) {
        for (int slot = 0; slot < inputs.length; slot++) {
            int col = slot % width - x, row = slot / width - y;
            if (col < 0 || col >= w || row < 0 || row >= h) {
                if (!inputs[slot].isEmpty()) return false;
                continue;
            }
            var ingredient = ingredients.get(row * w + (mirror ? w - 1 - col : col));
            if (inputs[slot].isEmpty()) {
                if (!ingredient.test(ItemStack.EMPTY)) return false;
            } else {
                chosen[slot] = IngredientPower.matching(ingredient, inputs[slot]);
                if (chosen[slot].isEmpty()) return false;
            }
        }
        return true;
    }

    private static boolean shapeless(List<Ingredient> ingredients, ItemStack[] inputs, ItemStack[] chosen) {
        // Use the same predicates and encounter order as IngredientPower.shapeless.
        var occupied = new ArrayList<ItemStack>(ingredients.size());
        for (var input : inputs) if (!input.isEmpty()) occupied.add(input);
        var assignment = RecipeMatcher.findMatches(occupied, ingredients);
        if (assignment == null) return false;
        // Forge maps each non-empty input index to its ingredient index, not the reverse.
        int input = 0;
        for (int slot = 0; slot < inputs.length; slot++) {
            if (inputs[slot].isEmpty()) continue;
            var ingredient = ingredients.get(assignment[input++]);
            chosen[slot] = IngredientPower.matching(ingredient, inputs[slot]);
            if (chosen[slot].isEmpty()) return false;
        }
        return true;
    }

    private static final class Projection extends SimpleContainer implements CraftingContainer {
        private final int width, height;
        private final ItemStack[] contents;

        Projection(CraftingContainer grid, ItemStack[] contents) {
            super(contents);
            this.contents = contents;
            width = grid.getWidth();
            height = grid.getHeight();
        }

        @Override public int getWidth() { return width; }
        @Override public int getHeight() { return height; }
        @Override public List<ItemStack> getItems() { return List.of(contents); }
    }
}
