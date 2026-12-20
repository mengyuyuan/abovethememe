package com.abovethememe.registry;

import com.abovethememe.yulong.ModuleType;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.AbyssalSoilItem;
import com.abovethememe.item.AimuTattooItem;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.item.BitterPotatoAshItem;
import com.abovethememe.item.BitterPotatoItem;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.item.DayunSpawnItem;
import com.abovethememe.item.ImpostorWateringCanItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.item.KindnessSwordItem;
import com.abovethememe.item.MadubiaoBadgeItem;
import com.abovethememe.item.ManuscriptPageItem;
import com.abovethememe.item.MinedEntityBlockItem;
import com.abovethememe.item.OobArchiveBookItem;
import com.abovethememe.item.SeveredHealthBarItem;
import com.abovethememe.item.SeveredHudBarItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.ITEM, AboveTheMemeMod.MOD_ID);

    public static final DeferredHolder<Item, Item> MEMORY_CAMERA = ITEMS.register("memory_camera", com.abovethememe.photo.CameraItem::new);
    public static final DeferredHolder<Item, Item> FILM_ITEM = ITEMS.register("film_item", com.abovethememe.photo.FilmItem::new);
    public static final DeferredHolder<Item, Item> LIVING_PHOTO = ITEMS.register("living_photo", com.abovethememe.photo.PhotoPaper::new);
    public static final DeferredHolder<Item, Item> DRAGON_SPINE = ITEMS.register("dragon_spine", com.abovethememe.item.DragonSpineItem::new);
    public static final DeferredHolder<Item, Item> NIETZSCHE_FINGER = ITEMS.register("nietzsche_finger", com.abovethememe.photo.Finger::new);
    public static final DeferredHolder<Item, Item> KINDNESS_SWORD = ITEMS.register("kindness_sword", KindnessSwordItem::new);
    public static final DeferredHolder<Item, Item> CONTAINMENT_BOX = ITEMS.register("containment_box", ContainmentBoxItem::new);
    public static final DeferredHolder<Item, Item> CONCEPT_KNIFE = ITEMS.register("concept_knife", ConceptKnifeItem::new);
    public static final DeferredHolder<Item, Item> AUTHOR_BRUSH = ITEMS.register("author_brush", AuthorBrushItem::new);
    public static final DeferredHolder<Item, Item> MANUSCRIPT_PAGE = ITEMS.register("manuscript_page", ManuscriptPageItem::new);
    public static final DeferredHolder<Item, Item> SEVERED_HEALTH_BAR = ITEMS.register("severed_health_bar", SeveredHealthBarItem::new);
    public static final DeferredHolder<Item, Item> SEVERED_HUD_BAR = ITEMS.register("severed_hud_bar", SeveredHudBarItem::new);
    public static final DeferredHolder<Item, Item> JSON_TRAIT_PAPER = ITEMS.register("json_trait_paper", JsonTraitPaperItem::new);
    public static final DeferredHolder<Item, Item> OOB_ARCHIVE_BOOK = ITEMS.register("oob_archive_book", OobArchiveBookItem::new);
    public static final DeferredHolder<Item, Item> MINED_ENTITY_BLOCK = ITEMS.register("mined_entity_block", MinedEntityBlockItem::new);
    public static final DeferredHolder<Item,AimuTattooItem> AIMU_TATTOO = ITEMS.register("aimu_tattoo", AimuTattooItem::new);
    public static final DeferredHolder<Item,com.abovethememe.item.QuantumEggItem> QUANTUM_EGG = ITEMS.register("quantum_egg", com.abovethememe.item.QuantumEggItem::new);
    public static final DeferredHolder<Item, Item> MADUBIAO_BADGE = ITEMS.register("madubiao_badge", MadubiaoBadgeItem::new);
    public static final DeferredHolder<Item, Item> BITTER_POTATO = ITEMS.register("bitter_potato", () -> new BitterPotatoItem(0));
    public static final DeferredHolder<Item, Item> COOKED_BITTER_POTATO = ITEMS.register("cooked_bitter_potato", () -> new BitterPotatoItem(1));
    public static final DeferredHolder<Item, Item> CHARRED_BITTER_POTATO = ITEMS.register("charred_bitter_potato", () -> new BitterPotatoItem(2));
    public static final DeferredHolder<Item, Item> BITTER_POTATO_ASH = ITEMS.register("bitter_potato_ash", BitterPotatoAshItem::new);
    public static final DeferredHolder<Item, Item> DAYUN_SPAWN_EGG = ITEMS.register("dayun_spawn_egg", DayunSpawnItem::new);
    public static final DeferredHolder<Item, Item> IMPOSTOR_SPAWN_EGG = ITEMS.register("impostor_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.IMPOSTOR, 0x14141A, 0xE6E6F2, new Item.Properties()));
    public static final DeferredHolder<Item, Item> IMPOSTOR_WATERING_CAN = ITEMS.register("impostor_watering_can", ImpostorWateringCanItem::new);
    public static final DeferredHolder<Item, Item> ABYSSAL_SOIL = ITEMS.register("abyssal_soil", AbyssalSoilItem::new);

    public static final DeferredHolder<Item, Item> XIAOSHI_CHIP = ITEMS.register("xiaoshi_chip", com.abovethememe.yulong.XiaoshiChip::new);
    static {
        for (var type : ModuleType.values()) {
            ITEMS.register(type.id(), () -> new net.minecraft.world.item.BlockItem(ModBlocks.station(type), new Item.Properties()));
        }
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
