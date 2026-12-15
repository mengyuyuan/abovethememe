package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ActorSurfaceGameTest {
    @GameTest(template="arena",batch="actor_surface",timeoutTicks=160)
    public static void five(GameTestHelper h) {
        ready(h,()->ActorSurfaceGameTestCases.five(h));
    }
    @GameTest(template="arena",batch="actor_surface",timeoutTicks=160)
    public static void both(GameTestHelper h) {
        ready(h,()->ActorSurfaceGameTestCases.both(h));
    }
    @GameTest(template="arena",batch="actor_surface",timeoutTicks=160)
    public static void source(GameTestHelper h) {
        ready(h,()->ActorSurfaceGameTestCases.source(h));
    }
}
