package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.MealDamageGameTest.bottle;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class MealDamageGameTestCases {
    private static final String MAGIC="user/minecraft:magic";
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner;
    private final ItemStack donor=new ItemStack(Items.BREAD);

    MealDamageGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        owner=diner(h,h.absolutePos(new BlockPos(5,4,2)));
        ConceptRules.write(donor).putString("mode","meal_damage_"+owner.getStringUUID());
    }

    // FakePlayer rejects all damage. Only the connection is borrowed from it.
    static ServerPlayer diner(GameTestHelper h,BlockPos pos) {
        var stub=player(h,pos);
        var player=MealDamageGameTest.diner(h,stub);
        player.connection=stub.connection;
        player.setGameMode(GameType.SURVIVAL);
        player.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        for (String name:new String[]{"spawnInvulnerableTime","f_8920_"}) {
            try {
                var grace=ServerPlayer.class.getDeclaredField(name);
                grace.setAccessible(true);
                grace.setInt(player,0);
                return player;
            } catch (ReflectiveOperationException ignored) {}
        }
        throw new AssertionError("Missing spawn grace on test diner");
    }

    private void hp(LivingEntity target,float expected,String stage) {
        h.assertTrue(target.getHealth()==expected,stage+" expected "+expected+" HP, got "+target.getHealth());
    }

    // A controlled Item.finishUsingItem body. Eat real bread first so the original
    // stack has already disappeared at the instant the script deals its damage.
    private void serving(int delta) {
        var stack=donor.copy();
        owner.invulnerableTime=0;
        owner.setHealth(10);
        owner.getFoodData().setFoodLevel(8);
        owner.setItemInHand(MAIN_HAND,stack);
        try (var context=AbilitySource.enter(owner,stack,0);
             var sample=ObservedItemUse.begin(stack,owner,ObservedItemUse.Trigger.FINISH,MAIN_HAND,0,null,null)) {
            HitEffects.finish(stack,owner,()->{
                var result=stack.getItem().finishUsingItem(stack,level,owner);
                h.assertTrue(stack.isEmpty() && result.isEmpty() && owner.getFoodData().getFoodLevel()==13,
                        "Changed cost or nutrition of actual bread");
                owner.hurt(level.damageSources().magic(),2);
                return result;
            });
        }
        hp(owner,10+delta,"bread");
    }

    private ItemStack detach(Focus host,String ticket) {
        var paper=take(h,host,"take/finish_damage","");
        h.assertTrue(MiningGrants.read(host)==null && ticket.equals(ConceptRules.key(paper)),
                "Old host or duplicate meal ticket");
        return reload(paper);
    }

    static void flip(GameTestHelper h,Focus focus,boolean reverse) {
        String prefix=DirectionRules.EDIT+"harm:"+(reverse ? 0 : 1)+":";
        var row=ConceptRules.entries(focus).stream().filter(entry->entry.keyId().startsWith(prefix))
                .findFirst().orElseThrow();
        String request=row.keyId()+(reverse ? "/1" : "/0");
        h.assertTrue(ActionRoutes.configure(focus,request) && !ActionRoutes.configure(focus,request),
                "Invalid or stale meal flip "+request);
    }

    void route() {
        var user=diner(h,owner.blockPosition().south(5));
        var source=held(owner,donor);
        serving(-2);
        var paper=take(h,source,"finish_damage/item",MAGIC);
        String ticket=ConceptRules.key(paper);
        serving(0);
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(paper));
        stick=reload(stick);
        user.setItemInHand(MAIN_HAND,stick);
        user.setHealth(12);
        stick.use(level,user,MAIN_HAND);
        hp(user,10,"new wielder");
        hp(owner,10,"original diner");
        h.assertTrue(user.getLastDamageSource()!=null && user.getLastDamageSource().is(DamageTypes.MAGIC)
                && user.getLastDamageSource().getEntity()==null,"Wrong cause or artificial attacker");

        var body=ConceptRules.entity(owner,user);
        give(h,body,detach(held(owner,stick),ticket));
        user.invulnerableTime=0;
        stick.use(level,user,MAIN_HAND);
        hp(user,10,"detached stick");
        user.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        var skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Body skill missing");
        hp(user,8,"body skill");

        var hen=h.spawn(EntityType.CHICKEN,new BlockPos(7,4,2));
        var bird=ConceptRules.entity(owner,hen);
        give(h,bird,detach(body,ticket));
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Old body skill survived");
        hen.setHealth(4);
        lay(h,hen,hen.blockPosition());
        hp(hen,2,"egg");

        var at=user.blockPosition().below();
        level.setBlockAndUpdate(at,Blocks.BRICKS.defaultBlockState());
        var floor=ConceptRules.block(owner,at);
        give(h,floor,detach(bird,ticket));
        hen.discard();
        user.invulnerableTime=0;
        user.move(MoverType.SELF,new Vec3(0,-.1,0));
        hp(user,6,"visitor");
        user.invulnerableTime=0;
        ActionSites.stepped(level,at,user);
        hp(user,6,"continuous contact");

        var apple=new ItemStack(Items.APPLE);
        var food=held(owner,apple);
        give(h,food,detach(floor,ticket));
        user.getFoodData().setFoodLevel(8);
        user.setItemInHand(MAIN_HAND,apple);
        apple.use(level,user,MAIN_HAND);
        h.assertTrue(user.isUsingItem(),"Apple failed to start");
        user.stopUsingItem();
        hp(user,6,"interrupted apple");
        var back=detach(food,ticket);
        flip(h,held(owner,back),true);
        give(h,source,reload(back));
        serving(2);
        var reversed=take(h,source,"finish_damage/item",MAGIC);
        flip(h,held(owner,reversed),false);
        give(h,source,reload(reversed));
        serving(-2);
        h.assertTrue(!ToolRatings.altered(donor),"Meal not restored");

        give(h,food,take(h,source,"finish_damage/item",MAGIC));
        user.invulnerableTime=0;
        finish(user,apple);
        hp(user,4,"completed apple");
        h.assertTrue(apple.isEmpty() && user.getFoodData().getFoodLevel()==12
                && HitEffects.slots(level,new ItemStack(Items.APPLE),Part.FINISH_DAMAGE).isEmpty(),
                "The graft changed apple nutrition, cost or native samples");
        System.out.println("MEAL_DIRECT_ROUTE controlled bread=-2/0/+2/-2 hunger=5 consumed_before_hit=1 stick=2/0 body=2 egg=2 step=2/0 apple=0/2 hunger=4 relearn=0");
        h.succeed();
    }

    void potion() {
        // A vanilla instant dose is attributed to its drinker. The GameTest
        // server defaults to PvP off even when server.properties says true.
        var server=level.getServer();
        boolean pvp=server.isPvpAllowed();
        try {
            owner.setHealth(16);
            server.setPvpAllowed(false);
            finish(owner,bottle());
            hp(owner,16,"protected drinker");
            server.setPvpAllowed(true);
            potionIngredient();
        } finally {
            server.setPvpAllowed(pvp);
        }
        h.succeed();
    }

    private void potionIngredient() {
        finish(owner,bottle());
        hp(owner,10,"ordinary potion of harming");
        var next=bottle();
        String key="potion:0:minecraft:instant_damage";
        h.assertTrue(ItemMechanicInspector.collectItemEntries(next).stream().filter(e->e.keyId().equals(key)).count()==1
                && HitEffects.slots(level,next,Part.FINISH_DAMAGE).isEmpty(),
                "Harming dose missing or learned again");
        int kind=com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
        h.assertTrue(!ItemMechanicInspector.severItemTrait(next,kind,0,key).isEmpty()
                && ItemMechanicInspector.severItemTrait(next,kind,0,key).isEmpty(),"Invalid original potion cut");
        owner.invulnerableTime=0;
        finish(owner,next);
        hp(owner,10,"potion with damage ingredient removed");
        System.out.println("MEAL_DIRECT_POTION protected=0 real=6/0 ingredient=1 duplicate=0");
    }
}
