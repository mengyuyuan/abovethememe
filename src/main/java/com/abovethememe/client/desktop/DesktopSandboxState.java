package com.abovethememe.client.desktop;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class DesktopSandboxState {
    public static final int BLOCK_SIZE = 24;
    public static final int MAX_BLOCKS = 96;
    public static final int MAX_MOBS = 4;

    public enum BlockKind {
        SOLID,
        SLIME,
        TNT,
        ICE,
        LADDER,
        WEB
    }

    public static final class DesktopBlock {
        public final int gx, gy;
        public final ItemStack renderStack;
        public final BlockKind kind;
        public final long spawnMs;
        public int fuseTicks = -1;

        public DesktopBlock(int gx, int gy, ItemStack renderStack, BlockKind kind) {
            this.gx = gx;
            this.gy = gy;
            this.renderStack = renderStack;
            this.kind = kind;
            this.spawnMs = System.currentTimeMillis();
        }
    }

    public static final class DesktopMob {
        public final int entityId;
        public float x, y, vx, vy;
        public boolean facingRight;
        public boolean onGround;
        public boolean kicked;
        public int panicTicks;

        public DesktopMob(int entityId, float x, float y, float vx, float vy) {
            this.entityId = entityId;
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.facingRight = vx >= 0.0f;
            this.onGround = false;
            this.kicked = false;
            this.panicTicks = 0;
        }
    }

    public static final class DesktopProjectile {
        public enum Kind {
            ENDER_PEARL,
            SNOWBALL,
            ARROW,
            TRIDENT
        }

        public final Kind kind;
        public float x, y, vx, vy;
        public final ItemStack icon;
        public int life;

        public DesktopProjectile(Kind kind, float x, float y, float vx, float vy, ItemStack icon) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.icon = icon;
            this.life = 140;
        }
    }

    public record DesktopExplosion(float x, float y, float maxRadius, long spawnMs) {
    }

    public record SlashTrail(float x0, float y0, float x1, float y1, long spawnMs, int color) {
    }

    public record CursorTrailPoint(float x, float y, long spawnMs) {
    }

    public record DesktopScar(float x0, float y0, float x1, float y1, long spawnMs) {
    }

    public static final class DustParticle {
        public float x, y, vx, vy, size;
        public int life, maxLife, color;
        public boolean diamond;

        public DustParticle(float x, float y, float vx, float vy, float size, int maxLife, int color, boolean diamond) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.size = size;
            this.life = maxLife;
            this.maxLife = maxLife;
            this.color = color;
            this.diamond = diamond;
        }
    }

    public record Afterimage(float x, float y, boolean facingRight, long spawnMs) {
    }

    public enum DesktopViewMode {
        PORTAL,
        WINDOW,
        COLLAPSED
    }

    // Mini Minecraft window geometry & state (GUI pixels)
    public static float miniX = 0.0f;
    public static float miniY = 0.0f;
    public static float miniW = 240.0f;
    public static float miniH = 135.0f;
    public static boolean draggingWindow = false;
    public static boolean resizingWindow = false;
    public static float dragOffsetX = 0.0f;
    public static float dragOffsetY = 0.0f;
    public static float prevMiniX = 0.0f;
    public static float prevMiniY = 0.0f;
    public static float shakeAccum = 0.0f;
    public static int shakeCooldownTicks = 0;
    public static float wobbleX = 0.0f;
    public static float wobbleY = 0.0f;
    public static long hitFlashMs = 0L;
    public static int crackCount = 0;
    public static long splitActiveUntilMs = 0L;
    public static DesktopViewMode viewMode = DesktopViewMode.PORTAL;
    public static boolean hudCompact = false;

    // Desktop-side bidirectional Spatial Rift geometry & state (GUI pixels)
    public static float portalX = 0.0f;
    public static float portalBottomY = 0.0f;
    public static float portalW = 140.0f;
    public static float portalH = 220.0f;
    public static boolean draggingPortal = false;
    public static float portalDragOffsetX = 0.0f;
    public static float portalDragOffsetY = 0.0f;
    public static float prevPortalX = 0.0f;
    public static float prevPortalBottomY = 0.0f;
    public static float portalShakeAccum = 0.0f;
    public static int portalShakeCooldownTicks = 0;
    public static float portalHitFlash = 0.0f;
    public static long portalHitFlashMs = 0L;
    public static float portalHoverGlow = 0.0f;
    public static int portalReenterGraceTicks = 40;

    // 3D Desktop Character Animation & Tactile Feedback State
    public static float smoothBodyYaw = 104.0f;
    public static float spinAngle = 0.0f;
    public static float slashSwingProgress = 0.0f;
    public static long hitStopUntilMs = 0L;
    public static float camParallaxYaw = 0.0f;
    public static float camParallaxPitch = 0.0f;
    public static float camShakeIntensity = 0.0f;
    public static long lastActiveHudMs = 0L;
    @Nullable
    public static DesktopMob grabbedMob = null;
    public static float prevMouseGuiX = 0.0f;
    public static float prevMouseGuiY = 0.0f;

    // Movement freedom state
    public static boolean flying = false;
    public static int dashTicks = 0;
    public static int dashCooldown = 0;
    public static int dropThroughTicks = 0;

    // Mouse slash gesture
    public static boolean slashing = false;
    public static float slashStartX = 0.0f;
    public static float slashStartY = 0.0f;
    public static float slashEndX = 0.0f;
    public static float slashEndY = 0.0f;

    // Recycle bin pulse
    public static long binPulseMs = 0L;

    public static final List<DesktopWindowScanner.WindowPlatform> APP_PLATFORMS = new CopyOnWriteArrayList<>();
    public static final List<DesktopBlock> BLOCKS = new CopyOnWriteArrayList<>();
    public static final List<DesktopMob> MOBS = new CopyOnWriteArrayList<>();
    public static final List<DesktopProjectile> PROJECTILES = new CopyOnWriteArrayList<>();
    public static final List<DesktopExplosion> EXPLOSIONS = new CopyOnWriteArrayList<>();
    public static final List<SlashTrail> SLASH_TRAILS = new CopyOnWriteArrayList<>();
    public static final List<CursorTrailPoint> CURSOR_TRAIL = new CopyOnWriteArrayList<>();
    public static final List<DesktopScar> DESKTOP_SCARS = new CopyOnWriteArrayList<>();
    public static final List<DustParticle> PARTICLES = new CopyOnWriteArrayList<>();
    public static final List<Afterimage> AFTERIMAGES = new CopyOnWriteArrayList<>();

    private DesktopSandboxState() {
    }

    public static void reset(int guiW, int guiH) {
        miniW = guiW * 0.38f;
        miniH = guiH * 0.38f;
        miniX = (guiW - miniW) * 0.5f;
        miniY = guiH * 0.12f;
        prevMiniX = miniX;
        prevMiniY = miniY;
        draggingWindow = false;
        resizingWindow = false;
        shakeAccum = 0.0f;
        shakeCooldownTicks = 0;
        wobbleX = 0.0f;
        wobbleY = 0.0f;
        hitFlashMs = 0L;
        crackCount = 0;
        splitActiveUntilMs = 0L;
        viewMode = DesktopViewMode.PORTAL;
        hudCompact = false;
        int tbH = Math.max(16, Math.round(guiH * WindowTransparencyHelper.getTaskbarHeightRatio()));
        portalW = Math.max(96.0f, guiW * 0.18f);
        portalH = Math.max(132.0f, guiH * 0.44f);
        portalX = guiW * 0.5f;
        portalBottomY = guiH - tbH;
        prevPortalX = portalX;
        prevPortalBottomY = portalBottomY;
        draggingPortal = false;
        portalShakeAccum = 0.0f;
        portalShakeCooldownTicks = 0;
        portalHitFlashMs = 0L;
        portalHoverGlow = 0.0f;
        portalReenterGraceTicks = 40;
        smoothBodyYaw = 104.0f;
        spinAngle = 0.0f;
        slashSwingProgress = 0.0f;
        hitStopUntilMs = 0L;
        camParallaxYaw = 0.0f;
        camParallaxPitch = 0.0f;
        camShakeIntensity = 0.0f;
        lastActiveHudMs = System.currentTimeMillis();
        grabbedMob = null;
        flyReset();
        APP_PLATFORMS.clear();
        BLOCKS.clear();
        MOBS.clear();
        PROJECTILES.clear();
        EXPLOSIONS.clear();
        SLASH_TRAILS.clear();
        CURSOR_TRAIL.clear();
        DESKTOP_SCARS.clear();
        PARTICLES.clear();
        AFTERIMAGES.clear();
    }

    private static void flyReset() {
        flying = false;
        dashTicks = 0;
        dashCooldown = 0;
        dropThroughTicks = 0;
        slashing = false;
        binPulseMs = 0L;
    }

    public static boolean isPortalMode() {
        return viewMode == DesktopViewMode.PORTAL;
    }

    public static boolean isWindowMode() {
        return viewMode == DesktopViewMode.WINDOW;
    }

    public static boolean isCollapsedMode() {
        return viewMode == DesktopViewMode.COLLAPSED;
    }

    public static void cycleViewMode() {
        viewMode = switch (viewMode) {
            case PORTAL -> DesktopViewMode.WINDOW;
            case WINDOW -> DesktopViewMode.COLLAPSED;
            case COLLAPSED -> DesktopViewMode.PORTAL;
        };
        draggingWindow = false;
        resizingWindow = false;
        draggingPortal = false;
    }

    public static boolean isMiniWindowSplit() {
        return System.currentTimeMillis() < splitActiveUntilMs;
    }

    public static void triggerMiniWindowSplit(long durationMs) {
        splitActiveUntilMs = System.currentTimeMillis() + durationMs;
        hitFlashMs = System.currentTimeMillis();
        crackCount = Math.min(5, crackCount + 1);
    }

    public static void placeBlockAt(float guiX, float guiY, ItemStack held) {
        int gx = Math.floorDiv((int) guiX, BLOCK_SIZE) * BLOCK_SIZE;
        int gy = Math.floorDiv((int) guiY, BLOCK_SIZE) * BLOCK_SIZE;
        for (DesktopBlock b : BLOCKS) {
            if (b.gx == gx && b.gy == gy) {
                return;
            }
        }
        if (BLOCKS.size() >= MAX_BLOCKS) {
            BLOCKS.remove(0);
        }

        ItemStack icon;
        BlockKind kind = BlockKind.SOLID;
        if (held != null && !held.isEmpty() && held.getItem() instanceof BlockItem blockItem) {
            icon = held.copyWithCount(1);
            Block blk = blockItem.getBlock();
            if (blk == Blocks.SLIME_BLOCK) {
                kind = BlockKind.SLIME;
            } else if (blk == Blocks.TNT) {
                kind = BlockKind.TNT;
            } else if (blk == Blocks.ICE || blk == Blocks.PACKED_ICE || blk == Blocks.BLUE_ICE) {
                kind = BlockKind.ICE;
            } else if (blk == Blocks.LADDER || blk == Blocks.VINE || blk == Blocks.WEEPING_VINES || blk == Blocks.TWISTING_VINES) {
                kind = BlockKind.LADDER;
            } else if (blk == Blocks.COBWEB) {
                kind = BlockKind.WEB;
            }
        } else {
            icon = new ItemStack(Items.LIGHT_BLUE_STAINED_GLASS);
        }
        BLOCKS.add(new DesktopBlock(gx, gy, icon, kind));
        int burstCol = switch (kind) {
            case SLIME -> 0xFF77FF77;
            case TNT -> 0xFFFF5544;
            case ICE -> 0xFFAAEEFF;
            case LADDER -> 0xFFFFCC77;
            case WEB -> 0xFFEEEEEE;
            default -> 0xFF77EEFF;
        };
        spawnBurst(gx + BLOCK_SIZE * 0.5f, gy + BLOCK_SIZE * 0.5f, 8, burstCol, true);
    }

    @Nullable
    public static DesktopBlock findBlockAt(float guiX, float guiY) {
        for (DesktopBlock b : BLOCKS) {
            if (guiX >= b.gx - 2 && guiX <= b.gx + BLOCK_SIZE + 2 && guiY >= b.gy - 2 && guiY <= b.gy + BLOCK_SIZE + 2) {
                return b;
            }
        }
        return null;
    }

    public static boolean removeBlockAt(float guiX, float guiY) {
        DesktopBlock found = findBlockAt(guiX, guiY);
        if (found != null) {
            BLOCKS.remove(found);
            spawnBurst(found.gx + BLOCK_SIZE * 0.5f, found.gy + BLOCK_SIZE * 0.5f, 10, 0xFFAAEEFF, true);
            return true;
        }
        return false;
    }

    public static void clearBlocks() {
        for (DesktopBlock b : BLOCKS) {
            spawnBurst(b.gx + BLOCK_SIZE * 0.5f, b.gy + BLOCK_SIZE * 0.5f, 4, 0xFF88EEFF, true);
        }
        BLOCKS.clear();
    }

    public static void detonateTnt(DesktopBlock tnt) {
        BLOCKS.remove(tnt);
        float cx = tnt.gx + BLOCK_SIZE * 0.5f;
        float cy = tnt.gy + BLOCK_SIZE * 0.5f;
        EXPLOSIONS.add(new DesktopExplosion(cx, cy, 58.0f, System.currentTimeMillis()));
        spawnBurst(cx, cy, 24, 0xFFFF7733, true);
        spawnBurst(cx, cy, 12, 0xFFFFFFAA, false);

        wobbleX = (float) ((Math.random() - 0.5) * 16.0);
        wobbleY = (float) ((Math.random() - 0.5) * 16.0);
        hitFlashMs = System.currentTimeMillis();

        List<DesktopBlock> toRemove = new ArrayList<>();
        for (DesktopBlock other : BLOCKS) {
            float ox = other.gx + BLOCK_SIZE * 0.5f;
            float oy = other.gy + BLOCK_SIZE * 0.5f;
            if (Math.hypot(ox - cx, oy - cy) <= 56.0f) {
                if (other.kind == BlockKind.TNT && other.fuseTicks < 0) {
                    other.fuseTicks = 8;
                } else if (other.kind != BlockKind.TNT) {
                    toRemove.add(other);
                    spawnBurst(ox, oy, 5, 0xFFFFBB55, true);
                }
            }
        }
        BLOCKS.removeAll(toRemove);

        for (DesktopMob mob : MOBS) {
            float dx = mob.x - cx;
            float dy = (mob.y - 14.0f) - cy;
            double dist = Math.hypot(dx, dy);
            if (dist <= 78.0) {
                float dir = dx >= 0.0f ? 1.0f : -1.0f;
                mob.vx = dir * 16.0f;
                mob.vy = -10.5f;
                mob.kicked = true;
            }
        }
    }

    public static void spawnBurst(float x, float y, int count, int color, boolean diamond) {
        List<DustParticle> added = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            double ang = (i / (double) Math.max(1, count)) * Math.PI * 2.0 + Math.random() * 0.5;
            float spd = (float) (1.4 + Math.random() * 4.4);
            added.add(new DustParticle(x, y,
                    (float) (Math.cos(ang) * spd),
                    (float) (Math.sin(ang) * spd - 1.1),
                    2.6f + (float) (Math.random() * 2.6),
                    13 + (int) (Math.random() * 10),
                    color, diamond));
        }
        PARTICLES.addAll(added);
    }

    public static void tickParticles() {
        Iterator<DustParticle> it = PARTICLES.iterator();
        List<DustParticle> toRemove = null;
        while (it.hasNext()) {
            DustParticle p = it.next();
            p.x += p.vx;
            p.y += p.vy;
            p.vy += 0.16f;
            if (--p.life <= 0) {
                if (toRemove == null) {
                    toRemove = new ArrayList<>();
                }
                toRemove.add(p);
            }
        }
        if (toRemove != null) {
            PARTICLES.removeAll(toRemove);
        }
    }
}
