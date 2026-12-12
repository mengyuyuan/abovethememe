package com.abovethememe;

import com.abovethememe.core.conceptknife.LoomSession;
import com.abovethememe.network.LoomPatternsPacket;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class LoomPacketTest {
    @Test void patternOrderAndFullRegistryIdsSurviveLargeAndEmptyPalettes() {
        var wire=new FriendlyByteBuf(Unpooled.buffer());
        try {
            var choices=IntStream.range(0,LoomSession.MAX)
                    .mapToObj(i->new ResourceLocation("demo","template/design_"+i)).toList();
            var open=new LoomPatternsPacket(37,choices);
            var clear=new LoomPatternsPacket(37,List.of());
            LoomPatternsPacket.encode(open,wire);
            LoomPatternsPacket.encode(clear,wire);
            assertEquals(open,LoomPatternsPacket.decode(wire));
            assertEquals(clear,LoomPatternsPacket.decode(wire));
            assertFalse(wire.isReadable());
        } finally { wire.release(); }
    }

    @Test void selectionUsesRegistryKeyBeyondVanillaSignedByteRange() {
        var wire=new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (String mod:List.of("first","second")) {
                var choice=new LoomPatternsPacket.Choose(12,new ResourceLocation(mod,"pattern/190"));
                LoomPatternsPacket.Choose.encode(choice,wire);
                assertEquals(choice,LoomPatternsPacket.Choose.decode(wire));
                assertFalse(wire.isReadable());
            }
        } finally { wire.release(); }
    }

    @Test void invalidPatternCountRejectedBeforeReadingEntries() {
        for (int count:new int[]{-1,LoomSession.MAX+1,Integer.MAX_VALUE}) {
            var wire=new FriendlyByteBuf(Unpooled.buffer());
            try {
                wire.writeVarInt(4);
                wire.writeVarInt(count);
                assertThrows(DecoderException.class,()->LoomPatternsPacket.decode(wire));
            } finally { wire.release(); }
        }
    }
}
