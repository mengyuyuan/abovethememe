package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockEssence;
import com.abovethememe.core.conceptknife.BlockSkillGrafts;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeLegacyInstrumentGameTest {
    @GameTest(template = "arena", batch = "knife_bell_legacy", timeoutTicks = 100)
    public static void onlyTheTransplantedBellResonatesOnMutedHosts(GameTestHelper h) {
        var level = h.getLevel();
        var oldSound = h.absolutePos(new BlockPos(5, 3, 5));
        var oldRule = oldSound.east(3);
        var bells = List.of(oldSound, oldRule);
        var actor = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "LegacyBell"));
        actor.moveTo(oldSound.getX() + 1.5, oldSound.getY(), oldSound.getZ() + 1.5);
        actor.getAbilities().mayBuild = true;
        actor.getAbilities().instabuild = false;
        var villager = h.spawnWithNoFreeWill(EntityType.VILLAGER, 6, 3, 8);
        var raider = h.spawnWithNoFreeWill(EntityType.PILLAGER, 10, 3, 8);
        for (BlockPos pos : bells) {
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos, Blocks.BELL.defaultBlockState());
            setBlockFlag(level, pos, pos.equals(oldSound) ? BLOCK_SOUND_EMIT : BLOCK_SPECIAL);
            h.assertTrue(!((BellBlock) Blocks.BELL).attemptToRing(actor, level, pos, Direction.NORTH)
                    && villager.getBrain().getMemory(MemoryModuleType.HEARD_BELL_TIME).isEmpty(),
                    "Physical bell still rang under a legacy mask");
        }
        var paper = BlockEssence.paper(Blocks.BELL.defaultBlockState(), BlockEssence.MUSIC);
        h.assertTrue(BlockSkillGrafts.install(level, actor, oldSound, paper, true).consumesAction() && paper.isEmpty(),
                "Could not transplant the bell");
        var monitor = new KnifeBlockInstrumentGameTest.Probe(level);
        for (BlockPos pos : bells) level.setBlockAndUpdate(pos.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.runAfterDelay(52, () -> {
            try {
                h.assertTrue(monitor.resonance.equals(List.of(oldSound)) && raider.hasEffect(MobEffects.GLOWING)
                        && !villager.hasEffect(MobEffects.GLOWING)
                        && villager.getBrain().getMemory(MemoryModuleType.HEARD_BELL_TIME).isPresent()
                        && bells.stream().allMatch(p -> level.getBlockEntity(p) instanceof BellBlockEntity b && !b.shaking),
                        "Expected exactly one delayed resonance from the graft " + monitor.resonance);
            } finally {
                monitor.close();
                for (BlockPos pos : bells) {
                    level.removeBlock(pos.west(), false);
                    clearBlockMask(level, pos);
                    level.removeBlock(pos, false);
                    level.removeBlock(pos.below(), false);
                }
                villager.discard();
                raider.discard();
            }
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_instrument_legacy", timeoutTicks = 60)
    public static void oldMasksSilenceOnlyTheOriginalInstrumentOnRedstone(GameTestHelper h) {
        var level = h.getLevel();
        var oldSound = h.absolutePos(new BlockPos(5, 3, 5));
        var oldRule = oldSound.south(3);
        var stone = oldSound.east(3);
        var bases = List.of(oldSound, oldRule, stone);
        var actor = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "LegacyTransfer"));
        actor.moveTo(oldSound.getX() + 1.5, oldSound.getY(), oldSound.getZ() + 1.5);
        actor.getAbilities().mayBuild = true;
        actor.getAbilities().instabuild = false;
        var note = Blocks.NOTE_BLOCK.defaultBlockState();
        for (BlockPos pos : bases) {
            level.setBlockAndUpdate(pos, pos.equals(stone) ? Blocks.STONE.defaultBlockState() : note);
        }
        setBlockFlag(level, oldSound, BLOCK_SOUND_EMIT);
        setBlockFlag(level, oldRule, BLOCK_SPECIAL);
        var monitor = new KnifeBlockInstrumentGameTest.Probe(level);
        try {
            for (var pos : List.of(oldSound, oldRule)) {
                var state = level.getBlockState(pos);
                state.attack(level, pos, actor);
                state.use(level, actor, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
                h.assertTrue(!state.triggerEvent(level, pos, 0, 0) && level.getBlockState(pos).getValue(NoteBlock.NOTE) == 0,
                        "Legacy source still tunable or queued sound escaped");
            }
            // The muted instrument itself can receive another voice. Only that voice and the stone may play.
            for (var pos : List.of(oldRule, stone)) {
                var paper = BlockEssence.paper(note.setValue(NoteBlock.NOTE, 18), BlockEssence.MUSIC);
                h.assertTrue(BlockSkillGrafts.install(level, actor, pos, paper, true).consumesAction() && paper.isEmpty(),
                        "Could not graft a new melody");
            }
            for (BlockPos pos : bases) level.setBlockAndUpdate(pos.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        } catch (RuntimeException | Error failure) {
            monitor.close();
            throw failure;
        }
        h.runAfterDelay(8, () -> {
            try {
                h.assertTrue(monitor.events.size() == 2 && monitor.tones.size() == 2 && monitor.vibrations.size() == 2
                        && monitor.vibrations.containsAll(List.of(oldRule, stone))
                        && monitor.events.stream().allMatch(e -> e.getVanillaNoteId() == 18),
                        "Power played a severed voice or lost a graft " + monitor.vibrations);
            } finally {
                monitor.close();
                for (BlockPos pos : bases) {
                    level.removeBlock(pos.west(), false);
                    clearBlockMask(level, pos);
                    level.removeBlock(pos, false);
                }
            }
            h.succeed();
        });
    }
}
