package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Alex's Mobs stores a mined stack inside the pickaxe when the player's inventory is full.
 * HarvestCheck suppresses vanilla drops and inventoryTick returns the stack on a later tick.
 * Both phases must see the same virtual tool, with neither a loose duplicate nor a lost item. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeGhostlyToolGameTest {
    private static final String GHOST = "alexsmobs:ghostly_pickaxe";
    private static final int SLOT = 14;

    private enum Target { ORIGINAL, STICK, PLAYER, FLOOR }

    private static ItemStack equip(Site site, Target target, int damage) {
        var player = site.miner();
        player.getInventory().selected = 5;
        var source = tool(GHOST,damage);
        var hand = target == Target.ORIGINAL ? source : new ItemStack(Items.STICK);
        switch (target) {
            case STICK -> site.h().assertTrue(ConceptItemGrafting.graftTraitOntoItem(hand,site.cut(source)),
                    "Ghostly pickaxe could not be attached to a stick");
            case PLAYER -> site.learn(site.cut(source));
            case FLOOR -> site.paste(site.cut(source));
            default -> {}
        }
        pack(site.h(),player,hand);
        return hand;
    }

    private static void pack(GameTestHelper helper, ServerPlayer player, ItemStack hand) {
        var inventory = player.getInventory();
        for (int i=0;i<inventory.items.size();i++) {
            if (i != inventory.selected) inventory.setItem(i,new ItemStack(Items.DIRT,64));
        }
        player.setItemInHand(MAIN_HAND,hand);
        player.tickCount = 60;
        helper.assertTrue(inventory.getFreeSlot()==-1 && player.getMainHandItem()==hand,"Incomplete control inventory");
    }

    private static void inventoryTick(Site site) {
        site.tick();
        site.miner().getInventory().tick();
    }

    private static void checkDelivery(Site site, Target target, ItemStack hand, int expected) {
        var inventory = site.miner().getInventory();
        var loose = site.level().getEntitiesOfClass(ItemEntity.class,new AABB(site.floor()).inflate(3),e -> !e.isRemoved());
        var slot = inventory.getItem(SLOT);
        var count = inventory.items.stream().filter(stack -> stack.is(Items.COBBLESTONE)).mapToInt(ItemStack::getCount).sum();
        site.h().assertTrue(loose.isEmpty() && site.miner().getMainHandItem()==hand && count==expected
                        && (expected==0 ? slot.isEmpty() : slot.is(Items.COBBLESTONE) && slot.getCount()==1),
                target + " tick=" + site.miner().tickCount + " expected " + expected + " cobblestone, got "
                        + count + " in inventory and " + loose + " on the ground");
    }

    private static void storeAndReturn(GameTestHelper helper, Target target) {
        arena(helper,site -> {
            var hand = equip(site,target,17);
            site.mine(Blocks.STONE,Items.AIR);
            if (target == Target.ORIGINAL) {
                var stored = hand.getOrCreateTag().getList("Items",Tag.TAG_COMPOUND);
                helper.assertTrue(stored.size()==1 && ItemStack.of(stored.getCompound(0)).is(Items.COBBLESTONE)
                                && hand.getDamageValue()==18,"Native tool failed to intercept stone loot " + hand.getTag());
            }
            var slot = site.miner().getInventory().removeItemNoUpdate(SLOT);
            helper.assertTrue(slot.is(Items.DIRT) && slot.getCount()==64,"Mining overwrote a filled slot");
            checkDelivery(site,target,hand,0);
            for (int elapsed=1;elapsed<=6;elapsed++) {
                inventoryTick(site);
                checkDelivery(site,target,hand,elapsed<3 ? 0 : 1);
            }
            if (target!=Target.ORIGINAL) {
                var paper = switch (target) {
                    case STICK -> ConceptItemGrafting.ungraftAt(hand,0,"GhostlyQA");
                    case PLAYER -> site.unlearn(GHOST);
                    case FLOOR -> site.take(GHOST);
                    default -> throw new AssertionError(target);
                };
                var state = site.wear(paper,GHOST,17,18);
                helper.assertTrue(!state.contains("Items") && hand.is(Items.STICK),
                        "Returned an inventory or replaced the original hand " + target + " " + state);
                for (int i=0;i<3;i++) inventoryTick(site);
                checkDelivery(site,target,hand,1);
            }
            AboveTheMemeMod.LOGGER.info("GHOSTLY_PICK_PASS host={} emptySlots=0 loose=0 deliveryTick=3 count=1 damage=18",target);
        });
    }

    @GameTest(template="arena",batch="knife_ghostly",timeoutTicks=100)
    public static void nativeGhostlyToolStoresDropsUntilTheThirdTick(GameTestHelper helper) {
        storeAndReturn(helper,Target.ORIGINAL);
    }

    @GameTest(template="arena",batch="knife_ghostly",timeoutTicks=100)
    public static void stickRetainsGhostlyStorageAndReturnsItsContentsOnce(GameTestHelper helper) {
        storeAndReturn(helper,Target.STICK);
    }

    @GameTest(template="arena",batch="knife_ghostly",timeoutTicks=100)
    public static void learnedGhostlyToolReturnsItsContentsOnce(GameTestHelper helper) {
        storeAndReturn(helper,Target.PLAYER);
    }

    @GameTest(template="arena",batch="knife_ghostly",timeoutTicks=100)
    public static void floorGhostlyToolReturnsItsContentsOnce(GameTestHelper helper) {
        storeAndReturn(helper,Target.FLOOR);
    }

    @GameTest(template="arena",batch="knife_ghostly",timeoutTicks=100)
    public static void takingBackTheFloorBeforeDeliveryDoesNotTransferEitherMinersLoot(GameTestHelper helper) {
        arena(helper,first -> {
            var hand = equip(first,Target.FLOOR,41);
            var second = new Site(helper,first.level(),first.floor(),first.target(),first.miner(),first.owner());
            second.stand(first.floor());
            pack(helper,second.miner(),new ItemStack(Items.STICK));
            first.mine(Blocks.STONE,Items.AIR);
            second.mine(Blocks.IRON_ORE,Items.AIR);

            // Return the source before either player's next inventory tick.
            var recipient = second.miner().getInventory();
            recipient.clearContent();
            var returned = first.take(GHOST);
            var state = first.wear(returned,GHOST,41,43);
            helper.assertTrue(!state.contains("Items") && recipient.isEmpty(),"Paper captured a miner's inventory");
            for (int i=0;i<6;i++) inventoryTick(second);
            helper.assertTrue(recipient.countItem(Items.RAW_IRON)==1 && recipient.countItem(Items.COBBLESTONE)==0,
                    "Second miner took the first miner's drop or lost the iron");
            first.miner().getInventory().removeItemNoUpdate(SLOT);
            for (int i=0;i<6;i++) inventoryTick(first);
            checkDelivery(first,Target.FLOOR,hand,1);
            helper.assertTrue(first.miner().getInventory().countItem(Items.RAW_IRON)==0,
                    "First miner received somebody else's iron");
            AboveTheMemeMod.LOGGER.info("GHOSTLY_OWNERS_PASS removedBeforeDelivery=true cobblestone=1 rawIron=1 paperDamage=43");
        });
    }

    @GameTest(template="arena",batch="knife_ghostly",timeoutTicks=100)
    public static void lastUseReleasesExactlyOneDropAtThePlayer(GameTestHelper helper) {
        arena(helper,site -> {
            int damage = tool(GHOST,0).getMaxDamage()-1;
            for (var target : Target.values()) {
                var hand = equip(site,target,damage);
                site.mine(Blocks.STONE,Items.AIR);
                var drops = site.level().getEntitiesOfClass(ItemEntity.class,new AABB(site.floor().above()).inflate(.7),
                        e -> !e.isRemoved());
                helper.assertTrue(drops.size()==1 && drops.get(0).getItem().is(Items.COBBLESTONE)
                                && drops.get(0).getItem().getCount()==1,
                        "Last use should empty the original's storage exactly once at the player's feet " + target + " " + drops);
                drops.forEach(ItemEntity::discard);
                if (target==Target.ORIGINAL) helper.assertTrue(hand.isEmpty(),"Original tool failed to break");
                else helper.assertTrue(hand.is(Items.STICK) && site.miner().getMainHandItem()==hand
                                && site.miner().getDigSpeed(Blocks.STONE.defaultBlockState(),site.target())==1.0f,
                        "Last use removed the real hand or left an active ghostly tool " + target);
                site.miner().getInventory().clearContent();
            }
            AboveTheMemeMod.LOGGER.info("GHOSTLY_LAST_PASS hosts=4 damage={} cobblestone=1 duplicate=0",damage);
        });
    }
}
