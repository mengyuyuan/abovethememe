package com.abovethememe.core.conceptknife;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.common.ForgeMod;

import java.util.UUID;

/** Change only the signed acceleration, preserving the original base and every other modifier. */
public final class GravityAxis {
    private static final UUID ID=UUID.fromString("63b4949d-9cae-43aa-a3e3-fbdc471bab88");
    private GravityAxis() {}

    static AttributeInstance attribute(LivingEntity target) {
        return target.getAttribute(ForgeMod.ENTITY_GRAVITY.get());
    }
    public static int state(LivingEntity target) {
        var gravity=attribute(target);
        var modifier=gravity==null ? null : gravity.getModifier(ID);
        if (modifier==null) return 0;
        return modifier.getAmount()==-1 ? DirectionRules.MISSING : DirectionRules.REVERSE;
    }
    public static void set(LivingEntity target,int direction) {
        var gravity=attribute(target);
        if (gravity==null || direction==state(target)) return;
        gravity.removeModifier(ID);
        if (direction!=0) {
            gravity.addPermanentModifier(new AttributeModifier(ID,"Concept gravity direction",
                    direction==DirectionRules.MISSING ? -1 : -2,AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        target.fallDistance=0;
        target.hurtMarked=true;
    }
}
