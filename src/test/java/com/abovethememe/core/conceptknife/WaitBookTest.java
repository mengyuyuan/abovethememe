package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.WaitBook.*;
import static org.junit.jupiter.api.Assertions.*;

class WaitBookTest {
    private final WaitBook book=new WaitBook(()->{});
    private final UUID owner=UUID.randomUUID();

    @Test void splitRemainderAndRetimingAreLossless() {
        for (int delay=1;delay<=8;delay++) {
            var c=book.start("test",owner,delay);
            assertEquals(delay>1,c.canSplit());
            if (delay<2) continue;
            for (int round=0;round<20;round++) {
                c.issue(AFTER);
                c.install(BEFORE,c.source);
                int front=c.ticksLeft();
                c.issue(BEFORE);
                c.install(AFTER,c.source);
                assertEquals(delay,front+c.ticksLeft());
                assertEquals(delay%2,front-c.ticksLeft());
                c.issue(WHOLE);
                assertEquals(delay,c.remaining);
            }
        }
    }

    @Test void onlyLoadedTicksCountAndCollisionsCannotHurryTheClock() {
        var c=book.start("test",owner,7);
        c.issue(AFTER);
        c.install(BEFORE,c.source);
        c.lastMove=50;
        c.advance(50,false,0);
        assertEquals(7,c.remaining);
        c.advance(51,false,0);
        assertEquals(5,c.remaining);
        assertFalse(c.advance(51,false,8));
        c.advance(20000,false,0);
        assertEquals(3,c.remaining);
        assertEquals(2,c.ticksLeft());
        c.install(AFTER,c.source);
        assertEquals(3,c.ticksLeft());
    }

    @Test void savePreservesTheExactTicketOwnerAndBothTimers() {
        var c=book.start("minecraft:overworld/123",owner,5);
        var old=c.before;
        var ticket=c.issue(BEFORE);
        c.install(AFTER,"minecraft:the_nether/456");
        c.brewPause=3;
        c.lastMove=115;
        c.lastTick=118;
        var copy=new WaitBook(()->{});
        copy.read(book.write(new CompoundTag()));
        var loaded=copy.get(c.id);
        assertEquals(owner,loaded.owner);
        assertEquals(c.source,loaded.source);
        assertEquals(c.brewer,loaded.brewer);
        assertEquals(0,loaded.match(old));
        assertEquals(BEFORE,loaded.match(ticket));
        assertEquals(5,loaded.remaining);
        assertEquals(5,loaded.paperTime);
        assertEquals(3,loaded.brewPause);
        assertEquals(115,loaded.lastMove);
        assertEquals(118,loaded.lastTick);
        loaded.issue(WHOLE);
        assertEquals(0,loaded.match(ticket));
        assertTrue(loaded.brewer.isEmpty());
        copy.finish(loaded);
        assertNull(copy.get(c.id));
    }
}
