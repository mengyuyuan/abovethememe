package com.abovethememe.core.conceptknife;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** Only presentation order changes. Keep the server's key, payload and relative order within each group. */
public final class TraitOrder {
    private TraitOrder() {}

    static boolean attached(TraitEntry row) {
        String key = row.keyId();
        if (row.severed() || key == null || key.isEmpty()) return false;
        return switch (row.kind()) {
            case KIND_SELF_BORROWED -> !key.startsWith("locked:") && !key.endsWith("_meme:self") && !ConceptBranch.infection(row);
            case KIND_ITEM_SPECIAL -> key.startsWith("ungraft:");
            case KIND_BLOCK_TRAIT -> key.startsWith("physical:") || key.startsWith("block_ability:") || key.startsWith("machine:");
            // Entity inspection replaces the long active_skill key with a compact recut key.
            case KIND_NATIVE_ACTIVE_SKILL -> key.startsWith("transfer_skill|");
            // These rules return something on the body, unlike offers to start a new relation or process.
            case KIND_RULE -> key.startsWith(FollowRules.PREFIX+"take/") || key.startsWith(ItemLooks.PREFIX+"take/") || key.startsWith(ToolRatings.PREFIX+"take/") || key.startsWith(ToolRatings.EDIT)
                    || key.startsWith("assembly:") || key.startsWith("wave:mount/") || key.startsWith("batch:") && key.contains("/take")
                    || key.startsWith(DirectionRules.PREFIX) && !key.startsWith("direction:split/vertical/")
                    || key.startsWith(SharedActions.PREFIX) || key.startsWith(ActionInheritance.PREFIX)
                    || key.startsWith(PowerLinks.PREFIX) || key.startsWith(ActionLinks.PREFIX) || key.startsWith("relay:take/")
                    || key.startsWith("wiring:") && !key.startsWith("wiring:axis:vertical:0:")
                    || key.startsWith("piston:") || key.startsWith(Adhesion.PREFIX+"take/") || key.startsWith(CircuitParts.PREFIX+"take/") || key.equals("gate:body") || key.startsWith("reaction:") || key.startsWith("part:")
                    || key.equals("blade:eyes") || key.startsWith("anomaly:") || key.startsWith("egg:")
                    || key.startsWith("relation:recall:") || key.equals("process:recover");
            default -> false;
        };
    }

    /** Apply before the packet row limit and again when the skills tab prioritises observed actions. */
    public static void sort(int mode, List<TraitEntry> rows, Predicate<TraitEntry> sampled) {
        boolean living = mode == MODE_SELF || mode == MODE_ENTITY;
        if (mode==MODE_WORLD || mode==MODE_CLICK_CHOICE) return;
        rows.sort(Comparator.comparingInt(row -> {
            if (row.kind()==KIND_RULE && row.keyId()!=null && (row.keyId().startsWith(ToolRatings.PREFIX+PulseRuns.CUT)
                    || row.keyId().startsWith(ToolRatings.PREFIX+"hold_") && PulseRuns.process(row.keyId()))) return -1;
            if (attached(row) || (living && ConceptBranch.infection(row))) return 0;
            return sampled != null && sampled.test(row) ? 1 : 2;
        }));
    }
}
