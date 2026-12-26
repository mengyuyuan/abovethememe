package com.abovethememe.core.egg;

import com.abovethememe.entity.ImpostorEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * A limited first-person sample from loaded server terrain. Positions are relative to the eye.
 * Never reads a client framebuffer or sends block NBT, inventory, private chat or an entire chunk.
 */
public record EggFrame(float yaw, float pitch, float x, float y, float z, int sky, int vision,
                       List<Cell> cells, List<Figure> figures) {
    public static final int CAT = 1, ENDER = 2, SPIDER = 3, ECHO = 4, BAT = 5;
    public static final int MAX_CELLS = 2100, MAX_FIGURES = 20, RANGE = 24;
    public static final float FOV = 64;
    public record Cell(int dx, int dy, int dz, int block, int light) {}
    public record Figure(ResourceLocation type, UUID skin, float x, float y, float z, float yaw, float head,
                         float pitch, boolean baby, boolean crouch, boolean hurt, boolean moving) {}
    private static final UUID NO_SKIN = new UUID(0L, 0L);

    public void write(FriendlyByteBuf out) {
        out.writeFloat(yaw).writeFloat(pitch).writeFloat(x).writeFloat(y).writeFloat(z);
        out.writeInt(sky).writeByte(vision);
        out.writeVarInt(cells.size());
        for (Cell c : cells) {
            out.writeByte(c.dx).writeByte(c.dy).writeByte(c.dz);
            out.writeVarInt(c.block);
            out.writeByte(c.light);
        }
        out.writeVarInt(figures.size());
        for (Figure f : figures) {
            out.writeResourceLocation(f.type);
            out.writeUUID(f.skin);
            out.writeFloat(f.x).writeFloat(f.y).writeFloat(f.z).writeFloat(f.yaw).writeFloat(f.head).writeFloat(f.pitch);
            out.writeBoolean(f.baby).writeBoolean(f.crouch).writeBoolean(f.hurt).writeBoolean(f.moving);
        }
    }

    private static int count(FriendlyByteBuf buf, int max) {
        int n = buf.readVarInt();
        if (n < 0 || n > max) throw new IllegalArgumentException("Invalid egg view sample");
        return n;
    }

    public static EggFrame read(FriendlyByteBuf buf) {
        float yaw = buf.readFloat(), pitch = buf.readFloat(), x = buf.readFloat(), y = buf.readFloat(), z = buf.readFloat();
        int sky = buf.readInt(), vision = buf.readUnsignedByte();
        int n = count(buf, MAX_CELLS);
        var blocks = new ArrayList<Cell>(n);
        for (int i = 0; i < n; i++)
            blocks.add(new Cell(buf.readByte(), buf.readByte(), buf.readByte(), buf.readVarInt(), buf.readUnsignedByte()));
        int size = count(buf, MAX_FIGURES);
        var entities = new ArrayList<Figure>(size);
        for (int i = 0; i < size; i++)
            entities.add(new Figure(buf.readResourceLocation(), buf.readUUID(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readBoolean(),
                    buf.readBoolean(), buf.readBoolean(), buf.readBoolean()));
        return new EggFrame(yaw, pitch, x, y, z, sky, vision, blocks, entities);
    }

    public static EggFrame capture(LivingEntity host) {
        return capture(host,BlockPos.containing(host.getEyePosition()));
    }

    static EggFrame capture(LivingEntity host, BlockPos origin) {
        ServerLevel level = (ServerLevel)host.level();
        Vec3 eye = host.getEyePosition();
        float yaw = host instanceof Player ? host.getYRot() : host.getYHeadRot();
        float pitch = Mth.clamp(host.getXRot(), -90F, 90F);
        int vision = host instanceof Warden ? ECHO : host instanceof EnderMan ? ENDER :
                host instanceof Spider ? SPIDER : host instanceof Cat ? CAT : host instanceof Bat ? BAT : 0;
        Vec3 forward = Vec3.directionFromRotation(pitch, yaw);
        Vec3 right = Vec3.directionFromRotation(0, yaw + 90);
        Vec3 up = right.cross(forward);
        var sampler = new Sampler(level, eye, origin);
        double slope = Math.tan(Math.toRadians(FOV / 2));
        Vec3 horizontal = right.scale(slope * 16.0 / 9.0), vertical = up.scale(slope);
        // Centre-out sampling keeps the subject intact if the surface budget is reached.
        for (int line = 0; line < 40 && sampler.cells.size() < MAX_CELLS; line++) {
            double v = (line % 2 == 0 ? 1 : -1) * (line / 2 + .5) / 20;
            Vec3 row = forward.add(vertical.scale(v));
            for (int col = 0; col < 72 && sampler.cells.size() < MAX_CELLS; col++) {
                double u = (col + .5) / 36 - 1;
                sampler.trace(row.x + u * horizontal.x, row.y, row.z + u * horizontal.z);
            }
        }
        List<Figure> figures = new ArrayList<>();
        var near = level.getEntitiesOfClass(LivingEntity.class, host.getBoundingBox().inflate(RANGE),
                e -> e != host && !e.isSpectator() && !e.isInvisible() && e.isAlive());
        near.sort(Comparator.comparingDouble(e -> e.distanceToSqr(host)));
        for (var e : near) {
            if (figures.size() >= MAX_FIGURES) break;
            Vec3 delta = e.position().subtract(eye);
            if (delta.lengthSqr() > RANGE * RANGE || delta.dot(forward) < -2 || !host.hasLineOfSight(e)) continue;
            var type = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
            UUID skin = e instanceof Player ? e.getUUID() : NO_SKIN;
            if (e instanceof ImpostorEntity imp && !imp.isExposed()) {
                type = imp.isPlayerDisguise() ? ResourceLocation.withDefaultNamespace("player")
                        : ResourceLocation.tryParse(imp.getDisguiseKind());
                if (imp.isPlayerDisguise() && imp.getMimicProfileUuid() != null) skin = imp.getMimicProfileUuid();
            }
            if (type == null) continue;
            boolean moving = e.getDeltaMovement().horizontalDistanceSqr() > .002 || e.hurtTime > 0 || e.swinging;
            if (vision == ECHO && !moving) continue;
            figures.add(new Figure(type, skin, (float)delta.x, (float)delta.y, (float)delta.z, e.yBodyRot,
                    e.getYHeadRot(), e.getXRot(), e.isBaby(), e.isCrouching(), e.hurtTime > 0, moving));
        }
        int sky = level.dimensionType().hasCeiling() ? 0x481E22 : !level.dimensionType().hasSkyLight() ? 0x211A2C :
                level.isDay() ? (level.isRaining() ? 0x7B8C97 : 0x83B2EB) : 0x10182F;
        if (host.isUnderWater()) sky = 0x103252;
        return new EggFrame(yaw, pitch, (float)(eye.x - origin.getX()), (float)(eye.y - origin.getY()),
                (float)(eye.z - origin.getZ()),
                sky, vision, sampler.cells, figures);
    }

    /** DDA with per-frame air/occluder caching. Only the visible surfaces leave the server. */
    private static final class Sampler {
        private static final int EDGE = 2 * RANGE + 3;
        final byte[] mask = new byte[EDGE * EDGE * EDGE];
        final List<Cell> cells = new ArrayList<>();
        final ServerLevel level;
        final int x, y, z, ox, oy, oz;
        final double fx, fy, fz;
        final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        final LevelChunk[] chunks = new LevelChunk[25];

        Sampler(ServerLevel level, Vec3 eye, BlockPos origin) {
            this.level = level;
            x = Mth.floor(eye.x); y = Mth.floor(eye.y); z = Mth.floor(eye.z);
            ox = x-origin.getX(); oy = y-origin.getY(); oz = z-origin.getZ();
            fx = eye.x - x; fy = eye.y - y; fz = eye.z - z;
            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++)
                chunks[(a+2)*5+b+2] = level.getChunkSource().getChunkNow((x>>4)+a, (z>>4)+b);
        }

        void trace(double dx, double dy, double dz) {
            int sx = dx < 0 ? -1 : 1, sy = dy < 0 ? -1 : 1, sz = dz < 0 ? -1 : 1;
            double ax = 1 / Math.max(1e-9, Math.abs(dx)), ay = 1 / Math.max(1e-9, Math.abs(dy)),
                    az = 1 / Math.max(1e-9, Math.abs(dz));
            double tx = (sx < 0 ? fx : 1-fx) * ax, ty = (sy < 0 ? fy : 1-fy) * ay, tz = (sz < 0 ? fz : 1-fz) * az;
            int i = 0, j = 0, k = 0;
            while (cells.size() < MAX_CELLS) {
                int a = i, b = j, c = k;
                if (tx < ty && tx < tz) { i += sx; tx += ax; }
                else if (ty < tz) { j += sy; ty += ay; }
                else { k += sz; tz += az; }
                if (i*i+j*j+k*k > RANGE*RANGE) return;
                int index = ((i+RANGE)*EDGE+j+RANGE)*EDGE+k+RANGE;
                if (mask[index] == 2) return;
                if (mask[index] == 1) continue;
                int cx = ((x+i)>>4)-(x>>4), cz = ((z+k)>>4)-(z>>4);
                var chunk = chunks[(cx+2)*5+cz+2];
                if (chunk == null) return;
                at.set(x+i, y+j, z+k);
                var state = chunk.getBlockState(at);
                mask[index] = 1;
                if (state.isAir()) continue;
                boolean opaque = state.isSolidRender(level, at);
                if (opaque) mask[index] = 2;
                if (state.liquid() && !level.getFluidState(at.above()).isEmpty()) continue;
                at.set(x+a, y+b, z+c);
                int light = Math.max(state.getLightEmission(), Math.max(level.getBrightness(LightLayer.BLOCK, at),
                        level.getBrightness(LightLayer.SKY, at) - level.getSkyDarken()));
                cells.add(new Cell(i+ox,j+oy,k+oz, Block.getId(state), Mth.clamp(light, 0, 15)));
                if (opaque) return;
            }
        }
    }
}
