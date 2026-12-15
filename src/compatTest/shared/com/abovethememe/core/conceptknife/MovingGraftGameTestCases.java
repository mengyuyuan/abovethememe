package com.abovethememe.core.conceptknife;

import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.phys.AABB;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.core.conceptknife.BlockUiGraftManager.*;

final class MovingGraftGameTestCases {
    private static final class Rig {
        final GameTestHelper h;
        final ServerLevel level;
        final BlockPos base,src,dst;
        final BlockSeverSavedData data;

        Rig(GameTestHelper h) {
            this.h=h;
            level=h.getLevel();
            base=h.absolutePos(new BlockPos(3,4,3));
            src=base.east();
            dst=src.east();
            data=BlockSeverSavedData.get(level);
        }
        void put(BlockPos at,Block b) { level.setBlockAndUpdate(at,b.defaultBlockState()); }
        void piston(BlockPos at,boolean sticky,Direction face) {
            var block=sticky ? Blocks.STICKY_PISTON : Blocks.PISTON;
            level.setBlockAndUpdate(at,block.defaultBlockState().setValue(PistonBaseBlock.FACING,face));
        }
        void mount(BlockPos at,int count) {
            var paper=JsonTraitPaperItem.createBlockUiPaper("minecraft:chest","Chest",null,true,new CompoundTag(),"",0L);
            h.assertTrue(graftUiPaperOntoBlock(level,ActionRouteGameTest.player(h,base.south(2)),at,paper),"mount failed");
            var chest=(Container)peekVirtual(level,at);
            chest.setItem(0,new ItemStack(Items.DIAMOND,count));
            getServerGraft(level,at).machineData.putInt("pending",count);
        }
        void contents(BlockPos at,int count,UUID mount) {
            var record=getServerGraft(level,at);
            var be=peekVirtual(level,at);
            h.assertTrue(record!=null && record.mountId.equals(mount) && record.machineData.getInt("pending")==count
                    && be instanceof Container && be.getBlockPos().equals(at),"machine identity lost "+at);
            var stack=((Container)be).getItem(0);
            h.assertTrue(stack.is(Items.DIAMOND) && stack.getCount()==count,"crossed inventories "+stack);
        }
        void mark(BlockPos at) {
            data.setMask(at,BLOCK_HARDNESS);
            applyBlockGraft(level,at,GRAFT_LIGHT,1.5f,11);
        }
        void check(BlockPos at) {
            var graft=data.getGraft(at);
            h.assertTrue(graft!=null && graft.light()==11 && data.getMask(at)==BLOCK_HARDNESS
                    && getMask(level,at)==BLOCK_HARDNESS && getGraftMask(level,at)==GRAFT_LIGHT
                    && !PistonTransit.moving(level,at),"missing mark "+at+" "+level.getBlockState(at));
        }
        void clear(BlockPos at) {
            h.assertTrue(data.getMask(at)==0 && data.getGraft(at)==null && !data.pistons.bound(at)
                    && getServerGraft(level,at)==null && peekVirtual(level,at)==null,"stale source "+at);
        }
        void done(String name) {
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new AABB(base).inflate(4)).isEmpty(),"duplicate drops");
            System.out.println("MOVE_"+name);
            h.succeed();
        }
    }

    static void chests(GameTestHelper h) {
        var r=new Rig(h);
        r.piston(r.base,true,Direction.EAST);
        r.put(r.src,Blocks.GLASS);
        r.put(r.dst,Blocks.GLASS);
        r.mark(r.src);
        r.mount(r.src,7);
        r.mount(r.dst,23);
        var one=getServerGraft(r.level,r.src).mountId;
        var two=getServerGraft(r.level,r.dst).mountId;
        r.put(r.base.west(),Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(6,()->{
            r.clear(r.src);
            r.check(r.dst);
            r.contents(r.dst,7,one);
            r.contents(r.dst.east(),23,two);
            r.put(r.base.west(),Blocks.AIR);
            h.runAfterDelay(7,()->{
                r.clear(r.dst);
                r.check(r.src);
                r.contents(r.src,7,one);
                r.contents(r.dst.east(),23,two);
                r.done("CHESTS push=7,23 pull=7,_,23 mount=same drops=0");
            });
        });
    }

    static void blocked(GameTestHelper h) {
        var r=new Rig(h);
        r.piston(r.base,false,Direction.EAST);
        r.put(r.src,Blocks.GLASS);
        r.mount(r.src,13);
        r.mark(r.src);
        var id=getServerGraft(r.level,r.src).mountId;
        r.put(r.dst,Blocks.OBSIDIAN);
        r.put(r.base.west(),Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(6,()->{
            r.contents(r.src,13,id);
            r.check(r.src);
            r.clear(r.dst);
            r.put(r.base.west(),Blocks.AIR);
            r.put(r.dst,Blocks.AIR);
            h.assertTrue(PistonDrive.move(r.level,r.src,Direction.EAST,null,false),"handheld denied");
            h.runAfterDelay(6,()->{
                r.clear(r.src);
                r.contents(r.dst,13,id);
                r.check(r.dst);
                r.done("BLOCKED obsidian=unchanged handheld=13");
            });
        });
    }

    static void signal(GameTestHelper h) {
        var r=new Rig(h);
        r.piston(r.base,false,Direction.EAST);
        r.put(r.src,Blocks.GLASS);
        var book=CircuitParts.book(r.level);
        var sheet=new CircuitParts.Sheet(CircuitParts.Part.DELAY,8,UUID.randomUUID());
        h.assertTrue(book.give(r.level,r.src,Direction.SOUTH,sheet),"delay rejected");
        r.put(r.src.north(),Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(2,()->r.put(r.base.west(),Blocks.REDSTONE_BLOCK));
        h.runAfterDelay(4,()->{
            h.assertTrue(PistonTransit.moving(r.level,r.dst),"missing active flight");
            var tag=new CompoundTag();
            r.data.pistons.save(tag);
            var copy=new PistonParts.Book();
            copy.load(tag);
            h.assertTrue(!copy.flights.empty() && copy.circuits.bound(r.dst) && !copy.circuits.bound(r.src),"flight save");
        });
        h.runAfterDelay(10,()->{
            r.clear(r.src);
            h.assertTrue(r.level.getSignal(r.dst,Direction.NORTH)==15 && book.signal(r.src,Direction.NORTH)==0,"edge missing");
        });
        h.runAfterDelay(19,()->{
            h.assertTrue(r.level.getSignal(r.dst,Direction.NORTH)==0 && book.bound(r.dst),"output stuck");
            r.done("SIGNAL queued=1 old=0 new=15,0 flight=save/load");
        });
    }

    static void limit(GameTestHelper h) {
        var r=new Rig(h);
        var control=r.base.south(5);
        for (var pos:new BlockPos[]{r.base,control}) {
            r.piston(pos,false,Direction.UP);
            for (int i=1;i<=13;i++) r.put(pos.above(i),Blocks.GLASS);
        }
        r.mark(r.base.above(12));
        for (var pos:new BlockPos[]{r.base,control}) r.put(pos.below(),Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(6,()->{
            r.check(r.base.above(12));
            for (var pos:new BlockPos[]{r.base,control}) {
                h.assertTrue(r.level.getBlockState(pos.above()).is(Blocks.GLASS),"13 moved");
                r.put(pos.below(),Blocks.AIR);
                r.put(pos.above(13),Blocks.AIR);
                r.put(pos.below(),Blocks.REDSTONE_BLOCK);
            }
            h.runAfterDelay(7,()->{
                r.check(r.base.above(13));
                r.clear(r.base.above(12));
                for (int i=0;i<=13;i++) h.assertTrue(r.level.getBlockState(r.base.above(i))
                        .equals(r.level.getBlockState(control.above(i))),"control mismatch "+i);
                r.done("LIMIT 13=blocked 12=moved vanilla=match");
            });
        });
    }

    static void stickySides(GameTestHelper h) {
        var r=new Rig(h);
        var control=r.base.south(5);
        for (var pos:new BlockPos[]{r.base,control}) {
            r.piston(pos,false,Direction.EAST);
            r.put(pos.east(),Blocks.SLIME_BLOCK);
            r.put(pos.east().south(),Blocks.HONEY_BLOCK);
            r.put(pos.east().north(),Blocks.GLASS);
        }
        r.mark(r.src.north());
        r.mark(r.src.south());
        for (var pos:new BlockPos[]{r.base,control}) r.put(pos.west(),Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(7,()->{
            r.clear(r.src.north());
            r.check(r.dst.north());
            r.check(r.src.south());
            for (int x=1;x<=2;x++) for (int z=-1;z<=1;z++)
                h.assertTrue(r.level.getBlockState(r.base.offset(x,0,z))
                        .equals(r.level.getBlockState(control.offset(x,0,z))),"slime/honey mismatch");
            r.done("SIDES slime=carried honey=stayed vanilla=match");
        });
    }

    static void shortPulse(GameTestHelper h) {
        var r=new Rig(h);
        var other=r.base.south(5);
        var bases=new BlockPos[]{r.base,r.base.south(2),other,other.south(2)};
        for (var pos:bases) {
            r.piston(pos,pos.getZ()>=other.getZ(),Direction.EAST);
            r.put(pos.east(),Blocks.GLASS);
        }
        r.mark(r.src);
        r.mark(other.east());
        for (var pos:bases) r.put(pos.west(),Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(1,()->{for (var pos:bases) r.put(pos.west(),Blocks.AIR);});
        h.runAfterDelay(9,()->{
            for (var pos:new BlockPos[]{r.base,other}) {
                for (int x=0;x<=2;x++) h.assertTrue(r.level.getBlockState(pos.east(x))
                        .equals(r.level.getBlockState(pos.south(2).east(x))),"short pulse mismatch");
                r.check(pos.east(2));
                r.clear(pos.east());
            }
            r.done("PULSE ticks=1 plain=match sticky=match");
        });
    }
    static void anchors(GameTestHelper h) {
        var r=new Rig(h);
        var far=r.base.south(5);
        r.piston(r.base,false,Direction.EAST);
        r.put(r.src,Blocks.GLASS);
        r.put(far,Blocks.GOLD_BLOCK);
        var world=WorldConceptSavedData.get(r.level.getServer());
        var dim=r.level.dimension().location().toString();
        world.addPortalPair(r.level.getServer(),dim,r.src,dim,far);
        applyBlockGraft(r.level,r.src,GRAFT_PORTAL_LINK,1.5f,8);
        applyBlockGraft(r.level,far,GRAFT_PORTAL_LINK,1.5f,8);
        world.addBlockStormCloud(r.level.getServer(),dim,r.src,false);
        var owner=UUID.randomUUID();
        WorldConceptHandler.createTimeStopZone(r.level,r.src.getCenter(),1.5f,80,owner,r.src);
        r.put(r.base.west(),Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(7,()->{
            r.clear(r.src);
            h.assertTrue(world.findPortalPartner(dim,r.src)==null && world.findPortalPartner(dim,far).pos().equals(r.dst)
                    && world.findPortalPartner(dim,r.dst).pos().equals(far),"gate address");
            h.assertTrue(world.getBlockStormClouds().stream().anyMatch(c->c.pos()==r.dst.asLong() && !c.thunder()),"cloud lost");
            h.assertTrue(world.getTimeStopZones().stream().anyMatch(z->owner.equals(z.ownerUuid)
                    && z.anchorBlockPos==r.dst.asLong() && z.x==r.dst.getX()+.5 && z.remainingTicks<80),"zone lost");
            clearBlockMask(r.level,r.dst);
            h.assertTrue(world.findPortalPartner(dim,far)==null && !hasGraftFlag(r.level,far,GRAFT_PORTAL_LINK),"gate cleanup");
            r.done("ANCHOR gate=both cloud=moved time=retained detach=both");
        });
    }

    static void route(GameTestHelper h) {
        var r=new Rig(h);
        var p=ActionRouteGameTest.player(h,r.base.south(2));
        r.piston(r.base,false,Direction.EAST);
        r.put(r.src,Blocks.STONE_BRICKS);
        var paper=PistonParts.Part.PUSH.sheet();
        var config=new ActionSettings(0).with(ActionSettings.WALL,ActionSettings.RISE);
        ActionRouteGameTest.edit(h,ActionRouteGameTest.held(p,paper),config.bits());
        ActionRouteGameTest.attach(h,ConceptRules.block(p,r.src).on(Direction.SOUTH),paper);
        var id=ActionSites.at(r.level,r.src);
        r.put(r.base.west(),Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(7,()->{
            r.clear(r.src);
            h.assertTrue(id!=null && id.equals(ActionSites.at(r.level,r.dst)),"address changed");
            r.put(r.dst.south(),Blocks.GOLD_BLOCK);
            r.put(r.dst.north(),Blocks.REDSTONE_BLOCK);
            h.runAfterDelay(7,()->{
                h.assertTrue(r.level.getBlockState(r.dst.south(2)).is(Blocks.GOLD_BLOCK),"routed push lost");
                ActionRouteGameTest.cut(h,ConceptRules.block(p,r.dst));
                r.clear(r.dst);
                r.done("ROUTE id=same power=new facing=south taken=once");
            });
        });
    }

    static void pending(GameTestHelper h) {
        var r=new Rig(h);
        var p=ActionRouteGameTest.player(h,r.base.south(2));
        r.piston(r.base,false,Direction.EAST);
        r.put(r.src,Blocks.GLASS);
        var source=ConceptRules.block(p,r.src).on(Direction.SOUTH);
        h.assertTrue(PistonDrive.toggle(source,PistonParts.Part.PUSH,true),"push rejected");
        var delay=new CircuitParts.Sheet(CircuitParts.Part.DELAY,8,UUID.randomUUID());
        h.assertTrue(CircuitParts.book(r.level).give(r.level,r.src,Direction.WEST,delay),"delay rejected");
        r.put(r.src.south(),Blocks.IRON_BLOCK);
        r.put(r.dst.south(),Blocks.GOLD_BLOCK);
        r.put(r.src.north(),Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(2,()->r.put(r.base.west(),Blocks.REDSTONE_BLOCK));
        h.runAfterDelay(6,()->{
            r.clear(r.src);
            h.assertTrue(r.level.getBlockState(r.dst.south()).is(Blocks.GOLD_BLOCK),"early push");
        });
        h.runAfterDelay(20,()->{
            h.assertTrue(r.level.getBlockState(r.src.south()).is(Blocks.IRON_BLOCK)
                    && r.level.getBlockState(r.dst.south(2)).is(Blocks.GOLD_BLOCK),"queued stroke missed");
            r.done("PENDING old=iron new=gold+1 delay=8");
        });
    }
}
