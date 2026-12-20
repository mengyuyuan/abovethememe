package com.abovethememe.fabric;

import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class Gameplay {
    private Gameplay() {}

    public static UUID owner(OwnableEntity entity) {
        var ref = entity.getOwnerReference();
        return ref == null ? null : ref.getUUID();
    }

    public static ItemStack held(InteractionResult result, ItemStack previous) {
        if (result instanceof InteractionResult.Success success && success.heldItemTransformedTo() != null) {
            return success.heldItemTransformedTo();
        }
        return previous;
    }

    public static ItemStack stack(Item item) { return item.getDefaultInstance(); }
    public static ItemStack stack(ItemStack stack) { return stack; }

    public static void spawn(net.minecraft.server.level.ServerPlayer player,
                             net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,
                             net.minecraft.core.BlockPos pos, float yaw, boolean forced, boolean message) {
        player.setRespawnPosition(pos == null ? null : new net.minecraft.server.level.ServerPlayer.RespawnConfig(
                net.minecraft.world.level.storage.LevelData.RespawnData.of(dimension, pos, yaw, 0), forced), message);
    }

    public static void setTime(ServerLevel level, long ticks) {
        var clock = level.registryAccess().getOrThrow(WorldClocks.OVERWORLD);
        level.clockManager().setTotalTicks(clock, ticks);
    }

    public static net.minecraft.nbt.IntArrayTag uuidTag(UUID uuid) {
        return new net.minecraft.nbt.IntArrayTag(net.minecraft.core.UUIDUtil.uuidToIntArray(uuid));
    }

    public static UUID uuid(net.minecraft.nbt.Tag raw) {
        return net.minecraft.core.UUIDUtil.uuidFromIntArray(raw.asIntArray().orElseThrow());
    }

    public static boolean flies(net.minecraft.world.entity.Entity entity) {
        return entity instanceof net.minecraft.world.entity.Mob mob
                && (mob.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.FlyingPathNavigation
                    || mob.getMoveControl() instanceof net.minecraft.world.entity.ai.control.FlyingMoveControl
                    || mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FLYING_SPEED)!=null
                    || mob instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon);
    }

    public static java.util.List<ItemStack> hand(net.minecraft.world.entity.LivingEntity actor) {
        return java.util.List.of(actor.getMainHandItem(),actor.getOffhandItem());
    }

    public static java.util.List<ItemStack> armor(net.minecraft.world.entity.LivingEntity actor) {
        return java.util.List.of(actor.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET),
                actor.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS),
                actor.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST),
                actor.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD));
    }

    public static int rgb(int color) { return color; }
    public static int rgb(org.joml.Vector3fc color) {
        return net.minecraft.util.ARGB.colorFromFloat(1f,color.x(),color.y(),color.z());
    }

    public static net.minecraft.world.phys.Vec3 absolute(net.minecraft.world.entity.Entity actor,
            double x,double y,double z,java.util.Set<net.minecraft.world.entity.Relative> flags) {
        return new net.minecraft.world.phys.Vec3(
            flags.contains(net.minecraft.world.entity.Relative.X)?actor.getX()+x:x,
            flags.contains(net.minecraft.world.entity.Relative.Y)?actor.getY()+y:y,
            flags.contains(net.minecraft.world.entity.Relative.Z)?actor.getZ()+z:z);
    }


    // The portable save format predates the block state codec key rename in Minecraft 26.
    public static net.minecraft.nbt.CompoundTag writeBlockState(net.minecraft.world.level.block.state.BlockState state) {
        var tag=net.minecraft.nbt.NbtUtils.writeBlockState(state);
        tag.putString("Name",tag.getStringOr("id",""));
        tag.remove("id");
        tag.getCompound("properties").ifPresent(props->tag.put("Properties",props));
        tag.remove("properties");
        return tag;
    }

    public static net.minecraft.world.level.block.state.BlockState readBlockState(
            net.minecraft.core.HolderGetter<net.minecraft.world.level.block.Block> blocks,
            net.minecraft.nbt.CompoundTag tag) {
        if (!tag.contains("Name")) return net.minecraft.nbt.NbtUtils.readBlockState(blocks,tag);
        var state=new net.minecraft.nbt.CompoundTag();
        state.putString("id",tag.getStringOr("Name",""));
        tag.getCompound("Properties").ifPresent(props->state.put("properties",props));
        return net.minecraft.nbt.NbtUtils.readBlockState(blocks,state);
    }

}
