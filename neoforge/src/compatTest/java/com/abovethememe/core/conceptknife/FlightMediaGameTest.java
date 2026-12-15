package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class FlightMediaGameTest {
    @GameTest(template="arena",batch="flight_media",timeoutTicks=100)
    public static void snapshot(GameTestHelper h) {
        ready(h,()->new FlightMediaGameTestCases(h,"snapshot").snapshot());
    }

    @GameTest(template="arena",batch="flight_media",timeoutTicks=100)
    public static void channels(GameTestHelper h) {
        ready(h,()->new FlightMediaGameTestCases(h,"channels").channels());
    }

    @GameTest(template="arena",batch="flight_media",timeoutTicks=100)
    public static void scope(GameTestHelper h) {
        ready(h,()->new FlightMediaGameTestCases(h,"scope").scope());
    }
}
