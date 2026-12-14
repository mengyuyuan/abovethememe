package com.abovethememe.core.impostor;

import com.abovethememe.entity.ImpostorEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.phys.Vec3;

/** Shared three-role regression test. The live multiplayer run also exercises navigation and event hooks. */
public final class DoorScenarioGameTest {
    private DoorScenarioGameTest() {}

    public static void run(GameTestHelper h, ServerPlayer subject, ServerPlayer guard, ServerPlayer guide,
                           ImpostorEntity imp) {
        var level = h.getLevel();
        BlockPos door = h.absolutePos(new BlockPos(4,2,4));
        Vec3 origin = Vec3.atBottomCenterOf(door);
        for (int x=-2; x<=2; x++) for (int z=-2; z<=4; z++)
            level.setBlockAndUpdate(door.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        imp.moveTo(origin.add(0,0,4));
        guard.moveTo(origin.add(-2,0,-1));
        guide.moveTo(origin.add(2,0,1));
        var open = Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.OPEN,true)
                .setValue(FenceGateBlock.FACING,Direction.NORTH);
        ImpostorManager.recordPlayerActivity(subject.getUUID(),ImpostorManager.PlayerActivityKind.MINING,
                level.getGameTime(),door);
        ImpostorMemory.observe(imp,subject);
        h.assertTrue(ImpostorMemory.disguise(imp,subject,"Moss")==null,"Inferred work seen only in a log");
        // One clean observation, a wall during the click, a third-party close, then another clean observation.
        for (int i=0; i<4*20; i++) {
            int tick=i;
            h.runAfterDelay(i+1,()->{
                int round = tick/20, k = tick%20;
                imp.setYRot(180);
                imp.setYHeadRot(180);
                if (k==0) level.setBlockAndUpdate(door,open);
                if (k==4 && round==1) level.setBlockAndUpdate(door.south(2).above(),Blocks.STONE.defaultBlockState());
                if (k==6) level.removeBlock(door.south(2).above(),false);
                double z = k<3 ? -.3+.47*k : k<17 ? 1.17 : 2;
                subject.moveTo(origin.x,origin.y,origin.z+z,k<3?0:180,k<3?0:28);
                if (k==5) {
                    DoorHabit.clicked(round==2?guide:subject,door,open);
                    level.setBlockAndUpdate(door,open.setValue(FenceGateBlock.OPEN,false));
                }
                DoorHabit.observe(subject);
                if (k!=19) return;
                level.removeBlock(door,false);
                imp.setOnGround(true); // Fixture uses a stationary no-AI witness on the stone floor.
                boolean acted = DoorHabit.of(level,imp).replay(level,imp,guard);
                h.assertTrue(acted==(round==3),"Wrong learning threshold after round "+round);
                if (round==3) {
                    // Guard stays at the original opening. The guide takes a parallel passage.
                    DoorHabit.forget(imp);
                    imp.getNavigation().stop();
                    level.setBlockAndUpdate(door,Blocks.STONE.defaultBlockState());
                    BlockPos detour = door.offset(2,0,2);
                    level.setBlockAndUpdate(detour,open);
                    guide.moveTo(Vec3.atBottomCenterOf(detour.south()));
                    h.assertFalse(DoorHabit.of(level,imp).replay(level,imp,guard),
                            "A sealed doorway or unseen replacement became a destination");
                    guide.moveTo(Vec3.atBottomCenterOf(detour));
                    h.assertTrue(DoorHabit.of(level,imp).replay(level,imp,guide)
                                    && detour.south().equals(imp.getNavigation().getTargetPos()),
                            "Did not follow the guide to the matching doorway");
                    guide.moveTo(Vec3.atBottomCenterOf(detour.north()));
                    h.assertTrue(DoorHabit.of(level,imp).replay(level,imp,guide),"Lost the detour on exit");
                    DoorHabit.clear();
                    level.removeBlock(door,false);
                    h.assertFalse(DoorHabit.of(level,imp).replay(level,imp,guard),"A session survived shutdown");
                    imp.discard();
                    h.succeed();
                }
            });
        }
    }
}
