package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class PersistentCastGameTest {
    static final class Field extends PersistentCastGameTestCases.Cast {
        Field(ServerLevel level) { super(level); }

        @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
            data.define(LIFESPAN,0);
            data.define(OFFSET,0f);
            data.define(STATE,0);
        }
    }

    @GameTest(template="arena",batch="persistent_cast",timeoutTicks=100)
    public static void transfer(GameTestHelper h) {
        ready(h,()->new PersistentCastGameTestCases(h).transfer());
    }
}
