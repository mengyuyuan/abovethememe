package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class CloudCarrierGameTest {
    @GameTest(template="arena",batch="cloud_route",timeoutTicks=100)
    public static void moveCloudDose(GameTestHelper h) {
        ready(h,()->new CloudCarrierGameTestCases(h).five());
    }

    @GameTest(template="arena",batch="cloud_route",timeoutTicks=100)
    public static void eatOneCloudDose(GameTestHelper h) {
        ready(h,()->new CloudCarrierGameTestCases(h).meal());
    }
}
