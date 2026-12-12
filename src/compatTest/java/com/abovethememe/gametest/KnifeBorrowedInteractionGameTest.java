package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Right-click through Forge's real useItemOn sequence, including the empty-hand and canceled paths. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeBorrowedInteractionGameTest {
    private static final String AXE = "iceandfire:dragonbone_axe";
    private static final String HOE = "minecraft:iron_hoe";
    private static final String SPADE = "minecraft:iron_shovel";

    private static InteractionResult click(Site s, ServerPlayer player, InteractionHand hand,
                                           boolean sneak, Direction face) {
        var hit = new BlockHitResult(Vec3.atCenterOf(s.target()).relative(face,.5),face,s.target(),false);
        boolean before = player.isShiftKeyDown();
        player.setShiftKeyDown(sneak);
        try {
            return player.gameMode.useItemOn(player,s.level(),player.getItemInHand(hand),hand,hit);
        } finally {
            player.setShiftKeyDown(before);
        }
    }

    private static InteractionResult click(Site s) {
        return click(s,s.miner(),MAIN_HAND,true,Direction.UP);
    }

    private static void log(Site s) {
        s.level().setBlockAndUpdate(s.target(),
                Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X));
    }

    private static void checkLog(Site s, boolean stripped) {
        var actual = s.level().getBlockState(s.target());
        s.h().assertTrue(actual.is(stripped ? Blocks.STRIPPED_OAK_LOG : Blocks.OAK_LOG)
                && actual.getValue(RotatedPillarBlock.AXIS)==Direction.Axis.X,"Unexpected log state " + actual);
    }

    public static final class DragonboneStripSounds {
        private final Site site;
        private int count;
        DragonboneStripSounds(Site site) { this.site = site; }

        @SubscribeEvent(priority=EventPriority.LOWEST)
        public void hearDragonboneStrip(PlayLevelSoundEvent event) {
            if (event.getLevel()==site.level() && event.getSound()!=null
                    && event.getSound().value()==SoundEvents.AXE_STRIP) ++count;
        }
    }

    @GameTest(template="arena",batch="knife_borrowed_interaction",timeoutTicks=100)
    public static void learnedAndBorrowedDragonboneAxeRetainSoundAxisAndPriority(GameTestHelper h) {
        arena(h,s -> {
            var axe = tool(AXE,3);
            s.miner().setItemInHand(MAIN_HAND,axe);
            var sounds = new DragonboneStripSounds(s);
            MinecraftForge.EVENT_BUS.register(sounds);
            try {
                log(s);
                h.assertTrue(click(s).consumesAction() && axe.getDamageValue()==4 && sounds.count==1,
                        "Original dragonbone axe did not strip exactly once");
                checkLog(s,true);
                var sheet = s.cut(axe);
                log(s);
                h.assertTrue(!click(s).consumesAction() && axe.getDamageValue()==4,"Severed source still works");
                checkLog(s,false);
                s.learn(sheet);
                s.paste(s.cut(tool(AXE,19)));
                s.tick();
                h.assertTrue(click(s).consumesAction() && sounds.count==2,"Empty hand did not dispatch one sound");
                checkLog(s,true);
                s.wear(s.unlearn(AXE),AXE,3,5);

                var stick = new ItemStack(Items.STICK,9);
                s.miner().setItemInHand(MAIN_HAND,stick);
                s.tick();
                log(s);
                h.assertTrue(!click(s,s.miner(),MAIN_HAND,false,Direction.UP).consumesAction(),
                        "Did not require deliberate secondary use");
                h.assertTrue(!click(s,s.miner(),OFF_HAND,true,Direction.UP).consumesAction(),"Offhand activated main-hand loan");
                checkLog(s,false);
                h.assertTrue(click(s).consumesAction() && sounds.count==3,"Stick did not fall through to the floor axe");
                checkLog(s,true);
                log(s);
                s.stand(s.floor().west(2));
                h.assertTrue(!click(s).consumesAction(),"Borrowed action followed departing player");
                s.stand(s.floor());
                s.wear(s.take(AXE),AXE,19,20);
                s.tick();
                h.assertTrue(!click(s).consumesAction() && sounds.count==3 && s.miner().getMainHandItem()==stick
                        && ItemStack.matches(stick,new ItemStack(Items.STICK,9)),"Stale callback or mutated real hand");
                checkLog(s,false);
            } finally {
                MinecraftForge.EVENT_BUS.unregister(sounds);
            }
            AboveTheMemeMod.LOGGER.info("BORROW_USE_AXE_PASS native=1 learned=1 floor=1 axis=X self=3->5 floor=19->20 stick=9");
        });
    }

    @GameTest(template="arena",batch="knife_borrowed_interaction",timeoutTicks=100)
    public static void nativeItemHasPriorityAndBorrowedHoeKeepsFaceAndClearance(GameTestHelper h) {
        arena(h,s -> {
            // Forge 47.4 delegates tilling to the block, which checks clearance but
            // accepts the bottom face of dirt. Shovels check the face independently.
            var dirt = Blocks.DIRT.defaultBlockState();
            var nativeHoe = new ItemStack(Items.IRON_HOE);
            s.miner().setItemInHand(MAIN_HAND,nativeHoe);
            s.level().setBlockAndUpdate(s.target(),dirt);
            var baseline = click(s,s.miner(),MAIN_HAND,true,Direction.DOWN);
            h.assertTrue(baseline.consumesAction() && s.level().getBlockState(s.target()).is(Blocks.FARMLAND)
                    && nativeHoe.getDamageValue()==1,"Unexpected native hoe bottom-face behavior");
            s.paste(s.cut(tool(HOE,7)));
            s.tick();
            s.level().setBlockAndUpdate(s.target(),dirt);
            var shovel = new ItemStack(Items.WOODEN_SHOVEL);
            s.miner().setItemInHand(MAIN_HAND,shovel);
            h.assertTrue(click(s).consumesAction() && s.level().getBlockState(s.target()).is(Blocks.DIRT_PATH)
                    && s.miner().getMainHandItem()==shovel && shovel.getDamageValue()==1,"Loan displaced a real shovel");
            s.level().setBlockAndUpdate(s.target(),dirt);
            var blocks = new ItemStack(Items.COBBLESTONE,2);
            s.miner().setItemInHand(MAIN_HAND,blocks);
            try {
                h.assertTrue(click(s).consumesAction() && blocks.getCount()==1
                        && s.level().getBlockState(s.target().above()).is(Blocks.COBBLESTONE)
                        && s.level().getBlockState(s.target()).is(Blocks.DIRT),"Real placement did not win");
                s.miner().setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                h.assertTrue(!click(s).consumesAction() && s.level().getBlockState(s.target()).is(Blocks.DIRT),
                        "Borrowed hoe ignored obstruction");
            } finally {
                s.level().removeBlock(s.target().above(),false);
            }
            h.assertTrue(click(s,s.miner(),MAIN_HAND,true,Direction.DOWN)==baseline
                    && s.level().getBlockState(s.target()).is(Blocks.FARMLAND),"Bottom till differs from original");
            s.level().setBlockAndUpdate(s.target(),dirt);
            h.assertTrue(click(s).consumesAction() && s.level().getBlockState(s.target()).is(Blocks.FARMLAND)
                    && s.miner().getInventory().isEmpty(),"No empty-hand tilling");
            s.wear(s.take(HOE),HOE,7,9);
            AboveTheMemeMod.LOGGER.info("BORROW_USE_HOE_PASS native=path placement=1 blocked=off down=farmland up=farmland wear=7->9");
        });
    }

    public static final class BorrowedUseVeto {
        private final Site site;
        private int calls;
        private boolean deny;
        BorrowedUseVeto(Site site) { this.site = site; }

        @SubscribeEvent(priority=EventPriority.LOWEST)
        public void vetoBorrowedUse(PlayerInteractEvent.RightClickBlock event) {
            if (event.getEntity()!=site.miner() || !event.getPos().equals(site.target())) return;
            ++calls;
            if (deny) event.setUseItem(Event.Result.DENY);
            else {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.PASS);
            }
        }
    }

    @GameTest(template="arena",batch="knife_borrowed_interaction",timeoutTicks=100)
    public static void lateDenyAndCanceledPassNeverConsumeLastUse(GameTestHelper h) {
        arena(h,s -> {
            var nativeShovel = new ItemStack(Items.IRON_SHOVEL);
            s.level().setBlockAndUpdate(s.target(),Blocks.DIRT.defaultBlockState());
            s.miner().setItemInHand(MAIN_HAND,nativeShovel);
            var bottom = click(s,s.miner(),MAIN_HAND,true,Direction.DOWN);
            h.assertTrue(bottom==InteractionResult.PASS && nativeShovel.getDamageValue()==0
                    && s.level().getBlockState(s.target()).is(Blocks.DIRT),"Unexpected native shovel bottom behavior");
            s.miner().setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var item = tool(SPADE,0);
            item.setDamageValue(item.getMaxDamage()-1);
            s.paste(s.cut(item));
            s.tick();
            var row = s.row(SPADE);
            var dirt = Blocks.DIRT.defaultBlockState();
            s.level().setBlockAndUpdate(s.target(),dirt);
            h.assertTrue(click(s,s.miner(),MAIN_HAND,true,Direction.DOWN)==bottom
                    && s.level().getBlockState(s.target()).is(Blocks.DIRT),"Borrowed shovel ignored bottom face");
            var veto = new BorrowedUseVeto(s);
            var stick = new ItemStack(Items.STICK);
            MinecraftForge.EVENT_BUS.register(veto);
            try {
                for (var real : new ItemStack[]{ItemStack.EMPTY,stick}) {
                    s.miner().setItemInHand(MAIN_HAND,real);
                    for (boolean deny : new boolean[]{true,false}) {
                        veto.deny = deny;
                        h.assertTrue(click(s)==InteractionResult.PASS && s.level().getBlockState(s.target()).is(Blocks.DIRT)
                                && s.miner().getMainHandItem()==real,"Canceled or denied click ran a borrowed callback");
                    }
                }
                h.assertTrue(veto.calls==4,"Unexpected Forge click count " + veto.calls);
            } finally {
                MinecraftForge.EVENT_BUS.unregister(veto);
            }
            h.assertTrue(click(s).consumesAction() && s.level().getBlockState(s.target()).is(Blocks.DIRT_PATH)
                    && s.miner().getMainHandItem()==stick && !stick.hasTag(),"Veto used last charge or broke the stick");
            s.level().setBlockAndUpdate(s.target(),dirt);
            s.tick();
            h.assertTrue(!click(s).consumesAction() && !hasGraftFlag(s.level(),s.floor(),GRAFT_ABILITY)
                    && !severBlockTrait(s.level(),s.floor(),row.traitBit(),row.keyId(),s.owner())
                    && s.owner().getInventory().isEmpty(),"Broken shovel retained or refunded");
            AboveTheMemeMod.LOGGER.info("BORROW_USE_DENY_PASS cancel=2 deny=2 down=off last=path refund=none");
        });
    }

    @GameTest(template="arena",batch="knife_borrowed_interaction",timeoutTicks=100)
    public static void coolingMinerDoesNotLockThePlatformForAnotherPlayer(GameTestHelper h) {
        arena(h,s -> {
            s.paste(s.cut(tool(HOE,4)));
            s.tick();
            s.level().setBlockAndUpdate(s.target(),Blocks.DIRT.defaultBlockState());
            s.miner().getCooldowns().addCooldown(Items.IRON_HOE,80);
            h.assertTrue(!click(s).consumesAction() && s.level().getBlockState(s.target()).is(Blocks.DIRT)
                    && s.miner().getCooldowns().isOnCooldown(Items.IRON_HOE),"Source cooldown bypassed or removed");
            var p = s.owner();
            p.moveTo(s.floor().getX()+.5,s.floor().getY()+1,s.floor().getZ()+.5,0,0);
            p.setOnGround(true);
            h.assertTrue(click(s,p,MAIN_HAND,true,Direction.UP).consumesAction()
                    && s.level().getBlockState(s.target()).is(Blocks.FARMLAND),"Private cooldown disabled the shared tool");
            s.wear(s.take(HOE),HOE,4,5);
            AboveTheMemeMod.LOGGER.info("BORROW_USE_COOLDOWN_PASS player=blocked second=farmland wear=4->5");
        });
    }

    private static int age(Site s) {
        return s.level().getBlockState(s.target()).getValue(CropBlock.AGE);
    }

    @GameTest(template="arena",batch="knife_borrowed_interaction",timeoutTicks=100)
    public static void oneBoneMealSurvivesAPassAndIsConsumedOnceOnWheat(GameTestHelper h) {
        arena(h,s -> {
            var seed = Blocks.WHEAT.defaultBlockState();
            s.level().setBlockAndUpdate(s.target().below(),Blocks.FARMLAND.defaultBlockState());
            try {
                var bone = new ItemStack(Items.BONE_MEAL);
                s.miner().setItemInHand(MAIN_HAND,bone);
                s.level().setBlockAndUpdate(s.target(),seed);
                h.assertTrue(click(s).consumesAction() && bone.isEmpty() && age(s)>=2 && age(s)<=5,"Bad bone meal control");
                var donor = new ItemStack(Items.BONE_MEAL);
                var sheet = s.cut(donor);
                s.miner().setItemInHand(MAIN_HAND,donor);
                s.level().setBlockAndUpdate(s.target(),seed);
                h.assertTrue(!click(s).consumesAction() && donor.getCount()==1 && age(s)==0,"Severed bone meal still grew wheat");
                s.learn(sheet);
                s.level().setBlockAndUpdate(s.target(),Blocks.STONE.defaultBlockState());
                h.assertTrue(!click(s).consumesAction(),"Inapplicable bone meal spent itself on stone");
                s.paste(s.unlearn("minecraft:bone_meal"));
                var row = s.row("minecraft:bone_meal");
                var hand = new ItemStack(Items.STICK,4);
                s.miner().setItemInHand(MAIN_HAND,hand);
                s.tick();
                s.level().setBlockAndUpdate(s.target().below(),Blocks.FARMLAND.defaultBlockState());
                s.level().setBlockAndUpdate(s.target(),seed);
                h.assertTrue(click(s).consumesAction() && age(s)>=2 && age(s)<=5,"Borrowed bone meal did not grow wheat");
                int grown = age(s);
                s.tick();
                h.assertTrue(!click(s).consumesAction() && age(s)==grown && s.miner().getMainHandItem()==hand
                        && ItemStack.matches(hand,new ItemStack(Items.STICK,4))
                        && !severBlockTrait(s.level(),s.floor(),row.traitBit(),row.keyId(),s.owner())
                        && s.owner().getInventory().isEmpty(),"Spent bone meal duplicated or consumed the stick");
                AboveTheMemeMod.LOGGER.info("BORROW_USE_BONE_PASS invalid=kept wheat=0->{} repeated=off refund=none stick=4",grown);
            } finally {
                s.level().removeBlock(s.target(),false);
                s.level().removeBlock(s.target().below(),false);
            }
        });
    }

    @GameTest(template="arena",batch="knife_borrowed_interaction",timeoutTicks=100)
    public static void floorAndVehicleToolPriorityEndsOnDismount(GameTestHelper h) {
        arena(h,s -> {
            var boat = EntityType.BOAT.create(s.level());
            boat.moveTo(s.floor().getX()+.5,s.floor().getY()+1,s.floor().getZ()+.5);
            h.assertTrue(s.level().addFreshEntity(boat),"No boat for useOn test");
            try {
                var paper = s.cut(tool(SPADE,15));
                s.owner().setShiftKeyDown(true);
                s.owner().setItemInHand(MAIN_HAND,paper);
                var install = new PlayerInteractEvent.EntityInteract(s.owner(),MAIN_HAND,boat);
                MinecraftForge.EVENT_BUS.post(install);
                h.assertTrue(install.isCanceled() && paper.isEmpty(),"Boat refused shovel");
                s.owner().setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                s.owner().setShiftKeyDown(false);
                var dirt = Blocks.DIRT.defaultBlockState();
                s.level().setBlockAndUpdate(s.target(),dirt);
                s.tick();
                h.assertTrue(!click(s).consumesAction() && s.miner().startRiding(boat,true),"Action leaked before boarding");
                s.paste(s.cut(tool(SPADE,4)));
                s.tick();
                h.assertTrue(click(s).consumesAction() && s.level().getBlockState(s.target()).is(Blocks.DIRT_PATH),
                        "Floor shovel did not take precedence");
                s.wear(s.take(SPADE),SPADE,4,5);
                s.level().setBlockAndUpdate(s.target(),dirt);
                s.tick();
                h.assertTrue(click(s).consumesAction() && s.level().getBlockState(s.target()).is(Blocks.DIRT_PATH),
                        "Mounted shovel failed");
                s.miner().stopRiding();
                s.stand(s.floor().west(2));
                s.level().setBlockAndUpdate(s.target(),dirt);
                h.assertTrue(!click(s).consumesAction() && s.level().getBlockState(s.target()).is(Blocks.DIRT),
                        "Dismounted use still active");
                s.owner().setShiftKeyDown(true);
                s.owner().setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(s.owner(),MAIN_HAND,boat));
                s.wear(s.owner().getInventory().removeItemNoUpdate(1),SPADE,15,16);
                MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(s.owner(),MAIN_HAND,boat));
                h.assertTrue(s.owner().getInventory().getItem(1).isEmpty(),"Recovered the same shovel twice");
            } finally {
                s.miner().stopRiding();
                s.owner().stopRiding();
                boat.discard();
            }
            AboveTheMemeMod.LOGGER.info("BORROW_USE_BOAT_PASS floor=4->5 boat=15->16 dismounted=off");
        });
    }

    @GameTest(template="arena",batch="knife_borrowed_interaction",timeoutTicks=100)
    public static void emptyHandsOpenTableBeforeTryingBorrowedFlint(GameTestHelper h) {
        arena(h,s -> {
            String id = "minecraft:flint_and_steel";
            s.level().setBlockAndUpdate(s.target(),Blocks.CRAFTING_TABLE.defaultBlockState());
            s.level().removeBlock(s.target().above(),false);
            try {
                h.assertTrue(click(s).consumesAction() && s.miner().containerMenu instanceof CraftingMenu,
                        "Shift and empty hands should open the vanilla crafting table");
                s.miner().closeContainer();
                s.learn(s.cut(tool(id,5)));
                h.assertTrue(click(s).consumesAction() && s.miner().containerMenu instanceof CraftingMenu
                        && s.level().isEmptyBlock(s.target().above()),"Borrowed flint stole the crafting table click");
                s.miner().closeContainer();
                s.level().setBlockAndUpdate(s.target(),Blocks.STONE.defaultBlockState());
                h.assertTrue(click(s).consumesAction() && s.level().getBlockState(s.target().above()).is(Blocks.FIRE),
                        "Borrowed flint did not run after the ordinary block passed");
                s.wear(s.unlearn(id),id,5,6);
                h.assertTrue(s.miner().getInventory().isEmpty(),"Flint escaped into player inventory");
            } finally {
                s.miner().closeContainer();
                s.level().removeBlock(s.target().above(),false);
            }
            AboveTheMemeMod.LOGGER.info("BORROW_USE_TABLE_PASS native=crafting borrowed=crafting stone=fire wear=5->6");
        });
    }
}
