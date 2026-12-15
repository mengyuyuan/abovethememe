package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class UseStatusGameTest {
    @GameTest(template="arena",batch="use_status",timeoutTicks=100)
    public static void pressAndParticipants(GameTestHelper h) {
        ready(h,()->new UseStatusGameTestCases(h,"phase").phases());
    }

    @GameTest(template="arena",batch="use_status",timeoutTicks=100)
    public static void separateHeldWaves(GameTestHelper h) {
        ready(h,()->new UseStatusGameTestCases(h,"waves").waves());
    }

    @GameTest(template="arena",batch="use_status",timeoutTicks=100)
    public static void releaseTiming(GameTestHelper h) {
        ready(h,()->new UseStatusGameTestCases(h,"release").releaseTiming());
    }
}
