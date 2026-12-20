package com.abovethememe.client.egg;

import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.egg.EggBond;
import com.abovethememe.item.QuantumEggItem;
import com.abovethememe.core.egg.EggFrame;
import com.abovethememe.core.egg.EggResonance;
import com.abovethememe.core.egg.EggPhoto;
import com.abovethememe.network.EggAction;
import com.abovethememe.network.EggSignal;
import com.abovethememe.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;

import com.abovethememe.client.gui.AnomalyHud;

import static com.abovethememe.network.EggSignal.*;

/** Displays a second world view only. No camera or input takeover, including on first link. */
public final class EggHud {
    private static int epoch, mode, clock, heardAt, openedAt, tappedAt = -100, frameAt, received;
    private static EggFrame image;
    private static final EggEcho echo = new EggEcho();
    private static int press = -1, distress;
    private static String thought = "";
    private static boolean wide, human, directionDown;

    private static int access;
    private static boolean granted, prompted;
    private static String partner = "";

    static int session() { return epoch; }
    private static boolean inPrint() { return (access & EggResonance.IN_PRINT)!=0; }
    private static boolean watchOnly() { return (access & WATCH_ONLY) != 0; }
    private static boolean peerWatchOnly() { return (access & PEER_WATCH_ONLY) != 0; }
    private static boolean sharing() {
        return human && mode == OPEN && granted && (access & (SELF_UI | PEER_UI)) == (SELF_UI | PEER_UI);
    }
    static boolean sending() { return sharing() && !watchOnly(); }
    static boolean receiving() { return sharing() && !peerWatchOnly(); }

    private static void updateAccess(int flags) {
        int changed = flags ^ access;
        access = flags;
        if ((changed & WATCH_ONLY) != 0 && watchOnly()) EggLens.stopSending();
        if ((changed & EggResonance.IN_PRINT)!=0) {
            echo.clear();
            thought="";
        }
        if ((changed & EggResonance.IN_PRINT)!=0 || (changed & PEER_WATCH_ONLY) != 0 && peerWatchOnly()) {
            EggLens.stopReceiving();
            image = null;
            EggScene.clear();
        }
    }

    public static void picture(int session, int serial, EggPhoto photo) {
        if (!sharing() || session != epoch || serial < 1) return;
        if (photo == null) {
            if (sending()) EggLens.acknowledge(serial);
            return;
        }
        if (!receiving()) return;
        received = clock;
        send(EggAction.RECEIVED,serial,"");
        EggLens.receive(photo);
    }

    static boolean wearing() { return mode != CLEAR; }

    public static void leave() {
        epoch = mode = distress = 0;
        press = -1;
        echo.clear();
        thought = "";
        image = null;
        wide = human = directionDown = granted = prompted = false;
        partner = "";
        access = 0;
        EggLens.clear();
        tappedAt = -100;
        EggScene.clear();
    }

    public static void receive(EggSignal signal) {
        if (signal.mode() == CLEAR) { leave(); return; }
        if (signal.session() != epoch || signal.mode() != mode) {
            EggLens.clear();
            if (signal.session() != epoch || signal.mode() != SILENT || mode != OPEN || human || signal.human())
                echo.clear();
            else echo.stop();
            press = -1;
            distress = SAFE;
            prompted = false;
            if (signal.session() != epoch) {
                granted = false;
                access = 0;
                partner = "";
            }
            if (mode == OPEN) EggScene.clear();
            thought = "";
            image = null;
            openedAt = clock;
            tappedAt = -100;
        }
        received = clock;
        epoch = signal.session();
        mode = signal.mode();
        human = signal.human();
        if (signal.distress() >= 0) distress = signal.distress();
        if (signal.access() >= 0) {
            updateAccess(signal.access());
            partner = signal.partner();
        }
        if (!human && signal.trail() != null) echo.trace(signal.trail(),clock);
        echo.remember(signal);
        if (signal.frame() != null && mode == OPEN && !peerWatchOnly()) {
            image = signal.frame();
            frameAt = clock;
        }
        if (!signal.thought().isBlank()) {
            thought = signal.thought();
            heardAt = clock;
        }
        if (signal.knock()) {
            tappedAt = clock;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.STONE_BUTTON_CLICK_ON, 1.67F, .48F));
        }
    }

    private static void send(int action, int target, String line) {
        ModNetwork.sendToServer(new EggAction(epoch,action,target,line));
    }

    public static void shellTooltip(ItemStack shell, List<Component> lines) {
        boolean preset = EggBond.preset(shell);
        lines.add(Component.translatable(preset ? "egg.abovethememe.marked" : "egg.abovethememe.unmarked",
                ClientSetup.EGG_ONE_WAY.getTranslatedKeyMessage()).withStyle(preset
                        ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GRAY));
    }

    /** A trail names either the physical print or a live animal in this room. */
    public static void changeRoom() { echo.forgetTrail(); }

    public static void step() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        ++clock;
        if (clock-received > 140 && mode != CLEAR) leave();
        var oneWay = ClientSetup.EGG_ONE_WAY;
        boolean toggle = false;
        while (oneWay.consumeClick()) toggle = true;
        if (toggle && !directionDown && mc.screen == null && mc.player.isAlive() && !mc.player.isSpectator()) {
            if (human && (mode == OPEN || mode == AWAY)) {
                boolean watch = !watchOnly();
                // Stop locally at once. Resume only after the server has restored our direction.
                if (watch) updateAccess(access | WATCH_ONLY);
                send(EggAction.SET_WATCH_ONLY,watch ? 1 : 0,"");
            } else if (mode == CLEAR || mode == ALONE) {
                if (mc.player.getMainHandItem().getItem() instanceof QuantumEggItem)
                    send(EggAction.TOGGLE_PRESET,0,"");
                else if (mc.player.getOffhandItem().getItem() instanceof QuantumEggItem)
                    send(EggAction.TOGGLE_PRESET,1,"");
            }
        }
        directionDown = oneWay.isDown();
        while (ClientSetup.EGG_VIEW.consumeClick()) {
            if (mc.screen != null) continue;
            if (mode != CLEAR && com.abovethememe.core.conceptknife.ConceptBladeAttachment.isConceptBlade(mc.player.getMainHandItem())) {
                send(EggAction.SEVER,-1,"");
                continue;
            }
            if (mc.player.isShiftKeyDown()) {
                if (mode == OPEN || mode == AWAY || mode == SILENT) {
                    mc.player.displayClientMessage(Component.literal("主手持概念刀按共感键切开，或在信标上用空盒收容。"), true);
                } else if (mc.hitResult instanceof EntityHitResult hit) {
                    send(EggAction.RELEASE, hit.getEntity().getId(), "");
                } else if (mode != CLEAR) send(EggAction.RELEASE,-1,"");
            } else if (mode == OPEN) {
                if (human && !granted) {
                    if (prompted) {
                        granted = true;
                        send(EggAction.SHARE_UI,-1,"");
                    }
                } else wide = !wide;
            } else if ((mode == ASK && prompted) || mode == WAITING) {
                granted = mode == ASK && human;
                send(EggAction.VIEW,-1,"");
            }
        }
        var key = ClientSetup.EGG_TAP;
        while (key.consumeClick()) {
            if (press != -1 || mc.screen != null || !mc.player.isAlive() || mc.player.isSpectator()) continue;
            if (mode == SILENT || mode == AWAY && !human && inPrint() ||
                    mode == OPEN && !human && mc.player.isShiftKeyDown()) {
                if (mode == SILENT) echo.replay(clock);
                send(EggAction.TRACE,-1,"");
                press = -2;
            } else if (mode == OPEN && mc.player.isShiftKeyDown()) {
                mc.setScreen(new Whisper(epoch));
            } else if (mode == OPEN) {
                press = clock;
                if (key.isDown()) send(EggAction.BEGIN,-1,"");
            }
        }
        if (press >= 0) {
            if (mode != OPEN || mc.screen != null || !mc.player.isAlive() || mc.player.isSpectator()) {
                send(EggAction.CANCEL,-1,"");
                press = -2;
            } else if (!key.isDown()) {
                send(EggAction.TAP,-1,"");
                press = -1;
            } else if (clock-press >= EggResonance.HOLD) {
                send(EggAction.GIVE,-1,"");
                press = -2;
            }
        }
        if (press == -2 && !key.isDown()) press = -1;
    }

    /** The print occupies the central 262 pixels. Keep the live side outside the paper and timeline. */
    static void besidePrint(GuiGraphics g,boolean sharingScreen) {
        var mc=Minecraft.getInstance();
        if (mc.player==null || mode!=OPEN || mc.options.hideGui || mc.getOverlay()!=null) return;
        int margin=g.guiWidth()/2-131;
        int w=Math.min(158,margin-12)&~1;
        if (w<16) return;
        int x=g.guiWidth()-(margin+w)/2, y=Math.max(18,g.guiHeight()/2-76);
        if (sharingScreen) {
            String label=w>=72?"共感 · 正在共享":w>=36?"共享中":"传";
            g.fill(2,3,mc.font.width(label)+9,16,0xd41a2021);
            g.drawString(mc.font,label,6,5,0xffffdc9a,false);
        }
        boolean live=receiving() && EggLens.live();
        boolean sight=!peerWatchOnly() && (live || image!=null && clock-frameAt<=38);
        if (sight) {
            int h=live?EggLens.height(w):w*9/16;
            if (h>g.guiHeight()-y-32) {
                w=Math.max(4,w*(g.guiHeight()-y-32)/h)&~1;
                h=EggLens.height(w);
            }
            g.fill(x-2,y-14,x+w+2,y+h+2,0xed172123);
            g.fill(x-1,y-1,x+w+1,y+h+1,clock-tappedAt<8?0xffffeac9:0xff9a825d);
            String name=inPrint()?"纸里的目光":"共感";
            if (w<mc.font.width(name)) name=mc.font.plainSubstrByWidth("共感",w);
            g.drawString(mc.font,name,x,y-11,0xfff3deb2,false);
            if (live) EggLens.show(g,x,y,w,h);
            else EggScene.show(g,image,x,y,w,h,(clock-openedAt)/20f);
            y+=h+6;
        }
        if (clock-heardAt<104 && !thought.isBlank()) {
            for (var row:mc.font.split(Component.literal(thought),w)) {
                if (y+12>g.guiHeight()) break;
                g.fill(x-2,y,x+w+2,y+12,0xe5131c20);
                g.drawString(mc.font,row,x,y+2,0xfff5e8c9);
                y+=12;
            }
        }
    }

    public static void draw(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        if (mode == CLEAR || mc.player == null || mc.level == null || mc.options.hideGui || mc.screen != null) return;
        int sw = g.guiWidth(), sh = g.guiHeight();
        String key = ClientSetup.EGG_VIEW.getTranslatedKeyMessage().getString();
        String tap = ClientSetup.EGG_TAP.getTranslatedKeyMessage().getString();
        String toggle = ClientSetup.EGG_ONE_WAY.getTranslatedKeyMessage().getString();
        if (mode == OPEN && human && peerWatchOnly()) {
            String status = watchOnly() ? "双方只看 · " + toggle + " 恢复发送"
                    : "单向 · " + partner + (sending() ? " 正在看你的游戏画面" : " 正在看你的世界视野");
            caption(g,status,sw-8,10,0xFFFFD9A0);
            if (!granted && !watchOnly()) {
                caption(g,"[" + key + "] 共享实时画面、背包和 HUD",sw-8,23,0xFFACDBD7);
                prompted = true;
            } else if (!watchOnly() && !sharing()) caption(g,"等待对方开启界面共享",sw-8,23,0xFFACDBD7);
            if (clock-tappedAt < 8) caption(g,"· 轻叩 ·",sw-8,36,0xFFFBE4B0);
            messages(g,sw,sw-8,52,Math.min(sw-16,170),tap,"",(clock-openedAt)/20f);
            return;
        }
        boolean live = receiving() && EggLens.live();
        EggFrame memory = mode == SILENT ? echo.frame(clock) : null;
        String direction = echo.direction(clock,mode == SILENT,inPrint());
        if (memory == null && (mode != OPEN || !live && (image == null || clock-frameAt > 38))) {
            if (mode == SILENT || mode == AWAY) {
                String label = mode == AWAY ? "共感尚在 · 等待归来" : "[" + tap + "] " + (echo.empty() ? "听余响" : "回看余响");
                boolean sleeping = mode==AWAY && !human && inPrint();
                if (sleeping) label = "纸里很静 · ["+tap+"] 寻找相纸";
                if (!direction.isEmpty()) label = direction;
                int right = sw-8;
                caption(g,label,right,10,0xFFE9D3A5);
                if ((mode == SILENT || sleeping) && clock-heardAt < 100 && !thought.isBlank())
                    caption(g,thought,right,23,0xFFB9C9D4);
                else if (!sleeping && clock-openedAt < 120) caption(g, mode == SILENT
                        ? "心跳停了 · 潜行+" + key + " 查看收容" : "另一端暂时离开",right,23,0xFFB9C9D4);
                return;
            }
            if ((mode==ALONE || mode==WAITING || mode==PENDING) &&
                    !AnomalyHud.Hint.EGG.show(mode*2+(watchOnly()?1:0))) {
                AnomalyHud.shell(g,clock,watchOnly());
                return;
            }
            String line = switch (mode) {
                case ALONE -> watchOnly() ? "已预设单向 · 等待另一枚蛋。" : "只听见自己的呼吸。";
                case ASK -> "[" + key + "] 结契 · " + (human ? "与 " + partner + " 双向共享" : "听它心声，看它所见");
                case WAITING -> "另一端尚未应答。";
                case PENDING -> "另一端暂时不在。";
                default -> "回声沉寂。";
            };
            String detail = switch (mode) {
                case ASK -> "死后仍相连，无法吃喝。主手持概念刀按共感键可解除。";
                case ALONE, WAITING, PENDING -> "[潜行 + " + key + "] 结契前可取回";
                default -> "等待另一端返回";
            };
            String info = mode == ASK && human ? "含背包、容器、提示及 HUD · 排除聊天" : "";
            int width = Math.max(mc.font.width(info),Math.max(mc.font.width(line),mc.font.width(detail))) + 14;
            int left = (sw-width)/2;
            int top = mode == ASK ? 36 : 8;
            int bottom = top + (info.isEmpty() ? 29 : 41);
            g.fill(left,top,left+width,bottom,0xCD151B20);
            g.fill(left,top,left+2,bottom,0xFFDDBE80);
            if (!info.isEmpty()) g.drawCenteredString(mc.font,info,sw/2,top+29,0xFFACDBD7);
            if (mode == ASK) prompted = true;
            g.drawCenteredString(mc.font,line,sw/2,top+5,0xFFFBE4B0);
            g.drawCenteredString(mc.font,detail,sw/2,top+17,0xFFD0DADD);
            return;
        }
        if (human && !granted) {
            String ask = "[" + key + "] " + (watchOnly() ? "接收 " : "与 ") + partner
                    + (watchOnly() ? " 的实时画面、背包和 HUD" : " 共享实时画面、背包和 HUD");
            int width = mc.font.width(ask) + 12;
            g.fill((sw-width)/2,5,(sw+width)/2,21,0xCE121A24);
            g.drawCenteredString(mc.font,ask,sw/2,9,0xFFFBE4B0);
            prompted = true;
        }
        boolean menu = live && EggLens.menu();
        double fraction = human ? (wide ? .64 : menu ? .45 : .36) : (wide ? .445 : .315);
        int w = Math.min((int)(sw*fraction), (int)(sh*(human && wide ? 1.08 : .78))) & ~1;
        int h = live ? EggLens.height(w) : w*9/16;
        if (live && h > sh-64) {
            w = Math.max(4, w*Math.max(4,sh-64)/h) & ~1;
            h = EggLens.height(w);
        }
        int x = sw-w-10, y = 36;
        if (com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.isUsingConceptKnife(mc.player)) y = 49;
        if (y+h > sh-42) y = human ? 17 : 9;
        int pulse = clock-tappedAt;
        float age = (clock-openedAt)/20f;
        int edge = pulse < 8 ? 0xFFFFF5CF : 0xFFB49F78;
        g.fill(x-3,y-3,x+w+3,y+h+3,0xC30B1116);
        g.fill(x-1,y-1,x+w+1,y+h+1,0xB37B735F);
        if (live) EggLens.show(g,x,y,w,h);
        else if (memory != null) {
            EggScene.show(g,memory,x,y,w,h,age+1);
            echo.drawReplay(g,x,y,w,h,clock);
        } else EggScene.show(g,image,x,y,w,h,age);
        for (int side : new int[]{x-2,x+w-7}) {
            g.fill(side,y-2,side+9,y-1,edge);
            g.fill(side,y+h+1,side+9,y+h+2,edge);
        }
        com.abovethememe.client.gui.AnomalyHud.iris(g,x,y,w,h,age,pulse);
        if (human && (granted || watchOnly())) {
            String status = !sharing() ? (granted ? "等待对方同意共享界面" : "世界视野") :
                    (live ? (menu ? "实时界面" : "实时画面") : "世界视野") + "  ·  " + key + " 缩放";
            if (watchOnly()) status = "只看 " + partner + (live ? " · 实时" : " · 世界视野") + "  ·  " + toggle + " 恢复双向";
            else if ((age<6 || AnomalyHud.full()) && sharing() && !menu)
                status = "双向  ·  " + key + " 缩放   " + toggle + " 单向   " + tap + " 轻叩";
            if (age>=6 && !AnomalyHud.full() && sharing())
                status = (watchOnly() ? "只看 "+partner : "双向") + (live ? (menu ? " · 实时界面" : " · 实时画面") : " · 世界视野");
            int right = x+w;
            g.fill(right-mc.font.width(status)-7,y-14,right+3,y-3,0xCD121923);
            g.drawString(mc.font,status,right-mc.font.width(status)-2,y-12,0xFFE5D6B3);
        }
        if (memory == null && (age < 6 || AnomalyHud.full()) && !human)
            caption(g,key+" 缩放   "+tap+" 轻叩   潜行+"+tap+" 寻迹",x+w+2,y-14,0xFFE5D6B3);
        messages(g,sw,x+w,y+h+5,w,tap,direction,age);
    }

    private static void messages(GuiGraphics g, int sw, int right, int yy, int w, String tap, String direction, float age) {
        var mc = Minecraft.getInstance();
        int x = right-w;
        if (press >= 0 && clock-press >= 4) {
            int progress = Math.min(w,(clock-press)*w/EggResonance.HOLD);
            g.fill(x,yy-7,right,yy-5,0xCC17212A);
            g.fill(x,yy-7,x+progress,yy-5,0xFFF1C885);
            String cost = distress == BREATH ? "渡气 · 最多 5 秒" : "渡血 · 最多两颗心";
            caption(g,cost+"   松开取消",x+w+2,yy,0xFFFFDA99);
            yy += 13;
        } else if (!direction.isEmpty()) {
            caption(g,direction,x+w+2,yy,0xFFF3D8A4);
            yy += 13;
        } else if (mode == OPEN && (distress > SAFE || age < 6)) {
            String alert = switch (distress) {
                case BREATH -> "缺氧";
                case WEAK -> "濒危";
                case INJURY -> "受伤";
                default -> "";
            };
            int tint = distress == SAFE ? 0xFFB1D8CF : distress == BREATH ? 0xFFAADDF6 : 0xFFFFAB98;
            caption(g,(alert.isEmpty() ? "" : alert+" · ")+"长按 "+tap+" 共渡",x+w+2,yy,tint);
            yy += 13;
        }
        if (clock-heardAt < 104 && !thought.isBlank()) {
            for (var row : mc.font.split(Component.literal(thought),Math.max(w-4,Math.min(154,sw/2)))) {
                int width = mc.font.width(row);
                g.fill(x+w-width-7,yy,x+w+2,yy+12,0xC4121B23);
                g.drawString(mc.font,row,x+w-width-3,yy+2,0xFFF5E8C9);
                yy += 12;
            }
        }
    }

    private static void caption(GuiGraphics g, String text, int right, int y, int color) {
        var font = Minecraft.getInstance().font;
        String line = font.plainSubstrByWidth(text,right-10);
        int left = right-font.width(line)-8;
        g.fill(left,y,right,y+12,0xD0101920);
        g.fill(left,y,left+1,y+12,color);
        g.drawString(font,line,left+4,y+2,color);
    }

    private static final class Whisper extends Screen {
        private final int session;
        private EditBox field;
        Whisper(int session) { super(Component.literal("默念")); this.session = session; }
        @Override protected void init() {
            int w = Math.min(width-30,280);
            field = new EditBox(font,(width-w)/2,height/2-8,w,18,title);
            field.setMaxLength(80);
            addRenderableWidget(field);
            setInitialFocus(field);
        }
        @Override public void render(GuiGraphics g,int mx,int my,float partial) {
            super.render(g,mx,my,partial);
            g.drawCenteredString(font,"默念给另一端 · 回车传递",width/2,height/2-24,0xFFFFE3B0);
        }
        @Override public boolean keyPressed(int key,int scan,int mods) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                if (session == epoch && mode == OPEN && !field.getValue().isBlank())
                    send(EggAction.SAY,-1,field.getValue());
                onClose();
                return true;
            }
            return super.keyPressed(key,scan,mods);
        }
        @Override public boolean isPauseScreen() { return false; }
    }
}
