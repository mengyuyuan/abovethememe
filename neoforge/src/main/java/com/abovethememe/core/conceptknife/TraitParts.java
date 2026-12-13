package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/**
 * The machine owns its inventory and the complement of the missing rules. Each loose sheet
 * contains only a subset of those rules, never a copy of the machine, its fuel or XP.
 */
public final class TraitParts implements RuleLayer {
    static final String MISSING = "abovethememe:furnace_parts";
    private static final String DURATION = "abovethememe:cycle_ticks";
    private static final String CLOCK = "abovethememe:egg_clock";
    private static final String PREFIX = "part:";

    // Explicit, permanent bit positions. A parent is exactly the union of its two children.
    enum Part {
        FUEL(0, "fuel", "燃料需求", "空燃料槽也能开工，燃料不再消耗",
                "点火条件", "缺少燃料仍可开工，有燃料时照常消耗",
                "燃料消耗", "炉内需有燃料，但不再消耗"),
        TIME(2, "time", "熔炼时间", "每刻最多完成一份。时间纸可接给鸡，改变下蛋周期",
                "升温时间", "跳过前半段。可接给鸡作为下蛋周期",
                "保温时间", "跳过后半段。可接给鸡作为下蛋周期"),
        INPUT(4, "input", "输入条件", "兼容三种炉的配方。无配方的普通材料原样出炉",
                "炉型限制", "允许使用熔炉、高炉和烟熏炉的其他配方",
                "配方限制", "无配方的普通材料原样通过，不产生经验"),
        OUTPUT(6, "output", "产物生成", "封住出料，暂停加工并保留原料、燃料和进度",
                "首件出料", "只能补充已有成品，空输出槽时暂停",
                "产物堆叠", "只能放入空输出槽，已有成品时暂停"),
        XP(8, "xp", "经验产生", "以后的出炉不再积累经验，已有经验仍可领取",
                "经验计算", "不再为新产物计算经验",
                "经验暂存", "新经验出炉时就掉落，已有经验仍在炉中"),
        DISPLAY(10, "display", "工作声光", "熄灭工作光效并静音，实际加工继续",
                "炉火烟迹", "只保留炉声",
                "炉火声", "只保留炉火与烟迹");

        final int first, second, both;
        final String key, label, hint, firstName, firstHint, secondName, secondHint;

        Part(int shift, String key, String label, String hint,
             String firstName, String firstHint, String secondName, String secondHint) {
            first = 1 << shift;
            second = 2 << shift;
            both = first | second;
            this.key = key;
            this.label = label;
            this.hint = hint;
            this.firstName = firstName;
            this.firstHint = firstHint;
            this.secondName = secondName;
            this.secondHint = secondHint;
        }

        String key(int bits) { return bits == both ? key : key + (bits == first ? "/1" : "/2"); }
        String title(int bits) { return bits == both ? label : bits == first ? firstName : secondName; }
        String hint(int bits) { return bits == both ? hint : bits == first ? firstHint : secondHint; }
    }

    private static final Part[] PARTS = Part.values();
    private static final int ALL = java.util.Arrays.stream(PARTS).mapToInt(p -> p.both).reduce(0, (a,b) -> a|b);

    /** Carries the real cycle duration at the time of extraction, including custom cooking recipes. */
    private record Piece(Part part, int bits, int ticks) {
        String key() { return part.key(bits); }
        String name() { return part.title(bits) + (part == Part.TIME ? " · " + ticks + " 刻" : ""); }
        String hint() {
            return "接回缺件的熔炉或机器纸。" + (part == Part.TIME ? "右键鸡可改变下蛋周期。" : "")
                    + (bits == part.both ? "再次解构可分成两张。" : "与另一半合回整张。");
        }

        Piece half(int bit) {
            int duration = part != Part.TIME ? 0 : bit == part.first ? (ticks + 1) / 2 : ticks / 2;
            return new Piece(part, bit, duration);
        }

        boolean valid() {
            return bits != 0 && (bits & ~part.both) == 0
                    && (part != Part.TIME || ticks >= Integer.bitCount(bits) && ticks <= Short.MAX_VALUE);
        }
    }

    /** Access to the actual furnace and its saved block entity on a machine sheet share one mask. */
    private record Source(@Nullable AbstractFurnaceBlockEntity live, @Nullable CompoundTag saved, int duration,
                          @Nullable BlockUiGraftManager.UiGraftRecord mount, boolean muted) {
        int missing() {
            return live != null ? ((FurnaceCycle.Host)live).abovethememe$missing() : saved.getInt(MISSING);
        }

        Piece present(Part part) {
            int bits = part.both & ~missing();
            if (part == Part.DISPLAY && muted) bits = 0;
            var piece = new Piece(part, part.both, part == Part.TIME ? duration : 0);
            return bits == part.both ? piece : piece.half(bits);
        }

        void set(Focus focus, int missing) {
            if (live == null) {
                FurnaceCycle.save(saved,missing);
                var tag = StackData.getOrCreateTag(focus.stack());
                if (saved.isEmpty()) tag.remove(TAG_UI_BE_NBT);
                else tag.put(TAG_UI_BE_NBT,saved);
                if (missing == 0) {
                    var props = tag.getCompound(TAG_UI_STATE_NBT).getCompound("Properties");
                    if (props.contains("lit")) props.putString("lit",Boolean.toString(saved.getInt("BurnTime") > 0));
                }
                return;
            }
            ((FurnaceCycle.Host)live).abovethememe$missing(missing);
            if (missing == 0) FurnaceCycle.restoreLight(focus.level(), live, mount != null);
            if (mount == null) live.setChanged();
            else BlockUiGraftManager.machineChanged(focus.level(),focus.pos(),mount,live);
        }
    }

    private static int cycle(int recorded, boolean regular) {
        return recorded >= 2 && recorded <= Short.MAX_VALUE ? recorded : regular ? 200 : 100;
    }

    /** Carry only the cut mask on the single actual furnace drop. The normal drop path
     * handles the inventory and XP separately. Vanilla reads this tag on placement. */
    public static List<ItemStack> carryMissing(List<ItemStack> drops, BlockState state, @Nullable BlockEntity be) {
        if (!(be instanceof FurnaceCycle.Host host) || host.abovethememe$missing()==0
                || !be.getType().isValid(state)) return drops;
        for (int i=0; i<drops.size(); i++) {
            var drop = drops.get(i);
            if (drop.isEmpty() || !drop.is(state.getBlock().asItem())) continue;
            var copy = drop.copyWithCount(1);
            var payload = StackData.getOrCreateTagElement(copy, "BlockEntityTag");
            FurnaceCycle.save(payload,host.abovethememe$missing());
            BlockItem.setBlockEntityData(copy,be.getType(),payload);
            var result = new ArrayList<>(drops);
            result.set(i,copy);
            if (drop.getCount()>1) result.add(drop.copyWithCount(drop.getCount()-1));
            return result;
        }
        return drops;
    }

    @Nullable private static Source source(Focus focus) {
        if (focus.item()) {
            ItemStack stack = focus.stack();
            if (stack.getCount()!=1 || !(stack.getItem() instanceof JsonTraitPaperItem) || !StackData.hasTag(stack)) return null;
            var tag = StackData.getTag(stack);
            if (!KIND_BLOCK_UI.equals(tag.getString(TAG_PAPER_KIND)) || !tag.getBoolean(TAG_UI_HAS_BE)
                    || tag.getBoolean(TAG_UI_REMOTE_LINK)
                    || tag.contains(TAG_UI_BE_NBT) && !tag.contains(TAG_UI_BE_NBT,Tag.TAG_COMPOUND)) return null;
            var saved = tag.getCompound(TAG_UI_BE_NBT);
            String id = tag.getString(TAG_BLOCK_SOURCE_ID);
            // A UI cut from an unplaced block item has its state, but may lack a BE id.
            if (!id.equals(tag.getCompound(TAG_UI_STATE_NBT).getString("Name"))
                    || saved.contains("id") && !id.equals(saved.getString("id"))
                    || !(id.equals("minecraft:furnace")
                    || id.equals("minecraft:smoker") || id.equals("minecraft:blast_furnace"))) return null;
            boolean input = saved.getList("Items",Tag.TAG_COMPOUND).stream()
                    .anyMatch(entry -> entry instanceof CompoundTag item && item.getByte("Slot") == 0);
            int ticks = cycle(input ? saved.getInt("CookTimeTotal") : 0, id.equals("minecraft:furnace"));
            return new Source(null, saved, ticks, null, tag.getBoolean(BlockUiGraftManager.MUTED));
        }
        if (!focus.block() || !focus.level().hasChunkAt(focus.pos())) return null;
        var level = focus.level();
        var pos = focus.pos();
        var mount = BlockUiGraftManager.getServerGraft(level,pos);
        BlockEntity be = mount != null ? BlockUiGraftManager.getVirtualBlockEntity(level,pos)
                : level.getChunkAt(pos).getBlockEntity(pos);
        if (!(be instanceof AbstractFurnaceBlockEntity furnace) || furnace.isRemoved()
                || !(be instanceof FurnaceCycle.Host host) || MachineAutomation.disabled(be)
                || (mount != null && (mount.remoteLink || BlockUiGraftManager.isMountedOpen(level,pos)))) return null;
        var type = be.getType();
        if (type != BlockEntityType.FURNACE && type != BlockEntityType.BLAST_FURNACE && type != BlockEntityType.SMOKER)
            return null;
        int ticks = cycle(furnace.getItem(0).isEmpty() ? 0 : host.abovethememe$timer().get(3),
                type == BlockEntityType.FURNACE);
        boolean muted = mount != null ? mount.machineData.getBoolean(BlockUiGraftManager.MUTED)
                : BlockMechanicManager.hasFlag(level,pos,BlockEssence.AMBIENT);
        return new Source(furnace, null, ticks, mount, muted);
    }

    @Nullable private static Piece read(ItemStack paper) {
        if (paper.getCount()!=1 || !ConceptRules.special(paper)) return null;
        String key = ConceptRules.key(paper);
        if (!key.startsWith(PREFIX)) return null;
        for (var part : PARTS) {
            int bits = key.equals(PREFIX+part.key) ? part.both
                    : key.equals(PREFIX+part.key+"/1") ? part.first
                    : key.equals(PREFIX+part.key+"/2") ? part.second : 0;
            if (bits == 0) continue;
            var p = new Piece(part,bits,part == Part.TIME ? StackData.getTag(paper).getInt(DURATION) : 0);
            return p.valid() ? p : null;
        }
        return null;
    }

    private ItemStack write(Piece p) {
        var result = paper(p.key(), "熔炼 · " + p.name(), p.hint());
        if (p.part == Part.TIME) StackData.getOrCreateTag(result).putInt(DURATION,p.ticks);
        return result;
    }

    private void reshape(ItemStack paper, Piece p) {
        // Only change our keys. Retain names, enchantments, other grafts and foreign NBT.
        StackData.getOrCreateTag(paper).merge(StackData.getTag(write(p)));
    }

    @Override public String prefix() { return PREFIX; }

    @Override public void list(Focus focus, List<TraitEntry> entries) {
        if (focus.target() instanceof Chicken chicken) {
            var installed = clock(chicken);
            if (installed != null) row(entries, installed.key(), "[产蛋] 取回" + installed.name(),
                    "当前还剩 " + chicken.eggTime + " 刻。切回后恢复安装前的产蛋倒计时");
            return;
        }
        var parent = read(focus.stack());
        if (parent != null) {
            if (parent.bits == parent.part.both) {
                for (int bit : new int[]{parent.part.first,parent.part.second}) {
                    var child = parent.half(bit);
                    row(entries,child.key(),"[再切] " + child.name(),
                            "另一半留在原纸。单独从炉中移除本件时，" + child.part.hint(bit));
                }
            }
            return;
        }
        var machine = source(focus);
        if (machine == null || (machine.missing() & ~ALL)!=0) return;
        for (var part : PARTS) {
            var p = machine.present(part);
            if (p.valid()) row(entries,p.key(),"[熔炼] " + p.name(),part.hint(p.bits));
        }
    }

    @Override public ItemStack cut(Focus focus, String key) {
        if (focus.target() instanceof Chicken chicken) {
            var installed = clock(chicken);
            if (installed == null || !installed.key().equals(key)) return ItemStack.EMPTY;
            var data = chicken.getPersistentData();
            chicken.eggTime = Math.max(1,data.getCompound(CLOCK).getInt("prior"));
            data.remove(CLOCK);
            return write(installed);
        }
        var parent = read(focus.stack());
        if (parent != null) {
            if (parent.bits != parent.part.both) return ItemStack.EMPTY;
            for (int bit : new int[]{parent.part.first,parent.part.second}) {
                var child = parent.half(bit);
                if (!child.key().equals(key)) continue;
                reshape(focus.stack(),parent.half(parent.bits ^ bit));
                return write(child);
            }
            return ItemStack.EMPTY;
        }
        var machine = source(focus);
        if (machine == null || (machine.missing() & ~ALL)!=0) return ItemStack.EMPTY;
        for (var part : PARTS) {
            var p = machine.present(part);
            if (p.valid() && p.key().equals(key)) {
                machine.set(focus,machine.missing() | p.bits);
                return write(p);
            }
        }
        return ItemStack.EMPTY;
    }

    @Override public boolean apply(Focus focus, ItemStack paper, String key) {
        var p = read(paper);
        if (p == null || !p.key().equals(key)) return false;
        if (focus.target() instanceof Chicken chicken && p.part == Part.TIME) {
            if (chicken.getPersistentData().contains(CLOCK)
                    || NativeMobMechanicEngine.hasSeveredBio(chicken,NativeMobMechanicEngine.BIO_CHICKEN_EGG)) return false;
            var timer = new CompoundTag();
            timer.putInt("bits",p.bits);
            timer.putInt(DURATION,p.ticks);
            timer.putInt("prior",chicken.eggTime);
            chicken.getPersistentData().put(CLOCK,timer);
            chicken.eggTime = p.ticks;
            ConceptSight.tell(focus.actor(), Component.literal("熔炼产蛋 · 每 " + p.ticks + " 刻一枚"),true);
            return true;
        }
        var sibling = read(focus.stack());
        if (sibling != null) {
            if (sibling.part != p.part || (sibling.bits & p.bits)!=0) return false;
            var whole = new Piece(p.part,sibling.bits | p.bits,sibling.ticks + p.ticks);
            if (!whole.valid()) return false;
            reshape(focus.stack(),whole);
            return true;
        }
        var machine = source(focus);
        if (machine == null || (machine.missing() & ~ALL)!=0 || (machine.missing() & p.bits)!=p.bits) {
            focus.actor().displayClientMessage(Component.literal("需要对应的缺件熔炉、机器纸或互补的半张纸。"),true);
            return false;
        }
        machine.set(focus,machine.missing() & ~p.bits);
        return true;
    }

    @Nullable private static Piece clock(Chicken chicken) {
        if (!chicken.getPersistentData().contains(CLOCK,Tag.TAG_COMPOUND)) return null;
        var timer = chicken.getPersistentData().getCompound(CLOCK);
        var p = new Piece(Part.TIME,timer.getInt("bits"),timer.getInt(DURATION));
        return p.valid() ? p : null;
    }

    /** Called only after vanilla actually laid an egg. Vanilla owns the countdown and drops. */
    public static void afterEgg(Chicken chicken) {
        var installed = clock(chicken);
        if (installed != null) chicken.eggTime = installed.ticks;
    }
}
