package com.abovethememe;

import com.abovethememe.core.authorbrush.StoryScriptCompiler;
import com.abovethememe.core.conceptknife.EntityConceptRulesHandler;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.conceptknife.OobFrameConcept;
import com.abovethememe.core.conceptknife.RealModVfxSkillEngine;
import com.abovethememe.world.AuthorRealityWorldData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DragonAndScalePrecisionTest {

    @Test
    void testDragonBreathElementClassificationIgnoresNamespace() {
        assertEquals("lightning", NativeMobMechanicEngine.classifyDragonBreathElement("iceandfire:lightning_dragon"));
        assertEquals("lightning", NativeMobMechanicEngine.classifyDragonBreathElement("iceandfire:thunder_dragon"));
        assertEquals("ice", NativeMobMechanicEngine.classifyDragonBreathElement("iceandfire:ice_dragon"));
        assertEquals("fire", NativeMobMechanicEngine.classifyDragonBreathElement("iceandfire:fire_dragon"));
        assertEquals("fire", NativeMobMechanicEngine.classifyDragonBreathElement("minecraft:ender_dragon"));
    }

    @Test
    void testComputeAimedDirectionConvergesToTargetCenter() {
        Vec3 spawn = new Vec3(10.0, 65.0, 10.0);
        Vec3 target = new Vec3(22.0, 71.0, -4.0);
        Vec3 dir = RealModVfxSkillEngine.computeAimedDirection(spawn, target, new Vec3(0.0, 0.0, 1.0));
        Vec3 expected = target.subtract(spawn).normalize();
        assertEquals(expected.x, dir.x, 1e-6);
        assertEquals(expected.y, dir.y, 1e-6);
        assertEquals(expected.z, dir.z, 1e-6);

        // Fallback when spawn coincides with target
        Vec3 fallback = new Vec3(0.0, 1.0, 0.0);
        Vec3 fbDir = RealModVfxSkillEngine.computeAimedDirection(target, target, fallback);
        assertEquals(0.0, fbDir.x, 1e-6);
        assertEquals(1.0, fbDir.y, 1e-6);
        assertEquals(0.0, fbDir.z, 1e-6);
    }

    @Test
    void testScaleSeveringAlwaysShrinksSourceEntity() {
        for (float height : new float[]{0.5f, 0.9f, 1.8f, 2.7f, 6.5f}) {
            float remaining = EntityConceptRulesHandler.computeRemainingScaleForHeight(height, 1.0f);
            assertTrue(remaining < 0.60f && remaining >= EntityConceptRulesHandler.MIN_SCALE,
                    "Severing scale on height=" + height + " must shrink source, got " + remaining);
        }
    }

    @Test
    void testScaleFactorAlignsTargetToSourceRealHeight() {
        // 6.5m dragon onto 1.8m player -> ~3.61x
        float dragonOnPlayer = EntityConceptRulesHandler.computeScaleFactorForHeight(6.5f, 1.80f);
        assertEquals(6.5f / 1.80f, dragonOnPlayer, 0.01f);

        // 0.7m chicken onto 1.8m player -> ~0.39x
        float chickenOnPlayer = EntityConceptRulesHandler.computeScaleFactorForHeight(0.7f, 1.80f);
        assertEquals(0.7f / 1.80f, chickenOnPlayer, 0.01f);

        // 2.7m iron golem onto 0.9m pig -> 3.0x
        float golemOnPig = EntityConceptRulesHandler.computeScaleFactorForHeight(2.7f, 0.90f);
        assertEquals(3.0f, golemOnPig, 0.01f);

        // Clamps within [MIN_SCALE, MAX_SCALE]
        assertEquals(EntityConceptRulesHandler.MAX_SCALE,
                EntityConceptRulesHandler.computeScaleFactorForHeight(25.0f, 1.80f), 1e-6f);
        assertEquals(EntityConceptRulesHandler.MIN_SCALE,
                EntityConceptRulesHandler.computeScaleFactorForHeight(0.10f, 1.80f), 1e-6f);
    }

    @Test
    void testIafProjectileResolutionCoversAllOwnerRestrictedTypes() {
        assertEquals("lightning", RealModVfxSkillEngine.resolveIafChargeElement(
                ResourceLocation.fromNamespaceAndPath("iceandfire", "lightning_dragon_charge")));
        assertEquals("ice", RealModVfxSkillEngine.resolveIafChargeElement(
                ResourceLocation.fromNamespaceAndPath("iceandfire", "ice_dragon_charge")));
        assertEquals("fire", RealModVfxSkillEngine.resolveIafChargeElement(
                ResourceLocation.fromNamespaceAndPath("iceandfire", "fire_dragon_charge")));
        assertEquals("hydra_poison", RealModVfxSkillEngine.resolveIafChargeElement(
                ResourceLocation.fromNamespaceAndPath("iceandfire", "hydra_breath")));
        assertEquals("sea_bubbles", RealModVfxSkillEngine.resolveIafChargeElement(
                ResourceLocation.fromNamespaceAndPath("iceandfire", "sea_serpent_bubbles")));
        assertEquals("", RealModVfxSkillEngine.resolveIafChargeElement(
                ResourceLocation.fromNamespaceAndPath("cataclysm", "ignis_fireball")));
    }

    @Test
    void testOobFrameConceptDoesNotTreatIceAndFireNamespaceAsFire() {
        int lightningFlags = OobFrameConcept.classifyKeyFlags(
                0, "mod_vfx|iceandfire:lightning_dragon|LightningDragon", "native_skill");
        int iceFlags = OobFrameConcept.classifyKeyFlags(
                0, "mod_vfx|iceandfire:ice_dragon|IceDragon", "native_skill");
        int fireFlags = OobFrameConcept.classifyKeyFlags(
                0, "mod_vfx|iceandfire:fire_dragon|FireDragon", "native_skill");
        int blazeFlags = OobFrameConcept.classifyKeyFlags(
                0, "blaze_fireball|minecraft:blaze|BlazeFireball", "native_skill");

        assertEquals(0, lightningFlags & OobFrameConcept.FX_FIRE);
        assertEquals(0, iceFlags & OobFrameConcept.FX_FIRE);
        assertNotEquals(0, fireFlags & OobFrameConcept.FX_FIRE);
        assertNotEquals(0, blazeFlags & OobFrameConcept.FX_FIRE);
    }

    @Test
    void testAllHostileSpawnBlockDoesNotBlockNamespacesGlobally() {
        AuthorRealityWorldData worldData = new AuthorRealityWorldData();
        worldData.setSpawnNamespaceBlocked("all_hostile", true);

        assertTrue(worldData.getBlockedSpawnNamespaces().contains("all_hostile"));
        assertFalse(worldData.isSpawnNamespaceBlocked("minecraft"));
        assertFalse(worldData.isSpawnNamespaceBlocked("iceandfire"));

        worldData.setSpawnNamespaceBlocked("spore", true);
        assertTrue(worldData.isSpawnNamespaceBlocked("spore"));
    }

    @Test
    void testExcludedMiscPathRejectsEnderPearlsAndNonAttackEntities() {
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("ender_pearl"));
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("eye_of_ender"));
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("oak_boat"));
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("minecart"));
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("corpse"));
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("stone_statue"));
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("tombstone"));
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("grave_marker"));
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("block_display"));
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("experience_orb"));
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("area_effect_cloud"));
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("dead_body"));

        assertFalse(RealModVfxSkillEngine.isExcludedMiscPath("lightning_dragon_charge"));
        assertFalse(RealModVfxSkillEngine.isExcludedMiscPath("stymphalian_feather"));
        assertFalse(RealModVfxSkillEngine.isExcludedMiscPath("pixie_charge"));
        assertFalse(RealModVfxSkillEngine.isExcludedMiscPath("dread_lich_skull"));
        assertFalse(RealModVfxSkillEngine.isExcludedMiscPath("ghost_sword"));
        assertFalse(RealModVfxSkillEngine.isExcludedMiscPath("death_laser_beam"));
        assertFalse(RealModVfxSkillEngine.isExcludedMiscPath("void_rune"));
    }

    @Test
    void testHasWordTokenPreventsSubstringFalsePositives() {
        assertTrue(NativeMobMechanicEngine.hasWordToken("ice_dragon", "dragon"));
        assertTrue(NativeMobMechanicEngine.hasWordToken("ender_dragon", "dragon"));
        assertFalse(NativeMobMechanicEngine.hasWordToken("dragonfly", "dragon"));
        assertFalse(NativeMobMechanicEngine.hasWordToken("snapdragon", "dragon"));

        assertTrue(NativeMobMechanicEngine.hasWordToken("vampire_bat", "bat"));
        assertFalse(NativeMobMechanicEngine.hasWordToken("combat_drone", "bat"));
        assertFalse(NativeMobMechanicEngine.hasWordToken("wombat", "bat"));

        assertTrue(NativeMobMechanicEngine.hasWordToken("iron_golem", "golem"));
        assertFalse(NativeMobMechanicEngine.hasWordToken("golemite", "golem"));
    }

    @Test
    void testStoryScriptCompilerEmitsGlobalGravityScaleKey() {
        var lowGrav = StoryScriptCompiler.compile("\u4f4e\u91cd\u529b");
        assertFalse(lowGrav.isEmpty());
        var actLow = lowGrav.get(0).actions().get(0);
        assertEquals(StoryScriptCompiler.ActionKind.SET_WORLD_LAW, actLow.kind());
        assertEquals("global_gravity_scale", actLow.paramA());
        assertEquals("0.25", actLow.paramB());

        var normalGrav = StoryScriptCompiler.compile("\u6062\u590d\u6b63\u5e38\u91cd\u529b");
        assertFalse(normalGrav.isEmpty());
        var actNorm = normalGrav.get(0).actions().get(0);
        assertEquals(StoryScriptCompiler.ActionKind.SET_WORLD_LAW, actNorm.kind());
        assertEquals("global_gravity_scale", actNorm.paramA());
        assertEquals("1.0", actNorm.paramB());
    }
}
