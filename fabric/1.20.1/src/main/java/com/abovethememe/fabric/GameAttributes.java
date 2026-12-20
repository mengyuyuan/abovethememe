package com.abovethememe.fabric;

import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.item.ItemStack;

public final class GameAttributes {
    public static final Supplier<Attribute> ENTITY_GRAVITY=make("entity_gravity",.08,-8,8);
    public static final Supplier<Attribute> ENTITY_REACH=make("entity_reach",3,0,1024);
    public static final Supplier<Attribute> BLOCK_REACH=make("block_reach",4.5,0,1024);
    public static final Supplier<Attribute> STEP_HEIGHT_ADDITION=make("step_height_addition",0,-16,64);
    private static Supplier<Attribute> make(String name,double base,double min,double max) {
        var attr=new RangedAttribute("attribute.abovethememe."+name,base,min,max).setSyncable(true);
        return ()->attr;
    }
    public static void init() {
        Registry.register(BuiltInRegistries.ATTRIBUTE, new ResourceLocation("abovethememe","scale"),
                com.abovethememe.core.authorbrush.WrittenMotion.SCALE);
        Registry.register(BuiltInRegistries.ATTRIBUTE, new ResourceLocation("abovethememe","jump_strength"),
                com.abovethememe.core.authorbrush.WrittenMotion.JUMP);
        for (var entry:all()) {
            var attribute=entry.get();
            String id=attribute.getDescriptionId();
            Registry.register(BuiltInRegistries.ATTRIBUTE,
                new ResourceLocation("abovethememe",id.substring(id.lastIndexOf('.')+1)),attribute);
        }
    }
    private static java.util.List<Supplier<Attribute>> all() {
        return java.util.List.of(ENTITY_GRAVITY,ENTITY_REACH,BLOCK_REACH,STEP_HEIGHT_ADDITION);
    }
    public static void add(AttributeSupplier.Builder builder) {
        for (var entry:all()) builder.add(entry.get());
    }
    public static double adjustment(net.minecraft.world.entity.player.Player player, Supplier<Attribute> attr) {
        if (player==null || player.getAttributes()==null) return 0;
        var instance=player.getAttribute(attr.get());
        return instance==null ? 0 : instance.getValue()-attr.get().getDefaultValue();
    }
    public static double serverLimit(double original, net.minecraft.world.entity.player.Player player, Supplier<Attribute> attr) {
        double delta=adjustment(player,attr);
        if (delta==0) return original;
        double reach=Math.max(0,Math.sqrt(original)+delta);
        return reach*reach;
    }
    public static boolean canReach(net.minecraft.world.entity.player.Player player,net.minecraft.core.BlockPos pos,double pad) {
        double distance=player.getAttributeValue(BLOCK_REACH.get())+pad+(player.isCreative()?.5:0);
        return player.getEyePosition().distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos))<=distance*distance;
    }
    public static boolean canReach(net.minecraft.world.entity.player.Player player,net.minecraft.world.entity.Entity other,double pad) {
        double radius=player.getAttributeValue(ENTITY_REACH.get())+pad+(player.isCreative()?3:0);
        return other.getBoundingBox().distanceToSqr(player.getEyePosition())<=radius*radius;
    }
    public static float height(EntityDimensions d) { return d.height; }
}
