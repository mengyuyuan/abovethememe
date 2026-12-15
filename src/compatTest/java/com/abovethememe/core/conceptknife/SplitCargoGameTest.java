package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class SplitCargoGameTest {
    static net.minecraft.nbt.CompoundTag save(net.minecraft.world.level.block.entity.BlockEntity chest) {
        return chest.saveWithId();
    }

    @GameTest(template="arena",batch="split_cargo",timeoutTicks=100)
    public static void living(GameTestHelper h) {
        ready(h,()->new SplitCargoGameTestCases(h).living());
    }
    @GameTest(template="arena",batch="split_cargo",timeoutTicks=100)
    public static void stripped(GameTestHelper h) {
        ready(h,()->new SplitCargoGameTestCases(h).stripped());
    }
    @GameTest(template="arena",batch="split_cargo",timeoutTicks=100)
    public static void bedrock(GameTestHelper h) {
        ready(h,()->new SplitCargoGameTestCases(h).bedrock());
    }
    @GameTest(template="arena",batch="split_cargo",timeoutTicks=100)
    public static void mounted(GameTestHelper h) {
        ready(h,()->new SplitCargoGameTestCases(h).mounted());
    }
}
