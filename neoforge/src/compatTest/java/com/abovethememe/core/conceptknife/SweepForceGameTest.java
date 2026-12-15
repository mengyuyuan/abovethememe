package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class SweepForceGameTest {
    @GameTest(template="arena",batch="sweep_force",timeoutTicks=120)
    public static void transferSweepForce(GameTestHelper h) {
        ready(h,()->new SweepForceGameTestCases(h).transfer());
    }
}
