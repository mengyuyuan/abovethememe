package com.abovethememe.core.authorbrush;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FireContactTest {
    private final AABB box = new AABB(12,64,-8,13,66,-7);

    @Test void headAndAnkleUseTheNearSurfaceNotTheInflatedPickBox() {
        var high = FireContact.aim(box,0,new Vec3(12.5,65.85,-3),new Vec3(0,0,-1));
        var low = FireContact.aim(box,0,new Vec3(12.5,64.25,-3),new Vec3(0,0,-1));
        assertEquals(.925f,high.y(),1e-4f);
        assertEquals(.125f,low.y(),1e-4f);
        assertEquals(.5f,high.z(),1e-4f);
        assertEquals(.5f,low.z(),1e-4f);
    }

    @Test void yawAndResizingCarryTheSamePatch() {
        var hit = FireContact.aim(box,90,new Vec3(9,65,-7.5),new Vec3(1,0,0));
        var world = hit.offset(1,2,90);
        assertEquals(-.5,world.x,1e-4);
        var turned = hit.offset(2,4,0);
        assertEquals(0,turned.x,1e-4);
        assertEquals(1,turned.z,1e-4);
        assertEquals(2,turned.y,1e-4);
    }

    @Test void generousSelectionClampsToTheClosestEdge() {
        var hit=FireContact.aim(box,0,new Vec3(13.3,66.12,-3),new Vec3(0,0,-1));
        assertEquals(.5f,hit.x(),1e-4);
        assertEquals(1,hit.y(),1e-4);
        assertEquals(0,hit.z(),1e-4);
    }
}
