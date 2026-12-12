package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;
import java.util.function.Consumer;

import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** The host itself is always the real hand stack. Exercise the actual game-mode
 * callbacks, including drops, rather than invoking the proxy helpers as a shortcut. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeItemToolGameTest {
    private static Item item(String id) {
        Item found = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        if (found == null || found == Items.AIR) throw new AssertionError("Missing " + id);
        return found;
    }

    private static void transfer(GameTestHelper h, ItemStack source, ItemStack host) {
        String key = "item_power:" + ForgeRegistries.ITEMS.getKey(source.getItem());
        var row = ItemMechanicInspector.collectItemEntries(source).stream()
                .filter(e -> e.keyId().equals(key) && !e.severed()).findFirst().orElseThrow();
        ItemStack paper = ItemMechanicInspector.severItemTrait(source,row.kind(),row.traitBit(),key);
        h.assertTrue(!paper.isEmpty() && ItemMechanicInspector.isSpecialSevered(source)
                && ConceptItemGrafting.graftTraitOntoItem(host,ItemStack.of(paper.save(new CompoundTag()))),
                "Could not transfer " + key);
    }

    private static CompoundTag recover(GameTestHelper h, ItemStack host, Item expected) {
        var back = ConceptItemGrafting.ungraftAt(host,0,"MinerQA");
        var tag = back.getOrCreateTag();
        h.assertTrue(!back.isEmpty() && tag.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID)
                .equals(ForgeRegistries.ITEMS.getKey(expected).toString()),"Missing or wrong recovered tool");
        return tag.getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT);
    }

    private record Site(GameTestHelper h, ServerPlayer miner, BlockPos target) {
        void dig(ItemStack hand, Block block, Item drop) {
            var level = h.getLevel();
            miner.setItemInHand(MAIN_HAND,hand);
            level.setBlockAndUpdate(target,block.defaultBlockState());
            miner.gameMode.destroyBlock(target);
            h.assertTrue(level.isEmptyBlock(target) && miner.getMainHandItem()==hand,
                    "Wrong slot or block after " + block);
            var entities = level.getEntitiesOfClass(ItemEntity.class,new AABB(target).inflate(.75), e -> !e.isRemoved());
            var drops = entities.stream().map(ItemEntity::getItem).toList();
            entities.forEach(ItemEntity::discard);
            h.assertTrue(drops.size()==1 && drops.get(0).is(drop) && drops.get(0).getCount()==1,
                    "Expected just " + drop + ", got " + drops);
        }
    }

    private static void run(GameTestHelper h, Consumer<Site> test) {
        CarrierArena.whenTracking(h,() -> {
            var level = h.getLevel();
            var player = FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"ItemToolQA"));
            player.setGameMode(GameType.SURVIVAL);
            player.getInventory().selected = 6;
            var at = h.absolutePos(new BlockPos(4,4,4));
            player.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
            player.setOnGround(true);
            var target = at.south(2);
            try {
                test.accept(new Site(h,player,target));
            } finally {
                level.removeBlock(target,false);
                player.getInventory().clearContent();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="knife_item_tools", timeoutTicks=100)
    public static void offhandToolStripsLogsWithoutReplacingEitherHand(GameTestHelper h) {
        run(h,site -> {
            var user = site.miner;
            var level = h.getLevel();
            var hand = net.minecraft.world.InteractionHand.OFF_HAND;
            var main = new ItemStack(Items.APPLE);
            var book = new ItemStack(Items.BOOK);
            var source = new ItemStack(Items.IRON_AXE);
            source.setDamageValue(6);
            transfer(h,source,book);
            user.setItemInHand(MAIN_HAND,main);
            user.setItemInHand(hand,book);
            var pos = site.target;
            var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
                    net.minecraft.core.Direction.UP,pos,false);
            for (int i=0; i<2; i++) {
                level.setBlockAndUpdate(pos,Blocks.OAK_LOG.defaultBlockState());
                var use = new net.minecraft.world.item.context.UseOnContext(user,hand,hit);
                h.assertTrue(book.canPerformAction(ToolActions.AXE_STRIP)
                        && book.useOn(use).consumesAction() && level.getBlockState(pos).is(Blocks.STRIPPED_OAK_LOG)
                        && !user.getCooldowns().isOnCooldown(Items.IRON_AXE)
                        && user.getMainHandItem()==main && user.getOffhandItem()==book,
                        "Grafted axe failed on offhand action " + i);
            }
            h.assertTrue(recover(h,book,Items.IRON_AXE).getInt("Damage")==8
                    && !book.canPerformAction(ToolActions.AXE_STRIP),"Axe earned wear twice or retained strip after recovery");
            AboveTheMemeMod.LOGGER.info("ITEM_TOOL_STRIP_PASS offhand=book main=apple logs=2 wear=6->8 cooldown=none");
        });
    }

    @GameTest(template="arena", batch="knife_item_tools", timeoutTicks=100)
    public static void appleSelectsOneToolAndOnlyTheChosenPaperPays(GameTestHelper h) {
        run(h,site -> {
            var apple = new ItemStack(Items.APPLE);
            var gold = new ItemStack(Items.GOLDEN_PICKAXE);
            var diamond = new ItemStack(Items.DIAMOND_PICKAXE);
            var shears = new ItemStack(Items.SHEARS);
            var obsidian = Blocks.OBSIDIAN.defaultBlockState();
            var stone = Blocks.STONE.defaultBlockState();
            float highTier = diamond.getDestroySpeed(obsidian);
            float fast = gold.getDestroySpeed(stone);
            h.assertTrue(fast>highTier && gold.canPerformAction(ToolActions.PICKAXE_DIG)
                    && shears.canPerformAction(ToolActions.SHEARS_DIG),"Bad native tool controls");
            gold.setDamageValue(3);
            diamond.setDamageValue(9);
            shears.setDamageValue(shears.getMaxDamage()-1);
            transfer(h,gold,apple);
            transfer(h,diamond,apple);
            transfer(h,shears,apple);
            h.assertTrue(!gold.canPerformAction(ToolActions.PICKAXE_DIG)
                    && !shears.canPerformAction(ToolActions.SHEARS_DIG)
                    && diamond.getDestroySpeed(obsidian)==1 && !diamond.isCorrectToolForDrops(obsidian),
                    "A severed source kept its tool hooks");
            apple = ItemStack.of(apple.save(new CompoundTag()));
            h.assertTrue(apple.canPerformAction(ToolActions.PICKAXE_DIG) && apple.canPerformAction(ToolActions.SHEARS_DIG)
                    && !apple.canPerformAction(ToolActions.AXE_STRIP) && apple.isEdible()
                    && apple.getDestroySpeed(stone)==fast && apple.getDestroySpeed(obsidian)==highTier
                    && apple.isCorrectToolForDrops(obsidian),"Mixed tiers, missing actions or host lost edibility");
            site.dig(apple,Blocks.STONE,Items.COBBLESTONE);
            site.dig(apple,Blocks.OBSIDIAN,Items.OBSIDIAN);
            site.dig(apple,Blocks.DIRT,Items.DIRT);
            site.dig(apple,Blocks.OAK_LEAVES,Items.OAK_LEAVES);
            h.assertTrue(!apple.canPerformAction(ToolActions.SHEARS_DIG)
                    && ConceptItemGrafting.getGraftedTraitsTag(apple).size()==2,"Expired shears still active");
            h.assertTrue(recover(h,apple,Items.GOLDEN_PICKAXE).getInt("Damage")==4
                    && recover(h,apple,Items.DIAMOND_PICKAXE).getInt("Damage")==10
                    && ConceptItemGrafting.ungraftAt(apple,0,"MinerQA").isEmpty()
                    && !apple.canPerformAction(ToolActions.PICKAXE_DIG) && apple.isEdible() && apple.getCount()==1,
                    "Wear charged to wrong tool, last use refunded or host destroyed");
            AboveTheMemeMod.LOGGER.info("ITEM_TOOL_PAIR_PASS apple stone={} obsidian={} gold=3->4 diamond=9->10 shears=spent",fast,highTier);
        });
    }

    @GameTest(template="arena", batch="knife_item_tools", timeoutTicks=100)
    public static void sculkVetoMovesFromSwordToStickAndBackToPaper(GameTestHelper h) {
        run(h,site -> {
            var sword = new ItemStack(item("sculkhorde:sculk_sweeper_sword"));
            var stick = new ItemStack(Items.STICK);
            var pos = site.target;
            var miner = site.miner;
            h.getLevel().setBlockAndUpdate(pos,Blocks.DIRT.defaultBlockState());
            miner.setItemInHand(MAIN_HAND,sword);
            h.assertTrue(sword.onBlockStartBreak(pos,miner),"Native start veto absent");
            transfer(h,sword,stick);
            h.assertTrue(!sword.onBlockStartBreak(pos,miner),"Severed veto still active");
            miner.setItemInHand(MAIN_HAND,stick);
            h.assertTrue(stick.onBlockStartBreak(pos,miner) && !miner.gameMode.destroyBlock(pos)
                    && h.getLevel().getBlockState(pos).is(Blocks.DIRT) && miner.getMainHandItem()==stick,
                    "Actual block break ignored borrowed veto");
            h.assertTrue(recover(h,stick,sword.getItem()).getInt("Damage")==0
                    && !stick.onBlockStartBreak(pos,miner),"Veto incurred wear or remained after removal");
            site.dig(stick,Blocks.DIRT,Items.DIRT);
            AboveTheMemeMod.LOGGER.info("ITEM_TOOL_VETO_PASS native=true severed=false stick=true removed=false");
        });
    }

    @GameTest(template="arena", batch="knife_item_tools", timeoutTicks=100)
    public static void blazeSmeltRetainsModeAndLeavesNativePickaxeIntact(GameTestHelper h) {
        run(h,site -> {
            var axe = new ItemStack(item("avaritia:blaze_axe"));
            axe.getOrCreateTagElement("mode").putBoolean("smelt",true);
            var host = new ItemStack(Items.IRON_PICKAXE);
            host.setDamageValue(13);
            transfer(h,axe,host);
            site.dig(axe,Blocks.OAK_LOG,Items.OAK_LOG);
            site.dig(host,Blocks.OAK_LOG,item("avaritia:refined_coal"));
            h.assertTrue(host.getDamageValue()==13,"Both physical and proxy tools paid for one log");
            site.dig(host,Blocks.STONE,Items.COBBLESTONE);
            h.assertTrue(host.getDamageValue()==14 && recover(h,host,axe.getItem()).getCompound("mode").getBoolean("smelt"),
                    "Did not retain native pickaxe wear and axe mode separately");
            site.dig(host,Blocks.OAK_LOG,Items.OAK_LOG);
            AboveTheMemeMod.LOGGER.info("ITEM_TOOL_SMELT_PASS axe=severed log=refined_coal host=13->13->14 mode=retained");
        });
    }

    @GameTest(template="arena", batch="knife_item_tools", timeoutTicks=100)
    public static void consciousPickaxeCanReadBorrowedSlotInsteadOfTheHost(GameTestHelper h) {
        run(h,site -> {
            var source = new ItemStack(item("phayriosisreborn:conscious_pickaxe"));
            var fracture = ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.tryParse("phayriosisreborn:fractured"));
            var host = new ItemStack(Items.BOOK);
            var miner = site.miner;
            h.assertTrue(fracture!=null && miner.addEffect(new MobEffectInstance(fracture,100)),"Missing fracture");
            transfer(h,source,host);
            site.dig(host,Blocks.STONE,Items.COBBLESTONE);
            h.assertTrue(!miner.hasEffect(fracture) && recover(h,host,source.getItem()).getInt("Damage")==1
                    && miner.getInventory().getItem(6)==host && host.getCount()==1,
                    "Native inventory check did not see the borrowed tool or changed the real hand");
            AboveTheMemeMod.LOGGER.info("ITEM_TOOL_HAND_PASS book=retained slot=6 wear=1 fractured=cleared");
        });
    }
}
