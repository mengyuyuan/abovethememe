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
