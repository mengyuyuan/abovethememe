package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.AbyssalOceanManager;
import com.abovethememe.core.authorbrush.AuthorCalligraphyManager;
import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.core.authorbrush.AuthorElementalSpellManager;
import com.abovethememe.core.authorbrush.AuthorRollbackManager;
import com.abovethememe.core.authorbrush.CalligraphyDeathLedger;
import com.abovethememe.core.authorbrush.StoryDirectorScheduler;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.bitter.BitterPotatoManager;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.EntityConceptRulesHandler;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.abovethememe.core.conceptknife.ModMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler;
import com.abovethememe.core.conceptknife.RealModVfxSkillEngine;
import com.abovethememe.core.conceptknife.SharedDesktopRoomManager;
import com.abovethememe.core.conceptknife.SpaceTimeSeverHandler;
import com.abovethememe.core.conceptknife.WorldConceptSavedData;
import com.abovethememe.core.kindness.KindnessManager;
import com.abovethememe.core.madubiao.MadubiaoManager;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.item.MinedEntityBlockItem;
import com.abovethememe.network.DesktopLayoutSyncPacket;
import com.abovethememe.network.DesktopPeerSyncPacket;
import com.abovethememe.network.DesktopSnapshotChunkPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MultiplayerStressGameTest {

    private MultiplayerStressGameTest() {
    }

    private static ServerPlayer makePeer(ServerLevel level, String name, BlockPos pos) {
        ServerPlayer sp = FakePlayerFactory.get(level, new GameProfile(
                UUID.nameUUIDFromBytes(("abovethememe:stress:" + name).getBytes(StandardCharsets.UTF_8)), name));
        clearSpawnInvulnerable(sp);
        sp.setGameMode(GameType.SURVIVAL);
        sp.getInventory().clearContent();
        sp.setHealth(sp.getMaxHealth());
        sp.setAbsorptionAmount(0.0f);
        sp.setShiftKeyDown(false);
        sp.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        return sp;
    }

    private static void clearSpawnInvulnerable(ServerPlayer sp) {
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

    private static void resetPlayerConceptState(ServerLevel level, ServerPlayer sp) {
        if (PlayerBlockCaptivityManager.isPlayerCaptive(sp)) {
            PlayerBlockCaptivityManager.releasePlayer(
                    level.getServer(), sp.getUUID(), level, sp.getX(), sp.getY(), sp.getZ(), true, null);
        }
        VoidPrisonManager.release(level.getServer(), sp.getUUID());
        SeveredCapabilityProvider.get(sp).ifPresent(cap -> {
            cap.getSeveredKeys().clear();
            cap.getBorrowedTraits().clear();
            cap.getBorrowedPermanentEffects().clear();
            cap.getBorrowedCustomAttributes().clear();
            cap.getBorrowedBlockSpecials().clear();
            cap.getBorrowedSkillKeys().clear();
            cap.getBorrowedActiveSkills().clear();
            cap.getBorrowedBioPassives().clear();
            cap.getBorrowedFactionNamespaces().clear();
            cap.clearBorrowedImmunityFlags();
            cap.setLiquidSolidifyTicks(0);
            cap.setDesktopWalkTicks(0);
            cap.setEntityMineProgress(0.0f);
            SeveredCapabilityProvider.syncToPersistentData(sp, cap);
            ConceptKnifeDispatcher.syncSever(sp);
        });
        CompoundTag pd = sp.getPersistentData();
        pd.remove(PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS);
        pd.remove(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI);
        pd.remove(PlayerUniversalTraitHandler.TAG_GRAFTED_LOOT_TABLE);
        pd.remove(PlayerUniversalTraitHandler.TAG_PLAYER_PORTAL_ANCHOR);
        pd.remove(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN);
        sp.setShiftKeyDown(false);
        sp.setInvisible(false);
        sp.setNoGravity(false);
        sp.noPhysics = false;
        sp.clearFire();
        sp.removeAllEffects();
        sp.setAbsorptionAmount(0.0f);
        sp.getInventory().clearContent();
    }

    private static void cleanupEntities(List<? extends Entity> entities) {
        for (Entity e : entities) {
            if (e != null && !e.isRemoved()) {
                e.discard();
            }
        }
    }

    @GameTest(template = "arena", batch = "mp_stress_traits_liquid", timeoutTicks = 300)
    public static void multiplayerConcurrentTraitsAndLiquefactionStress(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(2, 2, 2));
        List<ServerPlayer> peers = new ArrayList<>();
        List<Mob> mobs = new ArrayList<>();
        try {
            for (int i = 0; i < 16; i++) {
                peers.add(makePeer(level, "MpTraitPeer" + i, origin.offset(i % 4 * 2, 0, (i / 4) * 2)));
            }
            for (int i = 0; i < 24; i++) {
                Mob mob = (i % 2 == 0)
                        ? h.spawnWithNoFreeWill(EntityType.ZOMBIE, 3 + (i % 6) * 2, 2, 10 + (i / 6) * 2)
                        : h.spawnWithNoFreeWill(EntityType.SKELETON, 3 + (i % 6) * 2, 2, 10 + (i / 6) * 2);
                mobs.add(mob);
            }

            ServerPlayer caster = peers.get(0);
            ItemStack waterPaper = JsonTraitPaperItem.createBlockTraitPaper(
                    ISeveredCapability.TRAIT_BLOCK_SPECIAL, "fluid_flow_water", "水");
            ItemStack lavaPaper = JsonTraitPaperItem.createBlockTraitPaper(
                    ISeveredCapability.TRAIT_BLOCK_SPECIAL, "fluid_flow_lava", "岩浆");
            ItemStack slimePaper = JsonTraitPaperItem.createBioPassivePaper(
                    NativeMobMechanicEngine.BIO_SLIME_BOUNCE, "Slime");
            ItemStack gravPaper = JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_PHYSICS, "gravity:sand", "沙砾重力", "Sand");
            ItemStack unbreakPaper = JsonTraitPaperItem.createItemUnbreakablePaper("Netherite");
            ItemStack fireResPaper = JsonTraitPaperItem.createItemSpecialPaper(
                    "item_prop:fire_resistant", "防火", "Blaze");
            ItemStack fuelPaper = JsonTraitPaperItem.createItemSpecialPaper(
                    "item_prop:burn_time:1600", "燃料", "Coal");
            ItemStack alwaysEatPaper = JsonTraitPaperItem.createItemSpecialPaper(
                    "food_always_eat", "随时可食", "Apple");
            ItemStack pearlPaper = JsonTraitPaperItem.createItemSpecialPaper(
                    "pearl:teleport", "末影瞬移", "Pearl");
            ItemStack uiPaper = JsonTraitPaperItem.createBlockUiPaper(
                    "minecraft:crafting_table", "工作台", new CompoundTag(), false, new CompoundTag(), "", 0L);
            ItemStack portalPaper = JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_BLOCK_SPECIAL, "portal_pair", "空间门", "Portal");
            ItemStack virusPaper = JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_IMMUNITIES, "rule:world_virus", "全局病毒抑制", "World");
            ItemStack lootPaper = JsonTraitPaperItem.createTraitPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, "Iron Golem",
                    ResourceLocation.fromNamespaceAndPath("minecraft", "entities/iron_golem"));

            ItemStack[] traitRotation = new ItemStack[]{
                    waterPaper, lavaPaper, slimePaper, gravPaper, unbreakPaper,
                    fireResPaper, fuelPaper, alwaysEatPaper, pearlPaper, uiPaper,
                    portalPaper, virusPaper, lootPaper
            };
            for (int i = 1; i < peers.size(); i++) {
                ServerPlayer target = peers.get(i);
                ItemStack first = traitRotation[(i - 1) % traitRotation.length].copy();
                ItemStack second = traitRotation[(i + 3) % traitRotation.length].copy();
                first.interactLivingEntity(caster, target, InteractionHand.MAIN_HAND);
                second.interactLivingEntity(caster, target, InteractionHand.MAIN_HAND);
            }

            // Ensure peer 1 = water liquid, peer 2 = lava liquid, peer 3 = third-party carrier
            ServerPlayer waterPeer = peers.get(1);
            ServerPlayer lavaPeer = peers.get(2);
            ServerPlayer thirdCarrier = peers.get(3);
            var wCap = SeveredCapabilityProvider.get(waterPeer).orElseThrow();
            wCap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL, ISeveredCapability.PERMANENT_DURATION);
            wCap.addBorrowedBlockSpecial("fluid_flow_water", "minecraft:water");
            wCap.setLiquidSolidifyTicks(0);

            var lCap = SeveredCapabilityProvider.get(lavaPeer).orElseThrow();
            lCap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL, ISeveredCapability.PERMANENT_DURATION);
            lCap.addBorrowedBlockSpecial("fluid_flow_lava", "minecraft:lava");
            lCap.setLiquidSolidifyTicks(0);

            // Water-player & lava-player collision triggers solidification and blocks bucketing while solidified
            lavaPeer.moveTo(waterPeer.getX(), waterPeer.getY(), waterPeer.getZ());
            waterPeer.tickCount = 4 - (waterPeer.getId() % 4);
            // Force phaseTick % 4 == 0 by directly driving LivingTickEvent over 4 ticks
            for (int step = 0; step < 4; step++) {
                waterPeer.tickCount++;
                MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(waterPeer));
            }
            // Directly invoke server-level liquid contact simulation at colliding coordinates if needed
            h.assertTrue(LivingLiquefactionHandler.isActivelyLiquefied(waterPeer),
                    "Water peer must remain actively liquefied");
            if (lCap.getLiquidSolidifyTicks() > 0) {
                h.assertFalse(LivingLiquefactionHandler.canScoopEntity(lavaPeer, caster),
                        "Solidified lava peer must not be scoopable while solidified");
            }
            // Move lavaPeer aside before stress loop so waterPeer can be scooped cleanly
            lavaPeer.moveTo(origin.getX() + 10.5, origin.getY(), origin.getZ() + 10.5);

            // Scoop waterPeer into a bucket, hand off to thirdCarrier, tick captivity, then pour out
            ItemStack playerBucket = LivingLiquefactionHandler.tryScoopLiquefiedPlayer(level, waterPeer, caster);
            h.assertTrue(LivingLiquefactionHandler.isLiquidPlayerBucket(playerBucket),
                    "Must scoop active water peer into liquid player bucket");
            UUID bucketToken = LivingLiquefactionHandler.extractLiquidPlayerToken(playerBucket);
            h.assertTrue(bucketToken != null
                            && PlayerBlockCaptivityManager.isPlayerBucketed(waterPeer)
                            && !PlayerBlockCaptivityManager.canStruggleFree(PlayerBlockCaptivityManager.getRecord(waterPeer.getUUID())),
                    "Bucketed water peer must be locked and unable to struggle free");
            thirdCarrier.getInventory().setItem(0, playerBucket);
            PlayerBlockCaptivityManager.onTokenPickedUpByPlayer(bucketToken, thirdCarrier);

            long totalNs = 0L;
            long maxNs = 0L;
            final int ticks = 100;
            for (int t = 0; t < ticks; t++) {
                long t0 = System.nanoTime();
                for (ServerPlayer sp : peers) {
                    sp.tickCount++;
                    MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(sp));
                    if (t == 50) {
                        MinecraftForge.EVENT_BUS.post(new LivingFallEvent(sp, 6.0f, 1.0f));
                    }
                }
                for (Mob m : mobs) {
                    if (m.isAlive()) {
                        m.tickCount++;
                        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(m));
                    }
                }
                PlayerBlockCaptivityManager.tickAll(level.getServer());
                long dt = System.nanoTime() - t0;
                totalNs += dt;
                if (dt > maxNs) {
                    maxNs = dt;
                }
            }

            boolean poured = LivingLiquefactionHandler.tryPourLiquefiedPlayer(
                    level, playerBucket, Vec3.atBottomCenterOf(origin.offset(1, 0, 1)).add(0, 0.05, 0), thirdCarrier);
            thirdCarrier.getInventory().setItem(0, ItemStack.EMPTY);
            h.assertTrue(poured && !PlayerBlockCaptivityManager.isPlayerCaptive(waterPeer),
                    "Pouring bucketed liquid player after 100 stress ticks must release cleanly");

            for (ServerPlayer sp : peers) {
                h.assertTrue(Double.isFinite(sp.getX()) && Double.isFinite(sp.getY()) && Double.isFinite(sp.getZ())
                                && Float.isFinite(sp.getHealth()),
                        "Peer coordinates and health must stay finite under stress");
            }

            double avgMs = (totalNs / 1_000_000.0) / ticks;
            double maxMs = maxNs / 1_000_000.0;
            AboveTheMemeMod.LOGGER.info(String.format(Locale.ROOT,
                    "MP_STRESS_METRIC test=traits_liquid peers=%d mobs=%d ticks=%d avgTickMs=%.3f maxTickMs=%.3f totalMs=%.2f",
                    peers.size(), mobs.size(), ticks, avgMs, maxMs, totalNs / 1_000_000.0));
            h.assertTrue(avgMs < 50.0, "Traits+liquefaction stress avgTickMs must stay < 50ms, got=" + avgMs);

            h.succeed();
        } finally {
            cleanupEntities(mobs);
            for (ServerPlayer sp : peers) {
                resetPlayerConceptState(level, sp);
            }
        }
    }

    @GameTest(template = "arena", batch = "mp_stress_captivity", timeoutTicks = 300)
    public static void multiplayerCaptivityChurnAndLogoutStress(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(2, 2, 2));
        List<ServerPlayer> captors = new ArrayList<>();
        List<ServerPlayer> victims = new ArrayList<>();
        List<ItemEntity> spawnedItems = new ArrayList<>();
        try {
            for (int i = 0; i < 6; i++) {
                captors.add(makePeer(level, "MpCaptor" + i, origin.offset(i * 2, 0, 0)));
                victims.add(makePeer(level, "MpVictim" + i, origin.offset(i * 2, 0, 4)));
            }

            long startNs = System.nanoTime();
            long maxStepNs = 0L;
            int stepCount = 0;

            for (int round = 0; round < 3; round++) {
                for (int i = 0; i < 6; i++) {
                    ServerPlayer captor = captors.get(i);
                    ServerPlayer victim = victims.get(i);
                    UUID token = UUID.randomUUID();

                    if (i % 2 == 0) {
                        ItemStack blockItem = new ItemStack(ModItems.MINED_ENTITY_BLOCK.get());
                        blockItem.getOrCreateTag().putUUID(PlayerBlockCaptivityManager.TAG_CAPTURED_TOKEN, token);
                        ItemEntity ie = new ItemEntity(level, victim.getX(), victim.getY() + 0.2, victim.getZ(), blockItem);
                        level.addFreshEntity(ie);
                        spawnedItems.add(ie);
                        PlayerBlockCaptivityManager.beginCaptivity(level, victim, captor, ie, token, "minecraft:stone");
                        h.assertTrue(PlayerBlockCaptivityManager.isPlayerBlockified(victim),
                                "Victim must enter block captivity on round " + round);

                        // Carrier pickup -> re-drop churn
                        PlayerBlockCaptivityManager.onTokenPickedUpByPlayer(token, captor);
                        h.assertTrue(!PlayerBlockCaptivityManager.canStruggleFree(
                                PlayerBlockCaptivityManager.getRecord(victim.getUUID())),
                                "Carried blockified player must not struggle free");
                        PlayerBlockCaptivityManager.onTokenJoinedAsItemEntity(level, ie, token);
                    } else {
                        var vCap = SeveredCapabilityProvider.get(victim).orElseThrow();
                        vCap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL, ISeveredCapability.PERMANENT_DURATION);
                        vCap.addBorrowedBlockSpecial("fluid_flow_water", "minecraft:water");
                        vCap.setLiquidSolidifyTicks(0);

                        ItemStack bucket = LivingLiquefactionHandler.tryScoopLiquefiedPlayer(level, victim, captor);
                        h.assertTrue(LivingLiquefactionHandler.isLiquidPlayerBucket(bucket),
                                "Bucket captivity must create player bucket on round " + round);
                        captor.getInventory().setItem(0, bucket);
                        UUID bToken = LivingLiquefactionHandler.extractLiquidPlayerToken(bucket);
                        PlayerBlockCaptivityManager.onTokenPickedUpByPlayer(bToken, captors.get((i + 1) % 6));
                        captor.getInventory().setItem(0, ItemStack.EMPTY);
                        captors.get((i + 1) % 6).getInventory().setItem(0, bucket);
                    }
                }

                // Abrupt logout of victim 0 and carrier captor 2 (carrying victim 1)
                MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(victims.get(0)));
                MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(captors.get(2)));
                h.assertFalse(PlayerBlockCaptivityManager.isPlayerCaptive(victims.get(0)),
                        "Logged-out victim must release cleanly");
                h.assertFalse(PlayerBlockCaptivityManager.isPlayerCaptive(victims.get(1)),
                        "Carrier logout must release carried bucketed victim cleanly");

                // Discard all item entities + clear carrier inventories and tick past MISSING_RELEASE_TICKS (40)
                cleanupEntities(spawnedItems);
                spawnedItems.clear();
                for (ServerPlayer c : captors) {
                    c.getInventory().clearContent();
                }
                for (int t = 0; t < PlayerBlockCaptivityManager.MISSING_RELEASE_TICKS + 12; t++) {
                    long t0 = System.nanoTime();
                    MinecraftForge.EVENT_BUS.post(new TickEvent.ServerTickEvent(
                            TickEvent.Phase.END, () -> true, level.getServer()));
                    long dt = System.nanoTime() - t0;
                    if (dt > maxStepNs) {
                        maxStepNs = dt;
                    }
                    stepCount++;
                }

                for (ServerPlayer victim : victims) {
                    h.assertFalse(PlayerBlockCaptivityManager.isPlayerCaptive(victim),
                            "Missing-host anti-softlock watchdog must release victim=" + victim.getName().getString());
                    var cap = SeveredCapabilityProvider.get(victim).orElseThrow();
                    h.assertFalse(cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_MINED_AS_BLOCK)
                                    || cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_BUCKETED_LIQUID)
                                    || cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_CAPTIVE_LOCKED),
                            "Released victim must have zero leftover captivity capability keys");
                }
            }

            double totalMs = (System.nanoTime() - startNs) / 1_000_000.0;
            double avgMs = totalMs / Math.max(1, stepCount);
            double maxMs = maxStepNs / 1_000_000.0;
            AboveTheMemeMod.LOGGER.info(String.format(Locale.ROOT,
                    "MP_STRESS_METRIC test=captivity_churn peers=%d ticks=%d avgTickMs=%.3f maxTickMs=%.3f totalMs=%.2f",
                    captors.size() + victims.size(), stepCount, avgMs, maxMs, totalMs));
            h.assertTrue(avgMs < 50.0, "Captivity churn stress avgTickMs must stay < 50ms, got=" + avgMs);

            h.succeed();
        } finally {
            cleanupEntities(spawnedItems);
            for (ServerPlayer sp : captors) {
                resetPlayerConceptState(level, sp);
            }
            for (ServerPlayer sp : victims) {
                resetPlayerConceptState(level, sp);
            }
        }
    }

    @GameTest(template = "arena", batch = "mp_stress_desktop", timeoutTicks = 300)
    public static void multiplayerSharedDesktopRoomFloodStress(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(2, 2, 2));
        List<ServerPlayer> hosts = new ArrayList<>();
        List<ServerPlayer> visitors = new ArrayList<>();
        try {
            for (int r = 0; r < 4; r++) {
                ServerPlayer host = makePeer(level, "MpDeskHost" + r, origin.offset(r * 3, 0, 0));
                SeveredCapabilityProvider.get(host).ifPresent(c -> c.setDesktopWalkTicks(400));
                hosts.add(host);
                SharedDesktopRoomManager.joinRoom(host, host, null);

                for (int v = 0; v < 4; v++) {
                    ServerPlayer visitor = makePeer(level, "MpDeskVisitor" + r + "_" + v, origin.offset(r * 3, 0, 2 + v * 2));
                    SeveredCapabilityProvider.get(visitor).ifPresent(c -> c.setDesktopWalkTicks(400));
                    visitors.add(visitor);
                    SharedDesktopRoomManager.joinRoom(visitor, host, null);
                }
                h.assertTrue(SharedDesktopRoomManager.getRemoteVisitorCount(host.getUUID()) == 4,
                        "Each desktop room must track all 4 remote visitors");
            }

            long startNs = System.nanoTime();
            long maxOpNs = 0L;

            // Spoofed layout/snapshot relays from visitors must be rejected
            DesktopLayoutSyncPacket junkLayout = new DesktopLayoutSyncPacket(Float.NaN, true,
                    List.of(new DesktopLayoutSyncPacket.WindowRect(-2f, 5f, Float.NaN, 10f, "VeryLongLabel".repeat(6))));
            byte[] chunkData = new byte[8192];
            for (int i = 0; i < chunkData.length; i++) {
                chunkData[i] = (byte) (i & 0x7F);
            }
            for (ServerPlayer v : visitors) {
                h.assertFalse(SharedDesktopRoomManager.relayLayout(v, junkLayout),
                        "Visitor spoofed relayLayout must be rejected");
                h.assertFalse(SharedDesktopRoomManager.relaySnapshotChunk(v,
                        new DesktopSnapshotChunkPacket(1, 0, 1, chunkData)),
                        "Visitor spoofed relaySnapshotChunk must be rejected");
            }

            // Hosts relay sanitized layout + out-of-order / duplicate / boundary snapshot chunks
            for (int r = 0; r < hosts.size(); r++) {
                ServerPlayer host = hosts.get(r);
                long t0 = System.nanoTime();
                List<DesktopLayoutSyncPacket.WindowRect> windows = new ArrayList<>();
                for (int w = 0; w < 20; w++) {
                    windows.add(new DesktopLayoutSyncPacket.WindowRect(
                            0.1f, 0.8f, 0.1f, 0.7f, "AppWindow#" + w + "_" + "窗".repeat(20)));
                }
                boolean layoutOk = SharedDesktopRoomManager.relayLayout(
                        host, new DesktopLayoutSyncPacket(Float.NaN, false, windows));
                h.assertTrue(layoutOk, "Host relayLayout must succeed");

                int frameId = 500 + r;
                int totalChunks = 10;
                // Out of order: even chunks then odd chunks, plus duplicate & bad indices
                for (int idx = 0; idx < totalChunks; idx += 2) {
                    h.assertTrue(SharedDesktopRoomManager.relaySnapshotChunk(host,
                            new DesktopSnapshotChunkPacket(frameId, idx, totalChunks, chunkData)),
                            "Even snapshot chunk must relay");
                }
                h.assertFalse(SharedDesktopRoomManager.relaySnapshotChunk(host,
                        new DesktopSnapshotChunkPacket(frameId, 0, totalChunks, chunkData)),
                        "Duplicate chunk index must be deduplicated");
                h.assertFalse(SharedDesktopRoomManager.relaySnapshotChunk(host,
                        new DesktopSnapshotChunkPacket(frameId, -1, totalChunks, chunkData)),
                        "Negative chunk index must be rejected");
                for (int idx = 1; idx < totalChunks; idx += 2) {
                    h.assertTrue(SharedDesktopRoomManager.relaySnapshotChunk(host,
                            new DesktopSnapshotChunkPacket(frameId, idx, totalChunks, chunkData)),
                            "Odd snapshot chunk must relay");
                }
                h.assertTrue(SharedDesktopRoomManager.hasCachedSnapshotForHost(host.getUUID()),
                        "Completed 10-chunk frame must assemble into room snapshot cache");
                long dt = System.nanoTime() - t0;
                if (dt > maxOpNs) {
                    maxOpNs = dt;
                }
            }

            // Flood peer states with NaN/out-of-bounds values across all 20 peers
            for (int tick = 0; tick < 25; tick++) {
                for (ServerPlayer v : visitors) {
                    SharedDesktopRoomManager.relayPeerState(v, new DesktopPeerSyncPacket(
                            v.getUUID(), v.getName().getString(), false,
                            Float.NaN, Float.POSITIVE_INFINITY, -50f, 50f, (tick & 1) == 0, true, Float.NaN));
                }
            }

            // Rapid leave + host logout + visitor logout cleanup verification
            for (int r = 0; r < hosts.size(); r++) {
                ServerPlayer host = hosts.get(r);
                if (r % 2 == 0) {
                    MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(host));
                } else {
                    for (int v = 0; v < 4; v++) {
                        SharedDesktopRoomManager.leaveRoom(visitors.get(r * 4 + v), level.getServer());
                    }
                    SharedDesktopRoomManager.leaveRoom(host, level.getServer());
                }
                h.assertTrue(SharedDesktopRoomManager.getRoomHost(host.getUUID()) == null
                                && SharedDesktopRoomManager.getRemoteVisitorCount(host.getUUID()) == 0
                                && !SharedDesktopRoomManager.hasCachedSnapshotForHost(host.getUUID()),
                        "Room and snapshot cache must clear completely after host/visitors leave");
            }
            for (ServerPlayer v : visitors) {
                h.assertTrue(SharedDesktopRoomManager.getRoomHost(v.getUUID()) == null,
                        "Visitor mapping must be cleared after logout/leave");
            }

            double totalMs = (System.nanoTime() - startNs) / 1_000_000.0;
            AboveTheMemeMod.LOGGER.info(String.format(Locale.ROOT,
                    "MP_STRESS_METRIC test=shared_desktop peers=%d rooms=%d avgBatchMs=%.3f maxOpMs=%.3f totalMs=%.2f",
                    hosts.size() + visitors.size(), hosts.size(), totalMs / hosts.size(), maxOpNs / 1_000_000.0, totalMs));

            h.succeed();
        } finally {
            for (ServerPlayer sp : visitors) {
                SharedDesktopRoomManager.leaveRoom(sp, level.getServer());
                resetPlayerConceptState(level, sp);
            }
            for (ServerPlayer sp : hosts) {
                SharedDesktopRoomManager.onHostLoggedOut(sp);
                SharedDesktopRoomManager.leaveRoom(sp, level.getServer());
                resetPlayerConceptState(level, sp);
            }
        }
    }

    @GameTest(template = "arena", batch = "mp_stress_author", timeoutTicks = 300)
    public static void multiplayerAuthorBrushAndVoidPrisonStress(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(2, 2, 2));
        VoidPrisonManager.clearRuntime();
        CalligraphyDeathLedger.clearRuntime();
        AuthorElementalSpellManager.clearAll();
        AuthorCalligraphyManager.clearAll();
        StoryDirectorScheduler.clearAllStories();

        List<ServerPlayer> casters = new ArrayList<>();
        List<ServerPlayer> prisoners = new ArrayList<>();
        List<Mob> targets = new ArrayList<>();
        List<Arrow> arrows = new ArrayList<>();
        try {
            for (int i = 0; i < 8; i++) {
                ServerPlayer c = makePeer(level, "MpAuthorCaster" + i, origin.offset(i * 2, 0, 0));
                c.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.AUTHOR_BRUSH.get()));
                casters.add(c);
            }
            for (int i = 0; i < 4; i++) {
                prisoners.add(makePeer(level, "MpVoidPrisoner" + i, origin.offset(2 + i * 3, 0, 6)));
            }
            for (int i = 0; i < 12; i++) {
                Zombie z = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 3 + (i % 6) * 2, 2, 10 + (i / 6) * 2);
                z.setHealth(z.getMaxHealth());
                targets.add(z);
            }

            // Record 30 deaths in ledger for LIFE stress
            for (int i = 0; i < 30; i++) {
                Zombie dead = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 8 + (i % 4), 2, 8);
                dead.setCustomName(net.minecraft.network.chat.Component.literal("StressRevive#" + i));
                CalligraphyDeathLedger.recordDeath(level, dead, System.currentTimeMillis());
                dead.discard();
            }

            // Imprison 4 players concurrently and hammer escape vectors
            for (int i = 0; i < prisoners.size(); i++) {
                ServerPlayer p = prisoners.get(i);
                ServerPlayer c = casters.get(i);
                h.assertTrue(VoidPrisonManager.imprison(level, c, p, 1000L + i),
                        "VoidPrison must imprison concurrent player #" + i);
                double farX = origin.getX() + 120.0;
                p.teleportTo(level, farX, origin.getY() + 10.0, origin.getZ() + 100.0, 0f, 0f);
                h.assertTrue(p.position().distanceTo(Vec3.atBottomCenterOf(origin.offset(2 + i * 3, 0, 6))) < 12.0,
                        "teleportTo escape must be blocked");
                h.assertFalse(p.randomTeleport(farX, origin.getY(), origin.getZ() + 80.0, false),
                        "randomTeleport must be blocked");

                ThrownEnderpearl pearl = new ThrownEnderpearl(level, p);
                var pearlEv = new EntityTeleportEvent.EnderPearl(
                        p, farX, origin.getY(), origin.getZ() + 80.0, pearl, 5.0f,
                        BlockHitResult.miss(new Vec3(farX, origin.getY(), origin.getZ() + 80.0),
                                net.minecraft.core.Direction.UP, BlockPos.containing(farX, origin.getY(), origin.getZ() + 80.0)));
                MinecraftForge.EVENT_BUS.post(pearlEv);
                h.assertTrue(pearlEv.isCanceled(), "EnderPearl escape must be canceled");
                pearl.discard();

                var cmdEv = new EntityTeleportEvent.TeleportCommand(p, farX, origin.getY(), origin.getZ() + 80.0);
                MinecraftForge.EVENT_BUS.post(cmdEv);
                h.assertTrue(cmdEv.isCanceled(), "/tp TeleportCommand escape must be canceled");

                Arrow outsideArrow = new Arrow(level, p);
                outsideArrow.setPos(p.getX() + 40.0, p.getY() + 1.0, p.getZ() + 40.0);
                boolean outsideSpawned = level.addFreshEntity(outsideArrow);
                h.assertFalse(outsideSpawned, "Arrow owned by imprisoned player must be blocked from spawning outside cube");
                outsideArrow.discard();

                Arrow arrow = new Arrow(level, p);
                arrow.setPos(p.getX(), p.getY() + 1.0, p.getZ());
                h.assertTrue(level.addFreshEntity(arrow), "Arrow spawned inside cube must add cleanly");
                arrow.setPos(p.getX() + 25.0, p.getY() + 1.0, p.getZ() + 25.0);
                arrows.add(arrow);
            }

            // Concurrent multi-caster calligraphy casts across elemental + spatial/sky-tear systems
            AuthorCalligraphySpell[] spells = new AuthorCalligraphySpell[]{
                    AuthorCalligraphySpell.WIND,
                    AuthorCalligraphySpell.FIRE,
                    AuthorCalligraphySpell.LIGHTNING,
                    AuthorCalligraphySpell.DEATH,
                    AuthorCalligraphySpell.WATER,
                    AuthorCalligraphySpell.LIFE,
                    AuthorCalligraphySpell.BANISH,
                    AuthorCalligraphySpell.DEATH
            };
            for (int i = 0; i < casters.size(); i++) {
                ServerPlayer c = casters.get(i);
                LivingEntity target = targets.get(i);
                if (spells[i] == AuthorCalligraphySpell.LIFE) {
                    c.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(origin.offset(8, 0, 8)));
                    AuthorCalligraphyManager.startCalligraphyCast(c, InteractionHand.MAIN_HAND, spells[i]);
                } else {
                    c.lookAt(EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
                    AuthorCalligraphyManager.startCalligraphyCast(c, InteractionHand.MAIN_HAND, spells[i], target);
                }
                SpaceTimeSeverHandler.addSkyTear(level, c.position(), (i & 1) == 0);
                SpaceTimeSeverHandler.addSilenceZone(level, target.position());
            }
            StoryDirectorScheduler.enqueueStory(casters.get(0), "以后两个泥土可以合成钻石");

            long totalNs = 0L;
            long maxNs = 0L;
            final int ticks = 100;
            MinecraftServer server = level.getServer();
            for (int t = 0; t < ticks; t++) {
                long t0 = System.nanoTime();
                AuthorCalligraphyManager.tickServer(server);
                AuthorElementalSpellManager.tickServer(server);
                AbyssalOceanManager.tickServer(server);
                VoidPrisonManager.tickPrisons(server);
                SpaceTimeSeverHandler.tickZones(server);
                StoryDirectorScheduler.tickStoriesForTest(server, 1);
                long dt = System.nanoTime() - t0;
                totalNs += dt;
                if (dt > maxNs) {
                    maxNs = dt;
                }
            }

            // Respawn & logout while imprisoned must not crash and must retain prison until explicitly released
            ServerPlayer p0 = prisoners.get(0);
            p0.setPos(origin.getX() + 100.0, origin.getY() + 15.0, origin.getZ() + 100.0);
            MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(p0, false));
            h.assertTrue(VoidPrisonManager.isImprisoned(p0.getUUID())
                            && p0.position().distanceTo(Vec3.atBottomCenterOf(origin.offset(2, 0, 6))) < 12.0,
                    "PlayerRespawnEvent must pull imprisoned player back inside cube");
            MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(p0));

            for (Arrow arrow : arrows) {
                h.assertTrue(!arrow.isAlive() || arrow.isRemoved(),
                        "Outbound arrows from imprisoned players must be destroyed");
            }
            AuthorRollbackManager.undoRegion(level, origin.offset(6, 0, 8), 16, 120, casters.get(0));

            double avgMs = (totalNs / 1_000_000.0) / ticks;
            double maxMs = maxNs / 1_000_000.0;
            AboveTheMemeMod.LOGGER.info(String.format(Locale.ROOT,
                    "MP_STRESS_METRIC test=author_prison casters=%d prisoners=%d targets=%d ticks=%d avgTickMs=%.3f maxTickMs=%.3f totalMs=%.2f",
                    casters.size(), prisoners.size(), targets.size(), ticks, avgMs, maxMs, totalNs / 1_000_000.0));
            h.assertTrue(avgMs < 50.0, "AuthorBrush+VoidPrison stress avgTickMs must stay < 50ms, got=" + avgMs);

            h.succeed();
        } finally {
            cleanupEntities(arrows);
            cleanupEntities(targets);
            for (Entity extra : level.getEntities(casters.get(0),
                    new net.minecraft.world.phys.AABB(origin).inflate(48.0),
                    e -> !(e instanceof net.minecraft.world.entity.player.Player))) {
                extra.discard();
            }
            AuthorCalligraphyManager.clearAll();
            AuthorElementalSpellManager.clearAll();
            AuthorRollbackManager.clearAll();
            VoidPrisonManager.clearRuntime();
            CalligraphyDeathLedger.clearRuntime();
            StoryDirectorScheduler.clearAllStories();
            com.abovethememe.world.AuthorManuscriptWorldData.get(level.getServer()).resetAllForTests();
            for (ServerPlayer sp : casters) {
                resetPlayerConceptState(level, sp);
            }
            for (ServerPlayer sp : prisoners) {
                resetPlayerConceptState(level, sp);
            }
        }
    }

    @GameTest(template = "arena", batch = "mp_stress_anomalies", timeoutTicks = 300)
    public static void multiplayerAnomaliesAndWorldRulesStress(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(2, 2, 2));
        boolean prevExemptFake = ServerConfig.EXEMPT_FAKE_PLAYERS.get();
        List<ServerPlayer> peers = new ArrayList<>();
        List<Mob> mobs = new ArrayList<>();
        List<BlockPos> modifiedBlocks = new ArrayList<>();
        try {
            ServerConfig.EXEMPT_FAKE_PLAYERS.set(false);
            for (int i = 0; i < 12; i++) {
                peers.add(makePeer(level, "MpAnomPeer" + i, origin.offset((i % 4) * 2, 0, (i / 4) * 2)));
            }
            for (int i = 0; i < 20; i++) {
                Zombie z = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 3 + (i % 5) * 2, 2, 9 + (i / 5) * 2);
                mobs.add(z);
            }

            for (int i = 0; i < peers.size(); i++) {
                ServerPlayer sp = peers.get(i);
                KindnessManager.infectEntity(sp, null, true);
                MadubiaoManager.attachBadgeToEntity(sp, true);
                BitterPotatoManager.afflictEntity(level, sp, 0.35f);
            }
            for (int i = 0; i < mobs.size(); i++) {
                Mob mob = mobs.get(i);
                KindnessManager.infectEntity(mob, null, true);
                MadubiaoManager.attachBadgeToEntity(mob, true);
                BitterPotatoManager.afflictEntity(level, mob, 0.45f);
            }

            for (int bx = 0; bx < 8; bx++) {
                for (int bz = 0; bz < 8; bz++) {
                    BlockPos bp = origin.offset(bx, -1, bz);
                    level.setBlock(bp, Blocks.STONE.defaultBlockState(), 3);
                    BlockMechanicManager.setBlockFlag(level, bp, BlockMechanicManager.BLOCK_BOUNCE);
                    modifiedBlocks.add(bp);
                }
            }

            WorldConceptSavedData wsd = WorldConceptSavedData.get(level.getServer());
            String dimStr = level.dimension().location().toString();
            for (int i = 0; i < 4; i++) {
                wsd.addTimeStopZone(level.getServer(), new WorldConceptSavedData.TimeStopZone(
                        "stress_ts_" + i, dimStr,
                        origin.getX() + i * 4.0, origin.getY() + 1.0, origin.getZ() + 4.0,
                        4.0f, 120, peers.get(i).getUUID(), null));
            }

            long totalNs = 0L;
            long maxNs = 0L;
            final int ticks = 80;
            for (int t = 0; t < ticks; t++) {
                long t0 = System.nanoTime();
                for (ServerPlayer sp : peers) {
                    sp.tickCount++;
                    MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(sp));
                }
                for (Mob mob : mobs) {
                    if (mob.isAlive()) {
                        mob.tickCount++;
                        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(mob));
                    }
                }
                MinecraftForge.EVENT_BUS.post(new TickEvent.ServerTickEvent(
                        TickEvent.Phase.END, () -> true, level.getServer()));
                if (t == 40) {
                    for (int i = 0; i < 4; i++) {
                        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(peers.get(i)));
                    }
                }
                long dt = System.nanoTime() - t0;
                totalNs += dt;
                if (dt > maxNs) {
                    maxNs = dt;
                }
            }

            for (ServerPlayer sp : peers) {
                KindnessManager.cureKindness(level, sp);
                MadubiaoManager.cureAndReverse(level, sp);
                BitterPotatoManager.cureMelancholy(level, sp);
                h.assertFalse(KindnessCapabilityProvider.get(sp).map(c -> c.isInfected()).orElse(false),
                        "Kindness cure must clean player state");
                h.assertFalse(MadubiaoCapabilityProvider.get(sp).map(c -> c.hasBadge()).orElse(false),
                        "Madubiao cure must clean player badge");
                h.assertFalse(BitterMelancholyCapabilityProvider.get(sp).map(c -> c.isAfflicted()).orElse(false),
                        "BitterPotato cure must clean player affliction");
            }

            double avgMs = (totalNs / 1_000_000.0) / ticks;
            double maxMs = maxNs / 1_000_000.0;
            AboveTheMemeMod.LOGGER.info(String.format(Locale.ROOT,
                    "MP_STRESS_METRIC test=anomalies_world peers=%d mobs=%d blocks=%d ticks=%d avgTickMs=%.3f maxTickMs=%.3f totalMs=%.2f",
                    peers.size(), mobs.size(), modifiedBlocks.size(), ticks, avgMs, maxMs, totalNs / 1_000_000.0));
            h.assertTrue(avgMs < 50.0, "Anomalies+world rules stress avgTickMs must stay < 50ms, got=" + avgMs);

            h.succeed();
        } finally {
            ServerConfig.EXEMPT_FAKE_PLAYERS.set(prevExemptFake);
            WorldConceptSavedData.get(level.getServer()).getTimeStopZones().clear();
            for (BlockPos bp : modifiedBlocks) {
                BlockMechanicManager.clearBlockMask(level, bp);
            }
            cleanupEntities(mobs);
            for (ServerPlayer sp : peers) {
                KindnessManager.cureKindness(level, sp);
                MadubiaoManager.cureAndReverse(level, sp);
                BitterPotatoManager.cureMelancholy(level, sp);
                resetPlayerConceptState(level, sp);
            }
        }
    }

    @GameTest(template = "arena", batch = "mp_stress_universal_adapt", timeoutTicks = 300)
    public static void multiplayerUniversalAllModAdaptStressTest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(2, 2, 2));
        List<ServerPlayer> peers = new ArrayList<>();
        List<Mob> mobs = new ArrayList<>();
        Mob storm = null;
        try {
            for (int i = 0; i < 12; i++) {
                ServerPlayer peer = makePeer(level, "MpUniPeer" + i, origin.offset(i % 4 * 2, 0, (i / 4) * 2));
                peer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                peers.add(peer);
            }

            // Spawn 18 mixed vanilla+modded mobs across loaded compat mods + Phase 5 Wither Storm in ticking sky
            for (int i = 0; i < 10; i++) {
                Mob z = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 3 + (i % 5) * 2, 2, 7 + (i / 5) * 2);
                z.setHealth(z.getMaxHealth());
                z.getPersistentData().putInt("StressManaFlux", 8 + i);
                z.getPersistentData().putInt("StressRage", 6 + i);
                CompoundTag nested = new CompoundTag();
                nested.putInt("FrostCarapace", 4 + i);
                z.getPersistentData().put("StressNested", nested);
                mobs.add(z);
            }
            String[] modNamespaces = {"cataclysm", "legendary_monsters", "iceandfire", "witherstormmod",
                    "spore", "sculkhorde", "phayriosisreborn", "alexsmobs", "celestisynth"};
            List<String> discoveredSkillSpecs = new ArrayList<>(List.of(
                    "wither_storm_flaming_skull|witherstormmod:flaming_wither_skull|凋灵风暴·烈焰凋灵之首齐射",
                    "wither_storm_tractor|witherstormmod:wither_storm|凋灵风暴·牵引光束",
                    "wither_storm_devour|witherstormmod:wither_storm|凋灵风暴·方块簇吞噬轰击"
            ));
            // Check the known living helper independently of registry iteration order.
            if (net.minecraftforge.fml.ModList.get().isLoaded("spore")) {
                var grieferType = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES
                        .getValue(ResourceLocation.fromNamespaceAndPath("spore", "griefer"));
                Entity probe = grieferType == null ? null : grieferType.create(level);
                try {
                    h.assertTrue(probe instanceof Mob, "Spore Griefer probe must be a mob");
                    var scent = ResourceLocation.fromNamespaceAndPath("spore", "scent");
                    h.assertTrue(!RealModVfxSkillEngine.discoverAttackEntitiesFor((Mob) probe).contains(scent),
                            "Living MISC helper spore:scent must not be exposed as a castable attack");
                } finally {
                    if (probe != null) probe.discard();
                }
            }
            int addedModMobs = 0;
            for (String ns : modNamespaces) {
                for (EntityType<?> t : net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValues()) {
                    ResourceLocation k = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(t);
                    if (k == null || !ns.equals(k.getNamespace())
                            || t.getCategory() == net.minecraft.world.entity.MobCategory.MISC
                            || "witherstormmod:wither_storm".equals(k.toString())) {
                        continue;
                    }
                    try {
                        Entity e = t.create(level);
                        if (e instanceof Mob m && RealModVfxSkillEngine.hasAutoModVfx(m)) {
                            int idx = addedModMobs++;
                            m.moveTo(origin.getX() + 3.5 + (idx % 4) * 2.0, origin.getY(), origin.getZ() + 10.5 + (idx / 4) * 2.0);
                            m.setNoAi(true);
                            level.addFreshEntity(m);
                            mobs.add(m);
                            String spec = NativeMobMechanicEngine.detectNativeActiveSkill(m);
                            if (!spec.isEmpty()) {
                                discoveredSkillSpecs.add(spec);
                            }
                            break;
                        } else if (e != null) {
                            e.discard();
                        }
                    } catch (Throwable ignored) {
                    }
                    if (addedModMobs >= 8) {
                        break;
                    }
                }
            }

            EntityType<?> wsType = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES
                    .getValue(ResourceLocation.fromNamespaceAndPath("witherstormmod", "wither_storm"));
            if (wsType != null) {
                storm = (Mob) wsType.create(level);
                if (storm != null) {
                    storm.moveTo(origin.getX() + 0.5, origin.getY() + 48.0, origin.getZ() + 0.5);
                    storm.setPersistenceRequired();
                    level.addFreshEntity(storm);
                    try {
                        storm.getClass().getMethod("setPhase", int.class).invoke(storm, 5);
                    } catch (Throwable ignored) {
                    }
                }
            }

            final Mob stormRef = storm;
            EntityType<?> clusterType = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES
                    .getValue(ResourceLocation.tryBuild("witherstormmod", "block_cluster"));
            EntityType<?> segmentType = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES
                    .getValue(ResourceLocation.tryBuild("witherstormmod", "wither_storm_segment"));

            final int ticks = 100;
            long totalNs = 0L;
            long maxNs = 0L;
            int skillsCast = 0;
            int nbtOps = 0;
            ItemStack stressSword = new ItemStack(Items.DIAMOND_SWORD);

            for (int tick = 0; tick < ticks; tick++) {
                long t0 = System.nanoTime();

                // A. Multi-peer modded skill discovery & casting every 5 ticks
                if (tick % 5 == 0) {
                    for (int p = 0; p < 4; p++) {
                        ServerPlayer caster = peers.get((tick + p) % peers.size());
                        caster.getPersistentData().remove(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN);
                        Mob probeMob = mobs.get((tick + p) % mobs.size());
                        RealModVfxSkillEngine.discoverAttackEntitiesFor(probeMob);
                        String spec = discoveredSkillSpecs.get((tick / 5 + p) % discoveredSkillSpecs.size());
                        if (spec.startsWith("wither_storm_devour|") || spec.contains("block_cluster")) {
                            caster.setXRot(0.0f);
                            for (BlockPos anchor : new BlockPos[]{caster.blockPosition().below(), probeMob.blockPosition().below()}) {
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
                        if (NativeMobMechanicEngine.castSkillSpec(level, caster, spec)) {
                            skillsCast++;
                        } else {
                            AboveTheMemeMod.LOGGER.warn("MP_STRESS_SKILL_MISS tick={} spec={}", tick, spec);
                        }
                    }
                    // Verify no unstable Wither Storm segment entities leak and prune transient VFX/cluster entities
                    for (Entity nearby : level.getEntitiesOfClass(Entity.class,
                            new net.minecraft.world.phys.AABB(origin).inflate(48.0),
                            e -> !(e instanceof net.minecraft.world.entity.player.Player) && !mobs.contains(e) && e != stormRef)) {
                        if (segmentType != null && nearby.getType() == segmentType) {
                            h.fail("Forbidden unstable Wither Storm segment entity leaked during stress test");
                        }
                        if (clusterType != null && nearby.getType() == clusterType) {
                            nearby.discard();
                            continue;
                        }
                        nearby.discard();
                    }
                }

                // B. Multi-peer universal NBT discovery, severing, player adaptation & item grafting every 4 ticks
                if (tick % 4 == 0) {
                    for (int p = 0; p < 4; p++) {
                        Mob nbtTarget = mobs.get((tick + p) % Math.min(10, mobs.size()));
                        ServerPlayer receiver = peers.get((tick + p) % peers.size());
                        nbtTarget.getPersistentData().putInt("StressManaFlux", 10 + (tick % 10));
                        nbtTarget.getPersistentData().putInt("StressRage", 7 + (tick % 8));
                        CompoundTag nested = new CompoundTag();
                        nested.putInt("FrostCarapace", 5 + (tick % 6));
                        nbtTarget.getPersistentData().put("StressNested", nested);

                        var targetCap = SeveredCapabilityProvider.get(nbtTarget).orElseThrow();
                        targetCap.getSeveredKeys().remove("nbt:StressManaFlux");
                        targetCap.getSeveredKeys().remove("nbt:StressNested.FrostCarapace");

                        var entries = ModMechanicInspector.collectModTraitEntries(nbtTarget, targetCap);
                        h.assertTrue(entries.stream().anyMatch(e -> "StressManaFlux".equals(e.keyId())),
                                "Universal stress NBT collector must find StressManaFlux at tick=" + tick);

                        if (ModMechanicInspector.severModNbtKey(level, nbtTarget, targetCap, "StressManaFlux", receiver)) {
                            nbtOps++;
                        }
                        if (ModMechanicInspector.severModNbtKey(level, nbtTarget, targetCap, "StressNested.FrostCarapace", receiver)) {
                            nbtOps++;
                        }
                        for (int s = 0; s < receiver.getInventory().getContainerSize(); s++) {
                            ItemStack paper = receiver.getInventory().getItem(s);
                            if (paper.getItem() instanceof JsonTraitPaperItem) {
                                JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, receiver, paper);
                                paper.setCount(0);
                                nbtOps++;
                            }
                        }
                    }
                    ItemStack stressPaper = JsonTraitPaperItem.createModNbtPaper("StressManaFlux", 12.0, "StressBoss", null, "stress");
                    ItemStack freshSword = stressSword.copy();
                    if (ConceptItemGrafting.graftTraitOntoItem(freshSword, stressPaper)) {
                        nbtOps++;
                    }
                }

                // C. Concept Knife spatial skills, combat-law severing, appearance capture & giant boss strike
                if (tick % 10 == 0) {
                    for (int p = 0; p < 4; p++) {
                        ServerPlayer peer = peers.get(p);
                        Mob m = mobs.get(p % mobs.size());
                        if (!m.isAlive()) {
                            m.setHealth(m.getMaxHealth());
                        }
                        peer.getPersistentData().remove("abovethememe:cd_freeze");
                        peer.getPersistentData().remove("abovethememe:cd_warp");
                        peer.lookAt(EntityAnchorArgument.Anchor.EYES, m.getEyePosition());
                        ConceptKnifeDispatcher.triggerTimeFreeze(peer);
                        ConceptKnifeDispatcher.triggerSpaceWarp(peer);
                        CompoundTag app = JsonTraitPaperItem.extractSafeAppearanceNbt(peer);
                        h.assertTrue(app.toString().length() <= 16384 && app.contains("abovethememe:player_uuid"),
                                "Player appearance snapshot must stay compact and preserve player_uuid under stress");
                    }
                }
                if (tick == 90 && storm != null && storm.isAlive()) {
                    ServerPlayer reaper = peers.get(0);
                    reaper.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5);
                    reaper.lookAt(EntityAnchorArgument.Anchor.EYES, storm.getBoundingBox().getCenter());
                    LivingEntity giantAim = ConceptKnifeDispatcher.findAimedGiantLiving(level, reaper, 96.0);
                    h.assertTrue(giantAim == storm, "findAimedGiantLiving(96m) must lock Phase 5 Wither Storm under stress");
                    reaper.setShiftKeyDown(true);
                    reaper.getPersistentData().remove("abovethememe:air_slash_cd");
                    ConceptKnifeDispatcher.handleAirLeftClick(reaper);
                    reaper.setShiftKeyDown(false);
                    h.assertTrue(storm.isRemoved() || storm.isDeadOrDying() || storm.getHealth() <= 0.0f,
                            "Shift+LeftClick sky-cleave must erase Phase 5 Wither Storm under stress");
                }

                long dt = System.nanoTime() - t0;
                totalNs += dt;
                if (dt > maxNs) {
                    maxNs = dt;
                }
            }

            double avgMs = (totalNs / 1_000_000.0) / ticks;
            double maxMs = maxNs / 1_000_000.0;
            AboveTheMemeMod.LOGGER.info(String.format(Locale.ROOT,
                    "MP_STRESS_METRIC test=universal_mod_adapt peers=%d mobs=%d skillsCast=%d nbtOps=%d ticks=%d avgTickMs=%.3f maxTickMs=%.3f totalMs=%.2f",
                    peers.size(), mobs.size(), skillsCast, nbtOps, ticks, avgMs, maxMs, totalNs / 1_000_000.0));
            h.assertTrue(avgMs < 50.0, "Universal mod-adapt stress avgTickMs must stay < 50ms, got=" + avgMs);
            h.assertTrue(skillsCast >= 80, "Expected >= 80 universal mod skills cast under stress, got=" + skillsCast);
            h.assertTrue(nbtOps >= 40, "Expected >= 40 universal NBT sever/paste/graft ops under stress, got=" + nbtOps);

            h.succeed();
        } finally {
            if (storm != null && !storm.isRemoved()) {
                try {
                    storm.getClass().getMethod("removeSegments").invoke(storm);
                } catch (Throwable ignored) {
                }
                storm.discard();
            }
            cleanupEntities(mobs);
            for (Entity leftover : level.getEntitiesOfClass(Entity.class,
                    new net.minecraft.world.phys.AABB(origin).inflate(96.0),
                    e -> !(e instanceof net.minecraft.world.entity.player.Player))) {
                leftover.discard();
            }
            for (ServerPlayer sp : peers) {
                resetPlayerConceptState(level, sp);
            }
        }
    }
}
