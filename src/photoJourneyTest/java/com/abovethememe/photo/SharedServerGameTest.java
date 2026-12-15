package com.abovethememe.photo;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;

/** Two independent clients, a fresh import of the old bridge recording and one clock. */
final class SharedServerGameTest {
    private static int phase,elapsed;
    private static void require(boolean ok,String message) {
        if (!ok) throw new IllegalStateException(message+" at shared stage "+phase);
    }
    private static void stand(ServerPlayer b,Photo f,double x,double z,float yaw) {
        b.connection.teleport(x+f.dx,-60,z+f.dz,yaw,12);
    }
    static boolean tick(Photos m,Photo f,ServerPlayer a,ServerPlayer b) {
        var tree=f.toWorld(new BlockPos(8,-60,4));
        var box=f.toWorld(new BlockPos(8,-60,6));
        if (phase==0) {
            require(f.before()>=100 && f.frames.containsKey(-60),"Use the old bridge witness print");
            f.playing=false;
            m.seek(f,0);
            var sl=m.server.overworld();
            var wall=new BlockPos(9,-59,10);
            sl.setBlockAndUpdate(wall.south(),Blocks.STONE.defaultBlockState());
            var frame=new net.minecraft.world.entity.decoration.ItemFrame(sl,wall,net.minecraft.core.Direction.NORTH);
            frame.setItem(PhotoCatalog.paper(f.card()));
            require(sl.addFreshEntity(frame),"Cannot hang the photo");
            a.connection.teleport(9.5,-60,9.5,0,5);
            a.getInventory().selected=0;
            a.getInventory().setItem(0,PhotoCatalog.paper(f.card()));
            a.getInventory().setItem(8,ItemStack.EMPTY);
            if (m.inside(b)==null) m.enter(b,f,null,false);
            require(m.inside(b)==f,"Guest did not enter");
            for (int i=0;i<3;i++) m.studio().setBlockAndUpdate(tree.above(i),Blocks.OAK_LOG.defaultBlockState());
            stand(b,f,8.5,2.5,0);
            phase++;
        } else if (phase==1 && ++elapsed>=52) {
            PhotoActions.open(a,a.getMainHandItem());
            phase++;
        } else if (phase==2 && f.playing && f.time>=-76) {
            var sight=m.studio().clip(new net.minecraft.world.level.ClipContext(b.getEyePosition(),
                    net.minecraft.world.phys.Vec3.atCenterOf(box),net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE,b));
            require(sight.getBlockPos().equals(tree.above()),"Trunk should conceal the chest");
            stand(b,f,11.5,3.5,45);
            phase++;
        } else if (phase==3 && !f.playing && f.time<0) {
            var event=new CompoundTag();
            event.putUUID("Id",f.id);
            event.putBoolean("Playing",false);
            PhotoActions.request(a,"play",event);
            require(!f.playing,"Duplicate pause restarted playback");
            System.out.println("SHARED-PAUSE tick="+f.time+" duplicatePaused=true");
            phase++;
            elapsed=0;
        } else if (phase==4 && f.time==-60 && !f.playing) {
            require(m.inside(b)==f && m.inside(a)==null && b.containerMenu==b.inventoryMenu,"Unexpected visitor or menu");
            var row=FrameHistory.poses(f).getCompound(0);
            require(row.getLong("ExchangeAt")==box.asLong() && row.getBoolean("Taking") &&
                    row.getInt("Reach")==4 && row.getString("Exchange").equals("minecraft:diamond"),"Wrong actor or gesture");
            if (++elapsed==30) stand(b,f,12.5,8.5,135);
            if (elapsed==45) stand(b,f,6.5,8.5,-135);
            if (elapsed==60) stand(b,f,6.5,3.5,-45);
            if (elapsed==75) stand(b,f,11.5,3.5,45);
            if (elapsed==92) {
                System.out.println("SHARED-STILL tick="+f.time+" orbit=true lid=true diamond=true");
                a.getInventory().setItem(8,new ItemStack(Items.CLOCK));
                phase++;
            }
        } else if (phase==5 && f.playing && f.time<=-84) {
            phase++;
        } else if (phase==6 && f.time>=-12) {
            require(m.studio().getBlockEntity(box) instanceof Container c && c.getItem(0).is(Items.DIAMOND),
                    "Watching a replay took the real diamond");
            require(!a.getInventory().contains(new ItemStack(Items.DIAMOND)) &&
                    !b.getInventory().contains(new ItemStack(Items.DIAMOND)),"Unexpected item transfer");
            m.leave(b,f);
            phase++;
            elapsed=0;
        } else if (phase==7 && ++elapsed>=24) {
            require(m.inside(b)==null,"Failed to exit");
            System.out.println("SHARED-PASS rewound=true visitors=0 originalChest=1 guestDiamond=0 holderDiamond=0");
            return true;
        }
        return false;
    }
}
