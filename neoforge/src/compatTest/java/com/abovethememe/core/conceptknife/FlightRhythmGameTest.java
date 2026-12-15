package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class FlightRhythmGameTest {
    @GameTest(template="arena",batch="flight_rhythm",timeoutTicks=100)
    public static void validateFlightRhythm(GameTestHelper h) {
        ready(h,()->new FlightRhythmGameTestCases(h).validate());
    }

    @GameTest(template="arena",batch="flight_rhythm",timeoutTicks=100)
    public static void moveFlightRhythm(GameTestHelper h) {
        ready(h,()->new FlightRhythmGameTestCases(h).move());
    }
}
