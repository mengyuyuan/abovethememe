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
    private static final UUID HIDE=UUID.fromString("76549c71-5124-4802-9209-b01c575c1005");
    private static final UUID GIANT=UUID.fromString("76549c71-5124-4802-9209-b01c575c1006");
    private static final UUID REACH=UUID.fromString("76549c71-5124-4802-9209-b01c575c1007");
    private static final UUID STRIDE=UUID.fromString("76549c71-5124-4802-9209-b01c575c1008");
    private static final String FORM="abovethememe:nine_form";
    private static final String SIZE="abovethememe:nine_size";
    private static final String FRENZY="abovethememe:nine_frenzy";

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
        if(player.getVehicle() instanceof com.abovethememe.entity.DragonCarriage cart) cart.dismiss();
        data.remove(BOUND);
        data.remove(SEAL);
        if(!cancel(player)) update(player);
        return original;
    }

    public static boolean charged(LivingEntity actor) {
        return actor instanceof Player p && p.getPersistentData().getBoolean(FORM) && active(p);
    }

    // GIANT is a separate vanilla-synchronised modifier. The last dragon and a completed
    // transformation have the same health but only the latter may change the hitbox.
    public static boolean giant(Player p) {
        return SpineEvents.present(p.getAttribute(Attributes.MAX_HEALTH),GIANT);
    }

    static void syncSize(Player p) {
        boolean big=giant(p);
        var tag=p.getPersistentData();
        if(big==tag.getBoolean(SIZE)) return;
        if(big) tag.putBoolean(SIZE,true);
        else tag.remove(SIZE);
        p.refreshDimensions();
    }

    static boolean enlarged(Player p) {
        return p.getPersistentData().getBoolean(SIZE);
    }

    static void complete(Player p) {
        if(active(p)) p.getPersistentData().putBoolean(FORM,true);
        // SpineProjection.dismiss updates attributes after dismount, at the original position.
    }

    static boolean cancel(Player p) {
        boolean mounted=p.getVehicle() instanceof SpineProjection;
        if(!mounted && !p.getPersistentData().getBoolean(FORM)) return false;
        p.getPersistentData().remove(FORM);
        if(p.getVehicle() instanceof SpineProjection seat) seat.dismiss();
        else update(p);
        return true;
    }

    public static void update(Player p) {
        if(p.level().isClientSide) return;
        var tag=p.getPersistentData();
        boolean on=active(p);
        if(!on) tag.remove(FORM);
        tag.remove("abovethememe:spine_until"); // preview.2 had a timed afterglow
        SpineProjection seat=p.getVehicle() instanceof SpineProjection s ? s : null;
        boolean giant=on && seat==null && tag.getBoolean(FORM);
        int rank=giant ? SpineForm.COUNT : seat!=null ? SpineForm.ranks(seat.age()) : 0;
        set(p,on,rank,giant);
        if(on && (giant || seat!=null)) {
            if(!SpineEvents.mindless(p)) {
                SpineEvents.frenzy(p,true);
                tag.putBoolean(FRENZY,true);
            }
            if(p.isUsingItem() && SpineCombat.ranged(p.getUseItem())) p.stopUsingItem();
        } else if(tag.getBoolean(FRENZY)) {
            tag.remove(FRENZY);
            SpineEvents.frenzy(p,false);
        }
    }

    private static void set(Player p,boolean on,int rank,boolean giant) {
        float before=p.getMaxHealth(), hp=p.getHealth();
        var max=p.getAttribute(Attributes.MAX_HEALTH);
        boolean wasGiant=giant(p);
        if(!on || giant || p.getVehicle() instanceof SpineProjection) InchStrike.reset(p);
        SpineEvents.amount(max,HEART,on ? 10+(giant?0:rank*2) : 0);
        SpineEvents.amount(max,GIANT,giant ? 2*SpineForm.COUNT : 0);
        SpineEvents.amount(p.getAttribute(Attributes.ATTACK_DAMAGE),FIST,on?3+4*rank:0);
        SpineEvents.amount(p.getAttribute(Attributes.ARMOR),BONE,on?4+3*rank:0);
        SpineEvents.amount(p.getAttribute(Attributes.ARMOR_TOUGHNESS),HIDE,on?2*rank:0);
        SpineEvents.amount(p.getAttribute(Attributes.KNOCKBACK_RESISTANCE),ROOT,on?.2+.08*rank:0);
        SpineEvents.amount(SpineEvents.reach(p),REACH,giant?SpineForm.EXTRA_REACH:0);
        SpineEvents.amount(p.getAttribute(Attributes.MOVEMENT_SPEED),STRIDE,giant?.06:0);
        if(wasGiant && !giant && p instanceof ServerPlayer owner) SpineDuel.release(owner);
        // Keep the fraction of hearts filled. Toggling cannot heal a wound.
        if(before>0 && hp>0 && before!=p.getMaxHealth())
            p.setHealth(Math.min(p.getMaxHealth(),hp*(p.getMaxHealth()/before)));
        syncSize(p);
    }

    // Vanilla writes health but does not save transient modifiers. Normalise before the
    // logout save, so rejoining while injured does not round the player up to full health.
    static void leave(ServerPlayer p) {
        if(p.getVehicle() instanceof com.abovethememe.entity.DragonCarriage cart) cart.dismiss();
        if(p.getVehicle() instanceof SpineProjection seat) seat.dismiss();
        if(visible(p)) set(p,false,0,false);
    }

    static void clone(Player original,Player next,boolean died) {
        if(died) return;
        // Returning from the End creates a fresh player object, but preserves effects.
        var from=original.getPersistentData();
        var to=next.getPersistentData();
        if(from.getBoolean(FORM)) to.putBoolean(FORM,true);
        if(from.getBoolean(FRENZY)) to.putBoolean(FRENZY,true);
    }

    public static void tick(ServerPlayer p) {
        var tag=p.getPersistentData();
        if(!tag.contains(Player.PERSISTED_NBT_TAG)) return;
        if(tag.getBoolean(FORM) && giant(p)) SpineDuel.sight(p);
        if(p.tickCount%5==0 && (body(p).contains(BOUND) || visible(p) || tag.getBoolean(FRENZY))) update(p);
    }
}
