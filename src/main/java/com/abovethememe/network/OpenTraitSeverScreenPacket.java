package com.abovethememe.network;

import com.abovethememe.client.gui.TraitSeverScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class OpenTraitSeverScreenPacket {
    public static final int MODE_ENTITY = 0;
    public static final int MODE_BLOCK = 1;
    public static final int MODE_ITEM_ENTITY = 2;
    public static final int MODE_OFFHAND_ITEM = 3;
    public static final int MODE_SELF = 4;
    public static final int MODE_CONTAINER_SLOT = 5;
    public static final int MODE_WORLD = 6;

    public static final int KIND_CORE_JSON = 0;
    public static final int KIND_ACTIVE_EFFECT = 1;
    public static final int KIND_EQUIPMENT = 2;
    public static final int KIND_MOD_MECHANIC = 3;
    public static final int KIND_MOD_ATTRIBUTE = 4;
    public static final int KIND_MOD_AI_GOAL = 5;
    public static final int KIND_MOD_NBT_TRAIT = 6;
    public static final int KIND_BLOCK_TRAIT = 7;
    public static final int KIND_ITEM_ATTR = 8;
    public static final int KIND_ITEM_ENCHANT = 9;
    public static final int KIND_ITEM_DURABILITY = 10;
    public static final int KIND_ITEM_FOOD = 11;
    public static final int KIND_ITEM_SPECIAL = 12;
    public static final int KIND_SELF_BORROWED = 13;
    public static final int KIND_NATIVE_ON_HIT = 14;
    public static final int KIND_NATIVE_ACTIVE_SKILL = 15;
    public static final int KIND_BIO_PASSIVE = 16;
    public static final int KIND_FACTION_AFFINITY = 17;
    public static final int KIND_WORLD_TRAIT = 18;
    public static final int KIND_HUD_TRAIT = 19;
    public static final int KIND_RULE = 20;

    // A block can have 64 installed sheets as well as its own machine/physics entries.
    // Keep the all-UTF worst case below the custom payload limit.
    private static final int MAX_ROWS = 512;
    // The inspected item has one native-use row. Let its paged observations
    // exceed one tooltip, without multiplying that allowance by MAX_ROWS.
    private static final int NOTEBOOK_LIMIT = 8192;

    public record TraitEntry(int kind, int traitBit, String keyId, String title, String detail,
                             boolean severed, String sourceItem) {
        public TraitEntry(int kind, int traitBit, String keyId, String title, String detail, boolean severed) {
            this(kind,traitBit,keyId,title,detail,severed,sourceKey(keyId));
        }

        private static String sourceKey(String key) {
            if (key == null) return "";
            if (key.startsWith("skill:item_power:")) return key.substring("skill:item_power:".length());
            return key.startsWith("item_power:") ? key.substring("item_power:".length()) : "";
        }
    }

    private final int targetMode;
    private final int entityId;
    private final BlockPos targetPos;
    private final ItemStack previewItem;
    private final String entityName;
    private final String modNamespace;
    private final float currentHp;
    private final float maxHp;
    private final double maxHealthCutFactor;
    private final int barColor;
    private final List<TraitEntry> entries;

    public OpenTraitSeverScreenPacket(int entityId, String entityName, String modNamespace,
                                      float currentHp, float maxHp, double maxHealthCutFactor,
                                      int barColor, List<TraitEntry> entries) {
        this(MODE_ENTITY, entityId, BlockPos.ZERO, ItemStack.EMPTY,
                entityName, modNamespace, currentHp, maxHp, maxHealthCutFactor, barColor, entries);
    }

    public OpenTraitSeverScreenPacket(int targetMode, int entityId, BlockPos targetPos, ItemStack previewItem,
                                      String entityName, String modNamespace,
                                      float currentHp, float maxHp, double maxHealthCutFactor,
                                      int barColor, List<TraitEntry> entries) {
        this.targetMode = targetMode;
        this.entityId = entityId;
        this.targetPos = targetPos == null ? BlockPos.ZERO : targetPos;
        this.previewItem = previewItem == null ? ItemStack.EMPTY : previewItem.copy();
        this.entityName = entityName == null ? "" : entityName;
        this.modNamespace = modNamespace == null ? "minecraft" : modNamespace;
        this.currentHp = currentHp;
        this.maxHp = maxHp;
        this.maxHealthCutFactor = maxHealthCutFactor;
        this.barColor = barColor;
        this.entries = entries;
    }

    public int targetMode() { return targetMode; }
    public int entityId() { return entityId; }
    public BlockPos targetPos() { return targetPos; }
    public ItemStack previewItem() { return previewItem; }
    public String entityName() { return entityName; }
    public String modNamespace() { return modNamespace; }
    public float currentHp() { return currentHp; }
    public float maxHp() { return maxHp; }
    public double maxHealthCutFactor() { return maxHealthCutFactor; }
    public int barColor() { return barColor; }
    public List<TraitEntry> entries() { return entries; }

    public static void encode(OpenTraitSeverScreenPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.targetMode);
        buf.writeInt(msg.entityId);
        buf.writeBlockPos(msg.targetPos);
        buf.writeItem(msg.previewItem);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.entityName, 128), 128);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.modNamespace, 64), 64);
        buf.writeFloat(msg.currentHp);
        buf.writeFloat(msg.maxHp);
        buf.writeDouble(msg.maxHealthCutFactor);
        buf.writeInt(msg.barColor);
        int count = Math.min(MAX_ROWS, msg.entries.size());
        buf.writeInt(count);
        boolean sentNotebook = false;
        for (int i = 0; i < count; i++) {
            TraitEntry e = msg.entries.get(i);
            buf.writeInt(e.kind());
            buf.writeInt(e.traitBit());
            buf.writeUtf(PacketWireUtil.clampUtf(e.keyId(), 256), 256);
            buf.writeUtf(PacketWireUtil.clampUtf(e.title(), 128), 128);
            boolean notebook = !sentNotebook && e.kind() == KIND_ITEM_SPECIAL
                    && e.keyId() != null && e.keyId().startsWith("item_power:");
            sentNotebook |= notebook;
            int limit = notebook ? NOTEBOOK_LIMIT : 256;
            buf.writeUtf(PacketWireUtil.clampUtf(e.detail(), limit), limit);
            buf.writeBoolean(e.severed());
            buf.writeUtf(PacketWireUtil.clampUtf(e.sourceItem(),160),160);
        }
    }

    public static OpenTraitSeverScreenPacket decode(FriendlyByteBuf buf) {
        int mode = buf.readInt();
        int entityId = buf.readInt();
        BlockPos pos = buf.readBlockPos();
        ItemStack preview = buf.readItem();
        String name = buf.readUtf(128);
        String ns = buf.readUtf(64);
        float hp = buf.readFloat();
        float maxHp = buf.readFloat();
        double cutFactor = buf.readDouble();
        int barColor = buf.readInt();
        int count = buf.readInt();
        if (count<0 || count>MAX_ROWS) throw new IllegalArgumentException("Invalid trait count");
        List<TraitEntry> entries = new ArrayList<>(count);
        boolean readNotebook = false;
        for (int i = 0; i < count; i++) {
            int kind = buf.readInt();
            int bit = buf.readInt();
            String key = buf.readUtf(256);
            boolean notebook = !readNotebook && kind == KIND_ITEM_SPECIAL && key.startsWith("item_power:");
            readNotebook |= notebook;
            entries.add(new TraitEntry(
                    kind, bit, key,
                    buf.readUtf(128),
                    buf.readUtf(notebook ? NOTEBOOK_LIMIT : 256),
                    buf.readBoolean(),
                    buf.readUtf(160)
            ));
        }
        return new OpenTraitSeverScreenPacket(mode, entityId, pos, preview, name, ns, hp, maxHp, cutFactor, barColor, entries);
    }

    public static void handle(OpenTraitSeverScreenPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                TraitSeverScreen.open(msg)
        ));
        ctx.get().setPacketHandled(true);
    }
}
