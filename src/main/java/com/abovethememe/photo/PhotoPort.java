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


public final class PhotoPort {
    static final String VERSION = "1.20.1";
    static int bottle(ItemStack stack) {
        return net.minecraft.world.item.alchemy.PotionUtils.getColor(stack)&0xffffff;
    }
    static void tint(ItemStack stack,int rgb) {
        stack.getOrCreateTag().putInt("CustomPotionColor",rgb&0xffffff);
    }
    static int mist(net.minecraft.world.entity.AreaEffectCloud cloud) {
        return cloud.getColor()&0xffffff;
    }
    static int visibleColor(net.minecraft.world.entity.LivingEntity actor) {
        return net.minecraft.world.item.alchemy.PotionUtils.getColor(actor.getActiveEffects())&0xffffff;
    }
    static boolean ysm() { return net.minecraftforge.fml.ModList.get().isLoaded("yes_steve_model") || net.minecraftforge.fml.ModList.get().isLoaded("ysm"); }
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
        return net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get().resolve("abovethememe/photos");
    }
    static CompoundTag read(Path path) throws IOException {
        // GZIPInputStream can throw before the outer stream is constructed.
        // Close the raw file as well so Windows can replace a damaged negative.
        try (var file=Files.newInputStream(path);
             DataInputStream stream = new DataInputStream(new BufferedInputStream(
                new java.util.zip.GZIPInputStream(file)))) {
            return NbtIo.read(stream, new NbtAccounter(256L << 20));
        }
    }
    static void write(CompoundTag root, Path file) throws IOException {
        NbtIo.writeCompressed(root, file.toFile());
    }
    static boolean missingComponent(String key) {
        return false;
    }
    static void appearance(ItemStack item,CompoundTag out) {
        var n=tag(item);
        if (n.contains("CustomModelData",3)) out.putInt("Model",n.getInt("CustomModelData"));
        if (n.contains("display",10) && n.getCompound("display").contains("color",3))
            out.putInt("Dye",n.getCompound("display").getInt("color")&0xffffff);
    }
    static void copyLook(CompoundTag from,CompoundTag out) {}
    static void dress(ItemStack item,CompoundTag n) {
        if (n.contains("Model",3)) edit(item).putInt("CustomModelData",n.getInt("Model"));
        if (n.contains("Dye",3)) item.getOrCreateTagElement("display").putInt("color",n.getInt("Dye")&0xffffff);
        if (n.getBoolean("Shine") && !item.hasFoil()) {
            var list=new ListTag();
            list.add(new CompoundTag());
            edit(item).put("Enchantments",list);
        }
    }
    static CompoundTag stack(ItemStack stack) { return stack.save(new CompoundTag()); }
    static CompoundTag tag(ItemStack stack) {
        CompoundTag data = stack.getTag();
        return data == null ? new CompoundTag() : data;
    }
    static CompoundTag edit(ItemStack stack) { return stack.getOrCreateTag(); }
    static void name(ItemStack stack, Component name) { stack.setHoverName(name); }
    /** A missing snapshot is not an empty container. Callers must skip or cancel that edit. */
    @javax.annotation.Nullable
    public static CompoundTag save(BlockEntity be) { return BlockSnapshots.capture(be); }
    static CompoundTag encodeBlock(BlockEntity be) { return be.saveWithFullMetadata(); }
    static void restore(BlockEntity be, CompoundTag data) {
        be.load(data);
    }
    static BlockState block(Level level, CompoundTag t) {
        return NbtUtils.readBlockState(level.registryAccess().registryOrThrow(Registries.BLOCK).asLookup(),t);
    }
}
