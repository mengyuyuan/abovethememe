package com.abovethememe.core.impostor;

import com.abovethememe.port.*;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.item.ImpostorWateringCanItem;
import com.abovethememe.network.ImpostorFakeUiPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Only witnessed sprays can be imitated. No inventory, personal messages or absolute locations enter a recording. */
public final class Counterfeit {
    private static final String WATCH="abovethememe:saw_spray";
    private static final String MEMORY="abovethememe:casebook";
    private static final String RECORDED="abovethememe:recorded";
    private Counterfeit() {}

    public static void witness(ServerLevel sl,ServerPlayer actor) {
        if (!ImpostorMemory.enabled()) return;
        for (var imp:sl.getEntitiesOfClass(ImpostorEntity.class,actor.getBoundingBox().inflate(15))) {
            if (!imp.isPlayerDisguise() || imp.isExposed() || imp.isMelting() || !ImpostorMemory.sees(imp,actor,15,.33)) continue;
            var tag=imp.getPersistentData();
            tag.putBoolean(WATCH,true);
            if (!tag.contains(WATCH+"at")) tag.putLong(WATCH+"at",sl.getGameTime());
        }
    }

    public static void anticipate(ServerLevel sl,ImpostorEntity imp,ServerPlayer near) {
        var tag=imp.getPersistentData();
        if (!tag.getBoolean(WATCH) || !imp.isPlayerDisguise() || imp.isExposed() || imp.isMelting()) return;
        long now=sl.getGameTime();
        if (now-tag.getLong(WATCH+"at")<15 || !ImpostorMemory.sees(imp,near,14,.05)) return;
        if (near.isHolding(item->item.getItem() instanceof ImpostorWateringCanItem)
                && ImpostorMemory.sees(near,imp,10,.8) && now>=tag.getLong(WATCH+"fled")) {
            tag.putLong(WATCH+"fled",now+160);
            imp.triggerNaturalPanicFlee(near,26);
            imp.oldHabitWitnessedBy(near);
            return;
        }
        if (now<tag.getLong(WATCH+"show") || imp.distanceToSqr(near)>36 || imp.getMimicProfileUuid()==null) return;
        tag.putLong(WATCH+"show",now+360);
        imp.pretendInspect();
        imp.getLookControl().setLookAt(near,50,40);
        imp.swing(InteractionHand.MAIN_HAND);
        sl.playSound(null,imp.blockPosition(),SoundEvents.BUCKET_EMPTY,SoundSource.PLAYERS,.6f,1.35f);
        Vec3 point=imp.getEyePosition().add(0,-.4,0);
        Vec3 line=near.getEyePosition().subtract(point);
        for(int i=1;i<=10;i++) {
            Vec3 at=point.add(line.scale(i*.09));
            sl.sendParticles(ParticleTypes.SPLASH,at.x,at.y,at.z,4,.13,.09,.13,.01);
        }
        imp.oldHabitWitnessedBy(near);
        // A visual feint, never server chat, never a vote in the accusation mechanic.
        if (ServerConfig.IMPOSTOR_ENABLE_FAKE_UI.get() && sl.getServer().getPlayerCount()>1) {
            var pkt=new ImpostorFakeUiPacket(ImpostorFakeUiPacket.Kind.FAKE_CHAT,imp.getMimicName(),
                    near.getGameProfile().getName()+" 是假的，别跟他走",0);
            for (ServerPlayer listener:sl.players()) {
                if (listener==near || listener.isSpectator() || listener.distanceToSqr(imp)>14*14
                        || listener.getUUID().equals(imp.getMimicProfileUuid()) || !listener.hasLineOfSight(imp)) continue;
                if ("ALL_PLAYERS".equals(ServerConfig.IMPOSTOR_FAKE_CHAT_SCOPE.get())
                        || "EXCLUDE_IMPERSONATED".equals(ServerConfig.IMPOSTOR_FAKE_CHAT_SCOPE.get())) ModNetwork.sendToPlayer(listener,pkt);
            }
        }
    }

    public static void record(ServerPlayer player,ImpostorEntity imp,int pulses) {
        if (imp.isExposed() || imp.isMelting() || imp.getPersistentData().getBoolean(RECORDED)) return;
        imp.getPersistentData().putBoolean(RECORDED,true);
        var clip=new CompoundTag();
        clip.putString("Mask",imp.isPlayerDisguise()?imp.getMimicName():imp.getDisguiseKind());
        clip.putInt("Nods",pulses);
        clip.putBoolean("Spray",imp.getPersistentData().getBoolean(WATCH));
        var path=imp.getPersistentData().getCompound("abovethememe:impostor_route").getLongArray("Trail");
        if (path.length>0) {
            BlockPos end=BlockPos.of(path[path.length-1]);
            long[] trail=new long[Math.min(path.length,48)];
            for (int i=0;i<trail.length;i++) trail[i]=BlockPos.of(path[path.length-1-i]).subtract(end).asLong();
            clip.putLongArray("Steps",trail);
        }
        player.getPersistentData().put(MEMORY,clip);
        player.displayClientMessage(Component.literal("已收录指认现场 · 空手潜行右键被指认的伪人，可回放它走过的路。"),false);
        imp.getPersistentData().put(MEMORY,clip.copy());
    }

    public static void archive(ServerPlayer actor,ItemStack box) {
        if (actor!=null && actor.getPersistentData().contains(MEMORY))
            StackData.getOrCreateTag(box).put(MEMORY,actor.getPersistentData().getCompound(MEMORY).copy());
    }

    public static void play(ServerPlayer viewer) {
        for (var hand:InteractionHand.values()) {
            var box=viewer.getItemInHand(hand);
            if (box.is(ModItems.CONTAINMENT_BOX.get()) && StackData.hasTag(box) && StackData.getTag(box).contains(MEMORY)) {
                replay(viewer,StackData.getTag(box).getCompound(MEMORY));
                return;
            }
        }
        replay(viewer,viewer.getPersistentData().getCompound(MEMORY));
    }

    public static void replay(ServerPlayer player,CompoundTag tag) {
        if (tag.isEmpty()) {
            player.displayClientMessage(Component.literal("没有指认记录。先凭线索当面指认，直接用喷壶只留下黑泥。"),true);
            return;
        }
        long[] steps=tag.getLongArray("Steps");
        player.displayClientMessage(Component.literal("目击 · "+tag.getString("Mask")+"　足迹 "+steps.length
                +"　暗号 "+tag.getInt("Nods")+(tag.getBoolean("Spray")?"　曾目击喷壶":"")),false);
        var base=player.getEyePosition().add(player.getLookAngle().scale(2)).add(0,-.25,0);
        for (int i=0;i<Math.min(48,steps.length);i++) {
            var off=BlockPos.of(steps[i]);
            var p=base.add(off.getX()*.11,off.getY()*.11,off.getZ()*.11);
            if (p.distanceToSqr(base)>36) continue;
            player.serverLevel().sendParticles(player,i==0?ParticleTypes.END_ROD:ParticleTypes.SOUL,
                    false,p.x,p.y,p.z,1,0,0,0,0);
        }
    }

    public static boolean inspect(ServerPlayer sp,ImpostorEntity imp) {
        if (!imp.isExposed() || !sp.isShiftKeyDown() || !sp.getMainHandItem().isEmpty()
                || !imp.getPersistentData().contains(MEMORY)) return false;
        var clip=imp.getPersistentData().getCompound(MEMORY);
        sp.getPersistentData().put(MEMORY,clip.copy());
        replay(sp,clip);
        return true;
    }
}
