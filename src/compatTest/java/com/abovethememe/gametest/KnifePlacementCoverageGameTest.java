package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;

/** Placement is its own paper, even on blocks with additional item powers.
 * This test exercises the storage path. It never places a sampled block in the world. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePlacementCoverageGameTest {
    private static final Path REPORT = Path.of("knife-placement-coverage.tsv");
    private static final String BASE = BlockItem.class.getName();
    private static final String USE_ON = Type.getMethodDescriptor(Type.getType(InteractionResult.class), Type.getType(UseOnContext.class));
    private static final String PLACE = Type.getMethodDescriptor(Type.getType(InteractionResult.class), Type.getType(BlockPlaceContext.class));

    @GameTest(template = "arena", batch = "knife_placement_coverage", timeoutTicks = 1800)
    public static void placementPapersRoundTripForRegisteredModBlocks(GameTestHelper h) {
        var stone = new Row(ForgeRegistries.ITEMS.getKey(Items.STONE));
        stone.sample(h);
        h.assertTrue("PASS".equals(stone.status), "Stone placement control failed at " + stone.stage + " " + stone.reason);
        h.assertTrue(placements(new ItemStack(Items.STICK)).isEmpty(), "Plain stick has placement before graft");
        new Scan().batch(h);
    }

    private static boolean external(ResourceLocation id) {
        return !id.getNamespace().equals("minecraft") && !id.getNamespace().equals(AboveTheMemeMod.MOD_ID);
    }

    private static List<TraitEntry> placements(ItemStack stack) {
        return ItemMechanicInspector.collectItemEntries(stack).stream()
                .filter(e -> e.kind()==KIND_ITEM_SPECIAL && e.keyId().startsWith("placement:")).toList();
    }

    // Read descriptors without resolving unrelated client-only method types. Inherited
    // vanilla specializations (signs, beds, etc.) are distinguished from mod overrides.
    private static final class Hooks {
        String useOn = BASE, place = BASE;

        Hooks(Class<?> type) {
            for (Class<?> current=type; current!=null && current!=BlockItem.class; current=current.getSuperclass()) {
                if (!useOn.equals(BASE) && !place.equals(BASE)) break;
                String owner = current.getName();
                String name = Type.getInternalName(current);
                try (var bytes = current.getResourceAsStream("/"+name+".class")) {
                    if (bytes==null) throw new IOException("No class resource");
                    var reader = new ClassReader(bytes);
                    if (!name.equals(reader.getClassName())) throw new IOException("Wrong class resource");
                    reader.accept(new ClassVisitor(Opcodes.ASM9) {
                        @Override public MethodVisitor visitMethod(int access,String method,String desc,
                                                                  String signature,String[] exceptions) {
                            if ((access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC)) != Opcodes.ACC_PUBLIC)
                                return null;
                            if (useOn.equals(BASE) && USE_ON.equals(desc) && (method.equals("useOn") || method.equals("m_6225_")))
                                useOn = owner;
                            if (place.equals(BASE) && PLACE.equals(desc) && (method.equals("place") || method.equals("m_40576_")))
                                place = owner;
                            return null;
                        }
                    }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                } catch (IOException | RuntimeException | LinkageError unavailable) {
                    if (useOn.equals(BASE)) useOn = "?";
                    if (place.equals(BASE)) place = "?";
                    break;
                }
            }
        }
    }

    private static final ClassValue<Hooks> HOOKS = new ClassValue<>() {
        @Override protected Hooks computeValue(Class<?> type) { return new Hooks(type); }
    };

    private static String custom(String owner) {
        return owner.equals("?") ? "?" : bit(!owner.startsWith("net.minecraft.") && !owner.startsWith("net.minecraftforge."));
    }

    private static String overridden(String owner) {
        return owner.equals("?") ? "?" : bit(!owner.equals(BASE));
    }

    private static String bit(boolean b) { return b ? "1" : "0"; }

    private static final class Row {
        final ResourceLocation id;
        final String key;
        String itemClass="", block="", blockClass="", useOn="?", place="?", blockEntity="?";
        String status="", stage="registry", reason="";
        boolean available, entry, severed, grafted, returned, noSecondCut, noSecondReturn;

        Row(ResourceLocation id) {
            this.id = id;
            key = "placement:" + id;
        }

        private void unsupported(String why) {
            status = "UNSUPPORTED";
            reason = why;
        }

        void sample(GameTestHelper h) {
            try {
                var item = (BlockItem) ForgeRegistries.ITEMS.getValue(id);
                itemClass = item.getClass().getName();
                var hooks = HOOKS.get(item.getClass());
                useOn = hooks.useOn;
                place = hooks.place;
                var target = item.getBlock();
                block = String.valueOf(ForgeRegistries.BLOCKS.getKey(target));
                blockClass = target.getClass().getName();
                blockEntity = bit(target.defaultBlockState().hasBlockEntity());
                stage = "default_stack";
                if (!item.isEnabled(h.getLevel().enabledFeatures())) { unsupported("disabled"); return; }
                var original = item.getDefaultInstance();
                if (original.isEmpty()) { unsupported("empty_default"); return; }
                if (!original.is(item)) { unsupported("substituted_default"); return; }
                available = true;
                inspect(original.copy());
            } catch (Broken violation) {
                status = "INVARIANT";
                reason = violation.getMessage();
            } catch (RuntimeException | LinkageError | AssertionError error) {
                status = "ERROR";
                String message = error.toString().replace('\t',' ').replace('\n',' ').replace('\r',' ');
                reason = message.substring(0,Math.min(240,message.length()));
            }
        }

        private void identity(CompoundTag tag) {
            require(tag!=null && JsonTraitPaperItem.KIND_ITEM_SPECIAL.equals(tag.getString(JsonTraitPaperItem.TAG_PAPER_KIND)),
                    "wrong_paper_kind");
            require(key.equals(tag.getString(JsonTraitPaperItem.TAG_KEY_ID)), "wrong_placement_key");
            require(id.toString().equals(tag.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID)), "wrong_source_item");
        }

        private static ItemStack cut(ItemStack stack,TraitEntry row) {
            return ItemMechanicInspector.severItemTrait(stack,row.kind(),row.traitBit(),row.keyId());
        }

        private static ItemStack reload(ItemStack stack) { return ItemStack.of(stack.save(new CompoundTag())); }

        private void inspect(ItemStack donor) {
            stage = "collect";
            var rows = placements(donor);
            if (rows.isEmpty()) { unsupported("no_placement_row"); return; }
            require(rows.size()==1, "duplicate_placement_rows");
            var row = rows.get(0);
            require(key.equals(row.keyId()), "wrong_placement_row");
            entry = true;
            if (row.severed()) { unsupported("already_severed_default"); return; }

            stage = "sever";
            var original = donor.getItem();
            int count = donor.getCount();
            boolean special = ItemMechanicInspector.isSpecialSevered(donor);
            ItemStack sheet = cut(donor,row);
            require(donor.is(original) && donor.getCount()==count, "changed_donor");
            require(ItemMechanicInspector.isSpecialSevered(donor)==special, "changed_item_power");
            if (sheet.isEmpty()) {
                require(placements(donor).stream().anyMatch(e -> key.equals(e.keyId()) && !e.severed()), "rejected_but_disabled");
                unsupported("sever_rejected");
                return;
            }
            require(sheet.getCount()==1 && sheet.getItem() instanceof JsonTraitPaperItem, "bad_paper");
            identity(sheet.getTag());
            severed = true;
            stage = "duplicate_cut";
            donor = reload(donor);
            require(donor.is(original) && donor.getCount()==count, "lost_donor_after_save");
            require(placements(donor).stream().noneMatch(e -> !e.severed()), "placement_still_active");
            require(cut(donor,row).isEmpty(), "duplicate_source_cut");
            noSecondCut = true;

            stage = "graft";
            sheet = reload(sheet);
            identity(sheet.getTag());
            var host = new ItemStack(Items.STICK);
            if (!ConceptItemGrafting.graftTraitOntoItem(host,sheet)) {
                require(!ConceptItemGrafting.hasAnyGraft(host), "partial_graft");
                unsupported("graft_rejected");
                return;
            }
            host = reload(host);
            var list = ConceptItemGrafting.getGraftedTraitsTag(host);
            require(list.size()==1 && key.equals(list.getCompound(0).getString("keyId")), "wrong_host_record");
            identity(list.getCompound(0).getCompound("paperTag"));
            grafted = true;

            stage = "ungraft";
            var removable = ItemMechanicInspector.collectItemEntries(host).stream().filter(e ->
                    e.kind()==KIND_ITEM_SPECIAL && "ungraft:0".equals(e.keyId()) && !e.severed()).toList();
            require(removable.size()==1, "bad_cutback_row");
            var back = cut(host,removable.get(0));
            require(back.getCount()==1 && back.getItem() instanceof JsonTraitPaperItem, "bad_cutback_paper");
            identity(reload(back).getTag());
            require(host.is(Items.STICK) && host.getCount()==1 && !ConceptItemGrafting.hasAnyGraft(host), "changed_or_still_grafted");
            returned = true;
            stage = "duplicate_return";
            require(cut(reload(host),removable.get(0)).isEmpty(), "duplicate_cutback");
            noSecondReturn = true;
            status = "PASS";
            stage = "complete";
        }

        String detail() {
            return String.join("\t",id.getNamespace(),id.toString(),block,itemClass,blockClass,overridden(useOn),
                    overridden(place),custom(useOn),custom(place),useOn,place,blockEntity,bit(available),bit(entry),
                    bit(severed),bit(noSecondCut),bit(grafted),bit(returned),bit(noSecondReturn),status,stage,reason);
        }
    }

    private static final class Broken extends RuntimeException {
        Broken(String message) { super(message); }
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new Broken(message);
    }

    private static final class Scan {
        final List<ResourceLocation> ids = ForgeRegistries.ITEMS.getEntries().stream()
                .filter(e -> e.getValue() instanceof BlockItem).map(e -> e.getKey().location())
                .filter(KnifePlacementCoverageGameTest::external).sorted().toList();
        final List<String> lines = new ArrayList<>();
        int next, entries, severed, grafted, passed, unsupported, errors, broken;
        String firstFailure = "";

        Scan() {
            lines.add("namespace\titem\tblock\titem_class\tblock_class\toverride_use_on\toverride_place\tcustom_use_on"
                    + "\tcustom_place\tuse_on_owner\tplace_owner\tblock_entity\tavailable\tplacement_row\tsevered"
                    + "\tno_duplicate_cut\tgrafted\treturned\tno_duplicate_return\tstatus\tstage\treason");
        }

        void batch(GameTestHelper h) {
            int end = Math.min(next+96,ids.size());
            long deadline = System.nanoTime()+12_000_000L;
            while (next<end) {
                var row = new Row(ids.get(next++));
                row.sample(h);
                lines.add(row.detail());
                if (row.entry) entries++;
                if (row.severed) severed++;
                if (row.grafted) grafted++;
                switch (row.status) {
                    case "PASS" -> passed++;
                    case "UNSUPPORTED" -> unsupported++;
                    case "ERROR" -> errors++;
                    default -> broken++;
                }
                if (firstFailure.isEmpty() && (row.status.equals("ERROR") || row.status.equals("INVARIANT")))
                    firstFailure = row.id+" "+row.stage+" "+row.reason;
                if (System.nanoTime()>=deadline) break;
            }
            if (next<ids.size()) h.runAfterDelay(1,() -> batch(h));
            else finish(h);
        }

        void finish(GameTestHelper h) {
            try {
                Files.write(REPORT,lines,StandardCharsets.UTF_8);
            } catch (IOException failure) {
                h.fail("Could not export placement census " + failure);
                return;
            }
            AboveTheMemeMod.LOGGER.info("PLACEMENT_COVERAGE scanned={} rows={} severed={} grafted={} passed={} unsupported={} errors={} invariants={} report={}",
                    ids.size(),entries,severed,grafted,passed,unsupported,errors,broken,REPORT.toAbsolutePath());
            h.assertTrue(lines.size()==ids.size()+1 && passed+unsupported+errors+broken==ids.size(), "Incomplete placement census");
            h.assertTrue(errors+broken==0, "Placement coverage failure " + firstFailure + " (see " + REPORT + ")");
            h.succeed();
        }
    }
}
