package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class MediaLandingGameTest {
    @GameTest(template="arena",batch="media_landing",timeoutTicks=100)
    public static void landBorrowedSoundAndCloud(GameTestHelper h) {
        ready(h,()->new MediaLandingGameTestCases(h).transfer());
    }
}
