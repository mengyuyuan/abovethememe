package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;


import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ContactGameTest {

    @GameTest(template="arena",batch="contact",timeoutTicks=100)
    public static void contactsplit(GameTestHelper h) {
        ready(h,()->new ContactGameTestCases(h,"split").split());
    }

    @GameTest(template="arena",batch="contact",timeoutTicks=100)
    public static void contactmotion(GameTestHelper h) {
        ready(h,()->new ContactGameTestCases(h,"motion").motion());
    }

    @GameTest(template="arena",batch="contact",timeoutTicks=100)
    public static void contactflight(GameTestHelper h) {
        ready(h,()->new ContactGameTestCases(h,"flight").flight());
    }
}
