package com.abovethememe.yulong;

import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.core.madubiao.MadubiaoManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** A former host and the station staff share pathfinding and a uniform model. Only the patient has residual traits. */
public final class StationWitness extends PathfinderMob {
    private boolean admitted;

    public StationWitness(EntityType<? extends StationWitness> type, Level level) {
        super(type,level);
        setPersistenceRequired();
    }

    public boolean patient() {
        return getType()==com.abovethememe.registry.ModEntities.STATION_WITNESS.get();
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH,20).add(Attributes.MOVEMENT_SPEED,.23);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new MoveTowardsRestrictionGoal(this,1));
        goalSelector.addGoal(2,new LookAtPlayerGoal(this,Player.class,8, .14F));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.58));
        goalSelector.addGoal(4,new RandomLookAroundGoal(this));
    }

    @Override public void tick() {
        super.tick();
        if (level() instanceof ServerLevel sl && !admitted && isAlive()) {
            if (!patient()) { admitted=true; restrictTo(blockPosition(),5); return; }
            var cap = MadubiaoCapabilityProvider.get(this).orElse(null);
            if (cap == null) return;
            admitted = true;
            restrictTo(blockPosition(),2);
            if (!cap.hasBadge() && cap.getProgress() <= 0)
                MadubiaoManager.reviseTransformation(sl,this,cap,58);
        }
    }

    @Override protected InteractionResult mobInteract(Player p, InteractionHand hand) {
        if (!p.getItemInHand(hand).isEmpty()) return super.mobInteract(p,hand);
        if (p instanceof ServerPlayer server && !server.isSpectator()) Xiaoshi.question(server,this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override public void addAdditionalSaveData(CompoundTag data) {
        super.addAdditionalSaveData(data);
        data.putBoolean("YulongAdmitted",admitted);
        if (hasRestriction()) data.putLong("YulongBed",getRestrictCenter().asLong());
    }

    @Override public void readAdditionalSaveData(CompoundTag data) {
        super.readAdditionalSaveData(data);
        admitted=data.getBoolean("YulongAdmitted");
        if (data.contains("YulongBed")) restrictTo(net.minecraft.core.BlockPos.of(data.getLong("YulongBed")),patient()?2:5);
    }
}
