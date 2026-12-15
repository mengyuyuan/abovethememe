package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class CooldownGameTest {
    @GameTest(template="arena",batch="cooldown",timeoutTicks=100)
    public static void pearlCooldownTransfer(GameTestHelper h) {
        ready(h,()->new CooldownGameTestCases(h).pearl());
    }

    @GameTest(template="arena",batch="cooldown",timeoutTicks=100)
    public static void cooldownMeal(GameTestHelper h) {
        ready(h,()->new CooldownGameTestCases(h).meal());
    }

    @GameTest(template="arena",batch="cooldown",timeoutTicks=100)
    public static void cooldownStages(GameTestHelper h) {
        ready(h,()->new CooldownGameTestCases(h).stages());
    }

    @GameTest(template="arena",batch="cooldown",timeoutTicks=100)
    public static void cooldownIsolation(GameTestHelper h) {
        ready(h,()->new CooldownGameTestCases(h).isolation());
    }

    @GameTest(template="arena",batch="cooldown",timeoutTicks=100)
    public static void cooldownCarrierTransfer(GameTestHelper h) {
        ready(h,()->new CooldownGameTestCases(h).carriers());
    }
}
