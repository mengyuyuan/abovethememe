package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.impostor.DoubleEncounter;
import com.abovethememe.core.impostor.ImpostorManager;
import com.abovethememe.core.impostor.ImpostorMemory;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.registry.ModEntities;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ImpostorReunionGameTest {
    private static ServerPlayer player(GameTestHelper h, String name, Vec3 pos) {
        var p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        p.moveTo(pos.x, pos.y, pos.z, 0, 0);
        return p;
    }

    @GameTest(template="arena", batch="impostor_reunion")
    public static void checkIdentityAtLandingAndFromMutualWitness(GameTestHelper h) {
        var sl = h.getLevel();
        var at = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 2, 6)));
        var real = player(h, "Moss", at.add(4, 0, 0));
        var distant = player(h, "Oak", at.add(240, 0, 0));
        var peer = player(h, "Scout", at.add(50, 0, 0));
        sl.players().add(real);
        try {
            h.assertTrue(DoubleEncounter.risk(sl, at, real), "Allowed landing beside original");
            real.setPos(at.x + 48, at.y, at.z);
            h.assertTrue(DoubleEncounter.risk(sl, at, real), "Missed nearby original");
            h.assertTrue(ImpostorManager.chooseIdentity(sl, List.of(real), at) == null,
                    "Unsafe landing reused the original identity");
            real.setPos(at.x + 100, at.y, at.z);
            h.assertTrue(!DoubleEncounter.risk(sl, at, real)
                    && ImpostorManager.chooseIdentity(sl, List.of(real), at) == real,
                    "No shared witness but distant identity was lost");
            sl.players().add(peer);
            sl.players().add(distant);
            h.assertTrue(DoubleEncounter.risk(sl, at, real), "Missed observer 50 blocks from each face");
            h.assertTrue(!DoubleEncounter.risk(sl, at, distant)
                    && ImpostorManager.chooseIdentity(sl, List.of(real, distant), at) == distant,
                    "Did not keep the safe alternative");
        } finally {
            sl.players().removeAll(List.of(real, peer, distant));
        }
        System.out.println("DOUBLE_SPAWN near4=blocked near48=blocked alone100=safe shared50=blocked far240=safe");
        h.succeed();
    }

    @GameTest(template="arena", batch="impostor_reunion")
    public static void originalComesBackWhileFriendsWatchTheDouble(GameTestHelper h) {
        var sl = h.getLevel();
        var at = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 2, 8)));
        var real = player(h, "Moss", at.add(0, 0, -100));
        var one = player(h, "First", at.add(0, 0, -3));
        var two = player(h, "Second", at.add(0, 0, -5));
        var imp = ModEntities.IMPOSTOR.get().create(sl);
        imp.moveTo(at.x, at.y, at.z, 180, 0);
        imp.setNoAi(true);
        imp.setBehaviorMode(ImpostorEntity.BehaviorMode.MIMIC_PLAYER);
        imp.copyFullAppearanceFrom(real, real.getGameProfile().getName());
        sl.players().add(real);
        try {
            h.assertTrue(sl.addFreshEntity(imp) && imp.isPlayerDisguise(), "Failed to spawn double");
            h.assertTrue(!DoubleEncounter.retreat(sl, imp, real), "Started retreat at 100 without others");
            real.setPos(at.x, at.y, at.z - 70);
            h.assertTrue(DoubleEncounter.retreat(sl, imp, real), "Did not start leaving before reunion");
            real.setPos(at.x, at.y, at.z - 48);
            h.assertTrue(DoubleEncounter.risk(sl, imp.position(), real), "Missed returning original");

            // The wall hides the original. A single friend on the near side still sees the double.
            for (int y = 2; y <= 4; y++) h.setBlock(4, y, 4, Blocks.STONE);
            sl.players().addAll(List.of(one, two));
            h.assertTrue(!ImpostorMemory.canLeaveUnseen(sl, imp), "Double vanished in front of a witness");
            one.setPos(at.x, at.y, at.z - 6);
            h.assertTrue(ImpostorMemory.canLeaveUnseen(sl, imp), "Wall did not hide the double");

            for (int y = 2; y <= 4; y++) h.setBlock(4, y, 4, Blocks.AIR);
            h.assertTrue(!ImpostorMemory.canLeaveUnseen(sl, imp), "Lost the unobstructed watchers");
            ImpostorManager.investigate(one, "Moss 是假的");
            h.assertTrue(!imp.isExposed(), "One accusation exposed the double");
            ImpostorManager.investigate(two, "Moss 是假的");
            h.assertTrue(imp.isExposed(), "Corroborated accusation failed during reunion");
        } finally {
            sl.players().removeAll(List.of(real, one, two));
            imp.discard();
        }
        System.out.println("DOUBLE_RETURN alone100=stay near70=retreat near48=risk watched=stay hidden=canLeave namedTwice=exposed");
        h.succeed();
    }

    @GameTest(template="arena", batch="impostor_exit")
    @SuppressWarnings("unchecked")
    public static void coverBreaksContact(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var at = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 2, 4)));
        var real = player(h, "Moss", at.add(0, 0, -70));
        var friend = player(h, "Scout", at.add(0, 0, -3));
        // Run the actual reunion AI synchronously, without a client connection or a world tick.
        var imp = new ImpostorEntity(ModEntities.IMPOSTOR.get(),level) {
            void decide(int now) {
                tickCount = now;
                customServerAiStep();
            }
        };
        for (int z=4; z<=10; z++) h.setBlock(4,1,z,Blocks.STONE);
        imp.moveTo(at.x,at.y,at.z,0,0);
        imp.setOnGround(true);
        imp.setBehaviorMode(ImpostorEntity.BehaviorMode.MIMIC_PLAYER);
        imp.copyFullAppearanceFrom(real,"Moss");
        var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID");
        field.setAccessible(true);
        var online = (java.util.Map<UUID,ServerPlayer>)field.get(level.getServer().getPlayerList());
        h.assertTrue(online.putIfAbsent(real.getUUID(),real)==null,"Duplicate fixture");
        try {
            level.players().addAll(List.of(real,friend));
            h.assertTrue(level.addFreshEntity(imp),"Could not add double");
            imp.decide(40);
            var exit = imp.getNavigation().getTargetPos();
            h.assertTrue(!imp.isRemoved() && !imp.getNavigation().isDone() && exit!=null
                    && exit.getZ() >= imp.blockPosition().getZ(),"Did not leave via a walking route");
            for (int y=2; y<=4; y++) h.setBlock(4,y,3,Blocks.STONE);
            imp.decide(45);
            h.assertTrue(imp.isRemoved(),"Double stayed after every sightline closed");
        } finally {
            online.remove(real.getUUID(),real);
            level.players().removeAll(List.of(real,friend));
            imp.discard();
        }
        System.out.println("DOUBLE_EXIT ai=1 path=1 visible=stay cover=gone");
        h.succeed();
    }
}
