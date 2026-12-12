package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.LoomPattern;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeLoomGameTest {
    private static final int SLOT = 11;
    private static final String PREFIX = "loom_pattern:";
    private static final String ID = "minecraft:creeper_banner_pattern";
    private static final String OTHER = "minecraft:flower_banner_pattern";

    private static ItemStack saved(ItemStack stack) {
        return ItemStack.of(stack.serializeNBT());
    }

    private static ItemStack cut(Site s, ItemStack donor, String key) {
        var row = ItemMechanicInspector.collectItemEntries(donor).stream()
                .filter(e -> !e.severed() && e.kind()==KIND_ITEM_SPECIAL && key.equals(e.keyId())).findFirst()
                .orElseThrow(() -> new AssertionError("Missing loom menu entry " + key + " on " + donor));
        var maker = s.owner();
        var inv = maker.getInventory();
        inv.setItem(0,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        inv.setItem(SLOT,donor);
        var request = new SeverTraitRequestPacket(OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT,100000+SLOT,
                BlockPos.ZERO,row.kind(),row.traitBit(),key,0);
        ConceptKnifeDispatcher.handleTraitSeverRequest(maker,request);
        ConceptKnifeDispatcher.handleTraitSeverRequest(maker,request);
        var sheet = inv.removeItemNoUpdate(1);
        s.h().assertTrue(inv.removeItemNoUpdate(SLOT)==donor && donor.getCount()==1
                        && inv.removeItemNoUpdate(0).is(ModItems.CONCEPT_KNIFE.get()) && inv.isEmpty()
                        && sheet.getCount()==1 && sheet.getItem() instanceof JsonTraitPaperItem,
                "Menu replay lost a host or did not yield exactly one paper " + key + " " + sheet);
        return saved(sheet);
    }

    private static ItemStack attach(Site s, Item host, ItemStack paper) {
        var maker = s.owner();
        var stack = new ItemStack(host);
        stack.getOrCreateTag().putInt("loom_host",72);
        maker.getInventory().setItem(SLOT,stack);
        var menu = maker.inventoryMenu;
        menu.setCarried(paper);
        menu.clicked(SLOT,1,ClickType.PICKUP,maker);
        var loaded = saved(maker.getInventory().removeItemNoUpdate(SLOT));
        s.h().assertTrue(paper.isEmpty() && menu.getCarried().isEmpty() && ConceptItemGrafting.hasAnyGraft(loaded)
                        && loaded.getCount()==1 && loaded.is(host),"Pattern paper rejected on " + host);
        return loaded;
    }

    private static ItemStack donor() {
        var stack = new ItemStack(Items.CREEPER_BANNER_PATTERN);
        stack.getOrCreateTag().putInt("loom_mark",79);
        return stack;
    }

    private static ItemStack paper(Site s) { return cut(s,donor(),PREFIX+ID); }

    private static void checkPaper(Site s, ItemStack sheet) {
        var tag = sheet.getOrCreateTag();
        s.h().assertTrue(sheet.getItem() instanceof JsonTraitPaperItem && sheet.getCount()==1
                        && (PREFIX+ID).equals(tag.getString(JsonTraitPaperItem.TAG_KEY_ID))
                        && ID.equals(tag.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID))
                        && tag.getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT).getInt("loom_mark")==79,
                "Recovered paper lost source " + tag);
    }

    private static BlockHitResult top(BlockPos pos) {
        return new BlockHitResult(Vec3.atBottomCenterOf(pos.above()),Direction.UP,pos,false);
    }

    private static LoomMenu open(Site s) {
        var p = s.miner();
        s.level().setBlockAndUpdate(s.target(),Blocks.LOOM.defaultBlockState());
        s.h().assertTrue(p.getMainHandItem().isEmpty() && p.gameMode.useItemOn(p,s.level(),p.getMainHandItem(),
                        MAIN_HAND,top(s.target())).consumesAction() && p.containerMenu instanceof LoomMenu
                        && p.containerMenu.stillValid(p),"Cannot open survival loom");
        return (LoomMenu)p.containerMenu;
    }

    private static void insert(Site s, Slot slot, ItemStack stack) {
        var p = s.miner();
        var menu = p.containerMenu;
        var copy = stack.copy();
        menu.setCarried(stack);
        menu.clicked(slot.index,0,ClickType.PICKUP,p);
        s.h().assertTrue(menu.getCarried().isEmpty() && ItemStack.matches(copy,slot.getItem()),
                "Rejected input " + copy + " at " + slot.index);
    }

    private static void quick(Site s, LoomMenu menu, ItemStack stack) {
        var p = s.miner();
        var inv = p.getInventory();
        var copy = stack.copy();
        inv.setItem(SLOT,stack);
        var slot = menu.slots.stream().filter(x -> x.container==inv && x.getSlotIndex()==SLOT).findFirst().orElseThrow();
        menu.clicked(slot.index,0,ClickType.QUICK_MOVE,p);
        s.h().assertTrue(inv.isEmpty() && ItemStack.matches(copy,menu.getPatternSlot().getItem())
                && !menu.getBannerSlot().hasItem() && !menu.getDyeSlot().hasItem(),"Shift-click misrouted " + copy);
    }

    private static ItemStack weave(Site s, LoomMenu menu, ResourceKey<BannerPattern> expected,
                                   ItemStack banner, DyeColor color) {
        var p = s.miner();
        var host = menu.getPatternSlot().getItem().copy();
        int layer = BannerBlockEntity.getPatternCount(banner);
        insert(s,menu.getBannerSlot(),banner);
        insert(s,menu.getDyeSlot(),new ItemStack(DyeItem.byColor(color)));
        var choices = menu.getSelectablePatterns();
        s.h().assertTrue(choices.size()==1 && choices.get(0).is(expected)
                        && menu.clickMenuButton(p,0) && menu.getSelectedBannerPatternIndex()==0,
                "Unexpected choices for " + host + " expected " + expected + " got " + choices);
        var before = menu.getResultSlot().getItem().copy();
        menu.clicked(menu.getResultSlot().index,0,ClickType.PICKUP,p);
        var result = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        var patterns = BannerBlockEntity.getItemPatterns(result);
        s.h().assertTrue(result.is(Items.WHITE_BANNER) && result.getCount()==1 && ItemStack.matches(before,result)
                        && patterns!=null && patterns.size()==layer+1
                        && choices.get(0).value().getHashname().equals(patterns.getCompound(layer).getString("Pattern"))
                        && color.getId()==patterns.getCompound(layer).getInt("Color")
                        && !menu.getResultSlot().hasItem() && !menu.getBannerSlot().hasItem()
                        && !menu.getDyeSlot().hasItem() && ItemStack.matches(host,menu.getPatternSlot().getItem()),
                "Bad banner or input cost after layer " + layer + " " + result.getTag());
        return result;
    }

    private static ItemStack close(Site s, LoomMenu menu) {
        var p = s.miner();
        var before = menu.getPatternSlot().getItem().copy();
        p.closeContainer();
        var inv = p.getInventory();
        var returned = inv.removeItemNoUpdate(0);
        s.h().assertTrue(p.containerMenu==p.inventoryMenu && inv.isEmpty() && ItemStack.matches(before,returned),
                "Loom did not return the single unchanged template " + before + " got " + returned);
        return saved(returned);
    }

    private static void reject(Site s, ItemStack stack) {
        var menu = open(s);
        var p = s.miner();
        var copy = stack.copy();
        menu.setCarried(stack);
        menu.clicked(menu.getPatternSlot().index,0,ClickType.PICKUP,p);
        s.h().assertTrue(ItemStack.matches(copy,menu.getCarried()) && !menu.getPatternSlot().hasItem()
                        && !menu.getPatternSlot().mayPlace(stack),"Invalid template inserted " + stack);
        menu.setCarried(ItemStack.EMPTY);
        p.closeContainer();
    }

    @GameTest(template="arena",batch="knife_loom",timeoutTicks=140)
    public static void bookReusesRealPatternUntilSevered(GameTestHelper h) {
        arena(h,s -> {
            var menu = open(s);
            quick(s,menu,donor());
            var first = weave(s,menu,BannerPatterns.CREEPER,new ItemStack(Items.WHITE_BANNER),DyeColor.RED);
            var control = weave(s,menu,BannerPatterns.CREEPER,first,DyeColor.BLUE);
            var original = close(s,menu);
            var sheet = cut(s,original,PREFIX+ID);
            reject(s,saved(original));
            var book = attach(s,Items.BOOK,sheet);
            h.assertTrue(ItemStack.matches(donor(),LoomPattern.preview(book)),"Lost source NBT on book");
            menu = open(s);
            quick(s,menu,book);
            var red = weave(s,menu,BannerPatterns.CREEPER,new ItemStack(Items.WHITE_BANNER),DyeColor.RED);
            var result = weave(s,menu,BannerPatterns.CREEPER,red,DyeColor.BLUE);
            h.assertTrue(ItemStack.matches(control,result),"Two-layer banner differs from native template");
            book = close(s,menu);
            var back = cut(s,book,"ungraft:0");
            checkPaper(s,back);
            h.assertTrue(book.is(Items.BOOK) && book.getOrCreateTag().getInt("loom_host")==72
                            && LoomPattern.preview(book).isEmpty(),"Book lost or still active");
            reject(s,book);
            menu = open(s);
            quick(s,menu,attach(s,Items.OAK_PLANKS,back));
            weave(s,menu,BannerPatterns.CREEPER,new ItemStack(Items.WHITE_BANNER),DyeColor.GREEN);
            close(s,menu);
            AboveTheMemeMod.LOGGER.info("LOOM_HOST_BOOK_PASS quickMove=true layers=red+blue recovered=planks");
        });
    }

    @GameTest(template="arena",batch="knife_loom",timeoutTicks=140)
    public static void dyeAndBannerCanOccupyPatternSlotManually(GameTestHelper h) {
        arena(h,s -> {
            for (var host : new Item[]{Items.YELLOW_DYE,Items.BLUE_BANNER}) {
                var carrier = attach(s,host,paper(s));
                var menu = open(s);
                insert(s,menu.getPatternSlot(),carrier);
                weave(s,menu,BannerPatterns.CREEPER,new ItemStack(Items.WHITE_BANNER),DyeColor.BLACK);
                var returned = close(s,menu);
                h.assertTrue(returned.is(host) && ItemStack.matches(donor(),LoomPattern.preview(returned)),
                        "Template consumed as a regular input " + host);
            }
            AboveTheMemeMod.LOGGER.info("LOOM_HOST_MANUAL_PASS dye=yellow banner=blue layer=black");
        });
    }

    @GameTest(template="arena",batch="knife_loom",timeoutTicks=140)
    public static void patternHostRevertsToFlowerWhenUnbound(GameTestHelper h) {
        arena(h,s -> {
            var flower = attach(s,Items.FLOWER_BANNER_PATTERN,paper(s));
            var menu = open(s);
            quick(s,menu,flower);
            weave(s,menu,BannerPatterns.CREEPER,new ItemStack(Items.WHITE_BANNER),DyeColor.GREEN);
            flower = close(s,menu);
            checkPaper(s,cut(s,flower,"ungraft:0"));
            menu = open(s);
            quick(s,menu,flower);
            weave(s,menu,BannerPatterns.FLOWER,new ItemStack(Items.WHITE_BANNER),DyeColor.GREEN);
            close(s,menu);
            AboveTheMemeMod.LOGGER.info("LOOM_HOST_PRIORITY_PASS override=creeper restored=flower");
        });
    }

    @GameTest(template="arena",batch="knife_loom",timeoutTicks=140)
    public static void duplicateOrForgedTemplatesAreRejected(GameTestHelper h) {
        arena(h,s -> {
            var sheet = paper(s);
            for (int mutation=0;mutation<3;mutation++) {
                var edit = sheet.copy();
                var data = edit.getOrCreateTag();
                if (mutation==0) data.putString(JsonTraitPaperItem.TAG_KEY_ID,PREFIX+OTHER);
                if (mutation==1) data.putString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID,OTHER);
                if (mutation==2) {
                    data.putString(JsonTraitPaperItem.TAG_KEY_ID,PREFIX+"minecraft:diamond");
                    data.putString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID,"minecraft:diamond");
                }
                var book = new ItemStack(Items.BOOK);
                h.assertTrue(!ConceptItemGrafting.graftTraitOntoItem(book,saved(edit))
                        && !ConceptItemGrafting.hasAnyGraft(book),"Invalid template paper accepted " + mutation);
            }
            var host = attach(s,Items.BOOK,sheet);
            var before = host.copy();
            var second = cut(s,new ItemStack(Items.FLOWER_BANNER_PATTERN),PREFIX+OTHER);
            h.assertTrue(!ConceptItemGrafting.graftTraitOntoItem(host,second) && ItemStack.matches(host,before),
                    "Second template accepted");
            for (int mutation=0;mutation<3;mutation++) {
                var copy = host.copy();
                var row = ConceptItemGrafting.getGraftedTraitsTag(copy).getCompound(0);
                var tag = row.getCompound("paperTag");
                if (mutation==0) row.putString("keyId",PREFIX+OTHER);
                if (mutation>0) tag.putString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID,OTHER);
                if (mutation==2) tag.putString(JsonTraitPaperItem.TAG_KEY_ID,PREFIX+OTHER);
                var loaded = saved(copy);
                reject(s,loaded);
                h.assertTrue(LoomPattern.preview(loaded).isEmpty()
                                && ItemMechanicInspector.severItemTrait(loaded,KIND_ITEM_SPECIAL,0,"ungraft:0").isEmpty(),
                        "Recovered forged template " + mutation);
            }
            AboveTheMemeMod.LOGGER.info("LOOM_HOST_INVALID_PASS sheets=3 installed=3 duplicate=denied");
        });
    }

    @GameTest(template="arena",batch="knife_loom",timeoutTicks=140)
    public static void minedPlanksReturnOneSeparateTemplate(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            s.level().setBlockAndUpdate(s.target().below(),Blocks.STONE.defaultBlockState());
            try {
                var planks = attach(s,Items.OAK_PLANKS,paper(s));
                p.setItemInHand(MAIN_HAND,planks);
                var area = new AABB(s.target()).inflate(1);
                h.assertTrue(p.gameMode.useItemOn(p,s.level(),planks,MAIN_HAND,top(s.target().below())).consumesAction()
                                && planks.isEmpty() && s.level().getBlockState(s.target()).is(Blocks.OAK_PLANKS)
                                && s.level().getEntitiesOfClass(ItemEntity.class,area,e -> !e.isRemoved()).isEmpty(),
                        "Placement lost or immediately refunded the pattern");
                p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                h.assertTrue(p.gameMode.destroyBlock(s.target()) && s.level().isEmptyBlock(s.target()),"Planks did not break");
                var drops = s.level().getEntitiesOfClass(ItemEntity.class,area,e -> !e.isRemoved());
                var loot = drops.stream().map(e -> saved(e.getItem())).toList();
                drops.forEach(ItemEntity::discard);
                h.assertTrue(loot.size()==2 && p.getInventory().isEmpty() && s.owner().getInventory().isEmpty()
                                && loot.stream().anyMatch(item -> item.is(Items.OAK_PLANKS) && item.getCount()==1
                                && !ConceptItemGrafting.hasAnyGraft(item)),"Unexpected host loot " + loot);
                var back = loot.stream().filter(item -> item.getItem() instanceof JsonTraitPaperItem).findFirst().orElseThrow();
                checkPaper(s,back);
                var menu = open(s);
                quick(s,menu,attach(s,Items.BOOK,back));
                weave(s,menu,BannerPatterns.CREEPER,new ItemStack(Items.WHITE_BANNER),DyeColor.LIME);
                close(s,menu);
                AboveTheMemeMod.LOGGER.info("LOOM_HOST_BLOCK_PASS drops=planks+sheet reinstalled=book");
            } finally {
                clearBlockMask(s.level(),s.target());
                s.level().removeBlock(s.target(),false);
                s.level().removeBlock(s.target().below(),false);
            }
        });
    }
}
