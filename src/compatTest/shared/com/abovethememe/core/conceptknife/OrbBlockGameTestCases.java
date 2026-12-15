package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class OrbBlockGameTestCases {
    private static final String XP="relation:xp", RECALL="relation:recall:xp:";
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner;
    private final BlockPos base,src,dst;
    private final Focus self;

    OrbBlockGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        base=h.absolutePos(new BlockPos(4,4,4));
        src=base.east();
        dst=src.east();
        owner=ActionRouteGameTest.player(h,base.south(3));
        self=ConceptRules.self(owner);
    }

    private Focus block(BlockPos at) { return ConceptRules.block(owner,at); }
    private boolean attached(Focus f) {
        long rows=ConceptRules.entries(f).stream().filter(e->!e.severed() && e.keyId().startsWith(RECALL)).count();
        h.assertTrue(rows<=1,"Duplicate XP endpoint at "+f.pos());
        return rows==1;
    }

    private ItemStack cut(Focus f,String key) {
        owner.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        var row=ConceptRules.entries(f).stream().filter(e->!e.severed() && e.keyId().startsWith(key))
                .findFirst().orElseThrow(()->new AssertionError("Missing "+key+" at "+f.pos()));
        var packet=new SeverTraitRequestPacket(f.mode(),f.self()?owner.getId():-1,f.pos(),row.kind(),0,row.keyId(),0);
        h.assertTrue(ConceptRules.cut(f,packet) && !ConceptRules.cut(f,packet),"XP cut not single-use "+row.keyId());
        var bag=owner.getInventory();
        h.assertTrue(bag.countItem(ModItems.JSON_TRAIT_PAPER.get())==1,"Expected one XP paper");
        for (int i=0;i<36;i++) if (ConceptRules.key(bag.getItem(i)).equals(XP))
            return reload(bag.removeItemNoUpdate(i));
        throw new AssertionError("Missing XP paper");
    }

    private void useOn(BlockPos at,ItemStack stack) {
        owner.setItemInHand(MAIN_HAND,stack);
        var hit=new BlockHitResult(Vec3.atCenterOf(at).add(0,.5,0),Direction.UP,at,false);
        h.assertTrue(stack.useOn(new UseOnContext(owner,MAIN_HAND,hit)).consumesAction() && stack.isEmpty(),
                "XP item placement failed at "+at);
    }

    // A probe on the X bisector is pulled in opposite directions before and after a one-cell push.
    // A fresh orb for each observation avoids mistaking inertia from the prior pull for a live endpoint.
    private void probe(int sign,Runnable next) {
        var point=Vec3.atCenterOf(src).add(.5,0,3);
        var orb=new ExperienceOrb(level,point.x,point.y,point.z,17);
        orb.setNoGravity(true);
        orb.setDeltaMovement(Vec3.ZERO);
        h.assertTrue(level.addFreshEntity(orb),"Cannot spawn XP probe");
        h.runAfterDelay(3,()->{
            double dx=orb.getX()-point.x;
            double dz=orb.getZ()-point.z;
            h.assertTrue(orb.isAlive() && orb.getValue()==17 && orb.tickCount>0,"Probe not ticking or XP lost");
            h.assertTrue(sign==0 ? Math.abs(dx)+Math.abs(dz)<.001 : dx*sign>.01 && dz<-.1,
                    "Wrong XP motion. Expected X sign "+sign+", got "+dx+", "+dz);
            orb.discard();
            next.run();
        });
    }

    private void finish(ItemStack paper,String result) {
        owner.setItemInHand(MAIN_HAND,paper);
        paper.use(level,owner,MAIN_HAND);
        h.assertTrue(paper.isEmpty() && RelationBook.get(level).current(owner.getUUID(),RelationBook.MAGNET)==null
                && !attached(block(src)) && !attached(block(dst)),"Stale XP relation on return");
        System.out.println("ORB_BLOCK_"+result);
        h.succeed();
    }

    void harvest() {
        var sheet=cut(self,XP);
        var bag=owner.getInventory();
        var stack=new ItemStack(Items.OAK_PLANKS,4);
        bag.setItem(8,stack);
        h.assertTrue(sheet.overrideStackedOnOther(new Slot(bag,8,0,0),ClickAction.SECONDARY,owner)
                && sheet.isEmpty() && stack.getCount()==3 && !attached(held(owner,stack)),"Failed to split one plank");
        int slot=-1;
        for (int i=0;i<36;i++) if (bag.getItem(i).is(Items.OAK_PLANKS) && bag.getItem(i).getCount()==1) slot=i;
        h.assertTrue(slot>=0,"Missing single XP plank");
        var unit=reload(bag.removeItemNoUpdate(slot));
        h.assertTrue(attached(held(owner,unit)),"XP lost during item reload");
        level.setBlockAndUpdate(src.below(),Blocks.STONE.defaultBlockState());
        var stale=unit.copy();
        useOn(src.below(),unit);
        h.assertTrue(attached(block(src)) && !attached(held(owner,stale)),"XP lost or duplicated on placement");
        level.setBlockAndUpdate(dst.below(),Blocks.STONE.defaultBlockState());
        useOn(dst.below(),stale);
        h.assertTrue(!attached(block(dst)) && attached(block(src)),"Old stack hijacked the placed endpoint");
        level.setBlockAndUpdate(dst,Blocks.AIR.defaultBlockState());
        probe(-1,()->{
            h.assertTrue(owner.gameMode.destroyBlock(src) && !attached(block(src)),"XP remained at harvest site");
            var drops=level.getEntitiesOfClass(ItemEntity.class,new AABB(src).inflate(1));
            h.assertTrue(drops.size()==1 && drops.get(0).getItem().is(Items.OAK_PLANKS)
                    && drops.get(0).getItem().getCount()==1,"Expected one XP plank drop");
            var drop=drops.get(0);
            var ticket=RelationBook.get(level).current(owner.getUUID(),RelationBook.MAGNET);
            h.assertTrue(ticket==RelationCuts.magnet(RelationBook.get(level),drop.getItem()),"Harvest changed owner");
            drop.setPos(Vec3.atCenterOf(dst));
            drop.setNoGravity(true);
            drop.setDeltaMovement(Vec3.ZERO);
            probe(1,()->{
                var loot=reload(drop.getItem());
                drop.discard();
                h.assertTrue(attached(held(owner,loot)),"Lost XP endpoint on harvest");
                useOn(src.below(),loot);
                var recovered=cut(block(src),RECALL);
                probe(0,()->finish(recovered,"HARVEST stack=3+1 stale_place=off placed=west drop=east replant=1 recut=1"));
            });
        });
    }

    void piston() {
        level.setBlockAndUpdate(base,Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING,Direction.EAST));
        level.setBlockAndUpdate(src,Blocks.GLASS.defaultBlockState());
        useOn(src,cut(self,XP));
        level.setBlockAndUpdate(base.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.runAfterDelay(7,()->{
            h.assertTrue(level.getBlockState(dst).is(Blocks.GLASS) && attached(block(dst)) && !attached(block(src)),
                    "XP endpoint did not move with glass");
            probe(1,()->{
                level.setBlockAndUpdate(base.west(),Blocks.AIR.defaultBlockState());
                h.runAfterDelay(7,()->{
                    h.assertTrue(level.getBlockState(src).is(Blocks.GLASS) && attached(block(src)) && !attached(block(dst)),
                            "XP endpoint did not return with glass");
                    probe(-1,()->finish(cut(block(src),RECALL),"PISTON push=east pull=west recut=1 value=17"));
                });
            });
        });
    }

    void replacement() {
        level.setBlockAndUpdate(src,Blocks.GLASS.defaultBlockState());
        var paper=cut(self,XP);
        var stale=paper.copy();
        useOn(src,paper);
        h.assertTrue(attached(block(src)),"No XP endpoint before replacement");
        level.setBlockAndUpdate(src,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(src,Blocks.GLASS.defaultBlockState());
        h.assertTrue(!attached(block(src)),"Replacement glass inherited XP");
        probe(0,()->{
            var recovered=cut(self,RECALL);
            h.assertTrue(!ConceptRules.apply(block(src),stale),"Stale paper reactivated replaced glass");
            level.setBlockAndUpdate(dst,Blocks.GLASS.defaultBlockState());
            useOn(dst,recovered);
            probe(1,()->{
                var last=cut(self,RECALL);
                h.assertTrue(!attached(block(dst)),"X left a live block endpoint");
                probe(0,()->finish(last,"REPLACE same_block=inactive old_paper=invalid new=east recall=inactive"));
            });
        });
    }
}
