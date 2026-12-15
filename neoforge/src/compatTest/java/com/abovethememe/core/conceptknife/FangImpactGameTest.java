package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class FangImpactGameTest {
    @GameTest(template="arena",batch="fang_impact",timeoutTicks=100)
    public static void transfer(GameTestHelper h) {
        ready(h,()->new FangImpactGameTestCases(h,"transfer").transfer());
    }

    @GameTest(template="arena",batch="fang_impact",timeoutTicks=100)
    public static void owners(GameTestHelper h) {
        ready(h,()->new FangImpactGameTestCases(h,"owners").owners());
    }
}
