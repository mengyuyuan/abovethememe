package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.ActionSettings.*;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class CustodyRouteGameTest {
    private static final String HAMMER="mutantmonsters:hulk_hammer";
    private static ItemStack stick(GameTestHelper h,ServerPlayer p,ItemStack hammer,int mode) {
        var stick=new ItemStack(Items.STICK);
        attach(h,held(p,stick),ability(h,p,hammer,mode));
        return stick;
    }
    private static ItemEntity drop(GameTestHelper h,ItemStack stack,int x) {
        var a=h.absolutePos(new BlockPos(x,4,3));
        var item=new ItemEntity(h.getLevel(),a.getX()+.5,a.getY(),a.getZ()+.5,stack);
        h.assertTrue(h.getLevel().addFreshEntity(item),"Cannot drop");
        return item;
    }
    private static void destroy(GameTestHelper h,ItemStack stack) {
        var item=drop(h,stack,3);
        var loss=ActionCustody.watch(stack);
        item.hurt(h.getLevel().damageSources().generic(),20);
        h.assertTrue(item.isRemoved(),"Drop survived");
        if (loss.ticket()!=null) h.assertTrue(ActionRoutes.book(h.getLevel()).find(loss.ticket())==null,"Stale ticket");
        ActionCustody.destroyed(item,loss); // A second notification must not duplicate the return.
    }
    private static ItemStack one(GameTestHelper h,ActionBook book,ServerPlayer p) {
        ActionCustody.collect(book,p);
        ActionCustody.collect(book,p);
        var list=p.getInventory().items.stream().filter(ActionRoutes::routed).toList();
        h.assertTrue(list.size()==1 && book.pending(p.getUUID()).isEmpty(),"Expected one recovery "+list);
        return list.get(0);
    }

    @GameTest(template="arena",batch="custody_route",timeoutTicks=90)
    public static void recoverPermanentAndParasitic(GameTestHelper h) {
        if (ItemPowerActivation.resolve(HAMMER)==null) { h.succeed(); return; }
        ready(h,()->{
            var at=h.absolutePos(new BlockPos(3,4,3));
            var book=ActionRoutes.book(h.getLevel());
            var p=player(h,at);
            var hammer=new ItemStack(ItemPowerActivation.resolve(HAMMER));
            for (int i=1;i<36;i++) p.getInventory().setItem(i,new ItemStack(Items.STONE,64));
            var stick=stick(h,p,hammer,0);
            var id=ActionRoutes.ticket(held(p,stick));
            h.getLevel().setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
            h.assertTrue(ActionRoutes.use(p,stick) && book.find(id)!=null,"Permanent cast failed");
            h.assertTrue(ConceptRules.entries(held(p,hammer)).stream().anyMatch(row->row.severed()
                    && row.title().contains("已转交物品") && row.detail().contains("冷却")),"Missing origin status");
            var paid=book.find(id).source.copy();
            h.assertTrue(paid.getLong(ItemPowerActivation.READY)>h.getLevel().getGameTime(),"No cooldown");
            destroy(h,stick);
            ActionCustody.collect(book,p);
            h.assertTrue(book.pending(p.getUUID()).size()==1 && !ActionRoutes.use(p,stick),"Full inventory lost paper");
            h.assertTrue(ConceptRules.entries(held(p,hammer)).stream().anyMatch(row->row.title().contains("待领")),
                    "Missing pending status");
            var saved=new ActionBook(()->{});
            saved.read(book.write(new CompoundTag()));
            h.assertTrue(saved.pending(p.getUUID()).equals(book.pending(p.getUUID())),"Missing refund after save");
            p.getInventory().setItem(4,ItemStack.EMPTY);
            var paper=one(h,book,p);
            h.assertTrue(book.find(ActionRoutes.ticket(held(p,paper))).source.equals(paid),"Wear or cooldown reset");
            attach(h,held(p,hammer),paper);
            h.assertTrue(ConceptItemGrafting.createGraftedProxyStack(hammer).getDamageValue()==1,"Wrong wear");

            var mode=new ActionSettings(0).with(CUSTODY,PARASITE).with(FILTER,1);
            var empty=stick(h,p,new ItemStack(ItemPowerActivation.resolve(HAMMER)),mode.bits());
            var axe=drop(h,new ItemStack(Items.IRON_AXE),4);
            destroy(h,empty);
            h.assertTrue(ActionCustody.watch(axe.getItem())==null,"Ignored tool filter");
            var retry=one(h,book,p);
            var host=new ItemStack(Items.STICK);
            attach(h,held(p,host),retry);
            var far=drop(h,new ItemStack(Items.DIAMOND_PICKAXE),7);
            var near=drop(h,new ItemStack(Items.WOODEN_PICKAXE),5);
            destroy(h,host);
            var current=ActionRoutes.ticket(held(p,near.getItem()));
            h.assertTrue(current!=null && book.find(current).settings.custody()==PERMANENT
                    && book.pending(p.getUUID()).isEmpty() && ActionCustody.watch(far.getItem())==null,"Wrong hop");
            var tool=near.getItem();
            near.discard();
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,tool);
            tool.setDamageValue(tool.getMaxDamage()-1);
            tool.hurtAndBreak(2,p,user->{});
            h.assertTrue(tool.isEmpty() && book.find(current)==null && ActionCustody.watch(far.getItem())==null,
                    "Broken tool did not recover, or hopped twice");
            one(h,book,p);
            System.out.println("CUSTODY_RECOVER_OK stick=permanent wear=1 cooldown=kept status=cooldown+queued full=queued absent=paper pickaxe=nearest break=once");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="custody_route",timeoutTicks=90)
    public static void onlyExactOrigin(GameTestHelper h) {
        if (ItemPowerActivation.resolve(HAMMER)==null) { h.succeed(); return; }
        ready(h,()->{
            var at=h.absolutePos(new BlockPos(3,4,3));
            var book=ActionRoutes.book(h.getLevel());
            var p=player(h,at);
            var friend=player(h,at.east());
            var hammer=new ItemStack(ItemPowerActivation.resolve(HAMMER));
            var other=new ItemStack(hammer.getItem());
            var bound=new ActionSettings(0).with(CUSTODY,BOUND).bits();
            var stick=stick(h,p,hammer,bound);
            ability(h,p,other,0);
            p.getInventory().setItem(6,other);
            destroy(h,stick);
            ActionCustody.collect(book,p);
            h.assertTrue(!ConceptItemGrafting.hasGraftedItemPower(other) && book.waiting(),"Same model stole return");
            var saved=new ActionBook(()->{});
            saved.read(book.write(new CompoundTag()));
            var reloaded=hammer.copy();
            friend.getInventory().setItem(6,reloaded);
            ActionCustody.collect(saved,friend);
            ActionCustody.collect(saved,friend);
            h.assertTrue(ConceptItemGrafting.getGraftedTraitsTag(reloaded).isEmpty()
                    && !ItemMechanicInspector.isSpecialSevered(reloaded) && ActionCustody.watch(reloaded)==null
                    && !saved.waiting(),"Lost original or duplicate");
            // Settle the live ledger too, so no test leaves pending records behind.
            var original=ActionCustody.watch(hammer).original();
            destroy(h,hammer);
            attach(h,held(p,new ItemStack(Items.BOOK)),one(h,book,p));
            h.assertTrue(book.pending(original).isEmpty(),"Original queue did not detach");
            for (boolean first:new boolean[]{true,false}) {
                var tool=new ItemStack(hammer.getItem());
                var next=stick(h,p,tool,bound);
                var key=ActionCustody.watch(tool).original();
                destroy(h,first ? tool : next);
                destroy(h,first ? next : tool);
                h.assertTrue(book.pending(key).isEmpty(),"Dangling return record");
                var paper=one(h,book,p);
                var action=book.find(ActionRoutes.ticket(held(p,paper)));
                h.assertTrue(action.settings.custody()==PERMANENT && ActionCustody.origin(action)==null,"Dead origin still bound");
                attach(h,held(p,new ItemStack(Items.BOOK)),paper);
            }
            var expiring=drop(h,stick(h,p,new ItemStack(hammer.getItem()),0),7);
            expiring.lifespan=1;
            expiring.tick();
            h.assertTrue(expiring.isRemoved(),"Item did not expire");
            one(h,book,p);
            System.out.println("CUSTODY_ORIGIN_OK expiry=1 sameModel=ignored missing=wait save=restored otherHolder=1 destroyed=eitherOrder queue=clean");
            h.succeed();
        });
    }
}
