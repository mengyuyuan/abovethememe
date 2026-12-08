package com.abovethememe.core.conceptknife;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ConceptRecipeSplitter {
    private ConceptRecipeSplitter() {
    }

    public static boolean trySplitItemEntity(ServerLevel level, ItemEntity itemEntity) {
        ItemStack stack = itemEntity.getItem();
        if (stack.isEmpty()) {
            return false;
        }

        // 1. Try splitting enchantments / curses first
        Map<Enchantment, Integer> enchants = EnchantmentHelper.getEnchantments(stack);
        if (enchants.size() >= 2 || (enchants.size() == 1 && !stack.is(Items.ENCHANTED_BOOK))) {
            if (splitEnchantments(level, itemEntity, stack, enchants)) {
                return true;
            }
        }

        // 2. Try splitting crafting recipe back into ingredients (undamaged items only)
        if (!stack.isDamaged()) {
            for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
                if (recipe.getType() != RecipeType.CRAFTING) {
                    continue;
                }
                ItemStack result = recipe.getResultItem(level.registryAccess());
                if (!result.isEmpty() && result.getItem() == stack.getItem() && stack.getCount() >= result.getCount()) {
                    List<ItemStack> ingredients = new ArrayList<>();
                    boolean hasRemaining = false;
                    for (Ingredient ing : recipe.getIngredients()) {
                        if (!ing.isEmpty()) {
                            ItemStack[] variants = ing.getItems();
                            if (variants.length > 0 && !variants[0].isEmpty()) {
                                for (ItemStack v : variants) {
                                    if (v.hasCraftingRemainingItem()) {
                                        hasRemaining = true;
                                        break;
                                    }
                                }
                                if (hasRemaining) {
                                    break;
                                }
                                ingredients.add(variants[0].copy());
                            }
                        }
                    }
                    if (!hasRemaining && !ingredients.isEmpty()) {
                        stack.shrink(result.getCount());
                        if (stack.isEmpty()) {
                            itemEntity.discard();
                        } else {
                            itemEntity.setItem(stack);
                        }
                        for (ItemStack part : ingredients) {
                            part.setCount(1);
                            spawnSplitPiece(level, itemEntity, part);
                        }
                        playSplitFeedback(level, itemEntity);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean splitEnchantments(ServerLevel level, ItemEntity itemEntity, ItemStack stack, Map<Enchantment, Integer> enchants) {
        Map<Enchantment, Integer> good = new LinkedHashMap<>();
        Map<Enchantment, Integer> curses = new LinkedHashMap<>();
        for (Map.Entry<Enchantment, Integer> e : enchants.entrySet()) {
            if (e.getKey().isCurse()) {
                curses.put(e.getKey(), e.getValue());
            } else {
                good.put(e.getKey(), e.getValue());
            }
        }

        ItemStack outA;
        ItemStack outB;
        if (!curses.isEmpty() && !good.isEmpty()) {
            // Separate good enchants and curses cleanly
            outA = stack.copy();
            outA.setCount(1);
            if (outA.is(Items.ENCHANTED_BOOK)) {
                outA = new ItemStack(Items.ENCHANTED_BOOK);
                for (Map.Entry<Enchantment, Integer> e : good.entrySet()) {
                    EnchantedBookItem.addEnchantment(outA, new EnchantmentInstance(e.getKey(), e.getValue()));
                }
            } else {
                EnchantmentHelper.setEnchantments(good, outA);
            }
            outB = new ItemStack(Items.ENCHANTED_BOOK);
            for (Map.Entry<Enchantment, Integer> e : curses.entrySet()) {
                EnchantedBookItem.addEnchantment(outB, new EnchantmentInstance(e.getKey(), e.getValue()));
            }
        } else if (enchants.size() >= 2) {
            // Split roughly in half into two books / item + book
            List<Map.Entry<Enchantment, Integer>> list = new ArrayList<>(enchants.entrySet());
            int mid = list.size() / 2;
            Map<Enchantment, Integer> mapA = new LinkedHashMap<>();
            Map<Enchantment, Integer> mapB = new LinkedHashMap<>();
            for (int i = 0; i < list.size(); i++) {
                Map.Entry<Enchantment, Integer> e = list.get(i);
                if (i < mid) {
                    mapA.put(e.getKey(), e.getValue());
                } else {
                    mapB.put(e.getKey(), e.getValue());
                }
            }
            outA = stack.copy();
            outA.setCount(1);
            if (outA.is(Items.ENCHANTED_BOOK)) {
                outA = new ItemStack(Items.ENCHANTED_BOOK);
                for (Map.Entry<Enchantment, Integer> e : mapA.entrySet()) {
                    EnchantedBookItem.addEnchantment(outA, new EnchantmentInstance(e.getKey(), e.getValue()));
                }
            } else {
                EnchantmentHelper.setEnchantments(mapA, outA);
            }
            outB = new ItemStack(Items.ENCHANTED_BOOK);
            for (Map.Entry<Enchantment, Integer> e : mapB.entrySet()) {
                EnchantedBookItem.addEnchantment(outB, new EnchantmentInstance(e.getKey(), e.getValue()));
            }
        } else {
            // Single enchant on non-book item -> peel enchantment onto book, keep clean item
            outA = stack.copy();
            outA.setCount(1);
            EnchantmentHelper.setEnchantments(Map.of(), outA);
            outB = new ItemStack(Items.ENCHANTED_BOOK);
            for (Map.Entry<Enchantment, Integer> e : enchants.entrySet()) {
                EnchantedBookItem.addEnchantment(outB, new EnchantmentInstance(e.getKey(), e.getValue()));
            }
        }

        stack.shrink(1);
        if (stack.isEmpty()) {
            itemEntity.discard();
        } else {
            itemEntity.setItem(stack);
        }
        spawnSplitPiece(level, itemEntity, outA);
        spawnSplitPiece(level, itemEntity, outB);
        playSplitFeedback(level, itemEntity);
        return true;
    }

    private static void spawnSplitPiece(ServerLevel level, ItemEntity origin, ItemStack piece) {
        ItemEntity dropped = new ItemEntity(level, origin.getX(), origin.getY() + 0.2, origin.getZ(), piece);
        dropped.setDeltaMovement((level.random.nextDouble() - 0.5) * 0.25, 0.25, (level.random.nextDouble() - 0.5) * 0.25);
        dropped.setPickUpDelay(10);
        level.addFreshEntity(dropped);
    }

    private static void playSplitFeedback(ServerLevel level, ItemEntity origin) {
        level.sendParticles(ParticleTypes.ENCHANT, origin.getX(), origin.getY() + 0.3, origin.getZ(), 16, 0.3, 0.3, 0.3, 0.08);
        level.playSound(null, origin.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1.0f, 1.35f);
    }
}
