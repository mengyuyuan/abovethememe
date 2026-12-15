package com.abovethememe.core.conceptknife;

import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.PearlBlinkGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Run the actual launch and collision on either side of each edit. */
final class PearlBlinkGameTestCases {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final BlockPos start,landing;
    private final ServerPlayer owner;
    private final ItemStack pearl=new ItemStack(Items.ENDER_PEARL);

    PearlBlinkGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        start=h.absolutePos(new BlockPos(3,4,2));
        landing=start.south(6);
        level.setBlock(landing.below(),Blocks.STONE.defaultBlockState(),3);
        owner=player(h,start);
        ConceptRules.write(pearl).putString("mode","pearl_blink_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,pearl);
    }

    private ThrownEnderpearl launch() {
        owner.moveTo(start.getX()+.5,start.getY(),start.getZ()+.5,0,0);
        owner.invulnerableTime=0;
        owner.setHealth(20);
        owner.setDeltaMovement(Vec3.ZERO);
        owner.getCooldowns().removeCooldown(Items.ENDER_PEARL);
        pearl.grow(1);
        pearl.use(level,owner,MAIN_HAND);
        var shots=level.getEntitiesOfClass(ThrownEnderpearl.class,owner.getBoundingBox().inflate(3),
                shot->!shot.isRemoved() && shot.getOwner()==owner);
        h.assertTrue(shots.size()==1 && pearl.getCount()==1 && ItemPowerActivation.cooldownTicks(owner,Items.ENDER_PEARL)==20,
                "Blink cut affected launch, cost or cooldown");
        return shots.get(0);
    }

    private void land(ThrownEnderpearl shot,boolean teleport) {
        land(shot,teleport,15);
    }

    private void land(ThrownEnderpearl shot,boolean teleport,int health) {
        // Place the thrown entity just above its final block to eliminate launch spread.
        // Let its own tick handle the collision, teleport event, damage and removal.
        var expected=Vec3.atBottomCenterOf(landing).add(0,.25,0);
        shot.setPos(expected.x,expected.y,expected.z);
        shot.setDeltaMovement(0,-.75,0);
        FlightImpact.tick(shot,shot::tick);
        h.assertTrue(shot.isRemoved() && owner.getHealth()==health,"Wrong pearl damage or removal, hp="+owner.getHealth());
        if (!teleport) expected=Vec3.atBottomCenterOf(start);
        h.assertTrue(owner.position().distanceToSqr(expected)<1e-6,
                "Expected pearl destination "+expected+" but was "+owner.position());
    }

    private void flip(ItemStack paper,boolean reverse) {
        var f=held(owner,paper);
        String prefix=DirectionRules.EDIT+"harm:"+(reverse ? 0 : 1)+":";
        var choices=ConceptRules.entries(f).stream().filter(e->e.keyId().startsWith(prefix)).toList();
        h.assertTrue(choices.size()==1,"Missing landing cost flip");
        h.assertTrue(ActionRoutes.configure(f,choices.get(0).keyId()+(reverse ? "/1" : "/0")),"Cost flip failed");
    }

    void landingCost() {
        var source=held(owner,pearl);
        String suffix=FlightImpact.suffix(pearl,Part.USE_SHOT,"minecraft:ender_pearl");
        String fee="user/minecraft:fall"+suffix;
        land(launch(),true);
        var flight=take(h,source,"shot_blink/item","user/impact"+suffix);
        land(launch(),false);
        var cost=take(h,source,"shot_damage/item",fee);
        land(launch(),false,20);
        give(h,source,reload(flight));
        land(launch(),true,20);
        var stick=new ItemStack(Items.STICK);
        var host=held(owner,stick);
        give(h,host,reload(cost));
        var friend=player(h,start.east(5));
        friend.setItemInHand(MAIN_HAND,stick);
        var before=friend.position();
        stick.use(level,friend,MAIN_HAND);
        h.assertTrue(friend.getHealth()==15 && friend.position().equals(before),"Cost brought blink or missed user");
        cost=take(h,host,"take/shot_damage","");
        flip(cost,true);
        give(h,source,reload(cost));
        var shot=launch();
        owner.setHealth(10);
        land(shot,true,15);
        h.assertTrue(owner.getHealth()==15,"Landing did not heal");
        cost=take(h,source,"shot_damage/item",fee);
        flip(cost,false);
        give(h,source,reload(cost));
        land(launch(),true);
        h.assertTrue(!ToolRatings.altered(pearl),"Residual cost cut");
        System.out.println("BLINK_PEARL_COST fall=5/5/0/0/-5/5 landing=1/0/0/1/1/1 stick=5 move=0 restored=1");
        h.succeed();
    }

    void transfer() {
        land(launch(),true);
        var source=held(owner,pearl);
        String slot="user/impact"+FlightImpact.suffix(pearl,Part.USE_SHOT,"minecraft:ender_pearl");
        var beforeCut=launch();
        var paper=take(h,source,"shot_blink/item",slot);
        String ticket=ConceptRules.key(paper);
        land(beforeCut,true);
        land(launch(),false);

        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(paper));
        stick=reload(stick);
        var pos=start.east(4);
        var floor=pos.south(4).below();
        level.setBlock(floor,Blocks.STONE.defaultBlockState(),3);
        var friend=player(h,pos);
        friend.setXRot(22);
        friend.setYRot(0);
        friend.setItemInHand(MAIN_HAND,stick);
        var hit=(BlockHitResult)friend.pick(32,1,false);
        h.assertTrue(hit.getType()==HitResult.Type.BLOCK && hit.getBlockPos().equals(floor),"Missed test floor");
        h.assertTrue(VoidPrisonManager.imprison(level,owner,friend,190L),"Could not create prison");
        try {
            var inside=friend.position();
            stick.use(level,friend,MAIN_HAND);
            h.assertTrue(friend.position().equals(inside) && VoidPrisonManager.isImprisoned(friend.getUUID()),
                    "Borrowed blink escaped prison");
        } finally {
            VoidPrisonManager.release(level.getServer(),friend.getUUID());
        }
        stick.use(level,friend,MAIN_HAND);
        h.assertTrue(friend.position().distanceToSqr(hit.getLocation())<.04 && friend.getHealth()==20
                && stick.getCount()==1 && !friend.getCooldowns().isOnCooldown(Items.ENDER_PEARL)
                && !friend.getCooldowns().isOnCooldown(Items.STICK)
                && level.getEntitiesOfClass(ThrownEnderpearl.class,friend.getBoundingBox().inflate(8),
                shot->!shot.isRemoved() && shot.getOwner()==friend).isEmpty(),"Stick inherited more than blink or missed aim: "+friend.position());
        h.assertTrue(owner.position().distanceToSqr(Vec3.atBottomCenterOf(start))<1e-6,"Moved previous owner");

        var beforeReturn=launch();
        var host=held(friend,stick);
        var back=take(h,host,"take/shot_blink","");
        h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.read(host)==null,"Lost or duplicated blink");
        give(h,source,reload(back));
        land(beforeReturn,false);
        land(launch(),true);
        h.assertTrue(!ToolRatings.altered(pearl),"Unexpected residual pearl edits");
        friend.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,22);
        stick.use(level,friend,MAIN_HAND);
        h.assertTrue(friend.position().distanceToSqr(Vec3.atBottomCenterOf(pos))<1e-6,"Old stick retained blink");
        System.out.println("BLINK_PEARL_TRANSFER real=5 travel=1,1,0,0,1 damage=5 cooldown=20 cost=1 stick=aimed other=0 prison=blocked ticket=restored");
        h.succeed();
    }
}
