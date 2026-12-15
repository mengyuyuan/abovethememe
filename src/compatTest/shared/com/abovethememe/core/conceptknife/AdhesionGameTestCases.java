package com.abovethememe.core.conceptknife;

import com.abovethememe.network.AdhesionStrokePacket;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.phys.AABB;

import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;

final class AdhesionGameTestCases {
    private static final class Rig {
        final GameTestHelper h;
        final ServerLevel level;
        final ServerPlayer actor;
        final BlockPos base,src,dst,donor;
        final Adhesion rules=new Adhesion();

        Rig(GameTestHelper h,boolean sticky) {
            this.h=h;
            level=h.getLevel();
            base=h.absolutePos(new BlockPos(4,4,5));
            src=base.east();
            dst=src.east();
            donor=base.west(2).north(2);
            actor=ActionRouteGameTest.player(h,base.south(3));
            var piston=sticky ? Blocks.STICKY_PISTON : Blocks.PISTON;
            level.setBlockAndUpdate(base,piston.defaultBlockState().setValue(PistonBaseBlock.FACING,Direction.EAST));
        }
        void put(BlockPos at,Block block) { level.setBlockAndUpdate(at,block.defaultBlockState()); }
        void power(boolean on) { put(base.west(),on ? Blocks.REDSTONE_BLOCK : Blocks.AIR); }
        void expect(BlockPos at,Block block) {
            var state=level.getBlockState(at);
            h.assertTrue(state.is(block),"Expected "+block+" at "+at+", saw "+state);
        }
        String row(BlockPos at,String action) {
            var rows=ConceptRules.entries(ConceptRules.block(actor,at)).stream()
                    .filter(e->!e.severed() && e.keyId().startsWith("adhesion:"+action+"/")).toList();
            h.assertTrue(rows.size()<=1,"Duplicate adhesion rows "+rows);
            return rows.isEmpty() ? "" : rows.get(0).keyId().substring("adhesion:".length());
        }
        ItemStack take(BlockPos at,String action) {
            var key=row(at,action);
            h.assertTrue(!key.isEmpty(),"Missing adhesion "+action+" at "+at);
            var focus=ConceptRules.block(actor,at);
            var paper=rules.cut(focus,key);
            h.assertTrue(paper.getCount()==1 && rules.cut(focus,key).isEmpty()
                    && row(at,action).isEmpty(),"Duplicate or missing paper "+key);
            return reload(paper);
        }
        void give(BlockPos at,ItemStack paper) {
            h.assertTrue(ConceptRules.apply(ConceptRules.block(actor,at),paper) && paper.isEmpty(),
                    "Cannot apply "+ConceptRules.key(paper)+" at "+at);
        }
        void proxy(BlockPos source,Block sourceBlock,BlockPos host) {
            put(source,sourceBlock);
            put(host,Blocks.GLASS);
            give(host,take(source,"cut"));
        }
        void bounce(BlockPos at) {
            var pig=EntityType.PIG.create(level);
            pig.setPos(at.getX()+.5,at.getY()+1,at.getZ()+.5);
            pig.setDeltaMovement(0,-.75,0);
            level.getBlockState(at).getBlock().updateEntityAfterFallOn(level,pig);
            h.assertTrue(Math.abs(pig.getDeltaMovement().y-.75)<1e-6,"Slime lost its bounce at "+at);
        }
        void done(String result) {
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new AABB(base).inflate(4)).isEmpty(),"Unexpected drops");
            System.out.println("ADHERE_"+result);
            h.succeed();
        }
    }

    static void detached(GameTestHelper h) {
        var r=new Rig(h,false);
        r.put(r.src,Blocks.SLIME_BLOCK);
        r.put(r.src.north(),Blocks.IRON_BLOCK);
        r.bounce(r.src);
        var paper=r.take(r.src,"cut");
        r.bounce(r.src);
        r.power(true);
        h.runAfterDelay(7,()->{
            r.expect(r.dst,Blocks.SLIME_BLOCK);
            r.expect(r.src.north(),Blocks.IRON_BLOCK);
            r.expect(r.dst.north(),Blocks.AIR);
            r.bounce(r.dst);
            h.assertTrue(r.row(r.dst,"cut").isEmpty(),"Missing part grew back during push");
            r.give(r.dst,paper);
            h.assertTrue(!r.row(r.dst,"cut").isEmpty(),"Moved native block did not accept its part");
            r.done("DETACHED slime=moved side=stayed bounce=0.75 restored=1");
        });
    }

    static void returnTrip(GameTestHelper h) {
        var r=new Rig(h,true);
        r.proxy(r.donor,Blocks.SLIME_BLOCK,r.src);
        r.put(r.src.north(),Blocks.GLASS);
        r.put(r.src.south(),Blocks.HONEY_BLOCK);
        r.power(true);
        h.runAfterDelay(7,()->{
            r.expect(r.dst,Blocks.GLASS);
            r.expect(r.src.north(),Blocks.AIR);
            r.expect(r.dst.north(),Blocks.GLASS);
            r.expect(r.src.south(),Blocks.HONEY_BLOCK);
            r.expect(r.dst.south(),Blocks.AIR);
            h.assertTrue(!r.row(r.dst,"take").isEmpty() && r.row(r.src,"take").isEmpty(),"Push lost ownership");
            r.power(false);
            h.runAfterDelay(7,()->{
                r.expect(r.src,Blocks.GLASS);
                r.expect(r.src.north(),Blocks.GLASS);
                r.expect(r.dst,Blocks.AIR);
                r.expect(r.dst.north(),Blocks.AIR);
                r.expect(r.src.south(),Blocks.HONEY_BLOCK);
                h.assertTrue(r.row(r.dst,"take").isEmpty(),"Stale address after pull");
                r.give(r.donor,r.take(r.src,"take"));
                h.assertTrue(!r.row(r.donor,"cut").isEmpty(),"Original slime still hollow");
                r.power(true);
                h.runAfterDelay(7,()->{
                    r.expect(r.dst,Blocks.GLASS);
                    r.expect(r.src.north(),Blocks.GLASS);
                    r.expect(r.dst.north(),Blocks.AIR);
                    r.done("RETURN push=glass pull=glass honey=stayed restored=slime recut=once");
                });
            });
        });
    }

    static void families(GameTestHelper h) {
        var r=new Rig(h,false);
        r.proxy(r.donor,Blocks.HONEY_BLOCK,r.src);
        r.proxy(r.donor.south(),Blocks.SLIME_BLOCK,r.src.north());
        r.put(r.src.south(),Blocks.GOLD_BLOCK);
        r.put(r.src.above(),Blocks.SLIME_BLOCK);
        r.power(true);
        h.runAfterDelay(7,()->{
            r.expect(r.dst,Blocks.GLASS);
            r.expect(r.src.north(),Blocks.GLASS);
            r.expect(r.dst.north(),Blocks.AIR);
            r.expect(r.src.above(),Blocks.SLIME_BLOCK);
            r.expect(r.dst.above(),Blocks.AIR);
            r.expect(r.src.south(),Blocks.AIR);
            r.expect(r.dst.south(),Blocks.GOLD_BLOCK);
            r.give(r.donor,r.take(r.dst,"take"));
            r.give(r.donor.south(),r.take(r.src.north(),"take"));
            r.done("FAMILIES honey=glass+gold slime=proxy+native-stayed");
        });
    }

    static void backtrack(GameTestHelper h) {
        var r=new Rig(h,false);
        r.put(r.src,Blocks.SLIME_BLOCK);
        r.proxy(r.donor,Blocks.SLIME_BLOCK,r.src.north());
        r.proxy(r.donor.south(),Blocks.SLIME_BLOCK,r.src.south());
        // The two side arms must inspect the cell behind them, west of the push direction.
        r.put(r.base.north(),Blocks.IRON_BLOCK);
        r.proxy(r.donor.south(2),Blocks.HONEY_BLOCK,r.base.south());
        r.power(true);
        h.runAfterDelay(7,()->{
            r.expect(r.dst,Blocks.SLIME_BLOCK);
            r.expect(r.dst.north(),Blocks.GLASS);
            r.expect(r.dst.south(),Blocks.GLASS);
            r.expect(r.base.north(),Blocks.AIR);
            r.expect(r.src.north(),Blocks.IRON_BLOCK);
            r.expect(r.base.south(),Blocks.GLASS);
            r.expect(r.src.south(),Blocks.AIR);
            h.assertTrue(!r.row(r.base.south(),"take").isEmpty(),"Excluded honey proxy lost its piece");
            r.done("BACKTRACK slime=two-arms rear=iron-carried,honey-proxy-stayed");
        });
    }

    private static ItemStack take(GameTestHelper h,RuleLayer.Focus focus,String action) {
        var found=ConceptRules.entries(focus).stream().filter(row->!row.severed()
                && row.keyId().startsWith(Adhesion.PREFIX+action+"/")).findFirst().orElseThrow();
        var key=found.keyId().substring(Adhesion.PREFIX.length());
        var rules=new Adhesion();
        var paper=rules.cut(focus,key);
        h.assertTrue(!paper.isEmpty() && rules.cut(focus,key).isEmpty(),"adhesion recut "+action);
        return reload(paper);
    }
    private static void move(GameTestHelper h,RuleLayer.Focus focus,ItemStack paper) {
        h.assertTrue(ConceptRules.apply(focus,paper) && paper.isEmpty(),"missing transfer "+ConceptRules.key(paper));
    }
    private static void carries(Rig r,boolean expected,String reason) {
        var path=new PistonStructureResolver(r.level,r.base,Direction.EAST,true);
        r.h.assertTrue(path.resolve() && path.getToPush().contains(r.src.north())==expected,reason+" "+path.getToPush());
    }
    static void carriers(GameTestHelper h) {
        var r=new Rig(h,false);
        var p=r.actor;
        var src=r.src;
        r.put(r.donor,Blocks.SLIME_BLOCK);
        r.put(src,Blocks.GLASS);
        r.put(src.north(),Blocks.IRON_BLOCK);
        var sheet=r.take(r.donor,"cut");
        var identity=ConceptRules.key(sheet);
        var self=ConceptRules.self(p);
        var stick=new ItemStack(Items.STICK);
        p.moveTo(src.getX()+.5,src.getY()+1,src.getZ()+.5,0,0);
        r.level.addNewPlayer(p);
        try {
            p.setOnGround(true);
            p.setItemInHand(MAIN_HAND,sheet);
            carries(r,false,"uninstalled paper");
            move(h,self,sheet);
            carries(r,true,"player");
            move(h,ActionRouteGameTest.held(p,stick),take(h,self,"take"));
            carries(r,false,"old player");
            p.setItemInHand(MAIN_HAND,reload(stick));
            carries(r,true,"held stick");
            var grant=take(h,ActionRouteGameTest.held(p,p.getMainHandItem()),"take");
            carries(r,false,"removed stick");
            var apples=new ItemStack(Items.APPLE,5);
            p.getInventory().setItem(8,apples);
            ConceptRules.attach(grant,new Slot(p.getInventory(),8,0,0),ClickAction.SECONDARY,p);
            h.assertTrue(apples.getCount()==4 && grant.isEmpty(),"split apple");
            int index=-1;
            for (int i=0;i<36;i++) {
                var item=p.getInventory().getItem(i);
                if (item.is(Items.APPLE) && item.getCount()==1) index=i;
            }
            h.assertTrue(index>=0,"no apple returned");
            var apple=p.getInventory().removeItemNoUpdate(index);
            p.getFoodData().setFoodLevel(8);
            p.setItemInHand(MAIN_HAND,apple);
            apple.use(r.level,p,MAIN_HAND);
            p.stopUsingItem();
            carries(r,false,"cancelled meal");
            ActionRouteGameTest.finish(p,apple);
            carries(r,true,"completed meal");
            h.assertTrue(p.getFoodData().getFoodLevel()==12,"original food lost");
            sheet=take(h,self,"take");
            carries(r,false,"old eater");
        } finally { r.level.removePlayerImmediately(p,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED); }
        var cow=h.spawn(EntityType.COW,h.relativePos(src.above()));
        cow.setNoAi(true);
        cow.moveTo(src.getX()+.5,src.getY()+1,src.getZ()+.5,0,0);
        cow.setOnGround(true);
        // Use a live inspector after the simulated player left the world.
        var inspector=ActionRouteGameTest.player(h,r.base.south(2));
        var mob=ConceptRules.entity(inspector,cow);
        move(h,mob,sheet);
        carries(r,true,"cow");
        var back=take(h,mob,"take");
        carries(r,false,"removed cow");
        cow.discard();
        h.assertTrue(identity.equals(ConceptRules.key(back)),"identity changed");
        move(h,ConceptRules.block(inspector,src),back);
        carries(r,true,"glass");
        var last=take(h,ConceptRules.block(inspector,src),"take");
        h.assertTrue(identity.equals(ConceptRules.key(last)),"glass identity");
        move(h,ConceptRules.block(inspector,r.donor),last);
        carries(r,false,"old glass");
        r.done("CARRIERS self=1 stick=1 stack=4+1 cancel=0 eat=1 cow=1 glass=1 restored=1");
    }

    static void placed(GameTestHelper h) {
        var r=new Rig(h,false);
        var block=new ItemStack(Items.SLIME_BLOCK,3);
        var p=r.actor;
        // A second cut on the remaining stack would legitimately cut another unit.
        var source=ActionRouteGameTest.held(p,block);
        var key=ConceptRules.entries(source).stream().filter(row->!row.severed() && row.keyId().startsWith("adhesion:cut/"))
                .findFirst().orElseThrow().keyId().substring(Adhesion.PREFIX.length());
        var sheet=reload(r.rules.cut(source,key));
        h.assertTrue(!sheet.isEmpty() && block.getCount()==2 && ConceptRules.entries(source).stream()
                .anyMatch(row->!row.severed() && row.keyId().equals(Adhesion.PREFIX+key)),"cut whole stack");
        int slot=-1;
        for (int i=0;i<36;i++) if (p.getInventory().getItem(i).is(Items.SLIME_BLOCK)) slot=i;
        h.assertTrue(slot!=-1,"missing cut unit");
        var single=p.getInventory().removeItemNoUpdate(slot);
        h.assertTrue(single.getCount()==1 && r.rules.cut(ActionRouteGameTest.held(p,single),key).isEmpty(),"cut unit duplicated");
        var target=r.src;
        var floor=target.below();
        r.put(floor,Blocks.STONE);
        r.put(target.north(),Blocks.IRON_BLOCK);
        var hit=new BlockHitResult(Vec3.atBottomCenterOf(target),Direction.UP,floor,false);
        p.setItemInHand(MAIN_HAND,reload(single));
        h.assertTrue(p.getMainHandItem().useOn(new UseOnContext(p,MAIN_HAND,hit)).consumesAction(),"place stripped");
        carries(r,false,"placement restored slime");
        h.assertTrue(p.gameMode.destroyBlock(target),"harvest slime");
        var drops=r.level.getEntitiesOfClass(ItemEntity.class,new AABB(target).inflate(1));
        h.assertTrue(drops.size()==1 && drops.get(0).getItem().is(Items.SLIME_BLOCK),"wrong loot");
        var loot=reload(drops.get(0).getItem());
        drops.get(0).discard();
        h.assertTrue(ConceptRules.entries(ActionRouteGameTest.held(p,loot)).stream().anyMatch(e->
                e.keyId().startsWith("adhesion:cut/") && e.severed()),"harvest restored slime");
        move(h,ActionRouteGameTest.held(p,loot),sheet);
        p.setItemInHand(MAIN_HAND,loot);
        h.assertTrue(loot.useOn(new UseOnContext(p,MAIN_HAND,hit)).consumesAction(),"place restored");
        carries(r,true,"restored failed");
        r.done("PLACEMENT cut=1+2 harvest=1 stripped=1 return=1");
    }

    static void foreign(GameTestHelper h) {
        var r=new Rig(h,false);
        var name=ResourceLocation.tryParse("mekanism:block_steel");
        var host=BuiltInRegistries.BLOCK.get(name);
        h.assertTrue(host!=Blocks.AIR,"Mekanism fixture missing");
        var other=BuiltInRegistries.BLOCK.stream()
                .filter(b->!BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals("minecraft")
                        && b.defaultBlockState().isStickyBlock()).findFirst();
        if (other.isPresent()) {
            r.put(r.donor,other.get());
            var part=r.take(r.donor,"cut");
            r.put(r.src.north(2),Blocks.GLASS);
            r.give(r.src.north(2),part);
            r.give(r.donor,r.take(r.src.north(2),"take"));
            r.put(r.src.north(2),Blocks.AIR);
        }
        System.out.println("ADHERE_SAMPLE native="+other.map(b->BuiltInRegistries.BLOCK.getKey(b).toString()).orElse("none"));
        r.put(r.src,host);
        r.put(r.src.north(),Blocks.OAK_PLANKS);
        r.put(r.donor,Blocks.HONEY_BLOCK);
        r.give(r.src,r.take(r.donor,"cut"));
        var path=new PistonStructureResolver(r.level,r.base,Direction.EAST,true);
        h.assertTrue(path.resolve() && path.getToPush().size()==2,"wrong modded push list");
        var packet=new AdhesionStrokePacket(r.base,java.util.Map.of(r.src,Blocks.HONEY_BLOCK.defaultBlockState()));
        var buf=new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            AdhesionStrokePacket.encode(packet,buf);
            h.assertTrue(packet.equals(AdhesionStrokePacket.decode(buf)) && !buf.isReadable(),"packet mismatch");
        } finally { buf.release(); }
        r.power(true);
        h.runAfterDelay(7,()->{
            r.expect(r.dst,host);
            r.expect(r.dst.north(),Blocks.OAK_PLANKS);
            r.give(r.donor,r.take(r.dst,"take"));
            r.done("FOREIGN host="+name+" neighbor=wood packet=roundtrip");
        });
    }
}
