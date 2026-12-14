package com.abovethememe.core.conceptknife;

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
    static final class Action {
        final CompoundTag source;
        final String host;
        ActionSettings settings;
        ActionLinks.Link link;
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
    private final Map<UUID,LinkedHashSet<UUID>> byTrigger=new HashMap<>();
    private final Runnable changed;
    ActionBook(Runnable changed) { this.changed=changed; }
    Action get(UUID id,String host) {
        var action=actions.get(id);
        return action!=null && action.host.equals(host) ? action : null;
    }
    UUID put(CompoundTag source,ActionSettings settings,String host) {
        var id=UUID.randomUUID();
        actions.put(id,new Action(source,settings,host));
        changed.run();
        return id;
    }
    UUID transfer(UUID old,String from,String to) {
        var action=get(old,from);
        if (action==null || action.busy) return null;
        unlink(old,action);
        actions.remove(old);
        return put(action.source,action.settings,to);
    }
    void remove(UUID id) {
        var a=actions.remove(id);
        if (a==null) return;
        unlink(id,a);
        changed.run();
    }

    List<UUID> triggeredBy(UUID entity) {
        var ids=byTrigger.get(entity);
        return ids==null ? List.of() : List.copyOf(ids);
    }
    private void unlink(UUID id,Action a) {
        if (a.link==null || a.link.owner()==null) return;
        var ids=byTrigger.get(a.link.owner());
        if (ids!=null && ids.remove(id) && ids.isEmpty()) byTrigger.remove(a.link.owner());
    }
    private void index(UUID id,Action a) {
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
            if (action.link!=null) item.put("connection",action.link.save());
            list.add(item);
        });
        tag.put("actions",list);
        return tag;
    }
    void read(CompoundTag tag) {
        var list=tag.getList("actions",Tag.TAG_COMPOUND);
        for (int i=0;i<list.size();i++) {
            var item=list.getCompound(i);
            if (!item.hasUUID("id")) continue;
            var action=new Action(item.getCompound("source"),new ActionSettings(item.getInt("settings")),item.getString("host"));
            if (!action.settings.valid(action.piston())) continue;
            var id=item.getUUID("id");
            if (action.host.equals(BLOCK) && item.contains("connection",Tag.TAG_COMPOUND))
                action.link=ActionLinks.Link.read(item.getCompound("connection"));
            if (actions.putIfAbsent(id,action)==null) index(id,action);
        }
    }
}
