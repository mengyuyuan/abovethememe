package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.StringJoiner;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** Scope and payload are independent. Host events, payment and re-entry are handled by ActionRoutes. */
final class ReactionAction {
    enum Kind {
        FLOW(true,"蔓延"), BLAST(true,"爆炸"), ICE(false,"冻结"), DYE(false,"染色"),
        EFFECT(false,"药效"), DEATH(false,"死亡"), BOLT(false,"引雷");
        final boolean shape;
        final String name;
        Kind(boolean shape,String name) { this.shape=shape; this.name=name; }
    }

    static Kind kind(CompoundTag tag) {
        if (tag==null) return null;
        String key=tag.getString(TAG_KEY_ID),kind=tag.getString(TAG_PAPER_KIND);
        if (KIND_BLOCK_TRAIT.equals(kind)) {
            if ("fluid_flow_fire".equals(key)) return Kind.FLOW;
            if ("ice".equals(key)) return Kind.ICE;
        }
        if ("block_explosive".equals(key)) return Kind.BLAST;
        if (KIND_ITEM_SPECIAL.equals(kind) && ItemPowerActivation.source(tag) instanceof DyeItem) return Kind.DYE;
        if (KIND_EFFECT.equals(kind) && CarrierEffects.read(tag,"")!=null) return Kind.EFFECT;
        if (("process:death".equals(key) || "process:death_meal".equals(key)) && tag.hasUUID("id")) return Kind.DEATH;
        if (ItemEnchantments.isPaper(tag) && "minecraft:channeling".equals(tag.getString(TAG_ITEM_ENCH_ID))
                && tag.getInt(TAG_ITEM_ENCH_LVL)>0) return Kind.BOLT;
        return null;
    }
    static String name(CompoundTag tag) {
        var type=kind(tag);
        if (type==null) return "等待来源恢复";
        if (type==Kind.DYE) return ((DyeItem)ItemPowerActivation.source(tag)).getDescription().getString();
        if (type==Kind.EFFECT) return CarrierEffects.effectLabel(tag);
        return type.name;
    }
    static String title(ListTag tags) {
        var title=new StringJoiner(" ＋ ");
        for (int i=0;i<tags.size();i++) title.add(name(tags.getCompound(i)));
        return title.toString();
    }
    static boolean compatible(ListTag tags) {
        boolean payload=false;
        var seen=new java.util.HashSet<String>();
        for (int i=0;i<tags.size();i++) {
            var tag=tags.getCompound(i);
            var type=kind(tag);
            if (type==null || !seen.add(type==Kind.EFFECT ? tag.getString(TAG_EFFECT_ID) : type.name())) return false;
            if (!type.shape) payload=true;
        }
        return payload;
    }

    static String preview(ListTag tags) {
        boolean flow=false,blast=false,ground=false,death=false;
        for (int i=0;i<tags.size();i++) {
            var kind=kind(tags.getCompound(i));
            flow|=kind==Kind.FLOW;
            blast|=kind==Kind.BLAST;
            ground|=kind==Kind.ICE || kind==Kind.DYE;
            death|=kind==Kind.DEATH;
        }
        return (flow ? (ground ? "沿相连湿面" : "在相邻生物间传播") : ground ? "只作用于起点" : "随载体发动")
                +(blast ? " · 范围施放" : "")+(death ? " · 死亡只用一次" : "")
                +"\n鸡下蛋 · 生物落地 · 玩家技能键 · 物品右键 · 吃完 · 方块通电或打开";
    }

    private static BlockPos surface(ServerLevel level,BlockPos at,Direction dir) {
        for (BlockPos p:new BlockPos[]{at,at.below(),at.relative(dir),at.relative(dir).below()})
            if (WetPath.wet(level,p)) return p;
        return null;
    }

    // Discover contacts before applying consequences. A dying carrier or a loop in the
    // contact graph must neither truncate the chain nor receive a second application.
    private static Set<LivingEntity> contacts(ServerLevel level,LivingEntity who,BlockPos at,boolean flow,boolean blast) {
        var targets=new LinkedHashSet<LivingEntity>();
        var frontier=new ArrayDeque<Vec3>();
        frontier.add(who==null ? Vec3.atCenterOf(at) : who.position());
        if (who!=null && !blast && !flow) {
            targets.add(who);
            return targets;
        }
        while (!frontier.isEmpty()) {
            var center=frontier.remove();
            double radius=blast ? 4 : flow ? 3 : 1.5;
            for (var target:level.getEntitiesOfClass(LivingEntity.class,new AABB(center,center).inflate(radius))) {
                if (target.isAlive() && !target.isSpectator() && target.distanceToSqr(center)<=radius*radius
                        && targets.add(target) && flow) frontier.add(target.position());
            }
        }
        return targets;
    }

    private static boolean strike(ServerLevel level,BlockPos pos) {
        var bolt=EntityType.LIGHTNING_BOLT.create(level);
        if (bolt==null) return false;
        bolt.moveTo(Vec3.atBottomCenterOf(pos));
        return level.addFreshEntity(bolt);
    }

    static boolean perform(ServerLevel level,ActionBook.Action action,LivingEntity who,BlockPos at,Direction dir) {
        var tags=PaperAssembly.parts(action);
        boolean flow=false,blast=false,freeze=false,firstDye=false,contact=false;
        DyeColor dye=null;
        for (int i=0;i<tags.size();i++) {
            var tag=tags.getCompound(i);
            var kind=kind(tag);
            if (kind==Kind.FLOW) flow=true;
            if (kind==Kind.BLAST) blast=true;
            if (kind==Kind.ICE) freeze=true;
            if (kind==Kind.DYE) {
                firstDye=!freeze;
                dye=((DyeItem)ItemPowerActivation.source(tag)).getDyeColor();
            }
            if (kind==Kind.EFFECT || kind==Kind.DEATH || kind==Kind.BOLT) contact=true;
        }
        boolean used=false;
        var start=freeze || dye!=null ? surface(level,at,dir) : null;
        if (start!=null) {
            WetPath.start(level,new WetPath(start,flow,freeze,dye,firstDye));
            used=true;
        }
        if (blast) {
            var center=Vec3.atCenterOf(at);
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER,center.x,center.y,center.z,1,0,0,0,0);
            BuiltInRegistries.SOUND_EVENT.getOptional(ResourceLocation.tryParse("minecraft:entity.generic.explode"))
                    .ifPresent(sound->level.playSound(null,at,sound,SoundSource.BLOCKS,1,.9f));
            used=true;
        }
        var targets=contact || start==null && (freeze || dye!=null) ? contacts(level,who,at,flow,blast) : Set.<LivingEntity>of();
        int spent=-1;
        for (int i=0;i<tags.size();i++) {
            var tag=tags.getCompound(i);
            var kind=kind(tag);
            if (kind==Kind.BOLT) {
                if ((flow || blast) && !targets.isEmpty()) {
                    for (var target:targets) used|=strike(level,target.blockPosition());
                } else used|=strike(level,at);
            } else if (kind==Kind.EFFECT) {
                var effect=CarrierEffects.read(tag,"");
                float chance=FoodEffectTransfer.chance(tag);
                for (var target:targets) if (chance>=1 || level.random.nextFloat()<chance)
                    used|=CarrierEffects.apply(who,target,effect);
            } else if (kind==Kind.DEATH && !targets.isEmpty()
                    && BreathLedger.get(level.getServer()).spendPaper(tag.getUUID("id"))) {
                spent=i;
                for (var target:targets) DeathMeal.endLife(target);
                used=true;
            } else if (start==null && kind==Kind.ICE) {
                for (var target:targets) {
                    target.setTicksFrozen(Math.max(target.getTicksFrozen(),target.getTicksRequiredToFreeze()+40));
                    used=true;
                }
            } else if (start==null && kind==Kind.DYE) {
                for (var target:targets) if (target instanceof net.minecraft.world.entity.animal.Sheep sheep) {
                    sheep.setColor(dye);
                    used=true;
                }
            }
        }
        if (spent>=0) {
            tags.remove(spent);
            PaperAssembly.spent(action);
        }
        return used;
    }
}
