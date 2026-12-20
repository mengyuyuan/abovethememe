package com.abovethememe.fabric.client.render;

import com.abovethememe.client.render.MinedEntityItemRenderer;
import com.abovethememe.core.egg.EggBond;
import com.abovethememe.photo.FilmItemRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.properties.conditional.*;
import net.minecraft.client.renderer.special.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Dynamic mesh items use the same item definitions in the GUI, in frames, and in the world. */
public abstract class ItemDisplays implements SpecialModelRenderer<ItemStack> {
    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("abovethememe",path); }
    public static void register() {
        SpecialModelRenderers.ID_MAPPER.put(id("film"),Model.FILM);
        SpecialModelRenderers.ID_MAPPER.put(id("mined"),Model.MINED);
    }
    public static void registerEgg() {
        ConditionalItemModelProperties.ID_MAPPER.put(id("entangled"),Entangled.CODEC);
    }
    private record Entangled() implements ConditionalItemModelProperty {
        static final MapCodec<Entangled> CODEC=MapCodec.unit(new Entangled());
        @Override public boolean get(ItemStack stack,ClientLevel level,LivingEntity owner,int seed,ItemDisplayContext context) {
            return EggBond.paired(stack);
        }
        @Override public MapCodec<Entangled> type() { return CODEC; }
    }
    private record Model(boolean film) implements SpecialModelRenderer.Unbaked<ItemStack> {
        static final MapCodec<Model> FILM=MapCodec.unit(new Model(true));
        static final MapCodec<Model> MINED=MapCodec.unit(new Model(false));
        @Override public SpecialModelRenderer<ItemStack> bake(SpecialModelRenderer.BakingContext context) {
            return film?FilmItemRenderer.instance():MinedEntityItemRenderer.getInstance();
        }
        @Override public MapCodec<Model> type() { return film?FILM:MINED; }
    }
    @Override public ItemStack extractArgument(ItemStack item){ return item.copyWithCount(1); }
    @Override public void getExtents(Consumer<Vector3fc> out) {
        for(int i=0;i<8;i++) out.accept(new Vector3f(i&1,(i>>1)&1,(i>>2)&1));
    }
    @Override public void submit(ItemStack item,PoseStack pose,SubmitNodeCollector collector,int light,
                                 int overlay,boolean foil,int outline) {
        if (item==null) return;
        try (var scope=MultiBufferSource.enter(collector)) {
            renderByItem(item,ItemDisplayContext.NONE,pose,scope.source(),light,overlay);
        }
    }
    public abstract void renderByItem(ItemStack item,ItemDisplayContext context,PoseStack pose,
                                      MultiBufferSource buffers,int light,int overlay);
}
