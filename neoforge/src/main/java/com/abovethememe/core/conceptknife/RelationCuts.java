package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.RelationBook.Edge;
import com.abovethememe.mixin.RelationHookAccess;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import org.joml.Vector3f;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.RelationBook.*;

/** A relation has a fixed end and a replaceable end. All identity and
 * permission decisions are made on the server, including at reattachment. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class RelationCuts implements RuleLayer {
    private static final String PET="pet", SPAWN="spawn", LINE="line";
    private static final String COMPANION="abovethememe:bond_owner";
    private static final String STAY="abovethememe:bond_stay";
    private static final String ATTRACTION="abovethememe:xp_destination";
    private static final String PULLED="abovethememe:xp_redirect_until";

    @Override public String prefix() { return "relation:"; }

    static void tell(ServerPlayer actor,String message) {
        ConceptSight.tell(actor, Component.literal(message).withStyle(ChatFormatting.AQUA),true);
    }

    private static String name(String type) {
        return switch (type) {
            case PET -> "驯服 · 主人与伙伴";
            case SPAWN -> "重生 · 玩家与落点";
            case PAIR -> "并箱 · 左右两半";
            case MAGNET -> "吸引 · 经验球与玩家";
            case LINE -> "钓线 · 鱼竿与浮漂";
            case SHOT -> "归属 · 投射物与发射者";
            default -> PairRelations.name(type);
        };
    }

    private static String hint(String type) {
        return switch (type) {
            case PET -> "右键未驯服的动物。普通动物会跟随，空手潜行右键让它停下或继续。";
            case SPAWN -> "右键生物改为跟随它重生。对空气使用可恢复原床。";
            case PAIR -> "保留两箱，右键另一只单箱或生物。空手打开。贴回原副箱可复原。";
            case MAGNET -> "背包中右键单件物品。手持或丢出吸引 12 格经验球，贴空气恢复自己。";
            case LINE -> "副手拿钓竿，右键生物或玩家，收竿时实际拉动对方。";
            case SHOT -> "30 秒内右键新主人，或对空气归还自己。超时自动还原。";
            default -> PairRelations.hint(type);
        };
    }

    static boolean allowed(ServerPlayer actor, LivingEntity target) {
        if (actor==target) return true;
        if (target.level()!=actor.level() || target.distanceToSqr(actor)>144
                || !actor.serverLevel().mayInteract(actor,target.blockPosition())
                || !ConceptKnifeDispatcher.canConceptKnifeCut(actor,target)) return false;
        if (target instanceof OwnableEntity pet && pet.getOwnerUUID()!=null && !pet.getOwnerUUID().equals(actor.getUUID()))
            return false;
        CompoundTag tag=target.getPersistentData();
        if (tag.hasUUID(COMPANION) && !actor.getUUID().equals(tag.getUUID(COMPANION))) return false;
        String ally=NativeMobMechanicEngine.TAG_ALLIED_OWNER;
        return !tag.hasUUID(ally) || actor.getUUID().equals(tag.getUUID(ally));
    }

    @Override
    public void list(Focus f, List<TraitEntry> entries) {
        ServerPlayer p=f.actor();
        RelationBook book=RelationBook.get(f.level());
        UUID owner=p.getUUID();
        PairRelations.list(this,f,book,entries);
        if (f.self()) {
            Edge xp=book.current(owner,MAGNET);
            if (xp==null) row(entries,MAGNET,"[关系] "+name(MAGNET),hint(MAGNET));
            if (book.current(owner,SPAWN)==null && canSeverSpawn(p))
                row(entries,SPAWN,"[关系] "+name(SPAWN),"只切下你与重生点的联系，床仍可使用。"+hint(SPAWN));
            if (p.fishing!=null && p.fishing.isAlive() && p.fishing.getPlayerOwner()==p && book.current(owner,LINE)==null)
                row(entries,"line:"+p.fishing.getId(),"[关系] "+name(LINE),hint(LINE));
            String shot=RelationShots.key(p,book);
            if (shot!=null) row(entries,shot,"[关系] "+name(SHOT)+(shot.equals(SHOT)?" · 下一发":" · 在途"),
                    (shot.equals(SHOT)?"30 秒内射出箭、雪球或火球。":"切断最近一发自己的投射物。")+hint(SHOT));
            for (String kind : List.of(PET,SPAWN,MAGNET,LINE)) {
                Edge edge=book.current(owner,kind);
                if (edge!=null) row(entries,recallKey(edge),"[关系] "+(edge.live()?"切回":"补回")+" · "+name(kind),
                        "换发一次性关系纸，旧纸或旧载体失效。"+hint(kind));
            }
        } else if (f.item()) {
            Edge edge=magnet(book,f.stack());
            if (edge!=null && edge.owner().equals(owner))
                row(entries,recallKey(edge),"[关系] 切回 · "+name(MAGNET),hint(MAGNET));
        } else if (f.block() || f.target() instanceof Mob) {
            if (f.target() instanceof Mob mob && !allowed(p,mob)) return;
            if (f.target() instanceof Mob mob && bonded(p,mob) && book.current(owner,PET)==null)
                row(entries,PET,"[关系] "+name(PET),"原伙伴解除驯服。"+hint(PET));
            String chest=RelationChests.key(f,book);
            if (chest!=null) row(entries,chest,"[关系] "+name(PAIR),
                    "被点击的一半固定，另一端可转接。"+hint(PAIR));
        }
    }

    private static String recallKey(Edge edge) { return "recall:"+edge.kind()+":"+edge.id(); }

    @Override
    public ItemStack cut(Focus f,String key) {
        ServerPlayer p=f.actor();
        RelationBook book=RelationBook.get(f.level());
        Edge edge=null;
        if (f.target() instanceof LivingEntity living && !allowed(p,living)) return ItemStack.EMPTY;
        if (key.startsWith("recall:")) {
            for (String kind : List.of(PET,SPAWN,MAGNET,LINE)) {
                Edge old=book.current(p.getUUID(),kind);
                if (old==null || !key.equals(recallKey(old))) continue;
                if (!f.self()) {
                    if (!f.item() || !kind.equals(MAGNET) || magnet(book,f.stack())!=old) return ItemStack.EMPTY;
                    StackData.removeTagKey(f.stack(), ATTRACTION);
                }
                CompoundTag data=old.data().copy();
                data.remove("Live");
                edge=book.issue(p.getUUID(),kind,data);
                break;
            }
        } else if (key.equals(PAIR) || key.startsWith("chest:")) {
            edge=RelationChests.cut(f,book,key);
        } else if (f.self() && (key.equals(SHOT) || key.startsWith("shot:"))) {
            edge=RelationShots.cut(p,book,key);
        } else if (f.self() && key.equals(SPAWN) && book.current(p.getUUID(),SPAWN)==null) {
            edge=severSpawn(p,book);
        } else if (f.self() && key.equals(MAGNET) && book.current(p.getUUID(),MAGNET)==null) {
            edge=book.issue(p.getUUID(),MAGNET,new CompoundTag());
        } else if (key.equals(PET) && f.target() instanceof Mob mob && bonded(p,mob)
                && book.current(p.getUUID(),PET)==null) {
            release(mob);
            CompoundTag data=new CompoundTag();
            data.putUUID("From",mob.getUUID());
            edge=book.issue(p.getUUID(),PET,data);
        } else if (f.self() && p.fishing!=null && key.equals("line:"+p.fishing.getId())
                && p.fishing.isAlive() && p.fishing.getPlayerOwner()==p && book.current(p.getUUID(),LINE)==null) {
            CompoundTag data=new CompoundTag();
            data.putUUID("From",p.fishing.getUUID());
            p.fishing.discard();
            edge=book.issue(p.getUUID(),LINE,data);
        } else {
            edge=PairRelations.cut(f,book,key);
        }
        if (edge==null) return ItemStack.EMPTY;
        boolean paired=!PairRelations.name(edge.kind()).isEmpty();
        String title=paired ? PairRelations.label(edge) : name(edge.kind());
        String help=hint(edge.kind())+(paired ? " 对空使用可撤销。" : "");
        ItemStack sheet=paper(edge.kind(),"关系 · "+title,help);
        StackData.getOrCreateTag(sheet).putUUID(STAMP,edge.id());
        thread(f,true);
        return sheet;
    }

    @Override
    public boolean apply(Focus f,ItemStack sheet,String key) {
        ServerPlayer p=f.actor();
        RelationBook book=RelationBook.get(f.level());
        Edge edge=book.stamped(StackData.getTag(sheet));
        if (sheet.getCount()!=1 || edge==null || edge.live() || !edge.signed(p.getUUID(),key)) {
            tell(p,"联系已失效或属于另一位玩家。");
            return false;
        }
        if (f.target() instanceof LivingEntity target && !allowed(p,target)) {
            tell(p,"目标受保护。");
            return false;
        }
        boolean bound=switch (key) {
            case PET -> f.target() instanceof Mob mob && adopt(p,mob);
            case SPAWN -> bindSpawn(f,edge);
            case LINE -> f.target() instanceof LivingEntity target && hook(p,target);
            case MAGNET -> bindMagnet(f,book,edge);
            case PAIR -> RelationChests.connect(f,book,edge);
            case SHOT -> f.target() instanceof LivingEntity target && RelationShots.bind(p,edge,target);
            default -> PairRelations.bind(f,book,edge);
        };
        if (!bound) {
            tell(p,"无法接线。"+hint(key));
            return false;
        }
        if (!key.equals(PAIR) && !edge.live()) book.retire(edge);
        thread(f,false);
        return true;
    }

    private static void thread(Focus f,boolean cut) {
        if (!f.block() && !(f.target() instanceof Mob || f.target() instanceof Player && !f.self())) return;
        Vec3 start=f.actor().getEyePosition().add(0,-.28,0);
        Vec3 end=f.block()?Vec3.atCenterOf(f.pos()):f.target().getBoundingBox().getCenter();
        Vec3 delta=end.subtract(start);
        var color=new DustParticleOptions(cut?new Vector3f(1f,.26f,.14f):new Vector3f(.25f,.94f,1f),.75f);
        int count=Math.min(42,(int)(delta.length()*7)+4);
        for (int i=0;i<=count;i++) {
            double t=(double)i/count;
            if (cut && t>.4 && t<.6) continue;
            Vec3 at=start.add(delta.scale(t)).add(0,-.16*Math.sin(Math.PI*t),0);
            ConceptSight.particles(f.level(), color,at.x,at.y,at.z,1,.004,.004,.004,.01);
        }
    }

    private static boolean bonded(ServerPlayer actor,Mob mob) {
        if (mob.isVehicle() || mob.isPassenger()) return false;
        if (mob instanceof TamableAnimal pet) return pet.isTame() && actor.getUUID().equals(pet.getOwnerUUID());
        if (mob instanceof AbstractHorse horse) return horse.isTamed() && actor.getUUID().equals(horse.getOwnerUUID());
        return mob.getPersistentData().hasUUID(COMPANION) && actor.getUUID().equals(mob.getPersistentData().getUUID(COMPANION));
    }

    private static void release(Mob mob) {
        mob.getNavigation().stop();
        mob.setTarget(null);
        if (mob instanceof TamableAnimal pet) {
            pet.setOrderedToSit(false);
            pet.setInSittingPose(false);
            pet.setOwnerUUID(null);
            pet.setTame(false,true);
            pet.setHealth(Math.min(pet.getHealth(),pet.getMaxHealth()));
        } else if (mob instanceof AbstractHorse horse) {
            horse.setOwnerUUID(null);
            horse.setTamed(false);
        } else {
            mob.getPersistentData().remove(COMPANION);
            mob.getPersistentData().remove(STAY);
        }
    }

    private static boolean adopt(ServerPlayer owner,Mob mob) {
        if (!(mob instanceof Animal animal) || mob.isVehicle() || mob.isPassenger()
                || mob.getPersistentData().hasUUID(COMPANION)
                || mob instanceof OwnableEntity pet && pet.getOwnerUUID()!=null
                || mob instanceof TamableAnimal t && t.isTame()
                || mob instanceof AbstractHorse h && h.isTamed()
                || EventHooks.onAnimalTame(animal,owner)) return false;
        if (mob instanceof TamableAnimal pet) {
            float health=pet.getHealth();
            pet.tame(owner);
            pet.setHealth(Math.min(health,pet.getMaxHealth()));
            pet.setOrderedToSit(false);
            pet.setInSittingPose(false);
        } else if (mob instanceof AbstractHorse horse) {
            if (!horse.tameWithName(owner)) return false;
        } else {
            mob.getPersistentData().putUUID(COMPANION,owner.getUUID());
            mob.setPersistenceRequired();
        }
        mob.setTarget(null);
        mob.getNavigation().stop();
        owner.serverLevel().broadcastEntityEvent(mob,(byte)7);
        return true;
    }

    @SubscribeEvent
    public static void protect(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget()==null) return;
        if (PairRelations.severed(event.getEntity(),event.getNewAboutToBeSetTarget())) { event.setCanceled(true); return; }
        var tag=event.getEntity().getPersistentData();
        if (tag.hasUUID(COMPANION) && event.getNewAboutToBeSetTarget().getUUID().equals(tag.getUUID(COMPANION))) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void follow(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity living)) return;
        FollowMotion.living(living);
        if (!(Port.living(event) instanceof Animal animal) || !(animal.level() instanceof ServerLevel level)) return;
        CompoundTag tag=animal.getPersistentData();
        if (!tag.hasUUID(COMPANION) || !animal.isAlive() || animal.isPassenger() || animal.isLeashed()) return;
        if (tag.getBoolean(STAY)) {
            if (!animal.getNavigation().isDone()) animal.getNavigation().stop();
            return;
        }
        if (animal.tickCount%10!=0) return;
        Player owner=level.getPlayerByUUID(tag.getUUID(COMPANION));
        if (owner!=null && owner.isAlive() && !owner.isSpectator() && animal.distanceToSqr(owner)>16)
            animal.getNavigation().moveTo(owner,1.12);
    }

    private static boolean canSeverSpawn(ServerPlayer p) {
        var cap=SeveredCapabilityProvider.get(p).orElse(null);
        return cap!=null && (cap.getRespawnAnchorEntityUuid()!=null || p.getRespawnPosition()!=null && !p.isRespawnForced());
    }

    private static Edge severSpawn(ServerPlayer p,RelationBook book) {
        if (!canSeverSpawn(p)) return null;
        var cap=SeveredCapabilityProvider.get(p).orElseThrow();
        CompoundTag data=new CompoundTag();
        if (cap.getRespawnAnchorEntityUuid()!=null) {
            data.putUUID("From",cap.getRespawnAnchorEntityUuid());
            cap.setRespawnAnchorEntityUuid(null);
            cap.setRespawnAnchorDim("");
            SeveredCapabilityProvider.syncToPersistentData(p,cap);
            ConceptKnifeDispatcher.syncSever(p);
        } else {
            BlockPos pos=p.getRespawnPosition();
            ServerLevel source=p.getServer().getLevel(p.getRespawnDimension());
            if (source==null || pos==null || !bed(source,pos)) return null;
            data.putLong("Bed",pos.asLong());
            data.putString("Dim",source.dimension().location().toString());
            data.putFloat("Angle",p.getRespawnAngle());
            p.setRespawnPosition(source.dimension(),null,0,false,false);
            if (p.getRespawnPosition()!=null) return null;
        }
        return book.issue(p.getUUID(),SPAWN,data);
    }

    private static boolean bed(ServerLevel level,BlockPos pos) {
        var block=level.getBlockState(pos).getBlock();
        return block instanceof BedBlock || block instanceof RespawnAnchorBlock;
    }

    private static boolean bindSpawn(Focus f,Edge edge) {
        ServerPlayer p=f.actor();
        var cap=SeveredCapabilityProvider.get(p).orElse(null);
        if (cap==null || cap.getRespawnAnchorEntityUuid()!=null) return false;
        if (f.self() && edge.data().contains("Bed")) {
            var dim=WorldConceptSavedData.resolveDimKey(edge.data().getString("Dim"));
            ServerLevel level=dim==null?null:p.getServer().getLevel(dim);
            var pos=BlockPos.of(edge.data().getLong("Bed"));
            if (level==null || p.getRespawnPosition()!=null || !bed(level,pos)
                    || BlockMechanicManager.hasFlag(level,pos,BlockMechanicManager.BLOCK_RESPAWN_ANCHOR)) return false;
            p.setRespawnPosition(dim,pos,edge.data().getFloat("Angle"),false,true);
            return pos.equals(p.getRespawnPosition()) && dim.equals(p.getRespawnDimension());
        }
        Entity end=f.target();
        if (f.self() && edge.data().hasUUID("From")) end=f.level().getEntity(edge.data().getUUID("From"));
        if (!(end instanceof LivingEntity living) || end==p || !allowed(p,living)) return false;
        cap.setRespawnAnchorEntityUuid(end.getUUID());
        cap.setRespawnAnchorDim(f.level().dimension().location().toString());
        cap.setRespawnAnchorLastPos(end.getX(),end.getY()+.15,end.getZ());
        SeveredCapabilityProvider.syncToPersistentData(p,cap);
        ConceptKnifeDispatcher.syncSever(p);
        tell(p,"重生已连接到「"+end.getName().getString()+"」。");
        return true;
    }

    private static boolean hook(ServerPlayer p,LivingEntity end) {
        if (end==p || p.fishing!=null || !p.hasLineOfSight(end)
                || !p.getOffhandItem().canPerformAction(ItemAbilities.FISHING_ROD_CAST)
                && !p.getMainHandItem().canPerformAction(ItemAbilities.FISHING_ROD_CAST)) return false;
        var hook=new FishingHook(p,p.serverLevel(),0,0);
        hook.setPos(end.getX(),end.getY()+end.getBbHeight()*.8,end.getZ());
        hook.setDeltaMovement(Vec3.ZERO);
        ((RelationHookAccess)hook).abovethememe$connectHook(end);
        if (hook.getHookedIn()==end && p.serverLevel().addFreshEntity(hook)) return true;
        hook.discard();
        if (p.fishing==hook) p.fishing=null;
        return false;
    }

    static Edge magnet(RelationBook book,ItemStack item) {
        if (!StackData.hasTag(item) || item.getCount()!=1) return null;
        Edge edge=book.stamped(StackData.getTag(item).getCompound(ATTRACTION));
        return edge!=null && edge.live() && edge.kind().equals(MAGNET) ? edge : null;
    }

    private static boolean bindMagnet(Focus f,RelationBook book,Edge edge) {
        if (f.self()) return true;
        if (!f.item() || f.stack().getCount()!=1 || ConceptRules.special(f.stack()) || magnet(book,f.stack())!=null) return false;
        edge.data().putBoolean("Live",true);
        book.setDirty();
        CompoundTag tag=new CompoundTag();
        tag.putUUID(STAMP,edge.id());
        StackData.getOrCreateTag(f.stack()).put(ATTRACTION,tag);
        tell(f.actor(),switch(DirectionRules.sign(edge.data())) {
            case 0 -> "经验球关系缺少方向。贴回方向纸即可生效。";
            case -1 -> "手持或丢出此物即可排斥经验球。按 X 可收回。";
            default -> "手持或丢出此物即可吸引经验球。按 X 可收回。";
        });
        return true;
    }

    public static Player orbTarget(ExperienceOrb orb,Player current) {
        if (!(orb.level() instanceof ServerLevel level)) return current;
        var magnets=RelationBook.get(level).forKind(MAGNET);
        if (magnets.isEmpty()) return current;
        if (orb.getPersistentData().getLong(PULLED)>level.getGameTime()) return null;
        if (current==null || !magnets.containsKey(current.getUUID())) return current;
        return level.getNearestPlayer(orb.getX(),orb.getY(),orb.getZ(),8,
                player->player!=null && player.isAlive() && !player.isSpectator() && !magnets.containsKey(player.getUUID()));
    }

    public static void attract(Entity center,ItemStack item) {
        if (!StackData.hasTag(item) || !StackData.getTag(item).contains(ATTRACTION) || !(center.level() instanceof ServerLevel level)) return;
        var edge=magnet(RelationBook.get(level),item);
        if (edge==null) return;
        int sign=DirectionRules.sign(edge.data());
        if (sign==0) return;
        Vec3 point=center.position().add(0,center.getBbHeight()*.45,0);
        for (ExperienceOrb orb : level.getEntitiesOfClass(ExperienceOrb.class,center.getBoundingBox().inflate(12),Entity::isAlive)) {
            Vec3 delta=point.subtract(orb.position());
            if (delta.lengthSqr()>144) continue;
            orb.getPersistentData().putLong(PULLED,level.getGameTime()+2);
            orb.setDeltaMovement(delta.normalize().scale(sign*Math.min(.52,delta.length())));
        }
    }

    @SubscribeEvent
    public static void held(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.isSpectator()) return;
        attract(p,p.getMainHandItem());
        attract(p,p.getOffhandItem());
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void onBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand()!=InteractionHand.MAIN_HAND || !event.getItemStack().isEmpty()
                || event.getUseBlock()==net.neoforged.neoforge.common.util.TriState.FALSE || !(event.getEntity() instanceof ServerPlayer p)) return;
        if (RelationChests.open(p,event.getPos(),null)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void onMob(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand()!=InteractionHand.MAIN_HAND || !event.getItemStack().isEmpty()
                || !(event.getEntity() instanceof ServerPlayer p) || !(event.getTarget() instanceof Mob mob)
                || !allowed(p,mob)) return;
        CompoundTag tag=mob.getPersistentData();
        if (p.isShiftKeyDown() && tag.hasUUID(COMPANION) && p.getUUID().equals(tag.getUUID(COMPANION))) {
            boolean stay=!tag.getBoolean(STAY);
            tag.putBoolean(STAY,stay);
            mob.getNavigation().stop();
            tell(p,stay?"伙伴会在这里等你。":"伙伴将继续跟随。");
        } else if (!RelationChests.open(p,mob.blockPosition(),mob)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    static Vec3 seatPosition(Entity vehicle,LivingEntity rider) {
        return vehicle.getPassengerRidingPosition(rider).subtract(rider.getVehicleAttachmentPoint(vehicle));
    }

    @SubscribeEvent
    public static void tickPairs(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        PairRelations.tick(event.getServer());
    }

    @SubscribeEvent
    public static void logoutPairs(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) PairRelations.leave(p);
    }

    @SubscribeEvent
    public static void dimensionPairs(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) PairRelations.leave(p);
    }

    // Vehicles have no LivingEntity path through the paper item.
    private static boolean vehicle(PlayerInteractEvent event, Entity target) {
        var stack=event.getItemStack();
        if (!SeatTransfer.vehicle(target) || !ConceptRules.special(stack)
                || !ConceptRules.key(stack).equals("relation:seat")) return false;
        if (event.getEntity() instanceof ServerPlayer p)
            ConceptRules.apply(new Focus(p,com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_ENTITY,
                    target,BlockPos.ZERO,ItemStack.EMPTY),stack);
        return true;
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void seatAt(PlayerInteractEvent.EntityInteractSpecific event) {
        if (vehicle(event,event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void seatOn(PlayerInteractEvent.EntityInteract event) {
        if (vehicle(event,event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
}
