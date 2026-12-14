package com.abovethememe.client.vfx;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FireSpreadTest {
    @Test void seamsWeldAndHeatClimbsBeforeItDescends() {
        var graph=new FireSpread(.05f);
        var spark=graph.add(0,1,0);
        var top=graph.add(0,2,0);
        var foot=graph.add(0,0,0);
        var sleeve=graph.add(0,1,.016f);
        assertSame(spark,sleeve);
        sleeve.link(top);
        spark.link(foot);
        graph.solve(spark,1212,2);
        assertTrue(spark.onset<top.onset && top.onset<foot.onset);
        assertTrue(foot.onset+FireSpread.ASH<1);
    }

    @Test void attachedRouteFinishesBeforeSeparateClothAndEveryLayerHasTimeToFall() {
        var graph=new FireSpread(.04f);
        var from=graph.add(0,0,0);
        var middle=graph.add(.3f,0,0);
        var near=graph.add(.6f,0,0);
        var far=graph.add(0,0,.6f);
        var staff=graph.add(0,8,0);
        from.link(middle);
        middle.link(near);
        graph.solve(from,62,1);
        assertTrue(near.onset<far.onset);
        assertTrue(staff.onset+FireSpread.ASH<.98f);
        assertTrue(from.onset<.04f && FireSpread.CHAR<FireSpread.ASH);
    }
}
