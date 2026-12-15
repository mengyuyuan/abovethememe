package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ItemLooksGameTest {
    @GameTest(template="arena",batch="item_looks",timeoutTicks=160)
    public static void separate(GameTestHelper h) {
        ready(h,()->ItemLooksGameTestCases.separate(h));
    }
    @GameTest(template="arena",batch="item_looks",timeoutTicks=160)
    public static void living(GameTestHelper h) {
        ready(h,()->ItemLooksGameTestCases.living(h));
    }
    @GameTest(template="arena",batch="item_looks",timeoutTicks=160)
    public static void order(GameTestHelper h) {
        ready(h,()->ItemLooksGameTestCases.order(h));
    }
}
