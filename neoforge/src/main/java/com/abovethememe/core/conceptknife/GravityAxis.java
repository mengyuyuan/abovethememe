package com.abovethememe.core.conceptknife;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import com.abovethememe.port.Port;

import java.util.UUID;

/** Change only the signed acceleration, preserving the original base and every other modifier. */
public final class GravityAxis {
    private static final UUID ID=UUID.fromString("63b4949d-9cae-43aa-a3e3-fbdc471bab88");
    private GravityAxis() {}

    static AttributeInstance attribute(LivingEntity target) {
        return target.getAttribute(Attributes.GRAVITY);
    }
    public static int state(LivingEntity target) {
        var gravity=attribute(target);
        var modifier=gravity==null ? null : Port.getModifier(gravity,ID);
        if (modifier==null) return 0;
        return modifier.amount()==-1 ? DirectionRules.MISSING : DirectionRules.REVERSE;
    }
    public static void set(LivingEntity target,int direction) {
        var gravity=attribute(target);
        if (gravity==null || direction==state(target)) return;
        Port.removeModifier(gravity,ID);
        if (direction!=0) {
            gravity.addPermanentModifier(Port.modifier(ID,"Concept gravity direction",
                    direction==DirectionRules.MISSING ? -1 : -2,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        target.fallDistance=0;
        target.hurtMarked=true;
    }
}
