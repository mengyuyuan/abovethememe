package com.abovethememe.core.authorbrush;

import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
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
        return st.save(new CompoundTag());
    }
    static ItemStack stackFrom(ItemStack copy,CompoundTag tag) {
        return ItemStack.of(tag);
    }
    static CompoundTag machineData(BlockEntity be) {
        return com.abovethememe.photo.PhotoPort.save(be);
    }
    static void loadMachine(BlockEntity be,CompoundTag tag) {
        be.load(tag);
    }
    static IEnergyStorage battery(ItemStack st) {
        return st.getCapability(ForgeCapabilities.ENERGY).orElse(null);
    }
    static IEnergyStorage battery(BlockEntity be,Direction side) {
        return be.getCapability(ForgeCapabilities.ENERGY,side).orElse(null);
    }
    static IItemHandler slots(BlockEntity be,Direction side) {
        return be.getCapability(ForgeCapabilities.ITEM_HANDLER,side).orElse(null);
    }
    static IFluidHandler tanks(BlockEntity be,Direction side) {
        return be.getCapability(ForgeCapabilities.FLUID_HANDLER,side).orElse(null);
    }
    static FluidStack portion(FluidStack sample,Fluid type,int amount) {
        if (!sample.isEmpty() && sample.getFluid()==type) return new FluidStack(sample,amount);
        return new FluidStack(type,amount);
    }
    static boolean sameFluid(FluidStack a,FluidStack b) {
        return a.isFluidStackIdentical(b);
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
        var state=be.getBlockState();
        state.getBlock().setPlacedBy(level,be.getBlockPos(),state,writer,stack);
        be.setChanged();
    }
    static CompoundTag saveStock(ItemStack stack) { return stack.save(new CompoundTag()); }
    static ItemStack loadStock(CompoundTag entry) { return ItemStack.of(entry); }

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
        return a.isEmpty() && b.isEmpty() || a.getCount()==b.getCount() && ItemStack.isSameItemSameTags(a,b);
    }

    // The zero modifier travels in both entity saves and vanilla attribute update packets.
    private static final AttributeModifier WRITTEN = new AttributeModifier(
            java.util.UUID.fromString("0b77a361-dedb-467d-9e24-c41ec0ad80c6"), "Author brush", 0, AttributeModifier.Operation.ADDITION);

    public static boolean written(AttributeInstance instance) {
        return instance.getModifier(WRITTEN.getId()) != null;
    }

    static ResourceLocation attributeKey(AttributeInstance instance) {
        return BuiltInRegistries.ATTRIBUTE.getKey(instance.getAttribute());
    }

    static void writeBase(AttributeInstance instance, double value) {
        if (instance.getAttribute() instanceof RangedAttribute range && value > range.getMaxValue()) {
            if (!written(instance)) instance.addPermanentModifier(WRITTEN);
        } else if (written(instance)) {
            instance.removeModifier(WRITTEN.getId());
        }
        instance.setBaseValue(value);
    }

    static AttributeInstance attribute(LivingEntity body,Attribute value) {
        return body.getAttribute(value);
    }
    static MobEffectInstance effect(String name,int duration,int amplifier) {
        var key=ResourceLocation.tryParse(StoryDictionary.exactId("效果",name));
        if (key==null) throw InkSentence.error("找不到效果「"+name+"」");
        var effect=BuiltInRegistries.MOB_EFFECT.getOptional(key).orElseThrow(()->InkSentence.error("找不到效果「"+name+"」"));
        return new MobEffectInstance(effect,duration,amplifier);
    }
    static String effectKey(MobEffectInstance active) {
        var id=BuiltInRegistries.MOB_EFFECT.getKey(active.getEffect());
        return id==null?"":id.toString();
    }
    public static void eachEnchantment(java.util.function.BiConsumer<String,ResourceLocation> add) {
        var registry=BuiltInRegistries.ENCHANTMENT;
        registry.forEach(enchantment->add.accept(Component.translatable(enchantment.getDescriptionId()).getString(),registry.getKey(enchantment)));
    }
    static void enchantmentWords(ItemStack stack,java.util.List<String> words) {
        net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantments(stack).forEach((enchantment,level)->{
            var id=BuiltInRegistries.ENCHANTMENT.getKey(enchantment);
            if (id!=null) words.add("附魔="+id+" "+level);
        });
    }
    static void name(ItemStack stack,String label) {
        if (SceneWriting.clear(label)) stack.resetHoverName();
        else stack.setHoverName(Component.literal(label));
    }
    static Entity create(EntityType<?> type,ServerLevel level,Vec3 at,float yaw,float pitch) {
        Entity fresh=com.abovethememe.util.EntityFactory.create(type,level);
        if (fresh!=null) fresh.moveTo(at.x,at.y,at.z,yaw,pitch);
        return fresh;
    }
    static void restoreContents(ServerLevel level,net.minecraft.core.BlockPos pos,
                                net.minecraft.world.level.block.state.BlockState state,net.minecraft.nbt.CompoundTag tag) {
        if (!level.getBlockState(pos).is(state.getBlock())) return;
        var restored=net.minecraft.world.level.block.entity.BlockEntity.loadStatic(pos,state,tag);
        if (restored!=null) level.setBlockEntity(restored);
    }
    static void enchant(ItemStack stack,String value) {
        var levels=new java.util.LinkedHashMap<>(net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantments(stack));
        if (SceneWriting.clear(value)) levels.clear();
        else for (var token:value.split("[+、]")) {
            String[] part=token.strip().split("\\s+");
            if (part.length>2) throw InkSentence.error("附魔写成「锋利 5+耐久 3」");
            int n=part.length==1?1:InkSentence.integer(part[1],0,255);
            var id=ResourceLocation.tryParse(StoryDictionary.exactId("附魔",part[0]));
            var enchantment=id==null?null:BuiltInRegistries.ENCHANTMENT.getOptional(id).orElse(null);
            if (enchantment==null) throw InkSentence.error("找不到附魔「"+part[0]+"」");
            if (n==0) levels.remove(enchantment);
            else levels.put(enchantment,n);
        }
        if (stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK)) stack.removeTagKey("StoredEnchantments");
        net.minecraft.world.item.enchantment.EnchantmentHelper.setEnchantments(levels,stack);
    }
}
