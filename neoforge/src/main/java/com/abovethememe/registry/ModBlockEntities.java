package com.abovethememe.registry;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.block.MinedEntityBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE, AboveTheMemeMod.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MinedEntityBlockEntity>> MINED_ENTITY_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("mined_entity_block",
                    () -> BlockEntityType.Builder.of(MinedEntityBlockEntity::new, ModBlocks.MINED_ENTITY_BLOCK.get()).build(null));

    public static void register(IEventBus modEventBus) {
        BLOCK_ENTITIES.register(modEventBus);
    }
}
