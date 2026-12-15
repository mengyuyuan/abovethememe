package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class BurstAimGameTest {
    @GameTest(template="arena",batch="burst_feed",timeoutTicks=100)
    public static void scepterBurstOnFeed(GameTestHelper h) {
        ready(h,()->new MealRecipientGameTestCases(h).burstFeed());
    }

    @GameTest(template="arena",batch="burst_aim_arrow",timeoutTicks=100)
    public static void burstFollowsArrowVictim(GameTestHelper h) {
        ready(h,()->new BurstAimGameTestCases(h).arrow());
    }

    @GameTest(template="arena",batch="burst_aim",timeoutTicks=100)
    public static void burstFollowsGaze(GameTestHelper h) {
        ready(h,()->new BurstAimGameTestCases(h).run(false));
    }

    @GameTest(template="arena",batch="burst_aim",timeoutTicks=100)
    public static void burstRetainsVictim(GameTestHelper h) {
        ready(h,()->new BurstAimGameTestCases(h).run(true));
    }
}
