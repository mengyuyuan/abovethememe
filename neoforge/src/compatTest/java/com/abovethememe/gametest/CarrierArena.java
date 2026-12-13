package com.abovethememe.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

/** A placed template may be readable before its chunks expose newly spawned entities to queries. */
final class CarrierArena {
    private CarrierArena() {}

    @FunctionalInterface
    interface Scenario {
        void run() throws ReflectiveOperationException;
    }

    static void whenTracking(GameTestHelper helper, Scenario scenario) {
        BlockPos waiting = null;
        for (int x : new int[]{0, 11}) for (int z : new int[]{0, 11}) {
            BlockPos pos = helper.absolutePos(new BlockPos(x, 2, z));
            if (!helper.getLevel().isPositionEntityTicking(pos)) {
                var chunk = new net.minecraft.world.level.ChunkPos(pos);
                helper.getLevel().getChunkSource().addRegionTicket(
                        net.minecraft.server.level.TicketType.PORTAL, chunk, 3, pos, true);
                helper.getLevel().getChunk(chunk.x, chunk.z);
                waiting = pos;
            }
        }
        if (waiting != null) {
            if (helper.getTick() >= 60) helper.fail("Arena not entity-ticking at " + waiting);
            else helper.runAfterDelay(1, () -> whenTracking(helper, scenario));
            return;
        }
        // No retry once a source, attack or active block has been created.
        try {
            scenario.run();
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Failed to invoke the mod's original callback", error);
        }
    }
}
