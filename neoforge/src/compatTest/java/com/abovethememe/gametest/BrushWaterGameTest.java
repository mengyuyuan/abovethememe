package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.OceanPassage;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrushWaterGameTest {
    @GameTest(template="arena", batch="brush_water_pose", timeoutTicks=100)
    public static void driftKeepsHeadingWithoutTeleportSpeed(GameTestHelper h) {
        Vec3 slow = OceanPassage.horizontal(new Vec3(-.12, -4, .06));
        h.assertTrue(slow.equals(new Vec3(-.12, 0, .06)), "lost the incoming horizontal vector");
        Vec3 fast = OceanPassage.horizontal(new Vec3(60, 0, -80));
        h.assertTrue(fast.length() <= .600001 && fast.x > 0 && Math.abs(fast.z / fast.x + 4. / 3.) < .00001,
                "speed cap changed the heading");
        h.assertTrue(OceanPassage.horizontal(new Vec3(Double.NaN, 0, 1)).lengthSqr() == 0, "invalid motion");
        h.succeed();
    }

    @GameTest(template="arena", batch="brush_water_pose", timeoutTicks=100)
    public static void landingChecksTheWholeBodyAndLeavesWallsIntact(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var feet = h.absolutePos(new BlockPos(6, 2, 6));
            var body = EntityType.ARMOR_STAND.create(level);
            h.assertTrue(body != null, "create standing body");
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                level.setBlockAndUpdate(feet.offset(x, -1, z), Blocks.STONE.defaultBlockState());
            }
            Vec3 origin = Vec3.atBottomCenterOf(feet).add(.07, 0, -.09);
            h.assertTrue(OceanPassage.landing(level, body, origin, 0).orElseThrow().equals(origin),
                    "open origin was rounded or moved");
            level.setBlockAndUpdate(feet.above(), Blocks.STONE_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(feet.north().below(), Blocks.MAGMA_BLOCK.defaultBlockState());
            Vec3 back = OceanPassage.landing(level, body, origin, 0).orElseThrow();
            h.assertTrue(back.distanceToSqr(origin) < 2 && !BlockPos.containing(back).equals(feet.north())
                    && level.noCollision(body, body.getDimensions(body.getPose()).makeBoundingBox(back)),
                    "returned into a low ceiling or onto magma");
            h.assertTrue(level.getBlockState(feet.above()).is(Blocks.STONE_BRICKS), "changed the obstruction");
            h.succeed();
        });
    }
}
