package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;

/** A plain, player-owned returning cast. Damage deliberately exists only as a runtime field. */
final class ReturnShapeGameTestCases {
    abstract static class TestBoomerang extends Entity {
        public static final int RETURN=3;
        static final EntityDataAccessor<Integer> OWNER=SynchedEntityData.defineId(TestBoomerang.class,EntityDataSerializers.INT);
        static final EntityDataAccessor<Integer> STATE=SynchedEntityData.defineId(TestBoomerang.class,EntityDataSerializers.INT);
        static final EntityDataAccessor<ItemStack> STACK=SynchedEntityData.defineId(TestBoomerang.class,EntityDataSerializers.ITEM_STACK);
        static final EntityDataAccessor<Boolean> HEAVY=SynchedEntityData.defineId(TestBoomerang.class,EntityDataSerializers.BOOLEAN);
        static final EntityDataAccessor<Float> RADIUS=SynchedEntityData.defineId(TestBoomerang.class,EntityDataSerializers.FLOAT);
        static final EntityDataAccessor<Float> DIR_X=SynchedEntityData.defineId(TestBoomerang.class,EntityDataSerializers.FLOAT);
        static final EntityDataAccessor<Float> DIR_Y=SynchedEntityData.defineId(TestBoomerang.class,EntityDataSerializers.FLOAT);
        static final EntityDataAccessor<Float> DIR_Z=SynchedEntityData.defineId(TestBoomerang.class,EntityDataSerializers.FLOAT);
        private UUID ownerUUID;
        private float damage;

        TestBoomerang(ServerLevel level) { super(EntityType.MARKER,level); }

        public Player getOwner() { return ownerUUID==null ? null : level().getPlayerByUUID(ownerUUID); }
        public ItemStack getDisplayStack() { return getEntityData().get(STACK); }
        private void tickReturn() { throw new AssertionError("Called player-only return callback"); }

        @Override protected void addAdditionalSaveData(CompoundTag tag) {
            if (ownerUUID!=null) tag.putUUID("Owner",ownerUUID);
        }

        @Override protected void readAdditionalSaveData(CompoundTag tag) {
            ownerUUID=tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        }
    }

    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer donor,recipient;

    ReturnShapeGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        donor=player(h,h.absolutePos(new BlockPos(2,4,2)));
        recipient=player(h,h.absolutePos(new BlockPos(3,4,6)));
        recipient.setYRot(-90);
        recipient.setYHeadRot(-90);
        recipient.setXRot(-30);
    }

    private static Vec3 aim(LivingEntity user,LivingEntity target) {
        return target==user ? user.getLookAngle()
                : target.getBoundingBox().getCenter().subtract(user.getEyePosition()).normalize();
    }

    private CompoundTag sample(LivingEntity target) {
        TestBoomerang cast=new ReturnShapeGameTest.Boomerang(level);
        var stack=new ItemStack(Items.IRON_AXE);
        ConceptRules.write(stack).putUUID("ReturnPrivate",donor.getUUID());
        var dir=aim(donor,target);
        cast.setPos(donor.getEyePosition().add(dir.scale(.6)).add(0,-.2,0));
        cast.setDeltaMovement(dir.scale(2.5).add(0,target==donor ? .125 : 0,0));
        cast.ownerUUID=donor.getUUID();
        cast.damage=17.25f;
        var data=cast.getEntityData();
        data.set(TestBoomerang.OWNER,donor.getId());
        data.set(TestBoomerang.STATE,1);
        data.set(TestBoomerang.STACK,stack);
        data.set(TestBoomerang.HEAVY,true);
        data.set(TestBoomerang.RADIUS,7.5f);
        data.set(TestBoomerang.DIR_X,(float)dir.x);
        data.set(TestBoomerang.DIR_Y,(float)dir.y);
        data.set(TestBoomerang.DIR_Z,(float)dir.z);
        var row=new CompoundTag();
        row.put("shot",ProjectileInheritance.capture(cast));
        h.assertTrue(ShotOwner.castBy(cast,donor) && ReturningCast.capture(cast,donor,target,row)
                && !row.getCompound("returning").isEmpty(),"Missing returning cast sample "+row);
        h.assertTrue(!row.toString().contains("ReturnPrivate") && !row.getCompound("shot").getCompound("nbt").contains("Owner"),
                "Private display or owner leaked onto paper "+row);
        cast.discard();
        return row.copy();
    }

    private TestBoomerang restore(CompoundTag row,LivingEntity user,LivingEntity target) {
        TestBoomerang copy=new ReturnShapeGameTest.Boomerang(level);
        var dir=aim(user,target);
        ProjectileInheritance.apply(copy,row.getCompound("shot"),dir);
        h.assertTrue(copy.ownerUUID==null && ShotOwner.bind(copy,user),"Failed to bind fresh cast");
        var launch=ReturningCast.restore(copy,user,target,row.getCompound("returning"));
        var point=user.getEyePosition().add(dir.scale(.6)).add(0,-.2,0);
        var motion=dir.scale(2.5).add(0,target==user ? .125 : 0,0);
        h.assertTrue(launch!=null && launch.point().distanceToSqr(point)<1e-6
                && launch.velocity().distanceToSqr(motion)<1e-6,"Wrong launch "+launch+" expected "+point+" "+motion);
        copy.setPos(launch.point());
        copy.setDeltaMovement(launch.velocity());
        KnifeCombatMemory.markReplay(copy);
        var data=copy.getEntityData();
        var axis=new Vec3(data.get(TestBoomerang.DIR_X),data.get(TestBoomerang.DIR_Y),data.get(TestBoomerang.DIR_Z));
        h.assertTrue(axis.distanceToSqr(dir)<1e-6,"Old display direction "+axis+" expected "+dir);
        h.assertTrue(copy.damage==17.25f && data.get(TestBoomerang.STATE)==1 && data.get(TestBoomerang.HEAVY)
                && data.get(TestBoomerang.RADIUS)==7.5f,"Lost damage or synchronized cast state "+row);
        h.assertTrue(ItemStack.matches(copy.getDisplayStack(),new ItemStack(Items.IRON_AXE)),"Copied donor metadata");
        h.assertTrue(user.getUUID().equals(copy.ownerUUID) && ShotOwner.owner(copy)==user
                && data.get(TestBoomerang.OWNER)==user.getId(),"Wrong owner after transfer");
        return copy;
    }

    void transfer() {
        var hen=EntityType.CHICKEN.create(level);
        hen.moveTo(donor.getX()+3,donor.getY(),donor.getZ(),45,15);
        level.addNewPlayer(donor);
        level.addNewPlayer(recipient);
        try {
            h.assertTrue(level.addFreshEntity(hen),"Cannot place non-player caster");
            var free=sample(donor);
            var playerShot=restore(free,recipient,recipient);
            h.assertTrue(playerShot.getOwner()==recipient,"Player callback resolved the old owner");
            playerShot.getEntityData().set(TestBoomerang.STATE,TestBoomerang.RETURN);
            h.assertTrue(!ReturningCast.returning(playerShot),"Intercepted native player return");
            playerShot.discard();
            // The donor was looking south but launched at the hen to the east.
            var aimed=restore(sample(hen),recipient,donor);
            aimed.discard();
            System.out.println("RETURN_SHAPE_PLAYER controlled look=rotated lift=.125 target=retargeted"
                    +" damage=17.25 state=1 heavy=true radius=7.5 display=clean owner=uuid+network");

            var fromHen=restore(free,hen,hen);
            h.assertTrue(fromHen.getOwner()==null && !ReturningCast.returning(fromHen),"Intercepted outward flight");
            fromHen.setPos(hen.getEyePosition().add(0,0,5));
            fromHen.getEntityData().set(TestBoomerang.STATE,TestBoomerang.RETURN);
            h.assertTrue(ReturningCast.returning(fromHen) && !fromHen.isRemoved() && fromHen.distanceToSqr(hen)<25,
                    "Return did not move toward the hen");
            for (int i=0;i<32 && !fromHen.isRemoved();i++)
                h.assertTrue(ReturningCast.returning(fromHen),"Player-only tick took over a non-player return");
            h.assertTrue(fromHen.isRemoved() && fromHen.distanceToSqr(hen)<4,"Failed to catch at the hen");
            System.out.println("RETURN_SHAPE_HEN controlled outbound=native return=hen caught=discarded");
        } finally {
            hen.discard();
            level.removePlayerImmediately(recipient,Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(donor,Entity.RemovalReason.DISCARDED);
        }
        h.succeed();
    }
}
