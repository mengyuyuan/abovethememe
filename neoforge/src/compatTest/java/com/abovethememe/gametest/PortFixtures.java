package com.abovethememe.gametest;

import net.minecraft.server.level.ServerLevel;

/** NeoForge's FakePlayer cannot ride and has no connection for menu negotiation. */
public final class PortFixtures {
    public static net.minecraft.server.level.ServerPlayer rider(ServerLevel level,com.mojang.authlib.GameProfile profile) {
        return rider(level,profile,packet->{});
    }
    static net.minecraft.server.level.ServerPlayer rider(ServerLevel level,com.mojang.authlib.GameProfile profile,
            java.util.function.Consumer<net.minecraft.network.protocol.Packet<?>> sink) {
        var actor=new net.minecraft.server.level.ServerPlayer(level.getServer(),level,profile,net.minecraft.server.level.ClientInformation.createDefault());
        actor.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND) {
                    private final io.netty.channel.embedded.EmbeddedChannel local = new io.netty.channel.embedded.EmbeddedChannel();
                    @Override public io.netty.channel.Channel channel() { return local; }
                }, actor,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) { sink.accept(packet); }
        };
        return actor;
    }
    static java.util.Optional<org.apache.commons.lang3.tuple.Pair<net.neoforged.neoforge.items.IItemHandler,Object>> handler(
            net.minecraft.world.level.Level level,double x,double y,double z,net.minecraft.core.Direction face) {
        var pos=net.minecraft.core.BlockPos.containing(x,y,z);
        var handler=level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,pos,face);
        var port=com.abovethememe.core.conceptknife.MachineAutomation.port(level,pos);
        return java.util.Optional.ofNullable(handler).map(h->org.apache.commons.lang3.tuple.Pair.of(h,
                port == null ? level.getBlockEntity(pos):port));
    }
}
