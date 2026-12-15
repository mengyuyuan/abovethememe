package com.abovethememe.client.egg;

import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.egg.EggResonance;
import com.abovethememe.network.*;
import com.abovethememe.photo.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import static com.abovethememe.network.EggSignal.*;

/** Only used by the isolated ReaderA and ReaderB fixtures. */
public final class EchoReaderGameTest {
    public static boolean resuming;
    private static int modeAge,last,menu,dual,sleep,inside,rejoinTicks,whisperDelay;
    private static boolean shared,seen,spoken,off,asked,local,shown,voice;
    private static Object read(Object obj,String key) throws Exception {
        var field=(obj==null?EggHud.class:obj.getClass()).getDeclaredField(key);
        field.setAccessible(true);
        return field.get(obj);
    }
    private static void click(KeyMapping key) {
        KeyMapping.click(InputConstants.getKey(key.saveString()));
    }
    private static void shot(Minecraft mc,String key) {
        Screenshot.grab(mc.gameDirectory,"echo-"+key+".png",mc.getMainRenderTarget(),c->{});
        System.out.println("ECHO-CLIENT "+key);
    }
    public static void tick(Minecraft mc,String name,boolean rejoined) throws Exception {
        int mode=(int)read(null,"mode"),flags=(int)read(null,"access");
        boolean human=(boolean)read(null,"human");
        boolean paper=(flags&EggResonance.IN_PRINT)!=0;
        boolean a=name.equals("ReaderA");
        boolean studio=mc.level.dimension()==Photos.STUDIO;
        if (last!=mode) {
            last=mode;modeAge=0;
            System.out.println("ECHO-MODE "+name+" "+mode+" access="+flags+" human="+human);
        }
        if (++modeAge%160==0) System.out.println("ECHO-WAIT "+name+" "+mode+" access="+flags+" live="+EggLens.live()+" menu="+EggLens.menu()+" screen="+mc.screen);
        if (mode==AWAY && human && Viewer.viewingPrint(mc.screen)) mc.setScreen(null);
        if (mode==OPEN && human && !shared && !rejoined && (boolean)read(null,"prompted") && mc.screen==null) {
            click(ClientSetup.EGG_VIEW);
            shared=true;
            System.out.println("ECHO-SHARE "+name);
        }
        if (mode==OPEN && human && !a) {
            if (rejoined) {
                if (studio && ++rejoinTicks==24) {
                    if ((flags&WATCH_ONLY)==0 || EggHud.sending() || EggHud.receiving()
                            || read(null,"image")==null || EggLens.live())
                        throw new AssertionError("Reconnected direction or preview");
                    shot(mc,"rejoined");
                }
                return;
            }
            if (studio && EggLens.live() && EggLens.menu()) {
                if (++menu==14) {
                    if (EggHud.sending() || !EggHud.receiving()) throw new AssertionError("Direction");
                    shot(mc,"watching-print");
                    click(ClientSetup.EGG_ONE_WAY);
                }
                if (menu>=14 && EggHud.sending()) {
                    if (++dual==10) {
                        ModNetwork.sendToServer(new EggAction(EggHud.session(),EggAction.SAY,-1,"看见你手里的照片了"));
                    }
                    if (dual==125) shot(mc,"dual");
                    if (dual==150) {
                        resuming=true;
                        click(ClientSetup.EGG_ONE_WAY);
                    }
                }
            }
        }
        if (!a) return;
        if (human && mode==OPEN && Viewer.viewingPrint(mc.screen)) {
            if (paper && ((String)read(null,"thought")).contains("纸的背面") && !voice) {
                voice=true;
                System.out.println("ECHO-VOICE paper");
            }
            if (paper && EggLens.live() && EggHud.receiving()) {
                if (!seen) { shot(mc,"beside");seen=true; }
                if (!spoken && ((String)read(null,"thought")).contains("你手里的照片") && ++whisperDelay==5) {
                    shot(mc,"whisper");spoken=true;
                }
            }
            if (seen && !off && (flags&PEER_WATCH_ONLY)!=0 && !EggLens.live() && read(null,"image")==null) {
                off=true;
                System.out.println("ECHO-STOP no stale frame");
            }
        }
        if (!human && paper) {
            if (mode==AWAY) {
                if (++sleep==10) click(ClientSetup.EGG_TAP);
                var trail=(EggSignal.Trail)read(read(null,"echo"),"trail");
                if (sleep>19 && trail!=null && !asked) {
                    if (!trail.dimension().equals("minecraft:overworld") || !trail.pos().equals(new BlockPos(34,101,37)))
                        throw new AssertionError("Expected chest, got "+trail);
                    shot(mc,"chest");asked=true;
                }
            }
            if (mode==OPEN && studio) {
                if (++inside==13 && read(read(null,"echo"),"trail")!=null) throw new AssertionError("Stale paper trail");
                if (inside==13) ModNetwork.sendToServer(new EggAction(EggHud.session(),EggAction.TRACE,-1,""));
                var trail=(EggSignal.Trail)read(read(null,"echo"),"trail");
                if (!local && inside>22 && trail!=null && trail.dimension().equals("abovethememe:photo_studio")
                        && trail.pos().distToCenterSqr(mc.player.position())<150 && read(null,"image")!=null) {
                    shot(mc,"sheep");local=true;
                }
            }
        }
        if (!human && mode==OPEN && !studio && !paper && local && !shown && read(null,"image")!=null) {
            shown=true;
            System.out.println("ECHO-RETURN voice="+voice+" whisper="+spoken+" stopped="+off+" chest="+asked+" local="+local);
        }
    }
}
