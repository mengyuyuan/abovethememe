package com.abovethememe.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persists MEME-005 Author's Brush extended reality constructs:
 * - Causality Rules (IF -> THEN world laws)
 * - Chapter Bookmarks (region block snapshots)
 * - World Block Annotations (indestructible / script trigger / infinite container)
 * - Custom Dynamic Crafting Recipes & Drop Table Overrides
 * - Player-Authored OOB Anomaly Archive Records
 */
public class AuthorManuscriptWorldData extends SavedData {
    private static final String DATA_NAME = "abovethememe_author_manuscripts";
    public static final int MAX_BOOKMARKS = 12;

    public record CausalityRule(
            String id,
            String name,
            String triggerType,
            String targetFilter,
            String actionType,
            String actionParam,
            boolean enabled
    ) {
        public CausalityRule withEnabled(boolean next) {
            return new CausalityRule(id, name, triggerType, targetFilter, actionType, actionParam, next);
        }

        public CompoundTag toTag() {
            CompoundTag t = new CompoundTag();
            t.putString("id", id);
            t.putString("name", name);
            t.putString("trigger", triggerType);
            t.putString("filter", targetFilter);
            t.putString("action", actionType);
            t.putString("param", actionParam);
            t.putBoolean("enabled", enabled);
            return t;
        }

        public static CausalityRule fromTag(CompoundTag t) {
            return new CausalityRule(
                    t.getString("id"),
                    t.getString("name"),
                    t.getString("trigger"),
                    t.getString("filter"),
                    t.getString("action"),
                    t.getString("param"),
                    !t.contains("enabled") || t.getBoolean("enabled")
            );
        }
    }

    public record SavedBlockSnapshot(
            int x,
            int y,
            int z,
            CompoundTag stateTag,
            @Nullable CompoundTag beTag
    ) {
        public CompoundTag toTag() {
            CompoundTag t = new CompoundTag();
            t.putInt("x", x);
            t.putInt("y", y);
            t.putInt("z", z);
            t.put("state", stateTag.copy());
            if (beTag != null) {
                t.put("be", beTag.copy());
            }
            return t;
        }

        public static SavedBlockSnapshot fromTag(CompoundTag t) {
            return new SavedBlockSnapshot(
                    t.getInt("x"),
                    t.getInt("y"),
                    t.getInt("z"),
                    t.getCompound("state"),
                    t.contains("be", Tag.TAG_COMPOUND) ? t.getCompound("be") : null
            );
        }
    }

    public record ChapterBookmark(
            String id,
            String name,
            String dimensionId,
            int centerX,
            int centerY,
            int centerZ,
            int radius,
            List<SavedBlockSnapshot> blocks
    ) {
        public CompoundTag toTag() {
            CompoundTag t = new CompoundTag();
            t.putString("id", id);
            t.putString("name", name);
            t.putString("dim", dimensionId);
            t.putInt("cx", centerX);
            t.putInt("cy", centerY);
            t.putInt("cz", centerZ);
            t.putInt("r", radius);
            ListTag list = new ListTag();
            for (SavedBlockSnapshot b : blocks) {
                list.add(b.toTag());
            }
            t.put("blocks", list);
            return t;
        }

        public static ChapterBookmark fromTag(CompoundTag t) {
            ListTag list = t.getList("blocks", Tag.TAG_COMPOUND);
            List<SavedBlockSnapshot> blocks = new ArrayList<>(list.size());
            for (int i = 0; i < list.size(); i++) {
                blocks.add(SavedBlockSnapshot.fromTag(list.getCompound(i)));
            }
            return new ChapterBookmark(
                    t.getString("id"),
                    t.getString("name"),
                    t.getString("dim"),
                    t.getInt("cx"),
                    t.getInt("cy"),
                    t.getInt("cz"),
                    t.getInt("r"),
                    blocks
            );
        }
    }

    public record BlockAnnotation(
            String dim,
            BlockPos pos,
            String mode,
            String scriptOrLabel,
            @Nullable UUID ownerUuid,
            @Nullable ListTag containerTemplate,
            @Nullable CompoundTag refillState
    ) {
        public BlockAnnotation(String dim, BlockPos pos, String mode, String label, @Nullable UUID owner, @Nullable ListTag stock) {
            this(dim, pos, mode, label, owner, stock, null);
        }

        public CompoundTag toTag() {
            CompoundTag t = new CompoundTag();
            t.putString("dim", dim);
            t.putLong("pos", pos.asLong());
            t.putString("mode", mode);
            t.putString("label", scriptOrLabel);
            if (ownerUuid != null) {
                t.putUUID("owner", ownerUuid);
            }
            if (refillState != null) t.put("refillState", refillState.copy());
            if (containerTemplate != null) {
                t.put("tpl", containerTemplate.copy());
            }
            return t;
        }

        public static BlockAnnotation fromTag(CompoundTag t) {
            return new BlockAnnotation(
                    t.getString("dim"),
                    BlockPos.of(t.getLong("pos")),
                    t.getString("mode"),
                    t.getString("label"),
                    t.hasUUID("owner") ? t.getUUID("owner") : null,
                    t.contains("tpl", Tag.TAG_LIST) ? t.getList("tpl", Tag.TAG_COMPOUND).copy() : null,
                    t.contains("refillState", Tag.TAG_COMPOUND) ? t.getCompound("refillState").copy() : null
            );
        }
    }

    public record CustomAuthorRecipe(
            String id,
            String name,
            boolean shapeless,
            List<String> ingredients,
            CompoundTag resultStackTag
    ) {
        public CompoundTag toTag() {
            CompoundTag t = new CompoundTag();
            t.putString("id", id);
            t.putString("name", name);
            t.putBoolean("shapeless", shapeless);
            ListTag ing = new ListTag();
            for (String s : ingredients) {
                ing.add(StringTag.valueOf(s == null ? "" : s));
            }
            t.put("ingredients", ing);
            t.put("result", resultStackTag.copy());
            return t;
        }

        public static CustomAuthorRecipe fromTag(CompoundTag t) {
            ListTag ingList = t.getList("ingredients", Tag.TAG_STRING);
            List<String> ings = new ArrayList<>(ingList.size());
            for (int i = 0; i < ingList.size(); i++) {
                ings.add(ingList.getString(i));
            }
            return new CustomAuthorRecipe(
                    t.getString("id"),
                    t.getString("name"),
                    t.getBoolean("shapeless"),
                    ings,
                    t.getCompound("result").copy()
            );
        }
    }

    public record DropOverrideRule(
            String id,
            String targetType,
            String targetId,
            CompoundTag dropStackTag,
            float chance,
            boolean replaceExisting
    ) {
        public CompoundTag toTag() {
            CompoundTag t = new CompoundTag();
            t.putString("id", id);
            t.putString("targetType", targetType);
            t.putString("targetId", targetId);
            t.put("drop", dropStackTag.copy());
            t.putFloat("chance", chance);
            t.putBoolean("replace", replaceExisting);
            return t;
        }

        public static DropOverrideRule fromTag(CompoundTag t) {
            return new DropOverrideRule(
                    t.getString("id"),
                    t.getString("targetType"),
                    t.getString("targetId"),
                    t.getCompound("drop").copy(),
                    t.contains("chance") ? t.getFloat("chance") : 1.0f,
                    t.getBoolean("replace")
            );
        }
    }

    public record CustomAnomalyArchiveRecord(
            String code,
            String title,
            String tierLabel,
            int tierColorRgb,
            String surfaceText,
            String truthText,
            String itemId,
            int flags,
            String script
    ) {
        public CompoundTag toTag() {
            CompoundTag t = new CompoundTag();
            t.putString("code", code);
            t.putString("title", title);
            t.putString("tier", tierLabel);
            t.putInt("color", tierColorRgb);
            t.putString("surface", surfaceText);
            t.putString("truth", truthText);
            t.putString("itemId", itemId);
            t.putInt("flags", flags);
            t.putString("script", script);
            return t;
        }

        public static CustomAnomalyArchiveRecord fromTag(CompoundTag t) {
            return new CustomAnomalyArchiveRecord(
                    t.getString("code"),
                    t.getString("title"),
                    t.getString("tier"),
                    t.getInt("color"),
                    t.getString("surface"),
                    t.getString("truth"),
                    t.getString("itemId"),
                    t.getInt("flags"),
                    t.getString("script")
            );
        }
    }

    public record SpeciesRule(
            String entityTypeId,
            float maxHpOverride,
            double speedOverride,
            double attackOverride,
            String role,
            String sunBurn,
            String explosionMode,
            String projectileOverride,
            String dropOverride,
            boolean blockHeal
    ) {
        public CompoundTag toTag() {
            CompoundTag t = new CompoundTag();
            t.putString("id", entityTypeId);
            t.putFloat("maxHp", maxHpOverride);
            t.putDouble("speed", speedOverride);
            t.putDouble("atk", attackOverride);
            t.putString("role", role);
            t.putString("sunBurn", sunBurn);
            t.putString("exp", explosionMode);
            t.putString("proj", projectileOverride);
            t.putString("drop", dropOverride);
            t.putBoolean("blockHeal", blockHeal);
            return t;
        }

        public static SpeciesRule fromTag(CompoundTag t) {
            return new SpeciesRule(
                    t.getString("id"),
                    t.getFloat("maxHp"),
                    t.getDouble("speed"),
                    t.getDouble("atk"),
                    t.getString("role"),
                    t.getString("sunBurn"),
                    t.getString("exp"),
                    t.getString("proj"),
                    t.getString("drop"),
                    t.getBoolean("blockHeal")
            );
        }
    }

    private static final int MAX_LIST_ENTRIES = 64;
    private static final int MAX_BLOCK_ANNOTATIONS = 512;

    private final List<CausalityRule> causalityRules = new ArrayList<>();
    private final List<ChapterBookmark> bookmarks = new ArrayList<>();
    private final Map<String, BlockAnnotation> blockAnnotations = new LinkedHashMap<>();
    private final List<CustomAuthorRecipe> customRecipes = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final List<DropOverrideRule> dropOverrides = new ArrayList<>();
    private final List<CustomAnomalyArchiveRecord> customAnomalies = new ArrayList<>();
    private final Map<String, SpeciesRule> speciesRules = new LinkedHashMap<>();

    public static AuthorManuscriptWorldData get(@Nullable MinecraftServer server) {
        if (server == null) {
            return new AuthorManuscriptWorldData();
        }
        ServerLevel overworld = server.overworld();
        if (overworld == null) {
            overworld = server.getLevel(Level.OVERWORLD);
        }
        if (overworld == null) {
            return new AuthorManuscriptWorldData();
        }
        return overworld.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(AuthorManuscriptWorldData::new, (tag, provider) -> AuthorManuscriptWorldData.load(tag)), DATA_NAME
        );
    }

    public static String blockKey(String dim, BlockPos pos) {
        return dim + "|" + pos.asLong();
    }

    public List<CausalityRule> getCausalityRules() {
        return causalityRules;
    }

    public void addCausalityRule(CausalityRule rule) {
        causalityRules.removeIf(r -> r.id().equals(rule.id()));
        while (causalityRules.size() >= MAX_LIST_ENTRIES) {
            causalityRules.remove(0);
        }
        causalityRules.add(rule);
        setDirty();
    }

    public boolean toggleCausalityRule(String id) {
        for (int i = 0; i < causalityRules.size(); i++) {
            CausalityRule r = causalityRules.get(i);
            if (r.id().equals(id)) {
                causalityRules.set(i, r.withEnabled(!r.enabled()));
                setDirty();
                return true;
            }
        }
        return false;
    }

    public boolean removeCausalityRule(String id) {
        boolean removed = causalityRules.removeIf(r -> r.id().equals(id));
        if (removed) {
            setDirty();
        }
        return removed;
    }

    public List<ChapterBookmark> getBookmarks() {
        return bookmarks;
    }

    public void addBookmark(ChapterBookmark bm) {
        bookmarks.removeIf(b -> b.id().equals(bm.id()));
        while (bookmarks.size() >= MAX_BOOKMARKS) {
            bookmarks.remove(0);
        }
        bookmarks.add(bm);
        setDirty();
    }

    public boolean removeBookmark(String id) {
        boolean removed = bookmarks.removeIf(b -> b.id().equals(id));
        if (removed) {
            setDirty();
        }
        return removed;
    }

    public Map<String, BlockAnnotation> getBlockAnnotations() {
        return blockAnnotations;
    }

    @Nullable
    public BlockAnnotation getBlockAnnotation(String dim, BlockPos pos) {
        return blockAnnotations.get(blockKey(dim, pos));
    }

    public void putBlockAnnotation(BlockAnnotation ann) {
        if (blockAnnotations.size() >= MAX_BLOCK_ANNOTATIONS && !blockAnnotations.containsKey(blockKey(ann.dim(), ann.pos()))) {
            var it = blockAnnotations.keySet().iterator();
            if (it.hasNext()) {
                it.next();
                it.remove();
            }
        }
        blockAnnotations.put(blockKey(ann.dim(), ann.pos()), ann);
        com.abovethememe.core.authorbrush.AuthorBlockAnnotationManager.notifyAnnotationsChanged(!blockAnnotations.isEmpty());
        setDirty();
    }

    public boolean removeBlockAnnotation(String dim, BlockPos pos) {
        BlockAnnotation prev = blockAnnotations.remove(blockKey(dim, pos));
        if (prev != null) {
            com.abovethememe.core.authorbrush.AuthorBlockAnnotationManager.notifyAnnotationsChanged(!blockAnnotations.isEmpty());
            setDirty();
            return true;
        }
        return false;
    }

    public List<CustomAuthorRecipe> getCustomRecipes() {
        return customRecipes;
    }

    public void addCustomRecipe(CustomAuthorRecipe recipe) {
        customRecipes.removeIf(r -> r.id().equals(recipe.id()));
        while (customRecipes.size() >= MAX_LIST_ENTRIES) {
            customRecipes.remove(0);
        }
        customRecipes.add(recipe);
        setDirty();
    }

    public boolean removeCustomRecipe(String id) {
        boolean removed = customRecipes.removeIf(r -> r.id().equals(id));
        if (removed) {
            setDirty();
        }
        return removed;
    }

    public List<DropOverrideRule> getDropOverrides() {
        return dropOverrides;
    }

    public void addDropOverride(DropOverrideRule rule) {
        dropOverrides.removeIf(r -> r.id().equals(rule.id()));
        while (dropOverrides.size() >= MAX_LIST_ENTRIES) {
            dropOverrides.remove(0);
        }
        dropOverrides.add(rule);
        setDirty();
    }

    public boolean removeDropOverride(String id) {
        boolean removed = dropOverrides.removeIf(r -> r.id().equals(id));
        if (removed) {
            setDirty();
        }
        return removed;
    }

    public List<CustomAnomalyArchiveRecord> getCustomAnomalies() {
        return customAnomalies;
    }

    public void addOrUpdateCustomAnomaly(CustomAnomalyArchiveRecord rec) {
        customAnomalies.removeIf(a -> a.code().equalsIgnoreCase(rec.code()));
        while (customAnomalies.size() >= MAX_LIST_ENTRIES) {
            customAnomalies.remove(0);
        }
        customAnomalies.add(rec);
        setDirty();
    }

    public boolean removeCustomAnomaly(String code) {
        boolean removed = customAnomalies.removeIf(a -> a.code().equalsIgnoreCase(code));
        if (removed) {
            setDirty();
        }
        return removed;
    }

    public void resetAllForTests() {
        causalityRules.clear();
        bookmarks.clear();
        blockAnnotations.clear();
        customRecipes.clear();
        dropOverrides.clear();
        customAnomalies.clear();
        speciesRules.clear();
        com.abovethememe.core.authorbrush.AuthorBlockAnnotationManager.notifyAnnotationsChanged(false);
        setDirty();
    }

    public Map<String, SpeciesRule> getSpeciesRules() {
        return speciesRules;
    }

    @Nullable
    public SpeciesRule getSpeciesRule(String entityTypeId) {
        return speciesRules.get(entityTypeId);
    }

    public void putSpeciesRule(SpeciesRule rule) {
        speciesRules.put(rule.entityTypeId(), rule);
        setDirty();
    }

    public boolean removeSpeciesRule(String entityTypeId) {
        boolean removed = speciesRules.remove(entityTypeId) != null;
        if (removed) setDirty();
        return removed;
    }

    @Nullable
    public static BlockState readSnapshotState(ServerLevel level, SavedBlockSnapshot snap) {
        return NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), snap.stateTag());
    }

    public static AuthorManuscriptWorldData load(CompoundTag tag) {
        AuthorManuscriptWorldData data = new AuthorManuscriptWorldData();
        data.restoreFromTag(tag, false);
        return data;
    }

    public void restoreFromTag(CompoundTag tag) {
        restoreFromTag(tag, true);
    }

    public void restoreFromTag(CompoundTag tag, boolean markDirty) {
        causalityRules.clear();
        if (tag.contains("causalityRules", Tag.TAG_LIST)) {
            ListTag l = tag.getList("causalityRules", Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) {
                causalityRules.add(CausalityRule.fromTag(l.getCompound(i)));
            }
        }
        bookmarks.clear();
        if (tag.contains("bookmarks", Tag.TAG_LIST)) {
            ListTag l = tag.getList("bookmarks", Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) {
                bookmarks.add(ChapterBookmark.fromTag(l.getCompound(i)));
            }
        }
        blockAnnotations.clear();
        if (tag.contains("blockAnnotations", Tag.TAG_LIST)) {
            ListTag l = tag.getList("blockAnnotations", Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) {
                BlockAnnotation ann = BlockAnnotation.fromTag(l.getCompound(i));
                blockAnnotations.put(blockKey(ann.dim(), ann.pos()), ann);
            }
        }
        com.abovethememe.core.authorbrush.AuthorBlockAnnotationManager.notifyAnnotationsChanged(!blockAnnotations.isEmpty());
        customRecipes.clear();
        if (tag.contains("customRecipes", Tag.TAG_LIST)) {
            ListTag l = tag.getList("customRecipes", Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) {
                customRecipes.add(CustomAuthorRecipe.fromTag(l.getCompound(i)));
            }
        }
        dropOverrides.clear();
        if (tag.contains("dropOverrides", Tag.TAG_LIST)) {
            ListTag l = tag.getList("dropOverrides", Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) {
                dropOverrides.add(DropOverrideRule.fromTag(l.getCompound(i)));
            }
        }
        customAnomalies.clear();
        if (tag.contains("customAnomalies", Tag.TAG_LIST)) {
            ListTag l = tag.getList("customAnomalies", Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) {
                customAnomalies.add(CustomAnomalyArchiveRecord.fromTag(l.getCompound(i)));
            }
        }
        speciesRules.clear();
        if (tag.contains("speciesRules", Tag.TAG_LIST)) {
            ListTag l = tag.getList("speciesRules", Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) {
                SpeciesRule sr = SpeciesRule.fromTag(l.getCompound(i));
                speciesRules.put(sr.entityTypeId(), sr);
            }
        }
        if (markDirty) {
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        ListTag crList = new ListTag();
        for (CausalityRule r : causalityRules) crList.add(r.toTag());
        tag.put("causalityRules", crList);

        ListTag bmList = new ListTag();
        for (ChapterBookmark b : bookmarks) bmList.add(b.toTag());
        tag.put("bookmarks", bmList);

        ListTag baList = new ListTag();
        for (BlockAnnotation ann : blockAnnotations.values()) baList.add(ann.toTag());
        tag.put("blockAnnotations", baList);

        ListTag rcList = new ListTag();
        for (CustomAuthorRecipe r : customRecipes) rcList.add(r.toTag());
        tag.put("customRecipes", rcList);

        ListTag drList = new ListTag();
        for (DropOverrideRule d : dropOverrides) drList.add(d.toTag());
        tag.put("dropOverrides", drList);

        ListTag anList = new ListTag();
        for (CustomAnomalyArchiveRecord a : customAnomalies) anList.add(a.toTag());
        tag.put("customAnomalies", anList);

        ListTag spList = new ListTag();
        for (SpeciesRule sr : speciesRules.values()) spList.add(sr.toTag());
        tag.put("speciesRules", spList);

        return tag;
    }
}
