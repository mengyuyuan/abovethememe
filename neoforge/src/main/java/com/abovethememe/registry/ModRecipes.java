package com.abovethememe.registry;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.AuthorCustomRecipe;
import com.abovethememe.core.conceptknife.ConceptBladeAttachRecipe;
import com.abovethememe.core.conceptknife.ConceptBladeDetachRecipe;
import com.abovethememe.core.conceptknife.ConceptTraitGraftRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.RECIPE_SERIALIZER, AboveTheMemeMod.MOD_ID);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ConceptBladeAttachRecipe>> CONCEPT_BLADE_ATTACH =
            RECIPE_SERIALIZERS.register("concept_blade_attach",
                    () -> new SimpleCraftingRecipeSerializer<>(ConceptBladeAttachRecipe::new));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ConceptBladeDetachRecipe>> CONCEPT_BLADE_DETACH =
            RECIPE_SERIALIZERS.register("concept_blade_detach",
                    () -> new SimpleCraftingRecipeSerializer<>(ConceptBladeDetachRecipe::new));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ConceptTraitGraftRecipe>> CONCEPT_TRAIT_GRAFT =
            RECIPE_SERIALIZERS.register("concept_trait_graft",
                    () -> new SimpleCraftingRecipeSerializer<>(ConceptTraitGraftRecipe::new));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<AuthorCustomRecipe>> AUTHOR_CUSTOM_RECIPE =
            RECIPE_SERIALIZERS.register("author_custom_recipe",
                    () -> new SimpleCraftingRecipeSerializer<>(AuthorCustomRecipe::new));

    private ModRecipes() {
    }

    public static void register(IEventBus eventBus) {
        RECIPE_SERIALIZERS.register(eventBus);
    }
}
