package com.abovethememe.core.dayun;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SurfaceExitTest {
    @Test void oneHighPocketAcrossChunkEdgeFindsTheTurfDirectlyOverhead() {
        var from=new Vec3(-16.28,62.62,15.71);
        var probes=new AtomicInteger();
        var exit=SurfaceExit.nearest(from,cell->{
            probes.incrementAndGet();
            return cell.getY()==64?Vec3.atBottomCenterOf(cell):null;
        });
        assertEquals(new Vec3(-16.5,64,15.5),exit);
        assertTrue(probes.get()<300);
    }

    @Test void realStandingHeightAndDistanceWinOverSearchOrder() {
        var from=new Vec3(.96,1.0,.99);
        var exit=SurfaceExit.nearest(from,cell->{
            if (cell.equals(new BlockPos(0,2,0))) return Vec3.atBottomCenterOf(cell);
            if (cell.equals(new BlockPos(1,2,1))) return Vec3.atBottomCenterOf(cell).add(0,-.5,0);
            return null;
        });
        assertEquals(new Vec3(1.5,1.5,1.5),exit);
    }

    @Test void anEntirelyUnavailableNeighbourhoodHasNoInventedExit() {
        var probes=new AtomicInteger();
        assertNull(SurfaceExit.nearest(Vec3.ZERO,c->{probes.incrementAndGet();return null;}));
        assertTrue(probes.get()<=33*33*33);
    }
}
