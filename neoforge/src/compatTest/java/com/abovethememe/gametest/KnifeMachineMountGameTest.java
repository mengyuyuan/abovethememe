package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.*;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeMachineMountGameTest {
    private static ServerPlayer player(GameTestHelper h, BlockPos pos) {
        var p = FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"MountQA"));
        p.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+1.5,0,0);
        p.getAbilities().instabuild = false;
        return p;
    }

    @GameTest(template="arena",batch="machine_mount",timeoutTicks=100)
    public static void burningFurnaceOnBarrel(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(5,4,5));
        var source = at.west(2);
        var user = player(h,at);
        level.setBlockAndUpdate(at,Blocks.BARREL.defaultBlockState());
        var barrel = (Container)level.getBlockEntity(at);
        barrel.setItem(0,new ItemStack(Items.EMERALD,5));
        var hot = Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT,true);
        level.setBlockAndUpdate(source,hot);
        var donor = (FurnaceBlockEntity)level.getBlockEntity(source);
        donor.setItem(0,new ItemStack(Items.RAW_IRON));
        var save = donor.saveWithFullMetadata(com.abovethememe.port.Port.registries());
        save.putShort("BurnTime",(short)5);
        save.putShort("CookTime",(short)198);
        save.putShort("CookTimeTotal",(short)200);
        donor.loadWithComponents(save,com.abovethememe.port.Port.registries());
        h.assertTrue(BlockMechanicManager.severBlockTrait(level,source,BlockMechanicManager.BLOCK_UI,"ui_graft",user)
                && donor.isEmpty() && donor.saveWithId(com.abovethememe.port.Port.registries()).getShort("BurnTime")==0
                && !level.getBlockState(source).getValue(BlockStateProperties.LIT),"Original machine retained fuel or inputs");
        var paper = user.getInventory().removeItemNoUpdate(0);
        h.assertTrue(BlockUiGraftManager.graftUiPaperOntoBlock(level,user,at,paper)
                && !BlockUiGraftManager.graftUiPaperOntoBlock(level,user,at,paper),"Mounted twice on same host");
        var vbe = (FurnaceBlockEntity)BlockUiGraftManager.getVirtualBlockEntity(level,at);
        h.assertTrue(vbe.getBlockState()==hot && vbe.saveWithId(com.abovethememe.port.Port.registries()).getShort("CookTime")==198,"Lost progress on transfer");
        var hit = new BlockHitResult(Vec3.atCenterOf(at),Direction.UP,at,false);
        var use = new PlayerInteractEvent.RightClickBlock(user,InteractionHand.MAIN_HAND,at,hit);
        BlockUiGraftManager.onRightClickGraftedBlock(use);
        h.assertTrue(!use.isCanceled(),"Existing barrel interaction was intercepted");
        h.runAfterDelay(9,() -> {
            h.assertTrue(vbe.getItem(2).is(Items.IRON_INGOT) && vbe.getItem(2).getCount()==1
                    && !vbe.getBlockState().getValue(BlockStateProperties.LIT),"Mounted furnace did not smelt and cool");
            h.assertTrue(level.getBlockEntity(at)==barrel && level.getBlockState(at).is(Blocks.BARREL)
                    && barrel.getItem(0).is(Items.EMERALD) && barrel.getItem(0).getCount()==5,"Physical barrel was changed");
            var recover = BlockMechanicManager.collectBlockEntries(level,at).stream()
                    .filter(e -> e.keyId().startsWith("machine:")).findFirst().orElseThrow();
            h.assertTrue(BlockMechanicManager.severBlockTrait(level,at,recover.traitBit(),recover.keyId(),user),
                    "Could not recover mounted machine");
            var back = user.getInventory().removeItemNoUpdate(0);
            h.assertTrue(BlockUiGraftManager.graftUiPaperOntoBlock(level,user,at,back)
                    && !BlockMechanicManager.severBlockTrait(level,at,recover.traitBit(),recover.keyId(),user),
                    "Old request extracted a replacement machine");
            var next = (Container)BlockUiGraftManager.getVirtualBlockEntity(level,at);
            h.assertTrue(next.getItem(2).is(Items.IRON_INGOT) && next.getItem(2).getCount()==1
                    && level.getBlockEntity(at)==barrel,"Two inventories collapsed into one");
            BlockUiGraftManager.clearGraft(level,at);
            BlockMechanicManager.clearBlockMask(level,source);
            barrel.clearContent();
            level.removeBlock(at,false);
            level.removeBlock(source,false);
            AboveTheMemeMod.LOGGER.info("MACHINE_MOUNT_PASS smelt=true remount=true stale=false");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="machine_mount",timeoutTicks=60)
    public static void portableItemInventoryAndScope(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(5,4,5));
        var level = h.getLevel();
        var user = player(h,at);
        level.setBlockAndUpdate(at,Blocks.BARREL.defaultBlockState());
        var barrel = level.getBlockEntity(at);
        var stack = new ItemStack(Items.CHEST);
        var source = VirtualMachineScope.create(level,at,Blocks.CHEST.defaultBlockState(),null);
        ((Container)source).setItem(5,new ItemStack(Items.DIAMOND,7));
        StackData.getOrCreateTag(stack).put("BlockEntityTag",Port.saveWithoutMetadata(source));
        StackData.getOrCreateTag(stack).putString("keep","original");
        var paper = ItemMechanicInspector.severItemTrait(stack,OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,"block_ui");
        h.assertTrue(!paper.isEmpty() && !StackData.getTag(stack).contains("BlockEntityTag")
                && StackData.getTag(stack).getString("keep").equals("original"),"Block item duplicated inventory or lost unrelated data");
        var stick = new ItemStack(Items.STICK);
        h.assertTrue(!ConceptItemGrafting.graftTraitOntoItem(new ItemStack(Items.STICK,2),paper)
                && ConceptItemGrafting.graftTraitOntoItem(stick,paper) && stick.getMaxStackSize()==1
                && !ConceptItemGrafting.graftTraitOntoItem(stick,paper),"Two portable inventories accepted");
        var back = ConceptItemGrafting.ungraftAt(stick,0,"stick");
        h.assertTrue(stick.getMaxStackSize()==64,"Stack limit not restored when machine was removed");
        h.assertTrue(BlockUiGraftManager.graftUiPaperOntoBlock(level,user,at,back),"Missing BE id blocked a valid block item");
        var machine = BlockUiGraftManager.getVirtualBlockEntity(level,at);
        var contents = ((Container)machine).getItem(5);
        h.assertTrue(contents.is(Items.DIAMOND) && contents.getCount()==7,"Lost block item NBT in round trip");
        var end = level.getServer().getLevel(net.minecraft.world.level.Level.END);
        VirtualMachineScope.call(level,at,machine.getBlockState(),machine,()->{
            h.assertTrue(level.getBlockEntity(at)==machine && level.getBlockState(at).is(Blocks.CHEST)
                    && !VirtualMachineScope.override(end,at) && !VirtualMachineScope.override(level,at.east()),"Scope leaked");
            try {
                VirtualMachineScope.call(level,at,Blocks.CRAFTING_TABLE.defaultBlockState(),null,()->{
                    h.assertTrue(level.getBlockEntity(at)==null && level.getBlockState(at).is(Blocks.CRAFTING_TABLE),
                            "Nested machine could access host inventory");
                    throw new IllegalArgumentException("nested");
                });
            } catch (IllegalArgumentException expected) {
                h.assertTrue("nested".equals(expected.getMessage()),"Unexpected exception in nested scope");
            }
            level.removeBlockEntity(at);
            h.assertTrue(!level.destroyBlock(at,true) && !level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState())
                    && level.getBlockEntity(at)==machine,"Callback destroyed host or failed to unwind");
            return null;
        });
        h.assertTrue(level.getBlockEntity(at)==barrel && !VirtualMachineScope.override(level,at),"Host not restored");
        ((Container)machine).clearContent();
        level.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
        h.assertTrue(BlockUiGraftManager.getServerGraft(level,at)==null,"Machine survived replacement");
        StackData.getTag(back).getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT).putString("id","minecraft:furnace");
        h.assertTrue(!BlockUiGraftManager.graftUiPaperOntoBlock(level,user,at,back)
                && BlockUiGraftManager.getVirtualBlockEntity(level,at)==null,"Wrong type registered on failed transfer");
        level.removeBlock(at,false);
        AboveTheMemeMod.LOGGER.info("MACHINE_SCOPE_PASS inventory=7 nested=true mismatched=false");
        h.succeed();
    }

    @GameTest(template="arena",batch="machine_mount",timeoutTicks=60)
    public static void separatelyCutFlameDoesNotReappear(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(5,4,5));
        var level = h.getLevel();
        var user = player(h,at);
        var state = Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT,true);
        level.setBlockAndUpdate(at,state);
        var flame = BlockMechanicManager.collectBlockEntries(level,at).stream()
                .filter(e -> e.traitBit()==BlockEssence.AMBIENT).findFirst().orElseThrow();
        h.assertTrue(BlockMechanicManager.severBlockTrait(level,at,flame.traitBit(),flame.keyId(),user),
                "No independent source animation");
        user.getInventory().clearContent();
        h.assertTrue(BlockMechanicManager.severBlockTrait(level,at,BlockMechanicManager.BLOCK_UI,"ui_graft",user),
                "Cannot take the machine separately");
        var paper = user.getInventory().removeItemNoUpdate(0);
        h.assertTrue(BlockAmbience.carriedMachine(StackData.getTag(paper))==null,"A cut animation was duplicated on the machine");
        var intact = paper.copy();
        StackData.getOrCreateTag(intact).remove(BlockUiGraftManager.MUTED);
        h.assertTrue(BlockAmbience.carriedMachine(StackData.getTag(intact))==state,"Intact machine lost the original visual state");
        var host = at.east(2);
        level.setBlockAndUpdate(host,Blocks.STONE.defaultBlockState());
        h.assertTrue(BlockUiGraftManager.graftUiPaperOntoBlock(level,user,host,paper),"No mount after cut");
        var original = BlockUiGraftManager.getServerGraft(level,host);
        var restored = BlockUiGraftManager.UiGraftRecord.fromTag(original.toTag());
        h.assertTrue(restored.mountId.equals(original.mountId) && restored.machineData.getBoolean(BlockUiGraftManager.MUTED)
                && restored.resolveUiState()==state && restored.hostId.equals("minecraft:stone"),"Incomplete saved record");
        h.assertTrue(BlockUiGraftManager.recoverMachine(level,host,"machine:"+restored.mountId,user)
                && BlockAmbience.carriedMachine(StackData.getTag(user.getInventory().getItem(0)))==null,
                "A separately extracted animation reappeared after recovery");
        BlockMechanicManager.clearBlockMask(level,at);
        level.removeBlock(at,false);
        level.removeBlock(host,false);
        h.succeed();
    }
}
