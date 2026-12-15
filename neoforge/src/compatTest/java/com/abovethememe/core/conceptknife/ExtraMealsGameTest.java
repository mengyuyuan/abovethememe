package com.abovethememe.core.conceptknife;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.MealDamageGameTestCases.flip;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ExtraMealsGameTest {
    private static final String GAUNTLET="iceandfire:deathworm_gauntlet_red";
    private static final String ATTACK="target/minecraft:player_attack@complete";

    // FakePlayer.tick() is empty. Advance the real use countdown, including
    // the mod's onUseTick, automatic finishUsingItem and NeoForge finish event.
    private static final class Wearer extends FakePlayer {
        Wearer(GameTestHelper h,BlockPos pos) {
            super(h.getLevel(),new GameProfile(UUID.randomUUID(),"GauntletQA"));
            setGameMode(GameType.SURVIVAL);
            moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
            setYHeadRot(0);
        }

        void step() {
            updateUsingItem(getUseItem());
        }
    }

    private static Cow aim(GameTestHelper h,ServerPlayer user) {
        var level=h.getLevel();
        var cow=EntityType.COW.create(level);
        cow.moveTo(user.getX(),user.getEyeY()-cow.getEyeHeight(),user.getZ()+3,0,0);
        cow.setHealth(5);
        h.assertTrue(level.addFreshEntity(cow) && ConceptKnifeDispatcher.findAimedLiving(level,user,32)==cow,
                "No single aimed cow");
        return cow;
    }

    private static void checkHit(GameTestHelper h,ServerPlayer user,Cow cow,int delta) {
        h.assertTrue(cow.getHealth()==5+delta,"Expected "+(5+delta)+" HP, got "+cow.getHealth());
        var hit=cow.getLastDamageSource();
        if (delta<0) h.assertTrue(hit!=null && hit.is(DamageTypes.PLAYER_ATTACK) && hit.getEntity()==user
                && hit.getDirectEntity()==user,"Gauntlet retained a stale attacker");
        else h.assertTrue(hit==null,"Gauntlet damaged before healing");
    }

    private static double complete(GameTestHelper h,Wearer user,ItemStack donor,int delta) {
        var cow=aim(h,user);
        try {
            user.getCooldowns().removeCooldown(donor.getItem());
            user.setItemInHand(MAIN_HAND,donor);
            donor.use(h.getLevel(),user,MAIN_HAND);
            h.assertTrue(user.getUseItem()==donor && user.getUseItemRemainingTicks()==10 && !donor.useOnRelease(),
                    "Gauntlet did not start a ten-tick automatic use");
            for (int i=0;i<9;i++) user.step();
            h.assertTrue(user.getUseItemRemainingTicks()==1 && cow.getHealth()==5,"Hit before completion");
            user.step();
            checkHit(h,user,cow,delta);
            h.assertTrue(!user.isUsingItem() && user.getMainHandItem()==donor
                    && user.getCooldowns().isOnCooldown(donor.getItem()),"Uncut gauntlet cooldown or item changed");
            if (delta==0) h.assertTrue(cow.getDeltaMovement().horizontalDistanceSqr()>0,"Cut removed separate pull");
            return cow.getDeltaMovement().z;
        } finally { cow.discard(); }
    }

    @GameTest(template="arena",batch="mod_meal_direct",timeoutTicks=110)
    public static void gauntletPullReversal(GameTestHelper h) {
        ready(h,()->{
            var owner=new Wearer(h,h.absolutePos(new BlockPos(5,4,2)));
            var donor=tool(GAUNTLET);
            var source=held(owner,donor);
            // There is ordinary damage knockback before the gauntlet pulls.
            // Keep that motion and reverse only the 0.5 horizontal pull.
            for (int pass=0;pass<3;pass++) {
                double z=complete(h,owner,donor,-3);
                h.assertTrue(Math.abs(z-(pass==1 ? .7 : -.3))<.001,"Unexpected net pull "+z);
                if (pass==2) break;
                var paper=take(h,source,"use_push/item","target/push@complete");
                double base=complete(h,owner,donor,-3);
                h.assertTrue(Math.abs(base-.4)<.001,"Lost ordinary recoil "+base);
                var f=held(owner,paper);
                String prefix=DirectionRules.EDIT+"push:"+pass+":direct/";
                var key=ConceptRules.entries(f).stream().map(row->row.keyId())
                        .filter(id->id.startsWith(prefix)).findFirst().orElseThrow();
                h.assertTrue(ActionRoutes.configure(f,key+"/"+(1-pass)),"Failed to reverse pull");
                give(h,source,reload(paper));
            }
            h.assertTrue(!ToolRatings.altered(donor),"Lingering pull direction");
            System.out.println("PUSH_FLIP_GAUNTLET "+GAUNTLET+" z=-.3/.4/.7/.4/-.3 hit=3 cooldown=kept");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="mod_meal_direct",timeoutTicks=110)
    public static void deathwormGauntlet(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var owner=new Wearer(h,pos);
            var donor=tool(GAUNTLET);
            var source=held(owner,donor);
            complete(h,owner,donor,-3);
            var paper=take(h,source,"use_damage/item",ATTACK);
            String ticket=ConceptRules.key(paper);
            complete(h,owner,donor,0);

            var stick=new ItemStack(Items.STICK);
            give(h,held(owner,stick),reload(paper));
            stick=reload(stick);
            var user=player(h,pos.east(2));
            user.setItemInHand(MAIN_HAND,stick);
            var cow=aim(h,user);
            try {
                stick.use(h.getLevel(),user,MAIN_HAND);
                checkHit(h,user,cow,-3);
                h.assertTrue(!user.isUsingItem() && !user.getCooldowns().isOnCooldown(stick.getItem()),
                        "Stick copied the gauntlet's countdown or cooldown");
            } finally { cow.discard(); }

            var host=held(owner,stick);
            var back=take(h,host,"take/use_damage","");
            h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.read(host)==null,"Lost or duplicated ticket");
            flip(h,held(owner,back),true);
            give(h,source,reload(back));
            complete(h,owner,donor,3);
            var reversed=take(h,source,"use_damage/item",ATTACK);
            flip(h,held(owner,reversed),false);
            give(h,source,reload(reversed));
            h.assertTrue(!ToolRatings.altered(donor),"Gauntlet was not restored");
            complete(h,owner,donor,-3);
            System.out.println("MOD_MEAL_DIRECT_GAUNTLET "+GAUNTLET+" nonfood=1 manual_use_ticks=10 automatic_finish=1 native=-3/0/+3/-3 pull=1 cooldown=1 stick=-3 attacker=new");
            h.succeed();
        });
    }
}
