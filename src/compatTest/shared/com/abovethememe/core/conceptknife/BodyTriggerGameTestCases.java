package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Transfer a real held status to the target of a counterattack, then to
 * the carrier itself. Keep the original gaze target and the attack separate. */
final class BodyTriggerGameTestCases {
    private final GameTestHelper h;
    private final ServerPlayer owner,wearer;
    private final LivingEntity witness,attacker;
    private final ItemStack scepter=tool("iceandfire:cockatrice_scepter");

    BodyTriggerGameTestCases(GameTestHelper h) {
        this.h=h;
        var pos=h.absolutePos(new BlockPos(4,4,2));
        owner=player(h,pos);
        // FakePlayer refuses damage even in survival.
        wearer=MealDamageGameTestCases.diner(h,pos.east(3));
        owner.setItemInHand(MAIN_HAND,scepter);
        witness=h.spawn(EntityType.COW,h.relativePos(pos.south(3)));
        witness.moveTo(owner.getX(),owner.getEyeY()-witness.getEyeHeight(),owner.getZ()+3,180,0);
        attacker=h.spawn(EntityType.COW,h.relativePos(pos.east(5)));
    }

    private void status(LivingEntity subject,boolean expected,String stage) {
        var effect=subject.getEffect(MobEffects.WITHER);
        h.assertTrue(expected ? effect!=null && effect.getDuration()==40 && effect.getAmplifier()==2 : effect==null,
                stage+" expected Wither III x40="+expected+", got "+effect);
        if (effect!=null) subject.removeEffect(MobEffects.WITHER);
    }

    private void beam(boolean expected) {
        var level=h.getLevel();
        owner.tickCount=1; // Suppress only the independent 20-tick damage pulse.
        scepter.use(level,owner,MAIN_HAND);
        h.assertTrue(owner.getUseItem()==scepter,"Scepter did not start");
        int remaining=duration(scepter,owner);
        scepter.onUseTick(level,owner,remaining);
        status(witness,expected,"Donor");
        scepter.releaseUsing(level,owner,remaining-1);
        owner.stopUsingItem();
    }

    private void change(Focus host,int before,int after) {
        String prefix=DirectionRules.EDIT+"landing:"+before+":direct/host/hold_status/";
        var choices=ConceptRules.entries(host).stream().filter(e->!e.severed() && e.keyId().startsWith(prefix)).toList();
        h.assertTrue(choices.size()==1,"Missing body trigger "+prefix);
        String request=choices.get(0).keyId()+"/"+after;
        h.assertTrue(ActionRoutes.configure(host,request) && !ActionRoutes.configure(host,request),
                "Rejected route change or accepted stale request "+request);
    }

    private void strike(boolean accepted,boolean counter) {
        float hp=wearer.getHealth();
        boolean damaged=wearer.hurt(h.getLevel().damageSources().mobAttack(attacker),2);
        h.assertTrue(damaged==accepted && (accepted ? wearer.getHealth()<hp : wearer.getHealth()==hp),
                "Wrong incoming damage "+hp+" -> "+wearer.getHealth());
        status(attacker,counter,"Attacker");
        status(wearer,false,"Hurt player");
        status(witness,false,"Former target");
    }

    private void land(boolean expected) {
        wearer.causeFallDamage(2,1,h.getLevel().damageSources().fall());
        status(wearer,expected,"Landing player");
        status(attacker,false,"Last attacker");
    }

    private ItemStack moreCarriers(ItemStack paper,String ticket) {
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(paper));
        change(held(owner,stick),0,4);
        stick=reload(stick);
        wearer.setItemInHand(OFF_HAND,stick);
        wearer.invulnerableTime=0;
        strike(true,true);
        wearer.setItemInHand(OFF_HAND,ItemStack.EMPTY);
        wearer.invulnerableTime=0;
        strike(true,false);
        var back=take(h,held(owner,stick),"take/hold_status","");
        h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.on(stick)==null,"Stick retained counter");

        var apple=new ItemStack(Items.APPLE);
        give(h,held(owner,apple),reload(back));
        change(held(owner,apple),0,3);
        wearer.moveTo(owner.getX(),owner.getY(),owner.getZ(),0,0);
        wearer.setYHeadRot(0);
        wearer.setItemInHand(MAIN_HAND,apple);
        var active=NativeMobMechanicEngine.collectAllAvailableActiveSkills(wearer).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(h.getLevel(),wearer,active),"Missing apple skill");
        status(witness,true,"Apple skill");
        wearer.getFoodData().setFoodLevel(8);
        apple.use(h.getLevel(),wearer,MAIN_HAND);
        wearer.stopUsingItem();
        h.assertTrue(!apple.isEmpty() && MiningGrants.on(apple)!=null,"Interrupted apple lost paper");
        status(witness,false,"Interrupted apple skill");
        finish(wearer,apple);
        status(wearer,false,"Rerouted apple meal");
        status(witness,false,"Rerouted apple fired twice");
        h.assertTrue(apple.isEmpty() && MiningGrants.on(apple)==null,"Eaten apple still exposes grants");
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(h.getLevel(),wearer,active)
                && !NativeMobMechanicEngine.collectAllAvailableActiveSkills(wearer).contains(active),
                "Eaten apple still cast");
        var inventory=wearer.getInventory();
        int returned=-1;
        for (int i=0;i<36;i++) if (ticket.equals(ConceptRules.key(inventory.getItem(i)))) {
            h.assertTrue(returned==-1,"Duplicated meal ticket");
            returned=i;
        }
        h.assertTrue(returned>=0,"Eating lost the redirected paper");
        var tile=owner.blockPosition().below();
        h.getLevel().setBlockAndUpdate(tile,Blocks.STONE.defaultBlockState());
        var block=ConceptRules.block(owner,tile);
        give(h,block,reload(inventory.removeItemNoUpdate(returned)));
        ActionSites.stepped(h.getLevel(),tile,wearer);
        status(wearer,true,"Returned paper default step");
        var result=take(h,block,"take/hold_status","");
        h.assertTrue(ticket.equals(ConceptRules.key(result)) && MiningGrants.read(block)==null,"Stone lost ticket");
        System.out.println("EDGE_BODY_FIVE player=1 chicken=1 stick_offhand=1/0 apple_skill=1 cancel=0 eat=0 refund=1 stone_step=1 ticket=1");
        return result;
    }

    void transfer() {
        var source=held(owner,scepter);
        beam(true);
        String suffix=HeldPulse.suffix(UseEmissions.key(scepter,Part.HOLD_STATUS));
        var paper=take(h,source,"hold_status/item","minecraft:wither"+suffix);
        String ticket=ConceptRules.key(paper);
        beam(false);

        var body=ConceptRules.entity(owner,wearer);
        give(h,body,reload(paper));
        String oldSkill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(wearer).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        change(body,0,4);
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(h.getLevel(),wearer,oldSkill),"Stale beam skill");
        land(false);
        wearer.setInvulnerable(true);
        strike(false,false);
        wearer.setInvulnerable(false);
        strike(true,true);
        strike(false,false); // Same attack inside vanilla hurt resistance.
        change(body,4,5);
        wearer.invulnerableTime=0;
        strike(true,false);
        land(true);

        var hen=h.spawn(EntityType.CHICKEN,new BlockPos(6,4,6));
        var yard=hen.blockPosition();
        var bird=ConceptRules.entity(owner,hen);
        var moved=take(h,body,"take/hold_status","");
        h.assertTrue(ticket.equals(ConceptRules.key(moved)) && MiningGrants.read(body)==null,"Lost player ticket");
        give(h,bird,reload(moved));
        land(false);
        change(bird,0,5);
        lay(h,hen,yard);
        status(hen,false,"Egg while set to fall");
        PistonDrive.landed(hen);
        status(hen,true,"Falling chicken");
        change(bird,5,3);
        PistonDrive.landed(hen);
        status(hen,false,"Fall while set to egg");
        lay(h,hen,yard);
        status(hen,true,"Egg after switching");

        var back=take(h,bird,"take/hold_status","");
        h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.read(bird)==null,"Lost chicken ticket");
        give(h,source,reload(moreCarriers(back,ticket)));
        lay(h,hen,yard);
        status(hen,false,"Old chicken");
        h.assertTrue(!ToolRatings.altered(scepter),"Donor retained edits");
        beam(true);
        System.out.println("EDGE_BODY_WITHER scepter=40/0/40 attacker=immune0/hurt1/repeat0/changed0"
                +" wearer=0/1/0 egg=0/1/0 chicken_land=1/0 old_skill=off ticket=1");
        h.succeed();
    }
}
