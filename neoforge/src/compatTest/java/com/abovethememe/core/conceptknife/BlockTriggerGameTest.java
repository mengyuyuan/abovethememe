package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class BlockTriggerGameTest {
    @GameTest(template="arena",batch="block_trigger",timeoutTicks=100)
    public static void redirectVenomFromStoneToDoor(GameTestHelper h) {
        ready(h,()->new BlockTriggerGameTestCases(h).transfer());
    }
}
