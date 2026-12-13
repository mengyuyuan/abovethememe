package com.abovethememe;

import com.abovethememe.core.dayun.FoldBridge;
import com.abovethememe.network.FoldBridgePacket;
import com.abovethememe.network.ShadowRidePacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SurfaceTravelTest {
    @Test void turnAlwaysTargetsTheCloserDirectionOfTheSpan() {
        BlockPos a = new BlockPos(24000000,80,-24000000);
        for (BlockPos b : new BlockPos[]{a.south(11),a.west(7),a.offset(8,0,-6)}) {
            for (int yaw=-720;yaw<=720;yaw+=7) {
                float correction=FoldBridge.turn(a,b,yaw);
                assertTrue(Math.abs(correction)<=90);
                assertEquals(0,FoldBridge.offset(a,b,yaw+correction),.0001);
                assertEquals(-FoldBridge.offset(b,a,yaw),FoldBridge.offset(a,b,yaw),1e-9);
            }
        }
    }

    @Test void sixDegreesOfErrorAtElevenBlocksNeedsALeftTurn() {
        BlockPos a=BlockPos.ZERO,b=a.south(11);
        assertEquals(-1.15,FoldBridge.offset(a,b,6),.005);
        assertEquals(-6,FoldBridge.turn(a,b,6),.01);
        assertEquals(6,FoldBridge.turn(a,b,174),.01);
        assertTrue(Math.abs(FoldBridge.offset(a,b,3))<.7);
    }

    @Test void projectionWireFormatKeepsNegativeFeedbackAndExpiry() {
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (int state : new int[]{-1,0,8,600}) {
                var message=new FoldBridgePacket(705,new BlockPos(15,-52,42),new BlockPos(20,-52,33),
                        state>8?3:2,state);
                FoldBridgePacket.encode(message,buf);
                assertEquals(message,FoldBridgePacket.decode(buf));
            }
            FoldBridgePacket.Mark.encode(new FoldBridgePacket.Mark(),buf);
            assertEquals(0,buf.readableBytes(),"Mark cannot submit arbitrary world positions");
        } finally {
            buf.release();
        }
    }

    @Test void shadowWireFormatDistinguishesStepInitialLinkAndLeaving() {
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (ShadowRidePacket p:new ShadowRidePacket[]{
                    new ShadowRidePacket(255,300,null,0),
                    new ShadowRidePacket(255,300,new Vec3(-5.75,20.02,123.4),.95f),
                    new ShadowRidePacket(255,-1,null,0)}) {
                ShadowRidePacket.encode(p,buf);
                assertEquals(p,ShadowRidePacket.decode(buf));
            }
            assertEquals(0,buf.readableBytes());
        } finally {
            buf.release();
        }
    }
}
