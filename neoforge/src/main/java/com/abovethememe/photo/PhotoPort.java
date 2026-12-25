package com.abovethememe.photo;

import java.io.*;
import java.nio.file.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.state.BlockState;
import com.abovethememe.port.StackData;

public final class PhotoPort {
    static final String VERSION = "1.21.1";
    static int bottle(ItemStack stack) {
        return com.abovethememe.port.PotionUtils.contents(stack).getColor()&0xffffff;
    }
    static void tint(ItemStack stack,int rgb) {
        com.abovethememe.port.PotionUtils.setColor(stack,rgb&0xffffff);
    }
    static int mist(net.minecraft.world.entity.AreaEffectCloud cloud) {
        return ((com.abovethememe.mixin.AreaCloudAccess)cloud).abovethememe$contents().getColor()&0xffffff;
    }
    static int visibleColor(net.minecraft.world.entity.LivingEntity actor) {
        return net.minecraft.world.item.alchemy.PotionContents.getColor(actor.getActiveEffects())&0xffffff;
    }
    static boolean ysm() { return net.neoforged.fml.ModList.get().isLoaded("yes_steve_model") || net.neoforged.fml.ModList.get().isLoaded("ysm"); }
    static CompoundTag avatar(net.minecraft.server.level.ServerPlayer player) {
        if (!ysm()) return new CompoundTag();
        var data=player.saveWithoutId(new CompoundTag());
        String key="yes_steve_model:model_id";
        for (String parent:new String[]{"ForgeCaps","neoforge:attachments","NeoForgeData","ForgeData"}) {
            if (data.getCompound(parent).contains(key,10)) return data.getCompound(parent).getCompound(key);
        }
        return data.getCompound(key);
    }
    public static Path folder() {
        return net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("abovethememe/photos");
    }
    static CompoundTag read(Path path) throws IOException {
        try (var file=Files.newInputStream(path)) {
            return NbtIo.readCompressed(file, NbtAccounter.create(256L << 20));
        }
    }
    static void write(CompoundTag root, Path file) throws IOException {
        NbtIo.writeCompressed(root, file);
    }
    static boolean missingComponent(String key) {
        var id=net.minecraft.resources.ResourceLocation.tryParse(key.startsWith("!")?key.substring(1):key);
        return id==null || !net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(id);
    }
    static void appearance(ItemStack item,CompoundTag out) { PhotoCostume.capture(item,out); }
    static void copyLook(CompoundTag from,CompoundTag out) { PhotoCostume.copy(from,out); }
    static void dress(ItemStack item,CompoundTag n) { PhotoCostume.apply(item,n); }
    static CompoundTag stack(ItemStack stack) { return StackData.serializeNBT(stack); }
    static CompoundTag tag(ItemStack stack) {
        CompoundTag data = StackData.getTag(stack);
        return data == null ? new CompoundTag() : data;
    }
    static CompoundTag edit(ItemStack stack) { return StackData.getOrCreateTag(stack); }
    static void name(ItemStack stack, Component name) { stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,name); }
    /** A missing snapshot is not an empty container. Callers must skip or cancel that edit. */
    @javax.annotation.Nullable
    public static CompoundTag save(BlockEntity be) { return BlockSnapshots.capture(be); }
    static CompoundTag encodeBlock(BlockEntity be) { return be.saveWithFullMetadata(be.getLevel().registryAccess()); }
    static void restore(BlockEntity be, CompoundTag data) {
        be.loadWithComponents(data,be.getLevel().registryAccess());
    }
    static BlockState block(Level level, CompoundTag t) {
        return NbtUtils.readBlockState(level.registryAccess().lookupOrThrow(Registries.BLOCK),t);
    }
}
