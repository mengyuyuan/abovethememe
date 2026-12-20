package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.block.MinedEntityBlockEntity;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.UpdateMinedEntityBlockPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MinedEntityConfigScreen extends Screen {

    private interface ClickAction {
        void run();
    }

    private record UiBtn(int x, int y, int w, int h, String label, int accentRgb, ClickAction action) {
        boolean hit(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private final long opened=ThreadCanvas.clock();
    private final BlockPos pos;
    private final String entityName;
    private final boolean isPlayerStatue;

    private boolean showBase;
    private float modelScale;
    private float facingYaw;
    private int poseIndex;
    private float yOffset;
    private boolean solidCollision;

    private int panelX, panelY, panelW, panelH;
    private int scaleSliderX, scaleSliderY, scaleSliderW, scaleSliderH;
    private int yOffsetSliderX, yOffsetSliderY, yOffsetSliderW, yOffsetSliderH;
    private int yawSliderX, yawSliderY, yawSliderW, yawSliderH;
    private int draggingSlider = 0; // 1 = scale, 2 = yaw, 3 = yOffset
    private int statusHintY = 0;
    private long lastSyncMs = 0L;

    private final List<UiBtn> buttons = new ArrayList<>();

    public MinedEntityConfigScreen(MinedEntityBlockEntity be) {
        super(Component.literal("雕像外观设置"));
        this.pos = be.getBlockPos().immutable();
        this.entityName = be.getEntityName().isEmpty() ? "实体雕像" : be.getEntityName();
        this.isPlayerStatue = "minecraft:player".equals(be.getEntityType()) || be.getEntityType().isEmpty();
        this.showBase = be.isShowBase();
        this.modelScale = be.getModelScale();
        this.facingYaw = normalizeYaw(be.getFacingYaw());
        this.poseIndex = be.getPoseIndex();
        this.yOffset = be.getYOffset();
        this.solidCollision = be.isSolidCollision();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        rebuildLayout();
    }

    private void rebuildLayout() {
        buttons.clear();
        panelW = Math.min(220, width - 16);
        panelH = Math.min(278, height - 10);
        panelX = Math.max(8, width - panelW - 18);
        panelY = Math.max(5, (height - panelH) / 2);

        int bx = panelX + 12;
        int bw = panelW - 24;
        boolean compact=height<270;
        int y = panelY + (compact?26:30);

        // 1. Per-statue base toggle
        buttons.add(new UiBtn(bx, y, bw, 16,
                "本雕像底座：" + (showBase ? "显示" : "已隐藏"),
                showBase ? 0x55EEFF : 0xFFAA44,
                () -> {
                    showBase = !showBase;
                    applyAndSync(true, false);
                    rebuildLayout();
                }));
        y += 19;

        // 2. Global hide-all-bases toggle
        boolean globalHide = ClientConfig.SPEC.isLoaded() && ClientConfig.HIDE_MINED_ENTITY_BASE.get();
        buttons.add(new UiBtn(bx, y, bw, 16,
                "全局隐藏所有底座：" + (globalHide ? "开启" : "关闭"),
                globalHide ? 0xFF77DD : 0x88BBDD,
                () -> {
                    if (ClientConfig.SPEC.isLoaded()) {
                        ClientConfig.HIDE_MINED_ENTITY_BASE.set(!ClientConfig.HIDE_MINED_ENTITY_BASE.get());
                        try {
                            ClientConfig.SPEC.save();
                        } catch (Throwable ignored) {
                        }
                    }
                    playClickSound(1.25f);
                    rebuildLayout();
                }));
        y += compact?18:22;

        // 3. Scale slider (label drawn at y, bar at y + 10)
        scaleSliderX = bx;
        scaleSliderY = y + 10;
        scaleSliderW = bw;
        scaleSliderH = 11;
        y += compact?21:24;

        // Quick scale preset buttons
        int gap = 3;
        int qw = (bw - gap * 4) / 5;
        addScalePresetBtn(bx, y, qw, "-0.25", () -> setScaleAndSync(modelScale - 0.25f));
        addScalePresetBtn(bx + (qw + gap), y, qw, "0.5x", () -> setScaleAndSync(0.5f));
        addScalePresetBtn(bx + (qw + gap) * 2, y, qw, "1.0x", () -> setScaleAndSync(1.0f));
        addScalePresetBtn(bx + (qw + gap) * 3, y, qw, "2.0x", () -> setScaleAndSync(2.0f));
        addScalePresetBtn(bx + (qw + gap) * 4, y, qw, "+0.25", () -> setScaleAndSync(modelScale + 0.25f));
        y += compact?17:20;

        // 3b. Y-Offset slider (label at y, bar at y + 10)
        yOffsetSliderX = bx;
        yOffsetSliderY = y + 10;
        yOffsetSliderW = bw;
        yOffsetSliderH = 11;
        y += compact?21:24;

        int yw = (bw - gap * 2) / 3;
        addScalePresetBtn(bx, y, yw, "下沉 -0.1", () -> {
            yOffset = snapYOffset(yOffset - 0.1f);
            applyAndSync(true, false);
        });
        addScalePresetBtn(bx + yw + gap, y, yw, "归零 0.0", () -> {
            yOffset = 0.0f;
            applyAndSync(true, false);
        });
        addScalePresetBtn(bx + (yw + gap) * 2, y, yw, "抬升 +0.1", () -> {
            yOffset = snapYOffset(yOffset + 0.1f);
            applyAndSync(true, false);
        });
        y += compact?17:20;

        // 4. Facing Yaw slider (label drawn at y, bar at y + 10)
        yawSliderX = bx;
        yawSliderY = y + 10;
        yawSliderW = bw;
        yawSliderH = 11;
        y += compact?21:24;

        addScalePresetBtn(bx, y, yw, "旋转 -45°", () -> {
            facingYaw = normalizeYaw(facingYaw - 45.0f);
            applyAndSync(true, false);
        });
        addScalePresetBtn(bx + yw + gap, y, yw, "归正 0°", () -> {
            facingYaw = 0.0f;
            applyAndSync(true, false);
        });
        addScalePresetBtn(bx + (yw + gap) * 2, y, yw, "旋转 +45°", () -> {
            facingYaw = normalizeYaw(facingYaw + 45.0f);
            applyAndSync(true, false);
        });
        y += compact?17:20;

        // 5. Collision toggle (+ Pose button when player statue)
        if (isPlayerStatue) {
            int hw = (bw - 4) / 2;
            buttons.add(new UiBtn(bx, y, hw, 16,
                    "碰撞：" + (solidCollision ? "实心" : "可穿行"),
                    solidCollision ? 0x66FFBB : 0xFFCC55,
                    () -> {
                        solidCollision = !solidCollision;
                        applyAndSync(true, false);
                        rebuildLayout();
                    }));
            buttons.add(new UiBtn(bx + hw + 4, y, hw, 16,
                    "姿势：" + poseLabel(poseIndex), 0xFFD966,
                    () -> {
                        poseIndex = (poseIndex + 1) % 4;
                        applyAndSync(true, false);
                        rebuildLayout();
                    }));
            y += compact?17:20;
        } else {
            buttons.add(new UiBtn(bx, y, bw, 16,
                    "碰撞箱：" + (solidCollision ? "实心阻挡" : "无碰撞可穿行"),
                    solidCollision ? 0x66FFBB : 0xFFCC55,
                    () -> {
                        solidCollision = !solidCollision;
                        applyAndSync(true, false);
                        rebuildLayout();
                    }));
            y += compact?17:20;
            statusHintY = y;
            y += 13;
        }

        // 6. Footer Reset + Done
        int fw = (bw - 6) / 2;
        buttons.add(new UiBtn(bx, y, fw, 17, "重置默认", 0xFF88AA, () -> {
            showBase = true;
            modelScale = 1.0f;
            yOffset = 0.0f;
            solidCollision = true;
            poseIndex = 0;
            applyAndSync(true, false);
            rebuildLayout();
        }));
        buttons.add(new UiBtn(bx + fw + 6, y, fw, 17, "完成", 0x7BE8FF, this::onClose));
    }

    private void addScalePresetBtn(int x, int y, int w, String label, ClickAction action) {
        buttons.add(new UiBtn(x, y, w, 16, label, 0xA8DCFF, action));
    }

    private void setScaleAndSync(float next) {
        modelScale = snapScale(next);
        applyAndSync(true, false);
    }

    private static float snapScale(float val) {
        float clamped = Mth.clamp(val, 0.25f, 4.0f);
        return Math.round(clamped * 20.0f) / 20.0f;
    }

    private static float snapYOffset(float val) {
        float clamped = Mth.clamp(val, -0.5f, 1.0f);
        return Math.round(clamped * 20.0f) / 20.0f;
    }

    private static float normalizeYaw(float yaw) {
        float m = yaw % 360.0f;
        return m < 0.0f ? m + 360.0f : m;
    }

    private static String poseLabel(int idx) {
        return switch (((idx % 4) + 4) % 4) {
            case 1 -> "挥手致意";
            case 2 -> "潜行警戒";
            case 3 -> "仰望敬礼";
            default -> "标准站立";
        };
    }

    private void applyAndSync(boolean forcePacket, boolean releaseEntity) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof MinedEntityBlockEntity be) {
            be.setShowBase(showBase);
            be.setModelScale(modelScale);
            be.setFacingYaw(facingYaw);
            be.setPoseIndex(poseIndex);
            be.setYOffset(yOffset);
            be.setSolidCollision(solidCollision);
        }
        long now = System.currentTimeMillis();
        if (forcePacket || releaseEntity || now - lastSyncMs >= 40L) {
            lastSyncMs = now;
            ModNetwork.sendToServer(new UpdateMinedEntityBlockPacket(
                    pos, showBase, modelScale, facingYaw, poseIndex, yOffset, solidCollision, releaseEntity
            ));
        }
        if (forcePacket) {
            playClickSound(1.15f);
        }
    }

    private static void playClickSound(float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.45f, pitch);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Frosted OOB side panel (no full-screen dim so the live statue remains crisp in world!)
        boolean inspect=ConceptSight.canSee(Minecraft.getInstance().player);
        var c=new ThreadCanvas(g,font,ThreadCanvas.clock()-opened);
        c.opacity=ThreadCanvas.ease(c.time*4.5f);
        int cx=panelX+panelW/2, cy=panelY+panelH/2;
        c.tetherLight(cx,cy,panelW+28,panelH+25);
        if (inspect) {
            var focus=ThreadSight.project(com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_BLOCK,-1,pos,width,height);
            if (focus!=null && focus.x()<panelX-12) {
                var path=new ThreadCanvas.Silk(focus.x(),focus.y(),panelX+4,panelY+11,6);
                c.silk(path,0,c.opacity,ThreadCanvas.SILVER,.74f,1,true,.4f);
                c.glint(focus.x(),focus.y(),4,ThreadCanvas.PEARL,.86f);
            }
        }
        c.center(inspect?"实体方块 · 显形":"雕像外观",cx,panelY+9,ThreadCanvas.WARM,1);
        if (inspect) c.center(c.fit(entityName,panelW-24),cx,panelY+20,ThreadCanvas.SILVER,.92f);

        String scaleLbl = String.format(Locale.ROOT, "模型大小：%.2fx  (0.25x ~ 4.00x)", modelScale);
        c.text(c.fit(scaleLbl,scaleSliderW),scaleSliderX,scaleSliderY-10,ThreadCanvas.PEARL,1);
        float scaleRatio = Mth.clamp((modelScale - 0.25f) / 3.75f, 0.0f, 1.0f);
        renderSliderBar(c, scaleSliderX, scaleSliderY, scaleSliderW, scaleSliderH, scaleRatio, 0xFF66EEFF,
                draggingSlider == 1 || inRect(mouseX, mouseY, scaleSliderX, scaleSliderY, scaleSliderW, scaleSliderH));

        // Y-offset label + slider bar
        String yOffLbl = String.format(Locale.ROOT, "高度微调：%+.2f 格 (-0.50 ~ +1.00)", yOffset);
        c.text(c.fit(yOffLbl,yOffsetSliderW),yOffsetSliderX,yOffsetSliderY-10,ThreadCanvas.PEARL,1);
        float yOffRatio = Mth.clamp((yOffset + 0.5f) / 1.5f, 0.0f, 1.0f);
        renderSliderBar(c, yOffsetSliderX, yOffsetSliderY, yOffsetSliderW, yOffsetSliderH, yOffRatio, 0xFF66FFAA,
                draggingSlider == 3 || inRect(mouseX, mouseY, yOffsetSliderX, yOffsetSliderY, yOffsetSliderW, yOffsetSliderH));

        // Yaw label + slider bar
        String yawLbl = String.format(Locale.ROOT, "模型朝向：%d°  (0° ~ 360°)", Math.round(normalizeYaw(facingYaw)));
        c.text(c.fit(yawLbl,yawSliderW),yawSliderX,yawSliderY-10,ThreadCanvas.PEARL,1);
        float yawRatio = Mth.clamp(normalizeYaw(facingYaw) / 360.0f, 0.0f, 1.0f);
        renderSliderBar(c, yawSliderX, yawSliderY, yawSliderW, yawSliderH, yawRatio, 0xFFFFCC55,
                draggingSlider == 2 || inRect(mouseX, mouseY, yawSliderX, yawSliderY, yawSliderW, yawSliderH));

        if (!isPlayerStatue && inspect) {
            c.center("持概念刀右键可切回活体",cx,statusHintY+4,ThreadCanvas.SILVER,.9f);
        }
        for (UiBtn btn : buttons) {
            c.word(btn.label,btn.x+btn.w*.5f,btn.y+btn.h*.5f,btn.w,
                    "完成".equals(btn.label),btn.hit(mouseX,mouseY));
        }
        c.submit();
    }

    private static void renderSliderBar(ThreadCanvas c,int x,int y,int w,int h,float ratio,int tone,boolean active) {
        float at=x+2+(w-4)*ratio,mid=y+h*.5f;
        c.line(x,mid,x+w,mid,.8f,ThreadCanvas.SILVER,.53f);
        if (at>x) c.line(x,mid,at,mid,1.06f,tone,.95f);
        c.glow(at,mid,active?10:5,tone,active?.59f:.31f);
        c.splinter(at,mid,-1.12f,active?5:4,1.6f,.35f,ThreadCanvas.PEARL,1);
    }

    private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private void updateSliderFromMouse(int which, double mouseX) {
        if (which == 1) {
            float u = Mth.clamp((float) ((mouseX - scaleSliderX) / Math.max(1, scaleSliderW)), 0.0f, 1.0f);
            modelScale = snapScale(0.25f + u * 3.75f);
            applyAndSync(false, false);
        } else if (which == 2) {
            float u = Mth.clamp((float) ((mouseX - yawSliderX) / Math.max(1, yawSliderW)), 0.0f, 1.0f);
            facingYaw = normalizeYaw(Math.round(u * 72.0f) * 5.0f);
            applyAndSync(false, false);
        } else if (which == 3) {
            float u = Mth.clamp((float) ((mouseX - yOffsetSliderX) / Math.max(1, yOffsetSliderW)), 0.0f, 1.0f);
            yOffset = snapYOffset(-0.5f + u * 1.5f);
            applyAndSync(false, false);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (inRect(mouseX, mouseY, scaleSliderX, scaleSliderY - 2, scaleSliderW, scaleSliderH + 4)) {
            draggingSlider = 1;
            updateSliderFromMouse(1, mouseX);
            return true;
        }
        if (inRect(mouseX, mouseY, yOffsetSliderX, yOffsetSliderY - 2, yOffsetSliderW, yOffsetSliderH + 4)) {
            draggingSlider = 3;
            updateSliderFromMouse(3, mouseX);
            return true;
        }
        if (inRect(mouseX, mouseY, yawSliderX, yawSliderY - 2, yawSliderW, yawSliderH + 4)) {
            draggingSlider = 2;
            updateSliderFromMouse(2, mouseX);
            return true;
        }
        for (UiBtn btn : buttons) {
            if (btn.hit(mouseX, mouseY)) {
                btn.action.run();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && draggingSlider != 0) {
            updateSliderFromMouse(draggingSlider, mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && draggingSlider != 0) {
            draggingSlider = 0;
            applyAndSync(true, false);
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }
}
