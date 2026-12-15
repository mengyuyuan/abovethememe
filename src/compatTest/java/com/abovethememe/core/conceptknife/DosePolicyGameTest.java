package com.abovethememe.core.conceptknife;

import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class DosePolicyGameTest {
    @GameTest(template="arena",batch="dose_passive",timeoutTicks=100)
    public static void preservePassive(GameTestHelper h) {
        ready(h,()->DosePolicyGameTestCases.passive(h));
    }

    @GameTest(template="arena",batch="dose_policy",timeoutTicks=100)
    public static void respectPvp(GameTestHelper h) {
        ready(h,()->DosePolicyGameTestCases.policy(h,new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"ProtectedQA")) {
            @Override public boolean canHarmPlayer(Player target) { return false; }
        }));
    }
}
