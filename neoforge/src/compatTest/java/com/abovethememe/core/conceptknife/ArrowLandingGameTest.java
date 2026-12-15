package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ArrowLandingGameTest {
    @GameTest(template="arena",batch="arrow_landing",timeoutTicks=100)
    public static void playerAndSkeletonBlink(GameTestHelper h) {
        ready(h,()->new ArrowLandingGameTestCases(h).carriers());
    }

    @GameTest(template="arena",batch="arrow_landing",timeoutTicks=100)
    public static void blinkAtArrowImpact(GameTestHelper h) {
        ready(h,()->new ArrowLandingGameTestCases(h).transfer());
    }
}
