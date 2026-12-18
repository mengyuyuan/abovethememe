package com.abovethememe.fabric;

import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class Vanilla {
    private Vanilla() {}
    public static float lightning(Entity bolt) {
        var tag=bolt.oob$tag();
        return tag.contains("abovethememe:lightning_damage")?tag.getFloat("abovethememe:lightning_damage"):5F;
    }
    public static Vec3 center(Explosion e) { return new Vec3(e.x,e.y,e.z); }
    public static boolean tracked(Entity e) { return e.level().getEntity(e.getId())==e; }
    public static EnderDragonPart[] parts(Entity target) {
        return target instanceof EnderDragon dragon ? dragon.getSubEntities() : null;
    }
    public static boolean sticky(BlockState state) {
        return state.is(Blocks.SLIME_BLOCK) || state.is(Blocks.HONEY_BLOCK);
    }
    public static boolean burning(BlockState state) {
        return state.is(BlockTags.FIRE) || state.getFluidState().is(FluidTags.LAVA)
            || state.is(Blocks.MAGMA_BLOCK) || CampfireBlock.isLitCampfire(state);
    }
}
