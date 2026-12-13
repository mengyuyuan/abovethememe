package com.abovethememe.core.bitter;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.capability.bitter.IBitterMelancholyCapability;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.RuleLayer;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.BitterRootPacket;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Move one pre-terminal burden. Its echoes do not recreate the unique living tuber. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class GriefRules implements RuleLayer {
    private static final String LOAD = "abovethememe:grief";
    private static final String REST = "abovethememe:grief_rest_until";
    private static final String HINT = "贴给单个普通土豆、箱桶、村钟、篝火、火下方块、炉子、酿造台、漏斗、坚实地面或生物影子。仰望晴空使用可降雨。";

    private record Mark(String kind, float amount) {}

    private static final class Fields extends SavedData {
        private final Map<BlockPos, Mark> sites = new LinkedHashMap<>();
        private float sky;
        static Fields load(CompoundTag tag) {
            var data = new Fields();
            data.sky = amount(tag);
            for (var element : tag.getList("Sites", Tag.TAG_COMPOUND)) {
                var site = (CompoundTag)element;
                if (amount(site)>0) data.sites.put(BlockPos.of(site.getLong("Pos")),
                        new Mark(site.getString("Kind"),amount(site)));
            }
            return data;
        }

        @Override public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
            var all = new ListTag();
            sites.forEach((pos, mark) -> {
                var site = new CompoundTag();
                site.putLong("Pos",pos.asLong());
                site.putString("Kind",mark.kind());
                site.putFloat(LOAD,mark.amount());
                all.add(site);
            });
            tag.put("Sites",all);
            tag.putFloat(LOAD,sky);
            return tag;
        }
    }

    private static Fields fields(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(Fields::new, (tag, provider) -> Fields.load(tag)), "abovethememe_grief");
    }

    private static float amount(CompoundTag tag) {
        float n = tag == null ? 0 : tag.getFloat(LOAD);
        return n>0 && n<100 ? n : 0;
    }

    private static String kind(ServerLevel sl,BlockPos pos) {
        var state=sl.getBlockState(pos);
        if (state.is(Blocks.BELL)) return "钟";
        if (state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST)) return "箱";
        if (state.is(Blocks.BARREL)) return "桶";
        if (state.getBlock() instanceof BaseFireBlock || state.getBlock() instanceof CampfireBlock) return "冷火";
        if (state.hasBlockEntity() && MachineCare.supported(sl.getBlockEntity(pos)))
            return "机器/"+net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return state.isFaceSturdy(sl,pos,net.minecraft.core.Direction.UP)
                ? "地面/"+net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()) : "";
    }

    public static boolean ground(ServerLevel sl,BlockPos pos) {
        if (!sl.hasChunkAt(pos) || mark(sl,pos)==null) return false;
        return sl.getBlockState(pos).isFaceSturdy(sl,pos,net.minecraft.core.Direction.UP);
    }

    static boolean present(ServerLevel sl,BlockPos pos) {
        var v=mark(sl,pos);
        return v!=null && v.kind().startsWith("机器/");
    }

    // 0.11.0 allowed a sturdy furnace lid to carry a floor mark. Preserve it as
    // a floor until the owner explicitly takes it back and grafts it again.
    private static boolean sameSite(Mark original,String current) {
        return original.kind().equals(current) || current.startsWith("机器/")
                && original.kind().equals("地面/"+current.substring("机器/".length()));
    }

    private static Mark mark(ServerLevel sl, BlockPos pos) {
        Mark v = fields(sl).sites.get(pos);
        return v!=null && sl.hasChunkAt(pos) && sameSite(v,kind(sl,pos)) ? v : null;
    }

    private static BlockPos site(Focus f) {
        return f.level().getBlockState(f.pos().above()).getBlock() instanceof BaseFireBlock ? f.pos().above() : f.pos();
    }

    private static boolean editable(Focus f) {
        if (!f.block() || !f.actor().mayBuild() || !f.level().hasChunkAt(f.pos())) return false;
        return f.level().mayInteract(f.actor(),f.pos()) && f.level().mayInteract(f.actor(),site(f));
    }

    @Override public String prefix() { return "grief:"; }

    @Override public void list(Focus f, List<TraitEntry> rows) {
        if (f.world() && fields(f.level()).sky>0) {
            row(rows,"sky","[苦闷] 取回阴雨","结束由苦闷引来的阴雨。");
        } else if (editable(f)) {
            var v=mark(f.level(),site(f));
            if (v!=null) {
                String stage=MachineCare.state(f.level(),f.level().getBlockEntity(site(f)));
                row(rows,"site","[苦闷] "+(stage.isEmpty()?v.kind():stage)+" · 收回苦闷",
                        stage.isEmpty()?"解除方块嫁接，回收原有程度。":"无人照看六秒后停工。靠近并保持视线或取回苦闷，进度和原料保留。");
            }
        } else if (f.item() && f.stack().getCount()==1 && f.stack().is(Items.POTATO) && amount(StackData.getTag(f.stack()))>0) {
            row(rows,"food","[苦闷] 取回苦味","土豆恢复正常。");
        } else if (f.target() instanceof LivingEntity v && ConceptKnifeDispatcher.canConceptKnifeCut(f.actor(),v)) {
            var c=BitterMelancholyCapabilityProvider.get(v).orElse(null);
            if (c==null) return;
            if (c.isAfflicted() && !c.isFullyTransformed() && c.getProgress()>0)
                row(rows,"heart","[苦闷] 移走苦闷 · "+Math.round(c.getProgress())+"%","解除未满侵蚀。"+HINT);
            if (c.getShadow()>0) row(rows,"shadow","[苦闷] 收回垂首的影子","移除日光下的消沉。");
        }
    }

    @Override public ItemStack cut(Focus f, String key) {
        float burden=0;
        var sl=f.level();
        if ("sky".equals(key) && f.world() && WorldConceptHandler.canModifyWorldGameRule(sl,f.actor())) {
            var data=fields(sl);
            burden=data.sky;
            if (burden<=0) return ItemStack.EMPTY;
            data.sky=0;
            data.setDirty();
            if (!sl.isThundering()) sl.setWeatherParameters(600,0,false,false);
        } else if ("site".equals(key) && editable(f)) {
            var data=fields(sl);
            var at=site(f);
            var v=mark(sl,at);
            if (v==null) return ItemStack.EMPTY;
            burden=v.amount();
            MachineCare.detach(sl.getBlockEntity(at));
            data.sites.remove(at);
            data.setDirty();
        } else if ("food".equals(key) && f.stack().is(Items.POTATO) && f.stack().getCount()==1) {
            burden=amount(StackData.getTag(f.stack()));
            StackData.removeTagKey(f.stack(), LOAD);
        } else if (f.target() instanceof LivingEntity v && ConceptKnifeDispatcher.canConceptKnifeCut(f.actor(),v)) {
            var c=BitterMelancholyCapabilityProvider.get(v).orElse(null);
            if (c==null) return ItemStack.EMPTY;
            if ("heart".equals(key) && c.isAfflicted() && !c.isFullyTransformed()) {
                burden=c.getProgress();
                if (!BitterPotatoManager.cureMelancholy(sl,v)) return ItemStack.EMPTY;
            } else if ("shadow".equals(key) && c.getShadow()>0) {
                burden=c.getShadow();
                shadow(v,c,0);
            }
        }
        if (!(burden>0 && burden<100)) return ItemStack.EMPTY;
        var result=paper("move","苦闷 · "+Math.round(burden)+"%", HINT);
        StackData.getOrCreateTag(result).putFloat(LOAD,burden);
        return result;
    }

    @Override public boolean apply(Focus f, ItemStack paper, String key) {
        float burden=amount(StackData.getTag(paper));
        if (burden<=0 || !"move".equals(key)) return false;
        var sl=f.level();
        if (f.item()) {
            if (!f.stack().is(Items.POTATO) || StackData.hasTag(f.stack()) || f.stack().getCount()!=1) return false;
            StackData.getOrCreateTag(f.stack()).putFloat(LOAD,burden);
            return true;
        }
        if (f.self() && f.actor().getXRot() < -60) {
            if (sl.dimension()!=Level.OVERWORLD || sl.isRaining() || fields(sl).sky>0
                    || !sl.canSeeSky(f.actor().blockPosition()) || !WorldConceptHandler.canModifyWorldGameRule(sl,f.actor())) return false;
            fields(sl).sky=burden;
            fields(sl).setDirty();
            sl.setWeatherParameters(0,6000,true,false);
            return true;
        }
        if (editable(f)) {
            var at=site(f);
            var data=fields(sl);
            String k=kind(sl,at);
            if (k.isEmpty() || data.sites.size()>=512 || mark(sl,at)!=null) return false;
            data.sites.put(at.immutable(),new Mark(k,burden));
            MachineCare.attach(sl,sl.getBlockEntity(at));
            data.setDirty();
            BitterPotatoManager.playFaintWeepAt(sl,at.getX()+.5,at.getY()+.5,at.getZ()+.5,.35f);
            return true;
        }
        if (!(f.target() instanceof LivingEntity v) || !ConceptKnifeDispatcher.canConceptKnifeCut(f.actor(),v)) return false;
        var cap=BitterMelancholyCapabilityProvider.get(v).orElse(null);
        if (cap==null || cap.getShadow()>0 || cap.isFullyTransformed()) return false;
        shadow(v,cap,burden);
        return true;
    }

    private static void shadow(LivingEntity v, IBitterMelancholyCapability cap,float value) {
        cap.setShadow(value);
        BitterMelancholyCapabilityProvider.syncToPersistentData(v,cap);
        BitterPotatoManager.syncEntity(v);
        if (value>0 && v instanceof net.minecraft.world.entity.Mob mob) mob.setTarget(null);
    }

    @SubscribeEvent public static void food(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity().level() instanceof ServerLevel level) || !event.getItem().is(Items.POTATO)) return;
        float value=amount(StackData.getTag(event.getItem()));
        if (value>0) BitterPotatoManager.afflictEntity(level,event.getEntity(),value);
    }

    @SubscribeEvent public static void shade(LivingChangeTargetEvent event) {
        var v=event.getEntity();
        if (event.getNewAboutToBeSetTarget()==null || v.level().isClientSide) return;
        var c=BitterMelancholyCapabilityProvider.get(v).orElse(null);
        if (c!=null && c.getShadow()>0 && v.level().isDay() && v.level().canSeeSky(v.blockPosition())) {
            event.setNewAboutToBeSetTarget(null);
            event.setCanceled(true);
        }
    }

    // Only a successful opening counts. Protected/locked chests must not leak an effect.
    @SubscribeEvent public static void open(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.isSpectator()
                || !(event.getContainer() instanceof ChestMenu menu)) return;
        var sl=p.serverLevel();
        var chest=menu.getContainer();
        BlockPos at=null;
        if (chest instanceof BlockEntity tile && tile.getLevel()==sl) {
            at=tile.getBlockPos();
        } else if (chest instanceof CompoundContainer pair) {
            for (var e:fields(sl).sites.entrySet()) {
                if ("箱".equals(e.getValue().kind()) && sl.hasChunkAt(e.getKey())
                        && sl.getBlockEntity(e.getKey()) instanceof Container half && pair.contains(half)) {
                    at=e.getKey();
                    break;
                }
            }
        }
        if (at==null) return;
        var m=mark(sl,at);
        if (m==null || (!"箱".equals(m.kind()) && !"桶".equals(m.kind()))) return;
        BitterPotatoManager.playFaintWeepAt(sl,at.getX()+.5,at.getY()+.45,at.getZ()+.5,.4f);
        p.getPersistentData().putLong(REST,sl.getGameTime()+240);
        ModNetwork.sendToPlayer(p,new BitterRootPacket(at,false,false,menu.containerId));
        ConceptSight.tell(p, Component.literal("箱中传出一声叹息。接下来十二秒，未满的苦闷停止加深。"),true);
    }

    static boolean resting(LivingEntity e) {
        long left=e.getPersistentData().getLong(REST)-e.level().getGameTime();
        return left>0 && left<=240;
    }

    @SubscribeEvent public static void refuse(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Villager v) || !(v.level() instanceof ServerLevel sl)
                || !(event.getEntity() instanceof ServerPlayer p) || event.getItemStack().getItem() instanceof ConceptKnifeItem
                || event.getItemStack().getItem() instanceof JsonTraitPaperItem) return;
        for (var e:fields(sl).sites.entrySet()) {
            if ("钟".equals(e.getValue().kind()) && e.getKey().distToCenterSqr(v.position())<=16*16 && mark(sl,e.getKey())!=null) {
                v.setUnhappyCounter(40);
                v.playSound(SoundEvents.VILLAGER_NO,1,.66f);
                ConceptSight.tell(p, Component.literal("村民望向钟楼，摇了摇头。"),true);
                event.setCancellationResult(InteractionResult.FAIL);
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent public static void cold(LivingIncomingDamageEvent event) {
        var v=event.getEntity();
        if (!(v.level() instanceof ServerLevel sl) || !event.getSource().is(DamageTypes.IN_FIRE)) return;
        if (fields(sl).sites.isEmpty()) return;
        var box=v.getBoundingBox().inflate(.001);
        for (BlockPos at:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ))) {
            var m=mark(sl,at);
            if (m!=null && "冷火".equals(m.kind())) {
                v.clearFire();
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent public static void expire(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel sl) || sl.getGameTime()%100!=0) return;
        var d=fields(sl);
        if (d.sky>0 && !sl.isRaining()) sl.setWeatherParameters(0,6000,true,false);
        if (d.sites.entrySet().removeIf(e -> sl.hasChunkAt(e.getKey())
                && !sameSite(e.getValue(),kind(sl,e.getKey())))) d.setDirty();
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void destroy(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            var d=fields(sl);
            if (d.sites.remove(event.getPos())!=null) d.setDirty();
        }
    }
}
