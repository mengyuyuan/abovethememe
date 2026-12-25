package com.abovethememe.network;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.longji.InchStrike;
import com.abovethememe.core.authorbrush.AuthorInk;
import com.abovethememe.core.authorbrush.BrushTraces;
import com.abovethememe.core.authorbrush.InkReply;
import com.abovethememe.core.conceptknife.GraftWeave;
import com.abovethememe.core.conceptknife.GraftSlot;
import com.abovethememe.core.conceptknife.PaperDrop;
import com.abovethememe.entity.DragonCarriage;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import javax.annotation.Nullable;
import java.util.Optional;

public class ModNetwork {
    private static final String PROTOCOL_VERSION = "45";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static int nextId = 0;

    public static void register() {
        CHANNEL.registerMessage(nextId(), PhotoPacket.class,
                PhotoPacket::write, PhotoPacket::read, PhotoPacket::handle, Optional.empty());
        CHANNEL.registerMessage(nextId(), SyncKindnessPacket.class,
                SyncKindnessPacket::encode, SyncKindnessPacket::decode, SyncKindnessPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), MonologueToastPacket.class,
                MonologueToastPacket::encode, MonologueToastPacket::decode, MonologueToastPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), SeverSyncPacket.class,
                SeverSyncPacket::encode, SeverSyncPacket::decode, SeverSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), BossBarSplitPacket.class,
                BossBarSplitPacket::encode, BossBarSplitPacket::decode, BossBarSplitPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), ConceptActionPacket.class,
                ConceptActionPacket::encode, ConceptActionPacket::decode, ConceptActionPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), SeverDeathPacket.class,
                SeverDeathPacket::encode, SeverDeathPacket::decode, SeverDeathPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), RealityBreakPacket.class,
                RealityBreakPacket::encode, RealityBreakPacket::decode, RealityBreakPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), DesktopWalkStatePacket.class,
                DesktopWalkStatePacket::encode, DesktopWalkStatePacket::decode, DesktopWalkStatePacket::handle,
                Optional.empty());
        CHANNEL.registerMessage(nextId(), DesktopCounterAttackPacket.class,
                DesktopCounterAttackPacket::encode, DesktopCounterAttackPacket::decode, DesktopCounterAttackPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), ConceptSlashPacket.class,
                ConceptSlashPacket::encode, ConceptSlashPacket::decode, ConceptSlashPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), DesktopActionPacket.class,
                DesktopActionPacket::encode, DesktopActionPacket::decode, DesktopActionPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), DesktopMobSyncPacket.class,
                DesktopMobSyncPacket::encode, DesktopMobSyncPacket::decode, DesktopMobSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), OpenTraitSeverScreenPacket.class,
                OpenTraitSeverScreenPacket::encode, OpenTraitSeverScreenPacket::decode, OpenTraitSeverScreenPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), SeverTraitRequestPacket.class,
                SeverTraitRequestPacket::encode, SeverTraitRequestPacket::decode, SeverTraitRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), SkyTearSyncPacket.class,
                SkyTearSyncPacket::encode, SkyTearSyncPacket::decode, SkyTearSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), SyncBlockSeverPacket.class,
                SyncBlockSeverPacket::encode, SyncBlockSeverPacket::decode, SyncBlockSeverPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), CastStolenSkillPacket.class,
                CastStolenSkillPacket::encode, CastStolenSkillPacket::decode, CastStolenSkillPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), MineEntityTickPacket.class,
                MineEntityTickPacket::encode, MineEntityTickPacket::decode, MineEntityTickPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), SyncBlockUiGraftPacket.class,
                SyncBlockUiGraftPacket::encode, SyncBlockUiGraftPacket::decode, SyncBlockUiGraftPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), UpdateMinedEntityBlockPacket.class,
                UpdateMinedEntityBlockPacket::encode, UpdateMinedEntityBlockPacket::decode, UpdateMinedEntityBlockPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), SyncMadubiaoPacket.class,
                SyncMadubiaoPacket::encode, SyncMadubiaoPacket::decode, SyncMadubiaoPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), PlayEerieHorseSoundPacket.class,
                PlayEerieHorseSoundPacket::encode, PlayEerieHorseSoundPacket::decode, PlayEerieHorseSoundPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), SyncBitterMelancholyPacket.class,
                SyncBitterMelancholyPacket::encode, SyncBitterMelancholyPacket::decode, SyncBitterMelancholyPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), DesktopRoomPresencePacket.class,
                DesktopRoomPresencePacket::encode, DesktopRoomPresencePacket::decode, DesktopRoomPresencePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), DesktopLayoutSyncPacket.class,
                DesktopLayoutSyncPacket::encode, DesktopLayoutSyncPacket::decode, DesktopLayoutSyncPacket::handle,
                Optional.empty());
        CHANNEL.registerMessage(nextId(), DesktopPeerSyncPacket.class,
                DesktopPeerSyncPacket::encode, DesktopPeerSyncPacket::decode, DesktopPeerSyncPacket::handle,
                Optional.empty());
        CHANNEL.registerMessage(nextId(), DesktopSnapshotChunkPacket.class,
                DesktopSnapshotChunkPacket::encode, DesktopSnapshotChunkPacket::decode, DesktopSnapshotChunkPacket::handle,
                Optional.empty());
        CHANNEL.registerMessage(nextId(), SyncWorldConceptPacket.class,
                SyncWorldConceptPacket::encode, SyncWorldConceptPacket::decode, SyncWorldConceptPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), AuthorBrushSyncPacket.class,
                AuthorBrushSyncPacket::encode, AuthorBrushSyncPacket::decode, AuthorBrushSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), AuthorBrushActionPacket.class,
                AuthorBrushActionPacket::encode, AuthorBrushActionPacket::decode, AuthorBrushActionPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), StoryProofPacket.class,
                StoryProofPacket::encode, StoryProofPacket::decode, StoryProofPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), StorySubtitlePacket.class,
                StorySubtitlePacket::encode, StorySubtitlePacket::decode, StorySubtitlePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), AuthorFeatureSyncPacket.class,
                AuthorFeatureSyncPacket::encode, AuthorFeatureSyncPacket::decode, AuthorFeatureSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), AuthorFeatureActionPacket.class,
                AuthorFeatureActionPacket::encode, AuthorFeatureActionPacket::decode, AuthorFeatureActionPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), WorldCodexSyncPacket.class,
                WorldCodexSyncPacket::encode, WorldCodexSyncPacket::decode, WorldCodexSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), WorldCodexActionPacket.class,
                WorldCodexActionPacket::encode, WorldCodexActionPacket::decode, WorldCodexActionPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), AuthorCalligraphyVfxPacket.class,
                AuthorCalligraphyVfxPacket::encode, AuthorCalligraphyVfxPacket::decode, AuthorCalligraphyVfxPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), WaterDimensionTransitionPacket.class,
                WaterDimensionTransitionPacket::encode, WaterDimensionTransitionPacket::decode, WaterDimensionTransitionPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), CreativeSealContainmentPacket.class,
                CreativeSealContainmentPacket::encode, CreativeSealContainmentPacket::decode, CreativeSealContainmentPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), SyncFlat2dPacket.class,
                SyncFlat2dPacket::encode, SyncFlat2dPacket::decode, SyncFlat2dPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), Flat2dInputPacket.class,
                Flat2dInputPacket::encode, Flat2dInputPacket::decode, Flat2dInputPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), SyncDayunTrailPacket.class,
                SyncDayunTrailPacket::encode, SyncDayunTrailPacket::decode, SyncDayunTrailPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), SyncMimicryPacket.class,
                SyncMimicryPacket::encode, SyncMimicryPacket::decode, SyncMimicryPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), ImpostorFakeUiPacket.class,
                ImpostorFakeUiPacket::encode, ImpostorFakeUiPacket::decode, ImpostorFakeUiPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), AmbientPulsePacket.class,
                AmbientPulsePacket::encode, AmbientPulsePacket::decode, AmbientPulsePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), ContactMotionPacket.class,
                ContactMotionPacket::encode, ContactMotionPacket::decode, ContactMotionPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), RuleEchoPacket.class,
                RuleEchoPacket::encode, RuleEchoPacket::decode, RuleEchoPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), EnchantmentLoanPacket.class,
                EnchantmentLoanPacket::encode, EnchantmentLoanPacket::decode, EnchantmentLoanPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), BorrowedItemsPacket.class,
                BorrowedItemsPacket::encode, BorrowedItemsPacket::decode, BorrowedItemsPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), BorrowedCuriosPacket.class,
                BorrowedCuriosPacket::encode, BorrowedCuriosPacket::decode, BorrowedCuriosPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), BorrowedArmorPacket.class,
                BorrowedArmorPacket::encode, BorrowedArmorPacket::decode, BorrowedArmorPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), LoomPatternsPacket.class,
                LoomPatternsPacket::encode,LoomPatternsPacket::decode,LoomPatternsPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), LoomPatternsPacket.Choose.class,
                LoomPatternsPacket.Choose::encode,LoomPatternsPacket.Choose::decode,LoomPatternsPacket.Choose::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), BorrowedFlightPacket.class,
                BorrowedFlightPacket::encode, BorrowedFlightPacket::decode, BorrowedFlightPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), FoldBridgePacket.class,
                FoldBridgePacket::encode, FoldBridgePacket::decode, FoldBridgePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), FoldBridgePacket.Mark.class,
                FoldBridgePacket.Mark::encode, FoldBridgePacket.Mark::decode, FoldBridgePacket.Mark::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), BitterRootPacket.class,
                BitterRootPacket::encode, BitterRootPacket::decode, BitterRootPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), AimuPacket.class,
                AimuPacket::encode, AimuPacket::decode, AimuPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), ShadowRidePacket.class,
                ShadowRidePacket::encode, ShadowRidePacket::decode, ShadowRidePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), EggAction.class,
                EggAction::encode, EggAction::decode, EggAction::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), EggSignal.class,
                EggSignal::encode, EggSignal::decode, EggSignal::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), GateState.class,
                GateState::encode, GateState::decode, GateState::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), EggUpload.class,
                EggUpload::encode, EggUpload::decode, EggUpload::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), EggDelivery.class,
                EggDelivery::encode, EggDelivery::decode, EggDelivery::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), EggMouthPacket.class,
                EggMouthPacket::encode, EggMouthPacket::decode, EggMouthPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), AdhesionStrokePacket.class,
                AdhesionStrokePacket::encode, AdhesionStrokePacket::decode, AdhesionStrokePacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), FlightVisualPacket.class,
                FlightVisualPacket::encode, FlightVisualPacket::decode, FlightVisualPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), FlightVisualPacket.Sample.class,
                FlightVisualPacket.Sample::encode, FlightVisualPacket.Sample::decode, FlightVisualPacket.Sample::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), FlightRhythmPacket.class,
                FlightRhythmPacket::encode, FlightRhythmPacket::decode, FlightRhythmPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), FlightRhythmPacket.Trail.class,
                FlightRhythmPacket.Trail::encode, FlightRhythmPacket.Trail::decode, FlightRhythmPacket.Trail::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(), SpineAction.class,
                SpineAction::encode, SpineAction::decode, SpineAction::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), XiaoshiPacket.Call.class,
                XiaoshiPacket.Call::write, XiaoshiPacket.Call::read, XiaoshiPacket::request, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(), XiaoshiPacket.Reply.class,
                XiaoshiPacket.Reply::write, XiaoshiPacket.Reply::read, XiaoshiPacket::receive, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(),DragonCarriage.Toggle.class,(toggle,buf)->{},buf->new DragonCarriage.Toggle(),
                (toggle,ctx)->{
                    var rider=ctx.get().getSender();
                    if(rider!=null) ctx.get().enqueueWork(()->DragonCarriage.toggle(rider));
                    ctx.get().setPacketHandled(true);
                },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(),InchStrike.class,InchStrike::encode,InchStrike::decode,
                (hit,ctx)->{
                    ctx.get().enqueueWork(()->net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                            net.minecraftforge.api.distmarker.Dist.CLIENT,()->()->com.abovethememe.client.longji.InchVfx.accept(hit)));
                    ctx.get().setPacketHandled(true);
                },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(),PaperDrop.class,PaperDrop::encode,PaperDrop::decode,
                (request,ctx)->{
                    var player=ctx.get().getSender();
                    if(player!=null) ctx.get().enqueueWork(()->request.apply(player));
                    ctx.get().setPacketHandled(true);
                },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(),GraftSlot.class,GraftSlot::encode,GraftSlot::decode,
                (request,ctx)->{
                    var player=ctx.get().getSender();
                    if(player!=null) ctx.get().enqueueWork(()->request.apply(player));
                    ctx.get().setPacketHandled(true);
                },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId(),GraftWeave.class,GraftWeave::encode,GraftWeave::decode,
                (receipt,ctx)->{
                    ctx.get().enqueueWork(()->net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                            net.minecraftforge.api.distmarker.Dist.CLIENT,()->()->com.abovethememe.client.gui.PaperThreads.accept(receipt)));
                    ctx.get().setPacketHandled(true);
                },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(),AuthorInk.class,AuthorInk::encode,AuthorInk::decode,
                (receipt,ctx)->{
                    ctx.get().enqueueWork(()->net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                            net.minecraftforge.api.distmarker.Dist.CLIENT,()->()->com.abovethememe.client.gui.InkEcho.accept(receipt)));
                    ctx.get().setPacketHandled(true);
                },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(),BrushTraces.class,BrushTraces::encode,BrushTraces::decode,
                (receipt,ctx)->{
                    ctx.get().enqueueWork(()->net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                            net.minecraftforge.api.distmarker.Dist.CLIENT,()->()->com.abovethememe.client.gui.WorldWriting.accept(receipt)));
                    ctx.get().setPacketHandled(true);
                },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(),InkReply.class,InkReply::encode,InkReply::decode,
                (receipt,ctx)->{
                    ctx.get().enqueueWork(()->net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                            net.minecraftforge.api.distmarker.Dist.CLIENT,()->()->com.abovethememe.client.gui.WorldWriting.answer(receipt)));
                    ctx.get().setPacketHandled(true);
                },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(),SurfaceEdges.class,SurfaceEdges::encode,SurfaceEdges::decode,
                (receipt,ctx)->{
                    ctx.get().enqueueWork(()->net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                            net.minecraftforge.api.distmarker.Dist.CLIENT,()->()->com.abovethememe.client.dayun.FoldBridgeRenderer.cuts(receipt)));
                    ctx.get().setPacketHandled(true);
                },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId(),StrikeCue.class,StrikeCue::encode,StrikeCue::decode,
                (receipt,ctx)->{
                    ctx.get().enqueueWork(()->net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                            net.minecraftforge.api.distmarker.Dist.CLIENT,()->()->com.abovethememe.client.vfx.StrikeProjection.accept(receipt)));
                    ctx.get().setPacketHandled(true);
                },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static int nextId() {
        return nextId++;
    }

    public static void sendToPlayer(@Nullable ServerPlayer player, Object packet) {
        if (player == null || player instanceof FakePlayer || player.connection == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void sendToTracking(@Nullable Entity entity, Object packet) {
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        if (packet instanceof ConceptSlashPacket slash) slash.recordOnFilm(entity);
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), packet);
    }

    public static void safeTeleport(@Nullable ServerPlayer sp, ServerLevel dest,
                                    double x, double y, double z, float yRot, float xRot) {
        if (sp == null || dest == null) {
            return;
        }
        if (sp.connection != null && !(sp instanceof FakePlayer)) {
            sp.teleportTo(dest, x, y, z, yRot, xRot);
        } else {
            sp.moveTo(x, y, z, yRot, xRot);
        }
    }

    public static void sendToServer(Object packet) {
        CHANNEL.sendToServer(packet);
    }

    public static String clampUtf(@Nullable String s, int max) {
        return PacketWireUtil.clampUtf(s, max);
    }

    public static int clampCount(int raw, int max) {
        return PacketWireUtil.clampCount(raw, max);
    }
}
