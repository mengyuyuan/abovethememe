package com.abovethememe.client.aimu;

import com.abovethememe.entity.DayunTruckEntity;
import com.abovethememe.photo.Finger;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="abovethememe",value=Dist.CLIENT)
public final class PressureReaderGameTest {
    private static final Set<String> shots=new HashSet<>();
    private static final Set<String> sounds=new HashSet<>();
    private static long hostClock,truckClock;
    private static int posing;
    private static boolean eased,coast,pass;

    @SubscribeEvent public static void sound(PlaySoundEvent event) {
        if (!"1".equals(System.getenv("OOB_QA_PRESSURE")) || event.getSound()==null) return;
        String id=event.getSound().getLocation().getPath();
        if ((hostClock>0 && hostClock<50 && Set.of("aimu_pulse","entity.cat.ambient","entity.ghast.ambient").contains(id))
                || (truckClock>0 && truckClock<50 && id.equals("block.piston.extend"))) {
            sounds.add(id);
            System.out.println("PRESS-SOUND "+id+" "+hostClock+" "+truckClock);
        }
    }

    private static void shot(Minecraft mc,String key) {
        if (!shots.add(key)) return;
        Screenshot.grab(mc.gameDirectory,"pressure-"+key+".png",mc.getMainRenderTarget(),c->{});
        System.out.println("PRESS-FRAME "+key+" host="+hostClock+" truck="+truckClock+" inverted="+AimuClient.invertedView());
    }

    public static void tick(Minecraft mc,String name) throws ReflectiveOperationException {
        var host=mc.level.players().stream().filter(p->p.getGameProfile().getName().equals("ReaderB")).findFirst().orElse(null);
        if (host==null || pass) return;
        boolean self=host==mc.player;
        hostClock=Finger.remaining(host,3);
        var mark=AimuClient.visibleMark(host);
        if (mark!=null && mark.worn() && mark.intact()) {
            var field=AimuPose.class.getDeclaredField("cues");
            field.setAccessible(true);
            var cue=((Map<?,?>)field.get(null)).get(host.getUUID());
            if (cue!=null && mark.active() && ++posing>=12 && AimuClient.invertedView()==self)
                shot(mc,shots.contains("quiet")?"fresh":"before");
            if (cue!=null && !mark.active() && !eased) {
                var duration=cue.getClass().getDeclaredMethod("duration");
                duration.setAccessible(true);
                eased=duration.invoke(cue).equals(9);
                System.out.println("PRESS-EASE "+eased);
            }
            if (cue==null && !mark.active() && hostClock>500 && hostClock<560 && !AimuClient.invertedView())
                shot(mc,"quiet");
        }
        for (var t:mc.level.getEntitiesOfClass(DayunTruckEntity.class,mc.player.getBoundingBox().inflate(28))) {
            truckClock=Finger.remaining(t,5);
            if (truckClock>0 && truckClock<224) {
                coast=true;
                if (!self) shot(mc,"truck");
            }
            if (coast && truckClock==0 && t.getStateTicks()>1) {
                pass=eased && shots.containsAll(List.of("before","quiet","fresh")) && sounds.size()==4;
                System.out.println("PRESS-CLIENT "+name+" pass="+pass+" eased="+eased+" frames="+shots+" sounds="+sounds);
            }
        }
    }
}
