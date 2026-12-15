package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;

final class ActorSurfaceGameTestCases {
    private static ItemStack sheet(GameTestHelper h,Focus f,String path) {
        var entries=ConceptRules.extend(f,List.of());
        var row=entries.stream().filter(r->!r.severed() && r.keyId().startsWith(ItemLooks.PREFIX+path))
                .findFirst().orElseThrow();
        h.assertTrue(new ConceptDirectory(entries).matches(row,"#02"),"Missing surface category");
        var key=row.keyId().substring(ItemLooks.PREFIX.length());
        var layer=new ItemLooks();
        var paper=layer.cut(f,key);
        h.assertTrue(!paper.isEmpty() && layer.cut(f,key).isEmpty(),"Duplicate or missing surface");
        return reload(paper);
    }
    private static ItemStack flip(GameTestHelper h,ServerPlayer p,ItemStack paper) {
        var f=held(p,paper);
        String key=ConceptRules.key(paper);
        var row=ConceptRules.entries(f).stream().filter(ItemLooks::switchRow).findFirst().orElseThrow();
        var request=new SeverTraitRequestPacket(f.mode(),0,f.pos(),OpenTraitSeverScreenPacket.KIND_RULE,0,row.keyId(),0);
        h.assertTrue(ConceptRules.cut(f,request) && !ConceptRules.cut(f,request),"Stale endpoint packet");
        var updated=ConceptRules.key(paper);
        h.assertTrue(paper.getCount()==1 && !updated.equals(key)
                && updated.substring(updated.indexOf('/')).equals(key.substring(key.indexOf('/'))),"Ticket identity");
        return reload(paper);
    }

    static void five(GameTestHelper h) {
        var start=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,start);
        var target=start.south(2);
        var state=Blocks.OAK_STAIRS.defaultBlockState();
        h.getLevel().setBlockAndUpdate(target,state);
        String id="iceandfire:dragonbone_bow";
        var bow=tool(id);
        var cow=h.spawn(EntityType.COW,new BlockPos(4,4,5));
        var stick=new ItemStack(Items.STICK);
        var apple=new ItemStack(Items.APPLE);
        var donor=held(p,bow);
        var paper=flip(h,p,sheet(h,donor,"item/surface/"));
        String key=ConceptRules.key(paper);
        for (var f:List.of(ConceptRules.self(p),ConceptRules.entity(p,cow),held(p,stick),held(p,apple),
                ConceptRules.block(p,target))) {
            give(h,f,paper);
            String value=f.block() ? BlockSurfaces.view(h.getLevel(),target).paint()
                    : f.item() ? ItemLooks.surface(f.stack(),null) : ItemLooks.body((LivingEntity)f.target());
            h.assertTrue(id.equals(value),"Did not reach host");
            paper=sheet(h,f,"take/coat/");
            h.assertTrue(key.equals(ConceptRules.key(paper)) && BlockSurfaces.view(h.getLevel(),target)==null
                    && ItemLooks.body(p)==null && ItemLooks.body(cow)==null
                    && ItemLooks.surface(apple,null)==null,"Changed identity or residue");
        }
        give(h,donor,paper);
        h.assertTrue(ItemLooks.surface(bow,null)==null && h.getLevel().getBlockState(target)==state,"Host replaced");
        System.out.println("SKIN_FIVE dragonbone -> body player cow stick apple stairs -> bow");
        h.succeed();
    }

    static void both(GameTestHelper h) {
        var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
        var self=ConceptRules.self(p);
        var hand=new ItemStack(Items.STICK);
        var apple=held(p,new ItemStack(Items.APPLE));
        var diamond=held(p,new ItemStack(Items.DIAMOND_BLOCK));
        var iron=held(p,new ItemStack(Items.IRON_BLOCK));
        give(h,self,sheet(h,apple,"item/surface/"));
        h.assertTrue(ItemLooks.body(p)==null,"Old hand sheet changed body");
        give(h,self,flip(h,p,sheet(h,diamond,"item/surface/")));
        var last=flip(h,p,sheet(h,iron,"item/surface/"));
        String key=ConceptRules.key(last).substring(ItemLooks.PREFIX.length());
        give(h,self,last);
        var cap=SeveredCapabilityProvider.get(p).orElseThrow();
        cap.deserializeNBT(cap.serializeNBT());
        h.assertTrue("minecraft:iron_block".equals(ItemLooks.body(p))
                && "minecraft:apple".equals(ItemLooks.surface(hand,p)),"Body and hand collided");
        give(h,iron,sheet(h,self,"take/"+key));
        h.assertTrue("minecraft:diamond_block".equals(ItemLooks.body(p)),"Earlier layer lost");
        give(h,diamond,sheet(h,self,"take/coat/"));
        give(h,apple,sheet(h,self,"take/surface/"));
        h.assertTrue(ItemLooks.body(p)==null && ItemLooks.surface(hand,p)==null,"Residual layers");
        System.out.println("SKIN_BOTH hand apple + body diamond iron reload peel return");
        h.succeed();
    }

    static void source(GameTestHelper h) {
        var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
        var self=ConceptRules.self(p);
        var one=h.spawn(EntityType.COW,new BlockPos(4,4,5));
        var two=h.spawn(EntityType.COW,new BlockPos(6,4,5));
        var a=ConceptRules.entity(p,one);
        var b=ConceptRules.entity(p,two);
        var cow=sheet(h,a,"living/");
        var second=sheet(h,b,"living/");
        var own=sheet(h,self,"living/");
        var cap=SeveredCapabilityProvider.get(p).orElseThrow();
        cap.deserializeNBT(cap.serializeNBT());
        h.assertTrue("".equals(ItemLooks.body(p)) && "".equals(ItemLooks.body(one)) && "".equals(ItemLooks.body(two)),"Blank");
        give(h,b,cow);
        h.assertTrue(ItemLooks.body(two).contains(one.getUUID().toString()),"Wrong cow restored");
        give(h,a,sheet(h,b,"take/coat/"));
        h.assertTrue("".equals(ItemLooks.body(two)) && ItemLooks.body(one)==null,"Crossed tokens");
        give(h,b,second);
        var food=held(p,new ItemStack(Items.APPLE));
        give(h,food,flip(h,p,own));
        h.assertTrue(ItemLooks.surface(food.stack(),null).contains(p.getUUID().toString()),"Player source lost");
        give(h,self,sheet(h,food,"take/surface/"));
        h.assertTrue(ItemLooks.body(p)==null && ItemLooks.body(two)==null && ItemLooks.surface(food.stack(),null)==null,"Return");
        System.out.println("SKIN_SOURCE player -> apple -> player; two cows distinct originals");
        h.succeed();
    }
}
