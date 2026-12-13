package com.abovethememe.core.anomaly;

import com.abovethememe.core.anomaly.Loan.Power;
import com.abovethememe.core.bitter.GriefRules;
import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.item.ContainmentBoxItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** One experiment per pair of unique seals. Only the established links survive restart.
 * Resolve both original frames in loaded chunks before any output, without a chunk ticket. */
public final class SealLab {
    private SealLab() {}

    public enum Pair {
        MIRROR(Power.JUDGE,Power.COPY,"择恶与拟态"),
        TRACK(Power.RIDE,Power.FLAT,"迁徙与夹层"),
        HEART(Power.ROOT,Power.PULSE,"根系与积拍");
        final Power a,b;
        final String title,key;
        Pair(Power a,Power b,String title) {
            this.a=a;
            this.b=b;
            this.title=title;
            this.key="trial_"+a.seal;
        }
        static Pair of(Power p) {
            for (var pair:values()) if (pair.a==p || pair.b==p) return pair;
            return null;
        }
    }

    private record Selection(UUID frame,UUID origin,long expires) {}
    private static final Map<ServerPlayer,Selection> FIRST=new WeakHashMap<>();
    private static final String TOSS="abovethememe:trial_owner";

    private static Power power(ItemFrame frame) {
        ItemStack box=frame.getItem();
        return box.getCount()==1 && box.getItem() instanceof ContainmentBoxItem && Loan.lent(box)
                ? Loan.find(ContainmentBoxItem.getSealedType(box)) : null;
    }

    private static boolean usable(ServerPlayer actor,ItemFrame frame) {
        return frame.level()==actor.level() && frame.isAlive() && !frame.isInvisible() && actor.mayBuild()
                && actor.serverLevel().mayInteract(actor,frame.blockPosition())
                && !actor.isSpectator() && actor.isAlive() && actor.hasLineOfSight(frame)
                && !Loan.foreign(actor.serverLevel(),frame.getItem());
    }

    public static boolean gesture(net.minecraft.world.entity.player.Player player,ItemFrame frame) {
        return player.isShiftKeyDown() && ConceptSight.canSee(player) && power(frame)!=null
                && (player.getMainHandItem().is(Items.COPPER_INGOT) || player.getMainHandItem().isEmpty());
    }

    /** Copper selects a pair, empty hand recalls just this loan, never releases the seal. */
    public static boolean interact(ServerPlayer actor,ItemFrame frame) {
        if (!gesture(actor,frame) || !usable(actor,frame) || actor.distanceToSqr(frame)>36) return false;
        var sl=actor.serverLevel();
        var book=Loan.Ledger.get(sl);
        var p=power(frame);
        var pair=Pair.of(p);
        var first=FIRST.remove(actor);
        long now=sl.getGameTime();
        if (actor.getMainHandItem().isEmpty()) {
            ItemStack original=frame.getItem();
            Loan.recall(sl,original);
            if (Loan.lent(original)) return false;
            // Force the synchronized frame item to become dirty after in-place token removal.
            frame.setItem(ItemStack.EMPTY,false);
            frame.setItem(original.copy());
            Reliquary.update(frame);
            tell(actor,"已收回"+p.name+"，封印仍在。");
            return true;
        }
        var old=book.live.getCompound(pair.key);
        if (matches(old,p,frame)) {
            close(book,p);
            tell(actor,"交叉实验已关闭，两份借印仍可单独使用。");
            return true;
        }
        if (first==null || first.expires<now || first.frame.equals(frame.getUUID())) {
            FIRST.put(actor,new Selection(frame.getUUID(),Loan.origin(frame.getItem()),now+200));
            tell(actor,"选中"+p.name+"，十秒内用铜锭点选另一只原盒。空手潜行右键可召回。");
            return true;
        }
        if (!(sl.getEntity(first.frame) instanceof ItemFrame other) || !usable(actor,other)
                || !first.origin.equals(Loan.origin(other.getItem()))
                || power(other)!=(p==pair.a?pair.b:pair.a) || other.distanceToSqr(frame)>64
                || other.getUUID().equals(frame.getUUID())) {
            tell(actor,"配对中断。请检查两只原盒、视线和八格间距。");
            return false;
        }
        var link=new CompoundTag();
        for (var end:new ItemFrame[]{frame,other}) {
            Power slot=power(end);
            link.putUUID(slot.seal,end.getUUID());
            link.putUUID("source_"+slot.seal,Loan.origin(end.getItem()));
            // Recall authority outlives the experiment, including after one half is returned.
            var seat=new CompoundTag();
            seat.putUUID("frame",end.getUUID());
            seat.putLong("at",end.blockPosition().asLong());
            seat.putString("world",sl.dimension().location().toString());
            book.live.put(SEAT+slot.seal,seat);
        }
        link.putUUID("session",UUID.randomUUID());
        link.putString("world",sl.dimension().location().toString());
        link.putLong("ready",now+12);
        link.putLong("warning",now+6);
        if (pair==Pair.HEART) silence(book);
        book.live.put(pair.key,link);
        book.setDirty();
        for (var end:new ItemFrame[]{frame,other}) {
            sl.playSound(null,end.blockPosition(),SoundEvents.CHAIN_HIT,SoundSource.BLOCKS,.65f,.74f);
            Reliquary.update(end);
        }
        tell(actor,"已开启"+pair.title+"。实验范围为两盒各十四格内，再点任一盒关闭。");
        return true;
    }

    private static void tell(ServerPlayer actor,String text) {
        ConceptSight.tell(actor,Component.literal(text),true);
    }

    static void close(Loan.Ledger book,Power p) {
        var pair=Pair.of(p);
        if (pair!=null && book.live.contains(pair.key)) {
            if (pair==Pair.HEART) silence(book);
            book.live.remove(pair.key);
            book.setDirty();
        }
    }

    private static final String SEAT="frame_seat_";

    static void unseat(Loan.Ledger book,Power p) {
        if (book.live.contains(SEAT+p.seal)) {
            book.live.remove(SEAT+p.seal);
            book.setDirty();
        }
    }

    /** Retain the reference while its chunk is unloaded. Once the frame is
     * emptied, the genuine box must be able to travel without a chunk ticket. */
    private static boolean occupied(MinecraftServer server,Loan.Ledger book,Power p,ItemStack box) {
        var seat=book.live.getCompound(SEAT+p.seal);
        if (!seat.hasUUID("frame")) return false;
        for (var level:server.getAllLevels()) {
            if (!seat.getString("world").equals(level.dimension().location().toString())) continue;
            var entity=level.getEntity(seat.getUUID("frame"));
            if (entity==null && !level.isPositionEntityTicking(BlockPos.of(seat.getLong("at")))) return true;
            if (entity instanceof ItemFrame frame && frame.isAlive() && power(frame)==p)
                return frame.getItem()!=box;
            unseat(book,p);
            return false;
        }
        return true;
    }

    static boolean otherBox(ServerLevel sl,Power p,ItemStack box) {
        return occupied(sl.getServer(),Loan.Ledger.get(sl),p,box);
    }

    static boolean mirrored(ServerLevel sl,ItemEntity item) {
        return resolve(sl,Pair.MIRROR,item)!=null;
    }

    private static boolean matches(CompoundTag link,Power p,ItemFrame frame) {
        return link.hasUUID(p.seal) && frame.getUUID().equals(link.getUUID(p.seal))
                && link.hasUUID("source_"+p.seal)
                && link.getUUID("source_"+p.seal).equals(Loan.origin(frame.getItem()));
    }

    private static ItemFrame endpoint(ServerLevel sl,CompoundTag link,Power p) {
        if (!link.hasUUID(p.seal) || !(sl.getEntity(link.getUUID(p.seal)) instanceof ItemFrame frame)
                || !frame.isAlive() || !sl.hasChunkAt(frame.blockPosition()) || power(frame)!=p
                || !matches(link,p,frame) || Loan.foreign(sl,frame.getItem())) return null;
        return frame;
    }

    private static CompoundTag resolve(ServerLevel sl,Pair pair,Entity host) {
        var book=Loan.Ledger.get(sl);
        if (!book.live.contains(pair.key)) return null;
        var link=book.live.getCompound(pair.key);
        if (!link.getString("world").equals(sl.dimension().location().toString())) return null;
        var left=endpoint(sl,link,pair.a);
        var right=endpoint(sl,link,pair.b);
        if (left==null || right==null || left.distanceToSqr(right)>64) return null;
        if (host!=null && (host.level()!=sl || host.distanceToSqr(left)>196 || host.distanceToSqr(right)>196
                || sl.getGameTime()<link.getLong("ready"))) return null;
        return link;
    }

    static int signal(ItemFrame frame) {
        if (!(frame.level() instanceof ServerLevel sl)) return 0;
        var p=power(frame);
        var pair=Pair.of(p);
        if (pair==null) return 0;
        var link=resolve(sl,pair,null);
        if (link==null || !matches(link,p,frame)) return 0;
        if (link.getLong("leak")>sl.getGameTime()) return 5;
        if (link.getLong("warning")>sl.getGameTime()) return 3;
        return link.getLong("output")>sl.getGameTime()?7:0;
    }

    static void pulse(ServerLevel sl,CompoundTag link) {
        long until=sl.getGameTime()+5;
        if (link.getLong("output")>sl.getGameTime()) return;
        link.putLong("output",until);
        Loan.Ledger.get(sl).setDirty();
    }

    public static void thrown(ItemEntity item,LivingEntity owner) {
        if (Loan.has(item.getItem(),Power.COPY)) item.getPersistentData().putUUID(TOSS,owner.getUUID());
    }

    /** Only the render id is borrowed. No stack data, equipment or responsibility changes hands. */
    static LivingEntity face(ServerLevel sl,ItemEntity item,LivingEntity nearest) {
        var link=resolve(sl,Pair.MIRROR,item);
        if (link==null || (sl.getGameTime()-link.getLong("ready"))%80>=40) return nearest;
        var data=item.getPersistentData();
        var owner=data.hasUUID(TOSS)?sl.getEntity(data.getUUID(TOSS)):null;
        var model=sl.getEntitiesOfClass(LivingEntity.class,item.getBoundingBox().inflate(12),
                e->e!=owner && !e.getMainHandItem().isEmpty() && Reliquary.visible(item,e)
                        && (owner==null || owner.getTeam()==null || owner.isAlliedTo(e)))
                .stream().min(Comparator.comparingDouble(e->e.distanceToSqr(item))).orElse(null);
        if (model==null) return nearest;
        if (link.getLong("mirrorNext")<=sl.getGameTime()) {
            link.putLong("mirrorNext",sl.getGameTime()+60);
            pulse(sl,link);
            var real=Reliquary.worst(item);
            for (var viewer:sl.players()) if (viewer.distanceToSqr(item)<=144 && ConceptSight.canSee(viewer)) {
                tell(viewer,"拟态取自"+model.getName().getString()+"，择恶追踪"
                        +(real==null?"无人":real.getName().getString())+"。");
            }
        }
        return model;
    }

    static CompoundTag track(ServerLevel sl,LivingEntity host) { return resolve(sl,Pair.TRACK,host); }

    private static boolean paired(ServerLevel sl,LivingEntity host) {
        if (Loan.body(sl,host,Power.ROOT) && Loan.body(sl,host,Power.PULSE)) return true;
        return together(sl,host.getMainHandItem()) || together(sl,host.getOffhandItem());
    }
    private static boolean together(ServerLevel sl,ItemStack stack) {
        return Loan.active(sl,stack,Power.ROOT) && Loan.active(sl,stack,Power.PULSE);
    }

    // getOnPos() may keep the previous supporting block across a teleport.
    static BlockPos under(Entity host) {
        return BlockPos.containing(host.getX(),host.getY()-.0625,host.getZ());
    }

    private static final String RESERVE="floor_reserve";

    /** The charge belongs to the body that paid it. Closing the link silences the
     * remaining beats, but cannot refund them or free three new slots on reopening. */
    static void silence(Loan.Ledger book) {
        if (book.live.contains(RESERVE)) {
            var link=book.live.getCompound(Pair.HEART.key);
            link.remove("leak");
            link.remove("output");
            book.live.getCompound(RESERVE).putBoolean("silent",true);
            book.setDirty();
        }
    }

    public static int stored(ServerLevel sl,LivingEntity host) {
        var reserve=Loan.Ledger.get(sl).live.getCompound(RESERVE);
        return reserve.hasUUID("owner") && reserve.getUUID("owner").equals(host.getUUID())
                ? Math.max(0,Math.min(3,reserve.getInt("beats"))):0;
    }

    /** Called only for an accepted damage event, never on a comparator read. */
    public static boolean store(ServerLevel sl,LivingEntity host) {
        if (!host.onGround() || host.isPassenger() || !paired(sl,host)) return false;
        var link=resolve(sl,Pair.HEART,host);
        var at=under(host);
        if (link==null || !GriefRules.ground(sl,at)) return false;
        var book=Loan.Ledger.get(sl);
        var reserve=book.live.getCompound(RESERVE);
        int beats=reserve.getInt("beats");
        if (beats>0 && (reserve.getBoolean("silent") || !reserve.hasUUID("owner")
                || !host.getUUID().equals(reserve.getUUID("owner")) || reserve.getLong("floor")!=at.asLong()
                || !reserve.hasUUID("session") || !link.getUUID("session").equals(reserve.getUUID("session"))
                || reserve.contains("release") || beats>=3)) return false;
        // First diversion per batch, distinct from the softer arming sound.
        if (beats==0) {
            link.putLong("leak",sl.getGameTime()+6);
            for (var end:new Power[]{Power.ROOT,Power.PULSE}) {
                var frame=endpoint(sl,link,end);
                if (frame!=null) {
                    sl.playSound(null,frame.blockPosition(),SoundEvents.CHAIN_BREAK,SoundSource.BLOCKS,.64f,.62f);
                    Reliquary.update(frame);
                }
            }
        }
        reserve.putUUID("owner",host.getUUID());
        reserve.putUUID("session",link.getUUID("session"));
        reserve.putString("world",link.getString("world"));
        reserve.putLong("floor",at.asLong());
        reserve.putInt("beats",beats+1);
        reserve.putLong("decay",sl.getServer().overworld().getGameTime()+80);
        book.live.put(RESERVE,reserve);
        book.setDirty();
        return true;
    }

    public static void tick(MinecraftServer server) {
        if (server.overworld()==null) return;
        var book=Loan.Ledger.get(server.overworld());
        for (var power:Loan.ALL) if (book.live.contains(SEAT+power.seal))
            occupied(server,book,power,null);
        if (!book.live.contains(RESERVE)) return;
        var reserve=book.live.getCompound(RESERVE);
        int beats=reserve.getInt("beats");
        if (beats<=0 || beats>3 || !reserve.hasUUID("owner") || !reserve.hasUUID("session")) {
            book.live.remove(RESERVE);
            book.setDirty();
            return;
        }
        var pos=BlockPos.of(reserve.getLong("floor"));
        long now=server.overworld().getGameTime();
        if (!reserve.getBoolean("silent")) {
            for (var sl:server.getAllLevels()) {
                if (!reserve.getString("world").equals(sl.dimension().location().toString())) continue;
                var link=resolve(sl,Pair.HEART,null);
                if (link==null || !reserve.getUUID("session").equals(link.getUUID("session"))
                        || !(sl.getEntity(reserve.getUUID("owner")) instanceof LivingEntity owner)
                        || !owner.isAlive() || !paired(sl,owner) || !GriefRules.ground(sl,pos)
                        || resolve(sl,Pair.HEART,owner)==null) {
                    silence(book);
                    break;
                }
                if (!reserve.contains("release") && (!owner.onGround() || !under(owner).equals(pos))) {
                    reserve.putLong("release",Math.max(now,link.getLong("leak"))+2);
                    book.setDirty();
                }
                if (reserve.contains("release")) {
                    if (now<reserve.getLong("release")) return;
                    spend(book,reserve,beats,now);
                    reserve.putLong("release",now+12);
                    pulse(sl,link);
                    sl.playSound(null,pos,com.abovethememe.core.aimu.AimuTattoo.PULSE.get(),SoundSource.BLOCKS,.92f,.87f);
                    sl.sendParticles(ParticleTypes.CRIMSON_SPORE,pos.getX()+.5,pos.getY()+1.03,pos.getZ()+.5,4,.14,.02,.14,.01);
                    sl.gameEvent((Entity)null,GameEvent.BLOCK_ACTIVATE,pos);
                    return;
                }
                break;
            }
        }
        if (now>=reserve.getLong("decay")) spend(book,reserve,beats,now);
    }

    private static void spend(Loan.Ledger book,CompoundTag reserve,int beats,long now) {
        if (beats==1) book.live.remove(RESERVE);
        else {
            reserve.putInt("beats",beats-1);
            reserve.putLong("decay",now+80);
        }
        book.setDirty();
    }
}
