package com.abovethememe;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityImpl;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer;
import com.abovethememe.core.conceptknife.ModMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.conceptknife.RealModVfxSkillEngine;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.core.conceptknife.WorldContagionRuleHandler;
import com.abovethememe.network.ConceptSlashPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure-ASCII regression tests verifying concept-knife authenticity invariants.
 */
class ConceptAuthenticityRegressionTest {

    @Test
    void testFabricatedSkillsRejectedAsInvalid() throws Exception {
        Method isMobCastable = NativeMobMechanicEngine.class.getDeclaredMethod("isMobCastableCombatSkill", String.class);
        isMobCastable.setAccessible(true);

        Method castCombat = NativeMobMechanicEngine.class.getDeclaredMethod(
                "castCombatSkillForEntity",
                net.minecraft.server.level.ServerLevel.class,
                net.minecraft.world.entity.LivingEntity.class,
                net.minecraft.world.entity.LivingEntity.class,
                String.class,
                String.class,
                net.minecraft.world.phys.Vec3.class,
                net.minecraft.world.phys.Vec3.class);
        castCombat.setAccessible(true);

        String[] removedSkills = {
                "titan_smash", "hive_domain", "concept_surge",
                "telekinetic_fling", "terrain_chomp", "energy_arc",
                "siren_charm", "unknown_placeholder", ""
        };
        for (String skill : removedSkills) {
            assertFalse((Boolean) isMobCastable.invoke(null, skill),
                    "Fabricated/unknown skill must not be castable: " + skill);
            assertFalse((Boolean) castCombat.invoke(null, null, null, null, skill, "",
                    net.minecraft.world.phys.Vec3.ZERO, net.minecraft.world.phys.Vec3.ZERO),
                    "Fabricated/unknown skill dispatch must return false: " + skill);
        }
        // Pass 15 restored ai_dominate, snow_volley, and phase_ghost
        for (String restoredSkill : new String[]{"ai_dominate", "snow_volley", "phase_ghost"}) {
            assertTrue((Boolean) isMobCastable.invoke(null, restoredSkill),
                    "Pass 15 restored skill must be castable: " + restoredSkill);
        }

        // Cross-mob gated skills must reject non-matching paramId before dispatch
        assertFalse((Boolean) castCombat.invoke(null, null, null, null, "obliterator_laser", "minecraft:zombie",
                net.minecraft.world.phys.Vec3.ZERO, net.minecraft.world.phys.Vec3.ZERO));
        assertFalse((Boolean) castCombat.invoke(null, null, null, null, "hydra_acid", "cataclysm:ignis",
                net.minecraft.world.phys.Vec3.ZERO, net.minecraft.world.phys.Vec3.ZERO));

        // Pass 8 restored "vex_phase" and added "item_power_cast" for mob-side combat skill execution
        assertTrue((Boolean) isMobCastable.invoke(null, "vex_phase"),
                "vex_phase must be mob-castable in Pass 8");
        assertTrue((Boolean) isMobCastable.invoke(null, "item_power_cast"),
                "item_power_cast must be mob-castable in Pass 8");

        String[] authenticSkills = {
                "creeper_blast", "enderman_tp", "warden_sonic", "dragon_breath", "dragon_charge",
                "blaze_fireball", "guardian_laser", "witch_rain",
                "ravager_roar", "ram_charge", "mod_proj", "mod_vfx",
                "wither_storm_tractor", "wither_storm_devour", "obliterator_laser", "hydra_acid"
        };
        for (String skill : authenticSkills) {
            assertTrue((Boolean) isMobCastable.invoke(null, skill),
                    "Authentic skill should be castable: " + skill);
        }
    }

    @Test
    void testLegacyGoalAndAutoBundledSkillAuthenticity() throws Exception {
        assertEquals("", ModMechanicInspector.resolveLegacyModGoalSpec("unknown_goal", "Label"));
        assertEquals("", ModMechanicInspector.mapGoalToActiveSkillSpec(null, "com.example.FakeGoal", "FakeGoal"));
        assertFalse(ConceptItemGrafting.hasLegacyBuffSpecial(null));

        Method isAutoBundled = ConceptKnifeDispatcher.class.getDeclaredMethod(
                "isAutoBundledActiveSkill", ISeveredCapability.class, String.class);
        isAutoBundled.setAccessible(true);
        SeveredCapabilityImpl cap = new SeveredCapabilityImpl();
        String snowSpec = "snow_volley|minecraft:snow_golem|\u51B0\u971C\u96EA\u7403\u4E09\u8FDE\u53D1";
        String aiSpec = "ai_dominate|minecraft:zombie|AI \u4EC7\u6068\u652F\u914D";
        String phaseSpec = "phase_ghost|minecraft:vex|\u76F8\u4F4D\u7A7F\u5899\u865A\u5316";
        assertFalse((Boolean) isAutoBundled.invoke(null, cap, snowSpec));
        assertFalse((Boolean) isAutoBundled.invoke(null, cap, aiSpec));
        assertFalse((Boolean) isAutoBundled.invoke(null, cap, phaseSpec));
        cap.addBorrowedBioPassive(NativeMobMechanicEngine.BIO_SNOW_TRAIL);
        cap.addBorrowedTrait(ISeveredCapability.TRAIT_AI_GOALS, ISeveredCapability.PERMANENT_DURATION);
        cap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_PHASE, ISeveredCapability.PERMANENT_DURATION);
        assertTrue((Boolean) isAutoBundled.invoke(null, cap, snowSpec));
        assertTrue((Boolean) isAutoBundled.invoke(null, cap, aiSpec));
        assertTrue((Boolean) isAutoBundled.invoke(null, cap, phaseSpec));
        assertFalse((Boolean) isAutoBundled.invoke(null, cap, "titan_smash|minecraft:iron_golem|Fake"));

        assertTrue(WorldConceptHandler.isWorldRulePaperKey(WorldConceptHandler.KEY_WORLD_GRAVITY));
        assertTrue(WorldConceptHandler.isWorldRulePaperKey(WorldContagionRuleHandler.KEY_WORLD_VIRUS));
        assertFalse(WorldConceptHandler.isWorldRulePaperKey("rule:fake_placeholder"));
    }

    @Test
    void testSignatureModVfxNoBlanketModTrueAndExcludesNonCombatMisc() {
        // Alex's Mobs and Celestisynth must not return true blanket-wide
        assertFalse(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("alexsmobs:grizzly_bear")));
        assertFalse(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("alexsmobs:roadrunner")));
        assertFalse(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("celestisynth:star_monolith")));
        assertFalse(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("minecraft:zombie")));
        assertFalse(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("abovethememe:dummy")));
        assertFalse(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("iceandfire:siren")));
        assertFalse(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("iceandfire:gorgon")));
        assertFalse(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("iceandfire:dragon_skull")));

        // Verified signature entities remain enabled
        assertTrue(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("alexsmobs:crimson_mosquito")));
        assertTrue(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("alexsmobs:void_worm")));
        assertTrue(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("celestisynth:rainfall_turret")));
        assertTrue(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("celestisynth:traverser")));
        assertTrue(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("cataclysm:ignis")));
        assertTrue(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("cataclysm:the_watcher")));
        assertTrue(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("legendary_monsters:posessed_paladin")));
        assertTrue(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("iceandfire:lightning_dragon")));
        assertTrue(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse("witherstormmod:withered_symbiont")));

        // Excluded non-combat misc entities must be filtered out
        String[] excludedPaths = {
                "screen_shake", "sky_color", "wall_watcher", "wither_smoke",
                "lightning_area_effect", "area_effect_cloud", "armor_stand",
                "falling_block", "item", "ender_pearl", "dragon_skull"
        };
        for (String p : excludedPaths) {
            assertTrue(RealModVfxSkillEngine.isExcludedMiscPath(p),
                    "Non-combat misc entity path must be excluded: " + p);
        }

        // Authentic combat entities must not be excluded
        String[] combatPaths = {
                "poison_shockwave", "death_laser_beam", "soul_strike",
                "lightning_dragon_charge", "blue_flaming_wither_skull", "dread_lich_skull"
        };
        for (String p : combatPaths) {
            assertFalse(RealModVfxSkillEngine.isExcludedMiscPath(p),
                    "Authentic combat entity path must not be excluded: " + p);
        }
    }

    @Test
    void testIafElementResolutionAndWitherStormInternalSafety() {
        assertEquals("lightning", RealModVfxSkillEngine.resolveIafChargeElement(
                ResourceLocation.tryParse("iceandfire:lightning_dragon_charge")));
        assertEquals("ice", RealModVfxSkillEngine.resolveIafChargeElement(
                ResourceLocation.tryParse("iceandfire:ice_dragon_charge")));
        assertEquals("fire", RealModVfxSkillEngine.resolveIafChargeElement(
                ResourceLocation.tryParse("iceandfire:fire_dragon_charge")));
        assertEquals("hydra_poison", RealModVfxSkillEngine.resolveIafChargeElement(
                ResourceLocation.tryParse("iceandfire:hydra_breath")));
        assertEquals("sea_bubbles", RealModVfxSkillEngine.resolveIafChargeElement(
                ResourceLocation.tryParse("iceandfire:sea_serpent_bubbles")));
        assertEquals("", RealModVfxSkillEngine.resolveIafChargeElement(
                ResourceLocation.tryParse("cataclysm:death_laser_beam")));

        assertTrue(NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity("witherstormmod:block_cluster"));
        assertTrue(NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity("witherstormmod:wither_storm"));
        assertTrue(NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity("witherstormmod:command_block"));
        assertFalse(NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity("witherstormmod:blue_flaming_wither_skull"));
        assertFalse(NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity("cataclysm:flame_strike"));
    }

    @Test
    void testSnifferReentrancyGuardAndSpeciesCacheClearing() {
        assertFalse(DynamicModBehaviorSniffer.isConceptKnifeCastInProgress());
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
        assertTrue(DynamicModBehaviorSniffer.isConceptKnifeCastInProgress());
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
        assertTrue(DynamicModBehaviorSniffer.isConceptKnifeCastInProgress());
        DynamicModBehaviorSniffer.endConceptKnifeCast();
        assertTrue(DynamicModBehaviorSniffer.isConceptKnifeCastInProgress());
        DynamicModBehaviorSniffer.endConceptKnifeCast();
        assertFalse(DynamicModBehaviorSniffer.isConceptKnifeCastInProgress());
        // Extra end must stay safe at false
        DynamicModBehaviorSniffer.endConceptKnifeCast();
        assertFalse(DynamicModBehaviorSniffer.isConceptKnifeCastInProgress());

        DynamicModBehaviorSniffer.recordSpeciesObservedEffect("cataclysm:ignis", "cataclysm:blazing_brand");
        assertTrue(DynamicModBehaviorSniffer.getObservedEffectsForType("cataclysm:ignis")
                .contains("cataclysm:blazing_brand"));
        DynamicModBehaviorSniffer.clearSpeciesCaches();
        assertTrue(DynamicModBehaviorSniffer.getObservedEffectsForType("cataclysm:ignis").isEmpty());
    }

    @Test
    void testSeveredCapabilityVillagerOffersAndCoreAttributeCleanup() {
        SeveredCapabilityImpl cap = new SeveredCapabilityImpl();

        CompoundTag offers = new CompoundTag();
        ListTag recipes = new ListTag();
        CompoundTag recipe = new CompoundTag();
        recipe.putInt("uses", 2);
        recipe.putInt("maxUses", 12);
        recipes.add(recipe);
        offers.put("Recipes", recipes);

        cap.setBorrowedVillagerOffers(offers);
        CompoundTag saved = cap.serializeNBT();
        SeveredCapabilityImpl restored = new SeveredCapabilityImpl();
        restored.deserializeNBT(saved);

        CompoundTag restoredOffers = restored.getBorrowedVillagerOffers();
        assertFalse(restoredOffers.isEmpty());
        assertEquals(1, restoredOffers.getList("Recipes", Tag.TAG_COMPOUND).size());
        assertEquals(2, restoredOffers.getList("Recipes", Tag.TAG_COMPOUND).getCompound(0).getInt("uses"));

        // Mutating returned copy must not mutate internal offers
        restoredOffers.getList("Recipes", Tag.TAG_COMPOUND).getCompound(0).putInt("uses", 99);
        assertEquals(2, restored.getBorrowedVillagerOffers().getList("Recipes", Tag.TAG_COMPOUND).getCompound(0).getInt("uses"));

        // TRAIT_ATTRIBUTES removal and expiry must clean core:atk/core:armor/core:speed
        cap.addBorrowedTrait(ISeveredCapability.TRAIT_ATTRIBUTES, 2);
        cap.putBorrowedCustomAttribute("core:atk", 8.0);
        cap.putBorrowedCustomAttribute("core:armor", 10.0);
        cap.putBorrowedCustomAttribute("core:speed", 0.05);
        cap.putBorrowedCustomAttribute("minecraft:generic.luck", 2.0);
        cap.tickBorrowedTraits();
        assertTrue(cap.getBorrowedCustomAttributes().containsKey("core:atk"));
        cap.tickBorrowedTraits();
        assertFalse(cap.hasBorrowedTrait(ISeveredCapability.TRAIT_ATTRIBUTES));
        assertFalse(cap.getBorrowedCustomAttributes().containsKey("core:atk"));
        assertFalse(cap.getBorrowedCustomAttributes().containsKey("core:armor"));
        assertFalse(cap.getBorrowedCustomAttributes().containsKey("core:speed"));
        assertEquals(2.0, cap.getBorrowedCustomAttributes().get("minecraft:generic.luck"));

        // Empty deserialize must keep normalized default slice normal (0, 1, 0)
        SeveredCapabilityImpl emptyLoaded = new SeveredCapabilityImpl();
        emptyLoaded.deserializeNBT(new CompoundTag());
        assertEquals(0.0f, emptyLoaded.getSliceNormalX(), 1e-6f);
        assertEquals(1.0f, emptyLoaded.getSliceNormalY(), 1e-6f);
        assertEquals(0.0f, emptyLoaded.getSliceNormalZ(), 1e-6f);
    }

    @Test
    void testContagionRuleKeysAndPacketRoundTrip() {
        String[] allTenLaws = {
                WorldContagionRuleHandler.KEY_WORLD_VIRUS,
                WorldContagionRuleHandler.KEY_WORLD_PARASITISM,
                WorldContagionRuleHandler.KEY_ZOMBIE_INFECTION,
                WorldContagionRuleHandler.KEY_MEME_CONTAGION,
                WorldContagionRuleHandler.KEY_INF_SCULKHORDE,
                WorldContagionRuleHandler.KEY_INF_SPORE,
                WorldContagionRuleHandler.KEY_INF_PHAYRIOSIS,
                WorldContagionRuleHandler.KEY_INF_SRPSYSTEM,
                WorldContagionRuleHandler.KEY_INF_MUTATIONCRAFT,
                WorldContagionRuleHandler.KEY_INF_WITHERSTORM
        };
        for (String key : allTenLaws) {
            assertTrue(WorldContagionRuleHandler.isContagionRuleKey(key),
                    "Contagion law key must be recognized: " + key);
        }
        assertFalse(WorldContagionRuleHandler.isContagionRuleKey("rule:fake_law"));
        assertFalse(WorldContagionRuleHandler.isContagionRuleKey(""));
        assertFalse(WorldContagionRuleHandler.isContagionRuleKey(null));

        SeverTraitRequestPacket pkt = new SeverTraitRequestPacket(
                1, 42, new BlockPos(10, 64, -20),
                SeverTraitRequestPacket.ACTION_HEALTH_BAR, 0, "x".repeat(400), 12.5f);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        SeverTraitRequestPacket.encode(pkt, buf);
        SeverTraitRequestPacket dec = SeverTraitRequestPacket.decode(buf);
        assertEquals(1, dec.targetMode());
        assertEquals(42, dec.entityId());
        assertEquals(new BlockPos(10, 64, -20), dec.targetPos());
        assertEquals(SeverTraitRequestPacket.ACTION_HEALTH_BAR, dec.actionKind());
        assertEquals(256, dec.strParam().length());
        assertEquals(12.5f, dec.floatParam(), 1e-6f);
    }

    @Test
    void testBeamSlashPacketStylesAndRoundTrip() {
        assertEquals(6, ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM);
        assertEquals(7, ConceptSlashPacket.STYLE_WITHER_TRACTOR_BEAM);
        assertEquals(8, ConceptSlashPacket.STYLE_DRAGON_FIRE_BREATH);
        assertEquals(9, ConceptSlashPacket.STYLE_DRAGON_ICE_BREATH);
        assertEquals(10, ConceptSlashPacket.STYLE_IAF_HYDRA_BREATH);
        assertEquals(11, ConceptSlashPacket.STYLE_IAF_SERPENT_BUBBLE);

        for (int style : new int[]{
                ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM,
                ConceptSlashPacket.STYLE_WITHER_TRACTOR_BEAM,
                ConceptSlashPacket.STYLE_DRAGON_FIRE_BREATH,
                ConceptSlashPacket.STYLE_DRAGON_ICE_BREATH,
                ConceptSlashPacket.STYLE_IAF_HYDRA_BREATH,
                ConceptSlashPacket.STYLE_IAF_SERPENT_BUBBLE
        }) {
            ConceptSlashPacket pkt = new ConceptSlashPacket(
                    12.5, 70.0, -4.25,
                    0.0f, -0.25f, 0.968f,
                    0.0f, 1.0f, 0.0f,
                    28.0f, 0xFFB040FF, style);
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            ConceptSlashPacket.encode(pkt, buf);
            ConceptSlashPacket dec = ConceptSlashPacket.decode(buf);
            assertEquals(style, dec.style());
        }
    }

    @Test
    void testInfectionModSignatureVfxAllowlistAndExclusions() {
        String[] verifiedInfectionMobs = {
                "spore:gazenbreacher", "spore:kraken", "spore:hindenburg", "spore:howitzer", "spore:usurper",
                "sculkhorde:sculk_spitter", "sculkhorde:sculk_guardian", "sculkhorde:sculk_enderman", "sculkhorde:angel_of_reaping",
                "phayriosisreborn:converted_skeleton", "phayriosisreborn:gory_beast",
                "phayriosisreborn:converted_evoker", "phayriosisreborn:immaculate_blightlord",
                "mutationcraft:parasitic_shooter", "mutationcraft:flayer"
        };
        for (String id : verifiedInfectionMobs) {
            assertTrue(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse(id)),
                    "Verified infection mod mob should have signature VFX: " + id);
        }

        String[] nonSignatureMobs = {
                "spore:tumor", "spore:infected_human",
                "sculkhorde:sculk_mite", "sculkhorde:sculk_leech",
                "phayriosisreborn:bomb", "phayriosisreborn:unknown_mob",
                "mutationcraft:blood_spike", "mutationcraft:poisoned_spikes", "mutationcraft:miter"
        };
        for (String id : nonSignatureMobs) {
            assertFalse(RealModVfxSkillEngine.hasSignatureModVfx(ResourceLocation.tryParse(id)),
                    "Non-signature or excluded entity must not match signature VFX: " + id);
        }
    }

    @Test
    void testDragonDualSkillRoutingAndPublicVfxApis() throws Exception {
        assertEquals("lightning", NativeMobMechanicEngine.classifyDragonBreathElement("iceandfire:lightning_dragon"));
        assertEquals("ice", NativeMobMechanicEngine.classifyDragonBreathElement("iceandfire:ice_dragon"));
        assertEquals("fire", NativeMobMechanicEngine.classifyDragonBreathElement("iceandfire:fire_dragon"));

        // Verify public Pass 2/3 dragon APIs exist with expected signatures
        assertNotNull(RealModVfxSkillEngine.class.getMethod(
                "castIafDragonBreath",
                ServerLevel.class, LivingEntity.class, LivingEntity.class,
                String.class, Vec3.class, Vec3.class));
        assertNotNull(RealModVfxSkillEngine.class.getMethod(
                "castIafDragonChargeVolley",
                ServerLevel.class, LivingEntity.class, LivingEntity.class,
                String.class, Vec3.class, Vec3.class));
        assertNotNull(RealModVfxSkillEngine.class.getMethod(
                "resolveIafDragonDamageSource", LivingEntity.class, String.class));
        assertNotNull(RealModVfxSkillEngine.class.getMethod(
                "playIafDragonSound",
                ServerLevel.class, LivingEntity.class, String.class, float.class, float.class));

        RealModVfxSkillEngine.clearRuntimeCaches();

        // executeNativeOnHit guards null cleanly
        assertFalse(NativeMobMechanicEngine.executeNativeOnHit(null, null, null, "iceandfire:fire_dragon"));
        assertFalse(NativeMobMechanicEngine.executeNativeOnHit(null, null, null, "witherstormmod:wither_storm"));
    }

    @Test
    void testPass4ModVfxPurityInvariants() throws Exception {
        Class<?> rendererCls = Class.forName("com.abovethememe.client.vfx.ConceptSlashVfxRenderer",
                false, ConceptAuthenticityRegressionTest.class.getClassLoader());
        for (Field f : rendererCls.getDeclaredFields()) {
            assertNotEquals("IAF_SUBMITTED_ARCS", f.getName(),
                    "One-shot IAF_SUBMITTED_ARCS gate must remain removed");
        }
        for (Method m : rendererCls.getDeclaredMethods()) {
            assertNotEquals("emitConeShell", m.getName(),
                    "Fake 8-sided emitConeShell must remain removed");
        }

        Path rendererSrc = Path.of("src/main/java/com/abovethememe/client/vfx/ConceptSlashVfxRenderer.java");
        if (Files.exists(rendererSrc)) {
            String text = Files.readString(rendererSrc, StandardCharsets.UTF_8);
            assertFalse(text.contains("IAF_SUBMITTED_ARCS"));
            assertFalse(text.contains("emitConeShell"));
            assertTrue(text.contains("AFTER_PARTICLES"));
            assertTrue(text.contains("RenderType.lightning()"));
            assertTrue(text.contains("WitherStormClientVfxBridge"));
        }

        Path vfxSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/RealModVfxSkillEngine.java");
        if (Files.exists(vfxSrc)) {
            String text = Files.readString(vfxSrc, StandardCharsets.UTF_8);
            assertFalse(text.contains("ParticleTypes.ELECTRIC_SPARK"));
            assertFalse(text.contains("ParticleTypes."));
            assertFalse(text.contains("broadcastCastSlash"));
            assertFalse(text.contains("broadcastWorldLawSlash"));
            assertTrue(text.contains("STYLE_IAF_HYDRA_BREATH"));
            assertTrue(text.contains("STYLE_IAF_SERPENT_BUBBLE"));
        }

        Path engineSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/NativeMobMechanicEngine.java");
        if (Files.exists(engineSrc)) {
            String text = Files.readString(engineSrc, StandardCharsets.UTF_8);
            assertFalse(text.contains("STYLE_SPATIAL_CLEAVE"));
            int tickIdx = text.indexOf("onServerTickWitherStormMechanics");
            assertTrue(tickIdx > 0);
            String tickTail = text.substring(tickIdx);
            assertFalse(tickTail.contains("ParticleTypes.PORTAL"));
        }
    }

    @Test
    void testPass5CrossSubsystemInvariants() throws Exception {
        // 1. Exact flag-token matching ("fall" must NOT match "all" or substring tokens)
        Class<?> graftCls = Class.forName("com.abovethememe.core.conceptknife.ConceptItemGrafting",
                false, ConceptAuthenticityRegressionTest.class.getClassLoader());
        Method hasExactFlagToken = graftCls.getDeclaredMethod("hasExactFlagToken", String.class, String.class);
        hasExactFlagToken.setAccessible(true);
        assertFalse((Boolean) hasExactFlagToken.invoke(null, "fall", "all"));
        assertFalse((Boolean) hasExactFlagToken.invoke(null, "fall_immune", "all"));
        assertFalse((Boolean) hasExactFlagToken.invoke(null, "", "all"));
        assertFalse((Boolean) hasExactFlagToken.invoke(null, null, "all"));
        assertTrue((Boolean) hasExactFlagToken.invoke(null, "all", "all"));
        assertTrue((Boolean) hasExactFlagToken.invoke(null, "fall,all", "all"));
        assertTrue((Boolean) hasExactFlagToken.invoke(null, "fall; fire", "fall"));

        // 2. Mixin Pass 5 invariants (RedStoneWireBlockMixin Option A, EntityRenderDispatcherMixin, EntityMixin, ItemStackMixin)
        Path mixinJson = Path.of("src/main/resources/abovethememe.mixins.json");
        if (Files.exists(mixinJson)) {
            String json = Files.readString(mixinJson, StandardCharsets.UTF_8);
            assertTrue(json.contains("\"RedStoneWireBlockMixin\""));
        }
        Path blockStateBaseMixin = Path.of("src/main/java/com/abovethememe/mixin/BlockStateBaseMixin.java");
        if (Files.exists(blockStateBaseMixin)) {
            String text = Files.readString(blockStateBaseMixin, StandardCharsets.UTF_8);
            assertFalse(text.contains("isSignalSource"));
        }
        Path redstoneMixin = Path.of("src/main/java/com/abovethememe/mixin/RedStoneWireBlockMixin.java");
        if (Files.exists(redstoneMixin)) {
            String text = Files.readString(redstoneMixin, StandardCharsets.UTF_8);
            assertTrue(text.contains("canRedstoneConnectTo"));
            assertTrue(text.contains("getConnectingSide"));
        }
        Path renderDispMixin = Path.of("src/main/java/com/abovethememe/mixin/client/EntityRenderDispatcherMixin.java");
        if (Files.exists(renderDispMixin)) {
            String text = Files.readString(renderDispMixin, StandardCharsets.UTF_8);
            assertTrue(text.contains("applyCustomLivingScale"));
            assertTrue(text.contains("LivingEntityRenderer"));
        }
        Path entityMixin = Path.of("src/main/java/com/abovethememe/mixin/EntityMixin.java");
        if (Files.exists(entityMixin)) {
            String text = Files.readString(entityMixin, StandardCharsets.UTF_8);
            assertTrue(text.contains("getAbilities().invulnerable"));
            assertTrue(text.contains("isCreative()"));
            assertTrue(text.contains("hasGraftedZeroGravityPhysics"));
        }
        Path itemStackMixin = Path.of("src/main/java/com/abovethememe/mixin/ItemStackMixin.java");
        if (Files.exists(itemStackMixin)) {
            String text = Files.readString(itemStackMixin, StandardCharsets.UTF_8);
            assertTrue(text.contains("!ConceptItemGrafting.hasGraftedFood(self)"));
        }

        // 3. VFX & Sniffer Pass 5 invariants
        Path rendererSrc = Path.of("src/main/java/com/abovethememe/client/vfx/ConceptSlashVfxRenderer.java");
        if (Files.exists(rendererSrc)) {
            String text = Files.readString(rendererSrc, StandardCharsets.UTF_8);
            assertTrue(text.contains("ParticleDragonFlame"));
            assertTrue(text.contains("ParticleDragonFrost"));
            assertTrue(text.contains("CHAIN_OWNER_KEYS"));
            assertTrue(text.contains("CONSECUTIVE"));
            assertTrue(text.contains("tractorBeamNightColor"));
        }
        Path vfxSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/RealModVfxSkillEngine.java");
        if (Files.exists(vfxSrc)) {
            String text = Files.readString(vfxSrc, StandardCharsets.UTF_8);
            assertTrue(text.contains("ACTIVE_PLAYER_BEAMS"));
            assertTrue(text.contains("logFailureOnce"));
            assertTrue(text.contains("PlayerLoggedOutEvent"));
            assertTrue(text.contains("AbstractArrow.Pickup.DISALLOWED"));
            assertTrue(text.contains("witherstormmod:tentacle_spike"));
        }
        Path snifferSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/DynamicModBehaviorSniffer.java");
        if (Files.exists(snifferSrc)) {
            String text = Files.readString(snifferSrc, StandardCharsets.UTF_8);
            assertTrue(text.contains("\"obs_eff:\""));
            assertTrue(text.contains("getCreatorEntity"));
            assertTrue(text.contains("getCasterID"));
        }

        // 4. Mob mechanics & World/Block Pass 5 invariants
        Path mobSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/NativeMobMechanicEngine.java");
        if (Files.exists(mobSrc)) {
            String text = Files.readString(mobSrc, StandardCharsets.UTF_8);
            assertTrue(text.contains("TENTACLE_SPIKE_STAB"));
            assertTrue(text.contains("BuiltInLootTables.SNIFFER_DIGGING"));
            assertTrue(text.contains("BIO_AQUATIC"));
            assertTrue(text.contains("BIO_SNIFFER_DIG"));
            assertTrue(text.contains("event.getSource().getDirectEntity() =="));
        }
        Path blockMgrSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/BlockMechanicManager.java");
        if (Files.exists(blockMgrSrc)) {
            String text = Files.readString(blockMgrSrc, StandardCharsets.UTF_8);
            assertTrue(text.contains("storage.canExtract() && storage.getEnergyStored() > 0"));
        }
        Path miningSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/EntityBlockMiningHandler.java");
        if (Files.exists(miningSrc)) {
            String text = Files.readString(miningSrc, StandardCharsets.UTF_8);
            assertTrue(text.contains("LootParams.Builder"));
        }
        Path worldSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/WorldConceptHandler.java");
        if (Files.exists(worldSrc)) {
            String text = Files.readString(worldSrc, StandardCharsets.UTF_8);
            assertTrue(text.contains("KEY_FALL_DAMAGE"));
            assertTrue(text.contains("KEY_DROWNING_DAMAGE"));
            assertTrue(text.contains("sl.explode("));
        }
    }

    @Test
    void testPass6CrossSubsystemInvariants() throws Exception {
        // 1. ConceptSlashPacket.STYLE_GUARDIAN_LASER == 12 round-trip
        assertEquals(12, ConceptSlashPacket.STYLE_GUARDIAN_LASER);
        ConceptSlashPacket guardianPkt = new ConceptSlashPacket(
                10.5, 70.25, -4.5,
                0.0f, 0.0f, 1.0f,
                0.0f, 1.0f, 0.0f,
                12.0f, 0xFF44FFEE, ConceptSlashPacket.STYLE_GUARDIAN_LASER);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        ConceptSlashPacket.encode(guardianPkt, buf);
        ConceptSlashPacket decoded = ConceptSlashPacket.decode(buf);
        assertEquals(ConceptSlashPacket.STYLE_GUARDIAN_LASER, decoded.style());

        // 2. VibrationSystemListenerMixin registered in abovethememe.mixins.json + hasAnySeveredSilence
        Path mixinJson = Path.of("src/main/resources/abovethememe.mixins.json");
        if (Files.exists(mixinJson)) {
            String json = Files.readString(mixinJson, StandardCharsets.UTF_8);
            assertTrue(json.contains("\"VibrationSystemListenerMixin\""));
        }
        Path vibMixin = Path.of("src/main/java/com/abovethememe/mixin/VibrationSystemListenerMixin.java");
        if (Files.exists(vibMixin)) {
            String text = Files.readString(vibMixin, StandardCharsets.UTF_8);
            assertTrue(text.contains("isOccluded"));
            assertTrue(text.contains("hasAnySeveredSilence"));
            assertTrue(text.contains("BLOCK_SILENCE"));
        }

        // 3. RealModVfxSkillEngine Pass 6 invariants (kobolediator -> earthquake, no koboleton/dead IDs, bytecode opcode scanner)
        Path vfxSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/RealModVfxSkillEngine.java");
        if (Files.exists(vfxSrc)) {
            String text = Files.readString(vfxSrc, StandardCharsets.UTF_8);
            assertTrue(text.contains("\"kobolediator\""));
            assertTrue(text.contains("earthquake"));
            assertFalse(text.contains("koboleton"));
            assertFalse(text.contains("legendary_monsters:dark_cloud_golem"));
            assertFalse(text.contains("cataclysm:old_netherite_monstrosity"));
            assertFalse(text.contains("cataclysm:ancient_ancient_remnant"));
            assertTrue(text.contains("scanCodeAttributeForSpawnTokens"));
            assertTrue(text.contains("0xC1"));
            assertTrue(text.contains("0xC0"));
        }

        // 4. NativeMobMechanicEngine, ConceptKnifeDispatcher, EntityConceptRulesHandler Pass 6 invariants
        Path mobSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/NativeMobMechanicEngine.java");
        if (Files.exists(mobSrc)) {
            String text = Files.readString(mobSrc, StandardCharsets.UTF_8);
            assertTrue(text.contains("target.getMobType() != MobType.UNDEAD"));
            assertTrue(text.contains("BIO_MOOSHROOM_STEW"));
            assertTrue(text.contains("CORROSION_EFFECT_BY_NS"));
            assertTrue(text.contains("STYLE_GUARDIAN_LASER"));
            int collectIdx = text.indexOf("detectBioPassives(");
            assertTrue(collectIdx > 0);
            int collectEnd = text.indexOf("public static ", collectIdx + 30);
            String collectTail = text.substring(collectIdx, collectEnd > collectIdx ? collectEnd : text.length());
            assertFalse(collectTail.contains("PiglinBrute"));
            assertFalse(collectTail.contains(">= 400.0f"));
            assertTrue(collectTail.contains("BIO_SLIME_BOUNCE"));
        }
        Path dispSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/ConceptKnifeDispatcher.java");
        if (Files.exists(dispSrc)) {
            String text = Files.readString(dispSrc, StandardCharsets.UTF_8);
            int immIdx = text.indexOf("public static String detectEntityImmunityFlags(");
            assertTrue(immIdx > 0);
            int immEnd = text.indexOf("public static ", immIdx + 30);
            String immBody = text.substring(immIdx, immEnd > immIdx ? immEnd : text.length());
            assertTrue(immBody.contains("!(target instanceof WitherBoss) && !(target instanceof EnderDragon)"));
            assertTrue(immBody.contains("Attributes.KNOCKBACK_RESISTANCE) >= 0.99"));
            assertTrue(immBody.contains("MagmaCube"));
            int attrIdx = text.indexOf("chosen == ISeveredCapability.TRAIT_ATTRIBUTES");
            assertTrue(attrIdx > 0);
            String attrBody = text.substring(attrIdx, Math.min(text.length(), attrIdx + 1800));
            assertFalse(attrBody.contains("Math.max(4.0"));
            assertFalse(attrBody.contains("Math.max(2.0"));
        }
        Path rulesSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/EntityConceptRulesHandler.java");
        if (Files.exists(rulesSrc)) {
            String text = Files.readString(rulesSrc, StandardCharsets.UTF_8);
            int sndIdx = text.indexOf("public static String resolveEntitySignatureSound(");
            assertTrue(sndIdx > 0);
            int sndEnd = text.indexOf("private static ", sndIdx + 30);
            String sndBody = text.substring(sndIdx, sndEnd > sndIdx ? sndEnd : text.length());
            assertFalse(sndBody.contains("minecraft:entity.villager.ambient"));
        }

        // 5. ItemMechanicInspector & PlayerUniversalTraitHandler Pass 6 invariants
        Path itemInspSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/ItemMechanicInspector.java");
        if (Files.exists(itemInspSrc)) {
            String text = Files.readString(itemInspSrc, StandardCharsets.UTF_8);
            assertTrue(text.contains("if (!cbSummary.isEmpty())"));
        }
        Path uniSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/PlayerUniversalTraitHandler.java");
        if (Files.exists(uniSrc)) {
            String text = Files.readString(uniSrc, StandardCharsets.UTF_8);
            assertTrue(text.contains("BIO_RULE_ANTI_GRIEF_AURA"));
            assertTrue(text.contains("BIO_RULE_TILE_FORTUNE"));
            assertTrue(text.contains("BIO_RULE_NATURAL_REGEN"));
            assertTrue(text.contains("BIO_HEAVY_GRAVITY"));
            assertTrue(text.contains("TAG_FIRE_IMMUNE_DROP"));
            assertFalse(text.contains("Items.GOLD_NUGGET"));
            int applyRuleIdx = text.indexOf("public static Component applyWorldRuleToEntity(");
            assertTrue(applyRuleIdx > 0);
            int applyRuleEnd = text.indexOf("public static ", applyRuleIdx + 30);
            String applyRuleBody = text.substring(applyRuleIdx, applyRuleEnd > applyRuleIdx ? applyRuleEnd : text.length());
            assertFalse(applyRuleBody.contains("\"minecraft:regeneration\""));
        }

        // 6. BlockMechanicManager & WorldContagionRuleHandler Pass 6 invariants
        Path blockMgrSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/BlockMechanicManager.java");
        if (Files.exists(blockMgrSrc)) {
            String text = Files.readString(blockMgrSrc, StandardCharsets.UTF_8);
            assertTrue(text.contains("hasAnySeveredSilence"));
            int detectIdx = text.indexOf("public static String detectBlockSpecialKindFromBlock(");
            assertTrue(detectIdx > 0);
            int detectEnd = text.indexOf("public static ", detectIdx + 30);
            String detectBody = text.substring(detectIdx, detectEnd > detectIdx ? detectEnd : text.length());
            assertFalse(detectBody.contains("path.contains(\"ice\")"));
            assertFalse(detectBody.contains("WetSpongeBlock"));
            assertFalse(detectBody.contains("redstone_ore"));
            assertFalse(detectBody.contains("honeycomb"));
            assertTrue(detectBody.contains("block instanceof SpongeBlock"));
            assertTrue(detectBody.contains("block instanceof HoneyBlock"));
        }
        net.minecraft.world.effect.MobEffect dummyHarmful =
                new net.minecraft.world.effect.MobEffect(net.minecraft.world.effect.MobEffectCategory.HARMFUL, 0) {};
        assertFalse(WorldContagionRuleHandler.isParasitismEffect(
                dummyHarmful,
                ResourceLocation.fromNamespaceAndPath("minecraft", "hunger")));
        Path contagionSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/WorldContagionRuleHandler.java");
        if (Files.exists(contagionSrc)) {
            String text = Files.readString(contagionSrc, StandardCharsets.UTF_8);
            int pulseIdx = text.indexOf("public static boolean triggerContagionLawPulse(");
            assertTrue(pulseIdx > 0);
            int nextMethodIdx = text.indexOf("public static boolean ", pulseIdx + 30);
            String pulseBody = text.substring(pulseIdx, nextMethodIdx > pulseIdx ? nextMethodIdx : text.length());
            assertFalse(pulseBody.contains("minecraft:silverfish"));
            assertFalse(pulseBody.contains("EntityType.SILVERFISH"));
        }

        // 7. Pass 6.1 conceptual block-on-entity adjustments (beacon_levels, zero-fuel furnace/blast/smoker, no sponge_wet/stored_fe cap, pinball=3)
        Path miningSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/EntityBlockMiningHandler.java");
        if (Files.exists(miningSrc)) {
            String text = Files.readString(miningSrc, StandardCharsets.UTF_8);
            assertTrue(text.contains("beacon_levels"));
            assertTrue(text.contains("RecipeType.BLASTING"));
            assertTrue(text.contains("RecipeType.SMOKING"));
            assertTrue(text.contains("inflate(2.0"));
            assertFalse(text.contains("consumeInventoryFuelIfNeeded"));
            assertFalse(text.contains("sponge_wet"));
            assertFalse(text.contains("stored_fe"));
        }
        Path physSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/BlockPhysicsTraitHandler.java");
        if (Files.exists(physSrc)) {
            String text = Files.readString(physSrc, StandardCharsets.UTF_8);
            assertTrue(text.contains("TAG_PINBALL_BOUNCES"));
            assertTrue(text.contains("putInt(TAG_PINBALL_BOUNCES, 3)"));
            assertTrue(text.contains("-vel.x * 1.05"));
        }
    }

    @Test
    void testFreePotionAndFoodGraftingInvariants() throws Exception {
        Path graftingSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/ConceptItemGrafting.java");
        assertTrue(Files.exists(graftingSrc));
        String grafting = Files.readString(graftingSrc, StandardCharsets.UTF_8);
        assertTrue(grafting.contains("list.size() >= 64"));
        String effects = Files.readString(graftingSrc.resolveSibling("CarrierEffects.java"), StandardCharsets.UTF_8);
        assertTrue(grafting.contains("CarrierEffects.apply(source, target, spec)"));
        assertTrue(effects.contains("spec.getEffect().isInstantenous()"));
        assertTrue(effects.contains("spec.getEffect().applyInstantenousEffect(source, source, target, spec.getAmplifier(), 1.0)"));
        assertTrue(grafting.contains("applyAllGraftedEffectsOnConsume"));
        assertTrue(grafting.contains("rebuildGraftedFoodTag"));
        assertTrue(grafting.contains("onLivingUseItemFinishGraftedEffects"));
        assertTrue(grafting.contains("onProjectileJoinGraftedEffects"));
        assertTrue(grafting.contains("onProjectileImpactGraftedEffects"));

        Path livingMixinSrc = Path.of("src/main/java/com/abovethememe/mixin/LivingEntityMixin.java");
        assertTrue(Files.exists(livingMixinSrc));
        String livingMixin = Files.readString(livingMixinSrc, StandardCharsets.UTF_8);
        assertTrue(livingMixin.contains("applyAllGraftedEffectsOnConsume(level, living, stack)"));

        Path itemMixinSrc = Path.of("src/main/java/com/abovethememe/mixin/ItemStackMixin.java");
        assertTrue(Files.exists(itemMixinSrc));
        String itemMixin = Files.readString(itemMixinSrc, StandardCharsets.UTF_8);
        assertTrue(itemMixin.contains("!ItemMechanicInspector.isAlwaysEatSevered(self) && !ConceptItemGrafting.getGraftedEffectSpecs(self).isEmpty()"));
        assertTrue(itemMixin.contains("applyAllGraftedEffectsOnConsume(level, entity, self)"));

        Path inspectorSrc = Path.of("src/main/java/com/abovethememe/core/conceptknife/ItemMechanicInspector.java");
        assertTrue(Files.exists(inspectorSrc));
        String inspector = Files.readString(inspectorSrc, StandardCharsets.UTF_8);
        assertTrue(inspector.contains("\"potion:\" + idx + \":\" + effId"));
        assertTrue(inspector.contains("\"stew_effect:\" + idx + \":\" + effId"));
        assertTrue(inspector.contains("resolveStewEffect"));
    }

    @Test
    void testPass8CrossSubsystemInvariants() throws Exception {
        // 1. Pinned cross-worker runtime APIs & null-safety checks
        Class<?> deepInspCls = Class.forName("com.abovethememe.core.conceptknife.ModEntityDeepInspector",
                false, ConceptAuthenticityRegressionTest.class.getClassLoader());
        assertNotNull(deepInspCls.getMethod("setSynchedFieldValue",
                LivingEntity.class, String.class, net.minecraft.nbt.Tag.class));
        assertNotNull(deepInspCls.getMethod("collectBrainBehaviorClassNames", LivingEntity.class));
        String deepInspSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ModEntityDeepInspector.java"), StandardCharsets.UTF_8);
        assertTrue(deepInspSrc.contains("public static boolean setSynchedFieldValue("));
        assertTrue(deepInspSrc.contains("public static List<String> collectBrainBehaviorClassNames("));
        assertFalse(ConceptItemGrafting.hasGraftedImmunityFlag(null, "fire"));
        assertEquals(0, ConceptItemGrafting.getGraftedBlockLightLevel(null));
        assertEquals("", ConceptItemGrafting.getGraftedBlockSourceId(null, "furnace"));
        assertNull(com.abovethememe.util.EntityUtils.unwrapLiving(null));

        // 2. RealModVfxSkillEngine.isExcludedMiscPath Pass 8 segment/attack-token matching
        assertFalse(RealModVfxSkillEngine.isExcludedMiscPath("particle_beam"));
        assertFalse(RealModVfxSkillEngine.isExcludedMiscPath("void_portal"));
        assertFalse(RealModVfxSkillEngine.isExcludedMiscPath("falling_meteor"));
        assertFalse(RealModVfxSkillEngine.isExcludedMiscPath("shadow_skull"));
        assertFalse(RealModVfxSkillEngine.isExcludedMiscPath("undead_bolt"));
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("falling_block"));
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("end_portal"));
        assertTrue(RealModVfxSkillEngine.isExcludedMiscPath("marker"));

        // 3. Cross-slot "any_hand", multi-op severing, ItemStackMixin hooks, ForgeCaps & multi-power rotation
        String inspector = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ItemMechanicInspector.java"), StandardCharsets.UTF_8);
        assertTrue(inspector.contains("\"any_hand\""));
        assertTrue(inspector.contains("source_item_caps"));
        assertTrue(inspector.contains("BlockItem.class"));
        assertTrue(inspector.contains("ElytraItem"));
        assertTrue(inspector.contains("SuspiciousStewItem"));

        String grafting = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ConceptItemGrafting.java"), StandardCharsets.UTF_8);
        assertTrue(grafting.contains("\"any_hand\""));
        assertTrue(grafting.contains("TAG_PROXY_CYCLE_IDX"));
        // BorrowedEquipment now scopes slot reads and writes without moving the physical host.
        String tickPath = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ItemGraftTick.java"), StandardCharsets.UTF_8);
        assertTrue(grafting.contains("ItemGraftTick.run(level,user,proxy,slot,selected)"));
        assertTrue(tickPath.contains("try (var scope = BorrowedEquipment.open(")
                && tickPath.contains("return scope.result()"));
        String virtualSlots = Files.readString(Path.of("src/main/java/com/abovethememe/mixin/BorrowedInventoryMixin.java"), StandardCharsets.UTF_8);
        assertTrue(virtualSlots.contains("method=\"getItem\",at=@At(\"HEAD\")")
                && virtualSlots.contains("method=\"setItem\"") && virtualSlots.contains("scope.replace(stack)"));
        assertTrue(grafting.contains("source_item_caps"));
        assertTrue(grafting.contains("ProjectileWeaponItem"));
        assertTrue(grafting.contains("hasGraftedImmunityFlag"));
        assertTrue(grafting.contains("getGraftedBlockLightLevel"));
        assertTrue(grafting.contains("getGraftedBlockSourceId"));

        String itemMixin = Files.readString(Path.of("src/main/java/com/abovethememe/mixin/ItemStackMixin.java"), StandardCharsets.UTF_8);
        String toolMixin = Files.readString(Path.of("src/main/java/com/abovethememe/mixin/ItemToolActionMixin.java"), StandardCharsets.UTF_8);
        assertTrue(toolMixin.contains("ItemStack.class") && toolMixin.contains("boolean canPerformAction(")
                && toolMixin.contains("boolean onBlockStartBreak("));
        // IForgeItemStack.onArmorTick is an inherited default method. Check the real Forge dispatcher.
        String inventoryMixin = Files.readString(Path.of("src/main/java/com/abovethememe/mixin/PlayerInventoryTickMixin.java"), StandardCharsets.UTF_8);
        assertTrue(inventoryMixin.contains("ItemStack;onInventoryTick(")
                && inventoryMixin.contains("!ItemMechanicInspector.isSpecialSevered(stack)")
                && inventoryMixin.contains("ConceptItemGrafting.executeGraftedInventoryTick"));
        assertTrue(tickPath.contains("proxy.onInventoryTick(") && tickPath.contains("proxy.onArmorTick("));
        assertTrue(itemMixin.contains("method = \"getDestroySpeed\""));
        assertTrue(itemMixin.contains("method = \"isCorrectToolForDrops\""));
        assertTrue(itemMixin.contains("method = \"mineBlock\""));
        assertTrue(itemMixin.contains("method = \"isEdible\""));

        // 4. SinScoreTracker ServerBossEvent & EntityUtils multi-segment unwrap
        String entityUtils = Files.readString(Path.of("src/main/java/com/abovethememe/util/EntityUtils.java"), StandardCharsets.UTF_8);
        assertTrue(entityUtils.contains("\"getParentEntity\""));
        assertTrue(entityUtils.contains("getParentId"));
        String sinTracker = Files.readString(Path.of("src/main/java/com/abovethememe/core/sin/SinScoreTracker.java"), StandardCharsets.UTF_8);
        assertTrue(sinTracker.contains("BOSS_EVENT_FIELD_CACHE"));
        assertTrue(sinTracker.contains("ServerBossEvent"));

        // 5. NativeMobMechanicEngine CAPTURED_PROJECTILES/summon_ally| & ModMechanicSeverHandler bypass/attrs/knockback
        String mobEngine = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/NativeMobMechanicEngine.java"), StandardCharsets.UTF_8);
        int joinIdx = mobEngine.indexOf("onEntityJoinCapture(");
        assertTrue(joinIdx > 0);
        int capBucketIdx = mobEngine.indexOf("CAPTURED_PROJECTILES.get()", joinIdx);
        int inProxyIdx = mobEngine.indexOf("IN_NATIVE_PROXY.get()", joinIdx);
        assertTrue(capBucketIdx > joinIdx && inProxyIdx > capBucketIdx,
                "CAPTURED_PROJECTILES.get() must be checked BEFORE IN_NATIVE_PROXY.get()");
        assertTrue(mobEngine.contains("active_skill:summon_ally|"));

        String severHandler = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ModMechanicSeverHandler.java"), StandardCharsets.UTF_8);
        assertTrue(severHandler.contains("RAW_DAMAGE_AMOUNTS"));
        assertTrue(severHandler.contains("LivingKnockBackEvent"));
        assertTrue(severHandler.contains("\"op\" + opIdx + \"|\""));
        assertTrue(severHandler.contains("AttributeModifier.Operation.MULTIPLY_BASE"));
        assertTrue(severHandler.contains("AttributeModifier.Operation.MULTIPLY_TOTAL"));

        // 6. JsonTraitPaperItem / ConceptKnifeDispatcher / WorldConceptHandler / BlockMechanicManager Pass 8 invariants
        String dispatcher = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ConceptKnifeDispatcher.java"), StandardCharsets.UTF_8);
        assertTrue(dispatcher.contains("getParts()"));
        assertTrue(dispatcher.contains("safeCanBeAffected"));

        String paper = Files.readString(Path.of("src/main/java/com/abovethememe/item/JsonTraitPaperItem.java"), StandardCharsets.UTF_8);
        assertTrue(paper.contains("KIND_ITEM_UNBREAKABLE"));
        assertTrue(paper.contains("isBlockGraftableTrait"));
        assertTrue(paper.contains("setSynchedFieldValue"));

        String worldHandler = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/WorldConceptHandler.java"), StandardCharsets.UTF_8);
        assertTrue(worldHandler.contains("handleWorldRulePaperUse"));

        String blockMgr = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/BlockMechanicManager.java"), StandardCharsets.UTF_8);
        assertTrue(blockMgr.contains("onRightClickBlockPrePlaceSnapshot"));
        assertFalse(blockMgr.contains("PENDING_DROP_SEVER_MASK"));
        String harvest = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/BlockHarvest.java"));
        assertTrue(harvest.contains("h.player != miner") && harvest.contains("stack.copyWithCount(1)"));
        assertTrue(harvest.contains("!h.removed") && harvest.contains("CURRENT.remove()"));
    }

    @Test
    void testPass9RealBugFixesAndModCompatInvariants() throws Exception {
        // 1. AuthorBrushSyncPacket & WorldCodexSyncPacket GZIP roundtrip tests
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        com.abovethememe.network.AuthorBrushSyncPacket brushIn =
                com.abovethememe.network.AuthorBrushSyncPacket.forDeathBrushState(true);
        com.abovethememe.network.AuthorBrushSyncPacket.encode(brushIn, buf);
        int brushWire = buf.readableBytes();
        assertTrue(brushWire > 0 && brushWire < 512);
        com.abovethememe.network.AuthorBrushSyncPacket brushOut =
                com.abovethememe.network.AuthorBrushSyncPacket.decode(buf);
        assertEquals(-2, brushOut.openMode());
        assertTrue(brushOut.hasBrushForDeath());

        buf.clear();
        String bigChapter = "Rule line: dirt -> diamond\n".repeat(400);
        com.abovethememe.network.WorldCodexSyncPacket codexIn =
                new com.abovethememe.network.WorldCodexSyncPacket(
                        java.util.List.of(bigChapter), 0, 12, "Mob", "Stone",
                        35, 0, "world/codex.txt", true,
                        java.util.List.of(), java.util.List.of("clip"), true, "OK");
        com.abovethememe.network.WorldCodexSyncPacket.encode(codexIn, buf);
        int codexWire = buf.readableBytes();
        assertTrue(codexWire > 0 && codexWire < 1024, "GZIP WorldCodexSyncPacket should compress, got=" + codexWire);
        com.abovethememe.network.WorldCodexSyncPacket codexOut =
                com.abovethememe.network.WorldCodexSyncPacket.decode(buf);
        assertEquals(1, codexOut.chapters().size());
        assertEquals(bigChapter, codexOut.chapters().get(0));
        assertTrue(codexOut.openScreen());
        assertEquals("OK", codexOut.statusFeedback());

        // 2. Worker D Pass 9 invariants: Anvil left.getCount() != 1, no double inventoryTick, ItemStackMixin tool proxy + Math.max, BlockMechanicManager redstone/split(1), BlockUiGraftManager identity
        String grafting = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ConceptItemGrafting.java"), StandardCharsets.UTF_8);
        assertTrue(grafting.contains("left.getCount() != 1"));
        // Forge and vanilla may both enter in one tick. A separate armor tick would double-apply.
        assertTrue(grafting.contains("PASSIVE_TICKS.get()") && grafting.contains("mark.time == level.getGameTime()")
                && grafting.contains("mark.owner == entity.getId()") && grafting.contains("mark.age == entity.tickCount"));
        assertFalse(grafting.contains("onPlayerTickGraftedArmor("));

        String itemMixin = Files.readString(Path.of("src/main/java/com/abovethememe/mixin/ItemStackMixin.java"), StandardCharsets.UTF_8);
        int dsIdx = itemMixin.indexOf("abovethememe$neutralizeSeveredDestroySpeed");
        assertTrue(dsIdx > 0);
        int dsEnd = itemMixin.indexOf("abovethememe$neutralizeSeveredCorrectTool", dsIdx);
        String dsBody = itemMixin.substring(dsIdx, dsEnd);
        // A single selected tool must supply both speed and harvest tier, including a
        // slower but qualified pick on a faster, under-tier host.
        assertTrue(dsBody.contains("graftedTool(") && dsBody.contains(".getDestroySpeed(state)"));
        String dropBody = itemMixin.substring(dsEnd,itemMixin.indexOf("abovethememe$blockOrProxyMineBlock",dsEnd));
        assertTrue(dropBody.contains("graftedTool(") && dropBody.contains(".isCorrectToolForDrops(state)"));
        // A severed base can still receive an independent numeric grant.
        assertTrue(dsBody.contains("ToolRatings.speed(self,state,1.0f)"));
        assertTrue(dropBody.contains("ToolRatings.harvest(self,state,false)"));
        String ratings=Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ToolRatings.java"));
        assertTrue(ratings.contains("return base || best(host,state,false,0)>0;")
                && ratings.contains("if (grants==null) return base;"));

        String blockMgr = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/BlockMechanicManager.java"), StandardCharsets.UTF_8);
        assertTrue(blockMgr.contains("\"redstone\""));
        String harvest = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/BlockHarvest.java"));
        assertTrue(harvest.contains("h.attach(stack.copyWithCount(1))")
                && harvest.contains("result.add(stack.copyWithCount(stack.getCount()-1))"));
        assertTrue(blockMgr.contains("edibleBitesLeft"));

        String uiGraft = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/BlockUiGraftManager.java"), StandardCharsets.UTF_8);
        assertTrue(uiGraft.contains("tossed == host"));
        assertTrue(uiGraft.contains("PlayerEvent.PlayerRespawnEvent"));

        // 3. Worker B Pass 9 invariants: DynamicCalligraphyTextCache, OobArchiveScreen, BossBarSplitOverlay, CalligraphyConceptualVfx
        String textCache = Files.readString(Path.of("src/main/java/com/abovethememe/client/vfx/DynamicCalligraphyTextCache.java"), StandardCharsets.UTF_8);
        assertTrue(textCache.contains("getTextureManager().release(textureId)"));
        String archive = Files.readString(Path.of("src/main/java/com/abovethememe/client/gui/OobArchiveScreen.java"), StandardCharsets.UTF_8);
        assertTrue(archive.contains("enableScissor("));
        assertTrue(archive.contains("mouseScrolled("));
        String bossSplit = Files.readString(Path.of("src/main/java/com/abovethememe/client/gui/BossBarSplitOverlay.java"), StandardCharsets.UTF_8);
        assertTrue(bossSplit.contains("matchesBarName(barNorm, e.normalizedName())"));
        assertTrue(bossSplit.contains("latestFallback"));
        assertTrue(bossSplit.contains("now - e.timestampMs() <= 1200L"));
        String calVfx = Files.readString(Path.of("src/main/java/com/abovethememe/client/vfx/CalligraphyConceptualVfx.java"), StandardCharsets.UTF_8);
        assertTrue(calVfx.contains("prevFbo > 0 ? prevFbo : main.frameBufferId"));

        // 4. Worker C Pass 9 invariants: NativeMobMechanicEngine, ModMechanicSeverHandler, Kindness/Madubiao/BitterPotato, damage_type tags
        String mobEngine = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/NativeMobMechanicEngine.java"), StandardCharsets.UTF_8);
        int rangedIdx = mobEngine.indexOf("public static boolean hasAnySeveredRangedSkill(");
        assertTrue(rangedIdx > 0);
        int rangedEnd = mobEngine.indexOf("public static ", rangedIdx + 30);
        String rangedBody = mobEngine.substring(rangedIdx, rangedEnd > rangedIdx ? rangedEnd : mobEngine.length());
        assertFalse(rangedBody.contains("summon_ally|"));

        String severHandler = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ModMechanicSeverHandler.java"), StandardCharsets.UTF_8);
        assertTrue(severHandler.contains("target.getAbsorptionAmount() > absorbBefore + 1.0f"));
        assertTrue(severHandler.contains("@SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)\r\n    public static void onLivingDamageLowest")
                || severHandler.contains("@SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)\n    public static void onLivingDamageLowest"));

        String evang = Files.readString(Path.of("src/main/java/com/abovethememe/core/ai/KindnessEvangelizeGoal.java"), StandardCharsets.UTF_8);
        assertTrue(evang.contains("scanCooldown"));
        String kindnessMgr = Files.readString(Path.of("src/main/java/com/abovethememe/core/kindness/KindnessManager.java"), StandardCharsets.UTF_8);
        assertTrue(kindnessMgr.contains("isHostPlayer()"));
        String madubiaoMgr = Files.readString(Path.of("src/main/java/com/abovethememe/core/madubiao/MadubiaoManager.java"), StandardCharsets.UTF_8);
        assertTrue(madubiaoMgr.contains("isHostPlayer()"));
        String badge = Files.readString(Path.of("src/main/java/com/abovethememe/item/MadubiaoBadgeItem.java"), StandardCharsets.UTF_8);
        assertTrue(badge.contains("getMinBuildHeight() - 16"));
        String potato = Files.readString(Path.of("src/main/java/com/abovethememe/item/BitterPotatoItem.java"), StandardCharsets.UTF_8);
        assertTrue(potato.contains("getMinBuildHeight() - 16"));

        Path bypassRes = Path.of("src/main/resources/data/minecraft/tags/damage_type/bypasses_resistance.json");
        Path bypassInvuln = Path.of("src/main/resources/data/minecraft/tags/damage_type/bypasses_invulnerability.json");
        assertTrue(Files.exists(bypassRes));
        assertTrue(Files.exists(bypassInvuln));
        String resJson = Files.readString(bypassRes, StandardCharsets.UTF_8);
        String invJson = Files.readString(bypassInvuln, StandardCharsets.UTF_8);
        assertTrue(resJson.contains("abovethememe:bitter_melancholy") && resJson.contains("abovethememe:over_kindness"));
        assertTrue(invJson.contains("abovethememe:bitter_melancholy") && invJson.contains("abovethememe:over_kindness"));

        // 5. Worker A Pass 9 invariants: SyncBlockUiGraftPacket, AuthorWorldLawManager, RealityLogRewriter, WindowMixin, 7 require=0 mixins
        String uiPkt = Files.readString(Path.of("src/main/java/com/abovethememe/network/SyncBlockUiGraftPacket.java"), StandardCharsets.UTF_8);
        assertTrue(uiPkt.contains("if (msg.clearAll)"));
        String worldLaw = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/AuthorWorldLawManager.java"), StandardCharsets.UTF_8);
        assertTrue(worldLaw.contains("Mth.clamp(n, 0, 4096)"));
        assertTrue(worldLaw.contains("isHostileEntity"));
        String rewriter = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/RealityLogRewriter.java"), StandardCharsets.UTF_8);
        assertTrue(rewriter.contains("hp=FULL"));
        String winMixin = Files.readString(Path.of("src/main/java/com/abovethememe/mixin/client/WindowMixin.java"), StandardCharsets.UTF_8);
        assertTrue(winMixin.contains("enableTransparentWindow"));

        String[] reqZeroMixins = {
                "src/main/java/com/abovethememe/mixin/client/BlockRenderDispatcherMixin.java",
                "src/main/java/com/abovethememe/mixin/EntityMixin.java",
                "src/main/java/com/abovethememe/mixin/ServerPlayerMixin.java",
                "src/main/java/com/abovethememe/mixin/FoodDataMixin.java",
                "src/main/java/com/abovethememe/mixin/RedStoneWireBlockMixin.java",
                "src/main/java/com/abovethememe/mixin/SnowGolemMixin.java",
                "src/main/java/com/abovethememe/mixin/TntBlockMixin.java"
        };
        for (String mp : reqZeroMixins) {
            String mSrc = Files.readString(Path.of(mp), StandardCharsets.UTF_8);
            assertTrue(mSrc.contains("remap = false") && mSrc.contains("require = 0"),
                    "Missing require = 0 on remap = false injection in " + mp);
        }
    }

    @Test
    void testPass10BugFixesAndFeatureCompletions() throws Exception {
        // 1. AuthorBrushSyncPacket attempt == 5 + AuthorFeatureSyncPacket corrupt fallback sentinel
        String brushPktSrc = Files.readString(Path.of("src/main/java/com/abovethememe/network/AuthorBrushSyncPacket.java"), StandardCharsets.UTF_8);
        assertTrue(brushPktSrc.contains("attempt == 5"));

        FriendlyByteBuf corruptBuf = new FriendlyByteBuf(Unpooled.buffer());
        corruptBuf.writeByteArray(new byte[0]);
        com.abovethememe.network.AuthorFeatureSyncPacket corruptDecoded =
                com.abovethememe.network.AuthorFeatureSyncPacket.decode(corruptBuf);
        assertTrue(corruptDecoded.isCorruptFallback());
        assertEquals(-1, corruptDecoded.focusTab());
        assertEquals(Integer.MIN_VALUE, corruptDecoded.inspectedBlockY());

        // 2. AuthorCausalityEngine ACT_LIGHTNING_STRIKE & ACT_KILL_HEAL
        assertEquals("LIGHTNING_STRIKE", com.abovethememe.core.authorbrush.AuthorCausalityEngine.ACT_LIGHTNING_STRIKE);
        assertEquals("KILL_HEAL", com.abovethememe.core.authorbrush.AuthorCausalityEngine.ACT_KILL_HEAL);

        // 3. StoryScriptCompiler compound clause splitting (3 templates) & villager trade NL parsing
        var beatsGearAndApple = com.abovethememe.core.authorbrush.StoryScriptCompiler.compile(
                "\u7ED9\u6211\u5168\u5957\u4E0B\u754C\u5408\u91D1\u88C5\u5907\u548C64\u4E2A\u91D1\u82F9\u679C");
        assertTrue(beatsGearAndApple.stream().flatMap(b -> b.actions().stream())
                .filter(a -> a.kind() == com.abovethememe.core.authorbrush.StoryScriptCompiler.ActionKind.GIVE_ITEM)
                .count() >= 2, "Compound give armor + apples must yield multiple GIVE_ITEM actions");

        var beatsHutAndPortal = com.abovethememe.core.authorbrush.StoryScriptCompiler.compile(
                "\u5EFA\u4E2A\u9ED1\u66DC\u77F3\u5C0F\u5C4B\u5E76\u9020\u4E2A\u5730\u72F1\u95E8");
        assertTrue(beatsHutAndPortal.stream().flatMap(b -> b.actions().stream())
                .filter(a -> a.kind() == com.abovethememe.core.authorbrush.StoryScriptCompiler.ActionKind.BUILD_STRUCTURE)
                .count() >= 2, "Hut + portal template must emit 2 BUILD_STRUCTURE actions");

        var beatsFlattenAndDrain = com.abovethememe.core.authorbrush.StoryScriptCompiler.compile(
                "\u5937\u4E3A\u5E73\u5730\u5E76\u62BD\u5E72\u5468\u56F4\u7684\u6C34");
        var flattenActions = beatsFlattenAndDrain.stream().flatMap(b -> b.actions().stream()).toList();
        assertTrue(flattenActions.stream().filter(a -> a.kind() == com.abovethememe.core.authorbrush.StoryScriptCompiler.ActionKind.EXCAVATE_AREA)
                .count() >= 2, "Flatten + drain template must emit 2 EXCAVATE_AREA actions");

        var beatsTrade = com.abovethememe.core.authorbrush.StoryScriptCompiler.compile(
                "\u628A\u9762\u524D\u7684\u6751\u6C11\u4EA4\u6613\u6539\u4E3A1\u4E2A\u6CE5\u571F\u636264\u4E2A\u94BB\u77F3");
        assertTrue(beatsTrade.stream().flatMap(b -> b.actions().stream())
                .anyMatch(a -> a.kind() == com.abovethememe.core.authorbrush.StoryScriptCompiler.ActionKind.REWRITE_VILLAGER_TRADE));

        // 4. OobFrameConcept MADUBIAO_SIGIL else if(mCap.hasBadge()) + SeveredHudBarItem
        String oobFrameSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/OobFrameConcept.java"), StandardCharsets.UTF_8);
        assertTrue(oobFrameSrc.contains("else if (mCap.hasBadge())"));
        assertTrue(oobFrameSrc.contains("item instanceof SeveredHudBarItem"));

        // 5. ItemMechanicInspector.hasAnySeveredModification includes all 8 BlockItem severed tags
        String itemInspSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ItemMechanicInspector.java"), StandardCharsets.UTF_8);
        int hasAnyIdx = itemInspSrc.indexOf("public static boolean hasAnySeveredModification(");
        assertTrue(hasAnyIdx > 0);
        int hasAnyEnd = itemInspSrc.indexOf("public static ", hasAnyIdx + 30);
        String hasAnyBody = itemInspSrc.substring(hasAnyIdx, hasAnyEnd > hasAnyIdx ? hasAnyEnd : itemInspSrc.length());
        String[] blockSeverTagConsts = {
                "TAG_SEVERED_BLOCK_GRAVITY",
                "TAG_SEVERED_BLOCK_BOUNCE",
                "TAG_SEVERED_BLOCK_SLIPPERY",
                "TAG_SEVERED_BLOCK_STICKY",
                "TAG_SEVERED_BLOCK_OPACITY",
                "TAG_SEVERED_BLOCK_TRANSPARENCY",
                "TAG_SEVERED_BLOCK_EXPLOSIVE",
                "TAG_SEVERED_BLOCK_UI"
        };
        for (String constName : blockSeverTagConsts) {
            assertTrue(hasAnyBody.contains(constName),
                    "hasAnySeveredModification must check " + constName);
        }

        // 6. KindnessStageHandler, KindnessSwordEntity, RealityLogRewriter, AuthorWorldLawManager spreadRate & PlayerUniversalTraitHandler bio rules
        assertFalse(com.abovethememe.core.kindness.KindnessStageHandler.isAscensionInterruptible(null));
        String swordEntSrc = Files.readString(Path.of("src/main/java/com/abovethememe/entity/KindnessSwordEntity.java"), StandardCharsets.UTF_8);
        assertTrue(swordEntSrc.contains("ContainmentBoxItem"));
        assertTrue(swordEntSrc.contains("InteractionResult.PASS"));
        String rewriterSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/RealityLogRewriter.java"), StandardCharsets.UTF_8);
        assertTrue(rewriterSrc.contains("kind.revise("));
        String anomalySrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/AnomalyLog.java"), StandardCharsets.UTF_8);
        assertTrue(anomalySrc.contains("state.setFullyTransformed(false)"));

        for (String mgrPath : java.util.List.of(
                "src/main/java/com/abovethememe/core/kindness/KindnessManager.java",
                "src/main/java/com/abovethememe/core/madubiao/MadubiaoManager.java",
                "src/main/java/com/abovethememe/core/bitter/BitterPotatoManager.java")) {
            String mSrc = Files.readString(Path.of(mgrPath), StandardCharsets.UTF_8);
            assertTrue(mSrc.contains("AuthorWorldLawManager.getInfectionSpreadRate()"),
                    "Missing spreadRate scaling in " + mgrPath);
        }
        String uniSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/PlayerUniversalTraitHandler.java"), StandardCharsets.UTF_8);
        assertTrue(uniSrc.contains("BIO_RULE_TILE_FORTUNE"));
        assertTrue(uniSrc.contains("BIO_RULE_BONUS_DROPS"));
        assertTrue(uniSrc.contains("BIO_RULE_CONTAGION_IMMUNE"));

        // 7. zh_cn.json / en_us.json shared Pass 10 lang keys
        for (String lf : java.util.List.of(
                "src/main/resources/assets/abovethememe/lang/zh_cn.json",
                "src/main/resources/assets/abovethememe/lang/en_us.json")) {
            String raw = Files.readString(Path.of(lf), StandardCharsets.UTF_8);
            var obj = com.google.gson.JsonParser.parseString(raw).getAsJsonObject();
            assertTrue(obj.has("message.abovethememe.containment.unique_already_exists_named"));
            assertTrue(obj.has("message.abovethememe.kindness.ascension_interrupted"));
        }
    }

    @Test
    void testPass11AuditBugsAndGapsInvariants() throws Exception {
        // 1. AuthorEconomyManager TRAILING_COUNT_PATTERN preserves IDs containing 'x' while parsing trailing xN
        Field patField = com.abovethememe.core.authorbrush.AuthorEconomyManager.class.getDeclaredField("TRAILING_COUNT_PATTERN");
        patField.setAccessible(true);
        java.util.regex.Pattern pat = (java.util.regex.Pattern) patField.get(null);
        assertFalse(pat.matcher("minecraft:diamond_axe").matches());
        assertFalse(pat.matcher("minecraft:shulker_box").matches());
        assertFalse(pat.matcher("minecraft:experience_bottle").matches());
        assertFalse(pat.matcher("minecraft:axolotl_bucket").matches());
        assertFalse(pat.matcher("minecraft:waxed_copper_block").matches());
        java.util.regex.Matcher m = pat.matcher("minecraft:diamond_axe x4");
        assertTrue(m.matches());
        assertEquals("minecraft:diamond_axe", m.group(1).trim());
        assertEquals("4", m.group(2));

        // 2. WorldConceptHandler rule:mob_loot & WorldContagionRuleHandler poison/wither viral matching
        assertTrue(WorldConceptHandler.isWorldRulePaperKey(WorldConceptHandler.KEY_MOB_LOOT));
        String contagionText = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/WorldContagionRuleHandler.java"), StandardCharsets.UTF_8);
        int viralIdx = contagionText.indexOf("public static boolean isViralOrInfectionEffect(");
        assertTrue(viralIdx > 0);
        int viralEnd = contagionText.indexOf("private static boolean isParasiticMob(", viralIdx);
        String viralBody = contagionText.substring(viralIdx, viralEnd > viralIdx ? viralEnd : contagionText.length());
        assertTrue(viralBody.contains("MobEffects.POISON"));
        assertTrue(viralBody.contains("MobEffects.WITHER"));
        assertTrue(viralBody.contains("\"poison\""));
        assertTrue(viralBody.contains("\"wither\""));

        // 3. WorldCodexEngine blank slot '_' token + unloaded chunk [block] preservation
        assertTrue(com.abovethememe.core.authorbrush.WorldCodexEngine.isBlankRecipeSlotToken("_"));
        assertTrue(com.abovethememe.core.authorbrush.WorldCodexEngine.isBlankRecipeSlotToken("minecraft:air"));
        assertFalse(com.abovethememe.core.authorbrush.WorldCodexEngine.isBlankRecipeSlotToken("minecraft:diamond"));
        String codexSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/WorldCodexEngine.java"), StandardCharsets.UTF_8);
        assertTrue(codexSrc.contains("if (!sl.isLoaded(pos))"));

        // 4. AuthorManuscriptScreen LAW_PRESETS / resolveCausalityPreset matching TRIG_ENTITY_HEAL -> ACT_CANCEL_DENY
        String screenSrc = Files.readString(Path.of("src/main/java/com/abovethememe/client/gui/AuthorManuscriptScreen.java"), StandardCharsets.UTF_8);
        assertTrue(screenSrc.contains("resolveCausalityPreset"));
        assertTrue(screenSrc.contains("TRIG_ENTITY_HEAL"));
        assertTrue(screenSrc.contains("ACT_CANCEL_DENY"));

        // 5. KindnessManager.onKindnessSwordItemLeaveLevel excludes DISCARDED + onDestroyed on 4 items
        String kindnessSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/kindness/KindnessManager.java"), StandardCharsets.UTF_8);
        int leaveIdx = kindnessSrc.indexOf("onKindnessSwordItemLeaveLevel(");
        assertTrue(leaveIdx > 0);
        String leaveBody = kindnessSrc.substring(leaveIdx);
        assertTrue(leaveBody.contains("RemovalReason.KILLED"));
        assertFalse(leaveBody.contains("RemovalReason.DISCARDED"));
        for (String itemPath : java.util.List.of(
                "src/main/java/com/abovethememe/item/ContainmentBoxItem.java",
                "src/main/java/com/abovethememe/item/KindnessSwordItem.java",
                "src/main/java/com/abovethememe/item/MadubiaoBadgeItem.java",
                "src/main/java/com/abovethememe/item/BitterPotatoItem.java")) {
            String itemSrc = Files.readString(Path.of(itemPath), StandardCharsets.UTF_8);
            assertTrue(itemSrc.contains("public void onDestroyed("), "Missing onDestroyed override in " + itemPath);
        }
        String badgeSrc = Files.readString(Path.of("src/main/java/com/abovethememe/item/MadubiaoBadgeItem.java"), StandardCharsets.UTF_8);
        assertTrue(badgeSrc.contains("int warnPeriod = 20;"));

        // 6. ModMechanicSeverHandler, ConceptKnifeDispatcher, BlockUiGraftManager, PlayerUniversalTraitHandler, LevelMixin Pass 11 invariants
        String severSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ModMechanicSeverHandler.java"), StandardCharsets.UTF_8);
        int deathIdx = severSrc.indexOf("public static void onLivingDeath(");
        assertTrue(deathIdx > 0);
        int deathEnd = severSrc.indexOf("public static ", deathIdx + 30);
        String deathHead = severSrc.substring(deathIdx, deathEnd > deathIdx ? deathEnd : severSrc.length());
        assertTrue(deathHead.contains("FORCING_ANOMALY_KILL.get()"));
        assertTrue(deathHead.indexOf("FORCING_ANOMALY_KILL.get()") < deathHead.indexOf("hasRebirth"));

        String dispSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ConceptKnifeDispatcher.java"), StandardCharsets.UTF_8);
        int dropsIdx = dispSrc.indexOf("public static void onLivingDrops(");
        assertTrue(dropsIdx > 0);
        String dropsAnnot = dispSrc.substring(Math.max(0, dropsIdx - 120), dropsIdx);
        assertTrue(dropsAnnot.contains("receiveCanceled = true"));

        String uiGraftSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/BlockUiGraftManager.java"), StandardCharsets.UTF_8);
        assertTrue(uiGraftSrc.contains("TICKING_PORTABLE_BE"));
        assertTrue(uiGraftSrc.contains("recoverHostFromPortableBeIfNeeded"));
        assertTrue(uiGraftSrc.contains("openRemoteLinkedUi("));

        String uniSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/PlayerUniversalTraitHandler.java"), StandardCharsets.UTF_8);
        int fortuneIdx = uniSrc.indexOf("public static void onBlockBreakTileFortune(");
        assertTrue(fortuneIdx > 0);
        int fortuneEnd = uniSrc.indexOf("public static ", fortuneIdx + 30);
        String fortuneAnnot = uniSrc.substring(Math.max(0, fortuneIdx - 120), fortuneEnd > fortuneIdx ? fortuneEnd : uniSrc.length());
        assertTrue(fortuneAnnot.contains("EventPriority.LOWEST"));
        assertTrue(fortuneAnnot.contains("getBlockEntity("));

        String levelMixinSrc = Files.readString(Path.of("src/main/java/com/abovethememe/mixin/LevelMixin.java"), StandardCharsets.UTF_8);
        assertTrue(levelMixinSrc.contains("getTickingPortableBe()"));
    }

    @Test
    void testPass12FixesAndPolishInvariants() throws Exception {
        // 1. AuthorEconomyManager direct-first resolution before stripping trailing xN
        String econSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/AuthorEconomyManager.java"), StandardCharsets.UTF_8);
        int resolveIdx = econSrc.indexOf("public static ItemStack resolveStackFromText(");
        assertTrue(resolveIdx > 0);
        int directIdx = econSrc.indexOf("resolveDirectItem(t)", resolveIdx);
        int matcherIdx = econSrc.indexOf("TRAILING_COUNT_PATTERN.matcher(t)", resolveIdx);
        assertTrue(directIdx > resolveIdx && matcherIdx > directIdx,
                "resolveDirectItem(t) must run BEFORE trailing count stripping");

        // 2. AuthorCustomRecipe shaped layout sliding & 2x2 fallback
        String recipeSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/AuthorCustomRecipe.java"), StandardCharsets.UTF_8);
        assertTrue(recipeSrc.contains("matchesShapedLayout(inv, recipe.ingredients(), 3)"));
        assertTrue(recipeSrc.contains("recipe.ingredients().size() == 4 && matchesShapedLayout(inv, recipe.ingredients(), 2)"));

        // 3. BlockUiGraftManager TAG_PORTABLE_SESSION_UID + findPortableHostInPlayer
        assertEquals("abovethememe:portable_ui_sid",
                com.abovethememe.core.conceptknife.BlockUiGraftManager.TAG_PORTABLE_SESSION_UID);
        String uiSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/BlockUiGraftManager.java"), StandardCharsets.UTF_8);
        assertTrue(uiSrc.contains("findPortableHostInPlayer("));
        assertTrue(uiSrc.contains("sess.portableBe() != null"));
        assertTrue(uiSrc.contains("matchesSessionUid("));

        // 4. CreativeSealContainmentPacket round-trip & ModNetwork registration + bound KindnessSwordItem symmetric sealing + WorldData reset
        FriendlyByteBuf cBuf = new FriendlyByteBuf(Unpooled.buffer());
        com.abovethememe.network.CreativeSealContainmentPacket sealIn =
                new com.abovethememe.network.CreativeSealContainmentPacket(
                        com.abovethememe.network.CreativeSealContainmentPacket.AnomalyType.MADUBIAO);
        com.abovethememe.network.CreativeSealContainmentPacket.encode(sealIn, cBuf);
        com.abovethememe.network.CreativeSealContainmentPacket sealOut =
                com.abovethememe.network.CreativeSealContainmentPacket.decode(cBuf);
        Field typeField = com.abovethememe.network.CreativeSealContainmentPacket.class.getDeclaredField("anomalyType");
        typeField.setAccessible(true);
        assertEquals(com.abovethememe.network.CreativeSealContainmentPacket.AnomalyType.MADUBIAO, typeField.get(sealOut));

        String netSrc = Files.readString(Path.of("src/main/java/com/abovethememe/network/ModNetwork.java"), StandardCharsets.UTF_8);
        assertTrue(netSrc.contains("CreativeSealContainmentPacket.class"));
        String swordItemSrc = Files.readString(Path.of("src/main/java/com/abovethememe/item/KindnessSwordItem.java"), StandardCharsets.UTF_8);
        int stackIdx = swordItemSrc.indexOf("public boolean overrideStackedOnOther(");
        assertTrue(stackIdx > 0);
        String stackBody = swordItemSrc.substring(stackIdx);
        assertFalse(stackBody.contains("!KindnessManager.isBoundBySword(player)"));
        assertTrue(stackBody.contains("CreativeSealContainmentPacket"));
        assertTrue(stackBody.contains("KindnessManager.containSwordFromPlayer(sp)"));
        String potatoMgrSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/bitter/BitterPotatoManager.java"), StandardCharsets.UTF_8);
        assertTrue(potatoMgrSrc.contains("isTrulyContained("));
        assertTrue(potatoMgrSrc.contains("isSpreadOrContagionBlocked()"));
        String madubiaoMgrSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/madubiao/MadubiaoManager.java"), StandardCharsets.UTF_8);
        assertTrue(madubiaoMgrSrc.contains("isTrulyContained("));
        assertTrue(madubiaoMgrSrc.contains("isSpreadOrContagionBlocked()"));

        // 5. JsonTraitPaperItem TRAIT_INFECTION_AURA PvP guard & PlayerUniversalTraitHandler BONUS_DROPS container filter
        String paperSrc = Files.readString(Path.of("src/main/java/com/abovethememe/item/JsonTraitPaperItem.java"), StandardCharsets.UTF_8);
        int coopIdx = paperSrc.indexOf("public static boolean isBeneficialOrCooperativePaper(");
        assertTrue(coopIdx > 0);
        int coopEnd = paperSrc.indexOf("public static ", coopIdx + 30);
        String coopBody = paperSrc.substring(coopIdx, coopEnd > coopIdx ? coopEnd : paperSrc.length());
        assertFalse(coopBody.contains("TRAIT_INFECTION_AURA"));

        String uniSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/PlayerUniversalTraitHandler.java"), StandardCharsets.UTF_8);
        assertTrue(uniSrc.contains("isContainerOrPortableUiStack("));

        // 6. AuthorAnnotationManager soulbound sync, wall block, bucket & totalMatching; DEFER_RESPAWN_BRUSH_RESTORE
        String annSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/AuthorAnnotationManager.java"), StandardCharsets.UTF_8);
        assertTrue(annSrc.contains("TAG_KEEP_BRUSH_ON_RESPAWN"));
        // Soulbound storage preserves the stack. Death actions recheck its actual ability.
        assertTrue(annSrc.contains("TAG_SOULBOUND_VAULT"));
        assertTrue(annSrc.contains("keepsInventoryOnDeath(sp)"));
        assertTrue(annSrc.contains("placedBlock.asItem() == bi"));
        assertTrue(annSrc.contains("PENDING_INFINITE_ARROWS.remove("));
        com.abovethememe.core.authorbrush.AuthorBrushEvents.setDeferRespawnBrushRestore(true);
        assertTrue(com.abovethememe.core.authorbrush.AuthorBrushEvents.isDeferRespawnBrushRestore());
        com.abovethememe.core.authorbrush.AuthorBrushEvents.setDeferRespawnBrushRestore(false);
        assertFalse(com.abovethememe.core.authorbrush.AuthorBrushEvents.isDeferRespawnBrushRestore());

        // 7. Friendly Chinese bio passive titles & ConceptKnifeDispatcher peel-back mapping
        String bonusTitle = NativeMobMechanicEngine.describeBioPassiveTitle("bio:rule_bonus_drops");
        assertNotNull(bonusTitle);
        assertFalse(bonusTitle.isBlank());
        assertFalse(bonusTitle.contains("bio:rule_bonus_drops"));
        String dispSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ConceptKnifeDispatcher.java"), StandardCharsets.UTF_8);
        assertTrue(dispSrc.contains("AuthorAnnotationManager.TAG_SOULBOUND_VAULT"));
        assertTrue(dispSrc.contains("!canSeverDeath(player)"));
        assertTrue(dispSrc.contains("BladeRules.canCutOutward"));
        assertTrue(dispSrc.contains("contagion_pulse|"));
        assertTrue(dispSrc.contains("BIO_RULE_CONTAGION_PREFIX"));
        assertTrue(dispSrc.contains("BIO_RULE_BONUS_DROPS"));
        assertTrue(dispSrc.contains("BIO_ALWAYS_EAT"));
        assertTrue(dispSrc.contains("createConceptOrBioPaper("));
    }

    @Test
    void testPass13UnlimitedHpAndInPlaceReviveInvariants() throws Exception {
        // 1. RangedAttributeMixin registered in abovethememe.mixins.json with 1.0E30D uncapped MAX_HEALTH
        String mixinsJson = Files.readString(Path.of("src/main/resources/abovethememe.mixins.json"), StandardCharsets.UTF_8);
        assertTrue(mixinsJson.contains("\"RangedAttributeMixin\""));
        assertTrue(mixinsJson.contains("\"PlayerMixin\""));

        String rangedAttrMixin = Files.readString(Path.of("src/main/java/com/abovethememe/mixin/RangedAttributeMixin.java"), StandardCharsets.UTF_8);
        assertTrue(rangedAttrMixin.contains("@Mixin(RangedAttribute.class)"));
        assertTrue(rangedAttrMixin.contains("1.0E30D"));
        assertTrue(rangedAttrMixin.contains("Attributes.MAX_HEALTH"));
        assertTrue(rangedAttrMixin.contains("method = \"getMaxValue\""));
        assertTrue(rangedAttrMixin.contains("method = \"sanitizeValue\""));

        // 2. SeveredHealthBarItem uses permanent modifiers uncapped (1.0E30D), no TAG_EXPIRE_TICK writes, SpaceTimeSeverHandler preserves BONUS_HP_UUID
        String healthBarSrc = Files.readString(Path.of("src/main/java/com/abovethememe/item/SeveredHealthBarItem.java"), StandardCharsets.UTF_8);
        assertTrue(healthBarSrc.contains("UNLIMITED_HP_CAP = 1.0E30D"));
        assertTrue(healthBarSrc.contains("attr.addPermanentModifier("));
        assertFalse(healthBarSrc.contains("2000.0"));
        assertFalse(healthBarSrc.contains("addTransientModifier("));
        assertFalse(healthBarSrc.contains("putLong(TAG_EXPIRE_TICK"));

        String spaceTimeSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/SpaceTimeSeverHandler.java"), StandardCharsets.UTF_8);
        assertFalse(spaceTimeSrc.contains("removeModifier(SeveredHealthBarItem.BONUS_HP_UUID)"));
        assertTrue(spaceTimeSrc.contains("remove(SeveredHealthBarItem.TAG_EXPIRE_TICK)"));

        // 3. SeveredCapabilityEvents.onPlayerClone preserves SeveredHealthBarItem.BONUS_HP_UUID permanently
        String capEventsSrc = Files.readString(Path.of("src/main/java/com/abovethememe/capability/sever/SeveredCapabilityEvents.java"), StandardCharsets.UTF_8);
        assertTrue(capEventsSrc.contains("oldHp.getModifier(SeveredHealthBarItem.BONUS_HP_UUID)"));
        assertTrue(capEventsSrc.contains("newHp.addPermanentModifier("));

        // 4. InPlaceReviveHelper + PlayerMixin findRespawnPositionAndUseSpawnBlock inject + callers wired
        String reviveHelperSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/InPlaceReviveHelper.java"), StandardCharsets.UTF_8);
        assertTrue(reviveHelperSrc.contains("getPendingInPlacePos()"));
        assertTrue(reviveHelperSrc.contains("resolveDeathOrigin(ServerPlayer"));
        assertTrue(reviveHelperSrc.contains("respawnInPlace(ServerPlayer"));
        assertTrue(reviveHelperSrc.contains("markSkipLivingAnchorOnce"));

        String playerMixinSrc = Files.readString(Path.of("src/main/java/com/abovethememe/mixin/PlayerMixin.java"), StandardCharsets.UTF_8);
        assertTrue(playerMixinSrc.contains("method = \"findRespawnPositionAndUseSpawnBlock\""));
        assertTrue(playerMixinSrc.contains("InPlaceReviveHelper.getPendingInPlacePos()"));

        String dispSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ConceptKnifeDispatcher.java"), StandardCharsets.UTF_8);
        assertTrue(dispSrc.contains("InPlaceReviveHelper.resolveDeathOrigin(player)"));
        assertTrue(dispSrc.contains("InPlaceReviveHelper.respawnInPlace(player, origin, true)"));

        String logRewriterSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/RealityLogRewriter.java"), StandardCharsets.UTF_8);
        assertTrue(logRewriterSrc.contains("InPlaceReviveHelper.resolveDeathOrigin(deadPlayer)"));
        assertTrue(logRewriterSrc.contains("InPlaceReviveHelper.respawnInPlace(deadPlayer, origin, true)"));

        String deathLedgerSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/CalligraphyDeathLedger.java"), StandardCharsets.UTF_8);
        assertTrue(deathLedgerSrc.contains("InPlaceReviveHelper.respawnInPlace("));

        // 5. WorldCodexEngine & AuthorSpeciesRuleManager remove 100_000 HP cap
        String codexSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/WorldCodexEngine.java"), StandardCharsets.UTF_8);
        assertTrue(codexSrc.contains("Math.min(Float.MAX_VALUE, raw)"));
        assertTrue(codexSrc.contains("SceneBody.makeRoom(entity, newHp)"));
        assertFalse(codexSrc.contains("100_000.0"));

        String speciesMgrSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/AuthorSpeciesRuleManager.java"), StandardCharsets.UTF_8);
        assertTrue(speciesMgrSrc.contains("QuillPort.writeBase(inst, maxHp)"));
        assertTrue(speciesMgrSrc.contains("Float.isFinite(maxHp)"));
        assertFalse(speciesMgrSrc.contains("100_000"));

        // 6. Lang JSONs remain valid and contain updated permanent health bar copy (no stale 60s expiry claim)
        com.google.gson.JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/abovethememe/lang/zh_cn.json"), StandardCharsets.UTF_8));
        String enUs = Files.readString(Path.of("src/main/resources/assets/abovethememe/lang/en_us.json"), StandardCharsets.UTF_8);
        com.google.gson.JsonParser.parseString(enUs);
        assertFalse(enUs.contains("Temp Max HP"));
        assertFalse(enUs.contains("(60s)"));
    }

    @Test
    void testPass14RemoteDesktopGhostingFixInvariants() throws Exception {
        // 1. WindowTransparencyHelper: capture exclusion (WDA_EXCLUDEFROMCAPTURE), DWM disable, visitingRemote overload
        String winTrans = Files.readString(Path.of("src/main/java/com/abovethememe/client/desktop/WindowTransparencyHelper.java"), StandardCharsets.UTF_8);
        assertTrue(winTrans.contains("WDA_EXCLUDEFROMCAPTURE = 0x00000011"));
        assertTrue(winTrans.contains("SetWindowDisplayAffinity("));
        assertTrue(winTrans.contains("public static void setExcludeFromCapture(long glfwHandle, boolean exclude)"));
        assertTrue(winTrans.contains("public static void disableRuntimeDwmTransparency(long glfwHandle)"));
        assertTrue(winTrans.contains("public static void enterFullDesktopOverlay(boolean visitingRemote)"));
        assertTrue(winTrans.contains("if (visitingRemote) {"));
        assertTrue(winTrans.contains("disableRuntimeDwmTransparency(handle);"));
        assertTrue(winTrans.contains("setExcludeFromCapture(handle, false);"));

        // 2. DesktopWalkController: propagates visitingRemote, preserves session on redundant sync, clears exclusion on exit/logout
        String walkCtrl = Files.readString(Path.of("src/main/java/com/abovethememe/client/desktop/DesktopWalkController.java"), StandardCharsets.UTF_8);
        assertTrue(walkCtrl.contains("WindowTransparencyHelper.enterFullDesktopOverlay(visitingRemote);"));
        assertTrue(walkCtrl.contains("boolean sameSession = ClientSharedDesktopState.isVisitingRemote() == visitingRemote"));
        assertTrue(walkCtrl.contains("WindowTransparencyHelper.setExcludeFromCapture(handle, false);"));

        // 3. ClientSharedDesktopState: host capture exclusion sync, monotonic frameId rejection, destination-alpha-safe glaze, same-session guard
        String sharedDesktop = Files.readString(Path.of("src/main/java/com/abovethememe/client/desktop/ClientSharedDesktopState.java"), StandardCharsets.UTF_8);
        assertTrue(sharedDesktop.contains("public static void syncHostCaptureExclusion()"));
        assertTrue(sharedDesktop.contains("WindowTransparencyHelper.setExcludeFromCapture(glfwHandle, shouldExcludeHostOverlay);"));
        assertTrue(sharedDesktop.contains("private record PendingFrame(int frameId, NativeImage image)"));
        assertTrue(sharedDesktop.contains("(pkt.frameId() - lastCompletedFrameId) <= 0"));
        assertTrue(sharedDesktop.contains("(pending.frameId() - lastUploadedFrameId) <= 0"));
        assertTrue(sharedDesktop.contains("RenderSystem.blendFuncSeparate("));
        assertTrue(sharedDesktop.contains("GlStateManager.SourceFactor.ZERO"));
        assertTrue(sharedDesktop.contains("GlStateManager.DestFactor.ONE);"));
        assertTrue(sharedDesktop.contains("if (inDesktopSession && visitingRemote == isRemote && Objects.equals(currentHostUuid, hostUuid))"));

        // 4. DesktopTearPass: unconditional opaque alpha pass when visitingRemote == true
        String tearPass = Files.readString(Path.of("src/main/java/com/abovethememe/client/shader/DesktopTearPass.java"), StandardCharsets.UTF_8);
        assertTrue(tearPass.contains("public static void ensureOpaqueWindowAlpha(int width, int height, boolean force)"));
        assertTrue(tearPass.contains("ensureOpaqueWindowAlpha(width, height, true);"));
    }

    @Test
    void testPass15GameplayRestorationsAndPreservedFixesInvariants() throws Exception {
        // 1. Worker A: StoryDirectorScheduler radius 100 & BossBarSplitOverlay exact-first + 1200ms fallback
        String storySched = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/StoryDirectorScheduler.java"), StandardCharsets.UTF_8);
        assertTrue(storySched.contains(".findNearestMapStructure(level, set, actor.blockPosition(), 100, false)"));
        String bossSplit = Files.readString(Path.of("src/main/java/com/abovethememe/client/gui/BossBarSplitOverlay.java"), StandardCharsets.UTF_8);
        assertTrue(bossSplit.contains("matchesBarName(barNorm, e.clientDisplayNorm())"));
        assertTrue(bossSplit.contains("SplitEntry latestFallback = null"));
        assertTrue(bossSplit.contains("1200L"));

        // 2. Worker B: Madubiao 24000/3600/600 ticks, no 1.25 horse cap, Stage 2 sneak mount, NativeMobMechanicEngine restorations
        String serverCfg = Files.readString(Path.of("src/main/java/com/abovethememe/config/ServerConfig.java"), StandardCharsets.UTF_8);
        assertTrue(serverCfg.contains("defineInRange(\"madubiaoPlayerTransformTicks\", 24000, 40, 72000)"));
        assertTrue(serverCfg.contains("defineInRange(\"madubiaoMobTransformTicks\", 3600, 40, 72000)"));
        assertTrue(serverCfg.contains("defineInRange(\"madubiaoSproutIntervalTicks\", 600, 20, 3600)"));

        String maduMgr = Files.readString(Path.of("src/main/java/com/abovethememe/core/madubiao/MadubiaoManager.java"), StandardCharsets.UTF_8);
        assertTrue(maduMgr.contains("Math.max(0.28, rawSpeed)"));
        assertFalse(maduMgr.contains("1.25"));

        String mobEng = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/NativeMobMechanicEngine.java"), StandardCharsets.UTF_8);
        assertTrue(mobEng.contains("abovethememe:slime_split_cd"));
        assertTrue(mobEng.contains("MobEffects.HERO_OF_THE_VILLAGE"));
        assertTrue(mobEng.contains("buildDefaultConceptMerchantOffers()"));
        assertTrue(mobEng.contains("case \"vex_phase\", \"phase_ghost\" -> castVexPhaseEntity(sl, caster);"));
        assertTrue(mobEng.contains("case \"snow_volley\" -> castSnowVolley(sl, caster, eye, look);"));
        assertTrue(mobEng.contains("case \"ai_dominate\" -> castAiDominate(sl, caster, explicitTarget, eye, look);"));
        assertTrue(mobEng.contains("ExperienceOrb"));
        assertTrue(mobEng.contains("LargeFireball"));

        // 3. Worker C: Hardness reduction, block detection, block physics, world rules, contagion fallback, item powers & grafting, JsonTraitPaper
        String miningSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/EntityBlockMiningHandler.java"), StandardCharsets.UTF_8);
        assertTrue(miningSrc.contains("event.getAmount() * 0.25f"));
        assertTrue(miningSrc.contains("event.getAmount() * 0.65f"));
        assertTrue(miningSrc.contains("public static boolean playPortableNoteBlock(ServerLevel sl, ServerPlayer sp)"));
        assertTrue(miningSrc.contains("public static boolean usePortablePortal(ServerLevel sl, ServerPlayer sp)"));

        String blockMgr = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/BlockMechanicManager.java"), StandardCharsets.UTF_8);
        assertTrue(blockMgr.contains("LightningRodBlock"));
        assertTrue(blockMgr.contains("RespawnAnchorBlock"));
        assertTrue(blockMgr.contains("BeehiveBlock"));
        assertTrue(blockMgr.contains("JukeboxBlock"));
        assertTrue(blockMgr.contains("BushBlock"));
        assertTrue(blockMgr.contains("Math.min(2000,"));

        String blockPhys = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/BlockPhysicsTraitHandler.java"), StandardCharsets.UTF_8);
        assertTrue(blockPhys.contains("falling.setHurtsEntities(0.8f, 16)"));
        assertTrue(blockPhys.contains("0.2f"));
        assertTrue(blockPhys.contains("\"bio:explosive_body\""));
        assertTrue(blockPhys.contains("target.hurt(blastSrc, 6.0f);"));

        String worldConcept = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/WorldConceptHandler.java"), StandardCharsets.UTF_8);
        assertTrue(worldConcept.contains("private static void hurtDirectConceptDamage("));
        assertTrue(worldConcept.contains("var genDs = sl.damageSources().generic();"));
        assertTrue(worldConcept.contains("living.die(genDs);"));

        String contagionSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/WorldContagionRuleHandler.java"), StandardCharsets.UTF_8);
        assertTrue(contagionSrc.contains("return \"minecraft:silverfish\";"));
        assertTrue(contagionSrc.contains("\"minecraft:endermite\""));

        String itemInsp = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ItemMechanicInspector.java"), StandardCharsets.UTF_8);
        assertTrue(itemInsp.contains("Items.COMPASS"));
        assertTrue(itemInsp.contains("Items.RECOVERY_COMPASS"));
        assertTrue(itemInsp.contains("Items.CLOCK"));

        String graftingSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ConceptItemGrafting.java"), StandardCharsets.UTF_8);
        assertFalse(ConceptItemGrafting.canViewerSeeItemModifications(null));
        assertTrue(graftingSrc.contains("ConceptSight.canSee(viewer)"));
        assertFalse(graftingSrc.contains("ConceptKnifeDispatcher.hasConceptKnifeOrBrush(viewer)"));
        assertTrue(graftingSrc.contains("TAG_NO_PEARL_RECOIL"));
        assertTrue(graftingSrc.contains("new ItemStack(Items.GOLD_INGOT, 2)"));
        assertTrue(graftingSrc.contains("new ItemStack(Items.EXPERIENCE_BOTTLE, 3)"));

        String paperSrc = Files.readString(Path.of("src/main/java/com/abovethememe/item/JsonTraitPaperItem.java"), StandardCharsets.UTF_8);
        assertTrue(paperSrc.contains("ai_dominate|minecraft:zombie|"));
        assertTrue(paperSrc.contains("phase_ghost|minecraft:vex|"));
        assertTrue(paperSrc.contains("snow_volley|minecraft:snow_golem|"));

        // 4. Worker D: ConceptKnifeDispatcher routing/cleanup & EntityConceptRulesHandler reverse small-entity scale
        String dispSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ConceptKnifeDispatcher.java"), StandardCharsets.UTF_8);
        assertTrue(dispSrc.contains("removeBorrowedActiveSkill(\"ai_dominate|minecraft:zombie|"));
        assertTrue(dispSrc.contains("removeBorrowedActiveSkill(\"phase_ghost|minecraft:vex|"));
        assertTrue(dispSrc.contains("removeBorrowedActiveSkill(\"snow_volley|minecraft:snow_golem|"));

        String rulesSrc = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/EntityConceptRulesHandler.java"), StandardCharsets.UTF_8);
        assertTrue(rulesSrc.contains("return h <= 1.15f ? 1.55f : 0.48f;"));
    }
}
