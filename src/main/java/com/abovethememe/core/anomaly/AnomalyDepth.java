package com.abovethememe.core.anomaly;

import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.item.AuthorBrushItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/** Information depth orders competing anomaly effects, not their carriers. */
public enum AnomalyDepth {
    KINDNESS(6), CONCEPT_KNIFE(10, true), MADUBIAO(5), BITTER_POTATO(4),
    AUTHOR_BRUSH(10, true), DAYUN(5), IMPOSTOR(5), ADMIRATION(3),
    NIETZSCHE_FINGER(8, true);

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

    /** A blade action still goes through BladeRules, including missing and reversed parts. */
    public static boolean bladeTakesPriority(Player actor, AnomalyDepth competing) {
        return CONCEPT_KNIFE.outranks(competing) && actor.isAlive() && !actor.isSpectator()
                && ConceptKnifeDispatcher.isUsingConceptKnife(actor);
    }
}
