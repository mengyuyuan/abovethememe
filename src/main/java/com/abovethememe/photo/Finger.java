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
            attach(p,true);
            stack.shrink(1);
            effect(p,p.getEyePosition().add(p.getLookAngle().scale(.5)));
        }
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }
    static void attach(ServerPlayer player,boolean active) {
        if (attached(player)!=active) PhotoGesture.join(player,active);
        player.getPersistentData().putBoolean(ATTACHED,active);
        if (active) player.getPersistentData().putLong("OobJoinAt",player.level().getGameTime());
        sync(player);
    }
    static void sync(ServerPlayer player) {
        for (var viewer:player.serverLevel().players()) sendTo(viewer,player);
    }
    static void sendTo(ServerPlayer viewer,ServerPlayer wearer) {
        var tag=new CompoundTag();
        tag.putUUID("Player",wearer.getUUID());
        tag.putBoolean("Joined",attached(wearer));
        if (wearer.getPersistentData().contains("OobJoinAt")) tag.putLong("Start",wearer.getPersistentData().getLong("OobJoinAt"));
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
        attach(p,false);
        return true;
    }
    public static long remaining(Entity target,int depth) {
        return Math.max(0,target.getPersistentData().getLong("Nietzsche"+depth)-target.level().getGameTime());
    }
    public static boolean quiet(Entity target,int depth) { return remaining(target,depth)>0; }
    public static boolean paused(LivingEntity e,int depth) {
        return quiet(e,depth) && !finalized(e,depth);
    }
    private static boolean finalized(LivingEntity e,int depth) {
        if (depth==4) return com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider.get(e)
                .map(c->c.isFullyTransformed()).orElse(false);
        if (depth==5) return com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(e)
                .map(c->c.isFullyTransformed()).orElse(false);
        return false;
    }
    public static boolean visualQuiet(LivingEntity e,int depth) {
        return remaining(e,depth)>12 && !finalized(e,depth);
    }
    private static CompoundTag pressure(Entity e) {
        var tag=new CompoundTag();
        tag.putUUID("Key",e.getUUID());
        tag.putInt("Actor",e.getId());
        for (int i=3;i<=5;i++) tag.putLong("Until"+i,e.getPersistentData().getLong("Nietzsche"+i));
        return tag;
    }
    static void status(ServerPlayer p,Entity e) {
        if (quiet(e,3) || quiet(e,4) || quiet(e,5)) PhotoActions.send(p,"pressure",pressure(e));
    }
    // The current capability is authoritative. A suppressed symptom has no old value to restore.
    public static boolean pause(LivingEntity e,int depth) {
        if (!paused(e,depth)) return false;
        if (remaining(e,depth)==30) {
            if (depth==4 && e.level() instanceof net.minecraft.server.level.ServerLevel sl &&
                    com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider.get(e).map(c->c.isAfflicted()).orElse(false))
                com.abovethememe.core.bitter.BitterPotatoManager.playFaintWeepAt(sl,e.getX(),e.getEyeY(),e.getZ(),.15f);
            if (depth==5 && com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(e).map(c->c.hasBadge()).orElse(false))
                e.level().playSound(null,e.blockPosition(),SoundEvents.HORSE_BREATHE,SoundSource.NEUTRAL,.45f,.7f);
        }
        return true;
    }
    private static void effect(ServerPlayer p,Vec3 point) {
        p.serverLevel().sendParticles(ParticleTypes.END_ROD,point.x,point.y,point.z,9,.09,.12,.09,.012);
        p.level().playSound(null,p.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,.6f,.56f);
    }
    private static boolean paper(ServerPlayer p,ItemStack stack,Vec3 at) {
        Photos m=Photos.current;
        if (PhotoCuts.camera(stack) && AnomalyDepth.NIETZSCHE_FINGER.outranks(AnomalyDepth.MEMORY_CAMERA)) {
            PhotoPort.edit(stack).putLong("QuietUntil",m.now()+80);
            return true;
        }
        Photo f=m.album.get(PhotoCatalog.id(stack));
        if (f==null || f.flat()) return false;
        freeze(p,f,at);
        return true;
    }
    static void freeze(ServerPlayer p,Photo f,Vec3 at) {
        if (!attached(p)) return;
        if (f.suppressed>Photos.current.now() || Photos.current.studio()==null) return;
        PhotoPortrait.print(f,Photos.current.studio());
        Photos.current.seek(f,0);
        f.suppressed=Photos.current.now()+80;
        f.playing=false;
        Photos.current.release(p,f,at,true);
        for (var reader:Photos.current.server.getPlayerList().getPlayers()) PhotoActions.summary(f,reader);
        effect(p,p.getEyePosition());
    }
    static void touch(ServerPlayer p,int entityId) {
        if (!attached(p) || !p.getMainHandItem().isEmpty()) return;
        Entity e=entityId<0?p:p.level().getEntity(entityId);
        if (e==null || e.distanceToSqr(p)>36 || !p.hasLineOfSight(e)) return;
        effect(p,e.getBoundingBox().getCenter());
        var gesture=new CompoundTag();
        gesture.putUUID("Hand",p.getUUID());
        if ((e instanceof ItemEntity item && paper(p,item.getItem(),item.position())) ||
                (e instanceof ItemFrame frame && paper(p,frame.getItem(),frame.position())) ||
                (e instanceof Player other && (paper(p,other.getMainHandItem(),other.position()) ||
                        paper(p,other.getOffhandItem(),other.position())))) {
            PhotoGesture.touch(p,e.getBoundingBox().getCenter(),false,false);
            ModNetwork.sendToTracking(p,new PhotoPacket("contact",gesture));
            return;
        }
        if (e instanceof ItemEntity || e instanceof ItemFrame) return;
        gesture.putBoolean("Self",p==e);
        long now=p.level().getGameTime();
        e.getPersistentData().putLong("Nietzsche3",now+600);
        for (int depth:new int[]{4,5}) {
            if (e instanceof LivingEntity living && finalized(living,depth)) {
                gesture.putBoolean("Bounce",true);
                e.getPersistentData().remove("Nietzsche"+depth);
                e.level().playSound(null,e.blockPosition(),SoundEvents.STONE_BUTTON_CLICK_OFF,SoundSource.PLAYERS,.75f,1.75f);
            } else e.getPersistentData().putLong("Nietzsche"+depth,now+(depth==4?600:240));
        }
        if (e instanceof LivingEntity living) AimuTattoo.refresh(living);
        PhotoGesture.touch(p,e.getBoundingBox().getCenter(),p==e,gesture.getBoolean("Bounce"));
        if (e instanceof com.abovethememe.entity.ImpostorEntity imp) PhotoFold.changed(imp);
        ModNetwork.sendToTracking(p,new PhotoPacket("contact",gesture));
        ModNetwork.sendToTracking(e,new PhotoPacket("pressure",pressure(e)));
    }
}
