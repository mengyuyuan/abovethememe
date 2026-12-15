package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class AdhesionGameTest {
    @GameTest(template="arena",batch="piston_adhesion",timeoutTicks=160)
    public static void detached(GameTestHelper h) {
        ready(h,()->AdhesionGameTestCases.detached(h));
    }
    @GameTest(template="arena",batch="piston_adhesion",timeoutTicks=160)
    public static void returnTrip(GameTestHelper h) {
        ready(h,()->AdhesionGameTestCases.returnTrip(h));
    }
    @GameTest(template="arena",batch="piston_adhesion",timeoutTicks=160)
    public static void families(GameTestHelper h) {
        ready(h,()->AdhesionGameTestCases.families(h));
    }
    @GameTest(template="arena",batch="piston_adhesion",timeoutTicks=160)
    public static void backtrack(GameTestHelper h) {
        ready(h,()->AdhesionGameTestCases.backtrack(h));
    }
    @GameTest(template="arena",batch="piston_adhesion",timeoutTicks=160)
    public static void carriers(GameTestHelper h) {
        ready(h,()->AdhesionGameTestCases.carriers(h));
    }
    @GameTest(template="arena",batch="piston_adhesion",timeoutTicks=160)
    public static void placed(GameTestHelper h) {
        ready(h,()->AdhesionGameTestCases.placed(h));
    }
    @GameTest(template="arena",batch="piston_adhesion",timeoutTicks=160)
    public static void foreign(GameTestHelper h) {
        ready(h,()->AdhesionGameTestCases.foreign(h));
    }
}
