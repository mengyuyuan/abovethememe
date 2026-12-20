package com.abovethememe.core.authorbrush;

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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class QuillPort {
    private QuillPort() {}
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
        Entity fresh=type.create(level);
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
