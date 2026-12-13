package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;

/**
 * The viewer's own blade reveals concept diagnostics. Do not gate gameplay or
 * synchronization on this check: a player can pick up a blade in a loaded chunk.
 */
public final class ConceptSight {
    private ConceptSight() {}

    public static boolean canSee(@Nullable Player viewer) {
        return viewer != null && ConceptKnifeDispatcher.hasConceptKnifeInInventory(viewer);
    }

    public static void tell(@Nullable Player viewer, Component message, boolean overlay) {
        if (canSee(viewer)) viewer.displayClientMessage(message, overlay);
    }

    public static void chat(@Nullable Player viewer, Component message) {
        if (canSee(viewer)) viewer.sendSystemMessage(message);
    }

    public static void particles(ServerLevel sl, ParticleOptions particle, double x, double y, double z,
                                 int count, double dx, double dy, double dz, double speed) {
        for (var viewer : sl.players()) {
            if (viewer.distanceToSqr(x,y,z) <= 32 * 32 && canSee(viewer)) {
                sl.sendParticles(viewer, particle, false, x,y,z, count, dx,dy,dz, speed);
            }
        }
    }

    public static void sound(ServerLevel sl, BlockPos pos, SoundEvent sound, SoundSource source,
                             float volume, float pitch) {
        sound(sl, pos.getX()+.5, pos.getY()+.5, pos.getZ()+.5, sound, source, volume, pitch);
    }

    public static void sound(ServerLevel sl, double x, double y, double z, SoundEvent sound,
                             SoundSource source, float volume, float pitch) {
        double reach = sound.getRange(volume);
        ClientboundSoundPacket packet = null;
        for (var viewer : sl.players()) {
            if (viewer.distanceToSqr(x,y,z) > reach * reach || !canSee(viewer)) continue;
            if (packet == null) packet = new ClientboundSoundPacket(
                    BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), source, x,y,z, volume,pitch,sl.random.nextLong());
            viewer.connection.send(packet);
        }
    }
}
