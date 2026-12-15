package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class OrbMealGameTest {
    @GameTest(template="arena",batch="orb_meal",timeoutTicks=100)
    public static void feed(GameTestHelper h) {
        ready(h,()->new OrbMealGameTestCases(h).feed());
    }

    @GameTest(template="arena",batch="orb_meal",timeoutTicks=100)
    public static void candle(GameTestHelper h) {
        ready(h,()->new OrbMealGameTestCases(h).cake(false));
    }

    @GameTest(template="arena",batch="orb_meal",timeoutTicks=100)
    public static void last(GameTestHelper h) {
        ready(h,()->new OrbMealGameTestCases(h).cake(true));
    }
}
