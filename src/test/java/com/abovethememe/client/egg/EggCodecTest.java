package com.abovethememe.client.egg;

import com.abovethememe.core.egg.EggPhoto;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.Arrays;
import java.util.Random;

import static com.abovethememe.core.egg.EggPhoto.*;
import static org.junit.jupiter.api.Assertions.*;

final class EggCodecTest {
    private static EggPhoto encode(int session, boolean menu, byte[] pixels) throws IOException {
        return new EggCodec.Encoder().next(session,menu,new EggCodec.Pixels(WIDTH,HEIGHT,pixels),1);
    }

    @Test void losslessAtNativeMenuSizeAndIdleRefresh() throws IOException {
        byte[] pixels = new byte[MAX_WIDTH*MAX_HEIGHT*3];
        for (int i=0;i<pixels.length;i++) pixels[i] = (byte)(i/23);
        var source = new EggCodec.Pixels(MAX_WIDTH,MAX_HEIGHT,pixels);
        var encoder = new EggCodec.Encoder();
        var photo = encoder.next(3,true,source,1);
        assertTrue(photo.lossless());
        var result = new EggCodec.Decoder().next(photo);
        assertEquals(MAX_WIDTH,result.width());
        assertEquals(MAX_HEIGHT,result.height());
        assertArrayEquals(pixels,result.bgr());
        assertNull(encoder.next(3,true,source,80_000_000L));
        assertSame(photo,encoder.next(3,true,source,550_000_000L));
        assertNotSame(photo,encoder.next(4,true,source,560_000_000L));
        var data = photo.bytes();
        assertNull(new EggCodec.Decoder().next(new EggPhoto(3,true,Arrays.copyOf(data,data.length-1))));
        assertNull(new EggCodec.Decoder().next(new EggPhoto(3,true,Arrays.copyOf(data,data.length+1))));
        data[4]=127;
        assertFalse(photo.valid());
    }

    @Test void deltaHasExactColoursEvenIfIntermediateFramesAreSkipped() throws IOException {
        var encoder = new EggCodec.Encoder();
        var decoder = new EggCodec.Decoder();
        byte[] background = new byte[WIDTH*HEIGHT*3];
        var first = encoder.next(7,true,new EggCodec.Pixels(WIDTH,HEIGHT,background),1);
        assertTrue(first.reference());
        assertNotNull(decoder.next(first));
        byte[] pixels = background.clone();
        Arrays.fill(pixels,1410,1530,(byte)-1);
        assertTrue(encoder.next(7,true,new EggCodec.Pixels(WIDTH,HEIGHT,pixels),33_000_000L).differential());
        pixels = pixels.clone();
        pixels[5] = 114;
        var last = encoder.next(7,true,new EggCodec.Pixels(WIDTH,HEIGHT,pixels),67_000_000L);
        assertTrue(last.differential());
        assertNull(new EggCodec.Decoder().next(last));
        assertArrayEquals(pixels,decoder.next(last).bgr());
        assertTrue(encoder.next(7,true,new EggCodec.Pixels(WIDTH,HEIGHT,pixels),980_000_000L).reference());
    }

    @Test void receiptsControlPacingAndRecoverFromDelay() {
        var flow = new EggFlow();
        long clock = 1_000_000_000L;
        int id = flow.sent(clock,80_000);
        flow.acknowledge(id,clock + 50_000_000L);
        clock += 500_000_000L;
        flow.acknowledge(flow.sent(clock,85_000),clock + 220_000_000L);
        assertTrue(flow.width(false) < WIDTH);
        for(int i=0;i<48;i++) {
            clock += 60_000_000L;
            flow.acknowledge(flow.sent(clock,60_000),clock + 54_000_000L);
        }
        assertEquals(WIDTH,flow.width(false));
        for(int i=0;i<8;i++) flow.sent(clock,60_000);
        assertFalse(flow.ready(clock+80_000_000L));
        assertTrue(flow.ready(clock+400_000_000L));
        flow.reset();
        assertTrue(flow.ready(clock+410_000_000L));
    }

    @Test void preservesChannelsAndRows() throws IOException {
        byte[] pixels = new byte[WIDTH*HEIGHT*3];
        for (int i=0; i<pixels.length; i+=3) pixels[i < pixels.length/2 ? i : i+2] = (byte)255;
        EggPhoto photo = encode(7,true,pixels);
        assertNotNull(photo);
        assertTrue(photo.valid());
        byte[] decoded = new EggCodec.Decoder().next(photo).bgr();
        assertNotNull(decoded);
        assertTrue((decoded[0]&255)>245 && (decoded[2]&255)<10);
        assertTrue((decoded[decoded.length-1]&255)>245 && (decoded[decoded.length-3]&255)<10);
    }

    @Test void packetsAreBoundedAndReassembledInOrder() throws IOException {
        byte[] pixels = new byte[WIDTH*HEIGHT*3];
        new Random(91).nextBytes(pixels);
        // Deterministic texture with a high-contrast interface over flat sky.
        Arrays.fill(pixels,0,pixels.length/2,(byte)123);
        EggPhoto photo = encode(9,false,pixels);
        assertNotNull(photo);
        byte[] bytes = photo.bytes();
        assertTrue(bytes.length > CHUNK && bytes.length <= MAX_BYTES);
        var receiver = new Assembly();
        EggPhoto complete = null;
        for (int i=0; i<bytes.length; i+=CHUNK) {
            assertNull(complete);
            complete = receiver.accept(9,false,bytes.length,i,Arrays.copyOfRange(bytes,i,Math.min(i+CHUNK,bytes.length)),5);
        }
        assertNotNull(complete);
        assertArrayEquals(bytes,complete.bytes());
        assertNotNull(new EggCodec.Decoder().next(complete));
        byte[] first = Arrays.copyOf(bytes,CHUNK);
        byte[] second = Arrays.copyOfRange(bytes,CHUNK,Math.min(2*CHUNK,bytes.length));
        assertNull(receiver.accept(9,false,bytes.length,CHUNK,second,9));
        assertNull(receiver.accept(9,false,bytes.length,0,first,10));
        assertNull(receiver.accept(9,false,bytes.length,CHUNK,second,32));
        assertNull(receiver.accept(9,false,Integer.MAX_VALUE,0,first,33));
    }

    @Test void rejectsUnknownDimensionsAndMetadata() throws IOException {
        byte[] pixels = new byte[WIDTH*HEIGHT*3];
        new Random(27).nextBytes(pixels);
        var photo = encode(1,true,pixels);
        assertNotNull(photo);
        assertTrue(photo.valid());
        var data = photo.bytes();
        for (int i=2;i+9<data.length;i++) {
            if ((data[i]&255)==255 && (data[i+1]&255)==192) {
                data[i+5]=127;
                break;
            }
        }
        assertNull(new EggCodec.Decoder().next(photo));
        assertFalse(new EggPhoto(9,false,new byte[MAX_BYTES+1]).valid());
        assertFalse(new EggPhoto(9,false,new byte[]{-1,-40,-1,-39}).valid());
    }
}