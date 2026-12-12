package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import static com.abovethememe.core.conceptknife.VanillaAndForgeCloud.*;
import static org.junit.jupiter.api.Assertions.*;

class VanillaAndForgeCloudTest {
    private static CompoundTag recipe() {
        var r = new CompoundTag();
        r.putString("type", "minecraft:area_effect_cloud");
        r.putString("potion", "minecraft:slowness");
        var extra = new ListTag();
        for (String id : new String[]{"spell:frost", "spell:grasp"}) {
            var e = new CompoundTag();
            e.putString("id", id);
            e.putInt("ticks", 85);
            extra.add(e);
        }
        r.put("extra", extra);
        r.putFloat("radius", 2.75f);
        r.putFloat("growth", -.015f);
        r.putInt("delay", 30);
        r.putInt("duration", 240);
        r.putInt("color", 0x145682);
        return r;
    }

    @Test void severanceTracksCloudClassAndIngredientsInsteadOfCosmeticVariants() {
        var r = recipe();
        var key = family(r);
        var extra = r.getList("extra", Tag.TAG_COMPOUND);
        extra.add(extra.remove(0));
        extra.getCompound(0).putInt("ticks", 45);
        r.putInt("color", 0x8293a4);
        r.putFloat("radius", 6.5f);
        assertEquals(key, family(r));
        r.putString("type", "spell:frost_cloud");
        assertNotEquals(key, family(r));
        r.putString("type", "minecraft:area_effect_cloud");
        extra.getCompound(0).putString("id","spell:sleep");
        assertNotEquals(key, family(r));
        assertNotEquals(key, family(changedPotion()));
    }

    private static CompoundTag changedPotion() {
        var r = recipe();
        r.putString("potion", "minecraft:poison");
        return r;
    }

    @Test void immutableRecipesSurviveSaveRejectMixedIdsAndDeduplicate() {
        var lib = VanillaAndForgeCloud.load(new CompoundTag());
        var r = recipe();
        String key = family(r);
        String token = lib.freeze(r);
        assertFalse(token.isEmpty());
        assertEquals(token, lib.freeze(recipe()));
        r.putInt("duration", 4);
        var reloaded = VanillaAndForgeCloud.load(lib.save(new CompoundTag()));
        assertEquals(recipe(), reloaded.resolve(key, token));
        assertNotEquals(token, reloaded.freeze(r));
        assertNull(reloaded.resolve(family(changedPotion()), token));
        assertNull(reloaded.resolve(key, "invalid"));
        var tampered = lib.save(new CompoundTag());
        tampered.getCompound("recipes").getCompound(token).putFloat("radius", 5);
        assertNull(VanillaAndForgeCloud.load(tampered).resolve(key, token));
    }

    @Test void rejectsNonFiniteRadiusUnboundedLifetimeAndEmptyEffects() {
        var r = recipe();
        assertTrue(bounded(r));
        r.putFloat("growth", Float.NaN);
        assertFalse(bounded(r));
        r = recipe();
        r.putInt("duration", Integer.MAX_VALUE);
        assertFalse(bounded(r));
        r = recipe();
        r.putFloat("radius", Float.POSITIVE_INFINITY);
        assertFalse(bounded(r));
        r = recipe();
        r.remove("extra");
        assertFalse(bounded(r));
    }

    @Test void acceptsDustColorsButRejectsCommandDataAndOversizedParticles() {
        var p = new CompoundTag();
        var color = new ListTag();
        color.add(FloatTag.valueOf(.1f));
        color.add(FloatTag.valueOf(.4f));
        color.add(FloatTag.valueOf(.8f));
        p.put("color",color);
        p.putFloat("scale",1.25f);
        assertTrue(safeParticle(p, 0));
        p.putFloat("scale",Float.NaN);
        assertFalse(safeParticle(p, 0));
        p.putFloat("scale",100);
        assertFalse(safeParticle(p, 0));
        p.putFloat("scale",1);
        p.putString("command","say example");
        assertFalse(safeParticle(p, 0));
    }
}
