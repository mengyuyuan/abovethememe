package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class DosePolicyGameTestCases {
    private static ItemStack paper(String id) {
        return JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:"+id),0,173,"QA");
    }

    private static boolean spent(ServerPlayer actor,ServerPlayer friend,ItemStack item) {
        actor.setItemInHand(MAIN_HAND,item);
        ((JsonTraitPaperItem)item.getItem()).interactLivingEntity(item,actor,friend,MAIN_HAND);
        return item.isEmpty();
    }

    private static void edit(GameTestHelper h,Focus f,String axis,int from,int to) {
        String prefix=DirectionRules.EDIT+axis+":"+from+":direct/";
        var key=ConceptRules.entries(f).stream().filter(e->!e.severed() && e.keyId().startsWith(prefix))
                .findFirst().orElseThrow(()->new AssertionError("Missing "+prefix)).keyId();
        h.assertTrue(ActionRoutes.configure(f,key+"/"+to),"Cannot configure "+key);
    }

    private static void check(GameTestHelper h,ServerPlayer friend,boolean passive,boolean projected) {
        var cap=SeveredCapabilityProvider.get(friend).orElseThrow(AssertionError::new);
        long count=NativeMobMechanicEngine.collectAllAvailableActiveSkills(friend).stream().filter(UseGrants::skill).count();
        h.assertTrue(cap.getBorrowedPermanentEffects().containsKey("minecraft:regeneration")==passive
                && count==(passive ? 0 : 1) && friend.hasEffect(MobEffects.REGENERATION)==projected,
                "Expected passive="+passive+" projected="+projected+" got skills="+count);
    }

    static void passive(GameTestHelper h) {
        var at=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,at.south(4));
        var knife=p.getMainHandItem();
        var f=player(h,at);
        f.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        // Keep the neighbour on the arena's tracked column and at eye level.
        var cow=EntityType.COW.create(h.getLevel());
        cow.moveTo(f.getX(),f.getEyeY()-cow.getEyeHeight(),f.getZ()+1.5,0,0);
        cow.setNoAi(true);
        h.assertTrue(h.getLevel().addFreshEntity(cow),"Cannot spawn neighbour");
        var near=RecipientRoutes.resolve(RecipientRoutes.NEAREST,f,null,null);
        h.assertTrue(near==cow,"Invalid nearest fixture "+near+" from "+f.getEyePosition()+" to "+cow.getEyePosition());
        h.assertTrue(spent(p,f,paper("regeneration")),"Ordinary paper not consumed");
        p.setItemInHand(MAIN_HAND,knife);
        var body=ConceptRules.entity(p,f);
        check(h,f,true,true);
        edit(h,body,"recipient",0,RecipientRoutes.SELF);
        check(h,f,true,true);
        edit(h,body,"recipient",RecipientRoutes.SELF,RecipientRoutes.NEAREST);
        check(h,f,true,false);
        h.assertTrue(cow.hasEffect(MobEffects.REGENERATION),"Missing passive on nearby cow "+FollowRules.body(f,false));
        edit(h,body,"recipient",RecipientRoutes.NEAREST,0);
        h.assertTrue(!cow.hasEffect(MobEffects.REGENERATION),"Orphaned projection");
        check(h,f,true,true);
        edit(h,body,"landing",0,TriggerRoutes.USE);
        check(h,f,false,false);
        NativeMobMechanicEngine.castActiveSkill(f,false);
        check(h,f,false,true);
        f.removeEffect(MobEffects.REGENERATION);
        edit(h,body,"landing",TriggerRoutes.USE,0);
        check(h,f,true,true);
        var back=DoseMemory.take(f,SeveredCapabilityProvider.get(f).orElse(null),"minecraft:regeneration");
        var tag=ConceptRules.data(back);
        h.assertTrue(tag!=null && CarrierEffects.read(tag,"").getDuration()==173 && !EffectRoutes.prepared(back),
                "Lost original paper after round trip");
        System.out.println("DOSE_POLICY_PASSIVE friend=unarmed self=passive nearby=cow cleared=1 active=1 restored=passive paper=173");
        h.succeed();
    }

    static void policy(GameTestHelper h,ServerPlayer p) {
        var at=h.absolutePos(new BlockPos(4,4,3));
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
        var f=player(h,at.south(3));
        f.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        var cfg=ServerConfig.RESPECT_VANILLA_PVP_FOR_CONCEPT_EFFECTS;
        boolean old=cfg.get();
        try {
            cfg.set(true);
            var plain=paper("poison");
            var route=plain.copy();
            h.assertTrue(!spent(p,f,plain) && !f.hasEffect(MobEffects.POISON),"Plain poison bypassed protection");
            edit(h,held(p,route),"recipient",0,RecipientRoutes.SELF);
            edit(h,held(p,route),"landing",0,TriggerRoutes.LAND);
            h.assertTrue(!spent(p,f,route),"Protected player consumed routed poison");
            PistonDrive.landed(f);
            h.assertTrue(!f.hasEffect(MobEffects.POISON) && MiningGrants.read(ConceptRules.entity(p,f))==null,
                    "Protected player received poison");
            h.assertTrue(spent(p,f,paper("regeneration")) && f.hasEffect(MobEffects.REGENERATION),"Beneficial grant blocked");
            cfg.set(false);
            h.assertTrue(spent(p,f,route),"Unexpected PvP restriction when disabled");
            PistonDrive.landed(f);
            h.assertTrue(f.hasEffect(MobEffects.POISON),"Routed poison failed with protection off");
        } finally {
            cfg.set(old);
        }
        System.out.println("DOSE_POLICY_PVP protected=1 plainSpent=0 routedSpent=0 heal=1 disabledLand=poison");
        h.succeed();
    }
}
