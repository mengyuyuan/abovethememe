package com.abovethememe.photo;

import java.nio.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class FilmGeometryTest {
    private static final int STRIDE=24;

    @Test void bothLoaderFamiliesActivateTheWorldAndBufferObservers() throws Exception {
        // Fabric generates its base client list from the matching Forge / NeoForge file.
        for (String root:List.of("src","neoforge/src")) {
            var config=Path.of(root,"main/resources/abovethememe.mixins.json");
            var json=com.google.gson.JsonParser.parseString(Files.readString(config)).getAsJsonObject();
            var client=json.getAsJsonArray("client");
            for (var name:List.of("client.PhotoOffsetMixin","client.PhotoWorldDrawMixin"))
                assertTrue(client.contains(new com.google.gson.JsonPrimitive(name)),config+" needs "+name);
        }
    }

    private static void point(ByteBuffer data,float x,float y,float u,float v) {
        data.putFloat(x).putFloat(y).putFloat(0);
        data.put((byte)0xab).put((byte)0xcd).put((byte)0xef).put((byte)0x80);
        data.putFloat(u).putFloat(v);
    }
    private static FilmGeometry strips(int count,boolean differentTiles) {
        ByteBuffer data=ByteBuffer.allocate(7+4*count*STRIDE).order(ByteOrder.nativeOrder());
        data.position(7);
        for (int i=0;i<count;i++) {
            int x=i<count/2?i:i+500;
            float u=differentTiles?(float)i/count:0;
            point(data,x,0,u,0);
            point(data,x+1,0,1,0);
            point(data,x+1,1,1,1);
            point(data,x,1,u,1);
        }
        data.flip().position(7);
        var mesh=new FilmGeometry(data,STRIDE,12,16,count*4,FilmGeometry.QUADS);
        assertEquals(7,data.position());
        assertTrue(mesh.bytes.isReadOnly());
        return mesh;
    }

    @Test void captureLeavesRendererBufferPositionAndColoursIntact() {
        var data=strips(8,false);
        assertEquals(0x80abcdef,data.colour(1));
        assertEquals(1f,data.u(1));
        assertEquals(1f,data.w(2));
        assertEquals(504f,data.x(16));
        assertEquals(2f,data.area(0));
        assertThrows(IllegalArgumentException.class,()->new FilmGeometry(data.bytes,STRIDE,12,16,33,0));
        assertThrows(IllegalArgumentException.class,()->new FilmGeometry(data.bytes,11,12,16,3,0));
        assertThrows(IllegalArgumentException.class,()->new FilmGeometry(data.bytes,STRIDE,12,18,3,0));
    }
    @Test void stripsAndFansKeepWindingAndTurnTrianglesIntoQuads() {
        var bytes=ByteBuffer.allocate(5*12);
        var strip=new FilmGeometry(bytes,12,-1,-1,5,FilmGeometry.STRIP);
        var fan=new FilmGeometry(bytes,12,-1,-1,5,FilmGeometry.FAN);
        assertArrayEquals(new int[]{0,1,2,2,2,1,3,3,2,3,4,4},strip.select(4));
        assertArrayEquals(new int[]{0,1,2,2,0,2,3,3,0,3,4,4},fan.select(4));
        assertEquals(-1,strip.colour(1));
        assertEquals(0,strip.u(1));
    }
    @Test void ribbonReductionDoesNotJoinSeparateSpellTrails() {
        var mesh=strips(100,false);
        assertTrue(mesh.ribbons());
        var chosen=mesh.ribbons(10);
        assertEquals(40,chosen.length);
        for (int i=0;i<40;i+=4) {
            assertEquals(10,mesh.x(chosen[i+1])-mesh.x(chosen[i]));
            assertEquals(mesh.x(chosen[i+1]),mesh.x(chosen[i+2]));
        }
        assertEquals(50,mesh.x(chosen[17]));
        assertEquals(550,mesh.x(chosen[20]));
        assertEquals(100*4,mesh.ribbons(225).length);
    }
    @Test void repeatedTilesSharePixelsAndIndependentTilesFitTheAtlas() {
        for (boolean effect:new boolean[]{true,false}) {
            int limit=effect?224:512;
            var map=new short[8*limit];
            var repeated=strips(60,false);
            var shared=FilmSwatches.pack(repeated,repeated.select(limit),map,effect);
            assertEquals(1,shared.size());
            assertArrayEquals(Arrays.copyOf(map,8),Arrays.copyOfRange(map,map.length-8,map.length));
            var dense=strips(2400,true);
            var selection=dense.select(limit);
            assertArrayEquals(selection,dense.select(limit));
            var tiles=FilmSwatches.pack(dense,selection,map,effect);
            assertEquals(limit,tiles.size());
            int side=effect?96:192;
            var pixels=new BitSet(side*side);
            for (var tile:tiles) {
                assertTrue(tile.x()+tile.width()<=side && tile.y()+tile.height()<=side);
                for (int y=tile.y();y<tile.y()+tile.height();y++) {
                    int offset=y*side+tile.x();
                    assertTrue(pixels.nextSetBit(offset)==-1 || pixels.nextSetBit(offset)>=offset+tile.width());
                    pixels.set(offset,offset+tile.width());
                }
            }
            for (short value:map) assertTrue(value>0 && value<FilmUv.UNIT);
        }
    }
    private static byte[] layer(boolean glow) throws Exception {
        var ink=new FilmArt.Ink(1,1,new int[]{0x802080ff},glow,glow);
        var frame=new FilmArt.Frame(0,List.of(new FilmArt.Quad(0,-1,new short[20])));
        return new FilmArt("",1,List.of(ink),List.of(frame)).bytes();
    }
    @Test void versionOneAndGlowingLayersBothSurviveTransport() throws Exception {
        for (boolean glow:new boolean[]{false,true}) {
            byte[] bytes=layer(glow);
            assertEquals(glow?2:1,bytes[0]);
            var raw=FilmForm.unpack(FilmForm.pack(bytes),bytes.length);
            assertArrayEquals(bytes,raw);
            assertArrayEquals(bytes,FilmForm.unpack(bytes,bytes.length));
            assertNull(FilmForm.unpack(bytes,bytes.length-1));
            var ink=FilmForm.read(FilmForm.key(raw),raw).ink().get(0);
            assertEquals(glow,ink.emissive());
            assertEquals(glow,ink.additive());
            assertEquals(0x802080ff,ink.rgba()[0]);
        }
        assertEquals(0xff104080,FilmTint.light(0x802080ff));
    }
    @Test void malformedLightMasksAndTruncatedLayersAreRejected() throws Exception {
        var unknown=layer(true);
        ByteBuffer.wrap(unknown).putInt(5,3);
        assertNull(FilmArt.read(unknown));
        var noGlow=layer(true);
        ByteBuffer.wrap(noGlow).putInt(5,0);
        assertNull(FilmArt.read(noGlow));
        var bytes=layer(true);
        for (int i=0;i<bytes.length;i++) assertNull(FilmArt.read(Arrays.copyOf(bytes,i)));
        assertNull(FilmArt.read(Arrays.copyOf(bytes,bytes.length+1)));
    }
}
