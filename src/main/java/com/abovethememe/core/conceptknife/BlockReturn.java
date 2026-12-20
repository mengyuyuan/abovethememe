package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.ISeveredCapability;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.item.JsonTraitPaperItem.*;

/** One sheet may represent both halves of a bed or an entire connected portal. */
public final class BlockReturn {
    private BlockReturn() {}

    // Store only the bits added by this cut. An adjacent, previously cut block
    // must not be healed by a later cut that happened to traverse it.
    static final class Book {
        private final Map<Long, Map<Long, Integer>> cells = new HashMap<>();
        private final Map<Long, Map<Long, Integer>> groups = new HashMap<>();

        final Map<Long, CompoundTag> loans = new HashMap<>();

        void lend(long pos, int flag, CompoundTag mark) {
            if (mark != null) loans.computeIfAbsent(pos, ignored -> new CompoundTag())
                    .put(Integer.toString(flag), mark.copy());
        }

        void prune(long pos, int keep) {
            var loan = loans.get(pos);
            if (loan == null) return;
            for (int flag = 1; flag != 0; flag <<= 1)
                if ((keep & flag) == 0) loan.remove(Integer.toString(flag));
            if (loan.isEmpty()) loans.remove(pos);
        }

        void saveLoans(long pos, CompoundTag out) {
            var loan = loans.get(pos);
            if (loan != null) out.put("sources", loan.copy());
        }

        void loadLoans(long pos, CompoundTag entry) {
            if (entry.contains("sources", Tag.TAG_COMPOUND)) loans.put(pos, entry.getCompound("sources").copy());
        }

        void reissue(long pos, Map<Integer, ItemStack> papers) {
            var loan = loans.get(pos);
            if (loan != null) papers.forEach((flag, sheet) ->
                    CutOrigin.passOn(sheet, loan.getCompound(Integer.toString(flag))));
        }

        void add(long pos, long cut, int flags) {
            if (flags == 0) return;
            cells.computeIfAbsent(pos, ignored -> new HashMap<>()).put(cut, flags);
            groups.computeIfAbsent(cut, ignored -> new HashMap<>()).put(pos, flags);
        }

        void retain(long pos, int mask) {
            var existing = cells.get(pos);
            if (existing == null) return;
            for (var part : Map.copyOf(existing).entrySet()) {
                long cut = part.getKey();
                int flags = part.getValue() & mask;
                if (flags == part.getValue()) continue;
                if (flags != 0) add(pos, cut, flags);
                else {
                    existing.remove(cut);
                    var group = groups.get(cut);
                    group.remove(pos);
                    if (group.isEmpty()) groups.remove(cut);
                }
            }
            if (existing.isEmpty()) cells.remove(pos);
        }

        void move(long from, long to) {
            var parts = cells.get(from);
            if (parts == null) return;
            parts.forEach((id, mask) -> add(to, id, mask));
            retain(from, 0);
        }

        void save(long pos, CompoundTag entry) {
            var parts = cells.get(pos);
            if (parts == null) return;
            ListTag list = new ListTag();
            parts.forEach((id, bits) -> {
                CompoundTag part = new CompoundTag();
                part.putLong("id", id);
                part.putInt("bits", bits);
                list.add(part);
            });
            entry.put("cuts", list);
        }

        void load(long pos, int mask, CompoundTag entry) {
            var list = entry.getList("cuts", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                var part = list.getCompound(i);
                add(pos, part.getLong("id"), mask & part.getInt("bits"));
            }
        }

        Map<Long, Integer> members(long id, long pos) {
            var group = groups.get(id);
            return group != null && group.containsKey(pos) ? Map.copyOf(group) : Map.of();
        }

        int untracked(long pos, int bits) {
            var existing = cells.get(pos);
            if (existing != null) for (int tracked : existing.values()) bits &= ~tracked;
            return bits;
        }
    }

    static final class Cut {
        final long id = ThreadLocalRandom.current().nextLong();
        void apply(ServerLevel level, BlockPos pos, int bits) {
            var data = BlockSeverSavedData.get(level);
            int added = bits & ~data.getMask(pos);
            setBlockFlag(level, pos, bits);
            data.returns.add(pos.asLong(), id, added & data.getMask(pos));
        }

        void stamp(ServerLevel level, BlockPos pos, BlockState state, int flag, ItemStack paper) {
            if (paper.isEmpty()) return;
            var mark = CutOrigin.stamp(paper);
            mark.putLong("cut", id);
            mark.putString("dimension", level.dimension().location().toString());
            mark.putLong("pos", pos.asLong());
            mark.putInt("flag", flag);
            mark.putString("block", blockId(state));
        }
    }

    private static String blockId(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    public static boolean matches(Level level, BlockPos pos, ItemStack paper) {
        if (!GraftWeave.sheet(paper)) return false;
        var tag = ConceptRules.data(paper);
        if (tag == null) return false;
        int mask = level instanceof ServerLevel sl ? BlockSeverSavedData.get(sl).getMask(pos) : getMask(level, pos);
        if (mask == 0) return false;
        if (tag.contains(CutOrigin.ROOT)) {
            var mark = CutOrigin.read(tag);
            if (mark == null || !mark.contains("cut") || (mask & mark.getInt("flag")) == 0
                    || !mark.contains("block") && !mark.contains("item")) return false;
            if (level instanceof ServerLevel sl) {
                return !BlockSeverSavedData.get(sl).returns.members(mark.getLong("cut"), pos.asLong()).isEmpty();
            }
            return mark.getLong("pos") == pos.asLong() || mark.getString("block").equals(blockId(level.getBlockState(pos)))
                    || mark.getString("item").equals(BuiltInRegistries.ITEM.getKey(level.getBlockState(pos).getBlock().asItem()).toString());
        }
        int bits = legacy(level, pos, tag, mask);
        if (level instanceof ServerLevel sl) bits = BlockSeverSavedData.get(sl).returns.untracked(pos.asLong(), bits);
        return bits != 0;
    }

    public static InteractionResult apply(Level level, BlockPos pos, Player player, ItemStack paper, boolean interactive) {
        if (!matches(level, pos, paper)) return InteractionResult.PASS;
        if (interactive && (player == null || !player.mayBuild() || !level.mayInteract(player, pos)))
            return InteractionResult.FAIL;
        if (!(level instanceof ServerLevel sl)) return InteractionResult.SUCCESS;
        var tag = ConceptRules.data(paper);
        var mark = CutOrigin.read(tag);
        var data = BlockSeverSavedData.get(sl);
        long key = pos.asLong();
        var parts = mark != null ? data.returns.members(mark.getLong("cut"), key)
                : Map.of(key, data.returns.untracked(key, legacy(sl, pos, tag, data.getMask(pos))));
        int bits = parts.getOrDefault(key, 0);
        if (bits == 0) return InteractionResult.FAIL;
        if ((bits & BLOCK_UI) != 0 && !MachineTransfer.putBack(sl, pos, tag)) return InteractionResult.FAIL;
        if ((bits & BLOCK_SPAWNER) != 0 && !MachineTransfer.restoreSpawner(sl, pos, tag)) return InteractionResult.FAIL;
        if (mark == null && (bits & (BLOCK_TRANSPARENCY | BLOCK_OPACITY)) != 0) {
            int duplicate = (bits & BLOCK_TRANSPARENCY) != 0 ? GRAFT_TRANSPARENT : GRAFT_OPAQUE;
            var borrowed = data.returns.loans.get(key);
            if (borrowed == null || !borrowed.contains(Integer.toString(duplicate)))
                clearSpecificGraftFlag(sl, pos, duplicate);
        }
        for (var part : parts.entrySet()) {
            BlockPos cell = BlockPos.of(part.getKey());
            clearSpecificBlockFlag(sl, cell, part.getValue());
            if (!sl.isLoaded(cell)) continue;
            BlockState state = sl.getBlockState(cell);
            if ((part.getValue() & BLOCK_GRAVITY) != 0) sl.scheduleTick(cell, state.getBlock(), 1);
            sl.updateNeighborsAt(cell, state.getBlock());
        }
        if (interactive) {
            GraftWeave.block(player, pos, paper,true);
            ConceptSight.sound(sl, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0f, 1.25f);
            if (!player.getAbilities().instabuild) paper.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    private static int legacy(Level level, BlockPos pos, CompoundTag tag, int mask) {
        BlockState state = level.getBlockState(pos);
        String source = tag.getString(TAG_BLOCK_SOURCE_ID);
        if (!source.isEmpty() ? !source.equals(blockId(state))
                : !tag.getString(TAG_SOURCE_NAME).equals(state.getBlock().getName().getString())) return 0;
        if (KIND_BLOCK_UI.equals(tag.getString(TAG_PAPER_KIND))) {
            return tag.contains(TAG_UI_REMOTE_POS) && tag.getLong(TAG_UI_REMOTE_POS) == pos.asLong()
                    && tag.getString(TAG_UI_REMOTE_DIM).equals(level.dimension().location().toString())
                    ? mask & BLOCK_UI : 0;
        }
        return legacyBits(tag, mask);
    }

    // Pre-provenance saves could store a cut and the identical graft together.
    // Let taking that old row restore the original property, even for creative
    // imprints which normally yield no sheet. Tracked foreign grants stay grants.
    static int oldOptics(ServerLevel level, BlockPos pos, int graft, ItemStack paper) {
        var tag = ConceptRules.data(paper);
        if (tag == null || tag.contains(CutOrigin.ROOT)) return 0;
        int nativeBit = graft == GRAFT_TRANSPARENT ? BLOCK_TRANSPARENCY : graft == GRAFT_OPAQUE ? BLOCK_OPACITY : 0;
        var data = BlockSeverSavedData.get(level);
        return data.returns.untracked(pos.asLong(), data.getMask(pos) & nativeBit);
    }

    static int legacyBits(CompoundTag tag, int mask) {
        String kind = tag.getString(TAG_PAPER_KIND);
        String id = tag.getString(TAG_KEY_ID);
        if (BlockEssence.isPaper(tag)) return mask & BlockEssence.family(tag);
        if (KIND_BLOCK_TRAIT.equals(kind)) {
            return mask & switch (tag.getInt(TAG_TRAIT_BIT)) {
                case ISeveredCapability.TRAIT_BLOCK_HARDNESS -> BLOCK_HARDNESS;
                case ISeveredCapability.TRAIT_BLOCK_LIGHT -> BLOCK_LIGHT;
                case ISeveredCapability.TRAIT_BLOCK_BLAST -> BLOCK_BLAST;
                case ISeveredCapability.TRAIT_BLOCK_PHASE -> BLOCK_NO_COLLISION;
                case ISeveredCapability.TRAIT_BLOCK_SPECIAL -> switch (id) {
                    case "block_transparent" -> BLOCK_TRANSPARENCY;
                    case "block_opaque" -> BLOCK_OPACITY;
                    case "fluid_flow_water", "fluid_flow_lava", "fluid_flow_fire" -> BLOCK_FLOW;
                    case "water_cushion" -> BLOCK_WATER_CUSHION;
                    case "water_extinguish" -> BLOCK_WATER_EXTINGUISH;
                    case "lava_burn", "fire_burn" -> BLOCK_BURN;
                    case "lava_destroy_items" -> BLOCK_LAVA_DESTROY_ITEMS;
                    case "slime" -> BLOCK_SPECIAL | BLOCK_BOUNCE;
                    case "ice" -> BLOCK_SPECIAL | BLOCK_SLIPPERY;
                    case "honey", "cobweb" -> BLOCK_SPECIAL | BLOCK_STICKY;
                    case "tnt" -> BLOCK_SPECIAL | BLOCK_EXPLOSIVE;
                    case "portal" -> BLOCK_SPECIAL | BLOCK_PORTAL;
                    default -> BLOCK_SPECIAL;
                };
                default -> 0;
            };
        }
        if (KIND_NATIVE_SKILL.equals(kind) && id.startsWith("summon_ally|")) return mask & BLOCK_SPAWNER;
        if (KIND_BIO_PASSIVE.equals(kind) && (NativeMobMechanicEngine.BIO_LAVA_WALK.equals(id)
                || NativeMobMechanicEngine.BIO_WATER_WALK.equals(id))) return mask & BLOCK_FLUID;
        if (!KIND_CONCEPT_RULE.equals(kind)) return 0;
        return mask & switch (id) {
            case "bounce_slime" -> BLOCK_BOUNCE;
            case "slippery_ice" -> BLOCK_SLIPPERY;
            case "sticky_honey", "sticky_cobweb" -> BLOCK_STICKY;
            case "block_opaque" -> BLOCK_OPACITY;
            case "block_transparent" -> BLOCK_TRANSPARENCY;
            case "block_explosive" -> BLOCK_EXPLOSIVE;
            case "portal_pair" -> BLOCK_PORTAL;
            case "respawn_bind" -> BLOCK_RESPAWN_ANCHOR;
            case "block_solid_collision" -> BLOCK_COLLISION;
            case EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS -> BLOCK_SILENCE;
            case "climate_cold", "climate_nether" -> BLOCK_CLIMATE;
            default -> id.startsWith("gravity:") ? BLOCK_GRAVITY : id.startsWith("sound:") ? BLOCK_SOUND_EMIT : 0;
        };
    }
}
