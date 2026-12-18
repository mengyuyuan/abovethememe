package com.abovethememe.fabric;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/** Fabric's c tags are extended by the mod's data pack with vanilla defaults. */
public final class GameTags {
    private static ResourceLocation id(String name) { return ResourceLocation.tryBuild("c",name); }
    public static final class Blocks {
        public static final TagKey<Block> GLASS=TagKey.create(Registries.BLOCK,id("glass_blocks"));
        public static final TagKey<Block> GLASS_BLOCKS=GLASS;
        public static final TagKey<Block> ORES=TagKey.create(Registries.BLOCK,id("ores"));
    }
    public static final class EntityTypes {
        public static final TagKey<EntityType<?>> BOSSES=TagKey.create(Registries.ENTITY_TYPE,id("bosses"));
    }
    public static final class Items {
        public static final TagKey<Item> SHEARS=TagKey.create(Registries.ITEM,id("tools/shear"));
        public static final TagKey<Item> TOOLS_SHEAR=SHEARS;
    }
    private GameTags() {}
}
