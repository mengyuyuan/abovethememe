package com.abovethememe.core.conceptknife;

import com.abovethememe.gametest.PortFixtures;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class OrbRelationGameTest {
    static RelationBook reloadBook(ServerLevel level) {
        var book=RelationBook.get(level);
        return RelationBook.load(book.save(new net.minecraft.nbt.CompoundTag(),level.registryAccess()));
    }

    @GameTest(template="arena",batch="orb_relation",timeoutTicks=100)
    public static void legacyAndRejoin(GameTestHelper h) {
        ready(h,()->new OrbRelationGameTestCases(h).legacyAndRejoin());
    }

    static ServerPlayer actor(ServerLevel level,GameProfile profile) {
        return PortFixtures.rider(level,profile);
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
