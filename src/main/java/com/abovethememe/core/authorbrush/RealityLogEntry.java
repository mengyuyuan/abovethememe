package com.abovethememe.core.authorbrush;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Structured immutable/mutable entry inside the Author's Brush reality ledger.
 */
public class RealityLogEntry {

    public enum Category {
        ENV,
        WORLD_LAW,
        ENTITY,
        SPAWN,
        DAMAGE,
        DEATH,
        TARGET,
        ITEM,
        EXPLOSION,
        ANOMALY,
        LAW_OVERRIDE,
        STORY,
        TERRAIN
    }

    private final int id;
    private final Category category;
    private String timestamp;
    private String text;
    private boolean locked;
    private boolean redacted;
    private final String dimensionId;
    private final BlockPos originPos;
    private final List<UUID> entityUuids;
    private final CompoundTag meta;

    public RealityLogEntry(int id, Category category, String timestamp, String text,
                           boolean locked, boolean redacted, String dimensionId,
                           BlockPos originPos, List<UUID> entityUuids, CompoundTag meta) {
        this.id = id;
        this.category = category;
        this.timestamp = timestamp;
        this.text = text;
        this.locked = locked;
        this.redacted = redacted;
        this.dimensionId = dimensionId == null ? "minecraft:overworld" : dimensionId;
        this.originPos = originPos == null ? BlockPos.ZERO : originPos;
        this.entityUuids = new ArrayList<>(entityUuids == null ? List.of() : entityUuids);
        this.meta = meta == null ? new CompoundTag() : meta;
    }

    public int id() {
        return id;
    }

    public Category category() {
        return category;
    }

    public String timestamp() {
        return timestamp;
    }

    public void setTimestamp(String timestamp) {
        this.timestamp = timestamp;
        InkArchive.changed(this);
    }

    public String text() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
        InkArchive.changed(this);
    }

    boolean rawLock() { return locked; }

    public boolean locked() {
        // Completion is historical. Editability follows the current world policy.
        if (category == Category.ANOMALY) {
            if (AnomalyLog.isFlattening(this)) return false;
            if (AnomalyLog.kind(this) != null && AnomalyLog.canReviseFinalized()) return false;
        }
        return locked;
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
        InkArchive.changed(this);
    }

    public boolean redacted() {
        return redacted;
    }

    public void setRedacted(boolean redacted) {
        this.redacted = redacted;
        InkArchive.changed(this);
    }

    public String dimensionId() {
        return dimensionId;
    }

    public BlockPos originPos() {
        return originPos;
    }

    public List<UUID> entityUuids() {
        return entityUuids;
    }

    public CompoundTag meta() {
        return meta;
    }

    public String formattedId() {
        return String.format(Locale.ROOT, "#%04d", id);
    }

    public String formattedLine() {
        String body = redacted ? "████████ [REDACTED BY AUTHOR]" : text;
        String lockSuffix = (locked() && !body.contains("[LOCKED]")) ? " [LOCKED]" : "";
        return "[" + formattedId() + "] [" + category.name() + "] " + body + lockSuffix;
    }

    public record ClientView(int id, String categoryName, String timestamp, String text, boolean locked, boolean redacted,
                             String subject, String object, String detail, int count, int saved) {
        public ClientView(int id, String categoryName, String timestamp, String text, boolean locked, boolean redacted) {
            this(id, categoryName, timestamp, text, locked, redacted, "", "", "", 0, 0);
        }

        public String formattedLine() {
            String body = redacted ? "████████ [REDACTED BY AUTHOR]" : text;
            return String.format(Locale.ROOT, "[#%04d] [%s] %s", id, categoryName, body);
        }

        public void write(FriendlyByteBuf buf) {
            buf.writeInt(id);
            buf.writeUtf(com.abovethememe.network.PacketWireUtil.clampUtf(categoryName, 32), 32);
            buf.writeUtf(com.abovethememe.network.PacketWireUtil.clampUtf(timestamp, 24), 24);
            buf.writeUtf(com.abovethememe.network.PacketWireUtil.clampUtf(text, 512), 512);
            buf.writeBoolean(locked);
            buf.writeBoolean(redacted);
            buf.writeUtf(com.abovethememe.network.PacketWireUtil.clampUtf(subject, 128), 128);
            buf.writeUtf(com.abovethememe.network.PacketWireUtil.clampUtf(object, 128), 128);
            buf.writeUtf(com.abovethememe.network.PacketWireUtil.clampUtf(detail, 128), 128);
            buf.writeVarInt(count);
            buf.writeVarInt(saved);
        }

        public static ClientView read(FriendlyByteBuf buf) {
            return new ClientView(
                    buf.readInt(),
                    buf.readUtf(32),
                    buf.readUtf(24),
                    buf.readUtf(512),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readUtf(128), buf.readUtf(128), buf.readUtf(128),
                    buf.readVarInt(), buf.readVarInt()
            );
        }
    }

    public ClientView toClientView() {
        return BrushTraces.view(this);
    }
}
