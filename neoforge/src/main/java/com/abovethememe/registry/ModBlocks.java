package com.abovethememe.registry;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.block.AbyssalSoilBlock;
import com.abovethememe.block.MinedEntityBlock;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.BLOCK, AboveTheMemeMod.MOD_ID);

    public static final DeferredHolder<Block, Block> MINED_ENTITY_BLOCK =
            BLOCKS.register("mined_entity_block", MinedEntityBlock::new);
    public static final DeferredHolder<Block, Block> ABYSSAL_SOIL =
            BLOCKS.register("abyssal_soil", AbyssalSoilBlock::new);

    public static final DeferredHolder<Block, Block> FILM_BLOCK =
            BLOCKS.register("film_block", com.abovethememe.photo.FilmBlock::new);

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
    }
}
