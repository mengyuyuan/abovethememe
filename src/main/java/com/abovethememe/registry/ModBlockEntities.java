package com.abovethememe.registry;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.block.MinedEntityBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, AboveTheMemeMod.MOD_ID);

    public static final RegistryObject<BlockEntityType<MinedEntityBlockEntity>> MINED_ENTITY_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("mined_entity_block",
                    () -> BlockEntityType.Builder.of(MinedEntityBlockEntity::new, ModBlocks.MINED_ENTITY_BLOCK.get()).build(null));

    public static void register(IEventBus modEventBus) {
        BLOCK_ENTITIES.register(modEventBus);
    }
}
