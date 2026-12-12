package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.BlockEssence;
import com.abovethememe.core.conceptknife.BlockJukeboxPower;
import com.abovethememe.core.conceptknife.BlockSkillGrafts;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.RecordItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeJukeboxGameTest {
    private static final String CATACLYSM = "cataclysm:music_disc_ignis";

    private static FakePlayer actor(ServerLevel level, BlockPos pos) {
        var actor = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "DiscTransfer"));
        actor.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() - 1.5, 0, 0);
        actor.getAbilities().instabuild = false;
        actor.getAbilities().mayBuild = true;
        return actor;
    }

    private static ItemStack cut(GameTestHelper h, ServerPlayer user, BlockPos pos, int bit) {
        var level = h.getLevel();
        var row = collectBlockEntries(level, pos).stream().filter(entry -> entry.traitBit() == bit)
                .findFirst().orElseThrow(() -> new AssertionError("Missing jukebox action " + bit));
        h.assertTrue(severBlockTrait(level, pos, bit, row.keyId(), user), "Could not cut the jukebox feature");
        var inventory = user.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).getItem() instanceof JsonTraitPaperItem) return inventory.removeItemNoUpdate(i);
        }
        throw new AssertionError("No jukebox paper");
    }

    private static void press(ServerPlayer user, BlockPos pos) {
        user.setShiftKeyDown(true);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false);
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(user, MAIN_HAND, pos, hit));
        user.setShiftKeyDown(false);
    }

    private record Signal(int type, BlockPos pos, int data) {}

    /** Capture the same music control packets sent to a normal client, without a login or joining the world. */
    public static final class JukeboxPacketObserver extends ServerGamePacketListenerImpl implements AutoCloseable {
        final ServerLevel level;
        final BlockPos pos;
        final List<Signal> signals = new ArrayList<>();
        final List<GameEvent> events = new ArrayList<>();
        int notes;

        JukeboxPacketObserver(ServerLevel level, BlockPos pos) {
            super(level.getServer(), new Connection(PacketFlow.SERVERBOUND), actor(level, pos));
            this.level = level;
            this.pos = pos;
            MinecraftForge.EVENT_BUS.register(this);
        }

        // ServerLevel.levelEvent uses PlayerList.broadcast, while particles use level.players().
        // Limit the extra broadcast listener to a synchronous call, never a server tick.
        @SuppressWarnings("unchecked")
        void observe(Runnable action) {
            List<ServerPlayer> audience;
            try {
                var field = PlayerList.class.getDeclaredField("players");
                field.setAccessible(true);
                audience = (List<ServerPlayer>) field.get(level.getServer().getPlayerList());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            audience.add(player);
            try {
                action.run();
            } finally {
                audience.remove(player);
            }
        }

        @Override public void send(Packet<?> packet) {
            if (packet instanceof ClientboundLevelEventPacket p && (p.getType() == LevelEvent.SOUND_PLAY_JUKEBOX_SONG
                    || p.getType() == LevelEvent.SOUND_STOP_JUKEBOX_SONG)) {
                signals.add(new Signal(p.getType(), p.getPos(), p.getData()));
            }
            if (packet instanceof ClientboundLevelParticlesPacket p && p.getParticle() == ParticleTypes.NOTE
                    && Math.abs(p.getX() - pos.getX() - .5) < .01 && Math.abs(p.getY() - pos.getY() - 1.2) < .01
                    && Math.abs(p.getZ() - pos.getZ() - .5) < .01) ++notes;
        }

        @SubscribeEvent public void hearJukeboxRhythm(VanillaGameEvent event) {
            if (event.getLevel() != level || !pos.equals(BlockPos.containing(event.getEventPosition()))) return;
            if (event.getVanillaEvent() == GameEvent.JUKEBOX_PLAY) {
                events.add(GameEvent.JUKEBOX_PLAY);
                // The native jukebox sends a NOTE packet immediately after this game event.
                if (!level.players().contains(player)) level.players().add(player);
            }
            if (event.getVanillaEvent() == GameEvent.JUKEBOX_STOP_PLAY) events.add(GameEvent.JUKEBOX_STOP_PLAY);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST) public void stopObservingJukeboxNotes(TickEvent.LevelTickEvent event) {
            if (event.level == level && event.phase == TickEvent.Phase.END) level.players().remove(player);
        }

        @Override public void close() {
            level.players().remove(player);
            MinecraftForge.EVENT_BUS.unregister(this);
        }
    }

    @GameTest(template = "arena", batch = "knife_jukebox_stone", timeoutTicks = 95)
    public static void stonePlaysTheOriginalRecordAndTheDiscRemainsEjectable(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(5, 3, 5));
        var stone = h.absolutePos(new BlockPos(8, 3, 5));
        var user = actor(level, stone);
        level.setBlockAndUpdate(origin, Blocks.JUKEBOX.defaultBlockState());
        level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        var box = (JukeboxBlockEntity) level.getBlockEntity(origin);
        var disc = new ItemStack(Items.MUSIC_DISC_CAT);
        disc.getOrCreateTag().putString("test_private", "kept-in-source");
        var expected = disc.save(new CompoundTag());
        var probe = new JukeboxPacketObserver(level, stone);
        try {
            probe.observe(() -> {
                box.setItem(0, disc);
                h.assertTrue(box.isRecordPlaying(), "Vanilla record did not start");
                var sheet = cut(h, user, origin, BlockEssence.MUSIC);
                h.assertTrue(!box.isRecordPlaying() && expected.equals(box.getFirstItem().save(new CompoundTag()))
                        && !sheet.getOrCreateTag().toString().contains("kept-in-source"), "Disc inventory copied or damaged");
                box.startPlaying();
                h.assertTrue(!box.isRecordPlaying(), "Severed jukebox could still start");
                var hit = new BlockHitResult(Vec3.atCenterOf(origin), Direction.UP, origin, false);
                var click = new PlayerInteractEvent.RightClickBlock(user, MAIN_HAND, origin, hit);
                h.assertTrue(!MinecraftForge.EVENT_BUS.post(click), "Eject blocked by legacy sound rule");
                level.getBlockState(origin).use(level, user, MAIN_HAND, hit);
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(1),
                        e -> e.getItem().is(Items.MUSIC_DISC_CAT));
                h.assertTrue(box.getFirstItem().isEmpty() && drops.size() == 1
                        && expected.equals(drops.get(0).getItem().save(new CompoundTag())), "Lost or duplicated ejected disc");
                var returned = drops.get(0).getItem();
                drops.get(0).discard();
                box.setItem(0, returned);
                h.assertTrue(!box.isRecordPlaying() && box.getFirstItem().getCount() == 1, "Reinsertion bypassed silence");
                user.setItemInHand(MAIN_HAND, sheet);
                h.assertTrue(BlockSkillGrafts.install(level, user, stone, sheet, true).consumesAction() && sheet.isEmpty(),
                        "Stone rejected jukebox ability");
                user.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
                press(user, stone);
            });
            int cat = Item.getId(Items.MUSIC_DISC_CAT);
            h.assertTrue(probe.signals.equals(List.of(new Signal(LevelEvent.SOUND_PLAY_JUKEBOX_SONG, origin, cat),
                    new Signal(LevelEvent.SOUND_STOP_JUKEBOX_SONG, origin, 0),
                    new Signal(LevelEvent.SOUND_PLAY_JUKEBOX_SONG, stone, cat))), "Incorrect playback packets " + probe.signals);
        } catch (RuntimeException | Error failure) {
            probe.close();
            throw failure;
        }
        h.runAfterDelay(24, () -> {
            try {
                h.assertTrue(probe.events.equals(List.of(GameEvent.JUKEBOX_PLAY)) && probe.notes == 1,
                        "Missing native jukebox rhythm " + probe.events + " notes=" + probe.notes);
                probe.observe(() -> press(user, stone));
                h.assertTrue(probe.events.equals(List.of(GameEvent.JUKEBOX_PLAY, GameEvent.JUKEBOX_STOP_PLAY))
                        && probe.signals.size() == 4 && probe.signals.get(3).equals(
                        new Signal(LevelEvent.SOUND_STOP_JUKEBOX_SONG, stone, 0)), "Second activation did not stop playback");
            } catch (RuntimeException | Error failure) {
                probe.close();
                throw failure;
            }
        });
        h.runAfterDelay(29, () -> {
            try {
                probe.observe(() -> press(user, stone));
                var returned = cut(h, user, stone, BLOCK_RECOVER_ABILITY);
                h.assertTrue(returned.getOrCreateTag().getString(BlockJukeboxPower.TRACK).equals("minecraft:music_disc_cat")
                        && level.getBlockState(stone).is(Blocks.STONE) && level.getBlockEntity(stone) == null,
                        "Host or recovered record changed");
            } catch (RuntimeException | Error failure) {
                probe.close();
                throw failure;
            }
        });
        h.runAfterDelay(54, () -> {
            try {
                h.assertTrue(probe.signals.size() == 5 && probe.events.equals(List.of(GameEvent.JUKEBOX_PLAY,
                        GameEvent.JUKEBOX_STOP_PLAY, GameEvent.JUKEBOX_STOP_PLAY)) && probe.notes == 1,
                        "Removed graft still playing " + probe.events);
            } finally {
                probe.close();
                box.removeFirstItem();
                clearBlockMask(level, origin);
                clearBlockMask(level, stone);
                level.removeBlock(origin, false);
                level.removeBlock(stone, false);
            }
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_jukebox_mod", timeoutTicks = 70)
    public static void cataclysmSongSurvivesLearningAndForgettingStopsIt(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(6, 3, 5));
        var user = actor(level, pos);
        var modDisc = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(CATACLYSM));
        h.assertTrue(modDisc instanceof RecordItem r && r.getSound().getLocation().getNamespace().equals("cataclysm"),
                "Cataclysm music missing");
        level.setBlockAndUpdate(pos, Blocks.JUKEBOX.defaultBlockState());
        var box = (JukeboxBlockEntity) level.getBlockEntity(pos);
        box.setItem(0, new ItemStack(modDisc));
        h.assertTrue(box.isRecordPlaying(), "Real mod disc not recognized by vanilla");
        var sheet = cut(h, user, pos, BlockEssence.MUSIC);
        h.assertTrue(!box.isRecordPlaying() && box.removeFirstItem().is(modDisc), "Physical mod disc lost");
        clearBlockMask(level, pos);
        level.removeBlock(pos, false);
        h.assertTrue(BlockEssence.learn(user, sheet.getOrCreateTag()) != null, "Could not learn the real disc");
        var cap = SeveredCapabilityProvider.get(user).orElseThrow();
        var spec = cap.getBorrowedActiveSkills().stream().filter(s -> s.startsWith(BlockEssence.LEARNED + "|"))
                .findFirst().orElseThrow();
        var recovered = BlockEssence.recoverSkill(spec);
        h.assertTrue(CATACLYSM.equals(recovered.getOrCreateTag().getString(BlockJukeboxPower.TRACK)),
                "Song ID lost in skill serialization");
        var probe = new JukeboxPacketObserver(level, user.blockPosition());
        try {
            probe.observe(() -> h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, user, spec), "Song activation failed"));
            h.assertTrue(probe.signals.equals(List.of(new Signal(LevelEvent.SOUND_PLAY_JUKEBOX_SONG,
                    user.blockPosition(), Item.getId(modDisc)))), "Wrong mod music packet " + probe.signals);
            cap.removeBorrowedActiveSkill(spec);
        } catch (RuntimeException | Error failure) {
            probe.close();
            throw failure;
        }
        h.runAfterDelay(23, () -> {
            try {
                h.assertTrue(probe.events.equals(List.of(GameEvent.JUKEBOX_STOP_PLAY)) && probe.notes == 0,
                        "Forgotten song still playing " + probe.events);
            } finally {
                probe.close();
            }
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_jukebox_item", timeoutTicks = 60)
    public static void emptyJukeboxOnDiamondReadsOffhandWithoutConsumption(GameTestHelper h) {
        var level = h.getLevel();
        var user = actor(level, h.absolutePos(new BlockPos(7, 3, 7)));
        var diamond = new ItemStack(Items.DIAMOND);
        var sheet = BlockEssence.paper(Blocks.JUKEBOX.defaultBlockState(), BlockEssence.MUSIC);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(diamond, sheet), "Diamond rejected jukebox");
        user.setItemInHand(MAIN_HAND, ItemStack.of(diamond.save(new CompoundTag())));
        var disc = new ItemStack(Items.MUSIC_DISC_PIGSTEP);
        user.setItemInHand(OFF_HAND, disc);
        var probe = new JukeboxPacketObserver(level, user.blockPosition());
        try {
            probe.observe(() -> NativeMobMechanicEngine.castActiveSkill(user, false));
            h.assertTrue(user.getOffhandItem() == disc && disc.getCount() == 1 && probe.signals.equals(
                    List.of(new Signal(LevelEvent.SOUND_PLAY_JUKEBOX_SONG, user.blockPosition(), Item.getId(disc.getItem())))),
                    "Offhand record consumed or not played " + probe.signals);
            user.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
        } catch (RuntimeException | Error failure) {
            probe.close();
            throw failure;
        }
        h.runAfterDelay(23, () -> {
            try {
                h.assertTrue(probe.events.equals(List.of(GameEvent.JUKEBOX_STOP_PLAY)) && probe.notes == 0,
                        "Unequipped player kept singing");
            } finally {
                probe.close();
            }
            h.succeed();
        });
    }
}
