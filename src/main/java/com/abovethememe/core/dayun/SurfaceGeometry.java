package com.abovethememe.core.dayun;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.*;
import java.util.function.Function;

import static com.abovethememe.core.dayun.SurfaceGrid.*;

/**
 * Unfold the boundary of a union of collision boxes. Distances are in blocks:
 * a stair costs half a tread, half a riser, then half a tread. No fixed voxel
 * resolution or block names. The box cache belongs to a single query, so
 * changing a door, fence connection or piston cannot leave a stale surface.
 */
public final class SurfaceGeometry {
    private static final double EPS=1e-7, IN=0.000024;
    private static final List<AABB> CUBE=List.of(new AABB(0,0,0,1,1,1));
    private static final Direction[] DIRECTIONS=Direction.values();
    private final Map<BlockPos,List<AABB>> shapes=new HashMap<>();
    private final Function<BlockPos,List<AABB>> lookup;
    private final BlockPos only;

    SurfaceGeometry(Function<BlockPos,List<AABB>> lookup,BlockPos only) {
        this.lookup=lookup;
        this.only=only;
    }

    public static SurfaceGeometry of(Level level,BlockPos only) {
        return new SurfaceGeometry(b->boxes(level,b),only);
    }

    private static List<AABB> boxes(Level level,BlockPos b) {
        if (!level.isLoaded(b) || !level.getWorldBorder().isWithinBounds(b)) return List.of();
        var state=level.getBlockState(b);
        if (state.isAir()) return List.of();
        var shape=state.getCollisionShape(level,b);
        if (shape==Shapes.block()) return CUBE;
        if (shape.isEmpty()) return Flat2dSurfaceMatrix.isAttachableSurface(level,b)?CUBE:List.of();
        // Fences and walls have an invisible extra half-block to prevent jumping.
        // Follow their visible rails, not the top of that invisible barrier.
        if (shape.max(Direction.Axis.Y)>1+EPS) {
            var outline=state.getShape(level,b);
            if (!outline.isEmpty()) shape=outline;
        }
        var result=new ArrayList<AABB>();
        for (var box:shape.toAabbs()) {
            if (box.maxX<=0 || box.maxY<=0 || box.maxZ<=0 || box.minX>=1 || box.minY>=1 || box.minZ>=1) continue;
            var cut=new AABB(Math.max(0,box.minX),Math.max(0,box.minY),Math.max(0,box.minZ),
                    Math.min(1,box.maxX),Math.min(1,box.maxY),Math.min(1,box.maxZ));
            if (cut.equals(CUBE.get(0))) return CUBE;
            result.add(cut);
        }
        return result;
    }

    private List<AABB> get(BlockPos b) {
        if (only!=null && !only.equals(b)) return List.of();
        return shapes.computeIfAbsent(b.immutable(),lookup);
    }

    /** Only the collision boxes actually consulted by this window. No level reference. */
    public Map<BlockPos,List<AABB>> boundary() { return Map.copyOf(shapes); }

    public boolean matches(Map<BlockPos,List<AABB>> boundary) {
        for (var entry:boundary.entrySet()) {
            if (!entry.getValue().equals(lookup.apply(entry.getKey()))) return false;
        }
        return true;
    }

    public boolean detailed(BlockPos b) {
        var boxes=get(b);
        return !boxes.isEmpty() && boxes!=CUBE && !boxes.equals(CUBE);
    }

    private static Vec3 local(Vec3 world,BlockPos b) { return world.subtract(Vec3.atLowerCornerOf(b)); }

    private BlockPos solid(Vec3 p) {
        var b=BlockPos.containing(p);
        Vec3 q=local(p,b);
        for (var box:get(b)) if (box.contains(q)) return b;
        return null;
    }

    static Point point(BlockPos b,Direction f,Vec3 world) {
        return new Point(b,f,world.subtract(Vec3.atCenterOf(b)).subtract(normal(f).scale(.5)));
    }

    /** Initial contact or a support that changed state while the player stood still. */
    public Point snap(BlockPos block,Direction face,Vec3 world) {
        if (!detailed(block)) return Point.project(block,face,world);
        Vec3 at=local(world,block),best=null;
        double cost=Double.POSITIVE_INFINITY;
        for (var box:get(block)) {
            double x=coord(at.x,box.minX,box.maxX,face.getStepX());
            double y=coord(at.y,box.minY,box.maxY,face.getStepY());
            double z=coord(at.z,box.minZ,box.maxZ,face.getStepZ());
            Vec3 candidate=new Vec3(x,y,z);
            double gap=candidate.distanceToSqr(at);
            if (gap>=cost) continue;
            Vec3 air=candidate.add(normal(face).scale(IN));
            boolean hidden=false;
            for (var other:get(block)) if (other.contains(air)) { hidden=true; break; }
            if (!hidden) { best=candidate; cost=gap; }
        }
        return best==null?Point.project(block,face,world):point(block,face,best.add(Vec3.atLowerCornerOf(block)));
    }

    private static double coord(double x,double lo,double hi,int s) {
        if (s!=0) return s<0?lo:hi;
        double inset=Math.min((hi-lo)*.25,IN);
        return Math.max(lo+inset,Math.min(hi-inset,x));
    }

    public boolean buried(Point p) {
        return solid(p.world().add(normal(p.face()).scale(IN)))!=null;
    }

    private static double edge(AABB b,Direction d) {
        return switch(d) {
            case UP -> b.maxY; case DOWN -> -b.minY; case SOUTH -> b.maxZ;
            case NORTH -> -b.minZ; case EAST -> b.maxX; case WEST -> -b.minX;
        };
    }

    private static double boundary(List<AABB> boxes,Vec3 from,Direction out,double gap) {
        double offset=from.dot(normal(out));
        for (var box:boxes) {
            double a=edge(box,out)-offset,b=-edge(box,out.getOpposite())-offset;
            if (a>EPS && a<gap) gap=a;
            if (b>EPS && b<gap) gap=b;
        }
        return gap;
    }

    // Stop at a coordinate plane of the shape. A partition between boxes
    // inside the same solid is traversed flat, never treated as a cut.
    private double gap(Point at,Direction out) {
        double dist=.5-at.offset().dot(normal(out));
        Vec3 p=at.world();
        var b=at.block();
        dist=boundary(get(b),local(p,b),out,dist);
        if (Math.abs(at.offset().dot(normal(at.face())))<EPS) {
            var front=b.relative(at.face());
            dist=boundary(get(front),local(p,front),out,dist);
        }
        return Math.max(0,dist);
    }

    private record Join(Point next,Edge portal,boolean cut) {}

    private Join across(Point edge,Direction out,Connections links,Vec3 bias) {
        Direction face=edge.face();
        var block=edge.block();
        Vec3 n=normal(face),d=normal(out),world=edge.world();
        boolean rim=edge.offset().dot(d)>.5-EPS;
        if (rim) {
            var from=new Edge(block,face,out);
            var entry=links.through(from);
            if (entry==null || from.equals(entry)) return new Join(edge,entry,true);
        }
        var probe=world.add(bias).add(d.scale(IN));
        var upper=solid(probe.add(n.scale(IN)));
        if (upper!=null) return new Join(point(upper,out.getOpposite(),world),null,false);
        var lower=solid(probe.subtract(n.scale(IN)));
        if (lower!=null) return new Join(point(lower,face,world),null,false);
        return new Join(point(block,out,world),null,false);
    }

    public Result walk(Point start,Vec3 motion,Connections links,Vec3 head) {
        if (!Double.isFinite(motion.lengthSqr())) return new Result(start,true,null,head);
        Point at=start;
        Vec3 n=normal(at.face());
        Vec3 rest=motion.subtract(n.scale(motion.dot(n)));
        boolean blocked=false;
        for (int count=0;count<96 && rest.lengthSqr()>EPS*EPS;count++) {
            double first=1+EPS;
            Direction out=null;
            for (var side:DIRECTIONS) {
                if (side.getAxis()==at.face().getAxis()) continue;
                double speed=rest.dot(normal(side));
                if (speed<=EPS) continue;
                double time=gap(at,side)/speed;
                if (time<first) { first=time; out=side; }
            }
            if (out==null) return new Result(new Point(at.block(),at.face(),at.offset().add(rest)),blocked,null,head);
            var edge=new Point(at.block(),at.face(),at.offset().add(rest.scale(Math.min(1,first))));
            // Probe the side just occupied at an exact vertex. The second
            // crossing uses the transported remainder, including its sign.
            Vec3 d=normal(out),along=normal(at.face()).cross(d);
            double sideways=rest.dot(along);
            Vec3 bias=along.scale(Math.abs(sideways)>EPS && first>EPS?-Math.copySign(IN,sideways):
                    edge.offset().dot(along)>0?-IN:IN);
            Join join=across(edge,out,links,bias);
            rest=rest.scale(Math.max(0,1-first));
            if (join.cut) {
                at=new Point(at.block(),at.face(),edge.offset().subtract(d.scale(IN)));
                if (join.portal!=null) return new Result(at,blocked,join.portal,head);
                rest=rest.subtract(d.scale(d.dot(rest)));
                blocked=true;
                continue;
            }
            Direction end=join.next.face();
            rest=turn(rest,at.face(),end);
            if (head!=null) head=turn(head,at.face(),end);
            at=join.next;
        }
        return new Result(at,blocked || rest.lengthSqr()>EPS*EPS,null,head);
    }

    private static Direction dir(Vec3 v) { return Direction.getNearest(v.x,v.y,v.z); }

    /** Build rectangular skin patches in unfolded coordinates. Clip at every
     * physical crease. Nearest copies win when a thin rail rolls over itself. */
    private record Seed(Point point,Vec3 u,Vec3 v,double x,double y) {}
    private record Cell(long x,long y,long w,long h) {}
    private static long q(double x) { return Math.round(x*65536); }

    private FoldMap.Tile rectangle(Seed seed) {
        Point p=seed.point;
        Direction u=dir(seed.u),v=dir(seed.v);
        double l=gap(p,u.getOpposite()),r=gap(p,u),b=gap(p,v.getOpposite()),t=gap(p,v);
        double dx=(r-l)*.5,dy=(t-b)*.5;
        return new FoldMap.Tile(p.block(),p.face(),seed.u,seed.v,seed.x+dx,seed.y+dy,
                (r+l)*.5,(t+b)*.5,p.world().add(seed.u.scale(dx)).add(seed.v.scale(dy)));
    }

    private void spread(FoldMap.Tile tile,int sx,int sy,ArrayDeque<Seed> todo,Connections links,double radius) {
        Vec3 out=tile.u().scale(sx).add(tile.v().scale(sy));
        double dx=sx*tile.halfX(),dy=sy*tile.halfY();
        double x=tile.x()+dx,y=tile.y()+dy;
        if (Math.abs(x)>radius+EPS || Math.abs(y)>radius+EPS) return;
        Vec3 along=sx==0?tile.u():tile.v();
        double half=sx==0?tile.halfX():tile.halfY();
        Vec3 mid=tile.world(x,y,0);
        var side=dir(out);
        var cuts=new TreeSet<Double>();
        cuts.add(-half);
        cuts.add(half);
        // An adjacent fence post may occupy only the middle of a long edge.
        var normal=normal(tile.face());
        for (int sign:new int[]{-1,1}) {
            var b=BlockPos.containing(mid.add(out.scale(IN)).add(normal.scale(sign*IN)));
            var origin=local(mid,b).dot(along);
            var axis=dir(along);
            for (var box:get(b)) {
                double l=-edge(box,axis.getOpposite())-origin,r=edge(box,axis)-origin;
                if (l>-half+EPS && l<half-EPS) cuts.add(l);
                if (r>-half+EPS && r<half-EPS) cuts.add(r);
            }
        }
        double previous=-half;
        for (double cut:cuts) {
            if (cut-previous<=EPS) continue;
            double delta=(previous+cut)*.5;
            previous=cut;
            var p=point(tile.block(),tile.face(),mid.add(along.scale(delta)));
            var join=across(p,side,links,Vec3.ZERO);
            if (join.cut) continue;
            Direction to=join.next.face();
            var u=turn(tile.u(),tile.face(),to);
            var v=turn(tile.v(),tile.face(),to);
            var entry=point(join.next.block(),to,join.next.world().add(turn(out,tile.face(),to).scale(IN)));
            todo.addLast(new Seed(entry,u,v,x+sx*IN+(sy!=0?delta:0),y+sy*IN+(sx!=0?delta:0)));
        }
    }

    public List<FoldMap.Tile> tiles(Point at,double radius,Connections links) {
        var todo=new ArrayDeque<Seed>();
        Vec3 v=FoldMap.vertical(at.face()),u=v.cross(normal(at.face()));
        todo.add(new Seed(at,u,v,0,0));
        var reached=new HashSet<Cell>();
        var list=new ArrayList<FoldMap.Tile>();
        while (!todo.isEmpty() && list.size()<192) {
            var tile=rectangle(todo.removeFirst());
            if (tile.halfX()<EPS || tile.halfY()<EPS
                    || !reached.add(new Cell(q(tile.x()),q(tile.y()),q(tile.halfX()),q(tile.halfY())))) continue;
            list.add(tile);
            spread(tile,1,0,todo,links,radius);
            spread(tile,-1,0,todo,links,radius);
            spread(tile,0,1,todo,links,radius);
            spread(tile,0,-1,todo,links,radius);
        }
        return list;
    }

    // A physical patch can be reached through several different folds.
    // Keep its primary place stable when the player scrolls across a join.
    private record Patch(BlockPos block,Direction face,long x,long y,long z) {
        static Patch of(FoldMap.Tile t) {
            return new Patch(t.block(),t.face(),q(t.center().x),q(t.center().y),q(t.center().z));
        }
    }

    /** The player moves over a single sheet. Carry its overlapping rectangles
     * in draw order, including both appearances at a join. Moving the origin
     * must not let a new shortest path win a location already on screen. */
    private static ArrayDeque<FoldMap.Tile> scroll(List<FoldMap.Tile> previous,FoldMap.Tile root,int radius) {
        var carried=new ArrayDeque<FoldMap.Tile>();
        carried.add(root);
        if (previous.isEmpty()) return carried;
        var from=previous.get(0);
        if (from.face()==root.face().getOpposite()) return carried;
        Vec3 u=turn(from.u(),from.face(),root.face()),v=turn(from.v(),from.face(),root.face());
        Vec3 delta=root.center().subtract(from.center());
        Vec3 motion=unfoldDelta(delta,from.face(),root.face());
        double dx=motion.dot(from.u()),dy=motion.dot(from.v());
        // A warp, or the other side of an obstacle, is a different chart.
        if (Math.abs(dx)>1+EPS || Math.abs(dy)>1+EPS || delta.lengthSqr()>2+EPS) return carried;
        double a=u.dot(root.u()),b=v.dot(root.u()),c=u.dot(root.v()),d=v.dot(root.v());
        for (var t:previous) {
            double x=a*(t.x()-dx)+b*(t.y()-dy),y=c*(t.x()-dx)+d*(t.y()-dy);
            double w=a==0?t.halfY():t.halfX(),h=a==0?t.halfX():t.halfY();
            if (Math.abs(x)-w>=radius-EPS || Math.abs(y)-h>=radius-EPS) continue;
            if (a==1 && d==1) carried.add(t.shift(-dx,-dy));
            else carried.add(new FoldMap.Tile(t.block(),t.face(),t.u().scale(a).add(t.v().scale(b)),
                    t.u().scale(c).add(t.v().scale(d)),x,y,w,h,t.center()));
        }
        return carried;
    }

    private static final int[] DX={1,-1,0,0}, DY={0,0,1,-1};

    /** A crease is a real turn in the boundary. Flat divisions between
     * neighbouring blocks or boxes produce no highlight. */
    public int creases(FoldMap.Tile tile) {
        int bits=0;
        var n=normal(tile.face()).scale(IN);
        for (int i=0;i<4;i++) {
            var beyond=tile.world(tile.x()+DX[i]*(tile.halfX()+IN),tile.y()+DY[i]*(tile.halfY()+IN),0);
            if (solid(beyond.add(n))!=null) bits|=1<<i;
            else if (solid(beyond.subtract(n))==null) bits|=16<<i;
        }
        return bits;
    }

    public record Sheet(List<FoldMap.Tile> layout,List<FoldMap.Tile> visible) {}

    private static int borders(FoldMap.Tile tile,int radius) {
        return (tile.x()-tile.halfX()<=-radius+EPS?1:0) | (tile.x()+tile.halfX()>=radius-EPS?2:0)
                | (tile.y()-tile.halfY()<=-radius+EPS?4:0) | (tile.y()+tile.halfY()>=radius-EPS?8:0);
    }

    /** Stream the actual boundary out to the viewport. Solid interiors,
     * disconnected caves and islands never supply filler for missing cells.
     * The first patch is centred on (0,0) so sub-tick travel only scrolls it. */
    public Sheet unfold(Point at,int radius,Connections links,List<FoldMap.Tile> previous) {
        Vec3 v=FoldMap.vertical(at.face()),u=v.cross(normal(at.face()));
        var base=rectangle(new Seed(at,u,v,0,0));
        var root=base.shift(-base.x(),-base.y());
        var carried=scroll(previous,root,radius);
        int prior=0;
        if (carried.size()>1) for (var tile:previous) prior|=borders(tile,radius);
        var pending=new Frontier();
        var parts=new ArrayDeque<Seed>();
        var seen=new HashSet<Patch>();
        var occupied=new HashSet<Cell>();
        var coverage=new Coverage();
        var joins=new ArrayDeque<FoldMap.Tile>();
        boolean joining=false;
        int borders=0;
        var result=new ArrayList<FoldMap.Tile>();
        int limit=4*(radius+1)*(radius+1)+256;
        while (result.size()<limit) {
            boolean retained=!carried.isEmpty();
            boolean extending=prior==15 && !pending.direct.isEmpty();
            var tile=retained?carried.removeFirst():pending.next();
            if (tile==null) {
                // Going around a bump and going over it have different lengths.
                // Join leftover seams only on an open sheet. A closed pocket
                // or a detached cube must end at its own boundary.
                if (joining || borders!=15 || joins.isEmpty()) break;
                joining=true;
                joins.forEach(pending::offer);
                continue;
            }
            if (tile.halfX()<EPS || tile.halfY()<EPS) continue;
            var slot=new Cell(q(tile.x()),q(tile.y()),q(tile.halfX()),q(tile.halfY()));
            if (occupied.contains(slot)) continue;
            var patch=Patch.of(tile);
            if (!retained && !extending && !joining && seen.contains(patch)) {
                joins.addLast(tile);
                continue;
            }
            Vec3 n=normal(tile.face());
            if (solid(tile.center().add(n.scale(IN)))!=null
                    || !tile.block().equals(solid(tile.center().subtract(n.scale(IN))))) continue;
            occupied.add(slot);
            if (!coverage.add(tile)) continue;
            seen.add(patch);
            result.add(tile);
            borders|=borders(tile,radius);
            boolean cube=tile.halfX()==.5 && tile.halfY()==.5 && !detailed(tile.block())
                    && !detailed(tile.block().relative(tile.face()));
            for (int i=0;i<4;i++) {
                int dx=DX[i],dy=DY[i];
                if (Math.abs(tile.x()+dx*tile.halfX())>radius || Math.abs(tile.y()+dy*tile.halfY())>radius) continue;
                // Common case: identical traversal to across(), without
                // partitioning four empty edges per ordinary Minecraft cube.
                if (cube) {
                    var side=dir(dx!=0?tile.u().scale(dx):tile.v().scale(dy));
                    var next=tile.block().relative(side);
                    var front=next.relative(tile.face());
                    if (!detailed(next) && !detailed(front)) {
                        var edge=new Edge(tile.block(),tile.face(),side);
                        var through=links.through(edge);
                        if (through==null || edge.equals(through)) continue;
                        var step=!get(front).isEmpty()?edge.inside():!get(next).isEmpty()?edge.straight():edge.outside();
                        var to=step.face();
                        var target=new FoldMap.Tile(step.block(),to,turn(tile.u(),tile.face(),to),
                                turn(tile.v(),tile.face(),to),tile.x()+dx,tile.y()+dy);
                        pending.offer(target,dx,dy);
                        continue;
                    }
                }
                spread(tile,dx,dy,parts,links,radius);
                while (!parts.isEmpty()) pending.offer(rectangle(parts.removeFirst()),dx,dy);
            }
        }
        return new Sheet(result,coverage.visible);
    }

    private record Square(int x,int y) {}

    /** A half-step can shift one route by part of a block. Partition just
     * those overlaps, so the texture, highlights, liquid and cursor all see
     * the same winning surface. Uncut tiles remain in the scrolling layout. */
    private static final class Coverage {
        private final Map<Square,List<FoldMap.Tile>> bins=new HashMap<>();
        private final List<FoldMap.Tile> visible=new ArrayList<>();
        private final List<FoldMap.Tile> pieces=new ArrayList<>();

        // A fully covered path cannot expand behind the visible surface.
        boolean add(FoldMap.Tile tile) {
            int count=visible.size();
            double l=tile.x()-tile.halfX(),r=tile.x()+tile.halfX();
            double b=tile.y()-tile.halfY(),t=tile.y()+tile.halfY();
            for (int x=(int)Math.floor(l+.5+EPS);x<r+.5-EPS;x++) {
                for (int y=(int)Math.floor(b+.5+EPS);y<t+.5-EPS;y++) {
                    var bin=bins.computeIfAbsent(new Square(x,y),k->new ArrayList<>(1));
                    if (!bin.isEmpty() && bin.get(0).halfX()==.5 && bin.get(0).halfY()==.5) continue;
                    piece(pieces,tile,Math.max(l,x-.5),Math.max(b,y-.5),Math.min(r,x+.5),Math.min(t,y+.5));
                    for (var earlier:bin) {
                        for (int i=pieces.size()-1;i>=0;i--) {
                            var p=pieces.get(i);
                            double left=p.x()-p.halfX(),right=p.x()+p.halfX();
                            double low=p.y()-p.halfY(),high=p.y()+p.halfY();
                            double x0=Math.max(left,earlier.x()-earlier.halfX()),x1=Math.min(right,earlier.x()+earlier.halfX());
                            double y0=Math.max(low,earlier.y()-earlier.halfY()),y1=Math.min(high,earlier.y()+earlier.halfY());
                            if (x0>=x1-EPS || y0>=y1-EPS) continue;
                            pieces.remove(i);
                            piece(pieces,p,left,low,x0,high);
                            piece(pieces,p,x1,low,right,high);
                            piece(pieces,p,x0,low,x1,y0);
                            piece(pieces,p,x0,y1,x1,high);
                        }
                    }
                    for (var p:pieces) {
                        bin.add(p);
                        visible.add(p);
                    }
                    pieces.clear();
                }
            }
            return visible.size()>count;
        }
    }

    private static void piece(List<FoldMap.Tile> out,FoldMap.Tile tile,double l,double b,double r,double t) {
        if (r-l<=EPS || t-b<=EPS) return;
        double x=(l+r)*.5,y=(b+t)*.5,w=(r-l)*.5,h=(t-b)*.5;
        if (Math.abs(w-tile.halfX())<EPS && Math.abs(h-tile.halfY())<EPS) out.add(tile);
        else out.add(new FoldMap.Tile(tile.block(),tile.face(),tile.u(),tile.v(),x,y,w,h,tile.world(x,y,0)));
    }

    // Straight paths get first choice only where the sheet has no owner yet.
    private static final class Frontier {
        private final ArrayDeque<FoldMap.Tile> direct=new ArrayDeque<>(),fresh=new ArrayDeque<>();
        void offer(FoldMap.Tile t) { offer(t,0,0); }
        void offer(FoldMap.Tile t,int dx,int dy) {
            // Extend a straight lane from its own end, not from a side lane
            // that happens to reach its empty slot first at the viewport edge.
            boolean axis=dx==0 && Math.abs(t.x())<t.halfX()-EPS || dy==0 && Math.abs(t.y())<t.halfY()-EPS;
            (axis?direct:fresh).addLast(t);
        }
        FoldMap.Tile next() {
            return !direct.isEmpty()?direct.removeFirst():fresh.pollFirst();
        }
    }

    public static List<FoldMap.Tile> skin(Level level,Point p,double radius,Connections links,boolean around) {
        var simple=FoldMap.tiles(p,radius,links);
        var geometry=of(level,around?p.block():null);
        for (var tile:simple) if (geometry.detailed(tile.block()))
            return geometry.tiles(p,radius,links);
        return simple;
    }
}
