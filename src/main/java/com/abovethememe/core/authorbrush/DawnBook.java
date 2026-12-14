package com.abovethememe.core.authorbrush;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.conceptknife.ProcessCuts;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.UUID;

/** One live page per author. Ordered binding makes overlapping courtyards deterministic. */
public final class DawnBook {
    private static final String SEAL="abovethememe:bell_seal", HOLD="abovethememe:dawn_vow";
    private final LinkedHashMap<UUID,Page> pages=new LinkedHashMap<>();
    private final Runnable dirty;
    private UUID settling;
    DawnBook(Runnable dirty) { this.dirty=dirty; }
    public static DawnBook get(MinecraftServer server) { return DawnLedger.get(server); }

    public record Court(String dimension, BlockPos bell, BlockPos a, BlockPos b) {
        static String dim(ServerLevel sl) { return sl.dimension().location().toString(); }
        boolean includes(BlockPos p) {
            return between(p.getX(),a.getX(),b.getX()) && between(p.getZ(),a.getZ(),b.getZ())
                    && p.getY()>=Math.min(a.getY(),b.getY()) && p.getY()<=Math.max(a.getY(),b.getY())+4;
        }
        static boolean between(int v,int a,int b) { return v>=Math.min(a,b) && v<=Math.max(a,b); }
        boolean visible(ServerPlayer author,BlockPos p) {
            var sl=author.serverLevel();
            return p!=null && sl.hasChunkAt(p) && sl.getWorldBorder().isWithinBounds(p)
                    && !sl.isOutsideBuildHeight(p) && sl.mayInteract(author,p)
                    && p.distToCenterSqr(author.position())<=48*48;
        }
        String problem(ServerPlayer author) {
            if (!dimension.equals(dim(author.serverLevel()))) return "「院子」需在收录维度重新校对";
            if (!visible(author,bell) || !(author.serverLevel().getBlockEntity(bell) instanceof BellBlockEntity))
                return "「这座钟」请点选附近可操作的钟";
            if (!visible(author,a) || !visible(author,b)) return "「院子」请点选两处对角地面，限身边 48 格";
            int x=Math.abs(a.getX()-b.getX()), z=Math.abs(a.getZ()-b.getZ());
            if (x<1 || z<1 || x>31 || z>31 || Math.abs(a.getY()-b.getY())>8)
                return "「院子」边长 2 至 32 格，两角高差最多 8 格";
            return "";
        }
        String range() {
            if (a==null || b==null) return "院界未齐 · 选两块对角地面，向上含 4 格";
            return "院界 X "+span(a.getX(),b.getX())+"  Z "+span(a.getZ(),b.getZ())
                    +"  Y "+Math.min(a.getY(),b.getY())+"…"+(Math.max(a.getY(),b.getY())+4);
        }
        static String span(int a,int b) { return Math.min(a,b)+"…"+Math.max(a,b); }
    }

    static final class Page {
        final UUID id, author, seal;
        final Court court;
        final int strikes;
        final long expires;
        int heard;
        long last=Long.MIN_VALUE, sunrise, previous;
        UUID victim;
        CompoundTag cause=new CompoundTag();
        String name="";
        boolean due, committed;
        Page(UUID id,UUID author,UUID seal,Court court,int strikes,long expires) {
            this.id=id;
            this.author=author;
            this.seal=seal;
            this.court=court;
            this.strikes=strikes;
            this.expires=expires;
        }
        boolean bound(ServerLevel sl) {
            return sl.hasChunkAt(court.bell) && sl.getBlockEntity(court.bell) instanceof BellBlockEntity be
                    && be.getPersistentData().hasUUID(SEAL) && seal.equals(be.getPersistentData().getUUID(SEAL));
        }
        String status(long now) {
            if (victim==null) return "已立 · "+heard+"/"+strikes+" 响 · "+
                    (heard==strikes?"等首位倒下":"听钟")+" · 余 "+Math.max(0,(expires-now+19)/20)+" 秒";
            return (committed?"已撤 · 仍结算 ":"已留一息 · ")+name+(due?" · 待载入或解冻":" · 下次日出结算");
        }
    }

    Page page(ServerPlayer author) { return pages.get(author.getUUID()); }

    String write(ServerPlayer author,Court court,int count) {
        Page old=page(author);
        if (old!=null && old.victim!=null) return "已留住最后一息，请先处理本次结算";
        String error=court.problem(author);
        if (!error.isEmpty()) return error;
        var sl=author.serverLevel();
        if (count<1 || count>9 || !(sl.getBlockEntity(court.bell) instanceof BellBlockEntity be)) return "请重新校对";
        if (!RealityLogRewriter.consumeTension(author,4)) return "张力不足";
        var data=be.getPersistentData();
        if (!data.hasUUID(SEAL)) {
            data.putUUID(SEAL,UUID.randomUUID());
            be.setChanged();
        }
        var page=new Page(UUID.randomUUID(),author.getUUID(),data.getUUID(SEAL),court,count,
                sl.getServer().overworld().getGameTime()+24000);
        pages.remove(page.author);
        pages.put(page.author,page);
        dirty.run();
        return "";
    }

    public static void heard(ServerLevel sl,BlockPos pos) {
        if (!ServerConfig.AUTHOR_BRUSH_ENABLED.get()) return;
        var book=get(sl.getServer());
        long now=sl.getServer().overworld().getGameTime();
        for (Page p:book.pages.values()) {
            if (p.victim!=null || p.last==now || p.heard>=p.strikes || now>=p.expires
                    || !p.court.bell.equals(pos) || !p.court.dimension.equals(Court.dim(sl)) || !p.bound(sl)) continue;
            p.last=now;
            p.heard++;
            book.dirty.run();
            tell(sl.getServer(),p,p.status(now));
        }
    }
    private static void tell(MinecraftServer server,Page p,String text) {
        var author=server.getPlayerList().getPlayer(p.author);
        if (author!=null) author.displayClientMessage(Component.literal(text),true);
    }

    public static boolean held(LivingEntity entity) {
        return entity instanceof Mob && entity.getPersistentData().hasUUID(HOLD);
    }
    public static boolean intercept(Mob mob,DamageSource cause) {
        if (!(mob.level() instanceof ServerLevel sl)) return false;
        if (held(mob)) {
            mob.setHealth(1);
            return true;
        }
        if (!ServerConfig.AUTHOR_BRUSH_ENABLED.get() || mob.isRemoved() || mob.isInvulnerable()
                || mob.getMaxHealth()>100 || mob instanceof OwnableEntity pet && pet.getOwnerUUID()!=null
                || ProcessCuts.waitingForDeath(mob)) return false;
        var server=sl.getServer();
        var book=get(server);
        if (mob.getUUID().equals(book.settling)) return false;
        long now=server.overworld().getGameTime();
        for (Page p:book.pages.values()) {
            if (p.victim!=null || p.heard!=p.strikes || now>=p.expires || !p.court.dimension.equals(Court.dim(sl))
                    || !p.court.includes(mob.blockPosition()) || !p.bound(sl)) continue;
            p.victim=mob.getUUID();
            p.name=mob.getName().getString();
            p.previous=server.overworld().getDayTime();
            p.sunrise=(Math.floorDiv(p.previous,24000)+1)*24000;
            mob.getPersistentData().putUUID(HOLD,p.id);
            ProcessCuts.rememberCause(p.cause,cause);
            mob.setHealth(1);
            mob.setDeltaMovement(Vec3.ZERO);
            book.dirty.run();
            tell(server,p,p.status(now));
            return true;
        }
        return false;
    }
    private static Mob loaded(MinecraftServer server,Page p) {
        for (var sl:server.getAllLevels()) if (sl.getEntity(p.victim) instanceof Mob mob && held(mob)
                && p.id.equals(mob.getPersistentData().getUUID(HOLD))) return mob;
        return null;
    }
    String withdraw(ServerPlayer author,boolean save) {
        var p=page(author);
        if (p==null || p.committed) return "原稿已变化，请重新校对";
        if (p.victim==null) {
            if (save) return "尚未留住最后一息";
            pages.remove(p.author);
        } else if (!save) {
            p.committed=true;
        } else {
            if (!canSave(author)) return "无权限改写为存活";
            Mob mob=loaded(author.serverLevel().getServer(),p);
            if (mob==null || !mob.isAlive() || frozen(mob)) return "目标未载入或已时停，保留本次结算";
            if (!RealityLogRewriter.consumeTension(author,4)) return "张力不足";
            pages.remove(p.author);
            mob.getPersistentData().remove(HOLD);
            mob.setHealth(mob.getMaxHealth());
            mob.clearFire();
            mob.fallDistance=0;
        }
        dirty.run();
        return "";
    }
    static boolean canSave(ServerPlayer author) {
        return ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED.get()
                && RealityLogRewriter.hasPermission(author.serverLevel().getServer(),author);
    }
    private static boolean frozen(Mob mob) {
        var cap=SeveredCapabilityProvider.get(mob).orElse(null);
        return cap!=null && cap.getTimeFreezeTicks()>0
                || WorldConceptHandler.isInsideActiveTimeStop((ServerLevel)mob.level(),mob);
    }

    static void removed(LivingEntity target) {
        var reason=target.getRemovalReason();
        if (reason==null || !reason.shouldDestroy() || !held(target) || !(target.level() instanceof ServerLevel sl)) return;
        var book=get(sl.getServer());
        var id=target.getPersistentData().getUUID(HOLD);
        if (book.pages.values().removeIf(p->id.equals(p.id) && target.getUUID().equals(p.victim))) book.dirty.run();
        target.getPersistentData().remove(HOLD);
    }

    public static boolean pause(LivingEntity target) {
        if (!held(target) || !(target.level() instanceof ServerLevel sl)) return false;
        var id=target.getPersistentData().getUUID(HOLD);
        for (var p:get(sl.getServer()).pages.values()) {
            if (p.id.equals(id) && target.getUUID().equals(p.victim)) {
                target.setDeltaMovement(Vec3.ZERO);
                return true;
            }
        }
        // Restored or duplicated entity NBT must never create a second settlement.
        target.getPersistentData().remove(HOLD);
        return false;
    }
    public static void tick(MinecraftServer server) {
        var book=get(server);
        if (book.pages.isEmpty()) return;
        var world=server.overworld();
        long now=world.getGameTime(), day=world.getDayTime();
        for (Page p:java.util.List.copyOf(book.pages.values())) {
            if (p.victim==null) {
                boolean gone=now>=p.expires || !ServerConfig.AUTHOR_BRUSH_ENABLED.get();
                if (!gone && now%20==0) for (var sl:server.getAllLevels())
                    if (p.court.dimension.equals(Court.dim(sl)) && sl.hasChunkAt(p.court.bell) && !p.bound(sl)) gone=true;
                if (gone) {
                    book.pages.remove(p.author);
                    book.dirty.run();
                    tell(server,p,"候晓已止 · 时限已到或原钟已失效");
                }
                continue;
            }
            if (!p.due) {
                if (Math.floorDiv(day,12000)!=Math.floorDiv(p.previous,12000)) book.dirty.run();
                // Sleep, a day skip and /time set day can all cross dawn without a tick at zero.
                if (day>=p.sunrise || day<p.previous && Math.floorMod(p.previous,24000)>=12000
                        && Math.floorMod(day,24000)<12000 || !ServerConfig.AUTHOR_BRUSH_ENABLED.get()) {
                    p.due=true;
                    book.dirty.run();
                }
                p.previous=day;
            }
            if (!p.due) continue;
            Mob mob=loaded(server,p);
            if (mob==null || frozen(mob)) continue;
            book.pages.remove(p.author);
            book.dirty.run();
            mob.getPersistentData().remove(HOLD);
            if (!mob.isAlive()) continue;
            book.settling=mob.getUUID();
            try {
                mob.setHealth(0);
                mob.die(ProcessCuts.resumeCause((ServerLevel)mob.level(),mob,p.cause));
            } finally {
                book.settling=null;
            }
        }
    }

    CompoundTag write(CompoundTag tag) {
        var list=new ListTag();
        for (Page p:pages.values()) {
            var entry=new CompoundTag();
            entry.putUUID("id",p.id);
            entry.putUUID("author",p.author);
            entry.putUUID("seal",p.seal);
            entry.putString("dimension",p.court.dimension);
            entry.putLong("bell",p.court.bell.asLong());
            entry.putLong("a",p.court.a.asLong());
            entry.putLong("b",p.court.b.asLong());
            entry.putInt("strikes",p.strikes);
            entry.putInt("heard",p.heard);
            entry.putLong("last",p.last);
            entry.putLong("expires",p.expires);
            if (p.victim!=null) {
                entry.putUUID("victim",p.victim);
                entry.putString("name",p.name);
                entry.put("cause",p.cause.copy());
                entry.putLong("sunrise",p.sunrise);
                entry.putLong("previous",p.previous);
                entry.putBoolean("due",p.due);
                entry.putBoolean("committed",p.committed);
            }
            list.add(entry);
        }
        tag.put("pages",list);
        return tag;
    }
    void read(CompoundTag tag) {
        pages.clear();
        var list=tag.getList("pages",Tag.TAG_COMPOUND);
        for (int i=0;i<list.size();i++) {
            var t=list.getCompound(i);
            if (!t.hasUUID("id") || !t.hasUUID("author") || !t.hasUUID("seal")) continue;
            var court=new Court(t.getString("dimension"),BlockPos.of(t.getLong("bell")),
                    BlockPos.of(t.getLong("a")),BlockPos.of(t.getLong("b")));
            var p=new Page(t.getUUID("id"),t.getUUID("author"),t.getUUID("seal"),court,t.getInt("strikes"),t.getLong("expires"));
            p.heard=t.getInt("heard");
            p.last=t.getLong("last");
            if (t.hasUUID("victim")) {
                p.victim=t.getUUID("victim");
                p.name=t.getString("name");
                p.cause=t.getCompound("cause");
                p.sunrise=t.getLong("sunrise");
                p.previous=t.getLong("previous");
                p.due=t.getBoolean("due");
                p.committed=t.getBoolean("committed");
            }
            pages.put(p.author,p);
        }
    }
}
