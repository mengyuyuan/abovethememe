package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.CalligraphyDeathLedger;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrushRebirthGameTest {
    @GameTest(template="arena", batch="brush_rebirth", timeoutTicks=100)
    public static void oneRecordAtTheBoundaryCanBeClaimedOnce(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var at = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5, 2, 5)));
            var cow = EntityType.COW.create(level);
            h.assertTrue(cow != null, "create snapshot");
            cow.moveTo(at);
            long now = System.currentTimeMillis();
            CalligraphyDeathLedger.recordDeath(level, cow, now);
            var id = cow.getUUID();
            var picked = CalligraphyDeathLedger.consumeEligibleDeaths(level, at, .1, now, 32)
                    .stream().filter(r -> id.equals(r.recordId())).findFirst().orElseThrow();
            long last = now + 1_800_000L;
            var world = level.dimension().location();
            h.assertTrue(CalligraphyDeathLedger.isRecordEligible(picked, world,
                    at.x, at.y + 36, at.z, 36, last), "exactly 36 blocks and 30 minutes");
            h.assertTrue(!CalligraphyDeathLedger.isRecordEligible(picked, world,
                    at.x, at.y + 36.001, at.z, 36, last), "outside the sphere");
            h.assertTrue(!CalligraphyDeathLedger.isRecordEligible(picked, world,
                    at.x, at.y, at.z, 36, last + 1), "older by one millisecond");
            h.assertTrue(!CalligraphyDeathLedger.isRecordEligible(picked, world,
                    at.x, at.y, at.z, 36, now - 1), "future timestamp");
            h.assertTrue(CalligraphyDeathLedger.consumeEligibleDeaths(level, at, .1, now, 32)
                    .stream().noneMatch(r -> id.equals(r.recordId())), "a second writer stole the claim");
            var restored = CalligraphyDeathLedger.reconstructEntity(level, picked);
            h.assertTrue(restored != null && restored.isAlive() && restored.getType() == EntityType.COW
                    && !id.equals(restored.getUUID()), "did not create a new living cow");
            h.assertTrue(CalligraphyDeathLedger.reconstructEntity(level, picked) == null, "double spawn");
            h.assertTrue(CalligraphyDeathLedger.consumeEligibleDeaths(level, at, .1, now, 32)
                    .stream().noneMatch(r -> id.equals(r.recordId())), "consumed claim survived");
            restored.discard();
            h.succeed();
        });
    }
}
