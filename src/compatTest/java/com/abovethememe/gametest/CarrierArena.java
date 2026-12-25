package com.abovethememe.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** A placed template may be readable before its chunks expose newly spawned entities to queries. */
public final class CarrierArena {
    private CarrierArena() {}

    @FunctionalInterface
    interface Scenario {
        void run() throws ReflectiveOperationException;
    }

    static void whenTracking(GameTestHelper helper, Scenario scenario) {
        whenTracked(helper, () -> {
            try {
                scenario.run();
            } catch (ReflectiveOperationException error) {
                throw new AssertionError("Failed to invoke the mod's original callback", error);
            }
        }, helper.absolutePos(new BlockPos(0,2,0)), helper.absolutePos(new BlockPos(0,2,11)),
                helper.absolutePos(new BlockPos(11,2,0)), helper.absolutePos(new BlockPos(11,2,11)));
    }

    public static void whenTracked(GameTestHelper helper, Runnable scenario, BlockPos... positions) {
        // A callback which queues more GameTest steps can be visited twice by the tick iterator.
        // Never start a second scenario for the same arena.
        var started = new java.util.concurrent.atomic.AtomicBoolean();
        await(helper, () -> {
            if (started.compareAndSet(false,true)) scenario.run();
        }, positions);
    }

    private static void await(GameTestHelper helper, Runnable scenario, BlockPos[] positions) {
        // Queue all corners together. One forced chunk from the game test may not
        // cover the far edge of the structure, especially at random spawn offsets.
        var world = helper.getLevel();
        BlockPos waiting = null;
        for (BlockPos pos : positions) {
            if (world.isPositionEntityTicking(pos)) continue;
            world.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(pos), 3, pos);
            world.getChunkAt(pos);
            waiting = pos;
        }
        if (waiting == null) scenario.run();
        else if (helper.getTick() >= 60) helper.fail("Arena not entity-ticking at " + waiting);
        else helper.runAfterDelay(1, () -> await(helper, scenario, positions));
    }
}
