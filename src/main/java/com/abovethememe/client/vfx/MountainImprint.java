package com.abovethememe.client.vfx;

import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/** Horizontal slices of the actual relief. All coordinates are relative to the centre of its base. */
final class MountainImprint {
    @FunctionalInterface
    interface Sink {
        void point(float x, float y, float z, int r, int g, int b, int a);
    }

    final BlockPos origin;
    final int shape;
    final long sampled;
    private final int[][] height;
    private final int radius;
    private final float[][] surface;
    private final int[][] coverage;

    MountainImprint(BlockPos origin, long seed, Level level, float water) {
        this.origin = origin;
        this.shape = (int) seed;
        this.sampled = level == null ? 0 : level.getGameTime();
        height = AuthorCalligraphySpell.mountainRelief(seed).columns();
        radius = height.length / 2;
        int n = height.length;
        surface = new float[n][n];
        coverage = new int[n][n];
        for (int i=0; i<n; i++) for (int j=0; j<n; j++) {
            int sum = 0;
            for (int dx=-1; dx<=1; dx++) for (int dz=-1; dz<=1; dz++) {
                if (inside(i+dx,j+dz)) sum += (dx==0 ? 2:1) * (dz==0 ? 2:1);
            }
            coverage[i][j] = sum;
            if (sum > 0) surface[i][j] = top(level, origin.offset(i-radius,0,j-radius), water);
        }
    }

    private static float top(Level level, BlockPos pos, float fallback) {
        if (level == null || !level.hasChunkAt(pos)) return fallback;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
        if (y <= level.getMinBuildHeight() || Math.abs(y-pos.getY())>16) return fallback;
        BlockPos below = new BlockPos(pos.getX(),y-1,pos.getZ());
        var fluid = level.getFluidState(below);
        if (!fluid.isEmpty()) return y-1-pos.getY()+fluid.getHeight(level,below);
        var block = level.getBlockState(below).getCollisionShape(level,below);
        return y-1-pos.getY()+(block.isEmpty()?1:(float)block.max(net.minecraft.core.Direction.Axis.Y));
    }

    boolean inside(int i, int j) {
        return i>=0 && j>=0 && i<height.length && j<height.length && height[i][j]>0;
    }

    float centre() { return surface[radius][radius]; }

    private static void slab(Sink sink, float x, float z, float y, float w, float d, int rgb, int a) {
        int r = rgb>>16, g = rgb>>8 & 255, b = rgb & 255;
        sink.point(x, y, z, r,g,b,a);
        sink.point(x, y, z+d, r,g,b,a);
        sink.point(x+w, y, z+d, r,g,b,a);
        sink.point(x+w, y, z, r,g,b,a);
    }

    /** Mark exposed edges only, including coves. A circle can't show those. */
    void outline(Sink sink, float pulse) {
        int a = Math.round(202*pulse);
        for (int i=0; i<height.length; i++) for (int j=0; j<height.length; j++) {
            if (!inside(i,j)) continue;
            float x=i-radius-.5f, z=j-radius-.5f, y=surface[i][j]+.075f;
            if (!inside(i-1,j)) slab(sink,x-.11f,z,y,.22f,1,0xffc278,a);
            if (!inside(i+1,j)) slab(sink,x+.89f,z,y,.22f,1,0xffc278,a);
            if (!inside(i,j-1)) slab(sink,x,z-.11f,y,1,.22f,0xffc278,a);
            if (!inside(i,j+1)) slab(sink,x,z+.89f,y,1,.22f,0xffc278,a);
        }
    }

    void shadow(Sink sink, float progress) {
        float f = Math.min(1, .25f+progress*6);
        float strength = 114+78*progress;
        for (int i=0; i<height.length; i++) for (int j=0; j<height.length; j++) {
            if (coverage[i][j]==0) continue;
            double blurred = coverage[i][j]/16.;
            double opacity = blurred+(inside(i,j)?1-blurred:-blurred)*progress;
            double peak = .76 + .24 * Math.min(1,height[i][j]/22.);
            int a = (int)(strength*peak*f*opacity);
            if (a>0) slab(sink,i-radius-.5f,j-radius-.5f,surface[i][j]+.045f,1,1,0x101926,a);
        }
    }
}
