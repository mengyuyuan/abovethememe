package com.abovethememe.core.authorbrush;

import com.abovethememe.registry.ModRecipes;
import com.abovethememe.world.AuthorManuscriptWorldData;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Dynamic crafting recipe created at runtime by OOB-Author's Brush ("世界配方实时改写").
 */
public class AuthorCustomRecipe extends CustomRecipe {

    public AuthorCustomRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer inv, Level level) {
        return findMatch(inv, level) != null;
    }

    @Override
    public ItemStack assemble(CraftingContainer inv, RegistryAccess access) {
        // CraftingContainer may not expose level cleanly inside assemble(); scan both server and client caches safely
        for (AuthorManuscriptWorldData.CustomAuthorRecipe r : AuthorEconomyManager.getAllKnownRecipesForAssemble()) {
            if (matchesRecipe(inv, r)) {
                ItemStack out = ItemStack.of(r.resultStackTag());
                if (!out.isEmpty()) {
                    return out;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    @Nullable
    private static AuthorManuscriptWorldData.CustomAuthorRecipe findMatch(CraftingContainer inv, @Nullable Level level) {
        List<AuthorManuscriptWorldData.CustomAuthorRecipe> recipes = AuthorEconomyManager.getActiveRecipes(level);
        for (AuthorManuscriptWorldData.CustomAuthorRecipe r : recipes) {
            if (matchesRecipe(inv, r)) {
                return r;
            }
        }
        return null;
    }

    public static boolean matchesRecipe(CraftingContainer inv, AuthorManuscriptWorldData.CustomAuthorRecipe recipe) {
        if (recipe.ingredients().isEmpty()) {
            return false;
        }
        if (recipe.shapeless()) {
            List<String> needed = new ArrayList<>();
            for (String ing : recipe.ingredients()) {
                if (ing != null && !ing.isBlank()) {
                    needed.add(ing.trim());
                }
            }
            if (needed.isEmpty()) {
                return false;
            }
            List<ItemStack> present = new ArrayList<>();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (!st.isEmpty()) {
                    present.add(st);
                }
            }
            if (present.size() != needed.size()) {
                return false;
            }
            boolean[] used = new boolean[present.size()];
            for (String req : needed) {
                boolean matched = false;
                for (int i = 0; i < present.size(); i++) {
                    if (!used[i] && matchesIngredient(present.get(i), req)) {
                        used[i] = true;
                        matched = true;
                        break;
                    }
                }
                if (!matched) {
                    return false;
                }
            }
            return true;
        } else {
            // Shaped 3x3 or grid-sized check (supports up to 3x3 padded list)
            int w = inv.getWidth();
            int h = inv.getHeight();
            int nonEmptyNeeded = 0;
            for (String ing : recipe.ingredients()) {
                if (ing != null && !ing.isBlank()) {
                    nonEmptyNeeded++;
                }
            }
            if (nonEmptyNeeded == 0) {
                return false;
            }
            int nonEmptyPresent = 0;
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (!inv.getItem(i).isEmpty()) {
                    nonEmptyPresent++;
                }
            }
            if (nonEmptyPresent != nonEmptyNeeded) {
                return false;
            }
            // Match exact 3x3 grid slots when crafting grid is 3x3 (or compact offset inside 2x2/3x3)
            for (int row = 0; row < h; row++) {
                for (int col = 0; col < w; col++) {
                    int invIdx = row * w + col;
                    int recIdx = row * 3 + col;
                    String req = recIdx < recipe.ingredients().size() ? recipe.ingredients().get(recIdx).trim() : "";
                    ItemStack st = inv.getItem(invIdx);
                    if (req.isEmpty()) {
                        if (!st.isEmpty()) return false;
                    } else {
                        if (st.isEmpty() || !matchesIngredient(st, req)) return false;
                    }
                }
            }
            return true;
        }
    }

    private static boolean matchesIngredient(ItemStack stack, String req) {
        if (stack.isEmpty() || req == null || req.isBlank()) {
            return false;
        }
        ResourceLocation rl = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (rl != null && (rl.toString().equalsIgnoreCase(req) || rl.getPath().equalsIgnoreCase(req))) {
            return true;
        }
        Item resolved = StoryDictionary.resolveItem(req);
        return resolved != null && stack.is(resolved);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer inv) {
        return NonNullList.withSize(inv.getContainerSize(), ItemStack.EMPTY);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.AUTHOR_CUSTOM_RECIPE.get();
    }
}
