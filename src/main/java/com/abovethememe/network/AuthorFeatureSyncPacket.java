package com.abovethememe.network;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.AuthorEntityProfileManager.ProfileView;
import com.abovethememe.core.authorbrush.AuthorNbtAndAnomalyManager.NbtFieldView;
import com.abovethememe.world.AuthorManuscriptWorldData.CausalityRule;
import com.abovethememe.world.AuthorManuscriptWorldData.CustomAnomalyArchiveRecord;
import com.abovethememe.world.AuthorManuscriptWorldData.CustomAuthorRecipe;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public record AuthorFeatureSyncPacket(
        List<CausalityRule> causalityRules,
        List<BookmarkView> bookmarks,
        List<BlockAnnotationView> blockAnnotations,
        List<CustomAuthorRecipe> customRecipes,
        List<DropRuleView> dropRules,
        List<String> clipboardFiles,
        List<CustomAnomalyArchiveRecord> customAnomalies,
        int inspectedEntityId,
        String inspectedEntityName,
        ProfileView inspectedProfile,
        List<NbtFieldView> inspectedNbtFields,
        int inspectedBlockX,
        int inspectedBlockY,
        int inspectedBlockZ,
        String inspectedBlockName,
        int focusTab
) {
    public record BookmarkView(String id, String name, int x, int y, int z, int radius, int blockCount) {
        public void write(FriendlyByteBuf buf) {
            buf.writeUtf(PacketWireUtil.clampUtf(id, 48), 48);
            buf.writeUtf(PacketWireUtil.clampUtf(name, 96), 96);
            buf.writeInt(x);
            buf.writeInt(y);
            buf.writeInt(z);
            buf.writeInt(radius);
            buf.writeInt(blockCount);
        }

        public static BookmarkView read(FriendlyByteBuf buf) {
            return new BookmarkView(buf.readUtf(48), buf.readUtf(96), buf.readInt(), buf.readInt(),
                    buf.readInt(), buf.readInt(), buf.readInt());
        }
    }

    public record BlockAnnotationView(int x, int y, int z, String mode, String label) {
        public void write(FriendlyByteBuf buf) {
            buf.writeInt(x);
            buf.writeInt(y);
            buf.writeInt(z);
            buf.writeUtf(PacketWireUtil.clampUtf(mode, 32), 32);
            buf.writeUtf(PacketWireUtil.clampUtf(label, 128), 128);
        }

        public static BlockAnnotationView read(FriendlyByteBuf buf) {
            return new BlockAnnotationView(buf.readInt(), buf.readInt(), buf.readInt(), buf.readUtf(32), buf.readUtf(128));
        }
    }

    public record DropRuleView(String id, String targetType, String targetId, String dropDisplay, float chance, boolean replace) {
        public void write(FriendlyByteBuf buf) {
            buf.writeUtf(PacketWireUtil.clampUtf(id, 48), 48);
            buf.writeUtf(PacketWireUtil.clampUtf(targetType, 16), 16);
            buf.writeUtf(PacketWireUtil.clampUtf(targetId, 96), 96);
            buf.writeUtf(PacketWireUtil.clampUtf(dropDisplay, 96), 96);
            buf.writeFloat(chance);
            buf.writeBoolean(replace);
        }

        public static DropRuleView read(FriendlyByteBuf buf) {
            String id = buf.readUtf(48);
            String targetType = buf.readUtf(16);
            String targetId = buf.readUtf(96);
            String dropDisplay = buf.readUtf(96);
            float rawChance = buf.readFloat();
            float chance = Float.isFinite(rawChance) ? Mth.clamp(rawChance, 0.0f, 1.0f) : 1.0f;
            boolean replace = buf.readBoolean();
            return new DropRuleView(id, targetType, targetId, dropDisplay, chance, replace);
        }
    }

    private static final int MAX_RECIPE_NBT_BYTES = 8192;
    private static final int MAX_COMPRESSED_WIRE_BYTES = 950_000;
    private static final int MAX_DECOMPRESSED_BYTES = 2 * 1024 * 1024;
    private static final Set<AuthorFeatureSyncPacket> CORRUPT_FALLBACKS =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    public boolean isCorruptFallback() {
        return CORRUPT_FALLBACKS.contains(this);
    }

    private static AuthorFeatureSyncPacket createCorruptFallback() {
        AuthorFeatureSyncPacket pkt = new AuthorFeatureSyncPacket(
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                -1, "", new ProfileView("DEFAULT", "", "", "", ""), List.of(),
                0, Integer.MIN_VALUE, 0, "", -1
        );
        CORRUPT_FALLBACKS.add(pkt);
        return pkt;
    }

    private static CompoundTag sanitizeRecipeResultTag(CompoundTag tag) {
        if (tag == null || tag.isEmpty()) {
            return new CompoundTag();
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream(512);
            try (DataOutputStream dos = new DataOutputStream(baos)) {
                NbtIo.write(tag, dos);
            }
            if (baos.size() <= MAX_RECIPE_NBT_BYTES) {
                return tag;
            }
        } catch (IOException ignored) {
        }
        CompoundTag slim = new CompoundTag();
        if (tag.contains("id", Tag.TAG_STRING)) {
            slim.putString("id", tag.getString("id"));
        }
        slim.putByte("Count", tag.contains("Count", Tag.TAG_ANY_NUMERIC) ? tag.getByte("Count") : (byte) 1);
        return slim;
    }

    public static void encode(AuthorFeatureSyncPacket msg, FriendlyByteBuf buf) {
        FriendlyByteBuf inner = new FriendlyByteBuf(Unpooled.buffer());
        try {
            writeUncompressed(msg, inner);
            byte[] raw = new byte[inner.readableBytes()];
            inner.readBytes(raw);
            byte[] gz = compressGzip(raw);
            if (gz.length > MAX_COMPRESSED_WIRE_BYTES) {
                AboveTheMemeMod.LOGGER.warn("[AuthorFeatureSyncPacket] Compressed payload too large ({} bytes > {}); sending minimal empty payload",
                        gz.length, MAX_COMPRESSED_WIRE_BYTES);
                buf.writeByteArray(new byte[0]);
            } else {
                buf.writeByteArray(gz);
            }
        } finally {
            inner.release();
        }
    }

    private static byte[] compressGzip(byte[] raw) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.min(16384, Math.max(256, raw.length / 3)));
            try (GZIPOutputStream gzos = new GZIPOutputStream(baos)) {
                gzos.write(raw);
            }
            return baos.toByteArray();
        } catch (IOException e) {
            AboveTheMemeMod.LOGGER.warn("[AuthorFeatureSyncPacket] GZIP compression failed: {}", e.toString());
            return new byte[0];
        }
    }

    private static byte[] decompressGzip(byte[] gz) {
        if (gz == null || gz.length == 0) {
            return new byte[0];
        }
        try (GZIPInputStream gzis = new GZIPInputStream(new ByteArrayInputStream(gz))) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.min(65536, gz.length * 4));
            byte[] chunk = new byte[4096];
            int total = 0;
            int read;
            while ((read = gzis.read(chunk)) != -1) {
                total += read;
                if (total > MAX_DECOMPRESSED_BYTES) {
                    throw new IllegalArgumentException("AuthorFeatureSyncPacket decompressed size exceeded " + MAX_DECOMPRESSED_BYTES + " bytes");
                }
                baos.write(chunk, 0, read);
            }
            return baos.toByteArray();
        } catch (IOException e) {
            AboveTheMemeMod.LOGGER.warn("[AuthorFeatureSyncPacket] GZIP decompression failed: {}", e.toString());
            return new byte[0];
        }
    }

    private static void writeUncompressed(AuthorFeatureSyncPacket msg, FriendlyByteBuf buf) {
        int crLimit = PacketWireUtil.clampCount(msg.causalityRules.size(), 512);
        buf.writeVarInt(crLimit);
        for (int i = 0; i < crLimit; i++) {
            CausalityRule r = msg.causalityRules.get(i);
            buf.writeUtf(PacketWireUtil.clampUtf(r.id(), 48), 48);
            buf.writeUtf(PacketWireUtil.clampUtf(r.name(), 96), 96);
            buf.writeUtf(PacketWireUtil.clampUtf(r.triggerType(), 40), 40);
            buf.writeUtf(PacketWireUtil.clampUtf(r.targetFilter(), 96), 96);
            buf.writeUtf(PacketWireUtil.clampUtf(r.actionType(), 40), 40);
            buf.writeUtf(PacketWireUtil.clampUtf(r.actionParam(), 96), 96);
            buf.writeBoolean(r.enabled());
        }
        int bmLimit = PacketWireUtil.clampCount(msg.bookmarks.size(), 256);
        buf.writeVarInt(bmLimit);
        for (int i = 0; i < bmLimit; i++) msg.bookmarks.get(i).write(buf);

        int baLimit = PacketWireUtil.clampCount(msg.blockAnnotations.size(), 1024);
        buf.writeVarInt(baLimit);
        for (int i = 0; i < baLimit; i++) msg.blockAnnotations.get(i).write(buf);

        int rcLimit = PacketWireUtil.clampCount(msg.customRecipes.size(), 512);
        buf.writeVarInt(rcLimit);
        for (int i = 0; i < rcLimit; i++) {
            CustomAuthorRecipe r = msg.customRecipes.get(i);
            buf.writeUtf(PacketWireUtil.clampUtf(r.id(), 48), 48);
            buf.writeUtf(PacketWireUtil.clampUtf(r.name(), 96), 96);
            buf.writeBoolean(r.shapeless());
            int ingLimit = PacketWireUtil.clampCount(r.ingredients().size(), 16);
            buf.writeVarInt(ingLimit);
            for (int j = 0; j < ingLimit; j++) {
                buf.writeUtf(PacketWireUtil.clampUtf(r.ingredients().get(j), 96), 96);
            }
            buf.writeNbt(sanitizeRecipeResultTag(r.resultStackTag()));
        }

        int drLimit = PacketWireUtil.clampCount(msg.dropRules.size(), 512);
        buf.writeVarInt(drLimit);
        for (int i = 0; i < drLimit; i++) msg.dropRules.get(i).write(buf);

        int clipLimit = PacketWireUtil.clampCount(msg.clipboardFiles.size(), 256);
        buf.writeVarInt(clipLimit);
        for (int i = 0; i < clipLimit; i++) buf.writeUtf(PacketWireUtil.clampUtf(msg.clipboardFiles.get(i), 96), 96);

        int anLimit = PacketWireUtil.clampCount(msg.customAnomalies.size(), 512);
        buf.writeVarInt(anLimit);
        for (int i = 0; i < anLimit; i++) {
            CustomAnomalyArchiveRecord a = msg.customAnomalies.get(i);
            buf.writeUtf(PacketWireUtil.clampUtf(a.code(), 32), 32);
            buf.writeUtf(PacketWireUtil.clampUtf(a.title(), 96), 96);
            buf.writeUtf(PacketWireUtil.clampUtf(a.tierLabel(), 48), 48);
            buf.writeInt(a.tierColorRgb());
            buf.writeUtf(PacketWireUtil.clampUtf(a.surfaceText(), 512), 512);
            buf.writeUtf(PacketWireUtil.clampUtf(a.truthText(), 512), 512);
            buf.writeUtf(PacketWireUtil.clampUtf(a.itemId(), 96), 96);
            buf.writeInt(a.flags());
            buf.writeUtf(PacketWireUtil.clampUtf(a.script(), 512), 512);
        }

        buf.writeInt(msg.inspectedEntityId);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.inspectedEntityName, 96), 96);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.inspectedProfile.role(), 24), 24);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.inspectedProfile.customDrops(), 128), 128);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.inspectedProfile.projectileOverride(), 96), 96);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.inspectedProfile.deathOutcome(), 96), 96);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.inspectedProfile.customTitle(), 96), 96);

        int nbtLimit = PacketWireUtil.clampCount(msg.inspectedNbtFields.size(), 256);
        buf.writeVarInt(nbtLimit);
        for (int i = 0; i < nbtLimit; i++) msg.inspectedNbtFields.get(i).write(buf);

        buf.writeInt(msg.inspectedBlockX);
        buf.writeInt(msg.inspectedBlockY);
        buf.writeInt(msg.inspectedBlockZ);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.inspectedBlockName, 96), 96);
        buf.writeInt(msg.focusTab);
    }

    public static AuthorFeatureSyncPacket decode(FriendlyByteBuf buf) {
        byte[] gz = buf.readByteArray(MAX_COMPRESSED_WIRE_BYTES);
        byte[] raw = decompressGzip(gz);
        if (raw.length == 0) {
            return createCorruptFallback();
        }
        FriendlyByteBuf inner = new FriendlyByteBuf(Unpooled.wrappedBuffer(raw));
        try {
            return readUncompressed(inner);
        } catch (Throwable t) {
            AboveTheMemeMod.LOGGER.warn("[AuthorFeatureSyncPacket] Decode failed: {}", t.toString());
            return createCorruptFallback();
        } finally {
            inner.release();
        }
    }

    private static AuthorFeatureSyncPacket readUncompressed(FriendlyByteBuf buf) {
        int crCnt = PacketWireUtil.clampCount(buf.readVarInt(), 1024);
        List<CausalityRule> crs = new ArrayList<>(Math.min(crCnt, 64));
        for (int i = 0; i < crCnt; i++) {
            crs.add(new CausalityRule(buf.readUtf(48), buf.readUtf(96), buf.readUtf(40),
                    buf.readUtf(96), buf.readUtf(40), buf.readUtf(96), buf.readBoolean()));
        }
        int bmCnt = PacketWireUtil.clampCount(buf.readVarInt(), 1024);
        List<BookmarkView> bms = new ArrayList<>(Math.min(bmCnt, 64));
        for (int i = 0; i < bmCnt; i++) bms.add(BookmarkView.read(buf));

        int baCnt = PacketWireUtil.clampCount(buf.readVarInt(), 1024);
        List<BlockAnnotationView> bas = new ArrayList<>(Math.min(baCnt, 64));
        for (int i = 0; i < baCnt; i++) bas.add(BlockAnnotationView.read(buf));

        int rcCnt = PacketWireUtil.clampCount(buf.readVarInt(), 1024);
        List<CustomAuthorRecipe> rcs = new ArrayList<>(Math.min(rcCnt, 64));
        for (int i = 0; i < rcCnt; i++) {
            String id = buf.readUtf(48);
            String name = buf.readUtf(96);
            boolean shapeless = buf.readBoolean();
            int ingCnt = PacketWireUtil.clampCount(buf.readVarInt(), 64);
            List<String> ings = new ArrayList<>(Math.min(ingCnt, 16));
            for (int j = 0; j < ingCnt; j++) ings.add(buf.readUtf(96));
            CompoundTag resTag = buf.readNbt();
            rcs.add(new CustomAuthorRecipe(id, name, shapeless, ings, resTag == null ? new CompoundTag() : resTag));
        }

        int drCnt = PacketWireUtil.clampCount(buf.readVarInt(), 1024);
        List<DropRuleView> drs = new ArrayList<>(Math.min(drCnt, 64));
        for (int i = 0; i < drCnt; i++) drs.add(DropRuleView.read(buf));

        int clipCnt = PacketWireUtil.clampCount(buf.readVarInt(), 1024);
        List<String> clips = new ArrayList<>(Math.min(clipCnt, 64));
        for (int i = 0; i < clipCnt; i++) clips.add(buf.readUtf(96));

        int anCnt = PacketWireUtil.clampCount(buf.readVarInt(), 1024);
        List<CustomAnomalyArchiveRecord> ans = new ArrayList<>(Math.min(anCnt, 64));
        for (int i = 0; i < anCnt; i++) {
            ans.add(new CustomAnomalyArchiveRecord(buf.readUtf(32), buf.readUtf(96), buf.readUtf(48),
                    buf.readInt(), buf.readUtf(512), buf.readUtf(512), buf.readUtf(96), buf.readInt(), buf.readUtf(512)));
        }

        int entId = buf.readInt();
        String entName = buf.readUtf(96);
        ProfileView prof = new ProfileView(buf.readUtf(24), buf.readUtf(128), buf.readUtf(96), buf.readUtf(96), buf.readUtf(96));

        int nbtCnt = PacketWireUtil.clampCount(buf.readVarInt(), 1024);
        List<NbtFieldView> nbt = new ArrayList<>(Math.min(nbtCnt, 64));
        for (int i = 0; i < nbtCnt; i++) nbt.add(NbtFieldView.read(buf));

        int bx = buf.readInt();
        int by = buf.readInt();
        int bz = buf.readInt();
        String bName = buf.readUtf(96);
        int focusTab = buf.readInt();

        return new AuthorFeatureSyncPacket(crs, bms, bas, rcs, drs, clips, ans, entId, entName, prof, nbt, bx, by, bz, bName, focusTab);
    }

    public static void handle(AuthorFeatureSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () ->
                () -> com.abovethememe.client.gui.AuthorBrushClientHooks.handleFeatureSync(msg)));
        ctx.get().setPacketHandled(true);
    }
}
