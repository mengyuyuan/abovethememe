package com.abovethememe.photo;

import com.abovethememe.core.aimu.AimuTattoo;
import com.abovethememe.core.anomaly.AnomalyDepth;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.registry.ModItems;
import com.abovethememe.network.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;

public final class Finger extends Item {
    private static final String ATTACHED="OobNietzsche", SEALED="nietzsche_finger";
    public Finger() { super(new Properties().rarity(Rarity.EPIC).stacksTo(1)); }

    @Override public InteractionResultHolder<ItemStack> use(net.minecraft.world.level.Level level,Player actor,InteractionHand hand) {
        ItemStack stack=actor.getItemInHand(hand);
        if (actor instanceof ServerPlayer p && !attached(p)) {
            p.getPersistentData().putBoolean(ATTACHED,true);
            stack.shrink(1);
            sync(p);
            effect(p,p.getEyePosition().add(p.getLookAngle().scale(.5)));
        }
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }
    static void attach(ServerPlayer player,boolean active) {
        player.getPersistentData().putBoolean(ATTACHED,active);
        sync(player);
    }
    static void sync(ServerPlayer player) {
        for (var viewer:player.serverLevel().players()) sendTo(viewer,player);
    }
    static void sendTo(ServerPlayer viewer,ServerPlayer wearer) {
        var tag=new CompoundTag();
        tag.putUUID("Player",wearer.getUUID());
        tag.putBoolean("Joined",attached(wearer));
        ModNetwork.sendToPlayer(viewer,new PhotoPacket("finger",tag));
    }
    public static boolean attached(Player p) { return p.getPersistentData().getBoolean(ATTACHED); }
    public static boolean box(ServerPlayer p,ItemStack box,String kind) {
        if (SEALED.equals(kind)) {
            PhotoPort.edit(box).remove(ContainmentBoxItem.TAG_SEALED_ANOMALY);
            ItemStack finger=new ItemStack(ModItems.NIETZSCHE_FINGER.get());
            if (!p.getInventory().add(finger)) p.drop(finger,false);
            return true;
        }
        if (!kind.isEmpty() || !attached(p)) return false;
        PhotoPort.edit(box).putString(ContainmentBoxItem.TAG_SEALED_ANOMALY,SEALED);
        p.getPersistentData().remove(ATTACHED);
        sync(p);
        return true;
    }
    public static boolean quiet(Entity target,int depth) {
        var data=target.getPersistentData();
        return data.contains("Nietzsche"+depth) && data.getLong("Nietzsche"+depth)>target.level().getGameTime();
    }
    private static void effect(ServerPlayer p,Vec3 point) {
        p.serverLevel().sendParticles(ParticleTypes.END_ROD,point.x,point.y,point.z,9,.09,.12,.09,.012);
        p.level().playSound(null,p.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,.6f,.56f);
    }
    private static boolean paper(ServerPlayer p,ItemStack stack) {
        Photos m=Photos.current;
        if (stack.getItem() instanceof CameraItem && AnomalyDepth.NIETZSCHE_FINGER.outranks(AnomalyDepth.MEMORY_CAMERA)) {
            PhotoPort.edit(stack).putLong("QuietUntil",m.now()+80);
            return true;
        }
        Photo f=m.album.get(PhotoCatalog.id(stack));
        if (f==null || f.flat()) return false;
        freeze(p,f);
        return true;
    }
    static void freeze(ServerPlayer p,Photo f) {
        if (!attached(p)) return;
        if (f.suppressed>Photos.current.now() || Photos.current.studio()==null) return;
        PhotoPortrait.print(f,Photos.current.studio());
        Photos.current.seek(f,0);
        f.suppressed=Photos.current.now()+80;
        f.playing=false;
        Photos.current.release(p,f,p.position(),true);
        effect(p,p.getEyePosition());
    }
    static void touch(ServerPlayer p,int entityId) {
        if (!attached(p) || !p.getMainHandItem().isEmpty()) return;
        Entity e=entityId<0?p:p.level().getEntity(entityId);
        if (e==null || e.distanceToSqr(p)>36 || !p.hasLineOfSight(e)) return;
        effect(p,e.getBoundingBox().getCenter());
        if (e instanceof ItemEntity item) { paper(p,item.getItem()); return; }
        if (e instanceof ItemFrame frame) { paper(p,frame.getItem()); return; }
        if (e instanceof Player other && (paper(p,other.getMainHandItem()) || paper(p,other.getOffhandItem()))) return;
        long now=p.level().getGameTime();
        e.getPersistentData().putLong("Nietzsche3",now+600);
        e.getPersistentData().putLong("Nietzsche4",now+600);
        e.getPersistentData().putLong("Nietzsche5",now+240);
        if (e instanceof LivingEntity living) AimuTattoo.refresh(living);
    }
}
