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
            if (matchesShapedLayout(inv, recipe.ingredients(), 3)) {
                return true;
            }
            if (recipe.ingredients().size() == 4 && matchesShapedLayout(inv, recipe.ingredients(), 2)) {
                return true;
            }
            return false;
        }
    }

    private static boolean matchesShapedLayout(CraftingContainer inv, List<String> ingredients, int patGridW) {
        int maxCells = patGridW * 3;
        int minR = Integer.MAX_VALUE, maxR = -1;
        int minC = Integer.MAX_VALUE, maxC = -1;
        int nonEmptyNeeded = 0;
        int limit = Math.min(ingredients.size(), maxCells);
        for (int idx = 0; idx < limit; idx++) {
            String raw = ingredients.get(idx);
            if (raw != null && !raw.isBlank()) {
                int r = idx / patGridW;
                int c = idx % patGridW;
                minR = Math.min(minR, r);
                maxR = Math.max(maxR, r);
                minC = Math.min(minC, c);
                maxC = Math.max(maxC, c);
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
        int patH = maxR - minR + 1;
        int patW = maxC - minC + 1;
        int w = inv.getWidth();
        int h = inv.getHeight();
        if (patW > w || patH > h) {
            return false;
        }
        for (int offY = 0; offY <= h - patH; offY++) {
            for (int offX = 0; offX <= w - patW; offX++) {
                boolean allMatch = true;
                for (int row = 0; row < h && allMatch; row++) {
                    for (int col = 0; col < w; col++) {
                        String req = "";
                        if (row >= offY && row < offY + patH && col >= offX && col < offX + patW) {
                            int pr = minR + (row - offY);
                            int pc = minC + (col - offX);
                            int idx = pr * patGridW + pc;
                            if (idx < limit && ingredients.get(idx) != null) {
                                req = ingredients.get(idx).trim();
                            }
                        }
                        ItemStack st = inv.getItem(row * w + col);
                        if (req.isEmpty()) {
                            if (!st.isEmpty()) {
                                allMatch = false;
                                break;
                            }
                        } else if (st.isEmpty() || !matchesIngredient(st, req)) {
                            allMatch = false;
                            break;
                        }
                    }
                }
                if (allMatch) {
                    return true;
                }
            }
        }
        return false;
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
