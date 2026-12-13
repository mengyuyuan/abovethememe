package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.AnimalArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Species-specific equipment has a native slot on the mount. Other recipients borrow its armor
 * contribution without writing an incompatible inventory, texture or mount-only AI to the wearer. */
record MountProfile(String family,Part part) {
    enum Part {
        HEAD("头甲"), NECK("颈甲"), BODY("身甲"), TAIL("尾甲");
        final String label;
        Part(String label) { this.label=label; }
    }
    private static final Map<Item,MountProfile> KNOWN=new ConcurrentHashMap<>();
    private static final Map<Item,Double> VALUES=new ConcurrentHashMap<>();
    private static final MountProfile HORSE=new MountProfile("horse",Part.BODY);
    private static final MountProfile NONE=new MountProfile("",Part.BODY);

    static MountProfile of(Item item) {
        if (item instanceof AnimalArmorItem) return HORSE;
        if (item==null) return null;
        var profile=KNOWN.computeIfAbsent(item,MountProfile::identify);
        return profile==NONE ? null : profile;
    }
    private static MountProfile identify(Item item) {
        try {
            for (Class<?> c=item.getClass();c!=null && c!=Item.class;c=c.getSuperclass()) {
                if (c.getName().equals("com.github.alexthe666.iceandfire.item.ItemDragonArmor")) {
                    int slot=c.getField("dragonSlot").getInt(item);
                    return slot>=0 && slot<4 ? new MountProfile("dragon",Part.values()[slot]) : NONE;
                }
            }
            var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
            if (id!=null && "iceandfire".equals(id.getNamespace()) && id.getPath().endsWith("_hippogryph_armor")) {
                var type=Class.forName("com.github.alexthe666.iceandfire.entity.EntityHippogryph");
                if ((int)type.getMethod("getIntFromArmor",ItemStack.class).invoke(null,new ItemStack(item))>0)
                    return new MountProfile("hippogryph",Part.BODY);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            AboveTheMemeMod.LOGGER.warn("Could not identify mount equipment {}",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item),e);
        }
        return NONE;
    }

    static boolean nativeSlot(LivingEntity owner,EquipmentSlot slot) {
        if (owner instanceof net.minecraft.world.entity.animal.horse.Horse) return slot==EquipmentSlot.CHEST;
        for (Class<?> c=owner.getClass();c!=null && c!=LivingEntity.class;c=c.getSuperclass())
            if (c.getName().equals("com.github.alexthe666.iceandfire.entity.EntityDragonBase")) return true;
        return false;
    }

    boolean occupied(LivingEntity owner) {
        if (owner instanceof net.minecraft.world.entity.animal.horse.Horse horse)
            return part==Part.BODY && horse.isBodyArmorItem(horse.getBodyArmorItem());
        if (nativeSlot(owner,EquipmentSlot.CHEST)) {
            var slot=switch (part) {
                case HEAD -> EquipmentSlot.HEAD;
                case NECK -> EquipmentSlot.CHEST;
                case BODY -> EquipmentSlot.LEGS;
                case TAIL -> EquipmentSlot.FEET;
            };
            var equipped=of(MountArmor.effective(owner.getItemBySlot(slot)).getItem());
            return equipped!=null && equipped.family.equals("dragon");
        }
        if (part==Part.BODY && owner.getClass().getName().equals("com.github.alexthe666.iceandfire.entity.EntityHippogryph")) {
            try {
                return (int)owner.getClass().getMethod("getArmor").invoke(owner)>0;
            } catch (ReflectiveOperationException | LinkageError ignored) { return false; }
        }
        return false;
    }

    String title() {
        return switch (family) {
            case "dragon" -> "龙甲 · "+part.label;
            case "hippogryph" -> "骏鹰甲";
            default -> "马铠";
        };
    }

    double defense(ServerLevel level,ItemStack stack) {
        if (stack.getItem() instanceof AnimalArmorItem armor) {
            double base=0, multiplyBase=0, total=1;
            for (var mod : StackData.getAttributeModifiers(stack, EquipmentSlot.BODY).get(Attributes.ARMOR.value())) {
                if (mod.operation()==AttributeModifier.Operation.ADD_VALUE) base+=mod.amount();
                else if (mod.operation()==AttributeModifier.Operation.ADD_MULTIPLIED_BASE) multiplyBase+=mod.amount();
                else total*=1+mod.amount();
            }
            return base*(1+multiplyBase)*total;
        }
        return VALUES.computeIfAbsent(stack.getItem(),item->measure(level,item));
    }

    // The native dragon baseline is age dependent. Measure only the increment of the given part,
    // once per item. The probe is never spawned, tracked, saved or ticked.
    private double measure(ServerLevel level,Item item) {
        boolean dragon=family.equals("dragon");
        String kind=dragon ? "fire_dragon" : "hippogryph";
        try {
            var type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.tryParse("iceandfire:"+kind)).orElse(null);
            if (type==null || !(type.create(level) instanceof LivingEntity probe)) return 0;
            Class<?> cls=probe.getClass();
            if (dragon) {
                var base=Class.forName("com.github.alexthe666.iceandfire.entity.EntityDragonBase");
                var inv=(Container)base.getField("dragonInventory").get(probe);
                var calculate=base.getDeclaredMethod("calculateArmorModifier");
                calculate.setAccessible(true);
                double before=(double)calculate.invoke(probe);
                inv.setItem(1+part.ordinal(),new ItemStack(item));
                return (double)calculate.invoke(probe)-before;
            }
            int value=(int) cls.getMethod("getIntFromArmor",ItemStack.class).invoke(null,new ItemStack(item));
            var equip=cls.getMethod("setArmor",int.class);
            equip.invoke(probe,0);
            double before=probe.getAttributeBaseValue(Attributes.ARMOR);
            equip.invoke(probe,value);
            return probe.getAttributeBaseValue(Attributes.ARMOR)-before;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            AboveTheMemeMod.LOGGER.warn("Cannot read native armor contribution of {}",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item),e);
            return 0;
        }
    }
}
