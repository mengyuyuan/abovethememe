package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ConceptDirectory.Group;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;
import static net.minecraft.world.InteractionHand.*;

final class ItemLooksGameTestCases {
    private static ItemStack detach(GameTestHelper h,Focus f,String path) {
        var entries=ConceptRules.extend(f,List.of());
        var row=entries.stream().filter(e->e.keyId().startsWith(ItemLooks.PREFIX+path+"/") && !e.severed())
                .findFirst().orElseThrow();
        var directory=new ConceptDirectory(entries);
        h.assertTrue(directory.includes(row,Group.RENDER) && directory.matches(row,path.endsWith("pose") ? "#04" : "#02"),
                "No visual category");
        var key=row.keyId().substring(ItemLooks.PREFIX.length());
        var looks=new ItemLooks();
        var paper=looks.cut(f,key);
        h.assertTrue(!paper.isEmpty() && looks.cut(f,key).isEmpty(),"Missing or duplicate paper");
        return reload(paper);
    }
    static void separate(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var bow=tool("iceandfire:dragonbone_bow");
        var src=held(p,bow);
        var pose=detach(h,src,"item/pose");
        h.assertTrue(ItemLooks.pose(bow,p)==UseAnim.NONE && ItemLooks.surface(bow,p)==null
                && bow.getUseAnimation()==UseAnim.BOW,"Pose removed mechanics or material");
        var skin=detach(h,src,"item/surface");
        h.assertTrue("".equals(ItemLooks.surface(bow,p)),"Surface not removed");
        var ammo=tool("iceandfire:dragonbone_arrow");
        ammo.setCount(3);
        p.setItemInHand(MAIN_HAND,bow);
        p.setItemInHand(OFF_HAND,ammo);
        bow.use(level,p,MAIN_HAND);
        h.assertTrue(p.isUsingItem(),"Original no longer usable");
        bow.releaseUsing(level,p,duration(bow,p)-20);
        p.stopUsingItem();
        var arrows=level.getEntitiesOfClass(AbstractArrow.class,new AABB(pos).inflate(3),a->a.getOwner()==p);
        h.assertTrue(arrows.size()==1 && ammo.getCount()==2 && bow.getDamageValue()==1,"Original changed after visual cut");
        arrows.forEach(a->a.discard());
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),pose);
        stick=reload(stick);
        var apple=new ItemStack(Items.APPLE);
        give(h,held(p,apple),skin);
        apple=reload(apple);
        h.assertTrue(ItemLooks.pose(stick,p)==UseAnim.BOW && stick.getUseAnimation()==UseAnim.NONE
                && ItemLooks.surface(stick,p)==null && duration(stick,p)==0,"Mechanical animation on stick");
        p.setItemInHand(MAIN_HAND,stick);
        stick.use(level,p,MAIN_HAND);
        h.assertTrue(p.isUsingItem() && !p.isBlocking() && p.getTicksUsingItem()==0,"Pose did not start");
        ((BorrowedUseAccess)p).abovethememe$advanceChannel();
        h.assertTrue(p.getTicksUsingItem()==1 && duration(stick,p)==0,"Invalid cosmetic use clock");
        p.releaseUsingItem();
        h.assertTrue(!p.isUsingItem() && ammo.getCount()==2 && level.getEntitiesOfClass(AbstractArrow.class,
                new AABB(pos).inflate(3),a->a.getOwner()==p && !a.isRemoved()).isEmpty(),"Pose fired an arrow");
        h.assertTrue("iceandfire:dragonbone_bow".equals(ItemLooks.surface(apple,p))
                && apple.getUseAnimation()==UseAnim.EAT && ItemLooks.pose(apple,p)==null,"Food changed");
        give(h,src,detach(h,held(p,stick),"take/pose"));
        give(h,src,detach(h,held(p,apple),"take/surface"));
        h.assertTrue(ItemLooks.surface(bow,p)==null && ItemLooks.pose(bow,p)==null && bow.getDamageValue()==1,
                "Restore rewound costs");
        System.out.println("LOOK_DRAGON native=1 arrows=3/2 wear=1 stick=pose/0 clock=0/1 apple=eat restore=ok");
        h.succeed();
    }
    static void living(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.south(2));
        var shield=new ItemStack(Items.SHIELD);
        var incoming=detach(h,held(p,shield),"item/pose");
        var target=ConceptRules.entity(p,q);
        give(h,target,incoming);
        var stick=new ItemStack(Items.STICK);
        q.setItemInHand(MAIN_HAND,stick);
        stick.use(level,q,MAIN_HAND);
        h.assertTrue(q.isUsingItem() && !q.isBlocking() && ItemLooks.pose(stick,q)==UseAnim.BLOCK
                && ItemLooks.pose(stick,p)==null && shield.getUseAnimation()==UseAnim.BLOCK,"Borrowed actual shield");
        q.stopUsingItem();
        var cow=h.spawn(EntityType.COW,new BlockPos(5,4,6));
        var animal=ConceptRules.entity(p,cow);
        give(h,animal,detach(h,target,"take/pose"));
        h.assertTrue(ItemLooks.pose(stick,q)==null && ItemLooks.pose(stick,cow)==UseAnim.BLOCK,"Old user kept pose");
        var apple=new ItemStack(Items.APPLE);
        give(h,held(p,apple),detach(h,animal,"take/pose"));
        h.assertTrue(ItemLooks.pose(apple,p)==UseAnim.BLOCK && apple.getUseAnimation()==UseAnim.EAT,"Blocked meal");
        finish(p,apple);
        h.assertTrue(apple.isEmpty() && p.getFoodData().getFoodLevel()==12,"Cosmetic apple did not feed");
        System.out.println("LOOK_BODY shield=block player=visual/0 cow=1 old=0 apple=8/12");
        h.succeed();
    }
    static void order(GameTestHelper h) {
        var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
        var stack=new ItemStack(Items.DIAMOND_BLOCK);
        var ore=held(p,stack);
        var base=detach(h,ore,"item/surface");
        var obsidian=new ItemStack(Items.OBSIDIAN);
        var black=detach(h,held(p,obsidian),"item/surface");
        var self=ConceptRules.self(p);
        give(h,self,base);
        var host=new ItemStack(Items.FEATHER);
        var f=held(p,host);
        give(h,f,black);
        h.assertTrue("minecraft:obsidian".equals(ItemLooks.surface(host,p)),"Holder hid item assignment");
        give(h,held(p,obsidian),detach(h,f,"take/surface"));
        h.assertTrue("minecraft:diamond_block".equals(ItemLooks.surface(host,p)),"Did not recover wearer");
        give(h,ore,detach(h,self,"take/surface"));
        h.assertTrue(ItemLooks.surface(host,p)==null && ItemLooks.surface(stack,null)==null,"Not restored");
        var rows=new ArrayList<TraitEntry>();
        for (var part:ToolRatings.Part.values()) for (String prefix:List.of("","take/"))
            rows.add(new TraitEntry(KIND_RULE,0,"tool_rating:"+prefix+part.name+"/id","Sample","",false));
        var directory=new ConceptDirectory(rows);
        h.assertTrue(directory.count(Group.UNKNOWN)==0 && directory.count(Group.ANIMATION)==0
                && directory.count(Group.SOUND)>0 && directory.count(Group.TIME)>0 && directory.count(Group.FX)>0,
                "Incomplete or misclassified tool directory");
        System.out.println("LOOK_INDEX tool_rows="+rows.size()+" unknown=0 precedence=item/body/native");
        h.succeed();
    }
}
