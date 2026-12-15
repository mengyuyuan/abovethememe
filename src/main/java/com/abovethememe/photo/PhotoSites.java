package com.abovethememe.photo;

import com.abovethememe.core.bitter.BitterPotatoManager;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.Vec3;

/** Sites use normal jigsaw generation and vanilla loot. Build the named print only when its barrel is opened. */
final class PhotoSites {
    private static final String STUDIO="留影馆 · 未领的合影", ALTAR="失效收容台 · 唯一静默点";

    static void menu(ServerPlayer player,AbstractContainerMenu menu,boolean opening) {
        if (Photos.current==null || player.level().dimension()!=Level.OVERWORLD || menu.slots.isEmpty()) return;
        if (menu.slots.get(0).container instanceof BarrelBlockEntity barrel && barrel.hasCustomName())
            inspect(player.serverLevel(),barrel,opening);
    }

    static void inspect(ServerLevel sl,BarrelBlockEntity barrel,boolean opening) {
        var name=barrel.getCustomName();
        if (name==null || barrel.isRemoved()) return;
        var state=barrel.getPersistentData();
        var pos=barrel.getBlockPos();
        if (opening && STUDIO.equals(name.getString()) && !state.getBoolean("PrintIssued")) {
            for (int i=0;i<barrel.getContainerSize();i++) {
                var item=barrel.getItem(i);
                if (!(item.getItem() instanceof PhotoPaper) || PhotoCatalog.id(item)!=null) continue;
                var facing=barrel.getBlockState().getValue(BarrelBlock.FACING);
                if (!facing.getAxis().isHorizontal()) return;
                var at=pos.below().relative(facing.getCounterClockWise(),3).relative(facing.getOpposite(),3);
                ItemStack paper=portrait(sl,at,facing);
                if (paper.isEmpty()) return;
                barrel.setItem(i,paper);
                state.putBoolean("PrintIssued",true);
                barrel.setChanged();
                sl.playSound(null,pos,SoundEvents.BOOK_PAGE_TURN,SoundSource.BLOCKS,.65f,.63f);
                return;
            }
        }
        if (!ALTAR.equals(name.getString()) || state.getBoolean("Disturbed")) return;
        boolean found=false;
        for (int i=0;i<barrel.getContainerSize();i++) if (barrel.getItem(i).is(ModItems.NIETZSCHE_FINGER.get())) found=true;
        if (opening && found) { state.putBoolean("Silent",true); barrel.setChanged(); }
        if (opening || found || !state.getBoolean("Silent")) return;
        state.putBoolean("Disturbed",true);
        barrel.setChanged();
        var survivor=EntityType.VILLAGER.create(sl);
        if (survivor==null) return;
        var at=Vec3.atBottomCenterOf(pos.above());
        survivor.moveTo(at.x,at.y,at.z,0,0);
        survivor.setPersistenceRequired();
        if (sl.addFreshEntity(survivor)) BitterPotatoManager.afflictEntity(sl,survivor,62);
    }

    private static ItemStack portrait(ServerLevel sl,BlockPos at,Direction facing) {
        Photos m=Photos.current;
        if (m==null || m.studio()==null) return ItemStack.EMPTY;
        var villager=EntityType.VILLAGER.create(sl);
        if (villager==null) return ItemStack.EMPTY;
        var feet=Vec3.atBottomCenterOf(at);
        villager.moveTo(feet.x,feet.y,feet.z,facing.toYRot(),0);
        villager.setPersistenceRequired();
        var row=Scene.animal(villager,0,0,true);
        if (row==null) return ItemStack.EMPTY;
        var tag=new CompoundTag();
        tag.putString("Author","留影馆");
        tag.putString("Title","未领的合影 · 两个签名");
        tag.putLong("Center",at.asLong());
        tag.putBoolean("FirstVisit",true);
        tag.putBoolean("Background",true);
        new PhotoLens(Vec3.atCenterOf(at.relative(facing,4)).add(0,1,0),facing.getOpposite().toYRot(),0,.7,16.0/9).save(tag);
        tag.putByteArray("Cover",backdrop());
        var f=m.album.create(tag);
        Scene.add(f,sl,f.key(at));
        Scene.landscape(f,sl);
        f.list("Creatures").add(row);
        f.lastUse=m.now();
        m.album.save(f);
        for (var p:m.server.getPlayerList().getPlayers()) PhotoActions.card(p,f);
        return PhotoCatalog.paper(f.card());
    }

    static void firstView(ServerPlayer p,Photo f) {
        if (!f.data.getBoolean("FirstVisit") || p.level()==Photos.current.studio()) return;
        f.data.remove("FirstVisit");
        f.dirty=true;
        f.visitor=p.getUUID();
        f.visitAt=Photos.current.now()+52;
    }

    static void tick(Photos m,Photo f) {
        if (f.visitor==null || f.visitAt>m.now()) return;
        var p=m.server.getPlayerList().getPlayer(f.visitor);
        f.visitor=null;
        if (p==null || p.level()==m.studio() || !p.isAlive()) {
            f.data.putBoolean("FirstVisit",true);
            f.dirty=true;
            return;
        }
        var out=p.position().add(Vec3.directionFromRotation(0,p.getYRot()).scale(1.2));
        if (!p.level().isEmptyBlock(BlockPos.containing(out))) out=p.position();
        m.release(p,f,out,false);
        p.level().playSound(null,p.blockPosition(),SoundEvents.BOOK_PAGE_TURN,SoundSource.PLAYERS,.95f,.55f);
    }

    // A faded teal backdrop, red curtains and two separate pen strokes on the margin.
    private static byte[] backdrop() {
        byte[] result=new byte[PhotoCatalog.BYTES];
        for (int y=0;y<72;y++) for (int x=0;x<128;x++) {
            int u=Math.min(x,127-x),v=Math.min(y,71-y);
            int color=(u<4 || v<4)?0xdecf9e:y>54?0x594633:u<26?0x622423:0x425c5e;
            if (y>61) color=0xdecf9e;
            if (x>=86 && x<=120 && x%18<14 && y==66+(x*3%7)/2) color=0x43291d;
            int light=(u<26 && y<54?u%6*3:0)+((x*97+y*13)%9)-4;
            int packed=(((color>>16)+light)&248)<<8 | ((((color>>8)&255)+light)&252)<<3 | (((color&255)+light)>>3);
            int i=(y*128+x)*2;
            result[i]=(byte)(packed>>8);
            result[i+1]=(byte)packed;
        }
        return result;
    }
}
