package com.abovethememe.network;

import com.abovethememe.capability.flat2d.Flat2dCapabilityImpl;
import com.abovethememe.core.dayun.FoldMap;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.*;
import static org.junit.jupiter.api.Assertions.*;

class SyncFlat2dPacketTest {
    @Test void foldedStairThenInventoryRideAndBoatKeepIndependentPayloads() {
        var cap=new Flat2dCapabilityImpl();
        cap.set2d(true);
        cap.setSurfaceMode(SURFACE_CLING);
        cap.setFold(new FoldMap.Pose(-.42f,.2f,.51f,false,false,-.5f));
        var path=new net.minecraft.world.phys.Vec3(-.16,0,.14);
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            SyncFlat2dPacket.encode(SyncFlat2dPacket.from(4,cap).route(path),buf);
            cap.setSurfaceMode(STANDING_PAPER);
            cap.setCarrier(3,900);
            SyncFlat2dPacket.encode(SyncFlat2dPacket.from(4,cap),buf);
            var rejoin=new Flat2dCapabilityImpl();
            rejoin.deserializeNBT(cap.serializeNBT());
            assertFalse(rejoin.ridingSurface());
            cap.setCarrier(0,-1);
            cap.setOrigami(1);
            SyncFlat2dPacket.encode(SyncFlat2dPacket.from(4,cap),buf);
            var step=SyncFlat2dPacket.decode(buf);
            assertEquals(-.5f,step.fold().depth());
            assertEquals(0,step.path().distanceTo(path),.0002);
            var riding=SyncFlat2dPacket.decode(buf);
            assertEquals(3,riding.carrierKind());
            assertEquals(900,riding.carrierId());
            assertNull(riding.fold());
            var boat=SyncFlat2dPacket.decode(buf);
            assertEquals(0,boat.carrierKind());
            assertEquals(1,boat.origami());
            assertEquals(0,buf.readableBytes());
        } finally {buf.release();}
    }
    @Test void freeRoamKeepsTheOldStandingPacketLengthAndResetsOnAttachment() {
        var cap=new Flat2dCapabilityImpl();
        cap.set2d(true);
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            SyncFlat2dPacket.encode(SyncFlat2dPacket.from(7,cap),buf);
            int size=buf.readableBytes();
            cap.setFreeRoam(true);
            SyncFlat2dPacket.encode(SyncFlat2dPacket.from(7,cap),buf);
            assertEquals(2*size,buf.readableBytes());
            assertFalse(SyncFlat2dPacket.decode(buf).freeRoam());
            var packet=SyncFlat2dPacket.decode(buf);
            assertTrue(packet.freeRoam());
            assertNull(packet.fold());
            assertEquals(STANDING_PAPER.ordinal(),packet.surfaceModeOrdinal());
            assertEquals(0,buf.readableBytes());
            var saved=new Flat2dCapabilityImpl();
            saved.deserializeNBT(cap.serializeNBT());
            assertTrue(saved.isFreeRoam());
            saved.setSurfaceMode(SURFACE_CLING);
            assertFalse(saved.isFreeRoam());
            saved.setFreeRoam(true);
            assertFalse(saved.isFreeRoam());
            cap.resetTo3d();
            assertFalse(cap.isFreeRoam());
        } finally { buf.release(); }
    }

    @Test void oldSnapshotsAndFoldedContactsCanFollowOneAnother() {
        var cap=new Flat2dCapabilityImpl();
        cap.set2d(true);
        cap.setSurfaceMode(SURFACE_CLING);
        cap.setAttachedFace(Direction.WEST);
        cap.setAttachedBlockPos(new BlockPos(27_890_123,-41,-20_123_456));
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            SyncFlat2dPacket.encode(SyncFlat2dPacket.from(7,cap),buf);
            int size=buf.readableBytes();
            for (boolean section:new boolean[]{true,false}) {
                cap.setFold(new FoldMap.Pose(-.5f,.2498f,(float)Math.PI,section,!section));
                SyncFlat2dPacket.encode(SyncFlat2dPacket.from(7,cap),buf);
            }
            assertEquals(3*size+12,buf.readableBytes());
            assertNull(SyncFlat2dPacket.decode(buf).fold());
            for (boolean section:new boolean[]{true,false}) {
                var packet=SyncFlat2dPacket.decode(buf);
                assertEquals(7,packet.entityId());
                assertEquals(SURFACE_CLING.ordinal(),packet.surfaceModeOrdinal());
                assertEquals(cap.getAttachedBlockPos(),packet.attachedBlockPos());
                assertFalse(packet.freeRoam());
                assertEquals(section,packet.fold().section());
                assertEquals(!section,packet.fold().around());
                assertEquals(-.5,packet.fold().x(),1e-6);
                assertEquals(.2498,packet.fold().y(),1e-5);
                assertEquals(Math.PI,packet.fold().angle(),1e-5);
            }
            assertEquals(0,buf.readableBytes());
        } finally { buf.release(); }
    }

    @Test void persistedCoordinatesAreClearedOnLeavingThePlane() {
        var cap=new Flat2dCapabilityImpl();
        cap.set2d(true);
        cap.setSurfaceMode(SURFACE_CLING);
        cap.setFold(new FoldMap.Pose(.15f,.2f,-.23f,false,true));
        var copy=new Flat2dCapabilityImpl();
        copy.copyFrom(cap);
        assertEquals(cap.getFold(),copy.getFold());
        copy.setSurfaceMode(STANDING_PAPER);
        assertNull(copy.getFold());
        cap.deserializeNBT(copy.serializeNBT());
        assertNull(cap.getFold());
        cap.setSurfaceMode(SURFACE_CLING);
        cap.setFold(new FoldMap.Pose(.1f,.2f,.4f,true));
        copy.copyFrom(cap);
        assertTrue(copy.inSection());
        copy.resetTo3d();
        assertFalse(copy.inSection());
        assertNull(copy.getFold());
    }
}
