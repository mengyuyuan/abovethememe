package com.abovethememe.photo;

import com.abovethememe.core.conceptknife.RuleLayer;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import com.abovethememe.core.conceptknife.BladeRules;
import com.abovethememe.core.conceptknife.ConceptRules;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class PhotoCuts implements RuleLayer {
    private static final String LENS="OobPhotoLens";
    private static final String TIP="贴给物品，拿在手里对空右键取景。";
    public String prefix() { return "photo:"; }

    static boolean camera(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var data=PhotoPort.tag(stack);
        return stack.getItem() instanceof CameraItem?!data.getBoolean("OobLensCut"):data.getBoolean(LENS);
    }
    static boolean armed(ServerPlayer p) {
        return !p.isSpectator() && p.isHolding(BladeRules::canCutOutward) && BladeRules.permitsShortcut(p);
    }
    static ItemStack pull(Photos m,Photo f,ServerPlayer guest,PhotoExits.Point door) {
        if (f==null || m.inside(guest)!=f || !guest.isAlive()) return ItemStack.EMPTY;
        m.leave(guest,f,door);
        if (guest.level()==m.studio()) return ItemStack.EMPTY;
        var relation=ConceptRules.paper("photo:guest","留影 · "+guest.getGameProfile().getName(),
                "对准相框或已接入照片的方块右键，也可副手放相片对空右键。");
        PhotoPort.edit(relation).putUUID("OobGuest",guest.getUUID());
        return relation;
    }
    static boolean paste(ServerPlayer actor,ItemStack relation,UUID id,Vec3 door) {
        Photos m=Photos.current;
        if (m==null || id==null || relation.isEmpty() || !PhotoPort.tag(relation).hasUUID("OobGuest")) return false;
        var guest=m.server.getPlayerList().getPlayer(PhotoPort.tag(relation).getUUID("OobGuest"));
        if (guest==null || !guest.isAlive()) { Photos.message(actor,"本人不在场，关系纸已保留"); return false; }
        if (guest.level()==m.studio()) { Photos.message(actor,"本人已在相片里"); return false; }
        var target=m.album.get(id);
        if (target==null || target.flat()) { Photos.message(actor,"需要一张活动相片"); return false; }
        if (target.suppressed>m.now()) { Photos.message(actor,"相纸正被压制，关系纸已保留"); return false; }
        m.enter(guest,target,null,true);
        if (m.inside(guest)!=target) return false;
        m.exits.mark(id,actor.serverLevel(),door);
        return true;
    }
    private static UUID source(Focus f) {
        return f.block()?PhotoMounts.lookup(f.level(),f.pos()):PhotoCatalog.id(f.stack());
    }
    @Override public void list(Focus f,List<TraitEntry> rows) {
        Photos m=Photos.current;
        if (m==null) return;
        if (f.target() instanceof ServerPlayer target) {
            if (Finger.attached(target)) row(rows,"finger","尼采的手指 · 接合","取下接指关系，贴给自己或别人。");
            if (m.inside(target)!=null) row(rows,"guest","留影 · 身在相片","切下后本人离开，把纸贴进另一张照片。");
        }
        if (f.item() && camera(f.stack())) row(rows,"lens","留影 · 取景",TIP);
        if (f.block() && PhotoMounts.lookup(f.level(),f.pos())!=null)
            row(rows,"hold","留影 · 留人","取下这个方块连接的相片入口。");
        if (f.item() && PhotoCatalog.id(f.stack())!=null) {
            var photo=m.album.get(PhotoCatalog.id(f.stack()));
            if (photo!=null && !photo.flat()) {
                row(rows,"hold","留影 · 留人","把这张相片的入口移到物品、展示框或方块上。");
                if (photo.before()+photo.end>0 && !PhotoReel.gap(photo,photo.time))
                    row(rows,"strip","留影 · 剪下经历","剪下当前刻度前后各五秒。精确选段请在相纸上标记起点。");
            }
        }
        var id=source(f);
        if (id!=null && m.studio()!=null) for (var player:m.studio().players())
            if (player.getPersistentData().hasUUID(Photos.IN) && id.equals(player.getPersistentData().getUUID(Photos.IN)))
                row(rows,"pull/"+player.getUUID(),"留影 · "+player.getGameProfile().getName(),"单独放出本人。关系纸可贴进另一张照片。");
    }
    @Override public ItemStack cut(Focus f,String key) {
        if (key.equals("hold")) return PhotoMounts.cut(f);
        if (key.equals("strip")) {
            var photo=Photos.current.album.get(PhotoCatalog.id(f.stack()));
            if (photo==null) return ItemStack.EMPTY;
            return PhotoReel.cut(photo,Math.max(-photo.before(),photo.time-100),Math.min(photo.end,photo.time+100));
        }
        if (key.equals("lens") && camera(f.stack())) {
            if (f.stack().getItem() instanceof CameraItem) PhotoPort.edit(f.stack()).putBoolean("OobLensCut",true);
            else PhotoPort.edit(f.stack()).remove(LENS);
            return paper(key,"留影 · 取景",TIP);
        }
        if (key.equals("finger") && f.target() instanceof ServerPlayer p && Finger.attached(p)) {
            Finger.attach(p,false);
            return paper(key,"尼采的手指 · 接合","贴给自己或别人，空手长按右键压制。");
        }
        Photos m=Photos.current;
        if (m==null || m.studio()==null) return ItemStack.EMPTY;
        for (var p:m.studio().players()) {
            Photo photo=m.inside(p);
            if (photo!=null && ((key.equals("guest") && f.target()==p) ||
                    (key.equals("pull/"+p.getUUID()) && photo.id.equals(source(f))))) {
                var at=f.block()?Vec3.atBottomCenterOf(f.pos().above()):f.actor().position();
                return pull(m,photo,p,new PhotoExits.Point(f.level(),at));
            }
        }
        return ItemStack.EMPTY;
    }
    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        if (key.equals("finger") && f.target() instanceof ServerPlayer p && !Finger.attached(p)) {
            Finger.attach(p,true);
            return true;
        }
        if (key.equals("hold") || key.equals("strip")) return PhotoMounts.apply(f,paper);
        if (key.equals("guest")) {
            if (f.self() && f.actor().getMainHandItem()==paper)
                return paste(f.actor(),paper,PhotoCatalog.id(f.actor().getOffhandItem()),f.actor().position());
            if (!f.block() && !f.item()) return false;
            return paste(f.actor(),paper,source(f),f.block()?Vec3.atBottomCenterOf(f.pos().above()):f.actor().position());
        }
        if (!f.item()) return false;
        if (key.equals("lens") && !camera(f.stack())) {
            if (f.stack().getItem() instanceof CameraItem) PhotoPort.edit(f.stack()).remove("OobLensCut");
            else PhotoPort.edit(f.stack()).putBoolean(LENS,true);
            return true;
        }
        return false;
    }
}
