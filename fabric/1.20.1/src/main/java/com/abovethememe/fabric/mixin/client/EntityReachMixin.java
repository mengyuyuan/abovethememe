package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Unique;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.GameAttributes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** The block and entity rays have distinct lengths. Allow an extended ray to
 * test occlusion, then restore the block result if it missed every entity. */
@Mixin(GameRenderer.class)
abstract class EntityReachMixin {
    @Unique private static double oob$distance(double base) {
        return Math.max(0,base+GameAttributes.adjustment(Minecraft.getInstance().player,GameAttributes.ENTITY_REACH));
    }

    @ModifyExpressionValue(method="pick",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;getPickRange()F"))
    private float oob$ray(float block) {
        var mc=Minecraft.getInstance();
        double entity=oob$distance(mc.gameMode.hasFarPickRange()?6:3);
        return GameAttributes.adjustment(mc.player,GameAttributes.ENTITY_REACH)>0 ? Math.max(block,(float)entity) : block;
    }

    @ModifyConstant(method="pick",constant=@Constant(doubleValue=6D))
    private double oob$creative(double vanilla) { return oob$distance(vanilla); }

    @ModifyConstant(method="pick",constant=@Constant(doubleValue=3D))
    private double oob$survival(double vanilla) { return oob$distance(vanilla); }

    @ModifyConstant(method="pick",constant=@Constant(doubleValue=9D))
    private double oob$threshold(double vanilla) {
        double radius=oob$distance(3);
        return radius*radius;
    }

    @Inject(method="pick",at=@At("RETURN"))
    private void oob$restore(float delta,CallbackInfo ci) {
        var mc=Minecraft.getInstance();
        if (mc.gameMode==null || mc.getCameraEntity()==null
                || mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult
                || GameAttributes.adjustment(mc.player,GameAttributes.ENTITY_REACH)<=0) return;
        double block=mc.gameMode.getPickRange();
        if (oob$distance(mc.gameMode.hasFarPickRange()?6:3)>block)
            mc.hitResult=mc.getCameraEntity().pick(block,delta,false);
    }
}
