package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class CircuitGameTest {
    @GameTest(template="arena",batch="signal_parts",timeoutTicks=160)
    public static void delay(GameTestHelper h) {
        ready(h,()->CircuitGameTestCases.delay(h));
    }
    @GameTest(template="arena",batch="signal_parts",timeoutTicks=160)
    public static void pulses(GameTestHelper h) {
        ready(h,()->CircuitGameTestCases.pulses(h));
    }
    @GameTest(template="arena",batch="signal_parts",timeoutTicks=160)
    public static void eye(GameTestHelper h) {
        ready(h,()->CircuitGameTestCases.eye(h));
    }
    @GameTest(template="arena",batch="signal_parts",timeoutTicks=160)
    public static void locks(GameTestHelper h) {
        ready(h,()->CircuitGameTestCases.locks(h));
    }
    @GameTest(template="arena",batch="signal_parts",timeoutTicks=160)
    public static void compare(GameTestHelper h) {
        ready(h,()->CircuitGameTestCases.compare(h));
    }
    @GameTest(template="arena",batch="signal_parts",timeoutTicks=160)
    public static void torch(GameTestHelper h) {
        ready(h,()->CircuitGameTestCases.torch(h));
    }
    @GameTest(template="arena",batch="signal_parts",timeoutTicks=160)
    public static void motor(GameTestHelper h) {
        ready(h,()->CircuitGameTestCases.motor(h));
    }
    @GameTest(template="arena",batch="signal_parts",timeoutTicks=160)
    public static void wall(GameTestHelper h) {
        ready(h,()->CircuitGameTestCases.wall(h));
    }
}
