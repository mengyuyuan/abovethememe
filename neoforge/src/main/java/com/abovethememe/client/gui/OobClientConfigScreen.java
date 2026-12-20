package com.abovethememe.client.gui;

import com.abovethememe.client.desktop.ClientSharedDesktopState;
import com.abovethememe.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class OobClientConfigScreen extends Screen {

    private interface ClickAction {
        void run();
    }

    private record CfgBtn(int x, int y, int w, int h, String label, int accentRgb, ClickAction action) {
        boolean hit(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    @Nullable
    private final Screen parent;
    private final long opened=ThreadCanvas.clock();
    private int panelX, panelY, panelW, panelH;
    private final List<CfgBtn> buttons = new ArrayList<>();

    public OobClientConfigScreen(@Nullable Screen parent) {
        super(Component.literal("OOB 客户端外观与机制设置"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        rebuild();
    }

    private void rebuild() {
        buttons.clear();
        panelW = Math.min(312, width - 16);
        panelH = Math.min(326, height - 12);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        int bx = panelX + 14;
        int bw = panelW - 28;
        int avail = Math.max(110, panelH - 40);
        int step = Math.min(22, avail / 13);
        int btnH = Math.max(12, Math.min(18, step - 3));
        int lastGap = Math.min(24, step + 2);
        int y = panelY + 34;
        boolean loaded = ClientConfig.SPEC.isLoaded();

        String style = switch (ClientConfig.hudStyle()) {
            case 2 -> "低动效";
            case 3 -> "常显说明";
            default -> "沉浸";
        };
        buttons.add(new CfgBtn(bx, y, bw, btnH, "界面提示（按住 Alt 展开）："+style, 0xCBBDE9, () -> {
            if (ClientConfig.SPEC.isLoaded()) {
                ClientConfig.HUD_STYLE.set(ClientConfig.hudStyle() % 3 + 1);
                ClientConfig.SPEC.save();
            }
            playClick();
            rebuild();
        }));
        y += step;

        boolean winTrans = loaded && ClientConfig.ENABLE_TRANSPARENT_WINDOW.get();
        buttons.add(new CfgBtn(bx, y, bw, btnH,
                "Windows 透明桌面裂隙窗口：" + (winTrans ? "开启" : "关闭"),
                winTrans ? 0x66EEFF : 0xFF7788,
                () -> toggleBool(ClientConfig.ENABLE_TRANSPARENT_WINDOW)));
        y += step;

        boolean hideBase = loaded && ClientConfig.HIDE_MINED_ENTITY_BASE.get();
        buttons.add(new CfgBtn(bx, y, bw, btnH,
                "全局隐藏所有实体雕像底座：" + (hideBase ? "开启" : "关闭"),
                hideBase ? 0xFF88EE : 0x88CCFF,
                () -> toggleBool(ClientConfig.HIDE_MINED_ENTITY_BASE)));
        y += step;

        boolean formSkins = ClientConfig.useFormSkins();
        buttons.add(new CfgBtn(bx, y, bw, btnH,
                 "传送门与液体 · 皮肤兼容：" + (formSkins ? "开启" : "关闭"),
                formSkins ? 0xB896FF : 0x8899AA,
                () -> toggleBool(ClientConfig.ENABLE_FORM_SKINS)));
        y += step;

        boolean pollution = loaded && ClientConfig.ENABLE_TOOLTIP_POLLUTION.get();
        buttons.add(new CfgBtn(bx, y, bw, btnH,
                "善良之剑武器划痕提示：" + (pollution ? "开启" : "关闭"),
                pollution ? 0xFFAA55 : 0x8899AA,
                () -> toggleBool(ClientConfig.ENABLE_TOOLTIP_POLLUTION)));
        y += step;

        boolean monologue = loaded && ClientConfig.ENABLE_MONOLOGUE_OVERLAY.get();
        buttons.add(new CfgBtn(bx, y, bw, btnH,
                "善良模因阶段独白悬浮提示：" + (monologue ? "开启" : "关闭"),
                monologue ? 0xFF88CC : 0x8899AA,
                () -> toggleBool(ClientConfig.ENABLE_MONOLOGUE_OVERLAY)));
        y += step;

        boolean hitStop = loaded && ClientConfig.ENABLE_HIT_STOP_EFFECT.get();
        buttons.add(new CfgBtn(bx, y, bw, btnH,
                "概念斩击顿帧打击反馈：" + (hitStop ? "开启" : "关闭"),
                hitStop ? 0xFFD966 : 0x8899AA,
                () -> toggleBool(ClientConfig.ENABLE_HIT_STOP_EFFECT)));
        y += step;

        double intensity = loaded ? ClientConfig.OVERLOAD_GLITCH_INTENSITY.get() : 1.0;
        buttons.add(new CfgBtn(bx, y, bw, btnH,
                String.format(Locale.ROOT, "破界故障视觉特效强度：%.1fx", intensity),
                0xC499FF,
                this::cycleGlitchIntensity));
        y += step;

        int densityLvl = loaded ? ClientConfig.VFX_DENSITY_LEVEL.get() : 3;
        String densityLabel = switch (densityLvl) {
            case 1 -> "低（流畅）";
            case 2 -> "中（均衡）";
            default -> "高（极致）";
        };
        buttons.add(new CfgBtn(bx, y, bw, btnH,
                "概念刀、书道与分解特效精度：" + densityLabel + "",
                0x77EECC,
                this::cycleVfxDensity));
        y += step;

        boolean echo = !loaded || ClientConfig.ENABLE_RULE_ECHO.get();
        buttons.add(new CfgBtn(bx, y, bw, btnH,
                "刀与笔 · 来源模组纹理回响：" + (echo ? "开启" : "关闭"),
                echo ? 0xE8CD89 : 0x8899AA,
                () -> toggleBool(ClientConfig.ENABLE_RULE_ECHO)));
        y += step;

        boolean shareSnap = loaded && ClientConfig.SHARE_REAL_DESKTOP_SNAPSHOT.get();
        buttons.add(new CfgBtn(bx, y, bw, btnH,
                "联机裂缝共享真实桌面画面（含隐私风险）：" + (shareSnap ? "开启" : "关闭"),
                shareSnap ? 0xFF6655 : 0x6699AA,
                () -> {
                    boolean wasOn = ClientConfig.SPEC.isLoaded() && ClientConfig.SHARE_REAL_DESKTOP_SNAPSHOT.get();
                    ClientSharedDesktopState.setPersistentSharing(!wasOn);
                    playClick();
                    rebuild();
                }));
        y += step;

        boolean shareTitles = loaded && ClientConfig.SHARE_DESKTOP_WINDOW_TITLES.get();
        buttons.add(new CfgBtn(bx, y, bw, btnH,
                "联机桌面投影显示真实窗口标题：" + (shareTitles ? "开启" : "关闭"),
                shareTitles ? 0xFFAA55 : 0x6699AA,
                () -> toggleBool(ClientConfig.SHARE_DESKTOP_WINDOW_TITLES)));
        y += lastGap;

        buttons.add(new CfgBtn(bx, y, bw, btnH, "返回 / 完成", 0x7BE8FF, this::onClose));
    }

    private void toggleBool(net.neoforged.neoforge.common.ModConfigSpec.BooleanValue opt) {
        if (ClientConfig.SPEC.isLoaded()) {
            opt.set(!opt.get());
            try {
                ClientConfig.SPEC.save();
            } catch (Throwable ignored) {
            }
        }
        playClick();
        rebuild();
    }

    private void cycleGlitchIntensity() {
        if (ClientConfig.SPEC.isLoaded()) {
            double cur = ClientConfig.OVERLOAD_GLITCH_INTENSITY.get();
            double next = cur >= 1.95 ? 0.0 : Math.min(2.0, Math.round((cur + 0.5) * 10.0) / 10.0);
            ClientConfig.OVERLOAD_GLITCH_INTENSITY.set(next);
            try {
                ClientConfig.SPEC.save();
            } catch (Throwable ignored) {
            }
        }
        playClick();
        rebuild();
    }

    private void cycleVfxDensity() {
        if (ClientConfig.SPEC.isLoaded()) {
            int cur = ClientConfig.VFX_DENSITY_LEVEL.get();
            int next = cur >= 3 ? 1 : (cur + 1);
            ClientConfig.VFX_DENSITY_LEVEL.set(next);
            try {
                ClientConfig.SPEC.save();
            } catch (Throwable ignored) {
            }
        }
        playClick();
        rebuild();
    }

    private static void playClick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.45f, 1.2f);
        }
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        var c=new ThreadCanvas(g,font,ThreadCanvas.clock()-opened);
        c.opacity=ThreadCanvas.ease(c.time*4.8f);
        c.shadeWorld(width,height,c.opacity,.76f);
        int cx=panelX+panelW/2;
        c.tetherLight(cx,height*.5f,panelW+55,panelH+44);
        c.center("显  现   ·   界  面",cx,panelY+10,ThreadCanvas.WARM,1);
        c.center("点击切换 · 即时保存",cx,panelY+23,ThreadCanvas.SILVER,.79f);
        int index=0;
        for (CfgBtn btn : buttons) {
            boolean hover=btn.hit(mouseX,mouseY);
            int y=btn.y+btn.h/2, sep=btn.label.indexOf('：');
            if (sep<0) {
                c.word(btn.label,cx,y,btn.w,true,hover);
                continue;
            }
            String value=btn.label.substring(sep+1);
            int x=btn.x+5, end=btn.x+btn.w-5-font.width(value);
            String name=c.fit(btn.label.substring(0,sep),end-x-22);
            int start=x+font.width(name)+5;
            float seed=index++*.27f;
            int color=hover?ThreadCanvas.WARM:btn.accentRgb;
            var path=new ThreadCanvas.Silk(start,y,end-5,y,ThreadCanvas.sin(seed*11+c.time)*1.8f);
            c.silk(path,0,1,color,hover?.97f:.44f,hover?1.06f:.63f,hover,seed);
            c.splinter(end-5,y,-.98f,hover?3.8f:2.4f,1.1f,seed,color,1);
            if (hover) c.glow(end-5,y,8,color,.39f);
            c.text(name,x,y-4,hover?ThreadCanvas.WARM:ThreadCanvas.PEARL,hover?1:.88f);
            c.text(value,end,y-4,hover?ThreadCanvas.WARM:ThreadCanvas.PEARL,1);
        }
        c.submit();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (CfgBtn btn : buttons) {
                if (btn.hit(mouseX, mouseY)) {
                    btn.action.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
