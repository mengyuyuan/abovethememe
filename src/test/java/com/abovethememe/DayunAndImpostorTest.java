package com.abovethememe;

import com.abovethememe.capability.flat2d.Flat2dCapabilityImpl;
import com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode;
import com.abovethememe.capability.mimicry.MimicryCapabilityImpl;
import com.abovethememe.core.dayun.Flat2dPhysicsHandler;
import com.abovethememe.core.dayun.Flat2dSurfaceMatrix.SurfaceCategory;
import com.abovethememe.core.impostor.ImpostorManager;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.network.Flat2dInputPacket;
import com.abovethememe.network.ImpostorFakeUiPacket;
import com.abovethememe.network.SyncDayunTrailPacket;
import com.abovethememe.network.SyncFlat2dPacket;
import com.abovethememe.world.DayunWorldData;
import com.abovethememe.world.ImpostorWorldData;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DayunAndImpostorTest {

    @Test
    void testFlat2dCapabilityNbtRoundTripAndReset() {
        Flat2dCapabilityImpl src = new Flat2dCapabilityImpl();
        src.set2d(true);
        src.setSurfaceMode(SurfaceMode.SURFACE_CLING);
        src.setAttachedFace(Direction.NORTH);
        src.setAttachedBlockPos(new BlockPos(12, 65, -8));
        src.setWetTicks(45);
        src.setSplatTicks(18);
        src.setCharTicks(12);
        src.setFacingPlaneYaw(90.5f);
        src.setFlattenedByMech(true);

        CompoundTag tag = src.serializeNBT();
        Flat2dCapabilityImpl dst = new Flat2dCapabilityImpl();
        dst.deserializeNBT(tag);

        assertTrue(dst.is2d());
        assertEquals(SurfaceMode.SURFACE_CLING, dst.getSurfaceMode());
        assertEquals(Direction.NORTH, dst.getAttachedFace());
        assertEquals(new BlockPos(12, 65, -8), dst.getAttachedBlockPos());
        assertEquals(45, dst.getWetTicks());
        assertEquals(18, dst.getSplatTicks());
        assertEquals(12, dst.getCharTicks());
        assertEquals(90.5f, dst.getFacingPlaneYaw(), 0.01f);
        assertTrue(dst.isFlattenedByMech());

        dst.resetTo3d();
        assertFalse(dst.is2d());
        assertEquals(SurfaceMode.STANDING_PAPER, dst.getSurfaceMode());
        assertFalse(dst.isFlattenedByMech());
    }

    @Test
    void testMimicryCapabilityStagesAndIrreversibleLock() {
        MimicryCapabilityImpl cap = new MimicryCapabilityImpl();
        assertEquals(0, cap.getStage());
        assertTrue(cap.isCurableBeforeCompletion());

        cap.setProgress(20.0f);
        assertEquals(1, cap.getStage());
        assertTrue(cap.isAfflicted());
        assertTrue(cap.isCurableBeforeCompletion());

        cap.setProgress(50.0f);
        assertEquals(2, cap.getStage());

        cap.setProgress(85.0f);
        assertEquals(3, cap.getStage());
        cap.resetCurableProgress();
        assertEquals(0, cap.getStage());
        assertFalse(cap.isAfflicted());

        cap.setProgress(100.0f);
        assertEquals(4, cap.getStage());
        assertTrue(cap.isFullyTransformed());
        assertFalse(cap.isCurableBeforeCompletion());

        // Must refuse lowering once 100% locked
        cap.setProgress(10.0f);
        assertEquals(100.0f, cap.getProgress(), 0.01f);
        cap.resetCurableProgress();
        assertEquals(100.0f, cap.getProgress(), 0.01f);
        assertTrue(cap.isFullyTransformed());

        cap.setShell(true);
        cap.setExposed(true);
        cap.setMimicGroupId("wave_alpha");
        cap.setUncannyTiltDeg(999.0f);
        assertEquals(45.0f, cap.getUncannyTiltDeg(), 0.01f);

        CompoundTag nbt = cap.serializeNBT();
        MimicryCapabilityImpl restored = new MimicryCapabilityImpl();
        restored.deserializeNBT(nbt);
        assertTrue(restored.isFullyTransformed());
        assertTrue(restored.isShell());
        assertTrue(restored.isExposed());
        assertEquals("wave_alpha", restored.getMimicGroupId());
    }

    @Test
    void testWorldDataNbtPersistenceForDayunAndImpostor() {
        DayunWorldData d = new DayunWorldData();
        UUID truckId = UUID.randomUUID();
        UUID flatId = UUID.randomUUID();
        d.setActiveTruckUuid(truckId);
        d.setActiveFlat(flatId, "minecraft:overworld", new BlockPos(100, 70, -40));
        d.setFlatTameProgress(75);
        d.incrementFlattenedCount();
        CompoundTag dTag = d.save(new CompoundTag());
        DayunWorldData dLoaded = DayunWorldData.load(dTag);
        assertEquals(truckId, dLoaded.getActiveTruckUuid());
        assertEquals(flatId, dLoaded.getActiveFlatUuid());
        assertEquals(75, dLoaded.getFlatTameProgress());
        assertFalse(dLoaded.isFlatTamed());
        assertEquals(1, dLoaded.getTotalFlattenedCount());

        dLoaded.setContained(true);
        assertTrue(dLoaded.isContained());
        assertNull(dLoaded.getActiveFlatUuid());

        ImpostorWorldData imp = new ImpostorWorldData();
        UUID owner = UUID.randomUUID();
        imp.activateSilentAnchor("minecraft:overworld", new BlockPos(-5, 64, 14), owner);
        imp.setSilentProgressTicks(180);
        CompoundTag iTag = imp.save(new CompoundTag());
        ImpostorWorldData impLoaded = ImpostorWorldData.load(iTag);
        assertTrue(impLoaded.isSilentAnchorActive());
        assertEquals(owner, impLoaded.getSilentAnchorOwner());
        assertEquals(180, impLoaded.getSilentProgressTicks());
        impLoaded.setContained(true, 4);
        assertTrue(impLoaded.isContained());
        assertEquals(4, impLoaded.getSealedCount());
        assertFalse(impLoaded.isSilentAnchorActive());
    }

    @Test
    void boundBookNeedsAnExplicitSurfaceMode() {
        for (int code : new int[]{-1, 0, 1, 2, 3, 4, 99}) {
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                var packet = new SyncFlat2dPacket(42, true, code, 1, new BlockPos(1, 2, 3), 0, 0, 0, 0, false);
                SyncFlat2dPacket.encode(packet, buffer);
                var decoded = SyncFlat2dPacket.decode(buffer);
                assertEquals(code == 3 ? 3 : Math.max(0, Math.min(2, code)), decoded.surfaceModeOrdinal());
                assertEquals(new BlockPos(1, 2, 3), decoded.attachedBlockPos());
            } finally {
                buffer.release();
            }
        }
    }

    @Test
    void testNewPacketsRoundTripAndBoundaryClamping() {
        FriendlyByteBuf b1 = new FriendlyByteBuf(Unpooled.buffer());
        SyncFlat2dPacket p1 = new SyncFlat2dPacket(
                42, true, 99, -5, new BlockPos(3, 64, 9), 99999, 999, 999, Float.NaN, true);
        SyncFlat2dPacket.encode(p1, b1);
        SyncFlat2dPacket d1 = SyncFlat2dPacket.decode(b1);
        assertEquals(42, d1.entityId());
        assertTrue(d1.is2d());
        assertEquals(2, d1.surfaceModeOrdinal());
        assertEquals(0, d1.attachedFace3d());
        assertEquals(6000, d1.wetTicks());
        assertEquals(200, d1.splatTicks());
        assertEquals(0.0f, d1.facingPlaneYaw(), 0.001f);

        FriendlyByteBuf b2 = new FriendlyByteBuf(Unpooled.buffer());
        Flat2dInputPacket p2 = new Flat2dInputPacket(
                Flat2dInputPacket.Action.RODEO_STEADY_PULSE, 12, new BlockPos(1, 2, 3),
                Float.POSITIVE_INFINITY, -9.0f, 0.5f, 5.0f, -5.0f, Float.NaN);
        Flat2dInputPacket.encode(p2, b2);
        Flat2dInputPacket d2 = Flat2dInputPacket.decode(b2);
        assertEquals(Flat2dInputPacket.Action.RODEO_STEADY_PULSE, d2.action());
        assertEquals(0.0f, d2.forwardX(), 0.001f);
        assertEquals(-1.0f, d2.forwardY(), 0.001f);
        assertEquals(1.0f, d2.strafe(), 0.001f);
        assertEquals(-1.0f, d2.forward(), 0.001f);

        FriendlyByteBuf b3 = new FriendlyByteBuf(Unpooled.buffer());
        SyncDayunTrailPacket p3 = new SyncDayunTrailPacket(1.5f, 64.0f, -2.5f, 99, 45.0f, false);
        SyncDayunTrailPacket.encode(p3, b3);
        SyncDayunTrailPacket d3 = SyncDayunTrailPacket.decode(b3);
        assertEquals(1.5f, d3.x(), 0.01f);
        assertEquals(Direction.from3DDataValue(5), d3.face());

        FriendlyByteBuf b4 = new FriendlyByteBuf(Unpooled.buffer());
        ImpostorFakeUiPacket p4 = new ImpostorFakeUiPacket(
                ImpostorFakeUiPacket.Kind.SILENT_RULE_PROGRESS, "Test", "msg", 50000);
        ImpostorFakeUiPacket.encode(p4, b4);
        ImpostorFakeUiPacket d4 = ImpostorFakeUiPacket.decode(b4);
        assertEquals(ImpostorFakeUiPacket.Kind.SILENT_RULE_PROGRESS, d4.kind());
        assertEquals(10000, d4.valueInt());
    }

    @Test
    void testFlat2dSurfaceCategoryCoverage() {
        assertEquals(14, SurfaceCategory.values().length);
        assertNotNull(SurfaceCategory.HONEY);
        assertNotNull(SurfaceCategory.ICE);
        assertNotNull(SurfaceCategory.SLIME);
        assertNotNull(SurfaceCategory.SOFT_SILENT);
        assertNotNull(SurfaceCategory.HOT_HAZARD);
        assertNotNull(SurfaceCategory.ELECTROSTATIC);
    }

    @Test
    void testImpostorChatEchoBufferFiltersCommandsAndKeywords() {
        ImpostorManager.clearChatHistoryForTest();
        UUID pid = UUID.randomUUID();
        ImpostorManager.recordPlayerChatForEcho(pid, "/gamemode creative");
        ImpostorManager.recordPlayerChatForEcho(pid, "you look like an impostor");
        ImpostorManager.recordPlayerChatForEcho(pid, "\u4f2a\u4eba\u5728\u8fd9");
        ImpostorManager.recordPlayerChatForEcho(pid, "");
        ImpostorManager.recordPlayerChatForEcho(pid, "x".repeat(60));
        assertEquals(0, ImpostorManager.getRecordedChatCount(pid));

        for (int i = 0; i < 18; i++) {
            ImpostorManager.recordPlayerChatForEcho(pid, "mining iron near cave " + i);
        }
        assertEquals(15, ImpostorManager.getRecordedChatCount(pid));
        ImpostorManager.clearChatHistoryForTest();
    }

    @Test
    void testImpostorMutationBitmasksDistinctAndComposable() {
        int[] bits = {
                ImpostorEntity.MUT_JAW_UNHINGE,
                ImpostorEntity.MUT_MULTI_EYES,
                ImpostorEntity.MUT_ELONGATED_NECK,
                ImpostorEntity.MUT_HYPER_ARMS,
                ImpostorEntity.MUT_RIBCAGE_SPLIT,
                ImpostorEntity.MUT_ANIMAL_BIPEDAL,
                ImpostorEntity.MUT_PETAL_MAW,
                ImpostorEntity.MUT_DARK_EYES
        };
        int combined = 0;
        for (int b : bits) {
            assertTrue(b > 0 && (b & (b - 1)) == 0, "Each mutation flag must be a single power of 2");
            assertEquals(0, combined & b, "Mutation flags must not overlap");
            combined |= b;
        }
        assertEquals(0b11111111, combined);
    }

    @Test
    void testImpostorDisguiseDimensionsHealthAndVariantClamping() {
        float[] sheepDim = ImpostorManager.resolveDisguiseSize("minecraft:sheep", false, false);
        assertEquals(0.9f, sheepDim[0], 0.01f);
        assertEquals(1.3f, sheepDim[1], 0.01f);

        float[] cowDim = ImpostorManager.resolveDisguiseSize("minecraft:cow", false, false);
        assertEquals(0.9f, cowDim[0], 0.01f);
        assertEquals(1.4f, cowDim[1], 0.01f);

        float[] villagerDim = ImpostorManager.resolveDisguiseSize("minecraft:villager", false, false);
        assertEquals(0.6f, villagerDim[0], 0.01f);
        assertEquals(1.95f, villagerDim[1], 0.01f);

        float[] playerCrouchDim = ImpostorManager.resolveDisguiseSize("minecraft:player", false, true);
        assertEquals(0.6f, playerCrouchDim[0], 0.01f);
        assertEquals(1.5f, playerCrouchDim[1], 0.01f);

        assertEquals(8.0, ImpostorManager.resolveDisguiseMaxHealth("minecraft:sheep", false), 0.01);
        assertEquals(10.0, ImpostorManager.resolveDisguiseMaxHealth("minecraft:cow", false), 0.01);
        assertEquals(20.0, ImpostorManager.resolveDisguiseMaxHealth("minecraft:villager", false), 0.01);
        assertEquals(100.0, ImpostorManager.resolveDisguiseMaxHealth("minecraft:iron_golem", false), 0.01);
        assertEquals(30.0, ImpostorManager.resolveDisguiseMaxHealth("minecraft:sheep", true), 0.01);

        assertEquals(0, ImpostorManager.clampVillagerVariant(-3));
        assertEquals(4, ImpostorManager.clampVillagerVariant(4));
        assertEquals(6, ImpostorManager.clampVillagerVariant(99));
    }

    @Test
    void testPaperBoatDivePacketAndImpostorContextHelpers() {
        assertTrue(Flat2dPhysicsHandler.shouldPaperBoatFloat(true, false, true, 0));
        assertTrue(Flat2dPhysicsHandler.shouldPaperBoatFloat(true, false, true, 219));
        assertTrue(Flat2dPhysicsHandler.shouldPaperBoatFloat(true, false, true, 220));
        assertTrue(Flat2dPhysicsHandler.shouldPaperBoatFloat(true, false, true, 240));
        assertFalse(Flat2dPhysicsHandler.shouldPaperBoatFloat(true, true, true, 10));
        assertFalse(Flat2dPhysicsHandler.shouldPaperBoatFloat(false, false, true, 0));
        assertFalse(Flat2dPhysicsHandler.shouldPaperBoatFloat(true, false, false, 0));

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        Flat2dInputPacket divePkt = new Flat2dInputPacket(
                Flat2dInputPacket.Action.PAPER_DIVE_TICK,
                Direction.NORTH.get3DDataValue(),
                new BlockPos(5, 72, -3),
                0.75f, 0.0f, -0.5f, 0.0f, 1.0f, 135.0f);
        Flat2dInputPacket.encode(divePkt, buf);
        Flat2dInputPacket decoded = Flat2dInputPacket.decode(buf);
        assertEquals(Flat2dInputPacket.Action.PAPER_DIVE_TICK, decoded.action());
        assertEquals(0.75f, decoded.forwardX(), 0.001f);
        assertEquals(-0.5f, decoded.forwardZ(), 0.001f);

        String caveLine = ImpostorManager.pickContextualFakeLine(true, false, false, 0);
        String chestLine = ImpostorManager.pickContextualFakeLine(false, false, true, 0);
        String nightLine = ImpostorManager.pickContextualFakeLine(false, true, false, 0);
        assertFalse(caveLine.isEmpty());
        assertFalse(chestLine.isEmpty());
        assertFalse(nightLine.isEmpty());
        assertNotEquals(caveLine, nightLine);

        assertEquals("", ImpostorManager.mutateEchoLineForUncanny("", 1));
        assertEquals("hello", ImpostorManager.mutateEchoLineForUncanny("hello", 0));
        assertEquals("hello\uFF1F", ImpostorManager.mutateEchoLineForUncanny("hello", 1));
        assertEquals("hello ello", ImpostorManager.mutateEchoLineForUncanny("hello", 2));
        assertEquals("ab\uD83D\uDE00 ab\uD83D\uDE00", ImpostorManager.mutateEchoLineForUncanny("ab\uD83D\uDE00", 2));
        assertEquals("12345\uD83D\uDE00 345\uD83D\uDE00", ImpostorManager.mutateEchoLineForUncanny("12345\uD83D\uDE00", 2));
    }

    @Test
    void testPolishFeaturesConstantsAndActivityTracking() {
        assertEquals(1 << 7, ImpostorEntity.MUT_DARK_EYES);
        assertNotEquals(ImpostorEntity.MUT_MULTI_EYES, ImpostorEntity.MUT_DARK_EYES);

        UUID testPlayer = UUID.randomUUID();
        ImpostorManager.recordPlayerActivity(testPlayer, ImpostorManager.PlayerActivityKind.MINING, 500L, new BlockPos(10, 24, -15));
        ImpostorManager.RecentPlayerActivity fresh = ImpostorManager.getRecentActivity(testPlayer, 600L, 200L);
        assertNotNull(fresh);
        assertEquals(ImpostorManager.PlayerActivityKind.MINING, fresh.kind());
        assertEquals(new BlockPos(10, 24, -15), fresh.pos());
        assertNull(ImpostorManager.getRecentActivity(testPlayer, 900L, 200L));
        ImpostorManager.clearPlayerActivity(testPlayer);
        assertNull(ImpostorManager.getRecentActivity(testPlayer));

        UUID trackedId = UUID.randomUUID();
        ResourceLocation overworld = ResourceLocation.fromNamespaceAndPath("minecraft", "overworld");
        ResourceLocation nether = ResourceLocation.fromNamespaceAndPath("minecraft", "the_nether");
        ImpostorManager.trackImpostor(nether, trackedId);
        ImpostorManager.untrackImpostor(overworld, trackedId);
        assertTrue(ImpostorManager.isTrackedImpostor(nether, trackedId));
        ImpostorManager.untrackImpostor(nether, trackedId);
        assertFalse(ImpostorManager.isTrackedImpostor(nether, trackedId));

        assertEquals("abovethememe:trapped_2d_mob", Flat2dPhysicsHandler.TAG_TRAPPED_2D_MOB);
        assertEquals("abovethememe:trapped_2d_name", Flat2dPhysicsHandler.TAG_TRAPPED_2D_NAME);

        assertEquals(5, ImpostorManager.WATERING_CAN_MELT_TARGET);
        assertEquals("abovethememe:melted_impostors", ImpostorManager.TAG_WATERING_CAN_MELTED);
        assertEquals(1, ImpostorManager.computeNextWateringMeltCount(0));
        assertEquals(4, ImpostorManager.computeNextWateringMeltCount(3));
        assertEquals(5, ImpostorManager.computeNextWateringMeltCount(4));
        assertEquals(5, ImpostorManager.computeNextWateringMeltCount(8));
    }
}
