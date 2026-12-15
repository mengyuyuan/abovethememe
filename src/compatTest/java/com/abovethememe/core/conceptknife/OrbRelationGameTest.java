package com.abovethememe.core.conceptknife;

import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class OrbRelationGameTest {
    static RelationBook reloadBook(ServerLevel level) {
        var book=RelationBook.get(level);
        return RelationBook.load(book.save(new net.minecraft.nbt.CompoundTag()));
    }

    @GameTest(template="arena",batch="orb_relation",timeoutTicks=100)
    public static void legacyAndRejoin(GameTestHelper h) {
        ready(h,()->new OrbRelationGameTestCases(h).legacyAndRejoin());
    }

    static ServerPlayer actor(ServerLevel level,GameProfile profile) {
        // Match a server with PvP enabled. The default FakePlayer refuses other players.
        return new FakePlayer(level,profile) {
            @Override public boolean canHarmPlayer(Player other) { return true; }
        };
    }

    @GameTest(template="arena",batch="orb_relation",timeoutTicks=100)
    public static void scan(GameTestHelper h) {
        ready(h,()->new OrbRelationGameTestCases(h).scan());
    }

    @GameTest(template="arena",batch="orb_relation",timeoutTicks=100)
    public static void apple(GameTestHelper h) {
        ready(h,()->new OrbRelationGameTestCases(h).apple());
    }

    @GameTest(template="arena",batch="orb_relation",timeoutTicks=100)
    public static void relay(GameTestHelper h) {
        ready(h,()->new OrbRelationGameTestCases(h).relay());
    }

    @GameTest(template="arena",batch="orb_relation",timeoutTicks=100)
    public static void owners(GameTestHelper h) {
        ready(h,()->new OrbRelationGameTestCases(h).owners());
    }

    @GameTest(template="arena",batch="orb_relation",timeoutTicks=100)
    public static void radial(GameTestHelper h) {
        ready(h,()->new OrbRelationGameTestCases(h).radial());
    }
}
