package com.abovethememe.core.conceptknife;

import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.photo.PhotoBlade;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_BLOCK;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_ENTITY;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_SELF;
import static com.abovethememe.item.JsonTraitPaperItem.*;

/** A one-shot visual receipt after a successful graft. No paper NBT, names or inventory contents. */
public record GraftWeave(int actor, int mode, int target, int menu, Vec3 point, int ink, boolean offhand) {
    // One unused bit in the existing receipt. Clients only see a seam close after a successful return.
    private static final int RETURNED = 0x40;
    public boolean restored() { return (ink & RETURNED) != 0; }
    public int tone() { return ink & ~RETURNED; }

    public static int itemInk(ItemStack paper,ItemStack host) {
        return ink(paper) | ((ItemReturn.matches(host,ConceptRules.data(paper))
                || ItemLooks.restores(null,host,ConceptRules.key(paper))) ? RETURNED : 0);
    }

    private static final String[] SEALS = {"本质","声律","术式","材质","机巧","药性","形体","食性","规则","属性","附魔","意志"};

    public static String seal(int ink) {
        return SEALS[ink>=0 && ink<SEALS.length ? ink : 0];
    }

    public static boolean sheet(ItemStack stack) {
        return stack.getItem() instanceof JsonTraitPaperItem && !ConceptBladeAttachment.isAttached(stack);
    }

    public static boolean aimsAtBlock(ItemStack paper,boolean shift) {
        if (ConceptRules.special(paper) || MagneticBlocks.supports(paper)) return true;
        CompoundTag tag=ConceptRules.data(paper);
        if (tag==null) return false;
        String key=tag.getString(TAG_KEY_ID);
        return (shift || key.startsWith("sound:")) && JsonTraitPaperItem.isBlockGraftableTrait(
                tag.getString(TAG_PAPER_KIND),tag.getInt(TAG_TRAIT_BIT),key);
    }

    public static int ink(ItemStack paper) {
        CompoundTag tag=ConceptRules.data(paper);
        if (tag==null) return 0;
        String key=tag.getString(TAG_KEY_ID);
        if (key.startsWith("sound:") || key.equals("bio:voice") || key.equals("bio:silent_footsteps")) return 1;
        if (key.startsWith("skill:") || key.startsWith("item_power:")) return 2;
        if (key.startsWith("appearance:") || key.startsWith("texture:") || key.startsWith("looks:")) return 3;
        if (key.startsWith("piston:") || key.startsWith("wiring:")) return 4;
        if (key.startsWith("gate:") || key.contains("liquid")) return 6;
        return switch(tag.getString(TAG_PAPER_KIND)) {
            case KIND_NATIVE_SKILL, KIND_NATIVE_ON_HIT, KIND_ITEM_SPECIAL -> 2;
            case KIND_BLOCK_TRAIT -> 3;
            case KIND_BLOCK_UI -> 4;
            case KIND_EFFECT -> 5;
            case KIND_BIO_PASSIVE -> 6;
            case KIND_ITEM_FOOD -> 7;
            case KIND_CONCEPT_RULE, KIND_MOD_MECH -> 8;
            case KIND_MOD_ATTR, KIND_ITEM_ATTR -> 9;
            case KIND_ITEM_ENCH -> 10;
            case KIND_MOD_GOAL, KIND_FACTION -> 11;
            default -> 0;
        };
    }

    // Only the holder reads the inscription from their own stack. Other viewers see a fixed seal.
    public static String inscription(ItemStack paper) {
        CompoundTag tag=ConceptRules.data(paper);
        return tag==null ? "" : tag.getString(TAG_DISPLAY_LABEL);
    }

    public static void encode(GraftWeave w,FriendlyByteBuf out) {
        out.writeVarInt(w.actor).writeByte(w.mode);
        out.writeVarInt(w.target);
        if (w.mode==MODE_CONTAINER_SLOT) out.writeVarInt(w.menu);
        else out.writeDouble(w.point.x).writeDouble(w.point.y).writeDouble(w.point.z);
        out.writeByte(w.ink).writeBoolean(w.offhand);
    }

    public static GraftWeave decode(FriendlyByteBuf in) {
        int actor=in.readVarInt(), mode=in.readUnsignedByte(), target=in.readVarInt();
        int menu=mode==MODE_CONTAINER_SLOT ? in.readVarInt() : -1;
        var point=mode==MODE_CONTAINER_SLOT ? Vec3.ZERO : new Vec3(in.readDouble(),in.readDouble(),in.readDouble());
        return new GraftWeave(actor,mode,target,menu,point,in.readUnsignedByte(),in.readBoolean());
    }

    public static void block(Player user, BlockPos at, ItemStack paper) {
        block(user,at,paper,false);
    }

    static void block(Player user, BlockPos at, ItemStack paper,boolean restore) {
        PhotoBlade.block(user,at,paper);
        if (user instanceof ServerPlayer p) emit(p,MODE_BLOCK,null,Vec3.atCenterOf(at),ink(paper) | (restore?RETURNED:0),paper==p.getOffhandItem());
    }

    public static void graft(Player user, LivingEntity target, ItemStack paper) {
        graft(user,target,paper,false);
    }

    public static void graft(Player user, LivingEntity target, ItemStack paper,boolean restore) {
        PhotoBlade.graft(user,target,paper);
        if (user instanceof ServerPlayer p)
            emit(p,target==p ? MODE_SELF : MODE_ENTITY,target,target.getBoundingBox().getCenter(),ink(paper) | (restore?RETURNED:0),paper==p.getOffhandItem());
    }

    static void graft(RuleLayer.Focus f,ItemStack paper) {
        graft(f,paper,false);
    }

    static void graft(RuleLayer.Focus f,ItemStack paper,boolean restore) {
        PhotoBlade.graft(f,paper);
        // The slot/drop is known only at the point of insertion, after an optional split.
        if (f.item()) return;
        var p=f.actor();
        var at=f.block() ? Vec3.atCenterOf(f.pos()) : f.target()!=null ? f.target().getBoundingBox().getCenter()
                : p.getEyePosition().add(p.getLookAngle().scale(3));
        emit(p,f.mode(),f.target(),at,ink(paper) | (restore?RETURNED:0),paper==p.getOffhandItem());
    }

    static void emit(ServerPlayer p,int mode,Entity target,Vec3 point,int ink,boolean offhand) {
        com.abovethememe.yulong.FieldLog.seam(p,(ink & RETURNED)!=0);
        var msg=new GraftWeave(p.getId(),mode,target==null ? -1 : target.getId(),-1,point,ink,offhand);
        boolean silent=target instanceof Player && target!=p && p.isShiftKeyDown();
        for (ServerPlayer viewer:p.serverLevel().players()) {
            if (viewer!=p && (silent || viewer.distanceToSqr(point)>32*32 || p.isInvisibleTo(viewer)
                    || target!=null && target!=viewer && target.isInvisibleTo(viewer))) continue;
            if (ConceptSight.canSee(viewer)) ModNetwork.sendToPlayer(viewer,msg);
        }
    }

    public static void inventory(Player user,int slot,int ink) {
        if (!(user instanceof ServerPlayer p)) return;
        com.abovethememe.yulong.FieldLog.seam(p,(ink & RETURNED)!=0);
        if (!ConceptSight.canSee(p)) return;
        ModNetwork.sendToPlayer(p,new GraftWeave(p.getId(),slot<0 ? MODE_OFFHAND_ITEM : MODE_CONTAINER_SLOT,
                slot,slot<0 ? -1 : p.containerMenu.containerId,Vec3.ZERO,ink,false));
    }
}
