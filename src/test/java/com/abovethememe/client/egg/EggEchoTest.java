package com.abovethememe.client.egg;

import com.abovethememe.core.egg.EggFrame;
import com.abovethememe.network.EggSignal;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class EggEchoTest {
    private static EggSignal scene(int mode, boolean human, int index) {
        var frame = new EggFrame(index,0,0,0,0,0,0,List.of(),List.of());
        return new EggSignal(7,mode,human,"",false,frame);
    }

    @Test void neverRecordsPlayersOrPendingLinks() {
        var echo = new EggEcho();
        echo.remember(scene(EggSignal.OPEN,true,1));
        echo.remember(scene(EggSignal.ASK,false,2));
        echo.remember(new EggSignal(7,EggSignal.OPEN,false,"",true,null));
        assertTrue(echo.empty());
        echo.replay(100);
        assertNull(echo.frame(100));
    }

    @Test void retainsOnlyLastTwentyFramesAndForgetsOnClear() {
        var echo = new EggEcho();
        for (int i=0;i<102;i++) echo.remember(scene(EggSignal.OPEN,false,i));
        assertNull(echo.frame(99));
        echo.replay(100);
        assertEquals(82,echo.frame(100).yaw());
        assertEquals(101,echo.frame(179).yaw());
        assertNull(echo.frame(180));
        echo.replay(200);
        assertEquals(82,echo.frame(201).yaw());
        echo.clear();
        assertTrue(echo.empty());
        assertNull(echo.frame(201));
    }
}
