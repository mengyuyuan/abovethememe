package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.core.dayun.DayunMotion;
import com.abovethememe.registry.ModEntities;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;

import static com.abovethememe.entity.DayunTruckEntity.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DayunPursuitGameTest {
    private static ServerPlayer player(ServerLevel level,GameType mode) {
        var profile = new GameProfile(UUID.randomUUID(),"DayunRunner");
        var player = new ServerPlayer(level.getServer(),level,profile);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND) {
                    private final io.netty.channel.embedded.EmbeddedChannel local = new io.netty.channel.embedded.EmbeddedChannel();
                    @Override public io.netty.channel.Channel channel() { return local; }
                },player) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        player.setGameMode(mode);
        return player;
    }

    @GameTest(template="arena",batch="dayun_pursuit",timeoutTicks=80)
    public static void chaseCreativePlayerAfterDodge(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->pursuit(h,GameType.CREATIVE,false));
    }

    @GameTest(template="arena",batch="dayun_pursuit",timeoutTicks=80)
    public static void chaseReturningPlayerWhenTruckLoadsFirst(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->pursuit(h,GameType.SURVIVAL,true));
    }

    private static void pursuit(GameTestHelper h,GameType mode,boolean reload) {
        var level=h.getLevel();
        var feet=h.absolutePos(new BlockPos(1,3,1));
        for (var pos:BlockPos.betweenClosed(feet.offset(-1,-1,-1),feet.offset(10,-1,10)))
            level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        var origin=Vec3.atBottomCenterOf(feet);
        var runner=player(level,mode);
        runner.moveTo(origin.add(4,0,4));
        h.assertTrue(runner.gameMode.getGameModeForPlayer()==mode,"Player fixture in wrong mode");
        var truck=ModEntities.DAYUN_TRUCK.get().create(level);
        truck.moveTo(origin.x,origin.y,origin.z,-45,0);
        truck.beginAmbush(runner,-45);
        for (int i=0;i<20;i++) truck.tick();
        h.assertTrue(truck.getDayunState()==STATE_TRUCK_CHARGE,"Truck failed to lock lane");
        runner.moveTo(origin.add(7,0,1));
        // The diagonal leaves room for the full eight-tick charge inside the arena.
        for (int i=0;i<10 && truck.getDayunState()==STATE_TRUCK_CHARGE;i++) truck.tick();
        h.assertTrue(truck.getDayunState()==STATE_MECH_TRANSFORM,"Dodge skipped transformation");
        for (int i=0;i<DayunMotion.TRANSFORM_TICKS;i++) truck.tick();
        h.assertTrue(truck.getDayunState()==STATE_MECH_CHASE_SMASH,"Did not enter chase");
        if (reload) {
            var state=truck.saveWithoutId(new CompoundTag());
            truck=ModEntities.DAYUN_TRUCK.get().create(level);
            truck.load(state);
            for (int i=0;i<4;i++) truck.tick();
            h.assertTrue(truck.getDayunState()==STATE_MECH_CHASE_SMASH,"Folded before the player loaded");
        }
        level.addNewPlayer(runner);
        try {
            var start=truck.position();
            var cap=Flat2dCapabilityProvider.get(runner).orElseThrow();
            float hp=runner.getHealth();
            for (int i=0;i<38 && truck.getSmashTicks()==0;i++) {
                truck.tick();
                h.assertTrue(truck.getDayunState()==STATE_MECH_CHASE_SMASH && !truck.isRemoved(),
                        "Truck folded instead of chasing "+mode);
            }
            h.assertTrue(truck.getSmashTicks()==1 && truck.position().distanceTo(start)>3,
                    "Mech failed to close distance and lift its hands");
            for (int i=1;i<DayunMotion.IMPACT-1;i++) truck.tick();
            h.assertTrue(!cap.is2d(),"Flattened before contact");
            truck.tick();
            h.assertTrue(cap.is2d() && cap.isFlattenedByMech(),"Slam missed a stationary "+mode+" player");
            if (mode==GameType.CREATIVE) h.assertTrue(runner.getHealth()==hp,"Creative player lost health");
            for (int i=DayunMotion.IMPACT;i<DayunMotion.END;i++) truck.tick();
            h.assertTrue(truck.getSmashTicks()==DayunMotion.END,"Incomplete swing recovery");
            truck.tick();
            h.assertTrue(truck.getDayunState()==STATE_FOLD_INTO_2D,"Hit did not finish the hunt");
        } finally {
            level.removePlayerImmediately(runner,Entity.RemovalReason.DISCARDED);
        }
        h.succeed();
    }
}
