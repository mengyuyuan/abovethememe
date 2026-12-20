package com.abovethememe.core.authorbrush;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.player.Player;

/** 1.20.1 predates the two vanilla player attributes. Save and sync them just like reach. */
public final class WrittenMotion {
    public static final Attribute SCALE = new RangedAttribute("attribute.abovethememe.scale", 1, .0625, 16).setSyncable(true);
    public static final Attribute JUMP = new RangedAttribute("attribute.abovethememe.jump_strength", .42f, 0, 32).setSyncable(true);

    private WrittenMotion() {}

    public static float scale(LivingEntity actor) {
        if (!(actor instanceof Player) || actor.getAttributes() == null) return 1;
        var value = actor.getAttribute(SCALE);
        return value == null ? 1 : (float)value.getValue();
    }
}
