package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.kindness.KindnessAid;
import com.abovethememe.core.kindness.KindnessStageHandler;
import com.abovethememe.registry.ModItems;
import com.abovethememe.world.KindnessWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static com.abovethememe.gametest.KnifeRuleGameTest.actor;
import static com.abovethememe.gametest.KnifeRuleGameTest.take;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KindnessAidGameTest {
    private static final String BATCH="devotion";

    private static IKindnessCapability infect(LivingEntity donor) {
        var c=KindnessCapabilityProvider.get(donor).orElseThrow();
        c.setInfected(true);
        c.setKindnessProgress(90);
        return c;
    }

    private static ServerPlayer setup(GameTestHelper h) {
        var p=actor(h);
        p.getAbilities().mayBuild=true;
        KindnessWorldData.get(h.getLevel().getServer()).setDormant();
        infect(p);
        return p;
    }

    private static void alms(ServerPlayer donor) {
        donor.tickCount=160-Math.abs(donor.getId())%160;
        KindnessStageHandler.tickInfectedEntity(donor.serverLevel(),donor,KindnessCapabilityProvider.get(donor).orElseThrow());
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=100)
    public static void returnOnlyTheOriginalGiftOnceDuringTheFinalCountdown(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var donor=setup(h);
            var other=actor(h);
            other.getInventory().clearContent();
            other.getFoodData().setFoodLevel(4);
            donor.getInventory().setItem(1,new ItemStack(ModItems.BITTER_POTATO.get()));
            donor.getInventory().setItem(2,new ItemStack(Items.BREAD));
            h.assertTrue(KindnessAid.offer(donor,other,true),"A hungry player received no bread");
            var gift=other.getMainHandItem();
            h.assertTrue(gift.is(Items.BREAD) && donor.getInventory().getItem(2).isEmpty()
                    && donor.getInventory().getItem(1).is(ModItems.BITTER_POTATO.get()),"Missing transfer or unsafe food");
            var stolen=gift.copy();
            h.assertFalse(KindnessAid.returnGift(other,donor,gift),"Early return");
            var cap=KindnessCapabilityProvider.get(donor).orElseThrow();
            cap.setKindnessProgress(100);
            donor.getPersistentData().putInt(KindnessStageHandler.TAG_STAGE3_BLISS_TICKS,239);
            alms(donor);
            h.assertTrue(KindnessStageHandler.isAscensionInterruptible(donor),"No rescue window");
            h.assertFalse(KindnessAid.returnGift(actor(h),donor,stolen)
                    || KindnessAid.returnGift(other,donor,new ItemStack(Items.BREAD)),"A substitute worked");
            var altered=gift.copy();
            StackData.getOrCreateTag(altered).putBoolean("edited",true);
            h.assertFalse(KindnessAid.returnGift(other,donor,altered),"Edited receipt accepted");
            Port.post(NeoForge.EVENT_BUS, new PlayerInteractEvent.EntityInteract(other,InteractionHand.MAIN_HAND,donor));
            h.assertTrue(gift.isEmpty() && cap.getKindnessProgress()==75 && !cap.isFullyTransformed()
                    && donor.getInventory().countItem(Items.BREAD)==1,"Real return did not interrupt and restore");
            cap.setKindnessProgress(100);
            donor.getPersistentData().putInt(KindnessStageHandler.TAG_ASCENSION_COUNTDOWN,100);
            var a=other.getPersistentData().getList("abovethememe:kindness_history",10);
            var b=donor.getPersistentData().getList("abovethememe:kindness_history",10);
            h.assertTrue(a.size()==1 && b.size()==1 && a.getCompound(0).getUUID("Ticket").equals(b.getCompound(0).getUUID("Ticket"))
                    && a.getCompound(0).getUUID("Other").equals(donor.getUUID())
                    && b.getCompound(0).getUUID("Other").equals(other.getUUID()),"Return receipts diverged");
            System.out.println("CARE_GIFT recipient=1 donor=1 same=1");
            h.assertFalse(KindnessAid.returnGift(other,donor,stolen),"Copied gift was replayed");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=100)
    public static void preferSpareToolAndDoNotGiveAwayNamedGear(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var donor=setup(h);
            var miner=actor(h);
            var dying=new ItemStack(Items.IRON_PICKAXE);
            dying.setDamageValue(dying.getMaxDamage()-1);
            miner.setItemInHand(InteractionHand.MAIN_HAND,dying);
            donor.getInventory().setItem(1,StackData.setHoverName(new ItemStack(Items.IRON_PICKAXE), net.minecraft.network.chat.Component.literal("mine")));
            donor.getInventory().setItem(2,new ItemStack(Items.BREAD));
            h.assertFalse(KindnessAid.offer(donor,miner,true),"Gave away a named tool");
            donor.getInventory().setItem(3,new ItemStack(Items.STONE_PICKAXE));
            h.assertTrue(KindnessAid.offer(donor,miner,true) && miner.getInventory().countItem(Items.STONE_PICKAXE)==1
                    && donor.getInventory().getItem(3).isEmpty(),"Not a real spare tool");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=100)
    public static void cutRecipientContentAndCompulsionThenRejectAReplacementChest(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var donor=setup(h);
            var src=ConceptRules.self(donor);
            var to=take(h,src,"devotion:to");
            var stale=to.copy();
            var what=take(h,src,"devotion:what");
            var will=take(h,src,"devotion:will");
            var level=h.getLevel();
            var pos=h.absolutePos(new BlockPos(5,2,4));
            level.setBlockAndUpdate(pos,Blocks.CHEST.defaultBlockState());
            var dest=ConceptRules.block(donor,pos);
            var box=(ChestBlockEntity)level.getBlockEntity(pos);
            donor.setItemInHand(InteractionHand.MAIN_HAND,to);
            h.assertTrue(ConceptRules.apply(dest,to) && !ConceptRules.apply(dest,stale),"Invalid or replayable chest relation");
            var sample=new ItemStack(Items.APPLE);
            h.assertTrue(ConceptRules.apply(ConceptRules.item(donor,MODE_OFFHAND_ITEM,sample),what) && !sample.isEmpty(),"Lost sample");
            donor.getInventory().setItem(1,new ItemStack(Items.BREAD));
            donor.getInventory().setItem(2,new ItemStack(Items.APPLE,2));
            alms(donor);
            h.assertTrue(box.isEmpty(),"Refusal was ignored");
            donor.setShiftKeyDown(true);
            alms(donor);
            h.assertTrue(box.countItem(Items.APPLE)==1 && donor.getInventory().countItem(Items.APPLE)==1
                    && donor.getInventory().countItem(Items.BREAD)==1,"Filtered gift duplicated or wrong");
            h.assertTrue(ConceptRules.apply(src,will),"Cannot restore willingness");
            donor.setShiftKeyDown(false);
            level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pos,Blocks.CHEST.defaultBlockState());
            alms(donor);
            h.assertTrue(donor.getInventory().countItem(Items.APPLE)==1,"Replacement chest inherited the link");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=100)
    public static void fallIsPaidByOneHelperAndCanBeSevered(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var player=setup(h);
            var donor=h.spawnWithNoFreeWill(EntityType.COW,5,2,5);
            var ward=h.spawnWithNoFreeWill(EntityType.PIG,6,2,5);
            infect(donor);
            var fall=new LivingDamageEvent.Pre(ward,new net.neoforged.neoforge.common.damagesource.DamageContainer(h.getLevel().damageSources().fall(),4));
            Port.post(NeoForge.EVENT_BUS, fall);
            h.assertTrue(fall.getNewDamage()==0 && donor.getHealth()==donor.getMaxHealth()-4,"Fall transfer was not conserved");
            var source=ConceptRules.entity(player,donor);
            var ticket=take(h,source,"devotion:pain");
            donor.getPersistentData().remove("abovethememe:shielded_at");
            var again=new LivingDamageEvent.Pre(ward,new net.neoforged.neoforge.common.damagesource.DamageContainer(h.getLevel().damageSources().fall(),3));
            KindnessAid.intercede(again);
            h.assertTrue(again.getNewDamage()==3,"Pain remained after a cut");
            h.assertTrue(ConceptRules.apply(ConceptRules.entity(player,ward),ticket),"Pain recipient rejected");
            KindnessAid.intercede(again);
            h.assertTrue(again.getNewDamage()==0,"Targeted pain failed");
            donor.discard();
            ward.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=100)
    public static void poppyWithersInPlaceOfHostOnce(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var p=setup(h);
            var note=take(h,ConceptRules.self(p),"devotion:last");
            var flower=new ItemStack(Items.POPPY);
            h.assertTrue(ConceptRules.apply(ConceptRules.item(p,MODE_OFFHAND_ITEM,flower),note) && flower.isEmpty(),"No payment");
            var cap=KindnessCapabilityProvider.get(p).orElseThrow();
            cap.setKindnessProgress(100);
            p.getPersistentData().putInt(KindnessStageHandler.TAG_STAGE3_BLISS_TICKS,244);
            p.getPersistentData().putInt(KindnessStageHandler.TAG_ASCENSION_COUNTDOWN,1);
            alms(p);
            h.assertTrue(p.isAlive() && cap.getKindnessProgress()==75 && !cap.isFullyTransformed()
                    && !cap.hasAscendedOnce() && !p.getPersistentData().contains("abovethememe:devotion_last"),
                    "The blossom did not pay exactly once");
            h.succeed();
        });
    }
}
