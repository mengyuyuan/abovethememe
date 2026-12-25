package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Differential placement in an isolated test arena. First require a working survival
 * control. Compare the real blocks produced by the same click, never a default-state
 * replacement. A control that cannot place is an explicit unknown in the report. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePlacementActionsGameTest {
    private record Ground(Block base, Direction face, boolean sneak, boolean wet) {
        Ground(Block base) { this(base,Direction.UP,false,false); }

        BlockHitResult prepare(Site s) {
            reset(s);
            var support = s.target().relative(face.getOpposite());
            if (face==Direction.UP && base!=Blocks.WATER)
                s.level().setBlock(support.below(),Blocks.STONE.defaultBlockState(),18);
            s.level().setBlock(support,base.defaultBlockState(),18);
            if (face==Direction.UP && base==Blocks.STONE) {
                s.level().setBlock(support.east(),Blocks.STONE.defaultBlockState(),18);
                s.level().setBlock(support.west(),Blocks.STONE.defaultBlockState(),18);
            }
            if (base==Blocks.WATER) {
                var delta = Vec3.atBottomCenterOf(s.target()).subtract(s.miner().getEyePosition());
                s.miner().setYRot((float)-Math.toDegrees(Math.atan2(delta.x,delta.z)));
                s.miner().setXRot((float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance())));
            }
            if (wet) s.level().setBlock(s.target(),Blocks.WATER.defaultBlockState(),18);
            s.miner().setShiftKeyDown(sneak);
            var click = Vec3.atCenterOf(s.target()).subtract(Vec3.atLowerCornerOf(face.getNormal()).scale(.5));
            return new BlockHitResult(click,face,support,false);
        }
    }

    private static final List<Ground> BASES = List.of(new Ground(Blocks.STONE),new Ground(Blocks.FARMLAND),
            new Ground(Blocks.STONE,Direction.UP,true,false),new Ground(Blocks.STONE,Direction.SOUTH,false,false),
            new Ground(Blocks.STONE,Direction.DOWN,false,false),new Ground(Blocks.GRASS_BLOCK),
            new Ground(Blocks.SAND),new Ground(Blocks.SOUL_SAND),new Ground(Blocks.MYCELIUM),
            new Ground(Blocks.END_STONE),new Ground(Blocks.OAK_LOG),
            new Ground(Blocks.DIRT,Direction.UP,false,true), new Ground(Blocks.SAND,Direction.UP,false,true),
            new Ground(Blocks.STONE,Direction.SOUTH,true,false),new Ground(Blocks.STONE,Direction.DOWN,true,false),
            new Ground(Blocks.SCULK),new Ground(Blocks.MUD),new Ground(Blocks.MUD,Direction.UP,false,true),
            new Ground(Blocks.FARMLAND,Direction.UP,false,true),new Ground(Blocks.CRIMSON_NYLIUM));

    private record Result(BlockState state, String entity, String slots) {
        static Result inspect(Site s) {
            var be = s.level().getBlockEntity(s.target());
            return new Result(s.level().getBlockState(s.target()),
                    be==null ? "" : String.valueOf(ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(be.getType())),
                    be instanceof Container inventory ? String.valueOf(inventory.getContainerSize()) : "");
        }
    }

    private static void reset(Site s) {
        var p = s.miner();
        if (p.isUsingItem()) p.stopUsingItem();
        if (p.containerMenu!=p.inventoryMenu) p.closeContainer();
        p.getInventory().clearContent();
        p.setShiftKeyDown(false);
        p.moveTo(s.floor().getX()+.5,s.floor().getY()+1,s.floor().getZ()+.5,90,35);
        p.setYRot(90);
        p.setXRot(35);
        p.getFoodData().setFoodLevel(20);
        var level = s.level();
        // A seal door occupies a large frame. Some custom logs leave block entities
        // behind even after their state becomes air. Prevent either from polluting
        // the next control. Only the empty test volume above our platform is reset.
        for (var at : BlockPos.betweenClosed(s.target().offset(-3,0,-3),s.target().offset(3,8,3))) {
            if (level.isEmptyBlock(at) && !at.equals(s.target())) continue;
            var pos = at.immutable();
            var chunk = level.getChunkAt(pos);
            if (chunk.getBlockEntity(pos,net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK)
                    instanceof Container c) c.clearContent();
            level.setBlock(pos,Blocks.AIR.defaultBlockState(),18);
            if (chunk.getBlockEntities().containsKey(pos)) level.removeBlockEntity(pos);
        }
        level.setBlock(s.target().below(),Blocks.AIR.defaultBlockState(),18);
        level.setBlock(s.target().below(2),Blocks.AIR.defaultBlockState(),18);
        level.setBlock(s.target().below().east(),Blocks.AIR.defaultBlockState(),18);
        level.setBlock(s.target().below().west(),Blocks.AIR.defaultBlockState(),18);
        if (level.getChunkAt(s.target()).getBlockEntities().containsKey(s.target()))
            throw new AssertionError("Stale entity before next trial at "+s.target());
        // Removing a jar can spawn a pixie in the next sample's collision box.
        // The arena is fresh and a complete paired trial runs in one server tick.
        for (var spawned : level.getEntities((net.minecraft.world.entity.Entity)null,
                new net.minecraft.world.phys.AABB(s.target()).inflate(1,2,1),
                e -> e.tickCount==0 && !(e instanceof net.minecraft.world.entity.player.Player)))
            spawned.discard();
    }

    private static boolean use(Site s, ItemStack held, BlockHitResult hit) {
        var p = s.miner();
        p.setItemInHand(MAIN_HAND,held);
        if (s.level().getBlockState(hit.getBlockPos()).is(Blocks.WATER))
            return p.gameMode.useItem(p,s.level(),held,MAIN_HAND).consumesAction();
        return p.gameMode.useItemOn(p,s.level(),held,MAIN_HAND,hit).consumesAction();
    }

    private static final class Check {
        final ResourceLocation id;
        String surface="", status="NO_CONTROL", reason="unsupported_surface";
        Result nativeResult, grafted;
        Check(ResourceLocation id) { this.id=id; }

        void compare(Site s) {
            var item = (BlockItem)ForgeRegistries.ITEMS.getValue(id);
            var block = item.getBlock();
            // Some mod registries expose unfinished template entities whose
            // constructor throws before Forge can finish capturing any change.
            // Check the same factory first, so the reference cannot corrupt the arena.
            if (block instanceof net.minecraft.world.level.block.EntityBlock factory) {
                try {
                    factory.newBlockEntity(s.target(),block.defaultBlockState());
                } catch (RuntimeException | LinkageError unavailable) {
                    reason="control_factory_"+unavailable.getClass().getSimpleName();
                    AboveTheMemeMod.LOGGER.info("PLACEMENT_NO_CONTROL id={} reason={}",id,reason);
                    return;
                }
            }
            var choices = new ArrayList<>(BASES);
            if (id.getPath().endsWith("_top")) {
                var lower = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(id.getNamespace(),
                        id.getPath().substring(0,id.getPath().length()-4)+"_bottom"));
                if (lower!=null && lower!=Blocks.AIR) choices.add(0,new Ground(lower));
            }
            if (block instanceof net.minecraft.world.level.block.FrogspawnBlock
                    || item instanceof net.minecraft.world.item.PlaceOnWaterBlockItem)
                choices.add(0,new Ground(Blocks.WATER));
            for (var base : choices) {
                var click = base.prepare(s);
                surface = Objects.requireNonNull(ForgeRegistries.BLOCKS.getKey(base.base)).toString()
                        +(base.face==Direction.UP ? "" : "/"+base.face)+(base.wet ? "/water" : "")+(base.sneak ? "/sneak" : "");
                var original = new ItemStack(item);
                s.miner().getCooldowns().removeCooldown(item);
                boolean success = use(s,original,click);
                var reference = Result.inspect(s);
                if (!success || reference.state.isAir() || reference.state.is(Blocks.WATER) || !original.isEmpty()) {
                    reason = !success ? "control_refused" : reference.state.isAir() ? "control_no_block" : "control_not_consumed";
                    continue;
                }
                nativeResult = reference;
                click = base.prepare(s);
                s.miner().getCooldowns().removeCooldown(item);
                var donor = new ItemStack(item);
                var paper = ItemMechanicInspector.severItemTrait(donor,KIND_ITEM_SPECIAL,0,"placement:"+id);
                var host = new ItemStack(Items.STICK);
                host.getOrCreateTag().putString("control",id.toString());
                status = "MISMATCH";
                if (paper.isEmpty() || !ConceptItemGrafting.graftTraitOntoItem(host,paper)) {
                    reason="attach_failed";
                    return;
                }
                paper.shrink(1);
                var reloaded = ItemStack.of(host.serializeNBT());
                boolean used = use(s,reloaded,click);
                grafted = Result.inspect(s);
                if (!used || !reference.state.is(grafted.state.getBlock())) reason="different_block";
                else if (!reference.entity.equals(grafted.entity) || !reference.slots.equals(grafted.slots)) reason="different_entity";
                else if (!reloaded.is(Items.STICK) || reloaded.getCount()!=1 || s.miner().getMainHandItem()!=reloaded
                        || !id.toString().equals(reloaded.getOrCreateTag().getString("control"))) reason="carrier_changed";
                else if (ConceptItemGrafting.hasAnyGraft(reloaded)
                        || !ConceptItemGrafting.ungraftAt(reloaded,0,"Probe").isEmpty()) reason="still_attached";
                else if (!reference.equals(grafted)) { status="VARIANT"; reason="state_properties"; }
                else { status="PASS"; reason=""; }
                return;
            }
        }

        String line() {
            return String.join("\t",id.toString(),surface,nativeResult==null ? "" : nativeResult.state.toString(),
                    grafted==null ? "" : grafted.state.toString(),nativeResult==null ? "" : nativeResult.entity,
                    grafted==null ? "" : grafted.entity,nativeResult==null ? "" : nativeResult.slots,
                    grafted==null ? "" : grafted.slots,status,reason);
        }
    }

    @GameTest(template="arena",batch="knife_real_placements",timeoutTicks=2400)
    public static void compareModBlockPlacementsInSurvival(GameTestHelper h) {
        com.abovethememe.gametest.GameTestProfiles.install(h.getLevel().getServer());
        // Keep enough block light even if random game time changes during the batch.
        // The lamp is outside the reset area and has time to propagate before the first crop.
        var lamp = h.absolutePos(new BlockPos(5,3,5)).south(2).east(2);
        h.getLevel().setBlockAndUpdate(lamp,Blocks.SEA_LANTERN.defaultBlockState());
        h.runAfterDelay(12,() -> KnifeBorrowedToolGameTest.arena(h,s -> {
            var ids = ForgeRegistries.ITEMS.getEntries().stream().filter(e -> e.getValue() instanceof BlockItem)
                    .map(e -> e.getKey().location()).filter(id -> !id.getNamespace().equals("minecraft")
                            && !id.getNamespace().equals(AboveTheMemeMod.MOD_ID)).sorted().toList();
            var report = new ArrayList<String>();
            report.add("item\tsurface\tnative_block\tgrafted_block\tnative_entity\tgrafted_entity\tnative_slots\tgrafted_slots\tstatus\treason");
            var counts = new TreeMap<String,Integer>();
            var variations = new ArrayList<String>();
            variations.add("item\tpaired_trials\tnative_states\tgrafted_states\tequal_set");
            var control = new Check(new ResourceLocation("minecraft","stone"));
            control.compare(s);
            h.assertTrue("PASS".equals(control.status),"Vanilla placement control "+control.line());
            for (var id : ids) {
                var check = new Check(id);
                try {
                    check.compare(s);
                } catch (RuntimeException | LinkageError error) {
                    check.status="ERROR";
                    check.reason=error.getClass().getSimpleName();
                    AboveTheMemeMod.LOGGER.warn("PLACEMENT_ACTION_ERROR {}",id,error);
                } finally {
                    reset(s);
                }
                report.add(check.line());
                counts.merge(check.status,1,Integer::sum);
                if (check.status.equals("VARIANT")) {
                    // Never relabel a first-trial difference as an exact match.
                    var originals = new java.util.TreeSet<String>();
                    var copies = new java.util.TreeSet<String>();
                    originals.add(check.nativeResult.state.toString());
                    copies.add(check.grafted.state.toString());
                    for (int round=1; round<40; ++round) {
                        var repeat = new Check(id);
                        repeat.compare(s);
                        h.assertTrue(repeat.status.equals("PASS") || repeat.status.equals("VARIANT"),
                                "Unstable variant transfer "+repeat.line());
                        originals.add(repeat.nativeResult.state.toString());
                        copies.add(repeat.grafted.state.toString());
                    }
                    reset(s);
                    variations.add(String.join("\t",id.toString(),"40",String.join(" | ",originals),
                            String.join(" | ",copies),String.valueOf(originals.equals(copies))));
                    AboveTheMemeMod.LOGGER.info("PLACEMENT_VARIANTS id={} paired=40 native={} grafted={} equalSet={}",
                            id,originals.size(),copies.size(),originals.equals(copies));
                }
            }
            try {
                Files.write(Path.of("knife-placement-actions.tsv"),report);
                Files.write(Path.of("knife-placement-variants.tsv"),variations);
            }
            catch (IOException failure) { throw new AssertionError(failure); }
            AboveTheMemeMod.LOGGER.info("PLACEMENT_ACTIONS scanned={} result={}",ids.size(),counts);
            h.assertTrue(!counts.containsKey("MISMATCH") && !counts.containsKey("ERROR"),
                    "Placement mismatch. Check knife-placement-actions.tsv "+counts);
            s.level().removeBlock(lamp,false);
        }));
    }
}
