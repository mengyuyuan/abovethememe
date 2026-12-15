package com.abovethememe.photo;

import com.abovethememe.core.conceptknife.RuleLayer;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import java.util.List;

public final class PhotoCuts implements RuleLayer {
    private static final String LENS="OobPhotoLens";
    private static final String TIP="贴给物品，拿在手里对空右键取景。";
    public String prefix() { return "photo:"; }

    static boolean camera(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var data=PhotoPort.tag(stack);
        return stack.getItem() instanceof CameraItem?!data.getBoolean("OobLensCut"):data.getBoolean(LENS);
    }
    @Override public void list(Focus f,List<TraitEntry> rows) {
        Photos m=Photos.current;
        if (m==null) return;
        if (f.target() instanceof ServerPlayer target) {
            if (Finger.attached(target)) row(rows,"finger","尼采的手指 · 接合","取下接指关系，贴给自己或别人。");
            if (m.inside(target)!=null) row(rows,"guest","留影 · 身在相片","切下后本人离开，把纸贴进另一张照片。");
        }
        if (f.item() && camera(f.stack())) row(rows,"lens","留影 · 取景",TIP);
        if (f.item() && f.stack().getItem() instanceof PhotoPaper) {
            var id=PhotoCatalog.id(f.stack());
            if (id!=null && m.studio()!=null) for (var player:m.studio().players())
                if (player.getPersistentData().hasUUID(Photos.IN) && id.equals(player.getPersistentData().getUUID(Photos.IN)))
                    row(rows,"pull/"+player.getUUID(),"留影 · "+player.getGameProfile().getName(),"单独放出本人。关系纸可贴进另一张照片。");
        }
    }
    @Override public ItemStack cut(Focus f,String key) {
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
                    (key.equals("pull/"+p.getUUID()) && photo.id.equals(PhotoCatalog.id(f.stack()))))) {
                m.leave(p,photo);
                if (p.level()==m.studio()) return ItemStack.EMPTY;
                var relation=paper("guest","留影 · "+p.getGameProfile().getName(),"贴进另一张照片，本人随之入片。");
                PhotoPort.edit(relation).putUUID("OobGuest",p.getUUID());
                return relation;
            }
        }
        return ItemStack.EMPTY;
    }
    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        if (key.equals("finger") && f.target() instanceof ServerPlayer p && !Finger.attached(p)) {
            Finger.attach(p,true);
            return true;
        }
        if (!f.item()) return false;
        if (key.equals("lens") && !camera(f.stack())) {
            if (f.stack().getItem() instanceof CameraItem) PhotoPort.edit(f.stack()).remove("OobLensCut");
            else PhotoPort.edit(f.stack()).putBoolean(LENS,true);
            return true;
        }
        if (!key.equals("guest") || !PhotoPort.tag(paper).hasUUID("OobGuest")) return false;
        Photos m=Photos.current;
        if (m==null) return false;
        var guest=m.server.getPlayerList().getPlayer(PhotoPort.tag(paper).getUUID("OobGuest"));
        Photo target=m.album.get(PhotoCatalog.id(f.stack()));
        if (guest==null || target==null || guest.level()==m.studio()) return false;
        target.exitLevel=f.level();
        target.exit=f.actor().position();
        m.enter(guest,target,null,true);
        return m.inside(guest)==target;
    }
}
