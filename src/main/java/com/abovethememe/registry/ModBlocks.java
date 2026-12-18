package com.abovethememe.registry;

import com.abovethememe.yulong.StationBlock;
import com.abovethememe.yulong.ModuleType;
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

    private static final java.util.EnumMap<ModuleType, java.util.function.Supplier<Block>> STATION =
            new java.util.EnumMap<>(ModuleType.class);
    static {
        for (var type : ModuleType.values()) {
            var ref = BLOCKS.register(type.id(), () -> StationBlock.create(type));
            STATION.put(type, ref::get);
        }
    }

    public static Block station(ModuleType type) { return STATION.get(type).get(); }

    private static final DeferredRegister<net.minecraft.world.level.levelgen.feature.Feature<?>> FEATURES =
            DeferredRegister.create(net.minecraft.core.registries.Registries.FEATURE, AboveTheMemeMod.MOD_ID);
    static { FEATURES.register("yulong", com.abovethememe.yulong.YulongCity::new); }

    public static void register(IEventBus modEventBus) {
        FEATURES.register(modEventBus);
        BLOCKS.register(modEventBus);
    }
}
