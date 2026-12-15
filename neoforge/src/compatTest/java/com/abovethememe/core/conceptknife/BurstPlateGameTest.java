package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class BurstPlateGameTest {
    @GameTest(template="arena",batch="burst_plate",timeoutTicks=100)
    public static void poweredStone(GameTestHelper h) {
        ready(h,()->new BurstPlateGameTestCases(h).transfer());
    }
}
