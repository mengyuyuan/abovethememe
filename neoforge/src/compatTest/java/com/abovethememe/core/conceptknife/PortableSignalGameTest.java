package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class PortableSignalGameTest {
    @GameTest(template="arena",batch="portable_signal",timeoutTicks=160)
    public static void relay(GameTestHelper h) {
        ready(h,()->PortableSignalGameTestCases.relay(h));
    }
    @GameTest(template="arena",batch="portable_signal",timeoutTicks=160)
    public static void power(GameTestHelper h) {
        ready(h,()->PortableSignalGameTestCases.power(h));
    }
    @GameTest(template="arena",batch="portable_signal",timeoutTicks=160)
    public static void arithmetic(GameTestHelper h) {
        ready(h,()->PortableSignalGameTestCases.arithmetic(h));
    }
    @GameTest(template="arena",batch="portable_signal",timeoutTicks=160)
    public static void lock(GameTestHelper h) {
        ready(h,()->PortableSignalGameTestCases.lock(h));
    }
    @GameTest(template="arena",batch="portable_signal",timeoutTicks=160)
    public static void eye(GameTestHelper h) {
        ready(h,()->PortableSignalGameTestCases.eye(h));
    }
    @GameTest(template="arena",batch="portable_signal",timeoutTicks=160)
    public static void delay(GameTestHelper h) {
        ready(h,()->PortableSignalGameTestCases.delay(h));
    }
    @GameTest(template="arena",batch="portable_signal",timeoutTicks=160)
    public static void motor(GameTestHelper h) {
        ready(h,()->PortableSignalGameTestCases.motor(h));
    }
    @GameTest(template="arena",batch="portable_signal",timeoutTicks=160)
    public static void place(GameTestHelper h) {
        ready(h,()->PortableSignalGameTestCases.place(h));
    }
    @GameTest(template="arena",batch="portable_signal",timeoutTicks=160)
    public static void menu(GameTestHelper h) {
        ready(h,()->PortableSignalGameTestCases.menu(h));
    }
}
