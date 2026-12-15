package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class HitWearGameTest {
    @GameTest(template="arena",batch="hit_wear",timeoutTicks=120)
    public static void separateMeleeAndMiningWear(GameTestHelper h) {
        ready(h,()->new HitWearGameTestCases(h).split());
    }
}
