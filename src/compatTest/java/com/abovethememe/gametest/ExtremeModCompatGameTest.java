package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.capability.bitter.IBitterMelancholyCapability;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.madubiao.IMadubiaoCapability;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.core.authorbrush.AuthorBlockAnnotationManager;
import com.abovethememe.core.authorbrush.AuthorCalligraphyManager;
import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.core.authorbrush.AuthorCausalityEngine;
import com.abovethememe.core.authorbrush.AuthorCustomRecipe;
import com.abovethememe.core.authorbrush.AuthorEconomyManager;
import com.abovethememe.core.authorbrush.AuthorEntityProfileManager;
import com.abovethememe.core.authorbrush.AuthorNbtAndAnomalyManager;
import com.abovethememe.core.authorbrush.AuthorRollbackManager;
import com.abovethememe.core.authorbrush.AuthorSpeciesRuleManager;
import com.abovethememe.core.authorbrush.WorldCodexEngine;
import com.abovethememe.core.bitter.BitterPotatoManager;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockPhysicsTraitHandler;
import com.abovethememe.core.conceptknife.BlockSliceProcessor;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer;
import com.abovethememe.core.conceptknife.EntityConceptRulesHandler;
import com.abovethememe.core.conceptknife.HudConceptHandler;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.abovethememe.core.conceptknife.ModEntityDeepInspector;
import com.abovethememe.core.conceptknife.ModMechanicInspector;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.conceptknife.OobFrameConcept;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.core.conceptknife.WorldConceptSavedData;
import com.abovethememe.core.kindness.KindnessDamageGuard;
import com.abovethememe.core.kindness.KindnessLootDispenser;
import com.abovethememe.core.kindness.KindnessManager;
import com.abovethememe.core.madubiao.MadubiaoManager;
import com.abovethememe.core.sin.SinScoreTracker;
import com.abovethememe.entity.slice.SlicedBlockEntity;
import com.abovethememe.item.BitterPotatoItem;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.item.MadubiaoBadgeItem;
import com.abovethememe.item.ManuscriptPageItem;
import com.abovethememe.item.SeveredHealthBarItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.registry.ModItems;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.abovethememe.world.AuthorRealityWorldData;
import com.abovethememe.world.BitterPotatoWorldData;
import com.abovethememe.world.MadubiaoWorldData;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ExtremeModCompatGameTest {

    private static ServerPlayer tester(GameTestHelper h) {
        ServerPlayer p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "MemeExtremeQA"));
        BlockPos abs = h.absolutePos(new BlockPos(2, 2, 2));
        p.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5);
        return p;
    }

    private static List<Mob> spawnHostileMobsFromNamespace(GameTestHelper h, String namespace, int count, boolean preferHighHp) {
        ServerLevel level = h.getLevel();
        List<Mob> candidates = new ArrayList<>();
        for (EntityType<?> type : ForgeRegistries.ENTITY_TYPES.getValues()) {
            ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(type);
            if (key == null || !key.getNamespace().equals(namespace)) {
                continue;
            }
            try {
                Entity created = type.create(level);
                if (created instanceof Mob mob && (mob instanceof Enemy || mob.getMaxHealth() >= 20.0f)) {
                    candidates.add(mob);
                } else if (created != null) {
                    created.discard();
                }
            } catch (Throwable ignored) {
                // Skip special projectile/abstract/effect entities
            }
        }
        h.assertTrue(!candidates.isEmpty(), "No viable Mob found for mod namespace: " + namespace);
        candidates.sort(preferHighHp
                ? Comparator.comparingDouble((Mob m) -> m.getMaxHealth()).reversed()
                : Comparator.comparingDouble((Mob m) -> m.getMaxHealth()));

        List<Mob> spawned = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Mob proto = candidates.get(Math.min(i, candidates.size() - 1));
            Entity fresh = proto.getType().create(level);
            if (fresh instanceof Mob mob) {
                BlockPos pos = h.absolutePos(new BlockPos(5 + i * 2, 2, 5));
                mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                mob.setPersistenceRequired();
                level.addFreshEntity(mob);
                spawned.add(mob);
            }
        }
        // Discard unused prototypes
        for (Mob m : candidates) {
            m.discard();
        }
        h.assertTrue(spawned.size() == count, "Failed to spawn requested mobs for " + namespace);
        return spawned;
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void sporeExtremeBossKindnessAndKnife(GameTestHelper h) {
        h.assertTrue(ModList.get().isLoaded("spore"), "Mod 'spore' must be loaded for extreme compat test");
        ServerPlayer player = tester(h);
        List<Mob> mobs = spawnHostileMobsFromNamespace(h, "spore", 2, true);
        Mob boss = mobs.get(0);
        Mob minion = mobs.get(1);

        double sin = SinScoreTracker.getSinScore(boss);
        h.assertTrue(sin >= 50.0, "Spore mob sin score too low: " + sin);

        // 1. Kindness Sword: 0 damage + infect + loot toss
        float hpBefore = boss.getHealth();
        ItemStack kindness = new ItemStack(ModItems.KINDNESS_SWORD.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, kindness);
        kindness.getItem().onLeftClickEntity(kindness, player, boss);

        h.assertTrue(boss.getHealth() >= hpBefore, "Kindness sword dealt damage to Spore mob!");
        h.assertTrue(KindnessCapabilityProvider.get(boss).map(IKindnessCapability::isInfected).orElse(false),
                "Spore mob was not infected by Kindness Sword");
        // Verify MEME-001 Kindness Meme trait appears in dissection GUI and can be cleanly severed without GoalSelector CME
        var bossTraits = ModMechanicInspector.collectModTraitEntries(boss, null);
        h.assertTrue(!bossTraits.isEmpty() && NativeMobMechanicEngine.BIO_KINDNESS_MEME.equals(bossTraits.get(0).keyId()),
                "MEME-001 Kindness Meme trait missing or not listed first for infected boss");
        // Deferred goal injection safety: iterating availableGoals while infectEntity is called must not throw CME
        int cmeInfectCalls = 0;
        for (var ignored : boss.goalSelector.getAvailableGoals()) {
            if (cmeInfectCalls++ < 2) {
                KindnessManager.infectEntity(boss, player);
            }
        }
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(boss));
        ISeveredCapability bSeverCap = SeveredCapabilityProvider.get(boss).orElseThrow();
        h.assertTrue(ModMechanicInspector.severBioPassive(h.getLevel(), boss, bSeverCap, NativeMobMechanicEngine.BIO_KINDNESS_MEME, player),
                "Failed to sever MEME-001 Kindness Meme trait from infected boss");
        h.assertTrue(!KindnessCapabilityProvider.get(boss).map(IKindnessCapability::isInfected).orElse(true),
                "Severing MEME-001 trait failed to cure Kindness infection");
        KindnessLootDispenser.tossResourcesToPlayer(h.getLevel(), boss, player);

        // 2. Concept Knife: bisect HP + peel JSON + time freeze
        float minionMaxBefore = minion.getMaxHealth();
        ConceptKnifeDispatcher.cutEntityHealthBar(player, minion, ConceptKnifeDispatcher.BorrowedForm.SHEARS_PRECISE, 0.5f, true, true);
        h.assertTrue(minion.getMaxHealth() <= minionMaxBefore * 0.51f, "Spore minion MaxHealth not bisected");
        boolean hasSeveredJson = SeveredCapabilityProvider.get(minion)
                .map(c -> c.getSeveredJsonMask() != 0).orElse(false);
        h.assertTrue(hasSeveredJson, "Spore minion JSON trait was not severed");

        AboveTheMemeMod.LOGGER.info("COMPAT_SPORE_PASS boss={} sin={} minionMaxBefore={} after={}",
                ForgeRegistries.ENTITY_TYPES.getKey(boss.getType()), sin, minionMaxBefore, minion.getMaxHealth());
        boss.discard();
        minion.discard();
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void sculkHordeSwarmChain(GameTestHelper h) {
        h.assertTrue(ModList.get().isLoaded("sculkhorde"), "Mod 'sculkhorde' must be loaded");
        ServerPlayer player = tester(h);
        List<Mob> mobs = spawnHostileMobsFromNamespace(h, "sculkhorde", 2, true);
        Mob first = mobs.get(0);
        Mob second = mobs.get(1);

        // Infect first, then simulate first touching/evangelizing second
        KindnessDamageGuard.applyKindnessTouch(first, player);
        h.assertTrue(KindnessCapabilityProvider.get(first).map(IKindnessCapability::isInfected).orElse(false),
                "Sculk mob 1 not infected");

        float secondHp = second.getHealth();
        KindnessDamageGuard.applyKindnessTouch(second, first);
        h.assertTrue(second.getHealth() >= secondHp, "Kindness chain hurt Sculk mob 2");
        h.assertTrue(KindnessCapabilityProvider.get(second).map(IKindnessCapability::isInfected).orElse(false),
                "Sculk mob 2 not chain-infected");

        // Concept Knife sever on Sculk mob
        float firstMax = first.getMaxHealth();
        ConceptKnifeDispatcher.cutEntityHealthBar(player, first, ConceptKnifeDispatcher.BorrowedForm.LONG_REACH, 0.5f, true, true);
        h.assertTrue(first.getMaxHealth() <= firstMax * 0.51f, "Sculk mob MaxHealth not bisected");

        AboveTheMemeMod.LOGGER.info("COMPAT_SCULKHORDE_PASS first={} second={}",
                ForgeRegistries.ENTITY_TYPES.getKey(first.getType()),
                ForgeRegistries.ENTITY_TYPES.getKey(second.getType()));
        first.discard();
        second.discard();
        h.succeed();
    }

    @GameTest(template = "arena", batch = "iceandfire_isolated", timeoutTicks = 220)
    public static void iceAndFireFireDragonMultipart(GameTestHelper h) {
        h.assertTrue(ModList.get().isLoaded("iceandfire"), "Mod 'iceandfire' must be loaded");
        EntityType<?> dragonType = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.fromNamespaceAndPath("iceandfire", "fire_dragon"));
        h.assertTrue(dragonType != null, "iceandfire:fire_dragon entity type missing");

        ServerPlayer player = tester(h);
        ServerLevel level = h.getLevel();
        BlockPos p1 = h.absolutePos(new BlockPos(5, 2, 5));
        Mob dragonA = (Mob) dragonType.create(level);
        h.assertTrue(dragonA != null, "Failed to create fire_dragon A");
        growAdultDragon(dragonA, 100);
        dragonA.moveTo(p1.getX() + 0.5, p1.getY(), p1.getZ() + 0.5);
        level.addFreshEntity(dragonA);

        Mob dragonB = (Mob) dragonType.create(level);
        h.assertTrue(dragonB != null, "Failed to create fire_dragon B");
        growAdultDragon(dragonB, 100);
        dragonB.moveTo(p1.getX() + 6.5, p1.getY(), p1.getZ() + 0.5);
        level.addFreshEntity(dragonB);

        h.runAfterDelay(5, () -> {
            // Test A: Hit PartEntity child (if present) with Kindness Sword -> unwraps to parent dragon
            Entity hitTarget = dragonA;
            PartEntity<?>[] parts = dragonA.getParts();
            if (parts != null && parts.length > 0) {
                hitTarget = parts[0];
            }
            float dragonAHp = dragonA.getHealth();
            ItemStack kindness = new ItemStack(ModItems.KINDNESS_SWORD.get());
            kindness.getItem().onLeftClickEntity(kindness, player, hitTarget);
            h.assertTrue(dragonA.getHealth() >= dragonAHp, "Kindness Sword hurt Fire Dragon!");
            h.assertTrue(KindnessCapabilityProvider.get(dragonA).map(IKindnessCapability::isInfected).orElse(false),
                    "Fire Dragon not infected via PartEntity unwrap");

            // The infected dragon may transmit kindness and heal the burn victim.
            // Finish the infection scenario before testing damage on a different dragon.
            dragonA.discard();

            // Test B: Concept Knife bisects Fire Dragon & strips immunities.json -> Fire Dragon actually burns!
            float dragonBMax = dragonB.getMaxHealth();
            // A normal left click can execute this dragon outright. Ask for the
            // half-bar cut explicitly so the second phase has a living target.
            ConceptKnifeDispatcher.cutEntityHealthBar(player, dragonB, ConceptKnifeDispatcher.BorrowedForm.SHEARS_PRECISE, 0.5f, true, true);
            h.assertTrue(dragonB.isAlive() && dragonB.getMaxHealth() <= dragonBMax * 0.51f,
                    "Fire Dragon half cut before=" + dragonBMax + " after=" + dragonB.getMaxHealth() + " alive=" + dragonB.isAlive());
            h.assertTrue(SeveredCapabilityProvider.get(dragonB)
                    .map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES)).orElse(false),
                    "Fire Dragon immunities.json not severed");
            h.assertTrue(dragonB.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0)),
                    "Fire Dragon still resisted Poison after immunities.json was severed!");

            // Paste dropped immunities paper onto player
            ItemStack paper = JsonTraitPaperItem.createTraitPaper(ISeveredCapability.TRAIT_IMMUNITIES, "Fire Dragon", null);
            player.setItemInHand(InteractionHand.MAIN_HAND, paper);
            paper.use(level, player, InteractionHand.MAIN_HAND);
            h.assertTrue(player.fireImmune(), "Player did not gain fireImmune from borrowed JSON trait paper!");

            // Poison, moving into water, and later healing would all make a single
            // end-of-window health sample ambiguous. Observe the actual burn.
            dragonB.removeEffect(MobEffects.POISON);
            h.assertTrue(!dragonB.fireImmune(), "Dragon retained fire immunity after cutting");
            float hpBeforeFire = dragonB.getHealth();
            float[] lowest = {hpBeforeFire};
            dragonB.setSecondsOnFire(5);
            for (int tick = 1; tick <= 25; tick++) {
                h.runAfterDelay(tick, () -> {
                    var source = dragonB.getLastDamageSource();
                    if (source != null && source.is(net.minecraft.world.damagesource.DamageTypes.ON_FIRE))
                        lowest[0] = Math.min(lowest[0], dragonB.getHealth());
                });
            }
            h.runAfterDelay(26, () -> {
                h.assertTrue(lowest[0] < hpBeforeFire,
                        "No burn damage after cutting fire immunity, before=" + hpBeforeFire + " low=" + lowest[0]
                                + " wet=" + dragonB.isInWaterRainOrBubble() + " fire=" + dragonB.getRemainingFireTicks());

                // Test C: Ice & Fire dragon skeleton corpse ("龙骨": isModelDead=true, deathStage<max, custom EntityDragonPart)
                Mob corpseDragon = (Mob) dragonType.create(level);
                h.assertTrue(corpseDragon != null, "Failed to create fire_dragon C (corpse)");
                growAdultDragon(corpseDragon, 100);
                corpseDragon.moveTo(p1.getX() + 12.5, p1.getY(), p1.getZ() + 0.5);
                level.addFreshEntity(corpseDragon);
                try {
                    corpseDragon.getClass().getMethod("setModelDead", boolean.class).invoke(corpseDragon, true);
                    corpseDragon.getClass().getMethod("setDeathStage", int.class).invoke(corpseDragon, 10);
                    corpseDragon.getClass().getMethod("updateParts").invoke(corpseDragon);
                } catch (Throwable t) {
                    h.fail("Failed to configure Ice&Fire dragon corpse state: " + t.getMessage());
                }
                corpseDragon.setHealth(0.0f);
                h.assertTrue(com.abovethememe.util.EntityUtils.isModelDeadCorpse(corpseDragon),
                        "EntityUtils.isModelDeadCorpse must detect Ice&Fire dead dragon skeleton");
                h.assertTrue(corpseDragon.isAlive(), "Ice&Fire modelDead dragon corpse must stay isAlive()==true");

                Entity corpseInteractTarget = corpseDragon;
                for (Entity nearby : level.getEntities(corpseDragon, corpseDragon.getBoundingBox().inflate(8.0), e -> e != corpseDragon)) {
                    if (com.abovethememe.util.EntityUtils.unwrapLiving(nearby) == corpseDragon) {
                        corpseInteractTarget = nearby;
                        break;
                    }
                }

                // 1) EntityInteractSpecific pastes hardness, physics, water-liquefaction & sunburn traits onto corpse/part
                ItemStack hardPaper = JsonTraitPaperItem.createBlockTraitPaper(
                        ISeveredCapability.TRAIT_BLOCK_HARDNESS, "", "石头", "minecraft:stone", 1.5f, 0);
                ItemStack waterPaper = JsonTraitPaperItem.createBlockTraitPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, "fluid_flow_water", "水");
                ItemStack sunPaper = JsonTraitPaperItem.createBioPassivePaper(
                        NativeMobMechanicEngine.BIO_UNDEAD_SUNBURN, "僵尸");
                for (ItemStack paperItem : new ItemStack[]{hardPaper, waterPaper, sunPaper}) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, paperItem.copy());
                    var specEvt = new net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific(
                            player, InteractionHand.MAIN_HAND, corpseInteractTarget, new net.minecraft.world.phys.Vec3(0.0, 0.5, 0.0));
                    MinecraftForge.EVENT_BUS.post(specEvt);
                    h.assertTrue(specEvt.isCanceled(),
                            "EntityInteractSpecific must accept trait paper on Ice&Fire dragon corpse/part! paper=" + paperItem.getHoverName().getString());
                }
                var corpseCap = SeveredCapabilityProvider.get(corpseDragon).orElseThrow();
                h.assertTrue(corpseCap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS),
                        "Dragon corpse must receive TRAIT_BLOCK_HARDNESS");
                h.assertTrue(corpseCap.hasBorrowedBlockSpecial("fluid_flow_water"),
                        "Dragon corpse must receive fluid_flow_water liquefaction");
                h.assertTrue(corpseCap.getBorrowedBioPassives().contains(NativeMobMechanicEngine.BIO_UNDEAD_SUNBURN),
                        "Dragon corpse must receive BIO_UNDEAD_SUNBURN");

                // 2) Severing TRAIT_PHYSICS on dragon corpse genuinely counteracts -0.2/tick drop and lifts it!
                player.moveTo(corpseDragon.getX() - 2.0, corpseDragon.getY(), corpseDragon.getZ());
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                ConceptKnifeDispatcher.handleTraitSeverRequest(player, new com.abovethememe.network.SeverTraitRequestPacket(
                        corpseDragon.getId(), com.abovethememe.network.SeverTraitRequestPacket.ACTION_CORE_JSON,
                        ISeveredCapability.TRAIT_PHYSICS, "", 0.0f));
                h.assertTrue(corpseCap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS),
                        "TRAIT_PHYSICS must be severed on Ice&Fire dragon corpse");
                double corpseYBefore = corpseDragon.getY();
                for (int t = 0; t < 6; t++) {
                    corpseDragon.tick();
                }
                h.assertTrue(corpseDragon.getY() > corpseYBefore + 0.05,
                        "Physics-severed dragon corpse must float upward instead of being dragged down! before="
                                + corpseYBefore + " after=" + corpseDragon.getY());

                // 3) Mining dragon corpse with diamond pickaxe advances progress and drops MinedEntityBlockItem
                player.getInventory().clearContent();
                ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
                player.setItemInHand(InteractionHand.MAIN_HAND, pick);
                var atkEvt = new net.minecraftforge.event.entity.player.AttackEntityEvent(player, corpseInteractTarget);
                MinecraftForge.EVENT_BUS.post(atkEvt);
                h.assertTrue(atkEvt.isCanceled() && corpseCap.getEntityMineProgress() > 0.0f,
                        "Left-clicking dragon corpse/part with pickaxe must advance mining progress!");
                boolean corpseMined = false;
                for (int step = 0; step < 30 && corpseDragon.isAlive() && !corpseDragon.isRemoved(); step++) {
                    if (com.abovethememe.core.conceptknife.EntityBlockMiningHandler.advanceMining(
                            level, player, corpseDragon, pick, 2.0f)) {
                        corpseMined = true;
                        break;
                    }
                }
                h.assertTrue(corpseMined && corpseDragon.isRemoved(),
                        "Mining dragon corpse to 100% must remove the corpse");
                var droppedCorpseItems = level.getEntitiesOfClass(ItemEntity.class,
                        corpseDragon.getBoundingBox().inflate(4.0),
                        ie -> ie.getItem().getItem() instanceof com.abovethememe.item.MinedEntityBlockItem);
                h.assertTrue(!droppedCorpseItems.isEmpty(), "Mining dragon corpse must drop MinedEntityBlockItem!");
                ItemStack droppedCorpseStack = droppedCorpseItems.get(0).getItem().copy();
                var corpseBet = net.minecraft.world.item.BlockItem.getBlockEntityData(droppedCorpseStack);
                var corpseApp = corpseBet != null ? corpseBet.getCompound("appearanceNbt") : new net.minecraft.nbt.CompoundTag();
                h.assertTrue(corpseApp.getBoolean("ModelDead")
                                && corpseApp.getInt("DeathStage") == 10
                                && corpseApp.getInt("AgeTicks") >= 2400000,
                        "Mined dragon corpse appearanceNbt must preserve ModelDead/DeathStage/AgeTicks, got=" + corpseApp);

                BlockPos corpseBlockPos = h.absolutePos(new BlockPos(2, 2, 4));
                var corpseBlockState = com.abovethememe.registry.ModBlocks.MINED_ENTITY_BLOCK.get().defaultBlockState();
                level.setBlock(corpseBlockPos, corpseBlockState, 3);
                corpseBlockState.getBlock().setPlacedBy(level, corpseBlockPos, corpseBlockState, player, droppedCorpseStack);
                var meBe = (com.abovethememe.block.MinedEntityBlockEntity) level.getBlockEntity(corpseBlockPos);
                h.assertTrue(meBe != null && com.abovethememe.block.MinedEntityBlock.tryReleaseEntity(level, corpseBlockPos, meBe, player),
                        "Releasing mined dragon corpse block must succeed");
                var releasedDragons = level.getEntitiesOfClass(Mob.class,
                        new AABB(corpseBlockPos).inflate(4.0),
                        m -> m.getType() == dragonType && m != dragonA && m != dragonB);
                h.assertTrue(!releasedDragons.isEmpty(), "Released dragon corpse entity missing!");
                Mob releasedDragon = releasedDragons.get(0);
                try {
                    int relStage = (int) releasedDragon.getClass().getMethod("getDeathStage").invoke(releasedDragon);
                    int relDays = (int) releasedDragon.getClass().getMethod("getAgeInDays").invoke(releasedDragon);
                    h.assertTrue(com.abovethememe.util.EntityUtils.isModelDeadCorpse(releasedDragon)
                                    && relStage == 10 && relDays >= 100,
                            "Released dragon corpse must preserve skeletal state! dead="
                                    + com.abovethememe.util.EntityUtils.isModelDeadCorpse(releasedDragon)
                                    + " stage=" + relStage + " days=" + relDays);
                } catch (Throwable t) {
                    h.fail("Failed to inspect released dragon corpse state: " + t.getMessage());
                }
                releasedDragons.forEach(Entity::discard);
                level.setBlock(corpseBlockPos, Blocks.AIR.defaultBlockState(), 3);
                droppedCorpseItems.forEach(Entity::discard);
                player.getInventory().clearContent();

                AboveTheMemeMod.LOGGER.info("COMPAT_ICEANDFIRE_PASS partsCount={} dragonBMaxBefore={} after={} burnBefore={} burnAfter={}",
                        parts == null ? 0 : parts.length, dragonBMax, dragonB.getMaxHealth(), hpBeforeFire, dragonB.getHealth());
                dragonB.discard();
                if (!corpseDragon.isRemoved()) {
                    corpseDragon.discard();
                }
                h.succeed();
            });
        });
    }

    private static void growAdultDragon(Mob dragon, int days) {
        try {
            dragon.getClass().getMethod("setAgeInDays", int.class).invoke(dragon, days);
        } catch (Throwable ignored) {
        }
        try {
            dragon.getClass().getMethod("updateParts").invoke(dragon);
        } catch (Throwable ignored) {
        }
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void alexsMobsVoidWormAndSrpBoss(GameTestHelper h) {
        h.assertTrue(ModList.get().isLoaded("alexsmobs"), "Mod 'alexsmobs' must be loaded");
        h.assertTrue(ModList.get().isLoaded("srpsystem"), "Mod 'srpsystem' must be loaded");
        ServerPlayer player = tester(h);

        EntityType<?> wormType = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.fromNamespaceAndPath("alexsmobs", "void_worm"));
        h.assertTrue(wormType != null, "alexsmobs:void_worm entity type missing");
        Mob worm = (Mob) wormType.create(h.getLevel());
        h.assertTrue(worm != null, "Failed to create alexsmobs:void_worm");
        BlockPos p1 = h.absolutePos(new BlockPos(5, 3, 5));
        worm.moveTo(p1.getX() + 0.5, p1.getY(), p1.getZ() + 0.5);
        h.getLevel().addFreshEntity(worm);

        Mob mosco = spawnHostileMobsFromNamespace(h, "alexsmobs", 1, true).get(0);

        // Bind Sword of Kindness directly to Void Worm (tests no-hand / boss binding)
        KindnessManager.bindSwordToEntity(worm, null);
        h.assertTrue(KindnessCapabilityProvider.get(worm).map(IKindnessCapability::isSwordHost).orElse(false),
                "Void Worm failed sword binding");
        h.assertTrue(worm.getTarget() == null, "Bound Void Worm still kept hostile target");

        // Concept Knife bisect + drop check on highest-HP Alex's Mobs hostile entity
        float maxBefore = mosco.getMaxHealth();
        ConceptKnifeDispatcher.bisectAndSeverLiving(player, mosco, ConceptKnifeDispatcher.BorrowedForm.BARE_HAND);
        h.assertTrue(mosco.getMaxHealth() <= maxBefore * 0.51f, "Alex's Mobs boss MaxHealth not bisected");

        List<ItemEntity> drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, mosco.getBoundingBox().inflate(5.0));
        boolean droppedHealthBarOrJson = drops.stream().anyMatch(e ->
                e.getItem().getItem() instanceof SeveredHealthBarItem || e.getItem().getItem() instanceof JsonTraitPaperItem);
        h.assertTrue(droppedHealthBarOrJson, "Expected SeveredHealthBar or JsonTraitPaper drop from Alex's Mobs boss");

        AboveTheMemeMod.LOGGER.info("COMPAT_ALEXS_SRP_PASS worm={} other={} maxBefore={} after={}",
                ForgeRegistries.ENTITY_TYPES.getKey(worm.getType()),
                ForgeRegistries.ENTITY_TYPES.getKey(mosco.getType()),
                maxBefore, mosco.getMaxHealth());
        worm.discard();
        mosco.discard();
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void mutationAndPhayriosisCrossMod(GameTestHelper h) {
        h.assertTrue(ModList.get().isLoaded("mutationcraft"), "Mod 'mutationcraft' must be loaded");
        h.assertTrue(ModList.get().isLoaded("phayriosisreborn"), "Mod 'phayriosisreborn' must be loaded");

        ServerPlayer player = tester(h);
        Mob mutMob = spawnHostileMobsFromNamespace(h, "mutationcraft", 1, true).get(0);
        Mob phaMob = spawnHostileMobsFromNamespace(h, "phayriosisreborn", 1, true).get(0);

        // Infect mutationcraft mob, then evangelize phayriosisreborn mob
        KindnessDamageGuard.applyKindnessTouch(mutMob, player);
        KindnessDamageGuard.applyKindnessTouch(phaMob, mutMob);

        h.assertTrue(KindnessCapabilityProvider.get(mutMob).map(IKindnessCapability::isInfected).orElse(false),
                "MutationCraft mob not infected");
        h.assertTrue(KindnessCapabilityProvider.get(phaMob).map(IKindnessCapability::isInfected).orElse(false),
                "Phayriosis mob not cross-infected");

        // Concept Knife bisect + JSON peel on both
        float phaMax = phaMob.getMaxHealth();
        ConceptKnifeDispatcher.bisectAndSeverLiving(player, phaMob, ConceptKnifeDispatcher.BorrowedForm.PAPER_WIDE);
        h.assertTrue(phaMob.getMaxHealth() <= phaMax * 0.51f, "Phayriosis mob MaxHealth not bisected");

        // Multi-stage parasite/fungal appearance preservation (selective ForgeData + Spore Mound age + Phayriosis Texture)
        phaMob.getPersistentData().putInt("phay_custom_stage", 3);
        phaMob.getPersistentData().putBoolean("abovethememe:test_leak", true);
        var phaApp = JsonTraitPaperItem.extractSafeAppearanceNbt(phaMob);
        h.assertTrue(phaApp.getCompound("ForgeData").getInt("phay_custom_stage") == 3
                        && !phaApp.getCompound("ForgeData").contains("abovethememe:test_leak"),
                "extractSafeAppearanceNbt must preserve non-mod ForgeData vars and exclude abovethememe:* keys, got=" + phaApp);
        ItemStack phaBlock = com.abovethememe.item.MinedEntityBlockItem.createFromEntity(phaMob, "minecraft:stone");
        var phaBet = net.minecraft.world.item.BlockItem.getBlockEntityData(phaBlock);
        h.assertTrue(phaBet != null && phaBet.getCompound("appearanceNbt").getCompound("ForgeData").getInt("phay_custom_stage") == 3,
                "MinedEntityBlockItem must carry selective ForgeData stage vars into appearanceNbt");
        EntityType<?> moundType = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.tryBuild("spore", "mound"));
        if (moundType != null) {
            Entity moundEnt = moundType.create(h.getLevel());
            if (moundEnt instanceof LivingEntity moundLiv) {
                var moundNbt = new net.minecraft.nbt.CompoundTag();
                moundLiv.saveWithoutId(moundNbt);
                moundNbt.putInt("age", 4);
                moundLiv.load(moundNbt);
                var moundApp = JsonTraitPaperItem.extractSafeAppearanceNbt(moundLiv);
                h.assertTrue(moundApp.getInt("age") == 4,
                        "extractSafeAppearanceNbt must preserve Spore Mound age=4 stage, got=" + moundApp);
                moundLiv.discard();
            }
        }

        AboveTheMemeMod.LOGGER.info("COMPAT_CROSS_PARASITE_PASS mut={} pha={}",
                ForgeRegistries.ENTITY_TYPES.getKey(mutMob.getType()),
                ForgeRegistries.ENTITY_TYPES.getKey(phaMob.getType()));
        mutMob.discard();
        phaMob.discard();
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void syntheticCheatBossTorture(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);

        // A normal strike executes bosses. A targeted half-bar cut still peels immunities.
        AbusiveCheatBoss ordinary = new AbusiveCheatBoss(level);
        ordinary.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 2, 5))));
        h.assertTrue(level.addFreshEntity(ordinary), "Failed to spawn the ordinary strike control");
        ConceptKnifeDispatcher.bisectAndSeverLiving(player, ordinary, ConceptKnifeDispatcher.BorrowedForm.DEFAULT);
        h.assertTrue(!ordinary.isAlive(), "The normal strike must still execute a damage-capped boss");
        ordinary.discard();

        AbusiveCheatBoss cheatBoss = new AbusiveCheatBoss(level);
        BlockPos p = h.absolutePos(new BlockPos(5, 2, 5));
        cheatBoss.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
        level.addFreshEntity(cheatBoss);

        // 1. Kindness Sword vs CheatBoss that clears all effects every tick
        KindnessDamageGuard.applyKindnessTouch(cheatBoss, player);
        h.assertTrue(cheatBoss.getHealth() == 1000.0f, "Kindness Sword hurt CheatBoss!");

        // Even if CheatBoss directly tries setHealth(-999) against a protected target within 2 ticks
        Zombie victim = new Zombie(EntityType.ZOMBIE, level);
        victim.moveTo(p.getX() + 2.5, p.getY(), p.getZ() + 0.5);
        level.addFreshEntity(victim);
        KindnessDamageGuard.applyKindnessTouch(victim, player);
        float victimHp = victim.getHealth();
        victim.setHealth(1.0f);
        h.assertTrue(victim.getHealth() >= victimHp, "LivingEntityMixin failed 2-tick setHealth guard!");
        victim.discard();

        h.runAfterDelay(20, () -> {
            h.assertTrue(KindnessCapabilityProvider.get(cheatBoss).map(IKindnessCapability::isInfected).orElse(false),
                    "CheatBoss cleared Kindness infection via removeAllEffects()!");

            // 2. Concept Knife bisects CheatBoss despite 0.5f damage cap
            ConceptKnifeDispatcher.cutEntityHealthBar(player, cheatBoss, ConceptKnifeDispatcher.BorrowedForm.SHEARS_PRECISE, 0.5f, true, true);
            h.assertTrue(cheatBoss.getMaxHealth() <= 500.5f, "CheatBoss MaxHealth bypassed bisect: " + cheatBoss.getMaxHealth());
            h.assertTrue(cheatBoss.getHealth() <= 500.5f, "CheatBoss Health bypassed bisect: " + cheatBoss.getHealth());

            // 3. Severed immunities allows poison even though canBeAffected() returns false
            h.assertTrue(cheatBoss.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0)),
                    "CheatBoss still resisted MobEffect after immunities.json severed!");

            // 4. Time Freeze via ServerLevelMixin completely halts CheatBoss tick() (+50 HP/tick regen!)
            float frozenStartHp = cheatBoss.getHealth();
            SeveredCapabilityProvider.get(cheatBoss).ifPresent(cap -> {
                cap.setTimeFreezeTicks(25);
                cap.addDelayedBurstDamage(frozenStartHp + 100.0f);
            });

            h.runAfterDelay(15, () -> {
                h.assertTrue(cheatBoss.getHealth() <= frozenStartHp + 0.01f,
                        "CheatBoss regenerated HP while time-frozen! start=" + frozenStartHp + " now=" + cheatBoss.getHealth());
                h.runAfterDelay(15, () -> {
                    h.assertTrue(!cheatBoss.isAlive(), "Time freeze burst damage failed to finish CheatBoss on unfreeze!");
                    AboveTheMemeMod.LOGGER.info("COMPAT_CHEAT_BOSS_PASS frozenHp={} burstKilled=true", frozenStartHp);
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void legendaryMonstersBossTorture(GameTestHelper h) {
        h.assertTrue(ModList.get().isLoaded("legendary_monsters"), "Mod 'legendary_monsters' must be loaded");
        ServerPlayer player = tester(h);
        List<Mob> mobs = spawnHostileMobsFromNamespace(h, "legendary_monsters", 2, true);
        Mob boss = mobs.get(0);
        Mob other = mobs.get(1);

        KindnessManager.bindSwordToEntity(boss, null);
        h.assertTrue(KindnessCapabilityProvider.get(boss).map(IKindnessCapability::isSwordHost).orElse(false),
                "Legendary Monsters boss failed sword binding");

        float maxBefore = other.getMaxHealth();
        ConceptKnifeDispatcher.cutEntityHealthBar(player, other, ConceptKnifeDispatcher.BorrowedForm.BARE_HAND, 0.5f, true, true);
        h.assertTrue(other.getMaxHealth() <= maxBefore * 0.51f, "Legendary Monster MaxHealth not bisected");

        AboveTheMemeMod.LOGGER.info("COMPAT_LEGENDARY_PASS boss={} other={} maxBefore={} after={}",
                ForgeRegistries.ENTITY_TYPES.getKey(boss.getType()),
                ForgeRegistries.ENTITY_TYPES.getKey(other.getType()),
                maxBefore, other.getMaxHealth());
        boss.discard();
        other.discard();
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void physicalBlockAndEntitySliceTorture(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);

        // 1. Physical slice Bedrock + Chest containing Diamond
        BlockPos bedrockPos = h.absolutePos(new BlockPos(4, 2, 4));
        BlockPos chestPos = h.absolutePos(new BlockPos(5, 2, 4));
        level.setBlock(bedrockPos, Blocks.BEDROCK.defaultBlockState(), 3);
        level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 3);
        if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
            chest.setItem(0, new ItemStack(Items.DIAMOND, 3));
        }

        boolean slicedBedrock = BlockSliceProcessor.sliceSingleBlock(level, bedrockPos, new net.minecraft.world.phys.Vec3(0.5, 0.86, 0.0), false);
        boolean slicedChest = BlockSliceProcessor.sliceSingleBlock(level, chestPos, new net.minecraft.world.phys.Vec3(0.0, 1.0, 0.0), true);
        h.assertTrue(slicedBedrock && level.getBlockState(bedrockPos).isAir(), "Concept Knife failed to physically slice Bedrock!");
        h.assertTrue(slicedChest && level.getBlockState(chestPos).isAir(), "Concept Knife failed to slice Chest!");

        List<SlicedBlockEntity> sliceEntities = level.getEntitiesOfClass(SlicedBlockEntity.class, new AABB(bedrockPos).inflate(4.0));
        h.assertTrue(sliceEntities.size() >= 4, "Expected upper+lower SlicedBlockEntity halves, found " + sliceEntities.size());
        List<ItemEntity> spilled = level.getEntitiesOfClass(ItemEntity.class, new AABB(chestPos).inflate(3.0),
                e -> e.getItem().is(Items.DIAMOND) && e.getItem().getCount() == 3);
        h.assertTrue(!spilled.isEmpty(), "Chest contents did not spill safely when sliced!");
        sliceEntities.forEach(Entity::discard);
        spilled.forEach(Entity::discard);

        // 2. Physical living split cap=1 & second-cut concept evaporation
        Zombie z = new Zombie(EntityType.ZOMBIE, level);
        BlockPos zPos = h.absolutePos(new BlockPos(6, 2, 6));
        z.moveTo(zPos.getX() + 0.5, zPos.getY(), zPos.getZ() + 0.5);
        level.addFreshEntity(z);
        ConceptKnifeDispatcher.bisectAndSeverLiving(player, z, ConceptKnifeDispatcher.BorrowedForm.DEFAULT);

        List<Zombie> halves = level.getEntitiesOfClass(Zombie.class, new AABB(zPos).inflate(4.0),
                m -> SeveredCapabilityProvider.get(m).map(c -> c.getSplitDepth() == 1).orElse(false));
        h.assertTrue(halves.size() == 2, "Expected 2 split halves (depth=1), found " + halves.size());

        // Second cut on a split half must evaporate cleanly without spawning more halves
        Zombie halfOne = halves.get(0);
        ConceptKnifeDispatcher.bisectAndSeverLiving(player, halfOne, ConceptKnifeDispatcher.BorrowedForm.DEFAULT);
        h.assertTrue(!halfOne.isAlive(), "Second cut on depth=1 half did not evaporate it!");

        AboveTheMemeMod.LOGGER.info("COMPAT_P2_SLICE_PASS slicedBlockHalves={} splitLivingHalves={}", sliceEntities.size(), halves.size());
        halves.forEach(Entity::discard);
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void universalModMechanicsAndParasiteSeverTest(GameTestHelper h) {
        h.assertTrue(ModList.get().isLoaded("spore"), "Mod 'spore' must be loaded");
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);

        Mob sporeMob = spawnHostileMobsFromNamespace(h, "spore", 1, true).get(0);
        ISeveredCapability sporeCap = SeveredCapabilityProvider.get(sporeMob).orElseThrow();
        List<OpenTraitSeverScreenPacket.TraitEntry> entries = ModMechanicInspector.collectModTraitEntries(sporeMob, sporeCap);
        h.assertTrue(!entries.isEmpty(), "Expected universal mod mechanic entries on Spore mob");

        boolean hasModLaw = entries.stream().anyMatch(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_MOD_MECHANIC);
        h.assertTrue(hasModLaw, "Expected KIND_MOD_MECHANIC entries on Spore mob");

        // Sever a custom modded AI goal if present
        OpenTraitSeverScreenPacket.TraitEntry goalEntry = entries.stream()
                .filter(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_MOD_AI_GOAL)
                .findFirst().orElse(null);
        if (goalEntry != null) {
            boolean severedGoal = ModMechanicInspector.severModAiGoal(level, sporeMob, sporeCap, goalEntry.keyId(), player);
            h.assertTrue(severedGoal, "Failed to sever modded AI goal: " + goalEntry.keyId());
            boolean stillPresent = sporeMob.goalSelector.getAvailableGoals().stream()
                    .anyMatch(wg -> wg.getGoal().getClass().getName().equals(goalEntry.keyId()));
            h.assertTrue(!stillPresent, "Modded AI Goal remained in goalSelector after sever: " + goalEntry.keyId());
        }

        // Sever TRAIT_INFECTION_AURA & bind PERMANENTLY to player -> should survive ticks & infect enemies
        String infectId = ModMechanicInspector.findModInfectionEffect(sporeMob);
        h.assertTrue(!infectId.isEmpty(), "Failed to discover infection MobEffect for Spore mob");
        ModMechanicInspector.severModMechanic(level, sporeMob, sporeCap, ISeveredCapability.TRAIT_INFECTION_AURA, infectId, player);
        h.assertTrue(sporeCap.hasSeveredTrait(ISeveredCapability.TRAIT_INFECTION_AURA), "Spore infection aura not marked severed");

        ItemStack infPaper = JsonTraitPaperItem.createModMechanicPaper(
                ISeveredCapability.TRAIT_INFECTION_AURA, infectId, sporeMob.getDisplayName().getString());
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, infPaper);
        ISeveredCapability pCap = SeveredCapabilityProvider.get(player).orElseThrow();
        for (int i = 0; i < 40; i++) {
            pCap.tickBorrowedTraits();
        }
        h.assertTrue(pCap.hasBorrowedTrait(ISeveredCapability.TRAIT_INFECTION_AURA),
                "Permanent TRAIT_INFECTION_AURA expired during tickBorrowedTraits");

        // Sever TRAIT_DAMAGE_CAP on CheatBoss -> check LivingHurtEvent clamp bypass!
        AbusiveCheatBoss boss = new AbusiveCheatBoss(level);
        BlockPos bp = h.absolutePos(new BlockPos(5, 2, 5));
        boss.moveTo(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5);
        level.addFreshEntity(boss);
        ISeveredCapability bCap = SeveredCapabilityProvider.get(boss).orElseThrow();
        ModMechanicInspector.severModMechanic(level, boss, bCap, ISeveredCapability.TRAIT_DAMAGE_CAP, "damage_cap", player);
        h.assertTrue(bCap.hasSeveredTrait(ISeveredCapability.TRAIT_DAMAGE_CAP), "Failed to sever TRAIT_DAMAGE_CAP");

        sporeMob.discard();
        boss.discard();
        pCap.removeBorrowedTrait(ISeveredCapability.TRAIT_INFECTION_AURA);
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void blockAndItemUniversalGraftTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);

        // 1. Bedrock block mechanic sever: hardness + collision -> breakable + empty collision shape
        BlockPos bedrockPos = h.absolutePos(new BlockPos(4, 2, 3));
        BlockMechanicManager.clearBlockMask(level, bedrockPos);
        level.setBlock(bedrockPos, Blocks.BEDROCK.defaultBlockState(), 3);
        BlockMechanicManager.severBlockTrait(level, bedrockPos, BlockMechanicManager.BLOCK_HARDNESS, "hardness", player);
        BlockMechanicManager.severBlockTrait(level, bedrockPos, BlockMechanicManager.BLOCK_COLLISION, "collision", player);

        float speedAfter = level.getBlockState(bedrockPos).getDestroySpeed(level, bedrockPos);
        boolean collEmpty = level.getBlockState(bedrockPos).getCollisionShape(level, bedrockPos).isEmpty();
        h.assertTrue(speedAfter > 0.0f, "Severed Bedrock still had negative destroySpeed: " + speedAfter);
        h.assertTrue(collEmpty, "Severed Bedrock still had non-empty collision shape");
        BlockMechanicManager.clearBlockMask(level, bedrockPos);
        level.setBlock(bedrockPos, Blocks.AIR.defaultBlockState(), 3);

        // 2. Dissect Sharpness V & Attack attribute from Diamond Sword and graft onto a Stick
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(Enchantments.SHARPNESS, 5);
        ItemStack enchPaper = ItemMechanicInspector.severItemTrait(sword, OpenTraitSeverScreenPacket.KIND_ITEM_ENCHANT, 5, "minecraft:sharpness");
        h.assertTrue(!enchPaper.isEmpty(), "Failed to extract Sharpness V paper from sword");
        h.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SHARPNESS, sword) == 0, "Sharpness not stripped from sword");

        ItemStack stick = new ItemStack(Items.STICK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick, enchPaper), "Failed to graft Sharpness paper onto stick");
        h.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SHARPNESS, stick) == 5,
                "Stick did not receive Sharpness 5");

        ItemStack capPaper = JsonTraitPaperItem.createModMechanicPaper(
                ISeveredCapability.TRAIT_DAMAGE_CAP, "damage_cap", "TestBoss");
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick, capPaper), "Failed to graft TRAIT_DAMAGE_CAP onto stick");
        h.assertTrue(ConceptItemGrafting.hasGraftedTrait(stick, ISeveredCapability.TRAIT_DAMAGE_CAP),
                "Stick did not report TRAIT_DAMAGE_CAP");

        // 3. Ungraft back off stick cleanly
        ItemStack peeledBack = ItemMechanicInspector.severItemTrait(stick, OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "ungraft:0");
        h.assertTrue(!peeledBack.isEmpty(), "Failed to ungraft trait back off stick");
        h.assertTrue(!ConceptItemGrafting.hasGraftedTrait(stick, ISeveredCapability.TRAIT_DAMAGE_CAP),
                "Stick still retained TRAIT_DAMAGE_CAP after ungraft");

        // 4. Sever Tooltip Frame & Dynamic Background concept from Concept Knife and graft onto a plain Stick!
        ItemStack knife = new ItemStack(ModItems.CONCEPT_KNIFE.get());
        ItemStack framePaper = ItemMechanicInspector.severItemTrait(knife, OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0,
                com.abovethememe.core.conceptknife.OobFrameConcept.FrameStyle.RIFT_META.key());
        h.assertTrue(!framePaper.isEmpty(), "Failed to sever frame concept paper from Concept Knife");
        h.assertTrue(com.abovethememe.core.conceptknife.OobFrameConcept.resolveFrameStyle(knife)
                == com.abovethememe.core.conceptknife.OobFrameConcept.FrameStyle.SHATTERED_CONCEPT,
                "Concept Knife did not become SHATTERED_CONCEPT after frame severing");
        ItemStack plainStick = new ItemStack(Items.STICK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(plainStick, framePaper), "Failed to graft frame paper onto plain stick");
        h.assertTrue(com.abovethememe.core.conceptknife.OobFrameConcept.resolveFrameStyle(plainStick)
                == com.abovethememe.core.conceptknife.OobFrameConcept.FrameStyle.RIFT_META,
                "Plain stick did not acquire RIFT_META frame style after grafting");

        // 5. Real Block Hardness Mining -> Drop Entity-Shaped MinedEntityBlockItem (Zombie & Player)
        BlockPos stonePos = h.absolutePos(new BlockPos(4, 2, 5));
        BlockMechanicManager.clearBlockMask(level, stonePos);
        level.setBlock(stonePos, Blocks.STONE.defaultBlockState(), 3);
        BlockMechanicManager.severBlockTrait(level, stonePos, BlockMechanicManager.BLOCK_HARDNESS, "hardness", player);
        ItemStack stonePaper = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st.getItem() instanceof JsonTraitPaperItem && st.hasTag()
                    && "minecraft:stone".equals(st.getTag().getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID))) {
                stonePaper = st;
                break;
            }
        }
        h.assertTrue(!stonePaper.isEmpty() && stonePaper.getTag().getFloat(JsonTraitPaperItem.TAG_BLOCK_HARDNESS) == 1.5f,
                "Severed Stone hardness paper missing block_source_id/hardness");

        Zombie mineZombie = new Zombie(EntityType.ZOMBIE, level);
        mineZombie.moveTo(stonePos.getX() + 1.5, stonePos.getY(), stonePos.getZ() + 0.5);
        level.addFreshEntity(mineZombie);
        ISeveredCapability zCap = SeveredCapabilityProvider.get(mineZombie).orElseThrow();
        zCap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS, ISeveredCapability.PERMANENT_DURATION);
        zCap.setBorrowedBlockId("minecraft:stone");
        zCap.setBorrowedBlockHardness(1.5f);

        ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
        boolean mined = false;
        for (int i = 0; i < 10 && !mined; i++) {
            mined = com.abovethememe.core.conceptknife.EntityBlockMiningHandler.advanceMining(level, player, mineZombie, pick, 1.0f);
        }
        h.assertTrue(mined && !mineZombie.isAlive(), "Failed to mine Zombie with stone hardness into MinedEntityBlock");
        List<ItemEntity> blockDrops = level.getEntitiesOfClass(ItemEntity.class, new AABB(stonePos).inflate(4.0),
                e -> e.getItem().getItem() instanceof com.abovethememe.item.MinedEntityBlockItem);
        h.assertTrue(!blockDrops.isEmpty()
                        && "minecraft:zombie".equals(net.minecraft.world.item.BlockItem.getBlockEntityData(blockDrops.get(0).getItem()).getString("entityType")),
                "Mined Zombie did not drop a Zombie-shaped MinedEntityBlockItem");
        blockDrops.forEach(Entity::discard);

        // Bare-hand mining of a grass-hardness Zombie drops Zombie-shaped MinedEntityBlockItem!
        Zombie bareHandZombie = new Zombie(EntityType.ZOMBIE, level);
        bareHandZombie.moveTo(stonePos.getX() + 2.0, stonePos.getY(), stonePos.getZ() + 0.5);
        level.addFreshEntity(bareHandZombie);
        ISeveredCapability bhzCap = SeveredCapabilityProvider.get(bareHandZombie).orElseThrow();
        bhzCap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS, ISeveredCapability.PERMANENT_DURATION);
        bhzCap.setBorrowedBlockId("minecraft:grass_block");
        bhzCap.setBorrowedBlockHardness(0.6f);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        h.assertTrue(com.abovethememe.core.conceptknife.EntityBlockMiningHandler.canMineEntityWith(player, ItemStack.EMPTY),
                "Bare hand should be able to mine hardness-bearing entity");
        for (int i = 0; i < 8 && bareHandZombie.isAlive(); i++) {
            MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.AttackEntityEvent(player, bareHandZombie));
        }
        h.assertTrue(!bareHandZombie.isAlive(), "Bare-hand mining failed to turn Zombie into 3D model block");
        List<ItemEntity> bhDrops = level.getEntitiesOfClass(ItemEntity.class, new AABB(stonePos).inflate(5.0),
                e -> e.getItem().getItem() instanceof com.abovethememe.item.MinedEntityBlockItem);
        h.assertTrue(!bhDrops.isEmpty()
                        && "minecraft:zombie".equals(net.minecraft.world.item.BlockItem.getBlockEntityData(bhDrops.get(0).getItem()).getString("entityType")),
                "Bare-hand mined Zombie did not drop Zombie MinedEntityBlockItem");
        bhDrops.forEach(Entity::discard);

        // Self-mining player with bare hand (Sneak + Look down) drops player-shaped block, and mobs attacking hardness player also mine them!
        ISeveredCapability plCap = SeveredCapabilityProvider.get(player).orElseThrow();
        plCap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS, ISeveredCapability.PERMANENT_DURATION);
        plCap.setBorrowedBlockId("minecraft:grass_block");
        plCap.setBorrowedBlockHardness(0.6f);
        player.setShiftKeyDown(true);
        player.setXRot(65.0f);
        for (int i = 0; i < 8; i++) {
            com.abovethememe.core.conceptknife.EntityBlockMiningHandler.handleMinePulse(player, player.getId(), true);
        }
        List<ItemEntity> playerBlockDrops = level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3.0),
                e -> e.getItem().getItem() instanceof com.abovethememe.item.MinedEntityBlockItem);
        h.assertTrue(!playerBlockDrops.isEmpty()
                        && "minecraft:player".equals(net.minecraft.world.item.BlockItem.getBlockEntityData(playerBlockDrops.get(0).getItem()).getString("entityType")),
                "Bare-hand self-mined player did not drop a Player-shaped MinedEntityBlockItem");
        playerBlockDrops.forEach(Entity::discard);
        com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.releasePlayer(
                level.getServer(), player.getUUID(), level, player.getX(), player.getY(), player.getZ(), true, null);

        // Zombie attacking hardness-bearing player advances mine progress & drops Player-shaped model block
        plCap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS, ISeveredCapability.PERMANENT_DURATION);
        plCap.setBorrowedBlockId("minecraft:grass_block");
        plCap.setBorrowedBlockHardness(0.6f);
        plCap.setEntityMineProgress(0.85f);
        Zombie mobMiner = new Zombie(EntityType.ZOMBIE, level);
        mobMiner.moveTo(player.getX(), player.getY(), player.getZ());
        level.addFreshEntity(mobMiner);
        player.getPersistentData().remove("abovethememe:mob_mine_cd");
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingHurtEvent(
                player, level.damageSources().mobAttack(mobMiner), 4.0f));
        List<ItemEntity> mobMinedPlayerDrops = level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3.0),
                e -> e.getItem().getItem() instanceof com.abovethememe.item.MinedEntityBlockItem);
        h.assertTrue(!mobMinedPlayerDrops.isEmpty(), "Mob attacking hardness-bearing player did not drop Player MinedEntityBlockItem");
        mobMinedPlayerDrops.forEach(Entity::discard);
        com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.releasePlayer(
                level.getServer(), player.getUUID(), level, player.getX(), player.getY(), player.getZ(), true, null);
        mobMiner.discard();
        player.setShiftKeyDown(false);
        player.setXRot(0.0f);
        plCap.removeBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS);

        // 6. Plant growth ("plant_growth") Bone Meal fruit drop + Edible Block ("edible_block") bite + Moving Redstone signal 15
        BlockPos wheatPos = h.absolutePos(new BlockPos(5, 2, 5));
        level.setBlock(wheatPos, Blocks.WHEAT.defaultBlockState(), 3);
        h.assertTrue("plant_growth".equals(BlockMechanicManager.detectBlockSpecialKind(level, wheatPos, level.getBlockState(wheatPos))),
                "Wheat not detected as plant_growth");
        plCap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL, ISeveredCapability.PERMANENT_DURATION);
        plCap.setBorrowedBlockSpecialKind("plant_growth");
        plCap.setBorrowedBlockId("minecraft:wheat");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE_MEAL, 2));
        player.setShiftKeyDown(true);
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND));
        List<ItemEntity> wheatDrops = level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3.0),
                e -> e.getItem().is(Items.WHEAT));
        h.assertTrue(!wheatDrops.isEmpty(), "Bone Meal on plant_growth player did not grow Wheat drops");
        wheatDrops.forEach(Entity::discard);

        BlockPos cakePos = h.absolutePos(new BlockPos(5, 2, 6));
        level.setBlock(cakePos, Blocks.CAKE.defaultBlockState(), 3);
        h.assertTrue("edible_block".equals(BlockMechanicManager.detectBlockSpecialKind(level, cakePos, level.getBlockState(cakePos))),
                "Cake not detected as edible_block");
        Zombie edibleZombie = new Zombie(EntityType.ZOMBIE, level);
        edibleZombie.moveTo(cakePos.getX() + 0.5, cakePos.getY(), cakePos.getZ() + 0.5);
        level.addFreshEntity(edibleZombie);
        ISeveredCapability ezCap = SeveredCapabilityProvider.get(edibleZombie).orElseThrow();
        ezCap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL, ISeveredCapability.PERMANENT_DURATION);
        ezCap.setBorrowedBlockSpecialKind("edible_block");
        player.getFoodData().setFoodLevel(6);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, edibleZombie));
        h.assertTrue(player.getFoodData().getFoodLevel() > 6, "Biting edible_block entity did not restore hunger");
        edibleZombie.discard();

        BlockMechanicManager.setDynamicRedstonePos(level, stonePos, true);
        h.assertTrue(level.getBlockState(stonePos).getSignal(level, stonePos, net.minecraft.core.Direction.UP) == 15,
                "Dynamic Redstone position failed to emit signal 15");
        BlockMechanicManager.setDynamicRedstonePos(level, stonePos, false);

        player.setShiftKeyDown(false);
        plCap.removeBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL);
        plCap.setBorrowedBlockSpecialKind("");
        BlockMechanicManager.clearBlockMask(level, stonePos);
        BlockMechanicManager.clearBlockMask(level, wheatPos);
        BlockMechanicManager.clearBlockMask(level, cakePos);
        level.setBlock(stonePos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(wheatPos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(cakePos, Blocks.AIR.defaultBlockState(), 3);

        AboveTheMemeMod.LOGGER.info("COMPAT_BLOCK_ITEM_GRAFT_PASS bedrockSpeed={} stickSharpness=5", speedAfter);
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void nativeMobSkillAndBioPassiveTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);

        // 1. Detection across Warden, Spider, EnderMan, Skeleton, Spore
        Warden warden = new Warden(EntityType.WARDEN, level);
        Spider spider = new Spider(EntityType.SPIDER, level);
        EnderMan enderman = new EnderMan(EntityType.ENDERMAN, level);
        Skeleton skeleton = new Skeleton(EntityType.SKELETON, level);
        h.assertTrue(NativeMobMechanicEngine.detectNativeActiveSkill(warden).startsWith("warden_sonic|"),
                "Warden active skill not detected");
        h.assertTrue(NativeMobMechanicEngine.detectBioPassives(spider).contains(NativeMobMechanicEngine.BIO_WALL_CLIMB),
                "Spider wall climb passive not detected");
        h.assertTrue(NativeMobMechanicEngine.detectBioPassives(enderman).contains(NativeMobMechanicEngine.BIO_ARROW_DODGE),
                "EnderMan arrow dodge passive not detected");
        h.assertTrue(NativeMobMechanicEngine.detectNativeActiveSkill(skeleton).startsWith("ranged|"),
                "Skeleton RangedAttackMob skill not detected");

        // 1b. Vanilla Warden must NOT show hallucinated Titan / Parasite / Colony mod traits
        List<OpenTraitSeverScreenPacket.TraitEntry> wardenEntries = ModMechanicInspector.collectModTraitEntries(warden, null);
        h.assertTrue(wardenEntries.stream().anyMatch(e -> e.keyId().startsWith("warden_sonic|")),
                "Warden active skill missing from collectModTraitEntries");
        h.assertTrue(wardenEntries.stream().noneMatch(e ->
                        e.traitBit() == ISeveredCapability.TRAIT_INFECTION_AURA
                                || e.traitBit() == ISeveredCapability.TRAIT_REBIRTH_SUMMON
                                || e.traitBit() == ISeveredCapability.TRAIT_REGEN_COLONY
                                || NativeMobMechanicEngine.BIO_TITAN_UNSTOPPABLE.equals(e.keyId())),
                "Vanilla Warden incorrectly exhibited Titan/Parasite/Colony mod traits!");

        // 2. Native on-hit proxy (Wither Skeleton -> Wither effect)
        Zombie victim = new Zombie(EntityType.ZOMBIE, level);
        BlockPos zp = h.absolutePos(new BlockPos(5, 2, 5));
        victim.moveTo(zp.getX() + 0.5, zp.getY(), zp.getZ() + 0.5);
        level.addFreshEntity(victim);
        boolean didHit = NativeMobMechanicEngine.executeNativeOnHit(level, player, victim, "minecraft:wither_skeleton");
        h.assertTrue(didHit && victim.hasEffect(MobEffects.WITHER),
                "Wither Skeleton native on-hit proxy failed to inflict Wither!");
        victim.discard();

        // 3. Cast active skills: Evoker Fangs + Ranged Skeleton Proxy
        ISeveredCapability pCap = SeveredCapabilityProvider.get(player).orElseThrow();
        pCap.addBorrowedActiveSkill("evoker_fangs|minecraft:evoker|唤魔尖牙阵");
        pCap.addBorrowedActiveSkill("ranged|minecraft:skeleton|骷髅弓箭");
        pCap.setActiveSkillIndex(0);
        player.getPersistentData().remove("abovethememe:native_skill_cd");
        NativeMobMechanicEngine.castActiveSkill(player, false);
        List<EvokerFangs> fangs = level.getEntitiesOfClass(EvokerFangs.class, player.getBoundingBox().inflate(20.0));
        h.assertTrue(!fangs.isEmpty(), "Failed to cast stolen Evoker Fangs skill");
        fangs.forEach(Entity::discard);

        NativeMobMechanicEngine.castActiveSkill(player, true); // cycle -> skeleton ranged
        player.getPersistentData().remove("abovethememe:native_skill_cd");
        NativeMobMechanicEngine.castActiveSkill(player, false);
        List<AbstractArrow> arrows = level.getEntitiesOfClass(AbstractArrow.class, player.getBoundingBox().inflate(12.0),
                a -> player.equals(a.getOwner()));
        h.assertTrue(!arrows.isEmpty(), "Failed to fire real projectile via RangedAttackMob proxy");
        arrows.forEach(Entity::discard);

        // 4. Bio flight granting & clean revocation
        pCap.addBorrowedBioPassive(NativeMobMechanicEngine.BIO_FLIGHT);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(player));
        h.assertTrue(player.getAbilities().mayfly, "BIO_FLIGHT failed to unlock survival mayfly");
        pCap.removeBorrowedBioPassive(NativeMobMechanicEngine.BIO_FLIGHT);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(player));
        h.assertTrue(!player.getAbilities().mayfly, "BIO_FLIGHT failed to revoke mayfly upon removal");

        pCap.removeBorrowedActiveSkill("evoker_fangs|minecraft:evoker|唤魔尖牙阵");
        pCap.removeBorrowedActiveSkill("ranged|minecraft:skeleton|骷髅弓箭");
        warden.discard();
        spider.discard();
        enderman.discard();
        skeleton.discard();
        AboveTheMemeMod.LOGGER.info("COMPAT_NATIVE_MOB_SKILL_PASS arrows={} fangsTriggered=true", arrows.size());
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void ultimateComprehensiveMechanicsTest(GameTestHelper h) {
        h.assertTrue(ModList.get().isLoaded("spore"), "Mod 'spore' must be loaded");
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);

        // 1. Live Unknown-Mod Behavior Sniffer records projectile/summon and exposes sliceable entries
        Mob sporeMob = spawnHostileMobsFromNamespace(h, "spore", 1, true).get(0);
        DynamicModBehaviorSniffer.recordObservedProjectile(sporeMob, "spore:acid_ball");
        DynamicModBehaviorSniffer.recordObservedSummon(sporeMob, "spore:inf_human");
        ISeveredCapability sCap = SeveredCapabilityProvider.get(sporeMob).orElseThrow();
        List<OpenTraitSeverScreenPacket.TraitEntry> modEntries = ModMechanicInspector.collectModTraitEntries(sporeMob, sCap);
        boolean hasSniffedProj = modEntries.stream().anyMatch(e -> e.keyId().contains("acid_ball"));
        boolean hasSniffedSummon = modEntries.stream().anyMatch(e -> e.keyId().contains("summon_ally|"));
        boolean hasFaction = modEntries.stream().anyMatch(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_FACTION_AFFINITY);
        h.assertTrue(hasSniffedProj && hasSniffedSummon && hasFaction,
                "Expected sniffed projectile/summon & faction affinity entries on Spore mob");

        // 2. Faction affinity blocks aggro from same mod faction unless provoked
        ISeveredCapability pCap = SeveredCapabilityProvider.get(player).orElseThrow();
        pCap.addBorrowedFactionNamespace("faction:spore");
        LivingChangeTargetEvent aggroEvent = new LivingChangeTargetEvent(sporeMob, player, LivingChangeTargetEvent.LivingTargetType.MOB_TARGET);
        MinecraftForge.EVENT_BUS.post(aggroEvent);
        h.assertTrue(aggroEvent.isCanceled(), "Spore faction affinity failed to suppress targeting onto player");
        pCap.removeBorrowedFactionNamespace("faction:spore");

        // 3. Spore Evolution Points growth & cleanup
        float baseMaxHp = player.getMaxHealth();
        pCap.addBorrowedBioPassive(NativeMobMechanicEngine.BIO_SPORE_EVOLUTION);
        pCap.setEvolutionPoints(16); // Stage 2 (+20 HP)
        NativeMobMechanicEngine.refreshEvolutionAttributes(player);
        h.assertTrue(player.getMaxHealth() >= baseMaxHp + 19.5f, "Evolution stage 2 failed to boost MaxHealth");
        pCap.removeBorrowedBioPassive(NativeMobMechanicEngine.BIO_SPORE_EVOLUTION);
        NativeMobMechanicEngine.refreshEvolutionAttributes(player);
        h.assertTrue(player.getMaxHealth() <= baseMaxHp + 0.5f, "Evolution attributes not cleanly revoked");

        // 4. Spawner Block Dissection -> extract summon skill + neutralize spawner
        BlockPos spawnerPos = h.absolutePos(new BlockPos(4, 2, 4));
        level.setBlock(spawnerPos, Blocks.SPAWNER.defaultBlockState(), 3);
        if (level.getBlockEntity(spawnerPos) instanceof SpawnerBlockEntity spawner) {
            spawner.setEntityId(EntityType.ZOMBIE, level.random);
        }
        List<OpenTraitSeverScreenPacket.TraitEntry> blockEntries = BlockMechanicManager.collectBlockEntries(level, spawnerPos);
        OpenTraitSeverScreenPacket.TraitEntry spawnerEntry = blockEntries.stream()
                .filter(e -> e.traitBit() == BlockMechanicManager.BLOCK_SPAWNER)
                .findFirst().orElse(null);
        h.assertTrue(spawnerEntry != null, "Spawner dissection entry missing");
        BlockMechanicManager.severBlockTrait(level, spawnerPos, BlockMechanicManager.BLOCK_SPAWNER, spawnerEntry.keyId(), player);
        BlockMechanicManager.clearBlockMask(level, spawnerPos);
        level.setBlock(spawnerPos, Blocks.AIR.defaultBlockState(), 3);

        // 5. Stick grafted with active skill can execute skill cleanly; hive_domain, gorgon_petrify, obliterator_laser run error-free
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack sonicPaper = JsonTraitPaperItem.createNativeSkillPaper("warden_sonic|minecraft:warden|WardenSonic", "Warden");
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick, sonicPaper), "Failed to graft active skill onto stick");
        h.assertTrue(!ConceptItemGrafting.getGraftedActiveSkills(stick).isEmpty(), "Grafted active skill not readable on stick");

        player.getPersistentData().remove("abovethememe:native_skill_cd");
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level, player, "hive_domain|minecraft:wither|HiveDomain"),
                "Removed fake hive_domain must remain rejected");
        player.getPersistentData().remove("abovethememe:native_skill_cd");
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, player, "wither_skull|minecraft:wither|WitherSkull"),
                "Real wither_skull cast failed");
        player.getPersistentData().remove("abovethememe:native_skill_cd");
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, player, "gorgon_petrify|iceandfire:gorgon|Gorgon"),
                "gorgon_petrify cast failed");
        player.getPersistentData().remove("abovethememe:native_skill_cd");
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, player, "obliterator_laser|legendary_monsters:the_obliterator|Laser"),
                "obliterator_laser cast failed");

        sporeMob.discard();
        AboveTheMemeMod.LOGGER.info("COMPAT_ULTIMATE_PASS sniffed=true evolutionVerified=true spawnerVerified=true");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void blockMultiTraitStackAndBlockGraftTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        ISeveredCapability pCap = SeveredCapabilityProvider.get(player).orElseThrow();

        // 1. Multi-block special stacking: plant_growth + chest + ice + sponge coexist without overwriting!
        ItemStack wheatPaper = JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "plant_growth", "小麦", "minecraft:wheat", 0.0f, 0);
        ItemStack chestPaper = JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "chest", "箱子", "minecraft:chest", 2.5f, 0);
        ItemStack icePaper = JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "ice", "冰", "minecraft:ice", 0.5f, 0);
        ItemStack spongePaper = JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "sponge", "海绵", "minecraft:sponge", 0.6f, 0);

        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, wheatPaper);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, chestPaper);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, icePaper);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, spongePaper);

        h.assertTrue(pCap.hasBorrowedBlockSpecial("plant_growth")
                        && pCap.hasBorrowedBlockSpecial("chest")
                        && pCap.hasBorrowedBlockSpecial("ice")
                        && pCap.hasBorrowedBlockSpecial("sponge"),
                "Multiple block specials failed to stack without overwriting!");
        h.assertTrue("minecraft:wheat".equals(pCap.getBorrowedBlockSpecialSourceId("plant_growth")),
                "plant_growth lost its source block id after pasting additional block traits!");
        h.assertTrue(pCap.getBorrowedActiveSkills().stream().anyMatch(s -> s.startsWith("open_chest|")),
                "chest special did not grant open_chest active skill!");

        // 2. Authentic block detection (no generic fake 'tile' fallback for Chest/Anvil/Bed/Sponge/Bell)
        BlockPos p1 = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlock(p1, Blocks.CHEST.defaultBlockState(), 3);
        h.assertTrue("chest".equals(BlockMechanicManager.detectBlockSpecialKind(level, p1, level.getBlockState(p1))), "Chest not detected as chest");
        level.setBlock(p1, Blocks.ANVIL.defaultBlockState(), 3);
        h.assertTrue("anvil".equals(BlockMechanicManager.detectBlockSpecialKind(level, p1, level.getBlockState(p1))), "Anvil not detected as anvil");
        level.setBlock(p1, Blocks.ENCHANTING_TABLE.defaultBlockState(), 3);
        h.assertTrue("enchanting_table".equals(BlockMechanicManager.detectBlockSpecialKind(level, p1, level.getBlockState(p1))), "Enchanting table not detected");
        level.setBlock(p1, Blocks.SPONGE.defaultBlockState(), 3);
        h.assertTrue("sponge".equals(BlockMechanicManager.detectBlockSpecialKind(level, p1, level.getBlockState(p1))), "Sponge not detected as sponge");
        level.setBlock(p1, Blocks.BELL.defaultBlockState(), 3);
        h.assertTrue("bell".equals(BlockMechanicManager.detectBlockSpecialKind(level, p1, level.getBlockState(p1))), "Bell not detected as bell");

        // 3. Block-to-Block Concept Grafting: Bedrock hardness -> Oak Planks, Glowstone light -> Stone, Redstone -> Cobble, Blast -> Planks
        BlockPos planksPos = h.absolutePos(new BlockPos(4, 2, 3));
        BlockMechanicManager.clearBlockMask(level, planksPos);
        level.setBlock(planksPos, Blocks.OAK_PLANKS.defaultBlockState(), 3);
        BlockMechanicManager.applyBlockGraft(level, planksPos, BlockMechanicManager.GRAFT_HARDNESS, -1.0f, 0);
        h.assertTrue(level.getBlockState(planksPos).getDestroySpeed(level, planksPos) < 0.0f,
                "Bedrock hardness graft onto Oak Planks failed!");
        BlockMechanicManager.applyBlockGraft(level, planksPos, BlockMechanicManager.GRAFT_LIGHT, 1.5f, 15);
        h.assertTrue(BlockMechanicManager.getGraftedLightByPackedPos(planksPos.asLong()) == 15,
                "Glowstone light graft onto Oak Planks failed!");
        BlockMechanicManager.applyBlockGraft(level, planksPos, BlockMechanicManager.GRAFT_REDSTONE, 1.5f, 0);
        h.assertTrue(level.getBlockState(planksPos).getSignal(level, planksPos, net.minecraft.core.Direction.UP) == 15,
                "Redstone graft onto Oak Planks failed to emit signal 15!");
        BlockMechanicManager.applyBlockGraft(level, planksPos, BlockMechanicManager.GRAFT_BLAST, 1.5f, 0);
        h.assertTrue(BlockMechanicManager.hasGraftFlag(level, planksPos, BlockMechanicManager.GRAFT_BLAST),
                "Blast graft flag not persisted!");

        // 4. Sponge entity genuinely drains nearby water!
        BlockPos waterPos = player.blockPosition().east();
        level.setBlock(waterPos, Blocks.WATER.defaultBlockState(), 3);
        player.tickCount = 10 - (player.getId() % 10);
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(player));
        h.assertTrue(level.getFluidState(waterPos).isEmpty(), "Sponge trait entity failed to drain adjacent water!");

        // Cleanup
        pCap.removeBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL);
        pCap.removeBorrowedActiveSkill("open_chest|minecraft:chest|随身 27 格箱子");
        BlockMechanicManager.clearBlockMask(level, p1);
        BlockMechanicManager.clearBlockMask(level, planksPos);
        level.setBlock(p1, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(planksPos, Blocks.AIR.defaultBlockState(), 3);
        AboveTheMemeMod.LOGGER.info("COMPAT_BLOCK_MULTI_AND_GRAFT_PASS stacked=4 grafted=true spongeDrained=true");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void authenticMobTraitsAndGoalSkillTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        ISeveredCapability pCap = SeveredCapabilityProvider.get(player).orElseThrow();

        // 1. Authentic per-mob TRAIT_IMMUNITIES: Cow != fire immune, Blaze == fire immune, Witch == magic resist
        var cow = new net.minecraft.world.entity.animal.Cow(EntityType.COW, level);
        var blaze = new net.minecraft.world.entity.monster.Blaze(EntityType.BLAZE, level);
        var witch = new net.minecraft.world.entity.monster.Witch(EntityType.WITCH, level);
        String cowFlags = ConceptKnifeDispatcher.detectEntityImmunityFlags(cow);
        String blazeFlags = ConceptKnifeDispatcher.detectEntityImmunityFlags(blaze);
        String witchFlags = ConceptKnifeDispatcher.detectEntityImmunityFlags(witch);
        h.assertTrue("none".equals(cowFlags), "Cow should not have special immunities, got: " + cowFlags);
        h.assertTrue(blazeFlags.contains("fire") && blazeFlags.contains("fall"), "Blaze missing fire/fall immunity: " + blazeFlags);
        h.assertTrue(witchFlags.contains("magic"), "Witch missing magic immunity: " + witchFlags);

        ItemStack cowImmPaper = JsonTraitPaperItem.createImmunityTraitPaper("牛", cowFlags);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, cowImmPaper);
        h.assertTrue(!player.fireImmune(), "Cow immunity paper wrongly granted fireImmune()!");
        pCap.removeBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES);

        ItemStack blazeImmPaper = JsonTraitPaperItem.createImmunityTraitPaper("烈焰人", blazeFlags);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, blazeImmPaper);
        h.assertTrue(player.fireImmune(), "Blaze immunity paper failed to grant fireImmune()!");
        pCap.removeBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES);

        // 2. Mod AI Goal severing produces a REAL castable KIND_NATIVE_SKILL paper (never dead skill:swell/skill:ranged)
        Mob sporeMob = spawnHostileMobsFromNamespace(h, "spore", 1, true).get(0);
        ISeveredCapability sCap = SeveredCapabilityProvider.get(sporeMob).orElseThrow();
        String specSwell = ModMechanicInspector.mapGoalToActiveSkillSpec(sporeMob, "com.example.SwellExplodeGoal", "SwellExplodeGoal");
        String specRanged = ModMechanicInspector.mapGoalToActiveSkillSpec(sporeMob, "com.example.AcidSpitRangedGoal", "AcidSpitRangedGoal");
        String specGrab = ModMechanicInspector.mapGoalToActiveSkillSpec(sporeMob, "com.example.GrabThrowGoal", "GrabThrowGoal");
        h.assertTrue(specSwell.startsWith("creeper_blast|"), "Swell goal not mapped to real creeper_blast: " + specSwell);
        h.assertTrue(specRanged.startsWith("mod_proj|") || specRanged.startsWith("mod_vfx|")
                        || specRanged.startsWith("ranged|") || specRanged.startsWith("hydra_acid|"),
                "Ranged goal not mapped to real projectile skill: " + specRanged);
        h.assertTrue(specGrab.isEmpty(), "Removed fake telekinetic_fling must not be mapped for GrabThrowGoal: " + specGrab);
        sporeMob.discard();

        // 3. Vanilla eco passives detection & real execution (Cow milk, Sheep shear, Chicken, Bee pollinate, Shulker shell)
        var sheep = new net.minecraft.world.entity.animal.Sheep(EntityType.SHEEP, level);
        var chicken = new net.minecraft.world.entity.animal.Chicken(EntityType.CHICKEN, level);
        var bee = new net.minecraft.world.entity.animal.Bee(EntityType.BEE, level);
        var shulker = new net.minecraft.world.entity.monster.Shulker(EntityType.SHULKER, level);
        h.assertTrue(NativeMobMechanicEngine.detectBioPassives(cow).contains(NativeMobMechanicEngine.BIO_COW_MILK), "Cow milk passive missing");
        h.assertTrue(NativeMobMechanicEngine.detectBioPassives(sheep).contains(NativeMobMechanicEngine.BIO_SHEEP_WOOL), "Sheep wool passive missing");
        h.assertTrue(NativeMobMechanicEngine.detectBioPassives(chicken).contains(NativeMobMechanicEngine.BIO_CHICKEN_EGG), "Chicken egg passive missing");
        h.assertTrue(NativeMobMechanicEngine.detectBioPassives(bee).contains(NativeMobMechanicEngine.BIO_BEE_POLLINATE), "Bee pollinate passive missing");
        h.assertTrue(NativeMobMechanicEngine.detectBioPassives(shulker).contains(NativeMobMechanicEngine.BIO_SHULKER_SHELL), "Shulker shell passive missing");

        // Trigger real self-milking with Cow trait
        pCap.addBorrowedBioPassive(NativeMobMechanicEngine.BIO_COW_MILK);
        ItemStack bucket = new ItemStack(Items.BUCKET);
        h.assertTrue(NativeMobMechanicEngine.triggerCowMilk(level, player, player, bucket), "Cow milk trigger failed");
        boolean gotMilk = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(Items.MILK_BUCKET)) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
                gotMilk = true;
                break;
            }
        }
        h.assertTrue(gotMilk, "Cow milk trigger did not give real Milk Bucket!");
        pCap.removeBorrowedBioPassive(NativeMobMechanicEngine.BIO_COW_MILK);

        cow.discard();
        blaze.discard();
        witch.discard();
        sheep.discard();
        chicken.discard();
        bee.discard();
        shulker.discard();

        // 4. Verify JsonTraitPaperItem appendHoverText never leaks "physics.json" onto BIO_PASSIVE papers
        // and TRAIT_BLOCK_HARDNESS displays real hardness rather than "抗性提升"
        ItemStack bioPaper = JsonTraitPaperItem.createBioPassivePaper(
                NativeMobMechanicEngine.BIO_PARASITE_PREFIX + "mutationcraft:necroptor", "Necroptor");
        List<net.minecraft.network.chat.Component> bioTooltip = new java.util.ArrayList<>();
        bioPaper.getItem().appendHoverText(bioPaper, level, bioTooltip, net.minecraft.world.item.TooltipFlag.Default.NORMAL);
        String bioTipJoined = bioTooltip.stream().map(net.minecraft.network.chat.Component::getString).reduce("", (a, b) -> a + "\n" + b);
        h.assertTrue(!bioTipJoined.contains("physics.json") && bioTipJoined.contains("真实生态"),
                "BIO_PASSIVE paper tooltip wrongly leaked physics.json or missed bio description: " + bioTipJoined);

        ItemStack hardPaper = JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_HARDNESS, "", "草方块", "minecraft:grass_block", 0.6f, 0);
        String hardName = hardPaper.getHoverName().getString();
        h.assertTrue(!hardName.contains("抗性提升") && hardName.contains("0.6"),
                "Block hardness paper name still showed Resistance buff or lacked real hardness: " + hardName);

        AboveTheMemeMod.LOGGER.info("COMPAT_AUTHENTIC_MOB_PASS immunities=verified goalSkills=verified ecoPassives=verified");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void blockUiGraftToNormalBlockTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);

        BlockPos benchPos = h.absolutePos(new BlockPos(3, 2, 4));
        BlockPos dirtPos = h.absolutePos(new BlockPos(4, 2, 4));
        BlockPos furnacePos = h.absolutePos(new BlockPos(3, 2, 5));
        BlockPos cobblePos = h.absolutePos(new BlockPos(4, 2, 5));
        BlockPos chestPos = h.absolutePos(new BlockPos(3, 2, 6));
        BlockPos planksPos = h.absolutePos(new BlockPos(4, 2, 6));
        BlockPos remoteStonePos = h.absolutePos(new BlockPos(5, 2, 4));

        for (BlockPos p : List.of(benchPos, dirtPos, furnacePos, cobblePos, chestPos, planksPos, remoteStonePos)) {
            BlockMechanicManager.clearBlockMask(level, p);
            com.abovethememe.core.conceptknife.BlockUiGraftManager.clearGraft(level, p);
        }

        // 1. Generic UI detector: Crafting Table / Furnace / Chest / Enchanting Table / Anvil = true, Dirt / Stone = false
        level.setBlock(benchPos, Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
        level.setBlock(dirtPos, Blocks.DIRT.defaultBlockState(), 3);
        level.setBlock(cobblePos, Blocks.COBBLESTONE.defaultBlockState(), 3);
        h.assertTrue(com.abovethememe.core.conceptknife.BlockUiGraftManager.hasUiOrInteractiveFunction(level, benchPos, level.getBlockState(benchPos)),
                "Crafting Table should be detected as UI functional block");
        h.assertTrue(!com.abovethememe.core.conceptknife.BlockUiGraftManager.hasUiOrInteractiveFunction(level, dirtPos, level.getBlockState(dirtPos)),
                "Dirt must NOT be detected as UI block");

        // 2. Sever Crafting Table UI -> original blocked -> graft onto Dirt -> open CraftingMenu cleanly without closing
        player.getInventory().clearContent();
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, benchPos, BlockMechanicManager.BLOCK_UI, "ui_graft", player),
                "Failed to sever BLOCK_UI from Crafting Table");
        var interactBlocked = new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                player, InteractionHand.MAIN_HAND, benchPos,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(benchPos), net.minecraft.core.Direction.UP, benchPos, false));
        MinecraftForge.EVENT_BUS.post(interactBlocked);
        h.assertTrue(interactBlocked.isCanceled(), "Original Crafting Table with severed BLOCK_UI was not blocked!");

        ItemStack benchPaper = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st.getItem() instanceof JsonTraitPaperItem && st.hasTag()
                    && JsonTraitPaperItem.KIND_BLOCK_UI.equals(st.getTag().getString(JsonTraitPaperItem.TAG_PAPER_KIND))) {
                benchPaper = st;
                break;
            }
        }
        h.assertTrue(!benchPaper.isEmpty(), "Missing KIND_BLOCK_UI paper after severing Crafting Table");
        h.assertTrue(com.abovethememe.core.conceptknife.BlockUiGraftManager.graftUiPaperOntoBlock(level, player, dirtPos, benchPaper),
                "Failed to graft Crafting Table UI onto Dirt");

        player.moveTo(dirtPos.getX() + 0.5, dirtPos.getY() + 1.0, dirtPos.getZ() + 0.5);
        com.abovethememe.core.conceptknife.BlockUiGraftManager.openGraftedUi(level, player, dirtPos, InteractionHand.MAIN_HAND, null);
        h.assertTrue(player.containerMenu instanceof net.minecraft.world.inventory.CraftingMenu,
                "Opening Dirt with grafted Crafting Table UI did not open CraftingMenu!");
        h.assertTrue(player.containerMenu.stillValid(player),
                "Proxied CraftingMenu on Dirt failed stillValid check!");
        player.closeContainer();

        // 3. Stateful BlockEntity Furnace -> graft onto Cobblestone -> LevelMixin.getBlockEntity returns FurnaceBlockEntity + Furnace ticks & keeps Cobblestone!
        player.getInventory().clearContent();
        level.setBlock(furnacePos, Blocks.FURNACE.defaultBlockState(), 3);
        BlockMechanicManager.severBlockTrait(level, furnacePos, BlockMechanicManager.BLOCK_UI, "ui_graft", player);
        ItemStack furnacePaper = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st.getItem() instanceof JsonTraitPaperItem && st.hasTag()
                    && "minecraft:furnace".equals(st.getTag().getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID))) {
                furnacePaper = st;
                break;
            }
        }
        h.assertTrue(!furnacePaper.isEmpty(), "Missing furnace BLOCK_UI paper");
        h.assertTrue(com.abovethememe.core.conceptknife.BlockUiGraftManager.graftUiPaperOntoBlock(level, player, cobblePos, furnacePaper),
                "Failed to graft Furnace UI onto Cobblestone");
        var virtualBe = level.getBlockEntity(cobblePos);
        h.assertTrue(virtualBe instanceof net.minecraft.world.level.block.entity.FurnaceBlockEntity,
                "LevelMixin.getBlockEntity on Cobblestone did not return virtual FurnaceBlockEntity!");
        net.minecraft.world.level.block.entity.FurnaceBlockEntity furnaceBe = (net.minecraft.world.level.block.entity.FurnaceBlockEntity) virtualBe;
        furnaceBe.setItem(0, new ItemStack(Items.RAW_IRON, 1));
        furnaceBe.setItem(1, new ItemStack(Items.COAL, 1));
        for (int t = 0; t < 25; t++) {
            MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.TickEvent.ServerTickEvent(
                    net.minecraftforge.event.TickEvent.Phase.END, () -> true, level.getServer()));
        }
        h.assertTrue(level.getBlockState(cobblePos).is(Blocks.COBBLESTONE),
                "Virtual furnace tick accidentally overwrote host Cobblestone block!");
        var rec = com.abovethememe.core.conceptknife.BlockUiGraftManager.getServerGraft(level, cobblePos);
        h.assertTrue(rec != null && !rec.lastHudSummary.isEmpty(), "Virtual furnace HUD summary not updated!");

        // 4. The mounted chest and its diamonds must leave together, only on actual harvest.
        player.getInventory().clearContent();
        level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 3);
        level.setBlock(planksPos, Blocks.OAK_PLANKS.defaultBlockState(), 3);
        if (level.getBlockEntity(chestPos) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chestBe) {
            chestBe.setItem(0, new ItemStack(Items.DIAMOND, 3));
        }
        BlockMechanicManager.severBlockTrait(level, chestPos, BlockMechanicManager.BLOCK_UI, "ui_graft", player);
        ItemStack chestPaper = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st.getItem() instanceof JsonTraitPaperItem && st.hasTag()
                    && "minecraft:chest".equals(st.getTag().getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID))) {
                chestPaper = st;
                break;
            }
        }
        h.assertTrue(!chestPaper.isEmpty(), "Missing Chest BLOCK_UI paper");
        if (level.getBlockEntity(chestPos) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chestAfter) {
            h.assertTrue(chestAfter.isEmpty(), "Original Chest was not emptied when transferring items to UI paper!");
        }
        com.abovethememe.core.conceptknife.BlockUiGraftManager.graftUiPaperOntoBlock(level, player, planksPos, chestPaper);
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.BlockEvent.BreakEvent(
                level, planksPos, level.getBlockState(planksPos), player));
        var machineBox = new AABB(planksPos).inflate(1);
        h.assertTrue(level.getBlockState(planksPos).is(Blocks.OAK_PLANKS)
                && level.getEntitiesOfClass(ItemEntity.class, machineBox).isEmpty(),
                "A break request alone must not unmount the chest or release its inventory");
        h.assertTrue(player.gameMode.destroyBlock(planksPos) && level.getBlockState(planksPos).isAir(),
                "Player could not harvest chest host");
        List<ItemEntity> machineDrops = level.getEntitiesOfClass(ItemEntity.class, machineBox);
        h.assertTrue(machineDrops.size()==1 && machineDrops.get(0).getItem().is(Items.OAK_PLANKS),
                "Expected only the chest host, without a loose sheet or spilled inventory");
        var carriedChest = ConceptItemGrafting.getGraftedBlockUiPaperTag(machineDrops.get(0).getItem());
        h.assertTrue(carriedChest!=null && "minecraft:chest".equals(carriedChest.getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID)),
                "Harvested host lost the mounted chest");
        var savedChest = carriedChest.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT);
        var savedItems = savedChest.getList("Items", net.minecraft.nbt.Tag.TAG_COMPOUND);
        h.assertTrue(savedItems.size() == 1 && ItemStack.of(savedItems.getCompound(0)).is(Items.DIAMOND)
                && ItemStack.of(savedItems.getCompound(0)).getCount() == 3, "Recovered chest lost the three diamonds");
        machineDrops.forEach(Entity::discard);

        // 5. Remote Link Mode: Stone links back to original Crafting Table cleanly even though original has BLOCK_UI flag
        level.setBlock(remoteStonePos, Blocks.STONE.defaultBlockState(), 3);
        benchPaper.getOrCreateTag().putBoolean(JsonTraitPaperItem.TAG_UI_REMOTE_LINK, true);
        h.assertTrue(com.abovethememe.core.conceptknife.BlockUiGraftManager.graftUiPaperOntoBlock(level, player, remoteStonePos, benchPaper),
                "Failed to graft remote-linked paper onto Stone");
        player.moveTo(remoteStonePos.getX() + 0.5, remoteStonePos.getY() + 1.0, remoteStonePos.getZ() + 0.5);
        com.abovethememe.core.conceptknife.BlockUiGraftManager.openGraftedUi(level, player, remoteStonePos, InteractionHand.MAIN_HAND, null);
        h.assertTrue(player.containerMenu instanceof net.minecraft.world.inventory.CraftingMenu,
                "Remote-linked Stone failed to proxy original Crafting Table UI!");
        player.closeContainer();

        // 6. Food Trait Grafting onto Block (KIND_ITEM_FOOD & edible_block -> GRAFT_EDIBLE)
        BlockPos edibleStonePos = chestPos.offset(3, 0, 0);
        level.setBlock(edibleStonePos, Blocks.STONE.defaultBlockState(), 3);
        net.minecraft.nbt.ListTag foodEffs = new net.minecraft.nbt.ListTag();
        foodEffs.add(new MobEffectInstance(MobEffects.REGENERATION, 80, 0).save(new net.minecraft.nbt.CompoundTag()));
        ItemStack foodPaper = JsonTraitPaperItem.createItemFoodPaper(6, 0.8f, foodEffs, "金苹果");
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, foodPaper);
        var graftFoodRes = foodPaper.useOn(new net.minecraft.world.item.context.UseOnContext(
                player, InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(edibleStonePos),
                        net.minecraft.core.Direction.UP, edibleStonePos, false)));
        player.setShiftKeyDown(false);
        h.assertTrue(graftFoodRes.consumesAction(), "Food paper must graft onto Stone block");
        h.assertTrue(BlockMechanicManager.hasGraftFlag(level, edibleStonePos, BlockMechanicManager.GRAFT_EDIBLE),
                "Stone block must carry GRAFT_EDIBLE flag after food paper graft");
        for (int i = 0; i < 6; i++) {
            h.assertTrue(BlockMechanicManager.consumeGraftedEdibleBite(level, player, edibleStonePos),
                    "Consuming grafted edible block bite " + (i + 1) + " failed");
        }
        h.assertTrue(player.hasEffect(MobEffects.REGENERATION), "Eating grafted food block must apply potion effects");
        h.assertTrue(level.getBlockState(edibleStonePos).isAir()
                        && !BlockMechanicManager.hasGraftFlag(level, edibleStonePos, BlockMechanicManager.GRAFT_EDIBLE),
                "Final bite must consume the grafted edible block and clear GRAFT_EDIBLE");

        // Cleanup
        for (BlockPos p : List.of(benchPos, dirtPos, furnacePos, cobblePos, chestPos, planksPos, remoteStonePos, edibleStonePos)) {
            BlockMechanicManager.clearBlockMask(level, p);
            com.abovethememe.core.conceptknife.BlockUiGraftManager.clearGraft(level, p);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        }
        player.getInventory().clearContent();
        AboveTheMemeMod.LOGGER.info("COMPAT_BLOCK_UI_GRAFT_PASS craftingDirt=true furnaceCobble=true chestDrop=true remoteStone=true");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "avaritia_vansh_isolated", timeoutTicks = 200)
    public static void arcaneVortexTheseusAndAvaritiaSeverTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);

        var vanShItem = ForgeRegistries.ITEMS.getValue(new ResourceLocation("arcanevortex", "van_sh"));
        var infinitySwordItem = ForgeRegistries.ITEMS.getValue(new ResourceLocation("avaritia", "infinity_sword"));
        h.assertTrue(vanShItem != null, "arcanevortex:van_sh not loaded in compat test");
        h.assertTrue(infinitySwordItem != null, "avaritia:infinity_sword not loaded in compat test");

        BlockPos spawnPos = h.absolutePos(new BlockPos(4, 2, 4));
        ItemStack vanShPaper = ItemStack.EMPTY;
        List<ItemStack> artifacts = List.of(new ItemStack(vanShItem), new ItemStack(infinitySwordItem));
        for (ItemStack artifact : artifacts) {
            ItemStack paper = ItemMechanicInspector.severItemTrait(
                    artifact, OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "item_power:" + ForgeRegistries.ITEMS.getKey(artifact.getItem()));
            if (artifact.getItem() == vanShItem) {
                vanShPaper = paper;
            }
            h.assertTrue(!paper.isEmpty(), "Failed to sever skill:buff from " + artifact.getHoverName().getString());
            h.assertTrue(ItemMechanicInspector.isSpecialSevered(artifact), "Artifact missing TAG_SEVERED_SPECIAL");
            h.assertTrue(artifact.getDestroySpeed(Blocks.OBSIDIAN.defaultBlockState()) == 1.0f,
                    "Severed artifact kept absurd destroySpeed");
            h.assertTrue(artifact.getAttributeModifiers(net.minecraft.world.entity.EquipmentSlot.MAINHAND).isEmpty(),
                    "Severed artifact kept hardcoded attribute modifiers");

            Zombie dummy = new Zombie(EntityType.ZOMBIE, level);
            dummy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
            dummy.setHealth(100.0f);
            dummy.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5);
            level.addFreshEntity(dummy);

            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, artifact);

            var useRes = artifact.use(level, player, InteractionHand.MAIN_HAND);
            h.assertTrue(useRes.getResult() == net.minecraft.world.InteractionResult.PASS,
                    "Severed artifact right-click use() was not neutralized");
            h.assertTrue(dummy.isAlive() && dummy.getHealth() >= 99.0f,
                    "Severed artifact use() damaged or killed zombie");

            artifact.releaseUsing(level, player, 0);
            h.assertTrue(dummy.isAlive() && dummy.getHealth() >= 99.0f,
                    "Severed artifact releaseUsing() damaged or killed zombie");

            player.attack(dummy);
            h.assertTrue(dummy.isAlive() && dummy.getHealth() > 50.0f,
                    "Severed artifact left-click attack() still one-shot zombie: hp=" + dummy.getHealth());

            player.setShiftKeyDown(true);
            player.swing(InteractionHand.MAIN_HAND);
            h.assertTrue(dummy.isAlive() && dummy.getHealth() > 50.0f,
                    "Severed artifact sneak-swing still sniped zombie: hp=" + dummy.getHealth());

            dummy.discard();
        }
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // Graft severed VanSh power onto a plain Stick and verify right-click & left-click proxy execution!
        ItemStack stick = new ItemStack(Items.STICK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick, vanShPaper),
                "Failed to graft VanSh power paper onto Stick");
        h.assertTrue(ConceptItemGrafting.hasGraftedItemPower(stick),
                "Grafted Stick did not report hasGraftedItemPower");
        h.assertTrue(stick.getUseDuration() > 0,
                "Grafted Stick did not inherit proxy useDuration");

        Zombie graftUseVictim = new Zombie(EntityType.ZOMBIE, level);
        graftUseVictim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
        graftUseVictim.setHealth(100.0f);
        graftUseVictim.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5);
        level.addFreshEntity(graftUseVictim);

        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, stick);
        stick.use(level, player, InteractionHand.MAIN_HAND);
        h.assertTrue(player.getMainHandItem().is(Items.STICK),
                "Grafted Stick was replaced after right-click proxy use()");
        h.assertTrue(!graftUseVictim.isAlive() || graftUseVictim.getHealth() <= 1.0f,
                "Grafted Stick right-click use() did not execute VanSh wipe: hp=" + graftUseVictim.getHealth());
        graftUseVictim.discard();

        Zombie graftAttackVictim = new Zombie(EntityType.ZOMBIE, level);
        graftAttackVictim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
        graftAttackVictim.setHealth(100.0f);
        graftAttackVictim.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5);
        level.addFreshEntity(graftAttackVictim);
        player.attack(graftAttackVictim);
        h.assertTrue(player.getMainHandItem().is(Items.STICK),
                "Grafted Stick was replaced after attack() proxy");
        h.assertTrue(!graftAttackVictim.isAlive() || graftAttackVictim.getHealth() <= 1.0f,
                "Grafted Stick left-click attack() did not execute VanSh kill: hp=" + graftAttackVictim.getHealth());
        graftAttackVictim.discard();

        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // 3. Sever frame:rift_meta from VanSh -> graft onto Wooden Sword -> verify native mod frame source preserved & fallback works
        ItemStack freshVanSh = new ItemStack(vanShItem);
        ItemStack framePaper = ItemMechanicInspector.severItemTrait(
                freshVanSh, OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "frame:rift_meta");
        h.assertTrue(!framePaper.isEmpty() && framePaper.hasTag()
                        && "arcanevortex:van_sh".equals(framePaper.getTag().getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID)),
                "Severed VanSh frame paper did not store TAG_SOURCE_ITEM_ID=arcanevortex:van_sh");
        ItemStack woodSword = new ItemStack(Items.WOODEN_SWORD);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(woodSword, framePaper),
                "Failed to graft VanSh frame paper onto Wooden Sword");
        h.assertTrue("arcanevortex:van_sh".equals(OobFrameConcept.resolveGraftedModFrameSource(woodSword)),
                "Wooden Sword with VanSh frame did not resolve mod frame source arcanevortex:van_sh");
        h.assertTrue(OobFrameConcept.resolveFrameStyle(woodSword) == OobFrameConcept.FrameStyle.RIFT_META,
                "Wooden Sword frame style mismatch");

        // Backward-compat fallback for pre-existing saves (item_power + legacy frame paper without sourceItemId)
        ItemStack legacyWoodSword = new ItemStack(Items.WOODEN_SWORD);
        ConceptItemGrafting.graftTraitOntoItem(legacyWoodSword, vanShPaper);
        ItemStack legacyFramePaper = JsonTraitPaperItem.createItemSpecialPaper("frame:rift_meta", "元理裂隙框", "木剑");
        ConceptItemGrafting.graftTraitOntoItem(legacyWoodSword, legacyFramePaper);
        h.assertTrue("arcanevortex:van_sh".equals(OobFrameConcept.resolveGraftedModFrameSource(legacyWoodSword)),
                "Backward-compat fallback did not resolve arcanevortex:van_sh from item_power+frame graft");

        // 4. Verify Concept / Anomaly damage & kill bypasses full ArcaneVortex Theseus Armor protection
        var helm = ForgeRegistries.ITEMS.getValue(new ResourceLocation("arcanevortex", "van_sh_helmet"));
        var chest = ForgeRegistries.ITEMS.getValue(new ResourceLocation("arcanevortex", "van_sh_chestplate"));
        var legs = ForgeRegistries.ITEMS.getValue(new ResourceLocation("arcanevortex", "van_sh_leggings"));
        var boots = ForgeRegistries.ITEMS.getValue(new ResourceLocation("arcanevortex", "van_sh_boots"));
        h.assertTrue(helm != null && chest != null && legs != null && boots != null,
                "ArcaneVortex Theseus armor items not loaded in compat test");
        ServerPlayer armoredVictim = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "TheseusVictim"));
        armoredVictim.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        armoredVictim.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5);
        armoredVictim.setHealth(armoredVictim.getMaxHealth());
        armoredVictim.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(helm));
        armoredVictim.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(chest));
        armoredVictim.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new ItemStack(legs));
        armoredVictim.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(boots));
        armoredVictim.getInventory().armor.forEach(st -> st.inventoryTick(level, armoredVictim, 0, false));
        armoredVictim.tick();

        float beforeHitHp = armoredVictim.getHealth();
        ModMechanicSeverHandler.executeConceptBypassHit(
                armoredVictim, level.damageSources().magic(), 6.0f,
                () -> armoredVictim.hurt(level.damageSources().magic(), 6.0f), true);
        h.assertTrue(armoredVictim.getHealth() < beforeHitHp,
                "executeConceptBypassHit did not damage Theseus-armored player: before=" + beforeHitHp
                        + " after=" + armoredVictim.getHealth());

        ModMechanicSeverHandler.forceConceptKill(armoredVictim, level.damageSources().magic());
        h.assertTrue(!armoredVictim.isAlive() || armoredVictim.isDeadOrDying() || armoredVictim.getHealth() <= 0.0f,
                "forceConceptKill failed to kill Theseus-armored player: hp=" + armoredVictim.getHealth());
        armoredVictim.tick();
        h.assertTrue(!armoredVictim.isAlive() || armoredVictim.isDeadOrDying() || armoredVictim.getHealth() <= 0.0f,
                "Theseus protection resurrected killed player after tick: hp=" + armoredVictim.getHealth());

        AboveTheMemeMod.LOGGER.info("COMPAT_THESEUS_AVARITIA_SEVER_PASS vanShNeutralized=true infinityNeutralized=true graftedStickProxy=true theseusBypassKill=true");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 240)
    public static void witherStormAndCataclysmDeepCaptureTest(GameTestHelper h) throws Exception {
        h.assertTrue(ModList.get().isLoaded("witherstormmod"), "witherstormmod must be loaded");
        h.assertTrue(ModList.get().isLoaded("cataclysm"), "cataclysm must be loaded");
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);

        // 1. Wither Storm: genuine signature traits, real SynchedEntityData, head goals, no fake parasite titles
        EntityType<?> wsType = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("witherstormmod", "wither_storm"));
        h.assertTrue(wsType != null, "Missing witherstormmod:wither_storm entity type");
        Mob storm = (Mob) wsType.create(level);
        h.assertTrue(storm != null, "Failed to instantiate WitherStormEntity");
        BlockPos wsPos = h.absolutePos(new BlockPos(5, 3, 5));
        storm.moveTo(wsPos.getX() + 0.5, wsPos.getY(), wsPos.getZ() + 0.5);
        storm.setPersistenceRequired();
        level.addFreshEntity(storm);

        ISeveredCapability wsCap = SeveredCapabilityProvider.get(storm).orElseThrow();
        List<OpenTraitSeverScreenPacket.TraitEntry> wsEntries = ModMechanicInspector.collectModTraitEntries(storm, wsCap);

        h.assertTrue(wsEntries.stream().anyMatch(e -> NativeMobMechanicEngine.BIO_WITHER_STORM_TRACTOR.equals(e.keyId())),
                "Missing genuine Wither Storm tractor beam trait");
        h.assertTrue(wsEntries.stream().anyMatch(e -> NativeMobMechanicEngine.BIO_WITHER_STORM_DEVOUR.equals(e.keyId())),
                "Missing genuine Wither Storm terrain devour trait");
        h.assertTrue(wsEntries.stream().anyMatch(e -> NativeMobMechanicEngine.BIO_WITHER_STORM_CORE.equals(e.keyId())),
                "Missing genuine Wither Storm command block core trait");
        h.assertTrue(wsEntries.stream().anyMatch(e -> e.keyId().startsWith("wither_storm_flaming_skull|")),
                "Missing Wither Storm flaming skull primary skill");
        h.assertTrue(wsEntries.stream().anyMatch(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_MOD_NBT_TRAIT
                        && e.keyId().startsWith("synched:")),
                "Missing live SynchedEntityData state traits on Wither Storm");
        h.assertTrue(wsEntries.stream().anyMatch(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_MOD_AI_GOAL),
                "Missing head/body GoalSelector skills on Wither Storm");
        h.assertTrue(wsEntries.stream().noneMatch(e -> e.title().contains("寄群感染与转化法则")),
                "Wither Storm still falsely stamped with fake 寄群感染与转化法则 title!");

        // Use the actual optional event API. Tick-based locking alone can hide a broken event accessor.
        var consume = Class.forName("nonamecrackers2.witherstormmod.api.common.event.WitherStormConsumeEvent");
        var create = consume.getConstructor(storm.getClass(), Entity.class, int.class);
        var amount = consume.getMethod("getConsumedAmount");
        var normal = (net.minecraftforge.eventbus.api.Event) create.newInstance(storm, player, 7);
        MinecraftForge.EVENT_BUS.post(normal);
        h.assertTrue((int) amount.invoke(normal) == 7, "Uncut storm should retain its consume amount");

        // Sever Wither Storm devour law -> verify consumption locked & clusterRadius zeroed
        ModMechanicInspector.severBioPassive(level, storm, wsCap, NativeMobMechanicEngine.BIO_WITHER_STORM_DEVOUR, player);
        var denied = (net.minecraftforge.eventbus.api.Event) create.newInstance(storm, player, 7);
        MinecraftForge.EVENT_BUS.post(denied);
        h.assertTrue((int) amount.invoke(denied) == 0, "Severed storm should not consume through its native event");
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(storm));
        boolean consumptionLocked = (boolean) storm.getClass().getMethod("isConsumptionLocked").invoke(storm);
        var clusterField = storm.getClass().getDeclaredField("clusterRadius");
        clusterField.setAccessible(true);
        float clusterRadius = clusterField.getFloat(storm);
        h.assertTrue(consumptionLocked && clusterRadius <= 1.0f,
                "Severing Wither Storm devour did not lock consumption or clamp clusterRadius (got=" + clusterRadius + ")");

        // Phase 4 Wither Storm is invulnerable by default -> severing TRAIT_DAMAGE_CAP punches right through!
        storm.getClass().getMethod("setPhase", int.class).invoke(storm, 4);
        var wsApp = JsonTraitPaperItem.extractSafeAppearanceNbt(storm);
        h.assertTrue(wsApp.getInt("Phase") >= 4,
                "extractSafeAppearanceNbt must preserve Wither Storm Phase >= 4, got=" + wsApp);
        ItemStack wsMined = com.abovethememe.item.MinedEntityBlockItem.createFromEntity(storm, "minecraft:stone");
        var wsBet = net.minecraft.world.item.BlockItem.getBlockEntityData(wsMined);
        h.assertTrue(wsBet != null && wsBet.getCompound("appearanceNbt").getInt("Phase") >= 4
                        && wsBet.getCompound("fullEntityNbt").getInt("Phase") >= 4,
                "MinedEntityBlockItem must preserve Wither Storm Phase >= 4 in appearanceNbt & fullEntityNbt!");
        ModMechanicInspector.severModMechanic(level, storm, wsCap, ISeveredCapability.TRAIT_DAMAGE_CAP, "damage_cap", player);
        var dmgAttr = player.getAttribute(Attributes.ATTACK_DAMAGE);
        UUID qaBoostId = UUID.nameUUIDFromBytes("abovethememe:qa_storm_hit".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        dmgAttr.removeModifier(qaBoostId);
        dmgAttr.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                qaBoostId, "QA Hit", 300.0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));

        float wsHpBefore = storm.getHealth();
        player.attack(storm);
        h.assertTrue(storm.getHealth() < wsHpBefore,
                "Severed Phase-4 Wither Storm did not take damage from player.attack(): before=" + wsHpBefore + " after=" + storm.getHealth());

        // Execute stolen Wither Storm [G] active skills
        player.getPersistentData().remove("abovethememe:native_skill_cd");
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, player,
                "wither_storm_flaming_skull|witherstormmod:flaming_wither_skull|凋灵风暴·烈焰凋灵之首齐射"),
                "Wither Storm flaming skull skill failed to execute");
        player.getPersistentData().remove("abovethememe:native_skill_cd");
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, player,
                "wither_storm_tractor|witherstormmod:wither_storm|凋灵风暴·牵引光束"),
                "Wither Storm tractor beam skill failed to execute");
        player.getPersistentData().remove("abovethememe:native_skill_cd");
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, player,
                "wither_storm_devour|witherstormmod:wither_storm|凋灵风暴·方块簇吞噬轰击"),
                "Wither Storm devour cluster skill failed to execute");

        // Clean up Wither Storm & spawned skulls/clusters
        for (Entity extra : level.getEntities(storm, storm.getBoundingBox().inflate(48.0))) {
            ResourceLocation eid = ForgeRegistries.ENTITY_TYPES.getKey(extra.getType());
            if (eid != null && "witherstormmod".equals(eid.getNamespace())) {
                extra.discard();
            }
        }
        storm.discard();

        // 2. Cataclysm Ignis & The Harbinger: distinct projectiles, real DamageCap, real SynchedEntityData shield strip
        EntityType<?> ignisType = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("cataclysm", "ignis"));
        EntityType<?> harbType = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("cataclysm", "the_harbinger"));
        h.assertTrue(ignisType != null && harbType != null, "Missing Cataclysm boss entity types");
        Mob ignis = (Mob) ignisType.create(level);
        Mob harbinger = (Mob) harbType.create(level);
        ignis.moveTo(wsPos.getX() + 0.5, wsPos.getY(), wsPos.getZ() + 0.5);
        level.addFreshEntity(ignis);

        ISeveredCapability ignisCap = SeveredCapabilityProvider.get(ignis).orElseThrow();
        List<OpenTraitSeverScreenPacket.TraitEntry> ignisEntries = ModMechanicInspector.collectModTraitEntries(ignis, ignisCap);
        h.assertTrue(ignisEntries.stream().noneMatch(e -> e.title().contains("寄群感染与转化法则")),
                "Cataclysm Ignis falsely showed 寄群感染与转化法则!");

        ResourceLocation ignisProj = ModEntityDeepInspector.findBestEntityProjectile(ignis);
        ResourceLocation harbProj = ModEntityDeepInspector.findBestEntityProjectile(harbinger);
        h.assertTrue(ignisProj != null && harbProj != null && !ignisProj.equals(harbProj),
                "Cataclysm bosses did not resolve distinct signature projectiles: ignis=" + ignisProj + ", harb=" + harbProj);

        // Enable Ignis shield & verify severing its SynchedEntityData IS_SHIELD actually disables it
        ignis.getClass().getMethod("setIsShield", boolean.class).invoke(ignis, true);
        ignisEntries = ModMechanicInspector.collectModTraitEntries(ignis, ignisCap);
        OpenTraitSeverScreenPacket.TraitEntry shieldEntry = ignisEntries.stream()
                .filter(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_MOD_NBT_TRAIT && e.keyId().endsWith("#IS_SHIELD"))
                .findFirst().orElse(null);
        h.assertTrue(shieldEntry != null, "Missing IS_SHIELD synched state trait on Cataclysm Ignis");
        h.assertTrue(ModMechanicInspector.severModNbtKey(level, ignis, ignisCap, shieldEntry.keyId(), player),
                "Failed to sever Ignis IS_SHIELD state");
        boolean shieldNow = (boolean) ignis.getClass().getMethod("getIsShield").invoke(ignis);
        h.assertTrue(!shieldNow, "Severed Ignis IS_SHIELD remained true!");

        // Bypass Ignis DamageCap after severing TRAIT_DAMAGE_CAP
        float ignisCapVal = ModEntityDeepInspector.probeDamageCap(ignis);
        h.assertTrue(ignisCapVal > 0.0f, "Failed to probe real DamageCap() on Ignis: " + ignisCapVal);
        ModMechanicInspector.severModMechanic(level, ignis, ignisCap, ISeveredCapability.TRAIT_DAMAGE_CAP, "damage_cap", player);
        float ignisHpBefore = ignis.getHealth();
        player.attack(ignis);
        float ignisLost = ignisHpBefore - ignis.getHealth();
        h.assertTrue(ignisLost > ignisCapVal + 5.0f,
                "Failed to bypass Ignis DamageCap (" + ignisCapVal + "): actualLost=" + ignisLost);

        ignis.getClass().getMethod("setBossPhase", int.class).invoke(ignis, 2);
        var ignisApp = JsonTraitPaperItem.extractSafeAppearanceNbt(ignis);
        h.assertTrue(ignisApp.getInt("BossPhase") == 2,
                "extractSafeAppearanceNbt must preserve Cataclysm Ignis BossPhase=2, got=" + ignisApp);
        dmgAttr.removeModifier(qaBoostId);
        ignis.discard();
        harbinger.discard();
        AboveTheMemeMod.LOGGER.info("COMPAT_DEEP_CAPTURE_PASS wsPhase4Bypass=true ignisCap={} ignisLost={} ignisProj={} harbProj={}",
                ignisCapVal, ignisLost, ignisProj, harbProj);
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 120)
    public static void auditP0RegressionChecks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);

        // 1. Frame-only grafted paper must NOT grant or proxy item power
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack framePaper = JsonTraitPaperItem.createItemSpecialPaper(
                "frame:RIFT_META", "框体测试", "OOB-概念刀",
                new ResourceLocation("minecraft", "netherite_sword"), null);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick, framePaper), "Failed to graft frame paper");
        h.assertTrue(!ConceptItemGrafting.hasGraftedItemPower(stick),
                "Frame-only grafted paper falsely granted item power!");
        h.assertTrue(ConceptItemGrafting.createGraftedProxyStack(stick).isEmpty(),
                "Frame-only grafted paper falsely created a proxy weapon stack!");

        // 2. Severing attribute clears grafted modifiers & core_attrs descriptor (prevents ungraft dupe)
        ItemStack hostSword = new ItemStack(Items.WOODEN_SWORD);
        ItemStack statPaper = JsonTraitPaperItem.createStatTraitPaper("RegressionBoss", 25.0, 12.0, 0.08);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(hostSword, statPaper), "Failed to graft stat paper");
        h.assertTrue(!ConceptItemGrafting.buildGraftedOnlyAttributeMap(hostSword, EquipmentSlot.MAINHAND).isEmpty(),
                "Expected grafted core_attrs modifiers before severing");
        ItemStack severedStat = ItemMechanicInspector.severItemTrait(
                hostSword, OpenTraitSeverScreenPacket.KIND_ITEM_ATTR, 0, "mainhand|minecraft:generic.attack_damage");
        h.assertTrue(!severedStat.isEmpty(), "Severing mainhand|minecraft:generic.attack_damage failed to yield paper");
        h.assertTrue(!ConceptItemGrafting.buildGraftedOnlyAttributeMap(hostSword, EquipmentSlot.MAINHAND).containsKey(Attributes.ATTACK_DAMAGE),
                "Grafted attack_damage modifier persisted after severing!");
        if (hostSword.hasTag() && hostSword.getTag().contains(ConceptItemGrafting.TAG_GRAFTED_TRAITS, 9)) {
            var list = hostSword.getTag().getList(ConceptItemGrafting.TAG_GRAFTED_TRAITS, 10);
            for (int i = 0; i < list.size(); i++) {
                h.assertTrue(!"core_attrs".equals(list.getCompound(i).getString("keyId")),
                        "core_attrs descriptor remained in TAG_GRAFTED_TRAITS after severing!");
            }
        }

        // Also verify direct ungrafting of core_attrs clears every grafted attribute modifier
        ItemStack hostSword2 = new ItemStack(Items.WOODEN_SWORD);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(hostSword2, statPaper.copy()), "Failed to graft second stat paper");
        ItemStack ungrafted = ItemMechanicInspector.severItemTrait(
                hostSword2, OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "ungraft:0");
        h.assertTrue(!ungrafted.isEmpty(), "Ungrafting core_attrs failed to yield paper");
        h.assertTrue(ConceptItemGrafting.buildGraftedOnlyAttributeMap(hostSword2, EquipmentSlot.MAINHAND).isEmpty(),
                "Grafted core_attrs modifiers persisted after ungraft:0!");

        // 3. Damage-cap bypass hit triggers die() on survival mob at 0 HP and spares Creative players
        Zombie mob = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 2, 3);
        mob.setHealth(20.0f);
        ModMechanicSeverHandler.executeDamageCapBypassHit(mob, level.damageSources().playerAttack(player), 500.0f, () -> false);
        h.assertTrue(mob.isDeadOrDying() || mob.getHealth() <= 0.0f,
                "executeDamageCapBypassHit failed to kill mob cleanly via die(): hp=" + mob.getHealth());

        player.setGameMode(GameType.CREATIVE);
        player.setHealth(player.getMaxHealth());
        float hpBefore = player.getHealth();
        ModMechanicSeverHandler.executeDamageCapBypassHit(player, level.damageSources().mobAttack(mob), 500.0f, () -> false);
        h.assertTrue(player.isAlive() && player.getHealth() == hpBefore,
                "executeDamageCapBypassHit bypassed Creative protection!");
        player.setGameMode(GameType.SURVIVAL);

        // 4. Unified alienation irreversibility for MEME-001 Kindness Meme:
        //    curable before 100%, strictly irreversible once fully alienated (100%)
        Zombie kindMob = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 5, 2, 5);
        KindnessManager.infectEntity(kindMob, player);
        IKindnessCapability kindCap = KindnessCapabilityProvider.get(kindMob).orElseThrow();
        ISeveredCapability kindSev = SeveredCapabilityProvider.get(kindMob).orElseThrow();
        h.assertTrue(kindCap.isInfected() && !kindCap.isFullyTransformed(),
                "Newly infected Kindness zombie must not be fully transformed yet");
        h.assertTrue(ModMechanicInspector.severBioPassive(level, kindMob, kindSev, NativeMobMechanicEngine.BIO_KINDNESS_MEME, player),
                "Pre-100% Kindness infection should be curable via Concept Knife");
        h.assertTrue(!kindCap.isInfected() && kindCap.getKindnessProgress() == 0.0f,
                "Pre-100% Kindness host must be restored cleanly");

        KindnessManager.infectEntity(kindMob, player);
        kindCap.setKindnessProgress(100.0f);
        h.assertTrue(kindCap.isFullyTransformed(), "100% Kindness progress must latch fullyTransformed=true");
        kindCap.setKindnessProgress(25.0f);
        h.assertTrue(kindCap.getKindnessProgress() == 100.0f && kindCap.getStage() == 3,
                "Fully transformed Kindness progress must remain locked at 100%");
        h.assertTrue(!KindnessManager.cureKindness(level, kindMob),
                "100% Kindness alienation must NOT be curable via cureKindness");
        var kindTraits = ModMechanicInspector.collectModTraitEntries(kindMob, kindSev);
        h.assertTrue(kindTraits.stream().anyMatch(t -> NativeMobMechanicEngine.BIO_KINDNESS_MEME.equals(t.keyId())
                && !t.severed()), "Full alienation must still appear as a cuttable infection");
        h.assertTrue(ModMechanicInspector.severBioPassive(level, kindMob, kindSev, NativeMobMechanicEngine.BIO_KINDNESS_MEME, player)
                && !kindCap.isInfected() && !kindCap.isFullyTransformed() && kindCap.getKindnessProgress()==0,
                "A concept cut must remove full alienation, including its latch");

        KindnessManager.infectEntity(kindMob, player);
        kindCap.setKindnessProgress(100.0f);
        // Verify containing the Sword stops spread without reversing an already-100% victim
        var kindWorld = com.abovethememe.world.KindnessWorldData.get(level.getServer());
        kindCap.setSwordHost(true);
        kindWorld.setBoundToEntity(kindMob.getUUID(), null, level.dimension().location().toString(), false, kindMob.blockPosition());
        h.assertTrue(KindnessManager.containSwordFromHost(level, kindMob), "Containing sword from Kindness host failed");
        com.abovethememe.core.kindness.KindnessStageHandler.tickInfectedEntity(level, kindMob, kindCap);
        h.assertTrue(!kindCap.isSwordHost() && kindCap.isInfected() && kindCap.isFullyTransformed() && kindCap.getKindnessProgress() == 100.0f,
                "Containment must halt spread without reversing 100% Kindness alienation");
        kindWorld.setDormant();

        AboveTheMemeMod.LOGGER.info("AUDIT_P0_REGRESSION_CHECKS_PASS");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 160)
    public static void madubiaoLifecycleAndExtractionTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        player.getInventory().clearContent();

        MadubiaoWorldData worldData = MadubiaoWorldData.get(level.getServer());
        worldData.setWandering(0L);

        // 1. Attach badge to Mob A, extract via 7 rapid clicks, then seal into ContainmentBoxItem
        Zombie mobA = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 2, 3);
        Zombie mobB = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 6, 2, 6);
        mobB.setHealth(mobB.getMaxHealth());

        h.assertTrue(MadubiaoManager.attachBadgeToEntity(mobA, true), "Failed to attach Madubiao badge to Mob A");
        IMadubiaoCapability capA = MadubiaoCapabilityProvider.get(mobA).orElseThrow();
        h.assertTrue(capA.hasBadge() && capA.getStage() == 1, "Expected Stage 1 after attaching badge");

        int reqClicks = ServerConfig.MADUBIAO_EXTRACT_CLICKS.get();
        for (int i = 0; i < reqClicks; i++) {
            h.assertTrue(MadubiaoManager.attemptExtractClick(level, player, mobA), "Extract click failed at " + (i + 1));
        }
        h.assertTrue(!capA.hasBadge() && capA.getProgress() == 0.0f, "Mob A should be restored cleanly after extraction");
        boolean hasBadgeItem = player.getInventory().items.stream().anyMatch(s -> s.getItem() instanceof MadubiaoBadgeItem);
        h.assertTrue(hasBadgeItem, "Extractor must receive MadubiaoBadgeItem after yanking it free");

        // Box containment stops wandering/migration
        ItemStack box = new ItemStack(ModItems.CONTAINMENT_BOX.get());
        player.setItemInHand(InteractionHand.OFF_HAND, box);
        box.use(level, player, InteractionHand.OFF_HAND);
        h.assertTrue(ContainmentBoxItem.SEALED_MADUBIAO.equals(ContainmentBoxItem.getSealedType(box)),
                "ContainmentBoxItem failed to seal MadubiaoBadgeItem from inventory");
        h.assertTrue(worldData.getState() == MadubiaoWorldData.AnomalyState.CONTAINED,
                "MadubiaoWorldData must enter CONTAINED state");

        // 2. Unseal back into wandering, transform Mob A completely -> attack nullified + saddle + auto-migration to Mob B
        worldData.setWandering(0L);
        h.assertTrue(MadubiaoManager.attachBadgeToEntity(mobA, true), "Failed to re-attach badge to Mob A");
        MadubiaoManager.forceFinishTransformation(level, mobA, capA);
        h.assertTrue(capA.isFullyTransformed() && capA.getStage() == 3, "Mob A must be Stage 3 fully transformed");

        // Fully transformed hostile mob deals 0 damage!
        float bHpBefore = mobB.getHealth();
        mobA.doHurtTarget(mobB);
        h.assertTrue(mobB.getHealth() == bHpBefore, "Stage 3 fully transformed horse mob should deal 0 damage!");

        // Migrate badge from Mob A to a random nearby untransformed creature
        MadubiaoManager.migrateBadgeFrom(level, mobA, capA);
        h.assertTrue(!capA.hasBadge() && capA.isFullyTransformed(),
                "Mob A must remain permanently horse-transformed after badge migrates away");
        h.assertTrue(worldData.getState() == MadubiaoWorldData.AnomalyState.ATTACHED_TO_HOST
                        && worldData.getHostUuid() != null && !mobA.getUUID().equals(worldData.getHostUuid()),
                "MadubiaoWorldData must migrate to another nearby untransformed host: state=" + worldData.getState());
        Entity migratedTarget = level.getEntity(worldData.getHostUuid());
        h.assertTrue(migratedTarget instanceof LivingEntity, "Migrated host entity not found in level");
        LivingEntity nextHost = (LivingEntity) migratedTarget;
        IMadubiaoCapability nextCap = MadubiaoCapabilityProvider.get(nextHost).orElseThrow();
        h.assertTrue(nextCap.hasBadge(), "Newly selected host must hold the Madubiao badge");

        // Pre-Stage-3 host CAN still be cured & restored via Concept Knife
        ISeveredCapability sevNext = SeveredCapabilityProvider.get(nextHost).orElseThrow();
        h.assertTrue(ModMechanicInspector.severBioPassive(level, nextHost, sevNext, NativeMobMechanicEngine.BIO_MADUBIAO_MEME, player),
                "Pre-Stage-3 Madubiao infection should still be curable via Concept Knife");
        h.assertTrue(!nextCap.hasBadge() && nextCap.getProgress() == 0.0f && !nextCap.isFullyTransformed(),
                "Pre-Stage-3 host must be restored cleanly after Concept Knife severing");
        worldData.setContained();

        // 3. Stage 3 fully transformed horse is STRICTLY IRREVERSIBLE!
        ISeveredCapability sevCapA = SeveredCapabilityProvider.get(mobA).orElseThrow();
        h.assertTrue(!MadubiaoManager.cureAndReverse(level, mobA),
                "Stage 3 fully transformed host must NOT be curable via cureAndReverse");
        h.assertTrue(!ModMechanicInspector.severBioPassive(level, mobA, sevCapA, NativeMobMechanicEngine.BIO_MADUBIAO_MEME, player),
                "Concept Knife must NOT cure Stage 3 fully transformed Madubiao host");
        h.assertTrue(capA.isFullyTransformed() && capA.getStage() == 3,
                "Mob A must remain permanently Stage 3 horse after severing attempt");
        var traitsMobA = ModMechanicInspector.collectModTraitEntries(mobA, sevCapA);
        boolean hasIrreversibleEntry = traitsMobA.stream().anyMatch(t -> "locked:madubiao_irreversible".equals(t.keyId()) && t.severed());
        boolean hasSeverableMadubiao = traitsMobA.stream().anyMatch(t -> NativeMobMechanicEngine.BIO_MADUBIAO_MEME.equals(t.keyId()));
        h.assertTrue(hasIrreversibleEntry && !hasSeverableMadubiao,
                "Stage 3 inspector entry must show locked irreversible state instead of severable");
        capA.setProgress(20.0f);
        h.assertTrue(capA.getProgress() == 100.0f && capA.isFullyTransformed(),
                "Stage 3 Madubiao progress must stay locked at 100%");

        // Badge item destruction recovers HELD_AS_ITEM back to WANDERING
        worldData.setHeldAsItem();
        MadubiaoManager.handleBadgeItemDestroyed(level, mobA.blockPosition());
        h.assertTrue(worldData.getState() == MadubiaoWorldData.AnomalyState.WANDERING,
                "Destroyed/lost Madubiao badge item must recover HELD_AS_ITEM -> WANDERING");
        worldData.setContained();

        AboveTheMemeMod.LOGGER.info("MADUBIAO_LIFECYCLE_PASS");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 120)
    public static void bitterPotatoLifecycleAndRegrowthTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        player.getInventory().clearContent();

        BitterPotatoWorldData worldData = BitterPotatoWorldData.get(level.getServer());
        h.assertTrue(new BitterPotatoWorldData().getState() == BitterPotatoWorldData.PotatoState.SEEKING_ROOTS,
                "Fresh BitterPotatoWorldData must default to SEEKING_ROOTS so it spawns in potato roots automatically");
        worldData.setActiveItem();

        // 1. Plant potato roots in the arena and verify burning/destruction regrows in nearby potato roots
        BlockPos farmRel = new BlockPos(2, 1, 2);
        BlockPos cropRel = new BlockPos(2, 2, 2);
        h.setBlock(farmRel, net.minecraft.world.level.block.Blocks.FARMLAND);
        h.setBlock(cropRel, net.minecraft.world.level.block.Blocks.POTATOES);
        BlockPos cropAbs = h.absolutePos(cropRel);

        BitterPotatoManager.handleDestroyedOrBurned(level, h.absolutePos(new BlockPos(5, 2, 5)), true);
        h.assertTrue(worldData.getState() == BitterPotatoWorldData.PotatoState.INFESTED_ROOT
                        && worldData.hasRootPos()
                        && level.getBlockState(worldData.getRootPos()).is(net.minecraft.world.level.block.Blocks.POTATOES),
                "Burned/destroyed Bitter Potato must regrow inside nearby potato roots: state=" + worldData.getState());
        worldData.setActiveItem();

        // 1b. 3rd-cook ash item regrows into nearby potato roots and dissolves itself
        var ashItemEnt = new net.minecraft.world.entity.item.ItemEntity(
                level, cropAbs.getX() + 0.5, cropAbs.getY() + 0.5, cropAbs.getZ() + 0.5,
                new ItemStack(ModItems.BITTER_POTATO_ASH.get()));
        h.assertTrue(ashItemEnt.getItem().getItem().onEntityItemUpdate(ashItemEnt.getItem(), ashItemEnt),
                "BitterPotatoAshItem must dissolve itself when dropped/popped from campfire");
        h.assertTrue(ashItemEnt.isRemoved() && worldData.getState() == BitterPotatoWorldData.PotatoState.INFESTED_ROOT,
                "BitterPotatoAshItem must regrow inside nearby potato roots on burnback");
        worldData.setActiveItem();

        // 1c. Unlit campfire must NOT burn Bitter Potato to ash
        BlockPos unlitCampRel = new BlockPos(3, 2, 2);
        h.setBlock(unlitCampRel, net.minecraft.world.level.block.Blocks.CAMPFIRE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.CampfireBlock.LIT, false));
        BlockPos unlitAbs = h.absolutePos(unlitCampRel);
        var unlitEnt = new net.minecraft.world.entity.item.ItemEntity(
                level, unlitAbs.getX() + 0.5, unlitAbs.getY() + 0.5, unlitAbs.getZ() + 0.5,
                new ItemStack(ModItems.BITTER_POTATO.get()));
        h.assertTrue(!unlitEnt.getItem().getItem().onEntityItemUpdate(unlitEnt.getItem(), unlitEnt) && !unlitEnt.isRemoved(),
                "Unlit campfire must NOT destroy/regrow BitterPotatoItem");

        // 2. Eating/feeding inflicts pre-100% melancholy (curable by Concept Knife), then 100% is strictly irreversible
        Zombie mobA = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 4, 2, 4);
        BitterPotatoManager.onEatenBy(level, mobA, 0);
        IBitterMelancholyCapability bCap = BitterMelancholyCapabilityProvider.get(mobA).orElseThrow();
        ISeveredCapability sevA = SeveredCapabilityProvider.get(mobA).orElseThrow();
        h.assertTrue(bCap.isAfflicted() && !bCap.isFullyTransformed() && bCap.getStage() == 1,
                "Eating Bitter Potato must inflict pre-100% Stage 1 melancholy");
        h.assertTrue(worldData.getState() == BitterPotatoWorldData.PotatoState.INFESTED_ROOT
                        || worldData.getState() == BitterPotatoWorldData.PotatoState.SEEKING_ROOTS,
                "Eating Bitter Potato must also trigger root regrowth");
        h.assertTrue(ModMechanicInspector.severBioPassive(level, mobA, sevA, NativeMobMechanicEngine.BIO_BITTER_MELANCHOLY, player),
                "Pre-100% Bitter Potato melancholy must be curable via Concept Knife");
        h.assertTrue(!bCap.isAfflicted() && bCap.getProgress() == 0.0f && !bCap.isFullyTransformed(),
                "Pre-100% host must be cleanly cured after Concept Knife severing");

        // Push to 100% -> strictly irreversible
        BitterPotatoManager.afflictEntity(level, mobA, 15.0f);
        bCap.setProgress(100.0f);
        h.assertTrue(bCap.isFullyTransformed() && bCap.getStage() == 3, "100% progress must latch fullyTransformed=true");
        h.assertTrue(!BitterPotatoManager.cureMelancholy(level, mobA),
                "100% Bitter Potato melancholy must NOT be curable via cureMelancholy");
        h.assertTrue(!ModMechanicInspector.severBioPassive(level, mobA, sevA, NativeMobMechanicEngine.BIO_BITTER_MELANCHOLY, player),
                "Concept Knife must NOT cure 100% Bitter Potato melancholy");
        var traitsMobA = ModMechanicInspector.collectModTraitEntries(mobA, sevA);
        h.assertTrue(traitsMobA.stream().anyMatch(t -> "locked:bitter_potato_irreversible".equals(t.keyId()) && t.severed())
                        && traitsMobA.stream().noneMatch(t -> NativeMobMechanicEngine.BIO_BITTER_MELANCHOLY.equals(t.keyId())),
                "100% inspector must show locked irreversible Bitter Potato entry");

        // Verify Stage 3 (100%) lethal melancholy actually kills low-HP entity
        mobA.setHealth(1.0f);
        mobA.tickCount = 40 - (Math.abs(mobA.getId()) % 40);
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(mobA));
        h.assertTrue(mobA.isDeadOrDying() || mobA.getHealth() <= 0.0f,
                "Stage 3 100% Bitter Potato melancholy must fatally kill target: hp=" + mobA.getHealth());

        // 3. Containment Box seals Bitter Potato and blocks root regrowth
        ItemStack potato = new ItemStack(ModItems.BITTER_POTATO.get());
        ItemStack box = new ItemStack(ModItems.CONTAINMENT_BOX.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, potato);
        player.setItemInHand(InteractionHand.OFF_HAND, box);
        box.use(level, player, InteractionHand.OFF_HAND);
        h.assertTrue(ContainmentBoxItem.SEALED_BITTER_POTATO.equals(ContainmentBoxItem.getSealedType(box)),
                "ContainmentBoxItem failed to seal BitterPotatoItem");
        h.assertTrue(worldData.getState() == BitterPotatoWorldData.PotatoState.CONTAINED,
                "BitterPotatoWorldData must enter CONTAINED state");
        h.assertTrue(!BitterPotatoManager.regrowInNearbyPotatoRoots(level, cropAbs),
                "Root regrowth must be blocked while Bitter Potato is CONTAINED");

        AboveTheMemeMod.LOGGER.info("BITTER_POTATO_LIFECYCLE_PASS");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 120)
    public static void auditFullFixRegressionTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        player.getInventory().clearContent();

        // 1. ContainmentBoxItem preserves Bitter Potato cook stage & recovers WorldData on sealed box destruction
        BitterPotatoWorldData bpWorld = BitterPotatoWorldData.get(level.getServer());
        bpWorld.setActiveItem();
        ItemStack cookedPotato = new ItemStack(ModItems.COOKED_BITTER_POTATO.get());
        ItemStack box = new ItemStack(ModItems.CONTAINMENT_BOX.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, cookedPotato);
        player.setItemInHand(InteractionHand.OFF_HAND, box);
        box.use(level, player, InteractionHand.OFF_HAND);
        h.assertTrue(ContainmentBoxItem.SEALED_BITTER_POTATO.equals(ContainmentBoxItem.getSealedType(box))
                        && ContainmentBoxItem.getSealedBitterCookStage(box) == 1,
                "ContainmentBoxItem must preserve COOKED_BITTER_POTATO cook stage=1");

        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.OFF_HAND, box);
        player.setShiftKeyDown(false);
        box.use(level, player, InteractionHand.OFF_HAND);
        boolean gotCookedBack = player.getInventory().items.stream()
                .anyMatch(s -> s.is(ModItems.COOKED_BITTER_POTATO.get()));
        h.assertTrue(gotCookedBack, "Releasing sealed cooked Bitter Potato must return COOKED_BITTER_POTATO");

        // Box destruction recovery for all 3 anomalies
        var kindWorld = com.abovethememe.world.KindnessWorldData.get(level.getServer());
        kindWorld.setContained();
        ItemStack boxKind = new ItemStack(ModItems.CONTAINMENT_BOX.get());
        ContainmentBoxItem.sealKindnessSword(boxKind);
        ContainmentBoxItem.handleSealedBoxDestroyed(level, boxKind, h.absolutePos(new BlockPos(3, 2, 3)));
        h.assertTrue(kindWorld.getState() == com.abovethememe.world.KindnessWorldData.SwordState.DORMANT,
                "Destroyed Kindness ContainmentBox must reset KindnessWorldData to DORMANT");

        MadubiaoWorldData mWorld = MadubiaoWorldData.get(level.getServer());
        mWorld.setContained();
        ItemStack boxMad = new ItemStack(ModItems.CONTAINMENT_BOX.get());
        ContainmentBoxItem.sealMadubiao(boxMad);
        ContainmentBoxItem.handleSealedBoxDestroyed(level, boxMad, h.absolutePos(new BlockPos(3, 2, 3)));
        h.assertTrue(mWorld.getState() == MadubiaoWorldData.AnomalyState.WANDERING,
                "Destroyed Madubiao ContainmentBox must recover MadubiaoWorldData to WANDERING");

        bpWorld.setContained();
        ItemStack boxBp = new ItemStack(ModItems.CONTAINMENT_BOX.get());
        ContainmentBoxItem.sealBitterPotato(boxBp, 2);
        ContainmentBoxItem.handleSealedBoxDestroyed(level, boxBp, h.absolutePos(new BlockPos(3, 2, 3)));
        h.assertTrue(bpWorld.getState() != BitterPotatoWorldData.PotatoState.CONTAINED,
                "Destroyed Bitter Potato ContainmentBox must recover BitterPotatoWorldData out of CONTAINED");
        bpWorld.setContained();

        // 2. LivingConversionEvent.Post transfers 100% irreversible alienation across all 3 types
        Zombie oldMob = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 2, 3);
        net.minecraft.world.entity.monster.Drowned drowned = new net.minecraft.world.entity.monster.Drowned(EntityType.DROWNED, level);
        drowned.setPos(oldMob.getX(), oldMob.getY(), oldMob.getZ());
        level.addFreshEntity(drowned);

        IKindnessCapability oldK = KindnessCapabilityProvider.get(oldMob).orElseThrow();
        oldK.setInfected(true);
        oldK.setKindnessProgress(100.0f);
        IMadubiaoCapability oldM = MadubiaoCapabilityProvider.get(oldMob).orElseThrow();
        oldM.setHasBadge(true);
        oldM.setProgress(100.0f);
        IBitterMelancholyCapability oldB = BitterMelancholyCapabilityProvider.get(oldMob).orElseThrow();
        oldB.setAfflicted(true);
        oldB.setProgress(100.0f);

        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new net.minecraftforge.event.entity.living.LivingConversionEvent.Post(oldMob, drowned));

        IKindnessCapability newK = KindnessCapabilityProvider.get(drowned).orElseThrow();
        IMadubiaoCapability newM = MadubiaoCapabilityProvider.get(drowned).orElseThrow();
        IBitterMelancholyCapability newB = BitterMelancholyCapabilityProvider.get(drowned).orElseThrow();
        h.assertTrue(newK.isFullyTransformed() && newM.isFullyTransformed() && newB.isFullyTransformed(),
                "LivingConversionEvent.Post must transfer all 3 irreversible 100% alienations: k="
                        + newK.isFullyTransformed() + ", m=" + newM.isFullyTransformed() + ", b=" + newB.isFullyTransformed());

        // 3. Kindness Stage 3 alms tossing must protect Bitter Potato & Madubiao Badge
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(ModItems.BITTER_POTATO.get()));
        player.getInventory().setItem(1, MadubiaoBadgeItem.createFresh());
        IKindnessCapability pKind = KindnessCapabilityProvider.get(player).orElseThrow();
        pKind.setInfected(true);
        pKind.setKindnessProgress(90.0f);
        drowned.setHealth(5.0f);
        kindWorld.setDormant();
        player.tickCount = 160 - (Math.abs(player.getId()) % 160);
        com.abovethememe.core.kindness.KindnessStageHandler.tickInfectedEntity(level, player, pKind);
        h.assertTrue(player.getInventory().getItem(0).is(ModItems.BITTER_POTATO.get())
                        && player.getInventory().getItem(1).is(ModItems.MADUBIAO_BADGE.get()),
                "Kindness Stage 3 alms must NEVER drop Bitter Potato or Madubiao Badge!");
        KindnessManager.cureKindness(level, player);

        // 4. DesktopWalk authorization + forceExit cleanup + ServerPlayer timeFreeze expiry
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        ISeveredCapability pSev = SeveredCapabilityProvider.get(player).orElseThrow();
        player.getPersistentData().remove("abovethememe:reality_break_grant_until");
        player.getPersistentData().remove("abovethememe:desktop_toggle_cd");
        ConceptKnifeDispatcher.setDesktopWalkState(player, true);
        h.assertTrue(pSev.getDesktopWalkTicks() == 0,
                "setDesktopWalkState must reject unauthorized activation without portal or reality break grant");

        player.getPersistentData().putLong("abovethememe:reality_break_grant_until", level.getGameTime() + 100L);
        player.getPersistentData().remove("abovethememe:desktop_toggle_cd");
        ConceptKnifeDispatcher.setDesktopWalkState(player, true);
        h.assertTrue(pSev.getDesktopWalkTicks() > 0 && player.isInvisible(),
                "Authorized DesktopWalk activation must set desktopWalkTicks and invisibility");
        ConceptKnifeDispatcher.forceExitDesktopWalk(player, false);
        h.assertTrue(pSev.getDesktopWalkTicks() == 0 && !player.isInvisible(),
                "forceExitDesktopWalk must cleanly clear desktopWalkTicks and invisibility");

        pSev.setTimeFreezeTicks(2);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(player));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(player));
        h.assertTrue(pSev.getTimeFreezeTicks() == 0,
                "ServerPlayer timeFreezeTicks must count down to 0 in SpaceTimeSeverHandler");

        AboveTheMemeMod.LOGGER.info("AUDIT_FULL_FIX_REGRESSION_PASS");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 120)
    public static void sharedDesktopRoomMultiplayerTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer host = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "DesktopHost"));
        ServerPlayer visitor = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "DesktopVisitor"));
        BlockPos hostPos = h.absolutePos(new BlockPos(2, 2, 2));
        BlockPos visPos = h.absolutePos(new BlockPos(3, 2, 3));
        host.moveTo(hostPos.getX() + 0.5, hostPos.getY(), hostPos.getZ() + 0.5);
        visitor.moveTo(visPos.getX() + 0.5, visPos.getY(), visPos.getZ() + 0.5);
        host.getInventory().clearContent();
        visitor.getInventory().clearContent();
        host.getInventory().setItem(0, new ItemStack(ModItems.CONCEPT_KNIFE.get()));

        var rift = new com.abovethememe.entity.SpatialRiftEntity(com.abovethememe.registry.ModEntities.SPATIAL_RIFT.get(), level);
        rift.setPos(hostPos.getX() + 1.5, hostPos.getY(), hostPos.getZ() + 0.5);
        rift.setOwner(host);
        rift.setRiftType(com.abovethememe.entity.SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ENTRY);
        rift.setPersistentRift(true);
        level.addFreshEntity(rift);

        // 1. Visitor without Concept Knife enters host's rift -> joins host's Shared Desktop Room
        ConceptKnifeDispatcher.enterDesktopWalkFromPortal(visitor, rift);
        ISeveredCapability visSev = SeveredCapabilityProvider.get(visitor).orElseThrow();
        h.assertTrue(visSev.getDesktopWalkTicks() > 0 && visitor.isInvisible(),
                "Visitor without Concept Knife must enter host's Desktop Walk cleanly when stepping into host's rift");
        h.assertTrue(host.getUUID().equals(com.abovethememe.core.conceptknife.SharedDesktopRoomManager.getRoomHost(visitor.getUUID())),
                "Visitor room host must match rift owner host");
        h.assertTrue(com.abovethememe.core.conceptknife.SharedDesktopRoomManager.getRemoteVisitorCount(host.getUUID()) == 1,
                "Host must see remoteVisitorCount == 1");

        // 2. Visitor without Concept Knife cannot execute destructive DELETE_MOB actions on host world
        Zombie mob = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 4, 2, 4);
        ConceptKnifeDispatcher.handleDesktopAction(visitor, com.abovethememe.network.DesktopActionPacket.Action.DELETE_MOB, mob.getId(), 1.0f);
        h.assertTrue(mob.isAlive(), "Visitor without Concept Knife must NOT be able to DELETE_MOB");

        // 3. Layout & Snapshot chunk bounds/relay checks
        boolean layoutOk = com.abovethememe.core.conceptknife.SharedDesktopRoomManager.relayLayout(
                host,
                new com.abovethememe.network.DesktopLayoutSyncPacket(0.05f, false, java.util.List.of(
                        new com.abovethememe.network.DesktopLayoutSyncPacket.WindowRect(0.1f, 0.5f, 0.2f, 0.7f, "应用窗口 #1"))));
        h.assertTrue(layoutOk, "Host with active remote visitor must relay sanitized layout");

        boolean badChunkRejected = !com.abovethememe.core.conceptknife.SharedDesktopRoomManager.relaySnapshotChunk(
                host,
                new com.abovethememe.network.DesktopSnapshotChunkPacket(1, 0, 99, new byte[10]));
        h.assertTrue(badChunkRejected, "Relay must reject out-of-bounds snapshot totalChunks > MAX_CHUNKS");

        boolean c0 = com.abovethememe.core.conceptknife.SharedDesktopRoomManager.relaySnapshotChunk(
                host,
                new com.abovethememe.network.DesktopSnapshotChunkPacket(42, 0, 2, new byte[]{1, 2, 3, 4}));
        boolean c1 = com.abovethememe.core.conceptknife.SharedDesktopRoomManager.relaySnapshotChunk(
                host,
                new com.abovethememe.network.DesktopSnapshotChunkPacket(42, 1, 2, new byte[]{5, 6, 7, 8}));
        h.assertTrue(c0 && c1
                        && com.abovethememe.core.conceptknife.SharedDesktopRoomManager.hasCachedSnapshotForHost(host.getUUID()),
                "Completed multi-chunk snapshot frame must cache latest frame in RAM for instant visitor replay");

        ServerPlayer replayVisitor = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ReplayVisitor"));
        replayVisitor.moveTo(visPos.getX() + 0.5, visPos.getY(), visPos.getZ() + 0.5);
        ConceptKnifeDispatcher.enterDesktopWalkFromPortal(replayVisitor, rift);
        h.assertTrue(com.abovethememe.core.conceptknife.SharedDesktopRoomManager.getRemoteVisitorCount(host.getUUID()) == 2
                        && com.abovethememe.core.conceptknife.SharedDesktopRoomManager.hasCachedSnapshotForHost(host.getUUID()),
                "Joining a 2nd visitor must preserve cached live frame for immediate replay");
        ConceptKnifeDispatcher.forceExitDesktopWalk(replayVisitor, true);
        h.assertTrue(com.abovethememe.core.conceptknife.SharedDesktopRoomManager.getRemoteVisitorCount(host.getUUID()) == 1,
                "Exiting 2nd visitor must leave 1st visitor active");

        try {
            Thread.sleep(220L);
        } catch (InterruptedException ignored) {
        }
        boolean clearOk = com.abovethememe.core.conceptknife.SharedDesktopRoomManager.relaySnapshotChunk(
                host,
                new com.abovethememe.network.DesktopSnapshotChunkPacket(43, 0, 0, new byte[0]));
        h.assertTrue(clearOk && !com.abovethememe.core.conceptknife.SharedDesktopRoomManager.hasCachedSnapshotForHost(host.getUUID()),
                "Clear signal (totalChunks=0) must immediately clear cached snapshot frame");

        // 4. Host disconnect recalls visitor back cleanly
        com.abovethememe.core.conceptknife.SharedDesktopRoomManager.onHostLoggedOut(host);
        h.assertTrue(visSev.getDesktopWalkTicks() == 0 && !visitor.isInvisible(),
                "Host disconnect must recall visitor out of Desktop Walk cleanly");
        h.assertTrue(com.abovethememe.core.conceptknife.SharedDesktopRoomManager.getRemoteVisitorCount(host.getUUID()) == 0,
                "Visitor count must reset to 0 after host logout recall");

        // 5. Knifeless visitor RETURN_SKY_DROP must exit Desktop Walk cleanly WITHOUT harming nearby mobs
        ConceptKnifeDispatcher.enterDesktopWalkFromPortal(visitor, rift);
        h.assertTrue(visSev.getDesktopWalkTicks() > 0 && visitor.isInvisible(),
                "Visitor re-enter failed before knifeless RETURN_SKY_DROP test");
        float mobHpBefore = mob.getHealth();
        ConceptKnifeDispatcher.handleDesktopAction(visitor, com.abovethememe.network.DesktopActionPacket.Action.RETURN_SKY_DROP, -1, 1.0f);
        h.assertTrue(visSev.getDesktopWalkTicks() == 0 && !visitor.isInvisible(),
                "Knifeless visitor RETURN_SKY_DROP must still exit Desktop Walk cleanly");
        h.assertTrue(com.abovethememe.core.conceptknife.SharedDesktopRoomManager.getRoomHost(visitor.getUUID()) == null
                        && com.abovethememe.core.conceptknife.SharedDesktopRoomManager.getRemoteVisitorCount(host.getUUID()) == 0,
                "Knifeless visitor RETURN_SKY_DROP must remove visitor from room");
        h.assertTrue(mob.isAlive() && mob.getHealth() == mobHpBefore,
                "Knifeless visitor RETURN_SKY_DROP must not deal Concept Knife AoE damage");

        // 6. Immediate same-tick exit must NOT be blocked by desktop_toggle_cd
        host.getPersistentData().putLong("abovethememe:reality_break_grant_until", level.getGameTime() + 40L);
        ConceptKnifeDispatcher.setDesktopWalkState(host, true);
        ISeveredCapability hostSev = SeveredCapabilityProvider.get(host).orElseThrow();
        h.assertTrue(hostSev.getDesktopWalkTicks() > 0 && host.isInvisible(),
                "Host failed to enter Desktop Walk with active reality_break grant");
        ConceptKnifeDispatcher.setDesktopWalkState(host, false);
        h.assertTrue(hostSev.getDesktopWalkTicks() == 0 && !host.isInvisible(),
                "Same-tick Desktop Walk exit must NOT be blocked by desktop_toggle_cd");

        // 7. Multi-rift isolation: two rifts owned by host must track & recall their own visitors independently
        ServerPlayer visitor2 = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "DesktopVisitor2"));
        visitor2.moveTo(visPos.getX() + 0.5, visPos.getY(), visPos.getZ() + 0.5);
        visitor2.getInventory().clearContent();
        var riftB = new com.abovethememe.entity.SpatialRiftEntity(com.abovethememe.registry.ModEntities.SPATIAL_RIFT.get(), level);
        riftB.setPos(hostPos.getX() + 2.5, hostPos.getY(), hostPos.getZ() + 1.5);
        riftB.setOwner(host);
        riftB.setRiftType(com.abovethememe.entity.SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ENTRY);
        riftB.setPersistentRift(true);
        level.addFreshEntity(riftB);

        visitor.getPersistentData().remove("abovethememe:desktop_reenter_grace");
        ConceptKnifeDispatcher.enterDesktopWalkFromPortal(visitor, rift);
        ConceptKnifeDispatcher.enterDesktopWalkFromPortal(visitor2, riftB);
        ISeveredCapability vis2Sev = SeveredCapabilityProvider.get(visitor2).orElseThrow();
        h.assertTrue(com.abovethememe.core.conceptknife.SharedDesktopRoomManager.hasRemainingMembersInRift(rift.getUUID())
                        && com.abovethememe.core.conceptknife.SharedDesktopRoomManager.hasRemainingMembersInRift(riftB.getUUID())
                        && com.abovethememe.core.conceptknife.SharedDesktopRoomManager.getRemoteVisitorCount(host.getUUID()) == 2,
                "Multi-rift room must track members anchored to riftA and riftB independently");

        ConceptKnifeDispatcher.severSpatialRift(level, host, rift);
        h.assertTrue(visSev.getDesktopWalkTicks() == 0 && visitor.isAlive() && !visitor.isInvisible() && rift.isRemoved(),
                "Severing riftA must recall visitorA and discard riftA");
        h.assertTrue(vis2Sev.getDesktopWalkTicks() > 0 && visitor2.isInvisible()
                        && com.abovethememe.core.conceptknife.SharedDesktopRoomManager.getRemoteVisitorCount(host.getUUID()) == 1,
                "Severing riftA must NOT falsely skip or sever visitorB in riftB");

        ConceptKnifeDispatcher.severSpatialRift(level, host, riftB);
        h.assertTrue(vis2Sev.getDesktopWalkTicks() == 0 && visitor2.isAlive() && !visitor2.isInvisible() && riftB.isRemoved()
                        && com.abovethememe.core.conceptknife.SharedDesktopRoomManager.getRemoteVisitorCount(host.getUUID()) == 0,
                "Severing riftB must recall visitorB and clear room");

        AboveTheMemeMod.LOGGER.info("SHARED_DESKTOP_ROOM_PASS");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 160)
    public static void itemDissectionAndFluidityTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "FluidTester"));
        BlockPos basePos = h.absolutePos(new BlockPos(2, 2, 2));
        player.moveTo(basePos.getX() + 0.5, basePos.getY(), basePos.getZ() + 0.5);

        // 1. Ender Pearl atomic mechanics (teleport + recoil) + max_stack grafting
        ItemStack pearl = new ItemStack(Items.ENDER_PEARL);
        var pearlEntries = com.abovethememe.core.conceptknife.ItemMechanicInspector.collectItemEntries(pearl);
        h.assertTrue(pearlEntries.stream().anyMatch(e -> "pearl:teleport".equals(e.keyId())),
                "Ender Pearl must expose pearl:teleport");
        h.assertTrue(pearlEntries.stream().anyMatch(e -> "pearl:recoil".equals(e.keyId())),
                "Ender Pearl must expose pearl:recoil");
        ItemStack tpPaper = com.abovethememe.core.conceptknife.ItemMechanicInspector.severItemTrait(
                pearl, com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "pearl:teleport");
        ItemStack recoilPaper = com.abovethememe.core.conceptknife.ItemMechanicInspector.severItemTrait(
                pearl, com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "pearl:recoil");
        h.assertTrue(!tpPaper.isEmpty() && com.abovethememe.core.conceptknife.ItemMechanicInspector.isPearlTeleportSevered(pearl)
                        && !recoilPaper.isEmpty() && com.abovethememe.core.conceptknife.ItemMechanicInspector.isPearlRecoilSevered(pearl),
                "Severing pearl:teleport and pearl:recoil must mark tags on Ender Pearl");
        ItemStack bow = new ItemStack(Items.BOW);
        h.assertTrue(com.abovethememe.core.conceptknife.ConceptItemGrafting.graftTraitOntoItem(bow, tpPaper)
                        && com.abovethememe.core.conceptknife.ConceptItemGrafting.hasGraftedSkill(bow, "pearl:teleport"),
                "pearl:teleport must graft onto Bow cleanly");

        // 2. Water Bucket, Lava Bucket, Flint & Steel, BlockItem (TNT), Coal Fuel & MaxStack, Netherite FireResist
        h.assertTrue(com.abovethememe.core.conceptknife.ItemMechanicInspector.collectItemEntries(new ItemStack(Items.WATER_BUCKET))
                        .stream().anyMatch(e -> "block_flow:fluid_flow_water".equals(e.keyId())),
                "Water Bucket must expose Water Fluidity");
        h.assertTrue(com.abovethememe.core.conceptknife.ItemMechanicInspector.collectItemEntries(new ItemStack(Items.LAVA_BUCKET))
                        .stream().anyMatch(e -> "block_flow:fluid_flow_lava".equals(e.keyId())),
                "Lava Bucket must expose Lava Fluidity");
        h.assertTrue(com.abovethememe.core.conceptknife.ItemMechanicInspector.collectItemEntries(new ItemStack(Items.FLINT_AND_STEEL))
                        .stream().anyMatch(e -> "block_flow:fluid_flow_fire".equals(e.keyId())),
                "Flint and Steel must expose Fire Fluidity");
        h.assertTrue(com.abovethememe.core.conceptknife.ItemMechanicInspector.collectItemEntries(new ItemStack(Items.TNT))
                        .stream().anyMatch(e -> "block_special:tnt".equals(e.keyId())),
                "TNT BlockItem must expose block_special:tnt");

        ItemStack coal = new ItemStack(Items.COAL);
        var coalEntries = com.abovethememe.core.conceptknife.ItemMechanicInspector.collectItemEntries(coal);
        h.assertTrue(coalEntries.stream().anyMatch(e -> "item_prop:burn_time:1600".equals(e.keyId())),
                "Coal must expose burn_time:1600");
        h.assertTrue(coalEntries.stream().anyMatch(e -> "item_prop:max_stack:64".equals(e.keyId())),
                "Coal must expose max_stack:64");
        ItemStack fuelPaper = com.abovethememe.core.conceptknife.ItemMechanicInspector.severItemTrait(
                coal, com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 1600, "item_prop:burn_time:1600");
        ItemStack stack64Paper = com.abovethememe.core.conceptknife.ItemMechanicInspector.severItemTrait(
                coal, com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 64, "item_prop:max_stack:64");
        h.assertTrue(net.minecraftforge.common.ForgeHooks.getBurnTime(coal, net.minecraft.world.item.crafting.RecipeType.SMELTING) == 0,
                "Fuel-severed Coal must have 0 burn time");
        ItemStack stick = new ItemStack(Items.STICK);
        h.assertTrue(com.abovethememe.core.conceptknife.ConceptItemGrafting.graftTraitOntoItem(stick, fuelPaper)
                        && net.minecraftforge.common.ForgeHooks.getBurnTime(stick, net.minecraft.world.item.crafting.RecipeType.SMELTING) == 1600,
                "Stick grafted with Coal burn_time must provide 1600 ticks of furnace fuel");
        h.assertTrue(com.abovethememe.core.conceptknife.ConceptItemGrafting.graftTraitOntoItem(pearl, stack64Paper)
                        && pearl.getMaxStackSize() == 64,
                "Ender Pearl grafted with max_stack:64 must stack up to 64");

        ItemStack netherite = new ItemStack(Items.NETHERITE_SWORD);
        ItemStack fireResPaper = com.abovethememe.core.conceptknife.ItemMechanicInspector.severItemTrait(
                netherite, com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "item_prop:fire_resistant");
        h.assertTrue(!fireResPaper.isEmpty() && com.abovethememe.core.conceptknife.ItemMechanicInspector.isFireResistantSevered(netherite)
                        && com.abovethememe.core.conceptknife.ConceptItemGrafting.graftTraitOntoItem(stick, fireResPaper)
                        && com.abovethememe.core.conceptknife.ConceptItemGrafting.hasGraftedFireResistant(stick),
                "Fire resistance must transfer cleanly from Netherite Sword to Stick");
        ItemEntity severedNethEnt = new ItemEntity(level, basePos.getX() + 0.5, basePos.getY() + 0.5, basePos.getZ() + 0.5, netherite.copy());
        h.assertTrue(severedNethEnt.hurt(level.damageSources().lava(), 4.0f),
                "Fire-resistance-severed Netherite ItemEntity must actually take lava hurt damage!");
        severedNethEnt.discard();

        // 2b. Enchanted Golden Apple: individual food effects + always_eat + foil, ZERO bogus OOB frames, zero dupe
        ItemStack notchApple = new ItemStack(Items.ENCHANTED_GOLDEN_APPLE);
        var appleEntries = com.abovethememe.core.conceptknife.ItemMechanicInspector.collectItemEntries(notchApple);
        long foodEffectCount = appleEntries.stream().filter(e -> e.keyId() != null && e.keyId().startsWith("food_effect:")).count();
        h.assertTrue(foodEffectCount == 4
                        && appleEntries.stream().anyMatch(e -> "food_always_eat".equals(e.keyId()))
                        && appleEntries.stream().anyMatch(e -> "item_prop:foil".equals(e.keyId())),
                "Enchanted Golden Apple must expose 4 food effects, always_eat, and foil");
        h.assertTrue(appleEntries.stream().noneMatch(e -> e.keyId() != null && e.keyId().startsWith("frame:"))
                        && OobFrameConcept.detectExtractableFrameKey(notchApple).isEmpty(),
                "Vanilla items must NOT expose bogus OOB frames");
        ItemStack eff0Paper = com.abovethememe.core.conceptknife.ItemMechanicInspector.severItemTrait(
                notchApple, com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "food_effect:0");
        ItemStack foilPaper = com.abovethememe.core.conceptknife.ItemMechanicInspector.severItemTrait(
                notchApple, com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "item_prop:foil");
        h.assertTrue(!eff0Paper.isEmpty()
                        && OobFrameConcept.detectExtractableFrameKey(eff0Paper).isEmpty()
                        && com.abovethememe.core.conceptknife.ItemMechanicInspector.getSeveredFoodEffectIndices(notchApple).contains(0),
                "Severing food_effect:0 must record effect index 0 and paper must not expose extractable OOB frame");
        ItemStack remainingFoodPaper = com.abovethememe.core.conceptknife.ItemMechanicInspector.severItemTrait(
                notchApple, com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_FOOD, 0, "food");
        h.assertTrue(!remainingFoodPaper.isEmpty()
                        && remainingFoodPaper.getOrCreateTag().getList(JsonTraitPaperItem.TAG_ITEM_FOOD_EFFECTS, 10).size() == 3,
                "Food paper severed after food_effect:0 must skip already-severed effect (3 remaining, not 4)");
        h.assertTrue(!foilPaper.isEmpty() && !notchApple.hasFoil()
                        && com.abovethememe.core.conceptknife.ConceptItemGrafting.graftTraitOntoItem(stick, foilPaper)
                        && stick.hasFoil(),
                "Foil severing & grafting must remove Enchanted Apple glint and add glint to Stick");

        // Unbreakable paper must NOT overwrite Bedrock hardness on shift+right-click block
        ItemStack unbreakablePaper = JsonTraitPaperItem.createItemUnbreakablePaper("Pickaxe");
        BlockPos bedrockCheckPos = h.absolutePos(new BlockPos(1, 3, 4));
        level.setBlock(bedrockCheckPos, Blocks.BEDROCK.defaultBlockState(), 3);
        com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask(level, bedrockCheckPos);
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, unbreakablePaper.copy());
        var uoc = new net.minecraft.world.item.context.UseOnContext(
                player, InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(bedrockCheckPos),
                        net.minecraft.core.Direction.UP, bedrockCheckPos, false));
        unbreakablePaper.useOn(uoc);
        h.assertTrue(com.abovethememe.core.conceptknife.BlockMechanicManager.getGraft(level, bedrockCheckPos) == null,
                "KIND_ITEM_UNBREAKABLE must NOT graft TRAIT_BLOCK_HARDNESS onto Bedrock");
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // 3. World Water, Lava & Fire physical entries + severing + REAL water cushion + REAL Cold Fire + source-tracked Stone flow drain
        BlockPos waterPos = h.absolutePos(new BlockPos(1, 2, 1));
        BlockPos lavaPos = h.absolutePos(new BlockPos(2, 2, 3));
        BlockPos firePos = h.absolutePos(new BlockPos(3, 2, 1));
        BlockPos baseFloor = firePos.below();
        com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask(level, waterPos);
        com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask(level, lavaPos);
        com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask(level, firePos);
        BlockPos lavaPos2 = lavaPos.east();
        com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask(level, lavaPos2);
        level.setBlock(baseFloor, net.minecraft.world.level.block.Blocks.NETHERRACK.defaultBlockState(), 3);
        level.setBlock(waterPos, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 3);
        level.setBlock(lavaPos, net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState(), 3);
        level.setBlock(lavaPos2, net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState(), 3);
        level.setBlock(firePos, net.minecraft.world.level.block.Blocks.FIRE.defaultBlockState(), 3);

        var waterEntries = com.abovethememe.core.conceptknife.BlockMechanicManager.collectBlockEntries(level, waterPos);
        var lavaEntries = com.abovethememe.core.conceptknife.BlockMechanicManager.collectBlockEntries(level, lavaPos);
        var fireEntries = com.abovethememe.core.conceptknife.BlockMechanicManager.collectBlockEntries(level, firePos);
        h.assertTrue(waterEntries.stream().anyMatch(e -> e.traitBit() == com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_FLOW)
                        && waterEntries.stream().anyMatch(e -> e.traitBit() == com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_WATER_CUSHION)
                        && waterEntries.stream().anyMatch(e -> e.traitBit() == com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_WATER_EXTINGUISH),
                "World Water must expose FLOW, WATER_CUSHION, and WATER_EXTINGUISH");
        h.assertTrue(lavaEntries.stream().anyMatch(e -> e.traitBit() == com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_FLOW)
                        && lavaEntries.stream().anyMatch(e -> e.traitBit() == com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_BURN)
                        && lavaEntries.stream().anyMatch(e -> e.traitBit() == com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_LAVA_DESTROY_ITEMS),
                "World Lava must expose FLOW, BURN, and LAVA_DESTROY_ITEMS");
        h.assertTrue(fireEntries.stream().anyMatch(e -> e.traitBit() == com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_FLOW)
                        && fireEntries.stream().anyMatch(e -> e.traitBit() == com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_BURN),
                "World Fire must expose FLOW and BURN");

        boolean severedWater = com.abovethememe.core.conceptknife.BlockMechanicManager.severBlockTrait(
                level, waterPos, com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_FLOW, "fluid_flow_water", player);
        boolean severedWaterCushion = com.abovethememe.core.conceptknife.BlockMechanicManager.severBlockTrait(
                level, waterPos, com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_WATER_CUSHION, "water_cushion", player);
        boolean severedFire = com.abovethememe.core.conceptknife.BlockMechanicManager.severBlockTrait(
                level, firePos, com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_FLOW, "fluid_flow_fire", player);
        boolean severedFireBurn = com.abovethememe.core.conceptknife.BlockMechanicManager.severBlockTrait(
                level, firePos, com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_BURN, "fire_burn", player);
        boolean severedLavaBurn = com.abovethememe.core.conceptknife.BlockMechanicManager.severBlockTrait(
                level, lavaPos, com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_BURN, "lava_burn", player);
        boolean severedLavaFlow = com.abovethememe.core.conceptknife.BlockMechanicManager.severBlockTrait(
                level, lavaPos, com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_FLOW, "fluid_flow_lava", player);
        h.assertTrue(severedWater && severedWaterCushion && severedFire && severedFireBurn && severedLavaBurn && severedLavaFlow,
                "Severing fluid traits must succeed");
        h.assertTrue(com.abovethememe.core.conceptknife.BlockMechanicManager.hasFlag(level, lavaPos2,
                        com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_FLOW | com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_BURN),
                "Connected Lava pool must inherit BFS-propagated BLOCK_FLOW and BLOCK_BURN flags");

        // Verify REAL shift+right-click block grafting of KIND_BLOCK_TRAIT papers (fluid_flow_lava onto Stone + lava_burn onto shallow Water)
        BlockPos lavaGraftStone = h.absolutePos(new BlockPos(4, 2, 4));
        com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask(level, lavaGraftStone);
        level.setBlock(lavaGraftStone, Blocks.STONE.defaultBlockState(), 3);
        ItemStack lavaFlowPaper = JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "fluid_flow_lava", "岩浆");
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, lavaFlowPaper);
        var lavaUoc = new net.minecraft.world.item.context.UseOnContext(
                player, InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(lavaGraftStone),
                        net.minecraft.core.Direction.UP, lavaGraftStone, false));
        h.assertTrue(lavaFlowPaper.useOn(lavaUoc).consumesAction()
                        && com.abovethememe.core.conceptknife.BlockMechanicManager.hasGraftFlag(level, lavaGraftStone,
                        com.abovethememe.core.conceptknife.BlockMechanicManager.GRAFT_FLOW_LAVA),
                "Shift+RClick with KIND_BLOCK_TRAIT fluid_flow_lava paper MUST graft GRAFT_FLOW_LAVA onto Stone!");
        level.setBlock(lavaGraftStone, Blocks.AIR.defaultBlockState(), 3);
        com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask(level, lavaGraftStone);

        // Shallow water boiling-water graft test (player looks directly into shallow water above stone floor)
        BlockPos shallowFloor = waterPos.below();
        player.moveTo(waterPos.getX() + 0.5, waterPos.getY() + 1.8, waterPos.getZ() + 0.5, 0.0f, 90.0f);
        ItemStack lavaBurnPaper = JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "lava_burn", "岩浆");
        player.setItemInHand(InteractionHand.MAIN_HAND, lavaBurnPaper);
        var shallowUoc = new net.minecraft.world.item.context.UseOnContext(
                player, InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(shallowFloor),
                        net.minecraft.core.Direction.UP, shallowFloor, false));
        h.assertTrue(lavaBurnPaper.useOn(shallowUoc).consumesAction()
                        && com.abovethememe.core.conceptknife.BlockMechanicManager.hasGraftFlag(level, waterPos,
                        com.abovethememe.core.conceptknife.BlockMechanicManager.GRAFT_BURN),
                "Shift+RClick aiming at shallow Water with lava_burn paper must graft GRAFT_BURN onto Water, not floor!");
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // Verify direct Mob pasting WITHOUT sneaking (interactLivingEntity)
        Zombie directMob = new Zombie(EntityType.ZOMBIE, level);
        directMob.moveTo(basePos.getX() + 0.5, basePos.getY(), basePos.getZ() + 0.5);
        level.addFreshEntity(directMob);
        ItemStack mobPaper = JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "lava_burn", "岩浆");
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, mobPaper);
        h.assertTrue(mobPaper.interactLivingEntity(player, directMob, InteractionHand.MAIN_HAND).consumesAction()
                        && SeveredCapabilityProvider.get(directMob).map(c -> c.hasBorrowedBlockSpecial("lava_burn")).orElse(false),
                "Right-clicking Mob directly without sneaking must graft lava_burn onto the Mob!");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        directMob.discard();

        // Verify REAL water fall-cushion severing: entering severed water with fallDistance=10 preserves fallDistance
        Zombie fallZombie = new Zombie(EntityType.ZOMBIE, level);
        fallZombie.moveTo(waterPos.getX() + 0.5, waterPos.getY() + 0.1, waterPos.getZ() + 0.5);
        fallZombie.fallDistance = 10.0f;
        fallZombie.tick();
        h.assertTrue(fallZombie.fallDistance > 5.0f,
                "Water with BLOCK_WATER_CUSHION severed must preserve fallDistance on entry! got=" + fallZombie.fallDistance);
        fallZombie.discard();

        // Verify REAL Cold Fire: neither LivingEntity nor ItemEntity burns or takes fire damage
        Zombie coldFireZombie = new Zombie(EntityType.ZOMBIE, level);
        coldFireZombie.moveTo(firePos.getX() + 0.5, firePos.getY() + 0.1, firePos.getZ() + 0.5);
        ItemEntity coldFireItem = new ItemEntity(level, firePos.getX() + 0.5, firePos.getY() + 0.2, firePos.getZ() + 0.5, new ItemStack(Items.STICK));
        level.getBlockState(firePos).entityInside(level, firePos, coldFireZombie);
        level.getBlockState(firePos).entityInside(level, firePos, coldFireItem);
        h.assertTrue(!coldFireZombie.isOnFire() && coldFireZombie.getHealth() >= coldFireZombie.getMaxHealth() && coldFireItem.isAlive(),
                "Cold Fire (BLOCK_BURN severed) must not ignite LivingEntity or destroy ItemEntity!");
        coldFireZombie.discard();
        coldFireItem.discard();

        // 4. Graft Water Fluidity onto Stone -> spreads downward -> lands on platform & spreads horizontally -> pushes ItemEntity downstream -> explosion drops 0 -> break source -> drain
        BlockPos stonePos = h.absolutePos(new BlockPos(5, 3, 5));
        BlockPos belowStone = stonePos.below();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos trayFloor = belowStone.offset(dx, -1, dz);
                BlockPos trayAir = belowStone.offset(dx, 0, dz);
                com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask(level, trayFloor);
                com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask(level, trayAir);
                level.setBlock(trayFloor, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                level.setBlock(trayAir, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
        }
        com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask(level, stonePos);
        level.setBlock(stonePos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
        com.abovethememe.core.conceptknife.BlockMechanicManager.applyBlockGraft(
                level, stonePos,
                com.abovethememe.core.conceptknife.BlockMechanicManager.GRAFT_FLOW_WATER
                        | com.abovethememe.core.conceptknife.BlockMechanicManager.GRAFT_NO_COLLISION,
                1.5f, 0, "", 8);
        com.abovethememe.core.conceptknife.BlockMechanicManager.seedFlowSteps(level, stonePos, 8);

        h.runAfterDelay(26, () -> {
            h.assertTrue(level.getBlockState(belowStone).is(net.minecraft.world.level.block.Blocks.STONE)
                            && com.abovethememe.core.conceptknife.BlockMechanicManager.hasFlag(level, belowStone,
                            com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_FLOW_CLONE),
                    "Stone grafted with Water Fluidity must flow downward with BLOCK_FLOW_CLONE");
            int horizClones = 0;
            for (var d : new net.minecraft.core.Direction[]{
                    net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.SOUTH,
                    net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.WEST}) {
                BlockPos hp = belowStone.relative(d);
                if (level.getBlockState(hp).is(Blocks.STONE)
                        && com.abovethememe.core.conceptknife.BlockMechanicManager.hasFlag(level, hp,
                        com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_FLOW_CLONE)
                        && com.abovethememe.core.conceptknife.BlockMechanicManager.getFlowLevel(level, hp) < 8) {
                    horizClones++;
                }
            }
            h.assertTrue(horizClones >= 3,
                    "Water-liquefied Stone must spread horizontally with sloped flowLevel < 8! clones=" + horizClones);

            BlockPos eastCell = belowStone.east();
            var flowVec = com.abovethememe.core.conceptknife.BlockMechanicManager.computeFlowVector(
                    level, eastCell, com.abovethememe.core.conceptknife.BlockMechanicManager.GRAFT_FLOW_WATER);
            h.assertTrue(flowVec.x > 0.5,
                    "East flowing Stone cell must produce eastward current vector, got=" + flowVec);

            ItemEntity streamItem = new ItemEntity(level,
                    eastCell.getX() + 0.5, eastCell.getY() + 0.25, eastCell.getZ() + 0.5,
                    new ItemStack(Items.APPLE));
            level.addFreshEntity(streamItem);
            double startX = streamItem.getX();

            // Anti-dupe check: explosion detonate on a flow clone must remove it with 0 drops
            var expList = new ArrayList<BlockPos>();
            expList.add(belowStone);
            var explosion = new net.minecraft.world.level.Explosion(
                    level, null, belowStone.getX(), belowStone.getY(), belowStone.getZ(),
                    2.0f, false, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY, expList);
            MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.ExplosionEvent.Detonate(level, explosion, new ArrayList<>()));
            h.assertTrue(explosion.getToBlow().isEmpty() && level.getBlockState(belowStone).isAir(),
                    "Explosion must clear BLOCK_FLOW_CLONE without adding it to explosion drops!");

            // Regrow/verify remaining clone drain when source is removed: re-clone into belowStone then break stonePos
            com.abovethememe.core.conceptknife.BlockMechanicManager.seedFlowSteps(level, stonePos, 2);
            h.runAfterDelay(15, () -> {
                h.assertTrue(streamItem.getX() > startX + 0.05 || streamItem.getDeltaMovement().x > 0.01,
                        "Flowing Stone current must push dropped ItemEntity downstream! startX=" + startX
                                + " nowX=" + streamItem.getX() + " vx=" + streamItem.getDeltaMovement().x);
                streamItem.discard();
                h.assertTrue(level.getBlockState(belowStone).is(net.minecraft.world.level.block.Blocks.STONE)
                                && com.abovethememe.core.conceptknife.BlockMechanicManager.hasFlag(level, belowStone,
                                com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_FLOW_CLONE),
                        "Stone source should re-flow downward after explosion cleared clone; below="
                                + level.getBlockState(belowStone) + " belowMask="
                                + com.abovethememe.core.conceptknife.BlockMechanicManager.getMask(level, belowStone)
                                + " stoneGraft=" + com.abovethememe.core.conceptknife.BlockMechanicManager.getGraft(level, stonePos));
                level.setBlock(stonePos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask(level, stonePos);
                h.runAfterDelay(15, () -> {
                    h.assertTrue(level.getBlockState(belowStone).isAir(),
                            "Flow clone must automatically drain when its source block is removed");
                    AboveTheMemeMod.LOGGER.info("ITEM_DISSECTION_AND_FLUIDITY_PASS");
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = "arena", timeoutTicks = 120)
    public static void authenticCreatureTraitsSeverAndGraftTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        BlockPos base = h.absolutePos(new BlockPos(3, 2, 3));
        level.setDayTime(1000L);
        level.setWeatherParameters(6000, 0, false, false);
        level.setRainLevel(0.0f);
        level.setThunderLevel(0.0f);
        level.updateSkyBrightness();

        // 1. Zombie Undead Sunburn sever & graft onto Pig
        Zombie zombie = new Zombie(EntityType.ZOMBIE, level);
        zombie.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        level.addFreshEntity(zombie);
        var zCap = SeveredCapabilityProvider.get(zombie).orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.detectBioPassives(zombie).contains(NativeMobMechanicEngine.BIO_UNDEAD_SUNBURN),
                "Zombie must expose BIO_UNDEAD_SUNBURN");
        h.assertTrue(ModMechanicInspector.severBioPassive(level, zombie, zCap, NativeMobMechanicEngine.BIO_UNDEAD_SUNBURN, player),
                "Severing BIO_UNDEAD_SUNBURN must succeed");
        boolean sunBurnTick = false;
        try {
            var m = Mob.class.getDeclaredMethod("isSunBurnTick");
            m.setAccessible(true);
            sunBurnTick = (boolean) m.invoke(zombie);
        } catch (Throwable ignored) {
        }
        h.assertTrue(!sunBurnTick, "Sunburn-severed Zombie must return false from isSunBurnTick()");
        zombie.discard();

        var pig = EntityType.PIG.create(level);
        h.assertTrue(pig != null, "Failed to create Pig");
        pig.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        level.addFreshEntity(pig);
        ItemStack sunburnPaper = JsonTraitPaperItem.createBioPassivePaper(NativeMobMechanicEngine.BIO_UNDEAD_SUNBURN, "僵尸");
        player.setItemInHand(InteractionHand.MAIN_HAND, sunburnPaper);
        sunburnPaper.interactLivingEntity(player, pig, InteractionHand.MAIN_HAND);
        pig.tickCount = 19;
        pig.setId(1);
        pig.tick();
        BlockPos pigEyeBp = BlockPos.containing(pig.getX(), pig.getEyeY(), pig.getZ());
        h.assertTrue(pig.isOnFire(),
                "Pig grafted with BIO_UNDEAD_SUNBURN must catch fire in daylight! "
                        + "isDay=" + level.isDay()
                        + " skyDarken=" + level.getSkyDarken()
                        + " rain=" + level.isRaining()
                        + " canSeeSky=" + level.canSeeSky(pigEyeBp)
                        + " hasBio=" + NativeMobMechanicEngine.hasBioPassiveOrGrafted(pig, NativeMobMechanicEngine.BIO_UNDEAD_SUNBURN)
                        + " fireImmune=" + pig.fireImmune()
                        + " tickCount=" + pig.tickCount
                        + " id=" + pig.getId());
        pig.discard();

        // 2. Enderman Water Sensitivity & Arrow Dodge sever
        EnderMan enderman = new EnderMan(EntityType.ENDERMAN, level);
        enderman.moveTo(base.getX() + 1.5, base.getY(), base.getZ() + 1.5);
        level.addFreshEntity(enderman);
        var emCap = SeveredCapabilityProvider.get(enderman).orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.detectBioPassives(enderman).contains(NativeMobMechanicEngine.BIO_WATER_SENSITIVE),
                "Enderman must expose BIO_WATER_SENSITIVE");
        ModMechanicInspector.severBioPassive(level, enderman, emCap, NativeMobMechanicEngine.BIO_WATER_SENSITIVE, player);
        ModMechanicInspector.severBioPassive(level, enderman, emCap, NativeMobMechanicEngine.BIO_ARROW_DODGE, player);
        float emHpBefore = enderman.getHealth();
        net.minecraft.world.entity.projectile.Arrow arrow = new net.minecraft.world.entity.projectile.Arrow(level, player);
        h.assertTrue(enderman.hurt(level.damageSources().arrow(arrow, player), 6.0f) && enderman.getHealth() < emHpBefore,
                "Arrow-dodge-severed Enderman must take real arrow damage!");
        arrow.discard();
        enderman.discard();

        // 3. Creeper Blast sever -> ignite() & explode blocked
        var creeper = EntityType.CREEPER.create(level);
        h.assertTrue(creeper != null, "Failed to create Creeper");
        creeper.moveTo(base.getX() + 2.5, base.getY(), base.getZ() + 1.5);
        level.addFreshEntity(creeper);
        var crCap = SeveredCapabilityProvider.get(creeper).orElseThrow();
        String crSkill = NativeMobMechanicEngine.detectNativeActiveSkill(creeper);
        ModMechanicInspector.severNativeActiveSkill(level, creeper, crCap, crSkill, player);
        creeper.ignite();
        h.assertTrue(!creeper.isIgnited() && creeper.isAlive(), "Blast-severed Creeper must NOT ignite!");
        creeper.discard();

        // 4. Spider Wall Climb sever -> isClimbing() forced false
        Spider spider = new Spider(EntityType.SPIDER, level);
        spider.moveTo(base.getX() + 3.5, base.getY(), base.getZ() + 1.5);
        level.addFreshEntity(spider);
        var spCap = SeveredCapabilityProvider.get(spider).orElseThrow();
        ModMechanicInspector.severBioPassive(level, spider, spCap, NativeMobMechanicEngine.BIO_WALL_CLIMB, player);
        spider.setClimbing(true);
        h.assertTrue(!spider.isClimbing(), "Climb-severed Spider must return false from isClimbing()!");
        spider.discard();

        // 5. Slime Split sever (no baby slimes) & graft onto Zombie (spawns 2 baby clones on death)
        var bigSlime = EntityType.SLIME.create(level);
        h.assertTrue(bigSlime != null, "Failed to create Slime");
        bigSlime.setSize(4, true);
        BlockPos slimeSpot = h.absolutePos(new BlockPos(1, 2, 5));
        bigSlime.moveTo(slimeSpot.getX() + 0.5, slimeSpot.getY(), slimeSpot.getZ() + 0.5);
        level.addFreshEntity(bigSlime);
        var slCap = SeveredCapabilityProvider.get(bigSlime).orElseThrow();
        ModMechanicInspector.severBioPassive(level, bigSlime, slCap, NativeMobMechanicEngine.BIO_SLIME_SPLIT, player);
        bigSlime.setHealth(0.0f);
        bigSlime.die(level.damageSources().playerAttack(player));
        bigSlime.remove(Entity.RemovalReason.KILLED);
        int spawnedSlimes = level.getEntitiesOfClass(net.minecraft.world.entity.monster.Slime.class,
                new AABB(slimeSpot).inflate(4.0)).size();
        h.assertTrue(spawnedSlimes == 0, "Split-severed Slime must NOT spawn baby slimes on death! got=" + spawnedSlimes);

        BlockPos zSplitSpot = h.absolutePos(new BlockPos(6, 2, 5));
        Zombie splitZombie = new Zombie(EntityType.ZOMBIE, level);
        splitZombie.moveTo(zSplitSpot.getX() + 0.5, zSplitSpot.getY(), zSplitSpot.getZ() + 0.5);
        level.addFreshEntity(splitZombie);
        ItemStack splitPaper = JsonTraitPaperItem.createBioPassivePaper(NativeMobMechanicEngine.BIO_SLIME_SPLIT, "史莱姆");
        player.setItemInHand(InteractionHand.MAIN_HAND, splitPaper);
        splitPaper.interactLivingEntity(player, splitZombie, InteractionHand.MAIN_HAND);
        splitZombie.die(level.damageSources().playerAttack(player));
        splitZombie.discard();
        var childZombies = level.getEntitiesOfClass(Zombie.class, new AABB(zSplitSpot).inflate(4.0),
                z -> z != splitZombie && z.isBaby());
        h.assertTrue(childZombies.size() == 2, "Zombie grafted with BIO_SLIME_SPLIT must split into 2 mini clones! got=" + childZombies.size());
        childZombies.forEach(Entity::discard);

        // 6. Sheep Wool sever -> sheared=true, ate() blocked
        var sheep = EntityType.SHEEP.create(level);
        h.assertTrue(sheep != null, "Failed to create Sheep");
        sheep.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 3.5);
        level.addFreshEntity(sheep);
        var shCap = SeveredCapabilityProvider.get(sheep).orElseThrow();
        ModMechanicInspector.severBioPassive(level, sheep, shCap, NativeMobMechanicEngine.BIO_SHEEP_WOOL, player);
        sheep.ate();
        h.assertTrue(sheep.isSheared() && !sheep.readyForShearing(),
                "Wool-severed Sheep must remain sheared even after ate() and refuse shearing!");
        sheep.discard();

        // 7. Cat Repel graft onto Villager -> Creeper loses target
        var villager = EntityType.VILLAGER.create(level);
        var scaredCreeper = EntityType.CREEPER.create(level);
        h.assertTrue(villager != null && scaredCreeper != null, "Failed to create Villager/Creeper");
        villager.moveTo(base.getX() + 2.5, base.getY(), base.getZ() + 3.5);
        scaredCreeper.moveTo(base.getX() + 4.5, base.getY(), base.getZ() + 3.5);
        level.addFreshEntity(villager);
        level.addFreshEntity(scaredCreeper);
        ItemStack catPaper = JsonTraitPaperItem.createBioPassivePaper(NativeMobMechanicEngine.BIO_CAT_REPEL, "猫");
        player.setItemInHand(InteractionHand.MAIN_HAND, catPaper);
        catPaper.interactLivingEntity(player, villager, InteractionHand.MAIN_HAND);
        scaredCreeper.setTarget(villager);
        villager.tickCount = 9;
        villager.setId(1);
        villager.tick();
        h.assertTrue(scaredCreeper.getTarget() == null,
                "Villager grafted with BIO_CAT_REPEL must scare away targeting Creepers!");
        villager.discard();
        scaredCreeper.discard();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // 8. BIO_CAT_REPEL severing -> Creeper AvoidEntityGoal ignores severed Cat
        var calmCat = EntityType.CAT.create(level);
        var braveCreeper = EntityType.CREEPER.create(level);
        h.assertTrue(calmCat != null && braveCreeper != null, "Failed to create Cat/Creeper");
        calmCat.moveTo(base.getX() + 1.5, base.getY(), base.getZ() + 4.5);
        braveCreeper.moveTo(base.getX() + 3.0, base.getY(), base.getZ() + 4.5);
        level.addFreshEntity(calmCat);
        level.addFreshEntity(braveCreeper);
        var catCap = SeveredCapabilityProvider.get(calmCat).orElseThrow();
        ModMechanicInspector.severBioPassive(level, calmCat, catCap, NativeMobMechanicEngine.BIO_CAT_REPEL, player);
        boolean creeperFledSeveredCat = false;
        for (var wg : braveCreeper.goalSelector.getAvailableGoals()) {
            if (wg.getGoal() instanceof net.minecraft.world.entity.ai.goal.AvoidEntityGoal<?> && wg.getGoal().canUse()) {
                creeperFledSeveredCat = true;
                break;
            }
        }
        h.assertTrue(!creeperFledSeveredCat, "Creeper AvoidEntityGoal must ignore Cats with BIO_CAT_REPEL severed!");
        calmCat.discard();
        braveCreeper.discard();

        // 9. BIO_AQUATIC severing on Squid -> loses water breath & drains air underwater
        BlockPos waterSpot = base.offset(5, 0, 5);
        level.setBlock(waterSpot, Blocks.WATER.defaultBlockState(), 3);
        var squid = EntityType.SQUID.create(level);
        h.assertTrue(squid != null, "Failed to create Squid");
        squid.moveTo(waterSpot.getX() + 0.5, waterSpot.getY() + 0.1, waterSpot.getZ() + 0.5);
        level.addFreshEntity(squid);
        var sqCap = SeveredCapabilityProvider.get(squid).orElseThrow();
        ModMechanicInspector.severBioPassive(level, squid, sqCap, NativeMobMechanicEngine.BIO_AQUATIC, player);
        for (int t = 0; t < 8; t++) {
            squid.tick();
        }
        h.assertTrue(squid.getAirSupply() < 300,
                "Aquatic-severed Squid must drain air underwater instead of refilling to 300, air=" + squid.getAirSupply());
        squid.discard();
        level.setBlock(waterSpot, Blocks.AIR.defaultBlockState(), 3);

        // 10. BIO_ZOMBIE_INFECT severing must NOT break unrelated LivingConversionEvent nearby
        Zombie peacefulZombie = new Zombie(EntityType.ZOMBIE, level);
        Zombie unrelatedZombie = new Zombie(EntityType.ZOMBIE, level);
        peacefulZombie.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 5.5);
        unrelatedZombie.moveTo(base.getX() + 1.5, base.getY(), base.getZ() + 5.5);
        level.addFreshEntity(peacefulZombie);
        level.addFreshEntity(unrelatedZombie);
        ModMechanicInspector.severBioPassive(level, peacefulZombie,
                SeveredCapabilityProvider.get(peacefulZombie).orElseThrow(),
                NativeMobMechanicEngine.BIO_ZOMBIE_INFECT, player);
        var convEvt = new net.minecraftforge.event.entity.living.LivingConversionEvent.Pre(
                unrelatedZombie, EntityType.DROWNED, timer -> {});
        MinecraftForge.EVENT_BUS.post(convEvt);
        h.assertTrue(!convEvt.isCanceled(),
                "Severed BIO_ZOMBIE_INFECT must NOT block unrelated mob conversions nearby!");
        peacefulZombie.discard();
        unrelatedZombie.discard();

        AboveTheMemeMod.LOGGER.info("AUTHENTIC_CREATURE_TRAITS_PASS");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 120)
    public static void livingLiquefactionPhysicsAndBucketTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        BlockPos base = h.absolutePos(new BlockPos(2, 2, 2));

        // 1. Water liquefaction on Pig -> flat puddle hitbox + fall immunity
        var pig = EntityType.PIG.create(level);
        h.assertTrue(pig != null, "Failed to create Pig for liquefaction test");
        pig.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        level.addFreshEntity(pig);
        h.assertTrue(pig.getBbHeight() >= 0.75f, "Fresh Pig height must be normal upright >= 0.75f");

        ItemStack waterPaper = JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "fluid_flow_water", "水", "minecraft:water", 0.0f, 0);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, pig, waterPaper);
        h.assertTrue(LivingLiquefactionHandler.isActivelyLiquefied(pig), "Pig must become actively liquefied");
        h.assertTrue(pig.getBbHeight() <= 0.35f,
                "Water-liquefied Pig must have flat liquid hitbox <= 0.35f, got=" + pig.getBbHeight());

        LivingFallEvent fallEvt = new LivingFallEvent(pig, 12.0f, 1.0f);
        MinecraftForge.EVENT_BUS.post(fallEvt);
        h.assertTrue(fallEvt.isCanceled() || fallEvt.getDamageMultiplier() == 0.0f,
                "Water-liquefied Pig must be immune to fall damage");

        // 2. Scoop liquefied Pig into Water Bucket & pour back out
        ItemStack scooped = LivingLiquefactionHandler.tryScoopLiquefiedMob(level, pig, player);
        h.assertTrue(!scooped.isEmpty() && scooped.is(Items.WATER_BUCKET) && !pig.isAlive(),
                "Scooping water-liquefied Pig must return a filled Water Bucket and discard original mob");
        h.assertTrue("minecraft:pig".equals(scooped.getOrCreateTag().getString(LivingLiquefactionHandler.TAG_LIQUID_MOB_ID)),
                "Scooped bucket must store minecraft:pig entity id");

        Mob poured = LivingLiquefactionHandler.tryPourLiquefiedMob(level, scooped,
                net.minecraft.world.phys.Vec3.atBottomCenterOf(base.offset(2, 0, 0)), player);
        h.assertTrue(poured != null && poured.isAlive() && poured.getType() == EntityType.PIG,
                "Pouring bucket must respawn the Pig");
        h.assertTrue(LivingLiquefactionHandler.isActivelyLiquefied(poured) && poured.getBbHeight() <= 0.35f,
                "Poured Pig must retain flat liquid state, got height=" + (poured == null ? -1f : poured.getBbHeight()));

        // 3. Severing fluid_flow_water back off restores upright hitbox
        ConceptKnifeDispatcher.severBorrowedTrait(level, player, poured, "block_sp:fluid_flow_water");
        h.assertTrue(!LivingLiquefactionHandler.isActivelyLiquefied(poured) && poured.getBbHeight() >= 0.75f,
                "Severing fluid_flow_water must restore upright Pig hitbox >= 0.75f, got=" + poured.getBbHeight());
        poured.discard();

        // 4. Lava liquefaction on Zombie + touching Water solidifies upright in Obsidian crust
        Zombie lavaZombie = new Zombie(EntityType.ZOMBIE, level);
        BlockPos lavaSpot = base.offset(4, 0, 2);
        lavaZombie.moveTo(lavaSpot.getX() + 0.5, lavaSpot.getY(), lavaSpot.getZ() + 0.5);
        level.addFreshEntity(lavaZombie);
        ItemStack lavaPaper = JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "fluid_flow_lava", "岩浆", "minecraft:lava", 0.0f, 0);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, lavaZombie, lavaPaper);
        h.assertTrue(LivingLiquefactionHandler.isActivelyLiquefied(lavaZombie) && lavaZombie.getBbHeight() <= 0.35f,
                "Lava-liquefied Zombie must flatten to <= 0.35f, got=" + lavaZombie.getBbHeight());

        level.setBlock(lavaSpot, Blocks.WATER.defaultBlockState(), 3);
        lavaZombie.tick();
        lavaZombie.tick();
        var zCap = SeveredCapabilityProvider.get(lavaZombie).orElseThrow();
        h.assertTrue(zCap.getLiquidSolidifyTicks() > 0 && lavaZombie.getBbHeight() >= 1.5f,
                "Lava-liquefied Zombie touching water must solidify upright (solidifyTicks="
                        + zCap.getLiquidSolidifyTicks() + ", height=" + lavaZombie.getBbHeight() + ")");
        // Severing fluid_flow_lava while solidified resets liquidSolidifyTicks cleanly
        ConceptKnifeDispatcher.severBorrowedTrait(level, player, lavaZombie, "block_sp:fluid_flow_lava");
        h.assertTrue(zCap.getLiquidSolidifyTicks() == 0,
                "Severing fluid_flow_lava must clear liquidSolidifyTicks back to 0");
        lavaZombie.discard();
        level.setBlock(lavaSpot, Blocks.AIR.defaultBlockState(), 3);

        // 5. Furnace fuel burn time & nested bucket-in-mob NBT bomb protection
        Zombie dryLavaMob = new Zombie(EntityType.ZOMBIE, level);
        dryLavaMob.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 4.5);
        level.addFreshEntity(dryLavaMob);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, dryLavaMob, lavaPaper);
        ItemStack lavaBucket = LivingLiquefactionHandler.tryScoopLiquefiedMob(level, dryLavaMob, player);
        h.assertTrue(!lavaBucket.isEmpty() && lavaBucket.is(Items.LAVA_BUCKET), "Expected scooped lava mob bucket");
        int fuelBurn = net.minecraftforge.event.ForgeEventFactory.getItemBurnTime(
                lavaBucket, 20000, net.minecraft.world.item.crafting.RecipeType.SMELTING);
        h.assertTrue(fuelBurn == 0,
                "Scooped lava mob bucket must have 0 furnace fuel burn time, got=" + fuelBurn);

        Zombie nestedHolder = new Zombie(EntityType.ZOMBIE, level);
        nestedHolder.moveTo(base.getX() + 2.5, base.getY(), base.getZ() + 4.5);
        level.addFreshEntity(nestedHolder);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, nestedHolder, waterPaper);
        nestedHolder.setItemInHand(InteractionHand.MAIN_HAND, lavaBucket);
        ItemStack rejectedNested = LivingLiquefactionHandler.tryScoopLiquefiedMob(level, nestedHolder, player);
        h.assertTrue(rejectedNested.isEmpty(),
                "Scooping a mob carrying another liquid-mob bucket must be rejected to prevent NBT bomb!");
        nestedHolder.discard();

        AboveTheMemeMod.LOGGER.info("LIVING_LIQUEFACTION_PHYSICS_PASS");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 120)
    public static void blockPhysicsFiveTraitsTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        player.getInventory().clearContent();
        BlockPos base = h.absolutePos(new BlockPos(2, 3, 2));

        // #1 Gravity: sever Sand gravity -> floats when air is below; graft onto Stone -> spawns FallingBlockEntity
        BlockPos sandPos = base.offset(0, 2, 0);
        BlockMechanicManager.clearBlockMask(level, sandPos);
        BlockMechanicManager.clearBlockMask(level, sandPos.below());
        level.setBlock(sandPos, Blocks.SAND.defaultBlockState(), 3);
        level.setBlock(sandPos.below(), Blocks.AIR.defaultBlockState(), 3);
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, sandPos, BlockMechanicManager.BLOCK_GRAVITY, "gravity:sand", player),
                "Failed to sever Sand gravity");
        level.getBlockState(sandPos).tick(level, sandPos, level.random);
        h.assertTrue(level.getBlockState(sandPos).is(Blocks.SAND),
                "Sand with severed gravity must stay floating instead of falling");

        BlockPos stoneGravPos = base.offset(3, 2, 0);
        level.setBlock(stoneGravPos, Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(stoneGravPos.below(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(stoneGravPos.below(2), Blocks.BEDROCK.defaultBlockState(), 3);
        BlockMechanicManager.setBlockGravityKind(level, stoneGravPos, "anvil");
        BlockMechanicManager.applyBlockGraft(level, stoneGravPos, BlockMechanicManager.GRAFT_GRAVITY, 1.5f, 0);
        boolean fell = BlockPhysicsTraitHandler.tryTriggerGraftedGravityAt(level, stoneGravPos);
        h.assertTrue(fell && level.getBlockState(stoneGravPos).isAir(),
                "Grafting gravity onto Stone above air must spawn FallingBlockEntity and vacate original position");

        // #2 Bounce: sever SlimeBlock -> no bounce; graft GRAFT_BOUNCE onto Stone -> cancels fall + bounces; Pinball entity
        BlockPos slimePos = base.offset(0, 0, 3);
        BlockMechanicManager.clearBlockMask(level, slimePos);
        level.setBlock(slimePos, Blocks.SLIME_BLOCK.defaultBlockState(), 3);
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, slimePos, BlockMechanicManager.BLOCK_BOUNCE, "bounce_slime", player),
                "Failed to sever SlimeBlock bounce");
        var pigBounce = EntityType.PIG.create(level);
        h.assertTrue(pigBounce != null, "Expected Pig");
        pigBounce.moveTo(slimePos.getX() + 0.5, slimePos.getY() + 1.0, slimePos.getZ() + 0.5);
        pigBounce.setDeltaMovement(0.0, -0.8, 0.0);
        level.addFreshEntity(pigBounce);
        Blocks.SLIME_BLOCK.updateEntityAfterFallOn(level, pigBounce);
        h.assertTrue(pigBounce.getDeltaMovement().y <= 0.01,
                "SlimeBlock with severed bounce must not bounce entity upward, got vy=" + pigBounce.getDeltaMovement().y);

        BlockPos bounceStone = base.offset(2, 0, 3);
        level.setBlock(bounceStone, Blocks.STONE.defaultBlockState(), 3);
        BlockMechanicManager.applyBlockGraft(level, bounceStone, BlockMechanicManager.GRAFT_BOUNCE, 1.5f, 0);
        pigBounce.moveTo(bounceStone.getX() + 0.5, bounceStone.getY() + 1.0, bounceStone.getZ() + 0.5);
        pigBounce.setOnGround(true);
        LivingFallEvent bounceFall = new LivingFallEvent(pigBounce, 12.0f, 1.0f);
        MinecraftForge.EVENT_BUS.post(bounceFall);
        h.assertTrue(bounceFall.isCanceled() && pigBounce.getDeltaMovement().y > 0.45,
                "Stone with grafted bounce must cancel fall damage and launch entity upward");

        ItemStack bouncePaper = JsonTraitPaperItem.createGenericConceptPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "bounce_slime", "弹跳", "minecraft:slime_block");
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, pigBounce, bouncePaper);
        pigBounce.hurt(level.damageSources().playerAttack(player), 1.0f);
        h.assertTrue(pigBounce.getPersistentData().getInt(BlockPhysicsTraitHandler.TAG_PINBALL_BOUNCES) > 0,
                "Pinball entity hurt must activate pinball bounce countdown");
        pigBounce.discard();

        // #3 Slippery & Sticky: sever BlueIce friction + graft slippery; sever Cobweb + graft sticky
        BlockPos icePos = base.offset(4, 0, 3);
        BlockMechanicManager.clearBlockMask(level, icePos);
        level.setBlock(icePos, Blocks.BLUE_ICE.defaultBlockState(), 3);
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, icePos, BlockMechanicManager.BLOCK_SLIPPERY, "slippery_ice", player),
                "Failed to sever BlueIce slippery trait");
        float severFric = BlockPhysicsTraitHandler.getEffectiveBlockFriction(
                Blocks.BLUE_ICE.defaultBlockState(), level, icePos, null, Blocks.BLUE_ICE.getFriction());
        h.assertTrue(Math.abs(severFric - 0.6f) < 0.01f,
                "BlueIce with severed slippery must revert friction to 0.6, got=" + severFric);

        BlockPos dirtPos = base.offset(5, 0, 3);
        level.setBlock(dirtPos, Blocks.DIRT.defaultBlockState(), 3);
        BlockMechanicManager.applyBlockGraft(level, dirtPos, BlockMechanicManager.GRAFT_SLIPPERY, 1.5f, 0);
        float graftFric = BlockPhysicsTraitHandler.getEffectiveBlockFriction(
                Blocks.DIRT.defaultBlockState(), level, dirtPos, null, Blocks.DIRT.getFriction());
        h.assertTrue(graftFric >= 0.98f, "Dirt with grafted slippery must have >= 0.98 friction, got=" + graftFric);

        BlockPos stickyStone = base.offset(6, 0, 3);
        level.setBlock(stickyStone, Blocks.STONE.defaultBlockState(), 3);
        BlockMechanicManager.applyBlockGraft(level, stickyStone, BlockMechanicManager.GRAFT_STICKY_COBWEB, 1.5f, 0);
        var stickyPig = EntityType.PIG.create(level);
        h.assertTrue(stickyPig != null, "Expected sticky Pig");
        stickyPig.moveTo(stickyStone.getX() + 0.5, stickyStone.getY() + 1.0, stickyStone.getZ() + 0.5);
        stickyPig.setOnGround(true);
        stickyPig.setDeltaMovement(0.5, 0.0, 0.5);
        level.addFreshEntity(stickyPig);
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(stickyPig));
        // stuckSpeedMultiplier is recorded internally inside Entity; honey also dampens deltaMovement
        BlockMechanicManager.applyBlockGraft(level, stickyStone, BlockMechanicManager.GRAFT_STICKY_HONEY, 1.5f, 0);
        stickyPig.setDeltaMovement(0.6, -0.5, 0.0);
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(stickyPig));
        h.assertTrue(stickyPig.getDeltaMovement().y >= -0.06 && stickyPig.getDeltaMovement().x < 0.4,
                "Honey sticky block must damp motion & cushion vertical fall");
        stickyPig.discard();

        // #4 Opacity / Transparency: Stone becomes non-solid/0 light block; Glass becomes solid/15 light block
        BlockPos opStone = base.offset(0, 1, 5);
        BlockPos trGlass = base.offset(1, 1, 5);
        BlockMechanicManager.clearBlockMask(level, opStone);
        BlockMechanicManager.clearBlockMask(level, trGlass);
        level.setBlock(opStone, Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(trGlass, Blocks.GLASS.defaultBlockState(), 3);
        player.getInventory().clearContent();
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, opStone, BlockMechanicManager.BLOCK_OPACITY, "block_opacity", player),
                "Failed to sever Stone opacity");
        h.assertTrue(!level.getBlockState(opStone).isSolidRender(level, opStone) && level.getBlockState(opStone).getLightBlock(level, opStone) == 0,
                "Stone with severed opacity must lose solidRender and lightBlock");
        ItemStack opaquePaper = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st.getItem() instanceof JsonTraitPaperItem) {
                opaquePaper = st.copy();
                break;
            }
        }
        h.assertTrue(!opaquePaper.isEmpty() && opaquePaper.hasTag()
                        && "block_opaque".equals(opaquePaper.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID))
                        && opaquePaper.getHoverName().getString().contains("不透明遮光性"),
                "Severing BLOCK_OPACITY must yield block_opaque paper with 不透明遮光性 name!");

        player.getInventory().clearContent();
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, trGlass, BlockMechanicManager.BLOCK_TRANSPARENCY, "block_transparency", player),
                "Failed to sever Glass transparency");
        h.assertTrue(level.getBlockState(trGlass).isSolidRender(level, trGlass) && level.getBlockState(trGlass).getLightBlock(level, trGlass) == 15,
                "Glass with severed transparency must become solidRender & lightBlock 15");
        ItemStack transPaper = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st.getItem() instanceof JsonTraitPaperItem) {
                transPaper = st.copy();
                break;
            }
        }
        h.assertTrue(!transPaper.isEmpty() && transPaper.hasTag()
                        && "block_transparent".equals(transPaper.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID))
                        && transPaper.getHoverName().getString().contains("透明透光性"),
                "Severing BLOCK_TRANSPARENCY must yield block_transparent paper with 透明透光性 name!");

        Zombie opaZombie = new Zombie(EntityType.ZOMBIE, level);
        opaZombie.moveTo(trGlass.getX() + 0.5, trGlass.getY() + 1, trGlass.getZ() + 0.5);
        level.addFreshEntity(opaZombie);
        opaZombie.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200, 0));
        SeveredCapabilityProvider.get(opaZombie).ifPresent(zc -> zc.addBorrowedBioPassive(EntityConceptRulesHandler.BIO_TRANSPARENT_BODY));
        player.setItemInHand(InteractionHand.MAIN_HAND, opaquePaper.copy());
        h.assertTrue(opaquePaper.interactLivingEntity(player, opaZombie, InteractionHand.MAIN_HAND).consumesAction()
                        && !opaZombie.hasEffect(MobEffects.INVISIBILITY)
                        && !SeveredCapabilityProvider.get(opaZombie).map(zc -> zc.getBorrowedBioPassives().contains(EntityConceptRulesHandler.BIO_TRANSPARENT_BODY)).orElse(true),
                "Pasting block_opaque paper onto transparent/invisible entity must restore visibility!");
        opaZombie.discard();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        ItemStack redstoneTorch = new ItemStack(Items.REDSTONE_TORCH);
        ItemStack torchLightPaper = ItemMechanicInspector.severItemTrait(
                redstoneTorch, OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "block_light:7");
        h.assertTrue(!torchLightPaper.isEmpty() && torchLightPaper.hasTag()
                        && torchLightPaper.getTag().getInt(JsonTraitPaperItem.TAG_BLOCK_LIGHT) == 7
                        && torchLightPaper.getHoverName().getString().contains("Lv.7"),
                "Severing Redstone Torch light (7) must write TAG_BLOCK_LIGHT=7 and display Lv.7!");

        // #5 Explosive: Dud TNT & safe EndCrystal; Explosive stone detonates
        BlockPos tntPos = base.offset(3, 1, 5);
        BlockMechanicManager.clearBlockMask(level, tntPos);
        level.setBlock(tntPos, Blocks.TNT.defaultBlockState(), 3);
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, tntPos, BlockMechanicManager.BLOCK_EXPLOSIVE, "block_explosive", player),
                "Failed to sever TNT explosive");
        level.getBlockState(tntPos).onCaughtFire(level, tntPos, net.minecraft.core.Direction.UP, player);
        var primedList = level.getEntitiesOfClass(net.minecraft.world.entity.item.PrimedTnt.class, new net.minecraft.world.phys.AABB(tntPos).inflate(2.0));
        h.assertTrue(primedList.isEmpty() && level.getBlockState(tntPos).is(Blocks.TNT),
                "TNT with severed explosive must be a dud and spawn zero PrimedTnt");

        var crystal = new net.minecraft.world.entity.boss.enderdragon.EndCrystal(EntityType.END_CRYSTAL, level);
        crystal.setPos(tntPos.getX() + 1.5, tntPos.getY() + 1.0, tntPos.getZ() + 0.5);
        crystal.getPersistentData().putBoolean(BlockPhysicsTraitHandler.TAG_SEVERED_EXPLOSIVE, true);
        level.addFreshEntity(crystal);
        player.attack(crystal);
        h.assertTrue(!crystal.isAlive() && level.getBlockState(tntPos).is(Blocks.TNT),
                "Severed EndCrystal must break cleanly without destroying neighboring TNT");

        BlockPos expStone = base.offset(5, 1, 5);
        level.setBlock(expStone, Blocks.OAK_PLANKS.defaultBlockState(), 3);
        BlockMechanicManager.applyBlockGraft(level, expStone, BlockMechanicManager.GRAFT_EXPLOSIVE, 1.5f, 0);
        BlockPhysicsTraitHandler.detonateGraftedBlock(level, expStone);
        h.assertTrue(!BlockMechanicManager.hasGraftFlag(level, expStone, BlockMechanicManager.GRAFT_EXPLOSIVE)
                && !level.getBlockState(expStone).is(Blocks.OAK_PLANKS),
                "Explosive grafted block must detonate and clear its graft");

        AboveTheMemeMod.LOGGER.info("BLOCK_PHYSICS_FIVE_TRAITS_PASS");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 120)
    public static void worldWeatherTimeStopPortalClimateTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        BlockPos base = h.absolutePos(new BlockPos(2, 2, 2));

        // #6 Weather sever & personal/block storm cloud
        level.setWeatherParameters(0, 600, true, true);
        level.setRainLevel(1.0f);
        level.setThunderLevel(1.0f);
        h.assertTrue(level.isThundering(), "Setup expected thunderstorm");
        ItemStack thunderPaper = WorldConceptHandler.severWorldRule(level, player, WorldConceptHandler.KEY_WEATHER_THUNDER);
        h.assertTrue(!thunderPaper.isEmpty() && !level.isRaining() && !level.isThundering(),
                "Severing thunder must clear sky immediately and drop weather paper");
        var cloudPig = EntityType.PIG.create(level);
        h.assertTrue(cloudPig != null, "Expected Pig for cloud test");
        cloudPig.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        cloudPig.setRemainingFireTicks(100);
        level.addFreshEntity(cloudPig);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, cloudPig, thunderPaper);
        h.assertTrue("thunder".equals(SeveredCapabilityProvider.get(cloudPig).orElseThrow().getPersonalCloudMode()),
                "Applying thunder paper to Pig must attach personal thunder cloud");
        WorldConceptHandler.tickStormCloudAt(level, cloudPig.getX(), cloudPig.getY() + 2.0, cloudPig.getZ(), false, cloudPig);
        h.assertTrue(!cloudPig.isOnFire(), "Storm cloud rain must extinguish fire on host");
        cloudPig.discard();

        // #7 Time-Stop Sphere: freezes Mob, Arrow & PrimedTnt; stores & bursts delayed damage on end
        BlockPos tsCenter = base.offset(3, 0, 2);
        Zombie tsZombie = new Zombie(EntityType.ZOMBIE, level);
        tsZombie.moveTo(tsCenter.getX() + 0.5, tsCenter.getY(), tsCenter.getZ() + 0.5);
        tsZombie.setHealth(tsZombie.getMaxHealth());
        level.addFreshEntity(tsZombie);

        var tsArrow = new net.minecraft.world.entity.projectile.Arrow(level, tsCenter.getX() + 0.5, tsCenter.getY() + 1.5, tsCenter.getZ() + 0.5);
        tsArrow.setDeltaMovement(1.2, 0.2, 0.0);
        level.addFreshEntity(tsArrow);

        var tsTnt = new net.minecraft.world.entity.item.PrimedTnt(level, tsCenter.getX() + 1.5, tsCenter.getY() + 0.5, tsCenter.getZ() + 0.5, player);
        tsTnt.setFuse(40);
        level.addFreshEntity(tsTnt);

        WorldConceptHandler.createTimeStopZone(level, net.minecraft.world.phys.Vec3.atCenterOf(tsCenter),
                7.5f, 2, player.getUUID(), null);
        // Tick once while remainingTicks goes 2 -> 1
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.TickEvent.ServerTickEvent(
                net.minecraftforge.event.TickEvent.Phase.END, () -> true, level.getServer()));
        h.assertTrue(tsArrow.isNoGravity() && tsArrow.getDeltaMovement().lengthSqr() < 0.0001,
                "Arrow inside Time-Stop must be suspended with 0 velocity");
        h.assertTrue(tsTnt.getFuse() >= 40, "PrimedTnt fuse must be frozen during Time-Stop");

        float zHpBefore = tsZombie.getHealth();
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingDamageEvent(
                tsZombie, level.damageSources().playerAttack(player), 12.0f));
        var tsCap = SeveredCapabilityProvider.get(tsZombie).orElseThrow();
        h.assertTrue(tsZombie.getHealth() == zHpBefore && tsCap.getDelayedBurstDamage() >= 11.9f,
                "Hurt inside Time-Stop must bank delayed damage without instant HP loss");

        // Second tick expires remainingTicks (1 -> 0) and releases time!
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.TickEvent.ServerTickEvent(
                net.minecraftforge.event.TickEvent.Phase.END, () -> true, level.getServer()));
        h.assertTrue(!tsArrow.isNoGravity() && tsArrow.getDeltaMovement().x > 0.8,
                "Arrow velocity must be restored when Time-Stop releases, got=" + tsArrow.getDeltaMovement());
        h.assertTrue(tsZombie.getHealth() < zHpBefore,
                "Delayed burst damage must detonate onto victim when Time-Stop expires");
        tsZombie.discard();
        tsArrow.discard();
        tsTnt.discard();

        // #8 Paired Portals: bind A <-> B and teleport entity across
        BlockPos portalA = base.offset(0, 0, 5);
        BlockPos portalB = base.offset(6, 0, 5);
        level.setBlock(portalA, Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(portalA.above(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(portalB, Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(portalB.above(), Blocks.AIR.defaultBlockState(), 3);
        ItemStack portalPaper = JsonTraitPaperItem.createGenericConceptPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "portal_pair", "任意门", "minecraft:nether_portal");
        WorldConceptHandler.applyPortalPairStep(level, player, portalA, portalPaper);
        h.assertTrue(portalPaper.getCount() == 1, "Portal step 1 must bind anchor A without consuming paper");
        WorldConceptHandler.applyPortalPairStep(level, player, portalB, portalPaper);
        h.assertTrue(BlockMechanicManager.hasGraftFlag(level, portalA, BlockMechanicManager.GRAFT_PORTAL_LINK)
                        && BlockMechanicManager.hasGraftFlag(level, portalB, BlockMechanicManager.GRAFT_PORTAL_LINK),
                "Portal step 2 must link both blocks");

        var portalPig = EntityType.PIG.create(level);
        h.assertTrue(portalPig != null, "Expected Pig for portal");
        portalPig.moveTo(portalA.getX() + 0.5, portalA.getY() + 1.0, portalA.getZ() + 0.5);
        level.addFreshEntity(portalPig);
        h.assertTrue(WorldConceptHandler.tryPortalTeleport(level, portalA, portalPig),
                "Portal A must teleport entity to Portal B");
        h.assertTrue(portalPig.blockPosition().distManhattan(portalB.above()) <= 2,
                "Entity must arrive at Portal B landing spot, got=" + portalPig.blockPosition());
        portalPig.discard();

        // #9 Climate: Nether Heat evaporates water; Arctic Cold freezes water to Ice
        BlockPos heatStone = base.offset(2, 0, 6);
        BlockPos hotWater = heatStone.east();
        level.setBlock(heatStone, Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(hotWater, Blocks.WATER.defaultBlockState(), 3);
        WorldConceptHandler.tickClimateEffectAt(level, heatStone, 3, true);
        h.assertTrue(level.getBlockState(hotWater).isAir(),
                "Nether Heat climate must evaporate water blocks into air");

        BlockPos coldStone = base.offset(5, 0, 6);
        BlockPos coldWater = coldStone.east();
        level.setBlock(coldStone, Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(coldWater, Blocks.WATER.defaultBlockState(), 3);
        WorldConceptHandler.tickClimateEffectAt(level, coldStone, 3, false);
        h.assertTrue(level.getBlockState(coldWater).is(Blocks.ICE),
                "Arctic Cold climate must freeze water blocks into Ice");

        // #10 Expanded World Rules catalog (>= 18 active rules) + sever & sky-restore laws
        var worldEntries = WorldConceptHandler.collectWorldEntries(level, player);
        h.assertTrue(worldEntries.size() >= 18,
                "Expected >= 18 world rules exposed in GUI, got=" + worldEntries.size());
        String dimStr = level.dimension().location().toString();
        player.setShiftKeyDown(true);
        player.setXRot(-60.0f);

        ItemStack fallPaper = WorldConceptHandler.severWorldRule(level, player, WorldConceptHandler.KEY_FALL_DAMAGE);
        h.assertTrue(!fallPaper.isEmpty() && !level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_FALL_DAMAGE),
                "Severing KEY_FALL_DAMAGE must disable RULE_FALL_DAMAGE");
        h.assertTrue(WorldConceptHandler.handleWorldRulePaperUse(level, player, fallPaper, WorldConceptHandler.KEY_FALL_DAMAGE)
                        && level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_FALL_DAMAGE),
                "Sky-use KEY_FALL_DAMAGE paper must restore RULE_FALL_DAMAGE to true");

        ItemStack gravPaper = WorldConceptHandler.severWorldRule(level, player, WorldConceptHandler.KEY_WORLD_GRAVITY);
        h.assertTrue(!gravPaper.isEmpty() && com.abovethememe.core.conceptknife.WorldConceptSavedData.get(level.getServer()).isLowGravityDim(dimStr),
                "Severing KEY_WORLD_GRAVITY must enable low-gravity dimension state");
        h.assertTrue(WorldConceptHandler.handleWorldRulePaperUse(level, player, gravPaper, WorldConceptHandler.KEY_WORLD_GRAVITY)
                        && !com.abovethememe.core.conceptknife.WorldConceptSavedData.get(level.getServer()).isLowGravityDim(dimStr),
                "Sky-use KEY_WORLD_GRAVITY paper must restore normal gravity");

        ItemStack lavaInfPaper = WorldConceptHandler.severWorldRule(level, player, WorldConceptHandler.KEY_LAVA_NON_INFINITE);
        h.assertTrue(!lavaInfPaper.isEmpty() && level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_LAVA_SOURCE_CONVERSION),
                "Severing KEY_LAVA_NON_INFINITE must enable RULE_LAVA_SOURCE_CONVERSION");
        h.assertTrue(WorldConceptHandler.handleWorldRulePaperUse(level, player, lavaInfPaper, WorldConceptHandler.KEY_LAVA_NON_INFINITE)
                        && !level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_LAVA_SOURCE_CONVERSION),
                "Sky-use KEY_LAVA_NON_INFINITE paper must restore RULE_LAVA_SOURCE_CONVERSION to false");

        ItemStack tickPaper = WorldConceptHandler.severWorldRule(level, player, WorldConceptHandler.KEY_RANDOM_TICK_SPEED);
        h.assertTrue(!tickPaper.isEmpty() && level.getGameRules().getInt(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING) == 0,
                "Severing KEY_RANDOM_TICK_SPEED must freeze RULE_RANDOMTICKING at 0");
        h.assertTrue(WorldConceptHandler.handleWorldRulePaperUse(level, player, tickPaper, WorldConceptHandler.KEY_RANDOM_TICK_SPEED)
                        && level.getGameRules().getInt(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING) == 3,
                "Sky-use KEY_RANDOM_TICK_SPEED paper must restore RULE_RANDOMTICKING to 3");

        // #11 World Infection & Virus Laws: Vanilla + Meme + Loaded Infection Mods
        java.util.Set<String> entryKeys = worldEntries.stream()
                .map(com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry::keyId)
                .collect(java.util.stream.Collectors.toSet());
        for (String expectedKey : new String[]{
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_WORLD_VIRUS,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_WORLD_PARASITISM,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_ZOMBIE_INFECTION,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_MEME_CONTAGION,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_INF_SCULKHORDE,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_INF_SPORE,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_INF_PHAYRIOSIS,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_INF_SRPSYSTEM,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_INF_MUTATIONCRAFT,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_INF_WITHERSTORM
        }) {
            h.assertTrue(entryKeys.contains(expectedKey), "Missing world contagion law entry: " + expectedKey);
        }

        // a) Global Virus Law blocks POISON & spore:mycelium and restores cleanly
        var virusPig = EntityType.PIG.create(level);
        h.assertTrue(virusPig != null, "Expected Pig for world virus test");
        virusPig.moveTo(base.getX() + 1.5, base.getY(), base.getZ() + 1.5);
        level.addFreshEntity(virusPig);
        ItemStack virusPaper = WorldConceptHandler.severWorldRule(level, player,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_WORLD_VIRUS);
        h.assertTrue(!virusPaper.isEmpty(), "Expected KEY_WORLD_VIRUS paper");
        virusPig.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 100, 0));
        h.assertTrue(!virusPig.hasEffect(net.minecraft.world.effect.MobEffects.POISON),
                "Severing KEY_WORLD_VIRUS must block POISON effect application");
        net.minecraft.world.effect.MobEffect sporeMycel = ForgeRegistries.MOB_EFFECTS.getValue(
                ResourceLocation.tryBuild("spore", "mycelium"));
        if (sporeMycel != null) {
            virusPig.addEffect(new net.minecraft.world.effect.MobEffectInstance(sporeMycel, 100, 0));
            h.assertTrue(!virusPig.hasEffect(sporeMycel),
                    "Severing KEY_WORLD_VIRUS must block spore:mycelium infection effect");
        }
        h.assertTrue(WorldConceptHandler.handleWorldRulePaperUse(level, player, virusPaper,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_WORLD_VIRUS),
                "Sky-restore KEY_WORLD_VIRUS must succeed");
        virusPig.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 100, 0));
        h.assertTrue(virusPig.hasEffect(net.minecraft.world.effect.MobEffects.POISON),
                "Restoring KEY_WORLD_VIRUS must allow POISON effect again");
        virusPig.discard();

        // b) Zombie Infection Law cancels Villager -> ZombieVillager conversion
        var convVillager = EntityType.VILLAGER.create(level);
        h.assertTrue(convVillager != null, "Expected Villager for zombie conversion test");
        level.addFreshEntity(convVillager);
        ItemStack zombieInfPaper = WorldConceptHandler.severWorldRule(level, player,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_ZOMBIE_INFECTION);
        var convEvt = new net.minecraftforge.event.entity.living.LivingConversionEvent.Pre(
                convVillager, EntityType.ZOMBIE_VILLAGER, n -> {});
        MinecraftForge.EVENT_BUS.post(convEvt);
        h.assertTrue(convEvt.isCanceled(),
                "Severing KEY_ZOMBIE_INFECTION must cancel Villager -> ZombieVillager conversion");
        WorldConceptHandler.handleWorldRulePaperUse(level, player, zombieInfPaper,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_ZOMBIE_INFECTION);
        convVillager.discard();

        // c) Meme World Contagion Law pauses all 3 meme anomalies cleanly and restores prior world containment state
        boolean preK = KindnessManager.isWorldContained(level);
        boolean preM = com.abovethememe.core.madubiao.MadubiaoManager.isWorldContained(level);
        boolean preB = BitterPotatoManager.isWorldContained(level);
        ItemStack memeWorldPaper = WorldConceptHandler.severWorldRule(level, player,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_MEME_CONTAGION);
        h.assertTrue(WorldConceptSavedData.isContagionSevered(
                        com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_MEME_CONTAGION)
                        && KindnessManager.isWorldContained(level)
                        && com.abovethememe.core.madubiao.MadubiaoManager.isWorldContained(level)
                        && BitterPotatoManager.isWorldContained(level),
                "Severing KEY_MEME_CONTAGION must mark Kindness, Madubiao, and Bitter Potato as globally contained");
        WorldConceptHandler.handleWorldRulePaperUse(level, player, memeWorldPaper,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_MEME_CONTAGION);
        h.assertTrue(!WorldConceptSavedData.isContagionSevered(
                        com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_MEME_CONTAGION)
                        && KindnessManager.isWorldContained(level) == preK
                        && com.abovethememe.core.madubiao.MadubiaoManager.isWorldContained(level) == preM
                        && BitterPotatoManager.isWorldContained(level) == preB,
                "Sky-restoring KEY_MEME_CONTAGION must restore prior meme anomaly state");

        // d) Phayriosis Reborn & Sculk Horde direct mod world state hooks
        ItemStack phayPaper = WorldConceptHandler.severWorldRule(level, player,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_INF_PHAYRIOSIS);
        try {
            Class<?> mapVarsCls = Class.forName("net.mcreator.phayriosisreborn.network.PhayriosisrebornModVariables$MapVariables");
            Object mv = mapVarsCls.getMethod("get", net.minecraft.world.level.LevelAccessor.class).invoke(null, level);
            boolean blockSpread = mapVarsCls.getField("blockspread").getBoolean(mv);
            boolean phaseFrozen = mapVarsCls.getField("phasefrozen").getBoolean(mv);
            h.assertTrue(!blockSpread && phaseFrozen,
                    "Severing KEY_INF_PHAYRIOSIS must set blockspread=false and phasefrozen=true");
            WorldConceptHandler.handleWorldRulePaperUse(level, player, phayPaper,
                    com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_INF_PHAYRIOSIS);
            h.assertTrue(mapVarsCls.getField("blockspread").getBoolean(mv) && !mapVarsCls.getField("phasefrozen").getBoolean(mv),
                    "Sky-restoring KEY_INF_PHAYRIOSIS must unfreeze Phayriosis evolution");
        } catch (Throwable t) {
            h.fail("Phayriosis world contagion reflection check threw: " + t.getMessage());
        }

        ItemStack sculkPaper = WorldConceptHandler.severWorldRule(level, player,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_INF_SCULKHORDE);
        try {
            Class<?> shSavedCls = Class.forName("com.github.sculkhorde.core.ModSavedData");
            Object sd = shSavedCls.getMethod("getSaveData").invoke(null);
            boolean defeated = (boolean) shSavedCls.getMethod("isHordeDefeated").invoke(sd);
            h.assertTrue(defeated, "Severing KEY_INF_SCULKHORDE must set Sculk Horde state to DEFEATED");
            WorldConceptHandler.handleWorldRulePaperUse(level, player, sculkPaper,
                    com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_INF_SCULKHORDE);
            boolean defeatedAfter = (boolean) shSavedCls.getMethod("isHordeDefeated").invoke(sd);
            h.assertTrue(!defeatedAfter, "Sky-restoring KEY_INF_SCULKHORDE must restore ACTIVE horde state");
        } catch (Throwable t) {
            h.fail("SculkHorde world contagion reflection check threw: " + t.getMessage());
        }

        // e) World Parasitism Law: blocks parasitic effects, preserves beneficial purity, cancels corpse-burst addFreshEntity, and captured paper seeds & bursts allied parasite
        WorldConceptSavedData.get(level.getServer()).setContagionLawSevered(
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_WORLD_PARASITISM, false);
        ItemStack parasitismPaper = WorldConceptHandler.severWorldRule(level, player,
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_WORLD_PARASITISM);
        h.assertTrue(!parasitismPaper.isEmpty()
                        && WorldConceptSavedData.isContagionSevered(
                        com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_WORLD_PARASITISM),
                "Expected KEY_WORLD_PARASITISM paper and active severed state");

        var paraPig = EntityType.PIG.create(level);
        h.assertTrue(paraPig != null, "Expected Pig for world parasitism test");
        paraPig.moveTo(base.getX() + 2.5, base.getY(), base.getZ() + 2.5);
        level.addFreshEntity(paraPig);

        net.minecraft.world.effect.MobEffect sculkInfEff = ForgeRegistries.MOB_EFFECTS.getValue(
                ResourceLocation.tryBuild("sculkhorde", "sculk_infected"));
        if (sculkInfEff != null) {
            paraPig.addEffect(new net.minecraft.world.effect.MobEffectInstance(sculkInfEff, 100, 0));
            h.assertTrue(!paraPig.hasEffect(sculkInfEff),
                    "Severing KEY_WORLD_PARASITISM must block sculkhorde:sculk_infected");
        }
        net.minecraft.world.effect.MobEffect phayBurrowEff = ForgeRegistries.MOB_EFFECTS.getValue(
                ResourceLocation.tryBuild("phayriosisreborn", "burrowed"));
        if (phayBurrowEff != null) {
            paraPig.addEffect(new net.minecraft.world.effect.MobEffectInstance(phayBurrowEff, 100, 0));
            h.assertTrue(!paraPig.hasEffect(phayBurrowEff),
                    "Severing KEY_WORLD_PARASITISM must block phayriosisreborn:burrowed");
        }
        net.minecraft.world.effect.MobEffect sculkPurityEff = ForgeRegistries.MOB_EFFECTS.getValue(
                ResourceLocation.tryBuild("sculkhorde", "purity"));
        if (sculkPurityEff != null) {
            paraPig.addEffect(new net.minecraft.world.effect.MobEffectInstance(sculkPurityEff, 100, 0));
            h.assertTrue(paraPig.hasEffect(sculkPurityEff),
                    "Severing KEY_WORLD_PARASITISM must NOT block beneficial cure effect sculkhorde:purity");
        }

        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingDeathEvent(
                paraPig, level.damageSources().generic()));
        EntityType<?> burstType = ForgeRegistries.ENTITY_TYPES.getValue(
                ResourceLocation.tryBuild("sculkhorde", "sculk_mite"));
        if (burstType == null) {
            burstType = EntityType.SILVERFISH;
        }
        var burstParasite = burstType.create(level);
        h.assertTrue(burstParasite != null, "Expected burst parasite entity");
        burstParasite.moveTo(paraPig.getX(), paraPig.getY(), paraPig.getZ());
        boolean burstAdded = level.addFreshEntity(burstParasite);
        h.assertTrue(!burstAdded,
                "Severing KEY_WORLD_PARASITISM must cancel corpse-burst addFreshEntity near dying host");
        paraPig.discard();

        var seededZombie = EntityType.ZOMBIE.create(level);
        h.assertTrue(seededZombie != null, "Expected Zombie for conceptual parasite seed test");
        seededZombie.moveTo(base.getX() + 2.5, base.getY(), base.getZ() + 1.5);
        level.addFreshEntity(seededZombie);

        player.setShiftKeyDown(false);
        player.setXRot(0.0f);
        h.assertTrue(parasitismPaper.interactLivingEntity(player, seededZombie, InteractionHand.MAIN_HAND)
                        == net.minecraft.world.InteractionResult.PASS,
                "JsonTraitPaperItem.interactLivingEntity must return PASS for KEY_WORLD_PARASITISM paper");
        h.assertTrue(WorldConceptHandler.handleWorldRulePaperUse(level, player, parasitismPaper,
                        com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_WORLD_PARASITISM),
                "Direct right-click KEY_WORLD_PARASITISM paper use must succeed");
        h.assertTrue(seededZombie.getPersistentData().hasUUID(
                        com.abovethememe.core.conceptknife.WorldContagionRuleHandler.TAG_CONCEPT_PARASITE_OWNER),
                "Direct right-click KEY_WORLD_PARASITISM paper must implant conceptual parasite seed on target");

        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingDeathEvent(
                seededZombie, level.damageSources().playerAttack(player)));
        var spawnedAlliedParasites = level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                seededZombie.getBoundingBox().inflate(4.0),
                m -> m.getPersistentData().hasUUID(com.abovethememe.core.conceptknife.NativeMobMechanicEngine.TAG_ALLIED_OWNER)
                        && player.getUUID().equals(m.getPersistentData().getUUID(
                        com.abovethememe.core.conceptknife.NativeMobMechanicEngine.TAG_ALLIED_OWNER)));
        h.assertTrue(!spawnedAlliedParasites.isEmpty(),
                "Killing conceptually seeded host while KEY_WORLD_PARASITISM is severed must burst an allied parasite");
        spawnedAlliedParasites.forEach(net.minecraft.world.entity.Entity::discard);
        seededZombie.discard();

        double prevPx = player.getX(), prevPy = player.getY(), prevPz = player.getZ();
        player.moveTo(base.getX() + 0.5, base.getY() + 26.0, base.getZ() + 0.5);
        h.assertTrue(!WorldConceptHandler.handleWorldRulePaperUse(level, player, parasitismPaper,
                        com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_WORLD_PARASITISM),
                "Miss on KEY_WORLD_PARASITISM paper must return false so paper is not consumed");

        player.setShiftKeyDown(true);
        player.setXRot(-65.0f);
        h.assertTrue(WorldConceptHandler.handleWorldRulePaperUse(level, player, parasitismPaper,
                        com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_WORLD_PARASITISM),
                "Sky-restore KEY_WORLD_PARASITISM paper must succeed");
        h.assertTrue(!WorldConceptSavedData.isContagionSevered(
                        com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_WORLD_PARASITISM),
                "Sky-restoring KEY_WORLD_PARASITISM must clear severed state");

        // f) Fire tick direct paper ignites fire ring even while doFireTick == false, and skill:buff peel removes concept_surge
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOFIRETICK).set(true, level.getServer());
        player.setShiftKeyDown(false);
        player.setXRot(0.0f);
        player.moveTo(base.getX() + 2.5, base.getY() + 1.0, base.getZ() + 2.5);
        BlockPos fc = player.blockPosition();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                level.setBlock(fc.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 3);
                level.setBlock(fc.offset(dx, 0, dz), Blocks.AIR.defaultBlockState(), 3);
            }
        }
        ItemStack fireTickPaper = WorldConceptHandler.severWorldRule(level, player, WorldConceptHandler.KEY_FIRE_TICK);
        h.assertTrue(!fireTickPaper.isEmpty()
                        && !level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOFIRETICK),
                "Expected KEY_FIRE_TICK paper with RULE_DOFIRETICK=false");
        h.assertTrue(WorldConceptHandler.handleWorldRulePaperUse(level, player, fireTickPaper, WorldConceptHandler.KEY_FIRE_TICK),
                "Direct right-click KEY_FIRE_TICK paper must succeed");
        boolean placedFire = false;
        for (BlockPos fp : BlockPos.betweenClosed(fc.offset(-3, -1, -3), fc.offset(3, 1, 3))) {
            if (level.getBlockState(fp).is(Blocks.FIRE)) {
                placedFire = true;
                level.setBlock(fp, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        h.assertTrue(placedFire, "KEY_FIRE_TICK direct paper must ignite fire ring even when RULE_DOFIRETICK=false");
        player.setShiftKeyDown(true);
        player.setXRot(-65.0f);
        WorldConceptHandler.handleWorldRulePaperUse(level, player, fireTickPaper, WorldConceptHandler.KEY_FIRE_TICK);
        player.moveTo(prevPx, prevPy, prevPz);

        var buffPig = EntityType.PIG.create(level);
        h.assertTrue(buffPig != null, "Expected Pig for fake skill:buff guard and snow_volley peel check");
        level.addFreshEntity(buffPig);
        ItemStack buffPaper = JsonTraitPaperItem.createItemSpecialPaper("skill:buff", "buff", "test");
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, buffPig, buffPaper);
        var buffCap = SeveredCapabilityProvider.get(buffPig).orElseThrow();
        h.assertTrue(!buffCap.getBorrowedActiveSkills().contains("concept_surge|minecraft:nether_star|异界权能共鸣爆发"),
                "Removed fake skill:buff must not grant removed concept_surge");
        ItemStack snowTrailPaper = JsonTraitPaperItem.createBioPassivePaper(
                NativeMobMechanicEngine.BIO_SNOW_TRAIL, "雪傀儡");
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, buffPig, snowTrailPaper);
        h.assertTrue(buffCap.getBorrowedBioPassives().contains(NativeMobMechanicEngine.BIO_SNOW_TRAIL)
                        && buffCap.getBorrowedActiveSkills().stream().anyMatch(s -> s.startsWith("snow_volley|")),
                "Applying BIO_SNOW_TRAIL must grant bundled snow_volley active skill");
        ConceptKnifeDispatcher.severBorrowedTrait(level, player, buffPig, "bio:" + NativeMobMechanicEngine.BIO_SNOW_TRAIL);
        h.assertTrue(!buffCap.getBorrowedBioPassives().contains(NativeMobMechanicEngine.BIO_SNOW_TRAIL)
                        && buffCap.getBorrowedActiveSkills().stream().noneMatch(s -> s.startsWith("snow_volley|")),
                "Peeling BIO_SNOW_TRAIL must also remove bundled snow_volley to prevent paper duplication");
        buffPig.discard();

        player.setShiftKeyDown(false);
        player.setXRot(0.0f);

        AboveTheMemeMod.LOGGER.info("WORLD_WEATHER_TIMESTOP_PORTAL_CLIMATE_PASS");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 120)
    public static void entityScaleHatredRespawnSoundTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        BlockPos base = h.absolutePos(new BlockPos(2, 2, 2));

        // #10 Physical Scale: sever IronGolem -> shrinks & drops Giant paper -> graft onto Pig
        var golem = EntityType.IRON_GOLEM.create(level);
        h.assertTrue(golem != null, "Expected IronGolem");
        golem.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        level.addFreshEntity(golem);
        float golemOrigH = golem.getBbHeight();
        var gCap = SeveredCapabilityProvider.get(golem).orElseThrow();
        h.assertTrue(ModMechanicInspector.severBioPassive(level, golem, gCap, EntityConceptRulesHandler.BIO_SCALE, player),
                "Failed to sever IronGolem scale");
        h.assertTrue(golem.getBbHeight() < golemOrigH * 0.7f,
                "IronGolem after scale severing must shrink physically, orig=" + golemOrigH + " now=" + golem.getBbHeight());

        ItemStack giantPaper = player.getInventory().items.stream()
                .filter(s -> s.getItem() instanceof JsonTraitPaperItem
                        && EntityConceptRulesHandler.BIO_SCALE.equals(s.getOrCreateTag().getString(JsonTraitPaperItem.TAG_KEY_ID)))
                .findFirst().orElse(ItemStack.EMPTY);
        h.assertTrue(!giantPaper.isEmpty(), "Expected Giant scale paper in player inventory");

        var pigGiant = EntityType.PIG.create(level);
        h.assertTrue(pigGiant != null, "Expected Pig for scale");
        pigGiant.moveTo(base.getX() + 2.5, base.getY(), base.getZ() + 0.5);
        level.addFreshEntity(pigGiant);
        float pigOrigH = pigGiant.getBbHeight();
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, pigGiant, giantPaper);
        h.assertTrue(pigGiant.getBbHeight() > pigOrigH * 1.6f,
                "Pig granted Giant scale paper must grow taller, orig=" + pigOrigH + " now=" + pigGiant.getBbHeight());
        golem.discard();

        // #11 Hostility & Hatred Magnet
        Zombie pacifiedZombie = new Zombie(EntityType.ZOMBIE, level);
        pacifiedZombie.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 3.5);
        level.addFreshEntity(pacifiedZombie);
        var pzCap = SeveredCapabilityProvider.get(pacifiedZombie).orElseThrow();
        h.assertTrue(ModMechanicInspector.severBioPassive(level, pacifiedZombie, pzCap, EntityConceptRulesHandler.BIO_HOSTILITY, player),
                "Failed to sever Zombie hostility");
        pacifiedZombie.setTarget(pigGiant);
        h.assertTrue(pacifiedZombie.getTarget() == null,
                "Pacified Zombie must have setTarget canceled by LivingChangeTargetEvent");

        Zombie aggroZombie = new Zombie(EntityType.ZOMBIE, level);
        aggroZombie.moveTo(base.getX() + 4.5, base.getY(), base.getZ() + 3.5);
        level.addFreshEntity(aggroZombie);
        ItemStack hatredPaper = JsonTraitPaperItem.createGenericConceptPaper(
                ISeveredCapability.TRAIT_AI_GOALS, EntityConceptRulesHandler.BIO_HATRED_MAGNET, "仇恨磁铁", "僵尸");
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, pigGiant, hatredPaper);
        // Simulate LivingTickEvent on magnet pig
        pigGiant.tickCount = 10 - pigGiant.getId();
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(pigGiant));
        h.assertTrue(aggroZombie.getTarget() == pigGiant && pacifiedZombie.getTarget() == null,
                "Hatred magnet Pig must draw aggro from non-pacified Zombies while pacified stays docile");
        pacifiedZombie.discard();
        aggroZombie.discard();

        // #12 Mobile Living Respawn Anchor: sever Bed spawn + bind player respawn to moving Pig
        BlockPos bedPos = base.offset(0, 0, 5);
        BlockMechanicManager.clearBlockMask(level, bedPos);
        level.setBlock(bedPos, Blocks.RED_BED.defaultBlockState(), 3);
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, bedPos, BlockMechanicManager.BLOCK_RESPAWN_ANCHOR, "respawn_bind", player),
                "Failed to sever Bed respawn anchor");
        var setSpawnEvt = new net.minecraftforge.event.entity.player.PlayerSetSpawnEvent(player, level.dimension(), bedPos, false);
        MinecraftForge.EVENT_BUS.post(setSpawnEvt);
        h.assertTrue(setSpawnEvt.isCanceled(), "Bed with severed respawn anchor must cancel PlayerSetSpawnEvent");

        BlockPos movedSpot = base.offset(6, 0, 5);
        pigGiant.moveTo(movedSpot.getX() + 0.5, movedSpot.getY(), movedSpot.getZ() + 0.5);
        var pCap = SeveredCapabilityProvider.get(player).orElseThrow();
        pCap.setRespawnAnchorEntityUuid(pigGiant.getUUID());
        pCap.setRespawnAnchorDim(level.dimension().location().toString());
        pCap.setRespawnAnchorLastPos(pigGiant.getX(), pigGiant.getY(), pigGiant.getZ());
        player.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        EntityConceptRulesHandler.onPlayerRespawnToLivingAnchor(
                new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(player, false));
        h.assertTrue(player.distanceToSqr(pigGiant) <= 4.0,
                "Player respawning with living anchor must arrive at moved Pig's live position");
        pigGiant.discard();
        pCap.setRespawnAnchorEntityUuid(null);

        // #13 Sound & Sculk Stealth: silent steps cancel STEP VanillaGameEvent + NoteBlock muted + Cow silenced + Sound Trap
        h.assertTrue(ModMechanicInspector.severBioPassive(level, player, pCap, EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS, player),
                "Failed to sever footsteps on player");
        var stepEvt = new net.minecraftforge.event.VanillaGameEvent(level, net.minecraft.world.level.gameevent.GameEvent.STEP,
                player.position(), net.minecraft.world.level.gameevent.GameEvent.Context.of(player));
        MinecraftForge.EVENT_BUS.post(stepEvt);
        h.assertTrue(stepEvt.isCanceled(), "Player with severed footsteps must cancel Sculk STEP VanillaGameEvent");

        BlockPos notePos = base.offset(2, 0, 5);
        BlockMechanicManager.clearBlockMask(level, notePos);
        level.setBlock(notePos, Blocks.NOTE_BLOCK.defaultBlockState(), 3);
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, notePos, BlockMechanicManager.BLOCK_SOUND_EMIT,
                "sound:minecraft:block.note_block.harp", player), "Failed to sever NoteBlock sound");
        var cow = EntityType.COW.create(level);
        h.assertTrue(cow != null, "Expected Cow");
        cow.moveTo(base.getX() + 3.5, base.getY(), base.getZ() + 5.5);
        level.addFreshEntity(cow);
        var cCap = SeveredCapabilityProvider.get(cow).orElseThrow();
        h.assertTrue(ModMechanicInspector.severBioPassive(level, cow, cCap, EntityConceptRulesHandler.BIO_VOICE, player),
                "Failed to sever Cow voice");
        h.assertTrue(cow.isSilent(), "Cow with severed voice must be silent");
        cow.discard();

        AboveTheMemeMod.LOGGER.info("ENTITY_SCALE_HATRED_RESPAWN_SOUND_PASS");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 120)
    public static void hudBarsAndKeepInventoryTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        player.getInventory().clearContent();
        var pCap = SeveredCapabilityProvider.get(player).orElseThrow();
        BlockPos base = h.absolutePos(new BlockPos(2, 2, 2));

        // #14a Hunger bar sever + freeze + offensive paste
        player.getFoodData().setFoodLevel(14);
        ItemStack hungerItem = HudConceptHandler.severHudTrait(level, player, pCap, HudConceptHandler.KEY_HUD_HUNGER);
        h.assertTrue(!hungerItem.isEmpty() && HudConceptHandler.isHungerSevered(player)
                && com.abovethememe.item.SeveredHudBarItem.TYPE_HUNGER.equals(com.abovethememe.item.SeveredHudBarItem.getHudType(hungerItem)),
                "Severing Hunger must freeze hunger & emit SeveredHudBarItem");
        player.getFoodData().setExhaustion(100.0f);
        player.getFoodData().tick(player);
        h.assertTrue(player.getFoodData().getFoodLevel() == 14,
                "Frozen hunger FoodData.tick must not drain food level, got=" + player.getFoodData().getFoodLevel());

        Zombie victim = new Zombie(EntityType.ZOMBIE, level);
        victim.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        level.addFreshEntity(victim);
        h.assertTrue(HudConceptHandler.applyHudItemToTarget(level, player, victim, hungerItem),
                "Pasting Hunger bar onto enemy must succeed");
        h.assertTrue(SeveredCapabilityProvider.get(victim).orElseThrow().getStarvationDrainTicks() > 0,
                "Enemy pasted with Hunger bar must suffer starvation drain");

        // #14b Air bar sever + offensive dry suffocate
        ItemStack airItem = HudConceptHandler.severHudTrait(level, player, pCap, HudConceptHandler.KEY_HUD_AIR);
        h.assertTrue(!airItem.isEmpty() && HudConceptHandler.isAirSevered(player),
                "Severing Air must succeed");
        player.setAirSupply(10);
        HudConceptHandler.onPlayerTickHud(new net.minecraftforge.event.TickEvent.PlayerTickEvent(
                net.minecraftforge.event.TickEvent.Phase.END, player));
        h.assertTrue(player.getAirSupply() == player.getMaxAirSupply(),
                "Severed Air bar must keep air supply maxed out");
        HudConceptHandler.applyHudItemToTarget(level, player, victim, airItem);
        h.assertTrue(SeveredCapabilityProvider.get(victim).orElseThrow().getDrySuffocateTicks() > 0 && victim.getAirSupply() == 0,
                "Enemy pasted with Air bar must lose air & suffocate");
        victim.discard();

        // #14c XP bar sever + pickup cancel + stitch back
        player.giveExperienceLevels(12);
        ItemStack xpItem = HudConceptHandler.severHudTrait(level, player, pCap, HudConceptHandler.KEY_HUD_XP);
        h.assertTrue(!xpItem.isEmpty() && HudConceptHandler.isXpSevered(player) && player.experienceLevel == 0,
                "Severing XP bar must reset XP level to 0 & store levels in item");
        var xpOrb = new net.minecraft.world.entity.ExperienceOrb(level, player.getX(), player.getY(), player.getZ(), 100);
        var xpEvt = new net.minecraftforge.event.entity.player.PlayerXpEvent.PickupXp(player, xpOrb);
        MinecraftForge.EVENT_BUS.post(xpEvt);
        h.assertTrue(xpEvt.isCanceled(), "XP pickup must be canceled while XP bar is severed");
        xpOrb.discard();
        h.assertTrue(HudConceptHandler.applyHudItemToSelf(level, player, xpItem) && player.experienceLevel >= 12 && !HudConceptHandler.isXpSevered(player),
                "Using Severed XP Bar must restore >= 12 levels");

        // #14d Hotbar Pocket Slot sever + eject + restore
        player.getInventory().setItem(8, new ItemStack(Items.DIAMOND, 3));
        ItemStack slotItem = HudConceptHandler.severHudTrait(level, player, pCap, HudConceptHandler.KEY_HUD_HOTBAR_SLOT);
        h.assertTrue(!slotItem.isEmpty() && HudConceptHandler.isSlotSevered(pCap, 8) && player.getInventory().getItem(8).isEmpty(),
                "Severing Hotbar Slot #9 must empty slot 8 and lock it");
        player.getInventory().setItem(8, new ItemStack(Items.STICK));
        HudConceptHandler.onPlayerTickHud(new net.minecraftforge.event.TickEvent.PlayerTickEvent(
                net.minecraftforge.event.TickEvent.Phase.END, player));
        h.assertTrue(player.getInventory().getItem(8).isEmpty(),
                "Locked severed hotbar slot #9 must reject new items");
        h.assertTrue(HudConceptHandler.applyHudItemToSelf(level, player, slotItem)
                && !HudConceptHandler.isSlotSevered(pCap, 8)
                && player.getInventory().getItem(8).is(Items.DIAMOND),
                "Stitching back Hotbar Slot #9 must unlock slot and restore its 3 Diamonds");

        // #15 KeepInventory rule sever + personal keepInventory + Force Drop all gear
        var keepRule = level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        keepRule.set(true, level.getServer());
        ItemStack keepPaper = WorldConceptHandler.severWorldRule(level, player, WorldConceptHandler.KEY_KEEP_INVENTORY);
        h.assertTrue(!keepRule.get() && !keepPaper.isEmpty(),
                "Severing keepInventory must turn world rule false and yield KeepInventory paper");
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, keepPaper);
        h.assertTrue(NativeMobMechanicEngine.hasBioPassiveOrGrafted(player, EntityConceptRulesHandler.BIO_KEEP_INVENTORY),
                "Personal KeepInventory must attach cleanly to player");

        Skeleton gearedSkel = new Skeleton(EntityType.SKELETON, level);
        gearedSkel.moveTo(base.getX() + 2.5, base.getY(), base.getZ() + 2.5);
        gearedSkel.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        gearedSkel.setDropChance(EquipmentSlot.CHEST, 0.0f);
        level.addFreshEntity(gearedSkel);
        ItemStack forcePaper = JsonTraitPaperItem.createGenericConceptPaper(
                ISeveredCapability.TRAIT_LOOT_TABLE, EntityConceptRulesHandler.BIO_FORCE_DROP, "死亡全爆出", "Skeleton");
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, gearedSkel, forcePaper);

        java.util.List<ItemEntity> drops = new java.util.ArrayList<>();
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingDropsEvent(
                gearedSkel, level.damageSources().playerAttack(player), drops, 0, true));
        boolean droppedChest = drops.stream().anyMatch(ie -> ie.getItem().is(Items.DIAMOND_CHESTPLATE));
        h.assertTrue(droppedChest, "Mob with Force Drop grafted must drop its 0%-chance equipped Diamond Chestplate");
        gearedSkel.discard();

        AboveTheMemeMod.LOGGER.info("HUD_BARS_AND_KEEP_INVENTORY_PASS");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 120)
    public static void auditRegressionSuiteTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        player.getInventory().clearContent();
        var pCap = SeveredCapabilityProvider.get(player).orElseThrow();
        BlockPos base = h.absolutePos(new BlockPos(2, 2, 2));

        // 1. Canceled death must NOT leave TAG_HAS_KEPT_INV; BIO_FORCE_DROP must NOT dupe when RULE_KEEPINVENTORY = true
        var keepRule = level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        boolean origKeep = keepRule.get();
        try {
            keepRule.set(false, level.getServer());
            pCap.addBorrowedBioPassive(EntityConceptRulesHandler.BIO_KEEP_INVENTORY);
            player.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SWORD));
            var deathEvt = new net.minecraftforge.event.entity.living.LivingDeathEvent(player, level.damageSources().generic());
            deathEvt.setCanceled(true);
            MinecraftForge.EVENT_BUS.post(deathEvt);
            h.assertTrue(!player.getPersistentData().getBoolean("abovethememe:has_kept_inv"),
                    "Canceled death event must never snapshot player inventory into TAG_HAS_KEPT_INV");

            keepRule.set(true, level.getServer());
            pCap.addBorrowedBioPassive(EntityConceptRulesHandler.BIO_FORCE_DROP);
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
            java.util.List<ItemEntity> playerDrops = new java.util.ArrayList<>();
            MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingDropsEvent(
                    player, level.damageSources().generic(), playerDrops, 0, true));
            h.assertTrue(playerDrops.isEmpty() && player.getItemBySlot(EquipmentSlot.CHEST).is(Items.NETHERITE_CHESTPLATE),
                    "BIO_FORCE_DROP must not duplicate player equipment while RULE_KEEPINVENTORY=true");
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            pCap.removeBorrowedBioPassive(EntityConceptRulesHandler.BIO_KEEP_INVENTORY);
            pCap.removeBorrowedBioPassive(EntityConceptRulesHandler.BIO_FORCE_DROP);
        } finally {
            keepRule.set(origKeep, level.getServer());
        }

        // 2. Exact XP round-trip (must ignore stale player.totalExperience after enchanting)
        player.setExperienceLevels(0);
        player.setExperiencePoints(0);
        player.totalExperience = 1395; // stale vanilla value after Lv.30 -> Lv.0 enchanting spend
        pCap.getSeveredKeys().remove(HudConceptHandler.KEY_HUD_XP);
        ItemStack staleXpItem = HudConceptHandler.severHudTrait(level, player, pCap, HudConceptHandler.KEY_HUD_XP);
        h.assertTrue(!staleXpItem.isEmpty() && staleXpItem.getOrCreateTag().getInt(com.abovethememe.item.SeveredHudBarItem.TAG_XP_TOTAL) == 0,
                "XP sever at Lv.0 must record 0 points even if stale sp.totalExperience is non-zero");
        HudConceptHandler.applyHudItemToSelf(level, player, staleXpItem);
        h.assertTrue(player.experienceLevel == 0,
                "Stitching Lv.0 XP item must NOT regenerate Lv.30 from stale totalExperience, got=" + player.experienceLevel);

        player.giveExperienceLevels(20);
        ItemStack lv20Item = HudConceptHandler.severHudTrait(level, player, pCap, HudConceptHandler.KEY_HUD_XP);
        h.assertTrue(player.experienceLevel == 0 && HudConceptHandler.applyHudItemToSelf(level, player, lv20Item),
                "XP Lv.20 sever & stitch back must succeed");
        h.assertTrue(player.experienceLevel == 20,
                "XP Lv.20 exact point restoration must match Lv.20, got=" + player.experienceLevel);

        // 3. Bedrock gravity rejection & Dual-half Bed severing
        BlockPos bedrockPos = base.offset(0, 0, 2);
        level.setBlock(bedrockPos, Blocks.BEDROCK.defaultBlockState(), 3);
        h.assertTrue(!BlockPhysicsTraitHandler.canAcceptGravityGraft(level, bedrockPos, level.getBlockState(bedrockPos)),
                "Bedrock must reject GRAFT_GRAVITY");

        BlockPos footPos = base.offset(2, 0, 2);
        BlockPos headPos = footPos.north();
        BlockMechanicManager.clearBlockMask(level, footPos);
        BlockMechanicManager.clearBlockMask(level, headPos);
        level.setBlock(footPos, Blocks.RED_BED.defaultBlockState()
                .setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.NORTH)
                .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT), 3);
        level.setBlock(headPos, Blocks.RED_BED.defaultBlockState()
                .setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.NORTH)
                .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), 3);
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, footPos, BlockMechanicManager.BLOCK_EXPLOSIVE, "block_explosive", player),
                "Severing Bed foot half must succeed");
        h.assertTrue(BlockMechanicManager.hasFlag(level, footPos, BlockMechanicManager.BLOCK_EXPLOSIVE)
                        && BlockMechanicManager.hasFlag(level, headPos, BlockMechanicManager.BLOCK_EXPLOSIVE),
                "Severing Bed foot half must mark BOTH foot and head halves");
        BlockMechanicManager.clearBlockMask(level, footPos);

        // 4. Dud TNT ExplosionEvent.Detonate guard & EndCrystal projectile hurt guard
        BlockPos dudTntPos = base.offset(4, 0, 2);
        level.setBlock(dudTntPos, Blocks.TNT.defaultBlockState(), 3);
        BlockMechanicManager.setBlockFlag(level, dudTntPos, BlockMechanicManager.BLOCK_EXPLOSIVE);
        var exp = new net.minecraft.world.level.Explosion(level, null, null, null,
                dudTntPos.getX() + 0.5, dudTntPos.getY() + 0.5, dudTntPos.getZ() + 0.5, 4.0f, false,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        exp.getToBlow().add(dudTntPos);
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.ExplosionEvent.Detonate(level, exp, java.util.List.of()));
        h.assertTrue(!exp.getToBlow().contains(dudTntPos) && level.getBlockState(dudTntPos).isAir(),
                "ExplosionEvent.Detonate must intercept BLOCK_EXPLOSIVE TNT cleanly without chain ignition");

        var dudCrystal = new net.minecraft.world.entity.boss.enderdragon.EndCrystal(
                level, base.getX() + 5.5, base.getY() + 1.0, base.getZ() + 2.5);
        dudCrystal.getPersistentData().putBoolean(BlockPhysicsTraitHandler.TAG_SEVERED_EXPLOSIVE, true);
        level.addFreshEntity(dudCrystal);
        dudCrystal.hurt(level.damageSources().generic(), 5.0f);
        h.assertTrue(dudCrystal.isRemoved(),
                "EndCrystal with TAG_SEVERED_EXPLOSIVE hit by projectile/generic source must vanish cleanly via EndCrystalMixin");

        // 5. Time-Stop: Native NoGravity preservation on SmallFireball, auto-thaw outside zone, & invuln-frame burst damage
        var fireball = new net.minecraft.world.entity.projectile.SmallFireball(level, base.getX() + 1.5, base.getY() + 1.5, base.getZ() + 4.5, 0.2, 0.0, 0.0);
        fireball.setNoGravity(true);
        level.addFreshEntity(fireball);
        WorldConceptHandler.suspendEntityInTimeStop(fireball);
        WorldConceptHandler.thawNonLivingIfSuspended(fireball);
        h.assertTrue(fireball.isNoGravity(), "SmallFireball innate NoGravity=true must be preserved on Time-Stop thaw");
        fireball.discard();

        Zombie tsBurstVictim = new Zombie(EntityType.ZOMBIE, level);
        tsBurstVictim.moveTo(base.getX() + 3.5, base.getY(), base.getZ() + 4.5);
        tsBurstVictim.setHealth(tsBurstVictim.getMaxHealth());
        level.addFreshEntity(tsBurstVictim);
        var tsCap = SeveredCapabilityProvider.get(tsBurstVictim).orElseThrow();
        tsBurstVictim.invulnerableTime = 20;
        tsCap.addDelayedBurstDamage(8.0f);
        float hpBefore = tsBurstVictim.getHealth();
        WorldConceptHandler.detonateTimeStopBurst(level, tsBurstVictim, tsCap);
        h.assertTrue(tsBurstVictim.getHealth() < hpBefore,
                "detonateTimeStopBurst must clear invulnerableTime and apply delayed burst damage");
        tsBurstVictim.discard();

        // 6. Paper & world validation guards + Personal storm cloud modulo fix
        ItemStack uiPaper = JsonTraitPaperItem.createBlockUiPaper("minecraft:chest", "箱子",
                net.minecraft.nbt.NbtUtils.writeBlockState(Blocks.CHEST.defaultBlockState()),
                false, new net.minecraft.nbt.CompoundTag(), level.dimension().location().toString(), base.asLong());
        ItemStack portalPaper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "portal_pair", "任意门", "portal");
        Zombie testMob = new Zombie(EntityType.ZOMBIE, level);
        h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, testMob, uiPaper) != null
                        && testMob.getPersistentData().contains(
                        com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI),
                "KIND_BLOCK_UI paper must graft entity UI via applyPaperPermanentlyToEntity");
        h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, testMob, portalPaper) != null
                        && SeveredCapabilityProvider.get(testMob)
                        .map(c -> c.getBorrowedActiveSkills().stream().anyMatch(s -> s.startsWith("portal_pair_player|")))
                        .orElse(false),
                "portal_pair paper must graft portal_pair_player via applyPaperPermanentlyToEntity");
        h.assertTrue(ConceptItemGrafting.canGraft(new ItemStack(Items.STICK), portalPaper),
                "ConceptItemGrafting.canGraft must now accept concept rule papers like portal_pair on items");
        testMob.discard();

        level.setWeatherParameters(6000, 0, true, false);
        level.setRainLevel(1.0f);
        level.setThunderLevel(0.0f);
        h.assertTrue(WorldConceptHandler.severWorldRule(level, player, WorldConceptHandler.KEY_WEATHER_THUNDER).isEmpty(),
                "severWorldRule must reject KEY_WEATHER_THUNDER during rain-only weather");
        level.setWeatherParameters(6000, 0, false, false);
        level.setRainLevel(0.0f);
        level.setThunderLevel(0.0f);
        level.updateSkyBrightness();

        var endermanVictim = EntityType.ENDERMAN.create(level);
        h.assertTrue(endermanVictim != null, "Expected Enderman for storm stepCounter check");
        endermanVictim.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        level.addFreshEntity(endermanVictim);
        float emHpBefore = endermanVictim.getHealth();
        WorldConceptHandler.tickStormCloudAt(level, endermanVictim.getX(), endermanVictim.getY() + 2.0, endermanVictim.getZ(),
                false, null, 3);
        h.assertTrue(endermanVictim.getHealth() < emHpBefore,
                "tickStormCloudAt with stepCounter % 3 == 0 must deal water damage regardless of gameTime % 5");
        endermanVictim.discard();

        // 7. Re-audit regression checks: BLOCK_FLOW_CLONE gravity/fragile rejection, 64-bit XP, invuln Time-Stop guard, Creative HUD bar shrink
        BlockPos clonePos = base.offset(1, 0, 2);
        BlockMechanicManager.clearBlockMask(level, clonePos);
        level.setBlock(clonePos, Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
        BlockMechanicManager.setBlockFlag(level, clonePos, BlockMechanicManager.BLOCK_FLOW_CLONE);
        h.assertTrue(!BlockPhysicsTraitHandler.canAcceptGravityGraft(level, clonePos, level.getBlockState(clonePos)),
                "BLOCK_FLOW_CLONE blocks must reject GRAFT_GRAVITY to prevent duplication");
        BlockMechanicManager.clearBlockMask(level, clonePos);

        BlockPos railPos = base.offset(1, 0, 3);
        level.setBlock(railPos, Blocks.RAIL.defaultBlockState(), 3);
        h.assertTrue(!BlockMechanicManager.canCloneFlowBlock(level, railPos, level.getBlockState(railPos)),
                "canCloneFlowBlock must reject fragile/non-full blocks like Rail");

        long xp30k = HudConceptHandler.totalXpForLevel(30000);
        h.assertTrue(xp30k > 0L && HudConceptHandler.levelFromTotalXp(xp30k) == 30000,
                "64-bit XP math must round-trip Lv.30000 without overflow, got=" + HudConceptHandler.levelFromTotalXp(xp30k));

        Zombie invulnMob = new Zombie(EntityType.ZOMBIE, level);
        invulnMob.setInvulnerable(true);
        invulnMob.setHealth(invulnMob.getMaxHealth());
        level.addFreshEntity(invulnMob);
        var invCap = SeveredCapabilityProvider.get(invulnMob).orElseThrow();
        invCap.addDelayedBurstDamage(50.0f);
        WorldConceptHandler.detonateTimeStopBurst(level, invulnMob, invCap);
        h.assertTrue(invulnMob.isAlive() && invulnMob.getHealth() == invulnMob.getMaxHealth(),
                "detonateTimeStopBurst must not damage invulnerable entities");
        invulnMob.discard();

        player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        player.setExperienceLevels(0);
        player.setExperiencePoints(0);
        ItemStack creativeXpBar = com.abovethememe.item.SeveredHudBarItem.createXp("Tester", 5, 55L);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, creativeXpBar);
        var useRes = creativeXpBar.use(level, player, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(useRes.getObject().isEmpty(),
                "SeveredHudBarItem.use() in Creative must return ItemStack.EMPTY for payload bars");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);

        // 8. Round-3 audit regression checks: XP overflow bound, mixed-op attr sever + no repeat sever, PvP/Creative guard, cureKindness sword cleanup
        long maxXp = HudConceptHandler.totalXpForLevel(Integer.MAX_VALUE);
        int boundedLvl = HudConceptHandler.levelFromTotalXp(Long.MAX_VALUE);
        h.assertTrue(maxXp > 0L && boundedLvl > 30000 && boundedLvl <= 100_000_000,
                "Overflow-clamped XP calculation must stay positive & bounded without hanging, got=" + boundedLvl);

        ItemStack mixedSword = new ItemStack(Items.IRON_SWORD);
        mixedSword.addAttributeModifier(Attributes.ATTACK_DAMAGE,
                new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        java.util.UUID.randomUUID(), "TestAdd", 5.0,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION),
                EquipmentSlot.MAINHAND);
        mixedSword.addAttributeModifier(Attributes.ATTACK_DAMAGE,
                new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        java.util.UUID.randomUUID(), "TestMult", 0.25,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL),
                EquipmentSlot.MAINHAND);
        ItemStack attrPaper = com.abovethememe.core.conceptknife.ItemMechanicInspector.severItemTrait(
                mixedSword, com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_ATTR, 0,
                "mainhand|minecraft:generic.attack_damage");
        h.assertTrue(!attrPaper.isEmpty()
                        && attrPaper.getOrCreateTag().getInt(JsonTraitPaperItem.TAG_ITEM_OP) == 0
                        && Math.abs(attrPaper.getOrCreateTag().getDouble(JsonTraitPaperItem.TAG_MOD_VALUE) - 5.0) < 1e-4,
                "Mixed-op attribute sever must NOT sum ADDITION + MULTIPLY_TOTAL into an inflated multiplier");
        ItemStack repeatAttrPaper = com.abovethememe.core.conceptknife.ItemMechanicInspector.severItemTrait(
                mixedSword, com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_ATTR, 0,
                "mainhand|minecraft:generic.attack_damage");
        h.assertTrue(repeatAttrPaper.isEmpty(),
                "TAG_SEVERED_ATTRS must block infinite repeat severing of the same slot attribute");

        player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        h.assertTrue(ConceptKnifeDispatcher.canConceptKnifeCut(null, player),
                "Concept Knife cuts through Creative protection (concept > invincibility)");
        h.assertTrue(ConceptKnifeDispatcher.canPlayerConceptAttack(null, player),
                "OOB anomalies and concept effects must also affect Creative players");
        player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        h.assertTrue(!ConceptKnifeDispatcher.canConceptKnifeCut(null, player),
                "Spectator players remain protected from Concept Knife");
        h.assertTrue(!ConceptKnifeDispatcher.canPlayerConceptAttack(null, player),
                "Spectator players remain protected from concept effects");
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);

        KindnessManager.bindSwordToEntity(player, null);
        h.assertTrue(KindnessManager.hasSwordInInventory(player), "Player must hold KindnessSword after attach");
        KindnessManager.cureKindness(level, player);
        h.assertTrue(!KindnessManager.hasSwordInInventory(player),
                "cureKindness must remove KindnessSwordItem from player inventory");

        // Stealth return: backpack/hunger HUD items + cut health bar stitch-back
        player.getInventory().clearContent();
        player.getInventory().setItem(12, new ItemStack(Items.APPLE, 4));
        ISeveredCapability stealthCap = SeveredCapabilityProvider.get(player).orElseThrow();
        ItemStack stolenBp = com.abovethememe.core.conceptknife.HudConceptHandler.severHudTrait(
                level, player, stealthCap, com.abovethememe.core.conceptknife.HudConceptHandler.KEY_HUD_BACKPACK);
        ItemStack stolenHunger = com.abovethememe.core.conceptknife.HudConceptHandler.severHudTrait(
                level, player, stealthCap, com.abovethememe.core.conceptknife.HudConceptHandler.KEY_HUD_HUNGER);
        h.assertTrue(!stolenBp.isEmpty() && !stolenHunger.isEmpty()
                        && stealthCap.hasSeveredKey(com.abovethememe.core.conceptknife.HudConceptHandler.KEY_HUD_BACKPACK)
                        && stealthCap.hasSeveredKey(com.abovethememe.core.conceptknife.HudConceptHandler.KEY_HUD_HUNGER),
                "Expected backpack and hunger bar to be severed");
        player.setShiftKeyDown(true);
        h.assertTrue(com.abovethememe.core.conceptknife.HudConceptHandler.applyHudItemToTarget(level, player, player, stolenBp),
                "Stealth return of severed backpack failed");
        h.assertTrue(com.abovethememe.core.conceptknife.HudConceptHandler.applyHudItemToTarget(level, player, player, stolenHunger),
                "Stealth return of severed hunger bar failed");
        player.setShiftKeyDown(false);
        h.assertTrue(!stealthCap.hasSeveredKey(com.abovethememe.core.conceptknife.HudConceptHandler.KEY_HUD_BACKPACK)
                        && !stealthCap.hasSeveredKey(com.abovethememe.core.conceptknife.HudConceptHandler.KEY_HUD_HUNGER)
                        && player.getInventory().getItem(12).is(Items.APPLE)
                        && player.getInventory().getItem(12).getCount() == 4,
                "Stealth HUD return must unlock backpack & hunger and restore packed apples");
        float cutHp = ConceptKnifeDispatcher.cutEntityHealthBar(
                player, player, ConceptKnifeDispatcher.BorrowedForm.DEFAULT, 0.5f, false, false);
        h.assertTrue(cutHp > 0.0f && stealthCap.getMaxHealthCutFactor() < 0.99,
                "cutEntityHealthBar must reduce maxHealthCutFactor");
        float restoredHp = ConceptKnifeDispatcher.restoreHealthBarCut(player, cutHp);
        h.assertTrue(restoredHp > 0.0f && stealthCap.getMaxHealthCutFactor() >= 0.995,
                "restoreHealthBarCut must stitch back severed max health factor");

        // Player-target interaction audit regressions:
        h.assertTrue(!ServerConfig.RESPECT_VANILLA_PVP_FOR_CONCEPT_EFFECTS.get(),
                "respectVanillaPvpForConceptEffects must default to false so OOB effects work on players");

        ServerPlayer targetPeer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "PeerTargetQA"));
        BlockPos peerPos = h.absolutePos(new BlockPos(5, 2, 5));
        targetPeer.moveTo(peerPos.getX() + 0.5, peerPos.getY(), peerPos.getZ() + 0.5);
        targetPeer.setGameMode(GameType.SURVIVAL);
        targetPeer.setHealth(targetPeer.getMaxHealth());
        targetPeer.getInventory().clearContent();

        // 1) Universal player targeting: respawn_bind can bind onto another Survival player, and Spectator always rejects with CONSUME
        ItemStack bindPaper = JsonTraitPaperItem.createGenericConceptPaper(
                0, "respawn_bind", "灵魂重生锚", "Tester");
        bindPaper.setCount(2);
        var bindRes = bindPaper.interactLivingEntity(player, targetPeer, InteractionHand.MAIN_HAND);
        h.assertTrue(bindRes == net.minecraft.world.InteractionResult.SUCCESS
                        && targetPeer.getUUID().equals(SeveredCapabilityProvider.get(player).map(ISeveredCapability::getRespawnAnchorEntityUuid).orElse(null)),
                "respawn_bind on another player must succeed and bind respawn anchor, got=" + bindRes);
        SeveredCapabilityProvider.get(player).ifPresent(c -> c.setRespawnAnchorEntityUuid(null));
        targetPeer.setGameMode(GameType.SPECTATOR);
        var bindSpecRes = bindPaper.interactLivingEntity(player, targetPeer, InteractionHand.MAIN_HAND);
        h.assertTrue(bindSpecRes == net.minecraft.world.InteractionResult.CONSUME,
                "respawn_bind on Spectator must return CONSUME (never PASS), got=" + bindSpecRes);
        targetPeer.setGameMode(GameType.SURVIVAL);

        ItemStack bitterPotato = new ItemStack(ModItems.BITTER_POTATO.get());
        targetPeer.setGameMode(GameType.SPECTATOR);
        var bpSpecRes = bitterPotato.interactLivingEntity(player, targetPeer, InteractionHand.MAIN_HAND);
        h.assertTrue(bpSpecRes == net.minecraft.world.InteractionResult.CONSUME,
                "BitterPotato on Spectator must return CONSUME (never PASS), got=" + bpSpecRes);

        ItemStack badge = MadubiaoBadgeItem.createFresh();
        var badgeSpecRes = badge.interactLivingEntity(player, targetPeer, InteractionHand.MAIN_HAND);
        h.assertTrue(badgeSpecRes == net.minecraft.world.InteractionResult.CONSUME,
                "MadubiaoBadge on Spectator must return CONSUME (never PASS), got=" + badgeSpecRes);

        targetPeer.setGameMode(GameType.SURVIVAL);

        // 2) Spectator GameMode core unlock: pasting SPECTATOR core sets tag, SURVIVAL core restores SURVIVAL
        ItemStack specCore = com.abovethememe.item.SeveredHudBarItem.createGameMode("PeerTargetQA", GameType.SPECTATOR);
        h.assertTrue(HudConceptHandler.applyHudItemToTarget(level, player, targetPeer, specCore),
                "Pasting SPECTATOR GameMode core onto Survival peer must succeed");
        h.assertTrue(targetPeer.isSpectator()
                        && targetPeer.getPersistentData().getBoolean(HudConceptHandler.TAG_GAMEMODE_CORE_SPECTATOR),
                "Peer turned Spectator by core must carry TAG_GAMEMODE_CORE_SPECTATOR");
        var specHudRes = com.abovethememe.item.SeveredHudBarItem.createHunger("Tester", 10)
                .interactLivingEntity(player, targetPeer, InteractionHand.MAIN_HAND);
        h.assertTrue(specHudRes == net.minecraft.world.InteractionResult.CONSUME,
                "Non-gamemode HUD bar on Spectator must return CONSUME (never PASS), got=" + specHudRes);
        ItemStack survCore = com.abovethememe.item.SeveredHudBarItem.createGameMode("PeerTargetQA", GameType.SURVIVAL);
        h.assertTrue(HudConceptHandler.applyHudItemToTarget(level, player, targetPeer, survCore),
                "Pasting SURVIVAL GameMode core back onto core-Spectator peer must unlock & succeed");
        h.assertTrue(!targetPeer.isSpectator()
                        && !targetPeer.getPersistentData().getBoolean(HudConceptHandler.TAG_GAMEMODE_CORE_SPECTATOR),
                "Restoring SURVIVAL core must restore Survival mode and clear TAG_GAMEMODE_CORE_SPECTATOR");

        // 3) Kindness Meme bio passive paper infects Player targets directly
        boolean prevExemptFake = ServerConfig.EXEMPT_FAKE_PLAYERS.get();
        ServerConfig.EXEMPT_FAKE_PLAYERS.set(false);
        try {
            ItemStack kindPaper = JsonTraitPaperItem.createBioPassivePaper(NativeMobMechanicEngine.BIO_KINDNESS_MEME, "Evangelist");
            var kindRes = kindPaper.interactLivingEntity(player, targetPeer, InteractionHand.MAIN_HAND);
            h.assertTrue(kindRes.consumesAction()
                            && KindnessCapabilityProvider.get(targetPeer).map(IKindnessCapability::isInfected).orElse(false),
                    "BIO_KINDNESS_MEME paper must directly infect another Player target");
            KindnessManager.cureKindness(level, targetPeer);
        } finally {
            ServerConfig.EXEMPT_FAKE_PLAYERS.set(prevExemptFake);
        }

        player.getInventory().clearContent();
        targetPeer.getInventory().clearContent();

        AboveTheMemeMod.LOGGER.info("AUDIT_REGRESSION_SUITE_PASS");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 120)
    public static void authenticTraitsAndLiquefactionSuite(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        BlockPos base = h.absolutePos(new BlockPos(2, 2, 2));

        // 1. Living Liquefaction: wafer-flat ground puddle hitbox + jump suppression + downhill pouring + fluid dampening
        var liqPig = new net.minecraft.world.entity.animal.Pig(EntityType.PIG, level);
        liqPig.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        level.addFreshEntity(liqPig);
        ItemStack waterFlowPaper = JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "fluid_flow_water", "水");
        h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, liqPig, waterFlowPaper) != null,
                "Applying fluid_flow_water onto Pig must succeed");
        h.assertTrue(LivingLiquefactionHandler.isActivelyLiquefied(liqPig) && !liqPig.isPushable(),
                "Liquefied Pig must be actively liquefied and non-pushable like fluid");
        h.assertTrue(liqPig.getBbHeight() <= 0.25f && liqPig.getBbWidth() >= 1.0f,
                "Liquefied Pig must flatten onto the ground (<=0.25f tall, >=1.0f wide), got "
                        + liqPig.getBbWidth() + "x" + liqPig.getBbHeight());
        liqPig.setDeltaMovement(0.0, 0.42, 0.0);
        liqPig.tick();
        h.assertTrue(liqPig.getDeltaMovement().y <= 0.15,
                "Liquefied mob must suppress kangaroo-hopping, vy=" + liqPig.getDeltaMovement().y);
        liqPig.hurt(level.damageSources().generic(), 4.0f);
        h.assertTrue(liqPig.getHealth() >= liqPig.getMaxHealth() - 3.1f,
                "Liquefied Pig must reduce blunt physical impact by 25%, hp=" + liqPig.getHealth());
        liqPig.discard();

        // 1b. Multi-step downhill pouring toward drop-off 2 blocks away inside 10x26x10 arena interior
        for (int dx = 1; dx <= 3; dx++) {
            for (int dz = 1; dz <= 3; dz++) {
                level.setBlock(base.offset(dx, 1, dz), Blocks.STONE.defaultBlockState(), 3);
                level.setBlock(base.offset(dx, 2, dz), Blocks.AIR.defaultBlockState(), 3);
            }
            level.setBlock(base.offset(dx, 2, 0), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(base.offset(dx, 2, 4), Blocks.STONE.defaultBlockState(), 3);
        }
        for (int dz = 1; dz <= 3; dz++) {
            level.setBlock(base.offset(0, 2, dz), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(base.offset(4, 1, dz), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(base.offset(4, 2, dz), Blocks.AIR.defaultBlockState(), 3);
        }
        var flowPig = new net.minecraft.world.entity.animal.Pig(EntityType.PIG, level);
        flowPig.moveTo(base.getX() + 2.5, base.getY() + 2.0, base.getZ() + 2.5);
        level.addFreshEntity(flowPig);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, flowPig, waterFlowPaper);
        flowPig.setOnGround(true);
        double flowStartX = flowPig.getX();
        for (int t = 0; t < 10; t++) {
            flowPig.tickCount++;
            flowPig.tick();
        }
        h.assertTrue(flowPig.getX() > flowStartX + 0.20,
                "Liquefied Pig must detect drop-off 2 blocks away and flow +X, moved=" + (flowPig.getX() - flowStartX));
        flowPig.discard();
        for (int dx = 1; dx <= 3; dx++) {
            for (int dz = 1; dz <= 3; dz++) {
                level.setBlock(base.offset(dx, 1, dz), Blocks.AIR.defaultBlockState(), 3);
            }
            level.setBlock(base.offset(dx, 2, 0), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(base.offset(dx, 2, 4), Blocks.AIR.defaultBlockState(), 3);
        }
        for (int dz = 1; dz <= 3; dz++) {
            level.setBlock(base.offset(0, 2, dz), Blocks.AIR.defaultBlockState(), 3);
        }

        // 1c. Lava liquefaction real-world physics: melt ice, incinerate non-fireproof items, solidify on water-mob contact
        ItemStack lavaFlowPaper = JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "fluid_flow_lava", "岩浆");
        Zombie moltenZom = new Zombie(EntityType.ZOMBIE, level);
        moltenZom.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        moltenZom.setNoAi(true);
        level.addFreshEntity(moltenZom);
        h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, moltenZom, lavaFlowPaper) != null,
                "Applying fluid_flow_lava onto Zombie must succeed");
        BlockPos meltIcePos = base.offset(1, 0, 0);
        level.setBlock(meltIcePos, Blocks.ICE.defaultBlockState(), 3);
        var stickDrop = new net.minecraft.world.entity.item.ItemEntity(
                level, moltenZom.getX(), moltenZom.getY(), moltenZom.getZ(), new ItemStack(Items.STICK));
        var netheriteDrop = new net.minecraft.world.entity.item.ItemEntity(
                level, moltenZom.getX(), moltenZom.getY(), moltenZom.getZ(), new ItemStack(Items.NETHERITE_INGOT));
        level.addFreshEntity(stickDrop);
        level.addFreshEntity(netheriteDrop);
        for (int t = 0; t < 8; t++) {
            moltenZom.tickCount++;
            moltenZom.tick();
        }
        h.assertTrue(level.getBlockState(meltIcePos).is(Blocks.WATER),
                "Lava-liquefied Zombie must melt adjacent ICE into WATER, got=" + level.getBlockState(meltIcePos));
        h.assertTrue(!stickDrop.isAlive() && netheriteDrop.isAlive(),
                "Lava-liquefied Zombie must incinerate non-fireproof stick while sparing netherite ingot (stickAlive="
                        + stickDrop.isAlive() + ", netheriteAlive=" + netheriteDrop.isAlive() + ")");
        level.setBlock(meltIcePos, Blocks.AIR.defaultBlockState(), 3);
        stickDrop.discard();
        netheriteDrop.discard();

        var clashPig = new net.minecraft.world.entity.animal.Pig(EntityType.PIG, level);
        clashPig.moveTo(moltenZom.getX(), moltenZom.getY(), moltenZom.getZ());
        clashPig.setNoAi(true);
        level.addFreshEntity(clashPig);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, clashPig, waterFlowPaper);
        for (int t = 0; t < 4; t++) {
            clashPig.tickCount++;
            moltenZom.tickCount++;
            clashPig.tick();
            moltenZom.tick();
        }
        int clashSolidTicks = SeveredCapabilityProvider.get(moltenZom).map(ISeveredCapability::getLiquidSolidifyTicks).orElse(0);
        h.assertTrue(clashSolidTicks > 0,
                "Water-liquefied Pig touching Lava-liquefied Zombie must solidify Lava Zombie into Obsidian crust, got=" + clashSolidTicks);
        clashPig.discard();
        moltenZom.discard();

        // 2. Portal paper & lava_destroy_items & magma & fire_burn direct entity pasting + heat immunity
        ItemStack portalSpecialPaper = JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "portal", "下界传送门");
        h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, portalSpecialPaper) != null,
                "Portal BLOCK_SPECIAL paper must now be directly pasteable onto entities/players");
        h.assertTrue(NativeMobMechanicEngine.collectAllAvailableActiveSkills(player).stream()
                        .anyMatch(s -> s.startsWith("portal_blink|")),
                "Portal paper pasted on player must register portal_blink active skill");

        Zombie hotZombie = new Zombie(EntityType.ZOMBIE, level);
        hotZombie.moveTo(base.getX() + 1.5, base.getY(), base.getZ() + 0.5);
        level.addFreshEntity(hotZombie);
        ItemStack magmaPaper = JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "magma", "岩浆块");
        ItemStack lavaDestroyPaper = JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "lava_destroy_items", "岩浆");
        h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, hotZombie, magmaPaper) != null,
                "magma paper must paste onto Zombie");
        h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, lavaDestroyPaper) != null,
                "lava_destroy_items paper must now paste directly onto entities/players");
        var hotDmgEvt = new net.minecraftforge.event.entity.living.LivingHurtEvent(
                hotZombie, level.damageSources().hotFloor(), 4.0f);
        MinecraftForge.EVENT_BUS.post(hotDmgEvt);
        h.assertTrue(hotDmgEvt.isCanceled(), "magma trait must grant real HOT_FLOOR immunity");
        var fireDmgEvt = new net.minecraftforge.event.entity.living.LivingHurtEvent(
                player, level.damageSources().inFire(), 4.0f);
        MinecraftForge.EVENT_BUS.post(fireDmgEvt);
        h.assertTrue(fireDmgEvt.isCanceled(), "lava_destroy_items on player must grant real IN_FIRE immunity");
        hotZombie.discard();

        // 3. BLOCK_EXPLOSIVE ("bio:explosive_body") triggers on Players too + Peeled Concept Rules stay block-graftable
        ItemStack explosivePaper = JsonTraitPaperItem.createGenericConceptPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_explosive", "爆炸体", "TNT");
        ItemStack netherClimPaper = JsonTraitPaperItem.createGenericConceptPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "climate_nether", "下界炽热", "下界");
        h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, explosivePaper) != null,
                "block_explosive must apply cleanly to Player");
        h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, netherClimPaper) != null,
                "climate_nether must apply cleanly to Player");
        player.getPersistentData().remove(BlockPhysicsTraitHandler.TAG_EXPLOSIVE_CD);
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingHurtEvent(
                player, level.damageSources().generic(), 1.0f));
        h.assertTrue(player.getPersistentData().getLong(BlockPhysicsTraitHandler.TAG_EXPLOSIVE_CD) > level.getGameTime(),
                "bio:explosive_body must trigger detonation cooldown on Players when hurt");

        player.getInventory().clearContent();
        ConceptKnifeDispatcher.severBorrowedTrait(level, player, player, "bio:" + EntityConceptRulesHandler.BIO_CLIMATE_NETHER);
        ItemStack peeledClimate = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (!st.isEmpty() && "climate_nether".equals(st.getOrCreateTag().getString(JsonTraitPaperItem.TAG_KEY_ID))) {
                peeledClimate = st;
                break;
            }
        }
        h.assertTrue(!peeledClimate.isEmpty() && JsonTraitPaperItem.KIND_CONCEPT_RULE.equals(
                        peeledClimate.getOrCreateTag().getString(JsonTraitPaperItem.TAG_PAPER_KIND)),
                "Peeling climate_nether must restore KIND_CONCEPT_RULE so it stays block-graftable");

        // 4. Semantic enchantment entity-pasting + skill:buff reachability + canGraft no-op guards
        ItemStack protPaper = JsonTraitPaperItem.createItemEnchantPaper("minecraft:protection", 2, "护甲");
        ItemStack fireAspPaper = JsonTraitPaperItem.createItemEnchantPaper("minecraft:fire_aspect", 1, "火焰附加");
        Zombie enchMob = new Zombie(EntityType.ZOMBIE, level);
        level.addFreshEntity(enchMob);
        double armBefore = enchMob.getAttributeValue(Attributes.ARMOR);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, enchMob, protPaper);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, enchMob, fireAspPaper);
        h.assertTrue(enchMob.getAttributeValue(Attributes.ARMOR) == armBefore
                        && EnchantmentHelper.getEnchantmentLevel(Enchantments.ALL_DAMAGE_PROTECTION,enchMob)==2,
                "Protection must participate in native damage calculation without changing armor");
        h.assertTrue(EnchantmentHelper.getFireAspect(enchMob)==1
                        && !com.abovethememe.core.conceptknife.EntityBlockMiningHandler.hasBlockSpecial(enchMob, "fire_burn"),
                "Fire Aspect must use the native fire duration, never a second fire rule");
        enchMob.discard();

        ItemStack nbtStick = new ItemStack(Items.STICK);
        nbtStick.getOrCreateTag().putString("custom", "val");
        ItemStack buffPaper = ItemMechanicInspector.severItemTrait(
                nbtStick, com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "skill:buff");
        ItemStack hostStick = new ItemStack(Items.STICK);
        h.assertTrue(buffPaper.isEmpty()
                        && !ConceptItemGrafting.graftTraitOntoItem(hostStick, buffPaper)
                        && !ConceptItemGrafting.hasLegacyBuffSpecial(hostStick),
                "Removed fake skill:buff paper must not sever or grant legacy buff special");
        ItemStack skinHelm = new ItemStack(Items.IRON_HELMET);
        ItemStack cowSkinPaper = JsonTraitPaperItem.createTraitPaper(ISeveredCapability.TRAIT_MODEL_TEXTURE, "牛", null);
        h.assertTrue(ConceptItemGrafting.canGraft(skinHelm, cowSkinPaper)
                        && ConceptItemGrafting.graftTraitOntoItem(skinHelm, cowSkinPaper),
                "canGraft must allow grafting skin/model papers onto wearable/held items");

        // 5. Block source severing: Light exact level, Sand fluid rejection, Ladder & Sponge & TNT SPECIAL sync, Cactus side hurt, Enclosed Blast
        BlockPos glowPos = base.offset(0, 1, 0);
        level.setBlock(glowPos, Blocks.MAGMA_BLOCK.defaultBlockState(), 3);
        BlockMechanicManager.clearBlockMask(level, glowPos);
        player.getInventory().clearContent();
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, glowPos, BlockMechanicManager.BLOCK_LIGHT, "light", player),
                "Severing light from Magma Block must succeed");
        ItemStack magmaLightPaper = player.getInventory().getItem(0);
        h.assertTrue(magmaLightPaper.getOrCreateTag().getInt(JsonTraitPaperItem.TAG_BLOCK_LIGHT) == 3,
                "Magma light paper must preserve real light level 3, got=" + magmaLightPaper.getOrCreateTag().getInt(JsonTraitPaperItem.TAG_BLOCK_LIGHT));

        BlockPos sandPos = base.offset(0, 0, 1);
        level.setBlock(sandPos, Blocks.SAND.defaultBlockState(), 3);
        BlockMechanicManager.clearBlockMask(level, sandPos);
        ItemStack lavaFlow = JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "fluid_flow_lava", "岩浆");
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, lavaFlow);
        var sandUoc = new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(sandPos),
                        net.minecraft.core.Direction.UP, sandPos, false));
        h.assertTrue(lavaFlow.useOn(sandUoc) == net.minecraft.world.InteractionResult.FAIL,
                "fluid_flow_lava paper must reject non-cloneable FallingBlock Sand without silent no-op");
        player.setShiftKeyDown(false);

        BlockPos spongePos = base.offset(3, 0, 0);
        BlockPos adjWater = spongePos.east();
        level.setBlock(spongePos, Blocks.SPONGE.defaultBlockState(), 3);
        BlockMechanicManager.clearBlockMask(level, spongePos);
        BlockMechanicManager.severBlockTrait(level, spongePos, BlockMechanicManager.BLOCK_SPECIAL, "sponge", player);
        level.setBlock(adjWater, Blocks.WATER.defaultBlockState(), 3);
        h.assertTrue(level.getBlockState(spongePos).is(Blocks.SPONGE) && level.getFluidState(adjWater).is(net.minecraft.tags.FluidTags.WATER),
                "Severed Sponge must NOT absorb adjacent water");

        BlockPos slimePos = base.offset(3, 0, 1);
        level.setBlock(slimePos, Blocks.SLIME_BLOCK.defaultBlockState(), 3);
        BlockMechanicManager.clearBlockMask(level, slimePos);
        BlockMechanicManager.severBlockTrait(level, slimePos, BlockMechanicManager.BLOCK_SPECIAL, "slime", player);
        h.assertTrue(BlockMechanicManager.hasFlag(level, slimePos, BlockMechanicManager.BLOCK_BOUNCE),
                "Severing BLOCK_SPECIAL on Slime must also set BLOCK_BOUNCE");

        BlockPos cactusPos = base.offset(3, 0, 2);
        level.setBlock(cactusPos.below(), Blocks.SAND.defaultBlockState(), 3);
        level.setBlock(cactusPos, Blocks.CACTUS.defaultBlockState(), 3);
        BlockMechanicManager.clearBlockMask(level, cactusPos);
        BlockMechanicManager.severBlockTrait(level, cactusPos, BlockMechanicManager.BLOCK_SPECIAL, "plant_growth", player);
        Zombie cactusVictim = new Zombie(EntityType.ZOMBIE, level);
        cactusVictim.moveTo(cactusPos.getX() + 1.15, cactusPos.getY(), cactusPos.getZ() + 0.5);
        level.addFreshEntity(cactusVictim);
        var cactEvt = new net.minecraftforge.event.entity.living.LivingHurtEvent(
                cactusVictim, level.damageSources().cactus(), 1.0f);
        MinecraftForge.EVENT_BUS.post(cactEvt);
        h.assertTrue(cactEvt.isCanceled(), "Side-contact against severed Cactus must cancel CACTUS damage");
        cactusVictim.discard();

        // 6. Brain skill & bio source severing: Warden sonic boom & Witch magic resist & obs_eff & minecraft:wither
        var warden = EntityType.WARDEN.create(level);
        h.assertTrue(warden != null, "Expected Warden entity");
        warden.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 3.0);
        level.addFreshEntity(warden);
        var wCap = SeveredCapabilityProvider.get(warden).orElseThrow();
        ModMechanicInspector.severNativeActiveSkill(level, warden, wCap, "warden_sonic|minecraft:warden|监守者穿墙音爆", player);
        var sonicHurt = new net.minecraftforge.event.entity.living.LivingHurtEvent(
                player, level.damageSources().sonicBoom(warden), 10.0f);
        MinecraftForge.EVENT_BUS.post(sonicHurt);
        h.assertTrue(sonicHurt.isCanceled(), "Severing warden_sonic from Warden must cancel its SONIC_BOOM damage");
        warden.discard();

        Zombie obsZombie = new Zombie(EntityType.ZOMBIE, level);
        level.addFreshEntity(obsZombie);
        var ozCap = SeveredCapabilityProvider.get(obsZombie).orElseThrow();
        ozCap.addSeveredKey("obs_eff:minecraft:weakness");
        Zombie victim = new Zombie(EntityType.ZOMBIE, level);
        victim.setLastHurtByMob(obsZombie);
        var effEvt = new net.minecraftforge.event.entity.living.MobEffectEvent.Applicable(
                victim, new MobEffectInstance(MobEffects.WEAKNESS, 100, 0));
        MinecraftForge.EVENT_BUS.post(effEvt);
        h.assertTrue(effEvt.getResult() == net.minecraftforge.eventbus.api.Event.Result.DENY,
                "Severed obs_eff:minecraft:weakness must block Weakness from source mob");
        obsZombie.discard();
        victim.discard();

        AboveTheMemeMod.LOGGER.info("AUTHENTIC_TRAITS_AND_LIQUEFACTION_PASS");
        h.succeed();
    }

    @GameTest(template = "arena", timeoutTicks = 160)
    public static void authorBrushLogRewriteAndFileSyncTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var server = level.getServer();
        com.abovethememe.core.authorbrush.StoryDirectorScheduler.clearAllStories();
        com.abovethememe.world.AuthorRealityWorldData.get(server).resetAllForDefaults();
        com.abovethememe.core.authorbrush.RealityLogLedger.clear();
        level.setWeatherParameters(6000, 0, false, false);
        level.setRainLevel(0.0f);
        level.setThunderLevel(0.0f);

        ServerPlayer player = tester(h);
        try {
        player.setGameMode(GameType.CREATIVE);
        player.getInventory().clearContent();
        BlockPos base = h.absolutePos(new BlockPos(3, 2, 3));

        // 1. Written Book resonance acquisition -> grants OOB-Author's Brush
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        book.getOrCreateTag().putString("title", "修改现实手稿");
        h.assertTrue(com.abovethememe.core.authorbrush.AuthorBrushEvents.isRealityResonanceBook(book),
                "Written book with '修改现实' must trigger Author's Brush resonance");
        player.setItemInHand(InteractionHand.MAIN_HAND, book);
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem(
                player, InteractionHand.MAIN_HAND));
        h.assertTrue(com.abovethememe.item.AuthorBrushItem.hasAuthorBrushInInventory(player),
                "Right-clicking resonance written book must grant AuthorBrushItem!");

        // 2. Containment Box rejection
        ItemStack box = new ItemStack(ModItems.CONTAINMENT_BOX.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, box);
        box.use(level, player, InteractionHand.MAIN_HAND);
        h.assertTrue(!ContainmentBoxItem.isSealed(box),
                "Containment Box must REFUSE to seal META OOB-Author's Brush!");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // 3. Concept Knife Meta mutual non-recognition -> exposes ONLY AUTHOR_MANUSCRIPT frame
        var brushEntries = ItemMechanicInspector.collectItemEntries(new ItemStack(ModItems.AUTHOR_BRUSH.get()));
        h.assertTrue(brushEntries.size() == 1 && OobFrameConcept.FrameStyle.AUTHOR_MANUSCRIPT.key().equals(brushEntries.get(0).keyId()),
                "AuthorBrushItem must expose ONLY AUTHOR_MANUSCRIPT frame to Concept Knife! got=" + brushEntries.size());

        // 4. Left-click cataloging & cap-bypass Boss rewrite (hp=5.0, then status=DEAD)
        AbusiveCheatBoss boss = new AbusiveCheatBoss(level);
        boss.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        level.addFreshEntity(boss);
        var bossEntry = com.abovethememe.core.authorbrush.RealityLogLedger.catalogEntity(level, boss, player);
        h.assertTrue(com.abovethememe.core.authorbrush.RealityLogRewriter.applyEdit(server, player, bossEntry.id(), "hp=5.0"),
                "AuthorBrush edit hp=5.0 on boss must succeed");
        h.assertTrue(boss.getHealth() <= 6.0f,
                "Boss HP must bypass damage caps cleanly! hp=" + boss.getHealth());
        h.assertTrue(com.abovethememe.core.authorbrush.RealityLogRewriter.applyEdit(server, player, bossEntry.id(), "status=DEAD"),
                "AuthorBrush edit status=DEAD on boss must succeed");
        h.assertTrue(!boss.isAlive(), "Boss edited to status=DEAD must die cleanly!");
        boss.discard();

        // 5. Damage log & REDACT heal back
        Zombie dmgZombie = new Zombie(EntityType.ZOMBIE, level);
        dmgZombie.moveTo(base.getX() + 2.5, base.getY(), base.getZ() + 0.5);
        level.addFreshEntity(dmgZombie);
        float fullHp = dmgZombie.getHealth();
        dmgZombie.hurt(level.damageSources().generic(), 6.0f);
        h.assertTrue(dmgZombie.getHealth() < fullHp, "Zombie should take 6 dmg");
        var dmgEntry = com.abovethememe.core.authorbrush.RealityLogLedger.getEntriesSnapshot().stream()
                .filter(e -> e.category() == com.abovethememe.core.authorbrush.RealityLogEntry.Category.DAMAGE
                        && e.entityUuids().contains(dmgZombie.getUUID()))
                .reduce((a, b) -> b).orElse(null);
        h.assertTrue(dmgEntry != null, "DAMAGE event must be recorded for >=4.0 damage");
        h.assertTrue(com.abovethememe.core.authorbrush.RealityLogRewriter.applyRedact(server, player, dmgEntry.id()),
                "Redacting DAMAGE entry must succeed");
        h.assertTrue(dmgZombie.getHealth() >= fullHp - 0.1f,
                "Redacting DAMAGE entry must restore victim HP! hp=" + dmgZombie.getHealth());
        dmgZombie.discard();

        // 6. SPAWN species rewrite (Zombie -> Pig)
        Zombie spZombie = new Zombie(EntityType.ZOMBIE, level);
        BlockPos spPos = h.absolutePos(new BlockPos(4, 2, 2));
        spZombie.moveTo(spPos.getX() + 0.5, spPos.getY(), spPos.getZ() + 0.5);
        level.addFreshEntity(spZombie);
        var spawnEntry = com.abovethememe.core.authorbrush.RealityLogLedger.getEntriesSnapshot().stream()
                .filter(e -> e.category() == com.abovethememe.core.authorbrush.RealityLogEntry.Category.SPAWN
                        && e.entityUuids().contains(spZombie.getUUID()))
                .reduce((a, b) -> b).orElse(null);
        h.assertTrue(spawnEntry != null, "SPAWN event must be recorded");
        h.assertTrue(com.abovethememe.core.authorbrush.RealityLogRewriter.applyEdit(server, player, spawnEntry.id(), "minecraft:pig x1"),
                "Editing SPAWN species to pig must succeed");
        h.assertTrue(spZombie.isRemoved(), "Original Zombie from SPAWN rewrite must be discarded");
        var pigs = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class, new AABB(spPos).inflate(4.0));
        h.assertTrue(!pigs.isEmpty(), "Pig must spawn in place of rewritten Zombie SPAWN!");
        pigs.forEach(Entity::discard);

        // 7. ITEM rewrite + META anti-dupe protection
        ItemStack cobble = new ItemStack(Items.COBBLESTONE, 3);
        player.getInventory().add(cobble.copy());
        com.abovethememe.core.authorbrush.RealityLogLedger.recordItemEvent(player, cobble);
        var itemEntry = com.abovethememe.core.authorbrush.RealityLogLedger.getEntriesSnapshot().stream()
                .filter(e -> e.category() == com.abovethememe.core.authorbrush.RealityLogEntry.Category.ITEM)
                .reduce((a, b) -> b).orElse(null);
        h.assertTrue(itemEntry != null, "ITEM entry must be recorded");
        h.assertTrue(!com.abovethememe.core.authorbrush.RealityLogRewriter.applyEdit(
                        server, player, itemEntry.id(), "Steve obtained abovethememe:author_brush x1"),
                "ITEM rewrite must FORBID conjuring 10+ META items!");
        h.assertTrue(com.abovethememe.core.authorbrush.RealityLogRewriter.applyEdit(
                        server, player, itemEntry.id(), "Steve obtained 钻石 x3"),
                "ITEM rewrite to 钻石 x3 must succeed");
        h.assertTrue(player.getInventory().countItem(Items.DIAMOND) >= 3,
                "Player inventory must now hold 3 Diamonds!");

        // 8. EXPLOSION block snapshot & restoration
        BlockPos expCenter = h.absolutePos(new BlockPos(2, 2, 5));
        level.setBlock(expCenter.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(expCenter, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        var expList = new ArrayList<BlockPos>();
        expList.add(expCenter);
        var exp = new net.minecraft.world.level.Explosion(level, null, expCenter.getX(), expCenter.getY(), expCenter.getZ(),
                2.0f, false, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY, expList);
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.ExplosionEvent.Detonate(level, exp, new ArrayList<>()));
        level.setBlock(expCenter, Blocks.AIR.defaultBlockState(), 3);
        var expEntry = com.abovethememe.core.authorbrush.RealityLogLedger.getEntriesSnapshot().stream()
                .filter(e -> e.category() == com.abovethememe.core.authorbrush.RealityLogEntry.Category.EXPLOSION)
                .reduce((a, b) -> b).orElse(null);
        h.assertTrue(expEntry != null, "EXPLOSION entry must be recorded");
        h.assertTrue(com.abovethememe.core.authorbrush.RealityLogRewriter.applyRedact(server, player, expEntry.id()),
                "Redacting EXPLOSION must restore blocks");
        h.assertTrue(level.getBlockState(expCenter).is(Blocks.GOLD_BLOCK),
                "GOLD_BLOCK destroyed by explosion must be restored cleanly!");
        level.setBlock(expCenter, Blocks.AIR.defaultBlockState(), 3);

        boolean priorFinalized = ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED.get();
        try {
            ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED.set(false);
            // 9. ANOMALY <100% redact vs 100% [LOCKED] rejection
            var vPartial = EntityType.VILLAGER.create(level);
            var vLocked = EntityType.VILLAGER.create(level);
            h.assertTrue(vPartial != null && vLocked != null, "Villagers must instantiate");
            level.addFreshEntity(vPartial);
            level.addFreshEntity(vLocked);
            MadubiaoCapabilityProvider.get(vLocked).ifPresent(c -> { c.setHasBadge(true); c.setProgress(100.0f); });
            MadubiaoCapabilityProvider.get(vPartial).ifPresent(c -> { c.setHasBadge(true); c.setProgress(40.0f); });
            com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(level, vPartial, "OOB-Madubiao", 1, 40.0f);
            com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(level, vLocked, "OOB-Madubiao", 3, 100.0f);
            var partialEntry = com.abovethememe.core.authorbrush.RealityLogLedger.getEntriesSnapshot().stream()
                    .filter(e -> e.entityUuids().contains(vPartial.getUUID())
                            && e.category() == com.abovethememe.core.authorbrush.RealityLogEntry.Category.ANOMALY)
                    .findFirst().orElse(null);
            var lockedEntry = com.abovethememe.core.authorbrush.RealityLogLedger.getEntriesSnapshot().stream()
                    .filter(e -> e.entityUuids().contains(vLocked.getUUID())
                            && e.category() == com.abovethememe.core.authorbrush.RealityLogEntry.Category.ANOMALY)
                    .findFirst().orElse(null);
            h.assertTrue(partialEntry != null && !partialEntry.locked() && lockedEntry != null && lockedEntry.locked(),
                    "Partial anomaly must be unlocked while 100% anomaly must be [LOCKED]");
            h.assertTrue(com.abovethememe.core.authorbrush.RealityLogRewriter.applyRedact(server, player, partialEntry.id()),
                    "Redacting <100% anomaly must succeed");
            h.assertTrue(!MadubiaoCapabilityProvider.get(vPartial).map(IMadubiaoCapability::hasBadge).orElse(true),
                    "Partially afflicted villager must be cured after anomaly redact");
            h.assertTrue(!com.abovethememe.core.authorbrush.RealityLogRewriter.applyEdit(server, player, lockedEntry.id(), "progress=10%")
                            && !com.abovethememe.core.authorbrush.RealityLogRewriter.applyRedact(server, player, lockedEntry.id()),
                    "100% [LOCKED] anomaly must reject both EDIT and REDACT when canRewriteFinalized=false!");
            vPartial.discard();
            vLocked.discard();

        } finally {
            ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED.set(priorFinalized);
        }

        // 10. Real disk logs/oob_reality.log external Ctrl+S hot-sync test
        com.abovethememe.core.authorbrush.ExternalRealityLogWatcher.writeSnapshot(server);
        java.nio.file.Path logPath = com.abovethememe.core.authorbrush.ExternalRealityLogWatcher.resolveRealityLogPath(server);
        h.assertTrue(java.nio.file.Files.exists(logPath), "logs/oob_reality.log must be generated on disk");
        try {
            String diskTxt = java.nio.file.Files.readString(logPath, java.nio.charset.StandardCharsets.UTF_8);
            String modifiedTxt = diskTxt.replace("weather=CLEAR", "weather=THUNDER").replace("weather=RAIN", "weather=THUNDER");
            java.nio.file.Files.writeString(logPath, modifiedTxt, java.nio.charset.StandardCharsets.UTF_8);
            int applied = com.abovethememe.core.authorbrush.ExternalRealityLogWatcher.pollExternalChangesNow(server, player);
            h.assertTrue(applied >= 1 && level.isThundering(),
                    "External modification of logs/oob_reality.log to THUNDER must hot-sync into real world weather! applied=" + applied);
        } catch (java.io.IOException ioe) {
            throw new AssertionError("Disk log sync IO error", ioe);
        }

        // Cleanup state
        AboveTheMemeMod.LOGGER.info("AUTHOR_BRUSH_LOG_REWRITE_AND_SYNC_PASS");
        h.succeed();
        } finally {
            level.setWeatherParameters(6000, 0, false, false);
            level.setRainLevel(0.0f);
            level.setThunderLevel(0.0f);
            com.abovethememe.core.authorbrush.StoryDirectorScheduler.clearAllStories();
            com.abovethememe.world.AuthorRealityWorldData.get(server).resetAllForDefaults();
            com.abovethememe.core.authorbrush.RealityLogLedger.clear();
            player.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", timeoutTicks = 160)
    public static void authorBrushStoryAndWorldLawsTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var server = level.getServer();
        com.abovethememe.core.authorbrush.StoryDirectorScheduler.clearAllStories();
        com.abovethememe.world.AuthorRealityWorldData.get(server).resetAllForDefaults();
        com.abovethememe.core.authorbrush.RealityLogLedger.clear();
        level.setWeatherParameters(6000, 0, false, false);
        level.setRainLevel(0.0f);
        level.setThunderLevel(0.0f);

        ServerPlayer player = tester(h);
        BlockPos playerFloor = h.absolutePos(new BlockPos(3, 1, 3));
        try {
        player.setGameMode(GameType.CREATIVE);
        player.getInventory().clearContent();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                level.setBlock(playerFloor.offset(dx, 0, dz), Blocks.STONE.defaultBlockState(), 3);
            }
        }
        BlockPos playerStand = playerFloor.above();
        player.moveTo(playerStand.getX() + 0.5, playerStand.getY(), playerStand.getZ() + 0.5, 0.0f, 0.0f);

        // 1. Multi-beat Chinese story + pronoun ("它") inheritance
        Zombie storyZombie = new Zombie(EntityType.ZOMBIE, level);
        BlockPos mobPos = playerStand.relative(player.getDirection(), 3);
        storyZombie.moveTo(mobPos.getX() + 0.5, mobPos.getY(), mobPos.getZ() + 0.5);
        level.addFreshEntity(storyZombie);
        com.abovethememe.core.authorbrush.StoryDirectorScheduler.enqueueStory(
                player, "面前的僵尸失去了所有力量，随后它化作一只温顺的绵羊");
        com.abovethememe.core.authorbrush.StoryDirectorScheduler.tickStoriesForTest(server, 35);
        h.assertTrue(storyZombie.isRemoved(), "Story beat 1/2 pronoun target Zombie must be discarded");
        var sheepList = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Sheep.class, new AABB(mobPos).inflate(4.0));
        h.assertTrue(!sheepList.isEmpty(), "Second beat '它化作绵羊' must spawn a Sheep via pronoun inheritance!");
        sheepList.forEach(Entity::discard);

        // 2. RealityZone + Obsidian Wall + Gold Treasure Chest story
        com.abovethememe.core.authorbrush.StoryDirectorScheduler.enqueueStory(
                player, "在此处建立失重法则，前方筑起一道黑曜石城墙并浮现黄金宝箱");
        com.abovethememe.core.authorbrush.StoryDirectorScheduler.tickStoriesForTest(server, 60);
        var zones = com.abovethememe.world.AuthorRealityWorldData.get(server).getZones();
        h.assertTrue(zones.stream().anyMatch(z -> "LOW_GRAVITY".equals(z.ruleType())),
                "Chinese story must create a persisted LOW_GRAVITY RealityZone");
        BlockPos chestCheck = playerStand.relative(player.getDirection(), 3);
        h.assertTrue(level.getBlockEntity(chestCheck) instanceof ChestBlockEntity chest
                        && chest.getItem(0).is(Items.GOLD_INGOT),
                "Story must spawn real Gold Treasure Chest at chestCheck!");
        BlockPos wallBase = playerStand.relative(player.getDirection(), 4);
        h.assertTrue(level.getBlockState(wallBase).is(Blocks.OBSIDIAN),
                "Story must build real Obsidian wall ahead!");

        // 3. Item Vermilion Annotation ("此剑引雷破甲且不朽")
        ItemStack woodSword = new ItemStack(Items.WOODEN_SWORD);
        int noteFlags = com.abovethememe.core.authorbrush.AuthorAnnotationManager.applyAnnotation(woodSword, "此剑引雷破甲且不朽");
        h.assertTrue((noteFlags & com.abovethememe.core.authorbrush.AuthorAnnotationManager.FLAG_LIGHTNING) != 0
                        && (noteFlags & com.abovethememe.core.authorbrush.AuthorAnnotationManager.FLAG_PIERCE) != 0
                        && (noteFlags & com.abovethememe.core.authorbrush.AuthorAnnotationManager.FLAG_IMMORTAL) != 0
                        && woodSword.getOrCreateTag().getBoolean("Unbreakable"),
                "Item vermilion annotation must parse real flags & enforce Unbreakable!");
        player.setItemInHand(InteractionHand.MAIN_HAND, woodSword);
        Zombie dummy = new Zombie(EntityType.ZOMBIE, level);
        level.addFreshEntity(dummy);
        var hurtEvt = new net.minecraftforge.event.entity.living.LivingHurtEvent(
                dummy, level.damageSources().playerAttack(player), 4.0f);
        MinecraftForge.EVENT_BUS.post(hurtEvt);
        h.assertTrue(hurtEvt.getAmount() > 5.0f,
                "Annotated sword with FLAG_PIERCE must boost real LivingHurtEvent damage! got=" + hurtEvt.getAmount());
        dummy.discard();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // 4. World Law Total Ledger: Dynamic GameRules + Chinese Multi-Law + [LAW_OVERRIDE] + CHAOS + Damage Scale
        var allRules = com.abovethememe.core.authorbrush.AuthorWorldLawManager.collectAllGameRules(server);
        h.assertTrue(allRules.size() >= 20, "Dynamic GameRules ledger must enumerate vanilla & mod rules! count=" + allRules.size());
        h.assertTrue(com.abovethememe.core.authorbrush.AuthorWorldLawManager.setGameRule(server, "doDaylightCycle", "false")
                        && !level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DAYLIGHT),
                "setGameRule must mutate live GameRules cleanly");
        com.abovethememe.core.authorbrush.AuthorWorldLawManager.setGameRule(server, "doDaylightCycle", "true");

        com.abovethememe.core.authorbrush.StoryDirectorScheduler.enqueueStory(
                player, "从此真菌与幽匿不再于此界滋生，大地拒绝一切吞噬与侵蚀，天空永驻朗日晴空");
        com.abovethememe.core.authorbrush.StoryDirectorScheduler.tickStoriesForTest(server, 70);
        var worldData = com.abovethememe.world.AuthorRealityWorldData.get(server);
        h.assertTrue(worldData.isSpawnNamespaceBlocked("spore")
                        && worldData.isSpawnNamespaceBlocked("sculkhorde")
                        && worldData.isModTerrainGriefDisabled()
                        && worldData.getLockWeather() == com.abovethememe.world.AuthorRealityWorldData.WeatherLock.CLEAR
                        && worldData.getLockTime() == com.abovethememe.world.AuthorRealityWorldData.TimeLock.DAY,
                "Chinese World Law sentence must populate spore/sculkhorde spawn blocks, terrain grief guard, and CLEAR/DAY locks!");

        // Trigger mod_spawn:minecraft=false & verify EntityJoinLevelEvent cancelled + [LAW_OVERRIDE] logged
        worldData.setSpawnNamespaceBlocked("minecraft", true);
        Zombie blockedZombie = new Zombie(EntityType.ZOMBIE, level);
        boolean joinRes = level.addFreshEntity(blockedZombie);
        h.assertTrue(!joinRes || blockedZombie.isRemoved(),
                "mod_spawn:minecraft=false must block fresh Zombie spawn!");
        boolean hasOverrideLog = com.abovethememe.core.authorbrush.RealityLogLedger.getEntriesSnapshot().stream()
                .anyMatch(e -> e.category() == com.abovethememe.core.authorbrush.RealityLogEntry.Category.LAW_OVERRIDE);
        h.assertTrue(hasOverrideLog,
                "Intercepting blocked spawn must record [LAW_OVERRIDE] rejection entry in RealityLogLedger!");
        worldData.setSpawnNamespaceBlocked("minecraft", false);

        // Verify global_damage_scale=2.0
        worldData.setGlobalDamageScale(2.0);
        Zombie scaleVictim = new Zombie(EntityType.ZOMBIE, level);
        level.addFreshEntity(scaleVictim);
        var scaleEvt = new net.minecraftforge.event.entity.living.LivingHurtEvent(
                scaleVictim, level.damageSources().generic(), 5.0f);
        MinecraftForge.EVENT_BUS.post(scaleEvt);
        h.assertTrue(Math.abs(scaleEvt.getAmount() - 10.0f) < 0.1f,
                "global_damage_scale=2.0 must double hurt damage (5 -> 10), got=" + scaleEvt.getAmount());
        scaleVictim.discard();

        // Verify mod_terrain_grief=false blocks non-player Explosion block destruction & logs [LAW_OVERRIDE]
        BlockPos griefTestBlock = h.absolutePos(new BlockPos(2, 2, 5));
        level.setBlock(griefTestBlock, Blocks.STONE.defaultBlockState(), 3);
        var griefExpList = new ArrayList<BlockPos>();
        griefExpList.add(griefTestBlock);
        var griefExp = new net.minecraft.world.level.Explosion(level, null,
                griefTestBlock.getX(), griefTestBlock.getY(), griefTestBlock.getZ(),
                2.0f, false, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY, griefExpList);
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.ExplosionEvent.Detonate(level, griefExp, new ArrayList<>()));
        h.assertTrue(griefExp.getToBlow().isEmpty(),
                "mod_terrain_grief=false must clear non-player explosion affected blocks!");
        level.setBlock(griefTestBlock, Blocks.AIR.defaultBlockState(), 3);

        // Verify mod_ai_aggression=CHAOS makes different hostile mobs target each other
        worldData.setAiAggressionMode(com.abovethememe.world.AuthorRealityWorldData.AiAggressionMode.CHAOS);
        Zombie chaosZ = new Zombie(EntityType.ZOMBIE, level);
        Skeleton chaosS = new Skeleton(EntityType.SKELETON, level);
        chaosZ.moveTo(playerStand.getX() + 1.5, playerStand.getY(), playerStand.getZ() + 0.5);
        chaosS.moveTo(playerStand.getX() + 3.5, playerStand.getY(), playerStand.getZ() + 0.5);
        level.addFreshEntity(chaosZ);
        level.addFreshEntity(chaosS);
        com.abovethememe.core.authorbrush.AuthorWorldLawManager.enforceChaosAggression(level);
        h.assertTrue(chaosZ.getTarget() == chaosS || chaosS.getTarget() == chaosZ,
                "mod_ai_aggression=CHAOS must pit different mob types against each other!");
        chaosZ.discard();
        chaosS.discard();

        AboveTheMemeMod.LOGGER.info("AUTHOR_BRUSH_STORY_AND_WORLD_LAWS_PASS");
        h.succeed();
        } finally {
            com.abovethememe.core.authorbrush.StoryDirectorScheduler.clearAllStories();
            com.abovethememe.world.AuthorRealityWorldData.get(server).resetAllForDefaults();
            com.abovethememe.core.authorbrush.RealityLogLedger.clear();
            level.setWeatherParameters(6000, 0, false, false);
            level.setRainLevel(0.0f);
            level.setThunderLevel(0.0f);
            for (int dx = -4; dx <= 6; dx++) {
                for (int dy = 1; dy <= 5; dy++) {
                    for (int dz = -4; dz <= 6; dz++) {
                        BlockPos p = playerFloor.offset(dx, dy, dz);
                        if (!level.getBlockState(p).isAir()) {
                            level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                        }
                    }
                }
            }
        }
    }

    @GameTest(template = "arena", timeoutTicks = 140)
    public static void conceptKnifePlayerModeBackpackHotbarTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        var cap = SeveredCapabilityProvider.get(player).orElseThrow();
        cap.getSeveredKeys().clear();
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);

        try {
            // 1. Sever Player GameMode (CREATIVE -> SURVIVAL) & restore
            player.setGameMode(GameType.CREATIVE);
            ItemStack modeItem = com.abovethememe.core.conceptknife.HudConceptHandler.severHudTrait(
                    level, player, cap, com.abovethememe.core.conceptknife.HudConceptHandler.KEY_HUD_GAMEMODE);
            h.assertTrue(!modeItem.isEmpty()
                            && com.abovethememe.core.conceptknife.HudConceptHandler.isGameModeSevered(player)
                            && player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                            && player.mayBuild()
                            && !player.getAbilities().mayfly
                            && !player.getAbilities().instabuild,
                    "Severing player GameMode must drop CREATIVE to SURVIVAL and revoke flight/instabuild!");
            BlockPos breakPos = h.absolutePos(new BlockPos(2, 1, 2));
            level.setBlock(breakPos, Blocks.STONE.defaultBlockState(), 3);
            var breakEvt = new net.minecraftforge.event.level.BlockEvent.BreakEvent(
                    level, breakPos, Blocks.STONE.defaultBlockState(), player);
            MinecraftForge.EVENT_BUS.post(breakEvt);
            h.assertFalse(breakEvt.isCanceled(), "Creative cut blocked normal survival mining");
            level.setBlock(breakPos, Blocks.AIR.defaultBlockState(), 3);

            // Stitch GameMode back to self -> restores CREATIVE
            player.setItemInHand(InteractionHand.MAIN_HAND, modeItem.copy());
            modeItem.use(level, player, InteractionHand.MAIN_HAND);
            h.assertTrue(!com.abovethememe.core.conceptknife.HudConceptHandler.isGameModeSevered(player)
                            && player.gameMode.getGameModeForPlayer() == GameType.CREATIVE,
                    "Using severed GameMode item must restore CREATIVE mode!");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

            // 2. Apply severed CREATIVE & SPECTATOR GameMode onto Zombie
            Zombie modeZombie = new Zombie(EntityType.ZOMBIE, level);
            modeZombie.moveTo(breakPos.getX() + 0.5, breakPos.getY() + 1, breakPos.getZ() + 0.5);
            level.addFreshEntity(modeZombie);
            ItemStack creativeModeCard = com.abovethememe.item.SeveredHudBarItem.createGameMode("Test", GameType.CREATIVE);
            player.setItemInHand(InteractionHand.MAIN_HAND, creativeModeCard);
            h.assertTrue(creativeModeCard.interactLivingEntity(player, modeZombie, InteractionHand.MAIN_HAND).consumesAction()
                            && modeZombie.isInvulnerable(),
                    "Pasting CREATIVE GameMode onto Zombie must grant invulnerability/noGravity!");
            var zHurt = new net.minecraftforge.event.entity.living.LivingHurtEvent(
                    modeZombie, level.damageSources().generic(), 10.0f);
            MinecraftForge.EVENT_BUS.post(zHurt);
            h.assertTrue(zHurt.isCanceled(), "CREATIVE-mode Zombie must cancel incoming LivingHurtEvent!");
            ItemStack specModeCard = com.abovethememe.item.SeveredHudBarItem.createGameMode("Test", GameType.SPECTATOR);
            player.setItemInHand(InteractionHand.MAIN_HAND, specModeCard);
            specModeCard.interactLivingEntity(player, modeZombie, InteractionHand.MAIN_HAND);
            h.assertTrue(modeZombie.noPhysics && modeZombie.isInvisible(),
                    "SPECTATOR-mode Zombie must become noPhysics and invisible!");
            modeZombie.discard();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

            // 3. Sever 27-slot Main Backpack -> verify item packing, pickup block, container slot click lock, & restore
            player.setGameMode(GameType.SURVIVAL);
            player.getInventory().setItem(12, new ItemStack(Items.DIAMOND, 5));
            ItemStack backpackItem = com.abovethememe.core.conceptknife.HudConceptHandler.severHudTrait(
                    level, player, cap, com.abovethememe.core.conceptknife.HudConceptHandler.KEY_HUD_BACKPACK);
            h.assertTrue(!backpackItem.isEmpty()
                            && com.abovethememe.core.conceptknife.HudConceptHandler.isBackpackSevered(player)
                            && player.getInventory().getItem(12).isEmpty(),
                    "Severing Backpack must clear slot 12 and pack it into SeveredHudBarItem!");

            // Verify AbstractContainerMenu.clicked refuses inserting into severed backpack slot (slot 12 in InventoryMenu)
            player.inventoryMenu.setCarried(new ItemStack(Items.EMERALD, 1));
            player.inventoryMenu.clicked(12, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
            h.assertTrue(player.getInventory().getItem(12).isEmpty()
                            && player.inventoryMenu.getCarried().is(Items.EMERALD),
                    "AbstractContainerMenuMixin must reject inserting items into severed backpack slot 12!");
            player.inventoryMenu.setCarried(ItemStack.EMPTY);

            // Fill hotbar 0..8 and verify EntityItemPickupEvent is blocked when backpack is severed
            for (int i = 0; i < 9; i++) {
                player.getInventory().setItem(i, new ItemStack(Items.STICK, 1));
            }
            ItemEntity groundApple = new ItemEntity(level, player.getX(), player.getY(), player.getZ(), new ItemStack(Items.APPLE, 1));
            var pickupEvt = new net.minecraftforge.event.entity.player.EntityItemPickupEvent(player, groundApple);
            MinecraftForge.EVENT_BUS.post(pickupEvt);
            h.assertTrue(pickupEvt.isCanceled(),
                    "EntityItemPickupEvent must be cancelled when unsevered hotbar is full and backpack is severed!");
            groundApple.discard();
            for (int i = 0; i < 9; i++) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
            }

            // Restore backpack & verify 5 Diamonds return cleanly to slot 12
            player.setItemInHand(InteractionHand.MAIN_HAND, backpackItem);
            backpackItem.use(level, player, InteractionHand.MAIN_HAND);
            h.assertTrue(!com.abovethememe.core.conceptknife.HudConceptHandler.isBackpackSevered(player)
                            && player.getInventory().getItem(12).is(Items.DIAMOND)
                            && player.getInventory().getItem(12).getCount() == 5,
                    "Restoring Severed Backpack must return 5 Diamonds to slot 12!");

            // 4. Sever Full 9-Slot Hotbar -> verify 0..8 cleared and restored cleanly
            player.getInventory().setItem(2, new ItemStack(Items.IRON_SWORD));
            ItemStack hotbarAllItem = com.abovethememe.core.conceptknife.HudConceptHandler.severHudTrait(
                    level, player, cap, com.abovethememe.core.conceptknife.HudConceptHandler.KEY_HUD_HOTBAR_ALL);
            h.assertTrue(!hotbarAllItem.isEmpty()
                            && com.abovethememe.core.conceptknife.HudConceptHandler.isHotbarAllSevered(player)
                            && player.getInventory().getItem(2).isEmpty(),
                    "Severing full Hotbar must clear slots 0..8 and pack Iron Sword!");
            player.setItemInHand(InteractionHand.OFF_HAND, hotbarAllItem);
            hotbarAllItem.use(level, player, InteractionHand.OFF_HAND);
            h.assertTrue(!com.abovethememe.core.conceptknife.HudConceptHandler.isHotbarAllSevered(player)
                            && player.getInventory().getItem(2).is(Items.IRON_SWORD),
                    "Restoring Full Hotbar from offhand must return Iron Sword to slot 2!");

            // 5. Real TRAIT_PHYSICS & TRAIT_ATTRIBUTES consequences on Player + clean restoration
            cap.addSeveredTrait(ISeveredCapability.TRAIT_PHYSICS);
            cap.addSeveredTrait(ISeveredCapability.TRAIT_ATTRIBUTES);
            MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(player));
            var gravInst = player.getAttribute(net.minecraftforge.common.ForgeMod.ENTITY_GRAVITY.get());
            h.assertTrue(gravInst != null && gravInst.getModifier(com.abovethememe.core.conceptknife.SpaceTimeSeverHandler.PLAYER_ZERO_G_UUID) != null,
                    "TRAIT_PHYSICS severed on Player must attach zero-G gravity modifier!");
            Zombie atkDummy = new Zombie(EntityType.ZOMBIE, level);
            level.addFreshEntity(atkDummy);
            var weakHit = new net.minecraftforge.event.entity.living.LivingHurtEvent(
                    atkDummy, level.damageSources().playerAttack(player), 12.0f);
            MinecraftForge.EVENT_BUS.post(weakHit);
            h.assertTrue(weakHit.isCanceled(), "TRAIT_ATTRIBUTES severed on Player must zero/cancel melee attack damage!");
            atkDummy.discard();

            ConceptKnifeDispatcher.restoreSeveredCoreTrait(player, cap, ISeveredCapability.TRAIT_PHYSICS);
            ConceptKnifeDispatcher.restoreSeveredCoreTrait(player, cap, ISeveredCapability.TRAIT_ATTRIBUTES);
            h.assertTrue(!cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS)
                            && !cap.hasSeveredTrait(ISeveredCapability.TRAIT_ATTRIBUTES)
                            && gravInst.getModifier(com.abovethememe.core.conceptknife.SpaceTimeSeverHandler.PLAYER_ZERO_G_UUID) == null,
                    "restoreSeveredCoreTrait must cleanly clear player severed traits & gravity modifier!");

            AboveTheMemeMod.LOGGER.info("CONCEPT_KNIFE_PLAYER_OVERHAUL_PASS");
            h.succeed();
        } finally {
            cap.getSeveredKeys().clear();
            ConceptKnifeDispatcher.restoreSeveredCoreTrait(player, cap, ISeveredCapability.TRAIT_PHYSICS);
            ConceptKnifeDispatcher.restoreSeveredCoreTrait(player, cap, ISeveredCapability.TRAIT_ATTRIBUTES);
            player.setGameMode(GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        }
    }

    @GameTest(template = "arena", timeoutTicks = 160)
    public static void minedPlayerBecomesLivingBlockTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer victim = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "MinedVictim"));
        ServerPlayer miner = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "MinedMiner"));
        var victimCap = SeveredCapabilityProvider.get(victim).orElseThrow();
        BlockPos startPos = h.absolutePos(new BlockPos(2, 2, 2));
        BlockPos movedPos = h.absolutePos(new BlockPos(7, 2, 2));
        BlockPos carrierPos = h.absolutePos(new BlockPos(2, 2, 8));
        BlockPos placePos = h.absolutePos(new BlockPos(5, 2, 6));
        victim.moveTo(startPos.getX() + 0.5, startPos.getY(), startPos.getZ() + 0.5);
        miner.moveTo(startPos.getX() + 2.5, startPos.getY(), startPos.getZ() + 0.5);
        miner.getInventory().clearContent();
        victim.getInventory().clearContent();
        victim.setShiftKeyDown(false);

        Zombie dummy = null;
        ItemEntity droppedIe = null;
        ItemEntity selfDrop = null;
        ItemEntity bucketDrop = null;
        try {
            // 1. Mine hardness-bearing player into a live block ItemEntity
            victimCap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS, ISeveredCapability.PERMANENT_DURATION);
            victimCap.setBorrowedBlockId("minecraft:stone");
            victimCap.setBorrowedBlockHardness(1.5f);
            com.abovethememe.core.conceptknife.EntityBlockMiningHandler.completeEntityMining(level, victim, miner);

            h.assertTrue(com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.isPlayerBlockified(victim)
                            && victim.isInvisible() && victim.noPhysics,
                    "Completed mining on Player must enter live blockified state!");

            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(startPos).inflate(3.0),
                    ie -> ie.isAlive() && com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.extractToken(ie.getItem()) != null);
            h.assertTrue(drops.size() == 1, "Mining player must drop 1 token-stamped MinedEntityBlockItem!");
            droppedIe = drops.get(0);
            UUID token = com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.extractToken(droppedIe.getItem());
            h.assertTrue(token != null, "Dropped player block must carry capturedPlayerToken!");

            // Verify block break & entity attack are cancelled while blockified
            level.setBlock(placePos, Blocks.STONE.defaultBlockState(), 3);
            var breakEvt = new net.minecraftforge.event.level.BlockEvent.BreakEvent(
                    level, placePos, Blocks.STONE.defaultBlockState(), victim);
            MinecraftForge.EVENT_BUS.post(breakEvt);
            h.assertTrue(breakEvt.isCanceled(), "Blockified player must not break blocks!");
            level.setBlock(placePos, Blocks.AIR.defaultBlockState(), 3);

            dummy = new Zombie(EntityType.ZOMBIE, level);
            dummy.moveTo(startPos.getX() + 0.5, startPos.getY(), startPos.getZ() + 0.5);
            level.addFreshEntity(dummy);
            var atkEvt = new net.minecraftforge.event.entity.player.AttackEntityEvent(victim, dummy);
            MinecraftForge.EVENT_BUS.post(atkEvt);
            h.assertTrue(atkEvt.isCanceled(), "Blockified player must not attack entities!");
            dummy.discard();
            dummy = null;

            // 2. Moving ItemEntity moves victim with it
            droppedIe.setPos(movedPos.getX() + 0.5, movedPos.getY() + 0.4, movedPos.getZ() + 0.5);
            com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.tickAll(level.getServer());
            h.assertTrue(victim.distanceToSqr(movedPos.getX() + 0.5, movedPos.getY() + 0.4, movedPos.getZ() + 0.5) < 1.0,
                    "Blockified player must track moved ItemEntity coordinates!");

            // 3. Miner picking up ItemEntity carries victim inside inventory
            ItemStack carriedStack = droppedIe.getItem().copy();
            MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.EntityItemPickupEvent(miner, droppedIe));
            miner.getInventory().setItem(0, carriedStack);
            droppedIe.discard();
            droppedIe = null;
            miner.setPos(carrierPos.getX() + 0.5, carrierPos.getY(), carrierPos.getZ() + 0.5);
            com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.tickAll(level.getServer());
            var rec = com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.getRecord(victim.getUUID());
            h.assertTrue(rec != null
                            && rec.hostKind == com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.HostKind.CARRIER_PLAYER
                            && victim.distanceToSqr(miner.position()) < 1.0,
                    "Blockified player must ride along with carrier player!");

            // Verify carried blockified player CANNOT struggle free by holding Shift
            victim.setShiftKeyDown(true);
            for (int t = 0; t < 75; t++) {
                com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.tickAll(level.getServer());
            }
            victim.setShiftKeyDown(false);
            h.assertTrue(com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.isPlayerBlockified(victim)
                            && rec.struggleTicks == 0
                            && rec.hostKind == com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.HostKind.CARRIER_PLAYER,
                    "Carried blockified player must NOT be able to struggle free while held by another player!");

            // 4. Placing MinedEntityBlock anchors victim inside the placed block
            var blockState = com.abovethememe.registry.ModBlocks.MINED_ENTITY_BLOCK.get().defaultBlockState();
            level.setBlock(placePos, blockState, 3);
            miner.getInventory().setItem(0, ItemStack.EMPTY);
            blockState.getBlock().setPlacedBy(level, placePos, blockState, miner, carriedStack);
            com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.tickAll(level.getServer());
            h.assertTrue(rec.hostKind == com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.HostKind.PLACED_BLOCK
                            && victim.distanceToSqr(placePos.getX() + 0.5, placePos.getY() + 0.05, placePos.getZ() + 0.5) < 1.0,
                    "Blockified player must anchor inside placed MinedEntityBlock!");

            // 5. Concept Knife severBlockTrait releases victim cleanly
            boolean released = BlockMechanicManager.severBlockTrait(
                    level, placePos, BlockMechanicManager.BLOCK_UNBLOCK_ENTITY, "unblock_entity", miner);
            h.assertTrue(released
                            && !com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.isPlayerBlockified(victim)
                            && !victim.isInvisible()
                            && !victim.noPhysics
                            && level.getBlockState(placePos).isAir()
                            && !victimCap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS),
                    "Severing block trait on live player statue must release player and remove block!");

            // 6. Self-mining + Shift struggle break-free (anti-softlock & zero dupe)
            victim.moveTo(startPos.getX() + 0.5, startPos.getY(), startPos.getZ() + 0.5);
            victimCap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS, ISeveredCapability.PERMANENT_DURATION);
            victimCap.setBorrowedBlockId("minecraft:stone");
            victimCap.setBorrowedBlockHardness(1.5f);
            com.abovethememe.core.conceptknife.EntityBlockMiningHandler.completeEntityMining(level, victim, victim);
            h.assertTrue(com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.isPlayerBlockified(victim),
                    "Self-mining must put player into blockified state!");

            var selfDrops = level.getEntitiesOfClass(ItemEntity.class, new AABB(startPos).inflate(3.0),
                    ie -> ie.isAlive() && com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.extractToken(ie.getItem()) != null);
            h.assertTrue(selfDrops.size() == 1, "Self-mining must drop 1 token-stamped ItemEntity!");
            selfDrop = selfDrops.get(0);

            victim.setShiftKeyDown(true);
            for (int t = 0; t < 75; t++) {
                com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.tickAll(level.getServer());
            }
            h.assertTrue(!com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.isPlayerBlockified(victim)
                            && (selfDrop.isRemoved() || !selfDrop.isAlive()),
                    "Holding Shift struggle must free self-mined player and destroy host item (no dupe)!");
            victim.setShiftKeyDown(false);

            // 7. Liquefied player bucket capture, carrier tracking, no-struggle lock (carried + dropped), and pour release
            victim.moveTo(startPos.getX() + 0.5, startPos.getY(), startPos.getZ() + 0.5);
            victimCap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL, ISeveredCapability.PERMANENT_DURATION);
            victimCap.addBorrowedBlockSpecial("fluid_flow_water", "minecraft:water");
            victimCap.setLiquidSolidifyTicks(0);
            h.assertTrue(LivingLiquefactionHandler.isActivelyLiquefied(victim),
                    "Player must become actively liquefied before bucket scoop!");

            ItemStack playerBucket = LivingLiquefactionHandler.tryScoopLiquefiedPlayer(level, victim, miner);
            h.assertTrue(LivingLiquefactionHandler.isLiquidPlayerBucket(playerBucket),
                    "Scooping liquefied player must produce a liquid player bucket!");
            miner.getInventory().setItem(0, playerBucket);
            miner.setPos(carrierPos.getX() + 0.5, carrierPos.getY(), carrierPos.getZ() + 0.5);
            com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.tickAll(level.getServer());

            var bRec = com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.getRecord(victim.getUUID());
            h.assertTrue(com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.isPlayerBucketed(victim)
                            && com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.isPlayerCaptive(victim)
                            && victim.isInvisible() && victim.noPhysics
                            && bRec != null && victim.distanceToSqr(miner.position()) < 1.0,
                    "Bucketed liquid player must stay invisible, captive, and ride inside carrier inventory!");

            level.setBlock(placePos, Blocks.STONE.defaultBlockState(), 3);
            var bBreakEvt = new net.minecraftforge.event.level.BlockEvent.BreakEvent(
                    level, placePos, Blocks.STONE.defaultBlockState(), victim);
            MinecraftForge.EVENT_BUS.post(bBreakEvt);
            h.assertTrue(bBreakEvt.isCanceled(), "Bucketed player must not break blocks!");
            level.setBlock(placePos, Blocks.AIR.defaultBlockState(), 3);

            // Hold Shift 75 ticks while carried in bucket -> cannot struggle free
            victim.setShiftKeyDown(true);
            for (int t = 0; t < 75; t++) {
                com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.tickAll(level.getServer());
            }
            h.assertTrue(com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.isPlayerBucketed(victim)
                            && bRec.struggleTicks == 0,
                    "Bucketed player must NOT struggle free while carried!");

            // Drop bucket as ItemEntity and hold Shift 75 ticks -> still cannot struggle free
            miner.getInventory().setItem(0, ItemStack.EMPTY);
            bucketDrop = new ItemEntity(level, movedPos.getX() + 0.5, movedPos.getY() + 0.3, movedPos.getZ() + 0.5, playerBucket);
            level.addFreshEntity(bucketDrop);
            for (int t = 0; t < 75; t++) {
                com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.tickAll(level.getServer());
            }
            victim.setShiftKeyDown(false);
            h.assertTrue(com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.isPlayerBucketed(victim)
                            && bRec.struggleTicks == 0
                            && victim.distanceToSqr(movedPos.getX() + 0.5, movedPos.getY() + 0.3, movedPos.getZ() + 0.5) < 1.0,
                    "Bucketed player must NOT struggle free even when bucket is dropped as ItemEntity!");

            // Pour out bucketed player at placePos -> freed cleanly and still actively liquefied
            boolean pouredOk = LivingLiquefactionHandler.tryPourLiquefiedPlayer(
                    level, playerBucket, new net.minecraft.world.phys.Vec3(placePos.getX() + 0.5, placePos.getY() + 0.05, placePos.getZ() + 0.5), miner);
            h.assertTrue(pouredOk
                            && !com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.isPlayerCaptive(victim)
                            && !victim.isInvisible()
                            && !victim.noPhysics
                            && LivingLiquefactionHandler.isActivelyLiquefied(victim)
                            && victim.distanceToSqr(placePos.getX() + 0.5, placePos.getY() + 0.05, placePos.getZ() + 0.5) < 1.0
                            && (bucketDrop.isRemoved() || !bucketDrop.isAlive()),
                    "Pouring bucketed player must free player at target spot while keeping active liquefaction!");

            AboveTheMemeMod.LOGGER.info("MINED_PLAYER_LIVING_BLOCK_PASS");
            h.succeed();
        } finally {
            if (dummy != null) dummy.discard();
            if (droppedIe != null && droppedIe.isAlive()) droppedIe.discard();
            if (selfDrop != null && selfDrop.isAlive()) selfDrop.discard();
            if (bucketDrop != null && bucketDrop.isAlive()) bucketDrop.discard();
            if (com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.isPlayerCaptive(victim)) {
                com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.releasePlayer(
                        level.getServer(), victim.getUUID(), level, startPos.getX() + 0.5, startPos.getY(), startPos.getZ() + 0.5, true, null);
            }
            victim.setShiftKeyDown(false);
            level.setBlock(placePos, Blocks.AIR.defaultBlockState(), 3);
            miner.getInventory().clearContent();
            victim.getInventory().clearContent();
            victimCap.getSeveredKeys().clear();
            victimCap.removeBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS);
            victimCap.removeBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL);
            victimCap.getBorrowedBlockSpecials().clear();
        }
    }

    @GameTest(template = "arena", timeoutTicks = 160)
    public static void conceptualInversionZeroToleranceTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        var pCap = SeveredCapabilityProvider.get(player).orElseThrow();
        var rules = level.getGameRules();
        boolean origFall = rules.getBoolean(net.minecraft.world.level.GameRules.RULE_FALL_DAMAGE);
        boolean origFire = rules.getBoolean(net.minecraft.world.level.GameRules.RULE_FIRE_DAMAGE);
        boolean origDrown = rules.getBoolean(net.minecraft.world.level.GameRules.RULE_DROWNING_DAMAGE);
        boolean origFreeze = rules.getBoolean(net.minecraft.world.level.GameRules.RULE_FREEZE_DAMAGE);
        boolean origKeepInv = rules.getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);

        BlockPos base = h.absolutePos(new BlockPos(2, 2, 2));
        BlockPos stonePos = base.offset(0, 0, 0);
        BlockPos poppyPos = base.offset(1, 0, 0);
        BlockPos bricksPos = base.offset(2, 0, 0);
        BlockPos woolPos = base.offset(3, 0, 0);
        Zombie zGround = null;
        net.minecraft.world.entity.monster.Phantom flier = null;
        Zombie dmgDummy = null;
        Skeleton skel = null;
        net.minecraft.world.level.block.state.BlockState origBelowPoppy = level.getBlockState(poppyPos.below());
        try {
            // 1. Block Collision <-> No-Collision pair
            BlockMechanicManager.clearBlockMask(level, stonePos);
            BlockMechanicManager.clearBlockMask(level, poppyPos);
            BlockMechanicManager.clearBlockMask(level, bricksPos);
            level.setBlock(stonePos, Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(poppyPos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
            level.setBlock(poppyPos, Blocks.POPPY.defaultBlockState(), 3);
            level.setBlock(bricksPos, Blocks.BRICKS.defaultBlockState(), 3);

            player.getInventory().clearContent();
            h.assertTrue(BlockMechanicManager.severBlockTrait(level, stonePos, BlockMechanicManager.BLOCK_COLLISION, "collision", player),
                    "Failed to sever BLOCK_COLLISION from stone");
            h.assertTrue(level.getBlockState(stonePos).getCollisionShape(level, stonePos).isEmpty(),
                    "Stone with severed BLOCK_COLLISION must have empty collision shape!");
            ItemStack solidPaper = ItemStack.EMPTY;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack st = player.getInventory().getItem(i);
                if (st.getItem() instanceof JsonTraitPaperItem && st.hasTag()
                        && "block_solid_collision".equals(st.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID))) {
                    solidPaper = st.copy();
                    break;
                }
            }
            h.assertTrue(!solidPaper.isEmpty(), "Severing BLOCK_COLLISION must drop block_solid_collision paper!");
            player.setItemInHand(InteractionHand.MAIN_HAND, solidPaper);
            player.setShiftKeyDown(true);
            solidPaper.useOn(new net.minecraft.world.item.context.UseOnContext(
                    player, InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(
                            poppyPos.getCenter(), net.minecraft.core.Direction.UP, poppyPos, false)));
            player.setShiftKeyDown(false);
            h.assertTrue(!level.getBlockState(poppyPos).getCollisionShape(level, poppyPos).isEmpty(),
                    "Pasting block_solid_collision onto Poppy must make it solid!");

            BlockMechanicManager.clearBlockMask(level, poppyPos);
            player.getInventory().clearContent();
            h.assertTrue(BlockMechanicManager.severBlockTrait(level, poppyPos, BlockMechanicManager.BLOCK_NO_COLLISION, "no_collision", player),
                    "Failed to sever BLOCK_NO_COLLISION from Poppy");
            h.assertTrue(!level.getBlockState(poppyPos).getCollisionShape(level, poppyPos).isEmpty(),
                    "Poppy with severed BLOCK_NO_COLLISION must solidify!");
            ItemStack phasePaper = ItemStack.EMPTY;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack st = player.getInventory().getItem(i);
                if (st.getItem() instanceof JsonTraitPaperItem && st.hasTag()
                        && st.getTag().getInt(JsonTraitPaperItem.TAG_TRAIT_BIT) == ISeveredCapability.TRAIT_BLOCK_PHASE) {
                    phasePaper = st.copy();
                    break;
                }
            }
            h.assertTrue(!phasePaper.isEmpty(), "Severing BLOCK_NO_COLLISION must drop TRAIT_BLOCK_PHASE paper!");
            player.setItemInHand(InteractionHand.MAIN_HAND, phasePaper);
            player.setShiftKeyDown(true);
            phasePaper.useOn(new net.minecraft.world.item.context.UseOnContext(
                    player, InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(
                            bricksPos.getCenter(), net.minecraft.core.Direction.UP, bricksPos, false)));
            player.setShiftKeyDown(false);
            h.assertTrue(level.getBlockState(bricksPos).getCollisionShape(level, bricksPos).isEmpty(),
                    "Pasting TRAIT_BLOCK_PHASE onto Bricks must make Bricks non-solid!");

            // 2. Gravity <-> Zero-G Hover pair
            zGround = new Zombie(EntityType.ZOMBIE, level);
            zGround.moveTo(base.getX() + 4.0, base.getY(), base.getZ() + 0.5);
            level.addFreshEntity(zGround);
            flier = new net.minecraft.world.entity.monster.Phantom(EntityType.PHANTOM, level);
            flier.moveTo(base.getX() + 5.0, base.getY() + 2.0, base.getZ() + 0.5);
            level.addFreshEntity(flier);

            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            ConceptKnifeDispatcher.handleTraitSeverRequest(player, new com.abovethememe.network.SeverTraitRequestPacket(
                    zGround.getId(), com.abovethememe.network.SeverTraitRequestPacket.ACTION_CORE_JSON,
                    ISeveredCapability.TRAIT_PHYSICS, "", 0.0f));
            ItemStack gravityPaper = ItemStack.EMPTY;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack st = player.getInventory().getItem(i);
                if (st.getItem() instanceof JsonTraitPaperItem && st.hasTag()
                        && "physics_gravity".equals(st.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID))) {
                    gravityPaper = st.copy();
                    break;
                }
            }
            h.assertTrue(!gravityPaper.isEmpty()
                            && SeveredCapabilityProvider.get(zGround).orElseThrow().hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS),
                    "Cutting physics from grounded Zombie must yield physics_gravity paper!");

            // Paste gravityPaper onto flying Phantom -> attaches BIO_HEAVY_GRAVITY + pulls down
            player.setItemInHand(InteractionHand.MAIN_HAND, gravityPaper.copy());
            gravityPaper.interactLivingEntity(player, flier, InteractionHand.MAIN_HAND);
            flier.setDeltaMovement(0.0, 0.2, 0.0);
            MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(flier));
            h.assertTrue(SeveredCapabilityProvider.get(flier).orElseThrow().getBorrowedBioPassives().contains(EntityConceptRulesHandler.BIO_HEAVY_GRAVITY)
                            && flier.getDeltaMovement().y < 0.2,
                    "Pasting physics_gravity onto Phantom must apply BIO_HEAVY_GRAVITY and pull it down!");

            // Cut physics from another Phantom -> must yield physics_zero_g
            var flier2 = new net.minecraft.world.entity.monster.Phantom(EntityType.PHANTOM, level);
            flier2.moveTo(base.getX() + 5.5, base.getY() + 2.0, base.getZ() + 1.5);
            level.addFreshEntity(flier2);
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            ConceptKnifeDispatcher.handleTraitSeverRequest(player, new com.abovethememe.network.SeverTraitRequestPacket(
                    flier2.getId(), com.abovethememe.network.SeverTraitRequestPacket.ACTION_CORE_JSON,
                    ISeveredCapability.TRAIT_PHYSICS, "", 0.0f));
            ItemStack zeroGPaper = ItemStack.EMPTY;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack st = player.getInventory().getItem(i);
                if (st.getItem() instanceof JsonTraitPaperItem && st.hasTag()
                        && "physics_zero_g".equals(st.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID))) {
                    zeroGPaper = st.copy();
                    break;
                }
            }
            h.assertTrue(!zeroGPaper.isEmpty(), "Cutting physics from flying Phantom must yield physics_zero_g paper!");
            flier2.discard();

            // 3. World Damage Laws direct right-click damage
            rules.getRule(net.minecraft.world.level.GameRules.RULE_FALL_DAMAGE).set(true, level.getServer());
            ItemStack fallLawPaper = WorldConceptHandler.severWorldRule(level, player, WorldConceptHandler.KEY_FALL_DAMAGE);
            h.assertTrue(!fallLawPaper.isEmpty() && !rules.getBoolean(net.minecraft.world.level.GameRules.RULE_FALL_DAMAGE),
                    "Severing KEY_FALL_DAMAGE must disable RULE_FALL_DAMAGE");
            dmgDummy = new Zombie(EntityType.ZOMBIE, level);
            dmgDummy.moveTo(player.getX() + 2.0, player.getY(), player.getZ());
            level.addFreshEntity(dmgDummy);
            float hpBeforeFall = dmgDummy.getHealth();
            player.setShiftKeyDown(false);
            h.assertTrue(WorldConceptHandler.handleWorldRulePaperUse(level, player, fallLawPaper, WorldConceptHandler.KEY_FALL_DAMAGE)
                            && dmgDummy.getHealth() < hpBeforeFall,
                    "Using KEY_FALL_DAMAGE paper must deal direct damage to nearby enemy even with rule off!");

            // 4. Item Durability Wear <-> Unbreakable pair
            ItemStack wearSword = new ItemStack(Items.DIAMOND_SWORD);
            ItemStack fragilePaper = ItemMechanicInspector.severItemTrait(
                    wearSword, OpenTraitSeverScreenPacket.KIND_ITEM_DURABILITY, 0, "item_prop:fragile");
            h.assertTrue(!fragilePaper.isEmpty() && wearSword.getOrCreateTag().getBoolean("Unbreakable")
                            && "item_prop:fragile".equals(fragilePaper.getOrCreateTag().getString(JsonTraitPaperItem.TAG_KEY_ID)),
                    "Severing Durability Wear from normal sword must make it Unbreakable and yield item_prop:fragile paper!");
            ItemStack unbreakSword = new ItemStack(Items.NETHERITE_SWORD);
            unbreakSword.getOrCreateTag().putBoolean("Unbreakable", true);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(unbreakSword, fragilePaper)
                            && !unbreakSword.getOrCreateTag().getBoolean("Unbreakable")
                            && unbreakSword.getDamageValue() > 0,
                    "Grafting fragile paper onto Unbreakable sword must strip Unbreakable and add wear!");

            // 5. World Force-Drop <-> Mob Keep-Gear symmetry
            rules.getRule(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY).set(false, level.getServer());
            ItemStack worldForcePaper = WorldConceptHandler.severWorldRule(level, player, WorldConceptHandler.KEY_FORCE_DROP);
            h.assertTrue(!worldForcePaper.isEmpty() && rules.getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY),
                    "Severing KEY_FORCE_DROP must flip RULE_KEEPINVENTORY to true!");
            player.setShiftKeyDown(true);
            player.setXRot(-45.0f);
            h.assertTrue(WorldConceptHandler.handleWorldRulePaperUse(level, player, worldForcePaper, WorldConceptHandler.KEY_FORCE_DROP)
                            && !rules.getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY),
                    "Sky-restoring KEY_FORCE_DROP paper must restore RULE_KEEPINVENTORY=false!");
            player.setShiftKeyDown(false);
            player.setXRot(0.0f);

            skel = new Skeleton(EntityType.SKELETON, level);
            skel.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            skel.moveTo(base.getX() + 4.5, base.getY(), base.getZ() + 2.5);
            level.addFreshEntity(skel);
            player.getInventory().clearContent();
            ModMechanicInspector.severBioPassive(level, skel, SeveredCapabilityProvider.get(skel).orElseThrow(),
                    EntityConceptRulesHandler.BIO_FORCE_DROP, player);
            boolean gotKeepInvPaper = false;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack st = player.getInventory().getItem(i);
                if (st.getItem() instanceof JsonTraitPaperItem && st.hasTag()
                        && EntityConceptRulesHandler.BIO_KEEP_INVENTORY.equals(st.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID))) {
                    gotKeepInvPaper = true;
                    break;
                }
            }
            h.assertTrue(gotKeepInvPaper, "Cutting Keep-Gear from equipped Skeleton must yield BIO_KEEP_INVENTORY paper!");

            // 6. Wool Silence <-> Footstep Vibration pair
            level.setBlock(woolPos, Blocks.WHITE_WOOL.defaultBlockState(), 3);
            BlockMechanicManager.clearBlockMask(level, woolPos);
            player.getInventory().clearContent();
            h.assertTrue(BlockMechanicManager.severBlockTrait(level, woolPos, BlockMechanicManager.BLOCK_SILENCE, "wool_silence", player),
                    "Failed to sever BLOCK_SILENCE from White Wool!");
            boolean gotSilencePaper = false;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack st = player.getInventory().getItem(i);
                if (st.getItem() instanceof JsonTraitPaperItem && st.hasTag()
                        && EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS.equals(st.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID))) {
                    gotSilencePaper = true;
                    break;
                }
            }
            h.assertTrue(gotSilencePaper, "Cutting BLOCK_SILENCE from Wool must yield BIO_SILENT_FOOTSTEPS paper!");

            pCap.getSeveredKeys().remove("bio:" + EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS);
            player.getInventory().clearContent();
            h.assertTrue(ModMechanicInspector.severBioPassive(level, player, pCap, EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS, player),
                    "Failed to sever Footstep Vibration from player");
            ItemStack footstepPaper = ItemStack.EMPTY;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack st = player.getInventory().getItem(i);
                if (st.getItem() instanceof JsonTraitPaperItem && st.hasTag()
                        && "sound:minecraft:block.stone.step".equals(st.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID))) {
                    footstepPaper = st.copy();
                    break;
                }
            }
            h.assertTrue(!footstepPaper.isEmpty()
                            && pCap.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS),
                    "Cutting footsteps from player must silence player and drop footstep sound paper!");
            player.setItemInHand(InteractionHand.MAIN_HAND, footstepPaper);
            footstepPaper.use(level, player, InteractionHand.MAIN_HAND);
            h.assertTrue(!pCap.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS),
                    "Applying footstep sound paper back onto silenced player must restore footsteps!");

            AboveTheMemeMod.LOGGER.info("CONCEPTUAL_INVERSION_ZERO_TOLERANCE_PASS");
            h.succeed();
        } finally {
            if (zGround != null) zGround.discard();
            if (flier != null) flier.discard();
            if (dmgDummy != null) dmgDummy.discard();
            if (skel != null) skel.discard();
            rules.getRule(net.minecraft.world.level.GameRules.RULE_FALL_DAMAGE).set(origFall, level.getServer());
            rules.getRule(net.minecraft.world.level.GameRules.RULE_FIRE_DAMAGE).set(origFire, level.getServer());
            rules.getRule(net.minecraft.world.level.GameRules.RULE_DROWNING_DAMAGE).set(origDrown, level.getServer());
            rules.getRule(net.minecraft.world.level.GameRules.RULE_FREEZE_DAMAGE).set(origFreeze, level.getServer());
            rules.getRule(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY).set(origKeepInv, level.getServer());
            BlockMechanicManager.clearBlockMask(level, stonePos);
            BlockMechanicManager.clearBlockMask(level, poppyPos);
            BlockMechanicManager.clearBlockMask(level, bricksPos);
            BlockMechanicManager.clearBlockMask(level, woolPos);
            level.setBlock(stonePos, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(poppyPos, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(poppyPos.below(), origBelowPoppy, 3);
            level.setBlock(bricksPos, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(woolPos, Blocks.AIR.defaultBlockState(), 3);
            player.setShiftKeyDown(false);
            player.setXRot(0.0f);
            player.getInventory().clearContent();
            pCap.getSeveredKeys().clear();
            ConceptKnifeDispatcher.restoreSeveredCoreTrait(player, pCap, ISeveredCapability.TRAIT_PHYSICS);
        }
    }

    /**
     * Simulates the nastiest possible high-difficulty mod boss:
     * caps hurt() at 0.5, blocks all MobEffects, permanently fireImmune, heals +50/tick & clears effects in tick().
     */
    private static class AbusiveCheatBoss extends Zombie {
        public AbusiveCheatBoss(Level level) {
            super(EntityType.ZOMBIE, level);
            this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0);
            this.setHealth(1000.0f);
            this.setPersistenceRequired();
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            return super.hurt(source, Math.min(amount, 0.5f));
        }

        @Override
        public boolean canBeAffected(MobEffectInstance effect) {
            return false;
        }

        @Override
        public boolean fireImmune() {
            return true;
        }

        @Override
        public void tick() {
            if (!this.level().isClientSide) {
                this.removeAllEffects();
                if (this.getHealth() < this.getMaxHealth()) {
                    this.setHealth(Math.min(this.getMaxHealth(), this.getHealth() + 50.0f));
                }
            }
            super.tick();
        }
    }

    @GameTest(template = "arena", batch = "author_rollback_isolated", timeoutTicks = 120)
    public static void authorBrushRollbackAndBookmark(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        BlockPos wallPos = h.absolutePos(new BlockPos(4, 2, 4));
        Zombie mob = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 4, 2, 5);
        mob.setCustomName(net.minecraft.network.chat.Component.literal("DraftZombie"));
        try {
            level.setBlock(wallPos, Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
            var bm = AuthorRollbackManager.createBookmark(level, wallPos, 3, "ArenaBookmark", player);
            h.assertTrue(!bm.blocks().isEmpty(), "Bookmark must capture non-air blocks");

            // Break block through Forge BlockEvent.BreakEvent + kill mob so rollback history captures both
            var breakEvt = new net.minecraftforge.event.level.BlockEvent.BreakEvent(
                    level, wallPos, level.getBlockState(wallPos), player);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(breakEvt);
            level.setBlock(wallPos, Blocks.AIR.defaultBlockState(), 3);
            mob.hurt(level.damageSources().playerAttack(player), 500.0f);
            h.assertTrue(!mob.isAlive(), "Mob should die for rollback verification");

            AuthorRollbackManager.UndoResult undo = AuthorRollbackManager.undoRegion(level, wallPos, 8, 60, player);
            h.assertTrue(undo.blocksRestored() >= 1 && level.getBlockState(wallPos).is(Blocks.DIAMOND_BLOCK),
                    "undoRegion must restore broken diamond block");
            h.assertTrue(undo.entitiesRevived() >= 1, "undoRegion must revive killed mob");

            // Mutate block and restore from bookmark
            level.setBlock(wallPos, Blocks.DIRT.defaultBlockState(), 3);
            int restored = AuthorRollbackManager.restoreBookmark(level.getServer(), bm.id(), player);
            h.assertTrue(restored >= 1 && level.getBlockState(wallPos).is(Blocks.DIAMOND_BLOCK),
                    "restoreBookmark must restore diamond block from snapshot");
            h.succeed();
        } finally {
            AuthorManuscriptWorldData.get(level.getServer()).resetAllForTests();
            AuthorRollbackManager.clearAll();
            level.setBlock(wallPos, Blocks.AIR.defaultBlockState(), 3);
            for (Zombie z : level.getEntitiesOfClass(Zombie.class, new net.minecraft.world.phys.AABB(wallPos).inflate(12.0))) {
                z.discard();
            }
        }
    }

    @GameTest(template = "arena", batch = "author_causality_isolated", timeoutTicks = 120)
    public static void authorBrushCausalityAndEconomy(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // Other story tests also use two dirt inputs. This fixture must own the first recipe match.
        AuthorManuscriptWorldData.get(level.getServer()).resetAllForTests();
        ServerPlayer player = tester(h);
        Zombie attacker = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 2, 3);
        try {
            // 1. Causality: MOB_HURT_PLAYER -> DAMAGE_TO_HEAL
            AuthorCausalityEngine.addRule(level.getServer(), "HealTest",
                    AuthorCausalityEngine.TRIG_MOB_HURT_PLAYER, "hostile", AuthorCausalityEngine.ACT_DAMAGE_TO_HEAL, "");
            player.setGameMode(GameType.SURVIVAL);
            player.setHealth(10.0f);
            var hurtEvt = new net.minecraftforge.event.entity.living.LivingHurtEvent(
                    player, level.damageSources().mobAttack(attacker), 4.0f);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(hurtEvt);
            h.assertTrue(hurtEvt.isCanceled() && player.getHealth() > 10.0f,
                    "DAMAGE_TO_HEAL causality rule must cancel damage & heal player! hp=" + player.getHealth());

            // 2. Dynamic Custom Recipe: 2x DIRT -> 2x DIAMOND
            var rec = AuthorEconomyManager.addCustomRecipe(level.getServer(), "DirtToDiamond", true,
                    List.of("minecraft:dirt", "minecraft:dirt"), new ItemStack(Items.DIAMOND, 2));
            net.minecraft.world.inventory.TransientCraftingContainer inv =
                    new net.minecraft.world.inventory.TransientCraftingContainer(new net.minecraft.world.inventory.AbstractContainerMenu(null, 0) {
                        @Override public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player p, int i) { return ItemStack.EMPTY; }
                        @Override public boolean stillValid(net.minecraft.world.entity.player.Player p) { return true; }
                    }, 3, 3);
            inv.setItem(0, new ItemStack(Items.DIRT));
            inv.setItem(1, new ItemStack(Items.DIRT));
            h.assertTrue(AuthorCustomRecipe.matchesRecipe(inv, rec), "CustomAuthorRecipe must match 2x DIRT");
            AuthorCustomRecipe dyn = new AuthorCustomRecipe(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "author_custom_recipe"),
                    net.minecraft.world.item.crafting.CraftingBookCategory.MISC);
            ItemStack assembled = dyn.assemble(inv, level.registryAccess());
            h.assertTrue(assembled.is(Items.DIAMOND) && assembled.getCount() == 2,
                    "AuthorCustomRecipe assemble must produce 2x Diamond");

            // 3. Global Entity Drop Override
            AuthorEconomyManager.addDropOverride(level.getServer(), "ENTITY", "minecraft:zombie",
                    new ItemStack(Items.NETHER_STAR, 1), 1.0f, true);
            List<ItemEntity> drops = new java.util.ArrayList<>();
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingDropsEvent(
                    attacker, level.damageSources().playerAttack(player), drops, 0, true));
            h.assertTrue(drops.size() == 1 && drops.get(0).getItem().is(Items.NETHER_STAR),
                    "DropOverrideRule must replace zombie drops with Nether Star");
            h.succeed();
        } finally {
            AuthorManuscriptWorldData.get(level.getServer()).resetAllForTests();
            AuthorRollbackManager.clearAll();
            if (attacker != null) attacker.discard();
            player.setGameMode(GameType.CREATIVE);
            player.setHealth(player.getMaxHealth());
        }
    }

    @GameTest(template = "arena", batch = "author_draft_isolated", timeoutTicks = 120)
    public static void authorBrushDraftBlockItemAndAnomaly(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        BlockPos chestPos = h.absolutePos(new BlockPos(5, 2, 5));
        Zombie mob = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 2, 4);
        mob.setCustomName(net.minecraft.network.chat.Component.literal("BossDraft"));
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(77.0);
        mob.setHealth(77.0f);
        try {
            // 1. Entity Draft Capture -> ManuscriptPageItem -> spawn back preserving HP & Name
            ItemStack page = AuthorEntityProfileManager.captureEntityToPage(level, mob, player);
            h.assertTrue(page != null && page.getItem() instanceof ManuscriptPageItem && !mob.isAlive(),
                    "Capturing entity to ManuscriptPageItem must yield page and remove original mob");
            BlockPos spawnGround = h.absolutePos(new BlockPos(4, 1, 4));
            var hit = new net.minecraft.world.phys.BlockHitResult(
                    net.minecraft.world.phys.Vec3.atCenterOf(spawnGround), net.minecraft.core.Direction.UP, spawnGround, false);
            page.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            List<Zombie> reborn = level.getEntitiesOfClass(Zombie.class, new net.minecraft.world.phys.AABB(spawnGround).inflate(4.0));
            h.assertTrue(!reborn.isEmpty() && reborn.get(0).getMaxHealth() >= 76.9f,
                    "Released entity from ManuscriptPageItem must preserve custom MaxHealth=77");

            // 2. NBT field live edit
            boolean edited = AuthorNbtAndAnomalyManager.editEntityNbtField(level, reborn.get(0), "Health", "33.5", player);
            h.assertTrue(edited && Math.abs(reborn.get(0).getHealth() - 33.5f) < 0.2f,
                    "editEntityNbtField must update live Health=33.5");
            reborn.forEach(Zombie::discard);

            // 3. Block Annotations: INFINITE_CONTAINER + INDESTRUCTIBLE check
            level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 3);
            if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
                chest.setItem(0, new ItemStack(Items.EMERALD, 16));
            }
            AuthorBlockAnnotationManager.annotateBlock(level, chestPos, AuthorBlockAnnotationManager.MODE_INFINITE_CONTAINER, "", player);
            if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
                chest.setItem(0, ItemStack.EMPTY);
            }
            h.runAtTickTime(45, () -> {
                if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
                    h.assertTrue(chest.getItem(0).is(Items.EMERALD) && chest.getItem(0).getCount() == 16,
                            "INFINITE_CONTAINER must replenish emptied chest slot!");
                }
                AuthorBlockAnnotationManager.annotateBlock(level, chestPos, AuthorBlockAnnotationManager.MODE_INDESTRUCTIBLE, "", player);
                h.assertTrue(AuthorBlockAnnotationManager.isIndestructible(level, chestPos),
                        "Block must report INDESTRUCTIBLE after annotation");

                // 4. Functional Item Annotation: EDIBLE + INFINITE + SOULBOUND + Custom Anomaly Forge
                ItemStack stick = new ItemStack(Items.STICK, 1);
                int flags = AuthorAnnotationManager.applyExtendedAnnotation(stick, "可食用 永不消耗 归位防毁", "", player.getUUID());
                h.assertTrue((flags & AuthorAnnotationManager.FLAG_EDIBLE) != 0
                                && AuthorAnnotationManager.isInfinite(stick)
                                && AuthorAnnotationManager.isSoulbound(stick),
                        "Extended annotations must activate EDIBLE, INFINITE, and SOULBOUND");
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.AUTHOR_BRUSH.get()));
                player.setItemInHand(InteractionHand.OFF_HAND, stick);
                var rec = AuthorNbtAndAnomalyManager.forgeCustomAnomaly(
                        player, "OOB-TEST", "TestWatch", "元理级", "不朽·归位", "我身上的伤势完全痊愈", "", "");
                h.assertTrue(rec != null && !AuthorManuscriptWorldData.get(level.getServer()).getCustomAnomalies().isEmpty(),
                        "Forging custom anomaly must persist into AuthorManuscriptWorldData");
                AuthorManuscriptWorldData.get(level.getServer()).resetAllForTests();
                AuthorRollbackManager.clearAll();
                level.setBlock(chestPos, Blocks.AIR.defaultBlockState(), 3);
                player.getInventory().clearContent();
                h.succeed();
            });
        } catch (Throwable t) {
            AuthorManuscriptWorldData.get(level.getServer()).resetAllForTests();
            AuthorRollbackManager.clearAll();
            level.setBlock(chestPos, Blocks.AIR.defaultBlockState(), 3);
            throw t;
        }
    }

    @GameTest(template = "arena", batch = "world_codex_isolated", timeoutTicks = 120)
    public static void worldCodexEngineEndToEnd(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        Zombie spawnedZ = null;
        try {
            // 1. Chapter 0 (Physics & World Laws) render -> text edit -> verify WorldData
            String ch0 = WorldCodexEngine.renderChapter(level, player, 0, null, null);
            h.assertTrue(ch0.contains("重力系数 = "), "Chapter 0 codex must render gravity law");
            String editedCh0 = ch0.replace("重力系数 = 1.00", "重力系数 = 0.25")
                    .replace("非玩家破坏地形 = 允许", "非玩家破坏地形 = 禁止");
            var res0 = WorldCodexEngine.applyChapterText(level, player, 0, ch0, editedCh0, null);
            h.assertTrue(res0.applied() >= 2, "Chapter 0 codex edit must apply at least 2 laws");
            AuthorRealityWorldData real = AuthorRealityWorldData.get(level.getServer());
            h.assertTrue(Math.abs(real.getGlobalGravityScale() - 0.25) < 0.01 && real.isModTerrainGriefDisabled(),
                    "WorldCodex Chapter 0 must update gravity=0.25 and disable terrain grief");

            // 2. Chapter 1 (Global Species Rule): all Zombies become 120 HP ALLY dropping Diamonds
            String editedCh1 = "[生物] minecraft:zombie | 生命上限=120 | 阵营=盟友 | 日晒自燃=关 | 掉落=minecraft:diamond";
            var res1 = WorldCodexEngine.applyChapterText(level, player, 1, "", editedCh1, null);
            h.assertTrue(res1.applied() >= 1, "Chapter 1 codex edit must register Zombie species rule");
            spawnedZ = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 2, 3);
            h.assertTrue(Math.abs(spawnedZ.getMaxHealth() - 120.0f) < 0.2f
                            && AuthorSpeciesRuleManager.isPacifiedOrAlly(spawnedZ),
                    "Newly spawned Zombie must immediately inherit SpeciesRule MaxHealth=120 and ALLY role");
            List<ItemEntity> drops = new java.util.ArrayList<>();
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingDropsEvent(
                    spawnedZ, level.damageSources().playerAttack(player), drops, 0, true));
            h.assertTrue(!drops.isEmpty() && drops.get(0).getItem().is(Items.DIAMOND),
                    "Zombie species drop override must drop Diamond");

            // 3. Chapter 2 (Recipes & Offhand Item)
            ItemStack stick = new ItemStack(Items.STICK, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.AUTHOR_BRUSH.get()));
            player.setItemInHand(InteractionHand.OFF_HAND, stick);
            String editedCh2 = "[合成] minecraft:dirt + minecraft:dirt -> minecraft:emerald x3 | 名称=CodexEmerald\n"
                    + "[副手物品] 木棍 | 可食用=是 | 永不消耗=是 | 归位防毁=是 | 词条=破甲";
            var res2 = WorldCodexEngine.applyChapterText(level, player, 2, "", editedCh2, null);
            h.assertTrue(res2.applied() >= 2, "Chapter 2 codex edit must add custom recipe & annotate offhand stick");
            h.assertTrue(!AuthorManuscriptWorldData.get(level.getServer()).getCustomRecipes().isEmpty()
                            && AuthorAnnotationManager.isEdibleOverride(stick)
                            && AuthorAnnotationManager.isInfinite(stick)
                            && AuthorAnnotationManager.isSoulbound(stick),
                    "Chapter 2 codex edit must register recipe and apply edible/infinite/soulbound flags to offhand stick");

            // 4. Chapter 4 (Causality Rule): hurt -> heal
            String editedCh4 = "[因果] CodexHeal | 当 怪打我(hostile) -> 改为治疗() | 启用=是";
            var res4 = WorldCodexEngine.applyChapterText(level, player, 4, "", editedCh4, null);
            h.assertTrue(res4.applied() >= 1, "Chapter 4 codex edit must register causality rule");
            player.setGameMode(GameType.SURVIVAL);
            player.setHealth(12.0f);
            var hurtEvt = new net.minecraftforge.event.entity.living.LivingHurtEvent(
                    player, level.damageSources().mobAttack(spawnedZ), 4.0f);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(hurtEvt);
            h.assertTrue(hurtEvt.isCanceled() && player.getHealth() > 12.0f,
                    "Codex Chapter 4 causality rule must cancel hit & heal player");

            // 5. Undo Codex Edit reverts Chapter 4 causality rule cleanly
            h.assertTrue(WorldCodexEngine.undoLastCodexEdit(level.getServer(), player),
                    "undoLastCodexEdit must succeed after codex mutations");
            h.assertTrue(AuthorManuscriptWorldData.get(level.getServer()).getCausalityRules().isEmpty(),
                    "Undoing last codex edit must revert newly added Chapter 4 causality rule");

            h.succeed();
        } finally {
            AuthorManuscriptWorldData.get(level.getServer()).resetAllForTests();
            AuthorRealityWorldData.get(level.getServer()).resetAllForDefaults();
            AuthorRollbackManager.clearAll();
            WorldCodexEngine.clearUndoHistory();
            if (spawnedZ != null) spawnedZ.discard();
            player.setGameMode(GameType.CREATIVE);
            player.setHealth(player.getMaxHealth());
            player.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", timeoutTicks = 120, batch = "calligraphy_spells")
    public static void authorBrushCalligraphyBanishAndMountain(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        Zombie banishTarget = null;
        Zombie mountainTarget = null;
        try {
            ItemStack brush = new ItemStack(ModItems.AUTHOR_BRUSH.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, brush);
            h.assertTrue(AuthorCalligraphySpell.getSelected(brush) == AuthorCalligraphySpell.BANISH,
                    "Default calligraphy spell must be BANISH");
            AuthorCalligraphySpell cursor = AuthorCalligraphySpell.getSelected(brush);
            for (int i = 0; i < AuthorCalligraphySpell.values().length; i++) {
                cursor = cursor.next();
            }
            h.assertTrue(cursor == AuthorCalligraphySpell.BANISH,
                    "Cycling through all " + AuthorCalligraphySpell.values().length + " calligraphy spells must wrap back to BANISH");

            // 1. Test 「放逐」(Black-Hole Rift Banish)
            BlockPos arenaBase = h.absolutePos(new BlockPos(8, 2, 8));
            player.moveTo(arenaBase.getX() - 4.5, arenaBase.getY(), arenaBase.getZ() + 0.5, -90.0f, 0.0f);
            banishTarget = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 8, 2, 8);
            banishTarget.moveTo(arenaBase.getX() + 0.5, arenaBase.getY(), arenaBase.getZ() + 0.5);
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, banishTarget.getEyePosition());

            boolean banishStarted = AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.BANISH);
            h.assertTrue(banishStarted, "BANISH calligraphy cast must start when aiming at zombie");

            for (int t = 0; t < 95; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
            }
            h.assertTrue(banishTarget.isRemoved() || !banishTarget.isAlive(),
                    "BANISH black-hole rift must erase target zombie cleanly");

            // 2. Test 「山」(Natural ~46x42x46 Mountain -> Real Blocks + Crush + Rollback)
            BlockPos mPos = h.absolutePos(new BlockPos(8, 2, 8));
            player.moveTo(mPos.getX() - 8.5, mPos.getY() + 1.0, mPos.getZ() + 0.5, -90.0f, 0.0f);
            mountainTarget = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 8, 2, 8);
            mountainTarget.setHealth(mountainTarget.getMaxHealth());
            mountainTarget.moveTo(mPos.getX() + 0.5, mPos.getY(), mPos.getZ() + 0.5);
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, mountainTarget.getEyePosition());

            boolean mountainStarted = AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.MOUNTAIN);
            h.assertTrue(mountainStarted, "MOUNTAIN calligraphy cast must start when aiming at zombie/ground");

            for (int t = 0; t < 80; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
            }

            int solidMountainBlocks = 0;
            for (int dx = -23; dx <= 23; dx++) {
                for (int dz = -23; dz <= 23; dz++) {
                    for (int dy = 0; dy <= 42; dy++) {
                        var st = level.getBlockState(mPos.offset(dx, dy, dz));
                        if (!st.isAir() && !st.is(net.minecraft.world.level.block.Blocks.BARRIER)) {
                            solidMountainBlocks++;
                        }
                    }
                }
            }
            h.assertTrue(solidMountainBlocks >= 5000,
                    "MOUNTAIN calligraphy must solidify colossal natural mountain blocks on impact, got=" + solidMountainBlocks);
            h.assertTrue(mountainTarget.isDeadOrDying() || mountainTarget.getHealth() < mountainTarget.getMaxHealth(),
                    "MOUNTAIN impact must crush/damage mob underneath!");

            // Verify Shift+Z rollback can restore the entire mountain cleanly
            var undoRes = AuthorRollbackManager.undoRegion(level, mPos, 56, 60, player);
            h.assertTrue(undoRes.blocksRestored() >= 5000,
                    "AuthorRollbackManager must be able to undo placed natural mountain blocks, restored=" + undoRes.blocksRestored());

            // 3. Test 「放逐」(BANISH) + 「山」(MOUNTAIN) directly on Survival & Creative ServerPlayer targets!
            ServerPlayer survivalPeer = new net.minecraftforge.common.util.FakePlayer(
                    level, new GameProfile(UUID.randomUUID(), "BanishSurvQA")) {
                @Override
                public boolean isInvulnerableTo(DamageSource source) {
                    return this.isSpectator() || ((this.isCreative() || this.getAbilities().invulnerable)
                            && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY));
                }
            };
            clearTestSpawnInvulnerable(survivalPeer);
            survivalPeer.setGameMode(GameType.SURVIVAL);
            survivalPeer.setHealth(survivalPeer.getMaxHealth());
            survivalPeer.moveTo(arenaBase.getX() + 0.5, arenaBase.getY(), arenaBase.getZ() + 0.5);
            net.minecraft.world.phys.Vec3 survOrigin = survivalPeer.position();
            boolean survBanish = AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.BANISH, survivalPeer);
            h.assertTrue(survBanish, "BANISH cast must start on Survival ServerPlayer");
            for (int t = 0; t < 95; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
            }
            h.assertTrue(survivalPeer.position().distanceTo(survOrigin) >= 100.0,
                    "BANISH must teleport Survival ServerPlayer far away (>=100 blocks), dist="
                            + survivalPeer.position().distanceTo(survOrigin));
            h.assertTrue(survivalPeer.isDeadOrDying() || survivalPeer.getHealth() < survivalPeer.getMaxHealth(),
                    "BANISH implosion must also damage Survival ServerPlayer");

            ServerPlayer creativePeer = new net.minecraftforge.common.util.FakePlayer(
                    level, new GameProfile(UUID.randomUUID(), "BanishCreaQA")) {
                @Override
                public boolean isInvulnerableTo(DamageSource source) {
                    return this.isSpectator() || ((this.isCreative() || this.getAbilities().invulnerable)
                            && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY));
                }
            };
            clearTestSpawnInvulnerable(creativePeer);
            creativePeer.setGameMode(GameType.CREATIVE);
            creativePeer.setHealth(creativePeer.getMaxHealth());
            creativePeer.moveTo(arenaBase.getX() + 0.5, arenaBase.getY(), arenaBase.getZ() + 0.5);
            net.minecraft.world.phys.Vec3 creaOrigin = creativePeer.position();
            boolean creaBanish = AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.BANISH, creativePeer);
            h.assertTrue(creaBanish, "BANISH cast must start on Creative ServerPlayer");
            for (int t = 0; t < 95; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
            }
            h.assertTrue(creativePeer.position().distanceTo(creaOrigin) >= 100.0,
                    "BANISH must teleport Creative ServerPlayer far away (>=100 blocks), dist="
                            + creativePeer.position().distanceTo(creaOrigin));
            h.assertTrue(creativePeer.isDeadOrDying() || creativePeer.getHealth() < creativePeer.getMaxHealth(),
                    "BANISH implosion must also damage Creative ServerPlayer");

            ServerPlayer mountainPeer = new net.minecraftforge.common.util.FakePlayer(
                    level, new GameProfile(UUID.randomUUID(), "MountainSurvQA")) {
                @Override
                public boolean isInvulnerableTo(DamageSource source) {
                    return this.isSpectator() || ((this.isCreative() || this.getAbilities().invulnerable)
                            && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY));
                }
            };
            clearTestSpawnInvulnerable(mountainPeer);
            mountainPeer.setGameMode(GameType.SURVIVAL);
            mountainPeer.setHealth(mountainPeer.getMaxHealth());
            mountainPeer.moveTo(mPos.getX() + 0.5, mPos.getY(), mPos.getZ() + 0.5);
            boolean survMountain = AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.MOUNTAIN, mountainPeer);
            h.assertTrue(survMountain, "MOUNTAIN cast must start on Survival ServerPlayer");
            for (int t = 0; t < 80; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
            }
            h.assertTrue(mountainPeer.isDeadOrDying() || mountainPeer.getHealth() < mountainPeer.getMaxHealth(),
                    "MOUNTAIN impact must damage Survival ServerPlayer underneath (no 0-damage bug!)");
            AuthorRollbackManager.undoRegion(level, mPos, 56, 60, player);

            // 4. Test long-range (128+ blocks) 「山」 targeting without explicitTarget & distant Shift+Z rollback
            Zombie distantMountainTarget = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 8, 2, 8);
            distantMountainTarget.setHealth(distantMountainTarget.getMaxHealth());
            distantMountainTarget.moveTo(mPos.getX() + 0.5, mPos.getY(), mPos.getZ() + 0.5);
            int distPlayerX = mPos.getX() - 128;
            level.getChunk(distPlayerX >> 4, mPos.getZ() >> 4);
            player.moveTo(distPlayerX, mPos.getY() + 6.0, mPos.getZ() + 0.5);
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                    distantMountainTarget.getEyePosition());

            boolean distantMountainStarted = AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.MOUNTAIN);
            h.assertTrue(distantMountainStarted,
                    "MOUNTAIN calligraphy cast must start from 128+ blocks away");
            for (int t = 0; t < 80; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
            }
            int distantSolidBlocks = 0;
            for (int dx = -23; dx <= 23; dx++) {
                for (int dz = -23; dz <= 23; dz++) {
                    for (int dy = 0; dy <= 42; dy++) {
                        var st = level.getBlockState(mPos.offset(dx, dy, dz));
                        if (!st.isAir() && !st.is(net.minecraft.world.level.block.Blocks.BARRIER)) {
                            distantSolidBlocks++;
                        }
                    }
                }
            }
            h.assertTrue(distantSolidBlocks >= 5000,
                    "128-block distant MOUNTAIN must solidify full mountain at target, got=" + distantSolidBlocks);
            h.assertTrue(distantMountainTarget.isDeadOrDying() || distantMountainTarget.getHealth() < distantMountainTarget.getMaxHealth(),
                    "128-block distant MOUNTAIN must crush target underneath");
            var distantUndo = AuthorRollbackManager.undoRegion(level, player.blockPosition(), 32, 60, player);
            h.assertTrue(distantUndo.blocksRestored() >= 5000,
                    "Shift+Z undoRegion from 128+ blocks away must roll back the distant mountain, restored="
                            + distantUndo.blocksRestored());
            distantMountainTarget.discard();

            h.succeed();
        } finally {
            AuthorCalligraphyManager.clearAll();
            AuthorRollbackManager.clearAll();
            if (banishTarget != null && !banishTarget.isRemoved()) banishTarget.discard();
            if (mountainTarget != null && !mountainTarget.isRemoved()) mountainTarget.discard();
            player.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", timeoutTicks = 220, batch = "calligraphy_spells")
    public static void authorBrushElementalCalligraphySpells(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        BlockPos base = h.absolutePos(new BlockPos(8, 2, 8));
        com.abovethememe.core.authorbrush.VoidPrisonManager.clearRuntime();
        com.abovethememe.core.authorbrush.CalligraphyDeathLedger.clearRuntime();
        com.abovethememe.core.authorbrush.AuthorElementalSpellManager.clearAll();
        try {
            ItemStack brush = new ItemStack(ModItems.AUTHOR_BRUSH.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, brush);
            player.moveTo(base.getX() - 4.5, base.getY(), base.getZ() + 0.5, -90.0f, 0.0f);

            h.assertTrue(level.getServer().getLevel(com.abovethememe.core.authorbrush.AbyssalOceanManager.ABYSSAL_OCEAN_KEY) != null,
                    "abovethememe:abyssal_ocean dimension must load cleanly on server");

            h.assertTrue(AuthorCalligraphySpell.WATER.requiresLivingTarget(), "WATER must require a crosshair target");
            h.assertTrue(AuthorCalligraphySpell.LIGHTNING.requiresLivingTarget(), "LIGHTNING must require a crosshair target");
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                    player.getEyePosition().add(0.0, 25.0, 0.0));
            h.assertFalse(AuthorCalligraphyManager.startCalligraphyCast(
                            player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.WATER),
                    "WATER without crosshair target must be rejected outside abyssal_ocean");
            h.assertFalse(AuthorCalligraphyManager.startCalligraphyCast(
                            player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.LIGHTNING),
                    "LIGHTNING without crosshair target must be rejected");

            // 1. WATER: seamless ocean chasm drags crosshair target(s) into Void-lethal abyssal_ocean WITHOUT dragging caster
            Zombie waterTarget = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 8, 2, 8);
            waterTarget.setHealth(waterTarget.getMaxHealth());
            waterTarget.setAirSupply(30);
            Zombie waterBystander = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 8, 2, 16);
            waterBystander.setHealth(waterBystander.getMaxHealth());
            boolean bystanderPulledInward = false;
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, waterTarget.getEyePosition());
            h.assertTrue(AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.WATER, waterTarget), "WATER cast must start");
            for (int t = 0; t < 44; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
                com.abovethememe.core.authorbrush.AbyssalOceanManager.tickServer(level.getServer());
                com.abovethememe.core.authorbrush.AuthorElementalSpellManager.tickServer(level.getServer());
                if (waterBystander.getDeltaMovement().z < -0.15) {
                    bystanderPulledInward = true;
                }
            }
            h.assertTrue(player.level() == level, "WATER must NEVER drag the caster into abyssal_ocean");
            h.assertTrue(bystanderPulledInward,
                    "WATER Overworld vortex must physically pull nearby bystanders inside 14m toward the chasm");
            h.assertTrue(waterTarget.getAirSupply() <= 0, "WATER domain must drain underwater oxygen");
            h.assertTrue(waterTarget.isDeadOrDying() || waterTarget.isRemoved(),
                    "WATER target execution must fatally crush and kill crosshair target");
            h.assertTrue(!level.getBlockState(base).is(net.minecraft.world.level.block.Blocks.WATER),
                    "WATER VFX must never place vanilla Blocks.WATER");
            waterTarget.discard();
            waterBystander.discard();

            // Direct Void-hazard check inside abyssal_ocean: any non-creative mob inside dies immediately
            ServerLevel abyssOcean = level.getServer().getLevel(com.abovethememe.core.authorbrush.AbyssalOceanManager.ABYSSAL_OCEAN_KEY);
            h.assertTrue(abyssOcean != null, "abyssal_ocean level must exist");
            int oceanCx = (base.getX() + 8) >> 4;
            int oceanCz = (base.getZ() + 8) >> 4;
            BlockPos voidPos = new BlockPos(base.getX() + 8, (int) com.abovethememe.core.authorbrush.AbyssalOceanManager.ABYSSAL_SUBMERGE_Y, base.getZ() + 8);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    abyssOcean.setChunkForced(oceanCx + dx, oceanCz + dz, true);
                    abyssOcean.getChunk(oceanCx + dx, oceanCz + dz);
                }
            }
            for (int ct = 0; ct < 40 && !abyssOcean.isPositionEntityTicking(voidPos); ct++) {
                while (abyssOcean.getChunkSource().pollTask()) {}
                abyssOcean.getChunkSource().tick(() -> true, false);
                abyssOcean.tick(() -> true);
                if (!abyssOcean.isPositionEntityTicking(voidPos)) {
                    try { Thread.sleep(10L); } catch (InterruptedException ignored) {}
                }
            }
            Zombie voidTestMob = EntityType.ZOMBIE.create(abyssOcean);
            h.assertTrue(voidTestMob != null, "Must create test zombie inside abyssal_ocean");
            voidTestMob.moveTo(base.getX() + 8.5, com.abovethememe.core.authorbrush.AbyssalOceanManager.ABYSSAL_SUBMERGE_Y, base.getZ() + 8.5);
            abyssOcean.addFreshEntity(voidTestMob);
            abyssOcean.tick(() -> true);
            com.abovethememe.core.authorbrush.AbyssalOceanManager.tickServer(level.getServer());
            h.assertTrue(voidTestMob.isDeadOrDying() || voidTestMob.isRemoved(),
                    "Any living mob entering abyssal_ocean must die immediately like the Void");
            voidTestMob.discard();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    abyssOcean.setChunkForced(oceanCx + dx, oceanCz + dz, false);
                }
            }

            // 2. WIND: massive AOE hurricane flays & kills all mobs in the downwind corridor
            Zombie windTarget = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 8, 2, 8);
            windTarget.setHealth(windTarget.getMaxHealth());
            Zombie windTargetAoe = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 15, 2, 11);
            windTargetAoe.setHealth(windTargetAoe.getMaxHealth());
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, windTarget.getEyePosition());
            h.assertTrue(AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.WIND, windTarget), "WIND cast must start");
            double maxWindSpeed = 0.0;
            for (int t = 0; t < 130; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
                com.abovethememe.core.authorbrush.AuthorElementalSpellManager.tickServer(level.getServer());
                if (windTarget.isAlive()) {
                    maxWindSpeed = Math.max(maxWindSpeed, windTarget.getDeltaMovement().length());
                }
            }
            h.assertTrue(maxWindSpeed > 0.3,
                    "WIND hurricane must apply real downwind/upward velocity (> 0.3) before killing targets");
            h.assertTrue(windTarget.isDeadOrDying() || windTarget.isRemoved(),
                    "WIND hurricane must progressively strip and kill primary target");
            h.assertTrue(windTargetAoe.isDeadOrDying() || windTargetAoe.isRemoved(),
                    "WIND AOE hurricane must catch and kill multiple targets downwind");
            windTarget.discard();
            windTargetAoe.discard();

            // 3. FIRE: ignites even fire-immune Blaze & burns blocks in place to ash
            h.assertFalse(AuthorCalligraphySpell.FIRE.requiresLivingTarget(),
                    "FIRE spell must support block/ground targets in addition to living entities");
            net.minecraft.world.entity.monster.Blaze blazeTarget = h.spawnWithNoFreeWill(EntityType.BLAZE, 8, 2, 8);
            blazeTarget.setHealth(blazeTarget.getMaxHealth());
            h.assertTrue(AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.FIRE, blazeTarget), "FIRE cast must start");
            for (int t = 0; t < 130; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
                com.abovethememe.core.authorbrush.AuthorElementalSpellManager.tickServer(level.getServer());
            }
            h.assertTrue(blazeTarget.isDeadOrDying() || blazeTarget.isRemoved(),
                    "FIRE ash incineration must burn even fire-immune targets to ash");
            blazeTarget.discard();

            BlockPos fireBlockPos = base.offset(4, 1, 1);
            level.setBlock(fireBlockPos, net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState(), 3);
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                    net.minecraft.world.phys.Vec3.atCenterOf(fireBlockPos));
            h.assertTrue(AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.FIRE), "FIRE block cast must start");
            for (int t = 0; t < 120; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
                com.abovethememe.core.authorbrush.AuthorElementalSpellManager.tickServer(level.getServer());
            }
            h.assertTrue(level.getBlockState(fireBlockPos).isAir(),
                    "FIRE cast aimed at blocks must incinerate blocks in place to ash");

            // 4. IMPRISON: blocks teleportTo, randomTeleport, EnderPearl & /tp, and clamps escape back inside
            ServerPlayer prisonerPlayer = new net.minecraftforge.common.util.FakePlayer(
                    level, new GameProfile(UUID.randomUUID(), "VoidPrisonQA"));
            clearTestSpawnInvulnerable(prisonerPlayer);
            prisonerPlayer.setGameMode(GameType.SURVIVAL);
            prisonerPlayer.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
            h.assertTrue(AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.IMPRISON, prisonerPlayer), "IMPRISON cast must start");
            for (int t = 0; t < 28; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
                com.abovethememe.core.authorbrush.VoidPrisonManager.tickPrisons(level.getServer());
            }
            h.assertTrue(com.abovethememe.core.authorbrush.VoidPrisonManager.isImprisoned(prisonerPlayer.getUUID()),
                    "Target must be registered in permanent VoidPrisonManager");
            var prisonRec = com.abovethememe.core.authorbrush.VoidPrisonManager.getPrison(prisonerPlayer.getUUID());
            h.assertTrue(prisonRec != null && Math.abs(prisonRec.radius() * 2.0 - prisonRec.height()) < 0.01,
                    "Void Prison must form a strict 6-face cube (width == height)");
            double farX = base.getX() + 120.0;
            prisonerPlayer.teleportTo(level, farX, base.getY() + 10.0, base.getZ() + 120.0, 0f, 0f);
            h.assertTrue(prisonerPlayer.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base)) < 10.0,
                    "Void Prison must block ServerPlayer.teleportTo escapes");
            boolean randOk = prisonerPlayer.randomTeleport(farX, base.getY(), base.getZ() + 80.0, false);
            h.assertFalse(randOk, "Void Prison must block randomTeleport");
            var dummyPearl = new net.minecraft.world.entity.projectile.ThrownEnderpearl(level, prisonerPlayer);
            var pearlEv = new net.minecraftforge.event.entity.EntityTeleportEvent.EnderPearl(
                    prisonerPlayer, farX, base.getY(), base.getZ() + 60.0, dummyPearl, 5.0f,
                    net.minecraft.world.phys.BlockHitResult.miss(
                            new net.minecraft.world.phys.Vec3(farX, base.getY(), base.getZ() + 60.0),
                            net.minecraft.core.Direction.UP,
                            BlockPos.containing(farX, base.getY(), base.getZ() + 60.0)));
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(pearlEv);
            h.assertTrue(pearlEv.isCanceled(), "Void Prison must cancel EnderPearl teleport event");
            dummyPearl.discard();
            var tpCmdEv = new net.minecraftforge.event.entity.EntityTeleportEvent.TeleportCommand(
                    prisonerPlayer, farX, base.getY(), base.getZ() + 60.0);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(tpCmdEv);
            h.assertTrue(tpCmdEv.isCanceled(), "Void Prison must cancel /tp TeleportCommand event");
            // Simulate raw movement breach -> server tick must clamp back inside with elastic rebound
            prisonerPlayer.setPos(farX, base.getY() + 25.0, base.getZ() + 40.0);
            com.abovethememe.core.authorbrush.VoidPrisonManager.tickPrisons(level.getServer());
            h.assertTrue(prisonerPlayer.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base)) < 10.0,
                    "Void Prison tick must clamp escaped prisoners back inside");
            h.assertTrue(prisonerPlayer.getDeltaMovement().x < -0.1 && prisonerPlayer.getDeltaMovement().z < -0.1,
                    "Void Prison wall breach must apply elastic inward rebound velocity");

            // 4a. Death / Respawn must NOT release an imprisoned player
            prisonerPlayer.setPos(farX, base.getY() + 20.0, base.getZ() + 100.0);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(prisonerPlayer, false));
            h.assertTrue(com.abovethememe.core.authorbrush.VoidPrisonManager.isImprisoned(prisonerPlayer.getUUID()),
                    "Void Prison must persist through player death/respawn");
            h.assertTrue(prisonerPlayer.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base)) < 10.0,
                    "PlayerRespawnEvent must immediately pull imprisoned player back inside the cube");

            // 4b. Outbound ranged attacks, projectiles, aggro, and tethered sub-entities are sealed inside the cube
            Skeleton prisonerMob = h.spawnWithNoFreeWill(EntityType.SKELETON, 6, 2, 6);
            prisonerMob.invulnerableTime = 0;
            com.abovethememe.core.authorbrush.VoidPrisonManager.imprison(level, player, prisonerMob, 777L);
            Zombie outsideVictim = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 20, 2, 6);
            outsideVictim.invulnerableTime = 0;
            outsideVictim.setHealth(outsideVictim.getMaxHealth());

            prisonerMob.setTarget(outsideVictim);
            com.abovethememe.core.authorbrush.VoidPrisonManager.tickPrisons(level.getServer());
            h.assertTrue(prisonerMob.getTarget() == null,
                    "Imprisoned mob must not keep aggro target outside Void Prison");

            boolean hurtOutside = outsideVictim.hurt(level.damageSources().mobAttack(prisonerMob), 6.0f);
            h.assertFalse(hurtOutside, "Imprisoned mob must not deal damage outside Void Prison");
            h.assertTrue(outsideVictim.getHealth() >= outsideVictim.getMaxHealth() - 0.01f,
                    "External victim health must remain untouched after blocked outbound attack");

            var outArrow = new net.minecraft.world.entity.projectile.Arrow(level, prisonerMob);
            outArrow.setPos(prisonerMob.getX(), prisonerMob.getY() + 1.0, prisonerMob.getZ());
            level.addFreshEntity(outArrow);
            outArrow.setPos(outsideVictim.getX(), outsideVictim.getY() + 1.0, outsideVictim.getZ());
            com.abovethememe.core.authorbrush.VoidPrisonManager.tickPrisons(level.getServer());
            h.assertTrue(!outArrow.isAlive() || outArrow.isRemoved(),
                    "Outbound projectile fired by imprisoned entity must be destroyed at/beyond cube boundary");

            EvokerFangs outFangs = new EvokerFangs(level, outsideVictim.getX(), outsideVictim.getY(), outsideVictim.getZ(),
                    0f, 0, prisonerMob);
            boolean fangsAdded = level.addFreshEntity(outFangs);
            h.assertFalse(fangsAdded && outFangs.isAlive() && !outFangs.isRemoved(),
                    "EvokerFangs owned by imprisoned mob must be blocked from spawning outside cube");

            var subMob = new net.minecraft.world.entity.monster.Silverfish(EntityType.SILVERFISH, level);
            subMob.setPos(prisonerMob.getX(), prisonerMob.getY(), prisonerMob.getZ());
            level.addFreshEntity(subMob);
            subMob.setPos(outsideVictim.getX(), outsideVictim.getY() + 2.0, outsideVictim.getZ());
            com.abovethememe.core.authorbrush.VoidPrisonManager.tickPrisons(level.getServer());
            h.assertTrue(subMob.position().distanceTo(prisonerMob.position()) < 10.0,
                    "Tethered/sub-entity spawned inside Void Prison must be clamped back inside if moving out");
            subMob.discard();
            outsideVictim.discard();
            com.abovethememe.core.authorbrush.VoidPrisonManager.release(level.getServer(), prisonerMob.getUUID());
            prisonerMob.discard();

            // 4c. Meta-Principle (元理级) anomalies CAN shatter one's own Void Prison
            h.assertTrue(com.abovethememe.core.authorbrush.VoidPrisonManager.isImprisoned(prisonerPlayer.getUUID()),
                    "prisonerPlayer must still be imprisoned before Meta-Principle breakout");
            prisonerPlayer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            prisonerPlayer.getPersistentData().remove("abovethememe:air_slash_cd");
            ConceptKnifeDispatcher.handleAirLeftClick(prisonerPlayer);
            h.assertFalse(com.abovethememe.core.authorbrush.VoidPrisonManager.isImprisoned(prisonerPlayer.getUUID()),
                    "OOB-ConceptKnife (元理级) must break own Void Prison");

            com.abovethememe.core.authorbrush.VoidPrisonManager.imprison(level, player, prisonerPlayer, 888L);
            h.assertTrue(com.abovethememe.core.authorbrush.VoidPrisonManager.isImprisoned(prisonerPlayer.getUUID()),
                    "prisonerPlayer must be re-imprisoned before custom Meta anomaly test");
            ItemStack metaCustom = new ItemStack(net.minecraft.world.item.Items.AMETHYST_SHARD);
            net.minecraft.nbt.CompoundTag caTag = new net.minecraft.nbt.CompoundTag();
            caTag.putString("code", "OOB-META-TEST");
            caTag.putString("title", "破界秘钥");
            caTag.putString("tier", "元理级");
            metaCustom.getOrCreateTag().put(AuthorAnnotationManager.TAG_CUSTOM_ANOMALY, caTag);
            prisonerPlayer.setItemInHand(InteractionHand.MAIN_HAND, metaCustom);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem(
                            prisonerPlayer, InteractionHand.MAIN_HAND));
            h.assertFalse(com.abovethememe.core.authorbrush.VoidPrisonManager.isImprisoned(prisonerPlayer.getUUID()),
                    "Custom Meta-Principle (元理级) anomaly item must break Void Prison on use");

            com.abovethememe.core.authorbrush.VoidPrisonManager.release(level.getServer(), prisonerPlayer.getUUID());

            // 5. LIGHTNING: cloud lightning dragon slams, blasts nearby mobs, carves crater & kills target
            BlockPos zapFloor = base.below();
            level.setBlock(zapFloor, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
            Zombie zapTarget = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 8, 2, 8);
            zapTarget.setHealth(zapTarget.getMaxHealth());
            Zombie zapBystander = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 12, 2, 8);
            zapBystander.invulnerableTime = 0;
            zapBystander.setHealth(zapBystander.getMaxHealth());
            float zapBystanderStartHp = zapBystander.getHealth();
            double maxBlastSpeed = 0.0;
            h.assertTrue(AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.LIGHTNING, zapTarget), "LIGHTNING cast must start");
            for (int t = 0; t < 68; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
                com.abovethememe.core.authorbrush.AuthorElementalSpellManager.tickServer(level.getServer());
                maxBlastSpeed = Math.max(maxBlastSpeed, zapBystander.getDeltaMovement().length());
            }
            h.assertTrue(zapTarget.isDeadOrDying() || zapTarget.isRemoved(),
                    "Lightning Dragon dive must kill target on impact");
            h.assertTrue(zapBystander.getHealth() < zapBystanderStartHp && maxBlastSpeed > 0.35,
                    "LIGHTNING radial blast must damage and launch nearby bystander mobs outward");
            h.assertTrue(level.getBlockState(zapFloor).isAir(),
                    "LIGHTNING impact must carve a real ground crater block at the strike site");
            var lightningUndo = AuthorRollbackManager.undoRegion(level, zapFloor, 8, 120, null);
            h.assertTrue(lightningUndo.blocksRestored() > 0 && !level.getBlockState(zapFloor).isAir(),
                    "AuthorRollbackManager must roll back LIGHTNING crater blocks");
            zapTarget.discard();
            zapBystander.discard();

            // 6. DEATH: kills Creeper, disintegrates Stone block to Air, and casts cleanly on Sky
            net.minecraft.world.entity.monster.Creeper creeper = h.spawnWithNoFreeWill(EntityType.CREEPER, 8, 2, 8);
            creeper.setHealth(creeper.getMaxHealth());
            h.assertTrue(AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.DEATH, creeper), "DEATH entity cast must start");
            for (int t = 0; t < 105; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
                com.abovethememe.core.authorbrush.AuthorElementalSpellManager.tickServer(level.getServer());
            }
            h.assertTrue(creeper.isDeadOrDying() || creeper.isRemoved(),
                    "DEATH calligraphy must end Creeper lifespan");
            creeper.discard();

            BlockPos stonePos = base.offset(3, 1, 0);
            level.setBlock(stonePos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                    net.minecraft.world.phys.Vec3.atCenterOf(stonePos));
            h.assertTrue(AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.DEATH), "DEATH block cast must start");
            for (int t = 0; t < 60; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
                com.abovethememe.core.authorbrush.AuthorElementalSpellManager.tickServer(level.getServer());
            }
            h.assertTrue(level.getBlockState(stonePos).isAir(), "DEATH aimed at block must turn block to ash/air");

            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                    player.getEyePosition().add(0.0, 40.0, 0.0));
            h.assertTrue(AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.DEATH), "DEATH sky cast must start");
            for (int t = 0; t < 28; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
                com.abovethememe.core.authorbrush.AuthorElementalSpellManager.tickServer(level.getServer());
            }

            // DEATH fallback when target died mid-writing: still emits ash-to-brush VFX cleanly
            var missingTargetDeath = new com.abovethememe.core.authorbrush.AuthorElementalSpellManager.DeathTargetInfo(
                    com.abovethememe.core.authorbrush.AuthorElementalSpellManager.DeathMode.ENTITY,
                    null, null, null, "@raw:DeadMidCast 寿尽", "DeadMidCast 寿尽");
            h.assertTrue(com.abovethememe.core.authorbrush.AuthorElementalSpellManager.beginElementalEffect(
                            level, player, null, AuthorCalligraphySpell.DEATH,
                            player.getUUID(), null, net.minecraft.world.phys.Vec3.atCenterOf(base), base, 991L, missingTargetDeath),
                    "DEATH must still emit VFX even if entity died before writing completed");

            // 7. LIFE: resurrects dead sheep recorded in past 30 minutes
            net.minecraft.world.entity.animal.Sheep deadSheep = h.spawnWithNoFreeWill(EntityType.SHEEP, 10, 2, 8);
            deadSheep.setCustomName(net.minecraft.network.chat.Component.literal("CalligraphyReviveSheep"));
            com.abovethememe.core.authorbrush.CalligraphyDeathLedger.recordDeath(level, deadSheep, System.currentTimeMillis());
            deadSheep.discard();

            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                    net.minecraft.world.phys.Vec3.atBottomCenterOf(base.offset(2, 0, 0)));
            h.assertTrue(AuthorCalligraphyManager.startCalligraphyCast(
                    player, InteractionHand.MAIN_HAND, AuthorCalligraphySpell.LIFE), "LIFE cast must start");
            for (int t = 0; t < 105; t++) {
                AuthorCalligraphyManager.tickServer(level.getServer());
                com.abovethememe.core.authorbrush.AuthorElementalSpellManager.tickServer(level.getServer());
            }
            var revivedList = level.getEntitiesOfClass(
                    net.minecraft.world.entity.animal.Sheep.class,
                    new net.minecraft.world.phys.AABB(base).inflate(com.abovethememe.core.authorbrush.CalligraphyDeathLedger.RESURRECT_RADIUS),
                    s -> s.hasCustomName() && "CalligraphyReviveSheep".equals(s.getCustomName().getString()) && s.isAlive());
            h.assertFalse(revivedList.isEmpty(), "LIFE must reconstruct dead sheep recorded within 30 real minutes");
            revivedList.forEach(net.minecraft.world.entity.Entity::discard);

            h.succeed();
        } finally {
            com.abovethememe.core.authorbrush.VoidPrisonManager.clearRuntime();
            com.abovethememe.core.authorbrush.CalligraphyDeathLedger.clearRuntime();
            com.abovethememe.core.authorbrush.AuthorElementalSpellManager.clearAll();
            AuthorCalligraphyManager.clearAll();
            AuthorRollbackManager.clearAll();
            player.getInventory().clearContent();
        }
    }

    private static void clearTestSpawnInvulnerable(ServerPlayer sp) {
        for (String fieldName : new String[]{"spawnInvulnerableTime", "f_8920_"}) {
            try {
                var f = ServerPlayer.class.getDeclaredField(fieldName);
                f.setAccessible(true);
                f.setInt(sp, 0);
                return;
            } catch (Throwable ignored) {
            }
        }
    }

    @GameTest(template = "arena", batch = "stealth_and_voice_isolated", timeoutTicks = 100)
    public static void stealthItemModificationAndReveal(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        player.getInventory().clearContent();
        try {
            // Build enchanted diamond sword, sever Sharpness III & attack_damage, and graft apple food + attack bonus
            ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
            sword.enchant(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 3);
            ItemStack enchPaper = ItemMechanicInspector.severItemTrait(
                    sword, OpenTraitSeverScreenPacket.KIND_ITEM_ENCHANT, 3, "minecraft:sharpness");
            h.assertTrue(!enchPaper.isEmpty(), "Sharpness III must sever cleanly from Diamond Sword");
            ItemStack attrPaper = ItemMechanicInspector.severItemTrait(
                    sword, OpenTraitSeverScreenPacket.KIND_ITEM_ATTR, 0, "mainhand|minecraft:generic.attack_damage");
            h.assertTrue(!attrPaper.isEmpty(), "attack_damage must sever cleanly from Diamond Sword");
            ItemStack applePaper = JsonTraitPaperItem.createItemFoodPaper(4, 0.3f, new net.minecraft.nbt.ListTag(), "Apple");
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(sword, applePaper),
                    "Apple food paper must graft onto modified sword");

            // Also test [刀] attachment on a normal Wooden Pickaxe
            ItemStack pick = new ItemStack(Items.WOODEN_PICKAXE);
            ConceptBladeAttachment.attach(pick);
            h.assertTrue(ConceptBladeAttachment.isAttached(pick), "Concept blade should attach onto wooden pickaxe");

            // Native OOB item distinction
            h.assertTrue(!OobFrameConcept.isNativeOobItem(sword), "Modified vanilla sword must NOT be a native OOB item");
            h.assertTrue(!OobFrameConcept.isNativeOobItem(pick), "Blade-attached pickaxe must NOT be a native OOB item");
            h.assertTrue(OobFrameConcept.isNativeOobItem(new ItemStack(ModItems.CONCEPT_KNIFE.get())),
                    "Concept Knife must remain a native OOB item");

            // 1. Only a blade reveals modifications. A brush cannot substitute for it.
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            h.assertTrue(!ConceptItemGrafting.canViewerSeeItemModifications(player),
                    "Empty-handed player without Knife/Brush must NOT see item modifications");

            java.util.List<Component> emptyHandLines = sword.getTooltipLines(player, net.minecraft.world.item.TooltipFlag.Default.NORMAL);
            StringBuilder emptyHandJoined = new StringBuilder();
            for (Component c : emptyHandLines) {
                emptyHandJoined.append(c.getString()).append('\n');
            }
            String emptyHandText = emptyHandJoined.toString();
            String sharpName = net.minecraft.world.item.enchantment.Enchantments.SHARPNESS.getFullname(3).getString();
            h.assertTrue(emptyHandText.contains(sharpName),
                    "Tooltip without Concept Knife must stealth-show original Sharpness III, got:\n" + emptyHandText);
            h.assertTrue(!emptyHandText.contains("概念赋予"),
                    "Tooltip without Concept Knife must hide grafted concept line, got:\n" + emptyHandText);

            h.assertTrue(ConceptBladeAttachment.isAttached(pick)
                            && !ConceptItemGrafting.canViewerSeeItemModifications(player),
                    "Blade-attached pickaxe in chest/hand must remain stealth-hidden when viewer lacks Knife/Brush");

            player.getInventory().setItem(20, new ItemStack(ModItems.AUTHOR_BRUSH.get()));
            h.assertFalse(ConceptItemGrafting.canViewerSeeItemModifications(player),
                    "The brush alone disclosed the graft");
            h.assertTrue(sword.getTooltipLines(player, net.minecraft.world.item.TooltipFlag.Default.NORMAL).stream()
                    .noneMatch(line -> line.getString().contains("概念赋予")), "Brush revealed item traits");

            // 2. Carrying Concept Knife or blade-attached item in a non-hotbar backpack slot reveals modified state
            player.getInventory().setItem(20, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            h.assertTrue(ConceptItemGrafting.canViewerSeeItemModifications(player),
                    "Player carrying Concept Knife in backpack slot MUST see item modifications");

            java.util.List<Component> bagRevealedLines = sword.getTooltipLines(player, net.minecraft.world.item.TooltipFlag.Default.NORMAL);
            StringBuilder bagRevealedJoined = new StringBuilder();
            for (Component c : bagRevealedLines) {
                bagRevealedJoined.append(c.getString()).append('\n');
            }
            String bagRevealedText = bagRevealedJoined.toString();
            h.assertTrue(!bagRevealedText.contains(sharpName),
                    "Revealed tooltip with Concept Knife in backpack must show Sharpness III was removed");
            h.assertTrue(bagRevealedText.contains("概念赋予"),
                    "Revealed tooltip with Concept Knife in backpack must show grafted concept line, got:\n" + bagRevealedText);

            player.getInventory().setItem(20, ItemStack.EMPTY);
            h.assertTrue(!ConceptItemGrafting.canViewerSeeItemModifications(player),
                    "Player after removing Concept Knife from backpack must no longer see item modifications");

            player.getInventory().setItem(25, pick.copy());
            h.assertTrue(ConceptItemGrafting.canViewerSeeItemModifications(player),
                    "Player carrying blade-attached item in backpack slot MUST see item modifications");
            player.getInventory().setItem(25, ItemStack.EMPTY);

            // 3. Holding Concept Knife in mainhand (and offhand): true modified state reveals immediately!
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            h.assertTrue(ConceptItemGrafting.canViewerSeeItemModifications(player),
                    "Player holding Concept Knife in main hand MUST see item modifications");

            java.util.List<Component> revealedLines = sword.getTooltipLines(player, net.minecraft.world.item.TooltipFlag.Default.NORMAL);
            StringBuilder revealedJoined = new StringBuilder();
            for (Component c : revealedLines) {
                revealedJoined.append(c.getString()).append('\n');
            }
            String revealedText = revealedJoined.toString();
            h.assertTrue(!revealedText.contains(sharpName),
                    "Revealed tooltip with Concept Knife must show Sharpness III was removed");
            h.assertTrue(revealedText.contains("概念赋予"),
                    "Revealed tooltip with Concept Knife must show grafted concept line, got:\n" + revealedText);

            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            h.assertTrue(ConceptItemGrafting.canViewerSeeItemModifications(player),
                    "Player holding Concept Knife in offhand MUST also see item modifications");

            // 4. Attached Concept Blade right-click behavior must match standalone ConceptKnifeItem
            BlockPos testBlockPos = h.absolutePos(new BlockPos(2, 1, 2));
            level.setBlock(testBlockPos, Blocks.STONE.defaultBlockState(), 3);
            net.minecraft.world.entity.animal.Pig targetMob = EntityType.PIG.create(level);
            h.assertTrue(targetMob != null, "Target pig must instantiate");
            targetMob.moveTo(testBlockPos.getX() + 0.5, testBlockPos.getY() + 1.0, testBlockPos.getZ() + 0.5);
            level.addFreshEntity(targetMob);
            try {
                player.setItemInHand(InteractionHand.MAIN_HAND, pick.copy());
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.setShiftKeyDown(false);

                net.minecraft.world.phys.BlockHitResult blockHit = new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(testBlockPos), net.minecraft.core.Direction.UP, testBlockPos, false);
                net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock normalBlockEvt =
                        new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                                player, InteractionHand.MAIN_HAND, testBlockPos, blockHit);
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(normalBlockEvt);
                h.assertTrue(normalBlockEvt.isCanceled()
                                && normalBlockEvt.getCancellationResult() == net.minecraft.world.InteractionResult.SUCCESS,
                        "Normal right-click on block with attached blade must cancel with SUCCESS");

                net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific normalEntityEvt =
                        new net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific(
                                player, InteractionHand.MAIN_HAND, targetMob, targetMob.position());
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(normalEntityEvt);
                h.assertTrue(normalEntityEvt.isCanceled()
                                && normalEntityEvt.getCancellationResult() == net.minecraft.world.InteractionResult.SUCCESS,
                        "Normal right-click on entity with attached blade must cancel with SUCCESS");

                net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem normalAirEvt =
                        new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem(
                                player, InteractionHand.MAIN_HAND);
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(normalAirEvt);
                h.assertTrue(normalAirEvt.isCanceled()
                                && normalAirEvt.getCancellationResult().consumesAction(),
                        "Normal right-click in air with attached blade must cancel and consume action");

                player.setShiftKeyDown(true);
                net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock sneakEmptyBlockEvt =
                        new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                                player, InteractionHand.MAIN_HAND, testBlockPos, blockHit);
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(sneakEmptyBlockEvt);
                h.assertTrue(sneakEmptyBlockEvt.getUseBlock() == net.minecraftforge.eventbus.api.Event.Result.DENY
                                && sneakEmptyBlockEvt.getUseItem() == net.minecraftforge.eventbus.api.Event.Result.DENY,
                        "Sneak right-click on block with empty offhand and attached blade must DENY block and item use");
            } finally {
                player.setShiftKeyDown(false);
                if (!targetMob.isRemoved()) {
                    targetMob.discard();
                }
            }

            h.succeed();
        } finally {
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        }
    }

    @GameTest(template = "arena", batch = "stealth_and_voice_isolated", timeoutTicks = 100)
    public static void creatureVoiceSeverAndUsage(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        ISeveredCapability pCap = SeveredCapabilityProvider.get(player).orElseThrow();
        pCap.setGraftedSoundId("");
        pCap.getBorrowedActiveSkills().removeIf(s -> s.startsWith("voice_mimic|"));
        player.getInventory().clearContent();

        net.minecraft.world.entity.animal.Pig pig = EntityType.PIG.create(level);
        net.minecraft.world.entity.monster.EnderMan enderman = EntityType.ENDERMAN.create(level);
        net.minecraft.world.entity.monster.Creeper creeper = EntityType.CREEPER.create(level);
        BlockPos trapPos = h.absolutePos(new BlockPos(5, 2, 5));
        try {
            h.assertTrue(pig != null && enderman != null && creeper != null, "Mobs must instantiate");
            BlockPos spawn = h.absolutePos(new BlockPos(4, 2, 4));
            pig.moveTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5);
            level.addFreshEntity(pig);

            // 1. Dynamic signature voice resolution (NOT note_block.harp fallback!)
            String pigSound = EntityConceptRulesHandler.resolveEntitySignatureSound(pig);
            String endermanSound = EntityConceptRulesHandler.resolveEntitySignatureSound(enderman);
            String creeperSound = EntityConceptRulesHandler.resolveEntitySignatureSound(creeper);
            h.assertTrue("minecraft:entity.pig.ambient".equals(pigSound), "Pig signature sound mismatch: " + pigSound);
            h.assertTrue("minecraft:entity.enderman.scream".equals(endermanSound), "Enderman signature sound mismatch: " + endermanSound);
            h.assertTrue("minecraft:entity.creeper.primed".equals(creeperSound), "Creeper signature sound mismatch: " + creeperSound);

            // 2. Sever voice from Pig -> Pig silenced & drops real sound paper
            ISeveredCapability pigCap = SeveredCapabilityProvider.get(pig).orElseThrow();
            h.assertTrue(ModMechanicInspector.severBioPassive(level, pig, pigCap, EntityConceptRulesHandler.BIO_VOICE, player),
                    "Severing BIO_VOICE from Pig must succeed");
            h.assertTrue(pig.isSilent() && pigCap.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_VOICE),
                    "Pig must be silenced after BIO_VOICE sever");

            ItemStack pigPaper = ItemStack.EMPTY;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack st = player.getInventory().getItem(i);
                if (st.getItem() instanceof JsonTraitPaperItem && st.hasTag()
                        && "sound:minecraft:entity.pig.ambient".equals(st.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID))) {
                    pigPaper = st.copy();
                    break;
                }
            }
            h.assertTrue(!pigPaper.isEmpty(), "Severing Pig voice must drop sound:minecraft:entity.pig.ambient paper");

            // 3. Apply Pig sound paper onto self -> grants graftedSoundId + [G] voice_mimic active skill
            player.setItemInHand(InteractionHand.MAIN_HAND, pigPaper.copy());
            var selfUseRes = pigPaper.copy().use(level, player, InteractionHand.MAIN_HAND);
            h.assertTrue(selfUseRes.getResult().consumesAction(), "Sound paper use() on self must succeed");
            h.assertTrue("minecraft:entity.pig.ambient".equals(pCap.getGraftedSoundId()),
                    "Self use must store graftedSoundId, got=" + pCap.getGraftedSoundId());
            String voiceSkill = pCap.getBorrowedActiveSkills().stream()
                    .filter(s -> s.startsWith("voice_mimic|"))
                    .findFirst()
                    .orElse("");
            h.assertTrue(!voiceSkill.isEmpty(), "Self sound paper use must register voice_mimic [G] active skill");
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, player, voiceSkill),
                    "Casting voice_mimic [G] active skill must succeed");

            // 4. Paste another voice onto muted Pig -> un-mutes & replaces voice
            ItemStack cowPaper = JsonTraitPaperItem.createSoundConceptPaper("minecraft:entity.cow.ambient", "Cow");
            player.setItemInHand(InteractionHand.MAIN_HAND, cowPaper);
            var mobRes = cowPaper.interactLivingEntity(player, pig, InteractionHand.MAIN_HAND);
            h.assertTrue(mobRes.consumesAction(), "Applying sound paper onto Pig must succeed");
            h.assertTrue(!pig.isSilent() && !pigCap.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_VOICE),
                    "Applying sound paper onto muted Pig must un-mute Pig");
            h.assertTrue("minecraft:entity.cow.ambient".equals(pigCap.getGraftedSoundId()),
                    "Muted Pig must receive Cow graftedSoundId, got=" + pigCap.getGraftedSoundId());

            // 5. Plain right-click (NO Shift needed!) on a block grafts GRAFT_SOUND_TRAP
            level.setBlock(trapPos, Blocks.STONE.defaultBlockState(), 3);
            BlockMechanicManager.clearBlockMask(level, trapPos);
            ItemStack creeperPaper = JsonTraitPaperItem.createSoundConceptPaper("minecraft:entity.creeper.primed", "Creeper");
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, creeperPaper);
            var blockHit = new net.minecraft.world.phys.BlockHitResult(
                    net.minecraft.world.phys.Vec3.atCenterOf(trapPos), net.minecraft.core.Direction.UP, trapPos, false);
            var blockUseRes = creeperPaper.useOn(new net.minecraft.world.item.context.UseOnContext(
                    level, player, InteractionHand.MAIN_HAND, creeperPaper, blockHit));
            h.assertTrue(blockUseRes.consumesAction(), "Sound paper plain useOn block (without Shift) must succeed");
            h.assertTrue(BlockMechanicManager.hasGraftFlag(level, trapPos, BlockMechanicManager.GRAFT_SOUND_TRAP)
                            && "minecraft:entity.creeper.primed".equals(BlockMechanicManager.getBlockSoundTrap(level, trapPos)),
                    "Block must receive GRAFT_SOUND_TRAP with Creeper sound");

            // 6. Graft sound paper onto a Stick -> getGraftedSoundId returns the grafted sound
            ItemStack stick = new ItemStack(Items.STICK);
            ItemStack endermanPaper = JsonTraitPaperItem.createSoundConceptPaper("minecraft:entity.enderman.scream", "Enderman");
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick, endermanPaper),
                    "Sound paper must be graftable onto items like Stick");
            h.assertTrue("minecraft:entity.enderman.scream".equals(ConceptItemGrafting.getGraftedSoundId(stick)),
                    "Stick must expose grafted Enderman sound ID");

            h.succeed();
        } finally {
            pCap.setGraftedSoundId("");
            pCap.getBorrowedActiveSkills().removeIf(s -> s.startsWith("voice_mimic|"));
            BlockMechanicManager.clearBlockMask(level, trapPos);
            level.setBlock(trapPos, Blocks.AIR.defaultBlockState(), 3);
            if (!pig.isRemoved()) pig.discard();
            player.setShiftKeyDown(false);
            player.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", batch = "witherstorm_stability_isolated", timeoutTicks = 120)
    public static void witherStormSeverAndHighFreqUsageStability(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        player.getInventory().clearContent();

        EntityType<?> wsType = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.tryBuild("witherstormmod", "wither_storm"));
        h.assertTrue(wsType != null, "Missing witherstormmod:wither_storm entity type");
        Mob storm = (Mob) wsType.create(level);
        h.assertTrue(storm != null, "Failed to instantiate WitherStormEntity");
        BlockPos wsPos = h.absolutePos(new BlockPos(5, 3, 5));
        storm.moveTo(wsPos.getX() + 0.5, wsPos.getY(), wsPos.getZ() + 0.5);
        storm.setPersistenceRequired();
        level.addFreshEntity(storm);

        // Phayriosis can convert zombies and ravagers mid-burst. Keep all 20 hits
        // on one living target outside the phayriosis:convertable tag.
        Mob dummy = EntityType.ZOGLIN.create(level);
        h.assertTrue(dummy != null, "Zoglin dummy must instantiate");
        BlockPos zPos = h.absolutePos(new BlockPos(8, 2, 8));
        dummy.moveTo(zPos.getX() + 0.5, zPos.getY(), zPos.getZ() + 0.5);
        dummy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500.0);
        dummy.setHealth(500.0f);
        level.addFreshEntity(dummy);

        try {
            ISeveredCapability wsCap = SeveredCapabilityProvider.get(storm).orElseThrow();
            h.assertTrue(ModMechanicInspector.severNativeOnHit(level, storm, wsCap, "witherstormmod:wither_storm", player),
                    "Severing KIND_NATIVE_ON_HIT from Wither Storm must succeed");
            h.assertTrue(ModMechanicInspector.severBioPassive(level, storm, wsCap, NativeMobMechanicEngine.BIO_WITHER_STORM_DEVOUR, player),
                    "Severing BIO_WITHER_STORM_DEVOUR from Wither Storm must succeed");
            h.assertTrue(ModMechanicInspector.severBioPassive(level, storm, wsCap, NativeMobMechanicEngine.BIO_WITHER_STORM_TRACTOR, player),
                    "Severing BIO_WITHER_STORM_TRACTOR from Wither Storm must succeed");
            h.assertTrue(ModMechanicInspector.severNativeActiveSkill(level, storm, wsCap,
                    "wither_storm_flaming_skull|witherstormmod:flaming_wither_skull|凋灵风暴·烈焰凋灵之首齐射", player),
                    "Severing flaming skull skill from Wither Storm must succeed");

            // 1. High-frequency native-on-hit (20x): must hit cleanly without instantiating extra WitherStormEntities
            for (int i = 0; i < 20; i++) {
                float before = dummy.getHealth();
                h.assertTrue(NativeMobMechanicEngine.executeNativeOnHit(level, player, dummy, "witherstormmod:wither_storm"),
                        "executeNativeOnHit for witherstormmod:wither_storm must succeed cleanly on iter=" + i);
                h.assertTrue(dummy.isAlive() && dummy.getHealth() < before,
                        "Wither Storm must damage the same live target on iter=" + i
                                + " before=" + before + " after=" + dummy.getHealth() + " removed=" + dummy.isRemoved());
            }
            int stormCount = 0;
            for (Entity e : level.getEntities(dummy, dummy.getBoundingBox().inflate(96.0))) {
                if (e.getType() == wsType) {
                    stormCount++;
                }
            }
            h.assertTrue(stormCount == 1, "High-freq executeNativeOnHit must not spawn/leak extra WitherStormEntity, count=" + stormCount);

            // 2. High-frequency [G] skill casts (10x each), including legacy mod_proj/block_cluster & summon_ally/segment
            String[] specs = {
                    "wither_storm_devour|witherstormmod:wither_storm|凋灵风暴·方块簇吞噬轰击",
                    "wither_storm_tractor|witherstormmod:wither_storm|凋灵风暴·牵引光束",
                    "wither_storm_flaming_skull|witherstormmod:flaming_wither_skull|凋灵风暴·烈焰凋灵之首齐射",
                    "mod_proj|witherstormmod:block_cluster|实战捕获弹幕:block_cluster",
                    "summon_ally|witherstormmod:wither_storm_segment|实战捕获召唤:wither_storm_segment"
            };
            EntityType<?> clusterType = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.tryBuild("witherstormmod", "block_cluster"));
            EntityType<?> segmentType = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.tryBuild("witherstormmod", "wither_storm_segment"));
            for (int round = 0; round < 10; round++) {
                for (String spec : specs) {
                    if (spec.startsWith("wither_storm_devour|") || spec.contains("block_cluster")) {
                        for (BlockPos anchor : new BlockPos[]{player.blockPosition().below(), dummy.blockPosition().below()}) {
                            for (int dx = -2; dx <= 2; dx++) {
                                for (int dz = -2; dz <= 2; dz++) {
                                    for (int dy = -1; dy <= 0; dy++) {
                                        BlockPos padPos = anchor.offset(dx, dy, dz);
                                        if (level.getBlockState(padPos).isAir()) {
                                            level.setBlock(padPos, Blocks.STONE.defaultBlockState(), 3);
                                        }
                                    }
                                }
                            }
                        }
                    }
                    player.getPersistentData().remove("abovethememe:native_skill_cd");
                    boolean ok = NativeMobMechanicEngine.castSkillSpec(level, player, spec);
                    if (!spec.startsWith("summon_ally|") || round < 4) {
                        h.assertTrue(ok, "High-freq Wither Storm skill failed at round=" + round + " spec=" + spec);
                    }
                }
                for (Entity nearby : level.getEntities(player, player.getBoundingBox().inflate(48.0))) {
                    if (segmentType != null && nearby.getType() == segmentType) {
                        h.fail("Forbidden unstable Wither Storm segment entity spawned: "
                                + ForgeRegistries.ENTITY_TYPES.getKey(nearby.getType()));
                    }
                    if (clusterType != null && nearby.getType() == clusterType) {
                        nearby.discard();
                    }
                }
            }

            // 3. DynamicModBehaviorSniffer filters legacy unsafe Wither Storm internals while keeping flaming skull
            DynamicModBehaviorSniffer.recordObservedProjectile(storm, "witherstormmod:block_cluster");
            DynamicModBehaviorSniffer.recordObservedSummon(storm, "witherstormmod:wither_storm_segment");
            var obsEntries = DynamicModBehaviorSniffer.collectObservedEntries(storm, wsCap);
            h.assertTrue(obsEntries.stream().noneMatch(e -> e.keyId().contains("block_cluster") || e.keyId().contains("wither_storm_segment")),
                    "DynamicModBehaviorSniffer must reject block_cluster and wither_storm_segment");

            // 4. extractSafeAppearanceNbt keeps Phase while stripping heavy Wither Storm sub-tags
            storm.getClass().getMethod("setPhase", int.class).invoke(storm, 4);
            var safeApp = JsonTraitPaperItem.extractSafeAppearanceNbt(storm);
            h.assertTrue(safeApp.getInt("Phase") >= 4, "extractSafeAppearanceNbt must retain Phase >= 4");
            h.assertTrue(!safeApp.contains("Heads") && !safeApp.contains("PlayDeadManager") && !safeApp.contains("EvolutionProfiler"),
                    "extractSafeAppearanceNbt must strip heavy Wither Storm sub-tags, got=" + safeApp.getAllKeys());

            h.succeed();
        } catch (Throwable t) {
            h.fail("Unexpected exception in Wither Storm stability test: " + t.getMessage());
        } finally {
            for (Entity extra : level.getEntities(player, player.getBoundingBox().inflate(96.0))) {
                if (extra == player) {
                    continue;
                }
                ResourceLocation eid = ForgeRegistries.ENTITY_TYPES.getKey(extra.getType());
                if ((eid != null && "witherstormmod".equals(eid.getNamespace()))
                        || extra.getPersistentData().hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)
                        || extra instanceof net.minecraft.world.entity.projectile.Projectile) {
                    extra.discard();
                }
            }
            if (!storm.isRemoved()) storm.discard();
            if (!dummy.isRemoved()) dummy.discard();
            player.getPersistentData().remove("abovethememe:native_skill_cd");
            player.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void severedCreatureSkillsRealUseTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "SkillFixTester"));
        BlockPos pPos = h.absolutePos(new BlockPos(4, 2, 4));
        player.moveTo(pPos.getX() + 0.5, pPos.getY(), pPos.getZ() + 0.5, 0.0f, 0.0f);
        player.getInventory().clearContent();
        player.getPersistentData().remove("abovethememe:native_skill_cd");

        // Ensure arena is free of stray enemies so castShulkerBullets has no target initially
        for (Entity stray : level.getEntities(player, player.getBoundingBox().inflate(32.0))) {
            if (stray != player && !(stray instanceof net.minecraft.world.entity.player.Player)) {
                stray.discard();
            }
        }

        net.minecraft.world.entity.animal.Pig pig = new net.minecraft.world.entity.animal.Pig(EntityType.PIG, level);
        net.minecraft.world.entity.monster.Zombie zombie = new net.minecraft.world.entity.monster.Zombie(EntityType.ZOMBIE, level);
        try {
            // 1. Failed skill (no target for shulker_bullet) must NOT waste cooldown
            boolean shulkerFail = NativeMobMechanicEngine.castSkillSpec(level, player, "shulker_bullet|minecraft:shulker|潜影追踪弹");
            h.assertTrue(!shulkerFail && !player.getPersistentData().contains("abovethememe:native_skill_cd"),
                    "Failed castShulkerBullets must return false without wasting TAG_SKILL_COOLDOWN");

            // 2. Shift + WitherSkull -> dangerous blue skull; Shift + BlazeFireball -> LargeFireball
            player.setShiftKeyDown(true);
            player.getPersistentData().remove("abovethememe:native_skill_cd");
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, player, "wither_skull|minecraft:wither|凋灵之首"),
                    "Shift + wither_skull cast must succeed");
            boolean foundBlueSkull = level.getEntitiesOfClass(net.minecraft.world.entity.projectile.WitherSkull.class,
                    player.getBoundingBox().inflate(12.0), s -> s.isDangerous()).size() > 0;
            h.assertTrue(foundBlueSkull, "Shift + wither_skull must spawn a dangerous blue WitherSkull");

            player.getPersistentData().remove("abovethememe:native_skill_cd");
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, player, "blaze_fireball|minecraft:blaze|烈焰火球"),
                    "Shift + blaze_fireball cast must succeed");
            boolean foundLargeFireball = level.getEntitiesOfClass(net.minecraft.world.entity.projectile.LargeFireball.class,
                    player.getBoundingBox().inflate(12.0)).size() > 0;
            h.assertTrue(foundLargeFireball, "Shift + blaze_fireball must spawn a LargeFireball");
            player.setShiftKeyDown(false);

            // 3. Ranged proxy on CrossbowAttackMob (Pillager) must shoot real AbstractArrow, NOT fallback to SmallFireball
            for (Entity oldProj : level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class,
                    player.getBoundingBox().inflate(24.0))) {
                oldProj.discard();
            }
            player.getPersistentData().remove("abovethememe:native_skill_cd");
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, player, "ranged|minecraft:pillager|掠夺者弩箭"),
                    "ranged|minecraft:pillager must succeed");
            boolean foundArrow = level.getEntitiesOfClass(net.minecraft.world.entity.projectile.AbstractArrow.class,
                    player.getBoundingBox().inflate(16.0), a -> a.getOwner() == player).size() > 0;
            boolean fallbackFireball = level.getEntitiesOfClass(net.minecraft.world.entity.projectile.SmallFireball.class,
                    player.getBoundingBox().inflate(16.0), f -> f.getOwner() == player).size() > 0;
            h.assertTrue(foundArrow && !fallbackFireball,
                    "Pillager ranged proxy must shoot real AbstractArrow (foundArrow=" + foundArrow
                            + ", fallbackFireball=" + fallbackFireball + ")");

            // 4. Applying active skill paper onto another Mob (Pig) must actually cast combat skills
            pig.moveTo(pPos.getX() + 0.5, pPos.getY(), pPos.getZ() + 0.5);
            zombie.moveTo(pPos.getX() + 6.5, pPos.getY(), pPos.getZ() + 0.5);
            level.addFreshEntity(pig);
            level.addFreshEntity(zombie);
            ItemStack blazePaper = JsonTraitPaperItem.createNativeSkillPaper("blaze_fireball|minecraft:blaze|烈焰火球齐射", "Blaze");
            JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, pig, blazePaper);
            ISeveredCapability pigCap = SeveredCapabilityProvider.get(pig).orElseThrow();
            h.assertTrue(pigCap.getBorrowedActiveSkills().stream().anyMatch(s -> s.startsWith("blaze_fireball|")),
                    "Pig must receive blaze_fireball borrowedActiveSkill");
            h.assertTrue(NativeMobMechanicEngine.castSkillSpecByMob(level, pig, zombie, "blaze_fireball|minecraft:blaze|烈焰火球齐射"),
                    "castSkillSpecByMob on Pig must succeed");
            boolean mobShotFireball = level.getEntitiesOfClass(net.minecraft.world.entity.projectile.SmallFireball.class,
                    pig.getBoundingBox().inflate(16.0), f -> f.getOwner() == pig).size() > 0;
            h.assertTrue(mobShotFireball, "Pig must actually spawn SmallFireball owned by Pig");

            // 5. DynamicModBehaviorSniffer observed species effect applied via executeNativeOnHit
            // Note: vanilla Zombie (UNDEAD) is immune to POISON, so verify with SLOWNESS/WEAKNESS which applies to all mobs
            zombie.setHealth(zombie.getMaxHealth());
            DynamicModBehaviorSniffer.recordSpeciesObservedEffect("minecraft:husk", "minecraft:weakness");
            boolean onHitOk = NativeMobMechanicEngine.executeNativeOnHit(level, player, zombie, "minecraft:husk");
            h.assertTrue(onHitOk && zombie.hasEffect(MobEffects.WEAKNESS),
                    "executeNativeOnHit must apply species-observed weakness effect to victim");

            // 6. Unmapped legacy KIND_MOD_GOAL does not manufacture fake skills, while authentic KIND_NATIVE_SKILL resolves cleanly
            ItemStack legacyGoalPaper = JsonTraitPaperItem.createModGoalPaper(
                    "goal:com.example.FakeLaserGoal", "幻影激光", "TestBoss");
            ISeveredCapability playerCap = SeveredCapabilityProvider.get(player).orElseThrow();
            playerCap.getBorrowedActiveSkills().clear();
            JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, legacyGoalPaper);
            h.assertTrue(playerCap.getBorrowedActiveSkills().stream().noneMatch(s -> s.startsWith("obliterator_laser|")),
                    "Unmapped FakeLaserGoal must not manufacture fake obliterator_laser");

            ItemStack realLaserPaper = JsonTraitPaperItem.createNativeSkillPaper(
                    "obliterator_laser|legendary_monsters:the_obliterator|Laser", "The Obliterator");
            JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, realLaserPaper);
            h.assertTrue(playerCap.getBorrowedActiveSkills().stream().anyMatch(s -> s.startsWith("obliterator_laser|")),
                    "Authentic KIND_NATIVE_SKILL applied to entity must bind obliterator_laser");

            ItemStack wandStick = new ItemStack(Items.STICK);
            h.assertTrue(ConceptItemGrafting.canGraft(wandStick, realLaserPaper)
                            && ConceptItemGrafting.graftTraitOntoItem(wandStick, realLaserPaper),
                    "Authentic KIND_NATIVE_SKILL paper must be graftable onto items");
            h.assertTrue(ConceptItemGrafting.getGraftedActiveSkills(wandStick).stream().anyMatch(s -> s.startsWith("obliterator_laser|")),
                    "Grafted authentic KIND_NATIVE_SKILL paper must populate grafted active skills");

            // 7. Multi-skill grafted item honors [V] activeSkillIndex on right-click
            playerCap.getBorrowedActiveSkills().clear();
            ItemStack multiWand = new ItemStack(Items.STICK);
            ConceptItemGrafting.graftTraitOntoItem(multiWand,
                    JsonTraitPaperItem.createNativeSkillPaper("snow_volley|minecraft:snow_golem|雪球三连发", "SnowGolem"));
            ConceptItemGrafting.graftTraitOntoItem(multiWand,
                    JsonTraitPaperItem.createNativeSkillPaper("evoker_fangs|minecraft:evoker|唤魔尖牙", "Evoker"));
            player.setItemInHand(InteractionHand.MAIN_HAND, multiWand);
            playerCap.setActiveSkillIndex(1); // select evoker_fangs
            player.getPersistentData().remove("abovethememe:native_skill_cd");
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND));
            boolean fangsSpawned = level.getEntitiesOfClass(net.minecraft.world.entity.projectile.EvokerFangs.class,
                    player.getBoundingBox().inflate(20.0)).size() > 0;
            h.assertTrue(fangsSpawned, "Right-clicking multi-skill grafted item must cast selected index (evoker_fangs)");

            h.succeed();
        } finally {
            for (Entity cleanup : level.getEntities(player, player.getBoundingBox().inflate(32.0))) {
                if (cleanup != player && !(cleanup instanceof net.minecraft.world.entity.player.Player)) {
                    cleanup.discard();
                }
            }
            if (!pig.isRemoved()) pig.discard();
            if (!zombie.isRemoved()) zombie.discard();
            player.getPersistentData().remove("abovethememe:native_skill_cd");
            player.setShiftKeyDown(false);
            player.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void universalItemGraftAndBlockItemSeverTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "UniversalGraftTester"));
        BlockPos base = h.absolutePos(new BlockPos(3, 2, 3));
        player.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        player.getInventory().clearContent();

        net.minecraft.world.entity.monster.Zombie victim = new net.minecraft.world.entity.monster.Zombie(EntityType.ZOMBIE, level);
        BlockPos airSandPos = base.offset(3, 4, 0);
        BlockPos airLogPos = base.offset(4, 4, 0);
        BlockPos uiLogPos = base.offset(5, 0, 0);
        try {
            // 1. Severing Sand BlockItem in inventory exposes block_gravity:sand & strips gravity on placement
            ItemStack sandStack = new ItemStack(Items.SAND);
            var sandEntries = ItemMechanicInspector.collectItemEntries(sandStack);
            h.assertTrue(sandEntries.stream().anyMatch(e -> "block_gravity:sand".equals(e.keyId())),
                    "Sand BlockItem must expose block_gravity:sand in inventory dissection");
            ItemStack gravityPaper = ItemMechanicInspector.severItemTrait(
                    sandStack, OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "block_gravity:sand");
            h.assertTrue(!gravityPaper.isEmpty() && "gravity:sand".equals(
                            gravityPaper.getOrCreateTag().getString(JsonTraitPaperItem.TAG_KEY_ID)),
                    "Severing block_gravity:sand from Sand BlockItem must yield gravity:sand paper");
            level.setBlock(airSandPos.below(), Blocks.AIR.defaultBlockState(), 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, sandStack);
            level.setBlock(airSandPos, Blocks.SAND.defaultBlockState(), 3);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent(
                    net.minecraftforge.common.util.BlockSnapshot.create(level.dimension(), level, airSandPos),
                    Blocks.AIR.defaultBlockState(), player));
            h.assertTrue(BlockMechanicManager.hasFlag(level, airSandPos, BlockMechanicManager.BLOCK_GRAVITY),
                    "Placed gravity-severed Sand BlockItem must retain BLOCK_GRAVITY");

            // 2. Severing Crafting Table BlockItem in inventory exposes block_ui & yields KIND_BLOCK_UI paper
            ItemStack benchStack = new ItemStack(Items.CRAFTING_TABLE);
            h.assertTrue(ItemMechanicInspector.collectItemEntries(benchStack).stream().anyMatch(e -> "block_ui".equals(e.keyId())),
                    "Crafting Table BlockItem must expose block_ui in inventory dissection");
            ItemStack uiPaper = ItemMechanicInspector.severItemTrait(
                    benchStack, OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "block_ui");
            h.assertTrue(!uiPaper.isEmpty() && JsonTraitPaperItem.KIND_BLOCK_UI.equals(
                            uiPaper.getOrCreateTag().getString(JsonTraitPaperItem.TAG_PAPER_KIND)),
                    "Severing block_ui from Crafting Table BlockItem must yield KIND_BLOCK_UI paper");

            // 3. Grafting gravity:sand paper onto Oak Log Item -> placing Oak Log in mid-air makes it really fall!
            ItemStack oakLog = new ItemStack(Items.OAK_LOG);
            h.assertTrue(ConceptItemGrafting.canGraft(oakLog, gravityPaper)
                            && ConceptItemGrafting.graftTraitOntoItem(oakLog, gravityPaper),
                    "gravity:sand paper must be craftable/graftable onto Oak Log ItemStack");
            level.setBlock(airLogPos.below(), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(airLogPos.below(2), Blocks.AIR.defaultBlockState(), 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, oakLog);
            level.setBlock(airLogPos, Blocks.OAK_LOG.defaultBlockState(), 3);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent(
                    net.minecraftforge.common.util.BlockSnapshot.create(level.dimension(), level, airLogPos),
                    Blocks.AIR.defaultBlockState(), player));
            boolean oakLogFell = level.getEntitiesOfClass(net.minecraft.world.entity.item.FallingBlockEntity.class,
                    new net.minecraft.world.phys.AABB(airLogPos).inflate(3.0),
                    fb -> fb.getBlockState().is(Blocks.OAK_LOG)).size() > 0;
            h.assertTrue(oakLogFell, "Placing Oak Log grafted with gravity:sand in mid-air must spawn real FallingBlockEntity");

            // 4. Grafting KIND_BLOCK_UI onto Oak Log Item -> placing transfers real UI onto placed block
            ItemStack uiLog = new ItemStack(Items.OAK_LOG);
            h.assertTrue(ConceptItemGrafting.canGraft(uiLog, uiPaper)
                            && ConceptItemGrafting.graftTraitOntoItem(uiLog, uiPaper),
                    "KIND_BLOCK_UI paper must be graftable onto Oak Log ItemStack");
            player.setItemInHand(InteractionHand.MAIN_HAND, uiLog);
            level.setBlock(uiLogPos, Blocks.OAK_LOG.defaultBlockState(), 3);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent(
                    net.minecraftforge.common.util.BlockSnapshot.create(level.dimension(), level, uiLogPos),
                    Blocks.AIR.defaultBlockState(), player));
            h.assertTrue(com.abovethememe.core.conceptknife.BlockUiGraftManager.getServerGraft(level, uiLogPos) != null,
                    "Placing Oak Log grafted with KIND_BLOCK_UI must register real BlockUiGraftManager record");

            // 5. Heavy anvil gravity grafted onto Stick -> slams victim downward on attack
            ItemStack gravStick = new ItemStack(Items.STICK);
            ItemStack anvilPaper = JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_PHYSICS, "gravity:anvil", "重压重力下落（铁砧）", "Anvil");
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(gravStick, anvilPaper),
                    "gravity:anvil paper must graft onto Stick");
            victim.moveTo(base.getX() + 1.5, base.getY() + 1.0, base.getZ() + 0.5);
            victim.setHealth(victim.getMaxHealth());
            level.addFreshEntity(victim);
            player.setItemInHand(InteractionHand.MAIN_HAND, gravStick);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingHurtEvent(
                    victim, level.damageSources().playerAttack(player), 4.0f));
            h.assertTrue(victim.getDeltaMovement().y < -1.0,
                    "Attacking with gravity:anvil grafted stick must slam victim downward, dy=" + victim.getDeltaMovement().y);

            // 6. Zero-G TRAIT_PHYSICS grafted onto Stick -> dropped ItemEntity actually floats with isNoGravity()
            ItemStack zeroGStick = new ItemStack(Items.STICK);
            ItemStack physicsPaper = JsonTraitPaperItem.createTraitPaper(ISeveredCapability.TRAIT_PHYSICS, "Slime", null);
            h.assertTrue(ConceptItemGrafting.canGraft(zeroGStick, physicsPaper)
                            && ConceptItemGrafting.graftTraitOntoItem(zeroGStick, physicsPaper),
                    "TRAIT_PHYSICS paper must graft onto Stick");
            ItemEntity zeroGDrop = new ItemEntity(level, base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5, zeroGStick);
            level.addFreshEntity(zeroGDrop);
            h.assertTrue(zeroGDrop.isNoGravity(), "Dropped ItemEntity grafted with TRAIT_PHYSICS must have isNoGravity == true");
            zeroGDrop.discard();

            // 7. TRAIT_MODEL_TEXTURE grafted onto armor equips real disguise on wearer
            ItemStack pigHelm = new ItemStack(Items.IRON_HELMET);
            ItemStack pigSkinPaper = JsonTraitPaperItem.createTraitPaper(ISeveredCapability.TRAIT_MODEL_TEXTURE, "Pig", null);
            pigSkinPaper.getOrCreateTag().putString(JsonTraitPaperItem.TAG_ENTITY_TYPE, "minecraft:pig");
            h.assertTrue(ConceptItemGrafting.canGraft(pigHelm, pigSkinPaper)
                            && ConceptItemGrafting.graftTraitOntoItem(pigHelm, pigSkinPaper),
                    "TRAIT_MODEL_TEXTURE must graft onto Iron Helmet");
            player.setItemSlot(EquipmentSlot.HEAD, pigHelm);
            var disguiseTag = ConceptItemGrafting.getGraftedDisguiseInfo(player);
            h.assertTrue(disguiseTag != null && "minecraft:pig".equals(disguiseTag.getString(JsonTraitPaperItem.TAG_ENTITY_TYPE)),
                    "Wearing Helmet grafted with Pig skin must resolve disguise minecraft:pig");

            // 8. TRAIT_LOOT_TABLE grafted onto Sword spawns real bonus loot drops on kill
            ItemStack lootSword = new ItemStack(Items.WOODEN_SWORD);
            ItemStack lootPaper = JsonTraitPaperItem.createTraitPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, "Iron Golem",
                    ResourceLocation.tryBuild("minecraft", "entities/iron_golem"));
            h.assertTrue(ConceptItemGrafting.canGraft(lootSword, lootPaper)
                            && ConceptItemGrafting.graftTraitOntoItem(lootSword, lootPaper),
                    "TRAIT_LOOT_TABLE must graft onto Wooden Sword");
            player.setItemInHand(InteractionHand.MAIN_HAND, lootSword);
            java.util.List<ItemEntity> drops = new java.util.ArrayList<>();
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingDropsEvent(
                    victim, level.damageSources().playerAttack(player), drops, 0, true));
            h.assertTrue(!drops.isEmpty(), "Killing with TRAIT_LOOT_TABLE grafted sword must generate bonus LootTable drops");

            // 9. Weather, Transparency, Scale & TimeStop concept rules all graft cleanly and execute real effects
            ItemStack ruleStick = new ItemStack(Items.STICK);
            ItemStack thunderPaper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "weather:thunder", "雷暴", "Cloud");
            ItemStack transPaper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_transparent", "透明", "Glass");
            ItemStack tsPaper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "world:time_stop", "时停", "Clock");
            ItemStack scalePaper = JsonTraitPaperItem.createScaleConceptPaper(2.25f, "Giant");
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(ruleStick, thunderPaper)
                            && ConceptItemGrafting.graftTraitOntoItem(ruleStick, transPaper)
                            && ConceptItemGrafting.graftTraitOntoItem(ruleStick, tsPaper)
                            && ConceptItemGrafting.graftTraitOntoItem(ruleStick, scalePaper),
                    "Weather, Transparency, TimeStop, and Scale concept rules must all graft cleanly onto Stick");
            player.setItemInHand(InteractionHand.MAIN_HAND, ruleStick);
            h.assertTrue("thunder".equals(ConceptItemGrafting.getGraftedWeatherMode(player)),
                    "Holding weather:thunder grafted Stick must return thunder weather mode");
            h.assertTrue(NativeMobMechanicEngine.hasBioPassiveOrGrafted(player, EntityConceptRulesHandler.BIO_TRANSPARENT_BODY),
                    "Holding block_transparent grafted Stick must activate transparent body passive");
            int tsBefore = WorldConceptSavedData.get(level.getServer()).getTimeStopZones().size();
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND));
            int tsAfter = WorldConceptSavedData.get(level.getServer()).getTimeStopZones().size();
            h.assertTrue(tsAfter > tsBefore, "Right-clicking world:time_stop grafted Stick must create a real TimeStopZone");

            // 10. Slime landing bounce (both BIO_SLIME_BOUNCE and block bounce_slime on normal blocks, creative/short drop, sneak suppress, and block graft)
            ItemStack slimeBoots = new ItemStack(Items.LEATHER_BOOTS);
            ItemStack bioSlimePaper = JsonTraitPaperItem.createBioPassivePaper(NativeMobMechanicEngine.BIO_SLIME_BOUNCE, "Slime");
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(slimeBoots, bioSlimePaper),
                    "bio:slime_bounce paper must graft onto Leather Boots");
            player.setItemSlot(EquipmentSlot.FEET, slimeBoots);
            player.setShiftKeyDown(false);
            player.setDeltaMovement(0.0, -0.60, 0.0);
            Blocks.STONE.updateEntityAfterFallOn(level, player);
            h.assertTrue(player.getDeltaMovement().y > 0.40,
                    "Entity wearing/holding slime bounce must bounce on normal Stone updateEntityAfterFallOn, vy=" + player.getDeltaMovement().y);

            // Sneaking suppresses bounce while still cancelling fall damage
            player.setShiftKeyDown(true);
            player.setDeltaMovement(0.0, -0.60, 0.0);
            Blocks.STONE.updateEntityAfterFallOn(level, player);
            h.assertTrue(Math.abs(player.getDeltaMovement().y) < 1e-4,
                    "Sneaking must suppress bounce in updateEntityAfterFallOn, vy=" + player.getDeltaMovement().y);
            player.setShiftKeyDown(false);

            // LivingFallEvent (both short 2f fall & tall 10f fall) must cancel fall dmg and preserve bounce velocity
            player.setDeltaMovement(0.0, -0.60, 0.0);
            var fallEv = new net.minecraftforge.event.entity.living.LivingFallEvent(player, 10.0f, 1.0f);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(fallEv);
            h.assertTrue(fallEv.isCanceled() && player.getDeltaMovement().y > 0.40,
                    "LivingFallEvent with BIO_SLIME_BOUNCE must cancel damage and bounce, canceled="
                            + fallEv.isCanceled() + " vy=" + player.getDeltaMovement().y);
            Blocks.STONE.updateEntityAfterFallOn(level, player);
            h.assertTrue(player.getDeltaMovement().y > 0.40,
                    "Block.updateEntityAfterFallOn after LivingFallEvent must NOT wipe bounce velocity to 0, vy=" + player.getDeltaMovement().y);

            // Pasting bio:slime_bounce onto Oak Log -> placed Oak Log has GRAFT_BOUNCE and bounces ordinary mobs
            player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            ItemStack slimeLog = new ItemStack(Items.OAK_LOG);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(slimeLog, bioSlimePaper),
                    "bio:slime_bounce must graft onto Oak Log");
            player.setItemInHand(InteractionHand.MAIN_HAND, slimeLog);
            level.setBlock(uiLogPos, Blocks.OAK_LOG.defaultBlockState(), 3);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent(
                    net.minecraftforge.common.util.BlockSnapshot.create(level.dimension(), level, uiLogPos),
                    Blocks.AIR.defaultBlockState(), player));
            h.assertTrue(BlockMechanicManager.hasGraftFlag(level, uiLogPos, BlockMechanicManager.GRAFT_BOUNCE),
                    "Placed Oak Log grafted with bio:slime_bounce must acquire GRAFT_BOUNCE");
            victim.moveTo(uiLogPos.getX() + 0.5, uiLogPos.getY() + 1.0, uiLogPos.getZ() + 0.5);
            victim.setDeltaMovement(0.0, -0.60, 0.0);
            Blocks.OAK_LOG.updateEntityAfterFallOn(level, victim);
            h.assertTrue(victim.getDeltaMovement().y > 0.40,
                    "Ordinary mob landing on GRAFT_BOUNCE Oak Log must bounce in updateEntityAfterFallOn, vy=" + victim.getDeltaMovement().y);

            h.succeed();
        } finally {
            for (Entity cleanup : level.getEntities(player, player.getBoundingBox().inflate(24.0))) {
                if (cleanup != player && !(cleanup instanceof net.minecraft.world.entity.player.Player)) {
                    cleanup.discard();
                }
            }
            if (!victim.isRemoved()) victim.discard();
            BlockMechanicManager.clearBlockMask(level, airSandPos);
            BlockMechanicManager.clearBlockMask(level, airLogPos);
            BlockMechanicManager.clearBlockMask(level, uiLogPos);
            com.abovethememe.core.conceptknife.BlockUiGraftManager.clearGraft(level, uiLogPos);
            level.setBlock(airSandPos, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(airLogPos, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(uiLogPos, Blocks.AIR.defaultBlockState(), 3);
            WorldConceptSavedData.get(level.getServer()).getTimeStopZones().clear();
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            player.setShiftKeyDown(false);
            player.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", batch = "crash_audit_isolated", timeoutTicks = 120)
    public static void crashAuditRegressionTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        net.minecraft.server.MinecraftServer server = level.getServer();
        AuthorManuscriptWorldData.get(server).resetAllForTests();
        ServerPlayer player = tester(h);
        player.getInventory().clearContent();
        com.abovethememe.core.authorbrush.StoryDirectorScheduler.clearAllStories();
        Zombie zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 4, 2, 4);
        try {
            // 1. SpaceTimeSeverHandler SkyTear + SilenceZone expiry must remove cleanly without UnsupportedOperationException
            com.abovethememe.core.conceptknife.SpaceTimeSeverHandler.addSkyTear(level, player.position(), false);
            com.abovethememe.core.conceptknife.SpaceTimeSeverHandler.addSilenceZone(level, player.position());
            h.assertTrue(com.abovethememe.core.conceptknife.SpaceTimeSeverHandler.getActiveSkyTearCount() >= 1
                            && com.abovethememe.core.conceptknife.SpaceTimeSeverHandler.getActiveSilenceZoneCount() >= 1,
                    "SkyTear and SilenceZone must register");
            for (int t = 0; t < 410; t++) {
                com.abovethememe.core.conceptknife.SpaceTimeSeverHandler.tickZones(server);
            }
            h.assertTrue(com.abovethememe.core.conceptknife.SpaceTimeSeverHandler.getActiveSkyTearCount() == 0
                            && com.abovethememe.core.conceptknife.SpaceTimeSeverHandler.getActiveSilenceZoneCount() == 0,
                    "SkyTear and SilenceZone expiry must cleanly remove all entries without COWIterator exception");

            // 2. Natural-language economy story ("合成" / "挖...掉...") must NOT crash on namespaced colons
            com.abovethememe.core.authorbrush.StoryDirectorScheduler.enqueueStory(
                    player, "以后两个泥土可以合成钻石，以后挖石头必掉钻石");
            com.abovethememe.core.authorbrush.StoryDirectorScheduler.tickStoriesForTest(server, 60);
            var customRecipes = com.abovethememe.core.authorbrush.AuthorEconomyManager.getActiveRecipes(level);
            h.assertTrue(!customRecipes.isEmpty(), "NL recipe story must succeed cleanly and register recipe");
            var dropRules = com.abovethememe.world.AuthorManuscriptWorldData.get(server).getDropOverrides();
            h.assertTrue(!dropRules.isEmpty(), "NL block drop story must succeed cleanly and register drop rule");

            // 3. AuthorNbtAndAnomalyManager NaN / Infinity / ListTag overwrite rejection + player absorption clamping
            h.assertTrue(!AuthorNbtAndAnomalyManager.editEntityNbtField(level, zombie, "Health", "NaN", player),
                    "NaN Health NBT edit must be rejected");
            h.assertTrue(!AuthorNbtAndAnomalyManager.editEntityNbtField(level, zombie, "Health", "Infinity", player),
                    "Infinity Health NBT edit must be rejected");
            h.assertTrue(!AuthorNbtAndAnomalyManager.editEntityNbtField(level, zombie, "Pos", "bad_string", player),
                    "Overwriting ListTag (Pos) with string must be rejected");
            h.assertTrue(AuthorNbtAndAnomalyManager.editEntityNbtField(level, player, "AbsorptionAmount", "99999999", player),
                    "Player AbsorptionAmount edit should succeed while clamping safely");
            h.assertTrue(player.getAbsorptionAmount() >= 0.0f && player.getAbsorptionAmount() <= 100.0f,
                    "Player AbsorptionAmount must clamp <= 100 to prevent client HUD freeze, got=" + player.getAbsorptionAmount());

            // 4. Giant/overflow teleport coordinates in story must NOT crash or send player to Infinity
            BlockPos safeOrigin = h.absolutePos(new BlockPos(2, 2, 2));
            player.moveTo(safeOrigin.getX() + 0.5, safeOrigin.getY(), safeOrigin.getZ() + 0.5);
            String hugeCoord = "9".repeat(330);
            com.abovethememe.core.authorbrush.StoryDirectorScheduler.enqueueStory(
                    player, "传送到 " + hugeCoord + " 64 0");
            com.abovethememe.core.authorbrush.StoryDirectorScheduler.tickStoriesForTest(server, 20);
            h.assertTrue(Double.isFinite(player.getX()) && Math.abs(player.getX()) <= 30_000_000.0,
                    "Teleport with overflow coords must keep player at finite bounded X");

            h.succeed();
        } finally {
            com.abovethememe.core.authorbrush.StoryDirectorScheduler.clearAllStories();
            AuthorManuscriptWorldData.get(server).resetAllForTests();
            if (!zombie.isRemoved()) zombie.discard();
            player.setAbsorptionAmount(0.0f);
            player.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", timeoutTicks = 240)
    public static void universalAllTraitsOnPlayersTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer caster = tester(h);
        ServerPlayer targetPeer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "UniversalTargetQA"));
        BlockPos pos = h.absolutePos(new BlockPos(5, 2, 5));
        targetPeer.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        targetPeer.setGameMode(GameType.SURVIVAL);
        targetPeer.setHealth(targetPeer.getMaxHealth());
        targetPeer.getInventory().clearContent();
        targetPeer.getPersistentData().remove(com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS);
        targetPeer.getPersistentData().remove(com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI);
        targetPeer.getPersistentData().remove(com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.TAG_GRAFTED_LOOT_TABLE);
        targetPeer.getPersistentData().remove(com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.TAG_PLAYER_PORTAL_ANCHOR);

        Zombie victim = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 6, 2, 5);
        victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60.0);
        victim.setHealth(60.0f);
        try {
            // 1. item_power:arcanevortex:van_sh -> grants skill & real kill on cast
            ItemStack vanShPaper = JsonTraitPaperItem.createItemSpecialPaper(
                    "item_power:arcanevortex:van_sh", "VanSh权能", "Tester");
            vanShPaper.getOrCreateTag().putString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID, "arcanevortex:van_sh");
            h.assertTrue(vanShPaper.interactLivingEntity(caster, targetPeer, InteractionHand.MAIN_HAND)
                    == net.minecraft.world.InteractionResult.SUCCESS, "item_power paper must paste onto target player");
            targetPeer.getPersistentData().remove(com.abovethememe.core.conceptknife.NativeMobMechanicEngine.TAG_SKILL_COOLDOWN);
            h.assertTrue(com.abovethememe.core.conceptknife.NativeMobMechanicEngine.castSkillSpec(
                            level, targetPeer, "item_power_cast|arcanevortex:van_sh|VanSh权能"),
                    "item_power_cast skill must execute");
            h.assertTrue(!victim.isAlive() || victim.getHealth() < 60.0f,
                    "item_power_cast on target player must deal real VanSh damage/kill");

            // 2. KIND_ITEM_UNBREAKABLE -> repairs damaged weapon in hand
            ItemStack unbreakPaper = JsonTraitPaperItem.createItemUnbreakablePaper("Netherite");
            h.assertTrue(unbreakPaper.interactLivingEntity(caster, targetPeer, InteractionHand.MAIN_HAND)
                    == net.minecraft.world.InteractionResult.SUCCESS, "unbreakable paper must paste onto player");
            ItemStack damagedSword = new ItemStack(Items.DIAMOND_SWORD);
            damagedSword.setDamageValue(20);
            targetPeer.setItemInHand(InteractionHand.MAIN_HAND, damagedSword);
            targetPeer.tickCount = 10 - (targetPeer.getId() % 10);
            MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(targetPeer));
            h.assertTrue(damagedSword.getDamageValue() < 20, "BIO_ITEM_UNBREAKABLE must repair held damaged gear");

            // 3. item_prop:fire_resistant -> extinguishes fire
            ItemStack fireResPaper = JsonTraitPaperItem.createItemSpecialPaper("item_prop:fire_resistant", "防火", "Blaze");
            h.assertTrue(fireResPaper.interactLivingEntity(caster, targetPeer, InteractionHand.MAIN_HAND)
                    == net.minecraft.world.InteractionResult.SUCCESS, "fire_resistant paper must paste onto player");
            targetPeer.setSecondsOnFire(5);
            MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(targetPeer));
            h.assertTrue(targetPeer.getRemainingFireTicks() <= 0, "BIO_ITEM_FIRE_RESISTANT must clear fire on player");

            // 4. item_prop:burn_time:1600 -> auto-smelts Raw Iron in offhand
            ItemStack fuelPaper = JsonTraitPaperItem.createItemSpecialPaper("item_prop:burn_time:1600", "燃料", "Coal");
            h.assertTrue(fuelPaper.interactLivingEntity(caster, targetPeer, InteractionHand.MAIN_HAND)
                    == net.minecraft.world.InteractionResult.SUCCESS, "fuel paper must paste onto player");
            targetPeer.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.RAW_IRON, 1));
            targetPeer.tickCount = 30 - (targetPeer.getId() % 30);
            MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(targetPeer));
            h.assertTrue(targetPeer.getOffhandItem().isEmpty() && targetPeer.getInventory().countItem(Items.IRON_INGOT) >= 1,
                    "BIO_ITEM_FUEL must auto-smelt offhand Raw Iron into Iron Ingot");

            // 5. food_always_eat -> eats at full hunger & grants Absorption
            ItemStack alwaysEatPaper = JsonTraitPaperItem.createItemSpecialPaper("food_always_eat", "随时可食", "Apple");
            h.assertTrue(alwaysEatPaper.interactLivingEntity(caster, targetPeer, InteractionHand.MAIN_HAND)
                    == net.minecraft.world.InteractionResult.SUCCESS, "food_always_eat paper must paste onto player");
            targetPeer.getFoodData().setFoodLevel(20);
            targetPeer.setAbsorptionAmount(0.0f);
            targetPeer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.APPLE, 2));
            MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem(targetPeer, InteractionHand.MAIN_HAND));
            h.assertTrue(targetPeer.isUsingItem(), "BIO_ALWAYS_EAT must start using non-always-eat food at full hunger");
            ItemStack eatingBefore = targetPeer.getUseItem().copy();
            ItemStack eatenResult = targetPeer.getUseItem().finishUsingItem(level, targetPeer);
            eatenResult = net.minecraftforge.event.ForgeEventFactory.onItemUseFinish(
                    targetPeer, eatingBefore, 0, eatenResult);
            targetPeer.setItemInHand(InteractionHand.MAIN_HAND, eatenResult);
            targetPeer.stopUsingItem();
            h.assertTrue(targetPeer.getMainHandItem().getCount() == 1 && targetPeer.getAbsorptionAmount() >= 2.0f,
                    "BIO_ALWAYS_EAT must allow eating at full hunger and grant Absorption");

            // 6. pearl:teleport -> launches real ThrownEnderpearl
            ItemStack pearlPaper = JsonTraitPaperItem.createItemSpecialPaper("pearl:teleport", "末影瞬移", "Pearl");
            h.assertTrue(pearlPaper.interactLivingEntity(caster, targetPeer, InteractionHand.MAIN_HAND)
                    == net.minecraft.world.InteractionResult.SUCCESS, "pearl:teleport paper must paste onto player");
            targetPeer.getPersistentData().remove(com.abovethememe.core.conceptknife.NativeMobMechanicEngine.TAG_SKILL_COOLDOWN);
            h.assertTrue(com.abovethememe.core.conceptknife.NativeMobMechanicEngine.castSkillSpec(
                    level, targetPeer, "pearl_teleport|minecraft:ender_pearl|末影瞬移"), "pearl_teleport must execute");
            h.assertTrue(!level.getEntitiesOfClass(net.minecraft.world.entity.projectile.ThrownEnderpearl.class,
                    targetPeer.getBoundingBox().inflate(12.0)).isEmpty(), "pearl_teleport must spawn ThrownEnderpearl");

            // 7. KIND_BLOCK_UI -> pastes onto player & opens menu
            ItemStack uiPaper = JsonTraitPaperItem.createBlockUiPaper(
                    "minecraft:crafting_table", "工作台", new net.minecraft.nbt.CompoundTag(),
                    false, new net.minecraft.nbt.CompoundTag(), "", 0L);
            h.assertTrue(uiPaper.interactLivingEntity(caster, targetPeer, InteractionHand.MAIN_HAND)
                    == net.minecraft.world.InteractionResult.SUCCESS, "KIND_BLOCK_UI must paste onto target player");
            targetPeer.getPersistentData().remove(com.abovethememe.core.conceptknife.NativeMobMechanicEngine.TAG_SKILL_COOLDOWN);
            h.assertTrue(com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.openEntityGraftedUi(
                    level, caster, targetPeer), "Opening grafted UI from target player must succeed");
            caster.closeContainer();

            // 8. gravity:anvil -> LivingFallEvent triggers real AoE slam
            ItemStack gravPaper = JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_PHYSICS, "gravity:anvil", "铁砧重力", "Anvil");
            h.assertTrue(gravPaper.interactLivingEntity(caster, targetPeer, InteractionHand.MAIN_HAND)
                    == net.minecraft.world.InteractionResult.SUCCESS, "gravity:anvil paper must paste onto target player");
            Zombie slamVictim = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 5, 2, 5);
            slamVictim.moveTo(targetPeer.getX() + 1.0, targetPeer.getY(), targetPeer.getZ());
            MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingFallEvent(
                    targetPeer, 5.0f, 1.0f));
            h.assertTrue(slamVictim.getHealth() < slamVictim.getMaxHealth(),
                    "BIO_GRAVITY_SLAM fall slam must damage nearby enemy");
            slamVictim.discard();

            // 9. portal_pair + world:time_stop -> portable portal & portable time-stop dome
            ItemStack portalPaper = JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_BLOCK_SPECIAL, "portal_pair", "空间门", "Portal");
            h.assertTrue(portalPaper.interactLivingEntity(caster, targetPeer, InteractionHand.MAIN_HAND)
                    == net.minecraft.world.InteractionResult.SUCCESS, "portal_pair must paste onto target player");
            targetPeer.setShiftKeyDown(true);
            targetPeer.getPersistentData().remove(com.abovethememe.core.conceptknife.NativeMobMechanicEngine.TAG_SKILL_COOLDOWN);
            h.assertTrue(com.abovethememe.core.conceptknife.NativeMobMechanicEngine.castSkillSpec(
                    level, targetPeer, "portal_pair_player|minecraft:obsidian|随身空间门"), "portal_pair anchor set must succeed");
            targetPeer.setShiftKeyDown(false);
            h.assertTrue(targetPeer.getPersistentData().contains(
                    com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.TAG_PLAYER_PORTAL_ANCHOR),
                    "portal_pair must store TAG_PLAYER_PORTAL_ANCHOR on player");

            ItemStack tsPaper = JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_BLOCK_SPECIAL, "world:time_stop", "时停", "Clock");
            h.assertTrue(tsPaper.interactLivingEntity(caster, targetPeer, InteractionHand.MAIN_HAND)
                    == net.minecraft.world.InteractionResult.SUCCESS, "world:time_stop must paste onto target player");
            int tsBefore = WorldConceptSavedData.get(level.getServer()).getTimeStopZones().size();
            targetPeer.getPersistentData().remove(com.abovethememe.core.conceptknife.NativeMobMechanicEngine.TAG_SKILL_COOLDOWN);
            h.assertTrue(com.abovethememe.core.conceptknife.NativeMobMechanicEngine.castSkillSpec(
                    level, targetPeer, "time_stop_dome|minecraft:clock|时停"), "time_stop_dome must succeed");
            h.assertTrue(WorldConceptSavedData.get(level.getServer()).getTimeStopZones().size() > tsBefore,
                    "time_stop_dome on player must create real TimeStopZone");

            // 10. world rule + contagion rule + loot_table on player
            ItemStack virusPaper = JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_IMMUNITIES, "rule:world_virus", "全局病毒抑制", "World");
            h.assertTrue(virusPaper.interactLivingEntity(caster, targetPeer, InteractionHand.MAIN_HAND)
                    == net.minecraft.world.InteractionResult.SUCCESS, "rule:world_virus must paste onto target player");
            targetPeer.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1));
            targetPeer.tickCount = 10 - (targetPeer.getId() % 10);
            MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(targetPeer));
            h.assertTrue(!targetPeer.hasEffect(MobEffects.WITHER), "BIO_RULE_CONTAGION_IMMUNE must purge harmful effects");

            ItemStack lootPaper = JsonTraitPaperItem.createTraitPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, "Iron Golem",
                    ResourceLocation.fromNamespaceAndPath("minecraft", "entities/iron_golem"));
            h.assertTrue(lootPaper.interactLivingEntity(caster, targetPeer, InteractionHand.MAIN_HAND)
                    == net.minecraft.world.InteractionResult.SUCCESS, "TRAIT_LOOT_TABLE must paste onto target player");
            h.assertTrue("minecraft:entities/iron_golem".equals(targetPeer.getPersistentData()
                    .getString(com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.TAG_GRAFTED_LOOT_TABLE)),
                    "TRAIT_LOOT_TABLE must store loot table on target player");

            AboveTheMemeMod.LOGGER.info("UNIVERSAL_ALL_TRAITS_ON_PLAYERS_PASS");
            h.succeed();
        } finally {
            if (!victim.isRemoved()) victim.discard();
            targetPeer.setShiftKeyDown(false);
            targetPeer.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", batch = "concept_knife_overhaul_isolated", timeoutTicks = 260)
    public static void conceptKnifeOverhaulAndRealModVfxTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        ServerPlayer creativeTheseusVictim = FakePlayerFactory.get(
                level, new GameProfile(UUID.randomUUID(), "ConceptExecVictimQA"));
        clearTestSpawnInvulnerable(creativeTheseusVictim);
        BlockPos origin = h.absolutePos(new BlockPos(4, 2, 4));
        player.getInventory().clearContent();
        player.setGameMode(GameType.SURVIVAL);
        player.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, -90.0f, 0.0f);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));

        Zombie lawVictim = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 8, 2, 4);
        Zombie highHpVictim = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 10, 2, 4);
        Zombie aoeFreezeA = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 11, 2, 5);
        Zombie aoeFreezeB = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 12, 2, 3);
        Zombie warpPathMob = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 14, 2, 4);
        List<Entity> vfxBefore = new ArrayList<>(level.getEntitiesOfClass(Entity.class,
                new AABB(origin).inflate(40.0), e -> e != player));
        try {
            // 1. Real Mod Boss VFX Skill Engine spawns real entities (Cataclysm / Legendary Monsters / Ice & Fire)
            String[] modBossIds = new String[]{
                    "cataclysm:ignis",
                    "cataclysm:the_harbinger",
                    "cataclysm:the_leviathan",
                    "cataclysm:ender_guardian",
                    "legendary_monsters:the_obliterator",
                    "iceandfire:fire_dragon",
                    "iceandfire:ice_dragon",
                    "iceandfire:lightning_dragon",
                    "iceandfire:hydra"
            };
            for (String bossId : modBossIds) {
                ResourceLocation rl = ResourceLocation.tryParse(bossId);
                if (rl != null && ForgeRegistries.ENTITY_TYPES.containsKey(rl)) {
                    Entity dummy = ForgeRegistries.ENTITY_TYPES.getValue(rl).create(level);
                    if (dummy instanceof LivingEntity le) {
                        String spec = NativeMobMechanicEngine.detectNativeActiveSkill(le);
                        boolean validBossSpec = spec.startsWith("mod_vfx|")
                                || (bossId.startsWith("iceandfire:") && bossId.endsWith("_dragon") && spec.startsWith("dragon_breath|"));
                        h.assertTrue(validBossSpec,
                                "detectNativeActiveSkill must map boss to real authentic skill for " + bossId + ", got=" + spec);
                        le.discard();
                    }
                    player.getPersistentData().remove(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN);
                    h.assertTrue(com.abovethememe.core.conceptknife.RealModVfxSkillEngine.castSignatureModBossVfx(
                                    level, player, lawVictim, bossId,
                                    player.getEyePosition(), new net.minecraft.world.phys.Vec3(1.0, 0.0, 0.0)),
                            "RealModVfxSkillEngine must spawn authentic attack entity for " + bossId);
                }
            }
            List<Entity> modSpawnedVfx = level.getEntitiesOfClass(Entity.class,
                    new AABB(origin).inflate(48.0),
                    e -> !vfxBefore.contains(e) && e != player && !(e instanceof net.minecraft.world.entity.player.Player));
            boolean hasRealCompatVfxEntity = modSpawnedVfx.stream().anyMatch(e -> {
                ResourceLocation k = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
                return k != null && ("cataclysm".equals(k.getNamespace())
                        || "legendary_monsters".equals(k.getNamespace())
                        || "iceandfire".equals(k.getNamespace()));
            });
            h.assertTrue(hasRealCompatVfxEntity,
                    "Level must contain live spawned Cataclysm/Legendary/Ice&Fire VFX attack entities!");
            modSpawnedVfx.forEach(Entity::discard);

            // 2. Shift + Left Click Meta Execution kills high-HP mob AND Creative/Theseus-armored player in 1 strike
            highHpVictim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500.0);
            highHpVictim.setHealth(500.0f);
            player.setShiftKeyDown(true);
            ConceptKnifeDispatcher.handleEntityLeftClick(player, highHpVictim);
            h.assertTrue(!highHpVictim.isAlive() || highHpVictim.isDeadOrDying() || highHpVictim.getHealth() <= 0.0f,
                    "Shift+LeftClick Concept Execution must kill 500HP mob in one strike");

            creativeTheseusVictim.setGameMode(GameType.CREATIVE);
            creativeTheseusVictim.moveTo(origin.getX() + 6.5, origin.getY(), origin.getZ() + 0.5);
            creativeTheseusVictim.setHealth(creativeTheseusVictim.getMaxHealth());
            var helm = ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath("arcanevortex", "van_sh_helmet"));
            var chest = ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath("arcanevortex", "van_sh_chestplate"));
            var legs = ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath("arcanevortex", "van_sh_leggings"));
            var boots = ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath("arcanevortex", "van_sh_boots"));
            if (helm != null && chest != null && legs != null && boots != null) {
                creativeTheseusVictim.setItemSlot(EquipmentSlot.HEAD, new ItemStack(helm));
                creativeTheseusVictim.setItemSlot(EquipmentSlot.CHEST, new ItemStack(chest));
                creativeTheseusVictim.setItemSlot(EquipmentSlot.LEGS, new ItemStack(legs));
                creativeTheseusVictim.setItemSlot(EquipmentSlot.FEET, new ItemStack(boots));
            }
            ConceptKnifeDispatcher.handleEntityLeftClick(player, creativeTheseusVictim);
            h.assertTrue(creativeTheseusVictim.isDeadOrDying() || creativeTheseusVictim.getHealth() <= 0.0f,
                    "Shift+LeftClick Concept Execution must kill Creative+Theseus player in one strike");
            creativeTheseusVictim.setHealth(creativeTheseusVictim.getMaxHealth());
            creativeTheseusVictim.setGameMode(GameType.SURVIVAL);
            creativeTheseusVictim.getInventory().clearContent();
            player.setShiftKeyDown(false);

            // 3. Z Time-Severance AoE Freeze + C Space-Fold Iaido Dash
            aoeFreezeA.setHealth(aoeFreezeA.getMaxHealth());
            aoeFreezeB.setHealth(aoeFreezeB.getMaxHealth());
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, aoeFreezeA.getEyePosition());
            player.getPersistentData().remove("abovethememe:cd_freeze");
            ConceptKnifeDispatcher.triggerTimeFreeze(player);
            int frozenA = SeveredCapabilityProvider.get(aoeFreezeA).map(ISeveredCapability::getTimeFreezeTicks).orElse(0);
            int frozenB = SeveredCapabilityProvider.get(aoeFreezeB).map(ISeveredCapability::getTimeFreezeTicks).orElse(0);
            h.assertTrue(frozenA > 0 && frozenB > 0,
                    "Z Time-Severance Wave must freeze both aimed and nearby mobs in 10m AoE");

            SeveredCapabilityProvider.get(warpPathMob).ifPresent(c -> {
                c.setTimeFreezeTicks(0);
                c.setNoGravityOverrideTicks(0);
            });
            warpPathMob.invulnerableTime = 0;
            warpPathMob.setHealth(warpPathMob.getMaxHealth());
            float warpBeforeHp = warpPathMob.getHealth();
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                    warpPathMob.position().add(2.0, 1.0, 0.0));
            player.getPersistentData().remove("abovethememe:cd_warp");
            ConceptKnifeDispatcher.triggerSpaceWarp(player);
            h.assertTrue(warpPathMob.getHealth() < warpBeforeHp,
                    "C Space-Fold Iaido Dash must cleave enemies along the warp path");

            // 4. Deep Combat-Law Concept Severing (Attack / Defense / Invuln) & Paper Grafting
            SeveredCapabilityProvider.get(aoeFreezeA).ifPresent(c -> {
                c.setTimeFreezeTicks(0);
                c.setDelayedBurstDamage(0.0f);
            });
            SeveredCapabilityProvider.get(aoeFreezeB).ifPresent(c -> {
                c.setTimeFreezeTicks(0);
                c.setDelayedBurstDamage(0.0f);
            });
            SeveredCapabilityProvider.get(lawVictim).ifPresent(c -> {
                c.setTimeFreezeTicks(0);
                c.setDelayedBurstDamage(0.0f);
                c.setNoGravityOverrideTicks(0);
            });
            lawVictim.invulnerableTime = 0;
            lawVictim.setHealth(lawVictim.getMaxHealth());
            player.moveTo(lawVictim.getX() - 2.0, lawVictim.getY(), lawVictim.getZ(), -90.0f, 0.0f);
            ConceptKnifeDispatcher.openTraitDissectionScreen(player, lawVictim);

            // Sever Attack -> 0 damage dealt by lawVictim
            ConceptKnifeDispatcher.handleTraitSeverRequest(player, new com.abovethememe.network.SeverTraitRequestPacket(
                    lawVictim.getId(), com.abovethememe.network.SeverTraitRequestPacket.ACTION_BIO_PASSIVE, 0, "combat_law:attack", 0.0f));
            var lawCap = SeveredCapabilityProvider.get(lawVictim).orElseThrow();
            h.assertTrue(lawCap.hasSeveredKey(EntityConceptRulesHandler.KEY_SEVERED_ATTACK),
                    "Severing combat_law:attack must mark KEY_SEVERED_ATTACK");
            float preAtkHp = aoeFreezeA.getHealth();
            aoeFreezeA.invulnerableTime = 0;
            boolean dmgResult = aoeFreezeA.hurt(level.damageSources().mobAttack(lawVictim), 8.0f);
            h.assertFalse(dmgResult && aoeFreezeA.getHealth() < preAtkHp - 0.01f,
                    "Entity with KEY_SEVERED_ATTACK must deal 0 damage");

            // Sever Defense -> 2.5x damage taken
            ConceptKnifeDispatcher.handleTraitSeverRequest(player, new com.abovethememe.network.SeverTraitRequestPacket(
                    lawVictim.getId(), com.abovethememe.network.SeverTraitRequestPacket.ACTION_BIO_PASSIVE, 0, "combat_law:defense", 0.0f));
            h.assertTrue(lawCap.hasSeveredKey(EntityConceptRulesHandler.KEY_SEVERED_DEFENSE),
                    "Severing combat_law:defense must mark KEY_SEVERED_DEFENSE");
            lawVictim.invulnerableTime = 0;
            float beforeDefHp = lawVictim.getHealth();
            lawVictim.hurt(level.damageSources().generic(), 4.0f);
            h.assertTrue(beforeDefHp - lawVictim.getHealth() >= 9.9f,
                    "Entity with KEY_SEVERED_DEFENSE must suffer 2.5x amplified damage, took="
                            + (beforeDefHp - lawVictim.getHealth()));

            // Sever Invulnerability -> i-frames forced to 0 on tick & hurt
            lawVictim.setHealth(20.0f);
            ConceptKnifeDispatcher.handleTraitSeverRequest(player, new com.abovethememe.network.SeverTraitRequestPacket(
                    lawVictim.getId(), com.abovethememe.network.SeverTraitRequestPacket.ACTION_BIO_PASSIVE, 0, "combat_law:invuln", 0.0f));
            h.assertTrue(lawCap.hasSeveredKey(EntityConceptRulesHandler.KEY_SEVERED_INVULN),
                    "Severing combat_law:invuln must mark KEY_SEVERED_INVULN");
            lawVictim.invulnerableTime = 20;
            lawVictim.hurt(level.damageSources().generic(), 2.0f);
            h.assertTrue(lawVictim.invulnerableTime == 0,
                    "Entity with KEY_SEVERED_INVULN must keep invulnerableTime == 0 after hurt, got=" + lawVictim.invulnerableTime);

            // Pasting extracted combat-law papers onto player gives real surge/aegis/i-frame extension
            ServerPlayer conceptLawPlayer = FakePlayerFactory.get(
                    level, new GameProfile(UUID.randomUUID(), "ConceptLawPlayerQA"));
            clearTestSpawnInvulnerable(conceptLawPlayer);
            conceptLawPlayer.setGameMode(GameType.SURVIVAL);
            conceptLawPlayer.moveTo(origin.getX() + 7.5, origin.getY(), origin.getZ() + 0.5);
            conceptLawPlayer.setHealth(conceptLawPlayer.getMaxHealth());
            ItemStack atkPaper = JsonTraitPaperItem.createBioPassivePaper(EntityConceptRulesHandler.BIO_CONCEPT_ATTACK_SURGE, "Mob");
            ItemStack defPaper = JsonTraitPaperItem.createBioPassivePaper(EntityConceptRulesHandler.BIO_CONCEPT_DEFENSE_AEGIS, "Mob");
            ItemStack ifrPaper = JsonTraitPaperItem.createBioPassivePaper(EntityConceptRulesHandler.BIO_CONCEPT_INVULN_FRAME, "Mob");
            atkPaper.interactLivingEntity(player, conceptLawPlayer, InteractionHand.MAIN_HAND);
            defPaper.interactLivingEntity(player, conceptLawPlayer, InteractionHand.MAIN_HAND);
            ifrPaper.interactLivingEntity(player, conceptLawPlayer, InteractionHand.MAIN_HAND);

            aoeFreezeB.invulnerableTime = 0;
            float surgeBefore = aoeFreezeB.getHealth();
            aoeFreezeB.hurt(level.damageSources().playerAttack(conceptLawPlayer), 5.0f);
            h.assertTrue(surgeBefore - aoeFreezeB.getHealth() >= 8.5f,
                    "BIO_CONCEPT_ATTACK_SURGE must boost player damage by 1.8x, took=" + (surgeBefore - aoeFreezeB.getHealth()));

            var playerLawCap = SeveredCapabilityProvider.get(conceptLawPlayer).orElseThrow();
            h.assertTrue(playerLawCap.getBorrowedBioPassives().contains(EntityConceptRulesHandler.BIO_CONCEPT_ATTACK_SURGE)
                            && playerLawCap.getBorrowedBioPassives().contains(EntityConceptRulesHandler.BIO_CONCEPT_DEFENSE_AEGIS)
                            && playerLawCap.getBorrowedBioPassives().contains(EntityConceptRulesHandler.BIO_CONCEPT_INVULN_FRAME),
                    "All three combat-law concept papers must bind to player capability");

            // Note: Forge FakePlayer overrides isInvulnerableTo() -> true, so real LivingHurtEvent reduction/i-frames are verified on a living Zombie
            ItemStack defPaperMob = JsonTraitPaperItem.createBioPassivePaper(EntityConceptRulesHandler.BIO_CONCEPT_DEFENSE_AEGIS, "Mob");
            ItemStack ifrPaperMob = JsonTraitPaperItem.createBioPassivePaper(EntityConceptRulesHandler.BIO_CONCEPT_INVULN_FRAME, "Mob");
            defPaperMob.interactLivingEntity(player, aoeFreezeA, InteractionHand.MAIN_HAND);
            ifrPaperMob.interactLivingEntity(player, aoeFreezeA, InteractionHand.MAIN_HAND);
            aoeFreezeA.invulnerableTime = 0;
            aoeFreezeA.setHealth(20.0f);
            aoeFreezeA.hurt(level.damageSources().generic(), 10.0f);
            float aegisTook = 20.0f - aoeFreezeA.getHealth();
            h.assertTrue(aegisTook >= 3.0f && aegisTook <= 4.1f && aoeFreezeA.invulnerableTime >= 35,
                    "BIO_CONCEPT_DEFENSE_AEGIS + INVULN_FRAME must reduce 10.0 dmg to ~4.0 (0.4x) and extend invulnerableTime >= 35, took="
                            + aegisTook + ", iframes=" + aoeFreezeA.invulnerableTime);

            SeveredCapabilityProvider.get(conceptLawPlayer).ifPresent(c -> c.getBorrowedBioPassives().clear());
            conceptLawPlayer.getInventory().clearContent();
            AboveTheMemeMod.LOGGER.info("CONCEPT_KNIFE_OVERHAUL_REAL_VFX_PASS");
            h.succeed();
        } finally {
            if (!lawVictim.isRemoved()) lawVictim.discard();
            if (!highHpVictim.isRemoved()) highHpVictim.discard();
            if (!aoeFreezeA.isRemoved()) aoeFreezeA.discard();
            if (!aoeFreezeB.isRemoved()) aoeFreezeB.discard();
            if (!warpPathMob.isRemoved()) warpPathMob.discard();
            for (Entity leftover : level.getEntitiesOfClass(Entity.class,
                    new AABB(origin).inflate(48.0), e -> !(e instanceof net.minecraft.world.entity.player.Player))) {
                leftover.discard();
            }
            creativeTheseusVictim.setHealth(creativeTheseusVictim.getMaxHealth());
            creativeTheseusVictim.getInventory().clearContent();
            SeveredCapabilityProvider.get(creativeTheseusVictim).ifPresent(c -> {
                c.getSeveredKeys().clear();
                c.getBorrowedBioPassives().clear();
            });
            player.setShiftKeyDown(false);
            player.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", batch = "universal_mod_adapt_isolated", timeoutTicks = 260)
    public static void universalAllModSkillNbtAndGiantBossTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = tester(h);
        ServerPlayer graftPlayer = FakePlayerFactory.get(
                level, new GameProfile(UUID.randomUUID(), "UniversalNbtPlayerQA"));
        clearTestSpawnInvulnerable(graftPlayer);
        BlockPos origin = h.absolutePos(new BlockPos(4, 2, 4));
        player.getInventory().clearContent();
        player.setGameMode(GameType.SURVIVAL);
        player.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, -90.0f, 0.0f);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));

        Mob storm = null;
        Mob customNbtMob = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 8, 2, 4);
        try {
            // 1. Universal auto-adaptation across multiple non-hardcoded loaded mods
            String[] modNamespaces = {"witherstormmod", "spore", "sculkhorde", "phayriosisreborn", "alexsmobs", "celestisynth"};
            int autoModsAdapted = 0;
            for (String ns : modNamespaces) {
                EntityType<?> chosenMobType = null;
                if ("witherstormmod".equals(ns)) {
                    chosenMobType = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.fromNamespaceAndPath("witherstormmod", "withered_symbiont"));
                } else {
                    for (EntityType<?> t : ForgeRegistries.ENTITY_TYPES.getValues()) {
                        ResourceLocation k = ForgeRegistries.ENTITY_TYPES.getKey(t);
                        if (k == null || !ns.equals(k.getNamespace())
                                || t.getCategory() == net.minecraft.world.entity.MobCategory.MISC) {
                            continue;
                        }
                        Entity sample = null;
                        try {
                            sample = t.create(level);
                            if (sample instanceof LivingEntity le && com.abovethememe.core.conceptknife.RealModVfxSkillEngine.hasAutoModVfx(le)) {
                                chosenMobType = t;
                                break;
                            }
                        } catch (Throwable ignored) {
                        } finally {
                            if (sample != null) sample.discard();
                        }
                    }
                }
                if (chosenMobType != null) {
                    Entity probe = chosenMobType.create(level);
                    if (probe instanceof LivingEntity le) {
                        String spec = NativeMobMechanicEngine.detectNativeActiveSkill(le);
                        boolean adapted = spec.startsWith("mod_vfx|");
                        if (adapted) {
                            player.getPersistentData().remove(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN);
                            boolean castOk = NativeMobMechanicEngine.castSkillSpec(level, player, spec);
                            if (castOk) {
                                autoModsAdapted++;
                            }
                        }
                        le.discard();
                    } else if (probe != null) {
                        probe.discard();
                    }
                }
            }
            h.assertTrue(autoModsAdapted >= 4,
                    "Universal auto-adaptation must discover & cast authentic attack entities across >= 4 loaded mods, got=" + autoModsAdapted);

            // 2. Arbitrary Custom Mod NBT & nested ForgeData auto-discovery, severing, player adaptation, and item grafting
            customNbtMob.getPersistentData().putInt("CustomManaFlux", 12);
            customNbtMob.getPersistentData().putInt("AbyssalRage", 9);
            net.minecraft.nbt.CompoundTag nestedTag = new net.minecraft.nbt.CompoundTag();
            nestedTag.putInt("FrostCarapace", 6);
            customNbtMob.getPersistentData().put("ModMeta", nestedTag);

            var mobCap = SeveredCapabilityProvider.get(customNbtMob).orElseThrow();
            var entries = ModMechanicInspector.collectModTraitEntries(customNbtMob, mobCap);
            h.assertTrue(entries.stream().anyMatch(e -> "CustomManaFlux".equals(e.keyId()))
                            && entries.stream().anyMatch(e -> "AbyssalRage".equals(e.keyId()))
                            && entries.stream().anyMatch(e -> "ModMeta.FrostCarapace".equals(e.keyId())),
                    "ModMechanicInspector must auto-discover arbitrary custom & nested mod NBT keys");

            graftPlayer.setGameMode(GameType.SURVIVAL);
            graftPlayer.moveTo(origin.getX() + 4.5, origin.getY(), origin.getZ() + 0.5);
            graftPlayer.setHealth(graftPlayer.getMaxHealth());

            h.assertTrue(ModMechanicInspector.severModNbtKey(level, customNbtMob, mobCap, "CustomManaFlux", graftPlayer),
                    "severModNbtKey(CustomManaFlux) must succeed");
            h.assertTrue(ModMechanicInspector.severModNbtKey(level, customNbtMob, mobCap, "AbyssalRage", graftPlayer),
                    "severModNbtKey(AbyssalRage) must succeed");
            h.assertTrue(ModMechanicInspector.severModNbtKey(level, customNbtMob, mobCap, "ModMeta.FrostCarapace", graftPlayer),
                    "severModNbtKey(ModMeta.FrostCarapace) must succeed");

            h.assertTrue(customNbtMob.getPersistentData().getDouble("CustomManaFlux") == 0.0,
                    "Severing CustomManaFlux must zero source value");
            h.assertTrue(customNbtMob.getPersistentData().getCompound("ModMeta").getDouble("FrostCarapace") == 0.0,
                    "Severing nested ModMeta.FrostCarapace must zero nested source value");

            for (int i = 0; i < graftPlayer.getInventory().getContainerSize(); i++) {
                ItemStack st = graftPlayer.getInventory().getItem(i);
                if (st.getItem() instanceof JsonTraitPaperItem) {
                    JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, graftPlayer, st);
                }
            }
            var gpCap = SeveredCapabilityProvider.get(graftPlayer).orElseThrow();
            h.assertTrue(gpCap.getBorrowedEnergyPerTick() >= 40
                            && gpCap.getBorrowedBioPassives().contains(EntityConceptRulesHandler.BIO_CONCEPT_ATTACK_SURGE)
                            && graftPlayer.getAbsorptionAmount() >= 6.0f,
                    "Pasting Mana/Rage/Carapace mod NBT papers onto player must grant energy regen, attack surge, and absorption shield");

            ItemStack manaPaper = JsonTraitPaperItem.createModNbtPaper("CustomManaFlux", 12.0, "CustomBoss", null, "testmod");
            ItemStack rageSword = new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(rageSword, manaPaper),
                    "ConceptItemGrafting must accept universal KIND_MOD_NBT paper onto Diamond Sword");
            h.assertTrue(rageSword.hasTag() && rageSword.getTag().getDouble("CustomManaFlux") == 12.0
                            && ConceptItemGrafting.getGraftedActiveSkills(rageSword).stream().noneMatch(s -> s.startsWith("energy_arc|")),
                    "Grafted Diamond Sword must carry CustomManaFlux NBT without removed fake energy_arc skill");

            // 3. Appearance extraction for players retains real UUID + Name, and same-species / player-to-player skin & beneficial mod_mech paste work
            net.minecraft.nbt.CompoundTag pApp = JsonTraitPaperItem.extractSafeAppearanceNbt(graftPlayer);
            h.assertTrue(graftPlayer.getUUID().toString().equals(pApp.getString("abovethememe:player_uuid"))
                            && "UniversalNbtPlayerQA".equals(pApp.getString("abovethememe:player_name")),
                    "extractSafeAppearanceNbt(Player) must embed player_uuid and player_name for genuine player skin disguises");

            ResourceLocation playerTypeId = ResourceLocation.fromNamespaceAndPath("minecraft", "player");
            ItemStack otherPlayerSkinPaper = JsonTraitPaperItem.createModelTexturePaper(
                    playerTypeId, graftPlayer.getGameProfile().getName(), pApp);
            JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, otherPlayerSkinPaper.copy());
            var pCap = SeveredCapabilityProvider.get(player).orElseThrow();
            h.assertTrue(pCap.hasBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE)
                            && "minecraft:player".equals(pCap.getBorrowedDisguiseEntityId())
                            && graftPlayer.getUUID().toString().equals(
                                    pCap.getBorrowedDisguiseNbt().getString("abovethememe:player_uuid")),
                    "Pasting Player B's skin paper onto Player A must bind Player B's disguise instead of self-reverting");

            net.minecraft.nbt.CompoundTag selfApp = JsonTraitPaperItem.extractSafeAppearanceNbt(player);
            ItemStack selfPlayerSkinPaper = JsonTraitPaperItem.createModelTexturePaper(
                    playerTypeId, player.getGameProfile().getName(), selfApp);
            JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, selfPlayerSkinPaper.copy());
            h.assertTrue(!pCap.hasBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE),
                    "Pasting Player A's own skin paper onto Player A must revert TRAIT_MODEL_TEXTURE");

            ResourceLocation zombieTypeId = ResourceLocation.fromNamespaceAndPath("minecraft", "zombie");
            net.minecraft.nbt.CompoundTag variantNbt = new net.minecraft.nbt.CompoundTag();
            variantNbt.putBoolean("IsBaby", true);
            ItemStack variantZombiePaper = JsonTraitPaperItem.createModelTexturePaper(
                    zombieTypeId, "BabyZombie", variantNbt);
            JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, customNbtMob, variantZombiePaper.copy());
            h.assertTrue(mobCap.hasBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE)
                            && mobCap.getBorrowedDisguiseNbt().getBoolean("IsBaby"),
                    "Pasting a same-species variant paper with non-empty appearance NBT must preserve disguise");

            ItemStack emptyZombiePaper = JsonTraitPaperItem.createModelTexturePaper(zombieTypeId, "Zombie", null);
            JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, customNbtMob, emptyZombiePaper.copy());
            h.assertTrue(!mobCap.hasBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE),
                    "Pasting a same-species paper with empty appearance NBT must revert TRAIT_MODEL_TEXTURE");

            h.assertTrue(JsonTraitPaperItem.isBeneficialOrCooperativePaper(
                            JsonTraitPaperItem.createModMechanicPaper(ISeveredCapability.TRAIT_DAMAGE_CAP, "damage_cap", "Boss"))
                            && JsonTraitPaperItem.isBeneficialOrCooperativePaper(
                                    JsonTraitPaperItem.createModMechanicPaper(ISeveredCapability.TRAIT_REGEN_COLONY, "regen_colony", "Boss"))
                            && JsonTraitPaperItem.isBeneficialOrCooperativePaper(
                                    JsonTraitPaperItem.createModMechanicPaper(ISeveredCapability.TRAIT_REBIRTH_SUMMON, "rebirth_summon", "Boss"))
                            && !JsonTraitPaperItem.isBeneficialOrCooperativePaper(
                                    JsonTraitPaperItem.createModMechanicPaper(ISeveredCapability.TRAIT_INFECTION_AURA, "infection", "Boss")),
                    "Beneficial KIND_MOD_MECH papers must be classified as cooperative while hostile ones remain blocked");

            // 4. Giant / Wither Storm Phase 5 long-range (51m+ sky) lock & 1-strike erasure
            EntityType<?> wsType = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.fromNamespaceAndPath("witherstormmod", "wither_storm"));
            if (wsType != null) {
                storm = (Mob) wsType.create(level);
                h.assertTrue(storm != null, "WitherStormEntity must instantiate");
                storm.moveTo(origin.getX() + 0.5, origin.getY() + 52.0, origin.getZ() + 0.5);
                storm.setPersistenceRequired();
                level.addFreshEntity(storm);
                storm.getClass().getMethod("setPhase", int.class).invoke(storm, 5);

                player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, storm.getBoundingBox().getCenter());
                LivingEntity longAimed = ConceptKnifeDispatcher.findAimedGiantLiving(level, player, 96.0);
                h.assertTrue(longAimed == storm,
                        "findAimedGiantLiving(96m) must lock onto Phase 5 Wither Storm in the sky (51m+), got=" + longAimed);

                player.setShiftKeyDown(true);
                ConceptKnifeDispatcher.handleAirLeftClick(player);
                h.assertTrue(storm.isRemoved() || storm.isDeadOrDying() || storm.getHealth() <= 0.0f,
                        "Shift+LeftClick at 52m must erase Phase 5 Wither Storm cleanly in one strike, hp="
                                + storm.getHealth() + ", removed=" + storm.isRemoved());
            }

            AboveTheMemeMod.LOGGER.info("UNIVERSAL_MOD_SKILL_NBT_GIANT_BOSS_PASS");
            h.succeed();
        } catch (Throwable t) {
            throw new RuntimeException(t);
        } finally {
            if (storm != null && !storm.isRemoved()) {
                try {
                    storm.getClass().getMethod("removeSegments").invoke(storm);
                } catch (Throwable ignored) {
                }
                storm.discard();
            }
            if (!customNbtMob.isRemoved()) customNbtMob.discard();
            for (Entity leftover : level.getEntitiesOfClass(Entity.class,
                    new AABB(origin).inflate(96.0), e -> !(e instanceof net.minecraft.world.entity.player.Player))) {
                leftover.discard();
            }
            SeveredCapabilityProvider.get(graftPlayer).ifPresent(c -> {
                c.getBorrowedBioPassives().clear();
                c.setBorrowedEnergyPerTick(0);
            });
            graftPlayer.setAbsorptionAmount(0.0f);
            graftPlayer.getInventory().clearContent();
            player.setShiftKeyDown(false);
            SeveredCapabilityProvider.get(player).ifPresent(c -> c.removeBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE));
            player.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void dayunTwoPhaseMechAndFlatTameContainmentTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(5, 2, 5));
        ServerPlayer player = tester(h);
        com.abovethememe.world.DayunWorldData.get(level.getServer()).setContained(false);
        com.abovethememe.core.dayun.DayunManager.restoreEntityTo3d(level, player);
        com.abovethememe.entity.DayunTruckEntity truck = null;
        com.abovethememe.entity.DayunFlatEntity flat = null;
        com.abovethememe.entity.DayunTruckEntity truck2 = null;
        net.minecraft.world.entity.animal.Chicken chicken = null;
        net.minecraft.world.entity.animal.Cow cow = null;
        BlockPos roofPos = origin.offset(0, 3, 2);
        net.minecraft.world.level.block.state.BlockState prevRoofState = level.getBlockState(roofPos);
        boolean setRoofBlock = false;
        try {
            player.teleportTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5);
            truck = com.abovethememe.registry.ModEntities.DAYUN_TRUCK.get().create(level);
            h.assertTrue(truck != null, "DayunTruckEntity must instantiate");
            truck.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() - 4.0);
            truck.beginAmbush(player, 0.0f);
            level.addFreshEntity(truck);

            // Simulate dodging past the initial truck charge -> trigger Autobot Mech pursuit -> smash into 2D
            player.teleportTo(origin.getX() + 4.0, origin.getY(), origin.getZ() + 0.5);
            for (int t = 0; t < 65; t++) {
                truck.tick();
                if (truck.getDayunState() == com.abovethememe.entity.DayunTruckEntity.STATE_MECH_TRANSFORM
                        || truck.getDayunState() == com.abovethememe.entity.DayunTruckEntity.STATE_MECH_CHASE_SMASH) {
                    break;
                }
            }
            h.assertTrue(truck.getDayunState() == com.abovethememe.entity.DayunTruckEntity.STATE_MECH_TRANSFORM
                            || truck.getDayunState() == com.abovethememe.entity.DayunTruckEntity.STATE_MECH_CHASE_SMASH,
                    "Dodging Phase-1 charge must transform Dayun into Autobot Mech, state=" + truck.getDayunState());

            // Force flattening into permanent 2D & folding truck into 2D sub-layer
            com.abovethememe.core.dayun.DayunManager.flattenEntityTo2d(level, player, net.minecraft.core.Direction.NORTH, true);
            var flatCap = com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(player).orElseThrow();
            h.assertTrue(flatCap.is2d() && flatCap.isFlattenedByMech(),
                    "Player flattened by Mech smash must enter permanent 2D state");

            flat = com.abovethememe.core.dayun.DayunManager.foldTruckInto2d(level, truck);
            truck.discard();
            h.assertTrue(flat != null && flat.isAlive(), "Folded DayunFlatEntity must spawn in 2D sub-layer");

            // Ride & apply steady pulses until 100% tamed, then seal in ContainmentBoxItem
            ItemStack box = new ItemStack(com.abovethememe.registry.ModItems.CONTAINMENT_BOX.get());
            h.assertTrue(!flat.trySealIntoBox(player, box), "Untamed 2D Dayun must refuse sealing");

            player.startRiding(flat, true);
            boolean pulsedAtLeastOnce = false;
            for (int t = 0; t < 160 && !flat.isTamed(); t++) {
                flat.tick();
                if (flat.getBuckTelegraph() > 0) {
                    flat.onRiderSteadyPulse(player);
                    pulsedAtLeastOnce = true;
                }
            }
            h.assertTrue(pulsedAtLeastOnce, "Rodeo ride must trigger at least one buck telegraph steady pulse");
            player.stopRiding();
            h.assertTrue(flat.isTamed() && flat.getTameProgress() >= 100,
                    "Rodeo taming with steady pulses must tame 2D Dayun to 100%, got=" + flat.getTameProgress());
            h.assertTrue(flat.trySealIntoBox(player, box), "Tamed 2D Dayun must seal into ContainmentBoxItem");
            h.assertTrue(com.abovethememe.item.ContainmentBoxItem.SEALED_DAYUN.equals(
                            com.abovethememe.item.ContainmentBoxItem.getSealedType(box)),
                    "Box must be tagged with SEALED_DAYUN");
            h.assertTrue(com.abovethememe.world.DayunWorldData.get(level.getServer()).isContained(),
                    "DayunWorldData must become contained after sealing");

            // Dissect self out of 2D paper state using Concept Knife self-dissection request
            player.getInventory().setItem(0, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            ConceptKnifeDispatcher.handleTraitSeverRequest(player, new com.abovethememe.network.SeverTraitRequestPacket(
                    OpenTraitSeverScreenPacket.MODE_SELF, player.getId(), BlockPos.ZERO,
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "flat2d_meme:self", 0.0f));
            var afterFlatCap = com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(player).orElseThrow();
            h.assertTrue(!afterFlatCap.is2d(), "Self-dissecting flat2d_meme:self must restore player to 3D");
            h.assertTrue(!player.isNoGravity(), "Restored 3D player must not keep managed zero gravity");
            h.assertTrue(player.getBbWidth() >= 0.55f && player.getBbHeight() >= 1.7f,
                    "Restored 3D player must restore full 3D dimensions, got " + player.getBbWidth() + "x" + player.getBbHeight());
            boolean gotFlat2dPaper = false;
            for (int s = 0; s < player.getInventory().getContainerSize(); s++) {
                ItemStack st = player.getInventory().getItem(s);
                if (st.getItem() instanceof JsonTraitPaperItem && st.hasTag()
                        && NativeMobMechanicEngine.BIO_FLAT_2D.equals(st.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID))) {
                    gotFlat2dPaper = true;
                    break;
                }
            }
            h.assertTrue(gotFlat2dPaper, "Self-dissecting 2D state must grant BIO_FLAT_2D trait paper");

            // Verify small weak mob survives initial Dayun hit into 2D & already-2D mob reacts via reknock2dEntity + pancake smash
            chicken = net.minecraft.world.entity.EntityType.CHICKEN.create(level);
            h.assertTrue(chicken != null, "Test Chicken must instantiate");
            chicken.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 2.5);
            level.addFreshEntity(chicken);

            truck2 = com.abovethememe.registry.ModEntities.DAYUN_TRUCK.get().create(level);
            h.assertTrue(truck2 != null, "Second DayunTruckEntity must instantiate");
            truck2.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() - 1.5);
            truck2.beginAmbush(chicken, 0.0f);
            level.addFreshEntity(truck2);

            var chickenCap = com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(chicken).orElseThrow();
            for (int t = 0; t < 40 && !chickenCap.is2d(); t++) {
                truck2.tick();
            }
            h.assertTrue(chicken.isAlive() && chicken.getHealth() >= 1.0f,
                    "Low-HP Chicken must survive initial Dayun flatten into 2D at >=1 HP, hp=" + chicken.getHealth());
            h.assertTrue(chickenCap.is2d(), "Chicken hit by charging DayunTruckEntity must enter 2D state");

            com.abovethememe.core.dayun.DayunManager.reknock2dEntity(
                    level, chicken, new net.minecraft.world.phys.Vec3(0.8, 0.4, 0.0), net.minecraft.core.Direction.EAST);
            h.assertTrue(chicken.getDeltaMovement().horizontalDistanceSqr() > 0.1,
                    "reknock2dEntity must launch already-2D mob with nonzero velocity");
            h.assertTrue(chickenCap.getSurfaceMode() == com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.WALL_SPLAT
                            && chickenCap.getAttachedFace() == net.minecraft.core.Direction.EAST,
                    "reknock2dEntity with wall face must enter WALL_SPLAT on that face");
            h.assertTrue(Math.abs(chicken.getDeltaMovement().x - 0.8) < 1.0E-6,
                    "The first re-hit must work even within the world's first 12 ticks");
            com.abovethememe.core.dayun.DayunManager.reknock2dEntity(
                    level, chicken, new net.minecraft.world.phys.Vec3(-0.7, 0.0, 0.0), net.minecraft.core.Direction.WEST);
            h.assertTrue(chickenCap.getAttachedFace() == net.minecraft.core.Direction.EAST
                            && Math.abs(chicken.getDeltaMovement().x - 0.8) < 1.0E-6,
                    "A second re-hit in the same tick must still respect the cooldown");

            cow = net.minecraft.world.entity.EntityType.COW.create(level);
            h.assertTrue(cow != null, "Test Cow must instantiate");
            cow.moveTo(origin.getX() + 2.5, origin.getY(), origin.getZ() + 2.5);
            level.addFreshEntity(cow);
            com.abovethememe.core.dayun.DayunManager.flattenEntityTo2d(level, cow, net.minecraft.core.Direction.UP, true);
            var cowCap = com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(cow).orElseThrow();
            h.assertTrue(cowCap.is2d()
                            && cowCap.getSurfaceMode() == com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.WALL_SPLAT
                            && cowCap.getAttachedFace() == net.minecraft.core.Direction.UP,
                    "Overhead smash must pancake Cow onto UP face");
            h.assertTrue(cow.getBbHeight() < 0.7f,
                    "Pancaked Cow must shrink vertically, got height=" + cow.getBbHeight());

            // Verify ceiling underside cling works even while creative flying (disables flying, shrinks hitbox, snaps below ceiling) & during rain
            level.setBlock(roofPos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
            setRoofBlock = true;
            h.assertTrue(com.abovethememe.core.dayun.Flat2dSurfaceMatrix.allowsCeilingHang(
                            com.abovethememe.core.dayun.Flat2dSurfaceMatrix.classify(
                                    level, roofPos, level.getBlockState(roofPos), net.minecraft.core.Direction.DOWN),
                            false),
                    "Underside face Direction.DOWN must allow ceiling hang");
            com.abovethememe.core.dayun.DayunManager.flattenEntityTo2d(level, player, null, false);
            player.moveTo(roofPos.getX() + 0.5, roofPos.getY() - 1.8, roofPos.getZ() + 0.5);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            com.abovethememe.core.dayun.Flat2dPhysicsHandler.handleClientInput(player,
                    new com.abovethememe.network.Flat2dInputPacket(
                            com.abovethememe.network.Flat2dInputPacket.Action.TOGGLE_CLING,
                            net.minecraft.core.Direction.DOWN.get3DDataValue(),
                            roofPos, 0, 0, 0, 0, 0, player.getYRot()));
            var ceilingCap = com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(player).orElseThrow();
            h.assertTrue(ceilingCap.is2d()
                            && ceilingCap.getSurfaceMode() == com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.SURFACE_CLING
                            && ceilingCap.getAttachedFace() == net.minecraft.core.Direction.DOWN,
                    "TOGGLE_CLING on Direction.DOWN must enter ceiling SURFACE_CLING");
            h.assertTrue(!player.getAbilities().flying,
                    "Sticking to ceiling must cancel creative flight so controls do not fight surface cling");
            h.assertTrue(player.getBbHeight() <= 0.4f,
                    "Ceiling-clinging player must shrink bbHeight <= 0.4f, got=" + player.getBbHeight());
            h.assertTrue(Math.abs(player.getY() - (roofPos.getY() - 0.38)) < 0.15,
                    "Ceiling-clinging player must snap cleanly below roof underside, y=" + player.getY());

            h.succeed();
        } catch (Throwable t) {
            throw new RuntimeException(t);
        } finally {
            if (setRoofBlock) {
                level.setBlock(roofPos, prevRoofState, 3);
            }
            if (truck != null && !truck.isRemoved()) truck.discard();
            if (flat != null && !flat.isRemoved()) flat.discard();
            if (truck2 != null && !truck2.isRemoved()) truck2.discard();
            if (chicken != null && !chicken.isRemoved()) chicken.discard();
            if (cow != null && !cow.isRemoved()) cow.discard();
            com.abovethememe.core.dayun.DayunManager.restoreEntityTo3d(level, player);
            com.abovethememe.world.DayunWorldData.get(level.getServer()).setContained(false);
            player.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public static void impostorSwarmPureRuleContainmentTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(5, 2, 5));
        ServerPlayer player = tester(h);
        com.abovethememe.world.ImpostorWorldData.get(level.getServer()).setContained(false, 0);
        try {
            player.teleportTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5);
            var swarm = com.abovethememe.core.impostor.ImpostorManager.spawnImpostorWaveNear(level, player, 2);
            h.assertTrue(swarm.size() >= 2, "Expected at least 2 active Impostors spawned, got=" + swarm.size());

            // The spawn search is random and may put the second member on a different
            // elevation or outside the clicked member's 48-block collection box. Exercise
            // the intended nearby-swarm case in the loaded test arena.
            for (int i = 0; i < swarm.size(); ++i) {
                swarm.get(i).moveTo(origin.getX()+1.5+i, origin.getY(), origin.getZ()+1.5, 0, 0);
            }
            h.assertTrue(com.abovethememe.core.impostor.ImpostorManager
                            .collectActiveSwarmWithin(level, swarm.get(0).position(), 48.0).containsAll(swarm),
                    "All members must be in the test's containment area");

            // Partial exposure must still refuse swarm suction
            com.abovethememe.entity.ImpostorEntity first = swarm.get(0);
            h.assertTrue(!first.isPlayerDisguise(),
                    "In solo world with no separated teammates, Impostor must disguise as native mob rather than player");
            h.assertTrue(first.getMutationMask() == com.abovethememe.entity.ImpostorEntity.MUT_NONE,
                    "Fresh unprovoked Impostor must start normal with zero organ mutations");

            // Causal organ mutation + fast snap-back verification
            first.triggerCausalMutation(
                    com.abovethememe.entity.ImpostorEntity.MUT_PETAL_MAW | com.abovethememe.entity.ImpostorEntity.MUT_MULTI_EYES,
                    30, false);
            for (int t = 0; t < 5; t++) {
                first.tick();
            }
            h.assertTrue(first.hasMutation(com.abovethememe.entity.ImpostorEntity.MUT_PETAL_MAW)
                            && first.getMutationProgress() > 0.1f,
                    "Causal probe must expand petal maw organ mutation");
            first.clearTemporaryMutation(true);
            for (int t = 0; t < 8; t++) {
                first.tick();
            }
            h.assertTrue(first.getMutationMask() == com.abovethememe.entity.ImpostorEntity.MUT_NONE
                            && first.getMutationProgress() <= 0.01f,
                    "Fast snap-back must clear temporary organ mutations cleanly");

            first.markExposed(level, "test_nametag");
            h.assertTrue(first.isExposed()
                            && first.hasMutation(com.abovethememe.entity.ImpostorEntity.MUT_RIBCAGE_SPLIT)
                            && first.hasMutation(com.abovethememe.entity.ImpostorEntity.MUT_ELONGATED_NECK),
                    "Exposed Impostor must freeze with full organ breakdown");

            ItemStack box = new ItemStack(com.abovethememe.registry.ModItems.CONTAINMENT_BOX.get());
            com.abovethememe.core.impostor.ImpostorManager.tryBoxSwarmContainment(level, player, box, first);
            h.assertTrue(!com.abovethememe.item.ContainmentBoxItem.isSealed(box),
                    "Single exposed target must NOT seal while other unexposed swarm members remain nearby");

            // Expose the same volume as the box interaction, which is centred on the clicked member.
            for (LivingEntity member : com.abovethememe.core.impostor.ImpostorManager.collectActiveSwarmWithin(level, first.position(), 48.0)) {
                if (member instanceof com.abovethememe.entity.ImpostorEntity imp) {
                    imp.markExposed(level, "test_soul_torch");
                } else {
                    com.abovethememe.capability.mimicry.MimicryCapabilityProvider.get(member)
                            .ifPresent(mCap -> com.abovethememe.core.impostor.ImpostorManager.markShellExposed(level, member, mCap));
                }
            }
            com.abovethememe.core.impostor.ImpostorManager.tryBoxSwarmContainment(level, player, box, first);
            h.assertTrue(com.abovethememe.item.ContainmentBoxItem.SEALED_IMPOSTOR.equals(
                            com.abovethememe.item.ContainmentBoxItem.getSealedType(box)),
                    "Exposing all nearby Impostors and shells must seal whole swarm into one SEALED_IMPOSTOR box");
            h.assertTrue(com.abovethememe.item.ContainmentBoxItem.getSealedImpostorCount(box) >= 2,
                    "Sealed impostor box must record >= 2 contained entities");
            h.assertTrue(com.abovethememe.world.ImpostorWorldData.get(level.getServer()).isContained(),
                    "ImpostorWorldData must become contained after swarm suction");

            // Assimilation irreversibility check (< 100% curable, 100% locked)
            com.abovethememe.core.impostor.ImpostorManager.addAssimilation(level, player, 40.0f);
            var pCap = com.abovethememe.capability.mimicry.MimicryCapabilityProvider.get(player).orElseThrow();
            h.assertTrue(pCap.getStage() == 2 && pCap.isCurableBeforeCompletion(),
                    "Stage 2 assimilation must remain curable before 100%");
            pCap.resetCurableProgress();
            h.assertTrue(!pCap.isAfflicted() && pCap.getStage() == 0, "Curable assimilation must reset cleanly");

            com.abovethememe.core.impostor.ImpostorManager.addAssimilation(level, player, 100.0f);
            h.assertTrue(pCap.isFullyTransformed() && pCap.getStage() == 4
                            && com.abovethememe.core.authorbrush.RealityLogRewriter.isLockedAnomalyTarget(player),
                    "100% Impostor assimilation must become irreversible [LOCKED]");

            // Watering can melts 5 impostors into Abyssal Soil -> inventory suppression -> meme planting -> scatter -> box seal
            player.getInventory().clearContent();
            ItemStack can = new ItemStack(ModItems.IMPOSTOR_WATERING_CAN.get());
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, can);
            for (int m = 0; m < 5; m++) {
                com.abovethememe.entity.ImpostorEntity meltTarget =
                        com.abovethememe.registry.ModEntities.IMPOSTOR.get().create(level);
                h.assertTrue(meltTarget != null, "Must create Impostor for melt test");
                meltTarget.setMobDisguise("minecraft:villager", "minecraft:villager");
                meltTarget.moveTo(origin.getX() + 0.5, origin.getY() + 1.0, origin.getZ() + 0.5, 0.0f, 0.0f);
                level.addFreshEntity(meltTarget);
                meltTarget.startMeltingIntoMud(player, can);
                h.assertTrue(meltTarget.isMelting(), "Sprayed Impostor must enter melting-into-mud state");
                for (int mtTick = 0; mtTick < 22 && meltTarget.isAlive(); mtTick++) {
                    meltTarget.tick();
                }
                h.assertTrue(!meltTarget.isAlive(), "Melting Impostor must dissolve completely after 20 ticks");
            }
            h.assertTrue(com.abovethememe.item.ImpostorWateringCanItem.getMeltedCount(can) == 0,
                    "Watering can counter must reset to 0 after condensing 5 melts into Abyssal Soil");
            h.assertTrue(com.abovethememe.core.impostor.ImpostorManager.playerCarriesAbyssalSoil(player),
                    "Carrying condensed Abyssal Soil in inventory must trigger Impostor spawn suppression");

            net.minecraft.world.entity.animal.Sheep hostSheep = EntityType.SHEEP.create(level);
            h.assertTrue(hostSheep != null, "Must spawn sheep to test Abyssal Soil meme planting");
            hostSheep.moveTo(origin.getX() + 1.5, origin.getY() + 1.0, origin.getZ() + 0.5, 0.0f, 0.0f);
            level.addFreshEntity(hostSheep);
            h.assertTrue(com.abovethememe.core.impostor.ImpostorManager.plantImpostorMemeOnEntity(level, player, hostSheep),
                    "Abyssal Soil must plant Impostor meme onto any living creature");
            h.assertTrue(com.abovethememe.capability.mimicry.MimicryCapabilityProvider.get(hostSheep)
                            .map(com.abovethememe.capability.mimicry.IMimicryCapability::isShell).orElse(false),
                    "Planted target must become an active Impostor shell");
            ItemStack washCan = new ItemStack(ModItems.IMPOSTOR_WATERING_CAN.get());
            com.abovethememe.capability.mimicry.IMimicryCapability hostCap =
                    com.abovethememe.capability.mimicry.MimicryCapabilityProvider.get(hostSheep).orElseThrow();
            h.assertTrue(com.abovethememe.core.impostor.ImpostorManager.meltShellParasite(level, player, hostSheep, hostCap, washCan),
                    "Watering can melt must wash off player-planted shell");
            h.assertTrue(!hostCap.isShell(),
                    "Washed player-planted target must no longer be an Impostor shell");
            h.assertTrue(com.abovethememe.item.ImpostorWateringCanItem.getMeltedCount(washCan) == 0,
                    "Washing player-planted shell must NOT increment watering can melt count (anti-dupe)");

            ItemStack heldSoil = ItemStack.EMPTY;
            for (int s = 0; s < player.getInventory().getContainerSize(); s++) {
                ItemStack invStack = player.getInventory().getItem(s);
                if (invStack.is(ModItems.ABYSSAL_SOIL.get())) {
                    heldSoil = invStack;
                    break;
                }
            }
            h.assertTrue(!heldSoil.isEmpty(), "Must find Abyssal Soil in player inventory after 5 melts");
            int scatteredCount = com.abovethememe.core.impostor.ImpostorManager.scatterAbyssalSoilCompletely(level, player, heldSoil);
            h.assertTrue(scatteredCount >= 1 && heldSoil.isEmpty(),
                    "Scattering Abyssal Soil must consume it and infect nearby entities");
            h.assertTrue(!com.abovethememe.core.impostor.ImpostorManager.playerCarriesAbyssalSoil(player)
                            && !com.abovethememe.core.impostor.ImpostorManager.isWorldImpostorSpawnSuppressed(level.getServer()),
                    "World Impostor suppression must lift once Abyssal Soil is scattered");

            ItemStack finalBox = new ItemStack(ModItems.CONTAINMENT_BOX.get());
            com.abovethememe.core.impostor.ImpostorManager.containViaAbyssalSoil(level, player, finalBox);
            h.assertTrue(com.abovethememe.item.ContainmentBoxItem.SEALED_IMPOSTOR.equals(
                            com.abovethememe.item.ContainmentBoxItem.getSealedType(finalBox)),
                    "Sealing Abyssal Soil must produce SEALED_IMPOSTOR Containment Box");
            h.assertTrue(com.abovethememe.world.ImpostorWorldData.get(level.getServer()).isContained(),
                    "Sealing Abyssal Soil must mark MEME-007 contained");

            h.succeed();
        } catch (Throwable t) {
            throw new RuntimeException(t);
        } finally {
            for (Entity leftover : level.getEntitiesOfClass(Entity.class,
                    new AABB(origin).inflate(96.0), e -> !(e instanceof net.minecraft.world.entity.player.Player))) {
                leftover.discard();
            }
            com.abovethememe.capability.mimicry.MimicryCapabilityProvider.get(player).ifPresent(c -> {
                c.setFullyTransformed(false);
                c.resetCurableProgress();
            });
            com.abovethememe.capability.mimicry.MimicryCapabilityEvents.syncToClient(player);
            player.getCooldowns().removeCooldown(ModItems.CONTAINMENT_BOX.get());
            com.abovethememe.world.ImpostorWorldData.get(level.getServer()).setContained(false, 0);
            player.getInventory().clearContent();
        }
    }
}
