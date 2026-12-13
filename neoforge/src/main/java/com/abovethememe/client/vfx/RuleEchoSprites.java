package com.abovethememe.client.vfx;

import com.abovethememe.core.resonance.EchoSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.inventory.InventoryMenu;

import java.util.*;

/** Resource-pack aware. Only sample already stitched sprites, never invoke foreign particle factories. */
public final class RuleEchoSprites extends SimplePreparableReloadListener<Map<String,List<ResourceLocation>>> {
    private static Map<String,List<ResourceLocation>> particles = Map.of();
    private static final Map<ResourceLocation, List<TextureAtlasSprite>> CACHE = new HashMap<>();

    @Override
    protected Map<String, List<ResourceLocation>> prepare(ResourceManager resources, ProfilerFiller profiler) {
        Map<String,List<ResourceLocation>> byMod = new HashMap<>();
        for (ResourceLocation file : resources.listResources("textures/particle", id -> id.getPath().endsWith(".png")).keySet()) {
            ResourceLocation id = EchoSource.particleKey(file);
            if (id == null) continue;
            var ids = byMod.computeIfAbsent(id.getNamespace(), k -> new ArrayList<>());
            if (ids.size() < 4096) ids.add(id);
        }
        for (var list : byMod.values()) {
            list.sort(Comparator.comparingInt((ResourceLocation id) -> id.getPath().length()).thenComparing(ResourceLocation::getPath));
        }
        return byMod;
    }

    @Override
    protected void apply(Map<String,List<ResourceLocation>> index, ResourceManager resources, ProfilerFiller profiler) {
        particles = index;
        CACHE.clear();
        RuleEchoRenderer.clear();
    }

    static List<TextureAtlasSprite> frames(ResourceLocation source) {
        if (CACHE.size() >= 512) CACHE.clear();
        return CACHE.computeIfAbsent(source, RuleEchoSprites::resolve);
    }

    private static boolean usable(TextureAtlasSprite sprite) {
        return sprite != null && !MissingTextureAtlasSprite.getLocation().equals(sprite.contents().name());
    }

    private static List<TextureAtlasSprite> resolve(ResourceLocation id) {
        Minecraft mc = Minecraft.getInstance();
        try {
            MobEffect effect = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id);
            if (effect != null) {
                var icon = mc.getMobEffectTextures().get(com.abovethememe.port.Port.effect(effect));
                if (usable(icon)) return List.of(icon);
            }
            var blocks = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
            for (String folder : List.of("item/", "block/")) {
                var sprite = blocks.apply(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), folder + id.getPath()));
                if (usable(sprite)) return List.of(sprite);
            }
            AbstractTexture particlesTex = mc.getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
            if (!(particlesTex instanceof TextureAtlas atlas)) return List.of();
            String source = EchoSource.stem(id.getPath());
            String bestStem = "";
            int bestScore = 0;
            List<TextureAtlasSprite> group = new ArrayList<>();
            for (var key : particles.getOrDefault(id.getNamespace(), List.of())) {
                String stem = EchoSource.stem(key.getPath());
                int score = EchoSource.match(source, stem);
                if (score == 0 || score < bestScore || (score == bestScore && !stem.equals(bestStem))) continue;
                var sprite = atlas.getSprite(key);
                if (!usable(sprite)) continue;
                if (score > bestScore) {
                    group.clear();
                    bestScore = score;
                    bestStem = stem;
                }
                if (group.size() < 24) group.add(sprite);
            }
            return List.copyOf(group);
        } catch (RuntimeException | LinkageError unavailable) {
            return List.of();
        }
    }
}
