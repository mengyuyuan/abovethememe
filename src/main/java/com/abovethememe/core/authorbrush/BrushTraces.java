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

    public record Mark(RealityLogEntry.ClientView entry, BlockPos pos, int body) {
        public Mark(RealityLogEntry.ClientView entry,BlockPos pos) { this(entry,pos,-1); }
        public int id() { return entry.id(); }
        public int saved() { return entry.saved(); }
        public int count() { return entry.count(); }
    }

    public static String name(Entity e) {
        if(e==null) return "";
        if(e instanceof Player || e.hasCustomName()) return e.getName().getString();
        var type=BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return type==null ? e.getName().getString() : "entity."+type.toString().replace(':','.');
    }

    static String cause(net.minecraft.world.damagesource.DamageSource source) {
        String kind=source.getMsgId();
        Entity direct=source.getDirectEntity();
        if(direct==null || !("explosion".equals(kind) || "explosion.player".equals(kind))) return kind;
        var id=BuiltInRegistries.ENTITY_TYPE.getKey(direct.getType());
        if(id==null) return kind;
        return switch(id.toString()) {
            case "minecraft:tnt","minecraft:tnt_minecart","minecraft:creeper","minecraft:end_crystal",
                    "minecraft:fireball","minecraft:wither_skull" -> "blast."+id.getPath();
            default -> kind;
        };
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
            case SPAWN, ENTITY, TERRAIN -> 2;
            case STORY -> e.meta().getBoolean("trade") || InkGrudge.memory(e)?2:-1;
            default -> -1;
        };
    }

    // The journal and the words at the scene must tell the same story, even from another dimension.
    static RealityLogEntry.ClientView view(RealityLogEntry e) {
        if(e.redacted()) return new RealityLogEntry.ClientView(e.id(),e.category().name(),e.timestamp(),
                e.text(),e.locked(),true);
        CompoundTag meta=e.meta();
        String who=meta.getString("inkSubject"),what=meta.getString("inkObject"),detail=meta.getString("inkDetail");
        int amount=0,saved=0;
        switch(e.category()) {
            case EXPLOSION -> {
                amount=meta.getInt("blockCount");
                saved=BlastHistory.remaining(e);
                if (meta.getBoolean("sneezed")) detail="sneeze";
                else if (meta.contains("street")) detail="street#"+meta.getInt("street");
                else if (meta.getBoolean("mended")) detail="mended";
            }
            case DAMAGE -> {
                amount=Math.round(meta.getFloat("damageAmount")*10);
                if ("healed".equals(meta.getString("inkResult"))) {
                    detail="healed";
                    amount=Math.round(meta.getFloat("inkHealed")*10);
                }
            }
            case ANOMALY -> amount=meta.getInt("progress");
            case TERRAIN -> amount=meta.getList("terrain",Tag.TAG_COMPOUND).size();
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
        return new RealityLogEntry.ClientView(e.id(),e.category().name(),e.timestamp(),e.text(),e.locked(),false,
                who,what,detail,amount,saved);
    }

    // Living events can trail their actual subject while it is still at the scene.
    // Never attach a historical death to a respawned player, or a group to a single lookalike.
    private static int body(ServerPlayer p,RealityLogEntry e) {
        if(e.entityUuids().isEmpty() || e.meta().contains("lifeEnded")) return -1;
        switch(e.category()) {
            case DAMAGE, ANOMALY, TARGET, ENTITY -> { }
            case SPAWN -> { if(e.entityUuids().size()!=1) return -1; }
            default -> { return -1; }
        }
        var entity=p.serverLevel().getEntity(e.entityUuids().get(0));
        return entity instanceof net.minecraft.world.entity.LivingEntity target && target!=p && target.isAlive()
                && target.blockPosition().distSqr(e.originPos())<=64 && !target.isInvisibleTo(p)
                && p.hasLineOfSight(target) ? target.getId() : -1;
    }

    public static void update(ServerPlayer p) {
        if(p.connection==null) return;
        if(!held(p)) {
            LiveScene.tellChases(p,false);
            if(SENT.remove(p)!=null) ModNetwork.sendToPlayer(p,new BrushTraces("",List.of()));
            return;
        }
        if(SENT.containsKey(p) && (p.tickCount+p.getId())%10!=0) return;
        String dim=p.serverLevel().dimension().location().toString();
        var visible=new ArrayList<Mark>();
        boolean observe=RealityLogRewriter.canObserve(p.serverLevel().getServer(),p,false);
        LiveScene.tellChases(p,observe);
        if(observe) {
            var at=p.blockPosition();
            var pinned=new java.util.HashSet<Integer>();
            for (var e:InkArchive.pinned(p.serverLevel(),at,RANGE,LIMIT/4)) {
                if (e.locked() || !InkArchive.visible(p,e)) continue;
                pinned.add(e.id());
                visible.add(new Mark(e.toClientView(),InkArchive.point(e,at).immutable(),body(p,e)));
            }
            var merged=new java.util.TreeMap<Integer,RealityLogEntry>();
            for (var e:InkArchive.near(p.serverLevel(),at,RANGE,144)) merged.put(e.id(),e);
            for (var e:RealityLogLedger.getEntriesSnapshot()) merged.put(e.id(),e);
            var history=new ArrayList<>(merged.values());
            for(int rank=0;rank<3;rank++) {
                for(int i=history.size()-1;i>=0 && visible.size()<LIMIT;i--) {
                    var e=history.get(i);
                    if(pinned.contains(e.id()) || e.redacted() || priority(e)!=rank || !dim.equals(e.dimensionId()) || !InkArchive.visible(p,e)) continue;
                    var point=InkArchive.point(e,at);
                    if(point.distSqr(at)<=RANGE*RANGE) visible.add(new Mark(e.toClientView(),point.immutable(),body(p,e)));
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
            out.writeInt(mark.body);
        }
    }

    public static BrushTraces decode(FriendlyByteBuf in) {
        var dimension=in.readUtf(192);
        int n=in.readUnsignedByte();
        if(n>LIMIT) throw new IllegalArgumentException("Too many records");
        var list=new ArrayList<Mark>(n);
        for(int i=0;i<n;i++) list.add(new Mark(RealityLogEntry.ClientView.read(in),BlockPos.of(in.readLong()),in.readInt()));
        return new BrushTraces(dimension,List.copyOf(list));
    }
}
