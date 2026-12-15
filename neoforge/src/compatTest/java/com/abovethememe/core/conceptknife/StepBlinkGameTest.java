package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class StepBlinkGameTest {
    @GameTest(template="arena",batch="step_blink",timeoutTicks=100)
    public static void passBlinkToFiveCarriers(GameTestHelper h) {
        ready(h,()->new StepBlinkGameTestCases(h).route());
    }

    @GameTest(template="arena",batch="step_blink",timeoutTicks=100)
    public static void transferTargetBlink(GameTestHelper h) {
        ready(h,()->new StepBlinkGameTestCases(h).hit());
    }
}
