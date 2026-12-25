package com.abovethememe.core.longji;

import com.abovethememe.entity.DragonCarriage;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Test the actual Player.attack injection and server-bound riding inputs, on both loaders. */
final class InchDriveTest {
    private InchDriveTest() {}
    // A template can span four chunks. Request them before starting the timed inputs.
    static boolean arenaReady(GameTestHelper h) {
        var world=h.getLevel();
        boolean ready=true;
        for(int x:new int[]{0,11}) for(int z:new int[]{0,11}) {
            var pos=h.absolutePos(new BlockPos(x,2,z));
            if(world.isPositionEntityTicking(pos)) continue;
            world.getChunkSource().addRegionTicket(TicketType.PORTAL,new ChunkPos(pos),3,pos);
            world.getChunkAt(pos);
            ready=false;
        }
        return ready;
    }

    static void begin(GameTestHelper h,ServerPlayer p) {
        var world=h.getLevel();
        var origin=h.absolutePos(new BlockPos(5,2,2));
        if(!arenaReady(h)) {
            h.runAfterDelay(1,()->begin(h,p));
            return;
        }
        for(int x=-4;x<=4;x++) for(int z=-1;z<=8;z++)
            world.setBlockAndUpdate(origin.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        var start=Vec3.atBottomCenterOf(origin);
        p.moveTo(start);
        p.setYRot(0);
        p.setXRot(22);
        p.setGameMode(GameType.SURVIVAL);
        h.assertTrue(!DragonCarriage.toggle(p),"unbound drive");
        h.assertTrue(SpineBody.fuse(p,new ItemStack(ModItems.DRAGON_SPINE.get())),"fuse");
        var pig=EntityType.PIG.create(world);
        pig.setNoAi(true);
        pig.moveTo(start.add(0,0,2));
        world.addFreshEntity(pig);
        pig.setInvulnerable(true);
        p.attack(pig);
        h.assertTrue(InchStrike.rank(p)==0,"immune hit counted");
        pig.setInvulnerable(false);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.STICK));
        p.attack(pig);
        h.assertTrue(InchStrike.rank(p)==0,"weapon counted");
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        for(int i=0;i<10;i++) {
            pig.setHealth(10);
            pig.invulnerableTime=0;
            p.attack(pig);
            h.assertTrue(pig.getHealth()<10 && pig.getHealth()>=6,"damage changed "+pig.getHealth());
            h.assertTrue(InchStrike.rank(p)==Math.min(i+1,9),"incorrect chain "+InchStrike.rank(p));
        }
        pig.discard();
        h.assertTrue(DragonCarriage.toggle(p),"normal drive");
        var cart=(DragonCarriage)p.getVehicle();
        h.assertTrue(cart!=null && Math.abs(p.getY()-cart.getY()-DragonCarriage.SEAT)<.01,"driver position");
        p.setPlayerInput(0,1,false,false);
        h.runAfterDelay(5,()->{
            h.assertTrue(cart.getZ()>start.z+.55 && cart.onGround(),"throttle "+cart.position());
            p.setPlayerInput(1,1,true,false);
        });
        h.runAfterDelay(8,()->{
            h.assertTrue(cart.getY()>start.y+.28 && cart.getYRot()<-2,"jump and turn "+cart.position());
            p.setPlayerInput(0,-1,false,false);
        });
        h.runAfterDelay(12,()->{
            h.assertTrue(cart.getDeltaMovement().z<0,"reverse "+cart.getDeltaMovement());
            h.assertTrue(DragonCarriage.toggle(p) && cart.isRemoved() && !p.isPassenger(),"dismount");
            p.moveTo(start);
        });
        // A three-deep pond with a solid bank. No manual vertical input.
        h.runAfterDelay(13,()->{
            for(int x=-1;x<=1;x++) for(int z=-1;z<=2;z++) for(int y=-1;y<=1;y++)
                world.setBlockAndUpdate(origin.offset(x,y,z),Blocks.WATER.defaultBlockState());
            for(int x=-1;x<=1;x++) for(int z=3;z<=7;z++) for(int y=0;y<=1;y++)
                world.setBlockAndUpdate(origin.offset(x,y,z),Blocks.STONE.defaultBlockState());
            p.moveTo(start);
            p.setYRot(0);
            h.assertTrue(DragonCarriage.toggle(p),"submerged mount");
        });
        h.runAfterDelay(23,()->{
            h.assertTrue(p.getVehicle().getY()>start.y+1.94,"surface "+p.getVehicle().position());
            p.setPlayerInput(0,1,false,false);
        });
        h.runAfterDelay(28,()->p.setPlayerInput(0,1,false,false));
        h.runAfterDelay(33,()->{
            var boat=p.getVehicle();
            h.assertTrue(boat.getZ()>start.z+3.3 && boat.getY()>start.y+1.94,"bank "+boat.position());
            DragonCarriage.toggle(p);
            p.moveTo(start.add(0,2,4));
        });
        h.runAfterDelay(35,()->{
            h.assertTrue(InchStrike.rank(p)==0,"combo expiry");
            SpineBody.complete(p);
            SpineBody.update(p);
            h.assertTrue(SpineBody.giant(p) && DragonCarriage.toggle(p),"giant drive");
            var giant=p.getVehicle();
            h.assertTrue(giant.getBbHeight()>3.9,"giant clearance");
            h.assertTrue(DragonCarriage.toggle(p) && giant.isRemoved() && SpineBody.giant(p),"giant lost");
            h.assertTrue(DragonCarriage.toggle(p),"remount");
            var last=p.getVehicle();
            var original=SpineBody.sever(p,SpineBody.seal(p).toString());
            h.assertTrue(original.is(ModItems.DRAGON_SPINE.get()) && last.isRemoved() && !p.isPassenger()
                    && !SpineBody.visible(p) && !SpineBody.giant(p),"sever while driving");
            h.succeed();
        });
    }
}
