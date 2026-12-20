package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.GraftWeave;
import com.abovethememe.core.conceptknife.PaperDrop;
import com.abovethememe.core.conceptknife.GraftSlot;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static org.junit.jupiter.api.Assertions.*;

class PaperThreadsTest {
    @Test void keepTheNameTogetherAndLeaveStatsInTheTooltip() {
        assertEquals("微缩体型",PaperThreads.characters("微缩体型法则 (高1.0m · ×0.56)",6));
        assertEquals("可食用",PaperThreads.characters("剥离特性纸 [可食用概念 (4饱食度)]",7));
        assertEquals("无法破坏",PaperThreads.characters("【已嫁接】无法破坏 (Unbreakable)",0));
        assertEquals("影袭",PaperThreads.characters("§d[技能] 影袭",2));
        assertEquals("Speed",PaperThreads.characters("Severed Trait Paper [Speed Lv.3]",5));
        assertEquals("药性",PaperThreads.characters("",5));
    }

    @Test void neitherEndpointMovesWhenTheThreadTightens() {
        for (int side:new int[]{1,-1}) {
            var leaf=PaperArt.pose(534,300,side,2.7f,1);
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
