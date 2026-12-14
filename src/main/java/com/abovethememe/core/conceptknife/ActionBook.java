package com.abovethememe.core.conceptknife;

import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A carrier holds a single-use reference. A transfer rotates it, so an old
 * inventory snapshot can neither cast nor undo wear by issuing a second cut. */
final class ActionBook {
    static final String PAPER="paper", ITEM="item", LIVING="living", BLOCK="block";
    static final String RETURN="return", REFUND="refund";
    static final class Action {
        final CompoundTag source;
        final String host;
        ActionSettings settings;
        ActionLinks.Link link;
        ActionPower.Supply supply;
        String payment;
        UUID recipient;
        boolean busy;

        Action(CompoundTag source,ActionSettings settings,String host) {
            this.source=source;
            this.settings=settings;
            this.host=host;
        }
        String key() { return source.getString("key_id"); }
        boolean piston() { return key().equals("piston:pull") || key().equals("piston:push"); }
        boolean pulls() { return key().equals("piston:pull") ^ settings.reverse(); }
        String title() {
            if (piston()) return (pulls() ? "回拉方块" : "推出方块")+(settings.reverse() ? " · 已反转" : "");
            String name=source.getString("display_label");
            return name.isBlank() ? source.getString("source_item_id") : name;
        }
    }

    private final Map<UUID,Action> actions=new LinkedHashMap<>();
    private final Map<UUID,Action> byOrigin=new HashMap<>();
    private final java.util.Set<UUID> spentOrigins=new java.util.HashSet<>();
    private final Map<UUID,LinkedHashSet<UUID>> pending=new HashMap<>();
    private final java.util.Set<UUID> brokenOrigins=new java.util.HashSet<>();
    private final Map<UUID,LinkedHashSet<UUID>> byTrigger=new HashMap<>();
    private final Map<GlobalPos,LinkedHashSet<UUID>> consumers=new HashMap<>();
    private final java.util.Set<GlobalPos> reserved=new java.util.HashSet<>();
    private final Runnable changed;
    ActionBook(Runnable changed) { this.changed=changed; }
    boolean waiting() { return !pending.isEmpty(); }
    List<UUID> pending(UUID key) {
        var ids=pending.get(key);
        return ids==null ? List.of() : List.copyOf(ids);
    }
    Action fromOrigin(UUID origin) { return byOrigin.get(origin); }
    boolean spent(UUID origin) { return spentOrigins.contains(origin); }
    void broken(UUID origin) {
        if (spentOrigins.remove(origin) || brokenOrigins.add(origin)) changed.run();
    }
    boolean brokenOrigin(UUID origin) { return brokenOrigins.contains(origin); }
    void consume(UUID id) {
        var a=find(id);
        if (a==null) return;
        var origin=ActionCustody.origin(a);
        if (origin!=null && !brokenOrigins.remove(origin)) spentOrigins.add(origin);
        remove(id);
    }
    private UUID destination(Action a) {
        return a.host.equals(RETURN) ? ActionCustody.origin(a) : a.host.equals(REFUND) ? a.recipient : null;
    }
    Action find(UUID id) { return actions.get(id); }
    boolean reserve(GlobalPos pos) { return reserved.add(pos); }
    void release(GlobalPos pos) { reserved.remove(pos); }
    int supplyCount(GlobalPos pos) {
        var ids=consumers.get(pos);
        return ids==null ? 0 : ids.size();
    }
    List<UUID> supplies(GlobalPos pos) {
        var ids=consumers.get(pos);
        return ids==null ? List.of() : List.copyOf(ids);
    }
    void supply(UUID id,ActionPower.Supply line) {
        var a=find(id);
        disconnect(id,a);
        a.supply=line;
        a.payment=null;
        indexSupply(id,a);
        changed.run();
    }
    void removed(GlobalPos pos) {
        for (var id:supplies(pos)) {
            var old=find(id).supply;
            supply(id,new ActionPower.Supply(UUID.randomUUID(),pos,old.face(),old.options(),true));
        }
    }
    private void disconnect(UUID id,Action a) {
        if (a.supply==null || a.supply.loose()) return;
        var pos=a.supply.machine();
        var ids=consumers.get(pos);
        if (ids!=null && ids.remove(id) && ids.isEmpty()) consumers.remove(pos);
    }
    private void indexSupply(UUID id,Action a) {
        if (a.supply!=null && !a.supply.loose() && !a.supply.removed())
            consumers.computeIfAbsent(a.supply.machine(),k->new LinkedHashSet<>()).add(id);
    }
    Action get(UUID id,String host) {
        var action=actions.get(id);
        return action!=null && action.host.equals(host) ? action : null;
    }
    UUID put(CompoundTag source,ActionSettings settings,String host) {
        return put(new Action(source,settings,host));
    }
    private UUID put(Action action) {
        var id=UUID.randomUUID();
        actions.put(id,action);
        index(id,action);
        changed.run();
        return id;
    }
    UUID transfer(UUID old,String from,String to) {
        var action=get(old,from);
        if (action==null || action.busy) return null;
        unlink(old,action);
        disconnect(old,action);
        actions.remove(old);
        // Unlink the old return queue before changing the identity it is indexed by.
        if ((to.equals(REFUND) || to.equals(PAPER)) && brokenOrigins.remove(ActionCustody.origin(action)))
            ActionCustody.clearOrigin(action);
        var current=new Action(action.source,action.settings,to);
        current.recipient=action.recipient;
        var next=put(current);
        if (action.supply!=null && !action.supply.loose()) {
            supply(next,action.supply.edit(action.supply.options()));
            find(next).payment=action.payment;
        }
        return next;
    }
    void remove(UUID id) {
        var a=actions.remove(id);
        if (a==null) return;
        unlink(id,a);
        disconnect(id,a);
        changed.run();
    }

    List<UUID> triggeredBy(UUID entity) {
        var ids=byTrigger.get(entity);
        return ids==null ? List.of() : List.copyOf(ids);
    }
    private void unlink(UUID id,Action a) {
        var dest=destination(a);
        byOrigin.remove(ActionCustody.origin(a),a);
        var queue=pending.get(dest);
        if (queue!=null && queue.remove(id) && queue.isEmpty()) pending.remove(dest);
        if (a.link==null || a.link.owner()==null) return;
        var ids=byTrigger.get(a.link.owner());
        if (ids!=null && ids.remove(id) && ids.isEmpty()) byTrigger.remove(a.link.owner());
    }
    private void index(UUID id,Action a) {
        var dest=destination(a);
        var origin=ActionCustody.origin(a);
        if (origin!=null) byOrigin.put(origin,a);
        if (dest!=null) pending.computeIfAbsent(dest,k->new LinkedHashSet<>()).add(id);
        if (a.link!=null && a.link.owner()!=null)
            byTrigger.computeIfAbsent(a.link.owner(),k->new LinkedHashSet<>()).add(id);
    }
    void connect(UUID id,ActionLinks.Link link) {
        var a=get(id,BLOCK);
        unlink(id,a);
        a.link=link;
        index(id,a);
        changed.run();
    }
    void dirty() { changed.run(); }

    CompoundTag write(CompoundTag tag) {
        var list=new ListTag();
        actions.forEach((id,action)->{
            var item=new CompoundTag();
            item.putUUID("id",id);
            item.putString("host",action.host);
            item.put("source",action.source.copy());
            item.putInt("settings",action.settings.bits());
            if (action.recipient!=null) item.putUUID("recipient",action.recipient);
            if (action.link!=null) item.put("connection",action.link.save());
            if (action.supply!=null) item.put("supply",action.supply.save());
            list.add(item);
        });
        tag.put("actions",list);
        var lost=new ListTag();
        for (var id:brokenOrigins) lost.add(net.minecraft.nbt.NbtUtils.createUUID(id));
        tag.put("brokenOrigins",lost);
        var spent=new ListTag();
        for (var id:spentOrigins) spent.add(net.minecraft.nbt.NbtUtils.createUUID(id));
        tag.put("spentOrigins",spent);
        return tag;
    }
    void read(CompoundTag tag) {
        for (var spent:tag.getList("spentOrigins",Tag.TAG_INT_ARRAY))
            if (((net.minecraft.nbt.IntArrayTag)spent).size()==4) spentOrigins.add(net.minecraft.nbt.NbtUtils.loadUUID(spent));
        for (var lost:tag.getList("brokenOrigins",Tag.TAG_INT_ARRAY))
            if (((net.minecraft.nbt.IntArrayTag)lost).size()==4) brokenOrigins.add(net.minecraft.nbt.NbtUtils.loadUUID(lost));
        var list=tag.getList("actions",Tag.TAG_COMPOUND);
        for (int i=0;i<list.size();i++) {
            var item=list.getCompound(i);
            if (!item.hasUUID("id")) continue;
            var action=new Action(item.getCompound("source"),new ActionSettings(item.getInt("settings")),item.getString("host"));
            if (!action.settings.valid(action.piston())) continue;
            var id=item.getUUID("id");
            if (item.hasUUID("recipient")) action.recipient=item.getUUID("recipient");
            if (action.host.equals(BLOCK) && item.contains("connection",Tag.TAG_COMPOUND))
                action.link=ActionLinks.Link.read(item.getCompound("connection"));
            if (item.contains("supply",Tag.TAG_COMPOUND))
                action.supply=ActionPower.Supply.read(item.getCompound("supply"));
            if (actions.putIfAbsent(id,action)==null) {
                index(id,action);
                indexSupply(id,action);
            }
        }
    }
}
