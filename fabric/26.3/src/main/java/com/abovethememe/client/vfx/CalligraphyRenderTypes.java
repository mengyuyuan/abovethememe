package com.abovethememe.client.vfx;

import java.util.IdentityHashMap;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** Body and inner shell have different depth writes and must never merge into the same batch. */
public final class CalligraphyRenderTypes {
    private CalligraphyRenderTypes() {}
    public record Dissolve(Identifier texture,boolean depth) {}
    private static final Map<Dissolve,RenderType> layers=new HashMap<>();
    private static final Map<RenderType,Dissolve> effects=new IdentityHashMap<>();
    private static RenderType layer(Identifier texture,boolean depth) {
        return layers.computeIfAbsent(new Dissolve(texture,depth),key->{
            var setup=RenderSetup.builder(RenderTypes.entityTranslucent(texture).pipeline())
                    .withTexture("Sampler0",texture).useLightmap().useOverlay();
            var type=RenderType.create("abovethememe_entity_dissolve_"+(depth?"body":"inner"),setup.createRenderSetup());
            effects.put(type,key);
            return type;
        });
    }
    public static RenderType entityDissolveCutout(Identifier texture) { return layer(texture,true); }
    public static RenderType entityDissolveInner(Identifier texture) { return layer(texture,false); }
    public static Dissolve dissolve(RenderType layer) { return effects.get(layer); }
}
