package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ConceptSightGameTest {
    private static final int BAG = 22;
    private static final class Witness extends FakePlayer {
        String seen = "";
        Witness(GameTestHelper h, String name) {
            super(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
            moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 2, 4))));
        }
        @Override public void displayClientMessage(Component msg, boolean bar) { seen += msg.getString(); }
        @Override public void sendSystemMessage(Component msg) { seen += msg.getString(); }
        void carry(ItemStack item) {
            getInventory().setItem(BAG, item);
            seen = "";
        }
    }

    @GameTest(template="arena", batch="concept_sight", timeoutTicks=120)
    public static void chargeDisappearsForBothButOnlyBladeCarrierGetsTheReason(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var sl = h.getLevel();
            BlockPos pos = h.absolutePos(new BlockPos(4, 2, 6));
            var viewer = new Witness(h, "AnchorViewer");
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
            try {
                for (var item : new ItemStack[]{ItemStack.EMPTY, new ItemStack(ModItems.CONCEPT_KNIFE.get()),
                        new ItemStack(ModItems.AUTHOR_BRUSH.get()), ItemStack.EMPTY}) {
                    sl.setBlockAndUpdate(pos, Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 1));
                    BlockMechanicManager.setBlockFlag(sl, pos, BlockMechanicManager.BLOCK_EXPLOSIVE);
                    viewer.carry(item);
                    com.abovethememe.port.Port.use(sl.getBlockState(pos),sl, viewer, InteractionHand.MAIN_HAND, hit);
                    h.assertTrue(sl.getBlockState(pos).is(Blocks.RESPAWN_ANCHOR)
                            && sl.getBlockState(pos).getValue(RespawnAnchorBlock.CHARGE)==0, "Viewer changed anchor physics");
                    h.assertTrue(item.is(ModItems.CONCEPT_KNIFE.get()) ? viewer.seen.contains("切断") : viewer.seen.isEmpty(),
                            "Unexpected anchor disclosure for "+item+" "+viewer.seen);
                }
            } finally {
                BlockMechanicManager.clearSpecificBlockFlag(sl, pos, BlockMechanicManager.BLOCK_EXPLOSIVE);
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="concept_sight", timeoutTicks=120)
    public static void paperWorksOnOtherPlayerRegardlessOfWhoKnows(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var giver = new Witness(h, "Giver");
            var target = new Witness(h, "Target");
            target.moveTo(giver.position().add(0,0,2));
            int bit = ISeveredCapability.TRAIT_BLOCK_HARDNESS;
            for (boolean carried : new boolean[]{true,false}) {
                giver.carry(carried ? new ItemStack(ModItems.CONCEPT_KNIFE.get()) : ItemStack.EMPTY);
                target.carry(new ItemStack(ModItems.AUTHOR_BRUSH.get()));
                var cap = SeveredCapabilityProvider.get(target).orElseThrow();
                cap.removeBorrowedTrait(bit);
                var paper = JsonTraitPaperItem.createBlockTraitPaper(bit,"","Stone","minecraft:stone",4.5f,0);
                giver.setItemInHand(InteractionHand.MAIN_HAND, paper);
                paper.interactLivingEntity(giver, target, InteractionHand.MAIN_HAND);
                h.assertTrue(cap.hasBorrowedTrait(bit) && cap.getBorrowedBlockHardness()==4.5f, "Graft changed with visibility");
                h.assertTrue(carried == ConceptSight.canSee(giver) && giver.seen.isEmpty(),
                        "Graft visibility should follow knife ownership without sending a chat hint "+giver.seen);
                h.assertTrue(target.seen.isEmpty() && !ConceptSight.canSee(target), "Receiver got a concept hint");
                target.carry(new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                h.assertTrue(ConceptSight.canSee(target) && cap.hasBorrowedTrait(bit), "Picking up a knife lost the graft");
                target.carry(ItemStack.EMPTY);
                h.assertFalse(ConceptSight.canSee(target), "Discarded knife still revealed the graft");
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="concept_sight", timeoutTicks=100)
    public static void hiddenStatueDoesNotIdentifyTheCapturedPlayer(GameTestHelper h) {
        var player = new Witness(h, "StatueViewer");
        var item = new ItemStack(ModItems.MINED_ENTITY_BLOCK.get());
        var data = StackData.getOrCreateTagElement(item, "BlockEntityTag");
        data.putString("entityName", "HollowSteve");
        data.putBoolean(com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.TAG_LIVE_CAPTURED_PLAYER,true);
        for (boolean knife : new boolean[]{false, true, false}) {
            player.carry(knife ? new ItemStack(ModItems.CONCEPT_KNIFE.get()) : ItemStack.EMPTY);
            String text = StackData.getTooltipLines(item, player, TooltipFlag.Default.NORMAL).stream()
                    .map(Component::getString).collect(java.util.stream.Collectors.joining(" "));
            h.assertTrue(text.contains("HollowSteve")==knife && text.contains("活体玩家")==knife
                    && text.contains("嫁接")==knife, "Statue leaked details or hid them from a blade "+text);
        }
        h.succeed();
    }

    @GameTest(template="arena", batch="concept_sight", timeoutTicks=100)
    public static void sameMealDifferentViewers(GameTestHelper h) {
        var a = new Witness(h, "WitnessA");
        var b = new Witness(h, "WitnessB");
        var meal = new ItemStack(Items.APPLE);
        StackData.getOrCreateTag(meal).putUUID("abovethememe:death_meal", UUID.randomUUID());
        for (int i=0; i<2; i++) {
            a.carry(new ItemStack(ModItems.AUTHOR_BRUSH.get()));
            b.carry(new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            h.assertTrue(StackData.getTooltipLines(meal, a, TooltipFlag.Default.NORMAL).stream()
                    .noneMatch(line -> line.getString().contains("死亡")), "Meal tooltip leaked to brush");
            h.assertTrue(StackData.getTooltipLines(meal, b, TooltipFlag.Default.NORMAL).stream()
                    .anyMatch(line -> line.getString().contains("死亡")), "Meal tooltip missing for blade");
            var swap=a;
            a=b;
            b=swap;
        }
        h.succeed();
    }
}
