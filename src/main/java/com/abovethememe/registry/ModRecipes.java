package com.abovethememe.registry;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.AuthorCustomRecipe;
import com.abovethememe.core.conceptknife.ConceptBladeAttachRecipe;
import com.abovethememe.core.conceptknife.ConceptBladeDetachRecipe;
import com.abovethememe.core.conceptknife.ConceptTraitGraftRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, AboveTheMemeMod.MOD_ID);

    public static final RegistryObject<RecipeSerializer<ConceptBladeAttachRecipe>> CONCEPT_BLADE_ATTACH =
            RECIPE_SERIALIZERS.register("concept_blade_attach",
                    () -> new SimpleCraftingRecipeSerializer<>(ConceptBladeAttachRecipe::new));

    public static final RegistryObject<RecipeSerializer<ConceptBladeDetachRecipe>> CONCEPT_BLADE_DETACH =
            RECIPE_SERIALIZERS.register("concept_blade_detach",
                    () -> new SimpleCraftingRecipeSerializer<>(ConceptBladeDetachRecipe::new));

    public static final RegistryObject<RecipeSerializer<ConceptTraitGraftRecipe>> CONCEPT_TRAIT_GRAFT =
            RECIPE_SERIALIZERS.register("concept_trait_graft",
                    () -> new SimpleCraftingRecipeSerializer<>(ConceptTraitGraftRecipe::new));

    public static final RegistryObject<RecipeSerializer<AuthorCustomRecipe>> AUTHOR_CUSTOM_RECIPE =
            RECIPE_SERIALIZERS.register("author_custom_recipe",
                    () -> new SimpleCraftingRecipeSerializer<>(AuthorCustomRecipe::new));

    private ModRecipes() {
    }

    public static void register(IEventBus eventBus) {
        RECIPE_SERIALIZERS.register(eventBus);
    }
}
