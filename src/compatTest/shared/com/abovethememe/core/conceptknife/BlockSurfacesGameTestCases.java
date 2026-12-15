package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class BlockSurfacesGameTestCases {
    private static ItemStack sheet(GameTestHelper h,Focus f,boolean original) {
        var entries=ConceptRules.extend(f,List.of());
        String path=original ? (f.block() ? "block/" : "item/") : "take/";
        var row=entries.stream().filter(r->!r.severed() && r.keyId().startsWith(ItemLooks.PREFIX+path+"surface/"))
                .findFirst().orElseThrow();
        h.assertTrue(new ConceptDirectory(entries).matches(row,"#02"),"Missing surface category");
        var key=row.keyId().substring(ItemLooks.PREFIX.length());
        var layer=new ItemLooks();
        var paper=layer.cut(f,key);
        h.assertTrue(!paper.isEmpty() && layer.cut(f,key).isEmpty(),"Duplicate or missing surface");
        return reload(paper);
    }
    private static String at(GameTestHelper h,BlockPos pos) {
        var view=BlockSurfaces.view(h.getLevel(),pos);
        return view==null ? "-" : view.paint();
    }
    private static List<ItemEntity> drops(GameTestHelper h,BlockPos pos) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(1),e->!e.isRemoved());
    }
    private static void place(GameTestHelper h,ServerPlayer player,ItemStack stack,BlockPos floor) {
        player.setItemInHand(MAIN_HAND,stack);
        var hit=new BlockHitResult(Vec3.atBottomCenterOf(floor.above()),Direction.UP,floor,false);
        var result=stack.useOn(new UseOnContext(player,MAIN_HAND,hit));
        h.assertTrue(result.consumesAction() && stack.isEmpty(),"Cannot place carrier");
    }

    static void five(GameTestHelper h) {
        var start=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,start);
        var target=start.south(2);
        var state=Blocks.OAK_STAIRS.defaultBlockState();
        h.getLevel().setBlockAndUpdate(target,state);
        var bow=tool("iceandfire:dragonbone_bow");
        String id="iceandfire:dragonbone_bow";
        var cow=h.spawn(EntityType.COW,new BlockPos(4,4,5));
        var stick=new ItemStack(Items.STICK);
        var apple=new ItemStack(Items.APPLE);
        var donor=held(p,bow);
        var paper=sheet(h,donor,true);
        String key=ConceptRules.key(paper);
        for (var focus:List.of(ConceptRules.self(p),ConceptRules.entity(p,cow),held(p,stick),held(p,apple),
                ConceptRules.block(p,target))) {
            give(h,focus,paper);
            h.assertTrue(id.equals(focus.block() ? at(h,target)
                    : ItemLooks.surface(focus.item() ? focus.stack() : stick,
                    focus.item() ? null : (net.minecraft.world.entity.LivingEntity)focus.target())),"Did not reach host");
            paper=sheet(h,focus,false);
            h.assertTrue(key.equals(ConceptRules.key(paper)) && at(h,target).equals("-")
                    && ItemLooks.surface(stick,p)==null && ItemLooks.surface(stick,cow)==null
                    && ItemLooks.surface(apple,null)==null,"Changed identity or residue");
        }
        give(h,donor,paper);
        h.assertTrue(ItemLooks.surface(bow,null)==null && h.getLevel().getBlockState(target)==state,"Host replaced");
        System.out.println("COAT_FIVE dragonbone player cow stick apple stairs bow identity=1 residue=0");
        h.succeed();
    }

    static void slabs(GameTestHelper h) {
        var start=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,start);
        var target=start.south(2);
        var world=h.getLevel();
        world.setBlockAndUpdate(target.below(),Blocks.STONE.defaultBlockState());
        world.removeBlock(target,false);
        var first=new ItemStack(Items.OAK_SLAB);
        var second=new ItemStack(Items.OAK_SLAB);
        give(h,held(p,first),sheet(h,held(p,new ItemStack(Items.DIAMOND_BLOCK)),true));
        give(h,held(p,second),sheet(h,held(p,new ItemStack(Items.MAGMA_BLOCK)),true));
        place(h,p,first,target.below());
        h.assertTrue(at(h,target).equals("minecraft:diamond_block"),"First slab lost");
        place(h,p,second,target);
        h.assertTrue(at(h,target).equals("minecraft:magma_block"),"Second slab lost");
        var store=ActionSites.get(world).surfaces;
        var tag=new CompoundTag();
        store.save(tag);
        store.load(tag);
        h.assertTrue(store.inChunk(new ChunkPos(target).toLong()).contains(target.asLong())
                && at(h,target).equals("minecraft:magma_block"),"Lost after load");
        p.setItemInHand(MAIN_HAND,new ItemStack(Items.DIAMOND_AXE));
        h.assertTrue(p.gameMode.destroyBlock(target),"Slab harvest");
        var loot=drops(h,target);
        var materials=loot.stream().map(ItemEntity::getItem).filter(s->s.is(Items.OAK_SLAB) && s.getCount()==1)
                .map(s->String.valueOf(ItemLooks.surface(reload(s),null))).sorted().toList();
        h.assertTrue(loot.size()==2 && materials.equals(List.of("minecraft:diamond_block","minecraft:magma_block"))
                && at(h,target).equals("-"),"Merged loot "+materials+" "+loot);
        System.out.println("COAT_SLAB place=1+1 reload=2 drops=diamond/magma papers=0");
        h.succeed();
    }

    static void recover(GameTestHelper h) {
        var start=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,start);
        var world=h.getLevel();
        var target=start.south(2);
        world.setBlockAndUpdate(target.below(),Blocks.STONE.defaultBlockState());
        world.setBlockAndUpdate(target,Blocks.BRICKS.defaultBlockState());
        var f=ConceptRules.block(p,target);
        var nativeSkin=sheet(h,f,true);
        var apple=new ItemStack(Items.APPLE);
        give(h,held(p,apple),nativeSkin);
        h.assertTrue(at(h,target).isEmpty() && "minecraft:bricks".equals(ItemLooks.surface(apple,null)),"Block to apple");
        p.setItemInHand(MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
        h.assertTrue(p.gameMode.destroyBlock(target),"Brick harvest");
        var loot=drops(h,target);
        h.assertTrue(loot.size()==1 && "".equals(ItemLooks.surface(loot.get(0).getItem(),p)),"No blank brick");
        var stack=reload(loot.get(0).getItem());
        loot.get(0).discard();
        place(h,p,stack,target.below());
        h.assertTrue(at(h,target).isEmpty(),"Hole lost on placement");
        var paper=sheet(h,held(p,apple),false);
        give(h,f,paper);
        h.assertTrue(at(h,target).equals("-"),"Did not restore brick");
        world.setBlockAndUpdate(target,Blocks.STONE.defaultBlockState());
        var issued=sheet(h,held(p,new ItemStack(Items.GOLD_BLOCK)),true);
        var original=ConceptRules.key(issued);
        give(h,f,issued);
        // Placing the brick emptied the hand. With no pick only the sheet should survive.
        h.assertTrue(p.getMainHandItem().isEmpty() && p.gameMode.destroyBlock(target),"Bare hand harvest");
        var returned=drops(h,target);
        h.assertTrue(returned.size()==1 && original.equals(ConceptRules.key(returned.get(0).getItem())),"Bare hand refund");
        var recovered=returned.get(0).getItem().copy();
        returned.get(0).discard();
        world.setBlockAndUpdate(target,Blocks.STONE.defaultBlockState());
        p.setItemInHand(MAIN_HAND,recovered);
        var hit=new BlockHitResult(Vec3.atBottomCenterOf(target.above()),Direction.UP,target,false);
        recovered.useOn(new UseOnContext(p,MAIN_HAND,hit));
        h.assertTrue(recovered.isEmpty() && at(h,target).equals("minecraft:gold_block"),"Right click paper");
        p.setItemInHand(MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
        h.assertTrue(p.gameMode.destroyBlock(target),"Stone harvest");
        var collected=drops(h,target).stream().map(ItemEntity::getItem).toList();
        h.assertTrue(collected.size()==2 && collected.stream().anyMatch(s->s.is(Items.COBBLESTONE) && ItemLooks.surface(s,p)==null)
                && collected.stream().filter(s->original.equals(ConceptRules.key(s))).count()==1,"Wrong refund "+collected);
        world.setBlockAndUpdate(target,Blocks.STONE.defaultBlockState());
        h.assertTrue(at(h,target).equals("-"),"Leaked to replacement");
        System.out.println("COAT_RETURN brick=cut/harvest/place/return bare=paper pick=cobble+1 old=0");
        h.succeed();
    }

    static void creative(GameTestHelper h) {
        var start=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,start);
        var world=h.getLevel();
        var target=start.south(2);
        world.setBlockAndUpdate(target.below(),Blocks.STONE.defaultBlockState());
        world.removeBlock(target,false);
        var stack=new ItemStack(Items.BRICKS);
        var donor=held(p,new ItemStack(Items.GOLD_BLOCK));
        var ticket=sheet(h,donor,true);
        String original=ConceptRules.key(ticket);
        give(h,held(p,stack),ticket);
        p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        p.setItemInHand(MAIN_HAND,stack);
        var hit=new BlockHitResult(Vec3.atBottomCenterOf(target),Direction.UP,target.below(),false);
        var result=p.gameMode.useItemOn(p,world,stack,MAIN_HAND,hit);
        h.assertTrue(result.consumesAction() && stack.getCount()==1 && ItemLooks.surface(stack,p)==null
                && at(h,target).equals("minecraft:gold_block"),"Creative placement duplicated or lost surface");
        world.setBlockAndUpdate(target,Blocks.IRON_BLOCK.defaultBlockState());
        var loot=drops(h,target);
        h.assertTrue(at(h,target).equals("-") && loot.size()==1 && original.equals(ConceptRules.key(loot.get(0).getItem())),
                "Creative replacement lost surface");
        System.out.println("COAT_CREATIVE kept=1 attached=1 held=0 replaced=paper");
        h.succeed();
    }

    static void move(GameTestHelper h) {
        var start=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,start);
        var world=h.getLevel();
        var base=start.south(2);
        var a=base.south();
        var b=a.south();
        var c=b.south();
        world.setBlockAndUpdate(base,Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING,Direction.SOUTH));
        world.setBlockAndUpdate(a,Blocks.BRICKS.defaultBlockState());
        world.setBlockAndUpdate(b,Blocks.BRICKS.defaultBlockState());
        world.removeBlock(c,false);
        give(h,ConceptRules.block(p,a),sheet(h,held(p,new ItemStack(Items.GOLD_BLOCK)),true));
        give(h,ConceptRules.block(p,b),sheet(h,held(p,new ItemStack(Items.LAPIS_BLOCK)),true));
        world.setBlockAndUpdate(base.east(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.runAfterDelay(8,()->{
            h.assertTrue(at(h,a).equals("-") && at(h,b).equals("minecraft:gold_block")
                    && at(h,c).equals("minecraft:lapis_block") && world.getBlockState(c).is(Blocks.BRICKS),
                    "Piston push "+at(h,a)+" "+at(h,b)+" "+at(h,c));
            world.removeBlock(base.east(),false);
            h.runAfterDelay(8,()->{
                h.assertTrue(at(h,a).equals("minecraft:gold_block") && at(h,b).equals("-")
                        && at(h,c).equals("minecraft:lapis_block") && world.getBlockState(a).is(Blocks.BRICKS)
                        && drops(h,b).isEmpty(),"Piston pull");
                System.out.println("COAT_MOVE piston=push/2 pull/1 order=gold,air,lapis duplicate=0");
                h.succeed();
            });
        });
    }

    static void gravity(GameTestHelper h) {
        var start=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,start);
        var world=h.getLevel();
        var target=start.south(3);
        var above=target.above(3);
        world.setBlockAndUpdate(target.below(),Blocks.STONE.defaultBlockState());
        for (int i=0;i<3;i++) world.removeBlock(target.above(i),false);
        world.setBlockAndUpdate(above,Blocks.SAND.defaultBlockState());
        var donor=held(p,new ItemStack(Items.OBSIDIAN));
        give(h,ConceptRules.block(p,above),sheet(h,donor,true));
        h.runAfterDelay(25,()->{
            h.assertTrue(at(h,target).equals("minecraft:obsidian") && at(h,above).equals("-")
                    && world.getBlockState(target).is(Blocks.SAND) && drops(h,above).isEmpty(),"Sand lost its surface");
            give(h,donor,sheet(h,ConceptRules.block(p,target),false));
            h.assertTrue(ItemLooks.surface(donor.stack(),null)==null && at(h,target).equals("-"),"Sand restore");
            System.out.println("COAT_FALL sand=3 landed=obsidian refund=0 restored=1");
            h.succeed();
        });
    }
}
