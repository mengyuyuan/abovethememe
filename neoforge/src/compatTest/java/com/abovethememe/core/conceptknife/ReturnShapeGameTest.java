package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ReturnShapeGameTest {
    static final class Boomerang extends ReturnShapeGameTestCases.TestBoomerang {
        Boomerang(ServerLevel level) { super(level); }

        @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
            data.define(OWNER,-1);
            data.define(STATE,0);
            data.define(STACK,ItemStack.EMPTY);
            data.define(HEAVY,false);
            data.define(RADIUS,0f);
            data.define(DIR_X,0f);
            data.define(DIR_Y,0f);
            data.define(DIR_Z,0f);
        }
    }

    @GameTest(template="arena",batch="return_shape",timeoutTicks=100)
    public static void rebindReturningCast(GameTestHelper h) {
        ready(h,()->new ReturnShapeGameTestCases(h).transfer());
    }
}
