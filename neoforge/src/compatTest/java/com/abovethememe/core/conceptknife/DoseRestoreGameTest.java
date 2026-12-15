package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class DoseRestoreGameTest {
    static ServerPlayer respawn(GameTestHelper h,ServerPlayer old) {
        var next=new FakePlayer(h.getLevel(),old.getGameProfile());
        next.moveTo(old.position());
        next.restoreFrom(old,false);
        return next;
    }

    @GameTest(template="arena",batch="dose_restore",timeoutTicks=100)
    public static void restorePersonalDose(GameTestHelper h) {
        ready(h,()->DoseRestoreGameTestCases.restore(h));
    }

    @GameTest(template="arena",batch="dose_restore",timeoutTicks=100)
    public static void restoreBlockRole(GameTestHelper h) {
        ready(h,()->DoseRestoreGameTestCases.blockRole(h));
    }

    @GameTest(template="arena",batch="dose_restore",timeoutTicks=100)
    public static void restoreWallFace(GameTestHelper h) {
        ready(h,()->DoseRestoreGameTestCases.wall(h));
    }
}
