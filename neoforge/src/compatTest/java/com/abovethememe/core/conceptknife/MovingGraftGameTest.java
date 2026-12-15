package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class MovingGraftGameTest {
    @GameTest(template="arena",batch="moving_grafts",timeoutTicks=160)
    public static void chests(GameTestHelper h) {
        ready(h,()->MovingGraftGameTestCases.chests(h));
    }
    @GameTest(template="arena",batch="moving_grafts",timeoutTicks=160)
    public static void blocked(GameTestHelper h) {
        ready(h,()->MovingGraftGameTestCases.blocked(h));
    }
    @GameTest(template="arena",batch="moving_grafts",timeoutTicks=160)
    public static void signal(GameTestHelper h) {
        ready(h,()->MovingGraftGameTestCases.signal(h));
    }
    @GameTest(template="arena",batch="moving_grafts",timeoutTicks=160)
    public static void limit(GameTestHelper h) {
        ready(h,()->MovingGraftGameTestCases.limit(h));
    }
    @GameTest(template="arena",batch="moving_grafts",timeoutTicks=160)
    public static void stickySides(GameTestHelper h) {
        ready(h,()->MovingGraftGameTestCases.stickySides(h));
    }
    @GameTest(template="arena",batch="moving_grafts",timeoutTicks=160)
    public static void shortPulse(GameTestHelper h) {
        ready(h,()->MovingGraftGameTestCases.shortPulse(h));
    }
    @GameTest(template="arena",batch="moving_grafts",timeoutTicks=160)
    public static void route(GameTestHelper h) {
        ready(h,()->MovingGraftGameTestCases.route(h));
    }
    @GameTest(template="arena",batch="moving_grafts",timeoutTicks=160)
    public static void anchors(GameTestHelper h) {
        ready(h,()->MovingGraftGameTestCases.anchors(h));
    }
    @GameTest(template="arena",batch="moving_grafts",timeoutTicks=160)
    public static void pending(GameTestHelper h) {
        ready(h,()->MovingGraftGameTestCases.pending(h));
    }
}
