package com.abovethememe.core.dayun;

import com.abovethememe.core.dayun.SurfaceGrid.Connections;
import com.abovethememe.core.dayun.SurfaceGrid.Edge;
import com.abovethememe.core.dayun.SurfaceGrid.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static com.abovethememe.core.dayun.SurfaceGrid.normal;
import static com.abovethememe.core.dayun.SurfaceGrid.turn;

/**
 * The coordinate system of a body laid over a voxel surface. The origin is the
 * waist, NOT the feet of the vanilla network entity. A tile is one square of
 * the unfolded grid; drawing and ray tests both use this exact mapping.
 */
public final class FoldMap {
    private FoldMap() {}

    public static Vec3 vertical(Direction face) {
        return normal(face==Direction.UP ? Direction.NORTH : face==Direction.DOWN ? Direction.SOUTH : Direction.UP);
    }

    /** x and y are relative to the centre of the support, angle is measured from vertical. */
    public record Pose(float x, float y, float angle, boolean section, boolean around,float depth) {
        public Pose(float x,float y,float angle,boolean section,boolean around) { this(x,y,angle,section,around,0); }
        public Pose(float x,float y,float angle,boolean section) { this(x,y,angle,section,false); }
        public Pose around(boolean active) { return new Pose(x,y,angle,section,active,depth); }
        public Pose {
            depth=Float.isFinite(depth)?Math.max(-1,Math.min(0,depth)):0;
            x=clamp(x);
            y=clamp(y);
            if (!Float.isFinite(angle)) angle=0;
        }
        private static float clamp(float x) { return Float.isFinite(x)? Math.max(-.5f,Math.min(.5f,x)):0; }

        public Point point(BlockPos block,Direction face) {
            Vec3 v=vertical(face);
            return new Point(block,face,v.cross(normal(face)).scale(x).add(v.scale(y)).add(normal(face).scale(depth)));
        }
        public Vec3 head(Direction face) {
            Vec3 v=vertical(face);
            return v.scale(Math.cos(angle)).add(v.cross(normal(face)).scale(Math.sin(angle)));
        }
        public static Pose at(Point p,Vec3 head) {
            Vec3 v=vertical(p.face()), u=v.cross(normal(p.face()));
            return new Pose((float)p.offset().dot(u),(float)p.offset().dot(v),
                    (float)Math.atan2(head.dot(u),head.dot(v)),false,false,(float)p.offset().dot(normal(p.face())));
        }
    }

    public record Tile(BlockPos block, Direction face, Vec3 u, Vec3 v, double x, double y, double halfX,double halfY,Vec3 center) {
        public Tile(BlockPos block,Direction face,Vec3 u,Vec3 v,double x,double y) {
            this(block,face,u,v,x,y,.5,.5,Vec3.atCenterOf(block).add(normal(face).scale(.5)));
        }
        public Vec3 world(double a,double b,double height) {
            return center.add(normal(face).scale(height))
                    .add(u.scale(a-x)).add(v.scale(b-y));
        }
        public boolean contains(double a,double b) {
            return Math.abs(a-x)<=halfX+1e-7 && Math.abs(b-y)<=halfY+1e-7;
        }
        public Tile shift(double dx,double dy) {
            return new Tile(block,face,u,v,x+dx,y+dy,halfX,halfY,center);
        }
        private Tile cross(int dx,int dy,Connections links) {
            Vec3 step=dx!=0?u.scale(dx):v.scale(dy);
            Edge edge=new Edge(block,face,Direction.getNearest(step.x,step.y,step.z));
            Edge next=links.through(edge);
            if (next==null || edge.equals(next)) return null;
            return new Tile(next.block(),next.face(),turn(u,face,next.face()),turn(v,face,next.face()),x+dx,y+dy);
        }
    }

    /** One ring for local body contact. SurfaceGeometry.unfold builds the
     * full view, including faces reached through several consecutive bends. */
    public static java.util.Map<BlockPos,Tile> neighbours(BlockPos block,Direction face,Connections links) {
        var root=new Point(block,face,Vec3.ZERO);
        var folds=new java.util.LinkedHashMap<BlockPos,Tile>();
        Vec3 v=vertical(face),u=v.cross(normal(face));
        var tiles=tiles(root,1,links);
        for (int distance=1;distance<=2;distance++) {
            for (var tile:tiles) {
                if (tile.face==face || Math.abs(tile.x)+Math.abs(tile.y)!=distance) continue;
                boolean duplicate=false;
                for (var known:folds.values()) if (known.block.equals(tile.block) && known.face==tile.face) {
                    duplicate=true;
                    break;
                }
                if (duplicate) continue;
                var cell=BlockPos.containing(Vec3.atCenterOf(block).add(u.scale(tile.x)).add(v.scale(tile.y)));
                folds.put(cell,tile);
            }
        }
        return folds;
    }

    /** Only visit the squares which intersect the requested box. A diagonal may
     * not jump across a missing edge. At a vertex, prefer continuing a flat run
     * over folding twice onto a face already covered by the other strip. */
    public static List<Tile> tiles(Point p, double radius, Connections links) {
        Vec3 v=vertical(p.face()), u=v.cross(normal(p.face()));
        Tile root=new Tile(p.block(),p.face(),u,v,-p.offset().dot(u),-p.offset().dot(v));
        List<Tile> out=new ArrayList<>(12);
        out.add(root);
        int n=(int)Math.ceil(Math.min(3,Math.max(0,radius)));
        for (int dx=-1;dx<=1;dx+=2) {
            Tile next=root;
            for (int i=1;i<=n && Math.abs(root.x+i*dx)<radius+.5;i++) {
                next=next.cross(dx,0,links);
                if (next==null) break;
                out.add(next);
            }
        }
        int width=out.size();
        for (int dy=-1;dy<=1;dy+=2) {
            Tile row=root;
            for (int j=1;j<=n && Math.abs(root.y+j*dy)<radius+.5;j++) {
                row=row==null?null:row.cross(0,dy,links);
                if (row!=null) out.add(row);
                for (int i=1;i<width;i++) {
                    Tile col=out.get(i), a=col, b=row;
                    int dx=(int)Math.round(col.x-root.x);
                    for (int k=0;k<j && a!=null;k++) a=a.cross(0,dy,links);
                    for (int k=0;k<Math.abs(dx) && b!=null;k++) b=b.cross(Integer.signum(dx),0,links);
                    Tile choice=a;
                    if (a==null || b!=null && row.face()==p.face() && col.face()!=p.face()) choice=b;
                    if (choice!=null) out.add(choice);
                }
            }
        }
        return out;
    }
}
