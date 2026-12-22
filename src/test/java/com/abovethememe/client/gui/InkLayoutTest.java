package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.AuthorInk;
import com.abovethememe.core.authorbrush.BrushTraces;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InkLayoutTest {
    @Test void explosionSentencesUseOnlyTheRecordedSource() {
        assertEquals("末者引爆了 TNT，冲击掀走了 9 格石头。",
                TraceStory.explosion("entity.minecraft.tnt","末者","石头",9));
        assertEquals("苦力怕引爆了自己，19 格泥土随之崩碎。",
                TraceStory.explosion("entity.minecraft.creeper","","泥土",19));
        assertEquals("一块 TNT 轰然炸开，冲击掀走了 4 格方块。",
                TraceStory.explosion("entity.minecraft.tnt","","",4));
        assertTrue(TraceStory.explosion("entity.minecraft.fireball","恶魂","",5).startsWith("恶魂射出的火球"));
        assertEquals("一股不知从何而来的冲击掀走了 2 格方块。",TraceStory.explosion("","","",2));
    }

    private BrushTraces.Mark trace(String kind,String who,String what,String why,int count) {
        var entry=new RealityLogEntry.ClientView(39,kind,"20:18:19","",false,false,who,what,why,count,count);
        return new BrushTraces.Mark(entry,new BlockPos(-128,80,92));
    }

    @Test void journalAndSceneAgreeOnWhoLitTheTnt() {
        var mark=trace("DEATH","末者","猪","blast.tnt",0);
        assertEquals("末者引爆的 TNT 炸死了猪。",TraceStory.tell(mark.entry()));
        assertEquals(TraceStory.tell(mark),TraceStory.tell(mark.entry()));
        assertEquals("羊在水下咽下了最后一口气。",TraceStory.tell(trace("DEATH","","羊","drown",0)));
    }

    @Test void revisingTheResultDoesNotRepeatThePreviousInjuryOrHostility() {
        assertEquals("小满死于末者的箭。",TraceStory.tell(trace("DEATH","末者","小满","arrow",0)));
        assertEquals("小满的伤口已然愈合。",TraceStory.tell(trace("DAMAGE","末者","小满","healed",0)));
        assertEquals("小满恢复了 2.5 点生命。",TraceStory.tell(trace("DAMAGE","末者","小满","healed",25)));
        assertEquals("这一箭擦过小满，敲响了钟。",TraceStory.tell(trace("DAMAGE","末者","小满","ink_bell",0)));
        assertEquals("小满从高处坠下，所幸落脚处还有一格水。",TraceStory.tell(trace("DAMAGE","","小满","ink_water",0)));
        assertEquals("小满躲过一劫，毫发无伤。",TraceStory.tell(trace("DAMAGE","末者","小满","arrow",0)));
        assertEquals("小满被末者的箭击中，损失了 2.5 点生命。",TraceStory.tell(trace("DAMAGE","末者","小满","arrow",25)));
        assertEquals("狼放弃了对小满的追赶。",TraceStory.tell(trace("TARGET","狼","小满","clear",0)));
        assertTrue(TraceStory.tell(trace("ITEM","小满","石头","craft",3)).contains("合成了 3 个石头"));
        assertTrue(TraceStory.tell(trace("ITEM","小满","石头","obtain",2)).contains("拾起了 2 个石头"));
    }

    @Test void nearbyTracesRoundTripAndRejectExcessCounts() {
        var first=trace("EXPLOSION","末者","entity.minecraft.tnt","block.minecraft.stone",8);
        var snapshot=new BrushTraces("minecraft:overworld", List.of(first));
        var data=new FriendlyByteBuf(Unpooled.buffer());
        try {
            BrushTraces.encode(snapshot,data);
            assertEquals(snapshot,BrushTraces.decode(data));
            assertEquals(0,data.readableBytes());
            data.writeUtf("minecraft:overworld");
            data.writeByte(37);
            assertThrows(IllegalArgumentException.class,()->BrushTraces.decode(data));
            var oversized=new BrushTraces("minecraft:overworld",java.util.Collections.nCopies(37,first));
            assertThrows(IllegalArgumentException.class,()->BrushTraces.encode(oversized,data));
        } finally {
            data.release();
        }
    }

    @Test void bothColumnsAndControlsStayOnScreen() {
        for (int[] size : new int[][]{{320,240},{427,240},{534,300},{854,480},{1280,720},{3840,2160}}) {
            for (boolean split : new boolean[]{true,false}) {
                InkLayout b = InkLayout.fit(size[0],size[1],split);
                assertTrue(b.mid()-b.half()-25 >= 0);
                assertTrue(b.mid()+b.half()+25 <= size[0]);
                assertTrue(b.top()-19 >= 0);
                assertTrue(b.bottom()+27 <= size[1]);
                assertTrue(b.width() >= 105);
                assertEquals(b.mid()-b.gap()-12,b.x(0)+b.width());
                assertEquals(b.mid()+b.gap()+12,b.x(1));
                assertTrue(b.body()+b.rows(17)*17 < b.footer());
                if (split && size[0] >= 427) assertTrue(b.gap() > 0);
                if (!split) assertEquals(0,b.gap());
            }
        }
    }

    @Test void chaptersIndexAndManuscriptHaveDisjointHitAreasAtCommonScales() {
        for (int[] size : new int[][]{{320,240},{427,240},{480,270},{640,360},{1280,720}}) {
            var b=InkLayout.fit(size[0],size[1],false);
            assertTrue(b.navY()-11>=0 && b.navY()+11<b.body()-13);
            for(int n=4;n<=6;n++) {
                assertTrue(b.nav(0,n)-15>b.mid()-b.half());
                assertTrue(b.nav(n-1,n)+15<b.mid()+b.half()-17);
                assertTrue(b.nav(1,n)-b.nav(0,n)>30);
            }
            assertTrue(b.filterX(4)-b.filterX(3)>36);
            assertTrue(b.body()+3<b.indexY(0)-10);
            assertTrue(b.indexY(3)+10<b.footer()-8);
            assertTrue(b.columnX()>b.x(0)+b.indexWidth());
            assertTrue(b.columnWidth()>=4*32); // Four damage choices, including their hit areas.
            assertTrue(b.draftX()+b.draftWidth()<=size[0]-12);
            assertTrue(b.body()+b.draftHeight()+23<b.footer()-8);
        }
    }

    @Test void theWriterCanStrikeThroughAnEntryInEitherDirection() {
        var line=new InkLayout.Strike(13,40,120,100,16);
        assertTrue(line.done(13,42,125,135,129));
        assertTrue(line.done(13,121,125,52,127));
        assertTrue(line.done(13,41,127,170,123));
    }

    @Test void selectingShortStrokesAndStaleEntriesNeverCommit() {
        var line=new InkLayout.Strike(13,40,120,100,16);
        assertFalse(line.done(13,42,125,42,125));
        assertFalse(line.done(13,42,125,88,126));
        assertFalse(line.done(13,42,125,130,165));
        assertFalse(line.done(13,39,125,139,125));
        assertFalse(line.done(23,42,125,139,125));
        assertFalse(line.done(13,75,125,136,128));
    }

    @Test void receiptsContainOnlyTheStrokeAndBoundedWorldAnchors() {
        var sites=new ArrayList<BlockPos>();
        for (int i=0;i<AuthorInk.MAX_SITES;i++) sites.add(new BlockPos(-130-i,70,418+i));
        for (var kind : AuthorInk.Kind.values()) {
            var view=new AuthorInk(kind,-1,47000,7,kind==AuthorInk.Kind.UNDO?sites:List.of());
            var data=new FriendlyByteBuf(Unpooled.buffer());
            try {
                AuthorInk.encode(view,data);
                assertTrue(data.readableBytes()<=AuthorInk.MAX_SITES*8+17);
                assertEquals(view,AuthorInk.decode(data));
                assertEquals(0,data.readableBytes());
            } finally {
                data.release();
            }
        }
        sites.add(BlockPos.ZERO);
        assertThrows(IllegalArgumentException.class,()->new AuthorInk(AuthorInk.Kind.UNDO,-1,0,0,sites));
    }

    @Test void invalidAndOversizedReceiptsAreRejectedBeforeReadingSites() {
        for (int type : new int[]{0,255}) {
            var data=new FriendlyByteBuf(Unpooled.buffer());
            try {
                data.writeByte(type);
                data.writeVarInt(0);
                data.writeVarInt(0);
                data.writeVarInt(0);
                data.writeByte(type==0?AuthorInk.MAX_SITES+1:0);
                assertThrows(IllegalArgumentException.class,()->AuthorInk.decode(data));
            } finally {
                data.release();
            }
        }
    }
}
