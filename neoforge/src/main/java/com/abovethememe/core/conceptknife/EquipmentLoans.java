package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.EnchantmentLoanPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.item.JsonTraitPaperItem.*;

/** A block lends its papers while touched. No item or persistent entity attributes are rewritten. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class EquipmentLoans {
    private EquipmentLoans() {}
    private record Boost(Attribute attribute, double amount, AttributeModifier.Operation operation) {}
    private record ClientState(ResourceLocation dimension, Map<Enchantment,Integer> enchantments) {}
    private static final Map<LivingEntity,Map<UUID,Boost>> APPLIED = new WeakHashMap<>();
    private static final Map<ServerPlayer,ClientState> SENT = new WeakHashMap<>();
    private static final Map<LivingEntity,ClientState> CLIENT = new WeakHashMap<>();

    public static boolean kind(String kind) {
        return KIND_ITEM_ENCH.equals(kind) || KIND_ITEM_ATTR.equals(kind) || KIND_MOD_ATTR.equals(kind);
    }

    static boolean passive(CompoundTag tag) { return tag != null && kind(tag.getString(TAG_PAPER_KIND)); }

    static boolean supports(CompoundTag tag) {
        return KIND_ITEM_ENCH.equals(tag.getString(TAG_PAPER_KIND)) ? ItemEnchantments.resolve(tag) != null
                : boost(tag) != null;
    }

    static CompoundTag sanitize(CompoundTag tag) {
        if (KIND_ITEM_ENCH.equals(tag.getString(TAG_PAPER_KIND))) return ItemEnchantments.sanitize(tag);
        CompoundTag result = new CompoundTag();
        String id = tag.getString(TAG_KEY_ID);
        if (!passive(tag) || id.length()>256 || ResourceLocation.tryParse(id)==null
                || !tag.contains(TAG_MOD_VALUE,Tag.TAG_ANY_NUMERIC) || !Double.isFinite(tag.getDouble(TAG_MOD_VALUE))
                || tag.getInt(TAG_ITEM_OP)<0 || tag.getInt(TAG_ITEM_OP)>2) return result;
        for (String field : List.of(TAG_PAPER_KIND,TAG_KEY_ID,TAG_ITEM_SLOT,TAG_DISPLAY_LABEL,TAG_SOURCE_NAME)) {
            if (tag.contains(field,Tag.TAG_STRING)) {
                var value = tag.getString(field);
                result.putString(field,value.substring(0,Math.min(256,value.length())));
            }
        }
        result.putDouble(TAG_MOD_VALUE,tag.getDouble(TAG_MOD_VALUE));
        if (tag.contains(TAG_ITEM_OP)) result.putInt(TAG_ITEM_OP,tag.getInt(TAG_ITEM_OP));
        return result;
    }

    static boolean same(CompoundTag a, CompoundTag b) {
        if (!passive(a) || !passive(b)) return false;
        String enchant = a.getString(TAG_ITEM_ENCH_ID);
        if (!enchant.isEmpty()) return enchant.equals(b.getString(TAG_ITEM_ENCH_ID));
        return a.getString(TAG_KEY_ID).equals(b.getString(TAG_KEY_ID)) && a.getInt(TAG_ITEM_OP)==b.getInt(TAG_ITEM_OP)
                && a.getDouble(TAG_MOD_VALUE)==b.getDouble(TAG_MOD_VALUE);
    }

    static String label(CompoundTag tag) {
        if (KIND_ITEM_ENCH.equals(tag.getString(TAG_PAPER_KIND))) {
            var enchant = ItemEnchantments.resolve(tag);
            return "[方块附魔] " + (enchant == null ? tag.getString(TAG_ITEM_ENCH_ID)
                    : net.minecraft.world.item.enchantment.Enchantment.getFullname(com.abovethememe.port.Port.enchantments().wrapAsHolder(enchant), tag.getInt(TAG_ITEM_ENCH_LVL)).getString());
        }
        var attr = boost(tag);
        String name = tag.getString(TAG_DISPLAY_LABEL);
        if (name.isEmpty() && attr != null) name = net.minecraft.network.chat.Component.translatable(
                attr.attribute.getDescriptionId()).getString();
        if (name.isEmpty()) name = tag.getString(TAG_KEY_ID);
        String amount = tag.getInt(TAG_ITEM_OP)==0
                ? String.format(java.util.Locale.ROOT,"%+.3f",tag.getDouble(TAG_MOD_VALUE))
                : String.format(java.util.Locale.ROOT,"%+.2f%%",100 * tag.getDouble(TAG_MOD_VALUE));
        return "[方块属性] " + name + " " + amount;
    }

    @Nullable private static Boost boost(CompoundTag tag) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(TAG_KEY_ID));
        var attribute = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.get(id);
        double value = tag.getDouble(TAG_MOD_VALUE);
        int op = tag.getInt(TAG_ITEM_OP);
        if (attribute==null || !Double.isFinite(value) || value==0 || op<0 || op>2) return null;
        return new Boost(attribute,value,AttributeModifier.Operation.BY_ID.apply(op));
    }

    static final class View {
        Map<Enchantment,Integer> enchants;
        Map<UUID,Boost> attributes;
        final boolean includeAttributes;

        View(LivingEntity target, boolean includeAttributes) {
            this.includeAttributes = includeAttributes;
            enchants = LivingEnchantments.active(target);
        }

        private boolean mutable;

        void add(UUID id, CompoundTag tag) {
            if (KIND_ITEM_ENCH.equals(tag.getString(TAG_PAPER_KIND))) {
                Enchantment enchant = ItemEnchantments.resolve(tag);
                if (enchant == null) return;
                if (!mutable) {
                    enchants = new LinkedHashMap<>(enchants);
                    mutable = true;
                }
                enchants.merge(enchant,Math.min(255,tag.getInt(TAG_ITEM_ENCH_LVL)),Math::max);
            } else if (includeAttributes) {
                Boost attr = boost(tag);
                if (attr != null) {
                    if (attributes == null) attributes = new HashMap<>();
                    attributes.put(id,attr);
                }
            }
        }
    }

    private static View view(ServerLevel level, LivingEntity who, boolean attrs) {
        View view = new View(who,attrs);
        if (!who.isAlive() || who.isSpectator() || who.isRemoved()) return view;
        if (hasAnyGraftInLevel(level,GRAFT_ABILITY)) {
            BlockPos pos = who.blockPosition();
            BlockPos below = BlockPos.containing(who.getX(),who.getY()-.04,who.getZ());
            BlockSkillGrafts.borrow(level,pos,view);
            if (!pos.equals(below)) BlockSkillGrafts.borrow(level,below,view);
        }
        if (who.isPassenger()) EntitySkillGrafts.borrow(who.getVehicle(),view);
        return view;
    }

    public static Map<Enchantment,Integer> active(@Nullable LivingEntity target) {
        if (target == null || target.level() == null) return Map.of();
        if (target.level() instanceof ServerLevel level) {
            if (level.getServer()==null || !level.getServer().isSameThread()) return Map.of();
            return view(level,target,false).enchants;
        }
        if (!target.level().isClientSide) return Map.of();
        synchronized (CLIENT) {
            var state = CLIENT.get(target);
            return state != null && state.dimension.equals(target.level().dimension().location())
                    ? state.enchantments : Map.of();
        }
    }

    public static void receive(LivingEntity target, Map<Enchantment,Integer> enchants) {
        if (!target.level().isClientSide) return;
        synchronized (CLIENT) {
            if (enchants.isEmpty()) CLIENT.remove(target);
            else CLIENT.put(target,new ClientState(target.level().dimension().location(),Map.copyOf(enchants)));
        }
    }

    private static void reconcile(LivingEntity entity, @Nullable Map<UUID,Boost> wanted) {
        Map<UUID,Boost> old = APPLIED.get(entity);
        if (old == null && wanted == null) return;
        if (old != null) {
            for (var entry : old.entrySet()) {
                if (wanted != null && entry.getValue().equals(wanted.get(entry.getKey()))) continue;
                var instance = entity.getAttribute(com.abovethememe.port.Port.attribute(entry.getValue().attribute));
                if (instance != null) Port.removeModifier(instance, entry.getKey());
            }
        }
        if (wanted==null) {
            APPLIED.remove(entity);
        } else {
            for (var it = wanted.entrySet().iterator(); it.hasNext();) {
                var entry = it.next();
                var boost = entry.getValue();
                var instance = entity.getAttribute(com.abovethememe.port.Port.attribute(boost.attribute));
                if (instance==null) { it.remove(); continue; }
                if (Port.getModifier(instance, entry.getKey())!=null) {
                    if (old==null || !boost.equals(old.get(entry.getKey()))) it.remove();
                    continue;
                }
                instance.addTransientModifier(Port.modifier(entry.getKey(),"Above the Meme block loan",
                        boost.amount,boost.operation));
            }
            if (wanted.isEmpty()) APPLIED.remove(entity);
            else APPLIED.put(entity,wanted);
        }
        if (entity.getHealth()>entity.getMaxHealth()) entity.setHealth(entity.getMaxHealth());
    }

    static void changed(ServerLevel level, BlockPos pos) {
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,new AABB(pos).inflate(.1)))
            refresh(entity);
    }

    private static void refresh(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        if (!(entity instanceof ServerPlayer) && !hasAnyGraftInLevel(level,GRAFT_ABILITY)
                && !entity.isPassenger() && !APPLIED.containsKey(entity)) return;
        View current = view(level,entity,true);
        reconcile(entity,current.attributes);
        if (entity instanceof ServerPlayer player) {
            ClientState previous = SENT.get(player);
            if (previous==null && current.enchants.isEmpty()) return;
            var dim = level.dimension().location();
            if (previous!=null && previous.dimension.equals(dim) && previous.enchantments.equals(current.enchants)) return;
            if (current.enchants.isEmpty()) SENT.remove(player);
            else SENT.put(player,new ClientState(dim,Map.copyOf(current.enchants)));
            ModNetwork.sendToPlayer(player,new EnchantmentLoanPacket(player.getId(),dim,current.enchants));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void tick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return; refresh(Port.living(event)); }

    @SubscribeEvent
    public static void left(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (event.getLevel().isClientSide) {
            synchronized (CLIENT) { CLIENT.remove(entity); }
        } else {
            reconcile(entity,null);
            if (entity instanceof ServerPlayer player) SENT.remove(player);
        }
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SENT.remove(player);
    }
}
