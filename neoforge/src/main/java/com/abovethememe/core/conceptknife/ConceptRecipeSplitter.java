package com.abovethememe.core.conceptknife;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.ArrayList;
import java.util.List;

public final class ConceptRecipeSplitter {
    private ConceptRecipeSplitter() {
    }

    public static boolean trySplitItemEntity(ServerLevel level, ItemEntity itemEntity) {
        ItemStack stack = itemEntity.getItem();
        if (itemEntity.isRemoved() || stack.isEmpty() || ConceptBladeAttachment.isConceptBlade(stack)
                || IngredientPower.altered(stack) || ArmorShell.cut(stack)
                || UpgradePart.cut(stack) || UpgradePart.has(stack)
                || MountArmor.cut(stack) || MountArmor.has(stack)
                || LoomPattern.cut(stack) || LoomPattern.has(stack) || NativeMeal.cut(stack) || NativeMeal.has(stack)) {
            return false;
        }

        // Unknown rows must outlive missing mods. Do not consume such an item as plain ingredients.
        if (ItemEnchantments.hasRows(stack)) {
            return splitEnchantments(level,itemEntity,stack);
        }

        // 2. Try splitting crafting recipe back into ingredients (undamaged items only)
        if (!stack.isDamaged()) {
            for (var holder : level.getRecipeManager().getRecipes()) {
                var recipe=holder.value();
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

    private static boolean splitEnchantments(ServerLevel level, ItemEntity itemEntity, ItemStack stack) {
        ItemStack outA = stack.copyWithCount(1);
        ItemStack outB = ItemEnchantments.splitBook(outA);
        if (outB.isEmpty()) return false;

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
