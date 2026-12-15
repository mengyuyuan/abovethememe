package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class PushFlipGameTest {
    @GameTest(template="arena",batch="push_flip",timeoutTicks=100)
    public static void preserveStopsAndDirectionPatterns(GameTestHelper h) {
        ready(h,()->new PushFlipGameTestCases(h).stop());
    }

    @GameTest(template="arena",batch="push_flip",timeoutTicks=100)
    public static void reverseDragonboneKnockback(GameTestHelper h) {
        ready(h,()->new PushFlipGameTestCases(h).sword());
    }

    @GameTest(template="arena",batch="push_flip",timeoutTicks=100)
    public static void turnPushAcrossCarriers(GameTestHelper h) {
        ready(h,()->new PushFlipGameTestCases(h).carriers());
    }

    @GameTest(template="arena",batch="push_flip",timeoutTicks=100)
    public static void turnOnePushWaveAndCharge(GameTestHelper h) {
        ready(h,()->new PushFlipGameTestCases(h).stages());
    }

    @GameTest(template="arena",batch="push_flip",timeoutTicks=100)
    public static void turnPushBeforeLaunch(GameTestHelper h) {
        ready(h,()->new PushFlipGameTestCases(h).flight());
    }
}
