package com.abovethememe;

import com.abovethememe.capability.kindness.KindnessCapabilityImpl;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityImpl;
import com.abovethememe.core.sin.SinScoreTracker;
import com.abovethememe.util.SutherlandHodgmanClipper;
import com.abovethememe.util.SutherlandHodgmanClipper.ClipVertex;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SinAndSeverLogicTest {

    @Test
    void testInnateSinScoreFormula() {
        assertEquals(0.0, SinScoreTracker.computeInnateSin(false, 20.0, 5.0, false, 0));

        double zombieSin = SinScoreTracker.computeInnateSin(true, 20.0, 3.0, false, 0);
        double bossSin = SinScoreTracker.computeInnateSin(true, 10000.0, 50.0, true, 4);

        assertTrue(zombieSin > 80.0 && zombieSin < 120.0, "Zombie innate sin should be below default 120 threshold: " + zombieSin);
        assertTrue(bossSin > 600.0, "Boss innate sin should far exceed 120 threshold: " + bossSin);
    }

    @Test
    void testSinScoreFloorAtZero() {
        assertEquals(0.0, SinScoreTracker.calculateSinScore(10.0, 20.0, 100.0));
        assertEquals(45.0, SinScoreTracker.calculateSinScore(25.0, 40.0, 20.0));
    }

    @Test
    void testKindnessStageProgressionAndNbtRoundTrip() {
        KindnessCapabilityImpl cap = new KindnessCapabilityImpl();
        cap.setInfected(true);
        cap.setKindnessProgress(15.0f);
        assertEquals(1, cap.getStage());

        cap.setKindnessProgress(42.0f);
        assertEquals(2, cap.getStage());

        cap.setKindnessProgress(85.0f);
        assertEquals(3, cap.getStage());

        CompoundTag saved = cap.serializeNBT();
        KindnessCapabilityImpl restored = new KindnessCapabilityImpl();
        restored.deserializeNBT(saved);
        assertTrue(restored.isInfected());
        assertEquals(3, restored.getStage());
        assertEquals(85.0f, restored.getKindnessProgress());
    }

    @Test
    void testSeveredCapabilityTraitsSnapshotAndNbtRoundTrip() {
        SeveredCapabilityImpl cap = new SeveredCapabilityImpl();
        cap.addSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES);
        cap.addSeveredTrait(ISeveredCapability.TRAIT_PHYSICS);
        assertTrue(cap.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES));
        assertTrue(cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS));
        assertFalse(cap.hasSeveredTrait(ISeveredCapability.TRAIT_LOOT_TABLE));

        cap.setMaxHealthCutFactor(0.25);
        cap.setSplitDepth(1);
        cap.setSliceHalfSign(-1);
        cap.setSliceNormal(3.0f, 4.0f, 0.0f);
        cap.setDesktopWalkTicks(240);

        cap.addBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS, 5);
        assertTrue(cap.hasBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS));
        for (int i = 0; i < 5; i++) {
            cap.tickBorrowedTraits();
        }
        assertFalse(cap.hasBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS));

        cap.addBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE, 3);
        cap.setBorrowedDisguiseEntityId("minecraft:pig");
        CompoundTag nbt = new CompoundTag();
        nbt.putInt("Color", 6);
        cap.setBorrowedDisguiseNbt(nbt);
        assertEquals("minecraft:pig", cap.getBorrowedDisguiseEntityId());
        assertEquals(6, cap.getBorrowedDisguiseNbt().getInt("Color"));

        for (int i = 0; i < 60; i++) {
            cap.pushSnapshot(new ISeveredCapability.PlayerSnapshot(i, 64, 0, 20.0f, 20, 0f, 0f));
        }
        assertEquals(40, cap.getSnapshotHistory().size());
        assertEquals(20.0, cap.getSnapshotHistory().peekFirst().x());

        CompoundTag saved = cap.serializeNBT();
        SeveredCapabilityImpl restored = new SeveredCapabilityImpl();
        restored.deserializeNBT(saved);
        assertEquals(0.25, restored.getMaxHealthCutFactor());
        assertTrue(restored.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES));
        assertEquals(1, restored.getSplitDepth());
        assertEquals(-1, restored.getSliceHalfSign());
        assertEquals(0.6f, restored.getSliceNormalX(), 1e-4f);
        assertEquals(0.8f, restored.getSliceNormalY(), 1e-4f);
        assertEquals(240, restored.getDesktopWalkTicks());
        assertEquals("minecraft:pig", restored.getBorrowedDisguiseEntityId());
        assertEquals(6, restored.getBorrowedDisguiseNbt().getInt("Color"));
        for (int i = 0; i < 3; i++) {
            restored.tickBorrowedTraits();
        }
        assertEquals("", restored.getBorrowedDisguiseEntityId());
        assertTrue(restored.getBorrowedDisguiseNbt().isEmpty());
    }

    @Test
    void testPermanentTraitsModKeysAndDynamicRoundTrip() {
        SeveredCapabilityImpl cap = new SeveredCapabilityImpl();
        cap.addSeveredTrait(ISeveredCapability.TRAIT_DAMAGE_CAP);
        cap.addSeveredTrait(ISeveredCapability.TRAIT_INFECTION_AURA);
        cap.addSeveredTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS);
        cap.addSeveredKey("attr:spore:toxicity");
        cap.addSeveredKey("goal:com.Harbinger.Spore.Sentities.AI.BuffAlliesGoal");
        cap.addSeveredKey("nbt:evo_points");

        cap.addBorrowedTrait(ISeveredCapability.TRAIT_INFECTION_AURA, ISeveredCapability.PERMANENT_DURATION);
        cap.setBorrowedInfectionEffectId("srpsystem:infection");
        cap.setBorrowedBlockSpecialKind("ice");
        cap.putBorrowedCustomAttribute("minecraft:generic.attack_damage", 15.0);
        cap.putBorrowedPermanentEffect("minecraft:speed", 1);
        cap.addBorrowedSkillKey("skill:leap");
        cap.setRebirthCooldownEndTick(999L);

        for (int i = 0; i < 100; i++) {
            cap.tickBorrowedTraits();
        }
        assertTrue(cap.hasBorrowedTrait(ISeveredCapability.TRAIT_INFECTION_AURA),
                "Permanent borrowed trait must never expire across ticks");
        assertEquals(ISeveredCapability.PERMANENT_DURATION,
                cap.getBorrowedTraits().get(ISeveredCapability.TRAIT_INFECTION_AURA));

        CompoundTag saved = cap.serializeNBT();
        SeveredCapabilityImpl restored = new SeveredCapabilityImpl();
        restored.deserializeNBT(saved);

        assertTrue(restored.hasSeveredTrait(ISeveredCapability.TRAIT_DAMAGE_CAP));
        assertTrue(restored.hasSeveredTrait(ISeveredCapability.TRAIT_INFECTION_AURA));
        assertTrue(restored.hasSeveredTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS));
        assertTrue(restored.hasSeveredKey("attr:spore:toxicity"));
        assertTrue(restored.hasSeveredKey("goal:com.Harbinger.Spore.Sentities.AI.BuffAlliesGoal"));
        assertTrue(restored.hasSeveredKey("nbt:evo_points"));
        assertTrue(restored.hasBorrowedTrait(ISeveredCapability.TRAIT_INFECTION_AURA));
        assertEquals("srpsystem:infection", restored.getBorrowedInfectionEffectId());
        assertEquals("ice", restored.getBorrowedBlockSpecialKind());
        assertEquals(15.0, restored.getBorrowedCustomAttributes().get("minecraft:generic.attack_damage"));
        assertEquals(1, restored.getBorrowedPermanentEffects().get("minecraft:speed"));
        assertTrue(restored.getBorrowedSkillKeys().contains("skill:leap"));
        assertEquals(999L, restored.getRebirthCooldownEndTick());

        cap.addBorrowedNativeOnHitEntity("minecraft:wither_skeleton");
        cap.addBorrowedActiveSkill("warden_sonic|minecraft:warden|WardenSonic");
        cap.setActiveSkillIndex(0);
        cap.addBorrowedBioPassive("bio:flight");
        cap.setEvolutionPoints(18);
        cap.addBorrowedFactionNamespace("faction:spore");
        cap.setPhaseWalkTicks(45);
        CompoundTag saved2 = cap.serializeNBT();
        SeveredCapabilityImpl restored2 = new SeveredCapabilityImpl();
        restored2.deserializeNBT(saved2);
        assertTrue(restored2.getBorrowedNativeOnHitEntities().contains("minecraft:wither_skeleton"));
        assertTrue(restored2.getBorrowedActiveSkills().contains("warden_sonic|minecraft:warden|WardenSonic"));
        assertEquals(0, restored2.getActiveSkillIndex());
        assertTrue(restored2.getBorrowedBioPassives().contains("bio:flight"));
        assertEquals(18, restored2.getEvolutionPoints());
        assertTrue(restored2.getBorrowedFactionNamespaces().contains("faction:spore"));
        assertEquals(45, restored2.getPhaseWalkTicks());
    }

    @Test
    void testSutherlandHodgman3DClipping() {
        ClipVertex[] quad = {
                new ClipVertex(-0.5f, -0.5f, 0.0f, 0f, 1f, 255, 255, 255, 255, 15728880, 0f, 0f, 1f, false),
                new ClipVertex(0.5f, -0.5f, 0.0f, 1f, 1f, 255, 255, 255, 255, 15728880, 0f, 0f, 1f, false),
                new ClipVertex(0.5f, 0.5f, 0.0f, 1f, 0f, 255, 255, 255, 255, 15728880, 0f, 0f, 1f, false),
                new ClipVertex(-0.5f, 0.5f, 0.0f, 0f, 0f, 255, 255, 255, 255, 15728880, 0f, 0f, 1f, false)
        };

        // Diagonal cut y*0.8 + x*0.6 >= 0
        List<ClipVertex[]> posHalf = SutherlandHodgmanClipper.clipQuad(quad, 0.6f, 0.8f, 0.0f, 0.0f, 1);
        List<ClipVertex[]> negHalf = SutherlandHodgmanClipper.clipQuad(quad, 0.6f, 0.8f, 0.0f, 0.0f, -1);

        assertFalse(posHalf.isEmpty(), "Positive half must contain clipped quad(s)");
        assertFalse(negHalf.isEmpty(), "Negative half must contain clipped quad(s)");

        boolean hasCutEdge = false;
        for (ClipVertex[] out : posHalf) {
            for (ClipVertex v : out) {
                float dist = 0.6f * v.x() + 0.8f * v.y();
                assertTrue(dist >= -1e-3f, "Positive clipped vertex crossed cut plane: " + dist);
                if (v.isCutEdge()) {
                    hasCutEdge = true;
                }
            }
        }
        assertTrue(hasCutEdge, "Clipped output should mark intersection vertices as cut edges");
    }
}
