package com.abovethememe.core.authorbrush;

import net.minecraft.nbt.*;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static com.abovethememe.core.authorbrush.InkData.Source.*;
import static com.abovethememe.core.authorbrush.InkSentence.*;
import static org.junit.jupiter.api.Assertions.*;

class InkDataTest {
    private static List<String> words(InkData input) {
        var list=new ArrayList<String>();
        input.words(list);
        return list;
    }

    @Test void keepsTypesAndNeverCreatesFields() {
        var raw=new CompoundTag();
        raw.putLong("AcrossTicks",9007199254740993L);
        raw.putShort("CookTime",(short)15);
        raw.putFloat("Temperature",2.25F);
        raw.putDouble("Radius",1e-7);
        raw.putByte("Variant",(byte)1);
        raw.putBoolean("White",false);
        var input=new InkData(raw,MOB);
        assertTrue(words(input).containsAll(List.of("数据.AcrossTicks=9007199254740993","数据.Variant=1","数据.White=关","数据.Radius=0.0000001")));
        var fields=read("数据.AcrossTicks=9007199254740995；数据.CookTime=105；数据.White=开；数据.Temperature=3.125；数据.Radius=6；数据.Variant=2；名称=雪","名称");
        input.take(fields);
        assertEquals(Map.of("名称","雪"),fields);
        assertEquals(15,raw.getShort("CookTime"));
        var after=input.save();
        assertEquals(9007199254740995L,after.getLong("AcrossTicks"));
        assertEquals(ShortTag.valueOf((short)105),after.get("CookTime"));
        assertEquals(FloatTag.valueOf(3.125F),after.get("Temperature"));
        assertEquals(DoubleTag.valueOf(6),after.get("Radius"));
        assertEquals(ByteTag.valueOf((byte)2),after.get("Variant"));
        assertTrue(after.getBoolean("White"));
        input.verify(new InkData(after,MOB));
        after.putBoolean("White",false);
        assertThrows(Mistake.class,()->input.verify(new InkData(after,MOB)));
    }

    @Test void rejectsBadInputBeforeCommittingEvenTheFirstChange() {
        var raw=new CompoundTag();
        raw.putByte("Variant",(byte)0);
        raw.putFloat("Scale",1);
        for (String bad:List.of("Variant=128","Variant=0.5","Absent=1","Scale=NaN","Scale=Infinity",
                "Scale=500000000000000000000000000000000000000","Variant={value:1}")) {
            var data=new InkData(raw,MOB);
            assertThrows(Mistake.class,()->data.take(read("数据."+bad,"")),bad);
        }
        var pending=new InkData(raw,MOB);
        assertThrows(Mistake.class,()->pending.take(read("数据.Scale=5；数据.Missing=0","")));
        assertEquals(1,raw.getFloat("Scale"));
        assertFalse(raw.contains("Missing"));
    }

    @Test void hidesIdentityInventoryAndExecutionMetadata() {
        var raw=new CompoundTag();
        for (String k:List.of("CanUpdate","UUIDMost","Age","Fire","Health","Owner","Pos","id","x","OwnerId",
                "Access","Command","network_id","charmedById","HeaterPosZ","abovethememe:test","checksum"))
            raw.putInt(k,3);
        for (String k:List.of("items","inv","LootTable","Inventory","Equipment","ForgeCaps.abovethememe:mine")) {
            var hidden=new CompoundTag();
            hidden.putInt("Size",4);
            raw.put(k,hidden);
        }
        raw.putString("Name","Stone");
        raw.putIntArray("List",new int[]{1,2});
        var secret=new CompoundTag();
        secret.putString("id","other:tool");
        secret.putInt("energy",20);
        raw.put("Stored",secret);
        var data=new InkData(raw,MACHINE);
        assertTrue(words(data).isEmpty(),words(data).toString());
        assertThrows(Mistake.class,()->data.take(read("数据.Owner=4","")));
    }

    @Test void readsLegacyAndComponentStacksWithoutTouchingSiblings() {
        var raw=new CompoundTag();
        raw.putString("id","some:wand");
        var legacy=new CompoundTag();
        legacy.putInt("Mana",20);
        legacy.putString("Lore","fixed");
        raw.put("tag",legacy);
        var components=new CompoundTag();
        components.putInt("other:heat",65);
        components.putInt("minecraft:max_stack_size",4);
        var mod=new CompoundTag();
        mod.putInt("Duration",12);
        components.put("other:spell",mod);
        raw.put("components",components);
        var data=new InkData(raw,STACK);
        assertEquals(Set.of("数据.Mana=20","数据.other:heat=65","数据.other:spell.Duration=12"),Set.copyOf(words(data)));
        data.take(read("数据.other:spell.Duration=50，数据.Mana=16",""));
        data.save();
        assertEquals(50,mod.getInt("Duration"));
        assertEquals(16,legacy.getInt("Mana"));
        assertEquals("fixed",legacy.getString("Lore"));
        assertEquals(65,components.getInt("other:heat"));
    }

    @Test void energyUsesActualRateAndChecksReadback() {
        AtomicInteger energy=new AtomicInteger();
        var cell=new SceneCompat.Battery(energy::get,1000,(amount,test)->{
            int moved=Math.min(50,amount);
            if (!test) energy.addAndGet(moved);
            return moved;
        },(amount,test)->{
            if (!test) energy.addAndGet(-amount);
            return amount;
        });
        assertEquals(1000,SceneCompat.charge(cell,"满"));
        assertEquals(250,SceneCompat.charge(cell,"25%"));
        assertEquals(250,energy.get());
        assertThrows(Mistake.class,()->SceneCompat.charge(cell,"1001"));
        assertEquals(0,SceneCompat.charge(cell,"清空"));
        var ignored=new SceneCompat.Battery(()->0,1000,(n,test)->n,(n,test)->0);
        assertThrows(Mistake.class,()->SceneCompat.charge(ignored,"200"));
    }
}
