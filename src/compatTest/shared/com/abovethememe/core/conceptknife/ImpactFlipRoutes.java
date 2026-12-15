package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.capability.sever.ISeveredCapability.TRAIT_REGEN_COLONY;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** The registered item provides its use countdown. The controlled callback
 * explicitly requests real player damage, including native target attribution. */
final class ImpactFlipRoutes {
    private static final String ATTACK="target/minecraft:player_attack";
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,user;
    private final ItemStack tool=HeldPulseGameTest.donor();
    private final Focus source;

    private ImpactFlipRoutes(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        owner=player(h,h.absolutePos(new BlockPos(3,4,2)));
        user=player(h,h.absolutePos(new BlockPos(3,4,6)));
        user.setYRot(-90);
        user.setYHeadRot(-90);
        ConceptRules.write(tool).putString("mode","flip_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,tool);
        source=held(owner,tool);
    }

    private void hp(LivingEntity who,float expected,String stage) {
        h.assertTrue(who.getHealth()==expected,stage+" expected "+expected+" HP, got "+who.getHealth());
    }

    private Cow aim() {
        var cow=EntityType.COW.create(level);
        cow.moveTo(user.getX()+3,user.getEyeY()-cow.getEyeHeight(),user.getZ(),0,0);
        h.assertTrue(level.addFreshEntity(cow) && ConceptKnifeDispatcher.findAimedLiving(level,user,32)==cow,
                "Missing aimed cow");
        return cow;
    }

    private void cast(int tick,boolean hold,int amount,int delta) {
        var cow=EntityType.COW.create(level);
        cow.moveTo(owner.getX(),owner.getY(),owner.getZ()+2,0,0);
        cow.setHealth(5);
        int left=tick<0 ? -1 : duration(tool,owner)-tick;
        Runnable hurt=()->cow.hurt(level.damageSources().playerAttack(owner),amount);
        try (var ignored=AbilitySource.enter(owner,tool,left)) {
            if (hold) UseEmissions.tick(tool,owner,left,hurt);
            else UseEmissions.invoke(tool,owner,tick>=0,true,()->{hurt.run();return true;});
        }
        hp(cow,5+delta,"native action at "+tick);
        if (delta<0) h.assertTrue(cow.getLastHurtByMob()==owner,"Lost native attacker");
    }

    private void flip(Focus focus,boolean reverse) {
        String prefix=DirectionRules.EDIT+"harm:"+(reverse ? "0:" : "1:");
        var options=ConceptRules.entries(focus).stream().map(row->row.keyId())
                .filter(key->key.startsWith(prefix)).toList();
        h.assertTrue(options.size()==1,"Expected one "+prefix+" on "+focus.mode()+", got "+options);
        String request=options.get(0)+(reverse ? "/1" : "/0");
        h.assertTrue(ActionRoutes.configure(focus,request) && !ActionRoutes.configure(focus,request),
                "Rejected flip or accepted stale choice "+request);
    }

    private ItemStack detach(Focus from,String ticket) {
        var paper=take(h,from,"take/use_damage","");
        h.assertTrue(ConceptRules.key(paper).equals(ticket) && MiningGrants.read(from)==null,
                "Left a duplicate or changed the original ticket");
        return reload(paper);
    }

    static void route(GameTestHelper h) {
        new ImpactFlipRoutes(h).carriers();
    }

    private void carriers() {
        cast(-1,false,3,-3);
        var paper=take(h,source,"use_damage/item",ATTACK);
        String ticket=ConceptRules.key(paper);
        flip(held(owner,paper),true);
        cast(-1,false,3,0);
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(paper));
        stick=reload(stick);
        user.setItemInHand(MAIN_HAND,stick);
        user.setHealth(6);
        var host=held(owner,stick);
        var body=ConceptRules.entity(owner,user);
        String skill;
        var cow=aim();
        try {
            cow.setHealth(cow.getMaxHealth()-1);
            var receiver=SeveredCapabilityProvider.get(cow).orElseThrow();
            receiver.addSeveredTrait(TRAIT_REGEN_COLONY);
            stick.use(level,user,MAIN_HAND);
            hp(cow,cow.getMaxHealth()-1,"healing immunity");
            receiver.removeSeveredTrait(TRAIT_REGEN_COLONY);
            stick.use(level,user,MAIN_HAND);
            hp(cow,cow.getMaxHealth(),"heal cap");
            h.assertTrue(cow.getLastDamageSource()==null,"Healing still dealt damage");
            flip(host,false);
            cow.setInvulnerable(true);
            stick.use(level,user,MAIN_HAND);
            hp(cow,cow.getMaxHealth(),"damage immunity");
            cow.setInvulnerable(false);
            stick.use(level,user,MAIN_HAND);
            hp(cow,cow.getMaxHealth()-3,"undo on stick");
            h.assertTrue(cow.getLastHurtByMob()==user,"Wrong new attacker");
            give(h,body,detach(host,ticket));
            flip(body,true);
            cow.invulnerableTime=0;
            cow.setHealth(4);
            stick.use(level,user,MAIN_HAND);
            hp(cow,4,"stale stick");
            user.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                    .filter(UseGrants::skill).findFirst().orElseThrow();
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Missing body skill");
            hp(cow,7,"body skill");
            hp(user,6,"aim changed to self");
        } finally { cow.discard(); }

        var hen=h.spawn(EntityType.CHICKEN,new BlockPos(7,4,2));
        var bird=ConceptRules.entity(owner,hen);
        give(h,bird,detach(body,ticket));
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Stale body skill");
        hen.setHealth(1);
        lay(h,hen,hen.blockPosition());
        hp(hen,4,"egg");

        var at=user.blockPosition().below();
        level.setBlockAndUpdate(at,Blocks.BRICKS.defaultBlockState());
        var floor=ConceptRules.block(owner,at);
        give(h,floor,detach(bird,ticket));
        hen.discard();
        user.move(MoverType.SELF,new Vec3(0,-.1,0));
        hp(user,9,"brick visitor");
        ActionSites.stepped(level,at,user);
        hp(user,9,"continuous contact");

        var apple=new ItemStack(Items.APPLE);
        give(h,held(owner,apple),detach(floor,ticket));
        user.getFoodData().setFoodLevel(8);
        user.setItemInHand(MAIN_HAND,apple);
        apple.use(level,user,MAIN_HAND);
        user.stopUsingItem();
        hp(user,9,"interrupted apple");
        user.setGameMode(GameType.CREATIVE);
        finish(user,apple);
        hp(user,12,"completed apple");
        var back=detach(held(owner,user.getMainHandItem()),ticket);
        flip(held(owner,back),false);
        give(h,source,reload(back));
        cast(-1,false,3,-3);
        h.assertTrue(!ToolRatings.altered(tool),"Left a native cut");
        System.out.println("IMPACT_FLIP_ROUTE controlled damage=3/0/3 cap=1 heal_veto=1 damage_veto=1 new_owner=1 stale_stick=0 body=3 egg=3 step=3/0 apple=0/3 ticket=1");
        h.succeed();
    }

    static void stages(GameTestHelper h) {
        new ImpactFlipRoutes(h).wavesAndRelease();
    }

    private void nativeWaves(boolean cut) {
        owner.startUsingItem(MAIN_HAND);
        h.assertTrue(owner.getUseItem()==tool,"No held callback");
        try {
            cast(1,true,1,cut ? 0 : -1);
            cast(4,true,2,cut ? 0 : -2);
            cast(8,true,2,cut ? 0 : -2);
        } finally { owner.stopUsingItem(); }
    }

    // The middle and final pulses share the same dose in the recording.
    // Reversing the middle pulse must not change the last pulse.
    private void play(ItemStack stick,boolean middleReversed) {
        var cow=aim();
        user.setItemInHand(MAIN_HAND,stick);
        try {
            cow.setHealth(5);
            stick.use(level,user,MAIN_HAND);
            h.assertTrue(user.getUseItem()==stick,"No held stick");
            hp(cow,5,"premature pulse");
            for (int tick=1;tick<=8;tick++) {
                cow.invulnerableTime=0;
                cow.setHealth(5);
                stick.onUseTick(level,user,duration(stick,user)-tick+1);
                int delta=switch (tick) {
                    case 1 -> -1;
                    case 4 -> middleReversed ? 2 : -2;
                    case 8 -> -2;
                    default -> 0;
                };
                hp(cow,5+delta,"held tick "+tick);
            }
        } finally {
            user.stopUsingItem();
            cow.discard();
        }
    }

    private void wavesAndRelease() {
        nativeWaves(false);
        String all=ATTACK+HeldPulse.suffix(UseEmissions.key(tool,Part.HOLD_DAMAGE));
        var whole=take(h,source,"hold_damage/item",all);
        nativeWaves(true);
        var page=held(owner,whole);
        var middle=take(h,page,"hold_damage","/wave@held!4");
        flip(held(owner,middle),true);
        give(h,page,reload(middle));
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(whole));
        stick=reload(stick);
        play(stick,true);
        var host=held(owner,stick);
        var again=take(h,host,"hold_damage","/wave@held!4");
        flip(held(owner,again),false);
        give(h,host,reload(again));
        play(stick,false);
        give(h,source,reload(take(h,host,"take/hold_damage","")));
        nativeWaves(false);

        cast(5,false,2,-2);
        cast(9,false,4,-4);
        String shortSlot=ATTACK+"@5"+ReleaseSamples.mode(UseEmissions.key(tool,Part.RELEASE_DAMAGE));
        var shortCast=take(h,source,"release_damage/item",shortSlot);
        flip(held(owner,shortCast),true);
        give(h,source,reload(shortCast));
        cast(5,false,2,2);
        cast(9,false,4,-4);
        var original=take(h,source,"release_damage/item",shortSlot);
        flip(held(owner,original),false);
        give(h,source,reload(original));
        cast(5,false,2,-2);
        cast(9,false,4,-4);
        h.assertTrue(!ToolRatings.altered(tool),"Unrestored stream or charge");
        System.out.println("IMPACT_FLIP_STAGES controlled held=-1,+2,-2 restored=-1,-2,-2 release5=-2/+2/-2 release9=-4/-4/-4");
        h.succeed();
    }
}
