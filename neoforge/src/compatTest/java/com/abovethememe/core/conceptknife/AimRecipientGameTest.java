package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class AimRecipientGameTest {
    @GameTest(template="arena",batch="aim_recipient",timeoutTicks=100)
    public static void chooseHealRecipient(GameTestHelper h) {
        ready(h,()->new AimRecipientGameTestCases(h).exchange());
    }

    @GameTest(template="arena",batch="aim_recipient",timeoutTicks=100)
    public static void healCurrentWolfOwner(GameTestHelper h) {
        ready(h,()->new AimRecipientGameTestCases(h).bond());
    }
}
