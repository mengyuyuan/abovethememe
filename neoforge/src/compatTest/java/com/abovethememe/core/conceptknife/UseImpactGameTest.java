package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class UseImpactGameTest {
    @GameTest(template="arena",batch="use_impact",timeoutTicks=100)
    public static void press(GameTestHelper h) {
        ready(h,()->new UseImpactGameTestCases(h,"press").press());
    }

    @GameTest(template="arena",batch="use_impact",timeoutTicks=100)
    public static void scope(GameTestHelper h) {
        ready(h,()->new UseImpactGameTestCases(h,"scope").scope());
    }

    @GameTest(template="arena",batch="use_impact",timeoutTicks=100)
    public static void waves(GameTestHelper h) {
        ready(h,()->new UseImpactGameTestCases(h,"waves").waves());
    }

    @GameTest(template="arena",batch="use_impact",timeoutTicks=100)
    public static void release(GameTestHelper h) {
        ready(h,()->new UseImpactGameTestCases(h,"release").release());
    }
}
