package com.abovethememe.core.authorbrush;

import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.level.block.entity.BlockEntity;

import com.abovethememe.port.Port;
import com.abovethememe.port.StackData;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class QuillPort {
    private QuillPort() {}
    static CompoundTag stackData(ItemStack st) {
        var raw=StackData.serializeNBT(st);
        // A component patch omits values inherited from the item prototype. Include the
        // mod's scalar defaults in the inspection snapshot without mutating the stack.
        var components=raw.get("components") instanceof CompoundTag tag?tag:new CompoundTag();
        for (var type:st.getComponents().keySet()) {
            var id=BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
            if (id==null || !SceneCompat.external(id.getNamespace()) || components.contains(id.toString())) continue;
            try { includeDefault(st,type,components,id.toString()); }
            catch (RuntimeException | LinkageError ignored) {
                // An optional codec may require a world-specific context.
            }
        }
        if (!components.isEmpty()) raw.put("components",components);
        return raw;
    }
    private static <T> void includeDefault(ItemStack stack,DataComponentType<T> type,CompoundTag dest,String name) {
        var value=stack.get(type);
        var codec=type.codec();
        if (value==null || codec==null) return;
        var ops=Port.registries().createSerializationContext(NbtOps.INSTANCE);
        var encoded=codec.encodeStart(ops,value).result().orElse(null);
        if (encoded instanceof NumericTag || encoded instanceof CompoundTag) dest.put(name,encoded);
    }
    static ItemStack stackFrom(ItemStack copy,CompoundTag tag) {
        var decoded=StackData.load(tag);
        if (!decoded.is(copy.getItem()) || decoded.getCount()!=copy.getCount()) return ItemStack.EMPTY;
        // Keep transient components and loader attachments which have no disk codec.
        copy.applyComponents(decoded.getComponents());
        return copy;
    }
    static CompoundTag machineData(BlockEntity be) {
        return com.abovethememe.photo.PhotoPort.save(be);
    }
    static void loadMachine(BlockEntity be,CompoundTag tag) {
        Port.load(be,tag);
    }
    static IEnergyStorage battery(ItemStack st) {
        return java.util.Optional.ofNullable(st.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.ITEM)).orElse(null);
    }
    static IEnergyStorage battery(BlockEntity be,Direction side) {
        return Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,side).orElse(null);
    }
    static IItemHandler slots(BlockEntity be,Direction side) {
        return Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,side).orElse(null);
    }
    static IFluidHandler tanks(BlockEntity be,Direction side) {
        return Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,side).orElse(null);
    }
    static FluidStack portion(FluidStack sample,Fluid type,int amount) {
        if (!sample.isEmpty() && sample.getFluid()==type) return sample.copyWithAmount(amount);
        return new FluidStack(type,amount);
    }
    static boolean sameFluid(FluidStack a,FluidStack b) {
        return FluidStack.matches(a,b);
    }
    static boolean transfer(BlockEntity be,int count,FluidStack portion,boolean fill) {
        for (Direction side:SceneCompat.SIDES) {
            var handler=tanks(be,side);
            if (handler==null || handler.getTanks()!=count) continue;
            if (fill) {
                if (handler.fill(portion.copy(),IFluidHandler.FluidAction.SIMULATE)!=portion.getAmount()) continue;
                return handler.fill(portion.copy(),IFluidHandler.FluidAction.EXECUTE)==portion.getAmount();
            }
            if (!sameFluid(portion,handler.drain(portion.copy(),IFluidHandler.FluidAction.SIMULATE))) continue;
            return sameFluid(portion,handler.drain(portion.copy(),IFluidHandler.FluidAction.EXECUTE));
        }
        return false;
    }
    static void placed(ServerLevel level,BlockEntity be,net.minecraft.server.level.ServerPlayer writer,ItemStack stack) {
        be.applyComponentsFromItemStack(stack);
        var state=be.getBlockState();
        state.getBlock().setPlacedBy(level,be.getBlockPos(),state,writer,stack);
        be.setChanged();
    }
    static CompoundTag saveStock(ItemStack stack) { return StackData.serializeNBT(stack); }
    static ItemStack loadStock(CompoundTag entry) { return StackData.load(entry); }

    static boolean restock(IItemHandler handler, int slot, ItemStack saved, int current) {
        if (handler instanceof IItemHandlerModifiable modHandler) {
            modHandler.setStackInSlot(slot, saved);
            return true;
        } else {
            int deficit = saved.getCount() - current;
            return handler.insertItem(slot, saved.copyWithCount(deficit), false).getCount() < deficit;
        }
    }

    static boolean identical(ItemStack a,ItemStack b) {
        return a.isEmpty() && b.isEmpty() || a.getCount()==b.getCount() && ItemStack.isSameItemSameComponents(a,b);
    }

    // The zero modifier travels in both entity saves and vanilla attribute update packets.
    private static final AttributeModifier WRITTEN = new AttributeModifier(
            ResourceLocation.fromNamespaceAndPath("abovethememe", "authored_value"), 0, AttributeModifier.Operation.ADD_VALUE);

    public static boolean written(AttributeInstance instance) {
        return instance.hasModifier(WRITTEN.id());
    }

    static ResourceLocation attributeKey(AttributeInstance instance) {
        return BuiltInRegistries.ATTRIBUTE.getKey(instance.getAttribute().value());
    }

    static void writeBase(AttributeInstance instance, double value) {
        if (instance.getAttribute().value() instanceof RangedAttribute range && value > range.getMaxValue()) {
            if (!written(instance)) instance.addPermanentModifier(WRITTEN);
        } else if (written(instance)) {
            instance.removeModifier(WRITTEN.id());
        }
        instance.setBaseValue(value);
    }

    static AttributeInstance attribute(LivingEntity body,Attribute value) {
        return body.getAttribute(BuiltInRegistries.ATTRIBUTE.wrapAsHolder(value));
    }
    static MobEffectInstance effect(String name,int duration,int amplifier) {
        var key=ResourceLocation.tryParse(StoryDictionary.exactId("效果",name));
        if (key==null) throw InkSentence.error("找不到效果「"+name+"」");
        var effect=BuiltInRegistries.MOB_EFFECT.getOptional(key).orElseThrow(()->InkSentence.error("找不到效果「"+name+"」"));
        return new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect),duration,amplifier);
    }
    static String effectKey(MobEffectInstance active) {
        var id=BuiltInRegistries.MOB_EFFECT.getKey(active.getEffect().value());
        return id==null?"":id.toString();
    }
    public static void eachEnchantment(java.util.function.BiConsumer<String,ResourceLocation> add) {
        var registry=com.abovethememe.port.Port.enchantments();
        registry.forEach(enchantment->add.accept(enchantment.description().getString(),registry.getKey(enchantment)));
    }
    static void enchantmentWords(ItemStack stack,java.util.List<String> words) {
        var registry=com.abovethememe.port.Port.enchantments();
        var stored=stack.get(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS);
        var levels=stored==null?stack.getEnchantments():stored;
        for (var entry:levels.entrySet()) {
            var id=registry.getKey(entry.getKey().value());
            if (id!=null) words.add("附魔="+id+" "+entry.getIntValue());
        }
    }
    static void name(ItemStack stack,String label) {
        if (SceneWriting.clear(label)) stack.remove(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        else stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(label));
    }
    static Entity create(EntityType<?> type,ServerLevel level,Vec3 at,float yaw,float pitch) {
        Entity fresh=com.abovethememe.util.EntityFactory.create(type,level);
        if (fresh!=null) fresh.moveTo(at.x,at.y,at.z,yaw,pitch);
        return fresh;
    }
    static void restoreContents(ServerLevel level,net.minecraft.core.BlockPos pos,
                                net.minecraft.world.level.block.state.BlockState state,net.minecraft.nbt.CompoundTag tag) {
        if (!level.getBlockState(pos).is(state.getBlock())) return;
        var restored=net.minecraft.world.level.block.entity.BlockEntity.loadStatic(pos,state,tag,com.abovethememe.port.Port.registries());
        if (restored!=null) level.setBlockEntity(restored);
    }
    static void enchant(ItemStack stack,String value) {
        var data=stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK)
                ?net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS:net.minecraft.core.component.DataComponents.ENCHANTMENTS;
        var empty=net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY;
        var levels=new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
                SceneWriting.clear(value)?empty:stack.getOrDefault(data,empty));
        if (!SceneWriting.clear(value)) for (var token:value.split("[+、]")) {
            String[] part=token.strip().split("\\s+");
            if (part.length>2) throw InkSentence.error("附魔写成「锋利 5+耐久 3」");
            int n=part.length==1?1:InkSentence.integer(part[1],0,255);
            String name=StoryDictionary.exactId("附魔",part[0]);
            if (name.equals("minecraft:sweeping")) name="minecraft:sweeping_edge";
            var id=ResourceLocation.tryParse(name);
            var registry=com.abovethememe.port.Port.enchantments();
            var enchantment=id==null?null:registry.getOptional(id).orElse(null);
            if (enchantment==null) throw InkSentence.error("找不到附魔「"+part[0]+"」");
            levels.set(registry.wrapAsHolder(enchantment),n);
        }
        stack.set(data,levels.toImmutable());
    }
}
