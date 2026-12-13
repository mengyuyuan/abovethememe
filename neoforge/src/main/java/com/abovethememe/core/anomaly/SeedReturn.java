package com.abovethememe.core.anomaly;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.registry.ModDamageTypes;
import com.abovethememe.world.BitterPotatoWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;

/** Move the original rather than respawning a second copy. The crop itself is never overwritten. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class SeedReturn {
    private static final String BUD="abovethememe:root_bud";
    private SeedReturn() {}

    @Nullable private static BlockPos find(ServerLevel sl,Entity host) {
        if (host.isPassenger() || host.isVehicle() || VoidPrisonManager.isImprisoned(host.getUUID())) return null;
        BlockPos origin=host.blockPosition();
        var world=BitterPotatoWorldData.get(sl.getServer());
        for (BlockPos p:BlockPos.withinManhattan(origin,12,4,12)) {
            if (!sl.hasChunkAt(p) || !sl.getBlockState(p).is(Blocks.POTATOES)
                    || world.hasRootPos() && p.equals(world.getRootPos())
                    && sl.dimension().location().toString().equals(world.getDimensionId())
                    || !sl.getWorldBorder().isWithinBounds(p) || !AnomalyRules.canRoot(sl,p)) continue;
            Vec3 dest=Vec3.atBottomCenterOf(p);
            if (!sl.noCollision(host,host.getDimensions(host.getPose()).makeBoundingBox(dest))
                    || host instanceof ServerPlayer sp && !sl.mayInteract(sp,p)) continue;
            return p.immutable();
        }
        return null;
    }

    private static void arrive(ServerLevel sl,Entity host,BlockPos at) {
        Vec3 end=Vec3.atBottomCenterOf(at);
        host.clearFire();
        host.fallDistance=0;
        host.setDeltaMovement(Vec3.ZERO);
        host.hurtMarked=true;
        if (host instanceof ServerPlayer sp && !(sp instanceof net.neoforged.neoforge.common.util.FakePlayer))
            sp.teleportTo(end.x,end.y,end.z);
        else host.setPos(end);
        sl.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR,end.x,end.y+.4,end.z,28,.38,.44,.38,.02);
        sl.playSound(null,at,SoundEvents.ROOTED_DIRT_PLACE,SoundSource.BLOCKS,1,.65f);
    }

    public static boolean rescueItem(ItemEntity item) {
        if (!(item.level() instanceof ServerLevel sl) || !Loan.active(sl,item.getItem(),Loan.Power.ROOT)) return false;
        BlockPos p=find(sl,item);
        if (p==null) return false;
        var stack=item.getItem().copy();
        Loan.spend(sl,StackData.getOrCreateTag(stack));
        item.setItem(stack);
        arrive(sl,item,p);
        item.setDefaultPickUpDelay();
        return true;
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void death(LivingDeathEvent event) {
        LivingEntity host=event.getEntity();
        if (!(host.level() instanceof ServerLevel sl) || event.isCanceled() || host.isRemoved()
                || host.getPersistentData().getBoolean("abovethememe:sever_killed")
                || !Loan.rooted(sl,host) || com.abovethememe.core.conceptknife.ProcessCuts.waitingForDeath(host)
                || host.isSpectator() || event.getSource().is(ModDamageTypes.OVER_KINDNESS)
                || event.getSource().is(ModDamageTypes.BITTER_MELANCHOLY) || event.getSource().is(ModDamageTypes.IMPOSTOR_ASSIMILATION)
                || event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        BlockPos p=find(sl,host);
        if (p==null) return;
        // Do not spend the loan or move a body if a death rule refused the rescue.
        host.setHealth(Math.min(1,host.getMaxHealth()));
        if (!host.isAlive()) return;
        event.setCanceled(true);
        Loan.spend(sl,host.getPersistentData());
        host.invulnerableTime=20;
        arrive(sl,host,p);
        var bud=new CompoundTag();
        bud.putLong("At",p.asLong());
        bud.putLong("Ripen",sl.getGameTime()+240);
        bud.putString("World",sl.dimension().location().toString());
        host.getPersistentData().put(BUD,bud);
        if (host instanceof ServerPlayer sp) ConceptSight.tell(sp, Component.literal(
                "根系接住了最后一息。守住这株马铃薯 12 秒，或请队友提前采收。"),false);
    }

    @SubscribeEvent public static void sprout(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        var host=Port.living(event);
        if (!(host.level() instanceof ServerLevel sl) || !host.getPersistentData().contains(BUD)) return;
        var bud=host.getPersistentData().getCompound(BUD);
        BlockPos at=BlockPos.of(bud.getLong("At"));
        if (!host.isAlive() || at.distToCenterSqr(host.position())>4
                || !sl.dimension().location().toString().equals(bud.getString("World"))) {
            host.getPersistentData().remove(BUD);
            return;
        }
        if (sl.getGameTime()>=bud.getLong("Ripen") || !sl.getBlockState(at).is(Blocks.POTATOES)) {
            host.getPersistentData().remove(BUD);
            host.heal(host.getMaxHealth()*.5f);
            sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,host.getX(),host.getY()+.65,host.getZ(),16,.3,.6,.3,.05);
            sl.playSound(null,at,SoundEvents.CROP_BREAK,SoundSource.BLOCKS,.75f,.72f);
        } else if (host.tickCount%4==0) {
            double angle=host.tickCount*.31;
            double y=(1-(bud.getLong("Ripen")-sl.getGameTime())/240.0)*host.getBbHeight();
            for (int i:new int[]{-1,1}) sl.sendParticles(ParticleTypes.COMPOSTER,
                    host.getX()+i*.38*Math.cos(angle),host.getY()+y,host.getZ()+i*.38*Math.sin(angle),1,0,0,0,0);
        }
    }
}
