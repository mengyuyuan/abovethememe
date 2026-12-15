package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class OrbBlockGameTest {
    @GameTest(template="arena",batch="orb_blocks",timeoutTicks=100)
    public static void plankThroughHarvest(GameTestHelper h) {
        ready(h,()->new OrbBlockGameTestCases(h).harvest());
    }

    @GameTest(template="arena",batch="orb_blocks",timeoutTicks=100)
    public static void pullingGlass(GameTestHelper h) {
        ready(h,()->new OrbBlockGameTestCases(h).piston());
    }

    @GameTest(template="arena",batch="orb_blocks",timeoutTicks=100)
    public static void replacementAndRecall(GameTestHelper h) {
        ready(h,()->new OrbBlockGameTestCases(h).replacement());
    }
}
