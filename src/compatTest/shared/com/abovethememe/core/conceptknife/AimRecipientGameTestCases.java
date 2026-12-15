package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** A real heal in a controlled use callback. The nearest creature is beside
 * the wielder, the aimed creature is farther away, and the donor stays put. */
final class AimRecipientGameTestCases {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,user;
    private final ItemStack tool=HeldPulseGameTest.donor();

    AimRecipientGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        user=player(h,pos);
        owner=player(h,pos.south(8));
        ConceptRules.write(tool).putString("mode","recipient_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,tool);
    }

    private void source(boolean heals) {
        owner.setHealth(4);
        try (var scope=AbilitySource.enter(owner,tool,-1)) {
            UseEmissions.invoke(tool,owner,false,true,()->{owner.heal(2.5f);return true;});
        }
        hp(owner,heals ? 6.5f : 4,"original self heal");
    }

    private void hp(LivingEntity who,float expected,String stage) {
        h.assertTrue(who.getHealth()==expected,stage+" expected "+expected+" got "+who.getHealth());
    }

    private void edit(Focus host,String axis,int before,int after) {
        String prefix=DirectionRules.EDIT+axis+":"+before+":direct/host/use_heal/";
        var choices=ConceptRules.entries(host).stream().filter(e->!e.severed() && e.keyId().startsWith(prefix)).toList();
        h.assertTrue(choices.size()==1,"Missing "+prefix);
        String path=choices.get(0).keyId();
        String request=path+"/"+after;
        h.assertTrue(!ActionRoutes.configure(host,path+"/99") && ActionRoutes.configure(host,request)
                && !ActionRoutes.configure(host,request),"Bad or stale edit "+request);
    }

    private Cow witness(BlockPos pos) {
        var cow=EntityType.COW.create(level);
        cow.moveTo(pos.getX()+.5,user.getEyeY()-cow.getEyeHeight(),pos.getZ()+.5,0,0);
        cow.setNoAi(true);
        h.assertTrue(level.addFreshEntity(cow),"Missing test cow at "+pos);
        return cow;
    }

    private void cast(ItemStack stick,LivingEntity expected,String stage,LivingEntity... candidates) {
        for (var who:candidates) who.setHealth(4);
        stick.use(level,user,MAIN_HAND);
        for (var who:candidates) hp(who,who==expected ? 6.5f : 4,stage+" #"+who.getId());
        hp(owner,4,stage+" donor");
    }

    private void hit(Cow victim,boolean healSelf) {
        user.setHealth(4);
        victim.setHealth(4);
        victim.invulnerableTime=0;
        h.assertTrue(victim.hurt(level.damageSources().playerAttack(user),1),"Rejected base hit");
        hp(victim,healSelf ? 3 : 5.5f,"melee recipient");
        hp(user,healSelf ? 6.5f : 4,"melee user");
    }

    private void land(Wolf wolf,ServerPlayer expected,String stage) {
        h.assertTrue(wolf.getOwner()==expected,"Wrong live owner "+stage);
        owner.setHealth(4);
        user.setHealth(4);
        wolf.setHealth(4);
        PistonDrive.landed(wolf);
        hp(owner,expected==owner ? 6.5f : 4,stage+" first player");
        hp(user,expected==user ? 6.5f : 4,stage+" second player");
        hp(wolf,4,stage+" wolf");
    }

    void bond() {
        source(true);
        var donor=held(owner,tool);
        var paper=take(h,donor,"use_heal/item","user/heal");
        String ticket=ConceptRules.key(paper);
        source(false);
        level.addNewPlayer(owner);
        level.addNewPlayer(user);
        try {
            var wolf=h.spawn(EntityType.WOLF,new BlockPos(5,4,4));
            var other=h.spawn(EntityType.WOLF,new BlockPos(5,4,7));
            wolf.tame(owner);
            other.tame(user);
            var original=ConceptRules.entity(owner,wolf);
            var next=ConceptRules.entity(user,wolf);
            var spare=ConceptRules.entity(user,other);
            give(h,original,reload(paper));
            edit(original,"recipient",0,5);
            land(wolf,owner,"initial, stranger is closer");

            // Transfer the relationship through real concept papers without
            // moving or editing the healing grant on the first wolf.
            var relations=new RelationCuts();
            var oldBond=relations.cut(original,"pet");
            var newBond=relations.cut(spare,"pet");
            h.assertTrue(!oldBond.isEmpty() && !newBond.isEmpty(),"Missing owner papers");
            give(h,next,newBond);
            land(wolf,user,"swapped owner");
            var back=relations.cut(next,"pet");
            h.assertTrue(!back.isEmpty(),"Missing transferred owner paper");
            land(wolf,null,"ownerless");
            give(h,spare,back);
            give(h,original,oldBond);
            land(wolf,owner,"restored owner");
            var returned=take(h,original,"take/use_heal","");
            h.assertTrue(ticket.equals(ConceptRules.key(returned)) && MiningGrants.read(original)==null,
                    "Healing grant lost or copied across ownership changes");
            give(h,donor,reload(returned));
            PistonDrive.landed(wolf);
            hp(owner,6.5f,"former wolf grant");
            hp(user,4,"former second owner");
            hp(wolf,4,"former recipient");
            h.assertTrue(other.getOwner()==user && wolf.getOwner()==owner && !ToolRatings.altered(tool),
                    "Relationship or donor not restored");
            source(true);
        } finally {
            level.removePlayerImmediately(user,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(owner,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        }
        System.out.println("RECIPIENT_OWNER_HEAL controlled=2.5/0/2.5 owner=first/second/none/first wolf=0 detached=0 bonds=2 ticket=1");
        h.succeed();
    }

    void exchange() {
        source(true);
        var donor=held(owner,tool);
        var paper=take(h,donor,"use_heal/item","user/heal");
        String ticket=ConceptRules.key(paper);
        source(false);
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(paper));
        edit(held(owner,stick),"recipient",0,3);
        stick=reload(stick);
        user.setItemInHand(MAIN_HAND,stick);
        var host=held(owner,stick);
        var at=user.blockPosition();
        // The arena's centre column is tracked. Keep the lateral cow in its chunk.
        var side=(at.getX()&15)<8 ? Direction.EAST : Direction.WEST;
        var wall=at.above().south();
        var screen=at.above().relative(side);
        var first=witness(at.south(3));
        var behind=witness(at.south(6));
        var near=witness(at.relative(side,2));
        var candidates=new LivingEntity[]{user,first,behind,near};
        try {
            h.assertTrue(ConceptKnifeDispatcher.findAimedLiving(level,user,32)==first,"No front target");
            cast(stick,first,"aim",candidates);
            level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
            h.assertTrue(!user.hasLineOfSight(first),"Aim wall did not occlude");
            cast(stick,null,"blocked aim",candidates);
            level.setBlockAndUpdate(wall,Blocks.AIR.defaultBlockState());
            edit(host,"recipient",3,4);
            cast(stick,near,"nearest",candidates);
            level.setBlockAndUpdate(screen,Blocks.STONE.defaultBlockState());
            h.assertTrue(!user.hasLineOfSight(near) && user.hasLineOfSight(first),"Invalid nearest wall");
            cast(stick,first,"nearest visible",candidates);
            level.setBlockAndUpdate(screen,Blocks.AIR.defaultBlockState());
            edit(host,"recipient",4,1);
            cast(stick,user,"self",candidates);
            edit(host,"recipient",1,0);
            cast(stick,user,"original",candidates);
            edit(host,"recipient",0,3);
            var moved=take(h,host,"take/use_heal","");
            h.assertTrue(ticket.equals(ConceptRules.key(moved)) && MiningGrants.on(stick)==null,"Stick retained paper");
            cast(stick,null,"old stick",candidates);
            user.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var body=ConceptRules.entity(owner,user);
            give(h,body,reload(moved));
            var skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                    .filter(UseGrants::skill).findFirst().orElseThrow();
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,user,skill),"No default skill");
            hp(user,6.5f,"new carrier did not reset recipient");
            hp(first,4,"old aim remained");
            edit(body,"recipient",0,2);
            edit(body,"landing",0,2);
            h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Melee left old skill");
            hit(near,false);
            edit(body,"recipient",2,1);
            hit(near,true);
            hp(first,4,"melee hit gaze target");
            hp(behind,4,"melee hit bystander");
            var returned=take(h,body,"take/use_heal","");
            h.assertTrue(ticket.equals(ConceptRules.key(returned)) && MiningGrants.read(body)==null,"Body retained paper");
            give(h,donor,reload(returned));
            h.assertTrue(!ToolRatings.altered(tool),"Donor remained cut");
            source(true);
        } finally {
            level.setBlockAndUpdate(wall,Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(screen,Blocks.AIR.defaultBlockState());
            first.discard();
            behind.discard();
            near.discard();
        }
        System.out.println("RECIPIENT_AIM_HEAL controlled=2.5/0/2.5 aim=front/blocked nearest=side/front self=1 reset=1 melee=other/self stale=off ticket=1");
        h.succeed();
    }
}
