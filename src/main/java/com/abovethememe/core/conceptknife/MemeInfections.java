package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.core.kindness.KindnessManager;
import com.abovethememe.core.kindness.KindnessStageHandler;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static com.abovethememe.core.conceptknife.NativeMobMechanicEngine.*;

/** Self and inspected hosts expose the same live infections, with their respective server actions. */
final class MemeInfections {
    private MemeInfections() {}

    static void append(List<TraitEntry> rows, LivingEntity target, boolean self) {
        int kind = self ? KIND_SELF_BORROWED : KIND_BIO_PASSIVE;
        var k = KindnessCapabilityProvider.get(target).orElse(null);
        if (KindnessManager.hasInfection(k)) {
            String state = KindnessStageHandler.isAscensionInterruptible(target) ? "飞升倒计时"
                    : k.isFullyTransformed() ? "完全异化" : k.isSwordHost() ? "善良之剑宿主" : "感化中";
            rows.add(new TraitEntry(kind, 0, self ? "kindness_meme:self" : BIO_KINDNESS_MEME,
                    "[模因感染·MEME-001] 善良模因 · " + percent(k.getKindnessProgress(), k.isFullyTransformed()),
                    state + " · 划断可解除感染和宿主绑定，取回一张善良模因纸。", false));
        }
        var badge = MadubiaoCapabilityProvider.get(target).orElse(null);
        if (badge != null && (badge.hasBadge() || badge.getProgress() > 0 || badge.isFullyTransformed())) {
            rows.add(row(kind, self ? "madubiao_meme:self" : BIO_MADUBIAO_MEME,
                    "locked:madubiao_irreversible", "003", "马騳骉", "化马", badge.getProgress(), badge.isFullyTransformed()));
        }
        var bitter = BitterMelancholyCapabilityProvider.get(target).orElse(null);
        if (bitter != null && (bitter.isAfflicted() || bitter.getProgress() > 0 || bitter.isFullyTransformed())) {
            rows.add(row(kind, self ? "bitter_melancholy:self" : BIO_BITTER_MELANCHOLY,
                    "locked:bitter_potato_irreversible", "004", "苦闷马铃薯", "苦闷", bitter.getProgress(), bitter.isFullyTransformed()));
        }
        appendFlatBody(rows, Flat2dCapabilityProvider.get(target).orElse(null), self);
        var mimic = MimicryCapabilityProvider.get(target).orElse(null);
        if (mimic != null && (mimic.isAfflicted() || mimic.getProgress() > 0 || mimic.isFullyTransformed())) {
            rows.add(row(kind, self ? "impostor_meme:self" : BIO_IMPOSTOR_MIMICRY,
                    "locked:impostor_irreversible", "007", "伪人", "认知同化", mimic.getProgress(), mimic.isFullyTransformed()));
        }
    }

    static void appendFlatBody(List<TraitEntry> rows, IFlat2dCapability flat, boolean self) {
        if (flat == null || !flat.is2d()) return;
        String pose = switch (flat.getSurfaceMode()) {
            case BOUND_BOOK -> "书页";
            case WALL_SPLAT -> "撞扁";
            case SURFACE_CLING -> flat.inSection() ? "截面" : "贴面";
            case STANDING_PAPER -> switch (flat.origami()) {
                case 1 -> "纸船";
                case 2 -> "纸飞机";
                default -> flat.isFreeRoam() ? "自由行动" : "直立";
            };
        };
        if (flat.ridingSurface()) pose = "附着";
        rows.add(new TraitEntry(self ? KIND_SELF_BORROWED : KIND_BIO_PASSIVE, 0,
                self ? "flat2d_meme:self" : BIO_FLAT_2D, "[物理降维·MEME-006] 二维化 · " + pose,
                "切下恢复三维，获得大运的二维纸片态特性纸，可贴给自己或其他生物。", false));
    }

    private static TraitEntry row(int kind, String key, String lock, String id, String name, String effect,
                                  float progress, boolean full) {
        return new TraitEntry(kind, 0, full ? lock : key,
                "[模因感染·MEME-" + id + "] " + name + " · " + percent(progress, full),
                full ? "完全异化 · 可用作者之笔改写，死亡重生也会解除。"
                        : effect + "中 · 划断剥离感染并取回特性纸。", full);
    }

    private static String percent(float progress, boolean full) {
        return (full ? 100 : Math.min(99, Math.round(progress))) + "%";
    }
}
