package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.dayun.CrossroadGameTest;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DayunRoadGameTest {
    private static void road(GameTestHelper h, CrossroadGameTest.Case mode) {
        CarrierArena.whenTracking(h, () -> CrossroadGameTest.run(h,
                PortFixtures.rider(h.getLevel(),new GameProfile(UUID.randomUUID(),"Guard")),mode));
    }

    @GameTest(template="arena",batch="dayun_approach")
    public static void open(GameTestHelper h) { road(h,CrossroadGameTest.Case.OPEN); }

    @GameTest(template="arena",batch="dayun_approach")
    public static void watched(GameTestHelper h) { road(h,CrossroadGameTest.Case.WATCHED); }

    @GameTest(template="arena",batch="dayun_approach")
    public static void blocked(GameTestHelper h) { road(h,CrossroadGameTest.Case.BLOCKED); }

    @GameTest(template="arena",batch="dayun_approach")
    public static void tamed(GameTestHelper h) { road(h,CrossroadGameTest.Case.TAMED); }

    @GameTest(template="arena",batch="dayun_approach")
    public static void paper(GameTestHelper h) { road(h,CrossroadGameTest.Case.PAPER); }

    @GameTest(template="arena",batch="dayun_approach")
    public static void cut(GameTestHelper h) { road(h,CrossroadGameTest.Case.CUT); }

    @GameTest(template="arena",batch="dayun_approach")
    public static void detour(GameTestHelper h) { road(h,CrossroadGameTest.Case.DETOUR); }
}
