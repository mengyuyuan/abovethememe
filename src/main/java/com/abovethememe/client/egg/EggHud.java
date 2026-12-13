package com.abovethememe.client.egg;

import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.egg.EggFrame;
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
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;

import static com.abovethememe.network.EggSignal.*;

/** Displays a second world view only. No camera or input takeover, including on first link. */
public final class EggHud {
    private static int epoch, mode, clock, heardAt, openedAt, tappedAt = -100, frameAt, received;
    private static EggFrame image;
    private static String thought = "";
    private static boolean wide, human;

    static boolean wearing() { return mode != CLEAR; }

    public static void leave() {
        epoch = mode = 0;
        thought = "";
        image = null;
        wide = human = false;
        tappedAt = -100;
        EggScene.clear();
    }

    public static void receive(EggSignal signal) {
        if (signal.mode() == CLEAR) { leave(); return; }
        if (signal.session() != epoch || signal.mode() != mode) {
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
        if (signal.frame() != null && mode == OPEN) {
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

    public static void step() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        ++clock;
        if (clock-received > 140 && mode != CLEAR) leave();
        while (ClientSetup.EGG_VIEW.consumeClick()) {
            if (mc.screen != null) continue;
            if (mc.player.isShiftKeyDown()) {
                if (mode == OPEN || mode == AWAY || mode == SILENT) {
                    mc.player.displayClientMessage(Component.literal(mode == SILENT ? "可独自收容 · 持空收容盒站在点亮信标上潜行八秒" : "点亮信标上持空收容盒潜行八秒 · 双端靠近或副手持概念刀"), true);
                } else if (mc.hitResult instanceof EntityHitResult hit) {
                    send(EggAction.RELEASE, hit.getEntity().getId(), "");
                } else if (mode != CLEAR) send(EggAction.RELEASE,-1,"");
            } else if (mode == OPEN) wide = !wide;
            else if (mode == ASK || mode == WAITING) send(EggAction.VIEW,-1,"");
        }
        while (ClientSetup.EGG_TAP.consumeClick()) {
            if (mode != OPEN || mc.screen != null) continue;
            if (human && mc.player.isShiftKeyDown()) mc.setScreen(new Whisper(epoch));
            else send(EggAction.TAP,-1,"");
        }
    }

    public static void draw(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        if (mode == CLEAR || mc.player == null || mc.level == null || mc.options.hideGui || mc.screen != null) return;
        int sw = g.guiWidth(), sh = g.guiHeight();
        String key = ClientSetup.EGG_VIEW.getTranslatedKeyMessage().getString();
        String tap = ClientSetup.EGG_TAP.getTranslatedKeyMessage().getString();
        if (mode != OPEN || image == null || clock-frameAt > 38) {
            String line = switch (mode) {
                case ALONE -> "只听见自己的呼吸。";
                case ASK -> "[" + key + "] 结契 · " + (human ? "与 " + thought + " 双向共享视野" : "听它心声，看它所见");
                case WAITING -> "另一端尚未应答。";
                case SILENT -> "再也听不见它的心跳了。";
                case PENDING -> "另一端暂时不在。";
                default -> "回声沉寂。";
            };
            String detail = switch (mode) {
                case ASK -> "死后仍相连，无法吃喝。须用信标与收容盒解除。";
                case SILENT -> "持空收容盒站在点亮信标上潜行八秒";
                case AWAY -> "共感仍在 · 等待另一端归来";
                case ALONE, WAITING, PENDING -> "[潜行 + " + key + "] 结契前可取回";
                default -> "等待另一端返回";
            };
            int width = Math.max(mc.font.width(line),mc.font.width(detail)) + 14;
            int left = (sw-width)/2;
            int top = mode == ASK ? 36 : 8;
            g.fill(left,top,left+width,top+29,0xCD151B20);
            g.fill(left,top,left+2,top+29,0xFFDDBE80);
            g.drawCenteredString(mc.font,line,sw/2,top+5,0xFFFBE4B0);
            g.drawCenteredString(mc.font,detail,sw/2,top+17,0xFFD0DADD);
            return;
        }
        int w = Math.min((int)(sw*(wide ? .445 : .315)), (int)(sh*(wide ? .72 : .53))) & ~1;
        int h = w*9/16;
        int x = sw-w-10, y = 36;
        if (com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.isUsingConceptKnife(mc.player)) y = 49;
        if (y+h > sh-42) y = 9;
        int pulse = clock-tappedAt;
        float age = (clock-openedAt)/20f;
        int edge = pulse < 8 ? 0xFFFFF5CF : 0xFFB49F78;
        g.fill(x-3,y-3,x+w+3,y+h+3,0xC30B1116);
        g.fill(x-1,y-1,x+w+1,y+h+1,0xB37B735F);
        EggScene.show(g,image,x,y,w,h,age);
        for (int side : new int[]{x-2,x+w-7}) {
            g.fill(side,y-2,side+9,y-1,edge);
            g.fill(side,y+h+1,side+9,y+h+2,edge);
        }
        if (age < 6) {
            String hint = key + " 缩放   " + tap + " 轻叩" + (human ? "   ⇧+" + tap + " 默念" : "");
            if (mc.font.width(hint)>w-6) hint = key + " 缩放  " + tap + " 轻叩";
            g.fill(x,y+h-12,x+w,y+h,0x9A101618);
            g.drawCenteredString(mc.font,hint,x+w/2,y+h-10,0xFFFBECD3);
        }
        if (clock-heardAt < 104 && !thought.isBlank()) {
            int yy = y+h+5;
            for (var row : mc.font.split(Component.literal(thought),w-4)) {
                int width = mc.font.width(row);
                g.fill(x+w-width-7,yy,x+w+2,yy+12,0xC4121B23);
                g.drawString(mc.font,row,x+w-width-3,yy+2,0xFFF5E8C9);
                yy += 12;
            }
        }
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
