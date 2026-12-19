package com.abovethememe.fabric;

import com.abovethememe.port.Port;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.TagValueOutput;

/** Player snapshots retain physical slot numbers. Portable chest contents use vanilla's item list. */
public final class InventoryIO {
    private InventoryIO() {}
    private static TagValueOutput output() {
        return TagValueOutput.createWithContext(ProblemReporter.DISCARDING,Port.registries());
    }

    public static ListTag save(Inventory inventory) {
        var out = output();
        inventory.save(out.list("Items", ItemStackWithSlot.CODEC));
        return out.buildResult().getListOrEmpty("Items");
    }

    public static void restore(Inventory inventory, ListTag contents) {
        var data = new CompoundTag();
        data.put("Items", contents);
        inventory.load(StorageIO.input(data,Port.registries()).listOrEmpty("Items",ItemStackWithSlot.CODEC));
    }

    public static void restore(SimpleContainer container, CompoundTag tag) {
        container.fromItemList(StorageIO.input(tag,Port.registries()).listOrEmpty("Items",ItemStack.CODEC));
    }

    public static final class Chest extends SimpleContainer {
        private Consumer<CompoundTag> changed;
        public Chest(CompoundTag data,Consumer<CompoundTag> changed) {
            super(27);
            restore(this,data);
            this.changed=changed;
        }
        @Override public void setChanged() {
            super.setChanged();
            if (changed==null) return;
            var out=output();
            storeAsItemList(out.list("Items", ItemStack.CODEC));
            changed.accept(out.buildResult());
        }
    }
}
