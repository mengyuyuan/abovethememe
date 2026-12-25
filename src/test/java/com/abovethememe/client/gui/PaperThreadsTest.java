package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.GraftWeave;
import com.abovethememe.core.conceptknife.PaperContent;
import com.abovethememe.core.conceptknife.PaperDrop;
import com.abovethememe.core.conceptknife.GraftSlot;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static org.junit.jupiter.api.Assertions.*;

class PaperThreadsTest {
    @Test void aPaperHasStableEnchantmentScriptAndNoLiteralMetadata() {
        var one=new PaperContent("鱿鱼外观","形貌","化身","鱿鱼","ThreadQA","minecraft:squid",3);
        var two=new PaperContent("鱿鱼外观","形貌","化身","鱿鱼","另一个来源","minecraft:squid",3);
        String[] script=PaperTitle.inscription(one);
        assertArrayEquals(script,PaperTitle.inscription(one));
        assertFalse(java.util.Arrays.equals(script,PaperTitle.inscription(two)));
        for(String word:script) assertTrue(word.matches("[a-z ]+"));
        assertEquals("鱿鱼外观",one.title());
    }

    @Test void thirdPersonObserversOnlySeeInkAndAnonymousGlyphs() {
        var seal=PaperPalm.seal(4);
        assertEquals(new PaperContent("","","","","","",4),seal);
        assertArrayEquals(PaperTitle.inscription(seal),PaperTitle.inscription(PaperPalm.seal(4)));
        assertFalse(java.util.Arrays.equals(PaperTitle.inscription(seal),PaperTitle.inscription(PaperPalm.seal(2))));
    }

    @Test void aLongInscriptionKeepsItsQualifierAndCodePoints() {
        String name="⚔ 龙脊的真龙虚影与九龙拉棺 · 第九重";
        String[] lines=PaperTitle.lines(name);
        assertTrue(lines.length>1);
        assertEquals(name,String.join("",lines));
        assertEquals("鱿鱼外观",PaperTitle.lines("鱿鱼外观")[0]);
    }

    @Test void neitherEndpointMovesWhenTheThreadTightens() {
        for (int side:new int[]{1,-1}) {
            var leaf=new PaperArt.Sheet(267+side*115,182,1,.11f*side,side);
            assertTrue((leaf.eyeX()-leaf.cx())*side<0);
            var loose=PaperArt.path(leaf.eyeX(),leaf.cy(),267,156,1,2.7f,0);
            var taut=PaperArt.path(leaf.eyeX(),leaf.cy(),267,156,1,2.7f,1);
            for (var thread:new ThreadCanvas.Silk[]{loose,taut}) {
                assertEquals(leaf.eyeX(),thread.atX(0),.001);
                assertEquals(leaf.cy(),thread.atY(0),.001);
                assertEquals(267,thread.atX(1),.001);
                assertEquals(156,thread.atY(1),.001);
            }
            assertTrue(loose.atY(.5f)>taut.atY(.5f));
        }
    }

    @Test void encodeSlotAndWorldReceiptsWithoutItemData() {
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (var msg:new GraftWeave[]{
                    new GraftWeave(4,MODE_CONTAINER_SLOT,12,91,Vec3.ZERO,3,false),
                    new GraftWeave(117,MODE_ITEM_ENTITY,1211,-1,new Vec3(-1.5,67,9502),7,false),
                    new GraftWeave(213,MODE_BLOCK,-1,-1,new Vec3(24000000.5,-32.5,215.5),8,true)}) {
                GraftWeave.encode(msg,buf);
                assertTrue(buf.readableBytes()<=36);
                assertEquals(msg,GraftWeave.decode(buf));
                assertFalse(buf.isReadable());
            }
            var pick=new PaperDrop(750);
            PaperDrop.encode(pick,buf);
            assertEquals(pick,PaperDrop.decode(buf));
            var slots=new GraftSlot(18,44);
            GraftSlot.encode(slots,buf);
            assertEquals(2,buf.readableBytes());
            assertEquals(slots,GraftSlot.decode(buf));
            assertFalse(buf.isReadable());
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }
}
