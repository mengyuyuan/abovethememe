package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public class BlockFootstepsGameTest {
    private static Mob visitor(GameTestHelper h, EntityType<? extends Mob> type, BlockPos floor) {
        Mob mob = type.create(h.getLevel());
        mob.moveTo(floor.getX() + .5, floor.getY() + 1, floor.getZ() + .5, 0, 0);
        mob.setNoAi(true);
        mob.setOnGround(true);
        h.getLevel().addFreshEntity(mob);
        return mob;
    }

    @GameTest(template = "arena", batch = "ink_footstep")
    public static void onlyThePigThatStepsOnTheBlockIsStruck(GameTestHelper h) {
        var level = h.getLevel();
        var data = AuthorManuscriptWorldData.get(level.getServer());
        var floor = h.absolutePos(new BlockPos(3, 2, 3));
        var area = new AABB(floor).inflate(7);
        var writer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "InkWalker"));
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        var ann = AuthorBlockAnnotationManager.annotateBlock(level, floor, "SCRIPT_TRIGGER", "猪踩在上面的时候落雷", writer);
        // Round-trip the existing annotation format. The writer need not be online.
        data.putBlockAnnotation(AuthorManuscriptWorldData.BlockAnnotation.fromTag(ann.toTag()));
        try {
            var decoy = visitor(h, EntityType.PIG, floor.south(4));
            writer.moveTo(floor.getX() + .5, floor.getY() + 1, floor.getZ() + .5, 0, 0);
            AuthorBlockAnnotationManager.handleWalkOnBlock(level, floor, writer);
            var cow = visitor(h, EntityType.COW, floor);
            var pig = visitor(h, EntityType.PIG, floor);
            pig.setOnGround(false);
            BlockFootsteps.tick(level, data);
            h.assertTrue(level.getEntitiesOfClass(LightningBolt.class, area).isEmpty(),
                    "A player, cow, hovering pig or nearby pig activated a pig-only script");
            cow.discard();
            pig.setOnGround(true);
            BlockFootsteps.tick(level, data);
            BlockFootsteps.tick(level, data);
            var bolts = level.getEntitiesOfClass(LightningBolt.class, area);
            h.assertTrue(bolts.size() == 1 && bolts.get(0).distanceToSqr(pig) < .001, "Bolt missed or repeated");
            bolts.forEach(LightningBolt::discard);
            pig.discard();
            decoy.discard();
            h.succeed();
        } finally {
            data.removeBlockAnnotation(ann.dim(), floor);
        }
    }
}
