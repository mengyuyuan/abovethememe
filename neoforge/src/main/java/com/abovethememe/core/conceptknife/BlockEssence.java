package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;
import static com.abovethememe.item.JsonTraitPaperItem.*;

/** A behavior is keyed by the registered block and its stable property names, never by a raw state ID.
 * No block entity, container contents, owner or coordinates travel with the paper. */
public final class BlockEssence {
    public static final int AMBIENT = 1 << 28, CONTACT = 1 << 29, SWITCH = 1 << 30, MUSIC = 1 << 31;
    private static final int[] FAMILIES = {SWITCH, MUSIC, CONTACT, AMBIENT};
    static final int MASK = AMBIENT | CONTACT | SWITCH | MUSIC;
    static final String LOST = "abovethememe:removed_block_behavior";
    static final String CAST = "equipped_block";
    public static final String LEARNED = "learned_block";
    private static final String STATE = "native_block_state", PREFIX = "native_block:";
    private BlockEssence() {}

    public static boolean severed(@Nullable BlockGetter level, BlockPos pos, int bit) {
        return BlockMechanicManager.hasFlag(level, pos, bit);
    }

    private static boolean available(BlockState state, int kind) {
        if (state == null || state.isAir()) return false;
        return switch (kind) {
            case SWITCH -> GraftedRedstone.supports(state);
            case MUSIC -> BlockInstrumentPower.supports(state);
            case CONTACT -> ContactBehavior.supports(state);
            case AMBIENT -> BlockAmbience.supports(state);
            default -> false;
        };
    }

    static int family(BlockState state) {
        for (int kind : FAMILIES) if (available(state,kind)) return kind;
        return 0;
    }

    static boolean replacesAlias(BlockState state, String legacy) {
        return switch (legacy) {
            case "note_block", "bell" -> family(state) == MUSIC;
            case "redstone" -> family(state) == SWITCH;
            case "cobweb", "sticky_cobweb", "honey", "sticky_honey" -> available(state,CONTACT)
                    && (state.is(Blocks.COBWEB) || state.is(Blocks.HONEY_BLOCK));
            default -> false;
        };
    }

    private static boolean previouslyCut(BlockState state, int mask, int bit) {
        if (bit == AMBIENT) return false;
        if (bit == MUSIC && (mask & BlockMechanicManager.BLOCK_SOUND_EMIT) != 0) return true;
        if ((state.is(Blocks.COBWEB) || state.is(Blocks.HONEY_BLOCK)) && (mask & BlockMechanicManager.BLOCK_STICKY) != 0) return true;
        if ((mask & BlockMechanicManager.BLOCK_SPECIAL) == 0) return false;
        return replacesAlias(state,BlockMechanicManager.detectBlockSpecialKindFromBlock(state.getBlock()));
    }

    public static boolean isPaper(String kind, @Nullable String key) {
        return KIND_BLOCK_TRAIT.equals(kind) && key != null && key.startsWith(PREFIX);
    }

    public static boolean isPaper(@Nullable CompoundTag tag) {
        return tag != null && isPaper(tag.getString(TAG_PAPER_KIND), tag.getString(TAG_KEY_ID));
    }

    public static int family(CompoundTag tag) {
        if (!isPaper(tag)) return 0;
        String key = tag.getString(TAG_KEY_ID);
        if (key.startsWith(PREFIX + "ambient:")) return AMBIENT;
        if (key.startsWith(PREFIX + "contact:")) return CONTACT;
        if (key.startsWith(PREFIX + "switch:")) return SWITCH;
        if (key.startsWith(PREFIX + "music:")) return MUSIC;
        return 0;
    }

    private static String key(int kind, String source) {
        return PREFIX + switch (kind) {
            case AMBIENT -> "ambient:";
            case CONTACT -> "contact:";
            case SWITCH -> "switch:";
            case MUSIC -> "music:";
            default -> "invalid:";
        } + source;
    }

    private static String title(int kind, BlockState state) {
        return switch (kind) {
            case AMBIENT -> BlockAmbience.label(state);
            case CONTACT -> ContactBehavior.label(state);
            case SWITCH -> GraftedRedstone.label(state);
            case MUSIC -> BlockInstrumentPower.label(state);
            default -> "";
        };
    }

    public static String instructions(int kind, boolean item) {
        return switch (kind) {
            case AMBIENT -> item ? "手持或穿戴时显现，按 G 主动释放" : "按来源方块原有节奏播放粒子与环境声";
            case CONTACT -> item ? "手持命中或按 G 对瞄准目标触发" : "踩上或进入方块时触发原接触机制";
            case SWITCH -> item ? "按 G 向瞄准的方块传递红石信号" : "潜行空手右键开关、按钮或切换日光模式，感应器自动工作";
            case MUSIC -> item ? "手持或穿戴后按 G 演奏" : "潜行空手右键或通电触发原音色与振动";
            default -> "缺少来源方块，可切回原纸";
        };
    }

    public static ItemStack paper(BlockState state) {
        return paper(state, family(state));
    }

    public static ItemStack paper(BlockState state, int kind) {
        return paper(state,kind,"");
    }

    static void setSource(CompoundTag tag, BlockState state) {
        if (!available(state, family(tag)) || source(tag).getBlock() != state.getBlock()) return;
        tag.put(STATE,NbtUtils.writeBlockState(state));
        tag.putString(TAG_DISPLAY_LABEL,title(family(tag),state));
    }

    private static ItemStack paper(BlockState state, int kind, String track) {
        if (!available(state,kind)) return ItemStack.EMPTY;
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id == null || id.toString().length() > 180) return ItemStack.EMPTY;
        ItemStack paper = JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL,
                key(kind, id.toString()), state.getBlock().getName().getString(), id.toString(), 1.5f, 0);
        var tag = StackData.getOrCreateTag(paper);
        tag.put(STATE, NbtUtils.writeBlockState(state));
        if (kind == MUSIC && !track.isEmpty() && state.getBlock() instanceof net.minecraft.world.level.block.JukeboxBlock) {
            tag.putString(BlockJukeboxPower.TRACK, track);
            tag.putString(TAG_DISPLAY_LABEL, BlockJukeboxPower.label(track));
        } else tag.putString(TAG_DISPLAY_LABEL, title(kind, state));
        return paper;
    }

    public static BlockState source(@Nullable CompoundTag paper) {
        if (!isPaper(paper) || !paper.contains(STATE, Tag.TAG_COMPOUND)) return Blocks.AIR.defaultBlockState();
        CompoundTag state = paper.getCompound(STATE);
        ResourceLocation id = ResourceLocation.tryParse(state.getString("Name"));
        if (id == null || !net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(id)
                || !key(family(paper), id.toString()).equals(paper.getString(TAG_KEY_ID))) return Blocks.AIR.defaultBlockState();
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), state);
    }

    static boolean supports(CompoundTag paper) {
        int kind = family(paper);
        if (kind == 0) return false;
        var state = source(paper);
        String track = paper.getString(BlockJukeboxPower.TRACK);
        return available(state,kind) && (track.isEmpty() || kind == MUSIC
                && state.getBlock() instanceof net.minecraft.world.level.block.JukeboxBlock && BlockJukeboxPower.supports(track));
    }

    /** Preserve missing-mod papers for removal, but never import arbitrary block entity state. */
    static CompoundTag sanitize(CompoundTag raw) {
        CompoundTag clean = new CompoundTag();
        int kind = family(raw);
        var data = raw.getCompound(STATE);
        String id = data.getString("Name");
        if (kind == 0 || id.length() > 180 || ResourceLocation.tryParse(id) == null
                || !raw.getString(TAG_KEY_ID).equals(key(kind, id)) || data.sizeInBytes() > 8192) return clean;
        CompoundTag state = new CompoundTag();
        state.putString("Name", id);
        CompoundTag properties = data.getCompound("Properties");
        if (!properties.isEmpty()) {
            for (String k : properties.getAllKeys()) if (!properties.contains(k, Tag.TAG_STRING)) return clean;
            state.put("Properties", properties.copy());
        }
        clean.putString(TAG_PAPER_KIND, KIND_BLOCK_TRAIT);
        clean.putInt(TAG_TRAIT_BIT, ISeveredCapability.TRAIT_BLOCK_SPECIAL);
        clean.putString(TAG_BLOCK_SOURCE_ID, id);
        clean.putString(TAG_KEY_ID, key(kind, id));
        clean.put(STATE, state);
        String track = raw.getString(BlockJukeboxPower.TRACK);
        if (!track.isEmpty()) {
            if (kind != MUSIC || track.length() > 180 || ResourceLocation.tryParse(track) == null) return new CompoundTag();
            clean.putString(BlockJukeboxPower.TRACK,track);
        }
        for (String field : List.of(TAG_DISPLAY_LABEL, TAG_SOURCE_NAME)) {
            String value = raw.getString(field);
            clean.putString(field, value.substring(0, Math.min(120, value.length())));
        }
        return clean;
    }

    private static String track(ServerLevel level, BlockPos pos, BlockState state, int bit) {
        return bit == MUSIC && state.getBlock() instanceof net.minecraft.world.level.block.JukeboxBlock
                ? BlockJukeboxPower.track(level,pos) : "";
    }

    static void append(List<OpenTraitSeverScreenPacket.TraitEntry> entries, BlockState state, int mask,
                       @Nullable ServerLevel level, @Nullable BlockPos pos) {
        for (int bit : FAMILIES) {
            if (!available(state,bit)) continue;
            var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
            if (id == null || id.toString().length() > 180) return;
            String record = level != null && pos != null ? track(level,pos,state,bit) : "";
            String label = record.isEmpty() ? title(bit,state) : BlockJukeboxPower.label(record);
            boolean muted = bit == MUSIC && level != null && pos != null
                    && state.getBlock() instanceof net.minecraft.world.level.block.NoteBlock
                    && BlockInstrumentPower.muted(level,pos,state);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(level == null ? OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL
                    : OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, bit, key(bit,id.toString()),
                    "[方块原生特性] " + label, instructions(bit,false) + "\n" + instructions(bit,true)
                            + "\n来源 " + id, (mask & bit) != 0 || muted || previouslyCut(state,mask,bit)));
        }
    }

    static boolean cut(ServerLevel level, BlockPos pos, int bit, String key, @Nullable ServerPlayer receiver) {
        BlockState state = level.getBlockState(pos);
        if (!available(state,bit) || severed(level, pos, bit)
                || previouslyCut(state, BlockMechanicManager.getMask(level,pos),bit)) return false;
        if (bit == MUSIC && state.getBlock() instanceof net.minecraft.world.level.block.NoteBlock
                && BlockInstrumentPower.muted(level, pos, state)) return false;
        ItemStack result = paper(state,bit,track(level,pos,state,bit));
        if (result.isEmpty() || !StackData.getOrCreateTag(result).getString(TAG_KEY_ID).equals(key)) return false;
        var cut = new BlockReturn.Cut();
        cut.apply(level, pos, bit);
        cut.stamp(level, pos, state, bit, result);
        if (receiver != null) com.abovethememe.yulong.FieldLog.cut(receiver);
        if (bit == SWITCH) GraftedRedstone.sever(level, pos);
        if (bit == MUSIC && state.getBlock() instanceof net.minecraft.world.level.block.JukeboxBlock)
            BlockJukeboxPower.sever(level,pos);
        if (receiver == null || !receiver.getInventory().add(result)) {
            if (!result.isEmpty()) level.addFreshEntity(new ItemEntity(level, pos.getX()+.5, pos.getY()+1, pos.getZ()+.5, result));
        }
        return true;
    }

    static BlockState itemState(ItemStack item) {
        if (!(item.getItem() instanceof BlockItem block)) return Blocks.AIR.defaultBlockState();
        BlockState state = block.getBlock().defaultBlockState();
        if (!StackData.hasTag(item) || !StackData.getTag(item).contains("BlockStateTag", Tag.TAG_COMPOUND)) return state;
        var raw = NbtUtils.writeBlockState(state);
        raw.put("Properties", StackData.getTag(item).getCompound("BlockStateTag").copy());
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), raw);
    }

    static void appendItem(List<OpenTraitSeverScreenPacket.TraitEntry> entries, ItemStack item) {
        if (item.getItem() instanceof BlockItem) append(entries, itemState(item), lost(item), null, null);
    }

    static int lost(ItemStack item) {
        if (!StackData.hasTag(item)) return 0;
        CompoundTag t = StackData.getTag(item);
        return t.getInt(LOST) & MASK
                | (t.getBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_SPECIAL) ? BlockMechanicManager.BLOCK_SPECIAL : 0)
                | (t.getBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_STICKY) ? BlockMechanicManager.BLOCK_STICKY : 0);
    }

    static ItemStack cutItem(ItemStack item, String requested) {
        if (item.getCount() != 1) return ItemStack.EMPTY;
        BlockState state = itemState(item);
        int bit = 0;
        var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id == null) return ItemStack.EMPTY;
        for (int kind : FAMILIES) if (key(kind,id.toString()).equals(requested)) bit = kind;
        ItemStack result = paper(state,bit);
        if (result.isEmpty()) return ItemStack.EMPTY;
        var tag = StackData.getOrCreateTag(item);
        if ((lost(item) & bit) != 0 || previouslyCut(state,lost(item),bit)) return ItemStack.EMPTY;
        tag.putInt(LOST,tag.getInt(LOST) | bit);
        return result;
    }

    @Nullable public static CompoundTag switchPaper(BlockGetter getter, BlockPos pos) {
        if (!(getter instanceof ServerLevel level) || !BlockMechanicManager.hasGraftFlag(level, pos, BlockMechanicManager.GRAFT_ABILITY)) return null;
        return BlockMechanicManager.BlockSeverSavedData.get(level).abilities.switchAt(level, pos);
    }

    static boolean activate(ServerLevel level, Vec3 center, @Nullable LivingEntity actor, CompoundTag paper, @Nullable LivingEntity target) {
        BlockState source = source(paper);
        int kind = family(paper);
        if (!available(source,kind)) return false;
        return switch (kind) {
            case MUSIC -> BlockInstrumentPower.activate(level, center, actor, source, paper);
            case AMBIENT -> BlockAmbience.pulse(level,center,source,actor);
            case SWITCH -> actor instanceof ServerPlayer && GraftedRedstone.activate(level, center, actor, source, paper);
            case CONTACT -> target != null && ContactBehavior.apply(level, target.blockPosition(), source, target);
            default -> false;
        };
    }

    // Stable identifiers and sorted property names also survive changes to the registry order.
    // Never serialize a block entity, world position or executable callback into a learned skill.
    private static String argument(CompoundTag paper) {
        StringBuilder data = new StringBuilder(paper.getString(TAG_KEY_ID));
        var properties = paper.getCompound(STATE).getCompound("Properties");
        for (String key : new java.util.TreeSet<>(properties.getAllKeys())) {
            data.append(';').append(key).append('=').append(properties.getString(key));
        }
        String track = paper.getString(BlockJukeboxPower.TRACK);
        if (!track.isEmpty()) data.append(";@record=").append(track);
        return data.toString();
    }

    private static CompoundTag unpack(String arg) {
        var tag = new CompoundTag();
        if (!arg.startsWith(PREFIX) || arg.length() > 1024) return tag;
        String[] fields = arg.split(";", -1);
        int prefix = fields[0].indexOf(':',PREFIX.length());
        if (prefix < 0 || fields.length > 65) return tag;
        var state = new CompoundTag();
        state.putString("Name", fields[0].substring(prefix + 1));
        if (fields.length > 1) {
            var properties = new CompoundTag();
            for (int i = 1; i < fields.length; i++) {
                int split = fields[i].indexOf('=');
                if (split <= 0 || split == fields[i].length()-1) return tag;
                if (fields[i].startsWith("@record=")) tag.putString(BlockJukeboxPower.TRACK,fields[i].substring(split+1));
                else properties.putString(fields[i].substring(0,split),fields[i].substring(split+1));
            }
            if (!properties.isEmpty()) state.put("Properties",properties);
        }
        tag.putString(TAG_PAPER_KIND,KIND_BLOCK_TRAIT);
        tag.putString(TAG_KEY_ID,fields[0]);
        tag.put(STATE,state);
        return sanitize(tag);
    }

    @Nullable public static Component learn(LivingEntity target, CompoundTag original) {
        var clean = sanitize(original);
        if (!supports(clean) || !target.isAlive() || target.isSpectator()) return null;
        if (family(clean)==SWITCH && !(target instanceof ServerPlayer)) return null;
        var cap = SeveredCapabilityProvider.get(target).orElse(null);
        if (cap == null) return null;
        BlockState state = source(clean);
        var canonical = paper(state,family(clean),clean.getString(BlockJukeboxPower.TRACK));
        if (canonical.isEmpty()) return null;
        String arg = argument(StackData.getOrCreateTag(canonical));
        if (source(unpack(arg)) != state) return null;
        String base = LEARNED + "|" + arg + "|";
        int count = 0;
        for (String known : cap.getBorrowedActiveSkills()) {
            if (known.startsWith(base)) {
                if (target instanceof ServerPlayer p) ConceptSight.tell(p, Component.literal("已经学会这项方块特性，纸张已保留"), true);
                return null;
            }
            if (known.startsWith(LEARNED + "|")) ++count;
        }
        if (count >= 64) return null;
        String label = StackData.getOrCreateTag(canonical).getString(TAG_DISPLAY_LABEL).replace('|',' ');
        cap.addBorrowedActiveSkill(base + "方块 · " + label);
        SeveredCapabilityProvider.syncToPersistentData(target,cap);
        ConceptKnifeDispatcher.syncSever(target);
        return Component.literal(label);
    }

    public static ItemStack recoverSkill(String spec) {
        String[] fields = spec.split("\\|",3);
        if (fields.length != 3) return ItemStack.EMPTY;
        var clean = unpack(fields[1]);
        if (clean.isEmpty()) return ItemStack.EMPTY;
        if (supports(clean)) return paper(source(clean),family(clean),clean.getString(BlockJukeboxPower.TRACK));
        // Preserve the registry ID and properties even if the source mod was removed.
        clean.putString(TAG_DISPLAY_LABEL,fields[2].substring(0, Math.min(120,fields[2].length())));
        clean.putString(TAG_SOURCE_NAME,clean.getString(TAG_BLOCK_SOURCE_ID));
        var sheet = new ItemStack(com.abovethememe.registry.ModItems.JSON_TRAIT_PAPER.get());
        StackData.setTag(sheet, clean);
        return sheet;
    }

    static boolean useLearned(ServerLevel level, LivingEntity actor, @Nullable LivingEntity target, String arg) {
        var tag = unpack(arg);
        if (family(tag) == MUSIC && source(tag).getBlock() instanceof net.minecraft.world.level.block.JukeboxBlock) {
            String prefix = LEARNED + "|" + arg + "|";
            return BlockJukeboxPower.fromCarrier(actor, () -> SeveredCapabilityProvider.get(actor).map(
                    cap -> cap.getBorrowedActiveSkills().stream().anyMatch(s -> s.startsWith(prefix))).orElse(false),
                    () -> activate(level,actor.position(),actor,tag,target));
        }
        if (actor instanceof ServerPlayer player) return castAimed(level,player,tag);
        if (family(tag)==SWITCH || target==null || actor.distanceToSqr(target)>256
                || !actor.hasLineOfSight(target) || KnifeCombatMemory.protectedTarget(actor,target)) return false;
        return activate(level,actor.position(),actor,tag,target);
    }

    private static boolean castAimed(ServerLevel level, ServerPlayer user, CompoundTag tag) {
        LivingEntity target = null;
        if (family(tag) == CONTACT) {
            target = NativeMobMechanicEngine.findAimedLivingEntity(level, user, 16, user.getEyePosition(), user.getLookAngle());
            if (target == null || KnifeCombatMemory.protectedTarget(user, target)
                    || !ConceptKnifeDispatcher.canPlayerConceptAttack(user, target)) {
                ConceptSight.tell(user, Component.literal("瞄准 16 格内可见的非友方目标"), true);
                return false;
            }
        }
        return activate(level, user.position(), user, tag, target);
    }

    static void appendEquipped(LivingEntity user, Set<String> out) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = user.getItemBySlot(slot);
            if (!StackData.hasTag(stack)) continue;
            var traits = ConceptItemGrafting.getGraftedTraitsTag(stack);
            for (int i = 0; i < Math.min(64, traits.size()); i++) {
                CompoundTag tag = traits.getCompound(i).getCompound("paperTag");
                if (!isPaper(tag)) continue;
                String label = tag.getString(TAG_DISPLAY_LABEL).replace('|', ' ');
                out.add(CAST + "|" + address(slot, i, tag) + "|方块 · " + label);
            }
        }
    }

    private static String address(EquipmentSlot slot, int index, CompoundTag tag) {
        return slot.getName() + ";" + index + ";" + tag.getString(TAG_KEY_ID) + ";" + tag.getCompound(STATE).hashCode() + ";" + tag.getString(BlockJukeboxPower.TRACK);
    }

    static boolean cast(ServerLevel level, ServerPlayer user, String param) {
        if (!user.isAlive() || user.isSpectator() || user.level() != level) return false;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (!param.startsWith(slot.getName() + ";")) continue;
            var traits = ConceptItemGrafting.getGraftedTraitsTag(user.getItemBySlot(slot));
            for (int i = 0; i < Math.min(64, traits.size()); i++) {
                CompoundTag tag = traits.getCompound(i).getCompound("paperTag");
                if (!isPaper(tag) || !address(slot,i,tag).equals(param)) continue;
                if (family(tag) == MUSIC && source(tag).getBlock() instanceof net.minecraft.world.level.block.JukeboxBlock) {
                    int index = i;
                    return BlockJukeboxPower.fromCarrier(user, () -> {
                        var now = ConceptItemGrafting.getGraftedTraitsTag(user.getItemBySlot(slot));
                        return index < now.size() && address(slot,index,now.getCompound(index).getCompound("paperTag")).equals(param);
                    }, () -> castAimed(level,user,tag));
                }
                return castAimed(level,user,tag);
            }
        }
        return false;
    }

    static void hit(LivingEntity attacker, LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level) || KnifeCombatMemory.protectedTarget(attacker,target)) return;
        var traits = ConceptItemGrafting.getGraftedTraitsTag(attacker.getMainHandItem());
        for (int i = 0; i < Math.min(64,traits.size()); i++) {
            CompoundTag tag = traits.getCompound(i).getCompound("paperTag");
            if (family(tag) == CONTACT) activate(level, attacker.position(), attacker, tag, target);
        }
    }
}
