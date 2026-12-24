package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.DawnBook;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.List;
import java.util.UUID;

/** For events shorter than a GUI round trip, arm a single cut in advance. The paper is
 * a revocable handle. Entity, inventory, destination and execution state stay on the server. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class ProcessCuts implements RuleLayer {
    private static final String STATE="abovethememe:held_process";
    @Override public String prefix() { return "process:"; }

    @Override public void list(Focus f,List<TraitEntry> rows) {
        CakeBreath.list(this,f,rows);
        if (f.target() instanceof ServerPlayer player && PlayerProcesses.remaining(player)>0)
            row(rows,"rain","[已嫁接] 随身雨 · "+((long)PlayerProcesses.remaining(player)+19)/20+" 秒",PlayerProcesses.RAIN_HINT);
        if (f.item() && DeathMeal.has(f.stack())) {
            row(rows,DeathMeal.KEY,"[过程] 取回死亡 · 最后一息","取走后可以正常食用。也可以把死亡转接到另一份食物。");
        } else if (f.world()) {
            if (f.level().getServer().overworld().isRaining())
                row(rows,"rain","[过程] 带走这场雨","收起主世界这场雨的剩余时间。对方块使用，在当地继续下雨，下界也有效。");
        } else if (f.block()) {
            var field=ProcessFields.get(f.level()).find(f.pos());
            if (field!=null && f.actor().getUUID().equals(field.getUUID("owner"))) {
                if ("rain".equals(field.getString("kind")))
                    row(rows,"rain","[过程] 收回余雨 · "+(field.getInt("time")+19)/20+" 秒","保留剩余时间，可换地点续下。");
                return;
            }
            var state=f.level().getBlockState(f.pos());
            if (state.getBlock() instanceof SaplingBlock && state.getValue(SaplingBlock.STAGE)==1)
                row(rows,"growth","[过程] 树苗 · 即将成树","取走已积累的生长。贴建筑顶部，消耗背包同种方块，向上续长四层。");
        } else if (f.target() instanceof LivingEntity target && (target==f.actor() || target instanceof Mob)) {
            var state=target.getPersistentData().getCompound(STATE);
            if (valid(state)) {
                if (target==f.actor() || f.actor().getUUID().equals(state.getUUID("owner")))
                    row(rows,"recover",(state.getBoolean("graft")?"[已嫁接] ":"[过程] ")+title(state.getString("kind"))+(state.getBoolean("held")?" · 已截住":" · 等待触发"),
                            "重新提取接续纸，旧纸失效。持纸右键可继续，尚未触发则取消预切。");
                return;
            }
            if (LandingWindow.available(f.actor(),target))
                row(rows,LandingWindow.key(target),"[过程] 截住这一次落地","只对眼前这次下落生效。触地后旧选择作废。用纸继续。");
            else if (!LandingWindow.protectedFromCut(target) && !LandingWindow.descending(target))
                row(rows,"landing","[过程] 预切下一次落地","在触地前悬停。用纸继续，玩家也可潜行退出。");
            row(rows,"arrival","[过程] 截住抵达","预切下一次传送。传送前停下，对原目标用纸继续，潜行用纸取消。");
            if (target instanceof Mob) row(rows,"death","[过程] 封存死亡","下一次致死时停在最后一息。用纸继续死亡，或转给一份食物、饲料或已放下的蛋糕。");
        }
    }

    private static boolean valid(CompoundTag state) {
        if (!state.hasUUID("id") || !state.hasUUID("owner")) return false;
        String kind=state.getString("kind");
        if (!"landing".equals(kind) && !"arrival".equals(kind) && !"death".equals(kind)) return false;
        if (!state.getBoolean("held")) return true;
        if ("death".equals(kind)) return true;
        return !state.getString("dim").isEmpty() && state.contains("x",net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)
                && state.contains("y",net.minecraft.nbt.Tag.TAG_ANY_NUMERIC) && state.contains("z",net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)
                && Double.isFinite(state.getDouble("x")) && Double.isFinite(state.getDouble("y"))
                && Double.isFinite(state.getDouble("z"));
    }

    private static String title(String kind) {
        return switch(kind) {
            case "death" -> "最后一息";
            case "arrival" -> "尚未抵达";
            default -> "差一点落地";
        };
    }

    @Override public ItemStack cut(Focus f,String key) {
        if (key.startsWith("cake/") || key.startsWith("return_cake/")) return CakeBreath.cut(f,key);
        if (DeathMeal.KEY.equals(key) && f.item()) return DeathMeal.sever(f.level(),f.stack());
        if ("rain".equals(key)) {
            if (f.target() instanceof ServerPlayer player) return PlayerProcesses.takeRain(f.actor(),player);
            int ticks;
            boolean thunder;
            CompoundTag from=null;
            if (f.block()) {
                var data=ProcessFields.get(f.level());
                var field=data.find(f.pos());
                if (field==null || !"rain".equals(field.getString("kind"))
                        || !f.actor().getUUID().equals(field.getUUID("owner"))) return ItemStack.EMPTY;
                ticks=field.getInt("time");
                thunder=field.getBoolean("thunder");
                from=field;
                data.remove(field);
            } else {
                if (!f.world() || !WorldConceptHandler.canModifyWorldGameRule(f.level(),f.actor())) return ItemStack.EMPTY;
                var world=f.level().getServer().overworld();
                if (!world.isRaining() || !(world.getLevelData() instanceof ServerLevelData data)) return ItemStack.EMPTY;
                ticks=Math.max(1,data.getRainTime());
                thunder=world.isThundering();
                world.setWeatherParameters(12000,0,false,false);
                world.setRainLevel(0);
                world.setThunderLevel(0);
                world.updateSkyBrightness();
            }
            var sheet=paper("rain","余雨 · "+((long)ticks+19)/20+" 秒",PlayerProcesses.RAIN_HINT);
            StackData.getOrCreateTag(sheet).putInt("time",ticks);
            StackData.getOrCreateTag(sheet).putBoolean("thunder",thunder);
            if (from!=null) BladeRules.transferEdge(f.actor(),from,StackData.getTag(sheet),false);
            return sheet;
        }
        if ("growth".equals(key) && f.block()) {
            var state=f.level().getBlockState(f.pos());
            if (state.getBlock() instanceof SaplingBlock && state.getValue(SaplingBlock.STAGE)==1
                    && f.level().setBlock(f.pos(),state.setValue(SaplingBlock.STAGE,0),3))
                return PlayerProcesses.growthPaper();
            return ItemStack.EMPTY;
        }
        if (!(f.target() instanceof LivingEntity target) || target!=f.actor() && !(target instanceof Mob)
                || target instanceof OwnableEntity pet && pet.getOwnerUUID()!=null
                && !pet.getOwnerUUID().equals(f.actor().getUUID())) return ItemStack.EMPTY;
        if (DawnBook.held(target)) return ItemStack.EMPTY;
        var state=target.getPersistentData().getCompound(STATE);
        if ("recover".equals(key)) {
            if (!valid(state) || target!=f.actor() && !f.actor().getUUID().equals(state.getUUID("owner"))) return ItemStack.EMPTY;
            key=state.getString("kind");
            // A reissued continuation replaces the current owner's copy if it is still in their pack.
            var inventory=f.actor().getInventory();
            for (int i=0;i<inventory.getContainerSize();i++) {
                var old=inventory.getItem(i);
                if (ConceptRules.special(old) && ("process:"+key).equals(ConceptRules.key(old))
                        && StackData.getTag(old).hasUUID("id") && state.getUUID("id").equals(StackData.getTag(old).getUUID("id")))
                    inventory.removeItem(i,1);
            }
        } else {
            if (!valid(state)) state=new CompoundTag();
            if (key.startsWith("fall/")) {
                if (state.hasUUID("id") || !LandingWindow.take(f.actor(),target,key)) return ItemStack.EMPTY;
                state.putBoolean("CurrentFall",true);
                state.putString("dim",target.level().dimension().location().toString());
                key="landing";
            }
            if ("landing".equals(key) && LandingWindow.protectedFromCut(target)) return ItemStack.EMPTY;
            if (state.hasUUID("id") || !("arrival".equals(key) || "landing".equals(key)
                    || "death".equals(key) && target instanceof Mob)) return ItemStack.EMPTY;
            state.putString("kind",key);
            state.putUUID("owner",f.actor().getUUID());
        }
        UUID id=UUID.randomUUID();
        state.putUUID("id",id);
        target.getPersistentData().put(STATE,state);
        if (state.getBoolean("CurrentFall") && !state.getBoolean("held")) {
            var here=LandingWindow.ledge(target);
            if (here!=null) {
                hold(target,state,here);
                if (target instanceof Mob) {
                    target.setPos(here);
                    target.setDeltaMovement(Vec3.ZERO);
                    target.fallDistance=0;
                    target.hurtMarked=true;
                }
            }
        }
        return continuation(target,key,id);
    }

    private ItemStack continuation(LivingEntity target,String key,UUID id) {
        String hint="death".equals(key) ? target instanceof Player
                ? "下次致死保留一点生命，触发一次。用纸可提前解除。"
                : "截住死亡后可转给食物、饲料或蛋糕。右键原生物继续死亡。贴给玩家可抵挡一次致死。"
                : "右键原目标继续或取消，潜行可放弃传送。贴给玩家则预切他的下一次。";
        if (target instanceof Mob) hint+=" 尚未触发时，对空右键转给自己。";
        var sheet=paper(key,title(key)+" · "+target.getName().getString(),hint);
        StackData.getOrCreateTag(sheet).putUUID("id",id);
        StackData.getOrCreateTag(sheet).putUUID("subject",target.getUUID());
        return sheet;
    }

    // Move a captured event into the existing single-use ledger before it can join a chain.
    static ItemStack releaseDeath(ServerPlayer actor,CompoundTag paper) {
        if (!paper.hasUUID("subject") || !paper.hasUUID("id")) return ItemStack.EMPTY;
        var level=actor.serverLevel();
        if (!(level.getEntity(paper.getUUID("subject")) instanceof Mob target) || !target.isAlive()
                || target.distanceToSqr(actor)>144) return ItemStack.EMPTY;
        var state=target.getPersistentData().getCompound(STATE);
        if (!"death".equals(state.getString("kind")) || !state.getBoolean("held")
                || !state.hasUUID("id") || !state.getUUID("id").equals(paper.getUUID("id"))
                || !state.hasUUID("owner") || !actor.getUUID().equals(state.getUUID("owner"))) return ItemStack.EMPTY;
        var book=BreathLedger.get(level.getServer());
        var token=book.detach(book.bind(paper.getUUID("id"),true,null,actor.getUUID()));
        target.getPersistentData().remove(STATE);
        return DeathMeal.paper(token);
    }

    @Override public boolean apply(Focus f,ItemStack sheet,String key) {
        var tag=StackData.getTag(sheet);
        if (f.target() instanceof ServerPlayer recipient && ("rain".equals(key) || "growth".equals(key)))
            return PlayerProcesses.receive(f.actor(),recipient,key,tag);
        if ("rain".equals(key) && f.block()) {
            var data=ProcessFields.get(f.level());
            if (!data.start(f.actor(),f.pos(),key,tag.getInt("time"),tag.getBoolean("thunder"))) return false;
            var field=data.find(f.pos());
            if (!BladeRules.transferEdge(f.actor(),tag,field,true)) {
                data.remove(field);
                return false;
            }
            return true;
        }
        if ("growth".equals(key) && f.block()) {
            var block=f.level().getBlockState(f.pos());
            if (block.getBlock() instanceof SaplingBlock)
                return block.getValue(SaplingBlock.STAGE)==0 && f.level().setBlock(f.pos(),block.setValue(SaplingBlock.STAGE,1),3);
            return ProcessFields.get(f.level()).start(f.actor(),f.pos(),key,80,false);
        }
        if (DeathMeal.KEY.equals(key))
            return tag.hasUUID("id") && DeathMeal.bind(f,tag.getUUID("id"),false);
        boolean toFood=(f.item() || f.block()) && "death".equals(key);
        if (!tag.hasUUID("subject") || !tag.hasUUID("id") || ((f.block() || f.item()) && !toFood)) return false;
        var subject=tag.getUUID("subject");
        var entity=f.actor().getUUID().equals(subject)?f.actor():f.level().getEntity(subject);
        if (!(entity instanceof LivingEntity target) || !target.isAlive() || (!toFood && !f.self() && f.target()!=target && !(f.target() instanceof ServerPlayer))
                || target.distanceToSqr(f.actor())>144) return false;
        var state=target.getPersistentData().getCompound(STATE);
        if (!valid(state) || !tag.getUUID("id").equals(state.getUUID("id"))
                || !key.equals(state.getString("kind")) || !state.getUUID("owner").equals(f.actor().getUUID())) return false;
        if (toFood) {
            if (!(target instanceof Mob) || !state.getBoolean("held")
                    || !DeathMeal.bind(f,tag.getUUID("id"),true)) return false;
            target.getPersistentData().remove(STATE);
            ConceptSight.tell(f.actor(), Component.literal("死亡已转移。原生物恢复行动，下一位真正吃下它的食用者将立即死亡。")
                    .withStyle(ChatFormatting.RED),true);
            return true;
        }
        // Transfer the event, never a mob's position or a teleport destination. The
        // previous handle goes stale, including copies and the old owner's reissue.
        if (f.target() instanceof ServerPlayer next && next!=target && (!f.self() || !state.getBoolean("held"))) {
            if (!ConceptKnifeDispatcher.canPlayerConceptAttack(f.actor(),next)
                    || valid(next.getPersistentData().getCompound(STATE))) return false;
            var fresh=new CompoundTag();
            UUID id=UUID.randomUUID();
            fresh.putUUID("id",id);
            fresh.putUUID("owner",next.getUUID());
            fresh.putString("kind",key);
            fresh.putBoolean("graft",true);
            target.getPersistentData().remove(STATE);
            next.getPersistentData().put(STATE,fresh);
            if (!"death".equals(key)) {
                ConceptKnifeDispatcher.giveOrDrop(f.level(),next,next,continuation(next,key,id));
            }
            return true;
        }
        if (state.getBoolean("held")) {
            if ("arrival".equals(key) && !f.actor().isShiftKeyDown()) {
                Vec3 dest=point(state);
                if (!f.level().dimension().location().toString().equals(state.getString("dim"))
                        || !f.level().isLoaded(BlockPos.containing(dest)) || !f.level().isInWorldBounds(BlockPos.containing(dest))
                        || !f.level().getWorldBorder().isWithinBounds(BlockPos.containing(dest))
                        || !f.level().noCollision(target,target.getBoundingBox().move(dest.subtract(target.position())))
                        || VoidPrisonManager.shouldBlockDirectTeleport(target,dest.x,dest.y,dest.z,f.level().dimension())) {
                    f.actor().displayClientMessage(Component.literal("落点不可用。潜行使用纸可放弃抵达。"),true);
                    return false;
                }
                target.getPersistentData().remove(STATE);
                target.teleportTo(dest.x,dest.y,dest.z);
                target.fallDistance=0;
                return true;
            }
            if ("death".equals(key) && target instanceof Mob mob) {
                mob.getPersistentData().remove(STATE);
                mob.setHealth(0);
                mob.die(resumeCause(f.level(),mob,state));
                return true;
            }
        }
        target.getPersistentData().remove(STATE);
        return true;
    }

    public static boolean waitingForDeath(LivingEntity target) {
        return target instanceof Mob && armed(target,"death")!=null;
    }

    private static CompoundTag armed(LivingEntity target,String kind) {
        if (!(target.level() instanceof ServerLevel) || !target.getPersistentData().contains(STATE)) return null;
        var state=target.getPersistentData().getCompound(STATE);
        return valid(state) && kind.equals(state.getString("kind")) && !state.getBoolean("held")?state:null;
    }

    private static Vec3 point(CompoundTag state) {
        return new Vec3(state.getDouble("x"),state.getDouble("y"),state.getDouble("z"));
    }

    private static void hold(LivingEntity target,CompoundTag state,Vec3 at) {
        state.putDouble("x",at.x);
        state.putDouble("y",at.y);
        state.putDouble("z",at.z);
        state.putString("dim",target.level().dimension().location().toString());
        state.putBoolean("held",true);
        var level=(ServerLevel)target.level();
        var owner=level.getServer().getPlayerList().getPlayer(state.getUUID("owner"));
        if (owner!=null) ConceptSight.tell(owner, Component.literal("已截住 · "+title(state.getString("kind")))
                .withStyle(ChatFormatting.AQUA),true);
        ConceptSight.particles(level, ParticleTypes.REVERSE_PORTAL,target.getX(),target.getY()+.5,target.getZ(),24,.4,.7,.4,.02);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST) public static void arrival(EntityTeleportEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target) || !(event instanceof net.neoforged.bus.api.ICancellableEvent)) return;
        var state=armed(target,"arrival");
        if (state==null) return;
        event.setCanceled(true);
        hold(target,state,new Vec3(event.getTargetX(),event.getTargetY(),event.getTargetZ()));
    }

    // Keep the type and attribution without retaining an entity instance or loading its chunk.
    public static DamageSource resumeCause(ServerLevel level, Mob victim, CompoundTag state) {
        var type=ResourceLocation.tryParse(state.getString("cause"));
        if (type==null) return victim.damageSources().generic();
        var holder=level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolder(ResourceKey.create(Registries.DAMAGE_TYPE,type));
        if (holder.isEmpty()) return victim.damageSources().generic();
        var direct=state.hasUUID("direct") ? level.getEntity(state.getUUID("direct")) : null;
        var attacker=state.hasUUID("attacker") ? level.getEntity(state.getUUID("attacker")) : null;
        return new DamageSource(holder.get(),direct,attacker);
    }

    public static void rememberCause(CompoundTag state,DamageSource damage) {
        damage.typeHolder().unwrapKey().ifPresent(key->state.putString("cause",key.location().toString()));
        if (damage.getEntity()!=null) state.putUUID("attacker",damage.getEntity().getUUID());
        if (damage.getDirectEntity()!=null) state.putUUID("direct",damage.getDirectEntity().getUUID());
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void dying(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            var pending=armed(player,"death");
            if (pending!=null && pending.getBoolean("graft")) {
                player.getPersistentData().remove(STATE);
                player.setHealth(1);
                event.setCanceled(true);
                ConceptSight.particles(player.serverLevel(),ParticleTypes.REVERSE_PORTAL,
                        player.getX(),player.getY()+.5,player.getZ(),24,.4,.7,.4,.02);
            }
            return;
        }
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (DawnBook.intercept(mob,event.getSource())) {
            event.setCanceled(true);
            return;
        }
        var state=armed(mob,"death");
        if (state==null) return;
        event.setCanceled(true);
        var damage=event.getSource();
        rememberCause(state,damage);
        mob.setHealth(1);
        mob.setDeltaMovement(Vec3.ZERO);
        hold(mob,state,mob.position());
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void protect(LivingIncomingDamageEvent event) {
        var tag=event.getEntity().getPersistentData();
        if (event.getEntity() instanceof Mob && tag.contains(STATE) && valid(tag.getCompound(STATE))
                && tag.getCompound(STATE).getBoolean("held") && "death".equals(tag.getCompound(STATE).getString("kind"))
                && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        var data=event.getEntity().getPersistentData();
        if ("landing".equals(data.getCompound(STATE).getString("kind"))) data.remove(STATE);
    }

    @SubscribeEvent(priority=EventPriority.HIGH) public static void tick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        var target=Port.living(event);
        if (!target.isAlive() || !(target.level() instanceof ServerLevel level)) return;
        if (DawnBook.pause(target)) {
            event.setCanceled(true);
            return;
        }
        if (target instanceof ServerPlayer carrier) PlayerProcesses.tick(carrier);
        LandingWindow.observe(target);
        if (!target.getPersistentData().contains(STATE)) return;
        var state=target.getPersistentData().getCompound(STATE);
        if (!valid(state)) {
            target.getPersistentData().remove(STATE);
            return;
        }
        var kind=state.getString("kind");
        if ("arrival".equals(kind)) return;
        if ("landing".equals(kind) && (LandingWindow.protectedFromCut(target)
                || state.getBoolean("CurrentFall") && !state.getBoolean("held")
                && (!LandingWindow.descending(target) || !level.dimension().location().toString().equals(state.getString("dim"))))) {
            target.getPersistentData().remove(STATE);
            return;
        }
        if (!state.getBoolean("held")) {
            if (!"landing".equals(kind) || !LandingWindow.descending(target)
                    || !state.getBoolean("CurrentFall") && target.fallDistance<.4f) return;
            var ledge=LandingWindow.ledge(target);
            if (ledge==null) return;
            hold(target,state,ledge);
        }
        if ("landing".equals(kind)) {
            if (target.isShiftKeyDown() || target.isPassenger() || target.position().distanceToSqr(point(state))>16
                    || !level.dimension().location().toString().equals(state.getString("dim"))) {
                target.getPersistentData().remove(STATE);
                return;
            }
            var here=point(state);
            target.fallDistance=0;
            if (target instanceof ServerPlayer sp) {
                if (level.getGameTime()%5==0 || sp.distanceToSqr(here)>.01)
                    sp.connection.teleport(here.x,here.y,here.z,sp.getYRot(),sp.getXRot());
            } else target.setPos(here);
            target.setDeltaMovement(Vec3.ZERO);
            target.hurtMarked=true;
        }
        if (level.getGameTime()%6==0)
            ConceptSight.particles(level, ParticleTypes.END_ROD,target.getX(),target.getY()+.12,target.getZ(),3,.24,.08,.24,.004);
        if (target instanceof Mob) event.setCanceled(true);
    }
}
