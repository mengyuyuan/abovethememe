package com.abovethememe.photo;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.core.conceptknife.RuleLayer;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.item.SeveredHealthBarItem;
import com.abovethememe.network.SeverTraitRequestPacket;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static com.abovethememe.network.ConceptSlashPacket.*;

/** Observe the result of a real knife action. No stack, capability, slot number or request goes on film. */
public final class PhotoBlade {
    static final int SPAN=22;
    static final String KEY="Blade";
    static final int BAG=1,OFF=2,FLOOR=3,TARGET=4,BLOCK=5,ITEM=6,SELF=7,WORLD=8;
    private static FrameHistory recording(Entity who) {
        var m=Photos.current;
        return m!=null && who!=null && who.level() instanceof net.minecraft.server.level.ServerLevel source && source.dimension()!=Photos.STUDIO && m.server==source.getServer() && m.server.isSameThread()
                && !who.isInvisible() && !who.isSpectator()?m.history(source):null;
    }
    private static boolean paper(ItemStack item) {
        return !item.isEmpty() && (item.getItem() instanceof JsonTraitPaperItem || item.getItem() instanceof SeveredHealthBarItem);
    }
    private static Vec3 center(Entity actor) {
        return actor.position().add(0,actor.getBbHeight()*.56,0);
    }
    private static Vec3 hand(ServerPlayer player,boolean left) {
        double side=(player.getMainArm()==HumanoidArm.LEFT)^left?-.33:.33;
        return player.getEyePosition().add(player.getLookAngle().scale(.61))
                .add(Vec3.directionFromRotation(0,player.getYRot()+90).scale(side)).add(0,-.38,0);
    }
    private static int kind(int mode) {
        return switch(mode) {
            case MODE_BLOCK -> BLOCK;
            case MODE_WORLD -> WORLD;
            case MODE_SELF -> SELF;
            case MODE_ENTITY -> TARGET;
            default -> ITEM;
        };
    }
    private static Vec3 point(ServerPlayer p,Entity target,BlockPos block,int type) {
        if (type==BLOCK) return Vec3.atCenterOf(block);
        if (type==WORLD) return p.getEyePosition().add(p.getLookAngle().scale(3));
        if (type==ITEM && target==null) return hand(p,true);
        return center(target==null?p:target);
    }
    private static void trail(ServerPlayer p,Entity target,Vec3 at,int type,int route,ItemStack item,Vec3 to) {
        var h=recording(p);
        if (h==null || target!=null && (target.isInvisible() || target.isSpectator())) return;
        var row=PhotoCues.at(route==0?"Graft":"Lift",at);
        row.putUUID("Author",p.getUUID());
        if (target!=null) {
            row.putUUID("Actor",target.getUUID());
            if (target instanceof LivingEntity) h.changedLooks.add(target.getUUID());
        }
        h.changedLooks.add(p.getUUID());
        row.putInt("Host",type);
        row.putInt("Route",route);
        vector(row,to.subtract(at));
        if (route!=FLOOR) {
            var local=to.subtract(center(p));
            row.putFloat("FX",(float)local.x); row.putFloat("FY",(float)local.y); row.putFloat("FZ",(float)local.z);
        }
        // This short title is local to the source save. It is never a renderer parameter.
        if (paper(item)) {
            try { row.putString("LocalPaper",PhotoInk.clean(item.getHoverName().getString())); }
            catch (RuntimeException ignored) { /* An optional item name must not break delivery. */ }
        }
        h.cue(p.level().getGameTime(),row);
    }

    /** Inventory identities live for the synchronous request only. This also covers layers with custom delivery. */
    private static final class Delivery {
        final Map<ItemStack,Integer> prior=new IdentityHashMap<>();
        final List<ItemEntity> drops=new ArrayList<>();
        final Vec3 at;
        final int type;
        final Entity target;
        Delivery(ServerPlayer p,SeverTraitRequestPacket request) {
            type=kind(request.targetMode());
            target=switch (request.targetMode()) {
                case MODE_ENTITY,MODE_ITEM_ENTITY -> p.serverLevel().getEntity(request.entityId());
                case MODE_SELF -> p;
                default -> null;
            };
            at=point(p,target,request.targetPos(),type);
            for (var item:p.getInventory().items) if (paper(item)) prior.put(item,item.getCount());
            var off=p.getOffhandItem();
            if (paper(off)) prior.put(off,off.getCount());
        }
        private void received(ServerPlayer player,ItemStack stack,int route) {
            if (paper(stack) && stack.getCount()>prior.getOrDefault(stack,0))
                trail(player,target,at,type,route,stack,hand(player,route==OFF));
        }
        void finish(ServerPlayer player) {
            for (var stack:player.getInventory().items) received(player,stack,BAG);
            received(player,player.getOffhandItem(),OFF);
            for (var drop:drops) if (!drop.isRemoved() && player.serverLevel().getEntity(drop.getUUID())==drop)
                trail(player,target,at,type,FLOOR,drop.getItem(),drop.position());
        }
    }
    private static Delivery pending;
    public static void observe(ServerPlayer player,SeverTraitRequestPacket request,Runnable actual) {
        if (recording(player)==null || request.targetMode()==MODE_CLICK_CHOICE ||
                request.actionKind()==SeverTraitRequestPacket.ACTION_OPEN_CONTAINER_SLOT ||
                request.actionKind()==SeverTraitRequestPacket.ACTION_SWITCH_SELF) {
            actual.run();
            return;
        }
        var previous=pending;
        var delivery=new Delivery(player,request);
        pending=delivery;
        try { actual.run(); }
        finally { pending=previous; }
        delivery.finish(player);
    }
    static void dropped(ItemEntity item) {
        if (pending!=null && paper(item.getItem())) pending.drops.add(item);
    }
    public static void graft(RuleLayer.Focus focus,ItemStack paper) {
        var user=focus.actor();
        int type=kind(focus.mode());
        trail(user,focus.target(),point(user,focus.target(),focus.pos(),type),type,0,paper,hand(user,paper==user.getOffhandItem()));
    }
    public static void graft(Player user,LivingEntity target,ItemStack paper) {
        if (user instanceof ServerPlayer p)
            trail(p,target,center(target),target==p?SELF:TARGET,0,paper,hand(p,paper==p.getOffhandItem()));
    }
    public static void block(Player user,BlockPos at,ItemStack paper) {
        if (user instanceof ServerPlayer p) trail(p,null,Vec3.atCenterOf(at),BLOCK,0,paper,hand(p,paper==p.getOffhandItem()));
    }
    public static void item(Player user,ItemStack paper) {
        if (user instanceof ServerPlayer p) trail(p,null,hand(p,true),ITEM,0,paper,hand(p,false));
    }
    public static void arc(Entity anchor,Vec3 at,Vec3 dir,Vec3 normal,float radius,int color,int style) {
        if (style<0 || style>STYLE_WORLD_LAW_CUT) return;
        var h=recording(anchor);
        if (h==null) return;
        var row=PhotoCues.at("Arc",at);
        row.putUUID("Actor",anchor.getUUID());
        row.putInt("Style",style);
        row.putInt("Color",color&0xffffff);
        row.putFloat("Radius",radius);
        vector(row,normal);
        row.putFloat("FX",(float)dir.x); row.putFloat("FY",(float)dir.y); row.putFloat("FZ",(float)dir.z);
        h.cue(anchor.level().getGameTime(),row);
    }
    private static void vector(CompoundTag row,Vec3 v) {
        row.putFloat("DX",(float)v.x); row.putFloat("DY",(float)v.y); row.putFloat("DZ",(float)v.z);
    }
    static boolean visible(Photo f,ServerPlayer player) {
        return f.hasBlade && ConceptSight.canSee(player);
    }
    static boolean secret(CompoundTag row) {
        return !"Arc".equals(row.getString("Cue")) || row.getInt("Style")==STYLE_RULE_SEVER;
    }
    static boolean event(CompoundTag row) {
        return switch (row.getString("Cue")) { case "Arc","Lift","Graft" -> true; default -> false; };
    }
    static boolean mark(Photo f,int t,CompoundTag row) {
        if (!event(row)) return false;
        f.hasBlade=true;
        if (row.getInt("Age")!=0) return true;
        if (!secret(row)) { f.markers.putIfAbsent(t,"挥刀"); return true; }
        if ("Arc".equals(row.getString("Cue"))) { f.bladeMarks.putIfAbsent(t,"切割"); return true; }
        f.bladeMarks.put(t,title(row));
        return true;
    }
    static String title(CompoundTag row) {
        if ("Arc".equals(row.getString("Cue"))) return secret(row)?"切割":"挥刀";
        String text=switch (row.getInt("Route")) {
            case BAG -> "切入背包";
            case OFF -> "切入副手";
            case FLOOR -> "纸张落地";
            default -> switch (row.getInt("Host")) {
                case BLOCK -> "贴给方块";
                case SELF -> "贴给自己";
                case ITEM -> "贴给物品";
                case WORLD -> "贴给世界";
                default -> "贴给目标";
            };
        };
        String title=PhotoInk.clean(row.getString("LocalPaper"));
        if (!title.isBlank()) text+=" · "+title.substring(0,title.offsetByCodePoints(0,Math.min(10,title.codePointCount(0,title.length()))));
        return text;
    }
    // Import and export share this whitelist. Do not propagate stack tags, private titles or arbitrary fields.
    static void portable(CompoundTag root) {
        var list=root.getList(PhotoCues.KEY,10);
        for (int i=list.size()-1;i>=0;i--) {
            var source=list.getCompound(i);
            if (!event(source)) continue;
            var publicRow=sample(source,0,0);
            if (publicRow==null) list.remove(i);
            else list.set(i,publicRow);
        }
    }
    private static CompoundTag sample(CompoundTag r,int dx,int dz) {
        var point=new Vec3(r.getDouble("X")+dx,r.getDouble("Y"),r.getDouble("Z")+dz);
        if (!Double.isFinite(point.lengthSqr()) || point.lengthSqr()>1e16) return null;
        int age=r.getInt("Age");
        if (age<0 || age>=SPAN) return null;
        var w=PhotoCues.at(r.getString("Cue"),point);
        w.putInt("T",r.getInt("T")); w.putInt("Take",r.getInt("Take"));
        if (age!=0) w.putInt("Age",age);
        if (r.hasUUID("Actor")) w.putUUID("Actor",r.getUUID("Actor"));
        if ("Arc".equals(r.getString("Cue"))) {
            int style=r.getInt("Style");
            float radius=r.getFloat("Radius");
            if (style<0 || style>STYLE_WORLD_LAW_CUT || !Float.isFinite(radius) || radius<=0) return null;
            w.putInt("Style",style); w.putFloat("Radius",Math.min(radius,16));
            w.putInt("Color",r.getInt("Color")&0xffffff);
        } else {
            int type=r.getInt("Host"),route=r.getInt("Route");
            if (type<TARGET || type>WORLD || route<0 || route>FLOOR || (route==0)!=r.getString("Cue").equals("Graft")) return null;
            w.putInt("Host",type); w.putInt("Route",route);
            if (r.hasUUID("Author")) w.putUUID("Author",r.getUUID("Author"));
        }
        for (String key:List.of("DX","DY","DZ","FX","FY","FZ")) if (r.contains(key)) {
            float v=r.getFloat(key);
            if (!Float.isFinite(v) || Math.abs(v)>128) return null;
            w.putFloat(key,v);
        }
        return w;
    }
    static void window(Photo f,Vec3 eye,CompoundTag packet,boolean blade) {
        if (!f.hasBlade || PhotoReel.gap(f,f.time)) return;
        int from=Math.max(-f.before(),f.time-8),until=Math.min(f.end,f.time+8);
        var out=new ListTag();
        for (var group:f.cues.subMap(from-SPAN,true,until,true).values()) for (var r:group) {
            if (!event(r) || (!blade && secret(r))) continue;
            int t=r.getInt("T");
            if ((long)from-t+r.getInt("Age")>=SPAN || !PhotoReel.intact(f.data,Math.min(t,f.time),Math.max(t,f.time))) continue;
            var row=sample(r,f.dx,f.dz);
            if (row!=null && eye.distanceToSqr(row.getDouble("X"),row.getDouble("Y"),row.getDouble("Z"))<=128*128)
                out.add(row);
        }
        if (!out.isEmpty()) packet.put(KEY,out);
    }
}
