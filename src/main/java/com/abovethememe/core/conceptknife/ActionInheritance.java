package com.abovethememe.core.conceptknife;

import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

/** A designation changes the successor, never the living host's current ability. */
public final class ActionInheritance implements RuleLayer {
    static final String PREFIX="successor:", WAITING="inheritance";
    private static final String ROOT="abovethememe:inherit_action";
    @Override public String prefix() { return PREFIX; }

    record Choice(UUID token,UUID player,String name) {
        CompoundTag save() {
            var tag=new CompoundTag();
            tag.putUUID("token",token);
            if (player!=null) {
                tag.putUUID("player",player);
                tag.putString("name",name);
            }
            return tag;
        }
        static Choice read(CompoundTag tag) {
            return tag.hasUUID("token") ? new Choice(tag.getUUID("token"),
                    tag.hasUUID("player") ? tag.getUUID("player") : null,tag.getString("name")) : null;
        }
    }

    private static String key(UUID id,Choice choice) {
        return "choose/"+id+"/"+(choice==null ? "new" : choice.token());
    }
    @Override public void list(Focus f,List<TraitEntry> rows) {
        if (!(f.target() instanceof LivingEntity)) return;
        var id=ActionRoutes.ticket(f);
        if (id==null) return;
        var a=ActionRoutes.book(f.level()).get(id,ActionBook.LIVING);
        if (a==null) return;
        String who=a.heir==null ? "[指定继承]" : a.heir.player()==null ? "[收回继承纸]" : "[撤下继承] "+a.heir.name()+" ·";
        row(rows,key(id,a.heir),who+" "+a.title(),
                "只切继承关系，能力仍在宿主身上。用纸右键玩家指定继承者，对空选自己。\n"
                        +"宿主死亡后转交剩余能力与冷却，离线待领。重切关系即撤销原指定。");
    }

    @Override public ItemStack cut(Focus f,String request) {
        if (!(f.target() instanceof LivingEntity)) return ItemStack.EMPTY;
        var id=ActionRoutes.ticket(f);
        var book=ActionRoutes.book(f.level());
        var a=book.get(id,ActionBook.LIVING);
        if (a==null || a.busy || !key(id,a.heir).equals(request)) return ItemStack.EMPTY;
        a.heir=new Choice(UUID.randomUUID(),null,"");
        book.dirty();
        var paper=ConceptRules.paper(PREFIX+a.heir.token(),"[指定继承] "+a.title(),
                "宿主 · "+f.target().getName().getString()+"\n右键玩家，或对空指定自己。宿主死亡时继承一次。");
        ConceptRules.write(paper).putUUID(ROOT,id);
        return paper;
    }

    @Override public boolean apply(Focus f,ItemStack paper,String request) {
        if (!(f.target() instanceof ServerPlayer player)) return false;
        var tag=ConceptRules.data(paper);
        if (tag==null || !tag.hasUUID(ROOT)) return false;
        var book=ActionRoutes.book(f.level());
        var a=book.get(tag.getUUID(ROOT),ActionBook.LIVING);
        if (a==null || a.busy || a.heir==null || a.heir.player()!=null || !a.heir.token().toString().equals(request))
            return false;
        a.heir=new Choice(UUID.randomUUID(),player.getUUID(),player.getGameProfile().getName());
        book.dirty();
        return true;
    }

    /** The skill list is cloned by the capability provider. Keep its still-live action in sync. */
    public static void restore(ServerPlayer player,CompoundTag previous) {
        if (!previous.hasUUID(ActionRoutes.TICKET)) return;
        var id=previous.getUUID(ActionRoutes.TICKET);
        if (ActionRoutes.book(player.serverLevel()).get(id,ActionBook.LIVING)!=null)
            player.getPersistentData().putUUID(ActionRoutes.TICKET,id);
    }

    /** Called at the successful end of die(), after any death cancellation. */
    public static void died(LivingEntity owner) {
        var data=owner.getPersistentData();
        if (!data.hasUUID(ActionRoutes.TICKET) || !(owner.level() instanceof ServerLevel level)) return;
        var id=data.getUUID(ActionRoutes.TICKET);
        var book=ActionRoutes.book(level);
        var a=book.get(id,ActionBook.LIVING);
        if (a==null || a.heir==null || a.heir.player()==null) return;
        if (a.busy) {
            a.death=owner;
            return;
        }
        a.recipient=a.heir.player();
        if (ItemPowerActivation.spent(a.source)) book.consume(id);
        else book.transfer(id,ActionBook.LIVING,WAITING);
        ActionRoutes.unbind(owner,id);
    }

    static void deliver(ActionBook book,ServerPlayer player,UUID id) {
        var a=book.get(id,WAITING);
        if (a==null || !player.getUUID().equals(a.recipient) || !player.isAlive()) return;
        if (ActionRoutes.bind(book,id,WAITING,player)) return;
        // A previously acquired action stays equipped. Claim the new one as a paper instead.
        int slot=player.getInventory().getFreeSlot();
        if (slot<0) return;
        var next=book.transfer(id,WAITING,ActionBook.PAPER);
        if (next==null) return;
        player.getInventory().setItem(slot,ActionRoutes.sheet(book,next));
        player.getInventory().setChanged();
    }
}
