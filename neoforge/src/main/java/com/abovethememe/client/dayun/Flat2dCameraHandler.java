package com.abovethememe.client.dayun;

import com.abovethememe.client.gui.AnomalyHud;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode;
import com.abovethememe.core.dayun.PaperWater;
import com.abovethememe.core.dayun.Flat2dPhysicsHandler;
import com.abovethememe.core.dayun.Flat2dSurfaceMatrix;
import com.abovethememe.core.dayun.Flat2dSurfaceMatrix.SurfaceCategory;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.network.Flat2dInputPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.LecternScreen;
import net.minecraft.world.inventory.LecternMenu;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * Smooth client-side 2D paper flutter prediction, all-surface WASD movement with corner-wrapping,
 * Dayun rodeo steadying pulses, mural framing, and 2D HUD cues.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public class Flat2dCameraHandler {

    private static boolean prevShiftDown = false;
    private static boolean prevJumpDown = false;
    private static boolean sentWrap, sentMotion, wrapHeldAtExit;
    private static boolean clientManagedNoGrav = false;
    private static PaperWater.Landing landing;
    private static int paperAirplaneGraceTicks = 0;
    private static float smoothedCameraRoll = 0.0f;
    private static long lastRollNanos = 0L;

    public static boolean isLocalPaperAirplaneActive() {
        return paperAirplaneGraceTicks > 0;
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        resetClientTracking();
    }

    @SubscribeEvent
    public static void onClientClone(ClientPlayerNetworkEvent.Clone event) {
        resetClientTracking();
    }

    private static void resetClientTracking() {
        Flat2dView.reset();
        wrapHeldAtExit=false;
        sentWrap=sentMotion=false;
        landing = null;
        prevShiftDown = false;
        prevJumpDown = false;
        clientManagedNoGrav = false;
        paperAirplaneGraceTicks = 0;
        smoothedCameraRoll = 0.0f;
        lastRollNanos = 0L;
    }

    private static void syncClientNoGravity(Minecraft mc, boolean enable) {
        if (mc.player == null) {
            return;
        }
        if (enable) {
            clientManagedNoGrav = true;
            mc.player.setNoGravity(true);
        } else if (clientManagedNoGrav) {
            clientManagedNoGrav = false;
            mc.player.setNoGravity(false);
        }
    }

    static double reach(net.minecraft.world.entity.player.Player player,boolean block) {
        return block ? player.blockInteractionRange() : player.entityInteractionRange();
    }

    public static void clearLocal2dState() {
        Flat2dView.reset();
        landing = null;
        syncClientNoGravity(Minecraft.getInstance(), false);
        paperAirplaneGraceTicks = 0;
    }

    private static boolean bound(Minecraft mc) {
        return mc.player != null && Flat2dCapabilityProvider.get(mc.player)
                .map(cap -> cap.is2d() && cap.getSurfaceMode() == SurfaceMode.BOUND_BOOK).orElse(false);
    }

    @SubscribeEvent
    public static void bookKeys(ScreenEvent.KeyPressed.Pre event) {
        var mc = Minecraft.getInstance();
        if (!(event.getScreen() instanceof LecternScreen book) || !bound(mc) || mc.gameMode == null) return;
        int key = event.getKeyCode(), scan = event.getScanCode();
        if (mc.options.keyShift.matches(key, scan)) book.onClose();
        else if (mc.options.keyLeft.matches(key, scan))
            mc.gameMode.handleInventoryButtonClick(book.getMenu().containerId, LecternMenu.BUTTON_PREV_PAGE);
        else if (mc.options.keyRight.matches(key, scan))
            mc.gameMode.handleInventoryButtonClick(book.getMenu().containerId, LecternMenu.BUTTON_NEXT_PAGE);
        else return;
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void bookReader(ScreenEvent.Render.Post event) {
        var mc = Minecraft.getInstance();
        if (!(event.getScreen() instanceof LecternScreen book) || !bound(mc)) return;
        var graphics = event.getGuiGraphics();
        int x = book.width / 2;
        int column = x + ((book.getMenu().getPage() & 1) == 0 ? -47 : 45);
        // Leave page text and the two corner buttons free. Render the actual player's skin.
        com.abovethememe.port.Meshes.preview(graphics, column, 175, 83,
                column - event.getMouseX(), 165 - event.getMouseY(), mc.player);
        var keys = Component.empty().append(mc.options.keyLeft.getTranslatedKeyMessage()).append(" / ")
                .append(mc.options.keyRight.getTranslatedKeyMessage()).append("  翻页    ")
                .append(mc.options.keyShift.getTranslatedKeyMessage()).append("  离开书页");
        graphics.drawCenteredString(mc.font, keys, x, 6, 0xF2D998);
    }

    @SubscribeEvent
    public static void boatInput(MovementInputUpdateEvent event) {
        if (!Flat2dPaperAirplaneRenderer.isPaperBoatActive(event.getEntity())) return;
        // Suppress vanilla swimming's upward impulse, without releasing the actual
        // binding. Space held across the shore can glide on the very first air tick.
        event.getInput().jumping = false;
        paperAirplaneGraceTicks = 0;
    }

    @SubscribeEvent
    public static void onClientTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Flat2dView.tick(mc);
        boolean touch=false;
        while (com.abovethememe.client.ClientSetup.PLANE_SELECT.consumeClick())
            if (mc.screen==null && Flat2dView.selected(mc.player)) SurfaceCursor.cycle();
        while (com.abovethememe.client.ClientSetup.PLANE_TOUCH.consumeClick()) touch=true;
        boolean freeToggle=false;
        while (com.abovethememe.client.ClientSetup.FREE_ROAM.consumeClick()) freeToggle=true;
        boolean sectionToggle=false;
        while (com.abovethememe.client.ClientSetup.SECTION_PLAY.consumeClick()) sectionToggle=true;
        if (mc.player == null || mc.level == null) return;
        if (mc.screen != null) {
            if (sentMotion || sentWrap) {
                var state=Flat2dCapabilityProvider.existing(mc.player);
                if (state!=null && state.is2d() && state.getSurfaceMode()==SurfaceMode.SURFACE_CLING && !state.inSection())
                    ModNetwork.CHANNEL.sendToServer(new Flat2dInputPacket(Flat2dInputPacket.Action.PLANE_MOVE,
                            state.getAttachedFace().get3DDataValue(),state.getAttachedBlockPos(),0,0,0,0,0,mc.player.getYRot()));
                sentWrap=sentMotion=false;
                Flat2dView.release();
            }
            landing = null;
            if (!mc.isPaused() && Flat2dPaperAirplaneRenderer.isPaperBoatActive(mc.player)) {
                paperAirplaneGraceTicks = 0;
                Flat2dPhysicsHandler.floatPaperBoat(mc.player);
            }
            return;
        }

        boolean jumpDown = mc.options.keyJump.isDown();
        boolean jumpEdge = jumpDown && !prevJumpDown;
        prevJumpDown = jumpDown;

        boolean shiftDown = mc.options.keyShift.isDown();
        boolean shiftEdge = shiftDown && !prevShiftDown;
        prevShiftDown = shiftDown;

        if (mc.player.getVehicle() instanceof DayunFlatEntity flat && flat.isAlive()) {
            if (jumpEdge && (flat.getBuckTelegraph() > 0 || flat.isTamed())) {
                ModNetwork.sendToServer(new Flat2dInputPacket(
                        Flat2dInputPacket.Action.RODEO_STEADY_PULSE,
                        Direction.UP.get3DDataValue(),
                        flat.blockPosition(),
                        0, 0, 0, 0, 0, mc.player.getYRot()));
            }
            return;
        }

        IFlat2dCapability cap = Flat2dCapabilityProvider.get(mc.player).orElse(null);
        if (cap==null || !cap.is2d() || cap.inSection() || cap.getSurfaceMode()!=SurfaceMode.SURFACE_CLING) {
            sentWrap=sentMotion=false;
        }
        if (cap == null || !cap.is2d()) {
            landing = null;
            syncClientNoGravity(mc, false);
            paperAirplaneGraceTicks = 0;
            return;
        }
        if (cap.getSurfaceMode() != SurfaceMode.STANDING_PAPER || mc.player.isPassenger()
                || mc.player.onGround() || mc.player.getAbilities().flying) landing = null;
        if (cap.getSurfaceMode() == SurfaceMode.BOUND_BOOK) return;
        if (touch && !mc.player.isPassenger()) {
            ModNetwork.CHANNEL.sendToServer(Flat2dInputPacket.touch(SurfaceCursor.touchTarget(mc)));
            return;
        }
        if (cap.ridingSurface() && !freeToggle) return;
        if (freeToggle && cap.getSurfaceMode()!=SurfaceMode.WALL_SPLAT && !mc.player.isPassenger()) {
            wrapHeldAtExit=!cap.isFreeRoam() && com.abovethememe.client.ClientSetup.WRAP_BLOCK.isDown();
            ModNetwork.CHANNEL.sendToServer(new Flat2dInputPacket(Flat2dInputPacket.Action.TOGGLE_FREE_ROAM,
                    cap.getAttachedFace().get3DDataValue(),cap.getAttachedBlockPos(),0,0,0,0,0,mc.player.getYRot()));
            Flat2dView.release();
            sentWrap=sentMotion=false;
            return;
        }
        if (sectionToggle || cap.inSection()) {
            float f=(mc.options.keyUp.isDown()?1:0)-(mc.options.keyDown.isDown()?1:0);
            float r=(mc.options.keyRight.isDown()?1:0)-(mc.options.keyLeft.isDown()?1:0);
            if (cap.inSection() && !Flat2dView.selected(mc.player)) {
                var u=com.abovethememe.core.dayun.SectionPlay.right(cap.getAttachedFace());
                var look=Vec3.directionFromRotation(0,mc.player.getYRot());
                r=(float)Math.max(-1,Math.min(1,u.dot(look)*f+u.dot(look.cross(new Vec3(0,1,0)))*r));
            }
            ModNetwork.sendToServer(new Flat2dInputPacket(
                    sectionToggle?Flat2dInputPacket.Action.TOGGLE_SECTION:Flat2dInputPacket.Action.SECTION_MOVE,
                    cap.getAttachedFace().get3DDataValue(),cap.getAttachedBlockPos(),0,jumpEdge?1:0,0,
                    r,f,mc.player.getYRot()));
            if (cap.inSection()) {
                syncClientNoGravity(mc,true);
                mc.player.setDeltaMovement(Vec3.ZERO);
            }
            Flat2dView.release();
            return;
        }
        boolean boat = Flat2dPaperAirplaneRenderer.isPaperBoatActive(mc.player);
        if (boat) paperAirplaneGraceTicks = 0;
        if (boat || mc.player.isInWater()) {
            cap.setWetTicks(Math.min(240, Math.max(cap.getWetTicks() + 2, 2)));
        } else if (mc.player.isInWaterRainOrBubble()) {
            if (cap.getWetTicks() < 120) {
                cap.setWetTicks(120);
            }
        } else if (cap.getWetTicks() > 0) {
            cap.setWetTicks(cap.getWetTicks() - 1);
        }
        if (cap.getCharTicks() > 0) {
            cap.setCharTicks(cap.getCharTicks() - 1);
        }
        if (cap.getSurfaceMode() == SurfaceMode.WALL_SPLAT) {
            if (cap.getSplatTicks() > 0) {
                cap.setSplatTicks(cap.getSplatTicks() - 1);
            }
            syncClientNoGravity(mc, false);
            paperAirplaneGraceTicks = 0;
            mc.player.setDeltaMovement(Vec3.ZERO);
            return;
        }

        boolean wrap=com.abovethememe.client.ClientSetup.WRAP_BLOCK.isDown();
        // F8 wins over an Alt grip that is still down. A new press can
        // immediately start another wrap at the destination.
        if (!wrap) wrapHeldAtExit=false;
        if (cap.isFreeRoam() && wrapHeldAtExit) wrap=false;
        if ((shiftEdge && !cap.isFreeRoam()) || (wrap && cap.getSurfaceMode()==SurfaceMode.STANDING_PAPER)) {
            BlockPos gapPos = wrap ? null : findSqueezableGap(mc);
            if (gapPos != null) {
                Vec3 look = mc.player.getLookAngle();
                ModNetwork.sendToServer(new Flat2dInputPacket(
                        Flat2dInputPacket.Action.SQUEEZE_GAP,
                        Direction.NORTH.get3DDataValue(),
                        gapPos,
                        (float) look.x, 0.0f, (float) look.z,
                        0, 1, mc.player.getYRot()));
                return;
            }
            BlockPos below=mc.player.blockPosition().below();
            SurfaceProbe probe = wrap && Flat2dSurfaceMatrix.isAttachableSurface(mc.level,below)
                    ? new SurfaceProbe(below,Direction.UP) : findAdjacentSurface(mc);
            if (cap.getSurfaceMode() == SurfaceMode.STANDING_PAPER && probe != null) {
                Direction face = probe.face;
                BlockPos pos = probe.support;
                mc.player.setDeltaMovement(Vec3.ZERO);
                ModNetwork.sendToServer(new Flat2dInputPacket(
                        Flat2dInputPacket.Action.TOGGLE_CLING,
                        face.get3DDataValue(),
                        pos,
                        0, 0, 0, 0, 0, mc.player.getYRot()));
                return;
            }
        }

        // Paper-Boat water floating + Paper-flutter descent & 3D Paper-Airplane glide when airborne
        if (cap.getSurfaceMode() == SurfaceMode.STANDING_PAPER) {
            syncClientNoGravity(mc, false);
            if (boat || landing != null) {
                Vec3 v = mc.player.getDeltaMovement();
                float fwd = (mc.options.keyUp.isDown() ? 1.0f : 0.0f) - (mc.options.keyDown.isDown() ? 1.0f : 0.0f);
                float str = (mc.options.keyRight.isDown() ? 1.0f : 0.0f) - (mc.options.keyLeft.isDown() ? 1.0f : 0.0f);
                Vec3 look = mc.player.getLookAngle();
                Vec3 fVec = new Vec3(look.x, 0.0, look.z);
                fVec = fVec.lengthSqr() < 1e-4 ? new Vec3(0.0, 0.0, 1.0) : fVec.normalize();
                Vec3 rVec = fVec.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
                Vec3 inputDir = fVec.scale(fwd).add(rVec.scale(str));
                if (landing == null && boat && !mc.player.getAbilities().flying)
                    landing = PaperWater.bank(mc.player,inputDir);
                if (landing != null) {
                    if (landing.advance(mc.player,inputDir)) return;
                    landing = null;
                    if (!boat) return;
                }
                double nextX = v.x;
                double nextZ = v.z;
                if (inputDir.lengthSqr() > 1e-4) {
                    Vec3 boosted = inputDir.normalize().scale(0.32);
                    nextX = Mth.lerp(0.45f, (float) v.x, (float) boosted.x);
                    nextZ = Mth.lerp(0.45f, (float) v.z, (float) boosted.z);
                } else {
                    nextX = v.x * 0.92;
                    nextZ = v.z * 0.92;
                }
                double len = Math.sqrt(nextX * nextX + nextZ * nextZ);
                if (len > 0.42) {
                    double k = 0.42 / len;
                    nextX *= k;
                    nextZ *= k;
                }
                mc.player.setDeltaMovement(nextX, v.y, nextZ);
                Flat2dPhysicsHandler.floatPaperBoat(mc.player);
            } else if (!mc.player.onGround()) {
                Vec3 v = mc.player.getDeltaMovement();
                boolean creativeFlyForward = mc.player.getAbilities().flying
                        && mc.options.keyUp.isDown()
                        && v.horizontalDistanceSqr() > 0.02;
                if ((jumpDown && !mc.player.getAbilities().flying) || creativeFlyForward) {
                    paperAirplaneGraceTicks = 10;
                } else if (paperAirplaneGraceTicks > 0) {
                    paperAirplaneGraceTicks--;
                }

                if (jumpDown && !mc.player.getAbilities().flying) {
                    Vec3 look = mc.player.getLookAngle();
                    Vec3 hFwd = new Vec3(look.x, 0.0, look.z);
                    if (hFwd.lengthSqr() > 1e-4) {
                        hFwd = hFwd.normalize();
                        double nextVy = -0.032;
                        mc.player.setDeltaMovement(hFwd.x * 0.48, nextVy, hFwd.z * 0.48);
                        mc.player.fallDistance = 0.0f;
                        ModNetwork.sendToServer(new Flat2dInputPacket(
                                Flat2dInputPacket.Action.PAPER_GLIDE_TICK,
                                Direction.UP.get3DDataValue(),
                                mc.player.blockPosition(),
                                (float) hFwd.x, 0.0f, (float) hFwd.z,
                                0, 1, mc.player.getYRot()));
                    }
                } else if (shiftDown && !mc.player.getAbilities().flying) {
                    Vec3 look = mc.player.getLookAngle();
                    Vec3 hFwd = new Vec3(look.x, 0.0, look.z);
                    hFwd = hFwd.lengthSqr() > 1e-4 ? hFwd.normalize() : Vec3.ZERO;
                    double nextVy = Math.max(-0.95, Math.min(-0.14, v.y - 0.14));
                    mc.player.setDeltaMovement(hFwd.x * 0.42, nextVy, hFwd.z * 0.42);
                    mc.player.fallDistance = 0.0f;
                    ModNetwork.sendToServer(new Flat2dInputPacket(
                            Flat2dInputPacket.Action.PAPER_DIVE_TICK,
                            Direction.UP.get3DDataValue(),
                            mc.player.blockPosition(),
                            (float) hFwd.x, 0.0f, (float) hFwd.z,
                            0, 1, mc.player.getYRot()));
                } else if (!mc.player.getAbilities().flying && v.y < -0.075
                        && com.abovethememe.core.dayun.SurfaceMotion.canFlutter(mc.player)) {
                    double swayX = Math.sin((mc.player.tickCount + mc.player.getId()) * 0.25) * 0.022;
                    double swayZ = Math.cos((mc.player.tickCount + mc.player.getId()) * 0.25) * 0.022;
                    mc.player.setDeltaMovement(v.x * 0.92 + swayX, -0.075, v.z * 0.92 + swayZ);
                    mc.player.fallDistance = 0.0f;
                }

                if (paperAirplaneGraceTicks > 0 && (mc.player.tickCount % 4) == 0) {
                    float yawRad = mc.player.getYRot() * Mth.DEG_TO_RAD;
                    double side = ((mc.player.tickCount / 4) % 2 == 0) ? 0.68 : -0.68;
                    double rightX = Math.cos(yawRad) * side;
                    double rightZ = Math.sin(yawRad) * side;
                    mc.level.addParticle(ParticleTypes.END_ROD,
                            mc.player.getX() + rightX, mc.player.getY() + 0.64, mc.player.getZ() + rightZ,
                            0.0, 0.0, 0.0);
                }
            } else {
                paperAirplaneGraceTicks = 0;
            }
        } else {
            paperAirplaneGraceTicks = 0;
        }

        if (cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING) {
            syncClientNoGravity(mc, cap.getAttachedFace() != Direction.UP);
            mc.player.fallDistance = 0.0f;
            if (jumpEdge) {
                ModNetwork.sendToServer(new Flat2dInputPacket(
                        Flat2dInputPacket.Action.DETACH_JUMP,
                        cap.getAttachedFace().get3DDataValue(),
                        cap.getAttachedBlockPos(),
                        0, 0, 0, 0, 0, mc.player.getYRot()));
            }

            float fwd = (mc.options.keyUp.isDown() ? 1.0f : 0.0f) - (mc.options.keyDown.isDown() ? 1.0f : 0.0f);
            float str = (mc.options.keyRight.isDown() ? 1.0f : 0.0f) - (mc.options.keyLeft.isDown() ? 1.0f : 0.0f);
            boolean moving=fwd!=0 || str!=0;
            boolean changed=sentWrap!=wrap || sentMotion && !moving;
            sentWrap=wrap;
            sentMotion=moving;
            if (moving || changed || (wrap!=com.abovethememe.core.dayun.SurfaceMotion.wrapping(cap)
                    && (wrap || !com.abovethememe.core.dayun.SurfaceMotion.buried(mc.player,cap)))) {
                Direction face = cap.getAttachedFace();
                // Keep the key direction if the body crosses an edge while
                // this packet is in flight. Zero explicitly releases it.
                boolean plane=!moving || Flat2dView.selected(mc.player)
                        && !com.abovethememe.core.dayun.SurfaceMotion.buried(mc.player,cap);
                if (wrap || plane) Flat2dView.release();
                var input=wrap || plane ? new Flat2dView.Controls(Vec3.ZERO,fwd,str)
                        : Flat2dView.controls(mc.player,face,fwd,str);
                Vec3 look=input.look();
                // Only the server knows which of the nearby edges are currently cut.
                mc.player.setDeltaMovement(Vec3.ZERO);
                ModNetwork.sendToServer(new Flat2dInputPacket(
                        wrap?Flat2dInputPacket.Action.WRAP_BLOCK:
                                plane?Flat2dInputPacket.Action.PLANE_MOVE:Flat2dInputPacket.Action.SURFACE_MOVE,
                        face.get3DDataValue(),
                        cap.getAttachedBlockPos(),
                        (float) look.x, (float) look.y, (float) look.z,
                        input.strafe(), input.forward(), mc.player.getYRot()));
            } else {
                Flat2dView.release();
                mc.player.setDeltaMovement(Vec3.ZERO);
            }
        }
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (Flat2dView.rendering()) {
            smoothedCameraRoll = 0;
            lastRollNanos = 0;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float targetRoll = 0.0f;
        if (mc.player != null) {
            IFlat2dCapability cap = Flat2dCapabilityProvider.get(mc.player).orElse(null);
            if (cap != null && cap.is2d()) {
                if (cap.getSurfaceMode() == SurfaceMode.WALL_SPLAT) {
                    targetRoll = 7.5f;
                } else if (cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING) {
                    Direction f = cap.getAttachedFace();
                    // Gentle 3.5-deg tilt on vertical walls; keep level (no jarring 180 flip!) on ceiling/leaves
                    if (f.getAxis().isHorizontal()) {
                        targetRoll = (f.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 3.5f : -3.5f);
                    }
                }
            }
        }
        long now = System.nanoTime();
        double dt = (lastRollNanos == 0L) ? 0.016 : Mth.clamp((now - lastRollNanos) / 1_000_000_000.0, 0.0, 0.1);
        lastRollNanos = now;
        float alpha = 1.0f - (float) Math.exp(-dt * 12.0);
        smoothedCameraRoll = Mth.lerp(alpha, smoothedCameraRoll, targetRoll);
        if (Math.abs(smoothedCameraRoll - targetRoll) < 0.05f) {
            smoothedCameraRoll = targetRoll;
        }
        if (Math.abs(smoothedCameraRoll) > 0.01f) {
            event.setRoll(event.getRoll() + smoothedCameraRoll);
        }
    }

    @SubscribeEvent
    public static void onRenderHud(RenderGuiLayerEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui
                || !net.neoforged.neoforge.client.gui.VanillaGuiLayers.HOTBAR.equals(event.getName())) {
            return;
        }
        GuiGraphics gg = event.getGuiGraphics();
        int w = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int h = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight();
        boolean hasTool = com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(mc.player);
        boolean holdingBox = mc.player.getMainHandItem().getItem() instanceof com.abovethememe.item.ContainmentBoxItem
                || mc.player.getOffhandItem().getItem() instanceof com.abovethememe.item.ContainmentBoxItem;

        if (mc.player.getVehicle() instanceof DayunFlatEntity flat) {
            if (hasTool || holdingBox) {
                if (!AnomalyHud.full()) {
                    boolean alert = flat.getBuckTelegraph() > 0;
                    if (alert || !flat.isTamed() || AnomalyHud.Hint.RIDE.show(holdingBox ? 1 : 2)) {
                        String jump = mc.options.keyJump.getTranslatedKeyMessage().getString();
                        AnomalyHud.hint(gg, alert ? jump + "  稳住" : !flat.isTamed() ? "驯服  " + flat.getTameProgress() + "%"
                                : holdingBox ? "右键  封存大运" : jump + "  漂移    " + Flat2dView.hint() + "    Alt  更多", h - 56, alert ? 0xffaf60 : 0xc8e8de);
                    }
                    return;
                }
                String msg = flat.isTamed()
                        ? "✦ [已驯服二维大运] 骑着直接持空异常收容盒右键即可封存！(WASD 贴墙驰骋 | Space 涡轮漂移 | Shift 下车)"
                        : "✦ [大运驯服: " + flat.getTameProgress() + "%] "
                        + (flat.getBuckTelegraph() > 0 ? "★ 闪橙预警！按 Space 提速 +25%！" : "稳坐自动驯服...");
                int color = flat.getBuckTelegraph() > 0 ? 0xFFAA33 : (flat.isTamed() ? 0x55FF88 : 0xFFE680);
                gg.drawCenteredString(mc.font, Component.literal(msg), w / 2, h - 56, color);
            }
            return;
        }

        IFlat2dCapability cap = Flat2dCapabilityProvider.get(mc.player).orElse(null);
        if (cap == null || !cap.is2d()) {
            return;
        }
        if (cap.ridingSurface()) {
            var exit=Component.translatable("hint.abovethememe.plane_key",
                    com.abovethememe.client.ClientSetup.PLANE_TOUCH.getTranslatedKeyMessage(),
                    Component.translatable("hint.abovethememe.plane_leave"));
            if (AnomalyHud.full() || AnomalyHud.Hint.FLAT.show(50+cap.carrierKind()))
                gg.drawCenteredString(mc.font,exit,w/2,h-56,0xc7eee3);
            return;
        }
        if (SurfaceCursor.label()!=null && SurfaceCursor.replacesReticle())
            gg.drawCenteredString(mc.font,SurfaceCursor.label(),w/2,h-73,0xffebbc);
        if (!AnomalyHud.full()) {
            if (!hasTool) return;
            boolean boat = Flat2dPaperAirplaneRenderer.isPaperBoatActive(mc.player);
            boolean flying = Flat2dPaperAirplaneRenderer.isPaperAirplaneActive(mc.player);
            boolean wet = cap.getWetTicks() > 0;
            int mode = (boat ? 20 : flying ? 21 : cap.isFreeRoam()?22:cap.getSurfaceMode().ordinal()) + (wet ? 30 : 0);
            if (AnomalyHud.Hint.FLAT.show(mode)) {
                String jump = mc.options.keyJump.getTranslatedKeyMessage().getString();
                String sneak = mc.options.keyShift.getTranslatedKeyMessage().getString();
                String text = boat ? "靠岸后  " + jump + "  滑翔" : wet ? "纸面湿透了  ·  靠火烘干"
                        : flying ? sneak + "  俯冲    热气流上升" : cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING ?
                          jump + "  贴面冲刺    " + sneak + "  穿缝" : "长按 " + jump + "  滑翔";
                String wrapKey=com.abovethememe.client.ClientSetup.WRAP_BLOCK.getTranslatedKeyMessage().getString();
                String extra=cap.getSurfaceMode()==SurfaceMode.SURFACE_CLING && !cap.inSection()
                        ? "    按住 " + wrapKey + "  绕当前方块" : "";
                AnomalyHud.hint(gg, text + "    " + Flat2dView.hint() + extra + "    " + Flat2dView.roamHint(cap), h - 56, boat || wet ? 0xb8eeff : 0xfbe5b4, AnomalyHud.Hint.FLAT.opacity());
            }
            return;
        }
        gg.fill(0, 0, w, 2, 0x88151518);
        gg.fill(0, h - 2, w, h, 0x88151518);
        gg.fill(0, 0, 2, h, 0x88151518);
        gg.fill(w - 2, 0, w, h, 0x88151518);
        if (!hasTool) {
            return;
        }

        String knifeHint = com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeInInventory(mc.player)
                ? " | [X] 解构自身"
                : "";
        if (cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING) {
            String faceName = switch (cap.getAttachedFace()) {
                case UP -> "地面";
                case DOWN -> "天花板";
                default -> cap.getAttachedFace().getName() + "墙面";
            };
            String matTag = "";
            if (mc.level != null) {
                var st = mc.level.getBlockState(cap.getAttachedBlockPos());
                var cat = Flat2dSurfaceMatrix.classify(mc.level, cap.getAttachedBlockPos(), st, cap.getAttachedFace());
                matTag = switch (cat) {
                    case ICE -> " · 冰面漂移";
                    case HONEY -> " · 蜂蜜黏滞";
                    case SOFT_SILENT -> " · 羊毛隔音(免幽匿)";
                    case SLIME -> " · 冲刺弹起";
                    case HOT_HAZARD -> " · 炙烤灼烧!";
                    case WATER_RAIN -> " · 潮湿打滑";
                    case ELECTROSTATIC -> " · 静电吸附";
                    default -> "";
                };
                boolean onPainting = !mc.level.getEntitiesOfClass(
                        net.minecraft.world.entity.decoration.Painting.class,
                        mc.player.getBoundingBox().inflate(1.2)).isEmpty();
                if (onPainting) {
                    matTag += " · [入画:静立隐身/右键穿梭]";
                } else if (Flat2dPhysicsHandler.isCamouflaged2d(mc.level, mc.player)) {
                    matTag += " · [隐匿脱战]";
                }
            }
            if (cap.getWetTicks() > 0) {
                matTag += " · [湿透滑落·靠火烘干]";
            }
            gg.drawCenteredString(mc.font,
                    Component.literal("✦ [二维贴面: " + faceName + matTag + "] WASD 自动折面 | " + Flat2dView.hint() + " | " + com.abovethememe.client.ClientSetup.WRAP_BLOCK.getTranslatedKeyMessage().getString() + " 绕块 | " + Flat2dView.roamHint(cap) + knifeHint),
                    w / 2, h - com.abovethememe.client.gui.HudSpace.surfaceMargin(mc), 0x99E6FF);
        } else if (cap.getSurfaceMode() == SurfaceMode.STANDING_PAPER) {
            if (Flat2dPaperAirplaneRenderer.isPaperBoatActive(mc.player)) {
                gg.drawCenteredString(mc.font,
                        Component.literal("✦ [折纸小船漂浮中] WASD 划行靠岸 · 离水后长按 Space 滑翔 | " + Flat2dView.roamHint(cap) + knifeHint),
                        w / 2, h - com.abovethememe.client.gui.HudSpace.surfaceMargin(mc), 0x77EEFF);
            } else {
                boolean gliding = Flat2dPaperAirplaneRenderer.isPaperAirplaneActive(mc.player);
                gg.drawCenteredString(mc.font,
                        Component.literal((gliding
                                ? "✦ [折纸飞机滑翔中] 飞过篝火/岩浆上方可借热气流升空！| 空中 Shift 纸镖俯冲"
                                : "✦ [二维离面] 长按 Space 纸飞机滑翔 | 空中 Shift 俯冲") + " | " + Flat2dView.roamHint(cap) + knifeHint),
                        w / 2, h - com.abovethememe.client.gui.HudSpace.surfaceMargin(mc), 0xFFE099);
            }
        }
    }

    @Nullable
    private static BlockPos findSqueezableGap(Minecraft mc) {
        Vec3 look = mc.player.getLookAngle();
        Direction ld = Direction.getNearest(look.x, 0.0, look.z);
        BlockPos feet = mc.player.blockPosition();
        for (BlockPos p : new BlockPos[]{feet.relative(ld), feet.above().relative(ld), feet}) {
            if (Flat2dPhysicsHandler.isSqueezableGapBlock(mc.level.getBlockState(p))) {
                return p;
            }
        }
        return null;
    }

    @Nullable
    private static SurfaceProbe findAdjacentSurface(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition();
        Vec3 look = mc.player.getLookAngle();
        // 1. 3D raycast along player's aim (up to 2.6 blocks) so looking at ceiling/wall/floor sticks on first Shift
        if (mc.level != null) {
            BlockHitResult hit = mc.level.clip(new ClipContext(
                    eye, eye.add(look.scale(2.6)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() == HitResult.Type.BLOCK
                    && Flat2dSurfaceMatrix.isAttachableSurface(mc.level, hit.getBlockPos())) {
                return new SurfaceProbe(hit.getBlockPos(), hit.getDirection());
            }
        }
        // 2. Direct overhead ceiling probe when looking upward
        if (look.y > 0.35 && mc.level != null) {
            for (double yOff : new double[]{1.5, 1.95, 2.35}) {
                BlockPos p = BlockPos.containing(mc.player.getX(), mc.player.getY() + yOff, mc.player.getZ());
                if (Flat2dSurfaceMatrix.isAttachableSurface(mc.level, p)) {
                    return new SurfaceProbe(p, Direction.DOWN);
                }
            }
        }
        Vec3 horizLook = new Vec3(look.x, 0.0, look.z);
        if (horizLook.lengthSqr() > 1e-4) {
            horizLook = horizLook.normalize();
            // 3. Horizontal walls directly ahead along look direction (0.55 .. 1.35 blocks)
            for (double dist : new double[]{0.55, 0.95, 1.35}) {
                for (double yOff : new double[]{0.3, 1.0}) {
                    BlockPos p = BlockPos.containing(
                            mc.player.getX() + horizLook.x * dist,
                            mc.player.getY() + yOff,
                            mc.player.getZ() + horizLook.z * dist);
                    if (Flat2dSurfaceMatrix.isAttachableSurface(mc.level, p)) {
                        Direction face = Direction.getNearest(
                                mc.player.getX() - (p.getX() + 0.5), 0.0, mc.player.getZ() - (p.getZ() + 0.5));
                        return new SurfaceProbe(p, face);
                    }
                }
            }
        }
        BlockPos feet = mc.player.blockPosition();
        BlockPos chest = feet.above();
        Direction lookDir = Direction.getNearest(look.x, 0.0, look.z);
        Direction[] wallOrder = {lookDir, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
        // 4. Adjacent horizontal walls at chest or feet level
        for (Direction d : wallOrder) {
            for (BlockPos p : new BlockPos[]{chest.relative(d), feet.relative(d)}) {
                if (Flat2dSurfaceMatrix.isAttachableSurface(mc.level, p)) {
                    return new SurfaceProbe(p, d.getOpposite());
                }
            }
        }
        // 5. Fallback to overhead ceiling or floor below
        for (BlockPos p : new BlockPos[]{feet.above(2), chest}) {
            if (Flat2dSurfaceMatrix.isAttachableSurface(mc.level, p)) {
                return new SurfaceProbe(p, Direction.DOWN);
            }
        }
        BlockPos below = feet.below();
        if (Flat2dSurfaceMatrix.isAttachableSurface(mc.level, below)) {
            return new SurfaceProbe(below, Direction.UP);
        }
        return null;
    }

    private record SurfaceProbe(BlockPos support, Direction face) {
    }
}
