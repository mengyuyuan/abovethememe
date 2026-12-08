package com.abovethememe.network;

import com.abovethememe.core.authorbrush.AuthorEntityProfileManager.ProfileView;
import com.abovethememe.core.authorbrush.AuthorNbtAndAnomalyManager.NbtFieldView;
import com.abovethememe.world.AuthorManuscriptWorldData.CausalityRule;
import com.abovethememe.world.AuthorManuscriptWorldData.CustomAnomalyArchiveRecord;
import com.abovethememe.world.AuthorManuscriptWorldData.CustomAuthorRecipe;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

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
            buf.writeUtf(id, 48);
            buf.writeUtf(name, 96);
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
            buf.writeUtf(mode, 32);
            buf.writeUtf(label, 128);
        }

        public static BlockAnnotationView read(FriendlyByteBuf buf) {
            return new BlockAnnotationView(buf.readInt(), buf.readInt(), buf.readInt(), buf.readUtf(32), buf.readUtf(128));
        }
    }

    public record DropRuleView(String id, String targetType, String targetId, String dropDisplay, float chance, boolean replace) {
        public void write(FriendlyByteBuf buf) {
            buf.writeUtf(id, 48);
            buf.writeUtf(targetType, 16);
            buf.writeUtf(targetId, 96);
            buf.writeUtf(dropDisplay, 96);
            buf.writeFloat(chance);
            buf.writeBoolean(replace);
        }

        public static DropRuleView read(FriendlyByteBuf buf) {
            return new DropRuleView(buf.readUtf(48), buf.readUtf(16), buf.readUtf(96), buf.readUtf(96),
                    buf.readFloat(), buf.readBoolean());
        }
    }

    public static void encode(AuthorFeatureSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.causalityRules.size());
        for (CausalityRule r : msg.causalityRules) {
            buf.writeUtf(r.id(), 48);
            buf.writeUtf(r.name(), 96);
            buf.writeUtf(r.triggerType(), 40);
            buf.writeUtf(r.targetFilter(), 96);
            buf.writeUtf(r.actionType(), 40);
            buf.writeUtf(r.actionParam(), 96);
            buf.writeBoolean(r.enabled());
        }
        buf.writeVarInt(msg.bookmarks.size());
        for (BookmarkView b : msg.bookmarks) b.write(buf);

        buf.writeVarInt(msg.blockAnnotations.size());
        for (BlockAnnotationView ba : msg.blockAnnotations) ba.write(buf);

        buf.writeVarInt(msg.customRecipes.size());
        for (CustomAuthorRecipe r : msg.customRecipes) {
            buf.writeUtf(r.id(), 48);
            buf.writeUtf(r.name(), 96);
            buf.writeBoolean(r.shapeless());
            buf.writeVarInt(r.ingredients().size());
            for (String ing : r.ingredients()) {
                buf.writeUtf(ing, 96);
            }
            buf.writeNbt(r.resultStackTag());
        }

        buf.writeVarInt(msg.dropRules.size());
        for (DropRuleView d : msg.dropRules) d.write(buf);

        buf.writeVarInt(msg.clipboardFiles.size());
        for (String f : msg.clipboardFiles) buf.writeUtf(f, 96);

        buf.writeVarInt(msg.customAnomalies.size());
        for (CustomAnomalyArchiveRecord a : msg.customAnomalies) {
            buf.writeUtf(a.code(), 32);
            buf.writeUtf(a.title(), 96);
            buf.writeUtf(a.tierLabel(), 48);
            buf.writeInt(a.tierColorRgb());
            buf.writeUtf(a.surfaceText(), 512);
            buf.writeUtf(a.truthText(), 512);
            buf.writeUtf(a.itemId(), 96);
            buf.writeInt(a.flags());
            buf.writeUtf(a.script(), 512);
        }

        buf.writeInt(msg.inspectedEntityId);
        buf.writeUtf(msg.inspectedEntityName, 96);
        buf.writeUtf(msg.inspectedProfile.role(), 24);
        buf.writeUtf(msg.inspectedProfile.customDrops(), 128);
        buf.writeUtf(msg.inspectedProfile.projectileOverride(), 96);
        buf.writeUtf(msg.inspectedProfile.deathOutcome(), 96);
        buf.writeUtf(msg.inspectedProfile.customTitle(), 96);

        buf.writeVarInt(msg.inspectedNbtFields.size());
        for (NbtFieldView f : msg.inspectedNbtFields) f.write(buf);

        buf.writeInt(msg.inspectedBlockX);
        buf.writeInt(msg.inspectedBlockY);
        buf.writeInt(msg.inspectedBlockZ);
        buf.writeUtf(msg.inspectedBlockName, 96);
        buf.writeInt(msg.focusTab);
    }

    public static AuthorFeatureSyncPacket decode(FriendlyByteBuf buf) {
        int crCnt = buf.readVarInt();
        List<CausalityRule> crs = new ArrayList<>(crCnt);
        for (int i = 0; i < crCnt; i++) {
            crs.add(new CausalityRule(buf.readUtf(48), buf.readUtf(96), buf.readUtf(40),
                    buf.readUtf(96), buf.readUtf(40), buf.readUtf(96), buf.readBoolean()));
        }
        int bmCnt = buf.readVarInt();
        List<BookmarkView> bms = new ArrayList<>(bmCnt);
        for (int i = 0; i < bmCnt; i++) bms.add(BookmarkView.read(buf));

        int baCnt = buf.readVarInt();
        List<BlockAnnotationView> bas = new ArrayList<>(baCnt);
        for (int i = 0; i < baCnt; i++) bas.add(BlockAnnotationView.read(buf));

        int rcCnt = buf.readVarInt();
        List<CustomAuthorRecipe> rcs = new ArrayList<>(rcCnt);
        for (int i = 0; i < rcCnt; i++) {
            String id = buf.readUtf(48);
            String name = buf.readUtf(96);
            boolean shapeless = buf.readBoolean();
            int ingCnt = buf.readVarInt();
            List<String> ings = new ArrayList<>(ingCnt);
            for (int j = 0; j < ingCnt; j++) ings.add(buf.readUtf(96));
            CompoundTag resTag = buf.readNbt();
            rcs.add(new CustomAuthorRecipe(id, name, shapeless, ings, resTag == null ? new CompoundTag() : resTag));
        }

        int drCnt = buf.readVarInt();
        List<DropRuleView> drs = new ArrayList<>(drCnt);
        for (int i = 0; i < drCnt; i++) drs.add(DropRuleView.read(buf));

        int clipCnt = buf.readVarInt();
        List<String> clips = new ArrayList<>(clipCnt);
        for (int i = 0; i < clipCnt; i++) clips.add(buf.readUtf(96));

        int anCnt = buf.readVarInt();
        List<CustomAnomalyArchiveRecord> ans = new ArrayList<>(anCnt);
        for (int i = 0; i < anCnt; i++) {
            ans.add(new CustomAnomalyArchiveRecord(buf.readUtf(32), buf.readUtf(96), buf.readUtf(48),
                    buf.readInt(), buf.readUtf(512), buf.readUtf(512), buf.readUtf(96), buf.readInt(), buf.readUtf(512)));
        }

        int entId = buf.readInt();
        String entName = buf.readUtf(96);
        ProfileView prof = new ProfileView(buf.readUtf(24), buf.readUtf(128), buf.readUtf(96), buf.readUtf(96), buf.readUtf(96));

        int nbtCnt = buf.readVarInt();
        List<NbtFieldView> nbt = new ArrayList<>(nbtCnt);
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
