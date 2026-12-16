package com.abovethememe.photo;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;

/** Reliable, ordered, budgeted transmission only to current viewers. Eviction is explicit so
 * opening a fifth photo and then returning to the first always restarts its transfer. */
final class AvatarLink {
    private static final int PART=24000;
    private record Part(UUID id,String model,String clip,byte[] bytes) {}
    private static final class Transfer {
        final Deque<Part> queue=new ArrayDeque<>();
        final Map<UUID,Integer> seen=new LinkedHashMap<>(8,.75f,true);
        final Map<UUID,Set<String>> sent=new HashMap<>();
        int offset;
        void offer(UUID id,String model,String clip,byte[] bytes) {
            if (bytes.length==0 || !sent.computeIfAbsent(id,k->new HashSet<>()).add(model+clip)) return;
            queue.addLast(new Part(id,model,clip,bytes));
        }
        void drop(ServerPlayer p,UUID id) {
            sent.remove(id);
            seen.remove(id);
            if (!queue.isEmpty() && queue.getFirst().id.equals(id)) offset=0;
            queue.removeIf(part->part.id.equals(id));
            var n=new CompoundTag();
            n.putUUID("Id",id);
            PhotoActions.send(p,"avatarDrop",n);
        }
    }
    private static final Map<ServerPlayer,Transfer> connections=new WeakHashMap<>();
    static void forget(ServerPlayer p) { connections.remove(p); }
    static void clear() { connections.clear(); }
    static void show(ServerPlayer p,Photo f) {
        if (f.avatarBytes==0) return;
        var q=connections.computeIfAbsent(p,k->new Transfer());
        Integer size=q.seen.get(f.id);
        if (size!=null && size==f.avatarBytes) return;
        if (size==null && q.seen.size()>=4) q.drop(p,q.seen.keySet().iterator().next());
        q.seen.put(f.id,f.avatarBytes);
        var library=f.data.getCompound(AvatarData.KEY);
        for (String id:library.getAllKeys()) {
            var group=library.getCompound(id);
            var clips=group.getCompound("Clips");
            q.offer(f.id,id,"",group.getByteArray("Mesh"));
            for (String clip:clips.getAllKeys()) q.offer(f.id,id,clip,clips.getByteArray(clip));
        }
    }
    static void tick(ServerPlayer player) {
        var q=connections.get(player);
        if (q==null) return;
        for (int n=0;n<8 && !q.queue.isEmpty();n++) {
            var part=q.queue.getFirst();
            var packet=new CompoundTag();
            packet.putUUID("Id",part.id);
            packet.putString("Rig",part.model);
            packet.putString("Clip",part.clip);
            packet.putInt("Offset",q.offset);
            int end=Math.min(q.offset+PART,part.bytes.length);
            packet.putByteArray("Bytes",Arrays.copyOfRange(part.bytes,q.offset,end));
            q.offset=end;
            if (end==part.bytes.length) {
                packet.putBoolean("End",true);
                q.queue.removeFirst();
                q.offset=0;
            }
            PhotoActions.send(player,"avatarPart",packet);
        }
    }
}
