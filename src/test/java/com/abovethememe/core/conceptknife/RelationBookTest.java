package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.RelationBook.*;
import static org.junit.jupiter.api.Assertions.*;

class RelationBookTest {
    private static CompoundTag stamp(Edge edge) {
        var tag=new CompoundTag();
        tag.putUUID(STAMP,edge.id());
        return tag;
    }

    private static RelationBook reload(RelationBook initial) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        NbtIo.writeCompressed(initial.save(new CompoundTag()),bytes);
        return RelationBook.load(NbtIo.readCompressed(new ByteArrayInputStream(bytes.toByteArray())));
    }

    @Test void recallRotatesOnlyTheOwnersTicketEvenAcrossSaves() throws IOException {
        var data=new RelationBook();
        var owner=UUID.randomUUID();
        var other=UUID.randomUUID();
        var old=data.issue(owner,MAGNET,new CompoundTag());
        var neighbor=data.issue(other,MAGNET,new CompoundTag());
        var fresh=data.issue(owner,MAGNET,new CompoundTag());
        fresh.data().putBoolean("Live",true);
        var loaded=reload(data);
        assertNull(loaded.stamped(stamp(old)));
        assertEquals(fresh,loaded.current(owner,MAGNET));
        assertEquals(neighbor,loaded.stamped(stamp(neighbor)));
        assertTrue(loaded.stamped(stamp(fresh)).live());
        assertFalse(loaded.stamped(stamp(fresh)).signed(other,MAGNET));
        assertFalse(loaded.stamped(stamp(fresh)).signed(owner,SHOT));
    }

    @Test void manyPairedChestsAndOneFrozenShotAreIndependent() throws IOException {
        var data=new RelationBook();
        var owner=UUID.randomUUID();
        var first=data.issue(owner,PAIR,new CompoundTag());
        var second=data.issue(owner,PAIR,new CompoundTag());
        var shot=data.issue(owner,SHOT,new CompoundTag());
        second.data().putLong("A",123456789L);
        second.data().putUUID("Mob",UUID.randomUUID());
        shot.data().putUUID("Projectile",UUID.randomUUID());
        var loaded=reload(data);
        loaded.retire(loaded.stamped(stamp(first)));
        var again=reload(loaded);
        assertNull(again.stamped(stamp(first)));
        assertEquals(second,again.stamped(stamp(second)));
        assertEquals(shot,again.current(owner,SHOT));
        assertNull(again.stamped(new CompoundTag()));
    }
}
