package com.abovethememe.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.*;

@Mixin(Particle.class)
public interface PhotoSparkAccess {
    @Accessor("level") ClientLevel above$sparkWorld();
    @Accessor("x") double above$sparkX();
    @Accessor("y") double above$sparkY();
    @Accessor("z") double above$sparkZ();
    @Accessor("rCol") float above$sparkR();
    @Accessor("gCol") float above$sparkG();
    @Accessor("bCol") float above$sparkB();
    @Accessor("alpha") float above$sparkAlpha();
    @Accessor("roll") float above$sparkRoll();
    @Invoker("getLightColor") int above$sparkLight(float partial);
}
