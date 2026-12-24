package com.abovethememe.client;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.aimu.AimuLayer;
import com.abovethememe.client.gui.OobTooltipRenderer;
import com.abovethememe.client.dayun.DayunFlatRenderer;
import com.abovethememe.client.dayun.DayunTruckRenderer;
import com.abovethememe.client.impostor.ImpostorRenderer;
import com.abovethememe.client.render.MinedEntityBlockRenderer;
import com.abovethememe.client.shader.ModShaders;
import com.abovethememe.client.slice.SlicedBlockRenderer;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.registry.ModBlockEntities;
import com.abovethememe.registry.ModEntities;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {

    @SubscribeEvent
    public static void eggModel(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(
                com.abovethememe.registry.ModItems.QUANTUM_EGG.get(),
                ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "entangled"),
                (stack, level, user, seed) -> com.abovethememe.core.egg.EggBond.paired(stack) ? 1F : 0F));
    }

    public static final KeyMapping XIAOSHI = new KeyMapping("key.abovethememe.xiaoshi",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, "key.categories.abovethememe");
    public static final KeyMapping DRAGON_RUSH = new KeyMapping("key.abovethememe.dragon_rush",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.abovethememe");
    public static final KeyMapping DRAGON_DRIVE = new KeyMapping("key.abovethememe.dragon_drive",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, "key.categories.abovethememe");
    public static final KeyMapping DRAGON_NINE = new KeyMapping("key.abovethememe.dragon_nine",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, "key.categories.abovethememe");
    public static final KeyMapping FLAT_VIEW = new KeyMapping("key.abovethememe.flat_view",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F6, "key.categories.abovethememe");
    public static final KeyMapping WRAP_BLOCK = new KeyMapping("key.abovethememe.wrap_block",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "key.categories.abovethememe");
    public static final KeyMapping PLANE_SELECT = new KeyMapping("key.abovethememe.plane_select",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_GRAVE_ACCENT, "key.categories.abovethememe");
    public static final KeyMapping PLANE_TOUCH = new KeyMapping("key.abovethememe.plane_touch",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, "key.categories.abovethememe");
    public static final KeyMapping FREE_ROAM = new KeyMapping("key.abovethememe.free_roam",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, "key.categories.abovethememe");
    public static final KeyMapping SECTION_PLAY = new KeyMapping("key.abovethememe.section_play",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F7, "key.categories.abovethememe");
    public static final KeyMapping PHOTO_VIEW = new KeyMapping("key.abovethememe.photo_view",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.abovethememe");
    public static final KeyMapping EGG_VIEW = new KeyMapping("key.abovethememe.egg_view",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "key.categories.abovethememe");
    public static final KeyMapping EGG_ONE_WAY = new KeyMapping("key.abovethememe.egg_one_way",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, "key.categories.abovethememe");
    public static final KeyMapping EGG_TAP = new KeyMapping("key.abovethememe.egg_tap",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.abovethememe");

    public static final KeyMapping KEY_CAST_STOLEN_SKILL = new KeyMapping(
            "key.abovethememe.cast_stolen_skill",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G,
            "key.categories.abovethememe"
    );

    public static final KeyMapping KEY_CYCLE_STOLEN_SKILL = new KeyMapping(
            "key.abovethememe.cycle_stolen_skill",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V,
            "key.categories.abovethememe"
    );

    public static final KeyMapping KEY_OPEN_DISSECT_PANEL = new KeyMapping(
            "key.abovethememe.open_dissect_panel",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_X,
            "key.categories.abovethememe"
    );

    public static final KeyMapping KEY_TIME_CUT = new KeyMapping(
            "key.abovethememe.time_cut",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_Z,
            "key.categories.abovethememe"
    );

    public static final KeyMapping KEY_SPACE_CUT = new KeyMapping(
            "key.abovethememe.space_cut",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_C,
            "key.categories.abovethememe"
    );

    public static final KeyMapping KEY_CONCEPT_UTILITY = new KeyMapping(
            "key.abovethememe.concept_utility",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B,
            "key.categories.abovethememe"
    );

    @SubscribeEvent
    public static void onReloadListeners(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new com.abovethememe.client.vfx.RuleEchoSprites());
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        ConceptItemGrafting.setClientViewerCheck(OobTooltipRenderer::canClientSeeItemModifications);
        event.register(KEY_CAST_STOLEN_SKILL);
        event.register(KEY_CYCLE_STOLEN_SKILL);
        event.register(KEY_OPEN_DISSECT_PANEL);
        event.register(KEY_TIME_CUT);
        event.register(KEY_SPACE_CUT);
        event.register(KEY_CONCEPT_UTILITY);
        event.register(PHOTO_VIEW);
        event.register(FLAT_VIEW);
        event.register(WRAP_BLOCK);
        event.register(SECTION_PLAY);
        event.register(FREE_ROAM);
        event.register(PLANE_SELECT);
        event.register(PLANE_TOUCH);
        event.register(DRAGON_RUSH);
        event.register(DRAGON_NINE);
        event.register(XIAOSHI);
        event.register(DRAGON_DRIVE);
        event.register(EGG_VIEW);
        event.register(EGG_ONE_WAY);
        event.register(EGG_TAP);
    }

    @SubscribeEvent
    public static void onRegisterTooltipComponents(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(com.abovethememe.client.gui.OobTooltipHeaderComponent.Data.class,
                com.abovethememe.client.gui.OobTooltipHeaderComponent.Renderer::new);
        event.register(com.abovethememe.client.gui.ConceptDissectPromptComponent.Data.class,
                com.abovethememe.client.gui.ConceptDissectPromptComponent.Renderer::new);
        event.register(com.abovethememe.client.gui.ConceptDissectPromptComponent.ModifierBarData.class,
                com.abovethememe.client.gui.ConceptDissectPromptComponent.ModifierBarRenderer::new);
    }

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "yulong_optics"),
                        DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL),
                shader -> ModShaders.yulongOptics = shader
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "desktop_rift_portal"),
                        DefaultVertexFormat.POSITION_TEX),
                shader -> ModShaders.desktopRiftPortal = shader
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "world_rift_hole"),
                        DefaultVertexFormat.POSITION_TEX),
                shader -> ModShaders.worldRiftHole = shader
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "world_rift_edge"),
                        DefaultVertexFormat.POSITION_TEX),
                shader -> ModShaders.worldRiftEdge = shader
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "ocean_submerge_post"),
                        DefaultVertexFormat.POSITION_TEX),
                shader -> ModShaders.oceanSubmergePost = shader
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "egg_vision"),
                        DefaultVertexFormat.POSITION_TEX),
                shader -> ModShaders.eggVision = shader
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "entity_elemental_dissolve"),
                        DefaultVertexFormat.NEW_ENTITY),
                shader -> ModShaders.entityElementalDissolve = shader
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "void_cube_barrier"),
                        DefaultVertexFormat.POSITION_TEX_COLOR),
                shader -> ModShaders.voidCubeBarrier = shader
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "sky_wither_dome"),
                        DefaultVertexFormat.POSITION_TEX),
                shader -> ModShaders.skyWitherDome = shader
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "volumetric_ribbon_glow"),
                        DefaultVertexFormat.POSITION_TEX_COLOR),
                shader -> ModShaders.volumetricRibbonGlow = shader
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "storm_cloud_canopy"),
                        DefaultVertexFormat.POSITION_TEX),
                shader -> ModShaders.stormCloudCanopy = shader
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "lightning_dragon"),
                        DefaultVertexFormat.POSITION_TEX_COLOR),
                shader -> ModShaders.lightningDragon = shader
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "water_domain_surface"),
                        DefaultVertexFormat.POSITION_TEX_COLOR),
                shader -> ModShaders.waterDomainSurface = shader
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "volumetric_fire_shell"),
                        DefaultVertexFormat.POSITION_TEX_COLOR),
                shader -> ModShaders.volumetricFireShell = shader
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "concept_space_slash"),
                        DefaultVertexFormat.POSITION_TEX_COLOR),
                shader -> ModShaders.conceptSpaceSlash = shader
        );
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.KINDNESS_SWORD.get(), KindnessSwordEntityRenderer::new);
        event.registerEntityRenderer(ModEntities.SPATIAL_RIFT.get(), SpatialRiftRenderer::new);
        event.registerEntityRenderer(ModEntities.WIRE_PULSE.get(), WirePulseRenderer::new);
        event.registerEntityRenderer(ModEntities.INK_FIGURE.get(), InkFigureRenderer::new);
        event.registerEntityRenderer(ModEntities.STATION_WITNESS.get(), com.abovethememe.client.yulong.WitnessRenderer::new);
        event.registerEntityRenderer(ModEntities.STATION_STAFF.get(), com.abovethememe.client.yulong.WitnessRenderer::new);
        event.registerEntityRenderer(ModEntities.SPINE_CARRIAGE.get(), com.abovethememe.client.longji.CarriageRenderer::new);
        event.registerEntityRenderer(ModEntities.SPINE_PROJECTION.get(), com.abovethememe.client.longji.SpineRenderer::new);
        event.registerEntityRenderer(ModEntities.SLICED_BLOCK.get(), SlicedBlockRenderer::new);
        event.registerEntityRenderer(ModEntities.DAYUN_TRUCK.get(), DayunTruckRenderer::new);
        event.registerEntityRenderer(ModEntities.DAYUN_FLAT.get(), DayunFlatRenderer::new);
        event.registerEntityRenderer(ModEntities.IMPOSTOR.get(), ImpostorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.MINED_ENTITY_BLOCK_ENTITY.get(), MinedEntityBlockRenderer::new);
    }

    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes", "deprecation"})
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            try {
                EntityRenderer<? extends net.minecraft.world.entity.player.Player> skinRenderer = event.getSkin(skin);
                if (skinRenderer instanceof LivingEntityRenderer livingRenderer) {
                    addLayerSafe(livingRenderer);
                }
            } catch (Exception ignored) {
            }
        }
        for (EntityType<?> type : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.stream().toList()) {
            try {
                EntityRenderer<?> renderer = event.getRenderer((EntityType) type);
                if (renderer instanceof LivingEntityRenderer livingRenderer) {
                    addLayerSafe(livingRenderer);
                }
            } catch (Exception ignored) {
                // Ignore non-living entity types
            }
        }
    }

    private static <T extends LivingEntity, M extends EntityModel<T>> void addLayerSafe(LivingEntityRenderer<T, M> renderer) {
        renderer.addLayer(new FloatingSwordLayer<>(renderer));
        renderer.addLayer(new MadubiaoVisualLayer<>(renderer));
        renderer.addLayer(new AimuLayer<>(renderer));
        renderer.addLayer(new com.abovethememe.photo.FingerLayer<>(renderer));
        renderer.addLayer(new com.abovethememe.client.longji.SpineLayer<>(renderer));
    }
}
