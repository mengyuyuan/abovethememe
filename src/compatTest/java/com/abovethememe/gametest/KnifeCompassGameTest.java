package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Both mods return PASS for a real reset. Compare the original item's state, including
 * its own handling of search history, without opening a client screen or starting a search. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeCompassGameTest {
    private static final String NATURE = "naturescompass";
    private static final String EXPLORER = "explorerscompass";

    private static ItemStack saved(ItemStack item) {
        return ItemStack.of(item.save(new CompoundTag()));
    }

    private static ItemStack found(Site s, String mod) {
        var compass = tool(mod+":"+mod,0);
        var item = compass.getItem();
        var history = List.of(new BlockPos(183,72,-911),new BlockPos(-484,64,733));
        // Use the exact completion routine from each installed mod to seed the control.
        try {
            if (NATURE.equals(mod)) {
                item.getClass().getMethod("succeed",ItemStack.class,Player.class,ResourceLocation.class,
                        int.class,int.class,List.class,int.class,boolean.class)
                        .invoke(item,compass,s.miner(),ResourceLocation.tryParse("minecraft:desert"),-484,733,history,47,true);
            } else {
                item.getClass().getMethod("succeed",ItemStack.class,ResourceLocation.class,boolean.class,
                        int.class,int.class,List.class,int.class,boolean.class)
                        .invoke(item,compass,ResourceLocation.tryParse("minecraft:desert_pyramid"),false,-484,733,history,47,true);
            }
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Cannot initialize original search result for " + mod,error);
        }
        var state = compass.getOrCreateTag();
        s.h().assertTrue(active(compass) && state.getInt("FoundX")==-484 && state.getInt("FoundZ")==733
                && state.contains("PrevPos"),"Bad initial compass state " + state);
        return saved(compass);
    }

    private static boolean active(ItemStack compass) {
        var item = compass.getItem();
        try {
            return (boolean)item.getClass().getMethod("isActive",ItemStack.class).invoke(item,compass);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Cannot read original compass state",error);
        }
    }

    private static void crouchUse(Site s, ItemStack stack) {
        var player = s.miner();
        player.setItemInHand(MAIN_HAND,stack);
        player.setShiftKeyDown(true);
        player.setPose(Pose.CROUCHING);
        try {
            s.h().assertTrue(player.isCrouching(),"Control did not crouch");
            var result = stack.use(s.level(),player,MAIN_HAND);
            s.h().assertTrue(result.getResult()==InteractionResult.PASS && result.getObject()==stack
                            && player.getMainHandItem()==stack && player.containerMenu==player.inventoryMenu,
                    "Reset replaced the held item or opened a menu " + result.getResult());
        } finally {
            player.setPose(Pose.STANDING);
            player.setShiftKeyDown(false);
        }
    }

    private static void paper(Site s, ItemStack sheet, String id, CompoundTag expected, String phase) {
        var root = sheet.getOrCreateTag();
        var actual = root.getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT);
        s.h().assertTrue(sheet.getItem() instanceof JsonTraitPaperItem && sheet.getCount()==1
                        && id.equals(root.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID)) && actual.equals(expected),
                phase + " expected " + expected + " got " + actual);
    }

    private static void test(GameTestHelper h, String mod) {
        if (!ModList.get().isLoaded(mod)) {
            AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario=compass_reset missing={}",mod);
            h.succeed();
            return;
        }
        arena(h,s -> {
            String id = mod+":"+mod;
            var donor = found(s,mod);
            var original = donor.getOrCreateTag().copy();
            var control = donor.copy();
            crouchUse(s,control);
            var expected = control.getOrCreateTag().copy();
            h.assertTrue(!active(control) && expected.getInt("State")!=original.getInt("State")
                    && expected.contains("PrevPos")==NATURE.equals(mod),"Unexpected native reset " + expected);

            var sheet = s.cut(donor);
            paper(s,sheet,id,original,"first cut");
            var disabled = donor.getOrCreateTag().copy();
            crouchUse(s,donor);
            h.assertTrue(ItemMechanicInspector.isSpecialSevered(donor) && disabled.equals(donor.getTag()),
                    "Severed donor still reset a query");
            var maker = s.owner();
            var book = new ItemStack(Items.BOOK);
            book.getOrCreateTag().putString("owner_tag","keep");
            maker.getInventory().setItem(11,book);
            maker.inventoryMenu.setCarried(sheet);
            maker.inventoryMenu.clicked(11,1,ClickType.PICKUP,maker);
            h.assertTrue(sheet.isEmpty() && maker.inventoryMenu.getCarried().isEmpty(),"Book rejected compass");
            var host = saved(maker.getInventory().removeItemNoUpdate(11));
            crouchUse(s,host);
            h.assertTrue(host.is(Items.BOOK) && host.getCount()==1 && "keep".equals(host.getOrCreateTag().getString("owner_tag"))
                            && !host.getOrCreateTag().contains("State") && !host.getOrCreateTag().contains("PrevPos"),
                    "Compass fields leaked onto host");
            var recovered = saved(ConceptItemGrafting.ungraftAt(host,0,"CompassQA"));
            paper(s,recovered,id,expected,"after crouch-use");
            h.assertTrue(ConceptItemGrafting.ungraftAt(host,0,"CompassQA").isEmpty()
                            && disabled.equals(donor.getTag()) && !ConceptItemGrafting.hasAnyGraft(host),
                    "Lost donor isolation or duplicated compass");
            s.learn(recovered);
            var fromPlayer = s.unlearn(id);
            paper(s,fromPlayer,id,expected,"from player");
            s.paste(fromPlayer);
            paper(s,s.take(id),id,expected,"from block");
            AboveTheMemeMod.LOGGER.info("PACK_COMPASS_PASS id={} state={}->{} history={} pass=true donor=disabled book=self=floor",
                    id,original.getInt("State"),expected.getInt("State"),expected.contains("PrevPos"));
        });
    }

    @GameTest(template="arena",batch="knife_pack_compasses",timeoutTicks=120)
    public static void natureCompassClearsActiveStateButPreservesSearchHistory(GameTestHelper h) {
        test(h,NATURE);
    }

    @GameTest(template="arena",batch="knife_pack_compasses",timeoutTicks=120)
    public static void explorerCompassClearsTheSearchAndItsHistory(GameTestHelper h) {
        test(h,EXPLORER);
    }
}
