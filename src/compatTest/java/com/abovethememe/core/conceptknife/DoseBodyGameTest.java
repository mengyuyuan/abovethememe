package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class DoseBodyGameTest {
    @GameTest(template="arena",batch="dose_body",timeoutTicks=100)
    public static void routeModdedDose(GameTestHelper h) {
        ready(h,()->new DoseBodyGameTestCases(h,"alexsmobs:knockback_resistance").transfer());
    }
}
