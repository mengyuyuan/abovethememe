package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class MealRecipientGameTest {
    @GameTest(template="arena",batch="meal_recipient",timeoutTicks=100)
    public static void redirectToFeeder(GameTestHelper h) {
        ready(h,()->new MealRecipientGameTestCases(h).transfer(true));
    }

    @GameTest(template="arena",batch="meal_recipient",timeoutTicks=100)
    public static void directToEater(GameTestHelper h) {
        ready(h,()->new MealRecipientGameTestCases(h).transfer(false));
    }
}
