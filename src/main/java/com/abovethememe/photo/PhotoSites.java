package com.abovethememe.photo;

import com.abovethememe.core.bitter.BitterPotatoManager;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import java.util.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/** Sites use normal jigsaw generation and vanilla loot. Seed the exhibit when a visitor approaches. */
final class PhotoSites {
    private static final String STUDIO="留影馆 · 未领的合影", ALTAR="失效收容台 · 唯一静默点";

    private static final String STILL="OobSilentPedestal";
    private final Set<BlockPos> nearby=new HashSet<>();
    private final Map<UUID,BlockPos> quiet=new HashMap<>();

    // Only record candidates while a chunk is being sent. Wait for an actual visitor before opening loot.
    void watch(LevelChunk chunk) {
        for (BlockPos pos:chunk.getBlockEntitiesPos()) if (chunk.getBlockState(pos).getBlock() instanceof BarrelBlock &&
                chunk.getBlockEntity(pos) instanceof BarrelBlockEntity b && b.hasCustomName()) {
            String name=b.getCustomName().getString();
            if ((STUDIO.equals(name) && !b.getPersistentData().getBoolean("PrintIssued")) ||
                    (ALTAR.equals(name) && !b.getPersistentData().getBoolean("Disturbed"))) nearby.add(b.getBlockPos());
        }
    }
    void joined(net.minecraft.world.entity.Entity e) {
        if (e instanceof Villager v && v.getPersistentData().contains(STILL)) {
            if (v.level().dimension()==Level.OVERWORLD) quiet.put(v.getUUID(),BlockPos.of(v.getPersistentData().getLong(STILL)));
            else wake(v,false);
        }
    }
    void approach(ServerLevel sl) {
        for (var pos:List.copyOf(nearby)) {
            if (sl.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null) { nearby.remove(pos); continue; }
            if (sl.players().stream().noneMatch(p->!p.isSpectator() && pos.distToCenterSqr(p.position())<196)) continue;
            nearby.remove(pos);
            if (sl.getBlockEntity(pos) instanceof BarrelBlockEntity b) prepare(sl,b,false);
        }
        for (var it=quiet.entrySet().iterator();it.hasNext();) {
            var entry=it.next();
            if (!(sl.getEntity(entry.getKey()) instanceof Villager v) || !v.getPersistentData().contains(STILL)) {
                it.remove(); continue;
            }
            var pos=entry.getValue();
            if (pos.distToCenterSqr(v.position())<16 && sl.hasChunkAt(pos) &&
                    sl.getBlockEntity(pos) instanceof BarrelBlockEntity b && b.getPersistentData().hasUUID("Witness") &&
                    b.getPersistentData().getUUID("Witness").equals(v.getUUID()) && containsFinger(b)) continue;
            it.remove();
            if (sl.hasChunkAt(pos) && sl.getBlockEntity(pos) instanceof BarrelBlockEntity b &&
                    b.getPersistentData().hasUUID("Witness") && b.getPersistentData().getUUID("Witness").equals(v.getUUID())) {
                b.getPersistentData().putBoolean("Disturbed",true);
                b.setChanged();
            }
            wake(v,true);
        }
    }

    static void menu(ServerPlayer player,AbstractContainerMenu menu,boolean opening) {
        if (Photos.current==null || player.level().dimension()!=Level.OVERWORLD || menu.slots.isEmpty()) return;
        if (menu.slots.get(0).container instanceof BarrelBlockEntity barrel && barrel.hasCustomName())
            inspect(player.serverLevel(),barrel,opening);
    }
    static void inspect(ServerLevel sl,BarrelBlockEntity barrel,boolean opening) {
        if (opening) prepare(sl,barrel,true);
        else if (barrel.getPersistentData().getBoolean("Silent") && !containsFinger(barrel)) {
            var state=barrel.getPersistentData();
            if (state.getBoolean("Disturbed")) return;
            state.putBoolean("Disturbed",true);
            barrel.setChanged();
            if (state.hasUUID("Witness") && sl.getEntity(state.getUUID("Witness")) instanceof Villager v) wake(v,true);
        }
    }
    private static boolean containsFinger(BarrelBlockEntity barrel) {
        for (int i=0;i<barrel.getContainerSize();i++) if (barrel.getItem(i).is(ModItems.NIETZSCHE_FINGER.get())) return true;
        return false;
    }
    private static void wake(Villager survivor,boolean afflict) {
        var tag=survivor.getPersistentData();
        if (!tag.contains(STILL)) return;
        tag.remove(STILL);
        survivor.setSilent(false);
        survivor.setNoAi(false);
        if (afflict && survivor.level() instanceof ServerLevel sl) {
            survivor.playSound(SoundEvents.VILLAGER_NO,.8f,.68f);
            BitterPotatoManager.afflictEntity(sl,survivor,62);
        }
    }
    static void prepare(ServerLevel sl,BarrelBlockEntity barrel,boolean opening) {
        var name=barrel.getCustomName();
        if (name==null || barrel.isRemoved()) return;
        var state=barrel.getPersistentData();
        var pos=barrel.getBlockPos();
        if (STUDIO.equals(name.getString())) {
            if (!state.getBoolean("PrintIssued")) {
                var facing=barrel.getBlockState().getValue(BarrelBlock.FACING);
                if (!facing.getAxis().isHorizontal()) return;
                var at=pos.below().relative(facing.getCounterClockWise(),3).relative(facing.getOpposite(),3);
                for (int i=0;i<barrel.getContainerSize();i++) {
                    var item=barrel.getItem(i);
                    if (!(item.getItem() instanceof PhotoPaper) || PhotoCatalog.id(item)!=null) continue;
                    ItemStack paper=portrait(sl,at,facing);
                    if (paper.isEmpty()) return;
                    barrel.setItem(i,paper);
                    state.putBoolean("PrintIssued",true);
                    state.putUUID("StudioPrint",PhotoCatalog.id(paper));
                    barrel.setChanged();
                    // One album entry, two physical entrances. Breaking the frame never spawns a second villager.
                    var mount=at.above().relative(facing.getOpposite());
                    if (sl.isEmptyBlock(mount)) {
                        var frame=new ItemFrame(sl,mount,facing);
                        if (frame.survives()) {
                            frame.setItem(paper.copy(),false);
                            sl.addFreshEntity(frame);
                        }
                    }
                    break;
                }
            }
            if (opening && state.hasUUID("StudioPrint") && !state.getBoolean("Wiped")) {
                var f=Photos.current.album.get(state.getUUID("StudioPrint"));
                if (f!=null && f.data.getBoolean("FirstVisit") && f.center.distSqr(pos)<=36) {
                    state.putBoolean("Wiped",true);
                    barrel.setChanged();
                    f.wipeAt=Photos.current.now();
                    f.data.putBoolean("Wiped",true);
                    f.dirty=true;
                    sl.playSound(null,f.center,SoundEvents.BOOK_PAGE_TURN,SoundSource.BLOCKS,.65f,.63f);
                }
            }
            return;
        }
        if (!ALTAR.equals(name.getString()) || state.getBoolean("Disturbed") || state.hasUUID("Witness") ||
                !sl.getBlockState(pos.below()).is(Blocks.LODESTONE) || !containsFinger(barrel)) return;
        var survivor=EntityType.VILLAGER.create(sl);
        if (survivor==null) return;
        var at=Vec3.atBottomCenterOf(pos.above());
        survivor.moveTo(at.x,at.y,at.z,0,0);
        survivor.setPersistenceRequired();
        survivor.setNoAi(true);
        survivor.setSilent(true);
        survivor.getPersistentData().putLong(STILL,pos.asLong());
        if (!sl.addFreshEntity(survivor)) return;
        state.putUUID("Witness",survivor.getUUID());
        state.putBoolean("Silent",true);
        barrel.setChanged();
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
        tag.putUUID("StudioOrigin",m.origin);
        tag.putLong("Taken",m.now());
        tag.putString("Date",java.time.LocalDate.now().toString());
        tag.putInt("DayTime",(int)(sl.getDayTime()%24000));
        tag.putLong("Day",sl.getDayTime()/24000);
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
        if (f.visitor!=null || f.suppressed>Photos.current.now()) return;
        f.visitor=p.getUUID();
        f.visitAt=Photos.current.now()+52;
    }

    static void tick(Photos m,Photo f) {
        if (f.visitor==null || f.visitAt>m.now()) return;
        var p=m.server.getPlayerList().getPlayer(f.visitor);
        f.visitor=null;
        if (p==null || p.level()==m.studio() || !p.isAlive()) {
            // Leave the first encounter available after an interrupted viewing.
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
            if (y>=8 && y<=52 && x>=30 && x<=97) {
                double radial=Math.hypot((x-58)*.72,y-23);
                int glow=(int)Math.max(0,36-radial);
                color=0x345051+glow*0x10101;
                if (y>=49) color=0x3f332c;
            }
            if (y>=55 && y<62 && (x+y*4)%22<2) color=0x392c24;
            if (y>=5 && y<=54 && (u==25 || u==6)) color=0xc6a16c;
            if ((x==6 || x==121) && y>62 && y<69) color=0x99784d;
            int light=(u<26 && y<54?u%6*3:0)+((x*97+y*13)%9)-4;
            int packed=(((color>>16)+light)&248)<<8 | ((((color>>8)&255)+light)&252)<<3 | (((color&255)+light)>>3);
            int i=(y*128+x)*2;
            result[i]=(byte)(packed>>8);
            result[i+1]=(byte)packed;
        }
        return result;
    }
}
