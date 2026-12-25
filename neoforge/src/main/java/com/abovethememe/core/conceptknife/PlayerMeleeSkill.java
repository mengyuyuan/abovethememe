package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.util.EntityUtils;
import com.mojang.authlib.GameProfile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Player attack is a distinct action. EntityType.PLAYER cannot create a mob proxy. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class PlayerMeleeSkill {
    public static final String TYPE = "player_melee";
    public static final String KEY = TYPE + "|minecraft:player|玩家·徒手攻击";
    private static final String CUT = "active_skill:" + KEY;
    private static final String CONTACT = "abovethememe:melee_contact";
    private static final int MAX_EFFECTS = 4;
    private static final int MAX_PARAM = 208;
    private static final ThreadLocal<Contact> ACTIVE = new ThreadLocal<>();

    private PlayerMeleeSkill() {}

    public static void appendEntries(List<OpenTraitSeverScreenPacket.TraitEntry> entries, LivingEntity target,
                                     @Nullable ISeveredCapability cap) {
        if (!(target instanceof Player)) return;
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL,
                0, KEY, "[玩家普攻] 徒手攻击", "按 G 近身攻击 · 继承基础属性与实测命中效果",
                cap != null && cap.hasSeveredKey(CUT)));
    }

    private static final class Contact {
        final ServerPlayer attacker;
        final LivingEntity victim;
        final CombatItemCheck weapon;
        final List<MobEffectInstance> effects = new ArrayList<>();
        boolean landed;

        Contact(ServerPlayer attacker, LivingEntity victim) {
            this.attacker = attacker;
            this.weapon = CombatItemCheck.begin(attacker);
            this.victim = victim;
        }
    }

    public static ItemStack eventHand(LivingEntity owner, ItemStack held) {
        if (!(owner instanceof ServerPlayer)) return held;
        Contact contact = ACTIVE.get();
        return contact != null && contact.attacker == owner && contact.weapon != null
                ? contact.weapon.read(contact.attacker,held) : held;
    }

    /** Scope observations to this Player.attack invocation, never to a time window around the victim. */
    public static void observe(Player player, Entity target, Runnable original) {
        if (!(player instanceof ServerPlayer serverPlayer) || player instanceof MeleeProxy
                || DynamicModBehaviorSniffer.isConceptKnifeCastInProgress() || ConceptItemGrafting.isInItemPowerProxy()
                || ConceptKnifeDispatcher.isUsingConceptKnife(player)
                || player.getMainHandItem().getItem() instanceof AuthorBrushItem) {
            original.run();
            return;
        }
        LivingEntity victim = EntityUtils.unwrapLiving(target);
        if (victim == null || victim == player) {
            original.run();
            return;
        }
        Contact previous = ACTIVE.get();
        Contact contact = new Contact(serverPlayer, victim);
        ACTIVE.set(contact);
        try {
            original.run();
            if (contact.landed && !contact.effects.isEmpty()) remember(contact);
        } finally {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    /** Called after Forge left-click and item hooks, before vanilla resolves attack damage. */
    public static boolean disabled(Player actor) {
        Contact contact = ACTIVE.get();
        return contact != null && contact.attacker == actor
                && SeveredCapabilityProvider.get(actor).map(cap -> cap.hasSeveredKey(CUT)).orElse(false);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        Contact hit = ACTIVE.get();
        if (hit != null && event.getEntity() == hit.victim && event.getNewDamage() > 0
                && event.getSource().is(DamageTypes.PLAYER_ATTACK)
                && event.getSource().getDirectEntity() == hit.attacker && event.getSource().getEntity() == hit.attacker
                && !DynamicModBehaviorSniffer.isConceptKnifeCastInProgress()) hit.landed = true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onContactEffect(MobEffectEvent.Added event) {
        Contact hit = ACTIVE.get();
        if (hit == null || event.getEntity() != hit.victim || event.getEffectSource() != hit.attacker
                || DynamicModBehaviorSniffer.isConceptKnifeCastInProgress()) return;
        MobEffectInstance effect = event.getEffectInstance();
        if (effect == null || effect.getDuration() <= 0 || effect.getEffect().value().isInstantenous()
                || effect.getEffect().value().getCategory() != MobEffectCategory.HARMFUL) return;
        hit.effects.removeIf(old -> old.getEffect() == effect.getEffect());
        if (hit.effects.size() < MAX_EFFECTS) hit.effects.add(new MobEffectInstance(effect));
    }

    private static void remember(Contact hit) {
        ListTag list = new ListTag();
        for (MobEffectInstance effect : hit.effects) {
            ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value());
            MobEffectInstance actual = hit.victim.getEffect(effect.getEffect());
            if (id == null || actual == null || actual.getAmplifier() != effect.getAmplifier()
                    || actual.getDuration() != effect.getDuration()) continue;
            CompoundTag row = new CompoundTag();
            row.putString("id", id.toString());
            row.putInt("ticks", Math.min(6000, effect.getDuration()));
            row.putInt("amp", Math.max(0, Math.min(255, effect.getAmplifier())));
            list.add(row);
        }
        if (!list.isEmpty()) hit.attacker.getPersistentData().put(CONTACT, list);
    }

    private static double base(Player player, Attribute type) {
        var attr = player.getAttribute(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(type));
        return attr == null ? type.getDefaultValue() : type.sanitizeValue(attr.getBaseValue());
    }

    /** Only the stable menu key is accepted. All numeric fields and effects come from the source server. */
    static String freeze(LivingEntity target, ISeveredCapability cap, String key) {
        if (!(target instanceof ServerPlayer player) || !KEY.equals(key) || cap.hasSeveredKey(CUT)) return "";
        String params = "minecraft:player;" + base(player, Attributes.ATTACK_DAMAGE.value())
                + ";" + base(player, Attributes.ATTACK_KNOCKBACK.value()) + ";" + base(player, Attributes.ATTACK_SPEED.value())
                + ";" + base(player, net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE.value());
        ListTag effects = player.getPersistentData().getList(CONTACT, Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(MAX_EFFECTS, effects.size()); i++) {
            CompoundTag row = effects.getCompound(i);
            String id = row.getString("id");
            if (cap.hasSeveredKey(KnifeCombatMemory.EFFECT_PREFIX + id)) continue;
            String token = ";" + id + "," + row.getInt("ticks") + "," + row.getInt("amp");
            if (params.length() + token.length() <= MAX_PARAM) params += token;
        }
        return TYPE + "|" + params + "|玩家·徒手攻击";
    }

    private static final class MeleeProxy extends FakePlayer {
        // A fixed synthetic identity bounds vanilla's stat and advancement caches. Entity state is always fresh.
        private static final UUID PROFILE = UUID.nameUUIDFromBytes("abovethememe:melee".getBytes(StandardCharsets.UTF_8));
        private final UUID permittedTarget;

        MeleeProxy(ServerLevel level, LivingEntity caster, LivingEntity victim) {
            super(level, new GameProfile(PROFILE, "ATMMelee"));
            permittedTarget = victim instanceof Player ? victim.getUUID() : null;
            getInventory().clearContent();
            moveTo(caster.getX(), caster.getEyeY() - getEyeHeight(), caster.getZ(), caster.getYRot(), caster.getXRot());
            attackStrengthTicker = 20000;
        }

        void attribute(Attribute type, double value) {
            var attr = getAttribute(com.abovethememe.port.Port.attribute(type));
            if (attr != null) {
                attr.removeModifiers();
                attr.setBaseValue(type.sanitizeValue(value));
            }
        }

        @Override public boolean canHarmPlayer(Player other) {
            return permittedTarget != null && permittedTarget.equals(other.getUUID());
        }
    }

    private static boolean permitted(ServerLevel level, LivingEntity caster, @Nullable LivingEntity victim) {
        if (!LivingSkillActivation.validTarget(level, caster, victim) || caster.isAlliedTo(victim)
                || !caster.hasLineOfSight(victim)) return false;
        if (!(victim instanceof Player player)) return true;
        if (!level.getServer().isPvpAllowed()) return false;
        if (caster instanceof ServerPlayer actor) return actor.canHarmPlayer(player);
        UUID owner = LivingSkillActivation.ownerOf(caster);
        if (owner == null) return caster instanceof Mob && caster.isAddedToLevel();
        var actor = level.getServer().getPlayerList().getPlayer(owner);
        return actor != null && actor.canHarmPlayer(player);
    }

    public static boolean cast(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target, String param) {
        if (param == null || param.length() > MAX_PARAM || caster == null || caster.level() != level
                || !caster.isAlive() || caster instanceof MeleeProxy || !permitted(level, caster, target)) return false;
        String[] fields = param.split(";", -1);
        if (fields.length < 5 || fields.length > 5 + MAX_EFFECTS || !"minecraft:player".equals(fields[0])) return false;
        double[] base = new double[4];
        List<MobEffectInstance> effects = new ArrayList<>();
        try {
            for (int i = 0; i < base.length; i++) {
                base[i] = Double.parseDouble(fields[i + 1]);
                if (!Double.isFinite(base[i]) || base[i] < 0) return false;
            }
            if (base[0] == 0 || base[3] == 0 || target.getBoundingBox().distanceToSqr(caster.getEyePosition()) > base[3] * base[3]) {
                return false;
            }
            for (int i = 5; i < fields.length; i++) {
                String[] row = fields[i].split(",", -1);
                if (row.length != 3) return false;
                ResourceLocation id = ResourceLocation.tryParse(row[0]);
                MobEffect effect = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id);
                if (effect == null || effect.getCategory() != MobEffectCategory.HARMFUL || effect.isInstantenous()) continue;
                int duration = Integer.parseInt(row[1]), amplifier = Integer.parseInt(row[2]);
                if (duration < 1 || duration > 6000 || amplifier < 0 || amplifier > 255) return false;
                effects.add(new MobEffectInstance(com.abovethememe.port.Port.effect(effect), duration, amplifier));
            }
        } catch (NumberFormatException invalid) {
            return false;
        }
        MeleeProxy proxy = new MeleeProxy(level, caster, target);
        try {
            proxy.attribute(Attributes.ATTACK_DAMAGE.value(), base[0]);
            proxy.attribute(Attributes.ATTACK_KNOCKBACK.value(), base[1]);
            proxy.attribute(Attributes.ATTACK_SPEED.value(), base[2]);
            proxy.attribute(net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE.value(), base[3]);
            if (!proxy.canInteractWithEntity(target, 0)) return false;
            float before = target.getHealth() + target.getAbsorptionAmount();
            proxy.attack(target);
            if (target.getHealth() + target.getAbsorptionAmount() >= before) return false;
            target.setLastHurtByMob(caster);
            if (caster instanceof Player player) target.setLastHurtByPlayer(player);
            if (target.isAlive()) for (MobEffectInstance effect : effects) target.addEffect(effect, caster);
            return true;
        } finally {
            proxy.getInventory().clearContent();
            proxy.discard();
        }
    }
}
