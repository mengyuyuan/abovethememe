package com.abovethememe.core.longji;

import com.abovethememe.entity.SpineProjection;
import com.abovethememe.item.DragonSpineItem;
import com.abovethememe.photo.Finger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/** Transient modifiers only. One set per bearer, independent of stack count and vanilla base values. */
public final class SpineBody {
    private static final UUID HEART=UUID.fromString("76549c71-5124-4802-9209-b01c575c1001");
    private static final UUID FIST=UUID.fromString("76549c71-5124-4802-9209-b01c575c1002");
    private static final UUID BONE=UUID.fromString("76549c71-5124-4802-9209-b01c575c1003");
    private static final UUID ROOT=UUID.fromString("76549c71-5124-4802-9209-b01c575c1004");
    private static final String UNTIL="abovethememe:spine_until";

    private SpineBody() {}

    private static final String BOUND="abovethememe:dragon_spine";
    private static final String SEAL="abovethememe:dragon_bond";

    private static CompoundTag body(Player p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    }

    public static UUID seal(Player player) {
        CompoundTag tag=body(player);
        return tag.hasUUID(SEAL) && tag.contains(BOUND) ? tag.getUUID(SEAL) : null;
    }

    public static boolean active(Player player) {
        return player.isAlive() && !player.isSpectator() && seal(player)!=null && !Finger.quiet(player,5);
    }

    /** The max-health modifier is already synchronised by vanilla to the owner and all tracking clients. */
    public static boolean visible(Player player) {
        return SpineEvents.present(player.getAttribute(Attributes.MAX_HEALTH),HEART);
    }

    public static boolean fuse(Player player,ItemStack stack) {
        if(player.level().isClientSide || !(stack.getItem() instanceof DragonSpineItem)
                || stack.isEmpty() || !player.isAlive() || player.isSpectator()
                || seal(player)!=null || Finger.quiet(player,5)) return false;
        var data=body(player);
        data.put(BOUND,SpineEvents.pack(stack.copyWithCount(1)));
        data.putUUID(SEAL,UUID.randomUUID());
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG,data);
        stack.shrink(1);
        update(player);
        DragonSpine.awaken(player);
        return true;
    }

    static ItemStack sever(Player player,String key) {
        UUID seal=seal(player);
        if(seal==null || !seal.toString().equals(key)) return ItemStack.EMPTY;
        var data=body(player);
        ItemStack original=SpineEvents.unpack(data.getCompound(BOUND));
        if(!(original.getItem() instanceof DragonSpineItem)) return ItemStack.EMPTY;
        data.remove(BOUND);
        data.remove(SEAL);
        player.getPersistentData().remove(UNTIL);
        if(player.getVehicle() instanceof SpineProjection seat) seat.dismiss();
        update(player);
        return original;
    }

    public static boolean charged(LivingEntity actor) {
        return actor instanceof Player player && player.getPersistentData().getLong(UNTIL)>actor.level().getGameTime()
                && active(player);
    }

    public static void complete(LivingEntity actor) {
        if(actor instanceof Player player && active(player)) {
            player.getPersistentData().putLong(UNTIL,actor.level().getGameTime()+SpineForm.AFTERGLOW);
            update(player);
        }
    }

    public static void update(Player player) {
        if(player.level().isClientSide) return;
        var tag=player.getPersistentData();
        boolean on=active(player);
        boolean lingering=on && tag.getLong(UNTIL)>player.level().getGameTime();
        if(!lingering && tag.contains(UNTIL)) tag.remove(UNTIL);
        int rank=lingering ? SpineForm.COUNT : player.getVehicle() instanceof SpineProjection seat
                && seat.form()==SpineForm.NINE ? SpineForm.ranks(seat.age()) : 0;
        set(player,on,rank);
    }

    private static void set(Player p,boolean on,int rank) {
        float before=p.getMaxHealth(), hp=p.getHealth();
        boolean changed=SpineEvents.amount(p.getAttribute(Attributes.MAX_HEALTH),HEART,on?10+rank*2:0);
        SpineEvents.amount(p.getAttribute(Attributes.ATTACK_DAMAGE),FIST,on?3+rank:0);
        SpineEvents.amount(p.getAttribute(Attributes.ARMOR),BONE,on?4+rank:0);
        SpineEvents.amount(p.getAttribute(Attributes.KNOCKBACK_RESISTANCE),ROOT,on?.2+.08*rank:0);
        // Keep the fraction of hearts filled. Repeated fusion and extraction cannot heal a wound.
        if(changed && before>0 && hp>0 && before!=p.getMaxHealth())
            p.setHealth(Math.min(p.getMaxHealth(),hp*(p.getMaxHealth()/before)));
    }

    public static void tick(ServerPlayer player) {
        var tag=player.getPersistentData();
        if(!tag.contains(Player.PERSISTED_NBT_TAG)) return;
        if(player.tickCount%5==0 || tag.getLong(UNTIL)==player.level().getGameTime()) {
            if(body(player).contains(BOUND) || visible(player)) update(player);
        }
    }
}
