package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.finish;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** A feeder is a distinct participant. A player eating an apple has none. */
final class MealRecipientGameTestCases {
    private final GameTestHelper h;
    private final ServerPlayer owner,feeder;
    private final LivingEntity witness;
    private final ItemStack scepter=tool("iceandfire:cockatrice_scepter");

    MealRecipientGameTestCases(GameTestHelper h) {
        this.h=h;
        var pos=h.absolutePos(new BlockPos(4,4,2));
        owner=player(h,pos);
        feeder=MealDamageGameTestCases.diner(h,pos.east(3));
        owner.setItemInHand(MAIN_HAND,scepter);
        witness=h.spawn(EntityType.COW,h.relativePos(pos.south(3)));
        witness.moveTo(owner.getX(),owner.getEyeY()-witness.getEyeHeight(),owner.getZ()+3,180,0);
    }

    private void status(LivingEntity target,boolean expected,String stage) {
        var effect=target.getEffect(MobEffects.WITHER);
        h.assertTrue(expected ? effect!=null && effect.getDuration()==40 && effect.getAmplifier()==2 : effect==null,
                stage+" expected Wither III x40="+expected+", got "+effect);
        if (effect!=null) target.removeEffect(MobEffects.WITHER);
    }

    private void beam(boolean expected) {
        owner.tickCount=1;
        scepter.use(h.getLevel(),owner,MAIN_HAND);
        h.assertTrue(owner.getUseItem()==scepter,"Scepter did not start");
        int remaining=duration(scepter,owner);
        scepter.onUseTick(h.getLevel(),owner,remaining);
        status(witness,expected,"Scepter");
        scepter.releaseUsing(h.getLevel(),owner,remaining-1);
        owner.stopUsingItem();
    }

    private ItemStack cut() {
        String suffix=HeldPulse.suffix(UseEmissions.key(scepter,Part.HOLD_STATUS));
        var paper=take(h,held(owner,scepter),"hold_status/item","minecraft:wither"+suffix);
        beam(false);
        return paper;
    }

    private void change(ItemStack item,int before,int after) {
        var host=held(owner,item);
        String prefix=DirectionRules.EDIT+"recipient:"+before+":direct/host/hold_status/";
        var rows=ConceptRules.entries(host).stream().filter(r->!r.severed() && r.keyId().startsWith(prefix)).toList();
        h.assertTrue(rows.size()==1,"Missing recipient "+prefix);
        String request=rows.get(0).keyId()+"/"+after;
        h.assertTrue(ActionRoutes.configure(host,request) && !ActionRoutes.configure(host,request),
                "Rejected recipient change or accepted stale request "+request);
    }

    private void apple() {
        var paper=cut();
        var ticket=ConceptRules.key(paper);
        var apple=new ItemStack(Items.APPLE);
        give(h,held(owner,apple),reload(paper));
        change(apple,0,2);
        apple=reload(apple);
        feeder.getFoodData().setFoodLevel(8);
        feeder.setItemInHand(MAIN_HAND,apple);
        apple.use(h.getLevel(),feeder,MAIN_HAND);
        feeder.stopUsingItem();
        var inventory=feeder.getInventory();
        h.assertTrue(apple.getCount()==1 && MiningGrants.on(apple)!=null,"Interrupted apple lost its ticket");
        for (int i=0;i<36;i++) h.assertTrue(!ticket.equals(ConceptRules.key(inventory.getItem(i))),
                "Interrupted apple refunded early");
        status(feeder,false,"Interrupted apple");

        finish(feeder,apple);
        h.assertTrue(apple.isEmpty() && feeder.getFoodData().getFoodLevel()==12,"Apple was not eaten normally");
        status(feeder,false,"Self eating is not feeding another animal");
        status(owner,false,"No fallback to donor");
        status(witness,false,"No fallback to old target");
        int slot=-1;
        for (int i=0;i<36;i++) if (ticket.equals(ConceptRules.key(inventory.getItem(i)))) {
            h.assertTrue(slot<0 && inventory.getItem(i).getCount()==1,"Duplicated return from apple");
            slot=i;
        }
        h.assertTrue(slot>=0,"Missing paper for absent feeder");
        var wheat=new ItemStack(Items.WHEAT);
        give(h,held(owner,wheat),reload(inventory.removeItemNoUpdate(slot)));
        change(wheat,0,1);
        change(wheat,1,0);
        var returned=take(h,held(owner,wheat),"take/hold_status","");
        h.assertTrue(ticket.equals(ConceptRules.key(returned)) && MiningGrants.on(wheat)==null,"Ticket changed after meal");
        give(h,held(owner,scepter),reload(returned));
        h.assertTrue(!ToolRatings.altered(scepter),"Donor not restored");
        beam(true);
        System.out.println("RECIPIENT_MEAL_APPLE cancel=0 no_feeder=0 hunger=8/12 refund=1 reset=1 scepter=40/0/40");
    }

    private void wheat(boolean toFeeder) {
        var wheat=new ItemStack(Items.WHEAT);
        var paper=cut();
        var ticket=ConceptRules.key(paper);
        give(h,held(owner,wheat),reload(paper));
        change(wheat,0,toFeeder ? 2 : 1);
        wheat=reload(wheat);
        feeder.setItemInHand(MAIN_HAND,wheat);
        var cow=h.spawnWithNoFreeWill(EntityType.COW,7,4,4);
        try {
            cow.setAge(100);
            cow.interact(feeder,MAIN_HAND);
            h.assertTrue(wheat.getCount()==1 && !cow.isInLove() && MiningGrants.on(wheat)!=null,"Refused feed lost wheat");
            status(cow,false,"Refused cow");
            status(feeder,false,"Refused feeder");
            cow.setAge(0);
            h.assertTrue(cow.interact(feeder,MAIN_HAND).consumesAction() && wheat.isEmpty() && cow.isInLove(),
                    "Wheat was not accepted normally");
            status(cow,!toFeeder,"Fed cow");
            status(feeder,toFeeder,"Wheat feeder");
            status(owner,false,"Scepter owner");
            status(witness,false,"Previous target");
            for (int i=0;i<36;i++) h.assertTrue(!ticket.equals(ConceptRules.key(feeder.getInventory().getItem(i))),
                    "Successful feeding also returned the paper");
        } finally { cow.discard(); }
    }

    void transfer(boolean toFeeder) {
        beam(true);
        if (toFeeder) apple();
        wheat(toFeeder);
        System.out.println("RECIPIENT_MEAL_WHEAT refused=0 accepted=1 donor=0 "
                +(toFeeder ? "feeder=40 cow=0" : "feeder=0 cow=40"));
        h.succeed();
    }
}
