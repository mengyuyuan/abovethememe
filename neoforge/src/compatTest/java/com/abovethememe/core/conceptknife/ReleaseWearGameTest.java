package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ReleaseWearGameTest {
    @GameTest(template="arena",batch="wear_release",timeoutTicks=140)
    public static void detachBowWearAtOneCharge(GameTestHelper h) {
        ready(h,()->new ReleaseWearGameTestCases(h).bow());
    }

    @GameTest(template="arena",batch="wear_release",timeoutTicks=140)
    public static void reverseTideTridentWear(GameTestHelper h) {
        ready(h,()->new ReleaseWearGameTestCases(h).tideRush());
    }
}
