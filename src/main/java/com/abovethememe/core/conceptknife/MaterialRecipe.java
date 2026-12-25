package com.abovethememe.core.conceptknife;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.inventory.CraftingContainer;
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
    public static Optional<CraftingRecipe> find(RecipeManager manager, CraftingContainer grid, Level level) {
        if (QUERY.get() != null || ConceptBladeAttachment.hasAttachment(grid)) return null;
        CraftingContainer input = RecipeProjection.materials(grid);
        if (input == grid) return null;
        QUERY.set(Boolean.TRUE);
        try {
            var result = manager.getRecipeFor(RecipeType.CRAFTING, input, level);
            if (result.isEmpty()) {
                // Multi-material recipes may need a different alias in each slot.
                var match = IngredientPower.preferMaterial(null, grid, level);
                if (match != null) return Optional.of(match);
                return manager.getRecipeFor(RecipeType.CRAFTING, RecipeProjection.carriers(grid), level)
                        .map(r -> wrap(r, true));
            }
            var recipe = result.get();
            if (recipe instanceof ConceptTraitGraftRecipe || recipe instanceof ConceptBladeAttachRecipe
                    || recipe instanceof ConceptBladeDetachRecipe
                    || recipe instanceof com.abovethememe.core.authorbrush.AuthorCustomRecipe) return null;
            return Optional.of(wrap(recipe, false));
        } catch (RuntimeException | LinkageError unavailable) {
            // Do not retry a broken native predicate against a stack lacking its capabilities.
            warnOnce(unavailable);
            return Optional.empty();
        } finally {
            QUERY.remove();
        }
    }

    private static CraftingRecipe wrap(CraftingRecipe recipe, boolean carrier) {
        return new MaterialRecipe(recipe, carrier);
    }

    /** Mods also query all matches and assemble the selected result directly. */
    public static List<CraftingRecipe> all(RecipeManager manager, CraftingContainer grid, Level level) {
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

    private CraftingContainer project(CraftingContainer grid) {
        var input = RecipeProjection.materials(grid);
        return carrier && input != grid ? RecipeProjection.carriers(grid) : input;
    }

    @Override public boolean matches(CraftingContainer grid, Level level) {
        var input = project(grid);
        return input != grid && source.matches(input, level);
    }

    @Override public ItemStack assemble(CraftingContainer grid, net.minecraft.core.RegistryAccess access) {
        return source.assemble(project(grid), access);
    }

    @Override public NonNullList<ItemStack> getRemainingItems(CraftingContainer grid) {
        return source.getRemainingItems(project(grid));
    }

    @Override public CraftingBookCategory category() { return source.category(); }
    @Override public boolean isSpecial() { return source.isSpecial(); }
    @Override public boolean showNotification() { return source.showNotification(); }
    @Override public String getGroup() { return source.getGroup(); }
    @Override public RecipeSerializer<?> getSerializer() { return source.getSerializer(); }
    @Override public boolean canCraftInDimensions(int width, int height) { return source.canCraftInDimensions(width, height); }
    @Override public ItemStack getResultItem(net.minecraft.core.RegistryAccess access) { return source.getResultItem(access); }
    @Override public NonNullList<Ingredient> getIngredients() { return source.getIngredients(); }
    @Override public net.minecraft.resources.ResourceLocation getId() { return source.getId(); }
}
