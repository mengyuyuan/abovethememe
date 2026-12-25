package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

import javax.annotation.Nullable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

/**
 * System 5 — Fourth Wall & Cross-Save Manuscript Clipboard:
 * - Registers /oob_author_redact <eventId> for clickable chat redaction links
 * - Exports & imports compressed .nbt manuscripts in <gamedir>/oob_manuscripts/
 *   so players can port custom items, Entity Draft pages, Causality Rules, Recipes,
 *   and player-forged OOB anomalies across saves.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class AuthorFourthWallManager {

    private AuthorFourthWallManager() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("oob_author_redact")
                        .requires(src -> src.getEntity() instanceof ServerPlayer sp
                                && AuthorBrushItem.hasAuthorBrushInInventory(sp))
                        .then(Commands.argument("eventId", IntegerArgumentType.integer(1))
                                .executes(ctx -> {
                                    ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                    int id = IntegerArgumentType.getInteger(ctx, "eventId");
                                    return AuthorRollbackManager.redactChatEvent(sp, id) ? 1 : 0;
                                }))
        );
    }

    public static Path getClipboardDir() {
        return FMLPaths.GAMEDIR.get().resolve("oob_manuscripts");
    }

    public static List<String> listClipboardFiles() {
        Path dir = getClipboardDir();
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        List<String> files = new ArrayList<>();
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".nbt"))
                    .sorted()
                    .limit(32)
                    .forEach(p -> files.add(p.getFileName().toString()));
        } catch (Exception ignored) {
        }
        return files;
    }

    private static String sanitizeFilename(String raw) {
        String base = (raw == null || raw.isBlank()) ? "manuscript" : raw.trim();
        base = base.replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
        if (base.isEmpty()) base = "manuscript";
        if (!base.endsWith(".nbt")) base += ".nbt";
        return base;
    }

    public static boolean exportClipboard(MinecraftServer server, ServerPlayer actor, String exportType, String name) {
        if (!RealityLogRewriter.hasPermission(server, actor)) {
            return false;
        }
        try {
            Path dir = getClipboardDir();
            Files.createDirectories(dir);
            String file = sanitizeFilename(name);
            Path target = dir.resolve(file).normalize();
            if (!target.startsWith(dir.normalize())) {
                return false;
            }

            CompoundTag root = new CompoundTag();
            root.putString("format", "oob_manuscript_v1");
            root.putString("author", actor.getName().getString());

            if ("OFFHAND_ITEM".equalsIgnoreCase(exportType)) {
                InteractionHand other = actor.getMainHandItem().getItem() instanceof AuthorBrushItem
                        ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
                ItemStack st = actor.getItemInHand(other);
                if (st.isEmpty() || st.getItem() instanceof AuthorBrushItem) {
                    actor.displayClientMessage(Component.literal("⚠ 副手没有可导出的物品/手稿页！")
                            .withStyle(ChatFormatting.RED), true);
                    return false;
                }
                CompoundTag itemTag = new CompoundTag();
                st.save(itemTag);
                root.putString("kind", "ITEM");
                root.put("item", itemTag);
            } else {
                AuthorManuscriptWorldData data = AuthorManuscriptWorldData.get(server);
                root.putString("kind", "WORLD_BUNDLE");
                if (!"ALL_ANOMALIES".equalsIgnoreCase(exportType)) {
                    ListTag cr = new ListTag();
                    for (var r : data.getCausalityRules()) cr.add(r.toTag());
                    root.put("causalityRules", cr);

                    ListTag rc = new ListTag();
                    for (var r : data.getCustomRecipes()) rc.add(r.toTag());
                    root.put("customRecipes", rc);

                    ListTag dr = new ListTag();
                    for (var d : data.getDropOverrides()) dr.add(d.toTag());
                    root.put("dropOverrides", dr);

                    ListTag sp = new ListTag();
                    for (var s : data.getSpeciesRules().values()) sp.add(s.toTag());
                    root.put("speciesRules", sp);

                    ListTag ba = new ListTag();
                    for (var b : data.getBlockAnnotations().values()) ba.add(b.toTag());
                    root.put("blockAnnotations", ba);
                }
                ListTag an = new ListTag();
                for (var a : data.getCustomAnomalies()) an.add(a.toTag());
                root.put("customAnomalies", an);
            }

            NbtIo.writeCompressed(root, target.toFile());
            actor.displayClientMessage(Component.literal("✦ [跨存档导出] 已将手稿写至硬盘 oob_manuscripts/" + file)
                    .withStyle(ChatFormatting.GOLD), true);
            return true;
        } catch (Exception e) {
            AboveTheMemeMod.LOGGER.warn("Failed to export OOB manuscript", e);
            return false;
        }
    }

    // Match the decoded NBT budget of the newer ports, including compressed lists and arrays.
    static CompoundTag readClipboard(Path target) throws java.io.IOException {
        try (var raw = Files.newInputStream(target);
             var gzip = new java.util.zip.GZIPInputStream(raw);
             var input = new java.io.DataInputStream(new java.io.BufferedInputStream(gzip))) {
            return NbtIo.read(input, new net.minecraft.nbt.NbtAccounter(32L << 20));
        }
    }

    public static boolean importClipboard(MinecraftServer server, ServerPlayer actor, String filename) {
        if (!RealityLogRewriter.hasPermission(server, actor) || filename == null || filename.isBlank()) {
            return false;
        }
        try {
            Path dir = getClipboardDir().normalize();
            Path target = dir.resolve(Path.of(filename).getFileName()).normalize();
            if (!target.startsWith(dir) || !Files.isRegularFile(target)) {
                return false;
            }
            CompoundTag root = readClipboard(target);
            String kind = root.getString("kind");
            if ("ITEM".equals(kind) && root.contains("item", Tag.TAG_COMPOUND)) {
                if (server.isDedicatedServer() && !actor.isCreative() && !actor.hasPermissions(4)) {
                    actor.displayClientMessage(Component.literal("⚠ 联机模式下跨存档物品导入仅限创造/最高管理员(OP 4)使用，以防复制物品")
                            .withStyle(ChatFormatting.RED), true);
                    return false;
                }
                ItemStack stack = ItemStack.of(root.getCompound("item"));
                if (!stack.isEmpty()) {
                    if (!actor.getInventory().add(stack)) {
                        actor.drop(stack, false);
                    }
                    actor.displayClientMessage(Component.literal("✦ [跨存档导入] 已还原物品「" + stack.getHoverName().getString() + "」")
                            .withStyle(ChatFormatting.GOLD), true);
                    return true;
                }
            } else {
                AuthorManuscriptWorldData data = AuthorManuscriptWorldData.get(server);
                int imported = 0;
                if (root.contains("causalityRules", Tag.TAG_LIST)) {
                    ListTag cr = root.getList("causalityRules", Tag.TAG_COMPOUND);
                    for (int i = 0; i < cr.size(); i++) {
                        data.addCausalityRule(AuthorManuscriptWorldData.CausalityRule.fromTag(cr.getCompound(i)));
                        imported++;
                    }
                }
                if (root.contains("customRecipes", Tag.TAG_LIST)) {
                    ListTag rc = root.getList("customRecipes", Tag.TAG_COMPOUND);
                    for (int i = 0; i < rc.size(); i++) {
                        data.addCustomRecipe(AuthorManuscriptWorldData.CustomAuthorRecipe.fromTag(rc.getCompound(i)));
                        imported++;
                    }
                }
                if (root.contains("dropOverrides", Tag.TAG_LIST)) {
                    ListTag dr = root.getList("dropOverrides", Tag.TAG_COMPOUND);
                    for (int i = 0; i < dr.size(); i++) {
                        data.addDropOverride(AuthorManuscriptWorldData.DropOverrideRule.fromTag(dr.getCompound(i)));
                        imported++;
                    }
                }
                if (root.contains("customAnomalies", Tag.TAG_LIST)) {
                    ListTag an = root.getList("customAnomalies", Tag.TAG_COMPOUND);
                    for (int i = 0; i < an.size(); i++) {
                        data.addOrUpdateCustomAnomaly(AuthorManuscriptWorldData.CustomAnomalyArchiveRecord.fromTag(an.getCompound(i)));
                        imported++;
                    }
                }
                if (root.contains("speciesRules", Tag.TAG_LIST)) {
                    ListTag sp = root.getList("speciesRules", Tag.TAG_COMPOUND);
                    for (int i = 0; i < sp.size(); i++) {
                        var sr = AuthorManuscriptWorldData.SpeciesRule.fromTag(sp.getCompound(i));
                        AuthorSpeciesRuleManager.putAndApplySpeciesRule(server, sr);
                        imported++;
                    }
                }
                if (root.contains("blockAnnotations", Tag.TAG_LIST)) {
                    ListTag ba = root.getList("blockAnnotations", Tag.TAG_COMPOUND);
                    for (int i = 0; i < ba.size(); i++) {
                        data.putBlockAnnotation(AuthorManuscriptWorldData.BlockAnnotation.fromTag(ba.getCompound(i)));
                        imported++;
                    }
                }
                actor.displayClientMessage(Component.literal("✦ [跨存档导入] 已合并 " + imported + " 条规则/配方/收容物设定！")
                        .withStyle(ChatFormatting.GOLD), true);
                return imported > 0;
            }
        } catch (Exception e) {
            AboveTheMemeMod.LOGGER.warn("Failed to import OOB manuscript", e);
        }
        return false;
    }
}
