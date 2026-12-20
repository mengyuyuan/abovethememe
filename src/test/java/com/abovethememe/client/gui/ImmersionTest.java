package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.BrushTraces;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.GraftWeave;
import com.abovethememe.network.XiaoshiPacket;
import com.abovethememe.yulong.FieldLog;
import com.abovethememe.yulong.StationNotes;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static com.abovethememe.client.gui.ThreadMatter.Kind.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static org.junit.jupiter.api.Assertions.*;

class ImmersionTest {
    private static ThreadMatter.Kind classify(String key,String title,int bit) {
        return ThreadMatter.classify(new TraitEntry(KIND_BLOCK_TRAIT,bit,key,title,"",false));
    }

    @Test void wireMaterialsUseTheMechanicEvenWithAnUntranslatedTitle() {
        assertEquals(PRISM,classify("othermod:material","透光性",BlockMechanicManager.BLOCK_TRANSPARENCY));
        assertEquals(PRISM,classify("othermod:occlusion","",BlockMechanicManager.BLOCK_OPACITY));
        assertEquals(WEIGHT,classify("","",BlockMechanicManager.BLOCK_GRAVITY));
        assertEquals(LIFE,classify("bio:health","",0));
        assertEquals(TIME,classify("time_stop","",0));
        assertEquals(VOICE,classify("bio:voice","",0));
        assertEquals(MEMORY,classify("othermod:memory","",0));
        assertEquals(SURFACE,classify("","贴图",0));
        assertEquals(FIRE,classify("skill:fire_breath","",0));
        assertEquals(FROST,classify("skill:ice_bolt","",0));
        assertEquals(ARC,classify("skill:lightning","",0));
        assertEquals(POWER,classify("skill:abc","",0));
    }

    @Test void closingSeamDoesNotChangeInkOrPacketLength() {
        var buffer=new FriendlyByteBuf(Unpooled.buffer());
        try {
            for(int mode:new int[]{MODE_SELF,MODE_ENTITY,MODE_BLOCK,MODE_CONTAINER_SLOT}) {
                for(int ink=0;ink<12;ink++) {
                    int size=-1;
                    for(int flag:new int[]{0,64}) {
                        var seam=new GraftWeave(17,mode,8,mode==MODE_CONTAINER_SLOT?7:-1,Vec3.ZERO,ink|flag,true);
                        GraftWeave.encode(seam,buffer);
                        if(size<0) size=buffer.readableBytes();
                        assertEquals(size,buffer.readableBytes());
                        var received=GraftWeave.decode(buffer);
                        assertEquals(flag!=0,received.restored());
                        assertEquals(ink,received.tone());
                        assertEquals(seam,received);
                        assertFalse(buffer.isReadable());
                    }
                }
            }
        } finally { buffer.release(); }
    }

    @Test void localScriptAndVisibleBodyReferenceTravelTogether() {
        var buffer=new FriendlyByteBuf(Unpooled.buffer());
        try {
            var text=new RealityLogEntry.ClientView(34,"DAMAGE","6:30","text",false,false,
                    "狼","羊","fang",5,0);
            var history=new BrushTraces("minecraft:overworld",List.of(
                    new BrushTraces.Mark(text,new BlockPos(-4,89,7),1240),
                    new BrushTraces.Mark(text,new BlockPos(0,-19,-6))));
            BrushTraces.encode(history,buffer);
            assertEquals(history,BrushTraces.decode(buffer));
            assertFalse(buffer.isReadable());
        } finally { buffer.release(); }
    }

    @Test void plainDispatchRemainsOneByteAndArchiveNotesStayInTheirOwnFrame() {
        var buffer=new FriendlyByteBuf(Unpooled.buffer());
        try {
            var regular=new XiaoshiPacket.Call(3);
            var request=new XiaoshiPacket.Call(FieldLog.READ,"concept_knife","");
            var write=new XiaoshiPacket.Call(FieldLog.WRITE,"impostor","门".repeat(FieldLog.NOTE_LENGTH));
            var pin=new XiaoshiPacket.Call(FieldLog.PIN,"memory_camera","178285d4-b24d-4bdc-a905-12c853c35bd1");
            XiaoshiPacket.Call.write(regular,buffer);
            assertEquals(1,buffer.readableBytes());
            XiaoshiPacket.Call.write(request,buffer);
            XiaoshiPacket.Call.write(write,buffer);
            XiaoshiPacket.Call.write(pin,buffer);
            assertEquals(regular,XiaoshiPacket.Call.read(buffer));
            assertEquals(request,XiaoshiPacket.Call.read(buffer));
            assertEquals(write,XiaoshiPacket.Call.read(buffer));
            assertEquals(pin,XiaoshiPacket.Call.read(buffer));
            assertFalse(buffer.isReadable());
        } finally { buffer.release(); }
    }

    @Test void handoversRemainOneLineAndNeverSplitASurrogatePair() {
        assertEquals("过门 后 核对",StationNotes.clean("  过门\r\n后  \u202e核对  "));
        assertEquals("",StationNotes.clean("\u00a7\t\n\u200b"));
        assertEquals("甲".repeat(119),StationNotes.clean("甲".repeat(119)+"🐉"));
        assertEquals("甲".repeat(118)+"🐉",StationNotes.clean("甲".repeat(118)+"🐉后"));
    }
}
