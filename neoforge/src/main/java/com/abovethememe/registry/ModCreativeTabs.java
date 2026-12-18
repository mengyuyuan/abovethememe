package com.abovethememe.registry;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, AboveTheMemeMod.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN_TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + AboveTheMemeMod.MOD_ID + ".main"))
                    .icon(() -> new ItemStack(ModItems.KINDNESS_SWORD.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.KINDNESS_SWORD.get());
                        output.accept(ModItems.CONTAINMENT_BOX.get());
                        output.accept(ModItems.CONCEPT_KNIFE.get());
                        output.accept(ModItems.AUTHOR_BRUSH.get());
                        output.accept(ModItems.MEMORY_CAMERA.get());
                        output.accept(ModItems.NIETZSCHE_FINGER.get());
                        output.accept(ModItems.XIAOSHI_CHIP.get());
                        output.accept(ModItems.DRAGON_SPINE.get());
                        output.accept(ModItems.MANUSCRIPT_PAGE.get());
                        output.accept(ModItems.MADUBIAO_BADGE.get());
                        output.accept(ModItems.AIMU_TATTOO.get());
                        output.accept(ModItems.QUANTUM_EGG.get());
                        output.accept(ModItems.BITTER_POTATO.get());
                        output.accept(ModItems.SEVERED_HEALTH_BAR.get());
                        output.accept(ModItems.JSON_TRAIT_PAPER.get());
                        output.accept(ModItems.OOB_ARCHIVE_BOOK.get());
                        output.accept(ModItems.MINED_ENTITY_BLOCK.get());
                        output.accept(ModItems.DAYUN_SPAWN_EGG.get());
                        output.accept(ModItems.IMPOSTOR_SPAWN_EGG.get());
                        output.accept(ModItems.IMPOSTOR_WATERING_CAN.get());
                        output.accept(ModItems.ABYSSAL_SOIL.get());
                        ItemStack sealedDayun = new ItemStack(ModItems.CONTAINMENT_BOX.get());
                        com.abovethememe.item.ContainmentBoxItem.sealDayun(sealedDayun);
                        output.accept(sealedDayun);
                        ItemStack sealedImpostor = new ItemStack(ModItems.CONTAINMENT_BOX.get());
                        com.abovethememe.item.ContainmentBoxItem.sealImpostor(sealedImpostor, 3);
                        output.accept(sealedImpostor);
                    })
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> PHOTOS = TABS.register("photos",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.abovethememe.photos"))
                    .withSearchBar()
                    .icon(() -> new ItemStack(ModItems.LIVING_PHOTO.get()))
                    .displayItems((params, output) -> com.abovethememe.photo.PhotoCatalog.fill(output))
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> YULONG = TABS.register("yulong",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.abovethememe.yulong"))
                    .icon(() -> new ItemStack(ModItems.XIAOSHI_CHIP.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.XIAOSHI_CHIP.get());
                        for (var type : com.abovethememe.yulong.ModuleType.values())
                            if (!type.portal() && type!=com.abovethememe.yulong.ModuleType.FILM) output.accept(ModBlocks.station(type));
                    })
                    .build());

    public static void register(IEventBus modEventBus) {
        TABS.register(modEventBus);
    }
}
