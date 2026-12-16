package com.abovethememe.photo;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class PhotoPaper extends Item {
    public PhotoPaper() { super(new Properties().stacksTo(1).rarity(Rarity.RARE)); }

    // All copies refer to one negative. Refresh a copy taken from storage without waking the studio.
    @Override public void inventoryTick(ItemStack stack,Level level,net.minecraft.world.entity.Entity owner,int slot,boolean selected) {
        if (level.isClientSide || Photos.current==null) return;
        var title=Photos.current.album.renamed(PhotoCatalog.id(stack));
        if (title!=null && !title.equals(stack.getHoverName().getString()))
            PhotoPort.name(stack,net.minecraft.network.chat.Component.literal(title));
    }

    @Override public void onDestroyed(net.minecraft.world.entity.item.ItemEntity entity,net.minecraft.world.damagesource.DamageSource source) {
        if (Photos.current!=null) Photos.current.destroyed(entity);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player actor,InteractionHand hand) {
        if (actor instanceof ServerPlayer p) PhotoActions.open(p,actor.getItemInHand(hand));
        return InteractionResultHolder.sidedSuccess(actor.getItemInHand(hand),level.isClientSide);
    }
    @Override public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getPlayer() instanceof ServerPlayer p && Photos.current!=null) {
            Photo f=Photos.current.album.get(PhotoCatalog.id(ctx.getItemInHand()));
            if (f!=null && !f.flat() && p.level()!=Photos.current.studio())
                Photos.current.release(p,f,Vec3.atBottomCenterOf(ctx.getClickedPos().relative(ctx.getClickedFace())),false);
            else PhotoActions.open(p,ctx.getItemInHand());
        }
        return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
    }
}
