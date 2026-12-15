package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class FlightVisualGameTest {
    @GameTest(template="arena",batch="flight_visual",timeoutTicks=100)
    public static void validateFlightSamples(GameTestHelper h) {
        ready(h,()->new FlightVisualGameTestCases(h,"validate").validate());
    }

    @GameTest(template="arena",batch="flight_visual",timeoutTicks=100)
    public static void transferFlightVisual(GameTestHelper h) {
        ready(h,()->new FlightVisualGameTestCases(h,"transfer").transfer());
    }
}
