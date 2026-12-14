package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;

/**
 * Extensible registry of Author's Brush mid-air calligraphy spells.
 * Owns NBT selection state, high-resolution Catmull-Rom calligraphy stroke polylines
 * (for first-person hand writing motion and unobstructed 3D ink rendering),
 * and deterministic headless-safe 3D falling mountain block layouts.
 */
public enum AuthorCalligraphySpell {
    BANISH(
            "banish",
            "放逐",
            "黑洞裂缝放逐",
            "瞄准生物右键：凌空写「放逐」，撕裂黑洞将其吸入虚无",
            0xFFE6C896,
            0xFFB84535,
            20,
            true,
            buildBanishStrokes()
    ),
    MOUNTAIN(
            "mountain",
            "山",
            "落岳镇压化实",
            "瞄准远方生物/地面/水面右键（最远220格，持笔显示落点环）：凌空写「山」，百丈山岳坠落化实",
            0xFFD9B06C,
            0xFF8E7248,
            16,
            false,
            buildMountainStrokes()
    ),
    WATER(
            "water",
            "水",
            "渊海溺界",
            "瞄准目标右键写「水」：裂开渊海将目标拖入水界如虚空般溺杀，施法者不坠入",
            0xFF38C6FF,
            0xFF105882,
            18,
            true,
            buildWaterStrokes()
    ),
    WIND(
            "wind",
            "风",
            "罡风剥皮",
            "右键写「风」：掀动大范围狂暴罡风走廊，将范围内生灵连带血肉皮肤一并吹散剥离",
            0xFFA8F7E6,
            0xFF3AA68E,
            18,
            false,
            buildWindStrokes()
    ),
    FIRE(
            "fire",
            "火",
            "业火焚灰",
            "瞄准生物或方块右键写「火」：火星引燃生物与周围方块，原地焚为焦炭与漫天飞灰",
            0xFFFF7A28,
            0xFFB8240E,
            16,
            false,
            buildFireStrokes()
    ),
    IMPRISON(
            "imprison",
            "囚禁",
            "虚空永囚",
            "瞄准生物右键写「囚禁」：透明虚空正方体永久困住目标，珍珠与/tp皆无法逃脱",
            0xFF7DF9FF,
            0xFF5C42D6,
            24,
            true,
            buildImprisonStrokes()
    ),
    LIGHTNING(
            "lightning",
            "电",
            "雷龙降世",
            "瞄准生物右键写「电」：云层雷龙俯冲撞杀目标，雷电化作电蛇游走地面",
            0xFF6AA8FF,
            0xFF9C5BFF,
            18,
            true,
            buildLightningStrokes()
    ),
    DEATH(
            "death",
            "死",
            "万物寿尽",
            "瞄准目标/方块/天穹写「死」：自动书写「〇〇 寿尽」，化为飞灰飞入笔尖",
            0xFFD8D0C5,
            0xFF524A46,
            28,
            false,
            buildDeathStrokes()
    ),
    LIFE(
            "life",
            "生",
            "枯荣复生",
            "瞄准位置右键写「生」：在准星所指36格范围掀起翠绿生机波纹，重构30分钟内所有死亡生物",
            0xFF56F28A,
            0xFF1C8F4B,
            18,
            false,
            buildLifeStrokes()
    );

    public static final String TAG_CALLIGRAPHY_SPELL = "abovethememe:calligraphy_spell";

    private final String id;
    private final String glyph;
    private final String title;
    private final String shortHint;
    private final int primaryGlowColor;
    private final int secondaryGlowColor;
    private final int writeDurationTicks;
    private final boolean requiresLivingTarget;
    private final List<float[][]> strokes;
    private final StrokeTimeline timeline;

    AuthorCalligraphySpell(String id,
                           String glyph,
                           String title,
                           String shortHint,
                           int primaryGlowColor,
                           int secondaryGlowColor,
                           int writeDurationTicks,
                           boolean requiresLivingTarget,
                           List<float[][]> strokes) {
        this.id = id;
        this.glyph = glyph;
        this.title = title;
        this.shortHint = shortHint;
        this.primaryGlowColor = primaryGlowColor;
        this.secondaryGlowColor = secondaryGlowColor;
        this.writeDurationTicks = writeDurationTicks;
        this.requiresLivingTarget = requiresLivingTarget;
        this.strokes = strokes;
        this.timeline = StrokeTimeline.compile(strokes);
    }

    public String id() {
        return id;
    }

    public String glyph() {
        return glyph;
    }

    public String title() {
        return title;
    }

    public String shortHint() {
        return shortHint;
    }

    public int primaryGlowColor() {
        return primaryGlowColor;
    }

    public int secondaryGlowColor() {
        return secondaryGlowColor;
    }

    public int writeDurationTicks() {
        return writeDurationTicks;
    }

    public boolean requiresLivingTarget() {
        return requiresLivingTarget;
    }

    public boolean isClassicSpell() {
        return this == BANISH || this == MOUNTAIN;
    }

    public List<float[][]> strokes() {
        return strokes;
    }

    public AuthorCalligraphySpell next() {
        AuthorCalligraphySpell[] vals = values();
        return vals[(ordinal() + 1) % vals.length];
    }

    public static AuthorCalligraphySpell byOrdinal(int ord) {
        AuthorCalligraphySpell[] vals = values();
        if (ord < 0 || ord >= vals.length) {
            return BANISH;
        }
        return vals[ord];
    }

    public static AuthorCalligraphySpell byId(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return BANISH;
        }
        String trimmed = raw.trim();
        String norm = trimmed.toLowerCase(Locale.ROOT);
        for (AuthorCalligraphySpell s : values()) {
            if (s.id.equals(norm) || s.glyph.equals(trimmed)) {
                return s;
            }
        }
        return switch (norm) {
            case "囚" -> IMPRISON;
            case "雷" -> LIGHTNING;
            case "寿尽" -> DEATH;
            default -> BANISH;
        };
    }

    public static AuthorCalligraphySpell fromTag(@Nullable CompoundTag tag) {
        if (tag == null || !tag.contains(TAG_CALLIGRAPHY_SPELL)) {
            return BANISH;
        }
        return byId(tag.getString(TAG_CALLIGRAPHY_SPELL));
    }

    public static void writeToTag(@Nullable CompoundTag tag, AuthorCalligraphySpell spell) {
        if (tag != null && spell != null) {
            tag.putString(TAG_CALLIGRAPHY_SPELL, spell.id);
        }
    }

    public static AuthorCalligraphySpell getSelected(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return BANISH;
        }
        return fromTag(StackData.getTag(stack));
    }

    public static void setSelected(@Nullable ItemStack stack, AuthorCalligraphySpell spell) {
        if (stack == null || stack.isEmpty() || spell == null) {
            return;
        }
        writeToTag(StackData.getOrCreateTag(stack), spell);
    }

    public StrokeSample sampleAt(float progress01) {
        return timeline.sampleAt(progress01);
    }

    public float strokeStartProgress(int strokeIdx) {
        return timeline.strokeStart(strokeIdx);
    }

    public float strokeEndProgress(int strokeIdx) {
        return timeline.strokeEnd(strokeIdx);
    }

    /**
     * Smooths a control polyline using headless-safe Catmull-Rom spline subdivision.
     * Ensures continuous curved brushwork with zero sharp polygonal cracks.
     */
    public static float[][] smoothStroke(float[][] controlPts, int subdivisionsPerSeg) {
        if (controlPts == null || controlPts.length < 2 || subdivisionsPerSeg <= 1) {
            return controlPts == null ? new float[0][0] : controlPts;
        }
        if (controlPts.length == 2) {
            int steps = Math.max(2, subdivisionsPerSeg);
            float[][] out = new float[steps + 1][2];
            for (int i = 0; i <= steps; i++) {
                float t = i / (float) steps;
                out[i][0] = controlPts[0][0] + (controlPts[1][0] - controlPts[0][0]) * t;
                out[i][1] = controlPts[0][1] + (controlPts[1][1] - controlPts[0][1]) * t;
            }
            return out;
        }

        int n = controlPts.length;
        int totalOut = (n - 1) * subdivisionsPerSeg + 1;
        float[][] out = new float[totalOut][2];
        int cursor = 0;

        for (int seg = 0; seg < n - 1; seg++) {
            float[] p0 = controlPts[Math.max(0, seg - 1)];
            float[] p1 = controlPts[seg];
            float[] p2 = controlPts[seg + 1];
            float[] p3 = controlPts[Math.min(n - 1, seg + 2)];

            int steps = (seg == n - 2) ? subdivisionsPerSeg + 1 : subdivisionsPerSeg;
            for (int s = 0; s < steps; s++) {
                float t = s / (float) subdivisionsPerSeg;
                float t2 = t * t;
                float t3 = t2 * t;

                float x = 0.5f * ((2.0f * p1[0])
                        + (-p0[0] + p2[0]) * t
                        + (2.0f * p0[0] - 5.0f * p1[0] + 4.0f * p2[0] - p3[0]) * t2
                        + (-p0[0] + 3.0f * p1[0] - 3.0f * p2[0] + p3[0]) * t3);
                float y = 0.5f * ((2.0f * p1[1])
                        + (-p0[1] + p2[1]) * t
                        + (2.0f * p0[1] - 5.0f * p1[1] + 4.0f * p2[1] - p3[1]) * t2
                        + (-p0[1] + 3.0f * p1[1] - 3.0f * p2[1] + p3[1]) * t3);
                out[cursor][0] = x;
                out[cursor][1] = y;
                cursor++;
            }
        }
        return out;
    }

    public record StrokeSample(
            float x,
            float y,
            float dx,
            float dy,
            boolean penDown,
            int activeStrokeIndex,
            float activeStrokeProgress
    ) {}

    private record StrokeSpan(float startT, float endT, float[] cumLen, float totalLen) {}

    private static final class StrokeTimeline {
        private final List<float[][]> strokes;
        private final List<StrokeSpan> spans;

        private StrokeTimeline(List<float[][]> strokes, List<StrokeSpan> spans) {
            this.strokes = strokes;
            this.spans = spans;
        }

        static StrokeTimeline compile(List<float[][]> strokes) {
            int n = strokes.size();
            float[] weights = new float[n];
            float[][] cumLens = new float[n][];
            float totalWeight = 0.0f;
            float gapWeight = 0.11f;

            for (int i = 0; i < n; i++) {
                float[][] pts = strokes.get(i);
                float[] cl = new float[pts.length];
                float len = 0.0f;
                for (int j = 1; j < pts.length; j++) {
                    float ddx = pts[j][0] - pts[j - 1][0];
                    float ddy = pts[j][1] - pts[j - 1][1];
                    len += (float) Math.sqrt(ddx * ddx + ddy * ddy);
                    cl[j] = len;
                }
                cumLens[i] = cl;
                weights[i] = Math.max(0.20f, len + 0.14f);
                totalWeight += weights[i];
                if (i + 1 < n) {
                    totalWeight += gapWeight;
                }
            }

            List<StrokeSpan> spans = new ArrayList<>(n);
            float cursor = 0.0f;
            for (int i = 0; i < n; i++) {
                float start = cursor / totalWeight;
                cursor += weights[i];
                float end = cursor / totalWeight;
                spans.add(new StrokeSpan(start, end, cumLens[i], cumLens[i][cumLens[i].length - 1]));
                if (i + 1 < n) {
                    cursor += gapWeight;
                }
            }
            return new StrokeTimeline(strokes, spans);
        }

        float strokeStart(int idx) {
            if (idx < 0 || idx >= spans.size()) return 1.0f;
            return spans.get(idx).startT();
        }

        float strokeEnd(int idx) {
            if (idx < 0 || idx >= spans.size()) return 1.0f;
            return spans.get(idx).endT();
        }

        StrokeSample sampleAt(float rawT) {
            float t = Math.max(0.0f, Math.min(1.0f, rawT));
            int n = strokes.size();
            if (n == 0) {
                return new StrokeSample(0.0f, 0.0f, 0.0f, 0.0f, false, 0, 1.0f);
            }
            for (int i = 0; i < n; i++) {
                StrokeSpan sp = spans.get(i);
                if (t <= sp.endT() || i == n - 1) {
                    float local = sp.endT() > sp.startT()
                            ? Math.max(0.0f, Math.min(1.0f, (t - sp.startT()) / (sp.endT() - sp.startT())))
                            : 1.0f;
                    return evalStroke(i, local);
                }
                StrokeSpan next = spans.get(i + 1);
                if (t < next.startT()) {
                    float denom = Math.max(1e-5f, next.startT() - sp.endT());
                    float gapFrac = Math.max(0.0f, Math.min(1.0f, (t - sp.endT()) / denom));
                    float[][] curPts = strokes.get(i);
                    float[][] nxtPts = strokes.get(i + 1);
                    float[] from = curPts[curPts.length - 1];
                    float[] to = nxtPts[0];
                    float smooth = gapFrac * gapFrac * (3.0f - 2.0f * gapFrac);
                    float x = from[0] + (to[0] - from[0]) * smooth;
                    float y = from[1] + (to[1] - from[1]) * smooth;
                    return new StrokeSample(x, y, to[0] - from[0], to[1] - from[1], false, i, 1.0f);
                }
            }
            return evalStroke(n - 1, 1.0f);
        }

        private StrokeSample evalStroke(int idx, float local) {
            float[][] pts = strokes.get(idx);
            StrokeSpan sp = spans.get(idx);
            if (pts.length == 1 || sp.totalLen() <= 1e-5f) {
                return new StrokeSample(pts[0][0], pts[0][1], 0.0f, -1.0f, true, idx, local);
            }
            float targetDist = local * sp.totalLen();
            float[] cum = sp.cumLen();
            for (int j = 1; j < pts.length; j++) {
                if (targetDist <= cum[j] || j == pts.length - 1) {
                    float segLen = Math.max(1e-5f, cum[j] - cum[j - 1]);
                    float f = Math.max(0.0f, Math.min(1.0f, (targetDist - cum[j - 1]) / segLen));
                    float x = pts[j - 1][0] + (pts[j][0] - pts[j - 1][0]) * f;
                    float y = pts[j - 1][1] + (pts[j][1] - pts[j - 1][1]) * f;
                    float dx = (pts[j][0] - pts[j - 1][0]) / segLen;
                    float dy = (pts[j][1] - pts[j - 1][1]) / segLen;
                    return new StrokeSample(x, y, dx, dy, true, idx, local);
                }
            }
            float[] last = pts[pts.length - 1];
            return new StrokeSample(last[0], last[1], 0.0f, 0.0f, true, idx, 1.0f);
        }
    }

    // ---------- Natural Terrain Mountain Heightfield & Randomized Multi-Block Geology (Headless-Safe) ----------

    public static final int BIOME_ALPINE = 0;
    public static final int BIOME_DESERT = 1;
    public static final int BIOME_NETHER = 2;

    public static final int THEME_ALPINE_CRAG = 0;
    public static final int THEME_VOLCANIC_OBSIDIAN = 1;
    public static final int THEME_AMETHYST_GEODE = 2;
    public static final int THEME_CANYON_MESA = 3;
    public static final int THEME_GLACIAL_FJORD = 4;
    public static final int THEME_WILD_RANDOM_CRAG = 5;
    public static final int MOUNTAIN_THEME_COUNT = 6;

    public static int pickRandomMountainTheme(long seed) {
        return Math.floorMod((int) (seed ^ (seed >>> 32)), MOUNTAIN_THEME_COUNT);
    }

    public enum MountainMaterial {
        DEEPSLATE,
        COBBLED_DEEPSLATE,
        STONE,
        ANDESITE,
        COBBLESTONE,
        MOSSY_COBBLESTONE,
        GRASS_TOP,
        SNOW_CAP,
        DIRT,
        SAND,
        SANDSTONE,
        SMOOTH_SANDSTONE,
        TERRACOTTA,
        BLACKSTONE,
        BASALT,
        NETHERRACK,
        TUFF,
        DIORITE,
        GRANITE,
        DRIPSTONE_BLOCK,
        CALCITE,
        AMETHYST_BLOCK,
        OBSIDIAN,
        CRYING_OBSIDIAN,
        MAGMA_BLOCK,
        MOSS_BLOCK,
        COARSE_DIRT,
        GRAVEL,
        ORANGE_TERRACOTTA,
        RED_TERRACOTTA,
        YELLOW_TERRACOTTA,
        PACKED_ICE,
        COAL_ORE,
        IRON_ORE,
        COPPER_ORE,
        GOLD_ORE,
        EMERALD_ORE,
        DIAMOND_ORE;

        /**
         * Lazily resolves Minecraft BlockState (never invoked in headless JUnit tests).
         */
        public BlockState toBlockState() {
            return switch (this) {
                case DEEPSLATE -> Blocks.DEEPSLATE.defaultBlockState();
                case COBBLED_DEEPSLATE -> Blocks.COBBLED_DEEPSLATE.defaultBlockState();
                case STONE -> Blocks.STONE.defaultBlockState();
                case ANDESITE -> Blocks.ANDESITE.defaultBlockState();
                case COBBLESTONE -> Blocks.COBBLESTONE.defaultBlockState();
                case MOSSY_COBBLESTONE -> Blocks.MOSSY_COBBLESTONE.defaultBlockState();
                case GRASS_TOP -> Blocks.GRASS_BLOCK.defaultBlockState();
                case SNOW_CAP -> Blocks.SNOW_BLOCK.defaultBlockState();
                case DIRT -> Blocks.DIRT.defaultBlockState();
                case SAND -> Blocks.SAND.defaultBlockState();
                case SANDSTONE -> Blocks.SANDSTONE.defaultBlockState();
                case SMOOTH_SANDSTONE -> Blocks.SMOOTH_SANDSTONE.defaultBlockState();
                case TERRACOTTA -> Blocks.TERRACOTTA.defaultBlockState();
                case BLACKSTONE -> Blocks.BLACKSTONE.defaultBlockState();
                case BASALT -> Blocks.BASALT.defaultBlockState();
                case NETHERRACK -> Blocks.NETHERRACK.defaultBlockState();
                case TUFF -> Blocks.TUFF.defaultBlockState();
                case DIORITE -> Blocks.DIORITE.defaultBlockState();
                case GRANITE -> Blocks.GRANITE.defaultBlockState();
                case DRIPSTONE_BLOCK -> Blocks.DRIPSTONE_BLOCK.defaultBlockState();
                case CALCITE -> Blocks.CALCITE.defaultBlockState();
                case AMETHYST_BLOCK -> Blocks.AMETHYST_BLOCK.defaultBlockState();
                case OBSIDIAN -> Blocks.OBSIDIAN.defaultBlockState();
                case CRYING_OBSIDIAN -> Blocks.CRYING_OBSIDIAN.defaultBlockState();
                case MAGMA_BLOCK -> Blocks.MAGMA_BLOCK.defaultBlockState();
                case MOSS_BLOCK -> Blocks.MOSS_BLOCK.defaultBlockState();
                case COARSE_DIRT -> Blocks.COARSE_DIRT.defaultBlockState();
                case GRAVEL -> Blocks.GRAVEL.defaultBlockState();
                case ORANGE_TERRACOTTA -> Blocks.ORANGE_TERRACOTTA.defaultBlockState();
                case RED_TERRACOTTA -> Blocks.RED_TERRACOTTA.defaultBlockState();
                case YELLOW_TERRACOTTA -> Blocks.YELLOW_TERRACOTTA.defaultBlockState();
                case PACKED_ICE -> Blocks.PACKED_ICE.defaultBlockState();
                case COAL_ORE -> Blocks.COAL_ORE.defaultBlockState();
                case IRON_ORE -> Blocks.IRON_ORE.defaultBlockState();
                case COPPER_ORE -> Blocks.COPPER_ORE.defaultBlockState();
                case GOLD_ORE -> Blocks.GOLD_ORE.defaultBlockState();
                case EMERALD_ORE -> Blocks.EMERALD_ORE.defaultBlockState();
                case DIAMOND_ORE -> Blocks.DIAMOND_ORE.defaultBlockState();
            };
        }
    }

    public static MountainMaterial foundationMaterialForTheme(int theme) {
        return switch (Math.floorMod(theme, MOUNTAIN_THEME_COUNT)) {
            case THEME_VOLCANIC_OBSIDIAN -> MountainMaterial.OBSIDIAN;
            case THEME_CANYON_MESA -> MountainMaterial.GRANITE;
            case THEME_GLACIAL_FJORD -> MountainMaterial.TUFF;
            default -> MountainMaterial.DEEPSLATE;
        };
    }

    public record MountainBlockSpec(int dx, int dy, int dz, MountainMaterial material, boolean exterior) {}

    public static List<MountainBlockSpec> buildMountainLayout(long seed) {
        return buildMountainLayout(seed, pickRandomMountainTheme(seed));
    }

    /**
     * Builds an asymmetric natural Minecraft mountain massif (~46x42x46 blocks, 12,000-17,000 blocks)
     * with steep craggy cliffs, sweeping stepped foothill slopes, attached secondary ridge, and
     * randomized multi-material geological strata (never monochrome sand).
     */
    public static List<MountainBlockSpec> buildMountainLayout(long seed, int theme) {
        int normTheme = Math.floorMod(theme, MOUNTAIN_THEME_COUNT);
        WildThemePalette wildPalette = normTheme == THEME_WILD_RANDOM_CRAG ? buildWildThemePalette(seed) : null;
        MountainRelief relief = mountainRelief(seed);
        int[][] colH = relief.columns();
        double strataPhase = relief.strataPhase();
        final int radius = 23; // 47x47 grid: dx, dz in [-23, 23]
        final int gridSize = radius * 2 + 1; // 47
        final int maxHeight = 42; // 43 blocks max height: dy in [0, 42]
        // Fast O(1) padded boolean occupancy grid [x+24][y][z+24]
        final int pad = 1;
        final int occSpan = gridSize + 2; // 49
        final int occY = maxHeight + 3;   // 45
        boolean[][][] occ = new boolean[occSpan][occY][occSpan];
        for (int gx = 0; gx < gridSize; gx++) {
            for (int gz = 0; gz < gridSize; gz++) {
                int h = colH[gx][gz];
                for (int dy = 0; dy < h; dy++) {
                    occ[gx + pad][dy][gz + pad] = true;
                }
            }
        }

        List<MountainBlockSpec> out = new ArrayList<>(16000);
        for (int gx = 0; gx < gridSize; gx++) {
            int dx = gx - radius;
            for (int gz = 0; gz < gridSize; gz++) {
                int h = colH[gx][gz];
                if (h <= 0) {
                    continue;
                }
                int dz = gz - radius;

                // Neighbor column heights determine whether this is a steep bare cliff vs gentle terraced ledge
                int hN = gz > 0 ? colH[gx][gz - 1] : 0;
                int hS = gz + 1 < gridSize ? colH[gx][gz + 1] : 0;
                int hW = gx > 0 ? colH[gx - 1][gz] : 0;
                int hE = gx + 1 < gridSize ? colH[gx + 1][gz] : 0;
                int maxDrop = Math.max(Math.max(h - hN, h - hS), Math.max(h - hW, h - hE));
                boolean steepCliff = maxDrop >= 2;
                double strataNoise = fbm2d(dx * 0.14 + strataPhase, dz * 0.14 - strataPhase, 2);

                for (int dy = 0; dy < h; dy++) {
                    boolean isSurface = (dy == h - 1);
                    int ox = gx + pad;
                    int oz = gz + pad;
                    boolean exterior = isSurface
                            || dy == 0
                            || !occ[ox + 1][dy][oz]
                            || !occ[ox - 1][dy][oz]
                            || !occ[ox][dy][oz + 1]
                            || !occ[ox][dy][oz - 1];

                    double patch = patchNoise(dx, dy, dz, strataPhase);
                    MountainMaterial mat = pickGeologicalMaterial(
                            normTheme, dx, dy, dz, h, steepCliff, isSurface,
                            strataNoise, patch, seed, wildPalette);
                    out.add(new MountainBlockSpec(dx, dy, dz, mat, exterior));
                }
            }
        }
        return Collections.unmodifiableList(out);
    }

    public record MountainRelief(int[][] columns, double strataPhase) {}

    /** The reticle only needs the height field, without allocating the material list. */
    public static MountainRelief mountainRelief(long seed) {
        SplittableRandom rng = new SplittableRandom((int) seed);
        double azimuth = rng.nextDouble() * Math.PI * 2.0;
        double cosA = Math.cos(azimuth);
        double sinA = Math.sin(azimuth);
        double warpOffX = rng.nextDouble() * 40.0;
        double warpOffZ = rng.nextDouble() * 40.0;
        double ridgeOff = rng.nextDouble() * 50.0;
        double strataPhase = rng.nextDouble() * 6.0;

        final int radius = 23; // 47x47 grid: dx, dz in [-23, 23]
        final int gridSize = radius * 2 + 1; // 47
        final int maxHeight = 42; // 43 blocks max height: dy in [0, 42]
        final int[][] colH = new int[gridSize][gridSize];

        for (int gx = 0; gx < gridSize; gx++) {
            int dx = gx - radius;
            for (int gz = 0; gz < gridSize; gz++) {
                int dz = gz - radius;

                // Rotate into ridge coordinates + organic domain warp
                double u = cosA * dx + sinA * dz;
                double v = -sinA * dx + cosA * dz;
                double wU = u + (fbm2d(dx * 0.095 + warpOffX, dz * 0.095 - warpOffZ, 3) - 0.5) * 5.2;
                double wV = v + (fbm2d(dx * 0.095 - warpOffZ, dz * 0.095 + warpOffX, 3) - 0.5) * 5.2;

                // 1. Main towering asymmetric peak: sheer cliff on -u side, sweeping terraced foothill on +u side
                double du = wU + 3.8;
                double dv = wV + 1.2;
                double su = du < 0.0 ? 10.6 : 19.8;
                double dMain = Math.sqrt((du / su) * (du / su) + (dv / 14.8) * (dv / 14.8));
                double hMain = 40.5 * Math.max(0.0, 1.0 - Math.pow(dMain, 1.12));

                // 2. Attached secondary shoulder ridge along sweeping foothill flank
                double dSh = Math.sqrt(((wU - 8.2) / 13.8) * ((wU - 8.2) / 13.8)
                        + ((wV - 3.6) / 12.2) * ((wV - 3.6) / 12.2));
                double hShoulder = 20.5 * Math.max(0.0, 1.0 - Math.pow(dSh, 1.32));

                // 3. Low foothill spur
                double dSpur = Math.sqrt(((wU + 8.5) / 9.8) * ((wU + 8.5) / 9.8)
                        + ((wV - 8.2) / 9.8) * ((wV - 8.2) / 9.8));
                double hSpur = 12.5 * Math.max(0.0, 1.0 - Math.pow(dSpur, 1.25));

                double baseH = smoothMax(hMain, smoothMax(hShoulder, hSpur, 3.2), 4.0);
                double rGrid = Math.hypot(dx, dz);
                if (rGrid > 18.0) {
                    double t = Math.max(0.0, Math.min(1.0, (23.0 - rGrid) / 5.0));
                    baseH *= t * t * (3.0 - 2.0 * t);
                }
                if (baseH <= 0.6) {
                    colH[gx][gz] = 0;
                    continue;
                }

                // Multi-fractal ridged erosion crags & foothill undulations
                double ridged = 1.0 - Math.abs(2.0 * fbm2d(dx * 0.135 + ridgeOff, dz * 0.135 - ridgeOff, 3) - 1.0);
                double undul = (fbm2d(dx * 0.20 - 4.7, dz * 0.20 + 8.3, 2) - 0.5) * 3.2;
                double totalH = baseH + (ridged - 0.32) * 6.2 * Math.min(1.0, baseH / 22.0) + undul - 1.3;

                int h = (int) Math.round(totalH);
                if (h <= 0) {
                    colH[gx][gz] = 0;
                } else {
                    colH[gx][gz] = Math.min(maxHeight, h);
                }
            }
        }

        return new MountainRelief(colH, strataPhase);
    }

    private record WildThemePalette(
            MountainMaterial baseRock,
            MountainMaterial[] bodyRocks,
            MountainMaterial accentVein,
            MountainMaterial ledgeSurface,
            MountainMaterial subSurface,
            MountainMaterial summitCap,
            MountainMaterial ore
    ) {}

    private static WildThemePalette buildWildThemePalette(long seed) {
        SplittableRandom prng = new SplittableRandom(seed ^ 0x51A7E22L);
        MountainMaterial[] basePool = {
                MountainMaterial.DEEPSLATE, MountainMaterial.TUFF,
                MountainMaterial.BLACKSTONE, MountainMaterial.OBSIDIAN,
                MountainMaterial.COBBLED_DEEPSLATE
        };
        MountainMaterial[] bodyPool = {
                MountainMaterial.STONE, MountainMaterial.ANDESITE, MountainMaterial.DIORITE,
                MountainMaterial.GRANITE, MountainMaterial.TUFF, MountainMaterial.COBBLESTONE,
                MountainMaterial.MOSSY_COBBLESTONE, MountainMaterial.DRIPSTONE_BLOCK,
                MountainMaterial.CALCITE, MountainMaterial.BASALT, MountainMaterial.BLACKSTONE,
                MountainMaterial.TERRACOTTA, MountainMaterial.ORANGE_TERRACOTTA
        };
        MountainMaterial[] veinPool = {
                MountainMaterial.AMETHYST_BLOCK, MountainMaterial.CRYING_OBSIDIAN,
                MountainMaterial.MAGMA_BLOCK, MountainMaterial.PACKED_ICE,
                MountainMaterial.CALCITE, MountainMaterial.DRIPSTONE_BLOCK,
                MountainMaterial.MOSS_BLOCK
        };
        MountainMaterial[] ledgePool = {
                MountainMaterial.GRASS_TOP, MountainMaterial.MOSS_BLOCK,
                MountainMaterial.GRAVEL, MountainMaterial.TERRACOTTA,
                MountainMaterial.COARSE_DIRT
        };
        MountainMaterial[] subPool = {
                MountainMaterial.DIRT, MountainMaterial.COARSE_DIRT,
                MountainMaterial.GRAVEL, MountainMaterial.TUFF
        };
        MountainMaterial[] summitPool = {
                MountainMaterial.SNOW_CAP, MountainMaterial.CALCITE,
                MountainMaterial.PACKED_ICE, MountainMaterial.AMETHYST_BLOCK,
                MountainMaterial.OBSIDIAN
        };
        MountainMaterial[] orePool = {
                MountainMaterial.COAL_ORE, MountainMaterial.IRON_ORE,
                MountainMaterial.COPPER_ORE, MountainMaterial.GOLD_ORE,
                MountainMaterial.EMERALD_ORE, MountainMaterial.DIAMOND_ORE
        };

        MountainMaterial[] bodyRocks = new MountainMaterial[4];
        for (int i = 0; i < 4; i++) {
            MountainMaterial pick = bodyPool[prng.nextInt(bodyPool.length)];
            // Avoid duplicates when possible
            for (int tries = 0; tries < 6; tries++) {
                boolean dup = false;
                for (int prev = 0; prev < i; prev++) {
                    if (bodyRocks[prev] == pick) {
                        dup = true;
                        break;
                    }
                }
                if (!dup) break;
                pick = bodyPool[prng.nextInt(bodyPool.length)];
            }
            bodyRocks[i] = pick;
        }

        return new WildThemePalette(
                basePool[prng.nextInt(basePool.length)],
                bodyRocks,
                veinPool[prng.nextInt(veinPool.length)],
                ledgePool[prng.nextInt(ledgePool.length)],
                subPool[prng.nextInt(subPool.length)],
                summitPool[prng.nextInt(summitPool.length)],
                orePool[prng.nextInt(orePool.length)]
        );
    }

    private static MountainMaterial pickGeologicalMaterial(int normTheme,
                                                           int dx, int dy, int dz, int colHeight,
                                                           boolean steepCliff, boolean isSurface,
                                                           double strataNoise, double patch, long seed,
                                                           @Nullable WildThemePalette wildPalette) {
        double hRand = hash3d(dx, dy, dz, seed);
        double strataVal = dy + strataNoise * 4.2 + (patch - 0.5) * 2.4;
        int band = Math.floorMod((int) Math.floor(strataVal * 0.48), 7);

        return switch (normTheme) {
            case THEME_VOLCANIC_OBSIDIAN -> {
                if (dy <= 4) {
                    yield hRand < 0.45 ? MountainMaterial.OBSIDIAN : MountainMaterial.BLACKSTONE;
                }
                if (isSurface) {
                    if (dy >= 30) {
                        yield hRand < 0.42 ? MountainMaterial.OBSIDIAN : MountainMaterial.BASALT;
                    }
                    if (!steepCliff) {
                        yield patch > 0.60 ? MountainMaterial.GRAVEL
                                : (hRand < 0.25 ? MountainMaterial.NETHERRACK : MountainMaterial.BLACKSTONE);
                    }
                }
                if (patch > 0.72 && dy < 28) {
                    yield hRand < 0.55 ? MountainMaterial.MAGMA_BLOCK : MountainMaterial.CRYING_OBSIDIAN;
                }
                if (hRand < 0.045) {
                    yield hRand < 0.022 ? MountainMaterial.GOLD_ORE : MountainMaterial.IRON_ORE;
                }
                yield switch (band) {
                    case 0, 3 -> MountainMaterial.BASALT;
                    case 2 -> MountainMaterial.TUFF;
                    case 5 -> MountainMaterial.COBBLED_DEEPSLATE;
                    case 6 -> MountainMaterial.OBSIDIAN;
                    default -> MountainMaterial.BLACKSTONE;
                };
            }
            case THEME_AMETHYST_GEODE -> {
                if (dy <= 4) {
                    yield hRand < 0.40 ? MountainMaterial.TUFF : MountainMaterial.DEEPSLATE;
                }
                if (isSurface) {
                    if (dy >= 27) {
                        yield patch > 0.52 ? MountainMaterial.CALCITE
                                : (hRand < 0.35 ? MountainMaterial.AMETHYST_BLOCK : MountainMaterial.SNOW_CAP);
                    }
                    if (!steepCliff) {
                        yield patch > 0.58 ? MountainMaterial.MOSS_BLOCK : MountainMaterial.CALCITE;
                    }
                }
                if (patch > 0.64) {
                    yield hRand < 0.62 ? MountainMaterial.AMETHYST_BLOCK : MountainMaterial.CALCITE;
                }
                if (hRand < 0.036) {
                    yield hRand < 0.003 ? MountainMaterial.DIAMOND_ORE : MountainMaterial.IRON_ORE;
                }
                yield switch (band) {
                    case 0, 4 -> MountainMaterial.CALCITE;
                    case 1 -> MountainMaterial.DIORITE;
                    case 2 -> MountainMaterial.ANDESITE;
                    case 5 -> MountainMaterial.TUFF;
                    default -> MountainMaterial.STONE;
                };
            }
            case THEME_CANYON_MESA -> {
                if (dy <= 4) {
                    yield hRand < 0.45 ? MountainMaterial.GRANITE : MountainMaterial.DRIPSTONE_BLOCK;
                }
                if (isSurface && !steepCliff && dy < 26) {
                    yield patch > 0.62 ? MountainMaterial.COARSE_DIRT
                            : (band % 2 == 0 ? MountainMaterial.ORANGE_TERRACOTTA : MountainMaterial.TERRACOTTA);
                }
                if (hRand < 0.05) {
                    yield hRand < 0.03 ? MountainMaterial.COPPER_ORE : MountainMaterial.GOLD_ORE;
                }
                yield switch (band) {
                    case 0 -> MountainMaterial.TERRACOTTA;
                    case 1 -> MountainMaterial.ORANGE_TERRACOTTA;
                    case 2 -> MountainMaterial.RED_TERRACOTTA;
                    case 3 -> MountainMaterial.YELLOW_TERRACOTTA;
                    case 4 -> MountainMaterial.GRANITE;
                    case 5 -> MountainMaterial.DRIPSTONE_BLOCK;
                    default -> MountainMaterial.STONE;
                };
            }
            case THEME_GLACIAL_FJORD -> {
                if (dy <= 4) {
                    yield hRand < 0.50 ? MountainMaterial.DEEPSLATE : MountainMaterial.TUFF;
                }
                if (isSurface) {
                    if (dy >= 24) {
                        yield patch > 0.56 ? MountainMaterial.PACKED_ICE : MountainMaterial.SNOW_CAP;
                    }
                    if (!steepCliff) {
                        yield hRand < 0.55 ? MountainMaterial.SNOW_CAP : MountainMaterial.CALCITE;
                    }
                }
                if (patch > 0.67) {
                    yield hRand < 0.60 ? MountainMaterial.PACKED_ICE : MountainMaterial.CALCITE;
                }
                if (hRand < 0.036) {
                    yield hRand < 0.003 ? MountainMaterial.DIAMOND_ORE : MountainMaterial.IRON_ORE;
                }
                yield switch (band) {
                    case 0, 3 -> MountainMaterial.DIORITE;
                    case 1 -> MountainMaterial.ANDESITE;
                    case 4 -> MountainMaterial.COBBLED_DEEPSLATE;
                    case 5 -> MountainMaterial.CALCITE;
                    default -> MountainMaterial.STONE;
                };
            }
            case THEME_WILD_RANDOM_CRAG -> {
                if (wildPalette == null) {
                    yield MountainMaterial.STONE;
                }
                if (dy <= 3) {
                    yield wildPalette.baseRock();
                }
                if (isSurface) {
                    if (dy >= 27) {
                        yield steepCliff ? wildPalette.bodyRocks()[0] : wildPalette.summitCap();
                    }
                    if (!steepCliff) {
                        yield wildPalette.ledgeSurface();
                    }
                }
                if (dy >= colHeight - 3 && !steepCliff && dy < 27) {
                    yield wildPalette.subSurface();
                }
                if (patch > 0.68) {
                    yield wildPalette.accentVein();
                }
                if (hRand < 0.055) {
                    yield wildPalette.ore();
                }
                yield wildPalette.bodyRocks()[Math.floorMod(band + (patch > 0.5 ? 1 : 0), wildPalette.bodyRocks().length)];
            }
            default -> {
                // THEME_ALPINE_CRAG: varied rock crags + mossy/grassy ledges + ore veins + snow/calcite summit
                if (dy <= 4 && !isSurface) {
                    yield hRand < 0.35 ? MountainMaterial.TUFF
                            : (strataNoise > 0.62 ? MountainMaterial.COBBLED_DEEPSLATE : MountainMaterial.DEEPSLATE);
                }
                if (isSurface) {
                    if (dy >= 27) {
                        yield steepCliff
                                ? (patch > 0.55 ? MountainMaterial.DIORITE : MountainMaterial.STONE)
                                : (hRand < 0.25 ? MountainMaterial.CALCITE : MountainMaterial.SNOW_CAP);
                    }
                    if (!steepCliff) {
                        if (dy == 0) {
                            yield patch > 0.64 ? MountainMaterial.MOSS_BLOCK : MountainMaterial.GRASS_TOP;
                        }
                        yield patch > 0.64 ? MountainMaterial.MOSS_BLOCK
                                : (patch < 0.22 ? MountainMaterial.GRAVEL : MountainMaterial.GRASS_TOP);
                    }
                    yield patch > 0.60 ? MountainMaterial.ANDESITE : MountainMaterial.STONE;
                }
                if (dy >= colHeight - 3 && !steepCliff && dy < 27) {
                    yield hRand < 0.35 ? MountainMaterial.COARSE_DIRT : MountainMaterial.DIRT;
                }
                if (hRand < 0.038) {
                    yield hRand < 0.0035 ? MountainMaterial.EMERALD_ORE
                            : (hRand < 0.020 ? MountainMaterial.IRON_ORE : MountainMaterial.COAL_ORE);
                }
                yield switch (band) {
                    case 1 -> MountainMaterial.ANDESITE;
                    case 2 -> MountainMaterial.GRANITE;
                    case 3 -> MountainMaterial.TUFF;
                    case 4 -> (dy < 22 ? MountainMaterial.MOSSY_COBBLESTONE : MountainMaterial.DIORITE);
                    case 5 -> MountainMaterial.COBBLESTONE;
                    default -> MountainMaterial.STONE;
                };
            }
        };
    }

    private static double patchNoise(int dx, int dy, int dz, double phase) {
        return fbm2d((dx + dy * 0.75) * 0.16 + phase, (dz - dy * 0.65) * 0.16 - phase, 2);
    }

    private static double hash3d(int x, int y, int z, long seed) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xBF58476D1CE4E5B9L) ^ (z * 0x94D049BB133111EBL);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        h ^= (h >>> 31);
        return (h & 0xFFFFL) / 65535.0;
    }

    private static double smoothMax(double a, double b, double k) {
        double h = Math.max(k - Math.abs(a - b), 0.0) / k;
        return Math.max(a, b) + h * h * k * 0.25;
    }

    private static double fbm2d(double x, double y, int octaves) {
        double sum = 0.0;
        double amp = 0.5;
        double freq = 1.0;
        double norm = 0.0;
        for (int i = 0; i < octaves; i++) {
            sum += amp * valueNoise2d(x * freq, y * freq);
            norm += amp;
            amp *= 0.5;
            freq *= 2.03;
        }
        return norm > 0.0 ? sum / norm : 0.5;
    }

    private static double valueNoise2d(double x, double y) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        double xf = x - xi;
        double yf = y - yi;
        double u = xf * xf * (3.0 - 2.0 * xf);
        double v = yf * yf * (3.0 - 2.0 * yf);
        double a = hash2d(xi, yi);
        double b = hash2d(xi + 1, yi);
        double c = hash2d(xi, yi + 1);
        double d = hash2d(xi + 1, yi + 1);
        double x0 = a + (b - a) * u;
        double x1 = c + (d - c) * u;
        return x0 + (x1 - x0) * v;
    }

    private static double hash2d(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= (h >>> 16);
        return (h & 0xFFFF) / 65535.0;
    }

    // ---------- High-Resolution Calligraphy Strokes (X in [-1.3, 1.3], Y in [-0.85, 0.85]) ----------

    private static List<float[][]> buildBanishStrokes() {
        List<float[][]> list = new ArrayList<>();
        // Left character 「放」 (x in [-1.26, -0.18], y in [-0.76, 0.82])
        // Radical 方
        list.add(smoothStroke(new float[][]{{-0.96f, 0.82f}, {-0.92f, 0.69f}, {-0.89f, 0.59f}}, 4));
        list.add(smoothStroke(new float[][]{{-1.26f, 0.49f}, {-0.97f, 0.52f}, {-0.69f, 0.54f}}, 4));
        list.add(smoothStroke(new float[][]{{-0.97f, 0.24f}, {-0.75f, 0.26f}, {-0.77f, -0.16f}, {-0.82f, -0.60f}, {-0.94f, -0.46f}}, 5));
        list.add(smoothStroke(new float[][]{{-0.96f, 0.49f}, {-1.02f, 0.08f}, {-1.12f, -0.28f}, {-1.26f, -0.62f}}, 5));

        // Radical 攵
        list.add(smoothStroke(new float[][]{{-0.53f, 0.78f}, {-0.59f, 0.44f}, {-0.67f, 0.14f}}, 4));
        list.add(smoothStroke(new float[][]{{-0.59f, 0.39f}, {-0.40f, 0.42f}, {-0.20f, 0.45f}}, 4));
        list.add(smoothStroke(new float[][]{{-0.33f, 0.40f}, {-0.40f, -0.04f}, {-0.51f, -0.40f}, {-0.68f, -0.68f}}, 5));
        list.add(smoothStroke(new float[][]{{-0.59f, 0.15f}, {-0.46f, -0.18f}, {-0.32f, -0.48f}, {-0.17f, -0.72f}}, 5));

        // Right character 「逐」 (x in [0.16, 1.26], y in [-0.76, 0.82])
        // Inner 豕
        list.add(smoothStroke(new float[][]{{0.55f, 0.72f}, {0.86f, 0.75f}, {1.17f, 0.78f}}, 4));
        list.add(smoothStroke(new float[][]{{0.86f, 0.72f}, {0.72f, 0.53f}, {0.56f, 0.37f}}, 4));
        list.add(smoothStroke(new float[][]{{0.78f, 0.54f}, {0.89f, 0.24f}, {0.91f, -0.14f}, {0.86f, -0.42f}, {0.73f, -0.28f}}, 5));
        list.add(smoothStroke(new float[][]{{0.82f, 0.38f}, {0.70f, 0.21f}, {0.57f, 0.06f}}, 4));
        list.add(smoothStroke(new float[][]{{0.86f, 0.12f}, {0.72f, -0.10f}, {0.54f, -0.32f}}, 4));
        list.add(smoothStroke(new float[][]{{1.15f, 0.44f}, {1.03f, 0.32f}, {0.92f, 0.20f}}, 4));
        list.add(smoothStroke(new float[][]{{0.90f, 0.16f}, {1.06f, -0.08f}, {1.25f, -0.32f}}, 4));

        // Outer 辶
        list.add(smoothStroke(new float[][]{{0.22f, 0.68f}, {0.29f, 0.57f}, {0.36f, 0.48f}}, 4));
        list.add(smoothStroke(new float[][]{{0.17f, 0.25f}, {0.39f, 0.26f}, {0.29f, -0.02f}, {0.42f, -0.16f}, {0.31f, -0.46f}}, 5));
        list.add(smoothStroke(new float[][]{{0.15f, -0.56f}, {0.34f, -0.48f}, {0.69f, -0.69f}, {1.26f, -0.74f}}, 5));
        return Collections.unmodifiableList(list);
    }

    private static List<float[][]> buildMountainStrokes() {
        List<float[][]> list = new ArrayList<>();
        // Iconic bold 3-stroke calligraphy 「山」
        list.add(smoothStroke(new float[][]{{0.00f, 0.84f}, {0.01f, 0.34f}, {0.00f, -0.14f}, {-0.01f, -0.56f}}, 5));
        list.add(smoothStroke(new float[][]{{-0.74f, 0.34f}, {-0.75f, -0.18f}, {-0.72f, -0.62f}, {-0.14f, -0.58f}, {0.68f, -0.54f}}, 5));
        list.add(smoothStroke(new float[][]{{0.72f, 0.38f}, {0.74f, -0.08f}, {0.75f, -0.44f}, {0.74f, -0.74f}}, 5));
        return Collections.unmodifiableList(list);
    }

    private static List<float[][]> buildWaterStrokes() {
        List<float[][]> list = new ArrayList<>();
        // 「水」: 竖钩 -> 横撇 -> 撇 -> 捺
        list.add(smoothStroke(new float[][]{{0.02f, 0.86f}, {0.01f, 0.25f}, {0.01f, -0.64f}, {-0.14f, -0.50f}}, 5));
        list.add(smoothStroke(new float[][]{{-0.72f, 0.28f}, {-0.26f, 0.32f}, {-0.48f, -0.10f}, {-0.82f, -0.48f}}, 5));
        list.add(smoothStroke(new float[][]{{0.66f, 0.46f}, {0.36f, 0.26f}, {0.10f, 0.10f}}, 4));
        list.add(smoothStroke(new float[][]{{0.05f, 0.14f}, {0.34f, -0.18f}, {0.66f, -0.48f}, {0.92f, -0.62f}}, 5));
        return Collections.unmodifiableList(list);
    }

    private static List<float[][]> buildWindStrokes() {
        List<float[][]> list = new ArrayList<>();
        // 「风」: 撇 -> 横斜钩 -> 撇 -> 长点
        list.add(smoothStroke(new float[][]{{-0.58f, 0.68f}, {-0.60f, 0.08f}, {-0.68f, -0.42f}, {-0.84f, -0.72f}}, 5));
        list.add(smoothStroke(new float[][]{{-0.58f, 0.68f}, {0.02f, 0.72f}, {0.58f, 0.74f}, {0.54f, -0.05f}, {0.66f, -0.66f}, {0.84f, -0.70f}, {0.88f, -0.46f}}, 5));
        list.add(smoothStroke(new float[][]{{0.24f, 0.34f}, {0.00f, -0.04f}, {-0.34f, -0.44f}}, 4));
        list.add(smoothStroke(new float[][]{{-0.24f, 0.24f}, {0.04f, -0.06f}, {0.30f, -0.42f}}, 4));
        return Collections.unmodifiableList(list);
    }

    private static List<float[][]> buildFireStrokes() {
        List<float[][]> list = new ArrayList<>();
        // 「火」: 左点 -> 右小撇 -> 中撇 -> 捺
        list.add(smoothStroke(new float[][]{{-0.62f, 0.42f}, {-0.54f, 0.22f}, {-0.46f, 0.04f}}, 4));
        list.add(smoothStroke(new float[][]{{0.62f, 0.46f}, {0.42f, 0.26f}, {0.22f, 0.08f}}, 4));
        list.add(smoothStroke(new float[][]{{0.00f, 0.84f}, {-0.02f, 0.26f}, {-0.26f, -0.26f}, {-0.76f, -0.68f}}, 5));
        list.add(smoothStroke(new float[][]{{-0.02f, 0.14f}, {0.24f, -0.18f}, {0.56f, -0.48f}, {0.86f, -0.68f}}, 5));
        return Collections.unmodifiableList(list);
    }

    private static List<float[][]> buildImprisonStrokes() {
        List<float[][]> list = new ArrayList<>();
        // Left 「囚」 (x in [-1.24, -0.18])
        list.add(smoothStroke(new float[][]{{-1.18f, 0.72f}, {-1.19f, 0.00f}, {-1.18f, -0.70f}}, 4));
        list.add(smoothStroke(new float[][]{{-1.18f, 0.72f}, {-0.70f, 0.74f}, {-0.24f, 0.72f}, {-0.25f, 0.00f}, {-0.26f, -0.72f}}, 5));
        list.add(smoothStroke(new float[][]{{-0.70f, 0.52f}, {-0.74f, 0.06f}, {-0.98f, -0.42f}}, 4));
        list.add(smoothStroke(new float[][]{{-0.72f, 0.14f}, {-0.56f, -0.16f}, {-0.42f, -0.44f}}, 4));
        list.add(smoothStroke(new float[][]{{-1.18f, -0.68f}, {-0.70f, -0.66f}, {-0.26f, -0.68f}}, 4));

        // Right 「禁」 (x in [0.16, 1.24])
        // Top double 木 (林)
        list.add(smoothStroke(new float[][]{{0.20f, 0.54f}, {0.42f, 0.56f}, {0.62f, 0.56f}}, 3));
        list.add(smoothStroke(new float[][]{{0.42f, 0.78f}, {0.42f, 0.34f}, {0.41f, 0.08f}}, 4));
        list.add(smoothStroke(new float[][]{{0.42f, 0.52f}, {0.28f, 0.32f}, {0.16f, 0.16f}}, 3));
        list.add(smoothStroke(new float[][]{{0.44f, 0.44f}, {0.56f, 0.32f}, {0.66f, 0.22f}}, 3));

        list.add(smoothStroke(new float[][]{{0.76f, 0.56f}, {0.98f, 0.58f}, {1.20f, 0.58f}}, 3));
        list.add(smoothStroke(new float[][]{{0.96f, 0.78f}, {0.96f, 0.34f}, {0.95f, 0.08f}}, 4));
        list.add(smoothStroke(new float[][]{{0.96f, 0.52f}, {0.82f, 0.32f}, {0.72f, 0.16f}}, 3));
        list.add(smoothStroke(new float[][]{{0.98f, 0.46f}, {1.12f, 0.28f}, {1.24f, 0.14f}}, 3));

        // Bottom 示
        list.add(smoothStroke(new float[][]{{0.42f, -0.04f}, {0.70f, -0.02f}, {0.98f, -0.02f}}, 4));
        list.add(smoothStroke(new float[][]{{0.22f, -0.26f}, {0.70f, -0.24f}, {1.18f, -0.24f}}, 4));
        list.add(smoothStroke(new float[][]{{0.70f, -0.24f}, {0.70f, -0.52f}, {0.68f, -0.74f}, {0.56f, -0.62f}}, 4));
        list.add(smoothStroke(new float[][]{{0.44f, -0.40f}, {0.32f, -0.56f}, {0.20f, -0.70f}}, 3));
        list.add(smoothStroke(new float[][]{{0.96f, -0.40f}, {1.08f, -0.54f}, {1.20f, -0.68f}}, 3));
        return Collections.unmodifiableList(list);
    }

    private static List<float[][]> buildLightningStrokes() {
        List<float[][]> list = new ArrayList<>();
        // 「电」: 竖 -> 横折 -> 横 -> 横 -> 竖弯钩
        list.add(smoothStroke(new float[][]{{-0.58f, 0.44f}, {-0.54f, 0.12f}, {-0.50f, -0.24f}}, 4));
        list.add(smoothStroke(new float[][]{{-0.58f, 0.44f}, {0.00f, 0.48f}, {0.58f, 0.48f}, {0.54f, 0.12f}, {0.48f, -0.24f}}, 5));
        list.add(smoothStroke(new float[][]{{-0.54f, 0.12f}, {0.00f, 0.14f}, {0.52f, 0.14f}}, 4));
        list.add(smoothStroke(new float[][]{{-0.50f, -0.22f}, {0.00f, -0.20f}, {0.48f, -0.22f}}, 4));
        list.add(smoothStroke(new float[][]{{0.00f, 0.84f}, {0.00f, 0.12f}, {-0.01f, -0.56f}, {0.16f, -0.70f}, {0.66f, -0.70f}, {0.82f, -0.60f}, {0.84f, -0.34f}}, 5));
        return Collections.unmodifiableList(list);
    }

    private static List<float[][]> buildDeathStrokes() {
        List<float[][]> list = new ArrayList<>();
        // 「死」: 一 -> 歹 -> 匕
        list.add(smoothStroke(new float[][]{{-0.78f, 0.72f}, {0.00f, 0.76f}, {0.78f, 0.78f}}, 4));
        list.add(smoothStroke(new float[][]{{-0.24f, 0.72f}, {-0.46f, 0.34f}, {-0.76f, -0.02f}}, 4));
        list.add(smoothStroke(new float[][]{{-0.44f, 0.36f}, {-0.14f, 0.38f}, {-0.26f, 0.02f}, {-0.50f, -0.36f}, {-0.84f, -0.70f}}, 5));
        list.add(smoothStroke(new float[][]{{-0.54f, 0.18f}, {-0.40f, 0.06f}, {-0.28f, -0.06f}}, 3));
        list.add(smoothStroke(new float[][]{{0.68f, 0.36f}, {0.42f, 0.18f}, {0.16f, 0.04f}}, 4));
        list.add(smoothStroke(new float[][]{{0.14f, 0.56f}, {0.14f, -0.08f}, {0.16f, -0.56f}, {0.38f, -0.68f}, {0.78f, -0.66f}, {0.86f, -0.36f}}, 5));
        return Collections.unmodifiableList(list);
    }

    private static List<float[][]> buildLifeStrokes() {
        List<float[][]> list = new ArrayList<>();
        // 「生」: 撇 -> 横 -> 横 -> 竖 -> 底横
        list.add(smoothStroke(new float[][]{{-0.46f, 0.70f}, {-0.60f, 0.34f}, {-0.78f, 0.04f}}, 4));
        list.add(smoothStroke(new float[][]{{-0.56f, 0.34f}, {0.04f, 0.38f}, {0.64f, 0.40f}}, 4));
        list.add(smoothStroke(new float[][]{{-0.54f, -0.08f}, {0.02f, -0.04f}, {0.58f, -0.04f}}, 4));
        list.add(smoothStroke(new float[][]{{0.02f, 0.86f}, {0.02f, 0.18f}, {0.01f, -0.60f}}, 5));
        list.add(smoothStroke(new float[][]{{-0.84f, -0.64f}, {0.00f, -0.60f}, {0.86f, -0.60f}}, 5));
        return Collections.unmodifiableList(list);
    }
}
