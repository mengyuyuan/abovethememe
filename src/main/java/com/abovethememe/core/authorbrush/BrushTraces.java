package com.abovethememe.core.authorbrush;

import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.PacketWireUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** A bounded view of the existing ledger. Never sends restoration NBT, inventories or UUID lists. */
public record BrushTraces(String dimension,List<Mark> marks) {
    public static final int RANGE=48;
    private static final int LIMIT=36;
    private static final Map<ServerPlayer,BrushTraces> SENT=new WeakHashMap<>();

    public record Mark(RealityLogEntry.ClientView entry,BlockPos pos,String subject,String object,
                       String detail,int count,int saved) {
        public int id() { return entry.id(); }
    }

    public static String name(Entity e) {
        if(e==null) return "";
        if(e instanceof Player || e.hasCustomName()) return e.getName().getString();
        var type=BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return type==null ? e.getName().getString() : "entity."+type.toString().replace(':','.');
    }

    static void describe(CompoundTag data,Entity subject,Entity object,String detail) {
        data.putString("inkSubject",name(subject));
        data.putString("inkObject",name(object));
        data.putString("inkDetail",detail);
    }

    public static boolean held(Player player) {
        return player.getMainHandItem().getItem() instanceof AuthorBrushItem
                || player.getOffhandItem().getItem() instanceof AuthorBrushItem;
    }

    private static int priority(RealityLogEntry e) {
        return switch(e.category()) {
            case EXPLOSION, DEATH -> 0;
            case DAMAGE, ITEM, TARGET, ANOMALY -> 1;
            case SPAWN, ENTITY -> 2;
            default -> -1;
        };
    }

    private static Mark mark(RealityLogEntry e) {
        CompoundTag meta=e.meta();
        String who=meta.getString("inkSubject"),what=meta.getString("inkObject"),detail=meta.getString("inkDetail");
        int amount=0,saved=0;
        switch(e.category()) {
            case EXPLOSION -> {
                amount=meta.getInt("blockCount");
                saved=meta.getList("explosionBlocks",Tag.TAG_COMPOUND).size();
            }
            case DAMAGE -> {
                amount=Math.round(meta.getFloat("damageAmount")*10);
                if ("healed".equals(meta.getString("inkResult"))) detail="healed";
            }
            case ANOMALY -> amount=meta.getInt("progress");
            case ITEM -> {
                amount=meta.getInt("itemCount");
                what=meta.getString("itemId");
            }
            case SPAWN -> {
                amount=e.entityUuids().size();
                who=meta.getString("entityType");
            }
            default -> {}
        }
        return new Mark(e.toClientView(),e.originPos().immutable(),who,what,detail,amount,saved);
    }

    public static void update(ServerPlayer p) {
        if(p.connection==null) return;
        if(!held(p)) {
            if(SENT.remove(p)!=null) ModNetwork.sendToPlayer(p,new BrushTraces("",List.of()));
            return;
        }
        if(SENT.containsKey(p) && (p.tickCount+p.getId())%10!=0) return;
        String dim=p.serverLevel().dimension().location().toString();
        var visible=new ArrayList<Mark>();
        if(RealityLogRewriter.canObserve(p.serverLevel().getServer(),p,false)) {
            var history=RealityLogLedger.getEntriesSnapshot();
            var at=p.blockPosition();
            for(int rank=0;rank<3;rank++) {
                for(int i=history.size()-1;i>=0 && visible.size()<LIMIT;i--) {
                    var e=history.get(i);
                    if(e.redacted() || priority(e)!=rank || !dim.equals(e.dimensionId())) continue;
                    if(e.originPos().distSqr(at)<=RANGE*RANGE) visible.add(mark(e));
                }
            }
        }
        var snapshot=new BrushTraces(dim,List.copyOf(visible));
        if(!snapshot.equals(SENT.get(p))) {
            SENT.put(p,snapshot);
            ModNetwork.sendToPlayer(p,snapshot);
        }
    }

    public static void invalidate(ServerPlayer player) { SENT.remove(player); }

    public static void encode(BrushTraces snapshot,FriendlyByteBuf out) {
        out.writeUtf(PacketWireUtil.clampUtf(snapshot.dimension,192),192);
        if(snapshot.marks.size()>LIMIT) throw new IllegalArgumentException("Too many records");
        out.writeByte(snapshot.marks.size());
        for(Mark mark:snapshot.marks) {
            mark.entry.write(out);
            out.writeLong(mark.pos.asLong());
            out.writeUtf(PacketWireUtil.clampUtf(mark.subject,128),128);
            out.writeUtf(PacketWireUtil.clampUtf(mark.object,128),128);
            out.writeUtf(PacketWireUtil.clampUtf(mark.detail,128),128);
            out.writeVarInt(mark.count);
            out.writeVarInt(mark.saved);
        }
    }

    public static BrushTraces decode(FriendlyByteBuf in) {
        var dimension=in.readUtf(192);
        int n=in.readUnsignedByte();
        if(n>LIMIT) throw new IllegalArgumentException("Too many records");
        var list=new ArrayList<Mark>(n);
        for(int i=0;i<n;i++) list.add(new Mark(RealityLogEntry.ClientView.read(in),BlockPos.of(in.readLong()),
                in.readUtf(128),in.readUtf(128),in.readUtf(128),in.readVarInt(),in.readVarInt()));
        return new BrushTraces(dimension,List.copyOf(list));
    }
}
