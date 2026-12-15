package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class VenomLandingGameTest {
    @GameTest(template="arena",batch="venom_landing",timeoutTicks=100)
    public static void transferHydraVenomToPiercingArrow(GameTestHelper h) {
        ready(h,()->VenomLandingGameTestCases.transfer(h));
    }
}
