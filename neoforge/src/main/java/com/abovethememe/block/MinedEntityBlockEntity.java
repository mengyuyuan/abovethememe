package com.abovethememe.block;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import com.abovethememe.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.UUID;

public class MinedEntityBlockEntity extends BlockEntity {

    private String entityType = "minecraft:player";
    private String entityName = "雕像";
    private String playerName = "";
    @Nullable
    private UUID playerUuid;
    private String mimicBlockId = "minecraft:stone";
    private CompoundTag appearanceNbt = new CompoundTag();
    private CompoundTag fullEntityNbt = new CompoundTag();
    private ListTag playerArmorNbt = new ListTag();
    private CompoundTag playerMainHandNbt = new CompoundTag();
    private float facingYaw = 0.0f;
    private int poseIndex = 0;
    private boolean showBase = true;
    private float modelScale = 1.0f;
    private float yOffset = 0.0f;
    private boolean solidCollision = true;
    // Only the two-tick interpolation goes to observers. Never store a past motion in the item.
    private Direction slide;
    private long slideStart;

    public void beginSlide(Direction direction) {
        slide = direction;
        slideStart = level == null ? 0 : level.getGameTime();
    }

    public Vec3 slideOffset(float partialTick) {
        if (slide == null || level == null) return Vec3.ZERO;
        float elapsed = level.getGameTime() - slideStart + partialTick;
        if (elapsed >= 2 || elapsed < 0) return Vec3.ZERO;
        return Vec3.atLowerCornerOf(slide.getNormal()).scale(elapsed * .5 - 1);
    }

    private boolean inheritedGravity;
    private String addedGravity = "";

    public boolean isLoose() { return inheritedGravity || !addedGravity.isEmpty(); }
    public String getAddedGravity() { return addedGravity; }
    public void setAddedGravity(String value) {
        addedGravity = "anvil".equals(value) || "sand".equals(value) ? value : "";
        setChanged();
    }
    @Nullable
    private UUID capturedPlayerToken = null;

    public MinedEntityBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MINED_ENTITY_BLOCK_ENTITY.get(), pos, state);
    }

    public void saveEntityDataToTag(CompoundTag tag) {
        tag.putString("entityType", entityType);
        tag.putString("entityName", entityName);
        if (!playerName.isEmpty()) {
            tag.putString("playerName", playerName);
        }
        if (playerUuid != null) {
            tag.putUUID("playerUuid", playerUuid);
        }
        tag.putString("mimicBlockId", mimicBlockId);
        if (appearanceNbt != null && !appearanceNbt.isEmpty()) {
            tag.put("appearanceNbt", appearanceNbt.copy());
        }
        if (fullEntityNbt != null && !fullEntityNbt.isEmpty()) {
            tag.put("fullEntityNbt", fullEntityNbt.copy());
        }
        if (playerArmorNbt != null && !playerArmorNbt.isEmpty()) {
            tag.put("playerArmorNbt", playerArmorNbt.copy());
        }
        if (playerMainHandNbt != null && !playerMainHandNbt.isEmpty()) {
            tag.put("playerMainHandNbt", playerMainHandNbt.copy());
        }
        tag.putFloat("facingYaw", facingYaw);
        tag.putInt("poseIndex", poseIndex);
        tag.putBoolean("showBase", showBase);
        tag.putFloat("modelScale", modelScale);
        tag.putFloat("yOffset", yOffset);
        tag.putBoolean("solidCollision", solidCollision);
        if (inheritedGravity) tag.putBoolean("inheritedGravity", true);
        if (!addedGravity.isEmpty()) tag.putString("addedGravity", addedGravity);
        if (capturedPlayerToken != null) {
            tag.putUUID(PlayerBlockCaptivityManager.TAG_CAPTURED_TOKEN, capturedPlayerToken);
            tag.putBoolean(PlayerBlockCaptivityManager.TAG_LIVE_CAPTURED_PLAYER, true);
        }
    }

    public void loadEntityDataFromTag(CompoundTag tag) {
        if (tag.contains("entityType")) {
            entityType = tag.getString("entityType");
        }
        if (tag.contains("entityName")) {
            entityName = tag.getString("entityName");
        }
        playerName = tag.getString("playerName");
        playerUuid = tag.hasUUID("playerUuid") ? tag.getUUID("playerUuid") : null;
        if (tag.contains("mimicBlockId") && !tag.getString("mimicBlockId").isEmpty()) {
            mimicBlockId = tag.getString("mimicBlockId");
        }
        appearanceNbt = tag.contains("appearanceNbt") ? tag.getCompound("appearanceNbt").copy() : new CompoundTag();
        fullEntityNbt = tag.contains("fullEntityNbt") ? tag.getCompound("fullEntityNbt").copy() : new CompoundTag();
        playerArmorNbt = tag.contains("playerArmorNbt", Tag.TAG_LIST)
                ? tag.getList("playerArmorNbt", Tag.TAG_COMPOUND).copy() : new ListTag();
        playerMainHandNbt = tag.contains("playerMainHandNbt", Tag.TAG_COMPOUND)
                ? tag.getCompound("playerMainHandNbt").copy() : new CompoundTag();
        facingYaw = tag.getFloat("facingYaw");
        poseIndex = Math.max(0, tag.getInt("poseIndex") % 4);
        showBase = !tag.contains("showBase") || tag.getBoolean("showBase");
        modelScale = tag.contains("modelScale") ? Mth.clamp(tag.getFloat("modelScale"), 0.25f, 4.0f) : 1.0f;
        yOffset = tag.contains("yOffset") ? Mth.clamp(tag.getFloat("yOffset"), -0.5f, 1.0f) : 0.0f;
        inheritedGravity = tag.getBoolean("inheritedGravity");
        String kind = tag.getString("addedGravity");
        addedGravity = "anvil".equals(kind) || "sand".equals(kind) ? kind : "";
        solidCollision = !tag.contains("solidCollision") || tag.getBoolean("solidCollision");
        capturedPlayerToken = tag.hasUUID(PlayerBlockCaptivityManager.TAG_CAPTURED_TOKEN)
                ? tag.getUUID(PlayerBlockCaptivityManager.TAG_CAPTURED_TOKEN) : null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveEntityDataToTag(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        loadEntityDataFromTag(tag);
        if (level != null && level.isClientSide && tag.contains("slide", Tag.TAG_BYTE))
            beginSlide(Direction.from3DDataValue(tag.getByte("slide")));
    }

    @Override
    public CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
        CompoundTag tag = saveWithoutMetadata(registries);
        tag.remove("fullEntityNbt");
        if (slide != null && level != null && level.getGameTime() - slideStart < 2)
            tag.putByte("slide", (byte) slide.get3DDataValue());
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public String getEntityType() {
        return entityType;
    }

    public void setEntityType(String entityType) {
        this.entityType = entityType == null || entityType.isEmpty() ? "minecraft:player" : entityType;
    }

    public String getEntityName() {
        return entityName;
    }

    public void setEntityName(String entityName) {
        this.entityName = entityName == null ? "" : entityName;
    }

    public String getPlayerName() {
        return playerName;
    }

    public void setPlayerName(String playerName) {
        this.playerName = playerName == null ? "" : playerName;
    }

    @Nullable
    public UUID getPlayerUuid() {
        return playerUuid;
    }

    public void setPlayerUuid(@Nullable UUID playerUuid) {
        this.playerUuid = playerUuid;
    }

    public String getMimicBlockId() {
        return mimicBlockId;
    }

    public void setMimicBlockId(String mimicBlockId) {
        this.mimicBlockId = mimicBlockId == null || mimicBlockId.isEmpty() ? "minecraft:stone" : mimicBlockId;
    }

    public CompoundTag getAppearanceNbt() {
        return appearanceNbt;
    }

    public void setAppearanceNbt(@Nullable CompoundTag appearanceNbt) {
        this.appearanceNbt = appearanceNbt == null ? new CompoundTag() : appearanceNbt.copy();
    }

    public float getFacingYaw() {
        return facingYaw;
    }

    public void setFacingYaw(float facingYaw) {
        this.facingYaw = facingYaw;
    }

    public CompoundTag getFullEntityNbt() {
        return fullEntityNbt;
    }

    public void setFullEntityNbt(@Nullable CompoundTag fullEntityNbt) {
        this.fullEntityNbt = fullEntityNbt == null ? new CompoundTag() : fullEntityNbt.copy();
    }

    public ListTag getPlayerArmorNbt() {
        return playerArmorNbt;
    }

    public void setPlayerArmorNbt(@Nullable ListTag playerArmorNbt) {
        this.playerArmorNbt = playerArmorNbt == null ? new ListTag() : playerArmorNbt.copy();
    }

    public int getPoseIndex() {
        return poseIndex;
    }

    public void setPoseIndex(int poseIndex) {
        this.poseIndex = ((poseIndex % 4) + 4) % 4;
    }

    public boolean isShowBase() {
        return showBase;
    }

    public void setShowBase(boolean showBase) {
        this.showBase = showBase;
    }

    public float getModelScale() {
        return modelScale;
    }

    public void setModelScale(float modelScale) {
        this.modelScale = Mth.clamp(modelScale, 0.25f, 4.0f);
    }

    public float getYOffset() {
        return yOffset;
    }

    public void setYOffset(float yOffset) {
        this.yOffset = Mth.clamp(yOffset, -0.5f, 1.0f);
    }

    public boolean isSolidCollision() {
        return solidCollision;
    }

    public void setSolidCollision(boolean solidCollision) {
        this.solidCollision = solidCollision;
    }

    @Nullable
    public UUID getCapturedPlayerToken() {
        return capturedPlayerToken;
    }

    public void setCapturedPlayerToken(@Nullable UUID capturedPlayerToken) {
        this.capturedPlayerToken = capturedPlayerToken;
    }

    public CompoundTag getPlayerMainHandNbt() {
        return playerMainHandNbt;
    }

    public void setPlayerMainHandNbt(@Nullable CompoundTag playerMainHandNbt) {
        this.playerMainHandNbt = playerMainHandNbt == null ? new CompoundTag() : playerMainHandNbt.copy();
    }

    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(
                Math.max(1.5, modelScale * 2.0),
                Math.max(2.0, modelScale * 3.0),
                Math.max(1.5, modelScale * 2.0)
        );
    }
}
