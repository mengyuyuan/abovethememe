package com.abovethememe.client.egg;

import com.abovethememe.core.egg.EggPhoto;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.Arrays;
import java.util.Random;

import static com.abovethememe.core.egg.EggPhoto.*;
import static org.junit.jupiter.api.Assertions.*;

final class EggCodecTest {
    @Test void preservesChannelsAndRows() throws IOException {
        byte[] pixels = new byte[WIDTH*HEIGHT*3];
        for (int i=0; i<pixels.length; i+=3) pixels[i < pixels.length/2 ? i : i+2] = (byte)255;
        EggPhoto photo = EggCodec.compress(7,true,pixels);
        assertNotNull(photo);
        assertTrue(photo.valid());
        byte[] decoded = EggCodec.expand(photo);
        assertNotNull(decoded);
        assertTrue((decoded[0]&255)>245 && (decoded[2]&255)<10);
        assertTrue((decoded[decoded.length-1]&255)>245 && (decoded[decoded.length-3]&255)<10);
    }

    @Test void packetsAreBoundedAndReassembledInOrder() throws IOException {
        byte[] pixels = new byte[WIDTH*HEIGHT*3];
        new Random(91).nextBytes(pixels);
        // Deterministic texture with a high-contrast interface over flat sky.
        Arrays.fill(pixels,0,pixels.length/2,(byte)123);
        EggPhoto photo = EggCodec.compress(9,false,pixels);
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
        assertNotNull(EggCodec.expand(complete));
        byte[] first = Arrays.copyOf(bytes,CHUNK);
        byte[] second = Arrays.copyOfRange(bytes,CHUNK,Math.min(2*CHUNK,bytes.length));
        assertNull(receiver.accept(9,false,bytes.length,CHUNK,second,9));
        assertNull(receiver.accept(9,false,bytes.length,0,first,10));
        assertNull(receiver.accept(9,false,bytes.length,CHUNK,second,32));
        assertNull(receiver.accept(9,false,Integer.MAX_VALUE,0,first,33));
    }

    @Test void rejectsUnknownDimensionsAndMetadata() throws IOException {
        var photo = EggCodec.compress(1,true,new byte[WIDTH*HEIGHT*3]);
        assertNotNull(photo);
        assertTrue(photo.valid());
        var data = photo.bytes();
        for (int i=2;i+9<data.length;i++) {
            if ((data[i]&255)==255 && (data[i+1]&255)==192) {
                data[i+5]=127;
                break;
            }
        }
        assertNull(EggCodec.expand(photo));
        assertFalse(new EggPhoto(9,false,new byte[MAX_BYTES+1]).valid());
        assertFalse(new EggPhoto(9,false,new byte[]{-1,-40,-1,-39}).valid());
    }
}