package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

import static com.abovethememe.capability.sever.ISeveredCapability.TRAIT_REGEN_COLONY;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Real health changes in controlled press, hold and release callbacks.
 * The registered donor supplies the use countdown, not the healing. */
final class HealingGameTestCases {
    private static final String USER="user/heal", TARGET="target/heal";
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,user;
    private final ItemStack tool=HeldPulseGameTest.donor();
    private final Focus source;

    HealingGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        owner=player(h,h.absolutePos(new BlockPos(3,4,2)));
        user=player(h,h.absolutePos(new BlockPos(3,4,6)));
        user.setYRot(-90);
        user.setYHeadRot(-90);
        ConceptRules.write(tool).putString("mode","heal_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,tool);
        source=held(owner,tool);
    }

    private void invoke(int tick,boolean held,Runnable action) {
        int remaining=tick<0 ? -1 : duration(tool,owner)-tick;
        try (var scope=AbilitySource.enter(owner,tool,remaining)) {
            if (held) UseEmissions.tick(tool,owner,remaining,action);
            else UseEmissions.invoke(tool,owner,tick>=0,true,()->{action.run();return true;});
        }
    }

    private void hp(LivingEntity who,float expected,String stage) {
        h.assertTrue(who.getHealth()==expected,stage+" expected "+expected+" hp, got "+who.getHealth());
    }

    private Cow aimed() {
        var cow=EntityType.COW.create(level);
        cow.moveTo(user.getX()+3,user.getEyeY()-cow.getEyeHeight(),user.getZ(),0,0);
        cow.setHealth(2);
        h.assertTrue(level.addFreshEntity(cow) && ConceptKnifeDispatcher.findAimedLiving(level,user,32)==cow,
                "No cow in sight");
        return cow;
    }

    private ItemStack mount(ItemStack paper) {
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(paper));
        stick=reload(stick);
        user.setItemInHand(MAIN_HAND,stick);
        stick.use(level,user,MAIN_HAND);
        return stick;
    }

    private void restore(ItemStack stick,String path) {
        give(h,source,take(h,held(owner,stick),"take/"+path,""));
        h.assertTrue(!ToolRatings.altered(tool) && MiningGrants.on(stick)==null,"Unrestored "+path);
        float before=user.getHealth();
        stick.use(level,user,MAIN_HAND);
        hp(user,before,"former stick");
    }

    // Only one point fits on the first recipient. Preserve the 2.5 point dose
    // without summing it with the second recipient's heal.
    private void mixed(boolean self,boolean target) { mixed(self,target,false); }

    private void mixed(boolean self,boolean target,boolean left) {
        var first=EntityType.COW.create(level);
        var second=EntityType.COW.create(level);
        first.moveTo(owner.getX(),owner.getY(),owner.getZ()+2,0,0);
        second.setHealth(2);
        owner.setHealth(8);
        Runnable effects=()->{
            first.hurt(level.damageSources().generic(),1);
            hp(first,first.getMaxHealth()-1,"uncut damage");
            first.addEffect(new MobEffectInstance(MobEffects.REGENERATION,63),owner);
            first.heal(2.5f);
            second.heal(6);
            owner.heal(1.5f);
            owner.heal(2);
        };
        if (left) UseEmissions.gesture(tool,owner,UseEmissions.Gesture.LEFT,first,null,()->{
            effects.run();
            return false;
        });
        else invoke(-1,false,effects);
        hp(first,first.getMaxHealth()-(target ? 0 : 1),"first recipient");
        hp(second,target ? 8 : 2,"second recipient");
        hp(owner,self ? 11.5f : 8,"own two heals");
        h.assertTrue(first.hasEffect(MobEffects.REGENERATION),"Healing cut removed regeneration");
    }

    void roles() {
        owner.setHealth(owner.getMaxHealth());
        invoke(-1,false,()->owner.heal(7));
        h.assertTrue(HitEffects.slots(level,tool,Part.USE_HEAL).isEmpty(),"Full health produced a sample");
        var cap=SeveredCapabilityProvider.get(owner).orElseThrow();
        cap.addSeveredTrait(TRAIT_REGEN_COLONY);
        use(-1,false,7,false);
        cap.removeSeveredTrait(TRAIT_REGEN_COLONY);
        h.assertTrue(HitEffects.slots(level,tool,Part.USE_HEAL).isEmpty(),"Canceled healing produced a sample");
        mixed(true,true);
        h.assertTrue(HitEffects.slots(level,tool,Part.USE_HEAL).equals(Set.of(USER,TARGET))
                && HitEffects.slots(level,tool,Part.USE_DAMAGE).contains("target/minecraft:generic")
                && HitEffects.slots(level,tool,Part.USE_STATUS).contains("target/minecraft:regeneration"),
                "Damage, status or healing not separated");
        var paper=take(h,source,"use_heal/item",USER);
        mixed(false,true);
        var cow=aimed();
        try {
            user.setHealth(5);
            var stick=mount(paper);
            hp(user,8.5f,"new wielder");
            hp(cow,2,"self grant hit aim");
            hp(owner,8,"old wielder");
            h.assertTrue(!user.hasEffect(MobEffects.REGENERATION) && !cow.hasEffect(MobEffects.REGENERATION),
                    "Healing replay included regeneration");
            var recipient=SeveredCapabilityProvider.get(user).orElseThrow();
            recipient.addSeveredTrait(TRAIT_REGEN_COLONY);
            stick.use(level,user,MAIN_HAND);
            hp(user,8.5f,"replay bypassed healing immunity");
            recipient.removeSeveredTrait(TRAIT_REGEN_COLONY);
            restore(stick,"use_heal");
            mixed(true,true);
        } finally { cow.discard(); }
        System.out.println("HEALING_ROLES controlled full=ignored canceled=ignored immunity=kept user=3.5/0/3.5 other_wielder=3.5 damage=1 regeneration=kept");
        h.succeed();
    }

    private void move(Focus from,Focus to,String ticket) {
        var paper=take(h,from,"take/use_heal","");
        h.assertTrue(ticket.equals(ConceptRules.key(paper)) && MiningGrants.read(from)==null,
                "Duplicate or changed grant on "+from.mode());
        give(h,to,reload(paper));
    }

    void carriers() { carriers(false); }

    void carriers(boolean leftClick) {
        String target=leftClick ? TARGET+"@left" : TARGET;
        mixed(true,true,leftClick);
        var paper=take(h,source,"use_heal/item",target);
        var ticket=ConceptRules.key(paper);
        mixed(true,false,leftClick);
        var cow=aimed();
        var body=ConceptRules.entity(owner,user);
        String skill;
        try {
            user.setHealth(6);
            var stick=mount(paper);
            hp(cow,4.5f,"aimed stick");
            hp(user,6,"target grant used on wielder");
            h.assertTrue(!cow.hasEffect(MobEffects.REGENERATION) && cow.getLastDamageSource()==null
                    && HitEffects.slots(level,stick,Part.USE_HEAL).isEmpty(),"Leaked effect, damage or self-learning");
            move(held(owner,stick),body,ticket);
            stick.use(level,user,MAIN_HAND);
            hp(cow,4.5f,"stale stick");
            user.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                    .filter(UseGrants::skill).findFirst().orElseThrow();
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,user,skill),"No player skill");
            hp(cow,7,"aimed skill");
            hp(user,6,"skill recipient");
        } finally { cow.discard(); }

        var hen=h.spawn(EntityType.CHICKEN,new BlockPos(7,4,2));
        var bird=ConceptRules.entity(owner,hen);
        move(body,bird,ticket);
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Stale skill");
        hen.setHealth(1);
        lay(h,hen,hen.blockPosition());
        hp(hen,3.5f,"egg");

        var at=user.blockPosition().below();
        level.setBlockAndUpdate(at,Blocks.BRICKS.defaultBlockState());
        var floor=ConceptRules.block(owner,at);
        move(bird,floor,ticket);
        hen.discard();
        user.move(MoverType.SELF,new Vec3(0,-.1,0));
        hp(user,8.5f,"visitor");
        ActionSites.stepped(level,at,user);
        hp(user,8.5f,"repeated contact");

        var apple=new ItemStack(Items.APPLE);
        move(floor,held(owner,apple),ticket);
        user.getFoodData().setFoodLevel(8);
        user.setItemInHand(MAIN_HAND,apple);
        apple.use(level,user,MAIN_HAND);
        user.stopUsingItem();
        hp(user,8.5f,"interrupted apple");
        user.setGameMode(GameType.CREATIVE);
        finish(user,apple);
        hp(user,11,"creative apple");
        var left=user.getMainHandItem();
        h.assertTrue(left.is(Items.APPLE) && left.getCount()==1,"Lost reusable serving");
        move(held(owner,left),source,ticket);
        h.assertTrue(!ToolRatings.altered(tool),"Healing marker remained");
        hp(owner,11.5f,"original owner changed during transfers");
        mixed(true,true,leftClick);

        user.setGameMode(GameType.SURVIVAL);
        var serving=new ItemStack(Items.APPLE);
        give(h,held(owner,serving),take(h,source,"use_heal/item",target));
        finish(user,serving);
        hp(user,13.5f,"survival apple");
        h.assertTrue(serving.isEmpty(),"Survival apple was free");
        System.out.println((leftClick ? "GESTURE_ROUTE" : "HEALING_ROUTE")+" controlled target=2.5 partial=1 crowd=isolated stick=1 skill=1 egg=1 step=1/0 apple=0/1 survival=1 ticket=1 restore=1");
        h.succeed();
    }

    private void use(int tick,boolean held,float amount,boolean active) {
        owner.setHealth(6);
        invoke(tick,held,()->owner.heal(amount));
        hp(owner,6+(active ? amount : 0),"native tick "+tick);
    }

    private void sequence(boolean ends,boolean middle) {
        owner.startUsingItem(MAIN_HAND);
        h.assertTrue(owner.getUseItem()==tool,"Missing use countdown");
        use(1,true,1,ends);
        use(4,true,2,middle);
        use(8,true,3,ends);
        owner.stopUsingItem();
    }

    void waves() {
        sequence(true,true);
        var whole=USER+HeldPulse.suffix(UseEmissions.key(tool,Part.HOLD_HEAL));
        var middle=take(h,source,"hold_heal/item",whole+"!4");
        h.assertTrue(!HitEffects.slots(level,tool,Part.HOLD_HEAL).contains(whole),"Partial sequence offered twice");
        sequence(true,false);
        user.setHealth(5);
        var once=mount(middle);
        hp(user,7,"middle pulse");
        h.assertTrue(!user.isUsingItem(),"Single pulse started a stream");
        restore(once,"hold_heal");
        sequence(true,true);
        var sheet=take(h,source,"hold_heal/item",whole);
        sequence(false,false);
        var stick=mount(sheet);
        h.assertTrue(user.getUseItem()==stick,"Missing stream");
        hp(user,7,"before stream");
        for (int i=1;i<=8;i++) {
            stick.onUseTick(level,user,duration(stick,user)-i+1);
            hp(user,i<4 ? 8 : i<8 ? 10 : 13,"held stick tick "+i);
        }
        user.stopUsingItem();
        h.assertTrue(HitEffects.slots(level,stick,Part.HOLD_HEAL).isEmpty(),"Replay copied held heal");
        restore(stick,"hold_heal");
        sequence(true,true);
        System.out.println("HEALING_WAVES controlled ticks=1,4,8 amounts=1,2,3 middle=111/101/111 stream=000/111 stick=7/8/10/13");
        h.succeed();
    }

    void release() {
        use(5,false,2,true);
        use(9,false,4,true);
        var suffix="@5"+ReleaseSamples.mode(UseEmissions.key(tool,Part.RELEASE_HEAL));
        var shortRelease=take(h,source,"release_heal/item",USER+suffix);
        use(5,false,2,false);
        use(9,false,4,true);
        use(-1,false,3,true);
        user.setHealth(5);
        var stick=mount(shortRelease);
        hp(user,7,"short release");
        restore(stick,"release_heal");
        use(5,false,2,true);
        System.out.println("HEALING_RELEASE controlled 5t=2/0/2 9t=4 press=3 stick=2");
        h.succeed();
    }
}
