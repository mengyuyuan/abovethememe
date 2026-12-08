package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.core.sin.SinScoreTracker;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Runtime combat behavior sniffer: observes projectiles fired, minions summoned, and harmful effects applied
 * by ANY mob (including brand-new/unknown mods) so players can dissect & steal their exact battle abilities!
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class DynamicModBehaviorSniffer {

    public static final String TAG_OBS_PROJ = "abovethememe:obs_proj";
    public static final String TAG_OBS_SUMMON = "abovethememe:obs_summon";
    public static final String TAG_OBS_EFFECT = "abovethememe:obs_effect";

    private DynamicModBehaviorSniffer() {
    }

    public static void recordObservedProjectile(@Nullable LivingEntity owner, @Nullable String projId) {
        recordEntry(owner, TAG_OBS_PROJ, projId);
    }

    public static void recordObservedSummon(@Nullable LivingEntity owner, @Nullable String mobId) {
        recordEntry(owner, TAG_OBS_SUMMON, mobId);
    }

    public static void recordObservedEffect(@Nullable LivingEntity owner, @Nullable String effectId) {
        recordEntry(owner, TAG_OBS_EFFECT, effectId);
    }

    private static void recordEntry(@Nullable LivingEntity entity, String tagKey, @Nullable String value) {
        if (entity == null || value == null || value.isEmpty()) {
            return;
        }
        CompoundTag data = entity.getPersistentData();
        ListTag list = data.getList(tagKey, Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            if (value.equals(list.getString(i))) {
                return;
            }
        }
        if (list.size() >= 3) {
            list.remove(0);
        }
        list.add(StringTag.valueOf(value));
        data.put(tagKey, list);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onEntityJoinSniff(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || event.isCanceled() || event.loadedFromDisk()) {
            return;
        }
        Entity ent = event.getEntity();
        if (ent instanceof Projectile proj && proj.getOwner() instanceof LivingEntity owner && !(owner instanceof Player)) {
            ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(proj.getType());
            if (id != null && !AboveTheMemeMod.MOD_ID.equals(id.getNamespace())) {
                recordObservedProjectile(owner, id.toString());
            }
            return;
        }
        if (ent instanceof Mob child && !child.getPersistentData().hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)) {
            if (!child.isAlive() || child.isVehicle() || child.isPassenger() || SinScoreTracker.isBossEntity(child)) {
                return;
            }
            ResourceLocation childId = ForgeRegistries.ENTITY_TYPES.getKey(child.getType());
            if (childId == null || "minecraft".equals(childId.getNamespace()) || AboveTheMemeMod.MOD_ID.equals(childId.getNamespace())) {
                return;
            }
            for (Mob summoner : event.getLevel().getEntitiesOfClass(Mob.class, child.getBoundingBox().inflate(10.0))) {
                if (summoner == child || summoner.tickCount <= 20) {
                    continue;
                }
                ResourceLocation sId = ForgeRegistries.ENTITY_TYPES.getKey(summoner.getType());
                if (sId != null && sId.getNamespace().equals(childId.getNamespace())
                        && child.getMaxHealth() <= summoner.getMaxHealth()) {
                    if (!sId.equals(childId) || child.getMaxHealth() < summoner.getMaxHealth()) {
                        recordObservedSummon(summoner, childId.toString());
                        break;
                    }
                }
            }
            return;
        }
        // Sniff non-Projectile custom modded attack/effect entities (e.g. Flame Strike, Death Laser Beam, Abyss Blast, Block Cluster)
        if (!(ent instanceof LivingEntity) && !(ent instanceof ItemEntity) && !(ent instanceof ExperienceOrb)
                && !(ent instanceof FallingBlockEntity) && !(ent instanceof AbstractMinecart) && !(ent instanceof Boat)) {
            ResourceLocation atkId = ForgeRegistries.ENTITY_TYPES.getKey(ent.getType());
            if (atkId == null || "minecraft".equals(atkId.getNamespace()) || AboveTheMemeMod.MOD_ID.equals(atkId.getNamespace())) {
                return;
            }
            for (Mob owner : event.getLevel().getEntitiesOfClass(Mob.class, ent.getBoundingBox().inflate(14.0))) {
                if (!owner.isAlive() || owner.tickCount <= 5) {
                    continue;
                }
                ResourceLocation ownerId = ForgeRegistries.ENTITY_TYPES.getKey(owner.getType());
                if (ownerId != null && ownerId.getNamespace().equals(atkId.getNamespace())) {
                    recordObservedProjectile(owner, atkId.toString());
                    break;
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onMobEffectAddedSniff(MobEffectEvent.Added event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        MobEffectInstance inst = event.getEffectInstance();
        if (inst == null || inst.getEffect().getCategory() != MobEffectCategory.HARMFUL) {
            return;
        }
        LivingEntity attacker = victim.getLastHurtByMob();
        if (attacker != null && !(attacker instanceof Player)
                && (victim.tickCount - victim.getLastHurtByMobTimestamp()) <= 10) {
            ResourceLocation effId = ForgeRegistries.MOB_EFFECTS.getKey(inst.getEffect());
            if (effId != null) {
                recordObservedEffect(attacker, effId.toString());
            }
        }
    }

    public static List<OpenTraitSeverScreenPacket.TraitEntry> collectObservedEntries(LivingEntity target,
                                                                                     @Nullable ISeveredCapability cap) {
        List<OpenTraitSeverScreenPacket.TraitEntry> out = new ArrayList<>();
        CompoundTag data = target.getPersistentData();

        ListTag projs = data.getList(TAG_OBS_PROJ, Tag.TAG_STRING);
        for (int i = 0; i < projs.size(); i++) {
            String projId = projs.getString(i);
            String shortName = projId.contains(":") ? projId.substring(projId.indexOf(':') + 1) : projId;
            String spec = "mod_proj|" + projId + "|实战捕获弹幕:" + shortName;
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL, 0, spec,
                    "[实战捕获·弹幕] " + shortName,
                    "直接偷走该生物战斗中亲手放过的原装弹幕（按 G 发射）",
                    cap != null && cap.hasSeveredKey("active_skill:" + spec)
            ));
        }

        ListTag summons = data.getList(TAG_OBS_SUMMON, Tag.TAG_STRING);
        for (int i = 0; i < summons.size(); i++) {
            String mobId = summons.getString(i);
            String shortName = mobId.contains(":") ? mobId.substring(mobId.indexOf(':') + 1) : mobId;
            String spec = "summon_ally|" + mobId + "|实战捕获召唤:" + shortName;
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL, 0, spec,
                    "[实战捕获·召唤] " + shortName,
                    "直接召唤该生物战斗中召出的同款友方随从（按 G 释放）",
                    cap != null && cap.hasSeveredKey("active_skill:" + spec)
            ));
        }

        ListTag effects = data.getList(TAG_OBS_EFFECT, Tag.TAG_STRING);
        for (int i = 0; i < effects.size(); i++) {
            String effId = effects.getString(i);
            ResourceLocation rl = ResourceLocation.tryParse(effId);
            MobEffect eff = rl != null ? ForgeRegistries.MOB_EFFECTS.getValue(rl) : null;
            String effName = eff != null ? eff.getDisplayName().getString() : effId;
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ACTIVE_EFFECT, 1, effId,
                    "[实战捕获·毒效] " + effName,
                    "偷取该生物攻击时给敌人挂过的真实状态效果",
                    false
            ));
        }

        return out;
    }
}
