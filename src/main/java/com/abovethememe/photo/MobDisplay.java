package com.abovethememe.photo;

import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.npc.*;
import net.minecraft.world.item.ItemStack;

/** Rebuild a detached mob's visible pose from absolute film time. Seeking never advances a goal or uses an item. */
final class MobDisplay {
    private static final CompoundTag EMPTY=new CompoundTag();
    private CompoundTag applied;
    private UUID source;
    private int version;

    void sample(Mob mob,UUID photo,CompoundTag anchor,float time) {
        var state=EMPTY;
        if (anchor.contains(PhotoMob.KEY)) {
            var changes=anchor.getList(PhotoMob.KEY,10);
            for (int i=changes.size()-1;i>=0;i--) {
                var candidate=changes.getCompound(i);
                if (candidate.getInt("T")<=time) { state=candidate; break; }
            }
        }
        int elapsed=Math.max(0,Mth.floor(time)-state.getInt("T"));
        int flags=state.getInt("Flags");
        int art=FilmDisplay.itemVersion(photo);
        if (!photo.equals(source) || art!=version || !state.equals(applied)) {
            source=photo; version=art; applied=state;
            for (var slot:PhotoMob.SLOTS) {
                var item=FilmDisplay.item(photo,state.getString(PhotoMob.slot(slot)));
                if (!ItemStack.matches(mob.getItemBySlot(slot),item)) mob.setItemSlot(slot,item);
            }
            mob.setLeftHanded((flags&PhotoMob.LEFT)!=0);
            mob.setAggressive((flags&PhotoMob.ATTACK)!=0);
            if (mob instanceof Pillager p) p.setChargingCrossbow((flags&PhotoMob.CHARGE)!=0);
            if (mob instanceof Witch w) w.setUsingItem((flags&PhotoMob.DRINK)!=0);
            if (mob instanceof VillagerDataHolder holder) {
                var job=ResourceLocation.tryParse(state.getString("Job"));
                var biome=ResourceLocation.tryParse(state.getString("Region"));
                var profession=job!=null?BuiltInRegistries.VILLAGER_PROFESSION.get(job):null;
                var region=biome!=null?BuiltInRegistries.VILLAGER_TYPE.get(biome):null;
                holder.setVillagerData(new VillagerData(region==null?VillagerType.PLAINS:region,
                        profession==null?VillagerProfession.NONE:profession,Mth.clamp(state.getInt("Rank"),1,5)));
            }
        }
        if (mob instanceof AbstractVillager villager)
            villager.setUnhappyCounter(Math.max(0,state.getInt("Shake")-elapsed));
        if (mob instanceof PhotoDraw draw)
            draw.above$photoDraw((flags&PhotoMob.OFF)!=0,Math.max(0,state.getInt("Draw")-elapsed));
    }
}
