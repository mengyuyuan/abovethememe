package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.BlockMechanicManager.BlockSeverSavedData;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Grants stay on their carriers. A player's prediction uses the existing private
 * borrowed-item channel, with a plain paper that exposes no native callbacks. */
public final class MiningGrants {
    static final String MOUNT="abovethememe:tool_ratings";
    private final Map<Long,CompoundTag> sites=new HashMap<>();

    private static CompoundTag get(CompoundTag data) {
        return data!=null && data.contains(MOUNT,Tag.TAG_COMPOUND) ? data.getCompound(MOUNT) : null;
    }
    /** The capability clone retains the skill selector and its order. Carry its
     * personal papers too, without incorporating nearby blocks, mounts or held items. */
    public static void restore(CompoundTag previous,CompoundTag next) {
        var grants=get(previous);
        if (grants!=null && !grants.isEmpty()) next.put(MOUNT,grants.copy());
    }

    static CompoundTag body(LivingEntity actor) { return get(actor.getPersistentData()); }
    CompoundTag at(BlockPos pos) { return sites.get(pos.asLong()); }
    // Forge keeps the NBT on a zero-count stack until the hand is refreshed.
    // The meal already captured its grants before consumption.
    static CompoundTag on(ItemStack stack) { return stack.isEmpty() ? null : get(ConceptRules.data(stack)); }

    static void clearSpent(ItemStack host,CompoundTag grants) {
        if (grants.isEmpty() && on(host)==grants) ConceptRules.clear(host,MOUNT);
    }
    static void clearSpent(ServerLevel level,BlockPos pos,CompoundTag grants) {
        if (grants.isEmpty() && ActionSites.get(level).ratings.sites.remove(pos.asLong(),grants))
            BlockSeverSavedData.get(level).setDirty();
    }

    static CompoundTag read(Focus f) {
        if (f.item()) return on(f.stack());
        if (f.block()) return ActionSites.get(f.level()).ratings.sites.get(f.pos().asLong());
        return f.target() instanceof LivingEntity entity ? get(entity.getPersistentData()) : null;
    }

    static void placed(ServerLevel level,BlockPos pos,ItemStack source) {
        var original=on(source);
        if (original==null) return;
        var sites=ActionSites.get(level).ratings.sites;
        // Placement creates a block host. Keep the item copy intact in creative.
        var grants=original.copy();
        for (String key:grants.getAllKeys()) {
            TriggerRoutes.detach(grants.getCompound(key));
            if (!PulseRuns.tail(key) && EffectRoutes.dose(grants.getCompound(key))==null)
                RecipientRoutes.set(grants.getCompound(key),RecipientRoutes.ORIGINAL);
        }
        UseGrants.attach(level,pos,net.minecraft.core.Direction.UP,grants);
        sites.put(pos.asLong(),add(sites.get(pos.asLong()),grants));
        BlockSeverSavedData.get(level).setDirty();
    }

    static Direction outlet(Focus f) {
        if (f.face()!=null) return f.face();
        // Legacy paper has no saved face. The editor packet identifies only the block.
        // Use the server's aim for that exact block, never the face of a nearby block.
        if (f.actor().pick(12,1,false) instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK
                && hit.getBlockPos().equals(f.pos())) return hit.getDirection();
        return Direction.UP;
    }

    static boolean store(Focus f,CompoundTag next) {
        if (f.item()) {
            if (next.isEmpty()) ConceptRules.clear(f.stack(),MOUNT);
            else ConceptRules.write(f.stack()).put(MOUNT,next);
        } else if (f.block()) {
            if (f.level().getBlockState(f.pos()).isAir()) return false;
            var sites=ActionSites.get(f.level()).ratings.sites;
            if (next.isEmpty()) sites.remove(f.pos().asLong());
            else {
                UseGrants.attach(f.level(),f.pos(),outlet(f),next);
                sites.put(f.pos().asLong(),next);
            }
            BlockSeverSavedData.get(f.level()).setDirty();
        } else if (f.target() instanceof LivingEntity entity) {
            if (next.isEmpty()) entity.getPersistentData().remove(MOUNT);
            else entity.getPersistentData().put(MOUNT,next);
            UseGrants.sync(entity,next);
        } else return false;
        return true;
    }

    private static CompoundTag add(CompoundTag result,CompoundTag extra) {
        if (extra==null) return result;
        if (result==null) result=new CompoundTag();
        for (var key:extra.getAllKeys()) result.put(key,extra.getCompound(key));
        return result;
    }

    static CompoundTag active(LivingEntity player) {
        if (!(player.level() instanceof ServerLevel level)) {
            if (!(player instanceof Player local)) return null;
            for (var stack:BorrowedItemCallbacks.preview(local))
                if (stack.is(Items.PAPER) && on(stack)!=null) return add(null,on(stack));
            return null;
        }
        if (!level.getServer().isSameThread()) return null;
        var data=add(null,get(player.getPersistentData()));
        var sites=ActionSites.get(level).ratings.sites;
        if (!sites.isEmpty()) {
            var feet=player.blockPosition();
            var support=BlockPos.containing(player.getX(),player.getY()-.04,player.getZ());
            data=add(data,sites.get(feet.asLong()));
            if (!support.equals(feet)) data=add(data,sites.get(support.asLong()));
        }
        if (player.getVehicle()!=null) data=add(data,get(player.getVehicle().getPersistentData()));
        return data;
    }

    /** Resolve the real owners on the server. active() is a prediction view:
     * writing to that aggregate would leave spent tickets in their locations. */
    static void hit(LivingEntity user,LivingEntity target) {
        if (!(user.level() instanceof ServerLevel level) || user.isSpectator() || !level.getServer().isSameThread()
                || ConceptItemGrafting.isInItemPowerProxy()) return;
        var hand=user.getMainHandItem();
        var held=on(hand);
        var personal=get(user.getPersistentData());
        var mount=user.getVehicle();
        var ridden=mount==null ? null : get(mount.getPersistentData());
        var sites=ActionSites.get(level).ratings.sites;
        if (!NativeHit.present(held) && !NativeHit.present(personal) && !NativeHit.present(ridden) && sites.isEmpty())
            return;
        var seen=new HashSet<String>();
        var feet=user.blockPosition();
        var under=BlockPos.containing(user.getX(),user.getY()-.04,user.getZ());
        if (NativeHit.run(user,target,held,seen) && held.isEmpty() && on(hand)==held) ConceptRules.clear(hand,MOUNT);
        if (NativeHit.run(user,target,personal,seen) && personal.isEmpty() && get(user.getPersistentData())==personal)
            user.getPersistentData().remove(MOUNT);
        if (NativeHit.run(user,target,ridden,seen) && ridden.isEmpty() && get(mount.getPersistentData())==ridden)
            mount.getPersistentData().remove(MOUNT);
        if (sites.isEmpty()) return;
        for (var pos:List.of(feet,under)) {
            var grants=sites.get(pos.asLong());
            if (!NativeHit.run(user,target,grants,seen)) continue;
            if (grants.isEmpty()) sites.remove(pos.asLong(),grants);
            BlockSeverSavedData.get(level).setDirty();
        }
    }

    static ItemStack actionView(CompoundTag grants) {
        var view=new ItemStack(Items.PAPER);
        ConceptRules.write(view).put(MOUNT,grants.copy());
        return view;
    }

    static List<ItemStack> sync(Player player,List<ItemStack> tools) {
        var grants=active(player);
        if (grants==null) return tools;
        var next=new ArrayList<ItemStack>();
        // The comparison list is read only. sync() copies again only when it changes.
        var view=new ItemStack(Items.PAPER);
        ConceptRules.write(view).put(MOUNT,grants);
        next.add(view);
        if (tools!=null) next.addAll(tools);
        return next;
    }

    /** Scope this copy strictly to the two read operations. Loot, start-break and
     * mineBlock continue to use the same real hand / full tool selected previously. */
    static ItemStack view(Player player,ItemStack hand,ItemStack chosen) {
        // active() returns a private top level on both sides. Adding hand grants
        // must not modify the client's cached list when the player switches slots.
        var extras=active(player);
        if (!chosen.isEmpty()) extras=add(extras,on(hand));
        if (extras==null || extras.getAllKeys().stream().noneMatch(key->key.startsWith("speed/") || key.startsWith("drops/")))
            return chosen;
        var base=chosen.isEmpty() ? hand : chosen;
        var shadow=base.isEmpty() ? new ItemStack(Items.PAPER) : base.copy();
        ConceptRules.write(shadow).put(MOUNT,add(extras,on(base)));
        return shadow;
    }

    boolean empty() { return sites.isEmpty(); }
    void shift(BlockPos from,BlockPos to) { PistonTransit.shift(sites,from,to); }
    boolean bound(BlockPos pos) { return sites.containsKey(pos.asLong()); }
    void removed(ServerLevel level,BlockPos pos) {
        var grants=sites.remove(pos.asLong());
        if (grants==null) return;
        BlockSeverSavedData.get(level).setDirty();
        for (var key:grants.getAllKeys())
            Block.popResource(level,pos,ToolRatings.sheet(key,grants.getCompound(key)));
    }
    void save(CompoundTag tag) {
        if (empty()) return;
        var list=new ListTag();
        sites.forEach((pos,grants)->{
            var row=new CompoundTag();
            row.putLong("pos",pos);
            row.put(MOUNT,grants.copy());
            list.add(row);
        });
        tag.put("toolRatings",list);
    }
    void load(CompoundTag tag) {
        var list=tag.getList("toolRatings",Tag.TAG_COMPOUND);
        for (int i=0;i<list.size();i++) {
            var row=list.getCompound(i);
            var grants=get(row);
            if (row.contains("pos",Tag.TAG_LONG) && grants!=null && !grants.isEmpty())
                sites.put(row.getLong("pos"),grants.copy());
        }
    }
}
