package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.resonance.RuleEcho;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.abovethememe.world.AuthorManuscriptWorldData.CausalityRule;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * System 2 — Causality Rewriting Engine ("因果重写引擎 · 全服 IF -> THEN 现实铁律").
 * Zero overhead when no causality rules are registered.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class AuthorCausalityEngine {

    public static final String TRIG_EXPLOSION = "EXPLOSION";
    public static final String TRIG_MOB_HURT_PLAYER = "MOB_HURT_PLAYER";
    public static final String TRIG_ENTITY_HEAL = "ENTITY_HEAL";
    public static final String TRIG_BLOCK_BREAK = "BLOCK_BREAK";
    public static final String TRIG_ENTITY_DEATH = "ENTITY_DEATH";
    public static final String TRIG_PROJECTILE_LAUNCH = "PROJECTILE_LAUNCH";
    public static final String TRIG_PLAYER_HARMFUL_EFFECT = "PLAYER_HARMFUL_EFFECT";
    public static final String ACT_REPLACE_EFFECT = "REPLACE_EFFECT";
    private static final String LAST_WARD = "abovethememe:effect_ward_tick";

    public static final String ACT_CANCEL_FIREWORK_LOOT = "CANCEL_FIREWORK_LOOT";
    public static final String ACT_DAMAGE_TO_HEAL = "DAMAGE_TO_HEAL";
    public static final String ACT_THORNS_REFLECT = "THORNS_REFLECT";
    public static final String ACT_CANCEL_DENY = "CANCEL_DENY";
    public static final String ACT_BONUS_DROP = "BONUS_DROP";
    public static final String ACT_MORPH_ENTITY = "MORPH_ENTITY";
    public static final String ACT_REPLACE_PROJECTILE = "REPLACE_PROJECTILE";
    public static final String ACT_TELEPORT_SAFE_HOME = "TELEPORT_SAFE_HOME";
    public static final String ACT_LIGHTNING_STRIKE = "LIGHTNING_STRIKE";
    public static final String ACT_KILL_HEAL = "KILL_HEAL";

    public record CausalityPreset(String name, String triggerType, String targetFilter, String actionType, String actionParam) {}

    public static final List<CausalityPreset> PRESETS = List.of(
            new CausalityPreset("苦力怕自爆改放烟花送钻石", TRIG_EXPLOSION, "minecraft:creeper", ACT_CANCEL_FIREWORK_LOOT, "minecraft:diamond"),
            new CausalityPreset("一切敌怪攻击改为治疗玩家", TRIG_MOB_HURT_PLAYER, "hostile", ACT_DAMAGE_TO_HEAL, ""),
            new CausalityPreset("敌怪打玩家100%反伤回自身", TRIG_MOB_HURT_PLAYER, "hostile", ACT_THORNS_REFLECT, ""),
            new CausalityPreset("受击天雷反劈攻击者", TRIG_MOB_HURT_PLAYER, "hostile", ACT_LIGHTNING_STRIKE, ""),
            new CausalityPreset("受击自动安全回家", TRIG_MOB_HURT_PLAYER, "hostile", ACT_TELEPORT_SAFE_HOME, ""),
            new CausalityPreset("击杀敌怪自动回血", TRIG_ENTITY_DEATH, "hostile", ACT_KILL_HEAL, "6"),
            new CausalityPreset("禁止一切 Boss/怪物回血", TRIG_ENTITY_HEAL, "hostile", ACT_CANCEL_DENY, ""),
            new CausalityPreset("挖掘石头额外掉落金粒", TRIG_BLOCK_BREAK, "minecraft:stone", ACT_BONUS_DROP, "minecraft:gold_nugget"),
            new CausalityPreset("敌方发射弹幕全变为鸡蛋", TRIG_PROJECTILE_LAUNCH, "hostile", ACT_REPLACE_PROJECTILE, "minecraft:egg")
    );

    private static final ThreadLocal<Boolean> IN_CAUSALITY = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private AuthorCausalityEngine() {
    }

    public static CausalityRule addRule(MinecraftServer server, String name, String triggerType,
                                        String targetFilter, String actionType, String actionParam) {
        String id = "cause_" + UUID.randomUUID().toString().substring(0, 6);
        CausalityRule rule = new CausalityRule(
                id,
                name.isBlank() ? (triggerType + " -> " + actionType) : name.trim(),
                triggerType.trim().toUpperCase(Locale.ROOT),
                targetFilter.isBlank() ? "*" : targetFilter.trim(),
                actionType.trim().toUpperCase(Locale.ROOT),
                actionParam == null ? "" : actionParam.trim(),
                true
        );
        AuthorManuscriptWorldData.get(server).addCausalityRule(rule);
        return rule;
    }

    /** Only affect registered harmful statuses applied to players. Do not remove existing effects
     * or replace a veto from a higher-priority rule. Missing mods leave the rule dormant. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerHarmfulEffect(MobEffectEvent.Applicable event) {
        if (IN_CAUSALITY.get() || event.getResult() == net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY
                || !(event.getEntity() instanceof ServerPlayer player) || !ServerConfig.AUTHOR_BRUSH_ENABLED.get()) return;
        MobEffectInstance incoming = event.getEffectInstance();
        if (incoming == null || incoming.getEffect().value().getCategory() != MobEffectCategory.HARMFUL) return;
        ServerLevel level = player.serverLevel();
        List<CausalityRule> rules = AuthorManuscriptWorldData.get(level.getServer()).getCausalityRules();
        if (rules.isEmpty()) return;
        ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(incoming.getEffect().value());
        if (key == null) return;
        String id = key.toString();
        for (CausalityRule rule : rules) {
            if (!rule.enabled() || !TRIG_PLAYER_HARMFUL_EFFECT.equals(rule.triggerType())
                    || !BrushRuleScript.matchesFilter(rule.targetFilter(), id)) continue;
            MobEffect replacement = null;
            if (ACT_REPLACE_EFFECT.equals(rule.actionType())) {
                replacement = BrushImprint.resolve(rule.actionParam());
                if (replacement == null || !replacement.isBeneficial() || replacement.isInstantenous()) continue;
            } else if (!ACT_CANCEL_DENY.equals(rule.actionType())) {
                continue;
            }
            event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            // Persistent contact can request the same effect every tick. Throttle only feedback;
            // protection is unconditional and independent of the visual cooldown.
            long now = level.getGameTime();
            long since = now - player.getPersistentData().getLong(LAST_WARD);
            boolean pulse = !player.getPersistentData().contains(LAST_WARD) || since < 0 || since >= 10;
            IN_CAUSALITY.set(Boolean.TRUE);
            try {
                boolean granted = false;
                if (replacement != null) {
                    int ticks = incoming.isInfiniteDuration() ? 600 : Math.max(1, Math.min(600, incoming.getDuration()));
                    int amplifier = Math.max(0, Math.min(2, incoming.getAmplifier()));
                    MobEffectInstance current = player.getEffect(com.abovethememe.port.Port.effect(replacement));
                    if (current == null || current.getAmplifier() < amplifier
                            || (!current.isInfiniteDuration() && current.getDuration() < ticks / 2)) {
                        granted = player.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(replacement), ticks, amplifier, false, true));
                    }
                }
                if (pulse) {
                    player.getPersistentData().putLong(LAST_WARD, now);
                    RuleEcho.brush(level, player, granted ? rule.actionParam() : id);
                    BrushImprint.wardImpact(player, granted);
                    RealityLogLedger.recordLawOverride(level, "CAUSALITY", key.getNamespace(), rule.name() + " · " + id);
                }
            } catch (RuntimeException | LinkageError failure) {
                AboveTheMemeMod.LOGGER.debug("Could not apply brush effect rule {}", rule.name(), failure);
            } finally {
                IN_CAUSALITY.set(Boolean.FALSE);
            }
            return;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExplosionStart(ExplosionEvent.Start event) {
        if (IN_CAUSALITY.get() || event.isCanceled() || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        List<CausalityRule> rules = AuthorManuscriptWorldData.get(sl.getServer()).getCausalityRules();
        if (rules.isEmpty()) {
            return;
        }
        Entity exploder = event.getExplosion().getDirectSourceEntity();
        for (CausalityRule r : rules) {
            if (!r.enabled() || !TRIG_EXPLOSION.equals(r.triggerType())) {
                continue;
            }
            if (!matchesEntityFilter(r.targetFilter(), exploder)) {
                continue;
            }
            IN_CAUSALITY.set(Boolean.TRUE);
            try {
                event.setCanceled(true);
                Vec3 p = event.getExplosion().center();
                if (ACT_CANCEL_FIREWORK_LOOT.equals(r.actionType())) {
                    sl.addFreshEntity(new FireworkRocketEntity(sl, p.x, p.y + 0.5, p.z, new ItemStack(Items.FIREWORK_ROCKET)));
                    ItemStack drop = AuthorEconomyManager.resolveStackFromText(r.actionParam().isEmpty() ? "minecraft:diamond" : r.actionParam());
                    if (!drop.isEmpty()) {
                        sl.addFreshEntity(new ItemEntity(sl, p.x, p.y + 0.5, p.z, drop));
                    }
                } else if (ACT_BONUS_DROP.equals(r.actionType())) {
                    ItemStack drop = AuthorEconomyManager.resolveStackFromText(r.actionParam().isEmpty() ? "minecraft:diamond" : r.actionParam());
                    if (!drop.isEmpty()) {
                        sl.addFreshEntity(new ItemEntity(sl, p.x, p.y + 0.5, p.z, drop));
                    }
                } else if (ACT_MORPH_ENTITY.equals(r.actionType())) {
                    EntityType<?> targetType = StoryDictionary.resolveEntityType(r.actionParam());
                    if (targetType != null) {
                        Entity morphed = targetType.create(sl);
                        if (morphed != null) {
                            morphed.moveTo(p.x, p.y, p.z, exploder != null ? exploder.getYRot() : 0.0f, 0.0f);
                            sl.addFreshEntity(morphed);
                        }
                        if (exploder instanceof LivingEntity && !(exploder instanceof Player)) {
                            exploder.discard();
                        }
                    }
                }
                if (exploder != null && !(exploder instanceof LivingEntity)) {
                    exploder.discard();
                }
                sl.sendParticles(ParticleTypes.SQUID_INK, p.x, p.y + 0.5, p.z, 16, 0.4, 0.4, 0.4, 0.04);
                RealityLogLedger.recordLawOverride(sl, "CAUSALITY", "abovethememe", r.name());
            } finally {
                IN_CAUSALITY.set(Boolean.FALSE);
            }
            return;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        if (IN_CAUSALITY.get() || event.isCanceled() || !(event.getEntity() instanceof Player victim)
                || !(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        List<CausalityRule> rules = AuthorManuscriptWorldData.get(sl.getServer()).getCausalityRules();
        if (rules.isEmpty()) {
            return;
        }
        Entity attacker = event.getSource().getEntity();
        for (CausalityRule r : rules) {
            if (!r.enabled() || !TRIG_MOB_HURT_PLAYER.equals(r.triggerType())) {
                continue;
            }
            if (!matchesEntityFilter(r.targetFilter(), attacker)) {
                continue;
            }
            IN_CAUSALITY.set(Boolean.TRUE);
            try {
                float amt = event.getAmount();
                if (ACT_DAMAGE_TO_HEAL.equals(r.actionType())) {
                    event.setCanceled(true);
                    victim.heal(Math.max(1.0f, amt));
                    sl.sendParticles(ParticleTypes.HEART, victim.getX(), victim.getY() + 1.2, victim.getZ(), 6, 0.3, 0.3, 0.3, 0.02);
                    return;
                } else if (ACT_THORNS_REFLECT.equals(r.actionType())) {
                    event.setCanceled(true);
                    if (attacker instanceof LivingEntity le && le != victim) {
                        le.hurt(sl.damageSources().magic(), Math.max(2.0f, amt * 1.5f));
                    }
                    return;
                } else if (ACT_TELEPORT_SAFE_HOME.equals(r.actionType()) && victim instanceof net.minecraft.server.level.ServerPlayer sp) {
                    event.setCanceled(true);
                    if (!VoidPrisonManager.isImprisoned(sp.getUUID())) {
                        ServerLevel destLevel = sl.getServer().getLevel(sp.getRespawnDimension());
                        if (destLevel == null) {
                            destLevel = sl.getServer().overworld();
                        }
                        var respawn = sp.getRespawnPosition();
                        if (respawn == null) {
                            respawn = destLevel.getSharedSpawnPos();
                        }
                        ModNetwork.safeTeleport(sp, destLevel, respawn.getX() + 0.5, respawn.getY() + 0.5, respawn.getZ() + 0.5,
                                sp.getYRot(), sp.getXRot());
                        sp.hurtMarked = true;
                    }
                    return;
                } else if (ACT_LIGHTNING_STRIKE.equals(r.actionType())) {
                    if (attacker != null && attacker.isAlive() && attacker != victim) {
                        net.minecraft.world.entity.LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
                        if (bolt != null) {
                            bolt.moveTo(attacker.getX(), attacker.getY(), attacker.getZ());
                            if (victim instanceof net.minecraft.server.level.ServerPlayer sp) {
                                bolt.setCause(sp);
                            }
                            sl.addFreshEntity(bolt);
                        }
                    }
                    return;
                } else if (ACT_CANCEL_DENY.equals(r.actionType())) {
                    event.setCanceled(true);
                    return;
                }
            } finally {
                IN_CAUSALITY.set(Boolean.FALSE);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHeal(LivingHealEvent event) {
        if (IN_CAUSALITY.get() || event.isCanceled() || !(event.getEntity().level() instanceof ServerLevel sl)) {
            return;
        }
        List<CausalityRule> rules = AuthorManuscriptWorldData.get(sl.getServer()).getCausalityRules();
        if (rules.isEmpty()) {
            return;
        }
        LivingEntity target = event.getEntity();
        for (CausalityRule r : rules) {
            if (!r.enabled() || !TRIG_ENTITY_HEAL.equals(r.triggerType())) {
                continue;
            }
            if (matchesEntityFilter(r.targetFilter(), target) && ACT_CANCEL_DENY.equals(r.actionType())) {
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (IN_CAUSALITY.get() || event.isCanceled() || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        List<CausalityRule> rules = AuthorManuscriptWorldData.get(sl.getServer()).getCausalityRules();
        if (rules.isEmpty()) {
            return;
        }
        Block blk = event.getState().getBlock();
        ResourceLocation rl = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(blk);
        String blkId = rl != null ? rl.toString() : "";
        String ns = rl != null ? rl.getNamespace() : "";
        String name = blk.getName().getString();

        for (CausalityRule r : rules) {
            if (!r.enabled() || !TRIG_BLOCK_BREAK.equals(r.triggerType())) {
                continue;
            }
            if (!AuthorEconomyManager.matchesTarget(r.targetFilter(), blkId, ns, name, false)) {
                continue;
            }
            IN_CAUSALITY.set(Boolean.TRUE);
            try {
                if (ACT_CANCEL_DENY.equals(r.actionType())) {
                    event.setCanceled(true);
                    return;
                } else if (ACT_BONUS_DROP.equals(r.actionType())) {
                    ItemStack drop = AuthorEconomyManager.resolveStackFromText(r.actionParam());
                    if (!drop.isEmpty()) {
                        Block.popResource(sl, event.getPos(), drop);
                    }
                }
            } finally {
                IN_CAUSALITY.set(Boolean.FALSE);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onProjectileJoin(EntityJoinLevelEvent event) {
        if (IN_CAUSALITY.get() || event.isCanceled() || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        if (!(event.getEntity() instanceof Projectile proj)) {
            return;
        }
        List<CausalityRule> rules = AuthorManuscriptWorldData.get(sl.getServer()).getCausalityRules();
        if (rules.isEmpty()) {
            return;
        }
        Entity owner = proj.getOwner();
        for (CausalityRule r : rules) {
            if (!r.enabled() || !TRIG_PROJECTILE_LAUNCH.equals(r.triggerType())) {
                continue;
            }
            if (!matchesEntityFilter(r.targetFilter(), owner)) {
                continue;
            }
            if (ACT_CANCEL_DENY.equals(r.actionType())) {
                event.setCanceled(true);
                return;
            } else if (ACT_REPLACE_PROJECTILE.equals(r.actionType())) {
                ResourceLocation curKey = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(proj.getType());
                EntityType<?> replType = StoryDictionary.resolveEntityType(r.actionParam().isEmpty() ? "minecraft:egg" : r.actionParam());
                ResourceLocation replKey = replType != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(replType) : null;
                if (replType != null && (curKey == null || !curKey.equals(replKey))) {
                    IN_CAUSALITY.set(Boolean.TRUE);
                    try {
                        event.setCanceled(true);
                        Entity replacement = replType.create(sl);
                        if (replacement != null) {
                            replacement.moveTo(proj.getX(), proj.getY(), proj.getZ(), proj.getYRot(), proj.getXRot());
                            replacement.setDeltaMovement(proj.getDeltaMovement());
                            if (replacement instanceof Projectile rp) {
                                rp.setOwner(owner);
                            }
                            sl.addFreshEntity(replacement);
                        }
                    } finally {
                        IN_CAUSALITY.set(Boolean.FALSE);
                    }
                    return;
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (IN_CAUSALITY.get() || event.isCanceled() || !(event.getEntity().level() instanceof ServerLevel sl)) {
            return;
        }
        List<CausalityRule> rules = AuthorManuscriptWorldData.get(sl.getServer()).getCausalityRules();
        if (rules.isEmpty()) {
            return;
        }
        LivingEntity victim = event.getEntity();
        for (CausalityRule r : rules) {
            if (!r.enabled() || !TRIG_ENTITY_DEATH.equals(r.triggerType())) {
                continue;
            }
            if (!matchesEntityFilter(r.targetFilter(), victim)) {
                continue;
            }
            IN_CAUSALITY.set(Boolean.TRUE);
            try {
                if (ACT_CANCEL_DENY.equals(r.actionType())) {
                    event.setCanceled(true);
                    victim.setHealth(Math.max(2.0f, victim.getMaxHealth() * 0.5f));
                    return;
                } else if (ACT_BONUS_DROP.equals(r.actionType())) {
                    ItemStack drop = AuthorEconomyManager.resolveStackFromText(r.actionParam());
                    if (!drop.isEmpty()) {
                        sl.addFreshEntity(new ItemEntity(sl, victim.getX(), victim.getY() + 0.4, victim.getZ(), drop));
                    }
                } else if (ACT_KILL_HEAL.equals(r.actionType())) {
                    if (event.getSource().getEntity() instanceof LivingEntity killer && killer.isAlive()) {
                        float healAmt = Math.max(4.0f, killer.getMaxHealth() * 0.25f);
                        if (!r.actionParam().isEmpty()) {
                            try {
                                float parsed = Float.parseFloat(r.actionParam());
                                if (Float.isFinite(parsed) && parsed > 0.0f) {
                                    healAmt = Math.min(1000.0f, parsed);
                                }
                            } catch (NumberFormatException ignored) {
                            }
                        }
                        killer.heal(healAmt);
                        sl.sendParticles(ParticleTypes.HEART, killer.getX(), killer.getY() + 1.2, killer.getZ(),
                                8, 0.3, 0.3, 0.3, 0.02);
                    }
                } else if (ACT_MORPH_ENTITY.equals(r.actionType())) {
                    EntityType<?> targetType = StoryDictionary.resolveEntityType(r.actionParam());
                    if (targetType != null) {
                        Entity reborn = targetType.create(sl);
                        if (reborn != null) {
                            reborn.moveTo(victim.getX(), victim.getY(), victim.getZ(), victim.getYRot(), 0.0f);
                            sl.addFreshEntity(reborn);
                        }
                    }
                }
            } finally {
                IN_CAUSALITY.set(Boolean.FALSE);
            }
        }
    }

    public static boolean matchesEntityFilter(String filter, @javax.annotation.Nullable Entity entity) {
        if (filter == null || filter.isBlank() || "*".equals(filter.trim())) {
            return true;
        }
        if (entity == null) {
            return false;
        }
        String f = filter.trim();
        if ("hostile".equalsIgnoreCase(f) || "敌对".equals(f) || "怪物".equals(f)) {
            return AuthorWorldLawManager.isHostileEntity(entity);
        }
        if ("player".equalsIgnoreCase(f) || "玩家".equals(f)) {
            return entity instanceof Player;
        }
        ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        String fullId = key != null ? key.toString() : "";
        String ns = key != null ? key.getNamespace() : "";
        return AuthorEconomyManager.matchesTarget(f, fullId, ns, entity.getName().getString(), true);
    }
}
