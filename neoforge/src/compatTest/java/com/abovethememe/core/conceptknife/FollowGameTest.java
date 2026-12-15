package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class FollowGameTest {
    @GameTest(template="arena",batch="follow_ai",timeoutTicks=160)
    public static void species(GameTestHelper h) {
        ready(h,()->FollowGameTestCases.species(h));
    }
    @GameTest(template="arena",batch="follow_ai",timeoutTicks=160)
    public static void parts(GameTestHelper h) {
        ready(h,()->FollowGameTestCases.parts(h));
    }
    @GameTest(template="arena",batch="follow_ai",timeoutTicks=160)
    public static void pet(GameTestHelper h) {
        ready(h,()->FollowGameTestCases.pet(h));
    }
    @GameTest(template="arena",batch="follow_ai",timeoutTicks=160)
    public static void circuit(GameTestHelper h) {
        ready(h,()->FollowGameTestCases.circuit(h));
    }
    @GameTest(template="arena",batch="follow_ai",timeoutTicks=160)
    public static void walk(GameTestHelper h) {
        ready(h,()->FollowGameTestCases.walk(h));
    }
}
