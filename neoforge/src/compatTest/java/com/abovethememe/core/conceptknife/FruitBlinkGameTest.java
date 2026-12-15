package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class FruitBlinkGameTest {
    @GameTest(template="arena",batch="fruit_blink",timeoutTicks=100)
    public static void fruitTeleportTransfer(GameTestHelper h) {
        ready(h,()->new FruitBlinkGameTestCases(h).transfer());
    }
}
