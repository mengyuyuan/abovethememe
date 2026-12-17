package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityEvents;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class PlayerTraitRespawnGameTest {
    static ServerPlayer player(GameTestHelper h, GameProfile profile) {
        var player = new FakePlayer(h.getLevel(), profile);
        var pos = h.absolutePos(new net.minecraft.core.BlockPos(4, 3, 4));
        player.moveTo(pos.getX(), pos.getY(), pos.getZ(), 0, 0);
        return player;
    }

    static ServerPlayer replace(GameTestHelper h, ServerPlayer old, boolean endReturn) {
        var next = player(h, old.getGameProfile());
        next.restoreFrom(old, endReturn);
        SeveredCapabilityEvents.onPlayerRespawn(new PlayerEvent.PlayerRespawnEvent(next, endReturn));
        return next;
    }

    @GameTest(template="arena", batch="trait_respawn")
    public static void deathRestoresOnlyCuts(GameTestHelper h) {
        PlayerTraitRespawnGameTestCases.death(h);
    }

    @GameTest(template="arena", batch="trait_respawn")
    public static void endReturnKeepsCuts(GameTestHelper h) {
        PlayerTraitRespawnGameTestCases.endReturn(h);
    }

    @GameTest(template="arena", batch="trait_respawn")
    public static void restoreModeAndKeepGraftedScale(GameTestHelper h) {
        PlayerTraitRespawnGameTestCases.mode(h);
    }
}
