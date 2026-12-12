package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.RecordItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** A record is a registry reference only. No inventory, item tag or block entity is grafted. */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class BlockJukeboxPower {
    public static final String TRACK = "record_id";
    private static final int MAX_SONGS_PER_LEVEL = 128;
    private static final Map<ServerLevel, Map<Object, Song>> ACTIVE = new IdentityHashMap<>();
    private static final ThreadLocal<Binding> CARRIER = new ThreadLocal<>();

    private BlockJukeboxPower() {}

    public interface Stop {
        void abovethememe$stopRecord();
    }

    public static String track(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof JukeboxBlockEntity box)) return "";
        return id(box.getFirstItem());
    }

    private static String id(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof RecordItem record)) return "";
        var name = ForgeRegistries.ITEMS.getKey(record);
        return name != null && name.toString().length() <= 180 ? name.toString() : "";
    }

    @Nullable
    private static RecordItem resolve(String id) {
        if (id.isEmpty() || id.length() > 180) return null;
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && ForgeRegistries.ITEMS.getValue(key) instanceof RecordItem record ? record : null;
    }

    public static boolean supports(String id) {
        return id.isEmpty() || resolve(id) != null;
    }

    public static String label(String id) {
        if (id.isEmpty()) return "唱片机 · 读取副手唱片";
        var record = resolve(id);
        return "唱片机 · " + (record == null ? id : record.getDisplayName().getString());
    }

    public static void sever(ServerLevel level, BlockPos pos) {
        if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof JukeboxBlockEntity box
                && box.isRecordPlaying()) ((Stop) box).abovethememe$stopRecord();
    }

    public static boolean muted(JukeboxBlockEntity box) {
        return box.getLevel() != null && !detached(box)
                && BlockInstrumentPower.severedInstrument(box.getLevel(), box.getBlockPos());
    }

    public static boolean detached(JukeboxBlockEntity box) {
        return box instanceof DetachedJukebox;
    }

    private record Binding(Object anchor, BooleanSupplier attached) {}

    static boolean fromCarrier(Object anchor, BooleanSupplier attached, BooleanSupplier cast) {
        if (CARRIER.get() != null) return false;
        CARRIER.set(new Binding(anchor, attached));
        try {
            return cast.getAsBoolean();
        } finally {
            CARRIER.remove();
        }
    }

    // Vanilla owns start, periodic JUKEBOX_PLAY and NOTE particles, the song's declared
    // duration (including its end padding), JUKEBOX_STOP_PLAY and positional music packets.
    // This block entity is never installed or ticked by a chunk. It cannot supply inventory.
    private static final class DetachedJukebox extends JukeboxBlockEntity {
        private final ItemStack disc;

        DetachedJukebox(ServerLevel level, BlockPos pos, BlockState source, RecordItem record) {
            super(pos, source.setValue(JukeboxBlock.HAS_RECORD, true));
            disc = new ItemStack(record);
            setLevel(level);
        }

        @Override public ItemStack getItem(int slot) { return slot == 0 ? disc : ItemStack.EMPTY; }
        @Override public void setChanged() {} // No chunk save or comparator update for this virtual source.
    }

    private record Song(Binding binding, DetachedJukebox box, String selection, long started, List<UUID> listeners) {}

    static boolean activate(ServerLevel level, BlockPos pos, @Nullable LivingEntity actor, BlockState source,
                            String selection) {
        Binding binding = CARRIER.get();
        if (binding == null) binding = actor == null
                ? new Binding(pos, () -> level.isLoaded(pos))
                : new Binding(actor, actor::isAlive);
        Map<Object, Song> songs = ACTIVE.computeIfAbsent(level, ignored -> new HashMap<>());
        Song old = songs.get(binding.anchor);
        if (old != null) {
            finish(level, songs, old);
            // The second activation stops even when the sample disc has been put away.
            if (old.selection.equals(selection)) return true;
        }
        RecordItem record = resolve(selection.isEmpty() && actor != null ? id(actor.getOffhandItem()) : selection);
        if (record == null) {
            if (actor instanceof ServerPlayer user) user.displayClientMessage(Component.literal(selection.isEmpty()
                    ? "副手拿一张唱片再播放，唱片会保留" : "缺少唱片 · " + selection), true);
            return false;
        }
        if (songs.size() >= MAX_SONGS_PER_LEVEL || !binding.attached.getAsBoolean()
                || level.getBlockEntity(pos) instanceof JukeboxBlockEntity real && real.isRecordPlaying()) return false;
        // Client music is keyed by origin, so two owners must never stop each other's stream.
        for (Song song : songs.values()) if (song.box.getBlockPos().equals(pos)) return false;
        var box = new DetachedJukebox(level, pos, source, record);
        List<UUID> listeners = level.players().stream().filter(p -> nearby(p, pos)).map(Entity::getUUID).toList();
        Song song = new Song(binding, box, selection, level.getGameTime(), listeners);
        songs.put(binding.anchor, song);
        try {
            box.startPlaying();
            if (box.isRecordPlaying() && songs.get(binding.anchor) == song) {
                if (actor instanceof Player player) player.awardStat(Stats.PLAY_RECORD);
                return true;
            }
        } catch (RuntimeException | LinkageError incompatible) {
            AboveTheMemeMod.LOGGER.debug("Unable to play record at {}", pos, incompatible);
        }
        finish(level, songs, song);
        return false;
    }

    private static boolean nearby(ServerPlayer player, BlockPos pos) {
        return player.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) < 64 * 64;
    }

    /** A newly started physical disc takes priority over a graft at the same coordinates. */
    public static void physicalStart(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) return;
        var songs = ACTIVE.get(server);
        if (songs == null) return;
        for (Song song : songs.values()) {
            if (song.box.getBlockPos().equals(pos)) {
                finish(server, songs, song);
                return;
            }
        }
    }

    private static void finish(ServerLevel level, Map<Object, Song> songs, Song song) {
        if (!songs.remove(song.binding.anchor, song)) return;
        var pos = song.box.getBlockPos();
        try {
            if (song.box.isRecordPlaying()) ((Stop) (Object) song.box).abovethememe$stopRecord();
        } catch (RuntimeException | LinkageError incompatible) {
            AboveTheMemeMod.LOGGER.debug("Detached jukebox stopped at {}", pos, incompatible);
            level.levelEvent(net.minecraft.world.level.block.LevelEvent.SOUND_STOP_JUKEBOX_SONG, pos, 0);
        }
        // Vanilla only sends STOP within 64 blocks. Also close the stream for original
        // listeners who walked outside the broadcast radius before the host was removed.
        for (UUID id : song.listeners) {
            var player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null && player.level() == level && !nearby(player, pos)) {
                player.connection.send(new ClientboundLevelEventPacket(
                        net.minecraft.world.level.block.LevelEvent.SOUND_STOP_JUKEBOX_SONG, pos, 0, false));
            }
        }
    }

    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        Map<Object, Song> songs = ACTIVE.get(level);
        if (songs == null) return;
        for (Song song : List.copyOf(songs.values())) {
            var binding = song.binding;
            var box = song.box;
            BlockPos pos = box.getBlockPos();
            if (songs.get(binding.anchor) != song) continue;
            try {
                if (!level.isLoaded(pos) || binding.anchor instanceof Entity entity
                        && (entity.level() != level || !entity.isAlive() || entity.isRemoved() || entity.isSpectator())
                        || !binding.attached.getAsBoolean()) {
                    finish(level, songs, song);
                    continue;
                }
                if (level.getGameTime() == song.started) continue;
                JukeboxBlockEntity.playRecordTick(level, pos, box.getBlockState(), box);
                if (box.isRecordPlaying()) continue;
            } catch (RuntimeException | LinkageError incompatible) {
                AboveTheMemeMod.LOGGER.debug("Record tick failed at {}", pos, incompatible);
            }
            finish(level, songs, song);
        }
        if (songs.isEmpty()) ACTIVE.remove(level, songs);
    }

    private static void end(Entity host) {
        if (!(host.level() instanceof ServerLevel level)) return;
        var songs = ACTIVE.get(level);
        if (songs == null) return;
        Song song = songs.get(host);
        if (song != null) finish(level, songs, song);
    }

    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) { end(event.getEntity()); }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { end(event.getEntity()); }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var songs = ACTIVE.remove(level);
        if (songs != null) for (Song song : List.copyOf(songs.values())) finish(level, songs, song);
    }

    @SubscribeEvent public static void stop(ServerStoppedEvent event) {
        ACTIVE.keySet().removeIf(level -> level.getServer() == event.getServer());
    }
}
