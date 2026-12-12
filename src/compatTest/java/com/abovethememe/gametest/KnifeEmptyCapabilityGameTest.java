package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;

/** Fresh local stacks only. Never bind a ring, look up a player's storage or open a menu. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeEmptyCapabilityGameTest {
    private static final String RING = "avaritia:neutron_ring";
    private static final String CAPS = "source_item_caps";
    private static final int SLOTS = 81;

    private static boolean available(GameTestHelper h, String scenario) {
        if (ModList.get().isLoaded("avaritia")) return true;
        AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario={} missing=avaritia",scenario);
        h.succeed();
        return false;
    }

    private static ItemStack fresh() {
        var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(RING));
        if (item==null || item==Items.AIR) throw new AssertionError("No neutron ring in installed Avaritia");
        return new ItemStack(item);
    }

    private static IItemHandler storage(GameTestHelper h, ItemStack ring) {
        var handler = ring.getCapability(ForgeCapabilities.ITEM_HANDLER).resolve()
                .orElseThrow(() -> new AssertionError("Missing local Forge item handler"));
        h.assertTrue(handler.getSlots()==SLOTS,"Unexpected local storage size " + handler.getSlots());
        return handler;
    }

    private static CompoundTag capabilities(ItemStack stack) {
        return stack.serializeNBT().getCompound("ForgeCaps");
    }

    private static void verify(GameTestHelper h, ItemStack stack, ItemStack finalSlot) {
        var slots = storage(h,stack);
        for (int index=0; index<SLOTS; ++index) {
            var expected = index==SLOTS-1 ? finalSlot : ItemStack.EMPTY;
            h.assertTrue(ItemStack.matches(slots.getStackInSlot(index),expected),
                    "Changed local contents at slot " + index + " got " + slots.getStackInSlot(index));
        }
    }

    private static void verifyPaper(GameTestHelper h, ItemStack paper, CompoundTag original) {
        var tag = paper.getOrCreateTag();
        var recorded = tag.getCompound(CAPS);
        h.assertTrue(paper.getCount()==1 && paper.getItem() instanceof JsonTraitPaperItem
                        && RING.equals(tag.getString(TAG_SOURCE_ITEM_ID)) && original.equals(recorded),
                "Lost empty capability descriptor " + original + " got " + recorded);
        var serialized = fresh().serializeNBT();
        serialized.put("ForgeCaps",recorded.copy());
        if (tag.contains(TAG_SOURCE_ITEM_NBT)) serialized.put("tag",tag.getCompound(TAG_SOURCE_ITEM_NBT).copy());
        var restored = ItemStack.of(serialized);
        verify(h,restored,ItemStack.EMPTY);
        h.assertTrue(capabilities(restored).equals(original),"Original capability could not deserialize the paper");
    }

    private static void reject(GameTestHelper h, ItemStack ring) {
        var before = ring.serializeNBT().copy();
        for (int i=0; i<2; ++i) {
            var result = ItemMechanicInspector.severItemTrait(ring,KIND_ITEM_SPECIAL,0,"item_power:"+RING);
            h.assertTrue(result.isEmpty(),"Unexpected paper for " + before + " -> " + result.getTag());
            h.assertTrue(!ItemMechanicInspector.isSpecialSevered(ring),"Marked a refused source as severed " + before);
            h.assertTrue(before.equals(ring.serializeNBT()),"Refusal changed " + before + " -> " + ring.serializeNBT());
        }
    }

    private static ItemStack roundTrip(ItemStack stack) {
        return ItemStack.of(stack.serializeNBT());
    }

    @GameTest(template="arena",batch="knife_caps",timeoutTicks=120)
    public static void emptyNeutronRingPreservesAllSlotsThroughARealCutAndBook(GameTestHelper h) {
        if (!available(h,"ring_empty")) return;
        arena(h,s -> {
            var source = fresh();
            verify(h,source,ItemStack.EMPTY);
            var original = capabilities(source).copy();
            h.assertTrue(!original.isEmpty(),"No serialized default inventory to test");
            var sheet = s.cut(source);
            verifyPaper(h,sheet,original);
            var book = new ItemStack(Items.BOOK);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(book,sheet),"Empty ring rejected by book");
            sheet.shrink(1);
            book = roundTrip(book);
            var returned = roundTrip(ConceptItemGrafting.ungraftAt(book,0,"RingQA"));
            verifyPaper(h,returned,original);
            h.assertTrue(ConceptItemGrafting.ungraftAt(book,0,"RingQA").isEmpty()
                            && !ConceptItemGrafting.hasAnyGraft(book) && book.is(Items.BOOK) && book.getCount()==1,
                    "Duplicate paper or lost host");
            h.assertTrue(source.getCount()==1 && ItemMechanicInspector.isSpecialSevered(source)
                            && original.equals(capabilities(source)),"Cut changed the ring's empty storage");
            verify(h,roundTrip(source),ItemStack.EMPTY);
            AboveTheMemeMod.LOGGER.info("CAP_EMPTY_PASS source={} slots=81 contents=0 book=roundtrip paper=1 caps={}",
                    RING,original);
        });
    }

    @GameTest(template="arena",batch="knife_caps",timeoutTicks=120)
    public static void oneItemInSlotEightyPreventsCutAndCannotBeCopiedViaAPaper(GameTestHelper h) {
        if (!available(h,"ring_nonempty")) return;
        arena(h,s -> {
            var source = fresh();
            source.getOrCreateTag().putInt("sample",7);
            var apple = new ItemStack(Items.APPLE);
            apple.getOrCreateTag().putString("origin","isolated-test");
            var inv = storage(h,source);
            // The ring denies ordinary insertion. Seed its own in-memory handler exactly as
            // a saved local inventory, then deserialize before exercising the cut path.
            h.assertTrue(inv instanceof IItemHandlerModifiable,"Expected a local modifiable test handler");
            ((IItemHandlerModifiable)inv).setStackInSlot(SLOTS-1,apple.copy());
            source = roundTrip(source);
            verify(h,source,apple);
            reject(h,source);
            verify(h,source,apple);
            verify(h,roundTrip(source),apple);
            var forged = s.cut(fresh());
            forged.getOrCreateTag().put(CAPS,capabilities(source).copy());
            var book = new ItemStack(Items.BOOK);
            h.assertTrue(!ConceptItemGrafting.graftTraitOntoItem(book,forged) && !ConceptItemGrafting.hasAnyGraft(book)
                            && s.owner().getInventory().isEmpty() && s.miner().getInventory().isEmpty(),
                    "Nonempty handler could be transferred by editing the paper");
            verify(h,source,apple);
            AboveTheMemeMod.LOGGER.info("CAP_OCCUPIED_PASS source={} slot=80 apple=1 cuts=0 graft=blocked",RING);
        });
    }

    @GameTest(template="arena",batch="knife_caps",timeoutTicks=120)
    public static void emptyStorageDoesNotPermitIdentityFieldsOnRingOrCapability(GameTestHelper h) {
        if (!available(h,"ring_identity")) return;
        arena(h,s -> {
            var sample = s.cut(fresh());
            for (String key : List.of("Owner","player","UUID")) {
                var value = new CompoundTag();
                value.putUUID(key,new UUID(23,45));
                var source = fresh();
                source.getOrCreateTag().put("binding",value.copy());
                reject(h,source);
                verify(h,source,ItemStack.EMPTY);
                var paper = roundTrip(sample);
                paper.getOrCreateTag().getCompound(CAPS).put("binding",value.copy());
                var stick = new ItemStack(Items.STICK);
                h.assertTrue(!ConceptItemGrafting.graftTraitOntoItem(stick,paper) && !ConceptItemGrafting.hasAnyGraft(stick),
                        "Empty storage bypassed " + key + " in capability data");
            }
            AboveTheMemeMod.LOGGER.info("CAP_IDENTITY_PASS source={} owner=blocked player=blocked uuid=blocked",RING);
        });
    }
}
