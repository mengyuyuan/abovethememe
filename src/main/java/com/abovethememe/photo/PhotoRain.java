package com.abovethememe.photo;

import com.abovethememe.mixin.client.PhotoChannels;
import com.abovethememe.mixin.client.PhotoSoundAccess;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;

/** A local environmental loop. Only pause the channel owned by this particular print. */
final class PhotoRain extends AbstractTickableSoundInstance {
    private static final Minecraft mc=Minecraft.getInstance();
    private static PhotoRain loop;
    private final UUID photo;
    private final boolean inside,sheltered;
    private final int seek;
    private boolean held;
    private int idle;

    private PhotoRain(CompoundTag packet,boolean roof,float gain) {
        super(roof?SoundEvents.WEATHER_RAIN_ABOVE:SoundEvents.WEATHER_RAIN,SoundSource.WEATHER,RandomSource.create());
        photo=packet.getUUID("Id");
        seek=packet.getInt("Seek");
        inside=packet.getBoolean("Inside");
        sheltered=roof;
        volume=gain;
        relative=true;
        looping=true;
        attenuation=Attenuation.NONE;
    }
    @Override public void tick() {}
    static void clear() {
        if (loop==null) return;
        loop.stop();
        mc.getSoundManager().stop(loop);
        loop=null;
    }
    private void hold(boolean pause) {
        if (held==pause) return;
        var engine=((PhotoSoundAccess)(Object)mc.getSoundManager()).above$engine();
        var handle=((PhotoChannels)(Object)engine).above$channels().get(this);
        if (handle!=null) {
            handle.execute(c->{ if (pause) c.pause(); else c.unpause(); });
            held=pause;
        }
    }
    static void update(CompoundTag packet,PhotoWeather.Sky sky) {
        boolean studio=packet.getBoolean("Inside");
        if (mc.player==null || mc.level==null || sky==null || sky.rain()==0 ||
                (studio?!PhotoSky.active():!(mc.screen instanceof PhotoScreen)) ||
                mc.options.getSoundSourceVolume(SoundSource.MASTER)==0 || mc.options.getSoundSourceVolume(SoundSource.WEATHER)==0) {
            clear();
            return;
        }
        var at=PhotoView.active()?mc.gameRenderer.getMainCamera().getBlockPosition():mc.player.blockPosition();
        int x=at.getX(),z=at.getZ();
        int type=studio?PhotoSky.type(packet.getIntArray(PhotoWeather.GRID),x,z):packet.getInt(PhotoWeather.GRID);
        if (type!=1) { clear(); return; }
        boolean roof=studio && mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING,x,z)>
                (PhotoView.active()?mc.gameRenderer.getMainCamera().getPosition().y:mc.player.getEyeY());
        float gain=sky.rain()*(roof?.075f:.26f)*(studio?1:.55f);
        boolean pause=!packet.getBoolean("Playing") || mc.isPaused();
        if (loop!=null && (!loop.photo.equals(packet.getUUID("Id")) || studio!=loop.inside || roof!=loop.sheltered
                || packet.getInt("Seek")!=loop.seek)) clear();
        if (loop!=null && !mc.getSoundManager().isActive(loop) && ++loop.idle>=20) clear();
        if (loop==null) {
            if (pause) return;
            loop=new PhotoRain(packet,roof,gain);
            mc.getSoundManager().play(loop);
        }
        loop.volume=gain;
        loop.hold(pause);
    }
}
