package com.abovethememe.gametest;

import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.conceptknife.PistonParts;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class PistonPartsGameTest {
    private static final PistonParts RULES=new PistonParts();

    private static ServerPlayer user(GameTestHelper h,BlockPos at) {
        var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"PistonQA"));
        p.setGameMode(GameType.SURVIVAL);
        p.getAbilities().mayBuild=true;
        p.moveTo(at.getX()+.5,at.getY()+1,at.getZ()+1.5,0,0);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        return p;
    }

    private static ItemStack take(GameTestHelper h,Focus f,String part) {
        h.assertTrue(ConceptRules.entries(f).stream().anyMatch(r->r.keyId().equals("piston:"+part) && !r.severed()),
                "Missing live part "+part);
        var paper=RULES.cut(f,part);
        h.assertTrue(ConceptRules.key(paper).equals("piston:"+part) && RULES.cut(f,part).isEmpty(),"Duplicate part "+part);
        return paper;
    }

    private static void attach(GameTestHelper h,Focus f,ItemStack paper) {
        var stale=paper.copy();
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty() && !ConceptRules.apply(f,stale)
                && !stale.isEmpty(),"Lost or duplicated part "+ConceptRules.key(stale));
    }

    private static void cycle(GameTestHelper h,BlockPos plain,BlockPos sticky,boolean swapped,Runnable done) {
        var level=h.getLevel();
        var both=java.util.List.of(plain,sticky);
        for (var base:both) {
            level.setBlockAndUpdate(base.east(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(base.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        }
        h.runAfterDelay(7,()->{
            for (var base:both) {
                h.assertTrue(level.getBlockState(base.east(2)).is(Blocks.STONE)
                        && level.getBlockState(base.east()).is(Blocks.PISTON_HEAD),"Did not push stone");
                level.removeBlock(base.west(),false);
            }
            h.runAfterDelay(7,()->{
                for (var base:both) {
                    boolean pull=(base==plain)==swapped;
                    var state=level.getBlockState(base);
                    h.assertTrue(state.is(base==plain ? Blocks.PISTON : Blocks.STICKY_PISTON)
                            && state.getValue(PistonBaseBlock.FACING)==Direction.EAST
                            && !state.getValue(PistonBaseBlock.EXTENDED),"Changed base, facing or extended state");
                    h.assertTrue(level.getBlockState(base.east(pull ? 1 : 2)).is(Blocks.STONE)
                            && level.isEmptyBlock(base.east(pull ? 2 : 1)),"Wrong return by "+state+" swapped="+swapped);
                    level.removeBlock(base.east(pull ? 1 : 2),false);
                }
                done.run();
            });
        });
    }

    @GameTest(template="arena",batch="piston_parts",timeoutTicks=100)
    public static void swapPullAndReturnWithoutChangingTheBases(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var a=h.absolutePos(new BlockPos(4,3,3));
            var b=a.south(4);
            var p=user(h,a);
            h.getLevel().setBlockAndUpdate(a,Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING,Direction.EAST));
            h.getLevel().setBlockAndUpdate(b,Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING,Direction.EAST));
            var plain=ConceptRules.block(p,a);
            var sticky=ConceptRules.block(p,b);
            h.assertTrue(RULES.cut(plain,"pull").isEmpty(),"Plain base started sticky");
            attach(h,plain,take(h,sticky,"pull"));
            cycle(h,a,b,true,()->{
                attach(h,sticky,take(h,plain,"pull"));
                cycle(h,a,b,false,h::succeed);
            });
        });
    }

    @GameTest(template="arena",batch="piston_parts",timeoutTicks=85)
    public static void noPushStillAllowsEmptyStrokeAndReplacementIsFresh(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var a=h.absolutePos(new BlockPos(4,3,4));
            var level=h.getLevel();
            var focus=ConceptRules.block(user(h,a),a);
            var state=Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING,Direction.EAST);
            level.setBlockAndUpdate(a,state);
            var push=take(h,focus,"push");
            level.setBlockAndUpdate(a.east(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(a.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.runAfterDelay(5,()->{
                h.assertTrue(level.getBlockState(a.east()).is(Blocks.STONE) && level.isEmptyBlock(a.east(2)),
                        "Empty stroke still pushed a block");
                level.removeBlock(a.east(),false);
                h.runAfterDelay(6,()->{
                    h.assertTrue(level.getBlockState(a.east()).is(Blocks.PISTON_HEAD),"Did not extend into air");
                    level.removeBlock(a.west(),false);
                    h.runAfterDelay(6,()->{
                        attach(h,focus,push);
                        take(h,focus,"push");
                        level.removeBlock(a,false);
                        level.setBlockAndUpdate(a,state);
                        h.assertTrue(!RULES.cut(focus,"push").isEmpty(),"Replaced piston inherited missing part");
                        h.succeed();
                    });
                });
            });
        });
    }

    private static net.minecraft.world.entity.animal.Pig witness(GameTestHelper h,BlockPos pos) {
        var pig=h.spawn(net.minecraft.world.entity.EntityType.PIG,h.relativePos(pos));
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.moveTo(pos.getX()+.5,pos.getY()+.1,pos.getZ()+.5,0,0);
        return pig;
    }

    @GameTest(template="arena",batch="piston_parts",timeoutTicks=85)
    public static void takeHeadWithoutLosingCollisionAndGiveOnlyMotionToLid(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var a=h.absolutePos(new BlockPos(3,3,3));
            var b=a.south(4);
            var p=user(h,a);
            var level=h.getLevel();
            level.setBlockAndUpdate(a,Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING,Direction.EAST));
            level.setBlockAndUpdate(b,Blocks.CHEST.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.ChestBlock.FACING,Direction.EAST));
            var base=ConceptRules.block(p,a);
            var box=ConceptRules.block(p,b);
            attach(h,box,take(h,base,"head"));
            var push=take(h,base,"push");
            var sound=take(h,base,"sound");
            int data=PistonParts.eventData(level,a,Direction.EAST.get3DDataValue());
            h.assertTrue((data&7)==Direction.EAST.get3DDataValue() && (data&PistonParts.CHANGE_HEAD)!=0
                    && (data&PistonParts.CHANGE_SOUND)!=0 && (data&PistonParts.NO_PUSH)!=0,"Lost flags");
            var pushed=witness(h,a.east());
            var idle=witness(h,b.east());
            var start=idle.position();
            var chest=(ChestBlockEntity)level.getBlockEntity(b);
            chest.startOpen(p);
            level.setBlockAndUpdate(a.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.runAfterDelay(12,()->{
                h.assertTrue(level.getBlockState(a.east()).is(Blocks.PISTON_HEAD)
                        && pushed.getX()>a.getX()+2,"Motion cut changed real collision");
                h.assertTrue(level.isEmptyBlock(b.east()) && start.distanceToSqr(idle.position())<.001
                        && !level.hasNeighborSignal(b.east()),"Visual stroke displaced witness or powered neighbor");
                level.removeBlock(a.west(),false);
                chest.stopOpen(p);
                idle.discard();
                pushed.discard();
                h.runAfterDelay(7,()->{
                    attach(h,base,push);
                    attach(h,base,sound);
                    attach(h,box,take(h,base,"sound"));
                    level.setBlockAndUpdate(b.east(),Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(a.east(),Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(a.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
                    chest.startOpen(p);
                    h.runAfterDelay(12,()->{
                        h.assertTrue(level.getBlockState(a.east(2)).is(Blocks.STONE)
                                && level.getBlockState(b.east()).is(Blocks.STONE) && level.isEmptyBlock(b.east(2))
                                && level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                                    new net.minecraft.world.phys.AABB(b).inflate(2)).isEmpty(),"Visual moved stone, dropped loot or stopped real load");
                        level.removeBlock(a.west(),false);
                        chest.stopOpen(p);
                        h.runAfterDelay(7,()->{
                            attach(h,base,take(h,box,"head"));
                            attach(h,base,take(h,box,"sound"));
                            h.assertTrue(PistonParts.eventData(level,a,0)==0,"Lost native motion after return");
                            h.succeed();
                        });
                    });
                });
            });
        });
    }

    @GameTest(template="arena",batch="piston_parts",timeoutTicks=125)
    public static void onePullFromSkillThroughAnEggStickMealAndWall(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var at=h.absolutePos(new BlockPos(3,3,3));
            var base=at.north();
            var bird=at.south(2);
            var wall=at.south(4);
            var p=user(h,at);
            var level=h.getLevel();
            p.moveTo(at.getX()+.5,at.getY()-1.1,at.getZ()+.5,-90,0);
            p.setYHeadRot(-90);
            var origin=ConceptRules.block(p,base);
            var self=ConceptRules.self(p);
            var load=at.east(3);
            level.setBlockAndUpdate(base,Blocks.STICKY_PISTON.defaultBlockState());
            level.setBlockAndUpdate(load,Blocks.STONE.defaultBlockState());
            h.assertTrue(p.pick(4.5,1,false) instanceof net.minecraft.world.phys.BlockHitResult hit
                    && hit.getBlockPos().equals(load),"Fixture sight misses stone "+p.pick(4.5,1,false));
            attach(h,self,take(h,origin,"pull"));
            com.abovethememe.core.conceptknife.NativeMobMechanicEngine.castActiveSkill(p,false);
            h.runAfterDelay(6,()->{
                h.assertTrue(level.getBlockState(load.west()).is(Blocks.STONE) && level.isEmptyBlock(load),"G failed to pull");
                var chicken=h.spawn(net.minecraft.world.entity.EntityType.CHICKEN,h.relativePos(bird));
                chicken.setNoAi(true);
                chicken.setNoGravity(true);
                chicken.moveTo(bird.getX()+.5,bird.getY(),bird.getZ()+.5,-90,0);
                chicken.setYHeadRot(-90);
                var mob=ConceptRules.entity(p,chicken);
                attach(h,mob,take(h,self,"pull"));
                com.abovethememe.core.conceptknife.NativeMobMechanicEngine.castActiveSkill(p,false);
                level.setBlockAndUpdate(bird.east(2),Blocks.COBBLESTONE.defaultBlockState());
                chicken.eggTime=1;
                chicken.aiStep();
                h.runAfterDelay(6,()->{
                    h.assertTrue(level.getBlockState(load.west()).is(Blocks.STONE),"Former player host still active");
                    h.assertTrue(chicken.eggTime>1 && level.getBlockState(bird.east()).is(Blocks.COBBLESTONE)
                            && level.isEmptyBlock(bird.east(2)),"Actual laying failed to pull");
                    var stick=new ItemStack(net.minecraft.world.item.Items.STICK);
                    var tool=ConceptRules.item(p,com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM,stick);
                    p.setItemInHand(InteractionHand.MAIN_HAND,stick);
                    attach(h,tool,take(h,mob,"pull"));
                    level.removeBlock(bird.east(),false);
                    level.setBlockAndUpdate(bird.east(2),Blocks.COBBLESTONE.defaultBlockState());
                    chicken.eggTime=1;
                    chicken.aiStep();
                    h.assertTrue(stick.use(level,p,InteractionHand.MAIN_HAND).getResult().consumesAction(),"Stick use ignored");
                    h.runAfterDelay(6,()->{
                        h.assertTrue(level.isEmptyBlock(bird.east()) && level.getBlockState(load.west(2)).is(Blocks.STONE),
                                "Former chicken host fired or stick failed");
                        level.removeBlock(load.west(2),false);
                        level.setBlockAndUpdate(load,Blocks.STONE.defaultBlockState());
                        var apple=new ItemStack(net.minecraft.world.item.Items.APPLE);
                        var food=ConceptRules.item(p,com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM,apple);
                        attach(h,food,take(h,tool,"pull"));
                        stick.use(level,p,InteractionHand.MAIN_HAND);
                        p.setItemInHand(InteractionHand.MAIN_HAND,apple);
                        p.getFoodData().setFoodLevel(8);
                        apple.use(level,p,InteractionHand.MAIN_HAND);
                        apple.releaseUsing(level,p,22);
                        p.stopUsingItem();
                        h.assertTrue(level.getBlockState(load).is(Blocks.STONE) && apple.getCount()==1
                                && RULES.cut(self,"pull").isEmpty(),"Aborted meal fired or inherited");
                        apple.use(level,p,InteractionHand.MAIN_HAND);
                        apple.finishUsingItem(level,p);
                        p.stopUsingItem();
                        h.runAfterDelay(6,()->{
                            h.assertTrue(apple.isEmpty() && p.getFoodData().getFoodLevel()>8
                                    && level.getBlockState(load.west()).is(Blocks.STONE),"Finished meal did not pull once and feed");
                            level.setBlockAndUpdate(wall,Blocks.STONE_BRICKS.defaultBlockState());
                            level.setBlockAndUpdate(wall.east(2),Blocks.GOLD_BLOCK.defaultBlockState());
                            var surface=ConceptRules.block(p,wall).on(Direction.EAST);
                            var paper=take(h,self,"pull");
                            p.setItemInHand(InteractionHand.MAIN_HAND,paper);
                            ConceptRules.place(new net.minecraft.world.item.context.UseOnContext(p,InteractionHand.MAIN_HAND,
                                    new net.minecraft.world.phys.BlockHitResult(wall.getCenter(),Direction.EAST,wall,false)));
                            h.assertTrue(paper.isEmpty(),"Wall rejected paper");
                            level.setBlockAndUpdate(wall.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
                            h.runAfterDelay(6,()->{
                                h.assertTrue(level.isEmptyBlock(wall.east()),"Pull fired before falling edge");
                                level.removeBlock(wall.west(),false);
                                h.runAfterDelay(6,()->{
                                    h.assertTrue(level.getBlockState(wall.east()).is(Blocks.GOLD_BLOCK)
                                            && level.isEmptyBlock(wall.east(2)),"Wrong face or pull missed falling edge");
                                    attach(h,origin,take(h,surface,"pull"));
                                    level.removeBlock(wall.east(),false);
                                    level.setBlockAndUpdate(wall.east(2),Blocks.GOLD_BLOCK.defaultBlockState());
                                    level.setBlockAndUpdate(wall.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
                                    level.removeBlock(wall.west(),false);
                                    h.runAfterDelay(5,()->{
                                        h.assertTrue(level.isEmptyBlock(wall.east()) && PistonParts.eventData(level,base,0)==0,
                                                "Detached wall fired or origin not restored");
                                        System.out.println("PISTON_RELAY skill -> egg -> stick -> interrupted apple -> eat -> skill -> east wall -> restore");
                                        h.succeed();
                                    });
                                });
                            });
                        });
                    });
                });
            });
        });
    }

    @GameTest(template="arena",batch="piston_parts",timeoutTicks=85)
    public static void pushOnlyOnRisingEdgeAndKeepBlockedLoads(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var a=h.absolutePos(new BlockPos(4,3,3));
            var b=a.south(4);
            var p=user(h,a);
            var level=h.getLevel();
            level.setBlockAndUpdate(a,Blocks.PISTON.defaultBlockState());
            level.setBlockAndUpdate(b,Blocks.STONE_BRICKS.defaultBlockState());
            var base=ConceptRules.block(p,a);
            var wall=ConceptRules.block(p,b).on(Direction.EAST);
            attach(h,wall,take(h,base,"push"));
            level.setBlockAndUpdate(b.east(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(b.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.runAfterDelay(6,()->{
                h.assertTrue(level.getBlockState(b.east(2)).is(Blocks.STONE) && level.isEmptyBlock(b.east()),"No rising stroke");
                level.removeBlock(b.east(2),false);
                level.setBlockAndUpdate(b.east(),Blocks.COBBLESTONE.defaultBlockState());
                level.updateNeighborsAt(b.west(),Blocks.REDSTONE_BLOCK);
                h.runAfterDelay(6,()->{
                    h.assertTrue(level.isEmptyBlock(b.east(2)),"Steady power repeated");
                    level.removeBlock(b.west(),false);
                    level.setBlockAndUpdate(b.east(2),Blocks.OBSIDIAN.defaultBlockState());
                    level.setBlockAndUpdate(b.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
                    h.runAfterDelay(6,()->{
                        h.assertTrue(level.getBlockState(b.east()).is(Blocks.COBBLESTONE)
                                && level.getBlockState(b.east(2)).is(Blocks.OBSIDIAN),"Overwrote occupied target");
                        level.removeBlock(b.west(),false);
                        level.removeBlock(b.east(2),false);
                        level.setBlockAndUpdate(b.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
                        var part=take(h,wall,"push");
                        attach(h,wall,part);
                        h.runAfterDelay(5,()->{
                            h.assertTrue(level.isEmptyBlock(b.east(2)),"New attachment inherited an old pulse");
                            level.removeBlock(b.west(),false);
                            level.setBlockAndUpdate(b.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
                            h.runAfterDelay(6,()->{
                                h.assertTrue(level.getBlockState(b.east(2)).is(Blocks.COBBLESTONE),"Next real pulse lost");
                                attach(h,base,take(h,wall,"push"));
                                h.succeed();
                            });
                        });
                    });
                });
            });
        });
    }

    public static final class SoundProbe {
        final BlockPos chest,piston;
        int opens,closes,strokes;
        SoundProbe(BlockPos chest,BlockPos piston) { this.chest=chest; this.piston=piston; }
        @SubscribeEvent public void heard(PlayLevelSoundEvent.AtPosition e) {
            if (e.getSound()==null || !e.getSound().isBound()) return;
            var sound=e.getSound().value();
            if (sound!=SoundEvents.PISTON_EXTEND && sound!=SoundEvents.PISTON_CONTRACT) return;
            var at=BlockPos.containing(e.getPosition());
            if (at.equals(piston)) strokes++;
            if (!at.equals(chest)) return;
            if (sound==SoundEvents.PISTON_EXTEND) opens++;
            else closes++;
        }
    }

    @GameTest(template="arena",batch="piston_parts",timeoutTicks=85)
    public static void moveOnlySoundToALid(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var a=h.absolutePos(new BlockPos(4,3,3));
            var b=a.south(4);
            var p=user(h,a);
            var level=h.getLevel();
            level.setBlockAndUpdate(a,Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING,Direction.EAST));
            level.setBlockAndUpdate(b,Blocks.CHEST.defaultBlockState());
            var base=ConceptRules.block(p,a);
            var box=ConceptRules.block(p,b);
            attach(h,box,take(h,base,"sound"));
            var probe=new SoundProbe(b,a);
            MinecraftForge.EVENT_BUS.register(probe);
            var chest=(ChestBlockEntity)level.getBlockEntity(b);
            chest.startOpen(p);
            chest.stopOpen(p);
            level.setBlockAndUpdate(a.east(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(a.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.runAfterDelay(7,()->{
                level.removeBlock(a.west(),false);
                h.runAfterDelay(7,()->{
                    try {
                        h.assertTrue(probe.strokes==0 && probe.opens==1 && probe.closes==1
                                && level.getBlockState(a.east(2)).is(Blocks.STONE) && level.isEmptyBlock(b.east()),
                                "Sound or movement crossed hosts "+probe.strokes+"/"+probe.opens+"/"+probe.closes);
                        attach(h,base,take(h,box,"sound"));
                        chest.startOpen(p);
                        chest.stopOpen(p);
                        h.assertTrue(probe.opens==1 && probe.closes==1,"Removed sound still played");
                    } finally { MinecraftForge.EVENT_BUS.unregister(probe); }
                    h.succeed();
                });
            });
        });
    }
}
