package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class DoseSourceGameTest {
    @GameTest(template="arena",batch="dose_source",timeoutTicks=100)
    public static void oneSource(GameTestHelper h) {
        ready(h,()->new DoseSourceGameTestCases(h).unique());
    }

    @GameTest(template="arena",batch="dose_source",timeoutTicks=100)
    public static void independent(GameTestHelper h) {
        ready(h,()->new DoseSourceGameTestCases(h).independent());
    }
}
