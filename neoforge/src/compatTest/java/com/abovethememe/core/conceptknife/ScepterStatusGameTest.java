package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ScepterStatusGameTest {
    @GameTest(template="arena",batch="scepter_status",timeoutTicks=160)
    public static void moveScepterWither(GameTestHelper h) {
        ready(h,()->ScepterStatusGameTestCases.transfer(h));
    }

    @GameTest(template="arena",batch="scepter_damage",timeoutTicks=160)
    public static void moveScepterDamage(GameTestHelper h) {
        ready(h,()->ScepterStatusGameTestCases.damage(h));
    }
}
