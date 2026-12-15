package com.abovethememe.photo;

import com.abovethememe.capability.flat2d.*;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.dayun.*;
import com.abovethememe.network.Flat2dInputPacket;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.*;
import static net.minecraft.core.Direction.*;

/** Two adjacent surfaces, two independent prints and a real seam through a gap. */
final class PhotoWalkTest {
    static final BlockPos a=new BlockPos(4,-57,6),b=new BlockPos(11,-57,6);
    private static Photo red,blue;
    private static ItemFrame other;
    private static volatile int phase;
    private static int last,age;
    private static void check(boolean yes,String why) {
        if (!yes) throw new AssertionError("Walk "+phase+" "+why);
    }
    private static void next(String label) {
        System.out.println("WALK-STEP "+phase+" "+label);
        phase++;
    }
    static void tick(Minecraft mc,int tick) {
        var server=mc.getSingleplayerServer();
        if (phase>=6 || tick>580) {
            if (phase!=6) System.out.println("WALK-FAIL phase="+phase);
            mc.stop();
            return;
        }
        if (last!=phase) { last=phase; age=0; }
        int frame=++age;
        int expected=phase;
        if (frame==18 && phase!=0) Screenshot.grab(mc.gameDirectory,"walk-"+phase+".png",mc.getMainRenderTarget(),s->{});
        if (frame<28) return;
        server.execute(()->{
            if (phase!=expected) return;
            try { step(server.getPlayerList().getPlayers().get(0),frame); }
            catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }
    static Photo print(Photos m,Block color) {
        var sl=m.server.overworld();
        var center=new BlockPos(8,-60,12);
        for (int x=3;x<=13;x++) for (int z=8;z<=15;z++) sl.setBlock(new BlockPos(x,-61,z),color.defaultBlockState(),2);
        var n=new CompoundTag();
        n.putLong("Center",center.asLong());
        n.putString("Title",color.getDescriptionId());
        new PhotoLens(new Vec3(8.5,-58.38,9.5),0,24,.7,16./9).save(n);
        var f=m.album.create(n);
        Scene.add(f,sl,f.key(center));
        return f;
    }
    static ItemFrame mount(ServerLevel sl,Photo f,BlockPos support) {
        var frame=new ItemFrame(sl,support.north(),NORTH);
        frame.setItem(PhotoCatalog.paper(f.card()),false);
        check(sl.addFreshEntity(frame),"place frame");
        return frame;
    }
    static void aim(ServerPlayer p,BlockPos pos) {
        p.connection.teleport(pos.getX()+.87,pos.getY()+.5-p.getEyeHeight(),pos.getZ()-2.5,0,0);
    }
    static void move(ServerPlayer p,IFlat2dCapability cap) {
        Flat2dPhysicsHandler.handleClientInput(p,new Flat2dInputPacket(Flat2dInputPacket.Action.SURFACE_MOVE,
                NORTH.get3DDataValue(),cap.getAttachedBlockPos(),0,0,1,-1,0,0));
    }
    static void step(ServerPlayer p,int frame) {
        var m=Photos.current;
        var sl=m.server.overworld();
        var cap=Flat2dCapabilityProvider.get(p).orElseThrow(AssertionError::new);
        if (phase>0) check(cap.is2d() && p.getInventory().countItem(Items.DIAMOND)==3,"lost body or inventory");
        switch (phase) {
            case 0 -> {
                p.setGameMode(GameType.SURVIVAL);
                p.getInventory().clearContent();
                p.getInventory().setItem(6,new ItemStack(Items.DIAMOND,3));
                red=print(m,Blocks.RED_WOOL);
                blue=print(m,Blocks.BLUE_WOOL);
                for (var pos:java.util.List.of(a.west(),a,b)) sl.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
                aim(p,a);
                var sheet=new SurfaceSeams().cut(ConceptRules.block(p,a),"north:east");
                check(!sheet.isEmpty(),"cut");
                aim(p,b);
                check(ConceptRules.apply(ConceptRules.block(p,b),sheet) && SurfaceSeams.ledger(sl).paired(b,NORTH,EAST),"stitch");
                mount(sl,red,a);
                other=mount(sl,blue,b);
                cap.set2d(true);
                cap.setSurfaceMode(SURFACE_CLING);
                check(Flat2dPhysicsHandler.landOnFace(p,cap,a.west(),NORTH),"land");
                next("paired=true");
            }
            case 1 -> {
                if (frame>72) throw new AssertionError("No walk "+p.position()+" "+cap.getSurfaceMode()+" "+cap.getAttachedBlockPos());
                move(p,cap);
                if (m.inside(p)==red) next("walked into red");
            }
            case 2 -> {
                check(m.inside(p)==red && p.level().getBlockState(p.blockPosition().below()).is(Blocks.RED_WOOL),"wrong red floor");
                check(cap.getSurfaceMode()==STANDING_PAPER || cap.getSurfaceMode()==SURFACE_CLING &&
                        cap.getAttachedFace()==UP && cap.getAttachedBlockPos().equals(p.blockPosition().below()),
                        "carried wall into print "+cap.getSurfaceMode()+" "+cap.getAttachedFace());
                PhotoActions.command(p,"exit");
                check(p.level()==sl && cap.getSurfaceMode()==SURFACE_CLING && cap.getAttachedBlockPos().equals(a),"not restored to A");
                next("restored to wall");
            }
            case 3 -> {
                if (frame>72) throw new AssertionError("No seam "+p.position()+" "+cap.getSurfaceMode()+" "+cap.getAttachedBlockPos());
                check(p.level()==sl && cap.getSurfaceMode()==SURFACE_CLING,"bounce");
                move(p,cap);
                if (m.inside(p)==blue) next("seam to blue");
            }
            case 4 -> {
                check(m.inside(p)==blue && p.level().getBlockState(p.blockPosition().below()).is(Blocks.BLUE_WOOL),"wrong blue floor");
                other.discard();
                PhotoActions.command(p,"exit");
                next("frame removed");
            }
            case 5 -> {
                check(m.inside(p)==null && p.level()==sl && !p.isNoGravity() && sl.noCollision(p) &&
                        (p.onGround() || cap.getSurfaceMode()==SURFACE_CLING && cap.getAttachedFace()==UP &&
                        cap.getAttachedBlockPos().equals(p.blockPosition().below())),
                        "missing fallback "+p.position()+" "+cap.getSurfaceMode()+" "+cap.getAttachedFace());
                next("ground");
                System.out.println("WALK-PASS red wall seam blue removed=true body=2d diamonds=3");
            }
        }
    }
}
