package com.abovethememe.core.bitter;

import com.abovethememe.core.conceptknife.MachineWait;
import com.abovethememe.mixin.BrewingStandProgressMixin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Suspend the whole machine tick, including fuel, slot mutation and grafted intervals. */
public final class MachineCare {
    private MachineCare() {}
    private static final String KEY="abovethememe:machine_grief";

    static boolean supported(BlockEntity be) {
        return be instanceof AbstractFurnaceBlockEntity || be instanceof BrewingStandBlockEntity
                || be instanceof HopperBlockEntity;
    }

    static void attach(ServerLevel sl,BlockEntity be) {
        if (!supported(be)) return;
        var data=new CompoundTag();
        data.putLong("Care",sl.getGameTime());
        be.getPersistentData().put(KEY,data);
        ingredient(be,data);
        be.setChanged();
    }

    static void detach(BlockEntity be) {
        if (!supported(be)) return;
        var data=((MachineWait.Data)be).above$waitData();
        if (data!=null && data.contains(KEY)) {
            ingredient(be,data.getCompound(KEY));
            data.remove(KEY);
            be.setChanged();
        }
    }

    // Brewing stands omit the identity of the in-flight ingredient from their normal save.
    // Never resume with a different ingredient, nor install any item or set a progress value.
    private static void ingredient(BlockEntity be,CompoundTag data) {
        if (!(be instanceof BrewingStandBlockEntity stand)) return;
        var clock=(BrewingStandProgressMixin)stand;
        if (clock.above$time()<=0 || stand.getItem(3).isEmpty()) {
            data.remove("Ingredient");
            return;
        }
        var item=stand.getItem(3).getItem();
        var key=BuiltInRegistries.ITEM.getKey(item).toString();
        if (clock.above$ingredient()==item) data.putString("Ingredient",key);
        else if (clock.above$ingredient()==null && key.equals(data.getString("Ingredient")))
            clock.abovethememe$restoreIngredient(item);
    }

    public static boolean attend(ServerPlayer player,BlockEntity be) {
        if (player==null || player.level()!=be.getLevel() || !player.isAlive() || player.isSpectator()) return false;
        var at=be.getBlockPos();
        var end=Vec3.atCenterOf(at);
        if (player.distanceToSqr(end)>36 || !player.level().hasChunksAt(at,player.blockPosition())) return false;
        var hit=player.level().clip(new ClipContext(player.getEyePosition(),end,
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
        if (hit.getType()!=HitResult.Type.MISS && !hit.getBlockPos().equals(at)) return false;
        var tag=((MachineWait.Data)be).above$waitData();
        if (tag==null || !tag.contains(KEY)) return false;
        var data=tag.getCompound(KEY);
        long now=player.level().getGameTime();
        if (data.getLong("Care")!=now) {
            data.putLong("Care",now);
            be.setChanged();
        }
        return true;
    }

    private static int interval(long age) {
        return age<40?1:age<80?2:age<120?4:0;
    }

    static String state(ServerLevel sl,BlockEntity be) {
        if (!supported(be)) return "";
        var tag=((MachineWait.Data)be).above$waitData();
        if (tag==null || !tag.contains(KEY)) return "";
        return switch (interval(sl.getGameTime()-tag.getCompound(KEY).getLong("Care"))) {
            case 1 -> "照常运转";
            case 2 -> "心不在焉 · 半速";
            case 4 -> "勉强维持 · 四分之一速";
            default -> "停工 · 六格内照看可恢复";
        };
    }

    public static boolean paused(BlockEntity be) {
        var tag=((MachineWait.Data)be).above$waitData();
        if (tag==null || !tag.contains(KEY) || !(be.getLevel() instanceof ServerLevel sl)) return false;
        if (!GriefRules.present(sl,be.getBlockPos())) {
            detach(be);
            return false;
        }
        var data=tag.getCompound(KEY);
        ingredient(be,data);
        long now=sl.getGameTime();
        if ((now+be.getBlockPos().asLong())%5==0) {
            for (var p:sl.players()) if (attend(p,be)) break;
        }
        long age=now-data.getLong("Care");
        int step=interval(age);
        return step==0 || age%step!=0;
    }
}
