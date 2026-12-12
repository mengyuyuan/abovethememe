package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;

/** Compare physical and mounted mod machines with only vanilla Container and saved state. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePackMachinesGameTest {
    private record Fixture(GameTestHelper h, ServerLevel level, ServerPlayer player, BlockPos source,
                           BlockPos host, BlockPos control, Block block, Container barrel) {
        BlockEntity place(BlockPos pos) {
            level.setBlockAndUpdate(pos,block.defaultBlockState());
            var be = level.getBlockEntity(pos);
            h.assertTrue(be instanceof Container,"Expected real Container for " + block);
            return be;
        }

        ItemStack paper() {
            var got = player.getInventory().removeItemNoUpdate(0);
            h.assertTrue(got.getItem() instanceof JsonTraitPaperItem && got.getCount()==1
                    && player.getInventory().isEmpty(),"Missing or duplicate machine paper " + got);
            return ItemStack.of(got.save(new CompoundTag()));
        }

        ItemStack cut(BlockEntity donor) {
            h.assertTrue(severBlockTrait(level,source,BLOCK_UI,"ui_graft",player)
                    && !severBlockTrait(level,source,BLOCK_UI,"ui_graft",player),"Could not cut exactly one " + block);
            h.assertTrue(((Container)donor).isEmpty() && level.getBlockEntity(source)==donor,
                    "Cutting duplicated inventory or removed physical " + block);
            return paper();
        }

        BlockEntity install(ItemStack sheet) {
            h.assertTrue(BlockUiGraftManager.graftUiPaperOntoBlock(level,player,host,sheet),
                    "Could not mount " + block);
            var result = BlockUiGraftManager.getVirtualBlockEntity(level,host);
            h.assertTrue(result instanceof Container && result.getBlockState().is(block)
                            && result.getClass()==level.getBlockEntity(source).getClass(),
                    "Did not restore exact machine type " + block);
            return result;
        }

        BlockEntity recoverAndReinstall() {
            var row = collectBlockEntries(level,host).stream().filter(e -> e.keyId().startsWith("machine:"))
                    .findFirst().orElseThrow();
            h.assertTrue(severBlockTrait(level,host,row.traitBit(),row.keyId(),player),
                    "Failed to recover mounted " + block);
            var replacement = install(paper());
            h.assertTrue(!severBlockTrait(level,host,row.traitBit(),row.keyId(),player)
                    && player.getInventory().isEmpty(),"Obsolete cut request extracted a second machine");
            return replacement;
        }

        void close() {
            h.assertTrue(level.getBlockEntity(host)==barrel && level.getBlockState(host).is(Blocks.BARREL)
                            && ItemStack.matches(barrel.getItem(0),new ItemStack(Items.EMERALD,5)),
                    "Mount modified real host inventory");
            BlockUiGraftManager.clearGraft(level,host);
            clearBlockMask(level,source);
            for (var pos : new BlockPos[]{host,source,control}) {
                if (level.getBlockEntity(pos) instanceof Container inventory) inventory.clearContent();
                level.removeBlock(pos,false);
            }
        }
    }

    private static Fixture setup(GameTestHelper h, String mod, String id) {
        if (!ModList.get().isLoaded(mod)) {
            AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario={} missing={}",id,mod);
            h.succeed();
            return null;
        }
        var block = ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse(mod+":"+id));
        h.assertTrue(block!=null && block!=Blocks.AIR,"Missing block " + id);
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5,4,5));
        var player = FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"MachinePackQA"));
        player.setGameMode(GameType.SURVIVAL);
        player.moveTo(host.getX()+.5,host.getY(),host.getZ()+1.5,0,0);
        level.setBlockAndUpdate(host,Blocks.BARREL.defaultBlockState());
        var barrel = (Container)level.getBlockEntity(host);
        barrel.setItem(0,new ItemStack(Items.EMERALD,5));
        return new Fixture(h,level,player,host.west(2),host,host.east(2),block,barrel);
    }

    @GameTest(template="arena",batch="knife_pack_machines",timeoutTicks=120)
    public static void ironChestMovesAllSlotsThroughStickAndBarrel(GameTestHelper h) {
        var f = setup(h,"ironchest","iron_chest");
        if (f==null) return;
        var donor = f.place(f.source);
        var storage = (Container)donor;
        int slots = storage.getContainerSize();
        h.assertTrue(slots>27,"Expected extended storage");
        var last = new ItemStack(Items.DIAMOND,13);
        last.getOrCreateTag().putString("origin","last-slot");
        storage.setItem(0,new ItemStack(Items.APPLE,4));
        storage.setItem(slots-1,last.copy());
        var paper = f.cut(donor);
        var stick = new ItemStack(Items.STICK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick,paper),"Cannot store iron chest on stick");
        paper.shrink(1);
        stick = ItemStack.of(stick.save(new CompoundTag()));
        var back = ConceptItemGrafting.ungraftAt(stick,0,"ChestQA");
        h.assertTrue(ConceptItemGrafting.ungraftAt(stick,0,"ChestQA").isEmpty(),"Duplicated iron chest");
        var inventory = (Container)f.install(back);
        h.assertTrue(inventory.getContainerSize()==slots && inventory.getItem(0).getCount()==4
                        && ItemStack.matches(inventory.getItem(slots-1),last),
                "Lost expanded inventory or metadata");
        inventory.getItem(slots-1).shrink(3);
        inventory.setChanged();
        var next = (Container)f.recoverAndReinstall();
        h.assertTrue(next.getContainerSize()==slots && ItemStack.matches(next.getItem(slots-1),last.copyWithCount(10))
                && storage.isEmpty(),"Restored spent diamonds after remount");
        f.close();
        AboveTheMemeMod.LOGGER.info("PACK_IRON_CHEST_PASS slots={} stick=barrel last=13->10 stale=off",slots);
        h.succeed();
    }

    private static void fuel(BlockEntity machine) {
        var inventory = (Container)machine;
        inventory.setItem(0,new ItemStack(Items.RAW_IRON));
        inventory.setItem(1,new ItemStack(Items.COAL));
        inventory.setChanged();
    }

    @GameTest(template="arena",batch="knife_pack_machines",timeoutTicks=300)
    public static void ironFurnaceMovesHotStateAndFinishesTheSameRecipeOnABarrel(GameTestHelper h) {
        var f = setup(h,"ironfurnaces","iron_furnace");
        if (f==null) return;
        var donor = f.place(f.source);
        var control = f.place(f.control);
        fuel(donor);
        fuel(control);
        h.runAfterDelay(12,() -> {
            var before = donor.saveWithId();
            int heat = before.getInt("BurnTime");
            int progress = before.getInt("CookTime");
            h.assertTrue(heat>0 && progress>0,"Original did not start cooking " + before);
            var mounted = f.install(f.cut(donor));
            var resumed = mounted.saveWithId();
            h.assertTrue(resumed.getInt("BurnTime")==heat && resumed.getInt("CookTime")==progress
                            && ((Container)mounted).getItem(0).is(Items.RAW_IRON),
                    "Missing original cook state after mounting " + resumed);
            var empty = donor.saveWithId();
            h.assertTrue(empty.getInt("BurnTime")==0 && empty.getInt("CookTime")==0,
                    "Hot donor retained transferred fuel or progress " + empty);
            h.runAfterDelay(210,() -> {
                var expected = ((Container)control).getItem(2);
                var actual = (Container)BlockUiGraftManager.getVirtualBlockEntity(f.level,f.host);
                h.assertTrue(ItemStack.matches(expected,new ItemStack(Items.IRON_INGOT)),
                        "Physical control did not smelt " + control.saveWithId());
                h.assertTrue(actual.getItem(0).isEmpty() && actual.getItem(1).isEmpty()
                                && ItemStack.matches(actual.getItem(2),expected) && ((Container)donor).isEmpty(),
                        "Mounted ticker failed " + mounted.saveWithId());
                var next = (Container)f.recoverAndReinstall();
                h.assertTrue(ItemStack.matches(next.getItem(2),expected),"Lost smelted iron on second mount");
                f.close();
                AboveTheMemeMod.LOGGER.info("PACK_IRON_FURNACE_PASS burn={} progress={} real=mounted output=1 donor=empty",
                        heat,progress);
                h.succeed();
            });
        });
    }
}
