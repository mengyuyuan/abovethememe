package com.abovethememe.core.conceptknife;

import com.abovethememe.network.AdhesionStrokePacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** Piston adjacency is distinct from bouncing, walking friction and sticky-piston pull. */
public final class Adhesion implements RuleLayer {
    static final String PREFIX="adhesion:", GRANT="above$adhesion", HOLE="above$adhesionCut";
    private static final String PIECE="above$adhesionPiece";
    private static final String HINT="活塞移动时带上相邻方块。只借黏连规则，弹跳、摩擦和回拉各自保留。";
    private static final String PORTABLE="贴方块直接生效。贴给生物、玩家或手持物时作用于脚下，食物吃完后交给食用者。";

    @Override public String prefix() { return PREFIX; }

    private static BlockState original(Focus f) {
        if (f.block() && f.level().hasChunkAt(f.pos())) return f.level().getBlockState(f.pos());
        if (f.item() && f.stack().getItem() instanceof BlockItem item) return item.getBlock().defaultBlockState();
        return Blocks.AIR.defaultBlockState();
    }
    private static String source(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }
    private static CompoundTag host(Focus f) {
        if (f.block()) return BlockSurfaces.adhesion(f.level(),f.pos(),original(f));
        if (f.item()) return ConceptRules.data(f.stack());
        return f.target() instanceof LivingEntity actor ? FollowRules.body(actor,false) : null;
    }
    private static CompoundTag grant(CompoundTag host) {
        return host!=null && host.contains(GRANT,Tag.TAG_COMPOUND) ? host.getCompound(GRANT) : null;
    }
    private static boolean missing(CompoundTag host) {
        return host!=null && host.hasUUID(HOLE);
    }
    private static BlockState donor(CompoundTag part) {
        if (part==null || !part.hasUUID("token")) return null;
        var state=NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(),part.getCompound("source"));
        return !state.isAir() && state.isStickyBlock() ? state : null;
    }
    private static String title(CompoundTag part) {
        var state=donor(part);
        String name=state!=null ? state.getBlock().getName().getString() : part.getCompound("source").getString("Name");
        return "相邻黏连 · "+name;
    }
    static ItemStack sheet(CompoundTag part) {
        if (part==null || !part.hasUUID("token")) return ItemStack.EMPTY;
        var paper=ConceptRules.paper(PREFIX+"piece/"+part.getUUID("token"),title(part),HINT+PORTABLE);
        ConceptRules.write(paper).put(PIECE,part.copy());
        return paper;
    }
    @Override public void list(Focus f,List<TraitEntry> rows) {
        var data=host(f);
        var part=grant(data);
        if (part!=null && part.hasUUID("token")) {
            row(rows,"take/"+part.getUUID("token"),"[已嫁接] "+title(part),
                    donor(part)==null ? "缺少来源方块，仍可取回原纸。" : PORTABLE);
        }
        var state=original(f);
        if (state.isAir() || !state.isStickyBlock()) return;
        var gap=missing(data);
        rows.add(new TraitEntry(KIND_RULE,0,PREFIX+"cut/"+source(state),"[机械] 相邻黏连",
                gap ? "这格已切下黏连。原纸贴回后恢复。" : HINT,gap,source(state)));
    }

    private static void update(Focus f,String field,Tag value) {
        if (f.block()) {
            BlockSurfaces.adhesion(f,field,value);
        } else if (f.item()) {
            var stack=f.stack();
            var one=stack.getCount()==1 ? stack : stack.split(1);
            if (value==null) ConceptRules.clear(one,field);
            else ConceptRules.write(one).put(field,value);
            if (one!=stack) ConceptKnifeDispatcher.giveOrDrop(f.level(),f.actor(),f.actor(),one);
        } else if (f.target() instanceof LivingEntity actor) {
            var data=FollowRules.body(actor,true);
            if (value==null) data.remove(field);
            else data.put(field,value);
        }
    }

    @Override public ItemStack cut(Focus f,String key) {
        var data=host(f);
        if (key.startsWith("take/")) {
            var part=grant(data);
            if (part==null || !part.hasUUID("token") || !key.equals("take/"+part.getUUID("token"))) return ItemStack.EMPTY;
            var paper=sheet(part);
            update(f,GRANT,null);
            return paper;
        }
        var state=original(f);
        if (state.isAir() || !state.isStickyBlock() || missing(data) || !key.equals("cut/"+source(state))) return ItemStack.EMPTY;
        var part=new CompoundTag();
        part.putUUID("token",UUID.randomUUID());
        part.put("source",NbtUtils.writeBlockState(state));
        update(f,HOLE,part.get("token").copy());
        return sheet(part);
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        var payload=ConceptRules.data(paper);
        if (payload==null) return false;
        var part=payload.getCompound(PIECE);
        var sticky=donor(part);
        if (sticky==null || !key.equals("piece/"+part.getUUID("token"))) return false;
        var state=original(f);
        if (f.block() && (state.isAir() || state.is(Blocks.MOVING_PISTON))) return false;
        if (!f.block() && !f.item() && !(f.target() instanceof LivingEntity)) return false;
        var data=host(f);
        if (missing(data) && data.getUUID(HOLE).equals(part.getUUID("token")) && state.is(sticky.getBlock())) {
            update(f,HOLE,null);
            return true;
        }
        if (grant(data)!=null) return false;
        update(f,GRANT,part.copy());
        return true;
    }

    public static ItemStack finish(ItemStack food,LivingEntity eater,Supplier<ItemStack> meal) {
        var part=grant(ConceptRules.data(food));
        if (part==null || !DeathMeal.canEat(food) || !(eater.level() instanceof ServerLevel level)) return meal.get();
        int count=food.getCount();
        var result=meal.get();
        if (food.getCount()>=count && result==food && !(eater instanceof Player p && p.getAbilities().instabuild))
            return result;
        if (!food.isEmpty()) ConceptRules.clear(food,GRANT);
        if (result!=food && !result.isEmpty() && grant(ConceptRules.data(result))!=null) ConceptRules.clear(result,GRANT);
        if (eater.isAlive() && grant(FollowRules.body(eater,false))==null)
            FollowRules.body(eater,true).put(GRANT,part.copy());
        else ConceptKnifeDispatcher.returnFromMeal(level,eater,sheet(part));
        return result;
    }

    private static BlockState held(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var part=grant(ConceptRules.data(stack));
        return part==null || DeathMeal.canEat(stack) ? null : donor(part);
    }
    private static BlockState contact(Entity entity) {
        if (entity instanceof ItemEntity item) return held(item.getItem());
        if (!(entity instanceof LivingEntity living)) return null;
        var state=donor(grant(FollowRules.body(living,false)));
        if (state==null) state=held(living.getMainHandItem());
        return state!=null ? state : held(living.getOffhandItem());
    }
    // Sample only cells visited by a piston. No tick scan or temporary changes to the floor.
    private static BlockState effective(ServerLevel level,BlockPos pos,BlockState state) {
        if (state.isAir()) return state;
        var data=BlockSurfaces.adhesion(level,pos,state);
        var sticky=donor(grant(data));
        if (sticky!=null) return sticky;
        if (missing(data)) return Blocks.STONE.defaultBlockState();
        Entity best=null;
        for (var entity:level.getEntities((Entity)null,new AABB(pos).expandTowards(0,.25,0))) {
            if (!entity.onGround() || entity.isSpectator() || !entity.isAlive() || !pos.equals(entity.getOnPos())
                    || best!=null && entity.getId()>=best.getId()) continue;
            var next=contact(entity);
            if (next!=null) {
                best=entity;
                sticky=next;
            }
        }
        return sticky==null ? state : sticky;
    }

    // Block events are replayed after the server has already moved the carriers.
    // Only the effective sticky states for this stroke are needed by client prediction.
    public interface Resolved { Stroke above$adhesion(); }
    public static final class Stroke {
        private final Map<BlockPos,BlockState> sampled=new HashMap<>(), overrides=new HashMap<>();
        public BlockState read(Level world,BlockPos base,BlockPos pos,BlockState state) {
            if (world.isClientSide) {
                var pending=client;
                return pending!=null && pending.level.get()==world && pending.base.equals(base)
                        && world.getGameTime()-pending.tick<=4 ? pending.states.getOrDefault(pos,state) : state;
            }
            if (!(world instanceof ServerLevel level) || state.isAir() || !level.getServer().isSameThread()) return state;
            var seen=sampled.get(pos);
            if (seen!=null) return seen;
            var result=effective(level,pos,state);
            sampled.put(pos.immutable(),result);
            if (result!=state) overrides.put(pos.immutable(),result);
            return result;
        }
        public void send(ServerLevel level,BlockPos base) {
            if (overrides.isEmpty()) return;
            var packet=new AdhesionStrokePacket(base,overrides);
            for (var player:level.players()) {
                if (base.distToCenterSqr(player.position())<=65*65) ModNetwork.sendToPlayer(player,packet);
            }
        }
    }
    private record Pending(WeakReference<Level> level,BlockPos base,long tick,Map<BlockPos,BlockState> states) {}
    private static Pending client;
    public static void receive(Level level,BlockPos base,Map<BlockPos,BlockState> states) {
        client=new Pending(new WeakReference<>(level),base,level.getGameTime(),states);
    }
    public static void end(Level level,BlockPos base) {
        if (level.isClientSide && client!=null && base.equals(client.base)) client=null;
    }
}
