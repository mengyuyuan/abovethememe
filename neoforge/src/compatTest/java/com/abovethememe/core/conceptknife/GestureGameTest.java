package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class GestureGameTest {

    @GameTest(template="arena",batch="gestures",timeoutTicks=100)
    public static void gestureParts(GameTestHelper h) {
        ready(h,()->new GestureGameTestCases(h).split());
    }

    @GameTest(template="arena",batch="gestures",timeoutTicks=100)
    public static void gestureIsolation(GameTestHelper h) {
        ready(h,()->new GestureGameTestCases(h).isolation());
    }

    @GameTest(template="arena",batch="gestures",timeoutTicks=100)
    public static void miningFlight(GameTestHelper h) {
        ready(h,()->new ContactGameTestCases(h,"mining").flight(true));
    }

    @GameTest(template="arena",batch="gestures",timeoutTicks=100)
    public static void leftClickRoute(GameTestHelper h) {
        ready(h,()->new HealingGameTestCases(h).carriers(true));
    }

}
