package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.ClientSetup;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class ConceptBladeSlotOverlay {
    private static final long HOLD_DURATION_MS = 260L;
    private static final long DECAY_DURATION_MS = 220L;

    private static float dissectHoldProgress = 0.0f;
    private static long lastUpdateMs = 0L;
    private static Screen lastScreen = null;
    private static int lastSlotIndex = -1;
    private static boolean triggeredThisHold = false;
    private static boolean dissectKeyHeldByEvent = false;

    private ConceptBladeSlotOverlay() {
    }

    public static boolean isShowingDissectPromptFor(ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.screen instanceof AbstractContainerScreen<?> screen)
                || isTextInputFocused(screen)) {
            return false;
        }
        Slot hovered = screen.getSlotUnderMouse();
        if (!isDissectableHoveredSlot(screen, mc.player, hovered)) {
            return false;
        }
        ItemStack slotStack = hovered.getItem();
        return slotStack == stack || ItemStack.matches(slotStack, stack);
    }

    public static float getDissectHoldProgress() {
        return Mth.clamp(dissectHoldProgress, 0.0f, 1.0f);
    }

    public static boolean isDissectKeyCurrentlyDown() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null
                && mc.screen instanceof AbstractContainerScreen<?> screen
                && !isTextInputFocused(screen)
                && (dissectKeyHeldByEvent || isDissectKeyDown(mc));
    }

    private static boolean isTextInputFocused(AbstractContainerScreen<?> screen) {
        return screen.getFocused() instanceof EditBox box && box.isVisible() && box.isFocused();
    }

    private static boolean isDissectableHoveredSlot(AbstractContainerScreen<?> screen, Player player, Slot hovered) {
        if (player == null || hovered == null || !hovered.hasItem()) {
            return false;
        }
        if (!screen.getMenu().getCarried().isEmpty()) {
            return false;
        }
        if (!ConceptKnifeDispatcher.isDissectableItemStack(hovered.getItem())) return false;
        if (!ConceptSight.canSee(player)) {
            return false;
        }
        return hovered.container == player.getInventory() || !(screen instanceof CreativeModeInventoryScreen);
    }

    private static boolean isDissectKeyDown(Minecraft mc) {
        InputConstants.Key key = ClientSetup.KEY_OPEN_DISSECT_PANEL.getKey();
        if (key.equals(InputConstants.UNKNOWN) || key.getValue() < 0) {
            return false;
        }
        long window = mc.getWindow().getWindow();
        if (key.getType() == InputConstants.Type.KEYSYM) {
            return InputConstants.isKeyDown(window, key.getValue());
        }
        if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
        }
        return false;
    }

    @SubscribeEvent
    public static void onHotbarRenderPost(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.HOTBAR)
                || DesktopWalkController.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui) {
            return;
        }
        int sw = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int sh = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int startX = sw / 2 - 90 + 2;
        int y = sh - 19;

        GuiGraphics g = event.getGuiGraphics();
        PoseStack pose = g.pose();
        boolean canSeeMods = OobTooltipRenderer.canClientSeeItemModifications();
        for (int i = 0; i < 9; i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (canSeeMods && ConceptBladeAttachment.isAttached(st)) {
                pose.pushPose();
                pose.translate(0.0f, 0.0f, 260.0f);
                drawGlassBladeCorner(g, startX + i * 20, y);
                pose.popPose();
            }
        }
    }

    @SubscribeEvent
    public static void onContainerScreenPost(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        PoseStack pose = g.pose();
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        int left = screen.getGuiLeft();
        int top = screen.getGuiTop();
        PaperThreads.bag(g,screen.getMenu(),screen.getSlotUnderMouse(),left,top,event.getMouseX(),event.getMouseY());
        boolean canSeeMods = OobTooltipRenderer.canClientSeeItemModifications();
        for (Slot slot : screen.getMenu().slots) {
            if (!slot.isActive()) {
                continue;
            }
            if (canSeeMods && player != null && slot.container == player.getInventory()
                    && com.abovethememe.core.conceptknife.HudConceptHandler.isInventorySlotSevered(player, slot.getContainerSlot())) {
                int sx = left + slot.x;
                int sy = top + slot.y;
                pose.pushPose();
                pose.translate(0.0f, 0.0f, 300.0f);
                g.fill(sx, sy, sx + 16, sy + 16, 0xD8120618);
                g.fill(sx, sy, sx + 16, sy + 1, 0xEECC66FF);
                g.fill(sx, sy + 15, sx + 16, sy + 16, 0xEECC66FF);
                for (int k = 0; k < 14; k++) {
                    g.fill(sx + 1 + k, sy + 1 + k, sx + 2 + k, sy + 2 + k, 0xFFFF4466);
                    g.fill(sx + 14 - k, sy + 1 + k, sx + 15 - k, sy + 2 + k, 0xFF55EEFF);
                }
                pose.popPose();
                continue;
            }
            ItemStack st = slot.getItem();
            if (canSeeMods && ConceptBladeAttachment.isAttached(st)) {
                pose.pushPose();
                pose.translate(0.0f, 0.0f, 260.0f);
                drawGlassBladeCorner(g, left + slot.x, top + slot.y);
                pose.popPose();
            }
        }
        long now = System.currentTimeMillis();
        float dtMs = lastUpdateMs > 0L ? (float) Mth.clamp(now - lastUpdateMs, 0L, 100L) : 16.0f;
        lastUpdateMs = now;

        if (screen != lastScreen) {
            lastScreen = screen;
            dissectHoldProgress = 0.0f;
            triggeredThisHold = false;
            lastSlotIndex = -1;
        }

        Slot hovered = screen.getSlotUnderMouse();
        boolean validTarget = player != null
                && !isTextInputFocused(screen)
                && isDissectableHoveredSlot(screen, player, hovered);

        if (validTarget) {
            if (hovered.index != lastSlotIndex) {
                dissectHoldProgress = 0.0f;
                triggeredThisHold = false;
                lastSlotIndex = hovered.index;
            }
            if (dissectKeyHeldByEvent || isDissectKeyDown(mc)) {
                if (!triggeredThisHold) {
                    dissectHoldProgress = Math.min(1.0f, dissectHoldProgress + (dtMs / (float) HOLD_DURATION_MS));
                    if (dissectHoldProgress >= 1.0f) {
                        triggeredThisHold = true;
                        dissectHoldProgress = 0.0f;
                        player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.45f, 1.55f);
                        boolean isPlayerInv = hovered.container == player.getInventory();
                        int slotIdx = isPlayerInv ? hovered.getSlotIndex() : hovered.index;
                        if (isPlayerInv && screen instanceof CreativeModeInventoryScreen) {
                            int raw=com.abovethememe.core.conceptknife.GraftSlot.slotOf(player,hovered.getItem());
                            if (raw<0) return;
                            slotIdx=player.inventoryMenu.getSlot(raw).getContainerSlot();
                        }
                        ConceptThreads.liftFromSlot(isPlayerInv ? 100000+slotIdx : slotIdx,
                                (left+hovered.x+8f)/screen.width,(top+hovered.y+8f)/screen.height);
                        ModNetwork.sendToServer(new SeverTraitRequestPacket(
                                OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT,
                                slotIdx,
                                BlockPos.ZERO,
                                SeverTraitRequestPacket.ACTION_OPEN_CONTAINER_SLOT,
                                isPlayerInv ? 1 : 0,
                                "",
                                0.0f
                        ));
                    }
                }
            } else {
                triggeredThisHold = false;
                dissectHoldProgress = Math.max(0.0f, dissectHoldProgress - (dtMs / (float) DECAY_DURATION_MS));
            }
        } else {
            triggeredThisHold = false;
            lastSlotIndex = -1;
            dissectHoldProgress = Math.max(0.0f, dissectHoldProgress - (dtMs / (float) DECAY_DURATION_MS));
        }

        ItemStack carried = screen.getMenu().getCarried();
        if (canSeeMods && !carried.isEmpty() && carried.getItem() instanceof ConceptKnifeItem
                && hovered != null && hovered.hasItem() && ConceptBladeAttachment.canAttachTo(hovered.getItem())) {
            String hint = "✦ 右键点击：将「刀」概念附着至 " + hovered.getItem().getHoverName().getString();
            int hw = mc.font.width(hint) + 12;
            int hx = (screen.width - hw) / 2;
            int hy = screen.height - 18;
            pose.pushPose();
            pose.translate(0.0f, 0.0f, 280.0f);
            g.fill(hx, hy, hx + hw, hy + 13, 0xAA0C1426);
            g.fill(hx, hy, hx + hw, hy + 1, 0xCC7BE8FF);
            g.drawCenteredString(mc.font, hint, screen.width / 2, hy + 3, 0xFFE6F7FF);
            pose.popPose();
        }
    }

    @SubscribeEvent
    public static void onContainerKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
            return;
        }
        if (isTextInputFocused(screen)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        if (matchesDissectKey(event.getKeyCode(), event.getScanCode())) {
            dissectKeyHeldByEvent = true;
            if (isDissectableHoveredSlot(screen, mc.player, screen.getSlotUnderMouse())) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onContainerKeyReleased(ScreenEvent.KeyReleased.Pre event) {
        if (matchesDissectKey(event.getKeyCode(), event.getScanCode())) {
            dissectKeyHeldByEvent = false;
        }
    }

    private static boolean matchesDissectKey(int keyCode, int scanCode) {
        if (ClientSetup.KEY_OPEN_DISSECT_PANEL.matches(keyCode, scanCode)) {
            return true;
        }
        InputConstants.Key key = ClientSetup.KEY_OPEN_DISSECT_PANEL.getKey();
        return keyCode == GLFW.GLFW_KEY_UNKNOWN
                && scanCode > 0
                && key.getType() == InputConstants.Type.KEYSYM
                && key.getValue() > 0
                && GLFW.glfwGetKeyScancode(key.getValue()) == scanCode;
    }

    @SubscribeEvent
    public static void onScreenClosing(ScreenEvent.Closing event) {
        dissectKeyHeldByEvent = false;
        if (event.getScreen() == lastScreen) {
            dissectHoldProgress = 0.0f;
            triggeredThisHold = false;
            lastSlotIndex = -1;
            lastScreen = null;
            lastUpdateMs = 0L;
        }
    }

    private static void drawGlassBladeCorner(GuiGraphics g, int x, int y) {
        // Frosted icy-cyan top-left specular L-bevel & tiny diagonal cut glint
        g.fill(x, y, x + 6, y + 1, 0xEEFFFFFF);
        g.fill(x, y + 1, x + 1, y + 6, 0xEEFFFFFF);
        g.fill(x + 1, y + 1, x + 5, y + 2, 0xCC7BE8FF);
        g.fill(x + 1, y + 2, x + 2, y + 5, 0xCC7BE8FF);
        g.fill(x + 3, y + 2, x + 4, y + 3, 0xFFFFFFFF);
        g.fill(x + 2, y + 3, x + 3, y + 4, 0xFF7BE8FF);
        g.fill(x + 1, y + 4, x + 2, y + 5, 0xFFCC99FF);
    }
}
