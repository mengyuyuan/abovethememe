package com.abovethememe.registry;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.block.AbyssalSoilBlock;
import com.abovethememe.block.MinedEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, AboveTheMemeMod.MOD_ID);

    public static final RegistryObject<Block> MINED_ENTITY_BLOCK =
            BLOCKS.register("mined_entity_block", MinedEntityBlock::new);
    public static final RegistryObject<Block> ABYSSAL_SOIL =
            BLOCKS.register("abyssal_soil", AbyssalSoilBlock::new);

    public static final RegistryObject<Block> FILM_BLOCK =
            BLOCKS.register("film_block", com.abovethememe.photo.FilmBlock::new);

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
    }
}
