package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockEssence;
import com.abovethememe.core.conceptknife.BlockInstrumentPower;
import com.abovethememe.core.conceptknife.BlockSkillGrafts;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.NoteBlockEvent;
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

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeBlockInstrumentGameTest {
    private static ServerPlayer actor(GameTestHelper h, BlockPos pos) {
        var user = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "NoteTransfer"));
        user.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() - 1.5, 0, 43);
        user.getInventory().clearContent();
        user.getAbilities().mayBuild = true;
        user.getAbilities().instabuild = false;
        return user;
    }

    private static ItemStack detach(GameTestHelper h, ServerPlayer user, BlockPos pos, int type) {
        var level = h.getLevel();
        var row = collectBlockEntries(level, pos).stream().filter(entry -> entry.traitBit() == type)
                .findFirst().orElseThrow(() -> new AssertionError("No instrument action at " + pos));
        h.assertTrue(severBlockTrait(level, pos, type, row.keyId(), user)
                && !severBlockTrait(level, pos, type, row.keyId(), user), "Instrument must transfer once");
        for (int i = 0; i < user.getInventory().getContainerSize(); ++i) {
            if (user.getInventory().getItem(i).getItem() instanceof JsonTraitPaperItem) {
                return user.getInventory().removeItemNoUpdate(i);
            }
        }
        throw new AssertionError("Instrument paper missing after transfer");
    }

    private static void installAndPlay(GameTestHelper h, ServerPlayer user, BlockPos pos, ItemStack sheet) {
        var level = h.getLevel();
        user.setShiftKeyDown(true);
        user.setItemInHand(MAIN_HAND, sheet);
        h.assertTrue(BlockSkillGrafts.install(level, user, pos, sheet, true).consumesAction() && sheet.isEmpty(),
                "Stone rejected the instrument");
        user.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false);
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(user, MAIN_HAND, pos, hit));
        user.setShiftKeyDown(false);
        h.assertTrue(level.getBlockState(pos).is(Blocks.STONE) && level.getBlockEntity(pos) == null,
                "Playing must not replace the carrier");
    }

    private record Tone(ResourceLocation id, float pitch) {}

    public static final class Probe implements AutoCloseable {
        final ServerLevel level;
        final List<Tone> tones = new ArrayList<>();
        final List<BlockPos> vibrations = new ArrayList<>();
        final List<BlockPos> resonance = new ArrayList<>();
        final List<NoteBlockEvent.Play> events = new ArrayList<>();
        boolean cancel;

        Probe(ServerLevel level) {
            this.level = level;
            MinecraftForge.EVENT_BUS.register(this);
        }

        @SubscribeEvent public void play(NoteBlockEvent.Play event) {
            if (event.getLevel() != level) return;
            events.add(event);
            if (cancel) event.setCanceled(true);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void audible(PlayLevelSoundEvent event) {
            if (event.getLevel() != level || event.isCanceled() || event.getSound() == null) return;
            if (event.getSource() == SoundSource.RECORDS) {
                tones.add(new Tone(event.getSound().value().getLocation(), event.getNewPitch()));
            }
            if (event.getSound().value() == SoundEvents.BELL_RESONATE && event instanceof PlayLevelSoundEvent.AtPosition p) {
                resonance.add(BlockPos.containing(p.getPosition()));
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void vibration(VanillaGameEvent event) {
            if (event.getLevel() == level && !event.isCanceled() && event.getVanillaEvent() == GameEvent.NOTE_BLOCK_PLAY) {
                vibrations.add(BlockPos.containing(event.getEventPosition()));
            }
        }

        void clear() { tones.clear(); vibrations.clear(); events.clear(); }
        @Override public void close() { MinecraftForge.EVENT_BUS.unregister(this); }
    }

    @GameTest(template = "arena", batch = "knife_instrument_note", timeoutTicks = 80)
    public static void originalPitchMovesToStoneAndThenDiamond(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(5, 3, 5));
        var stone = h.absolutePos(new BlockPos(8, 3, 5));
        var user = actor(h, stone);
        level.setBlockAndUpdate(origin.below(), Blocks.GOLD_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(origin, Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE, 17)
                .setValue(NoteBlock.INSTRUMENT, NoteBlockInstrument.BELL));
        level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        var source = level.getBlockState(origin);
        try (var probe = new Probe(level)) {
            h.assertTrue(source.triggerEvent(level, origin, 0, 0) && probe.tones.size() == 1,
                    "The real note block must emit exactly one record-channel tone");
            var expected = probe.tones.get(0);
            h.assertTrue(expected.id.equals(NoteBlockInstrument.BELL.getSoundEvent().value().getLocation())
                    && Math.abs(expected.pitch - NoteBlock.getPitchFromNote(17)) < 1e-5, "Wrong original instrument");
            probe.clear();
            var paper = detach(h, user, origin, BlockEssence.MUSIC);
            source.attack(level, origin, user);
            source.use(level, user, MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(origin), Direction.UP, origin, false));
            h.assertTrue(!source.triggerEvent(level, origin, 0, 0) && level.getBlockState(origin).getValue(NoteBlock.NOTE) == 17
                    && probe.tones.isEmpty() && probe.vibrations.isEmpty() && probe.events.isEmpty(),
                    "A severed note block still tunes, plays or vibrates");
            installAndPlay(h, user, stone, paper);
            h.assertTrue(probe.tones.equals(List.of(expected)) && probe.vibrations.equals(List.of(stone))
                    && probe.events.size() == 1 && probe.events.get(0).getVanillaNoteId() == 17,
                    "Stone lost note pitch, Forge callback or vibration " + probe.tones + " " + probe.vibrations);
            var recovered = detach(h, user, stone, BLOCK_RECOVER_ABILITY);
            ItemStack diamond = new ItemStack(Items.DIAMOND);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(diamond, recovered), "Cannot move note to a diamond");
            user.setItemInHand(MAIN_HAND, ItemStack.of(diamond.save(new CompoundTag())));
            probe.clear();
            NativeMobMechanicEngine.castActiveSkill(user, false);
            h.assertTrue(probe.tones.equals(List.of(expected)) && probe.events.size() == 1
                    && probe.events.get(0).getInstrument() == NoteBlockInstrument.BELL && probe.vibrations.size() == 1
                    && user.getMainHandItem().is(Items.DIAMOND), "Saved diamond lost note or actual carrier " + probe.tones);
            probe.clear();
            probe.cancel = true;
            h.assertTrue(!BlockInstrumentPower.activate(level, Vec3.atCenterOf(stone), user, source)
                    && probe.events.size() == 1 && probe.tones.isEmpty() && probe.vibrations.isEmpty(),
                    "Forge cancellation must prevent both sound and vibration");
        } finally {
            clearBlockMask(level, origin);
            clearBlockMask(level, stone);
            level.removeBlock(origin, false);
            level.removeBlock(origin.below(), false);
            level.removeBlock(stone, false);
            user.getInventory().clearContent();
        }
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_instrument_cataclysm", timeoutTicks = 80)
    public static void cataclysmInstrumentSurvivesPaperAndItemSave(GameTestHelper h) {
        var level = h.getLevel();
        var actor = actor(h, h.absolutePos(new BlockPos(5, 3, 5)));
        var pos = h.absolutePos(new BlockPos(7, 3, 5));
        var head = ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse("cataclysm:draugr_head"));
        h.assertTrue(head != null && head != Blocks.AIR, "Expected the real Cataclysm head");
        level.setBlockAndUpdate(pos, Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE, 21));
        level.setBlockAndUpdate(pos.above(), head.defaultBlockState());
        BlockState source = level.getBlockState(pos);
        var instrument = source.getValue(NoteBlock.INSTRUMENT);
        h.assertTrue(instrument == head.defaultBlockState().instrument(), "Head did not supply its instrument");
        var original = instrument.getSoundEvent().value().getLocation();
        var diamond = new ItemStack(Items.DIAMOND);
        var paper = detach(h, actor, pos, BlockEssence.MUSIC);
        clearBlockMask(level, pos);
        level.removeBlock(pos.above(), false);
        level.removeBlock(pos, false);
        h.assertTrue(original.getNamespace().equals("cataclysm") && BlockInstrumentPower.supports(source)
                && ConceptItemGrafting.graftTraitOntoItem(diamond, paper),
                "Cannot transfer Cataclysm's added note-block instrument");
        actor.setItemInHand(MAIN_HAND, ItemStack.of(diamond.save(new CompoundTag())));
        try (var probe = new Probe(level)) {
            NativeMobMechanicEngine.castActiveSkill(actor, false);
            h.assertTrue(probe.tones.equals(List.of(new Tone(original, 1f))) && probe.vibrations.size() == 1
                    && probe.events.size() == 1 && probe.events.get(0).getInstrument() == instrument,
                    "Custom untunable sound became a vanilla fallback " + probe.tones);
        } finally {
            actor.getInventory().clearContent();
        }
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_instrument_head", timeoutTicks = 80)
    public static void severingTheActualModHeadLeavesItsBlockEntityInPlace(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5, 3, 5));
        var stone = h.absolutePos(new BlockPos(8, 3, 5));
        var player = actor(h, stone);
        var head = ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse("cataclysm:draugr_head"));
        h.assertTrue(head != null && head != Blocks.AIR, "Expected the mod's head");
        level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.NOTE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), head.defaultBlockState());
        var source = level.getBlockState(pos);
        var skull = level.getBlockEntity(pos.above());
        h.assertTrue(skull != null, "Expected skull data on the actual block");
        var original = skull.saveWithoutMetadata();
        try (var probe = new Probe(level)) {
            h.assertTrue(source.triggerEvent(level, pos, 0, 0) && probe.tones.size() == 1,
                    "The placed head did not make the original note block speak");
            var tone = probe.tones.get(0);
            probe.clear();
            var paper = detach(h, player, pos.above(), BlockEssence.MUSIC);
            var base = collectBlockEntries(level, pos).stream().filter(e -> e.traitBit() == BlockEssence.MUSIC).findFirst();
            h.assertTrue(base.isEmpty() || !severBlockTrait(level, pos, BlockEssence.MUSIC, base.get().keyId(), player),
                    "A silent note block let the player duplicate its detached head's voice");
            source.attack(level, pos, player);
            h.assertTrue(!source.triggerEvent(level, pos, 0, 0) && probe.tones.isEmpty() && probe.vibrations.isEmpty(),
                    "A severed head still supplied its original sound");
            installAndPlay(h, player, stone, paper);
            h.assertTrue(probe.tones.equals(List.of(tone)) && probe.vibrations.equals(List.of(stone))
                    && level.getBlockEntity(pos.above()) == skull && original.equals(skull.saveWithoutMetadata()),
                    "Head identity, contents or the transferred sound changed");
        } finally {
            clearBlockMask(level, pos.above());
            clearBlockMask(level, stone);
            level.removeBlock(pos.above(), false);
            level.removeBlock(pos, false);
            level.removeBlock(stone, false);
        }
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_instrument_bell", timeoutTicks = 100)
    public static void stoneBellWritesVillagerMemoryAndResonatesLater(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(5, 3, 5));
        var stone = h.absolutePos(new BlockPos(8, 3, 5));
        var user = actor(h, stone);
        level.setBlockAndUpdate(origin.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(origin, Blocks.BELL.defaultBlockState());
        level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        var villager = h.spawnWithNoFreeWill(EntityType.VILLAGER, 6, 3, 8);
        var raider = h.spawnWithNoFreeWill(EntityType.PILLAGER, 10, 3, 8);
        var sheet = detach(h, user, origin, BlockEssence.MUSIC);
        h.assertTrue(!((BellBlock) Blocks.BELL).attemptToRing(user, level, origin, Direction.NORTH)
                && villager.getBrain().getMemory(MemoryModuleType.HEARD_BELL_TIME).isEmpty(),
                "Severed source still alerted the village");
        long start = level.getGameTime();
        installAndPlay(h, user, stone, sheet);
        h.assertTrue(villager.getBrain().getMemory(MemoryModuleType.HEARD_BELL_TIME).orElse(-1L) == start
                && !raider.hasEffect(MobEffects.GLOWING), "Bell must alert villagers before highlighting raiders");
        var probe = new Probe(level);
        h.runAfterDelay(52, () -> {
            probe.close();
            try {
                h.assertTrue(probe.resonance.equals(List.of(stone)) && raider.hasEffect(MobEffects.GLOWING)
                        && !villager.hasEffect(MobEffects.GLOWING) && level.getBlockState(stone).is(Blocks.STONE),
                        "Missing original delayed resonance at stone " + probe.resonance);
            } finally {
                clearBlockMask(level, origin);
                clearBlockMask(level, stone);
                level.removeBlock(origin, false);
                level.removeBlock(origin.below(), false);
                level.removeBlock(stone, false);
                villager.discard();
                raider.discard();
            }
            h.succeed();
        });
    }
}
