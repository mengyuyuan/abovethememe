package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.BorrowedArmorPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.nio.charset.StandardCharsets;
import java.util.*;

import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;

/** Four natural slots. Never put a proxy in the player's inventory. A virtual
 * slot is observable by mod damage and effect checks only while Forge posts the event. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class ArmorInheritance {
    private static final EquipmentSlot[] BODY = { EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET };
    private static final EquipmentSlot[] CARRIERS = { EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET };
    private static final ThreadLocal<ArmorInheritance> VIEW = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<>();
    private record Stat(Attribute type, double amount, AttributeModifier.Operation operation) {}
    private static final Map<LivingEntity,Map<UUID,Stat>> APPLIED = new WeakHashMap<>();
    private static final Map<LivingEntity,BorrowedArmorPacket> SENT = new WeakHashMap<>();
    private record Bound(CompoundTag tag, ItemStack source, Runnable dirty, Runnable broken) {}
    private final EnumMap<EquipmentSlot,Bound> slots = new EnumMap<>(EquipmentSlot.class);
    private static final UUID MOUNT_ID=UUID.nameUUIDFromBytes("abovethememe:mount_armor".getBytes(StandardCharsets.UTF_8));
    private int mountParts;
    private double mountArmor;
    private final LivingEntity owner;
    private ArmorInheritance(LivingEntity owner) { this.owner=owner; }

    void offer(CompoundTag tag,Runnable dirty,Runnable broken) {
        var item=ArmorShell.item(tag);
        if (item==null) return;
        var slot=item.getEquipmentSlot();
        if (slots.containsKey(slot) || !owner.getItemBySlot(slot).isEmpty()) return;
        var source=ArmorShell.proxy(tag);
        if (!source.isEmpty()) slots.put(slot,new Bound(tag,source,dirty,broken));
    }

    void offerMount(CompoundTag tag) {
        var stack=MountArmor.proxy(tag);
        if (stack.isEmpty()) return;
        var profile=MountProfile.of(stack.getItem());
        if (profile==null || !(owner.level() instanceof ServerLevel level)) return;
        int bit=1<<profile.part().ordinal();
        if ((mountParts&bit)!=0 || profile.occupied(owner)) return;
        double defense=profile.defense(level,stack);
        if (Double.isNaN(defense)) return;
        mountParts|=bit;
        mountArmor+=Double.isFinite(defense) ? defense : net.minecraft.world.entity.ai.attributes.Attributes.ARMOR.value().sanitizeValue(defense);
    }

    private void equipped(ItemStack host,EquipmentSlot slot) {
        if (!InheritanceEngine.tagged(host)) return;
        var rows=ConceptItemGrafting.getGraftedTraitsTag(host);
        for (int i=0;i<Math.min(rows.size(),64);i++) {
            var row=rows.getCompound(i);
            if (row.getString("keyId").startsWith(MountArmor.KEY) && MountArmor.matches(row)) {
                // Every native horse and dragon armor slot is also mirrored by getItemBySlot.
                // Their own logic already awards that piece's defense.
                if (slot==null || !slot.isArmor() || !MountProfile.nativeSlot(owner,slot))
                    offerMount(row.getCompound("paperTag"));
                continue;
            }
            if (!row.getString("keyId").startsWith(ArmorShell.KEY) || !ArmorShell.matches(row)) continue;
            offer(row.getCompound("paperTag"),() -> {},() -> ConceptItemGrafting.discardConsumedPower(host,row));
        }
    }

    private void find(ServerLevel level) {
        if (!owner.isAlive() || owner.isRemoved() || owner.isSpectator()) return;
        for (var slot : CARRIERS) equipped(owner.getItemBySlot(slot),slot);
        if (CurioApiBridge.available() && owner instanceof ServerPlayer)
            for (var extra : CurioQueries.equipped(owner)) equipped(extra,null);
        if (owner.getPersistentData().contains(MountArmor.LEARNED)) {
            var learned=MountArmor.learned(owner);
            for (int i=0;i<Math.min(4,learned.size());i++) offerMount(learned.getCompound(i));
        }
        if (owner.getPersistentData().contains(ArmorShell.LEARNED)) {
            var learned=ArmorShell.learned(owner);
            for (int i=0;i<Math.min(4,learned.size());i++) {
                var tag=learned.getCompound(i);
                offer(tag,() -> {},() -> ArmorShell.remove(owner,tag));
            }
        }
        if (hasAnyGraftInLevel(level,GRAFT_ABILITY)) {
            var feet=owner.blockPosition();
            var floor=BlockPos.containing(owner.getX(),owner.getY()-.04,owner.getZ());
            BlockSkillGrafts.armors(level,feet,this);
            if (!feet.equals(floor)) BlockSkillGrafts.armors(level,floor,this);
        }
        if (owner.isPassenger()) EntitySkillGrafts.armors(owner.getVehicle(),this);
    }

    private void apply() {
        var old=APPLIED.get(owner);
        if (slots.isEmpty() && old==null && mountArmor==0) return;
        Map<UUID,Stat> desired=new HashMap<>();
        if (Double.isFinite(mountArmor) && mountArmor!=0) desired.put(MOUNT_ID,new Stat(
                net.minecraft.world.entity.ai.attributes.Attributes.ARMOR.value(),mountArmor,AttributeModifier.Operation.ADD_VALUE));
        for (var entry : slots.entrySet()) {
            var slot=entry.getKey();
            var source=entry.getValue().source;
            int i=0;
            for (var modifier : StackData.getAttributeModifiers(source, slot).entries()) {
                var attribute=modifier.getKey();
                var value=modifier.getValue();
                // A few native armor materials intentionally return +Infinity.
                // Use the game's own bounded attribute result for these sources.
                // Never propagate NaN or nonfinite effective values to the wearer.
                double raw=value.amount();
                if (Double.isNaN(raw) || raw==0) continue;
                double amount=Double.isFinite(raw) ? raw : attribute.sanitizeValue(raw);
                if (!Double.isFinite(amount) || amount==0) continue;
                String name="abovethememe:armor/"+slot.getName()+"/"+net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.getKey(attribute)+"/"+(i++);
                var uuid=UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
                desired.put(uuid,new Stat(attribute,amount,value.operation()));
            }
        }
        if (old!=null) old.forEach((id,stat) -> {
            if (stat.equals(desired.get(id))) return;
            var instance=owner.getAttribute(com.abovethememe.port.Port.attribute(stat.type));
            if (instance!=null) Port.removeModifier(instance, id);
        });
        for (var iter=desired.entrySet().iterator();iter.hasNext();) {
            var entry=iter.next();
            var stat=entry.getValue();
            var id=entry.getKey();
            var instance=owner.getAttribute(com.abovethememe.port.Port.attribute(stat.type));
            if (instance==null) { iter.remove(); continue; }
            if (Port.getModifier(instance, id)!=null) {
                if (old==null || !stat.equals(old.get(id))) iter.remove();
                continue;
            }
            instance.addTransientModifier(Port.modifier(id,"Above the Meme borrowed armor",stat.amount,stat.operation));
        }
        if (desired.isEmpty()) APPLIED.remove(owner); else APPLIED.put(owner,desired);
        if (owner.getHealth()>owner.getMaxHealth()) owner.setHealth(owner.getMaxHealth());
    }

    private void sync() {
        if (owner instanceof FakePlayer || owner.isRemoved()) return;
        var previous=SENT.get(owner);
        if (previous==null && slots.isEmpty()) return;
        var worn=new ArrayList<ItemStack>(4);
        for (var slot : BODY) {
            var selected=slots.get(slot);
            worn.add(selected==null ? ItemStack.EMPTY : selected.source);
        }
        // The packet captures only registry names, dye and trim. Compare these
        // public values so a durability change does not resend a full outfit.
        var packet=new BorrowedArmorPacket(owner,worn);
        if (packet.matches(previous)) return;
        if (packet.empty()) SENT.remove(owner); else SENT.put(owner,packet);
        ModNetwork.sendToTracking(owner,packet);
    }

    private static ArmorInheritance select(LivingEntity owner,boolean update) {
        if (BUSY.get()!=null || !(owner.level() instanceof ServerLevel level)
                || !level.getServer().isSameThread()) return null;
        BUSY.set(Boolean.TRUE);
        try {
            var result=new ArmorInheritance(owner);
            result.find(level);
            if (update) { result.apply(); result.sync(); }
            return result;
        } finally { BUSY.remove(); }
    }

    public static void refresh(LivingEntity entity) { select(entity,true); }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void tick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        var owner=Port.living(event);
        if (owner.level() instanceof ServerLevel) refresh(owner);
    }
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof LivingEntity target && event.getEntity() instanceof ServerPlayer player) {
            var worn=SENT.get(target);
            if (worn!=null) ModNetwork.sendToPlayer(player,worn);
        }
    }
    @SubscribeEvent public static void left(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof LivingEntity owner) || !(event.getLevel() instanceof ServerLevel)) return;
        SENT.remove(owner);
        if (APPLIED.containsKey(owner)) new ArmorInheritance(owner).apply();
    }

    /** Scoped to Forge's damage post, including nested thorns calls. */
    public static boolean event(LivingEntity entity,java.util.function.BooleanSupplier post) {
        if (!(entity.level() instanceof ServerLevel) || BUSY.get()!=null) return post.getAsBoolean();
        var previous=VIEW.get();
        VIEW.remove();
        try {
            var view=select(entity,true);
            if (view!=null) VIEW.set(view);
            return post.getAsBoolean();
        } finally {
            if (previous==null) VIEW.remove(); else VIEW.set(previous);
        }
    }

    public static ItemStack read(LivingEntity who,EquipmentSlot slot,ItemStack actual) {
        if (slot.getType()!=EquipmentSlot.Type.HUMANOID_ARMOR) return actual;
        var scope=VIEW.get();
        if (scope==null || scope.owner!=who || BUSY.get()!=null) return actual;
        if (!actual.isEmpty()) return ArmorShell.disabled(actual,slot)? ItemStack.EMPTY : actual;
        var selected=scope.slots.get(slot);
        return selected==null?actual:selected.source;
    }

    /** Called after vanilla calculated protection, once per non-bypassing hit.
     * Use each original item's own damageItem callback, preserving ForgeCaps. */
    public static float absorb(LivingEntity owner, DamageSource source, float amount, java.util.function.Supplier<Float> vanilla) {
        if (!(amount>0) || source.is(DamageTypeTags.BYPASSES_ARMOR)
                || !(owner.level() instanceof ServerLevel) || BUSY.get()!=null) return vanilla.get();
        // Snapshot before the real armor loses its final point. A replacement
        // must not pay for a hit that was taken by the physical piece.
        var view=select(owner,true);
        float result=vanilla.get();
        if (view!=null && !view.slots.isEmpty()) view.damage(source,amount);
        return result;
    }

    private void damage(DamageSource source, float amount) {
        boolean changed=false;
        BUSY.set(Boolean.TRUE);
        try {
            for (var entry : slots.entrySet()) {
                var bound=entry.getValue();
                var stack=bound.source;
                if (!stack.isDamageableItem() || source.is(DamageTypeTags.IS_FIRE) && stack.has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT)) continue;
                var before=StackData.serializeNBT(stack);
                stack.hurtAndBreak(Math.max(1,(int)(amount/4)),owner, entry.getKey());
                if (stack.isEmpty() || !stack.is(ArmorShell.item(bound.tag))) {
                    bound.broken.run();
                    changed=true;
                    continue;
                }
                var after=StackData.serializeNBT(stack);
                if (after.equals(before)) continue;
                var nbt=after.getCompound("tag");
                var caps=after.getCompound("ForgeCaps");
                if (!ItemPowerActivation.portable(nbt) || !ItemPowerActivation.portable(caps)) {
                    bound.broken.run();
                } else {
                    if (!nbt.isEmpty()) bound.tag.put(TAG_SOURCE_ITEM_NBT,nbt.copy());
                    else bound.tag.remove(TAG_SOURCE_ITEM_NBT);
                    if (!caps.isEmpty()) bound.tag.put("source_item_caps",caps.copy());
                    else bound.tag.remove("source_item_caps");
                    bound.dirty.run();
                }
                changed=true;
            }
        } finally {
            BUSY.remove();
            if (changed) refresh(owner);
        }
    }
}
