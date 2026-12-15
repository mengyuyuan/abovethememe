package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ImpactFlipGameTest {
    @GameTest(template="arena",batch="impact_flip",timeoutTicks=100)
    public static void reverseSplashHealing(GameTestHelper h) {
        ready(h,()->new ImpactFlipGameTestCases(h).splash());
    }

    @GameTest(template="arena",batch="impact_flip",timeoutTicks=100)
    public static void reverseHydraArrowDamage(GameTestHelper h) {
        ready(h,()->new ImpactFlipGameTestCases(h).hydra());
    }

    @GameTest(template="arena",batch="impact_flip",timeoutTicks=100)
    public static void reverseImpactRoute(GameTestHelper h) {
        ready(h,()->ImpactFlipRoutes.route(h));
    }

    @GameTest(template="arena",batch="impact_flip",timeoutTicks=100)
    public static void reverseImpactStages(GameTestHelper h) {
        ready(h,()->ImpactFlipRoutes.stages(h));
    }
}
