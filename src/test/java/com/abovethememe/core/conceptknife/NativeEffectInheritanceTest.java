package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NativeEffectInheritanceTest {
    private static CompoundTag pattern() {
        CompoundTag result = new CompoundTag();
        result.putString("type","cataclysm:void_rune");
        ListTag rows = new ListTag();
        for (int i=0;i<10;i++) {
            CompoundTag row = new CompoundTag();
            row.putFloat("z",1.25f*(i+1));
            row.putFloat("angle",90);
            row.putInt("warmup",i);
            row.putFloat("damage",8.5f);
            rows.add(row);
        }
        result.put("parts",rows);
        return result;
    }

    @Test void rotatesAndReconstructsTheFormationWithoutChangingScale() {
        var forward = NativeEffectInheritance.Frame.of(new Vec3(0,-.3,1),0);
        var east = NativeEffectInheritance.Frame.of(new Vec3(1,.6,0),0);
        Vec3 original = new Vec3(-1.25,1,7.5);
        var local = forward.local(original);
        assertEquals(0,original.distanceToSqr(forward.world(local)),1.0e-8);
        assertEquals(0,new Vec3(7.5,1,1.25).distanceToSqr(east.world(local)),1.0e-8);
        var vertical = NativeEffectInheritance.Frame.of(new Vec3(0,1,0),-90);
        assertTrue(vertical.forward().x>.99);
    }

    @Test void recipesAreImmutableAndBoundToTheExactNativeClass() {
        var library = NativeEffectInheritance.load(new CompoundTag());
        var r = pattern();
        String id = library.retain(r);
        assertEquals(id,library.retain(pattern()));
        r.getList("parts",Tag.TAG_COMPOUND).getCompound(0).putFloat("damage",35f);
        var restored = NativeEffectInheritance.load(library.save(new CompoundTag()));
        assertEquals(pattern(),restored.lookup(NativeEffectType.RUNE,id));
        assertNull(restored.lookup(NativeEffectType.JET,id));
        assertNull(restored.lookup(NativeEffectType.RUNE,id+"a"));
        assertFalse(NativeEffectInheritance.accepts("minecraft:item;"+id+";"));
        assertFalse(NativeEffectInheritance.accepts("cataclysm:void_rune;"+id+";untrusted"));
    }

    @Test void rejectsTamperingOutOfRangePositionsAndOverlongDelays() {
        var pattern = pattern();
        assertTrue(NativeEffectInheritance.valid(NativeEffectType.RUNE,pattern));
        var first = pattern.getList("parts",Tag.TAG_COMPOUND).getCompound(0);
        first.putFloat("damage",Float.NaN);
        assertFalse(NativeEffectInheritance.valid(NativeEffectType.RUNE,pattern));
        first.putFloat("damage",3);
        first.putFloat("x",Float.POSITIVE_INFINITY);
        assertFalse(NativeEffectInheritance.valid(NativeEffectType.RUNE,pattern));
        first.putFloat("x",0);
        first.putInt("warmup",Integer.MAX_VALUE);
        assertFalse(NativeEffectInheritance.valid(NativeEffectType.RUNE,pattern));
        var store = NativeEffectInheritance.load(new CompoundTag());
        var valid = pattern();
        String key = store.retain(valid);
        CompoundTag saved = store.save(new CompoundTag());
        saved.getCompound("patterns").getCompound(key).getList("parts",Tag.TAG_COMPOUND).remove(0);
        assertNull(NativeEffectInheritance.load(saved).lookup(NativeEffectType.RUNE,key));
    }
}
