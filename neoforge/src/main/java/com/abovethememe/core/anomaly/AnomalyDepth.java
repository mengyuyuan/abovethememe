package com.abovethememe.core.anomaly;

import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/** Information depth orders competing anomaly effects, not their carriers. */
public enum AnomalyDepth {
    KINDNESS(6), CONCEPT_KNIFE(10, true), MADUBIAO(5), BITTER_POTATO(4),
    AUTHOR_BRUSH(10, true), DAYUN(5), IMPOSTOR(5), ADMIRATION(3),
    MEMORY_CAMERA(7, true), NIETZSCHE_FINGER(8, true);

    private final int level;
    private final boolean plus;

    AnomalyDepth(int level) {
        this(level, false);
    }

    AnomalyDepth(int level, boolean plus) {
        this.level = level;
        this.plus = plus;
    }

    public String label() {
        return level + (plus ? "+" : "");
    }

    public boolean outranks(AnomalyDepth other) {
        return level > other.level || (level == other.level && plus && !other.plus);
    }

    public static boolean isMetaItem(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && (stack.getItem() instanceof AuthorBrushItem || ConceptBladeAttachment.isConceptBlade(stack));
    }

    /** Run before either high-priority transformation can replace the attack or spread by touch. */
    public static boolean deferTransformedAttack(AttackEntityEvent event, AnomalyDepth competing) {
        Player actor = event.getEntity();
        if (actor instanceof ServerPlayer sp && WorldConceptHandler.isActionFrozen(sp)) {
            event.setCanceled(true);
            return true;
        }
        if (!actor.isAlive() || actor.isSpectator()) return false;
        // Only the active action wins. Its own permissions and missing blade parts still apply.
        return (CONCEPT_KNIFE.outranks(competing) && ConceptKnifeDispatcher.isUsingConceptKnife(actor))
                || (AUTHOR_BRUSH.outranks(competing) && actor.getMainHandItem().getItem() instanceof AuthorBrushItem);
    }
}
