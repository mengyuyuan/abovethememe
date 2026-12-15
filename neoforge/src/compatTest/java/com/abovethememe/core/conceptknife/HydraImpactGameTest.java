package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class HydraImpactGameTest {
    @GameTest(template="arena",batch="hydra_impact",timeoutTicks=160)
    public static void moveHydraPoison(GameTestHelper h) {
        ready(h,()->HydraImpactGameTestCases.transfer(h,ToolRatings.Part.SHOT_STATUS));
    }

    @GameTest(template="arena",batch="hydra_impact",timeoutTicks=160)
    public static void moveHydraDamage(GameTestHelper h) {
        ready(h,()->HydraImpactGameTestCases.transfer(h,ToolRatings.Part.SHOT_DAMAGE));
    }

    @GameTest(template="arena",batch="hydra_impact",timeoutTicks=160)
    public static void linkedHydraRelease(GameTestHelper h) {
        ready(h,()->HydraImpactGameTestCases.link(h));
    }
}
