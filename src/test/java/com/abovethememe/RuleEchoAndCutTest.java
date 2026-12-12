package com.abovethememe;

import com.abovethememe.client.vfx.ConceptCutMesh;
import com.abovethememe.core.resonance.EchoSource;
import com.abovethememe.network.RuleEchoPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class RuleEchoAndCutTest {
    @Test void registeredSourcesOnly() {
        ResourceLocation acid = ResourceLocation.tryParse("spore:acid");
        assertNotNull(acid);
        for (String spec : new String[]{"effect:spore:acid", "mod_vfx|spore:acid|test", "observed_strike|spore:acid;2;4|name"}) {
            assertEquals(acid, EchoSource.firstId(spec, acid::equals));
        }
        assertNull(EchoSource.firstId("x:../test", id -> true));
        assertNull(EchoSource.firstId("x:" + "a".repeat(512), id -> true));
        assertNull(EchoSource.firstId("unknown:thing", acid::equals));
        assertNull(EchoSource.firstId(null, acid::equals));
    }

    @Test void particlesUseAtlasRelativePaths() {
        assertEquals(ResourceLocation.tryParse("spore:bile_trail1"),
                EchoSource.particleKey(ResourceLocation.tryParse("spore:textures/particle/bile_trail1.png")));
        assertEquals(ResourceLocation.tryParse("demo:glow/frame_02"),
                EchoSource.particleKey(ResourceLocation.tryParse("demo:textures/particle/glow/frame_02.png")));
        assertNull(EchoSource.particleKey(ResourceLocation.tryParse("demo:textures/item/test.png")));
        assertNull(EchoSource.particleKey(ResourceLocation.tryParse("demo:textures/particle/.png")));
    }

    @Test void matchingIsSpecificAndConsistent() {
        assertEquals("acid", EchoSource.stem("particle/acid_particle_03"));
        assertEquals("bile_trail", EchoSource.stem("bile_trail1"));
        assertEquals(0, EchoSource.match("acid_trail","flame_trail"));
        assertTrue(EchoSource.match("amethyst_crash","amethyst")>0);
        assertTrue(EchoSource.match("amethyst_crash","amethyst") < EchoSource.match("amethyst_crash","amethyst_crash"));
        assertNotEquals(EchoSource.color(ResourceLocation.tryParse("test:frost")),
                EchoSource.color(ResourceLocation.tryParse("test:ember")));
    }

    @Test void boundedPacketAndNoTrailingBytes() {
        var id = ResourceLocation.tryParse("sample_mod:cool/active_effect");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for(int i=0;i<4;i++) {
                var msg = new RuleEchoPacket(i,id,new Vec3(1,-4,65),new Vec3(3,0,4),.9f,0xFFABCDEF);
                RuleEchoPacket.encode(msg,buf);
                assertTrue(buf.readableBytes()<220);
                var other = RuleEchoPacket.decode(buf);
                assertEquals(0,buf.readableBytes());
                assertEquals(id,other.source());
                assertEquals(0xABCDEF,other.rgb());
                assertEquals(1,other.direction().length(),1e-6);
                assertEquals(i,other.mode());
                assertEquals(msg.center(),other.center());
            }
            var invalid = new RuleEchoPacket(255,null,new Vec3(Double.NaN,0,0),Vec3.ZERO,Float.POSITIVE_INFINITY,-1);
            assertEquals(0,invalid.mode());
            assertEquals(1,invalid.radius());
            assertEquals(Vec3.ZERO, invalid.center());
            assertEquals(1,invalid.direction().length());
        } finally { buf.release(); }
    }

    private static final class Capture implements ConceptCutMesh.Sink {
        int vertices;
        long signature;
        @Override public void vertex(float x, float y, float z, int color, float a) {
            if (!(Math.abs(x)<4 && Math.abs(y)<4 && Math.abs(z)<4 && a>=0 && a<=1)) fail("Invalid geometry");
            vertices++;
            signature = signature * 31 + Float.floatToIntBits(x + 3*y + 7*z + .5f*a) + color;
        }
    }

    private Capture frame(int style,float time,float quality) {
        Capture out = new Capture();
        ConceptCutMesh.draw(out,style,time,0x33CCFF,741,quality);
        return out;
    }

    @Test void geometryIsDeterministicAndBounded() {
        Set<Long> shapes=new HashSet<>();
        for (int style=0;style<6;style++) {
            for (int i=0;i<100;i++) {
                var data=frame(style,i*.01f,1);
                assertEquals(0,data.vertices%4);
                assertTrue(data.vertices < 4096);
                assertEquals(data.signature,frame(style,i*.01f,1).signature);
            }
            shapes.add(frame(style,.26f,1).signature);
            assertTrue(frame(style,.26f,1).vertices > 0);
            assertEquals(0,frame(style,1,1).vertices);
            assertEquals(0,frame(style,Float.NaN,1).vertices);
        }
        assertEquals(6,shapes.size());
        assertTrue(frame(5,.34f,1).vertices > frame(5,.34f,.4f).vertices);
        assertEquals(0,frame(6,.4f,1).vertices);
    }
}
