package com.abovethememe.core.conceptknife;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class BlockContactGameTest {
    @GameTest(template="arena",batch="block_contact",timeoutTicks=100)
    public static void flintOnCampfire(GameTestHelper h) {
        ready(h,()->new BlockContactGameTestCases(h).flint());
    }

    @GameTest(template="arena",batch="block_contact",timeoutTicks=100)
    public static void offhandAxeOnLogAndCopper(GameTestHelper h) {
        ready(h,()->new BlockContactGameTestCases(h).axe());
    }

    @GameTest(template="arena",batch="block_contact",timeoutTicks=100)
    public static void redDyeOnSheep(GameTestHelper h) {
        ready(h,()->new BlockContactGameTestCases(h).dye());
    }

    @GameTest(template="arena",batch="block_contact",timeoutTicks=100)
    public static void creativeDyeOnSheep(GameTestHelper h) {
        ready(h,()->new BlockContactGameTestCases(h).creativeDye());
    }

    public static final class ContactSoundProbe implements AutoCloseable {
        final ServerLevel level;
        final ArrayList<BlockContactGameTestCases.Cue> sounds=new ArrayList<>();

        ContactSoundProbe(ServerLevel level) {
            this.level=level;
            MinecraftForge.EVENT_BUS.register(this);
        }

        @SubscribeEvent(priority=EventPriority.LOWEST)
        public void hearContactSound(PlayLevelSoundEvent e) {
            if (e.isCanceled() || e.getLevel()!=level || e.getSound()==null) return;
            var id=BuiltInRegistries.SOUND_EVENT.getKey(e.getSound().value()).toString();
            if (!BlockContactGameTestCases.TRACKED.contains(id)) return;
            var point=e instanceof PlayLevelSoundEvent.AtEntity at ? at.getEntity().position()
                    : ((PlayLevelSoundEvent.AtPosition)e).getPosition();
            sounds.add(new BlockContactGameTestCases.Cue(id,point,e.getNewVolume(),e.getNewPitch()));
        }

        @Override public void close() {
            MinecraftForge.EVENT_BUS.unregister(this);
        }
    }
}
