package com.abovethememe.photo;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.core.conceptknife.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.*;

final class PhotoMounts {
    static final String WINDOW="OobWindow", REMOVED="OobWindowCut";
    private static String key(ServerLevel level,BlockPos at) {
        return level.dimension().location()+"/"+at.asLong();
    }
    static UUID lookup(ServerLevel level,BlockPos pos) {
        Photos m=Photos.current;
        if (m==null || level==m.studio() || pos==null) return null;
        var bindings=m.memory.mounts;
        String name=key(level,pos);
        return bindings.hasUUID(name)?bindings.getUUID(name):null;
    }
    static void forget(ServerLevel level,BlockPos pos) {
        if (Photos.current!=null && !Photos.current.memory.mounts.isEmpty())
            Photos.current.memory.mounts.remove(key(level,pos));
    }
    static boolean authorized(ServerPlayer p,CompoundTag tag,UUID id) {
        if (!tag.contains("Mount")) return false;
        var pos=BlockPos.of(tag.getLong("Mount"));
        return pos.distToCenterSqr(p.position())<=64 && p.level().hasChunkAt(pos) && id.equals(lookup(p.serverLevel(),pos));
    }
    static boolean open(ServerPlayer p,BlockPos pos) {
        var m=Photos.current;
        if (m==null || p.level()==m.studio()) return false;
        var id=lookup(p.serverLevel(),pos);
        if (id==null) return false;
        var f=m.album.get(id);
        if (f==null) return false;
        m.exits.mark(f.id,p.serverLevel(),net.minecraft.world.phys.Vec3.atBottomCenterOf(pos.above()));
        m.watch(p,f);
        var card=f.card();
        card.putLong("Mount",pos.asLong());
        if (f.data.contains("Print")) card.put("Print",f.data.get("Print"));
        PhotoActions.show(p,card);
        return true;
    }
    static ItemStack cut(RuleLayer.Focus focus) {
        UUID id=focus.block()?lookup(focus.level(),focus.pos()):PhotoCatalog.id(focus.stack());
        Photo f=Photos.current.album.get(id);
        if (f==null || f.flat()) return ItemStack.EMPTY;
        if (focus.block()) forget(focus.level(),focus.pos());
        else {
            var data=PhotoPort.edit(focus.stack());
            if (data.hasUUID(WINDOW)) data.remove(WINDOW);
            else data.putBoolean(REMOVED,true);
        }
        return PhotoReel.paper("hold",f);
    }
    static boolean apply(RuleLayer.Focus focus,ItemStack paper) {
        var t=PhotoPort.tag(paper);
        if (!t.hasUUID("OobWindowId")) return false;
        UUID id=t.getUUID("OobWindowId");
        if (Photos.current.album.get(id)==null) return false;
        if (focus.block()) {
            if (focus.level()==Photos.current.studio() || focus.level().isEmptyBlock(focus.pos()) || lookup(focus.level(),focus.pos())!=null)
                return false;
            Photos.current.memory.mounts.putUUID(key(focus.level(),focus.pos()),id);
            Photos.current.exits.mark(id,focus.level(),net.minecraft.world.phys.Vec3.atBottomCenterOf(focus.pos().above()));
            return true;
        }
        if (!focus.item() || PhotoPort.tag(focus.stack()).hasUUID(WINDOW)) return false;
        return bind(focus.stack(),id);
    }
    private static boolean bind(ItemStack target,UUID id) {
        var data=PhotoPort.edit(target);
        if (data.hasUUID("Photo") && id.equals(data.getUUID("Photo"))) {
            if (!data.getBoolean(REMOVED)) return false;
            data.remove(REMOVED);
        } else data.putUUID(WINDOW,id);
        return true;
    }
    static boolean interact(ServerPlayer p,ItemFrame frame,ItemStack hand) {
        var m=Photos.current;
        if (m==null || p.level()==m.studio() || frame.distanceToSqr(p)>64) return false;
        var key=ConceptRules.key(hand);
        var t=PhotoPort.tag(hand);
        if (key.equals("photo:guest") && PhotoCatalog.id(frame.getItem())!=null) {
            if (!p.isSpectator() && p.hasLineOfSight(frame) &&
                    PhotoCuts.paste(p,hand,PhotoCatalog.id(frame.getItem()),frame.position())) {
                hand.shrink(1);
                p.getInventory().setChanged();
                p.containerMenu.broadcastChanges();
            }
            return true;
        }
        if ((key.equals("photo:strip") || key.equals("photo:hold")) && t.hasUUID("OobWindowId")) {
            var f=m.album.get(t.getUUID("OobWindowId"));
            if (f==null) return false;
            ItemStack target=frame.getItem().copy();
            if (target.isEmpty()) target=PhotoCatalog.paper(f.card());
            else if (PhotoPort.tag(target).hasUUID(WINDOW) || !bind(target,f.id)) return false;
            frame.setItem(target);
            hand.shrink(1);
            return true;
        }
        if (Flat2dCapabilityProvider.get(p).map(c->c.is2d()).orElse(false)) {
            var f=m.album.get(PhotoCatalog.id(frame.getItem()));
            if (f==null || f.flat()) return false;
            m.enter(p,f,null,false);
            return m.inside(p)==f;
        }
        return false;
    }
}
