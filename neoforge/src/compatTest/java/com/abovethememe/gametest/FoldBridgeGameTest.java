package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.core.dayun.Flat2dPhysicsHandler;
import com.abovethememe.core.dayun.FoldBridge;
import com.abovethememe.network.Flat2dInputPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public class FoldBridgeGameTest {
    private static final class Span {
        final ServerPlayer scout;
        final ServerPlayer runner;
        final BlockPos a,b;
        final GameTestHelper h;
        final IFlat2dCapability cap;
        Span(GameTestHelper h) {
            this.h=h;
            scout=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"Glass"));
            scout.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.SPYGLASS));
            scout.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.PAPER));
            scout.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5,3,1))));
            scout.startUsingItem(InteractionHand.MAIN_HAND);
            h.assertTrue(scout.isScoping(),"Expected a real spyglass use");
            a=h.absolutePos(new BlockPos(5,2,4));
            b=h.absolutePos(new BlockPos(5,2,9));
            h.setBlock(5,2,4,Blocks.STONE);
            h.setBlock(5,2,9,Blocks.IRON_BLOCK);
            runner=KnifeRuleGameTest.actor(h);
            cap=Flat2dCapabilityProvider.get(runner).orElseThrow();
            cap.set2d(true);
            cap.setSurfaceMode(IFlat2dCapability.SurfaceMode.SURFACE_CLING);
            cap.setAttachedBlockPos(a);
            cap.setAttachedFace(Direction.UP);
            runner.refreshDimensions();
            edge(a,1);
            mark(a);
        }
        void mark(BlockPos at) {
            Vec3 target=Vec3.atCenterOf(at).add(0,.5,0).subtract(scout.getEyePosition());
            scout.setYRot(0);
            scout.setXRot((float)Math.toDegrees(Math.atan2(-target.y,target.z)));
            FoldBridge.mark(scout);
        }
        void edge(BlockPos pos,int dir) {
            runner.setPos(pos.getX()+.5,pos.getY()+1.01,pos.getZ()+.5+dir*.43);
        }
        void walk(BlockPos pos,int dir) {
            Flat2dPhysicsHandler.handleClientInput(runner,new Flat2dInputPacket(
                Flat2dInputPacket.Action.SURFACE_MOVE,Direction.UP.get3DDataValue(),pos,0,0,dir,0,1,0));
        }
        boolean cross() {
            Vec3 step=new Vec3(0,0,.24);
            return FoldBridge.cross(runner,cap,a,Direction.UP,step,runner.position().add(step));
        }
        void aim(int n) { h.runAfterDelay(n,()->FoldBridge.tick(scout)); }
        void align() {
            h.runAfterDelay(4,()->mark(b));
            for(int i=5;i<=12;i++) aim(i);
        }
        void done() {
            FoldBridge.cancel(scout);
            h.succeed();
        }
    }

    @GameTest(template="arena",batch="fold_bridge")
    public static void anotherPlayerCanWalkBothWaysOnlyAfterEightTicks(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var s=new Span(h);
            s.align();
            h.runAfterDelay(11,()->h.assertFalse(s.cross(),"Seven ticks must not open a bridge"));
            h.runAfterDelay(13,()->{
                s.scout.stopUsingItem();
                s.walk(s.a,1);
                h.assertTrue(s.cap.getAttachedBlockPos().equals(s.b) && s.runner.blockPosition().equals(s.b.above()),
                        "Runner did not reach B through normal surface input. Position "+s.runner.position());
                h.assertTrue(s.scout.getOffhandItem().is(Items.PAPER),"The paper is a sight, not a consumable");
            });
            h.runAfterDelay(21,()->{
                s.runner.getPersistentData().remove("abovethememe:flat2d_wrap_cd");
                s.edge(s.b,-1);
                s.walk(s.b,-1);
                h.assertTrue(s.cap.getAttachedBlockPos().equals(s.a) && s.runner.blockPosition().equals(s.a.above()),
                        "Reverse direction failed");
                s.done();
            });
        });
    }

    @GameTest(template="arena",batch="fold_bridge")
    public static void misalignmentBreaksStreakAndCancelInvalidatesTheBridge(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var s=new Span(h);
            h.runAfterDelay(4,()->s.mark(s.b));
            for(int i=5;i<=8;i++) s.aim(i);
            h.runAfterDelay(9,()->{s.scout.setYRot(12); FoldBridge.tick(s.scout);s.scout.setYRot(0);});
            for(int i=10;i<=16;i++) s.aim(i);
            h.runAfterDelay(17,()->{
                h.assertFalse(s.cross(),"Broken sight line retained partial progress");
                FoldBridge.tick(s.scout);
                FoldBridge.cancel(s.scout);
                h.assertFalse(s.cross(),"Canceled projection remained usable");
                s.done();
            });
        });
    }

    @GameTest(template="arena",batch="fold_bridge")
    public static void neverEnterABlockedLandingOrCrossAnInterveningWall(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var s=new Span(h);
            s.align();
            h.runAfterDelay(14,()->{
                h.setBlock(5,3,7,Blocks.STONE);
                h.assertFalse(s.cross(),"Paper crossed a solid wall");
                h.setBlock(5,3,7,Blocks.AIR);
                h.setBlock(5,3,9,Blocks.STONE);
                h.assertFalse(s.cross(),"Entered an obstructed landing");
                h.setBlock(5,3,9,Blocks.AIR);
                h.assertTrue(s.cross(),"Failed to cross a clear route");
                s.done();
            });
        });
    }

    @GameTest(template="arena",batch="fold_bridge")
    public static void removalOfTheDeckClosesBothEnds(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var s=new Span(h);
            s.align();
            h.runAfterDelay(14,()->{
                h.setBlock(5,2,9,Blocks.AIR);
                FoldBridge.tick(s.scout);
                h.setBlock(5,2,9,Blocks.IRON_BLOCK);
                h.assertFalse(s.cross(),"Rebuilding a broken end revived an old bridge");
                s.done();
            });
        });
    }
}
