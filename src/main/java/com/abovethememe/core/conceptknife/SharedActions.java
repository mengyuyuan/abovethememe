package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ActionBook.Action;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A site's own trigger can move while all sites keep spending the same action. */
final class SharedActions implements RuleLayer {
    static final String PREFIX="share:";
    private static final String ROOT="abovethememe:shared_action";
    @Override public String prefix() { return PREFIX; }

    static GlobalPos address(ServerLevel level,BlockPos base) {
        return GlobalPos.of(level.dimension(),base.immutable());
    }
    static GlobalPos address(Focus f) {
        return address(f.level(),ActionSites.base(f.level(),f.pos()));
    }

    static final class Group {
        final Map<GlobalPos,UUID> sites=new LinkedHashMap<>();
        final LinkedHashSet<UUID> wires=new LinkedHashSet<>();
        int revision;
        int size() { return Math.max(1,sites.size()); }
        // Unedited saves from 0.17.1 have only a site in the dimension data.
        UUID end(UUID root,GlobalPos address) { return sites.isEmpty() ? root : sites.get(address); }
    }

    /** This index contains addresses and trigger links only. The root owns all gameplay state. */
    static final class Index {
        private final Map<UUID,Action> owners=new HashMap<>();
        private final Map<UUID,ActionLinks.Link> links=new HashMap<>();
        private final Map<UUID,LinkedHashSet<UUID>> byTrigger=new HashMap<>();

        Action owner(ActionBook book,UUID end) {
            var a=owners.get(end);
            if (a!=null) return a;
            var old=book.get(end,ActionBook.BLOCK);
            return old!=null && old.group.sites.isEmpty() ? old : null;
        }
        ActionLinks.Link link(UUID end) { return links.get(end); }
        List<UUID> triggeredBy(UUID entity) {
            var ids=byTrigger.get(entity);
            return ids==null ? List.of() : List.copyOf(ids);
        }
        void connect(UUID end,ActionLinks.Link link) {
            var old=links.remove(end);
            if (old!=null && old.owner()!=null) {
                var ids=byTrigger.get(old.owner());
                if (ids!=null && ids.remove(end) && ids.isEmpty()) byTrigger.remove(old.owner());
            }
            if (link==null) return;
            links.put(end,link);
            if (link.owner()!=null) byTrigger.computeIfAbsent(link.owner(),key->new LinkedHashSet<>()).add(end);
        }

        void add(UUID root,Action a,GlobalPos address) {
            var group=a.group;
            if (group.sites.containsKey(address)) return;
            var end=group.sites.isEmpty() ? root : UUID.randomUUID();
            group.sites.put(address,end);
            owners.put(end,a);
            group.revision++;
        }
        void remove(Action a,GlobalPos address) {
            var end=a.group.sites.remove(address);
            if (end==null) return;
            connect(end,null);
            owners.remove(end);
            a.group.revision++;
        }
        void clear(UUID root,Action a) {
            if (a.group.sites.isEmpty()) connect(root,null);
            for (var end:a.group.sites.values()) {
                connect(end,null);
                owners.remove(end);
            }
        }

        void save(UUID root,Action a,CompoundTag item) {
            var sites=new ListTag();
            a.group.sites.forEach((address,end)->{
                var row=new CompoundTag();
                row.putString("world",address.dimension().location().toString());
                row.putLong("pos",address.pos().asLong());
                row.putUUID("end",end);
                var link=links.get(end);
                if (link!=null) row.put("connection",link.save());
                sites.add(row);
            });
            if (!sites.isEmpty()) item.put("ends",sites);
            else if (links.containsKey(root)) item.put("connection",links.get(root).save());
            var wires=new ListTag();
            for (var token:a.group.wires) wires.add(net.minecraft.nbt.NbtUtils.createUUID(token));
            if (!wires.isEmpty()) item.put("wires",wires);
            item.putInt("revision",a.group.revision);
        }
        void load(UUID root,Action a,CompoundTag item) {
            var sites=item.getList("ends",Tag.TAG_COMPOUND);
            for (int i=0;i<sites.size();i++) {
                var row=sites.getCompound(i);
                var world=ResourceLocation.tryParse(row.getString("world"));
                if (world==null || !row.hasUUID("end") || !row.contains("pos",Tag.TAG_LONG)) continue;
                var end=row.getUUID("end");
                var address=GlobalPos.of(ResourceKey.create(Registries.DIMENSION,world),BlockPos.of(row.getLong("pos")));
                if (owners.containsKey(end) || a.group.sites.putIfAbsent(address,end)!=null) continue;
                owners.put(end,a);
                if (row.contains("connection")) connect(end,ActionLinks.Link.read(row.getCompound("connection")));
            }
            if (a.group.sites.isEmpty() && item.contains("connection")) {
                var old=ActionLinks.Link.read(item.getCompound("connection"));
                if (old!=null) {
                    add(root,a,GlobalPos.of(old.dimension(),old.pos()));
                    connect(root,old);
                }
            }
            for (var wire:item.getList("wires",Tag.TAG_INT_ARRAY))
                if (((net.minecraft.nbt.IntArrayTag)wire).size()==4) a.group.wires.add(net.minecraft.nbt.NbtUtils.loadUUID(wire));
            a.group.revision=item.getInt("revision");
        }
    }

    static UUID end(Focus f) {
        var id=ActionSites.at(f.level(),f.pos());
        if (id==null) return null;
        var a=ActionRoutes.book(f.level()).get(id,ActionBook.BLOCK);
        return a==null ? null : a.group.end(id,address(f));
    }
    private static String key(Action a,UUID end) { return end+"/"+a.group.revision; }

    @Override public void list(Focus f,List<TraitEntry> rows) {
        if (!f.block()) return;
        var end=end(f);
        if (end==null) return;
        var a=ActionRoutes.book(f.level()).atEnd(end);
        if (a==null) return;
        String detail="当前 "+a.group.size()+" 处共用一份能力、余量和冷却。每处单独选择触发者和贴纸面。";
        row(rows,"add/"+key(a,end),"[共享连接] 再接一处 · "+a.title(),
                detail+"\n原处继续工作。把连接纸贴给另一扇门或其他方块。");
        if (a.group.size()>1)
            row(rows,"move/"+key(a,end),"[只撤本端] "+a.title(),detail+"\n此处断开，其他端继续工作。连接纸可以贴到别处。");
    }

    @Override public ItemStack cut(Focus f,String request) {
        if (!f.block()) return ItemStack.EMPTY;
        var id=ActionSites.at(f.level(),f.pos());
        var book=ActionRoutes.book(f.level());
        var a=book.get(id,ActionBook.BLOCK);
        if (a==null || a.busy) return ItemStack.EMPTY;
        var where=address(f);
        var end=a.group.end(id,where);
        if (end==null) return ItemStack.EMPTY;
        var key=key(a,end);
        boolean move=request.equals("move/"+key);
        if (move ? a.group.size()<2 : !request.equals("add/"+key)) return ItemStack.EMPTY;
        book.ends.add(id,a,where);
        if (move) {
            book.ends.remove(a,where);
            ActionSites.detach(f.level(),f.pos());
        }
        var token=UUID.randomUUID();
        a.group.wires.add(token);
        a.group.revision++;
        book.dirty();
        var paper=ConceptRules.paper(PREFIX+token,"[共享连接] "+a.title(),
                "右键另一处方块。共用同一份能力和冷却。取走能力本身后连接失效。");
        ConceptRules.write(paper).putUUID(ROOT,id);
        return paper;
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        if (!f.block() || f.level().getBlockState(f.pos()).isAir() || ActionSites.at(f.level(),f.pos())!=null) return false;
        var tag=ConceptRules.data(paper);
        if (tag==null || !tag.hasUUID(ROOT)) return false;
        var id=tag.getUUID(ROOT);
        var book=ActionRoutes.book(f.level());
        var a=book.get(id,ActionBook.BLOCK);
        if (a==null || a.busy || a.group.sites.isEmpty() || a.group.sites.containsKey(address(f))) return false;
        UUID token;
        try { token=UUID.fromString(key); }
        catch (IllegalArgumentException bad) { return false; }
        if (!a.group.wires.remove(token)) return false;
        ActionSites.attach(f,id);
        return true;
    }
}
