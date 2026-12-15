package com.abovethememe.client.vfx;

import com.abovethememe.port.Meshes;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Map;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class GraftedBlockWorldRenderer {

    private static final RandomSource FACE_SAMPLE_RAND = RandomSource.create(42L);
    private static final Direction[] ALL_DIRS = Direction.values();
    private static final BlockPos.MutableBlockPos MUT_SAMPLE = new BlockPos.MutableBlockPos();
    private static final java.util.Set<Long> TRANSPARENCY_POS_SCRATCH = new java.util.HashSet<>();
    private static final java.util.List<BlockPos> OPAQUE_LIST_SCRATCH = new java.util.ArrayList<>();
    private static final java.util.List<BlockPos> TRANSPARENT_LIST_SCRATCH = new java.util.ArrayList<>();

    public static ModelData modelData(BlockPos pos) {
        var data=Minecraft.getInstance().level.getModelDataManager().getAt(pos);
        return data==null ? ModelData.EMPTY : data;
    }

    private GraftedBlockWorldRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        RenderLevelStageEvent.Stage stage = event.getStage();
        boolean solidStage = stage == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS;
        boolean translucentStage = stage == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS;
        // NeoForge supplies a bare pose stack at AFTER_SOLID_BLOCKS. The entity
        // pass has the camera's view matrix bound for entity-cutout buffers.
        boolean surfaceStage = stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES;
        if (!solidStage && !translucentStage && !surfaceStage) {
            return;
        }
        Map<Long, BlockUiGraftManager.ClientUiGraftInfo> uiMap = BlockUiGraftManager.getClientGraftsView();
        Map<Long, BlockMechanicManager.GraftEntry> physMap = BlockMechanicManager.getClientGraftsView();
        Map<Long, Integer> maskMap = BlockMechanicManager.getClientMasksView();
        if (uiMap.isEmpty() && physMap.isEmpty() && maskMap.isEmpty()
                && com.abovethememe.core.conceptknife.BlockSurfaces.CLIENT.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        Level level = mc.level;
        if (player == null || level == null) {
            return;
        }

        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        try {
            poseStack.translate(-cam.x, -cam.y, -cam.z);

            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();

            if (surfaceStage) {
                com.abovethememe.client.render.WorldSurface.render(mc,poseStack,buf,event.getFrustum());
                return;
            }
            if (solidStage) {
                if (!physMap.isEmpty() || !maskMap.isEmpty()) {
                    collectTransparencySwappedBlocks(level, player, physMap, maskMap);
                    if (!OPAQUE_LIST_SCRATCH.isEmpty()) {
                        Matrix4f mat = poseStack.last().pose();
                        Matrix3f norm = poseStack.last().normal();
                        VertexConsumer vcSolid = buf.getBuffer(RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS));
                        TextureAtlasSprite frostedSprite = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                                .apply(net.minecraft.resources.ResourceLocation.tryBuild("minecraft", "block/white_wool"));
                        for (BlockPos pos : OPAQUE_LIST_SCRATCH) {
                            float x0 = pos.getX() + 0.001f;
                            float y0 = pos.getY() + 0.001f;
                            float z0 = pos.getZ() + 0.001f;
                            float x1 = pos.getX() + 0.999f;
                            float y1 = pos.getY() + 0.999f;
                            float z1 = pos.getZ() + 0.999f;
                            int light = sampleLiquidLight(level, pos);
                            for (Direction dir : ALL_DIRS) {
                                MUT_SAMPLE.setWithOffset(pos, dir);
                                if (shouldCullOpaqueFace(level, MUT_SAMPLE)) {
                                    continue;
                                }
                                emitBlockBoxFace(vcSolid, mat, norm, light, 240, 245, 250, 255, x0, y0, z0, x1, y1, z1, dir, frostedSprite);
                            }
                        }
                        buf.endBatch(RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS));
                    }
                }
                return;
            }

            // 1. Live sloped, rippling, animated flowing-liquid block rendering + Transparent swapped overlays in a single entityTranslucent batch
            VertexConsumer translucentVc = null;
            if (!physMap.isEmpty()) {
                float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
                translucentVc = renderFlowingGraftedBlocks(mc, level, player, physMap, poseStack, buf, translucentVc, partialTick);
            }
            if (!physMap.isEmpty() || !maskMap.isEmpty()) {
                collectTransparencySwappedBlocks(level, player, physMap, maskMap);
                translucentVc = renderTransparentSwappedBlocks(mc, level, poseStack, buf, translucentVc);
            }
            if (translucentVc != null) {
                buf.endBatch(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
            }

            // Liquids and transparency above belong to the world. Only a blade reveals the wiring.
            if (!ConceptSight.canSee(player)) return;
            double maxDistSq = 24.0 * 24.0;
            float alpha = 0.68f;
            VertexConsumer lineVc = null;

            for (Map.Entry<Long, BlockUiGraftManager.ClientUiGraftInfo> e : uiMap.entrySet()) {
                BlockPos pos = BlockPos.of(e.getKey());
                if (pos.distToCenterSqr(player.getX(), player.getY(), player.getZ()) > maxDistSq) {
                    continue;
                }
                if (lineVc == null) {
                    lineVc = buf.getBuffer(RenderType.lines());
                }
                boolean remote = e.getValue().remoteLink();
                float r = remote ? 0.67f : 0.33f;
                float g = remote ? 0.47f : 0.93f;
                float b = 1.0f;
                LevelRenderer.renderLineBox(poseStack, lineVc, new AABB(pos).inflate(0.004), r, g, b, alpha);
            }

            for (Map.Entry<Long, BlockMechanicManager.GraftEntry> e : physMap.entrySet()) {
                int gm = e.getValue().graftMask();
                if (gm == 0) {
                    continue;
                }
                BlockPos pos = BlockPos.of(e.getKey());
                if ((gm & (BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA)) != 0) {
                    if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_FLOW_CLONE)) {
                        continue;
                    }
                    if (pos.distToCenterSqr(player.getX(), player.getY(), player.getZ()) > maxDistSq) {
                        continue;
                    }
                    if (lineVc == null) {
                        lineVc = buf.getBuffer(RenderType.lines());
                    }
                    boolean isLavaFlow = (gm & BlockMechanicManager.GRAFT_FLOW_LAVA) != 0;
                    float fh = BlockMechanicManager.getFluidVisualHeight(level, pos);
                    AABB flowBox = new AABB(pos.getX(), pos.getY(), pos.getZ(),
                            pos.getX() + 1.0, pos.getY() + fh, pos.getZ() + 1.0).inflate(0.004);
                    LevelRenderer.renderLineBox(poseStack, lineVc, flowBox,
                            isLavaFlow ? 1.0f : 0.30f, isLavaFlow ? 0.55f : 0.85f, isLavaFlow ? 0.20f : 1.0f, 0.38f);
                    continue;
                }
                if (pos.distToCenterSqr(player.getX(), player.getY(), player.getZ()) > maxDistSq) {
                    continue;
                }
                if (lineVc == null) {
                    lineVc = buf.getBuffer(RenderType.lines());
                }
                boolean hasUi = uiMap.containsKey(e.getKey());
                double inf = hasUi ? 0.009 : 0.004;
                boolean isPlant = (gm & BlockMechanicManager.GRAFT_PLANT_GROWTH) != 0;
                float r = isPlant ? 0.35f : 1.0f;
                float g = isPlant ? 0.95f : 0.80f;
                float b = isPlant ? 0.55f : 0.25f;
                LevelRenderer.renderLineBox(poseStack, lineVc, new AABB(pos).inflate(inf), r, g, b, alpha);
            }

            if (lineVc != null) {
                buf.endBatch(RenderType.lines());
            }
        } catch (Throwable ignored) {
        } finally {
            poseStack.popPose();
        }
    }

    @javax.annotation.Nullable
    private static VertexConsumer renderFlowingGraftedBlocks(Minecraft mc, Level level, Player player,
                                                             Map<Long, BlockMechanicManager.GraftEntry> physMap,
                                                             PoseStack poseStack, MultiBufferSource.BufferSource buf,
                                                             @javax.annotation.Nullable VertexConsumer vc,
                                                             float partialTick) {
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        float time = (level.getGameTime() + partialTick);

        for (Map.Entry<Long, BlockMechanicManager.GraftEntry> e : physMap.entrySet()) {
            BlockMechanicManager.GraftEntry ge = e.getValue();
            if (ge == null) {
                continue;
            }
            int gm = ge.graftMask();
            boolean isWater = (gm & BlockMechanicManager.GRAFT_FLOW_WATER) != 0;
            boolean isLava = (gm & BlockMechanicManager.GRAFT_FLOW_LAVA) != 0;
            if (!isWater && !isLava) {
                continue;
            }
            BlockPos pos = BlockPos.of(e.getKey());
            if (pos.distToCenterSqr(player.getX(), player.getY(), player.getZ()) > 48.0 * 48.0) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            if (vc == null) {
                vc = buf.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
            }

            int flowFlag = isLava ? BlockMechanicManager.GRAFT_FLOW_LAVA : BlockMechanicManager.GRAFT_FLOW_WATER;
            Vec3 flowDir = BlockMechanicManager.computeFlowVector(level, pos, flowFlag);
            boolean aboveFluid = BlockMechanicManager.hasGraftFlag(level, pos.above(), BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA);

            float h00 = aboveFluid ? 1.0f : computeCornerHeight(level, pos, 0, 0, flowFlag, flowDir, time);
            float h01 = aboveFluid ? 1.0f : computeCornerHeight(level, pos, 0, 1, flowFlag, flowDir, time);
            float h11 = aboveFluid ? 1.0f : computeCornerHeight(level, pos, 1, 1, flowFlag, flowDir, time);
            float h10 = aboveFluid ? 1.0f : computeCornerHeight(level, pos, 1, 0, flowFlag, flowDir, time);

            float scrollSpeed = isLava ? 0.016f : 0.055f;
            float scroll = (time * scrollSpeed) % 1.0f;
            int light = isLava ? LightTexture.FULL_BRIGHT : sampleLiquidLight(level, pos);

            float x0 = pos.getX();
            float y0 = pos.getY();
            float z0 = pos.getZ();
            float x1 = x0 + 1.0f;
            float z1 = z0 + 1.0f;

            // Top face: sloped liquid surface made 100% from the host block's own texture scrolling downstream
            if (!aboveFluid) {
                List<SpriteAndTint> topLayers = resolveFaceSprites(mc, level, pos, state, Direction.UP);
                for (int i = 0; i < topLayers.size(); i++) {
                    SpriteAndTint sat = topLayers.get(i);
                    int rgba = resolveAuthenticLiquidColorPacked(sat.tintColor(), isLava);
                    int r = (rgba >> 16) & 0xFF, g = (rgba >> 8) & 0xFF, b = rgba & 0xFF, a = (rgba >>> 24) & 0xFF;
                    float yOff = i * 0.001f;
                    emitScrollingTopQuad(vc, mat, norm, light, r, g, b, a,
                            x0, y0 + yOff, z0, x1, z1,
                            h00, h01, h11, h10,
                            sat.sprite(), flowDir, scroll);
                }
            }

            // Exposed side walls: host block's own side layers cascading downward (CCW outward winding)
            emitSideFaceWithLayers(mc, level, pos, state, Direction.NORTH, vc, mat, norm,
                    light, isLava, scroll, x1, y0, z0, x0, z0, h10, h00, 0.0f, 0.0f, -1.0f);
            emitSideFaceWithLayers(mc, level, pos, state, Direction.SOUTH, vc, mat, norm,
                    light, isLava, scroll, x0, y0, z1, x1, z1, h01, h11, 0.0f, 0.0f, 1.0f);
            emitSideFaceWithLayers(mc, level, pos, state, Direction.WEST, vc, mat, norm,
                    light, isLava, scroll, x0, y0, z0, x0, z1, h00, h01, -1.0f, 0.0f, 0.0f);
            emitSideFaceWithLayers(mc, level, pos, state, Direction.EAST, vc, mat, norm,
                    light, isLava, scroll, x1, y0, z1, x1, z0, h11, h10, 1.0f, 0.0f, 0.0f);

            // Bottom face if bottom is exposed air
            if (!BlockMechanicManager.hasGraftFlag(level, pos.below(), BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA)
                    && !level.getBlockState(pos.below()).isSolidRender(level, pos.below())) {
                List<SpriteAndTint> botLayers = resolveFaceSprites(mc, level, pos, state, Direction.DOWN);
                for (int i = 0; i < botLayers.size(); i++) {
                    SpriteAndTint sat = botLayers.get(i);
                    int rgba = resolveAuthenticLiquidColorPacked(sat.tintColor(), isLava);
                    int r = (rgba >> 16) & 0xFF, g = (rgba >> 8) & 0xFF, b = rgba & 0xFF, a = (rgba >>> 24) & 0xFF;
                    TextureAtlasSprite s = sat.sprite();
                    if (s == null) {
                        continue;
                    }
                    float yBotFace = y0 + 0.002f - i * 0.001f;
                    emitQuadUV(vc, mat, norm, light, r, g, b, a,
                            x0, yBotFace, z1, x0, yBotFace, z0, x1, yBotFace, z0, x1, yBotFace, z1,
                            0.0f, -1.0f, 0.0f,
                            s.getU0(), s.getV1(), s.getU0(), s.getV0(), s.getU1(), s.getV0(), s.getU1(), s.getV1());
                }
            }
        }
        return vc;
    }

    private static void collectTransparencySwappedBlocks(Level level, Player player,
                                                       Map<Long, BlockMechanicManager.GraftEntry> physMap,
                                                       Map<Long, Integer> maskMap) {
        TRANSPARENCY_POS_SCRATCH.clear();
        OPAQUE_LIST_SCRATCH.clear();
        TRANSPARENT_LIST_SCRATCH.clear();
        for (var e : maskMap.entrySet()) {
            if ((e.getValue() & (BlockMechanicManager.BLOCK_OPACITY | BlockMechanicManager.BLOCK_TRANSPARENCY)) != 0) {
                TRANSPARENCY_POS_SCRATCH.add(e.getKey());
            }
        }
        for (var e : physMap.entrySet()) {
            if (e.getValue() != null && (e.getValue().graftMask() & (BlockMechanicManager.GRAFT_TRANSPARENT | BlockMechanicManager.GRAFT_OPAQUE)) != 0) {
                TRANSPARENCY_POS_SCRATCH.add(e.getKey());
            }
        }
        if (TRANSPARENCY_POS_SCRATCH.isEmpty()) {
            return;
        }
        for (long packed : TRANSPARENCY_POS_SCRATCH) {
            BlockPos pos = BlockPos.of(packed);
            if (pos.distToCenterSqr(player.getX(), player.getY(), player.getZ()) > 192.0 * 192.0) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            int mask = maskMap.getOrDefault(packed, 0);
            BlockMechanicManager.GraftEntry ge = physMap.get(packed);
            int gm = ge != null ? ge.graftMask() : 0;
            if ((gm & (BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA)) != 0) {
                continue;
            }
            boolean makeTransparent = (mask & BlockMechanicManager.BLOCK_OPACITY) != 0
                    || (gm & BlockMechanicManager.GRAFT_TRANSPARENT) != 0;
            boolean makeOpaque = !makeTransparent && ((mask & BlockMechanicManager.BLOCK_TRANSPARENCY) != 0
                    || (gm & BlockMechanicManager.GRAFT_OPAQUE) != 0);
            if (makeTransparent) {
                TRANSPARENT_LIST_SCRATCH.add(pos);
            } else if (makeOpaque) {
                OPAQUE_LIST_SCRATCH.add(pos);
            }
        }
    }

    private static boolean shouldCullTransparentFace(Level level, BlockPos nbPos) {
        return BlockMechanicManager.hasFlag(level, nbPos, BlockMechanicManager.BLOCK_OPACITY)
                || BlockMechanicManager.hasGraftFlag(level, nbPos, BlockMechanicManager.GRAFT_TRANSPARENT);
    }

    private static boolean shouldCullOpaqueFace(Level level, BlockPos nbPos) {
        return BlockMechanicManager.hasFlag(level, nbPos, BlockMechanicManager.BLOCK_TRANSPARENCY)
                || BlockMechanicManager.hasGraftFlag(level, nbPos, BlockMechanicManager.GRAFT_OPAQUE)
                || level.getBlockState(nbPos).isSolidRender(level, nbPos);
    }

    @javax.annotation.Nullable
    private static VertexConsumer renderTransparentSwappedBlocks(Minecraft mc, Level level,
                                                                 PoseStack poseStack, MultiBufferSource.BufferSource buf,
                                                                 @javax.annotation.Nullable VertexConsumer vc) {
        if (TRANSPARENT_LIST_SCRATCH.isEmpty()) {
            return vc;
        }
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        for (BlockPos pos : TRANSPARENT_LIST_SCRATCH) {
            BlockState state = level.getBlockState(pos);
            if (vc == null) {
                vc = buf.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
            }
            float x0 = pos.getX() + 0.002f;
            float y0 = pos.getY() + 0.002f;
            float z0 = pos.getZ() + 0.002f;
            float x1 = pos.getX() + 0.998f;
            float y1 = pos.getY() + 0.998f;
            float z1 = pos.getZ() + 0.998f;
            int light = sampleLiquidLight(level, pos);
            for (Direction dir : ALL_DIRS) {
                MUT_SAMPLE.setWithOffset(pos, dir);
                if (shouldCullTransparentFace(level, MUT_SAMPLE)) {
                    continue;
                }
                SpriteAndTint sat = resolveFaceSprites(mc, level, pos, state, dir).get(0);
                TextureAtlasSprite sp = sat.sprite();
                int tint = sat.tintColor();
                int r = tint == -1 ? 195 : (((tint >> 16) & 0xFF) * 195 / 255);
                int g = tint == -1 ? 235 : (((tint >> 8) & 0xFF) * 235 / 255);
                int b = tint == -1 ? 255 : (tint & 0xFF);
                emitBlockBoxFace(vc, mat, norm, light, r, g, b, 42, x0, y0, z0, x1, y1, z1, dir, sp);
            }
        }
        return vc;
    }

    private static void emitBlockBoxFace(VertexConsumer vc, Matrix4f mat, Matrix3f norm, int light,
                                         int r, int g, int b, int a,
                                         float x0, float y0, float z0, float x1, float y1, float z1,
                                         Direction dir, @javax.annotation.Nullable TextureAtlasSprite sp) {
        if (sp == null) {
            return;
        }
        float u0 = sp.getU0(), u1 = sp.getU1(), v0 = sp.getV0(), v1 = sp.getV1();
        switch (dir) {
            case UP -> emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, u0, v0, u0, v1, u1, v1, u1, v0);
            case DOWN -> emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0, u0, v1, u0, v0, u1, v0, u1, v1);
            case NORTH -> emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, 0, 0, -1, u0, v0, u0, v1, u1, v1, u1, v0);
            case SOUTH -> emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, 0, 0, 1, u0, v0, u0, v1, u1, v1, u1, v0);
            case WEST -> emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, -1, 0, 0, u0, v0, u0, v1, u1, v1, u1, v0);
            case EAST -> emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, 1, 0, 0, u0, v0, u0, v1, u1, v1, u1, v0);
        }
    }

    private record SpriteAndTint(TextureAtlasSprite sprite, int tintColor) {
    }

    private static List<SpriteAndTint> resolveFaceSprites(Minecraft mc, Level level, BlockPos pos,
                                                          BlockState state, Direction face) {
        FACE_SAMPLE_RAND.setSeed(pos.asLong() ^ (face == null ? 7L : face.ordinal()));
        BakedModel model = mc.getBlockRenderer().getBlockModel(state);
        List<BakedQuad> quads = List.of();
        try {
            quads = model.getQuads(state, face, FACE_SAMPLE_RAND, ModelData.EMPTY, null);
            if ((quads == null || quads.isEmpty()) && face != Direction.UP) {
                quads = model.getQuads(state, Direction.UP, FACE_SAMPLE_RAND, ModelData.EMPTY, null);
            }
            if (quads == null || quads.isEmpty()) {
                quads = model.getQuads(state, null, FACE_SAMPLE_RAND, ModelData.EMPTY, null);
            }
        } catch (Throwable ignored) {
            quads = List.of();
        }
        if (quads != null && !quads.isEmpty()) {
            List<SpriteAndTint> result = new java.util.ArrayList<>(quads.size());
            for (BakedQuad quad : quads) {
                if (quad == null) {
                    continue;
                }
                TextureAtlasSprite qs = quad.getSprite();
                if (qs == null) {
                    continue;
                }
                int tint = quad.isTinted() ? mc.getBlockColors().getColor(state, level, pos, quad.getTintIndex()) : -1;
                result.add(new SpriteAndTint(qs, tint));
            }
            if (!result.isEmpty()) {
                return result;
            }
        }
        TextureAtlasSprite particle = null;
        try {
            particle = model.getParticleIcon(ModelData.EMPTY);
        } catch (Throwable ignored) {
        }
        if (particle == null) {
            particle = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(MissingTextureAtlasSprite.getLocation());
        }
        return java.util.List.of(new SpriteAndTint(particle, -1));
    }

    private static int resolveAuthenticLiquidColorPacked(int rawTint, boolean isLava) {
        int baseR = rawTint == -1 ? 255 : (rawTint >> 16) & 0xFF;
        int baseG = rawTint == -1 ? 255 : (rawTint >> 8) & 0xFF;
        int baseB = rawTint == -1 ? 255 : rawTint & 0xFF;
        if (isLava) {
            int br = Math.min(255, (int) (baseR * 1.08f + 16));
            int bg = Math.min(255, (int) (baseG * 0.96f + 6));
            int bb = (int) (baseB * 0.88f);
            return (0xFF << 24) | (br << 16) | (bg << 8) | bb;
        }
        return (242 << 24) | (baseR << 16) | (baseG << 8) | baseB;
    }

    private static int sampleLiquidLight(Level level, BlockPos pos) {
        int bestBlock = 0;
        int bestSky = 0;
        int px = pos.getX(), py = pos.getY(), pz = pos.getZ();
        MUT_SAMPLE.set(px, py, pz);
        int packed = LevelRenderer.getLightColor(level, MUT_SAMPLE);
        bestBlock = Math.max(bestBlock, LightTexture.block(packed));
        bestSky = Math.max(bestSky, LightTexture.sky(packed));
        for (Direction d : ALL_DIRS) {
            if (d == Direction.DOWN) {
                continue;
            }
            MUT_SAMPLE.setWithOffset(pos, d);
            packed = LevelRenderer.getLightColor(level, MUT_SAMPLE);
            bestBlock = Math.max(bestBlock, LightTexture.block(packed));
            bestSky = Math.max(bestSky, LightTexture.sky(packed));
        }
        return LightTexture.pack(bestBlock, bestSky);
    }

    private static float computeCornerHeight(Level level, BlockPos pos, int dx, int dz,
                                             int flowFlag, Vec3 flowDir, float time) {
        int totalWeight = 0;
        float totalHeight = 0.0f;
        int px = pos.getX(), py = pos.getY(), pz = pos.getZ();
        for (int ox = dx - 1; ox <= dx; ox++) {
            for (int oz = dz - 1; oz <= dz; oz++) {
                MUT_SAMPLE.set(px + ox, py + 1, pz + oz);
                if (BlockMechanicManager.hasGraftFlag(level, MUT_SAMPLE,
                        BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA)) {
                    return 1.0f;
                }
                MUT_SAMPLE.set(px + ox, py, pz + oz);
                if (BlockMechanicManager.hasGraftFlag(level, MUT_SAMPLE, flowFlag)) {
                    float h = BlockMechanicManager.getFluidVisualHeight(level, MUT_SAMPLE);
                    int w = BlockMechanicManager.getFlowLevel(level, MUT_SAMPLE) >= 8 ? 10 : 1;
                    totalHeight += h * w;
                    totalWeight += w;
                } else if (!level.getBlockState(MUT_SAMPLE).isSolidRender(level, MUT_SAMPLE)) {
                    totalHeight += 0.08f;
                    totalWeight += 1;
                }
            }
        }
        float baseH = totalWeight > 0 ? totalHeight / totalWeight : BlockMechanicManager.getFluidVisualHeight(level, pos);
        boolean isLava = flowFlag == BlockMechanicManager.GRAFT_FLOW_LAVA;
        float freq = isLava ? 0.13f : 0.24f;
        float amp = isLava ? 0.015f : 0.020f;
        float phase = (float) ((pos.getX() + dx) * (flowDir.x + 0.65) + (pos.getZ() + dz) * (flowDir.z + 0.65));
        float ripple = amp * Mth.sin(time * freq - phase * 2.1f);
        return Mth.clamp(baseH + ripple, 0.06f, 0.98f);
    }

    private static void emitScrollingTopQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm, int light,
                                             int r, int g, int b, int a,
                                             float x0, float y0, float z0, float x1, float z1,
                                             float h00, float h01, float h11, float h10,
                                             @javax.annotation.Nullable TextureAtlasSprite sprite, Vec3 flowDir, float scroll) {
        if (sprite == null) {
            return;
        }
        float bu0 = sprite.getU0();
        float bu1 = sprite.getU1();
        float bv0 = sprite.getV0();
        float bv1 = sprite.getV1();

        if (Math.abs(flowDir.x) < 0.05 && Math.abs(flowDir.z) < 0.05) {
            emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    x0, y0 + h00, z0, x0, y0 + h01, z1, x1, y0 + h11, z1, x1, y0 + h10, z0,
                    0.0f, 1.0f, 0.0f,
                    bu0, bv0, bu0, bv1, bu1, bv1, bu1, bv0);
            return;
        }

        if (Math.abs(flowDir.x) >= Math.abs(flowDir.z)) {
            float p = flowDir.x >= 0 ? scroll : (1.0f - scroll);
            if (p < 0.003f || p > 0.997f) {
                emitQuadUV(vc, mat, norm, light, r, g, b, a,
                        x0, y0 + h00, z0, x0, y0 + h01, z1, x1, y0 + h11, z1, x1, y0 + h10, z0,
                        0.0f, 1.0f, 0.0f,
                        bu0, bv0, bu0, bv1, bu1, bv1, bu1, bv0);
                return;
            }
            float xm = x0 + p;
            float hm0 = Mth.lerp(p, h00, h10);
            float hm1 = Mth.lerp(p, h01, h11);
            float um = Mth.lerp(1.0f - p, bu0, bu1);
            emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    x0, y0 + h00, z0, x0, y0 + h01, z1, xm, y0 + hm1, z1, xm, y0 + hm0, z0,
                    0.0f, 1.0f, 0.0f,
                    um, bv0, um, bv1, bu1, bv1, bu1, bv0);
            emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    xm, y0 + hm0, z0, xm, y0 + hm1, z1, x1, y0 + h11, z1, x1, y0 + h10, z0,
                    0.0f, 1.0f, 0.0f,
                    bu0, bv0, bu0, bv1, um, bv1, um, bv0);
        } else {
            float p = flowDir.z >= 0 ? scroll : (1.0f - scroll);
            if (p < 0.003f || p > 0.997f) {
                emitQuadUV(vc, mat, norm, light, r, g, b, a,
                        x0, y0 + h00, z0, x0, y0 + h01, z1, x1, y0 + h11, z1, x1, y0 + h10, z0,
                        0.0f, 1.0f, 0.0f,
                        bu0, bv0, bu0, bv1, bu1, bv1, bu1, bv0);
                return;
            }
            float zm = z0 + p;
            float h0m = Mth.lerp(p, h00, h01);
            float h1m = Mth.lerp(p, h10, h11);
            float vm = Mth.lerp(1.0f - p, bv0, bv1);
            emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    x0, y0 + h00, z0, x0, y0 + h0m, zm, x1, y0 + h1m, zm, x1, y0 + h10, z0,
                    0.0f, 1.0f, 0.0f,
                    bu0, vm, bu0, bv1, bu1, bv1, bu1, vm);
            emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    x0, y0 + h0m, zm, x0, y0 + h01, z1, x1, y0 + h11, z1, x1, y0 + h1m, zm,
                    0.0f, 1.0f, 0.0f,
                    bu0, bv0, bu0, vm, bu1, vm, bu1, bv0);
        }
    }

    private static void emitSideFaceWithLayers(Minecraft mc, Level level, BlockPos pos, BlockState state,
                                               Direction dir, VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                               int light, boolean isLava, float scroll,
                                               float sx0, float baseY, float sz0, float sx1, float sz1,
                                               float hStart, float hEnd,
                                               float nx, float ny, float nz) {
        BlockPos nb = pos.relative(dir);
        if (level.getBlockState(nb).isSolidRender(level, nb)) {
            return;
        }
        float nbH = 0.0f;
        if (BlockMechanicManager.hasGraftFlag(level, nb, BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA)) {
            nbH = BlockMechanicManager.getFluidVisualHeight(level, nb);
            if (nbH >= Math.max(hStart, hEnd) - 0.01f) {
                return;
            }
        }
        float yTop0 = baseY + Math.max(nbH, hStart);
        float yTop1 = baseY + Math.max(nbH, hEnd);
        float yBot = baseY + nbH;

        List<SpriteAndTint> layers = resolveFaceSprites(mc, level, pos, state, dir);
        for (int i = 0; i < layers.size(); i++) {
            SpriteAndTint sat = layers.get(i);
            int rgba = resolveAuthenticLiquidColorPacked(sat.tintColor(), isLava);
            int r = (rgba >> 16) & 0xFF, g = (rgba >> 8) & 0xFF, b = rgba & 0xFF, a = (rgba >>> 24) & 0xFF;
            float off = i * 0.001f;
            emitScrollingLiquidSideQuad(vc, mat, norm, light, r, g, b, a,
                    sx0 + nx * off, baseY, sz0 + nz * off,
                    sx1 + nx * off, sz1 + nz * off,
                    yTop0, yTop1, yBot,
                    sat.sprite(), scroll, nx, ny, nz);
        }
    }

    private static void emitScrollingLiquidSideQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                                    int light, int r, int g, int b, int a,
                                                    float sx0, float baseY, float sz0, float sx1, float sz1,
                                                    float yTop0, float yTop1, float yBot,
                                                    @javax.annotation.Nullable TextureAtlasSprite sprite, float scroll,
                                                    float nx, float ny, float nz) {
        if (sprite == null) {
            return;
        }
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        float ySplit = baseY + (1.0f - scroll);
        float yTopMin = Math.min(yTop0, yTop1);

        if (ySplit > yBot + 0.005f && ySplit < yTopMin - 0.005f) {
            float vTop0 = Mth.lerp(Mth.clamp(2.0f - (yTop0 - baseY) - scroll, 0.0f, 1.0f), v0, v1);
            float vTop1 = Mth.lerp(Mth.clamp(2.0f - (yTop1 - baseY) - scroll, 0.0f, 1.0f), v0, v1);
            emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    sx0, yTop0, sz0,
                    sx0, ySplit, sz0,
                    sx1, ySplit, sz1,
                    sx1, yTop1, sz1,
                    nx, ny, nz,
                    u0, vTop0, u0, v1, u1, v1, u1, vTop1);
            float vBot = Mth.lerp(Mth.clamp(1.0f - (yBot - baseY) - scroll, 0.0f, 1.0f), v0, v1);
            emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    sx0, ySplit, sz0,
                    sx0, yBot, sz0,
                    sx1, yBot, sz1,
                    sx1, ySplit, sz1,
                    nx, ny, nz,
                    u0, v0, u0, vBot, u1, vBot, u1, v0);
        } else if (ySplit <= yBot + 0.005f) {
            float vTop0 = Mth.lerp(Mth.clamp(2.0f - (yTop0 - baseY) - scroll, 0.0f, 1.0f), v0, v1);
            float vTop1 = Mth.lerp(Mth.clamp(2.0f - (yTop1 - baseY) - scroll, 0.0f, 1.0f), v0, v1);
            float vBot = Mth.lerp(Mth.clamp(2.0f - (yBot - baseY) - scroll, 0.0f, 1.0f), v0, v1);
            emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    sx0, yTop0, sz0,
                    sx0, yBot, sz0,
                    sx1, yBot, sz1,
                    sx1, yTop1, sz1,
                    nx, ny, nz,
                    u0, vTop0, u0, vBot, u1, vBot, u1, vTop1);
        } else {
            float vTop0 = Mth.lerp(Mth.clamp(1.0f - (yTop0 - baseY) - scroll, 0.0f, 1.0f), v0, v1);
            float vTop1 = Mth.lerp(Mth.clamp(1.0f - (yTop1 - baseY) - scroll, 0.0f, 1.0f), v0, v1);
            float vBot = Mth.lerp(Mth.clamp(1.0f - (yBot - baseY) - scroll, 0.0f, 1.0f), v0, v1);
            emitQuadUV(vc, mat, norm, light, r, g, b, a,
                    sx0, yTop0, sz0,
                    sx0, yBot, sz0,
                    sx1, yBot, sz1,
                    sx1, yTop1, sz1,
                    nx, ny, nz,
                    u0, vTop0, u0, vBot, u1, vBot, u1, vTop1);
        }
    }

    private static void emitQuadUV(VertexConsumer vc, Matrix4f mat, Matrix3f norm, int light,
                                   int r, int g, int b, int a,
                                   float x0, float y0, float z0,
                                   float x1, float y1, float z1,
                                   float x2, float y2, float z2,
                                   float x3, float y3, float z3,
                                   float nx, float ny, float nz,
                                   float u0, float v0, float u1, float v1,
                                   float u2, float v2, float u3, float v3) {
        Meshes.normal(Meshes.vertex(vc, mat, x0, y0, z0).setColor(r, g, b, a).setUv(u0, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x1, y1, z1).setColor(r, g, b, a).setUv(u1, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x2, y2, z2).setColor(r, g, b, a).setUv(u2, v2)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x3, y3, z3).setColor(r, g, b, a).setUv(u3, v3)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
    }
}
