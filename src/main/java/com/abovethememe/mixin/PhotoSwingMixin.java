package com.abovethememe.mixin;

import com.abovethememe.photo.PhotoCues;
import com.abovethememe.photo.PhotoDraw;
import com.abovethememe.photo.PhotoFold;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.world.entity.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class PhotoSwingMixin implements PhotoDraw {
    @Shadow protected ItemStack useItem;
    @Shadow protected int useItemRemaining;
    @Shadow protected abstract void setLivingEntityFlag(int flag,boolean value);

    @Override public void above$photoDraw(boolean offhand,int ticks) {
        var actor=(LivingEntity)(Object)this;
        if (!actor.level().isClientSide || actor.level().getEntity(actor.getId())==actor) return;
        var stack=offhand?actor.getOffhandItem():actor.getMainHandItem();
        boolean using=ticks>0 && !stack.isEmpty();
        if (!using && !actor.isUsingItem()) return;
        if ((actor.getUsedItemHand()==InteractionHand.OFF_HAND)!=(using && offhand)) setLivingEntityFlag(2,using && offhand);
        if (actor.isUsingItem()!=using) setLivingEntityFlag(1,using);
        useItem=using?stack:ItemStack.EMPTY;
        useItemRemaining=using?ticks:0;
    }
    @Inject(method="startUsingItem",at=@At("RETURN"))
    private void above$photoBegin(InteractionHand hand,CallbackInfo ci) {
        if ((Object)this instanceof Mob mob && mob.isUsingItem() && PhotoCues.watching(mob)) {
            PhotoFold.changed(mob);
            if (mob.getUseItem().is(net.minecraft.world.item.Items.BOW) ||
                    mob.getUseItem().is(net.minecraft.world.item.Items.CROSSBOW)) PhotoCues.action(mob,"Draw");
        }
    }
    @Inject(method="stopUsingItem",at=@At("HEAD"))
    private void above$photoEnd(CallbackInfo ci) {
        if ((Object)this instanceof Mob mob && mob.isUsingItem() && PhotoCues.watching(mob)) PhotoFold.changed(mob);
    }
    @Inject(method="take",at=@At("HEAD"))
    private void above$photoTake(Entity object,int count,CallbackInfo ci) {
        PhotoCues.pickup((LivingEntity)(Object)this,object,count);
    }
    @Inject(method="swing(Lnet/minecraft/world/InteractionHand;Z)V",at=@At("RETURN"))
    private void above$photoSwing(net.minecraft.world.InteractionHand hand,boolean broadcast,CallbackInfo ci) {
        var actor=(LivingEntity)(Object)this;
        if (actor.swinging && actor.swingTime==-1) PhotoCues.action(actor,"Swing");
    }
}
