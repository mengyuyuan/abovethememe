package com.abovethememe.core.dayun;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.conceptknife.RuleLayer;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SurfaceEdges;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A seam replaces the exit on a single edge of a particular face. The server owns both ends. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class SurfaceSeams implements RuleLayer {
    private static final String TICKET="abovethememe:loose_edge";
    private static final String COOLDOWN="abovethememe:seam_after";
    private static final String HINT="裁开后两侧断路。贴回原边复原，或接到同维度 32 格内的另一条边。";
    private static final int LIMIT=512;
    private static final Direction[] SIDES=Direction.values();

    private static String name(Direction d) {
        return switch (d) {
            case UP -> "上";
            case DOWN -> "下";
            case NORTH -> "北";
            case EAST -> "东";
            case SOUTH -> "南";
            case WEST -> "西";
        };
    }

    private static Vec3 vec(Direction d) { return Vec3.atLowerCornerOf(d.getNormal()); }

    private record Edge(BlockPos pos, Direction face, Direction out) {
        String label() { return name(face)+"面 · "+name(out)+"缘"; }
        String where() { return "("+pos.toShortString()+") "+label(); }
        String key() { return face.getName()+":"+out.getName(); }
        Vec3 center() { return Vec3.atCenterOf(pos).add(vec(face).scale(.514)).add(vec(out).scale(.48)); }
        boolean allowed(ServerPlayer sp) {
            var level=sp.serverLevel();
            return level.isLoaded(pos) && level.getWorldBorder().isWithinBounds(pos)
                    && level.mayInteract(sp,pos) && level.mayInteract(sp,pos.relative(face));
        }
        boolean clear(ServerLevel level) {
            var air=pos.relative(face);
            return level.isLoaded(pos) && level.isLoaded(air) && !level.isOutsideBuildHeight(air)
                    && level.getWorldBorder().isWithinBounds(air) && !VoidPrisonManager.isPosInsideAnyPrison(level,air)
                    && !VoidPrisonManager.isPosInsideAnyPrison(level,pos)
                    && level.getBlockState(air).getCollisionShape(level,air).isEmpty()
                    && level.getFluidState(air).isEmpty() && !level.getBlockState(air).isBurning(level,air)
                    && level.getBlockState(pos).isCollisionShapeFullBlock(level,pos)
                    && !level.getBlockState(pos).is(Blocks.SLIME_BLOCK) && !level.getBlockState(pos).is(Blocks.MAGMA_BLOCK);
        }
        CompoundTag save() {
            CompoundTag tag=new CompoundTag();
            tag.putLong("Pos",pos.asLong());
            tag.putString("Face",face.getName());
            tag.putString("Out",out.getName());
            return tag;
        }
        @Nullable static Edge read(CompoundTag tag) {
            Direction face=Direction.byName(tag.getString("Face")),out=Direction.byName(tag.getString("Out"));
            if (!tag.contains("Pos",Tag.TAG_LONG) || face==null || out==null || face.getAxis()==out.getAxis()) return null;
            return new Edge(BlockPos.of(tag.getLong("Pos")),face,out);
        }
    }

    private static String kind(ServerLevel level,BlockPos at) {
        return BuiltInRegistries.BLOCK.getKey(level.getBlockState(at).getBlock()).toString();
    }

    private record Link(UUID owner,UUID id,Edge a,String first,@Nullable Edge b,String second) {
        boolean valid(ServerLevel level) {
            return (!level.isLoaded(a.pos) || first.equals(kind(level,a.pos)))
                    && (b==null || !level.isLoaded(b.pos) || second.equals(kind(level,b.pos)));
        }
        boolean editable(ServerPlayer player) { return player.getUUID().equals(owner) || player.hasPermissions(2); }
        Edge other(Edge from) { return a.equals(from)?b:a; }
        String key(Edge edge) { return edge.key()+":"+id; }
        CompoundTag save() {
            var tag=new CompoundTag();
            tag.putUUID("Owner",owner);
            tag.putUUID("Id",id);
            tag.put("A",a.save());
            tag.putString("First",first);
            if (b!=null) {
                tag.put("B",b.save());
                tag.putString("Second",second);
            }
            return tag;
        }
    }

    /** Dimension-local persistent ledger, indexed by the two exits and by the loose paper nonce. */
    public static final class Ledger extends SavedData {
        private final Map<Edge,Link> exits=new HashMap<>();
        private final Map<ServerPlayer,SurfaceEdges> shown=new java.util.WeakHashMap<>();
        private final Map<UUID,Link> links=new HashMap<>();
        private final Map<BlockPos,List<Edge>> anchors=new HashMap<>();
        private void add(Edge edge,Link l) {
            exits.put(edge,l);
            anchors.computeIfAbsent(edge.pos,p->new ArrayList<>()).add(edge);
        }
        private void put(Link l) {
            links.put(l.id,l);
            add(l.a,l);
            if (l.b!=null) add(l.b,l);
            setDirty();
        }
        private void forget(Edge edge) {
            exits.remove(edge);
            var row=anchors.get(edge.pos);
            row.remove(edge);
            if (row.isEmpty()) anchors.remove(edge.pos);
        }
        private void remove(@Nullable Link l) {
            if (l==null || !links.remove(l.id,l)) return;
            forget(l.a);
            if (l.b!=null) forget(l.b);
            setDirty();
        }
        @Nullable private Link current(ServerLevel level,Edge edge) {
            Link l=exits.get(edge);
            if (l!=null && !l.valid(level)) {
                remove(l);
                return null;
            }
            return l;
        }
        private void invalidate(BlockPos pos) {
            var row=anchors.get(pos);
            if (row!=null) for (Edge edge:List.copyOf(row)) remove(exits.get(edge));
        }
        @Override public CompoundTag save(CompoundTag out, net.minecraft.core.HolderLookup.Provider registries) {
            var rows=new ListTag();
            for (Link link:links.values()) rows.add(link.save());
            out.put("Edges",rows);
            return out;
        }
        public static Ledger load(CompoundTag tag) {
            Ledger ledger=new Ledger();
            ListTag rows=tag.getList("Edges",Tag.TAG_COMPOUND);
            for (int i=0;i<Math.min(rows.size(),LIMIT);i++) {
                CompoundTag row=rows.getCompound(i);
                Edge a=Edge.read(row.getCompound("A")),b=Edge.read(row.getCompound("B"));
                if (!row.hasUUID("Owner") || !row.hasUUID("Id") || a==null || row.contains("B") && b==null
                        || ledger.links.containsKey(row.getUUID("Id")) || ledger.exits.containsKey(a)
                        || b!=null && (a.equals(b) || ledger.exits.containsKey(b) || a.pos.distSqr(b.pos)>32*32)) continue;
                ledger.put(new Link(row.getUUID("Owner"),row.getUUID("Id"),a,row.getString("First"),b,row.getString("Second")));
            }
            ledger.setDirty(false);
            return ledger;
        }
        public int size() { return links.size(); }
        public boolean paired(BlockPos at,Direction face,Direction out) {
            var link=exits.get(new Edge(at,face,out));
            return link!=null && link.b!=null;
        }
    }

    public static Ledger ledger(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(Ledger::new, (tag, provider) -> Ledger.load(tag)), "abovethememe_surface_seams");
    }

    @Override public String prefix() { return "seam:"; }

    @Nullable private static Edge aimed(Focus f) {
        ServerPlayer sp=f.actor();
        if (!f.block() || !sp.mayBuild() || sp.isSpectator() || !sp.isAlive() || !f.level().isLoaded(f.pos())
                || f.pos().distToCenterSqr(sp.position())>100 || sp.getMainHandItem().is(Items.SPYGLASS)) return null;
        // LivingEntity.pick interpolates the head, which can trail the authoritative look packet
        // by one tick. Use the actual look yaw and pitch for both menu creation and grafting.
        Vec3 eye=sp.getEyePosition();
        Vec3 ray=Vec3.directionFromRotation(sp.getXRot(),sp.getYRot());
        var hit=f.level().clip(new ClipContext(eye,eye.add(ray.scale(10)),ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,sp));
        if (hit.getType()!=HitResult.Type.BLOCK || !hit.getBlockPos().equals(f.pos())) return null;
        Direction face=hit.getDirection(),side=null;
        Vec3 delta=hit.getLocation().subtract(Vec3.atCenterOf(f.pos()));
        double nearest=-1;
        for (Direction d:SIDES) {
            if (d.getAxis()==face.getAxis()) continue;
            double distance=delta.dot(vec(d));
            if (distance>nearest) {
                nearest=distance;
                side=d;
            }
        }
        Edge result=new Edge(f.pos().immutable(),face,side);
        return result.allowed(sp) && result.clear(f.level())?result:null;
    }

    @Nullable private static Edge opposite(ServerLevel level, Edge edge) {
        var other=SurfaceMotion.neighbor(level,new SurfaceGrid.Edge(edge.pos,edge.face,edge.out));
        return other==null ? null : edge(other);
    }

    private static boolean otherBankBusy(ServerLevel level,Ledger data,Edge edge) {
        var other=opposite(level,edge);
        return other!=null && data.current(level,other)!=null;
    }

    @Override public void list(Focus f,List<TraitEntry> rows) {
        Edge edge=aimed(f);
        if (edge==null) return;
        var data=ledger(f.level());
        var l=data.current(f.level(),edge);
        if (l==null) {
            if (data.links.size()<LIMIT && !otherBankBusy(f.level(),data,edge)) row(rows,edge.key(),"[二维] 裁边 · "+edge.label(),HINT);
        } else if (l.editable(f.actor())) {
            row(rows,l.key(edge),"[二维] "+(l.b==null?"补领":"拆线")+" · "+edge.label(),
                    (l.b==null?"补领后旧纸失效。":"断开与 "+l.other(edge).where()+" 的缝线。")+HINT);
        }
    }

    @Override public ItemStack cut(Focus f,String key) {
        Edge edge=aimed(f);
        if (edge==null) return ItemStack.EMPTY;
        var data=ledger(f.level());
        var prev=data.current(f.level(),edge);
        if (prev==null ? !edge.key().equals(key) || data.links.size()>=LIMIT || otherBankBusy(f.level(),data,edge)
                : !prev.editable(f.actor()) || !prev.key(edge).equals(key)) return ItemStack.EMPTY;
        data.remove(prev);
        var l=new Link(f.actor().getUUID(),UUID.randomUUID(),edge,kind(f.level(),edge.pos),null,"");
        data.put(l);
        ItemStack sheet=paper("stitch","二维裁边 · "+edge.label(),edge.where()+"　"+HINT);
        StackData.getOrCreateTag(sheet).putUUID(TICKET,l.id);
        return sheet;
    }

    private static boolean fail(ServerPlayer sp,String msg) {
        sp.displayClientMessage(Component.literal(msg+"　纸已保留。").withStyle(ChatFormatting.YELLOW),true);
        return false;
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        if (!"stitch".equals(key) || !f.block() || !StackData.hasTag(paper) || !StackData.getTag(paper).hasUUID(TICKET)) return false;
        var level=f.level();
        var sp=f.actor();
        var data=ledger(level);
        var prev=data.links.get(StackData.getTag(paper).getUUID(TICKET));
        if (prev==null || prev.b!=null || !prev.editable(sp)) return fail(sp,"请在原维度使用本人的有效裁边纸。");
        if (!prev.valid(level)) {
            data.remove(prev);
            return fail(sp,"原边所在的方块已变动。");
        }
        Edge edge=aimed(f);
        if (edge==null) return fail(sp,"请对准有权限的完整方块露出面的边缘。");
        if (prev.a.equals(edge) || prev.a.equals(opposite(level,edge))) {
            data.remove(prev);
            ConceptSight.tell(sp, Component.literal("原边已恢复　"+edge.where()),true);
            return true;
        }
        if (prev.a.pos.distSqr(edge.pos)>32*32 || !prev.a.allowed(sp) || !prev.a.clear(level))
            return fail(sp,"两端须在 32 格内，已加载、露出且允许交互。");
        if (data.current(level,edge)!=null || otherBankBusy(level,data,edge)) return fail(sp,"该边已裁开，请先复原。");
        data.remove(prev);
        data.put(new Link(prev.owner,UUID.randomUUID(),prev.a,prev.first,edge,kind(level,edge.pos)));
        ConceptSight.tell(sp, Component.literal("已缝合　"+prev.a.where()+" ⇄ "+edge.where())
                .withStyle(ChatFormatting.AQUA),true);
        return true;
    }

    private static Edge edge(SurfaceGrid.Edge e) { return new Edge(e.block(),e.face(),e.out()); }

    /** 0 keeps the ordinary adjacency, -1 cuts it, +1 leads into a stitched exit.
     * The opposite bank of a cut cannot enter the old tile the wrong way round. */
    static int passage(ServerLevel level,SurfaceGrid.Edge from,@Nullable SurfaceGrid.Edge back) {
        var data=ledger(level);
        if (data.links.isEmpty()) return 0;
        var link=data.current(level,edge(from));
        if (link!=null) return link.b==null ? -1 : 1;
        return back!=null && data.current(level,edge(back))!=null ? -1 : 0;
    }

    @Nullable private static Edge exit(ServerLevel level,Entity entity,SurfaceGrid.Edge crossed,
                                        @Nullable ServerPlayer player) {
        if (crossed==null || entity.getPersistentData().getLong(COOLDOWN)>level.getGameTime()
                || !entity.isAlive() || entity.isSpectator() || !level.isLoaded(crossed.block())
                || crossed.block().distToCenterSqr(entity.position())>6.25
                || player!=null && (player.isSpectator() || !player.isAlive()
                || VoidPrisonManager.isImprisoned(player.getUUID()))) return null;
        Edge edge=edge(crossed);
        var link=ledger(level).current(level,edge);
        if (link==null || link.b==null) return null;
        var other=link.other(edge);
        if (!edge.clear(level) || !other.clear(level) || player!=null && (!edge.allowed(player) || !other.allowed(player)))
            return null;
        return other;
    }

    private static void passed(ServerLevel level,Entity traveler,Edge to) {
        traveler.getPersistentData().putLong(COOLDOWN,level.getGameTime()+10);
        level.playSound(null,to.pos,SoundEvents.BOOK_PAGE_TURN,SoundSource.PLAYERS,.42f,.88f);
    }

    public static boolean cross(ServerPlayer sp,IFlat2dCapability cap,BlockPos support,Direction face,Vec3 step,Vec3 next) {
        if (!cap.is2d() || cap.getSurfaceMode()!=IFlat2dCapability.SurfaceMode.SURFACE_CLING
                || cap.getAttachedFace()!=face || !support.equals(cap.getAttachedBlockPos()) || sp.isPassenger()) return false;
        if (!validStep(sp,step,next)) return false;
        return cross(sp,cap,SurfaceMotion.trace(sp.serverLevel(),sp,support,face,step).portal());
    }

    private static boolean validStep(Entity entity,Vec3 step,Vec3 next) {
        return Double.isFinite(step.lengthSqr()) && next.distanceToSqr(entity.position().add(step))<=.0001;
    }

    static boolean cross(ServerPlayer sp,IFlat2dCapability cap,SurfaceGrid.Edge crossed) {
        var level=sp.serverLevel();
        Edge to=exit(level,sp,crossed,sp);
        if (to==null || !Flat2dPhysicsHandler.landOnFace(sp,cap,to.pos,to.face)) return false;
        passed(level,sp,to);
        return true;
    }

    public static boolean crossTruck(ServerLevel level,DayunFlatEntity truck,Vec3 step,Vec3 next) {
        if (!validStep(truck,step,next)) return false;
        return crossTruck(level,truck,SurfaceMotion.trace(level,truck,truck.getSupportPos(),truck.getAttachedFace(),step).portal());
    }

    public static boolean crossTruck(ServerLevel level,DayunFlatEntity truck,SurfaceGrid.Edge crossed) {
        if (truck.level()!=level || truck.getPassengers().size()>1) return false;
        var rider=truck.getFirstPassenger() instanceof ServerPlayer sp ? sp : null;
        if (truck.isVehicle() && (rider==null || !Flat2dCapabilityProvider.get(rider).map(IFlat2dCapability::is2d).orElse(false)))
            return false;
        var to=exit(level,truck,crossed,rider);
        if (to==null) return false;
        var face=to.face;
        double normal=face.getAxis().isHorizontal() && rider!=null ? .74 : .55;
        double x=to.pos.getX()+.5+face.getStepX()*normal;
        double z=to.pos.getZ()+.5+face.getStepZ()*normal;
        double y=to.pos.getY()+(face==Direction.UP ? 1.02 : face==Direction.DOWN ? -.12 : .4);
        if (rider!=null) {
            double ry=y+truck.riderOffsetForFace(face)-rider.getVehicleAttachmentPoint(truck).y;
            // getDimensions(pose) omits Forge's flattened width. Move the actual seated box.
            var bounds=rider.getBoundingBox().move(x-rider.getX(),ry-rider.getY(),z-rider.getZ());
            if (ry<level.getMinBuildHeight() || bounds.maxY>level.getMaxBuildHeight()
                    || VoidPrisonManager.shouldBlockDirectTeleport(rider,x,ry,z,level.dimension())
                    || !level.hasChunksAt(BlockPos.containing(bounds.minX,ry,bounds.minZ),
                        BlockPos.containing(bounds.maxX,bounds.maxY,bounds.maxZ))
                    || !level.getWorldBorder().isWithinBounds(bounds) || !level.noCollision(rider,bounds)
                    || level.containsAnyLiquid(bounds)) return false;
        }
        float yaw=to.out.getAxis().isHorizontal()? to.out.getOpposite().toYRot():truck.getYRot();
        truck.attachToSurface(to.pos,face,yaw,truck.getTameProgress(),truck.isTamed());
        truck.setPos(x,y,z);
        truck.setDeltaMovement(Vec3.ZERO);
        if (rider!=null) {
            truck.positionRider(rider);
            rider.fallDistance=0;
            rider.getPersistentData().putLong(COOLDOWN,level.getGameTime()+10);
        }
        passed(level,truck,to);
        return true;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void breakBlock(BlockEvent.BreakEvent e) {
        if (e.getLevel() instanceof ServerLevel level) ledger(level).invalidate(e.getPos());
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void placeBlock(BlockEvent.EntityPlaceEvent e) {
        if (e.getLevel() instanceof ServerLevel level) ledger(level).invalidate(e.getPos());
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void updateNeighbors(BlockEvent.NeighborNotifyEvent e) {
        if (e.getLevel() instanceof ServerLevel level) {
            var data=ledger(level);
            var row=data.anchors.get(e.getPos());
            if (row!=null) for (Edge edge:List.copyOf(row)) data.current(level,edge);
        }
    }

    /** Draw short stitches along the selected edge. Both ends share a thread colour. */
    @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime()%4!=0) return;
        var data=ledger(level);
        if (data.links.isEmpty() && data.shown.isEmpty()) return;
        for (Link l:List.copyOf(data.links.values())) if (!l.valid(level)) data.remove(l);
        data.shown.keySet().removeIf(p->p.level()!=level || p.isRemoved());
        for (var sp:level.players()) {
            boolean flat=Flat2dCapabilityProvider.get(sp).map(IFlat2dCapability::is2d).orElse(false);
            boolean all=flat || ConceptSight.canSee(sp);
            var nearby=new ArrayList<SurfaceEdges.Stroke>();
            if (all || "seam:stitch".equals(ConceptRules.key(sp.getMainHandItem()))) {
                for (var row:data.exits.entrySet()) {
                    var edge=row.getKey();
                    var link=row.getValue();
                    if (!all && !link.editable(sp) || edge.pos.distToCenterSqr(sp.position())>24*24
                            || !level.isLoaded(edge.pos)) continue;
                    int dye=link.b==null ? 0 : 1+(link.id.hashCode()&7);
                    nearby.add(new SurfaceEdges.Stroke(edge.pos,edge.face,edge.out,dye));
                }
            }
            if (nearby.size()>SurfaceEdges.LIMIT) {
                nearby.sort(java.util.Comparator.comparingDouble(c->c.block().distToCenterSqr(sp.position())));
                nearby.subList(SurfaceEdges.LIMIT,nearby.size()).clear();
            }
            var snapshot=new SurfaceEdges(List.copyOf(nearby));
            if (snapshot.equals(data.shown.getOrDefault(sp,SurfaceEdges.EMPTY))) continue;
            if (nearby.isEmpty()) data.shown.remove(sp);
            else data.shown.put(sp,snapshot);
            ModNetwork.sendToPlayer(sp,snapshot);
        }
    }
}
