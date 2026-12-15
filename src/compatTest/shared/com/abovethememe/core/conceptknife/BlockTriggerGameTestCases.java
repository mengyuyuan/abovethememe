package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.door;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** One real hydra arrow status moves from stone to door and back to the bow. */
final class BlockTriggerGameTestCases {
    private static final String HYDRA="iceandfire:hydra_arrow";
    private final GameTestHelper h;
    private final ServerLevel level;
    private final BlockPos pos;
    private final ServerPlayer owner;
    private final Focus host;

    BlockTriggerGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        pos=h.absolutePos(new BlockPos(4,4,3));
        owner=player(h,pos.west(2));
        host=ConceptRules.block(owner,pos);
    }

    private Cow witness(BlockPos at) {
        var cow=h.spawn(EntityType.COW,h.relativePos(at));
        cow.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
        cow.setNoAi(true);
        return cow;
    }

    private void dose(LivingEntity target,boolean expected,String stage) {
        var effect=target.getEffect(MobEffects.POISON);
        h.assertTrue(expected ? effect!=null && effect.getDuration()==300 && effect.getAmplifier()==0 : effect==null,
                stage+" expected venom="+expected+", got "+effect);
        if (effect!=null) target.removeEffect(MobEffects.POISON);
    }

    private void shoot(ItemStack bow,boolean expected) {
        var target=witness(owner.blockPosition().south(2));
        target.setPos(owner.getX(),owner.getEyeY()-.8,owner.getZ()+2);
        owner.setItemInHand(MAIN_HAND,bow);
        bow.use(level,owner,MAIN_HAND);
        h.assertTrue(owner.getUseItem()==bow,"Bow failed to draw");
        bow.releaseUsing(level,owner,duration(bow,owner)-9);
        owner.stopUsingItem();
        var shots=level.getEntitiesOfClass(AbstractArrow.class,owner.getBoundingBox().inflate(2),
                a->!a.isRemoved() && a.getOwner()==owner && HYDRA.equals(BuiltInRegistries.ENTITY_TYPE.getKey(a.getType()).toString()));
        h.assertTrue(shots.size()==1,"No hydra arrow");
        var shot=shots.get(0);
        try {
            shot.setDeltaMovement(0,0,1.2);
            for (int i=0;i<8 && !shot.isRemoved();i++) level.tickNonPassenger(shot);
            h.assertTrue(target.getHealth()<target.getMaxHealth() && target.getLastDamageSource()!=null
                    && target.getLastDamageSource().getDirectEntity()==shot,"Hydra hit missing");
            dose(target,expected,"Hydra arrow");
        } finally {
            target.discard();
            if (!shot.isRemoved()) shot.discard();
        }
    }

    // Simulate reopening the editor. Only the initial mount knows the clicked face.
    private void edit(int oldMode,int newMode) {
        String prefix=DirectionRules.EDIT+"blockedge:"+oldMode+":direct/host/shot_status/";
        var rows=ConceptRules.entries(host).stream().filter(r->!r.severed() && r.keyId().startsWith(prefix)).toList();
        h.assertTrue(rows.size()==1,"Missing trigger "+prefix);
        var request=rows.get(0).keyId()+"/"+newMode;
        h.assertTrue(ActionRoutes.configure(host,request) && !ActionRoutes.configure(host,request),
                "Cannot change trigger or stale editor remained valid "+request);
    }

    private void recipient(int before,int after) {
        String prefix=DirectionRules.EDIT+"recipient:"+before+":direct/host/shot_status/";
        var row=ConceptRules.entries(host).stream().filter(e->e.keyId().startsWith(prefix)).findFirst().orElseThrow();
        String request=row.keyId()+"/"+after;
        h.assertTrue(ActionRoutes.configure(host,request) && !ActionRoutes.configure(host,request),
                "Failed to change just the block recipient");
    }

    private void signal(boolean high,Cow target,boolean expected) {
        level.setBlockAndUpdate(pos.north(),(high ? Blocks.REDSTONE_BLOCK : Blocks.AIR).defaultBlockState());
        h.assertTrue(level.hasNeighborSignal(pos)==high,"Wrong redstone level");
        dose(target,expected,high ? "Rising edge" : "Falling edge");
        ActionSites.power(level,pos);
        dose(target,false,"Duplicate notification");
    }

    private void melee(ServerPlayer user,boolean expected) {
        var target=EntityType.COW.create(level);
        target.moveTo(user.getX(),user.getY(),user.getZ()+1,0,0);
        user.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        user.resetAttackStrengthTicker();
        user.attack(target);
        h.assertTrue(target.getHealth()<target.getMaxHealth(),"No melee hit from the stone");
        dose(target,expected,"Standing attack");
    }

    private void open(boolean open,Cow target,boolean expected) {
        var door=(DoorBlock)Blocks.OAK_DOOR;
        door.setOpen(null,level,level.getBlockState(pos),pos,open);
        h.assertTrue(door.isOpen(level.getBlockState(pos))==open && door.isOpen(level.getBlockState(pos.above()))==open,
                "Door no longer works");
        dose(target,expected,open ? "Door opened" : "Door closed");
    }

    void transfer() {
        var ammo=tool(HYDRA);
        ammo.setCount(4);
        owner.setItemInHand(OFF_HAND,ammo);
        var bow=tool("iceandfire:dragonbone_bow");
        owner.setItemInHand(MAIN_HAND,bow);
        if (!owner.getProjectile(bow).is(ammo.getItem())) bow=new ItemStack(Items.BOW);
        ConceptRules.write(bow).putString("mode","edge_"+owner.getStringUUID());
        var source=held(owner,bow);
        shoot(bow,true);
        String slot="target/minecraft:poison"+FlightImpact.suffix(bow,Part.RELEASE_SHOT,HYDRA);
        var paper=take(h,source,"shot_status/item",slot);
        String ticket=ConceptRules.key(paper);
        shoot(bow,false);
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        var near=witness(pos.south(3));
        var far=witness(pos.south(6));
        var east=witness(pos.east(3));
        give(h,host.on(Direction.SOUTH),reload(paper));
        edit(0,1);
        var visitor=player(h,pos.above());
        visitor.move(MoverType.SELF,new Vec3(0,-.1,0));
        dose(visitor,true,"Visitor");
        ActionSites.stepped(level,pos,visitor);
        dose(visitor,false,"Standing still");
        recipient(0,2);
        var relay=player(h,pos.above());
        relay.move(MoverType.SELF,new Vec3(0,-.1,0));
        dose(relay,false,"Rerouted plate visitor");
        dose(near,true,"Plate facing recipient");
        dose(far,false,"Plate should stop at first body");
        dose(east,false,"Plate should keep south face");
        ActionSites.stepped(level,pos,relay);
        dose(near,false,"Visitor stayed on plate");
        recipient(2,0);
        signal(true,near,false);
        edit(1,2);
        ActionSites.power(level,pos);
        dose(near,false,"Edited while powered");
        var other=player(h,pos.above());
        other.move(MoverType.SELF,new Vec3(0,-.1,0));
        dose(other,false,"Former step trigger");
        signal(false,near,false);
        signal(true,near,true);
        dose(far,false,"Behind first target");
        dose(east,false,"Wrong stone face");
        edit(2,3);
        signal(false,near,true);
        signal(true,near,false);
        level.setBlockAndUpdate(pos.south(2),Blocks.STONE.defaultBlockState());
        signal(false,near,false);
        level.setBlockAndUpdate(pos.south(2),Blocks.AIR.defaultBlockState());
        signal(true,near,false);
        signal(false,near,true);
        melee(other,false);
        edit(3,5);
        melee(other,true);
        var back=take(h,host,"take/shot_status","");
        melee(other,false);
        h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.read(host)==null,"Stone lost its ticket");
        signal(true,near,false);
        signal(false,near,false);

        level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
        door(h,pos);
        give(h,host.on(Direction.EAST),reload(back));
        edit(0,4);
        recipient(0,3);
        open(true,east,true);
        open(false,east,false);
        dose(near,false,"Old stone direction");
        dose(far,false,"Venom leaked to second target");
        dose(owner,false,"Venom hit donor");
        var returned=take(h,host,"take/shot_status","");
        h.assertTrue(ticket.equals(ConceptRules.key(returned)) && MiningGrants.read(host)==null,"Door lost its ticket");
        open(true,east,false);
        give(h,source,reload(returned));
        shoot(bow,true);
        h.assertTrue(!ToolRatings.altered(bow) && bow.getDamageValue()==3 && owner.getOffhandItem().getCount()==1,
                "Wrong donor after return");
        System.out.println("RECIPIENT_BLOCK_HYDRA visitor=1/0 front=0/1 behind=0 stand=0 door_gaze=east");
        System.out.println("EDGE_BLOCK_HYDRA venom=300/0/300 step=1/0 rise=1/0 fall=1/0 powered_edit=0 blocked=0 "
                +"second=0 standing=0/1/0 door=1/0/0 face=south/east ticket=1 wear=3 ammo=3");
        h.succeed();
    }
}
