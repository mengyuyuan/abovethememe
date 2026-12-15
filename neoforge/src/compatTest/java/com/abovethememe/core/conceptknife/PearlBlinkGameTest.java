package com.abovethememe.core.conceptknife;

import io.netty.channel.Channel;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class PearlBlinkGameTest {
    // Keep vanilla damage and connection.teleport on the same player. The fake
    // connection used for other tests ignores teleport and points to the stub.
    static ServerPlayer player(GameTestHelper h,BlockPos at) {
        var player=MealDamageGameTestCases.diner(h,at);
        var local=new Connection(PacketFlow.SERVERBOUND) {
            private final EmbeddedChannel channel=new EmbeddedChannel();
            @Override public Channel channel() { return channel; }
        };
        player.connection=new ServerGamePacketListenerImpl(h.getLevel().getServer(),local,player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(),false)) {
            @Override public boolean isAcceptingMessages() { return true; }
            @Override public void send(Packet<?> packet) {}
        };
        return player;
    }

    @GameTest(template="arena",batch="pearl_blink",timeoutTicks=100)
    public static void splitLandingCost(GameTestHelper h) {
        ready(h,()->new PearlBlinkGameTestCases(h).landingCost());
    }

    @GameTest(template="arena",batch="pearl_blink",timeoutTicks=100)
    public static void splitPearlTeleport(GameTestHelper h) {
        ready(h,()->new PearlBlinkGameTestCases(h).transfer());
    }
}
