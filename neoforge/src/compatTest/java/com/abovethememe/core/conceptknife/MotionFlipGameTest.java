package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class MotionFlipGameTest {
    @GameTest(template="arena",batch="motion_flip",timeoutTicks=140)
    public static void turnNativeLaunchIntoSlam(GameTestHelper h) {
        ready(h,()->new MotionFlipGameTestCases(h).blade());
    }

    @GameTest(template="arena",batch="motion_flip",timeoutTicks=140)
    public static void reverseOneRiptideCharge(GameTestHelper h) {
        ready(h,()->new MotionFlipGameTestCases(h).rush());
    }

    @GameTest(template="arena",batch="motion_flip",timeoutTicks=140)
    public static void reverseGroundStepAgainstFloor(GameTestHelper h) {
        ready(h,()->new MotionFlipGameTestCases(h).step());
    }
}
