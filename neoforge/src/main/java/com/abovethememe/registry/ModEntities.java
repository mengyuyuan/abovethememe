package com.abovethememe.registry;

import com.abovethememe.yulong.StationWitness;
import com.abovethememe.entity.InkFigure;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.entity.DayunTruckEntity;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.entity.KindnessSwordEntity;
import com.abovethememe.entity.SpatialRiftEntity;
import com.abovethememe.entity.SpineProjection;
import com.abovethememe.entity.SpineCarriage;
import com.abovethememe.entity.WirePulseEntity;
import com.abovethememe.entity.slice.SlicedBlockEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE, AboveTheMemeMod.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<InkFigure>> INK_FIGURE = ENTITIES.register("ink_figure",
            () -> EntityType.Builder.<InkFigure>of(InkFigure::new, MobCategory.MISC)
                    .sized(.60f,1.80f).clientTrackingRange(8).build("ink_figure"));
    public static final DeferredHolder<EntityType<?>, EntityType<StationWitness>> STATION_WITNESS = ENTITIES.register("station_witness",
            () -> EntityType.Builder.<StationWitness>of(StationWitness::new, MobCategory.CREATURE)
                    .sized(.60f,1.80f).clientTrackingRange(8).build("station_witness"));
    public static final DeferredHolder<EntityType<?>, EntityType<StationWitness>> STATION_STAFF = ENTITIES.register("station_staff",
            () -> EntityType.Builder.<StationWitness>of(StationWitness::new, MobCategory.CREATURE)
                    .sized(.60f,1.80f).clientTrackingRange(8).build("station_staff"));

    public static final DeferredHolder<EntityType<?>, EntityType<SpineCarriage>> SPINE_CARRIAGE = ENTITIES.register("spine_carriage",
            () -> EntityType.Builder.<SpineCarriage>of(SpineCarriage::new, MobCategory.MISC)
                    .sized(1.66f,1.46f).clientTrackingRange(8).updateInterval(1)
                    .noSave().noSummon().fireImmune().build("spine_carriage"));

    public static final DeferredHolder<EntityType<?>, EntityType<SpineProjection>> SPINE_PROJECTION = ENTITIES.register("spine_projection",
            () -> EntityType.Builder.<SpineProjection>of(SpineProjection::new, MobCategory.MISC)
                    .sized(.18f,.18f).clientTrackingRange(8).updateInterval(20)
                    .noSave().noSummon().fireImmune().build("spine_projection"));

    public static final DeferredHolder<EntityType<?>, EntityType<WirePulseEntity>> WIRE_PULSE = ENTITIES.register("wire_pulse",
            () -> EntityType.Builder.<WirePulseEntity>of(WirePulseEntity::new, MobCategory.MISC)
                    .sized(.18f,.14f).clientTrackingRange(8).updateInterval(1)
                    .noSave().noSummon().fireImmune().build("wire_pulse"));

    public static final DeferredHolder<EntityType<?>, EntityType<KindnessSwordEntity>> KINDNESS_SWORD = ENTITIES.register("kindness_sword",
            () -> EntityType.Builder.of(KindnessSwordEntity::new, MobCategory.MISC)
                    .sized(0.75f, 1.5f)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("kindness_sword"));

    public static final DeferredHolder<EntityType<?>, EntityType<SpatialRiftEntity>> SPATIAL_RIFT = ENTITIES.register("spatial_rift",
            () -> EntityType.Builder.of(SpatialRiftEntity::new, MobCategory.MISC)
                    .sized(2.2f, 2.2f)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .fireImmune()
                    .build("spatial_rift"));

    public static final DeferredHolder<EntityType<?>, EntityType<SlicedBlockEntity>> SLICED_BLOCK = ENTITIES.register("sliced_block",
            () -> EntityType.Builder.of(SlicedBlockEntity::new, MobCategory.MISC)
                    .sized(0.95f, 0.95f)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .fireImmune()
                    .build("sliced_block"));

    public static final DeferredHolder<EntityType<?>, EntityType<DayunTruckEntity>> DAYUN_TRUCK = ENTITIES.register("dayun_truck",
            () -> EntityType.Builder.of(DayunTruckEntity::new, MobCategory.MISC)
                    .sized(2.6f, 2.9f)
                    .clientTrackingRange(12)
                    .updateInterval(1)
                    .fireImmune()
                    .build("dayun_truck"));

    public static final DeferredHolder<EntityType<?>, EntityType<DayunFlatEntity>> DAYUN_FLAT = ENTITIES.register("dayun_flat",
            () -> EntityType.Builder.of(DayunFlatEntity::new, MobCategory.MISC)
                    .sized(1.1f, 0.65f)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("dayun_flat"));

    public static final DeferredHolder<EntityType<?>, EntityType<ImpostorEntity>> IMPOSTOR = ENTITIES.register("impostor",
            () -> EntityType.Builder.of(ImpostorEntity::new, MobCategory.CREATURE)
                    .sized(0.6f, 1.8f)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .build("impostor"));

    public static void register(IEventBus modEventBus) {
        ENTITIES.register(modEventBus);
    }
}
