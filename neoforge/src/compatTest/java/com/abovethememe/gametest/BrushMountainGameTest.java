package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.MountainSite;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrushMountainGameTest {
    @GameTest(template="arena", batch="brush_mountain", timeoutTicks=100)
    public static void landingTracksShallowWaterAndSkipsAirAboveTheShore(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "Peak"));
            BlockPos bed = h.absolutePos(new BlockPos(5, 2, 5));
            var eye = Vec3.atCenterOf(bed.above(4));
            var down = new Vec3(0,-1,0);
            var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
            var water = net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
            var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            level.setBlock(bed.below(),stone,18);
            level.setBlock(bed,water,18);
            level.setBlock(bed.above(),water,18);
            for (int i=2; i<=4; i++) level.setBlock(bed.above(i),air,18);
            var wet = MountainSite.locate(level,player,eye,down,10);
            h.assertTrue(wet.equals(bed),"lost underwater foundation");
            float depth = MountainSite.waterDepth(level, wet);
            h.assertTrue(depth>1.8f && depth<2.01f,"crest should be at the surface");
            level.setBlock(bed.above(),stone,18);
            var dry = MountainSite.locate(level,player,eye,down,10);
            h.assertTrue(dry.equals(bed.above(2)) && MountainSite.waterDepth(level,dry)==0,
                    "water under the bank cannot trigger a surface wave");
            h.succeed();
        });
    }
}
