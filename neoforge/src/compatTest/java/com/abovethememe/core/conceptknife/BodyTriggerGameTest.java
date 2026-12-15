package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class BodyTriggerGameTest {
    @GameTest(template="arena",batch="body_trigger",timeoutTicks=100)
    public static void counterAndLanding(GameTestHelper h) {
        ready(h,()->new BodyTriggerGameTestCases(h).transfer());
    }
}
