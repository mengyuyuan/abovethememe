package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.level.NoteBlockEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** A captured instrument plays at the new origin, without replacing the receiving block or its block entity. */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class BlockInstrumentPower {
    private static final int MAX_BELLS = 128;
    private static final Map<ServerLevel, Map<BlockPos, Ring>> BELLS = new IdentityHashMap<>();
    private static final ThreadLocal<Playback> NOTE = new ThreadLocal<>();
    private static final ThreadLocal<DetachedBell> BELL = new ThreadLocal<>();
    private static final String[] SCALE = {"C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B"};

    private BlockInstrumentPower() {}

    public static boolean supports(BlockState source) {
        if (source == null) return false;
        if (source.getBlock() instanceof JukeboxBlock) return source.hasProperty(JukeboxBlock.HAS_RECORD);
        if (source.getBlock() instanceof BellBlock) return source.hasProperty(BellBlock.FACING);
        // Custom player-head sounds live in a separate block entity. Do not import its profile/NBT.
        if (source.getBlock() instanceof NoteBlock) {
            return source.hasProperty(NoteBlock.NOTE) && source.hasProperty(NoteBlock.INSTRUMENT)
                    && !source.getValue(NoteBlock.INSTRUMENT).hasCustomSound();
        }
        NoteBlockInstrument voice = source.instrument();
        return voice != null && voice.worksAboveNoteBlock() && !voice.hasCustomSound();
    }

    public static boolean severedInstrument(Level level, BlockPos pos) {
        return BlockEssence.severed(level, pos, BlockEssence.MUSIC
                | BlockMechanicManager.BLOCK_SPECIAL | BlockMechanicManager.BLOCK_SOUND_EMIT);
    }

    /** A head supplies a voice to the note block beneath it. Its physical block and NBT stay untouched. */
    public static boolean muted(Level level, BlockPos pos, BlockState note) {
        return severedInstrument(level, pos)
                || note.getValue(NoteBlock.INSTRUMENT).worksAboveNoteBlock()
                && BlockEssence.severed(level, pos.above(), BlockEssence.MUSIC);
    }

    public static String label(BlockState source) {
        if (!supports(source)) return "";
        if (source.getBlock() instanceof JukeboxBlock) return BlockJukeboxPower.label("");
        if (source.getBlock() instanceof BellBlock) return "鸣钟 · 村民警报与袭击者共鸣";
        if (!(source.getBlock() instanceof NoteBlock)) return "头颅拟声 · " + source.getBlock().getName().getString();
        NoteBlockInstrument instrument = source.getValue(NoteBlock.INSTRUMENT);
        String name = switch (instrument.getSerializedName()) {
            case "harp" -> "竖琴";
            case "basedrum" -> "低音鼓";
            case "snare" -> "小军鼓";
            case "hat" -> "踩镲";
            case "bass" -> "贝斯";
            case "flute" -> "长笛";
            case "bell" -> "钟琴";
            case "guitar" -> "吉他";
            case "chime" -> "风铃";
            case "xylophone" -> "木琴";
            case "iron_xylophone" -> "铁琴";
            case "cow_bell" -> "牛铃";
            case "didgeridoo" -> "迪吉里杜管";
            case "bit" -> "电子音";
            case "banjo" -> "班卓琴";
            case "pling" -> "拨弦";
            default -> instrument.getSerializedName();
        };
        if (!instrument.isTunable()) return "拟声 · " + name;
        int note = source.getValue(NoteBlock.NOTE);
        return name + " · " + SCALE[(note + 6) % 12] + "（音阶 " + note + "）";
    }

    public static boolean activate(ServerLevel level, Vec3 center, @Nullable LivingEntity actor, BlockState source) {
        return activate(level, center, actor, source, null);
    }

    public static boolean activate(ServerLevel level, Vec3 center, @Nullable LivingEntity actor, BlockState source,
                                   @Nullable CompoundTag paper) {
        if (!supports(source) || center == null || !Double.isFinite(center.lengthSqr())
                || actor != null && (actor.level() != level || actor.isSpectator())) return false;
        BlockPos pos = BlockPos.containing(center);
        if (!level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        if (source.getBlock() instanceof JukeboxBlock) return BlockJukeboxPower.activate(level, pos, actor, source,
                paper == null ? "" : paper.getString(BlockJukeboxPower.TRACK));
        if (source.getBlock() instanceof BellBlock bell) return ring(level, pos, actor, source, bell);
        BlockState note = source.getBlock() instanceof NoteBlock ? source
                : Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.INSTRUMENT, source.instrument());
        return play(level, pos, actor, note);
    }

    private static final class Playback {
        final ServerLevel level;
        final BlockPos pos;
        final BlockState source;
        NoteBlockEvent.Play event;
        Playback(ServerLevel level, BlockPos pos, BlockState source) {
            this.level = level;
            this.pos = pos;
            this.source = source;
        }
    }

    public static boolean playing(Level level, BlockPos pos, BlockState state) {
        Playback active = NOTE.get();
        return active != null && active.level == level && active.pos.equals(pos) && active.source == state;
    }

    @SubscribeEvent
    public static void rememberNote(NoteBlockEvent.Play event) {
        Playback active = NOTE.get();
        if (active != null && event.getLevel() == active.level && event.getPos().equals(active.pos)
                && event.getState() == active.source && active.event == null) active.event = event;
    }

    private static boolean play(ServerLevel level, BlockPos pos, @Nullable LivingEntity actor, BlockState state) {
        NoteBlockInstrument instrument = state.getValue(NoteBlock.INSTRUMENT);
        if (NOTE.get() != null || (!instrument.worksAboveNoteBlock() && !level.getBlockState(pos.above()).isAir())) return false;
        Playback play = new Playback(level, pos, state);
        NOTE.set(play);
        try {
            // Calling the real event target preserves Forge cancellation, note edits, sound holders
            // and modded instruments. Queueing a block event would instead check the receiver's type.
            if (!state.triggerEvent(level, pos, 0, 0)) return false;
            level.gameEvent(actor, GameEvent.NOTE_BLOCK_PLAY, pos);
            if (actor instanceof Player player) player.awardStat(Stats.PLAY_NOTEBLOCK);
            // The block event normally renders this on clients. Detached instruments have no client block event.
            int key = play.event == null ? state.getValue(NoteBlock.NOTE) : play.event.getVanillaNoteId();
            if ((play.event == null ? instrument : play.event.getInstrument()).isTunable()) {
                level.sendParticles(ParticleTypes.NOTE, pos.getX() + .5, pos.getY() + 1.2, pos.getZ() + .5,
                        0, key / 24.0, 0, 0, 1);
            }
            return true;
        } finally {
            NOTE.remove();
        }
    }

    private static final class DetachedBell extends BellBlockEntity {
        boolean struck;
        DetachedBell(BlockPos pos, BlockState source) { super(pos, source); }

        @Override public void onHit(Direction direction) {
            // A normal queued event is dropped if the receiver is not itself a bell.
            struck = triggerEvent(BellBlock.EVENT_BELL_RING, direction.get3DDataValue());
        }
    }

    @Nullable
    public static BellBlockEntity detached(Level level, BlockPos pos, BellBlock source) {
        DetachedBell bell = BELL.get();
        return bell != null && bell.getLevel() == level && bell.getBlockPos().equals(pos)
                && bell.getBlockState().is(source) ? bell : null;
    }

    private record Ring(DetachedBell bell, BlockState state, long start) {}

    private static boolean ring(ServerLevel level, BlockPos pos, @Nullable LivingEntity actor,
                                BlockState state, BellBlock block) {
        if (BELL.get() != null) return false;
        // A BellBlock subclass may own a completely different type of block entity.
        // Let its real onHit callback see its own state and machine, never the host.
        if (block != Blocks.BELL) {
            var machine = VirtualMachineScope.create(level, pos, state, null);
            if (machine != null) {
                var hit = new BlockHitResult(Vec3.atCenterOf(pos), state.getValue(BellBlock.FACING), pos, false);
                try {
                    if (VirtualMachineScope.call(level, pos, state, machine, () ->
                            block.onHit(level, state, hit, actor instanceof Player p ? p : null, false))) return true;
                } catch (RuntimeException | LinkageError incompatible) {
                    AboveTheMemeMod.LOGGER.debug("Unable to ring detached {} at {}", state, pos, incompatible);
                } finally {
                    machine.setRemoved();
                }
            }
            return ring(level, pos, actor, Blocks.BELL.withPropertiesOf(state), (BellBlock)Blocks.BELL);
        }
        Map<BlockPos, Ring> active = BELLS.computeIfAbsent(level, k -> new HashMap<>());
        Ring old = active.get(pos);
        if (old == null && active.size() >= MAX_BELLS) return false;
        DetachedBell bell = old != null && old.state == state ? old.bell : new DetachedBell(pos, state);
        bell.setLevel(level);
        bell.struck = false;
        Direction facing = state.getValue(BellBlock.FACING);
        BELL.set(bell);
        try {
            // Preserve the real collision callback, Forge sound / vibration, statistics and mod hooks.
            if (actor instanceof Player player) {
                var hit = new BlockHitResult(Vec3.atCenterOf(pos), facing, pos, false);
                block.onHit(level, state, hit, player, false);
            } else {
                block.attemptToRing(actor, level, pos, facing);
            }
        } finally {
            BELL.remove();
        }
        if (bell.struck) active.put(pos, new Ring(bell, state, level.getGameTime()));
        return bell.struck;
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        Map<BlockPos, Ring> active = BELLS.get(level);
        if (active == null) return;
        long now = level.getGameTime();
        for (Ring ring : List.copyOf(active.values())) {
            BlockPos pos = ring.bell.getBlockPos();
            if (now == ring.start) continue;
            if (now < ring.start || now - ring.start > 100 || !level.isLoaded(pos) || ring.bell.isRemoved()) {
                active.remove(pos, ring);
                continue;
            }
            try {
                BellBlockEntity.serverTick(level, pos, ring.state, ring.bell);
                if (!ring.bell.shaking) active.remove(pos, ring);
            } catch (RuntimeException | LinkageError incompatible) {
                active.remove(pos, ring);
                AboveTheMemeMod.LOGGER.debug("Detached bell stopped at {}", pos, incompatible);
            }
        }
        if (active.isEmpty()) BELLS.remove(level);
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) BELLS.remove(level);
    }

    @SubscribeEvent public static void stop(ServerStoppedEvent event) {
        BELLS.keySet().removeIf(level -> level.getServer() == event.getServer());
    }
}
