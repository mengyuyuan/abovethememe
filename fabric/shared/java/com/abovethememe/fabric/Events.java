package com.abovethememe.fabric;

import com.abovethememe.fabric.Bus.Event;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.*;
import java.util.*;
import java.util.function.Consumer;

/** Payloads shared by both sets of gameplay handlers. Only the entry points adapt to
 * Fabric API or a Minecraft callsite. Events are short lived and never retain a world. */
public final class Events {
    private Events() {}
    public static class TickEvent extends Event {
        public enum Phase { START, END }
        public final Phase phase;
        protected TickEvent(Phase phase) { this.phase=phase; }
        public static final class ClientTickEvent extends TickEvent {
            public ClientTickEvent(Phase phase) { super(phase); }
        }
        public static final class RenderTickEvent extends TickEvent {
            public RenderTickEvent(Phase phase) { super(phase); }
        }
        public static final class LevelTickEvent extends TickEvent {
            public final Level level;
            public LevelTickEvent(Level level,Phase phase) { super(phase); this.level=level; }
            public Level getLevel() { return level; }
        }
        public static final class ServerTickEvent extends TickEvent {
            private final MinecraftServer server;
            public ServerTickEvent(MinecraftServer server,Phase phase) { super(phase); this.server=server; }
            public MinecraftServer getServer() { return server; }
        }
        public static final class PlayerTickEvent extends TickEvent {
            public final Player player;
            public PlayerTickEvent(Player player,Phase phase) { super(phase); this.player=player; }
            public Player getEntity() { return player; }
        }
    }
    public static class ServerEvent extends Event {
        private final MinecraftServer server;
        public ServerEvent(MinecraftServer server) { this.server=server; }
        public MinecraftServer getServer() { return server; }
    }
    public static final class ServerStartedEvent extends ServerEvent { public ServerStartedEvent(MinecraftServer s) { super(s); } }
    public static final class ServerStoppingEvent extends ServerEvent { public ServerStoppingEvent(MinecraftServer s) { super(s); } }
    public static final class ServerStoppedEvent extends ServerEvent { public ServerStoppedEvent(MinecraftServer s) { super(s); } }

    public static class LevelEvent extends Event {
        private final Level level;
        public LevelEvent(Level level) { this.level=level; }
        public LevelAccessor getLevel() { return level; }
        public static final class Load extends LevelEvent { public Load(Level l) { super(l); } }
        public static final class Unload extends LevelEvent { public Unload(Level l) { super(l); } }
        public static final class Save extends LevelEvent { public Save(Level l) { super(l); } }
    }
    public static class ChunkEvent extends Event {
        private final LevelChunk chunk;
        public ChunkEvent(LevelChunk chunk) { this.chunk=chunk; }
        public LevelChunk getChunk() { return chunk; }
        public Level getLevel() { return chunk.getLevel(); }
        public static final class Load extends ChunkEvent { public Load(LevelChunk c) { super(c); } }
        public static final class Unload extends ChunkEvent { public Unload(LevelChunk c) { super(c); } }
    }
    public static class ChunkWatchEvent extends Event {
        private final ServerPlayer player;
        private final ChunkPos pos;
        public ChunkWatchEvent(ServerPlayer p,ChunkPos pos) { player=p; this.pos=pos; }
        public ServerPlayer getPlayer() { return player; }
        public ServerLevel getLevel() { return player.serverLevel(); }
        public ChunkPos getPos() { return pos; }
        public static final class Watch extends ChunkWatchEvent {
            private final LevelChunk chunk;
            public Watch(ServerPlayer p,LevelChunk c) { super(p,c.getPos());chunk=c; }
            public LevelChunk getChunk() { return chunk; }
        }
        public static final class UnWatch extends ChunkWatchEvent { public UnWatch(ServerPlayer p,ChunkPos pos) { super(p,pos); } }
    }
    public static final class ServerChatEvent extends Event {
        private final ServerPlayer player;
        private final String text;
        private Component message;
        public ServerChatEvent(ServerPlayer p,String text,Component message) { player=p; this.text=text; this.message=message; }
        public ServerPlayer getPlayer() { return player; }
        public Component getMessage() { return message; }
        public void setMessage(Component value) { message=value; }
        public String getRawText() { return text; }
    }
    public static final class CommandEvent extends Event {
        private final ParseResults<CommandSourceStack> results;
        public CommandEvent(ParseResults<CommandSourceStack> r) { results=r; }
        public ParseResults<CommandSourceStack> getParseResults() { return results; }
    }
    public static final class RegisterCommandsEvent extends Event {
        private final CommandDispatcher<CommandSourceStack> dispatcher;
        public RegisterCommandsEvent(CommandDispatcher<CommandSourceStack> dispatcher) { this.dispatcher=dispatcher; }
        public CommandDispatcher<CommandSourceStack> getDispatcher() { return dispatcher; }
    }
    public static final class AddReloadListenerEvent extends Event {
        private final Consumer<PreparableReloadListener> add;
        public AddReloadListenerEvent(Consumer<PreparableReloadListener> add) { this.add=add; }
        public void addListener(PreparableReloadListener listener) { add.accept(listener); }
    }
    public static final class TagsUpdatedEvent extends Event {}
    public static final class EntityAttributeCreationEvent extends Event {
        public void put(EntityType<? extends LivingEntity> type,AttributeSupplier attributes) {
            net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(type,attributes);
        }
    }

    public static class EntityEvent extends Event {
        private final Entity entity;
        public EntityEvent(Entity e) { entity=e; }
        public Entity getEntity() { return entity; }
        public Level getLevel() { return entity.level(); }
        public static final class EnteringSection extends EntityEvent {
            private final SectionPos from,to;
            public EnteringSection(Entity e,SectionPos from,SectionPos to) { super(e);this.from=from;this.to=to; }
            public boolean didChunkChange() { return from.x()!=to.x() || from.z()!=to.z(); }
            public SectionPos getNewPos() { return to; }
        }
        public static final class Size extends EntityEvent {
            private EntityDimensions size;
            private float eye;
            public Size(Entity e,EntityDimensions size,float eye) { super(e);this.size=size;this.eye=eye; }
            public EntityDimensions getNewSize() { return size; }
            public float getNewEyeHeight() { return eye; }
            public void setNewEyeHeight(float height) { eye=height; }
            public void setNewSize(EntityDimensions d) { size=d; }
            public void setNewSize(EntityDimensions d,boolean scale) {
                if(scale) eye*=GameAttributes.height(d)/GameAttributes.height(size);
                size=d;
            }
        }
    }
    public static final class EntityJoinLevelEvent extends EntityEvent {
        private final boolean loaded;
        public EntityJoinLevelEvent(Entity e,boolean loaded) { super(e);this.loaded=loaded; }
        public boolean loadedFromDisk() { return loaded; }
    }
    public static final class EntityLeaveLevelEvent extends EntityEvent { public EntityLeaveLevelEvent(Entity e) { super(e); } }
    public static final class EntityMountEvent extends EntityEvent {
        public EntityMountEvent(Entity e) { super(e); }
        public Entity getEntityMounting() { return getEntity(); }
    }
    public static final class EntityMobGriefingEvent extends EntityEvent {
        public EntityMobGriefingEvent(Entity e) { super(e); }
        public void setCanGrief(boolean value) { setResult(value?Result.ALLOW:Result.DENY); }
    }
    public static class EntityTeleportEvent extends EntityEvent {
        private final Vec3 target;
        public EntityTeleportEvent(Entity e,double x,double y,double z) { super(e); target=new Vec3(x,y,z); }
        public Vec3 getTarget() { return target; }
        public double getTargetX() { return target.x; }
        public double getTargetY() { return target.y; }
        public double getTargetZ() { return target.z; }
        public static final class EnderEntity extends EntityTeleportEvent {
            public EnderEntity(LivingEntity e,double x,double y,double z) { super(e,x,y,z); }
        }
        public static final class EnderPearl extends EntityTeleportEvent {
            private final ThrownEnderpearl pearl;
            private float damage=5;
            public EnderPearl(Entity e,ThrownEnderpearl pearl) { super(e,pearl.getX(),pearl.getY(),pearl.getZ());this.pearl=pearl; }
            public ThrownEnderpearl getPearlEntity() { return pearl; }
            public void setAttackDamage(float amount) { damage=amount; }
            public float getAttackDamage() { return damage; }
        }
    }
    public static final class EntityTravelToDimensionEvent extends EntityEvent {
        private final ResourceKey<Level> dimension;
        public EntityTravelToDimensionEvent(Entity e,ResourceKey<Level> dim) { super(e);dimension=dim; }
        public ResourceKey<Level> getDimension() { return dimension; }
    }
    public static final class ProjectileImpactEvent extends EntityEvent {
        public enum ImpactResult { DEFAULT,STOP_AT_CURRENT,STOP_AT_CURRENT_NO_DAMAGE,SKIP_ENTITY }
        private ImpactResult result=ImpactResult.DEFAULT;
        private final HitResult hit;
        public ProjectileImpactEvent(Projectile e,HitResult hit) { super(e);this.hit=hit; }
        public Projectile getProjectile() { return (Projectile)getEntity(); }
        public HitResult getRayTraceResult() { return hit; }
        public ImpactResult getImpactResult() { return result; }
        public void setImpactResult(ImpactResult value) { result=value; }
    }

    public static class LivingEvent extends EntityEvent {
        public LivingEvent(LivingEntity e) { super(e); }
        @Override public LivingEntity getEntity() { return (LivingEntity)super.getEntity(); }
        public static final class LivingTickEvent extends LivingEvent { public LivingTickEvent(LivingEntity e) { super(e); } }
        public static final class LivingJumpEvent extends LivingEvent { public LivingJumpEvent(LivingEntity e) { super(e); } }
    }
    public static class Damage extends LivingEvent {
        private final DamageSource source;
        private float amount;
        public Damage(LivingEntity e,DamageSource source,float amount) { super(e);this.source=source;this.amount=amount; }
        public DamageSource getSource() { return source; }
        public float getAmount() { return amount; }
        public void setAmount(float value) { amount=value; }
        public float getNewDamage() { return amount; }
        public void setNewDamage(float value) { amount=value; }
    }
    public static final class LivingAttackEvent extends Damage {
        public LivingAttackEvent(LivingEntity e,DamageSource s,float v) { super(e,s,v); }
    }
    public static final class LivingHurtEvent extends Damage {
        public LivingHurtEvent(LivingEntity e,DamageSource s,float v) { super(e,s,v); }
    }
    public static final class LivingDamageEvent extends Damage {
        public LivingDamageEvent(LivingEntity e,DamageSource s,float v) { super(e,s,v); }
        public static final class Post extends Damage { public Post(LivingEntity e,DamageSource s,float v) { super(e,s,v); } }
    }
    public static final class LivingDeathEvent extends Damage {
        public LivingDeathEvent(LivingEntity e,DamageSource s) { super(e,s,0); }
    }
    public static final class LivingDropsEvent extends Damage {
        private final Collection<ItemEntity> drops;
        public LivingDropsEvent(LivingEntity e,DamageSource s,Collection<ItemEntity> drops) { super(e,s,0);this.drops=drops; }
        public Collection<ItemEntity> getDrops() { return drops; }
    }
    public static final class LivingExperienceDropEvent extends LivingEvent {
        private int amount;
        public LivingExperienceDropEvent(LivingEntity e,int amount) { super(e);this.amount=amount; }
        public void setDroppedExperience(int value) { amount=value; }
        public int getDroppedExperience() { return amount; }
    }
    public static final class LivingHealEvent extends LivingEvent {
        private final float amount;
        public LivingHealEvent(LivingEntity e,float amount) { super(e);this.amount=amount; }
        public float getAmount() { return amount; }
    }
    public static final class LivingFallEvent extends LivingEvent {
        private float distance,multiplier;
        public LivingFallEvent(LivingEntity e,float distance,float multiplier) { super(e);this.distance=distance;this.multiplier=multiplier; }
        public float getDistance() { return distance; }
        public float getDamageMultiplier() { return multiplier; }
        public void setDistance(float value) { distance=value; }
        public void setDamageMultiplier(float value) { multiplier=value; }
    }
    public static final class LivingKnockBackEvent extends LivingEvent {
        private final float original;
        private float strength;
        public LivingKnockBackEvent(LivingEntity e,double strength) { super(e);this.strength=original=(float)strength; }
        public float getStrength() { return strength; }
        public float getOriginalStrength() { return original; }
        public void setStrength(float value) { strength=value; }
    }
    public static final class LivingChangeTargetEvent extends LivingEvent {
        private LivingEntity target;
        public LivingChangeTargetEvent(Mob e,LivingEntity target) { super(e);this.target=target; }
        public LivingEntity getNewTarget() { return target; }
        public void setNewTarget(LivingEntity value) { target=value; }
        public LivingEntity getNewAboutToBeSetTarget() { return target; }
        public void setNewAboutToBeSetTarget(LivingEntity value) { target=value; }
    }
    public static final class LivingBreatheEvent extends LivingEvent {
        public boolean breathe,refill;
        public int consume=1,amount=4;
        public LivingBreatheEvent(LivingEntity e,boolean breathe) { super(e);this.breathe=breathe;refill=breathe; }
        public int getConsumeAirAmount() { return consume; }
        public void setCanBreathe(boolean b) { breathe=b; }
        public void setCanRefillAir(boolean b) { refill=b; }
        public void setConsumeAirAmount(int n) { consume=n; }
        public void setRefillAirAmount(int n) { amount=n; }
    }
    public static class LivingEntityUseItemEvent extends LivingEvent {
        private final ItemStack item;
        private final int duration;
        protected LivingEntityUseItemEvent(LivingEntity e,ItemStack item,int duration) { super(e);this.item=item;this.duration=duration; }
        public ItemStack getItem() { return item; }
        public int getDuration() { return duration; }
        public static final class Start extends LivingEntityUseItemEvent {
            public Start(LivingEntity e,ItemStack s,int d) { super(e,s,d); }
        }
        public static final class Tick extends LivingEntityUseItemEvent {
            public Tick(LivingEntity e,ItemStack s,int d) { super(e,s,d); }
        }
        public static final class Finish extends LivingEntityUseItemEvent {
            private ItemStack result;
            public Finish(LivingEntity e,ItemStack s,ItemStack result) { super(e,s,0);this.result=result; }
            public ItemStack getResultStack() { return result; }
            public void setResultStack(ItemStack value) { result=value; }
        }
    }
    public static final class LivingEquipmentChangeEvent extends LivingEvent {
        private final EquipmentSlot slot;
        private final ItemStack from,to;
        public LivingEquipmentChangeEvent(LivingEntity e,EquipmentSlot slot,ItemStack a,ItemStack b) {
            super(e);this.slot=slot;from=a;to=b;
        }
        public EquipmentSlot getSlot() { return slot; }
        public ItemStack getFrom() { return from; }
        public ItemStack getTo() { return to; }
    }
    public static class MobEffectEvent extends LivingEvent {
        private final MobEffectInstance effect;
        protected MobEffectEvent(LivingEntity e,MobEffectInstance effect) { super(e);this.effect=effect; }
        public MobEffectInstance getEffectInstance() { return effect; }
        public static final class Added extends MobEffectEvent {
            private final Entity source;
            public Added(LivingEntity e,MobEffectInstance effect,Entity source) { super(e,effect);this.source=source; }
            public Entity getEffectSource() { return source; }
        }
        public static final class Applicable extends MobEffectEvent {
            public Applicable(LivingEntity e,MobEffectInstance effect) { super(e,effect); }
        }
    }

    public static class LivingConversionEvent extends LivingEvent {
        protected LivingConversionEvent(LivingEntity e) { super(e); }
        public static final class Pre extends LivingConversionEvent {
            private final EntityType<?> to;
            public Pre(LivingEntity e,EntityType<?> to) { super(e);this.to=to; }
            public EntityType<?> getOutcome() { return to; }
        }
        public static final class Post extends LivingConversionEvent {
            private final LivingEntity to;
            public Post(LivingEntity e,LivingEntity to) { super(e);this.to=to; }
            public LivingEntity getOutcome() { return to; }
        }
    }
    public static class MobSpawnEvent extends Event {
        private final Mob mob;
        protected MobSpawnEvent(Mob mob) { this.mob=mob; }
        public Mob getEntity() { return mob; }
        public LevelAccessor getLevel() { return mob.level(); }
        public double getX() { return mob.getX(); }
        public double getY() { return mob.getY(); }
        public double getZ() { return mob.getZ(); }
        public static final class AllowDespawn extends MobSpawnEvent { public AllowDespawn(Mob e) { super(e); } }
        public static final class FinalizeSpawn extends MobSpawnEvent {
            private final MobSpawnType reason;
            private boolean prevented;
            public FinalizeSpawn(Mob mob,MobSpawnType reason) { super(mob);this.reason=reason; }
            public MobSpawnType getSpawnType() { return reason; }
            public void setSpawnCancelled(boolean value) { prevented=value; }
            public boolean isSpawnCancelled() { return prevented; }
        }
    }
    public static final class BabyEntitySpawnEvent extends Event {
        private final AgeableMob parent,child;
        public BabyEntitySpawnEvent(AgeableMob parent,AgeableMob child) { this.parent=parent;this.child=child; }
        public AgeableMob getParentA() { return parent; }
        public AgeableMob getChild() { return child; }
    }
    public static final class EnderManAngerEvent extends LivingEvent {
        private final Player player;
        public EnderManAngerEvent(LivingEntity e,Player p) { super(e);player=p; }
        public Player getPlayer() { return player; }
    }

    public static class PlayerEvent extends LivingEvent {
        public PlayerEvent(Player p) { super(p); }
        @Override public Player getEntity() { return (Player)super.getEntity(); }
        public static final class Clone extends PlayerEvent {
            private final Player old;
            private final boolean death;
            public Clone(Player next,Player prev,boolean death) { super(next);old=prev;this.death=death; }
            public Player getOriginal() { return old; }
            public boolean isWasDeath() { return death; }
        }
        public static final class PlayerRespawnEvent extends PlayerEvent {
            private final boolean end;
            public PlayerRespawnEvent(Player p,boolean end) { super(p);this.end=end; }
            public boolean isEndConquered() { return end; }
        }
        public static final class PlayerLoggedInEvent extends PlayerEvent { public PlayerLoggedInEvent(Player p) { super(p); } }
        public static final class PlayerLoggedOutEvent extends PlayerEvent { public PlayerLoggedOutEvent(Player p) { super(p); } }
        public static final class PlayerChangedDimensionEvent extends PlayerEvent { public PlayerChangedDimensionEvent(Player p) { super(p); } }
        public static final class StartTracking extends PlayerEvent {
            private final Entity target;
            public StartTracking(Player p,Entity e) { super(p);target=e; }
            public Entity getTarget() { return target; }
        }
        public static final class BreakSpeed extends PlayerEvent {
            private final BlockPos pos;
            private float speed;
            public BreakSpeed(Player p,BlockPos pos,float speed) { super(p);this.pos=pos;this.speed=speed; }
            public Optional<BlockPos> getPosition() { return Optional.ofNullable(pos); }
            public float getNewSpeed() { return speed; }
            public void setNewSpeed(float v) { speed=v; }
        }
        public static final class ItemCraftedEvent extends PlayerEvent {
            private final ItemStack stack;
            public ItemCraftedEvent(Player p,ItemStack s) { super(p);stack=s; }
            public ItemStack getCrafting() { return stack; }
        }
        public static final class ItemSmeltedEvent extends PlayerEvent {
            private final ItemStack stack;
            public ItemSmeltedEvent(Player p,ItemStack s) { super(p);stack=s; }
            public ItemStack getSmelting() { return stack; }
        }
        public static final class ItemPickupEvent extends PlayerEvent {
            private final ItemStack stack;
            public ItemPickupEvent(Player p,ItemStack s) { super(p);stack=s; }
            public ItemStack getStack() { return stack; }
        }
    }
    public static class PlayerInteractEvent extends PlayerEvent {
        private final InteractionHand hand;
        private InteractionResult result=InteractionResult.PASS;
        protected PlayerInteractEvent(Player p,InteractionHand hand) { super(p);this.hand=hand; }
        public InteractionHand getHand() { return hand; }
        public ItemStack getItemStack() { return getEntity().getItemInHand(hand); }
        public InteractionResult getCancellationResult() { return result; }
        public void setCancellationResult(InteractionResult result) { this.result=result; }
        public static final class RightClickItem extends PlayerInteractEvent {
            public RightClickItem(Player p,InteractionHand h) { super(p,h); }
        }
        public static final class RightClickEmpty extends PlayerInteractEvent {
            public RightClickEmpty(Player p,InteractionHand h) { super(p,h); }
        }
        public static final class LeftClickEmpty extends PlayerInteractEvent {
            public LeftClickEmpty(Player p) { super(p,InteractionHand.MAIN_HAND); }
        }
        public static final class LeftClickBlock extends PlayerInteractEvent {
            public enum Action { START,STOP,ABORT,CLIENT_HOLD }
            private final BlockPos pos;
            private final Action action;
            public LeftClickBlock(Player p,BlockPos pos,Action action) {
                super(p,InteractionHand.MAIN_HAND);this.pos=pos;this.action=action;
            }
            public BlockPos getPos() { return pos; }
            public Action getAction() { return action; }
        }
        public static final class RightClickBlock extends PlayerInteractEvent {
            private final BlockHitResult hit;
            private Result block=Result.DEFAULT,item=Result.DEFAULT;
            public RightClickBlock(Player p,InteractionHand h,BlockHitResult hit) { super(p,h);this.hit=hit; }
            public BlockHitResult getHitVec() { return hit; }
            public BlockPos getPos() { return hit.getBlockPos(); }
            public Direction getFace() { return hit.getDirection(); }
            public Result getUseBlock() { return block; }
            public Result getUseItem() { return item; }
            public void setUseBlock(Result value) { block=value; }
            public void setUseItem(Result value) { item=value; }
        }
        public static final class EntityInteract extends PlayerInteractEvent {
            private final Entity target;
            public EntityInteract(Player p,InteractionHand h,Entity e) { super(p,h);target=e; }
            public Entity getTarget() { return target; }
        }
        public static final class EntityInteractSpecific extends PlayerInteractEvent {
            private final Entity target;
            public EntityInteractSpecific(Player p,InteractionHand h,Entity e) { super(p,h);target=e; }
            public Entity getTarget() { return target; }
        }
    }
    public static final class AttackEntityEvent extends PlayerEvent {
        private final Entity target;
        public AttackEntityEvent(Player p,Entity e) { super(p);target=e; }
        public Entity getTarget() { return target; }
    }
    public static final class ArrowLooseEvent extends PlayerEvent {
        private final ItemStack bow;
        public ArrowLooseEvent(Player p,ItemStack s) { super(p);bow=s; }
        public ItemStack getBow() { return bow; }
    }
    public static final class BonemealEvent extends PlayerEvent {
        private final BlockPos pos;
        public BonemealEvent(Player p,BlockPos pos) { super(p);this.pos=pos; }
        public BlockPos getPos() { return pos; }
    }
    public static final class PlayerSetSpawnEvent extends PlayerEvent {
        private final BlockPos spawn;
        public PlayerSetSpawnEvent(Player p,BlockPos pos) { super(p);spawn=pos; }
        public BlockPos getNewSpawn() { return spawn; }
    }
    public static final class PlayerSleepInBedEvent extends PlayerEvent {
        private Player.BedSleepingProblem problem;
        public PlayerSleepInBedEvent(Player p) { super(p); }
        public void setProblem(Player.BedSleepingProblem value) { problem=value; }
        public void setResult(Player.BedSleepingProblem value) { problem=value; }
        public Player.BedSleepingProblem getProblem() { return problem; }
    }
    public static class PlayerContainerEvent extends PlayerEvent {
        private final AbstractContainerMenu menu;
        public PlayerContainerEvent(Player p,AbstractContainerMenu menu) { super(p);this.menu=menu; }
        public AbstractContainerMenu getContainer() { return menu; }
        public static final class Open extends PlayerContainerEvent { public Open(Player p,AbstractContainerMenu m) { super(p,m); } }
        public static final class Close extends PlayerContainerEvent { public Close(Player p,AbstractContainerMenu m) { super(p,m); } }
    }
    public static final class PlayerDestroyItemEvent extends PlayerEvent {
        private final ItemStack stack;
        public PlayerDestroyItemEvent(Player p,ItemStack stack) { super(p);this.stack=stack; }
        public ItemStack getOriginal() { return stack; }
    }
    public static class PlayerXpEvent extends PlayerEvent {
        protected PlayerXpEvent(Player p) { super(p); }
        public static final class PickupXp extends PlayerXpEvent {
            private final ExperienceOrb orb;
            public PickupXp(Player p,ExperienceOrb orb) { super(p);this.orb=orb; }
            public ExperienceOrb getOrb() { return orb; }
        }
    }
    public static final class EntityItemPickupEvent extends PlayerEvent {
        private final ItemEntity item;
        public EntityItemPickupEvent(Player p,ItemEntity item) { super(p);this.item=item; }
        public ItemEntity getItem() { return item; }
        public ItemEntity getItemEntity() { return item; }
        public Player getPlayer() { return getEntity(); }
        public void setCanPickup(Result value) { setCanceled(value==Result.DENY); }
    }
    public static class ItemEntityPickupEvent {
        public static final class Post extends PlayerEvent {
            private final ItemStack initial,current;
            public Post(Player p,ItemStack old,ItemStack current) { super(p);initial=old;this.current=current; }
            public Player getPlayer() { return getEntity(); }
            public ItemStack getOriginalStack() { return initial; }
            public ItemStack getCurrentStack() { return current; }
        }
    }
    public static final class ItemTossEvent extends EntityEvent {
        private final Player player;
        public ItemTossEvent(Player p,ItemEntity e) { super(e);player=p; }
        public Player getPlayer() { return player; }
        @Override public ItemEntity getEntity() { return (ItemEntity)super.getEntity(); }
    }
    public static final class ItemExpireEvent extends EntityEvent {
        public ItemExpireEvent(ItemEntity e) { super(e); }
        @Override public ItemEntity getEntity() { return (ItemEntity)super.getEntity(); }
    }
    public static final class ItemTooltipEvent extends Event {
        private final Player player;
        private final ItemStack stack;
        private final List<Component> lines;
        public ItemTooltipEvent(Player player,ItemStack stack,List<Component> lines) { this.player=player;this.stack=stack;this.lines=lines; }
        public Player getEntity() { return player; }
        public ItemStack getItemStack() { return stack; }
        public List<Component> getToolTip() { return lines; }
    }
    public static final class FurnaceFuelBurnTimeEvent extends Event {
        private final ItemStack stack;
        private int ticks;
        public FurnaceFuelBurnTimeEvent(ItemStack stack,int ticks) { this.stack=stack;this.ticks=ticks; }
        public ItemStack getItemStack() { return stack; }
        public int getBurnTime() { return ticks; }
        public void setBurnTime(int v) { ticks=v; }
    }
    public static final class AnvilRepairEvent extends PlayerEvent {
        private final ItemStack result;
        public AnvilRepairEvent(Player p,ItemStack stack) { super(p);result=stack; }
        public ItemStack getOutput() { return result; }
    }
    public static final class AnvilUpdateEvent extends Event {
        private final ItemStack left,right;
        private final Player player;
        private final String name;
        public int cost,material;
        public ItemStack output=ItemStack.EMPTY;
        public AnvilUpdateEvent(Player p,ItemStack a,ItemStack b,String name) { player=p;left=a;right=b;this.name=name; }
        public ItemStack getLeft() { return left; }
        public ItemStack getRight() { return right; }
        public String getName() { return name; }
        public Player getPlayer() { return player; }
        public void setCost(int v) { cost=v; }
        public void setMaterialCost(int v) { material=v; }
        public void setOutput(ItemStack v) { output=v; }
    }

    public static class BlockEvent extends Event {
        protected final LevelAccessor level;
        protected final BlockPos pos;
        private final BlockState state;
        protected BlockEvent(LevelAccessor level,BlockPos pos,BlockState state) {
            this.level=level;this.pos=pos.immutable();this.state=state;
        }
        public LevelAccessor getLevel() { return level; }
        public BlockPos getPos() { return pos; }
        public BlockState getState() { return state; }
        public static final class BreakEvent extends BlockEvent {
            private final Player player;
            public BreakEvent(LevelAccessor l,BlockPos pos,BlockState state,Player p) { super(l,pos,state);player=p; }
            public Player getPlayer() { return player; }
        }
        public static class EntityPlaceEvent extends BlockEvent {
            private final Entity entity;
            private final BlockSnapshot snapshot;
            public EntityPlaceEvent(Entity e,BlockSnapshot old,BlockState current) {
                super(old.getLevel(),old.getPos(),current);entity=e;snapshot=old;
            }
            public BlockSnapshot getBlockSnapshot() { return snapshot; }
            public Entity getEntity() { return entity; }
            public BlockState getPlacedBlock() { return getState(); }
        }
        public static final class EntityMultiPlaceEvent extends EntityPlaceEvent {
            private final java.util.List<BlockSnapshot> snapshots;
            public EntityMultiPlaceEvent(Entity e,java.util.List<BlockSnapshot> changes) {
                super(e,changes.get(0),changes.get(0).getCurrentBlock());
                snapshots=java.util.List.copyOf(changes);
            }
            public java.util.List<BlockSnapshot> getReplacedBlockSnapshots() { return snapshots; }
        }
        public static final class NeighborNotifyEvent extends BlockEvent {
            public NeighborNotifyEvent(LevelAccessor l,BlockPos pos) { super(l,pos,l.getBlockState(pos)); }
        }
        public static final class BlockToolModificationEvent extends BlockEvent {
            private final ItemStack stack;
            private final Tools.Action action;
            public BlockToolModificationEvent(LevelAccessor l,BlockPos pos,ItemStack s,Tools.Action a) {
                super(l,pos,l.getBlockState(pos));stack=s;action=a;
            }
            public ItemStack getHeldItemStack() { return stack; }
            public Tools.Action getToolAction() { return action; }
            public Tools.Action getItemAbility() { return action; }
        }
        public static class CropGrowEvent extends BlockEvent {
            protected CropGrowEvent(LevelAccessor l,BlockPos pos) { super(l,pos,l.getBlockState(pos)); }
            public static final class Pre extends CropGrowEvent {
                public Pre(LevelAccessor l,BlockPos pos) { super(l,pos); }
            }
        }
    }
    public static final class SaplingGrowTreeEvent extends BlockEvent {
        public SaplingGrowTreeEvent(LevelAccessor l,BlockPos pos) { super(l,pos,l.getBlockState(pos)); }
    }
    public static class NoteBlockEvent extends BlockEvent {
        public NoteBlockEvent(LevelAccessor l,BlockPos pos) { super(l,pos,l.getBlockState(pos)); }
        public static final class Play extends NoteBlockEvent {
            public Play(LevelAccessor l,BlockPos pos) { super(l,pos); }
            public int getVanillaNoteId() { return getState().getValue(net.minecraft.world.level.block.NoteBlock.NOTE); }
            public net.minecraft.world.level.block.state.properties.NoteBlockInstrument getInstrument() {
                return getState().getValue(net.minecraft.world.level.block.NoteBlock.INSTRUMENT);
            }
        }
    }
    public static class ExplosionEvent extends Event {
        private final Level level;
        private final Explosion blast;
        protected ExplosionEvent(Level l,Explosion blast) { level=l;this.blast=blast; }
        public Level getLevel() { return level; }
        public Explosion getExplosion() { return blast; }
        public static final class Start extends ExplosionEvent { public Start(Level l,Explosion blast) { super(l,blast); } }
        public static final class Detonate extends ExplosionEvent {
            private final List<Entity> targets;
            public Detonate(Level l,Explosion blast,List<Entity> targets) { super(l,blast);this.targets=targets; }
            public List<BlockPos> getAffectedBlocks() { return getExplosion().getToBlow(); }
            public List<Entity> getAffectedEntities() { return targets; }
        }
    }
    public static class PlayLevelSoundEvent extends Event {
        private final Level level;
        private final Holder<SoundEvent> sound;
        private final SoundSource source;
        private final float volume,pitch;
        protected PlayLevelSoundEvent(Level l,Holder<SoundEvent> s,SoundSource source,float v,float p) {
            level=l;sound=s;this.source=source;volume=v;pitch=p;
        }
        public Level getLevel() { return level; }
        public Holder<SoundEvent> getSound() { return sound; }
        public SoundSource getSource() { return source; }
        public float getNewVolume() { return volume; }
        public float getNewPitch() { return pitch; }
        public static final class AtPosition extends PlayLevelSoundEvent {
            private final Vec3 position;
            public AtPosition(Level l,Holder<SoundEvent> s,SoundSource source,float v,float p,Vec3 pos) {
                super(l,s,source,v,p);position=pos;
            }
            public Vec3 getPosition() { return position; }
        }
        public static final class AtEntity extends PlayLevelSoundEvent {
            private final Entity actor;
            public AtEntity(Level l,Holder<SoundEvent> s,SoundSource source,float v,float p,Entity e) {
                super(l,s,source,v,p);actor=e;
            }
            public Entity getEntity() { return actor; }
        }
    }
    public static final class VanillaGameEvent extends Event {
        private final Level level;
        private final Object game;
        private final Vec3 pos;
        private final Entity source;
        public VanillaGameEvent(Level l,Object game,Vec3 pos,Entity source) {
            level=l;this.game=game;this.pos=pos;this.source=source;
        }
        public Level getLevel() { return level; }
        public Object getVanillaEvent() { return game; }
        public Entity getCause() { return source; }
        public Vec3 getEventPosition() { return pos; }
    }
    public static class EntityTickEvent extends EntityEvent {
        public EntityTickEvent(Entity e) { super(e); }
        public static final class Pre extends EntityTickEvent { public Pre(Entity e) { super(e); } }
        public static final class Post extends EntityTickEvent { public Post(Entity e) { super(e); } }
    }
    public static final class ArmorHurtEvent extends LivingEvent {
        public static class Armor {
            public final ItemStack armorItemStack;
            public float damage;
            private Armor(ItemStack stack,float value) { armorItemStack=stack;damage=value; }
        }
        private final Map<EquipmentSlot,Armor> armor=new EnumMap<>(EquipmentSlot.class);
        public ArmorHurtEvent(LivingEntity e,EquipmentSlot slot,ItemStack stack,float damage) {
            super(e);armor.put(slot,new Armor(stack,damage));
        }
        public Map<EquipmentSlot,Armor> getArmorMap() { return armor; }
        public void setNewDamage(EquipmentSlot slot,float value) { armor.get(slot).damage=value; }
    }
}
