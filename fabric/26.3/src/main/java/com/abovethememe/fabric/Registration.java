package com.abovethememe.fabric;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** New vanilla constructors require a key before delegating to super. Scope
 * each key to its factory, including nested factories and exceptional exits. */
public final class Registration {
    private static final ScopedValue<Identifier> ACTIVE = ScopedValue.newInstance();
    private Registration() {}

    static <T> T create(Identifier id, Supplier<T> factory) {
        return ScopedValue.where(ACTIVE, id).call(factory::get);
    }

    public static Item.Properties item() {
        return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, ACTIVE.get()));
    }

    public static BlockBehaviour.Properties block() {
        return BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, ACTIVE.get()));
    }

    public static ResourceKey<EntityType<?>> entity() {
        return ResourceKey.create(Registries.ENTITY_TYPE, ACTIVE.get());
    }
}
