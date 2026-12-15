package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class FlightImpactGameTest {
    @GameTest(template="arena",batch="flight_impact",timeoutTicks=100)
    public static void snapshot(GameTestHelper h) {
        ready(h,()->new FlightImpactGameTestCases(h,"snapshot").snapshot());
    }

    @GameTest(template="arena",batch="flight_impact",timeoutTicks=100)
    public static void channels(GameTestHelper h) {
        ready(h,()->new FlightImpactGameTestCases(h,"channels").channels());
    }

    @GameTest(template="arena",batch="split_rest_impact",timeoutTicks=100)
    public static void preserveBurstImpacts(GameTestHelper h) {
        ready(h,()->new FlightImpactGameTestCases(h,"burst").preserveBurstImpacts());
    }

    @GameTest(template="arena",batch="flight_impact",timeoutTicks=100)
    public static void phases(GameTestHelper h) {
        ready(h,()->new FlightImpactGameTestCases(h,"phases").phases());
    }
}
