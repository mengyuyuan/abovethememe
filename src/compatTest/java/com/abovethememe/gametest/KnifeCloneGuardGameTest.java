package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.LoomPattern;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.crafting.BookCloningRecipe;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.MapCloningRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeCloneGuardGameTest {
    private static ItemStack graft(Site s, ItemStack original) {
        var paper = s.cut(new ItemStack(Items.CREEPER_BANNER_PATTERN),"loom_pattern:minecraft:creeper_banner_pattern");
        var host = original.copy();
        s.h().assertTrue(ConceptItemGrafting.graftTraitOntoItem(host,paper),"Cannot attach template to " + host);
        var loaded = ItemStack.of(host.serializeNBT());
        s.h().assertTrue(LoomPattern.preview(loaded).is(Items.CREEPER_BANNER_PATTERN),"Template lost during reload");
        return loaded;
    }

    private static ItemStack filled(Site s) {
        return MapItem.create(s.level(),s.target().getX(),s.target().getZ(),(byte)0,true,false);
    }

    private static void cloneRecipe(Site s, CraftingRecipe recipe, ItemStack source, ItemStack blank, ItemStack expected) {
        var grid = new TransientCraftingContainer(s.miner().inventoryMenu,3,3);
        for (int mask=0;mask<4;mask++) {
            var first = (mask&1)==0 ? source : graft(s,source);
            var second = (mask&2)==0 ? blank : graft(s,blank);
            grid.setItem(1,first.copy());
            grid.setItem(8,second.copy());
            boolean matches = recipe.matches(grid,s.level());
            // Also call assemble directly, as automation may use a cached recipe.
            var out = recipe.assemble(grid,s.level().registryAccess());
            s.h().assertTrue(matches==(mask==0) && (mask==0 ? ItemStack.matches(out,expected) : out.isEmpty())
                            && ItemStack.matches(grid.getItem(1),first) && ItemStack.matches(grid.getItem(8),second),
                    "Unexpected clone " + recipe.getId() + " mask=" + mask + " matches=" + matches + " out=" + out);
        }
    }

    @GameTest(template="arena",batch="knife_loom",timeoutTicks=140)
    public static void mapAndBookRecipesKeepGraftsOutOfCopies(GameTestHelper h) {
        arena(h,s -> {
            var id = ResourceLocation.tryParse("abovethememe:test_map_copy");
            var map = filled(s);
            cloneRecipe(s,new MapCloningRecipe(id,CraftingBookCategory.MISC),map,new ItemStack(Items.MAP),
                    map.copyWithCount(2));
            var book = new ItemStack(Items.WRITTEN_BOOK);
            var tag = book.getOrCreateTag();
            tag.putString("author","QA");
            tag.putString("title","Copy");
            var pages = new ListTag();
            pages.add(StringTag.valueOf("{\"text\":\"Ink\"}"));
            tag.put("pages",pages);
            var copy = book.copy();
            copy.getOrCreateTag().putInt("generation",1);
            id = ResourceLocation.tryParse("abovethememe:test_book_copy");
            cloneRecipe(s,new BookCloningRecipe(id,CraftingBookCategory.MISC),book,new ItemStack(Items.WRITABLE_BOOK),copy);
            AboveTheMemeMod.LOGGER.info("LOOM_RECIPE_COPY_PASS plain=map+book denied=source+blank+both inputs=intact");
        });
    }

    @GameTest(template="arena",batch="knife_loom",timeoutTicks=140)
    public static void cartographyRevokesAndRestoresMapCopies(GameTestHelper h) {
        arena(h,s -> {
            s.level().setBlockAndUpdate(s.target(),Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
            var actor = s.miner();
            var menu = new CartographyTableMenu(1,actor.getInventory(),ContainerLevelAccess.create(s.level(),s.target()));
            var source = filled(s);
            var blank = new ItemStack(Items.MAP);
            var expected = source.copyWithCount(2);
            menu.getSlot(0).set(source.copy());
            menu.getSlot(1).set(blank.copy());
            for (int slot=0;slot<2;slot++) {
                h.assertTrue(ItemStack.matches(menu.getSlot(2).getItem(),expected),"Missing native map copies");
                var input = slot==0 ? source : blank;
                var host = graft(s,input);
                // Replace the stack in place, without an intervening empty slot clearing the old preview.
                menu.getSlot(slot).set(host.copy());
                h.assertTrue(!menu.getSlot(2).hasItem(),"Stale map result after replacing slot " + slot);
                menu.clicked(2,0,ClickType.PICKUP,actor);
                menu.clicked(2,0,ClickType.QUICK_MOVE,actor);
                h.assertTrue(menu.getCarried().isEmpty() && actor.getInventory().isEmpty() && !menu.getSlot(2).hasItem()
                                && ItemStack.matches(menu.getSlot(0).getItem(),slot==0 ? host : source)
                                && ItemStack.matches(menu.getSlot(1).getItem(),slot==1 ? host : blank),
                        "Blocked map copy changed inputs or produced output for slot " + slot);
                menu.getSlot(slot).set(input.copy());
            }
            menu.clicked(2,0,ClickType.PICKUP,actor);
            h.assertTrue(ItemStack.matches(menu.getCarried(),expected) && !menu.getSlot(0).hasItem()
                            && !menu.getSlot(1).hasItem() && !menu.getSlot(2).hasItem(),
                    "Plain map copy did not recover after removing grafts");
            AboveTheMemeMod.LOGGER.info("LOOM_TABLE_COPY_PASS denied=filled+blank pickup=false quick_move=false restored=2");
        });
    }
}
