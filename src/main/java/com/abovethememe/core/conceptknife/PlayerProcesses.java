package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** A moving rain field uses the same remaining time and blade custody as a
 * stationary one. Growth goes through the ordinary build and material checks. */
final class PlayerProcesses {
    static final String RAIN="abovethememe:carried_rain";
    static final String GROWTH="grow_surface|growth|续写生长";
    static final String RAIN_HINT="贴给玩家，雨随人走。贴回方块，雨留在原地。切下保留余时。";
    static final String GROWTH_HINT="贴树苗或建筑。贴给玩家后按 V 选择，G 让眼前的树苗或建筑生长，建筑消耗同种材料。";

    private PlayerProcesses() {}

    static int remaining(ServerPlayer player) {
        return player.getPersistentData().getCompound(RAIN).getInt("time");
    }

    static boolean receive(ServerPlayer actor,ServerPlayer target,String key,CompoundTag tag) {
        if (!ConceptKnifeDispatcher.canPlayerConceptAttack(actor,target)) return false;
        if ("growth".equals(key)) {
            var cap=SeveredCapabilityProvider.get(target).orElse(null);
            if (cap==null || cap.getBorrowedActiveSkills().contains(GROWTH)) return false;
            cap.addBorrowedActiveSkill(GROWTH);
            ConceptKnifeDispatcher.syncAndPersist(target,cap);
            return true;
        }
        if (!"rain".equals(key) || tag.getInt("time")<=0 || remaining(target)>0) return false;
        var field=new CompoundTag();
        field.putUUID("owner",actor.getUUID());
        field.putInt("time",tag.getInt("time"));
        field.putBoolean("thunder",tag.getBoolean("thunder"));
        if (!BladeRules.transferEdge(actor,tag,field,true)) return false;
        target.getPersistentData().put(RAIN,field);
        return true;
    }

    static ItemStack takeRain(ServerPlayer actor,ServerPlayer target) {
        int ticks=remaining(target);
        if (ticks<=0 || !ConceptKnifeDispatcher.canPlayerConceptAttack(actor,target)) return ItemStack.EMPTY;
        var field=target.getPersistentData().getCompound(RAIN);
        var sheet=ConceptRules.paper("process:rain","余雨 · "+((long)ticks+19)/20+" 秒",RAIN_HINT);
        var tag=ConceptRules.write(sheet);
        tag.putInt("time",ticks);
        tag.putBoolean("thunder",field.getBoolean("thunder"));
        if (field.hasUUID("owner") && field.getBoolean("blade") && !BladeRules.transferEdge(actor,field,tag,false))
            BladeRules.returnEdge(target.serverLevel(),field);
        target.getPersistentData().remove(RAIN);
        return sheet;
    }

    static void tick(ServerPlayer player) {
        var data=player.getPersistentData();
        if (!data.contains(RAIN)) return;
        var field=data.getCompound(RAIN);
        var level=player.serverLevel();
        int left=field.getInt("time");
        boolean edged=field.getBoolean("blade") && field.hasUUID("owner");
        if (left>0 && left%5==1 && !player.isSpectator()) {
            WorldConceptHandler.tickStormCloudAt(level,player.getX(),player.getY()+2.8,player.getZ(),
                    field.getBoolean("thunder"),player);
            if (edged && BladeRules.armed(level,field)
                    && level.getEntity(field.getUUID("owner")) instanceof ServerPlayer owner)
                BladeRules.rain(level,owner,player.blockPosition());
        }
        if (left>1) field.putInt("time",left-1);
        else {
            if (edged) BladeRules.returnEdge(level,field);
            data.remove(RAIN);
        }
    }

    static ItemStack growthPaper() {
        return ConceptRules.paper("process:growth","树苗 · 一段生长",GROWTH_HINT);
    }

    static boolean grow(ServerPlayer player) {
        if (!SeveredCapabilityProvider.get(player).map(c -> c.getBorrowedActiveSkills().contains(GROWTH)).orElse(false)
                || !player.mayBuild() || player.isSpectator()) return false;
        var level=player.serverLevel();
        var hit=player.pick(ConceptRules.reach(player),1f,false);
        if (!(hit instanceof BlockHitResult block) || hit.getType()!=HitResult.Type.BLOCK) return false;
        BlockPos pos=block.getBlockPos();
        if (!level.hasChunkAt(pos) || !level.mayInteract(player,pos)) return false;
        var state=level.getBlockState(pos);
        if (!(state.getBlock() instanceof SaplingBlock) && !player.isCreative()
                && !player.getInventory().contains(new ItemStack(state.getBlock()))) {
            ConceptSight.tell(player,Component.literal("背包里需要同种建材"),true);
            return false;
        }
        return new ProcessCuts().apply(ConceptRules.block(player,pos),growthPaper(),"growth");
    }
}
