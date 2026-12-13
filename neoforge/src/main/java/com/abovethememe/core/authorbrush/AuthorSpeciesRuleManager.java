package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.abovethememe.world.AuthorManuscriptWorldData.SpeciesRule;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Global Species Rule Engine ("第贰章 · 全服生物族群法则"):
 * Rewrites core rules for an entire EntityType across all worlds (maxHP, speed, attack,
 * role ALLY/BACKGROUND, sun-burn immunity, explosion behavior, projectile replacement, drops, heal lock).
 * Zero overhead when no SpeciesRules are registered.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class AuthorSpeciesRuleManager {

    private static final ThreadLocal<Boolean> IN_SPECIES_PROJ = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private AuthorSpeciesRuleManager() {
    }

    public static void putAndApplySpeciesRule(MinecraftServer server, SpeciesRule rule) {
        AuthorManuscriptWorldData.get(server).putSpeciesRule(rule);
        for (ServerLevel sl : server.getAllLevels()) {
            for (Entity e : sl.getAllEntities()) {
                if (e instanceof LivingEntity le && matchesRuleType(le, rule)) {
                    applyAttributesToLiving(le, rule);
                }
            }
        }
    }

    public static void applyAttributesToLiving(LivingEntity le, SpeciesRule rule) {
        float maxHp = rule.maxHpOverride();
        if (Float.isFinite(maxHp) && maxHp > 0.0f) {
            float clampedHp = Math.min(1.0E30f, maxHp);
            AttributeInstance inst = le.getAttribute(Attributes.MAX_HEALTH);
            if (inst != null) {
                double prevMax = inst.getBaseValue();
                inst.setBaseValue(clampedHp);
                if (clampedHp > prevMax && le.isAlive()) {
                    le.setHealth(clampedHp);
                } else if (le.getHealth() > clampedHp) {
                    le.setHealth(clampedHp);
                }
            }
        }
        double speed = rule.speedOverride();
        if (Double.isFinite(speed) && speed > 0.0) {
            AttributeInstance inst = le.getAttribute(Attributes.MOVEMENT_SPEED);
            if (inst != null) {
                inst.setBaseValue(Math.min(4.0, speed));
            }
        }
        double atk = rule.attackOverride();
        if (Double.isFinite(atk) && atk >= 0.0) {
            AttributeInstance inst = le.getAttribute(Attributes.ATTACK_DAMAGE);
            if (inst != null) {
                inst.setBaseValue(Math.min(10_000.0, atk));
            }
        }
        if (le instanceof Mob mob && ("ALLY".equals(rule.role()) || "BACKGROUND".equals(rule.role()))) {
            mob.setTarget(null);
            mob.setLastHurtByMob(null);
        }
    }

    @Nullable
    public static SpeciesRule getRuleForEntity(@Nullable Entity entity) {
        if (entity == null || entity.level().isClientSide
                || !(entity.level() instanceof ServerLevel sl)) {
            return null;
        }
        var map = AuthorManuscriptWorldData.get(sl.getServer()).getSpeciesRules();
        if (map.isEmpty()) {
            return null;
        }
        ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return key != null ? map.get(key.toString()) : null;
    }

    public static boolean isPacifiedOrAlly(@Nullable LivingEntity entity) {
        SpeciesRule r = getRuleForEntity(entity);
        return r != null && ("ALLY".equals(r.role()) || "BACKGROUND".equals(r.role()));
    }

    private static boolean matchesRuleType(LivingEntity entity, SpeciesRule rule) {
        ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return key != null && key.toString().equals(rule.entityTypeId());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.isCanceled() || event.getLevel().isClientSide || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        var map = AuthorManuscriptWorldData.get(sl.getServer()).getSpeciesRules();
        if (map.isEmpty()) {
            return;
        }
        Entity ent = event.getEntity();
        if (ent instanceof LivingEntity living && !(living instanceof Player)) {
            SpeciesRule r = getRuleForEntity(living);
            if (r != null) {
                applyAttributesToLiving(living, r);
            }
            return;
        }
        if (!IN_SPECIES_PROJ.get() && ent instanceof Projectile proj && proj.getOwner() instanceof LivingEntity owner) {
            SpeciesRule r = getRuleForEntity(owner);
            if (r == null || r.projectileOverride().isBlank()) {
                return;
            }
            EntityType<?> replType = StoryDictionary.resolveEntityType(r.projectileOverride());
            ResourceLocation curKey = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(proj.getType());
            ResourceLocation targetKey = replType != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(replType) : null;
            if (replType != null && (curKey == null || !curKey.equals(targetKey))) {
                IN_SPECIES_PROJ.set(Boolean.TRUE);
                try {
                    event.setCanceled(true);
                    Entity repl = replType.create(sl);
                    if (repl != null) {
                        repl.moveTo(proj.getX(), proj.getY(), proj.getZ(), proj.getYRot(), proj.getXRot());
                        repl.setDeltaMovement(proj.getDeltaMovement());
                        if (repl instanceof Projectile rp) {
                            rp.setOwner(owner);
                        }
                        sl.addFreshEntity(repl);
                    }
                } finally {
                    IN_SPECIES_PROJ.set(Boolean.FALSE);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity entity = Port.living(event);
        if (entity.level().isClientSide || entity instanceof Player || (entity.tickCount % 5 != 0)) {
            return;
        }
        SpeciesRule r = getRuleForEntity(entity);
        if (r == null) {
            return;
        }
        if ("OFF".equals(r.sunBurn()) && entity.level().isDay() && entity.isOnFire() && !entity.isInLava()) {
            entity.clearFire();
        }
        if ((entity.tickCount % 15 == 0) && entity instanceof Mob mob) {
            if ("BACKGROUND".equals(r.role())) {
                if (mob.getTarget() != null) mob.setTarget(null);
            } else if ("ALLY".equals(r.role())) {
                LivingEntity cur = mob.getTarget();
                if (cur instanceof Player) {
                    mob.setTarget(null);
                    cur = null;
                }
                if (cur == null || !cur.isAlive()) {
                    AABB box = mob.getBoundingBox().inflate(18.0);
                    List<Mob> enemies = mob.level().getEntitiesOfClass(Mob.class, box, m ->
                            m != mob && m.isAlive() && AuthorWorldLawManager.isHostileEntity(m)
                                    && !isPacifiedOrAlly(m) && !AuthorEntityProfileManager.isPacifiedOrAlly(m));
                    if (!enemies.isEmpty()) {
                        mob.setTarget(enemies.get(0));
                    }
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        SpeciesRule r = getRuleForEntity(event.getEntity());
        if (r == null) {
            return;
        }
        if ("BACKGROUND".equals(r.role())) {
            event.setNewAboutToBeSetTarget(null);
            event.setCanceled(true);
        } else if ("ALLY".equals(r.role()) && event.getNewAboutToBeSetTarget() != null) {
            LivingEntity nt = event.getNewAboutToBeSetTarget();
            if (nt instanceof Player || isPacifiedOrAlly(nt) || AuthorEntityProfileManager.isPacifiedOrAlly(nt)) {
                event.setNewAboutToBeSetTarget(null);
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        Entity src = event.getSource().getEntity();
        if (src instanceof LivingEntity att) {
            SpeciesRule ar = getRuleForEntity(att);
            if (ar != null && ("BACKGROUND".equals(ar.role()) || ("ALLY".equals(ar.role()) && victim instanceof Player))) {
                event.setCanceled(true);
                return;
            }
        }
        SpeciesRule vr = getRuleForEntity(victim);
        if (vr != null && "ALLY".equals(vr.role()) && src instanceof Player) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHeal(LivingHealEvent event) {
        SpeciesRule r = getRuleForEntity(event.getEntity());
        if (r != null && r.blockHeal()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onExplosionStart(ExplosionEvent.Start event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        Entity exploder = event.getExplosion().getDirectSourceEntity();
        SpeciesRule r = getRuleForEntity(exploder);
        if (r == null || r.explosionMode().isBlank() || "DEFAULT".equals(r.explosionMode())) {
            return;
        }
        event.setCanceled(true);
        if ("FIREWORK_LOOT".equals(r.explosionMode())) {
            Vec3 p = event.getExplosion().center();
            sl.addFreshEntity(new FireworkRocketEntity(sl, p.x, p.y + 0.5, p.z, new ItemStack(Items.FIREWORK_ROCKET)));
            sl.addFreshEntity(new ItemEntity(sl, p.x, p.y + 0.5, p.z, new ItemStack(Items.DIAMOND)));
        }
        if (exploder != null && !(exploder instanceof LivingEntity)) {
            exploder.discard();
        }
        sl.sendParticles(ParticleTypes.SQUID_INK, event.getExplosion().center().x,
                event.getExplosion().center().y + 0.5, event.getExplosion().center().z, 12, 0.3, 0.3, 0.3, 0.03);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingDrops(LivingDropsEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel sl)) {
            return;
        }
        SpeciesRule r = getRuleForEntity(entity);
        if (r == null || r.dropOverride().isBlank()) {
            return;
        }
        event.getDrops().clear();
        for (String token : r.dropOverride().split("[,，;；]+")) {
            ItemStack st = AuthorEconomyManager.resolveStackFromText(token);
            if (!st.isEmpty()) {
                event.getDrops().add(new ItemEntity(sl, entity.getX(), entity.getY() + 0.3, entity.getZ(), st));
            }
        }
    }
}
