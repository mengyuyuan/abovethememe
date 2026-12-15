package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class BlockSurfacesGameTest {
    @GameTest(template="arena",batch="world_surface",timeoutTicks=160)
    public static void five(GameTestHelper h) {
        ready(h,()->BlockSurfacesGameTestCases.five(h));
    }
    @GameTest(template="arena",batch="world_surface",timeoutTicks=160)
    public static void slabs(GameTestHelper h) {
        ready(h,()->BlockSurfacesGameTestCases.slabs(h));
    }
    @GameTest(template="arena",batch="world_surface",timeoutTicks=160)
    public static void recover(GameTestHelper h) {
        ready(h,()->BlockSurfacesGameTestCases.recover(h));
    }
    @GameTest(template="arena",batch="world_surface",timeoutTicks=160)
    public static void creative(GameTestHelper h) {
        ready(h,()->BlockSurfacesGameTestCases.creative(h));
    }
    @GameTest(template="arena",batch="world_surface",timeoutTicks=160)
    public static void move(GameTestHelper h) {
        ready(h,()->BlockSurfacesGameTestCases.move(h));
    }
    @GameTest(template="arena",batch="world_surface",timeoutTicks=160)
    public static void gravity(GameTestHelper h) {
        ready(h,()->BlockSurfacesGameTestCases.gravity(h));
    }
}
