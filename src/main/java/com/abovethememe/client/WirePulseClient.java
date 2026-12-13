package com.abovethememe.client;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.entity.WirePulseEntity;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.core.Direction;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Presentation only. Mounting, input and signal strength are all server-owned. */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class WirePulseClient {
    private WirePulseClient() {}

    private static int ride = -1;
    private static boolean follow;
    private static Options temporaryCamera;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hidePlayer(RenderPlayerEvent.Pre event) {
        if (event.getEntity().getVehicle() instanceof WirePulseEntity) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hideHand(RenderHandEvent event) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.getVehicle() instanceof WirePulseEntity) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void hideContactOutline(RenderHighlightEvent.Block event) {
        var player = Minecraft.getInstance().player;
        if (player == null || !(player.getVehicle() instanceof WirePulseEntity pulse)) return;
        var pos = event.getTarget().getBlockPos();
        if (!pos.equals(pulse.blockPosition())) return;
        var state = pulse.level().getBlockState(pos);
        if (state.is(Blocks.REDSTONE_WIRE) || state.is(Blocks.REPEATER)) event.setCanceled(true);
    }

    // Borrow vanilla's collision-tested chase camera for the render frame only. Leave
    // player rotation, saved options and the user's chosen F5 view untouched between frames.
    @SubscribeEvent
    public static void followWire(TickEvent.RenderTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (temporaryCamera != null) {
            if (temporaryCamera.getCameraType() == CameraType.THIRD_PERSON_BACK)
                temporaryCamera.setCameraType(CameraType.FIRST_PERSON);
            temporaryCamera = null;
        }
        if (event.phase != TickEvent.Phase.START) return;
        if (mc.player == null || mc.getCameraEntity() != mc.player
                || !(mc.player.getVehicle() instanceof WirePulseEntity pulse)) {
            ride = -1;
            return;
        }
        if (ride != pulse.getId()) {
            ride = pulse.getId();
            follow = mc.options.getCameraType().isFirstPerson();
        }
        if (!mc.options.getCameraType().isFirstPerson()) follow = false;
        if (follow) {
            temporaryCamera = mc.options;
            temporaryCamera.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
    }

    private static String key(KeyMapping binding) {
        return binding.getTranslatedKeyMessage().getString();
    }

    private static String compass(Direction d) {
        return switch (d) {
            case EAST -> "东";
            case WEST -> "西";
            case NORTH -> "北";
            case SOUTH -> "南";
            default -> "";
        };
    }

    @SubscribeEvent
    public static void drawMeter(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.options.hideGui || mc.options.renderDebug
                || mc.getCameraEntity() != mc.player || !(mc.player.getVehicle() instanceof WirePulseEntity pulse)) return;
        Options opts = mc.options;
        var gui = event.getGuiGraphics();
        var font = mc.font;
        boolean live = pulse.powered();
        String keys = key(opts.keyUp) + key(opts.keyLeft) + key(opts.keyDown) + key(opts.keyRight);
        String hint = keys + " 选向   " + key(opts.keyJump) + (live ? " 断电   " : " 通电   ") + key(opts.keyShift) + " 还原";
        int color = live ? 0xffff7048 : 0xff96d7fa;
        int delay = pulse.delayRemaining();
        String caption = delay > 0 ? (pulse.level().getBlockState(pulse.blockPosition()).is(net.minecraft.world.level.block.Blocks.COMPARATOR)
                ? "比较器  " : "中继器  ") + delay + " 刻" : "电流  /  " + compass(pulse.heading());
        int w = Math.max(185, font.width(hint) + 16);
        float scale = Math.min(1, (event.getWindow().getGuiScaledWidth() - 16f) / w);
        gui.pose().pushPose();
        try {
            gui.pose().translate(8, 8, 0);
            gui.pose().scale(scale, scale, 1);
            gui.fillGradient(0, 0, w, 34, 0xe511141b, 0xcf0e1015);
            gui.fill(0, 0, 2, 34, color);
            gui.drawString(font, caption, 8, 6, delay > 0 ? 0xffffd491 : 0xfff4ede6, false);
            gui.drawString(font, live ? "通电 15" : "断电 00", w - 42, 6, color, false);
            for (int i = 0; i < 15; i++) {
                int x = w - 108 + 4 * i;
                gui.fill(x, 7, x + 3, 13, live ? color : 0xff40505a);
            }
            gui.drawString(font, hint, 8, 20, 0xffd7dce4, false);
        } finally {
            gui.pose().popPose();
        }
    }
}
