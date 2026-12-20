package com.abovethememe.core.conceptknife;

import com.abovethememe.network.ModNetwork;
import com.abovethememe.photo.PhotoBlade;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_ITEM_ENTITY;

/** Use the same visible item as the blade. Never fall through to self-use after a stale click. */
public record PaperDrop(int id) {
    public static void encode(PaperDrop request,FriendlyByteBuf out) { out.writeVarInt(request.id); }
    public static PaperDrop decode(FriendlyByteBuf in) { return new PaperDrop(in.readVarInt()); }

    public static boolean aim(Player player) {
        if (player==null || player.isSpectator() || !GraftWeave.sheet(player.getMainHandItem())) return false;
        var focus=KnifeFocus.pick(player);
        if (focus==null || focus.mode()!=MODE_ITEM_ENTITY) return false;
        ModNetwork.sendToServer(new PaperDrop(focus.id()));
        return true;
    }

    static ItemEntity target(ServerPlayer player,int id) {
        if (!player.isAlive() || player.isSpectator() || !GraftWeave.sheet(player.getMainHandItem())
                || !(player.serverLevel().getEntity(id) instanceof ItemEntity drop) || !drop.isAlive()
                || drop.getItem().isEmpty() || drop.distanceToSqr(player)>8*8) return null;
        var hit=KnifeFocus.pick(player);
        return hit!=null && hit.mode()==MODE_ITEM_ENTITY && hit.id()==id ? drop : null;
    }

    public void apply(ServerPlayer player) {
        var drop=target(player,id);
        if (drop==null) return;
        var paper=player.getMainHandItem();
        if (RightClickChoices.previewDrop(player,drop,paper)) return;
        attach(player,drop,paper,null,0,"");
    }

    static void attach(ServerPlayer player,ItemEntity drop,ItemStack paper,String binding,int mode,String label) {
        var stack=drop.getItem();
        var unit=stack.copyWithCount(1);
        int ink=GraftWeave.itemInk(paper,unit);
        var focus=new RuleLayer.Focus(player,MODE_ITEM_ENTITY,drop,BlockPos.ZERO,unit);
        if (ConceptRules.special(paper)) {
            if (!ConceptRules.apply(focus,paper)) return;
        } else {
            if (!ConceptItemGrafting.graftTraitOntoItem(unit,paper)) return;
            PhotoBlade.graft(focus,paper);
            if (!player.getAbilities().instabuild) paper.shrink(1);
        }
        if (binding!=null) RightClickBinding.bind(unit,binding,mode,label);
        // Keep the original entity and its pickup state for the unmodified remainder.
        var level=player.serverLevel();
        ItemEntity recipient=drop;
        if (stack.getCount()==1) {
            drop.setItem(unit);
        } else {
            drop.setItem(stack.copyWithCount(stack.getCount()-1));
            var single=new ItemEntity(level,drop.getX(),drop.getY()+.04,drop.getZ(),unit);
            single.setDeltaMovement(drop.getDeltaMovement().add(0,.065,0));
            if (level.addFreshEntity(single)) recipient=single;
            else ConceptKnifeDispatcher.giveOrDrop(level,player,player,unit);
        }
        GraftWeave.emit(player,MODE_ITEM_ENTITY,recipient,recipient.getBoundingBox().getCenter(),ink,false);
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
    }
}
