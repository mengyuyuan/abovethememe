package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.PearlBlinkGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** The shooter's cursor, the pearl's old destination and the arrow's eventual
 * collision all point to different places. Only the collision should count. */
final class ArrowLandingGameTestCases {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final BlockPos start,draw,landing;
    private final ServerPlayer donor,shooter;
    private final ItemStack pearl=new ItemStack(Items.ENDER_PEARL);

    ArrowLandingGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        start=h.absolutePos(new BlockPos(3,4,2));
        draw=start.east(4);
        landing=draw.south(6);
        donor=player(h,start);
        shooter=player(h,draw);
        ConceptRules.write(pearl).putString("mode","arrow_landing_"+donor.getStringUUID());
        donor.setItemInHand(MAIN_HAND,pearl);
        shooter.setItemInHand(OFF_HAND,new ItemStack(Items.ARROW,4));
        for (var floor:new BlockPos[]{start.south(6),draw.south(4),landing})
            level.setBlock(floor.below(),Blocks.STONE.defaultBlockState(),3);
    }

    private void collide(Entity shot,BlockPos at) {
        var top=Vec3.atBottomCenterOf(at);
        shot.setPos(top.x,top.y+.25,top.z);
        shot.setDeltaMovement(0,-.75,0);
        FlightImpact.tick(shot,shot::tick);
    }

    private void throwPearl(boolean travel) {
        donor.moveTo(start.getX()+.5,start.getY(),start.getZ()+.5,0,0);
        donor.setHealth(20);
        donor.invulnerableTime=0;
        donor.getCooldowns().removeCooldown(Items.ENDER_PEARL);
        pearl.grow(1);
        pearl.use(level,donor,MAIN_HAND);
        var shots=level.getEntitiesOfClass(ThrownEnderpearl.class,donor.getBoundingBox().inflate(3),
                e->!e.isRemoved() && e.getOwner()==donor);
        h.assertTrue(shots.size()==1 && pearl.getCount()==1,"Missing native pearl launch");
        collide(shots.get(0),start.south(6));
        Vec3 expected=Vec3.atBottomCenterOf(start).add(0,travel ? .25 : 0,travel ? 6 : 0);
        h.assertTrue(shots.get(0).isRemoved() && donor.position().distanceToSqr(expected)<1e-6
                && donor.getHealth()==15,"Wrong donor landing or pearl cost");
    }

    private Arrow shoot(ItemStack bow) {
        shooter.moveTo(draw.getX()+.5,draw.getY(),draw.getZ()+.5,0,22);
        shooter.setItemInHand(MAIN_HAND,bow);
        var before=shooter.position();
        h.assertTrue(shooter.pick(32,1,false) instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK
                && hit.getBlockPos().equals(draw.south(4).below()),"No separate direct-use sight line");
        int wear=bow.getDamageValue(),ammo=shooter.getOffhandItem().getCount();
        bow.use(level,shooter,MAIN_HAND);
        h.assertTrue(shooter.getUseItem()==bow && shooter.position().equals(before),"Blink fired on draw");
        bow.releaseUsing(level,shooter,duration(bow,shooter)-20);
        shooter.stopUsingItem();
        var arrows=level.getEntitiesOfClass(Arrow.class,shooter.getBoundingBox().inflate(3),
                a->!a.isRemoved() && a.getOwner()==shooter);
        h.assertTrue(arrows.size()==1 && shooter.position().equals(before),"Blink fired at release or changed launch");
        h.assertTrue(bow.getDamageValue()==wear+1 && shooter.getOffhandItem().getCount()==ammo-1,"Bow costs changed");
        return arrows.get(0);
    }

    private void land(Arrow arrow,boolean travel) {
        try {
            collide(arrow,landing);
            var expected=Vec3.atBottomCenterOf(travel ? landing : draw);
            h.assertTrue(!arrow.isRemoved() && arrow.position().distanceToSqr(Vec3.atBottomCenterOf(landing))<.04,
                    "Arrow did not stick in the landing block");
            h.assertTrue(shooter.position().distanceToSqr(expected)<.04 && shooter.getHealth()==20
                    && !shooter.getCooldowns().isOnCooldown(Items.ENDER_PEARL),
                    "Unexpected arrow landing "+shooter.position()+" expected "+expected);
            h.assertTrue(donor.position().distanceToSqr(Vec3.atBottomCenterOf(start))<1e-6,
                    "Blink moved the original pearl user");
        } finally {
            arrow.discard();
        }
    }

    private void onImpact(RuleLayer.Focus host) {
        String prefix=DirectionRules.EDIT+"landing:0:direct/host/shot_blink/";
        var choices=ConceptRules.entries(host).stream().filter(e->!e.severed() && e.keyId().startsWith(prefix)).toList();
        h.assertTrue(choices.size()==1,"Missing landing trigger");
        String request=choices.get(0).keyId()+"/1";
        h.assertTrue(ActionRoutes.configure(host,request) && !ActionRoutes.configure(host,request),
                "Rejected impact mode or accepted stale request");
    }

    void carriers() {
        throwPearl(true);
        var source=held(donor,pearl);
        String slot="user/impact"+FlightImpact.suffix(pearl,Part.USE_SHOT,"minecraft:ender_pearl");
        var paper=take(h,source,"shot_blink/item",slot);
        String ticket=ConceptRules.key(paper);
        throwPearl(false);
        var body=ConceptRules.entity(donor,shooter);
        give(h,body,reload(paper));
        String skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(shooter).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        onImpact(body);
        h.assertTrue(NativeMobMechanicEngine.collectAllAvailableActiveSkills(shooter).stream().noneMatch(UseGrants::skill)
                && !NativeMobMechanicEngine.castSkillSpec(level,shooter,skill),"Stale body cast survived impact mode");
        var bow=new ItemStack(Items.BOW);
        land(shoot(bow),true);
        var back=take(h,body,"take/shot_blink","");
        h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.read(body)==null,"Player lost ticket");
        land(shoot(bow),false);

        var skeleton=h.spawn(EntityType.SKELETON,new BlockPos(5,4,3));
        skeleton.setNoAi(true);
        skeleton.setItemInHand(MAIN_HAND,new ItemStack(Items.BOW));
        var mob=ConceptRules.entity(donor,skeleton);
        give(h,mob,reload(back));
        onImpact(mob);
        var startPos=skeleton.position();
        float health=skeleton.getHealth();
        skeleton.performRangedAttack(donor,1);
        var arrows=level.getEntitiesOfClass(Arrow.class,skeleton.getBoundingBox().inflate(3),
                a->!a.isRemoved() && a.getOwner()==skeleton);
        h.assertTrue(arrows.size()==1 && startPos.equals(skeleton.position()),"Skeleton launch or timing changed");
        var arrow=arrows.get(0);
        try {
            var receipt=take(h,mob,"take/shot_blink","");
            h.assertTrue(ticket.equals(ConceptRules.key(receipt)) && MiningGrants.read(mob)==null,"Skeleton lost ticket");
            give(h,source,reload(receipt));
            collide(arrow,landing);
            h.assertTrue(skeleton.position().distanceToSqr(Vec3.atBottomCenterOf(landing))<.04
                    && skeleton.getHealth()==health && shooter.position().distanceToSqr(Vec3.atBottomCenterOf(draw))<1e-6
                    && donor.position().distanceToSqr(Vec3.atBottomCenterOf(start))<1e-6,"Wrong skeleton landing");
        } finally {
            arrow.discard();
            skeleton.discard();
        }
        throwPearl(true);
        h.assertTrue(!ToolRatings.altered(pearl),"Body roundtrip left donor edits");
        System.out.println("LANDING_BODY_PLAYER skill=removed stale=off player=1/0 skeleton=1 detached_in_flight=1 pearl=1/0/1 ticket=1");
        h.succeed();
    }

    void transfer() {
        throwPearl(true);
        var source=held(donor,pearl);
        String slot="user/impact"+FlightImpact.suffix(pearl,Part.USE_SHOT,"minecraft:ender_pearl");
        var paper=take(h,source,"shot_blink/item",slot);
        String ticket=ConceptRules.key(paper);
        throwPearl(false);
        var bow=new ItemStack(Items.BOW);
        give(h,held(donor,bow),reload(paper));
        var host=held(donor,bow);
        onImpact(host);
        bow=reload(bow);
        level.addNewPlayer(shooter);
        try {
            var shot=shoot(bow);
            var saved=shot.saveWithoutId(new CompoundTag());
            shot.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            shooter.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var back=take(h,held(shooter,bow),"take/shot_blink","");
            h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.on(bow)==null,
                    "Detaching lost or duplicated the blink ticket");
            give(h,source,reload(back));
            var loaded=EntityType.ARROW.create(level);
            loaded.load(saved);
            h.assertTrue(level.addFreshEntity(loaded) && loaded.getOwner()==shooter,"Reloaded arrow lost its shooter");
            land(loaded,true);
            land(shoot(bow),false);
            h.assertTrue(bow.getDamageValue()==2 && shooter.getOffhandItem().getCount()==2,
                    "Returning the blink rewound bow wear or ammo");
        } finally {
            level.removePlayerImmediately(shooter,Entity.RemovalReason.DISCARDED);
        }
        throwPearl(true);
        h.assertTrue(!ToolRatings.altered(pearl),"Residual donor edits");
        System.out.println("LANDING_BOW_BLINK pearl=1/0/1 draw=0 release=0 ground=1/0 handoff=1 reload=1 ammo=2 wear=2 hp=20 ticket=1");
        h.succeed();
    }
}
