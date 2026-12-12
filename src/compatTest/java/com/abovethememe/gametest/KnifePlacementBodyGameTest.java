package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_KEY_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_SELF_BORROWED;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePlacementBodyGameTest {
    private static final String ID = "minecraft:oak_log";
    private static final String KEY = "placement:" + ID;
    private static final String ROW = "skill:" + KEY;
    private static final String OTHER = "minecraft:diamond_block";

    private static void setup(GameTestHelper h, Consumer<Site> scenario) {
        arena(h,s -> {
            s.level().setBlockAndUpdate(s.target().below(),Blocks.STONE.defaultBlockState());
            try {
                scenario.accept(s);
            } finally {
                s.miner().setShiftKeyDown(false);
                s.level().removeBlock(s.target(),false);
                s.level().removeBlock(s.target().below(),false);
            }
        });
    }

    private static ItemStack sheet(Site s, String axis) {
        var original = new ItemStack(Items.OAK_LOG);
        original.getOrCreateTagElement("BlockStateTag").putString("axis",axis);
        return s.cut(original,KEY);
    }

    private static BlockHitResult top(Site s) {
        return new BlockHitResult(Vec3.atBottomCenterOf(s.target()),Direction.UP,s.target().below(),false);
    }

    private static InteractionResult click(Site s, ItemStack stack, boolean sneak) {
        var player = s.miner();
        player.setItemInHand(MAIN_HAND,stack);
        player.setShiftKeyDown(sneak);
        try {
            return player.gameMode.useItemOn(player,s.level(),stack,MAIN_HAND,top(s));
        } finally {
            player.setShiftKeyDown(false);
        }
    }

    // This is the server-side row builder used by both dissection panels. FakePlayer has no GUI.
    private static List<String> rows(Site s, ISeveredCapability cap) {
        var result = new ArrayList<TraitEntry>();
        try {
            var build = ConceptKnifeDispatcher.class.getDeclaredMethod("appendBorrowedTraitEntries",
                    LivingEntity.class,ISeveredCapability.class,List.class);
            build.setAccessible(true);
            build.invoke(null,s.miner(),cap,result);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Cannot read the self-dissection entries",error);
        }
        return result.stream().filter(e -> e.kind()==KIND_SELF_BORROWED && !e.severed())
                .map(TraitEntry::keyId).filter(key -> key.startsWith("skill:placement:")
                        || key.startsWith("skill:item_power:") || key.startsWith("active_skill:item_power_cast|"))
                .sorted().toList();
    }

    private static void state(Site s, boolean learned) {
        var cap = SeveredCapabilityProvider.get(s.miner()).orElseThrow();
        var list = rows(s,cap);
        var stored = s.miner().getPersistentData().getList(PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS,
                Tag.TAG_COMPOUND);
        s.h().assertTrue(list.equals(learned ? List.of(ROW) : List.of()) && cap.getBorrowedSkillKeys().contains(KEY)==learned
                        && stored.size()==(learned ? 1 : 0)
                        && (!learned || ID.equals(stored.getCompound(0).getString("itemId"))),
                "Expected learned=" + learned + " panel=" + list + " stored=" + stored);
    }

    private static void extract(Site s) {
        ConceptKnifeDispatcher.severBorrowedTrait(s.level(),s.owner(),s.miner(),ROW);
    }

    private static void spend(Site s, ItemStack hand, Direction.Axis axis) {
        var result = click(s,hand,true);
        var placed = s.level().getBlockState(s.target());
        s.h().assertTrue(result.consumesAction() && placed.is(Blocks.OAK_LOG)
                        && placed.getValue(BlockStateProperties.AXIS)==axis
                        && s.miner().getMainHandItem()==hand,
                "Learned placement failed or lost the stored axis " + axis + " " + result + " " + placed);
        s.level().removeBlock(s.target(),false);
        state(s,false);
        s.tick();
        state(s,false);
        extract(s);
        click(s,hand,true);
        s.h().assertTrue(s.owner().getInventory().isEmpty() && s.level().isEmptyBlock(s.target()),
                "Spent entry was recoverable or activated twice");
    }

    @GameTest(template="arena",batch="knife_placement_body",timeoutTicks=140)
    public static void playerCanReturnAnUnusedPlacementThenSpendItExactlyOnce(GameTestHelper h) {
        setup(h,s -> {
            var original = sheet(s,"z");
            var payload = original.getOrCreateTag().getCompound(TAG_SOURCE_ITEM_NBT).copy();
            state(s,false);
            s.learn(original);
            state(s,true);
            var stick = new ItemStack(Items.STICK);
            click(s,stick,false);
            h.assertTrue(s.level().isEmptyBlock(s.target()),"A plain click triggered a learned placement");
            s.level().setBlockAndUpdate(s.target(),Blocks.BEDROCK.defaultBlockState());
            click(s,stick,true);
            h.assertTrue(s.level().getBlockState(s.target()).is(Blocks.BEDROCK),"Replaced an occupied block");
            s.level().removeBlock(s.target(),false);
            state(s,true);
            extract(s);
            extract(s);
            var returned = s.recovered();
            var tag = returned.getOrCreateTag();
            h.assertTrue(KEY.equals(tag.getString(TAG_KEY_ID)) && ID.equals(tag.getString(TAG_SOURCE_ITEM_ID))
                            && payload.equals(tag.getCompound(TAG_SOURCE_ITEM_NBT)),
                    "Taking a learned placement lost its native item data " + tag);
            state(s,false);
            click(s,stick,true);
            h.assertTrue(s.level().isEmptyBlock(s.target()),"Removed skill still placed a log");
            s.learn(returned);
            spend(s,stick,Direction.Axis.Z);
            h.assertTrue(stick.is(Items.STICK) && stick.getCount()==1,"Borrowing consumed the stick");
            AboveTheMemeMod.LOGGER.info("PLACEMENT_BODY_PASS return=1 axis=z plain=0 blocked=retry sneak=1 row=removed");
        });
    }

    private static void refuseLearning(Site s, ItemStack paper) {
        var keep = paper.copy();
        var player = s.miner();
        player.setItemInHand(MAIN_HAND,paper);
        paper.use(s.level(),player,MAIN_HAND);
        s.h().assertTrue(ItemStack.matches(keep,player.getMainHandItem()) && ItemStack.matches(keep,paper),
                "Refused learning consumed or rewrote the paper " + keep.getTag());
        player.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
    }

    @GameTest(template="arena",batch="knife_placement_body",timeoutTicks=140)
    public static void duplicateLearningCannotOverwriteTheFirstBlockOrSpendTheSecondPaper(GameTestHelper h) {
        setup(h,s -> {
            var first = sheet(s,"x");
            var second = sheet(s,"z");
            s.learn(first);
            for (int i=0;i<2;++i) {
                refuseLearning(s,second);
                state(s,true);
            }
            spend(s,ItemStack.EMPTY,Direction.Axis.X);
            s.learn(second);
            spend(s,new ItemStack(Items.BOOK),Direction.Axis.Z);
            AboveTheMemeMod.LOGGER.info("PLACEMENT_DUPLICATE_PASS attempts=2 first=x second=z relearn=true");
        });
    }

    @GameTest(template="arena",batch="knife_placement_body",timeoutTicks=140)
    public static void alteredSourceKeysDoNotProducePapersOrGrantABlockToAPlayerOrAnItem(GameTestHelper h) {
        setup(h,s -> {
            var original = new ItemStack(Items.OAK_LOG);
            var keep = original.copy();
            h.assertTrue(ItemMechanicInspector.severItemTrait(original,KIND_ITEM_SPECIAL,0,"placement:"+OTHER).isEmpty()
                            && ItemStack.matches(original,keep),"A mismatched request severed the original");
            var sample = sheet(s,"z");
            for (String id : List.of(OTHER,"","missing:bad path","minecraft:apple")) {
                var paper = sample.copy();
                var tag = paper.getOrCreateTag();
                if (id.isEmpty()) tag.remove(TAG_SOURCE_ITEM_ID);
                else tag.putString(TAG_SOURCE_ITEM_ID,id);
                if (!id.isEmpty() && !id.equals(OTHER)) tag.putString(TAG_KEY_ID,"placement:"+id);
                var host = new ItemStack(Items.BOOK);
                h.assertTrue(!ConceptItemGrafting.graftTraitOntoItem(host,paper)
                                && !ConceptItemGrafting.hasAnyGraft(host),"Host accepted invalid sheet " + tag);
                refuseLearning(s,paper);
                state(s,false);
                click(s,new ItemStack(Items.STICK),true);
                h.assertTrue(s.level().isEmptyBlock(s.target()),"Invalid paper granted a placement for " + id);
            }
            AboveTheMemeMod.LOGGER.info("PLACEMENT_INVALID_PAPER_PASS mismatch=blocked missing=blocked malformed=blocked nonblock=blocked");
        });
    }

    @GameTest(template="arena",batch="knife_placement_body",timeoutTicks=140)
    public static void changingEitherStoredIdCannotRetargetAnInstalledPlacement(GameTestHelper h) {
        setup(h,s -> {
            var host = new ItemStack(Items.BOOK);
            var sample = sheet(s,"z");
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host,sample),"No valid placement on the book");
            sample.shrink(1);
            for (int mutation=0;mutation<3;++mutation) {
                var book = host.copy();
                var descriptor = ConceptItemGrafting.getGraftedTraitsTag(book).getCompound(0);
                var nested = descriptor.getCompound("paperTag");
                if (mutation==0) descriptor.putString("keyId","placement:"+OTHER);
                if (mutation>=1) nested.putString(TAG_SOURCE_ITEM_ID,OTHER);
                if (mutation==2) nested.putString(TAG_KEY_ID,"placement:"+OTHER);
                var loaded = ItemStack.of(book.serializeNBT());
                click(s,loaded,false);
                loaded.useOn(new UseOnContext(s.miner(),MAIN_HAND,top(s)));
                h.assertTrue(s.level().isEmptyBlock(s.target()) && loaded.is(Items.BOOK) && loaded.getCount()==1,
                        "Mismatched descriptor placed a block mutation=" + mutation);
                var back = ConceptItemGrafting.ungraftAt(loaded,0,"BodyQA");
                h.assertTrue(back.isEmpty() || !ConceptItemGrafting.graftTraitOntoItem(new ItemStack(Items.STICK),back),
                        "Mismatched descriptor produced a usable paper mutation=" + mutation + " " + back.getTag());
            }
            h.assertTrue(click(s,host,false).consumesAction() && s.level().getBlockState(s.target()).is(Blocks.OAK_LOG),
                    "The untouched control book no longer works");
            AboveTheMemeMod.LOGGER.info("PLACEMENT_INVALID_HOST_PASS mismatches=3 via=stack+player recovered=0 control=placed");
        });
    }
}
