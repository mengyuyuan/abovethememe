package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.EntityBlockMiningHandler;
import com.abovethememe.core.conceptknife.WirePath;
import com.abovethememe.core.conceptknife.WirePulsePower;
import com.abovethememe.entity.WirePulseEntity;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static com.abovethememe.capability.sever.ISeveredCapability.TRAIT_BLOCK_SPECIAL;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Cut an actual redstone block, use its sheet and drive a vanilla dust circuit, including its lamp's delayed turn-off. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeWirePulseGameTest {
    private static final class Circuit {
        final GameTestHelper h;
        final ServerLevel level;
        final BlockPos start, lamp;
        final List<ServerPlayer> players = new ArrayList<>();
        final List<WirePulseEntity> pulses = new ArrayList<>();
        final List<BlockPos> blocks = new ArrayList<>();

        Circuit(GameTestHelper h) {
            this.h=h;
            level=h.getLevel();
            start=h.absolutePos(new BlockPos(5,4,3));
            lamp=start.south(5);
            for (int i=0;i<=4;i++) wire(start.south(i));
            put(lamp,Blocks.REDSTONE_LAMP.defaultBlockState());
            h.assertTrue(!lit() && power(start.south(4))==0,"Wire arena started powered");
        }

        void put(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
            blocks.add(pos);
            level.setBlockAndUpdate(pos,state);
        }

        void wire(BlockPos pos) {
            put(pos.below(),Blocks.STONE.defaultBlockState());
            // Start with a cross as a player-placed wire does, not a disconnected dot.
            put(pos,Blocks.REDSTONE_WIRE.defaultBlockState()
                    .setValue(RedStoneWireBlock.NORTH,RedstoneSide.SIDE)
                    .setValue(RedStoneWireBlock.SOUTH,RedstoneSide.SIDE)
                    .setValue(RedStoneWireBlock.WEST,RedstoneSide.SIDE)
                    .setValue(RedStoneWireBlock.EAST,RedstoneSide.SIDE));
        }

        int power(BlockPos pos) {
            return level.getBlockState(pos).getValue(RedStoneWireBlock.POWER);
        }

        boolean lit() {
            return level.getBlockState(lamp).getValue(BlockStateProperties.LIT);
        }

        ServerPlayer actor() {
            var player=PortFixtures.rider(level,new GameProfile(UUID.randomUUID(),"WireQA"+players.size()));
            BlockPos base=players.isEmpty() ? start.west(3) : start.east(3);
            players.add(player);
            put(base.below(),Blocks.STONE.defaultBlockState());
            player.setGameMode(GameType.SURVIVAL);
            player.moveTo(base.getX()+.5,base.getY(),base.getZ()+.5,0,0);
            player.setOnGround(true);
            return player;
        }

        // Forge fake players do not run a normal movement tick. Include the real four-tick
        // mobile-source callback so an old projection cannot silently keep the wire powered.
        void mobileTick(ServerPlayer player) {
            player.tickCount+=4-Math.floorMod(player.tickCount+player.getId(),4);
            EntityBlockMiningHandler.onLivingTickWorldEmbodiment(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(player));
        }

        ItemStack paper(ServerPlayer player, SeverTraitRequestPacket request) {
            player.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            ConceptKnifeDispatcher.handleTraitSeverRequest(player,request);
            ConceptKnifeDispatcher.handleTraitSeverRequest(player,request);
            h.assertTrue(player.getMainHandItem().is(ModItems.CONCEPT_KNIFE.get()),"Redstone cut lost the knife");
            player.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var inv=player.getInventory();
            h.assertTrue(inv.countItem(ModItems.JSON_TRAIT_PAPER.get())==1,"Missing or duplicated redstone sheet");
            for (int i=0;i<inv.items.size();i++) {
                if (!inv.getItem(i).is(ModItems.JSON_TRAIT_PAPER.get())) continue;
                ItemStack sheet=StackData.load(StackData.serializeNBT(inv.removeItemNoUpdate(i)));
                var tag=StackData.getOrCreateTag(sheet);
                h.assertTrue(inv.isEmpty() && "redstone".equals(tag.getString(JsonTraitPaperItem.TAG_KEY_ID))
                                && tag.getInt(JsonTraitPaperItem.TAG_TRAIT_BIT)==TRAIT_BLOCK_SPECIAL,
                        "Wrong redstone sheet or extra item "+tag);
                return sheet;
            }
            throw new AssertionError("No redstone paper slot");
        }

        void learn(ServerPlayer player) {
            BlockPos donor=player.blockPosition().south(2);
            put(donor,Blocks.REDSTONE_BLOCK.defaultBlockState());
            var row=BlockMechanicManager.collectBlockEntries(level,donor).stream()
                    .filter(r->!r.severed() && r.traitBit()==BlockMechanicManager.BLOCK_SPECIAL && "redstone".equals(r.keyId()))
                    .findFirst().orElseThrow();
            h.assertTrue(level.getSignal(donor,Direction.UP)==15,"Donor redstone already severed");
            ItemStack sheet=paper(player,new SeverTraitRequestPacket(MODE_BLOCK,-1,donor,row.kind(),row.traitBit(),row.keyId(),0));
            h.assertTrue(level.getSignal(donor,Direction.UP)==0,"Source block kept its power");
            player.setItemInHand(MAIN_HAND,sheet);
            h.assertTrue(sheet.use(level,player,MAIN_HAND).getResult().consumesAction() && sheet.isEmpty()
                            && EntityBlockMiningHandler.hasBlockSpecial(player,"redstone"),"Learning redstone failed");
            player.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            mobileTick(player);
            h.assertTrue(BlockMechanicManager.isDynamicRedstonePos(level,player.blockPosition()) && !lit(),
                    "Mobile source missing or test rig powered prematurely");
        }

        void recover(ServerPlayer player, WirePulseEntity pulse) {
            paper(player,new SeverTraitRequestPacket(MODE_SELF,player.getId(),BlockPos.ZERO,
                    KIND_SELF_BORROWED,TRAIT_BLOCK_SPECIAL,"block_sp:redstone",0));
            if (!pulse.isRemoved()) pulse.tick();
            mobileTick(player);
            h.assertTrue(!EntityBlockMiningHandler.hasBlockSpecial(player,"redstone") && !player.isPassenger()
                            && pulse.isRemoved(),"Cutting back the redstone law left an active rider");
        }

        boolean click(ServerPlayer player) {
            var hit=new BlockHitResult(Vec3.atBottomCenterOf(start).add(0,.0625,0),Direction.UP,start,false);
            var result=CommonHooks.onRightClickBlock(player,MAIN_HAND,start,hit);
            return result.isCanceled() && result.getCancellationResult().consumesAction();
        }

        WirePulseEntity enter(ServerPlayer player) {
            BlockPos old=player.blockPosition();
            h.assertTrue(click(player) && player.getVehicle() instanceof WirePulseEntity,"Could not enter vanilla dust");
            var pulse=(WirePulseEntity)player.getVehicle();
            pulses.add(pulse);
            pulse.drive(0,0,false);
            pulse.tick();
            mobileTick(player);
            h.assertTrue(pulse.powered() && start.equals(pulse.blockPosition()) && player.getBbHeight()<.35f
                            && player.getEyeHeight()<.3f && !BlockMechanicManager.isDynamicRedstonePos(level,old),
                    "Wrong spawn, dimensions or residual source "+pulse.position()+" h="+player.getBbHeight()+" eye="+player.getEyeHeight());
            return pulse;
        }

        void drive(WirePulseEntity pulse, float strafe, float forward, boolean jump) {
            var actor=(ServerPlayer)pulse.getFirstPassenger();
            actor.setPlayerInput(strafe,forward,jump,false);
            pulse.tick();
            h.assertTrue(!pulse.isRemoved() && pulse.getFirstPassenger()==actor,"Lost pulse while driving");
            pulse.positionRider(actor);
            mobileTick(actor);
        }

        void move(WirePulseEntity pulse, BlockPos goal, Direction direction) {
            var rider=(ServerPlayer)pulse.getFirstPassenger();
            rider.setYRot(direction.toYRot());
            for (int n=0;n<10;n++) {
                drive(pulse,0,1,false);
                if (pulse.blockPosition().equals(goal) && Math.abs(pulse.getX()-goal.getX()-.5)<.05
                        && Math.abs(pulse.getZ()-goal.getZ()-.5)<.05) break;
            }
            pulse.drive(0,0,false);
            h.assertTrue(pulse.blockPosition().equals(goal) && pulse.heading()==direction,
                    "Failed to follow "+direction+" to "+goal+" at "+pulse.position()+" heading="+pulse.heading());
        }

        void exit(ServerPlayer player, WirePulseEntity pulse) {
            player.stopRiding();
            if (!pulse.isRemoved()) pulse.tick();
            h.assertTrue(pulse.isRemoved() && !player.isPassenger() && player.getBbHeight()>1.5f
                            && player.getEyeHeight()>1.3f && level.noCollision(player,player.getBoundingBox()),
                    "Unsafe dismount at "+player.position()+" h="+player.getBbHeight()+" eye="+player.getEyeHeight());
        }

        void close() {
            for (var player:players) {
                player.stopRiding();
                BlockMechanicManager.updateEntityDynamicRedstone(level,player,false);
                player.getInventory().clearContent();
            }
            for (var pulse:pulses) if (!pulse.isRemoved()) pulse.discard();
            for (int n=blocks.size()-1;n>=0;n--) {
                BlockPos pos=blocks.get(n);
                BlockMechanicManager.clearBlockMask(level,pos);
                level.removeBlock(pos,false);
            }
        }
    }

    private static void circuit(GameTestHelper h, Consumer<Circuit> exercise) {
        CarrierArena.whenTracking(h,()->{
            var c=new Circuit(h);
            try {
                exercise.accept(c);
            } finally {
                c.close();
            }
            h.succeed();
        });
    }

    private static net.minecraft.world.level.block.state.BlockState repeater(int delay) {
        return Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING,Direction.NORTH)
                .setValue(RepeaterBlock.DELAY,delay);
    }

    @GameTest(template="arena",batch="knife_wire_chain",timeoutTicks=120)
    public static void eachDiodeSamplesItsOwnDelayAndOnlyLastDustTakesPower(GameTestHelper h) {
        circuit(h,c->{
            c.put(c.start.south(),repeater(1));
            c.put(c.start.south(2),repeater(4));
            c.put(c.start.south(3),repeater(2));
            var actor=c.actor();
            c.learn(actor);
            var pulse=c.enter(actor);
            actor.setYRot(0);
            for (int i=1;i<=30;i++) {
                c.drive(pulse,0,1,false);
                int expected=i>=4 && i<=6 ? 6-i : i>=10 && i<=18 ? 18-i : i>=22 && i<=26 ? 26-i : 0;
                h.assertTrue(pulse.delayRemaining()==expected,"Wrong pin delay at "+i+" actual "+pulse.delayRemaining());
                h.assertTrue(WirePulsePower.supplies(c.level,c.start)==(i<30)
                        && WirePulsePower.supplies(c.level,c.start.south(4))==(i==30),"Premature power transfer "+i);
            }
            h.assertTrue(pulse.blockPosition().equals(c.start.south(4)) && WirePath.neighbor(c.level,c.start.south(4),Direction.NORTH)==null,
                    "Reverse traversal or wrong destination");
            c.recover(actor,pulse);
            AboveTheMemeMod.LOGGER.info("WIRE_CHAIN_PASS delays=2,8,4 travel=16 total=30 reverse=blocked");
        });
    }

    @GameTest(template="arena",batch="knife_wire_chain",timeoutTicks=120)
    public static void noGhostInputAndMidChainLockReturnsToExternallyPoweredDust(GameTestHelper h) {
        circuit(h,c->{
            var relay=c.start.south(2);
            c.put(c.start.south(),repeater(2));
            c.put(relay,repeater(3));
            var actor=c.actor();
            c.learn(actor);
            var pulse=c.enter(actor);
            actor.setYRot(0);
            c.drive(pulse,0,0,true);
            for(int i=0;i<20;i++) c.drive(pulse,0,1,false);
            h.assertTrue(!pulse.powered() && c.power(c.start)==0 && pulse.blockPosition().equals(c.start),"Crossed without signal");
            c.wire(c.start.north());
            c.put(c.start.north(2),Blocks.REDSTONE_BLOCK.defaultBlockState());
            for(int i=0;i<13;i++) c.drive(pulse,0,1,false);
            h.assertTrue(pulse.delayRemaining()==5 && pulse.blockPosition().equals(relay),"External signal did not reach second gate");
            var lock=relay.east();
            c.put(lock.below(),Blocks.STONE.defaultBlockState());
            c.put(lock.east(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            c.put(lock,repeater(1).setValue(RepeaterBlock.FACING,Direction.EAST).setValue(RepeaterBlock.POWERED,true));
            c.drive(pulse,0,1,false);
            h.assertTrue(pulse.blockPosition().equals(c.start) && pulse.delayRemaining()==0,"Locked second gate did not roll back");
            c.recover(actor,pulse);
            h.assertTrue(!WirePulsePower.supplies(c.level,c.start) && c.power(c.start)==14,"Cut suppressed external power");
            AboveTheMemeMod.LOGGER.info("WIRE_LOCK_PASS input=0 blocked input=14 allowed second=locked rollback=true cut=14");
        });
    }

    @GameTest(template="arena",batch="knife_wire_chain",timeoutTicks=120)
    public static void comparisonAndSubtractionCarryTheActualRemainder(GameTestHelper h) {
        circuit(h,c->{
            var first=c.start.south();
            var second=first.south();
            var compare=Blocks.COMPARATOR.defaultBlockState().setValue(RepeaterBlock.FACING,Direction.NORTH);
            var subtract=compare.setValue(net.minecraft.world.level.block.ComparatorBlock.MODE,
                    net.minecraft.world.level.block.state.properties.ComparatorMode.SUBTRACT);
            c.put(first,compare);
            c.put(first.east(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            var actor=c.actor();
            c.learn(actor);
            var pulse=c.enter(actor);
            actor.setYRot(0);
            h.assertTrue(second.equals(WirePath.neighbor(c.level,c.start,Direction.SOUTH)),"Equality rejected in compare");
            c.put(first,subtract);
            h.assertTrue(WirePath.neighbor(c.level,c.start,Direction.SOUTH)==null,"Equality allowed in subtract");
            c.wire(first.east());
            c.put(first.east(2),Blocks.REDSTONE_BLOCK.defaultBlockState());
            c.put(second,compare);
            c.put(second.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.assertTrue(c.power(first.east())==15 && WirePath.neighbor(c.level,c.start,Direction.SOUTH)==null,"Side source");
            c.level.removeBlock(first.east(2),false);
            c.wire(first.east(2));
            c.put(first.east(3),Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.assertTrue(c.power(first.east())==14 && WirePath.neighbor(c.level,c.start,Direction.SOUTH)==null,
                    "Second comparator reset 15 minus 14 to full");
            c.level.removeBlock(second.west(),false);
            for(int i=1;i<=16;i++) {
                c.drive(pulse,0,1,false);
                if (i==4 || i==10) h.assertTrue(pulse.delayRemaining()==2,"Comparator delay at "+i);
            }
            h.assertTrue(pulse.blockPosition().equals(c.start.south(3)) && WirePulsePower.supplies(c.level,c.start.south(3)),
                    "Positive difference did not pass");
            c.recover(actor,pulse);
            AboveTheMemeMod.LOGGER.info("WIRE_COMPARE_PASS compare15=15 subtract15=0 subtract14=1 nextSide15=blocked nextSide0=pass delay=2,2");
        });
    }

    @GameTest(template="arena",batch="knife_wire_chain",timeoutTicks=120)
    public static void heldKeyStopsAfterOneDustRingAndReleaseRestarts(GameTestHelper h) {
        circuit(h,c->{
            c.level.removeBlock(c.start.south(3),false);
            for(int i=0;i<=2;i++) c.wire(c.start.east(2).south(i));
            c.wire(c.start.east());
            c.wire(c.start.south(2).east());
            var actor=c.actor();
            c.learn(actor);
            var pulse=c.enter(actor);
            actor.setYRot(0);
            for(int i=0;i<64;i++) {
                c.drive(pulse,0,1,false);
                if (i==15) h.assertTrue(pulse.blockPosition().equals(c.start.south(2).east(2)),"Did not follow ring");
            }
            h.assertTrue(pulse.blockPosition().equals(c.start) && WirePulsePower.supplies(c.level,c.start),"Ring did not stop");
            c.drive(pulse,0,0,false);
            for(int i=0;i<4;i++) c.drive(pulse,0,1,false);
            h.assertTrue(pulse.blockPosition().equals(c.start.south()),"Release did not restart");
            c.recover(actor,pulse);
            AboveTheMemeMod.LOGGER.info("WIRE_RING_PASS steps=8 stop=true release=restart");
        });
    }

    @GameTest(template="arena",batch="knife_wire_pulse",timeoutTicks=120)
    public static void realDustLampTurnsOffOnEdgeAndOnSever(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var c=new Circuit(h);
            var actor=c.actor();
            boolean scheduled=false;
            try {
                h.assertTrue(!c.click(actor) && !actor.isPassenger(),"An untrained player entered the circuit");
                c.learn(actor);
                actor.setItemInHand(MAIN_HAND,new ItemStack(Items.STICK));
                h.assertTrue(!c.click(actor) && !actor.isPassenger(),"Occupied hand forced a transformation");
                actor.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                var pulse=c.enter(actor);
                int output=c.power(c.start.south(4));
                h.assertTrue(c.lit() && output>0,"Pulse did not power a distant vanilla lamp, output="+output);
                for (int k=0;k<9;k++) {
                    c.drive(pulse,0,0,true);
                    h.assertTrue(!pulse.powered() && c.power(c.start.south(4))==0,
                            "Held jump toggled repeatedly or mobile source masked power-off at tick "+k);
                }
                c.drive(pulse,0,0,false);
                // A vanilla lamp schedules a four-tick turn-off. Test the real block tick.
                h.runAfterDelay(7,()->{
                    boolean secondScheduled=false;
                    try {
                        h.assertTrue(!c.lit() && actor.getVehicle()==pulse,"Off lamp or rider did not survive actual server ticks");
                        c.drive(pulse,0,0,true);
                        h.assertTrue(pulse.powered() && c.lit() && c.power(c.start.south(4))==output,
                                "Second jump edge did not restore native power");
                        c.recover(actor,pulse);
                        h.runAfterDelay(7,()->{
                            try {
                                h.assertTrue(!c.lit() && c.power(c.start.south(4))==0
                                                && !BlockMechanicManager.isDynamicRedstonePos(c.level,c.start),
                                        "Panel recovery left phantom power");
                                AboveTheMemeMod.LOGGER.info("WIRE_LAMP_PASS output={} held=9 lamp=on,off,on,off recovered=1",output);
                            } finally {
                                c.close();
                            }
                            h.succeed();
                        });
                        secondScheduled=true;
                    } finally {
                        if (!secondScheduled) c.close();
                    }
                });
                scheduled=true;
            } finally {
                if (!scheduled) c.close();
            }
        });
    }

    @GameTest(template="arena",batch="knife_wire_pulse",timeoutTicks=120)
    public static void directedBranchStopsAtGapAndBrokenWireEjects(GameTestHelper h) {
        circuit(h,c->{
            var branch=c.start.south(2);
            c.wire(branch.east());
            c.wire(branch.east(2));
            c.wire(branch.east(4));
            var actor=c.actor();
            c.learn(actor);
            var pulse=c.enter(actor);
            c.move(pulse,c.start.south(),Direction.SOUTH);
            c.move(pulse,branch,Direction.SOUTH);
            c.move(pulse,branch.east(),Direction.EAST);
            c.move(pulse,branch.east(2),Direction.EAST);
            for (int i=0;i<12;i++) c.drive(pulse,0,1,false);
            h.assertTrue(pulse.blockPosition().equals(branch.east(2)) && c.power(branch.east(4))==0,
                    "Input crossed a gap or leaked power to isolated dust");
            c.level.removeBlock(branch.east(2),false);
            if (!pulse.isRemoved()) pulse.tick();
            h.assertTrue(!actor.isPassenger() && pulse.isRemoved() && actor.getBbHeight()>1.5f
                            && c.level.noCollision(actor,actor.getBoundingBox()),"Broken wire stranded a rider");
            c.recover(actor,pulse);
            h.assertTrue(c.power(branch)==0 && !BlockMechanicManager.isDynamicRedstonePos(c.level,branch.east(2)),
                    "Disconnected branch retained power after cut");
            AboveTheMemeMod.LOGGER.info("WIRE_ROUTE_PASS turn=east gap=blocked broken=exit restored=1");
        });
    }

    @GameTest(template="arena",batch="knife_wire_pulse",timeoutTicks=120)
    public static void sharedDustKeepsOtherRiderPower(GameTestHelper h) {
        circuit(h,c->{
            var first=c.actor();
            var second=c.actor();
            c.learn(first);
            c.learn(second);
            var a=c.enter(first);
            var b=c.enter(second);
            h.assertTrue(a!=b && c.power(c.start.south(4))>0,"Two passengers lost independent pulses");
            c.recover(first,a);
            h.assertTrue(second.getVehicle()==b && b.powered() && c.power(c.start.south(4))>0,
                    "First player's departure killed the second player's signal");
            c.wire(c.start.north());
            c.put(c.start.north(2),Blocks.REDSTONE_BLOCK.defaultBlockState());
            c.recover(second,b);
            h.assertTrue(!WirePulsePower.supplies(c.level,c.start) && c.power(c.start)==14 && c.power(c.start.south(4))==10,
                    "Leaving the circuit suppressed a separate vanilla source or failed to restore its strength");
            c.level.removeBlock(c.start.north(2),false);
            h.assertTrue(!BlockMechanicManager.isDynamicRedstonePos(c.level,c.start) && c.power(c.start.south(4))==0,
                    "Last departure left a phantom circuit");
            AboveTheMemeMod.LOGGER.info("WIRE_SHARED_PASS sameCell=2 retained=1 external=14 final=0");
        });
    }

    @GameTest(template="arena",batch="knife_wire_pulse",timeoutTicks=120)
    public static void playerInputFollowsStepsAndElbowButNotRemovedDestination(GameTestHelper h) {
        circuit(h,c->{
            var base=c.start.south();
            var top=base.east().above();
            var far=base.east(2);
            var bend=far.south();
            c.wire(far);
            c.wire(top);
            c.wire(bend);
            c.wire(bend.south());
            var actor=c.actor();
            c.learn(actor);
            var pulse=c.enter(actor);
            c.move(pulse,base,Direction.SOUTH);
            for (var goal:List.of(top,far,bend)) {
                // Looking south, positive strafe means east. Hold the same key through the elbow.
                for (int tick=0;tick<WirePath.STEP_TICKS;tick++) c.drive(pulse,1,0,false);
                h.assertTrue(pulse.blockPosition().equals(goal) && actor.blockPosition().equals(goal)
                                && WirePulsePower.supplies(c.level,goal) && c.power(goal)==15,
                        "Player input did not traverse "+goal+" actual="+pulse.position()+" actor="+actor.position());
            }
            h.assertTrue(pulse.heading()==Direction.SOUTH,"Held direction did not round the elbow");
            c.drive(pulse,0,1,false);
            h.assertTrue(pulse.getZ()>bend.getZ()+.5,"No movement toward next node");
            c.level.removeBlock(bend.south(),false);
            c.drive(pulse,0,1,false);
            h.assertTrue(Math.abs(pulse.getZ()-bend.getZ()-.5)<.01 && WirePulsePower.supplies(c.level,bend)
                            && !WirePulsePower.supplies(c.level,bend.south()),"Mid-edge break displaced a rider");
            actor.setPlayerInput(0,0,false,true);
            pulse.tick();
            actor.setShiftKeyDown(false);
            h.assertTrue(!actor.isPassenger() && pulse.isRemoved() && !WirePulsePower.supplies(c.level,bend),
                    "Vanilla sneak input did not release the pulse");
            c.recover(actor,pulse);
            AboveTheMemeMod.LOGGER.info("WIRE_STEPS_PASS input=serverPlayer up=1 down=1 elbow=1 midBreak=1 sneak=1");
        });
    }

    @GameTest(template="arena",batch="knife_wire_pulse",timeoutTicks=120)
    public static void repeaterTraversesOnlyForwardAndHoldsItsRealDelay(GameTestHelper h) {
        circuit(h,c->{
            var relay=c.start.south();
            var far=c.start.south(2);
            var south=Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING,Direction.NORTH);
            c.put(relay,south);
            var actor=c.actor();
            c.learn(actor);
            var pulse=c.enter(actor);
            for (int delay=1;delay<=4;delay++) {
                // Flip the repeater after each run. The same rider alternates between the two endpoints.
                boolean outbound=delay%2==1;
                var direction=outbound ? Direction.SOUTH : Direction.NORTH;
                var from=outbound ? c.start : far;
                var to=outbound ? far : c.start;
                actor.setYRot(direction.toYRot());
                c.put(relay,south.setValue(RepeaterBlock.FACING,direction.getOpposite()).setValue(RepeaterBlock.DELAY,delay));
                int duration=8+2*delay;
                for (int elapsed=1;elapsed<=duration;elapsed++) {
                    c.drive(pulse,0,1,false);
                    if (elapsed>=4 && elapsed<=4+2*delay)
                        h.assertTrue(Math.abs(pulse.getZ()-relay.getZ()-.5)<.01 && actor.blockPosition().equals(relay),
                                "Did not pause on repeater delay="+delay+" elapsed="+elapsed+" at "+pulse.position());
                    h.assertTrue(WirePulsePower.supplies(c.level,from)==(elapsed<duration)
                                    && WirePulsePower.supplies(c.level,to)==(elapsed==duration),
                            "Unexpected relay arrival delay="+delay+" elapsed="+elapsed+" at "+pulse.position());
                }
                h.assertTrue(pulse.blockPosition().equals(to) && c.power(to)==15,"No power at relay output "+to);
                actor.setYRot(direction.getOpposite().toYRot());
                for (int i=0;i<duration;i++) c.drive(pulse,0,1,false);
                h.assertTrue(Math.abs(pulse.getZ()-to.getZ()-.5)<.01,"Reverse travel through a diode");
            }

            c.put(relay,south.setValue(RepeaterBlock.DELAY,4));
            var lock=relay.east();
            c.put(lock.below(),Blocks.STONE.defaultBlockState());
            c.put(lock.east(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            c.put(lock,Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING,Direction.EAST)
                    .setValue(RepeaterBlock.POWERED,true));
            h.assertTrue(c.level.getBlockState(relay).getValue(RepeaterBlock.LOCKED),"Side repeater did not lock the diode");
            for (int i=0;i<17;i++) c.drive(pulse,0,1,false);
            h.assertTrue(pulse.blockPosition().equals(c.start),"Passed a locked repeater");
            c.level.removeBlock(lock,false);
            h.assertTrue(!c.level.getBlockState(relay).getValue(RepeaterBlock.LOCKED),"Side lock did not release");
            for (int i=0;i<7;i++) c.drive(pulse,0,1,false);
            h.assertTrue(pulse.blockPosition().equals(relay),"The unlocked repeater did not admit the rider");
            c.level.removeBlock(relay,false);
            c.drive(pulse,0,1,false);
            h.assertTrue(Math.abs(pulse.getZ()-c.start.getZ()-.5)<.01 && WirePulsePower.supplies(c.level,c.start)
                            && !WirePulsePower.supplies(c.level,far),"Broken repeater did not return to source");

            c.put(relay,south);
            var row=BlockMechanicManager.collectBlockEntries(c.level,relay).stream()
                    .filter(r->!r.severed() && "redstone".equals(r.keyId())
                            && r.traitBit()==BlockMechanicManager.BLOCK_SPECIAL).findFirst().orElseThrow();
            c.paper(actor,new SeverTraitRequestPacket(MODE_BLOCK,-1,relay,row.kind(),row.traitBit(),row.keyId(),0));
            for (int i=0;i<12;i++) c.drive(pulse,0,1,false);
            h.assertTrue(BlockMechanicManager.hasFlag(c.level,relay,BlockMechanicManager.BLOCK_SPECIAL)
                            && pulse.blockPosition().equals(c.start),"Passed a repeater stripped of its redstone law");
            c.recover(actor,pulse);
            AboveTheMemeMod.LOGGER.info("WIRE_REPEATER_PASS ticks=10,12,14,16 reverse=0 locked=0 severed=0 midBreak=return");
        });
    }

    @GameTest(template="arena",batch="knife_wire_pulse",timeoutTicks=120)
    public static void lowTunnelReturnsRiderToSafeStandingRoom(GameTestHelper h) {
        circuit(h,c->{
            for (int i=1;i<=3;i++) c.put(c.start.south(i).above(),Blocks.STONE.defaultBlockState());
            var actor=c.actor();
            c.learn(actor);
            var pulse=c.enter(actor);
            c.move(pulse,c.start.south(),Direction.SOUTH);
            c.move(pulse,c.start.south(2),Direction.SOUTH);
            h.assertTrue(actor.getBbHeight()<.35f && c.level.noCollision(actor,actor.getBoundingBox()),
                    "Wire form collided with a one-block-high tunnel");
            c.exit(actor,pulse);
            h.assertTrue(EntityBlockMiningHandler.hasBlockSpecial(actor,"redstone"),"Dismount consumed a permanent law");
            BlockPos safe=c.start.west(3);
            actor.moveTo(safe.getX()+.5,safe.getY(),safe.getZ()+.5,0,0);
            c.mobileTick(actor);
            h.assertTrue(BlockMechanicManager.isDynamicRedstonePos(c.level,safe)
                            && !BlockMechanicManager.isDynamicRedstonePos(c.level,c.start.south(2))
                            && c.power(c.start.south(4))==0,
                    "Leaving wire form lost mobile power or left the tunnel powered");
            c.recover(actor,pulse);
            AboveTheMemeMod.LOGGER.info("WIRE_TUNNEL_PASS standingRoom=1 mobileAfterExit=1 final=0");
        });
    }
}
