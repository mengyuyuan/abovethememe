package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import javax.annotation.Nullable;

/** Prepare the destination first. Only mark the original as severed once all of its local
 * resources can be moved. Never extract through a double chest's combined inventory. */
final class MachineTransfer {
    private static final Direction[] PORTS = {null,Direction.DOWN,Direction.UP,Direction.NORTH,
            Direction.SOUTH,Direction.WEST,Direction.EAST};

    private MachineTransfer() {}

    // Byte length alone misses the allocation cost of lists and nested item tags.
    // Round trip the real stack codec before touching any inventory, energy or fluid.
    static boolean fits(ServerLevel level, ItemStack paper) {
        var bytes = io.netty.buffer.Unpooled.buffer(512, 2 * 1024 * 1024);
        try {
            var buf = new net.minecraft.network.RegistryFriendlyByteBuf(bytes,level.registryAccess());
            StackData.write(buf,paper);
            var decoded = StackData.read(buf);
            return !buf.isReadable() && ItemStack.matches(paper,decoded);
        } catch (RuntimeException | LinkageError unreadable) {
            return false;
        } finally {
            bytes.release();
        }
    }

    static ItemStack cut(ServerLevel level, BlockPos pos, BlockState state, String name, int mask) {
        return cut(level,pos,state,name,mask,null, paper -> true);
    }

    static ItemStack cut(ServerLevel level, BlockPos pos, BlockState state, String name, int mask,
                         @Nullable BlockReturn.Cut origin, java.util.function.Predicate<ItemStack> deliver) {
        if (!BlockUiGraftManager.hasUiOrInteractiveFunction(level,pos,state)) return ItemStack.EMPTY;
        var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id == null) return ItemStack.EMPTY;
        var be = state.hasBlockEntity() ? level.getChunkAt(pos).getBlockEntity(pos) : null;
        if (be == null && state.hasBlockEntity()) return ItemStack.EMPTY;
        if (MachineWait.attached(be)) return ItemStack.EMPTY;
        java.util.function.Function<CompoundTag, ItemStack> build = payload -> {
            var paper = JsonTraitPaperItem.createBlockUiPaper(id.toString(),name,NbtUtils.writeBlockState(state),
                    be != null,payload,level.dimension().location().toString(),pos.asLong());
            if ((mask & BlockEssence.AMBIENT) != 0) StackData.getOrCreateTag(paper).putBoolean(BlockUiGraftManager.MUTED,true);
            if (origin != null) origin.stamp(level,pos,state,BlockMechanicManager.BLOCK_UI,paper);
            return paper;
        };
        // Keep ownership here until both the block update and the paper hand-off succeed.
        // Third party light engines and inventories can fail after the donor was emptied.
        CompoundTag snapshot = null;
        boolean dirty = false, marked = false, committed = false;
        try {
            CompoundTag payload = new CompoundTag();
            if (be != null) {
                snapshot = Port.saveWithFullMetadata(be);
                if (!fits(level,build.apply(snapshot))) return ItemStack.EMPTY;
                var trial = VirtualMachineScope.create(level,pos,state,snapshot);
                if (trial == null) return ItemStack.EMPTY;
                try {
                    if (!canMovePorts(be,trial)) return ItemStack.EMPTY;
                } finally {
                    Port.invalidateCaps(trial);
                }
                dirty = true;
                payload = snapshot.copy();
                if (!empty(be,payload)) return ItemStack.EMPTY;
                if (!TransferBatches.balancesMatch(snapshot, () -> Port.saveWithFullMetadata(be),true)) return ItemStack.EMPTY;
                if (cooking(be,snapshot) || be instanceof BrewingStandBlockEntity) {
                    // A fuel reserve, recipe experience and a brew in progress belong to the paper.
                    var blank = VirtualMachineScope.create(level,pos,state,null);
                    if (blank == null) return ItemStack.EMPTY;
                    CompoundTag reset;
                    try { reset = Port.saveWithFullMetadata(blank); }
                    finally { Port.invalidateCaps(blank); }
                    for (String key : new String[]{"CustomName","Lock"}) {
                        if (snapshot.contains(key)) reset.put(key,snapshot.get(key).copy());
                    }
                    Port.load(be, reset);
                    if (cooking(be,snapshot)) {
                        var cleared = Port.saveWithoutMetadata(be);
                        if (cleared.getLong("BurnTime")!=0 || cleared.getLong("CookTime")!=0
                                || be instanceof Container inventory && !inventory.isEmpty()) return ItemStack.EMPTY;
                    }
                }
                be.setChanged();
            }
            var paper = build.apply(payload);
            if (!fits(level,paper)) return ItemStack.EMPTY;
            marked = true;
            if (origin == null) BlockMechanicManager.setBlockFlag(level,pos,BlockMechanicManager.BLOCK_UI);
            else origin.apply(level,pos,BlockMechanicManager.BLOCK_UI);
            if (cooking(be,payload) && state.hasProperty(BlockStateProperties.LIT))
                level.setBlock(pos,state.setValue(BlockStateProperties.LIT,false),3);
            MachineAutomation.changed(level,pos);
            if (!deliver.test(paper)) return ItemStack.EMPTY;
            committed = true;
            return paper;
        } catch (RuntimeException | LinkageError ex) {
            AboveTheMemeMod.LOGGER.warn("Unable to transfer {} at {}",state,pos,ex);
            return ItemStack.EMPTY;
        } finally {
            if (!committed) {
                try {
                    if (dirty) {
                        Port.load(be, snapshot);
                        PortableMachineTicker.restore(be,snapshot);
                        be.setChanged();
                        if (state.hasProperty(BlockStateProperties.LIT) && level.getBlockState(pos).is(state.getBlock()))
                            level.setBlock(pos,state,3);
                        level.sendBlockUpdated(pos,state,state,3);
                    }
                } finally {
                    if (marked) BlockMechanicManager.clearSpecificBlockFlag(level,pos,BlockMechanicManager.BLOCK_UI);
                }
            }
        }
    }

    // Some Forge furnaces implement Container without extending the vanilla furnace.
    // Recognize the complete cooking schema, never a lone custom timer or tag name.
    static boolean restoreSpawner(ServerLevel level, BlockPos pos, CompoundTag tag) {
        if (!(level.getChunkAt(pos).getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity spawner))
            return false;
        String[] skill = tag.getString(JsonTraitPaperItem.TAG_KEY_ID).split("\\|", 3);
        if (skill.length < 2 || !"summon_ally".equals(skill[0])) return false;
        var id = net.minecraft.resources.ResourceLocation.tryParse(skill[1]);
        var type = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null) return false;
        spawner.setEntityId(type, level.random);
        spawner.setChanged();
        return true;
    }

    /** Return the current payload to the physical machine. Never write over newly inserted contents. */
    static boolean putBack(ServerLevel level, BlockPos pos, CompoundTag tag) {
        var state = level.getBlockState(pos);
        if (!String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()))
                .equals(tag.getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID))) return false;
        if (!tag.getBoolean(JsonTraitPaperItem.TAG_UI_HAS_BE)) return !state.hasBlockEntity();
        var be = level.getChunkAt(pos).getBlockEntity(pos);
        if (be == null) return false;
        CompoundTag before = null;
        try {
            if (be instanceof Container inventory && !inventory.isEmpty()
                    || be instanceof LecternBlockEntity lectern && lectern.hasBook()) return false;
            for (Direction side : PORTS) {
                var items = Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,side).orElse(null);
                if (items != null) for (int i = 0; i < items.getSlots(); i++)
                    if (!items.getStackInSlot(i).isEmpty()) return false;
                var energy = Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,side).orElse(null);
                if (energy != null && energy.getEnergyStored() > 0) return false;
                var fluid = Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,side).orElse(null);
                if (fluid != null) for (int i = 0; i < fluid.getTanks(); i++)
                    if (!fluid.getFluidInTank(i).isEmpty()) return false;
            }
            CompoundTag payload = tag.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT).copy();
            if (payload.isEmpty()) return true;
            var current = Port.saveWithFullMetadata(be);
            if (!current.getString("id").equals(payload.getString("id"))) return false;
            payload.putInt("x", pos.getX());
            payload.putInt("y", pos.getY());
            payload.putInt("z", pos.getZ());
            before = current;
            Port.load(be, payload);
            PortableMachineTicker.restore(be, payload);
            if (!TransferBatches.balancesMatch(payload, () -> Port.saveWithFullMetadata(be),false))
                throw new IllegalStateException("Machine did not restore stored energy");
            be.setChanged();
            if (cooking(be, payload) && state.hasProperty(BlockStateProperties.LIT))
                level.setBlock(pos, state.setValue(BlockStateProperties.LIT, payload.getInt("BurnTime") > 0), 3);
            return true;
        } catch (RuntimeException | LinkageError failure) {
            AboveTheMemeMod.LOGGER.warn("Unable to return {} at {}", state, pos, failure);
            if (before != null) {
                Port.load(be, before);
                PortableMachineTicker.restore(be, before);
                be.setChanged();
            }
            return false;
        }
    }

    private static boolean cooking(BlockEntity be, CompoundTag state) {
        return be instanceof AbstractFurnaceBlockEntity || be instanceof Container
                && state.contains("BurnTime",net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)
                && state.contains("CookTime",net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)
                && state.contains("CookTimeTotal",net.minecraft.nbt.Tag.TAG_ANY_NUMERIC);
    }

    /** A capability can expose an adjacent/shared network which is absent from its own NBT.
     * Check all nonempty ports against the restored instance before touching the donor. */
    private static boolean canMovePorts(BlockEntity source, BlockEntity trial) {
        boolean holdsEnergy = false, hasOutput = false;
        CompoundTag encoded = null, copyState = null;
        for (Direction side : PORTS) {
            var energy = Port.getCapability(source, net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,side).orElse(null);
            if (energy != null && energy.getEnergyStored() > 0) {
                var stored = Port.getCapability(trial, net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,side).orElse(null);
                int amount = energy.getEnergyStored();
                if (stored == null || stored == energy) return false;
                if (stored.getEnergyStored() != amount) {
                    if (stored.getEnergyStored() != 0 || stored.getMaxEnergyStored() != 0) return false;
                    if (encoded == null) {
                        encoded = Port.saveWithFullMetadata(source);
                        copyState = Port.saveWithFullMetadata(trial);
                    }
                    if (!TransferBatches.localCharge(encoded,copyState,amount)) return false;
                }
                holdsEnergy = true;
                // Different faces can expose the same cell. Use its output, never write through a locked input.
                if (TransferBatches.possible(amount, energy.extractEnergy(amount,true))) hasOutput = true;
            }
            var fluid = Port.getCapability(source, net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,side).orElse(null);
            if (fluid != null) {
                var tanks = Port.getCapability(trial, net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,side).orElse(null);
                for (int i=0;i<fluid.getTanks();i++) {
                    var content = fluid.getFluidInTank(i);
                    if (content.isEmpty()) continue;
                    if (tanks == null || tanks == fluid || i >= tanks.getTanks()
                            || !content.isFluidStackIdentical(tanks.getFluidInTank(i))
                            || !canDrain(content,fluid.drain(content.copy(),IFluidHandler.FluidAction.SIMULATE)))
                        return false;
                }
            }
            if (source instanceof Container) continue;
            var original = Port.getCapability(source, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,side).orElse(null);
            if (original == null) continue;
            var copy = Port.getCapability(trial, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,side).orElse(null);
            for (int i=0;i<original.getSlots();i++) {
                var item = original.getStackInSlot(i);
                if (item.isEmpty()) continue;
                if (copy == null || copy == original || i >= copy.getSlots()
                        || !ItemStack.matches(item,copy.getStackInSlot(i))
                        || !canTake(item,original.extractItem(i,item.getCount(),true))) return false;
            }
        }
        return !holdsEnergy || hasOutput;
    }

    private static boolean canTake(ItemStack sample, ItemStack taken) {
        return TransferBatches.possible(sample.getCount(),taken.getCount())
                && ItemStack.matches(sample.copyWithCount(taken.getCount()),taken);
    }

    private static FluidStack portion(FluidStack sample, int amount) {
        return sample.copyWithAmount(amount);
    }

    private static boolean canDrain(FluidStack sample, FluidStack taken) {
        // A full Fabric transfer retains even fractions of a millibucket. Only split
        // a stack when the quantities on both sides of each step are exact.
        return sample.isFluidStackIdentical(taken)
                || TransferBatches.possible(sample.getAmount(),taken.getAmount())
                && sample.isFluidStackIdentical(portion(sample,sample.getAmount()))
                && taken.isFluidStackIdentical(portion(sample,taken.getAmount()));
    }

    private static boolean empty(BlockEntity be, CompoundTag payload) {
        var batches = new TransferBatches();
        if (be instanceof Container container) {
            if (!container.isEmpty()) container.clearContent();
            if (!container.isEmpty()) return false;
        } else if (be instanceof LecternBlockEntity lectern && lectern.hasBook()) {
            lectern.setBook(ItemStack.EMPTY);
        }
        boolean exposed = false;
        for (Direction side : PORTS) {
            if (!(be instanceof Container)) {
                var items = Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,side).orElse(null);
                if (items != null) {
                    exposed = true;
                    for (int i=0;i<items.getSlots();i++) {
                        var item = items.getStackInSlot(i);
                        if (item.isEmpty()) continue;
                        int slot = i;
                        var sample = item.copy();
                        if (!batches.drain(sample.getCount(), () -> items.getStackInSlot(slot).getCount(), left -> {
                            var taken = items.extractItem(slot,left,false);
                            return !taken.isEmpty() && ItemStack.matches(sample.copyWithCount(taken.getCount()),taken)
                                    ? taken.getCount() : 0;
                        })) return false;
                    }
                }
            }
            var energy = Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,side).orElse(null);
            if (energy != null && energy.getEnergyStored() > 0) {
                int amount = energy.getEnergyStored();
                if (TransferBatches.possible(amount,energy.extractEnergy(amount,true))
                        && !batches.drain(amount,energy::getEnergyStored,left -> energy.extractEnergy(left,false)))
                    return false;
            }
            var fluid = Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,side).orElse(null);
            if (fluid != null) for (int i=0;i<fluid.getTanks();i++) {
                var contents = fluid.getFluidInTank(i);
                if (contents.isEmpty()) continue;
                int tank = i;
                var sample = contents.copy();
                if (sample.isFluidStackIdentical(portion(sample,sample.getAmount()))) {
                    if (!batches.drain(sample.getAmount(), () -> fluid.getFluidInTank(tank).getAmount(), left -> {
                        var taken = fluid.drain(portion(sample,left),IFluidHandler.FluidAction.EXECUTE);
                        return !taken.isEmpty() && taken.isFluidStackIdentical(portion(sample,taken.getAmount()))
                                ? taken.getAmount() : 0;
                    })) return false;
                } else if (!sample.isFluidStackIdentical(fluid.drain(sample.copy(),IFluidHandler.FluidAction.EXECUTE)))
                    return false;
                if (!fluid.getFluidInTank(i).isEmpty()) return false;
            }
        }
        for (Direction side : PORTS) {
            var energy = Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,side).orElse(null);
            if (energy != null && energy.getEnergyStored() != 0) return false;
        }
        if (!exposed && !(be instanceof Container) && !(be instanceof LecternBlockEntity)) {
            for (String key : new String[]{"Items","Inventory","inventory","Item","Bees","item"}) payload.remove(key);
        }
        return true;
    }
}
