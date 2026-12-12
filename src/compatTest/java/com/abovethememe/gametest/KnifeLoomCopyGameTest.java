package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.LoomPattern;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeLoomCopyGameTest {
    private static CompoundTag layer(String pattern, DyeColor dye) {
        var tag = new CompoundTag();
        tag.putString("Pattern",pattern);
        tag.putInt("Color",dye.getId());
        return tag;
    }

    private static void attach(Site s, ItemStack host, Item source) {
        var paper = s.cut(new ItemStack(source),LoomPattern.KEY+ForgeRegistries.ITEMS.getKey(source));
        s.h().assertTrue(ConceptItemGrafting.graftTraitOntoItem(host,paper)
                        && LoomPattern.preview(host).is(source),"Cannot graft " + source + " onto banner");
    }

    private static void check(Site s, ItemStack banner, Item expected, ListTag layers, String stage) {
        s.h().assertTrue(banner.is(Items.WHITE_BANNER) && banner.getCount()==1
                        && layers.equals(BannerBlockEntity.getItemPatterns(banner)),
                stage + " lost the two colored layers " + banner.getTag());
        if (expected!=null) {
            s.h().assertTrue(LoomPattern.preview(banner).is(expected),stage + " expected " + expected);
            var recovered = s.cut(banner,"ungraft:0");
            s.h().assertTrue(ForgeRegistries.ITEMS.getKey(expected).toString().equals(
                            recovered.getOrCreateTag().getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID)),
                    stage + " returned the wrong paper " + recovered.getTag());
        }
        s.h().assertTrue(!ConceptItemGrafting.hasAnyGraft(banner)
                        && ItemMechanicInspector.severItemTrait(banner,KIND_ITEM_SPECIAL,0,"ungraft:0").isEmpty()
                        && layers.equals(BannerBlockEntity.getItemPatterns(banner)),
                stage + " has a duplicated graft or changed pattern after recovery " + banner.getTag());
    }

    private static void duplicate(Site s, int printedSlot, int mask) {
        var printed = new ItemStack(Items.WHITE_BANNER);
        var blank = new ItemStack(Items.WHITE_BANNER);
        var layers = new ListTag();
        layers.add(layer("bs",DyeColor.RED));
        layers.add(layer("cr",DyeColor.BLUE));
        var data = new CompoundTag();
        data.put("Patterns",layers.copy());
        BlockItem.setBlockEntityData(printed,BlockEntityType.BANNER,data);
        Item fromPrinted = (mask & 1)!=0 ? Items.CREEPER_BANNER_PATTERN : null;
        Item fromBlank = (mask & 2)!=0 ? Items.FLOWER_BANNER_PATTERN : null;
        if (fromPrinted!=null) attach(s,printed,fromPrinted);
        if (fromBlank!=null) attach(s,blank,fromBlank);

        var player = s.miner();
        var menu = player.inventoryMenu;
        var original = printed.copy();
        String stage = "printedSlot=" + printedSlot + " graftMask=" + mask;
        for (int slot=1;slot<=2;slot++) {
            menu.setCarried(slot==printedSlot ? printed : blank);
            menu.clicked(slot,0,ClickType.PICKUP,player);
            s.h().assertTrue(menu.getCarried().isEmpty(),stage + " failed to insert slot " + slot);
        }
        var preview = menu.getSlot(0).getItem().copy();
        menu.clicked(0,0,ClickType.PICKUP,player);
        var output = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        s.h().assertTrue(!preview.isEmpty() && ItemStack.matches(preview,output)
                        && !menu.getSlot(0).hasItem() && !menu.getSlot(3-printedSlot).hasItem()
                        && ItemStack.matches(original,menu.getSlot(printedSlot).getItem())
                        && player.getInventory().isEmpty(),stage + " failed to keep exactly one original and one copy");
        menu.clicked(printedSlot,0,ClickType.PICKUP,player);
        var remainder = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        check(s,remainder,fromPrinted,layers,stage + " original");
        check(s,output,fromBlank,layers,stage + " copy");
    }

    @GameTest(template="arena",batch="knife_loom",timeoutTicks=140)
    public static void bannerCopyTransfersOnlyTheVisibleLayers(GameTestHelper h) {
        arena(h,s -> {
            for (int mask=0;mask<4;mask++) {
                duplicate(s,1,mask);
                duplicate(s,2,mask);
            }
            AboveTheMemeMod.LOGGER.info("LOOM_COPY_PASS cases=8 orders=2 layers=red+blue grafts=none,printed,blank,both recovered=8");
        });
    }
}
