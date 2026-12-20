package com.abovethememe.fabric;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

/** Preserve nullable lookups for unknown mod ids even in vanilla defaulted registries. */
public record GameRegistries<T>(Registry<T> registry) {
    public T getValue(ResourceLocation key) { return key==null?null:registry.getOptional(key).orElse(null); }
    public ResourceLocation getKey(T value) { return value==null?null:registry.getKey(value); }
    public Collection<T> getValues() { return registry.stream().toList(); }
    public Set<ResourceLocation> getKeys() { return registry.keySet(); }
    public boolean containsKey(ResourceLocation key) { return registry.containsKey(key); }
    public boolean isEmpty() { return registry.size()==0; }
    public Set<Map.Entry<net.minecraft.resources.ResourceKey<T>,T>> getEntries() { return registry.entrySet(); }
    public static final GameRegistries<net.minecraft.world.entity.ai.attributes.Attribute> ATTRIBUTES=new GameRegistries<>(BuiltInRegistries.ATTRIBUTE);
    public static final GameRegistries<net.minecraft.world.level.block.entity.BlockEntityType<?>> BLOCK_ENTITY_TYPES=new GameRegistries<>(BuiltInRegistries.BLOCK_ENTITY_TYPE);
    public static final GameRegistries<net.minecraft.world.level.block.Block> BLOCKS=new GameRegistries<>(BuiltInRegistries.BLOCK);
    public static final GameRegistries<net.minecraft.world.item.enchantment.Enchantment> ENCHANTMENTS=new GameRegistries<>(BuiltInRegistries.ENCHANTMENT);
    public static final GameRegistries<net.minecraft.world.entity.EntityType<?>> ENTITY_TYPES=new GameRegistries<>(BuiltInRegistries.ENTITY_TYPE);
    public static final GameRegistries<net.minecraft.world.level.material.Fluid> FLUIDS=new GameRegistries<>(BuiltInRegistries.FLUID);
    public static final GameRegistries<net.minecraft.world.item.Item> ITEMS=new GameRegistries<>(BuiltInRegistries.ITEM);
    public static final GameRegistries<net.minecraft.world.effect.MobEffect> MOB_EFFECTS=new GameRegistries<>(BuiltInRegistries.MOB_EFFECT);
    public static final GameRegistries<net.minecraft.core.particles.ParticleType<?>> PARTICLE_TYPES=new GameRegistries<>(BuiltInRegistries.PARTICLE_TYPE);
    public static final GameRegistries<net.minecraft.world.item.alchemy.Potion> POTIONS=new GameRegistries<>(BuiltInRegistries.POTION);
    public static final GameRegistries<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPE_SERIALIZERS=new GameRegistries<>(BuiltInRegistries.RECIPE_SERIALIZER);
    public static final GameRegistries<net.minecraft.sounds.SoundEvent> SOUND_EVENTS=new GameRegistries<>(BuiltInRegistries.SOUND_EVENT);
}
