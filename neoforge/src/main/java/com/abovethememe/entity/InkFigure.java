package com.abovethememe.entity;

import com.abovethememe.core.authorbrush.InkSentence;
import com.abovethememe.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.UUID;

/** A likeness with no player inventory, account, impostor AI or infection. */
public final class InkFigure extends PathfinderMob {
    private static final EntityDataAccessor<String> LIKENESS=SynchedEntityData.defineId(InkFigure.class,EntityDataSerializers.STRING);
    public InkFigure(EntityType<? extends InkFigure> type,Level level) {
        super(type,level);
        setPersistenceRequired();
        setSilent(true);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new LookAtPlayerGoal(this,Player.class,7,.14f));
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LIKENESS,"");
    }
    public boolean stone() { return entityData.get(LIKENESS).startsWith("s"); }
    public UUID portrait() {
        String name=entityData.get(LIKENESS);
        if (name.length()==37) try {return UUID.fromString(name.substring(1));} catch (IllegalArgumentException ignored) {}
        return getUUID();
    }
    @Override public boolean isPushable() {return !stone() && super.isPushable();}
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("InkPortrait",entityData.get(LIKENESS));
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(LIKENESS,tag.getString("InkPortrait"));
    }
    public static void leave(ServerPlayer p,boolean stone) {
        var level=p.serverLevel();
        var copy=new InkFigure(ModEntities.INK_FIGURE.get(),level);
        copy.entityData.set(LIKENESS,(stone?"s":"p")+p.getUUID());
        copy.moveTo(p.getX(),p.getY(),p.getZ(),p.getYRot(),p.getXRot());
        copy.setYBodyRot(p.yBodyRot);
        copy.setYHeadRot(p.yHeadRot);
        copy.setNoAi(stone);
        copy.setCustomName(p.getName().copy());
        copy.setCustomNameVisible(!stone);
        if (!level.addFreshEntity(copy)) throw InkSentence.error("这里没能留下身影");
    }
}
