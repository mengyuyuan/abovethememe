package com.abovethememe.registry;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.entity.KindnessSwordEntity;
import com.abovethememe.entity.SpatialRiftEntity;
import com.abovethememe.entity.slice.SlicedBlockEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, AboveTheMemeMod.MOD_ID);

    public static final RegistryObject<EntityType<KindnessSwordEntity>> KINDNESS_SWORD = ENTITIES.register("kindness_sword",
            () -> EntityType.Builder.of(KindnessSwordEntity::new, MobCategory.MISC)
                    .sized(0.75f, 1.5f)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("kindness_sword"));

    public static final RegistryObject<EntityType<SpatialRiftEntity>> SPATIAL_RIFT = ENTITIES.register("spatial_rift",
            () -> EntityType.Builder.of(SpatialRiftEntity::new, MobCategory.MISC)
                    .sized(2.2f, 2.2f)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .fireImmune()
                    .build("spatial_rift"));

    public static final RegistryObject<EntityType<SlicedBlockEntity>> SLICED_BLOCK = ENTITIES.register("sliced_block",
            () -> EntityType.Builder.of(SlicedBlockEntity::new, MobCategory.MISC)
                    .sized(0.95f, 0.95f)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .fireImmune()
                    .build("sliced_block"));

    public static void register(IEventBus modEventBus) {
        ENTITIES.register(modEventBus);
    }
}
