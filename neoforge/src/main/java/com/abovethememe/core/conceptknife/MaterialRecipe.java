package com.abovethememe.core.conceptknife;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import java.util.List;
import java.util.Optional;

/**
 * An indexed lookup must see the same material as matches, assemble and the remainder pass.
 * Keep the native recipe ID for advancements. Never cache a player's grid or its stacks.
 */
public record MaterialRecipe(CraftingRecipe source, boolean carrier) implements CraftingRecipe {
    private static final ThreadLocal<Boolean> QUERY = new ThreadLocal<>();

    private static final java.util.concurrent.atomic.AtomicBoolean REPORTED = new java.util.concurrent.atomic.AtomicBoolean();

    private static void warnOnce(Throwable failure) {
        if (REPORTED.compareAndSet(false, true))
            com.abovethememe.AboveTheMemeMod.LOGGER.warn("Material recipe rejected by native lookup", failure);
    }

    /** A null result leaves vanilla, secondary aliases and custom knife recipes in control. */
    public static Optional<RecipeHolder<CraftingRecipe>> find(RecipeManager manager, CraftingInput grid, Level level) {
        if (QUERY.get() != null || ConceptBladeAttachment.hasAttachment(grid)) return null;
        CraftingInput input = RecipeProjection.materials(grid);
        if (input == grid) return null;
        QUERY.set(Boolean.TRUE);
        try {
            var result = manager.getRecipeFor(RecipeType.CRAFTING, input, level);
            if (result.isEmpty()) {
                // Multi-material recipes may need a different alias in each slot.
                var match = IngredientPower.preferMaterial(null, grid, level);
                if (match != null) return manager.getAllRecipesFor(RecipeType.CRAFTING).stream().filter(r -> r.value() == match).findFirst();
                return manager.getRecipeFor(RecipeType.CRAFTING, RecipeProjection.carriers(grid), level)
                        .map(r -> wrap(r, true));
            }
            var recipe = result.get();
            if (recipe.value() instanceof ConceptTraitGraftRecipe || recipe.value() instanceof ConceptBladeAttachRecipe
                    || recipe.value() instanceof ConceptBladeDetachRecipe
                    || recipe.value() instanceof com.abovethememe.core.authorbrush.AuthorCustomRecipe) return null;
            return Optional.of(wrap(recipe, false));
        } catch (RuntimeException | LinkageError unavailable) {
            // Do not retry a broken native predicate against a stack lacking its capabilities.
            warnOnce(unavailable);
            return Optional.empty();
        } finally {
            QUERY.remove();
        }
    }

    private static RecipeHolder<CraftingRecipe> wrap(RecipeHolder<CraftingRecipe> recipe, boolean carrier) {
        return new RecipeHolder<>(recipe.id(), new MaterialRecipe(recipe.value(), carrier));
    }

    /** Mods also query all matches and assemble the selected result directly. */
    public static List<RecipeHolder<CraftingRecipe>> all(RecipeManager manager, CraftingInput grid, Level level) {
        if (QUERY.get() != null || ConceptBladeAttachment.hasAttachment(grid)) return null;
        var input = RecipeProjection.materials(grid);
        if (input == grid) return null;
        QUERY.set(Boolean.TRUE);
        try {
            var results = manager.getRecipesFor(RecipeType.CRAFTING, input, level);
            if (!results.isEmpty()) return results.stream().map(r -> wrap(r, false)).toList();
            return manager.getRecipesFor(RecipeType.CRAFTING, RecipeProjection.carriers(grid), level)
                    .stream().map(r -> wrap(r, true)).toList();
        } catch (RuntimeException | LinkageError unavailable) {
            warnOnce(unavailable);
            return List.of();
        } finally {
            QUERY.remove();
        }
    }

    private CraftingInput project(CraftingInput grid) {
        var input = RecipeProjection.materials(grid);
        return carrier && input != grid ? RecipeProjection.carriers(grid) : input;
    }

    @Override public boolean matches(CraftingInput grid, Level level) {
        var input = project(grid);
        return input != grid && source.matches(input, level);
    }

    @Override public ItemStack assemble(CraftingInput grid, net.minecraft.core.HolderLookup.Provider access) {
        return source.assemble(project(grid), access);
    }

    @Override public NonNullList<ItemStack> getRemainingItems(CraftingInput grid) {
        return source.getRemainingItems(project(grid));
    }

    @Override public CraftingBookCategory category() { return source.category(); }
    @Override public boolean isSpecial() { return source.isSpecial(); }
    @Override public boolean showNotification() { return source.showNotification(); }
    @Override public String getGroup() { return source.getGroup(); }
    @Override public RecipeSerializer<?> getSerializer() { return source.getSerializer(); }
    @Override public boolean canCraftInDimensions(int width, int height) { return source.canCraftInDimensions(width, height); }
    @Override public ItemStack getResultItem(net.minecraft.core.HolderLookup.Provider access) { return source.getResultItem(access); }
    @Override public NonNullList<Ingredient> getIngredients() { return source.getIngredients(); }
}
