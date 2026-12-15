package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ExtraHitGameTest {
    @GameTest(template="arena",batch="extra_hit",timeoutTicks=120)
    public static void extraSweepDamage(GameTestHelper h) {
        ready(h,()->new ExtraHitGameTestCases(h).sweep());
    }
}
