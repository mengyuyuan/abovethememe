package com.abovethememe.core.conceptknife;

import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;

/** An unbounded flat modifier on a bounded attribute has a finite effect.
 * Use its full range as a signed delta. Never persist infinity in a sheet or living capability.
 * A multiplier can invert a sign or multiply zero, so it has no equivalent constant delta. */
final class AttributeAmounts {
    private AttributeAmounts() {}

    static double transferable(Attribute attr, int operation, double amount) {
        if (Double.isFinite(amount)) return amount;
        if (!Double.isInfinite(amount) || operation != 0 || !(attr instanceof RangedAttribute range)) return Double.NaN;
        double width = range.getMaxValue() - range.getMinValue();
        return Double.isFinite(width) && width > 0 ? Math.copySign(width,amount) : Double.NaN;
    }
}
