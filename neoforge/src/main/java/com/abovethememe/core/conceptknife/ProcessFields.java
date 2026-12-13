package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** Clock for processes that have left their source. No entity, ticket or global weather override at the destination. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class ProcessFields extends SavedData {
    private final List<CompoundTag> fields = new ArrayList<>();
    private record Growth(ServerLevel level, BlockPos pos, ServerPlayer owner) {}
    private static final ThreadLocal<Growth> PLACING = new ThreadLocal<>();

    static boolean placing(ServerLevel level, BlockPos pos, net.minecraft.world.entity.Entity placer) {
        var pending=PLACING.get();
        return pending!=null && pending.level()==level && pending.pos().equals(pos) && pending.owner()==placer;
    }
    public static ProcessFields get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(ProcessFields::new, (tag, provider) -> ProcessFields.load(tag)), "abovethememe_processes");
    }

    public static ProcessFields load(CompoundTag data) {
        var state = new ProcessFields();
        for (Tag record : data.getList("fields",Tag.TAG_COMPOUND))
            if (record instanceof CompoundTag field && field.hasUUID("owner") && field.getInt("time")>0)
                state.fields.add(field);
        return state;
    }

    @Override public CompoundTag save(CompoundTag root, net.minecraft.core.HolderLookup.Provider registries) {
        var list = new ListTag();
        for (var field : fields) list.add(field.copy());
        root.put("fields",list);
        return root;
    }

    CompoundTag find(BlockPos pos) {
        for (var field : fields) if (field.getLong("at")==pos.asLong()) return field;
        return null;
    }

    boolean start(ServerPlayer actor, BlockPos pos, String kind, int ticks, boolean thunder) {
        ServerLevel level=actor.serverLevel();
        if (fields.size()>=128 || find(pos)!=null || ticks<=0 || level.isEmptyBlock(pos)) return false;
        var state=level.getBlockState(pos);
        var field=new CompoundTag();
        field.putUUID("owner",actor.getUUID());
        field.putLong("at",pos.asLong());
        field.putInt("time",ticks);
        field.putString("kind",kind);
        field.putBoolean("thunder",thunder);
        field.putString("root",net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        if ("growth".equals(kind)) {
            if (!usable(level,pos,state) || !level.isEmptyBlock(pos.above())) return false;
            // Keep the building's footprint. Only the connected, exposed eaves continue upwards.
            List<BlockPos> outline=new ArrayList<>();
            outline.add(pos.immutable());
            for (int i=0;i<outline.size();i++) for (Direction side:Direction.Plane.HORIZONTAL) {
                BlockPos next=outline.get(i).relative(side);
                if (Math.abs(next.getX()-pos.getX())>2 || Math.abs(next.getZ()-pos.getZ())>2
                        || outline.contains(next) || !level.isLoaded(next) || !level.isEmptyBlock(next.above())) continue;
                if (level.getBlockState(next).is(state.getBlock()) && usable(level,next,level.getBlockState(next))) outline.add(next);
            }
            field.putLongArray("outline",outline.stream().mapToLong(BlockPos::asLong).toArray());
        }
        fields.add(field);
        setDirty();
        return true;
    }

    private static boolean usable(ServerLevel level, BlockPos pos, BlockState state) {
        return !state.hasBlockEntity() && state.isCollisionShapeFullBlock(level,pos)
                && state.getFluidState().isEmpty() && state.getDestroySpeed(level,pos)>=0
                && state.getBlock().asItem()!=net.minecraft.world.item.Items.AIR
                && state.equals(state.getBlock().defaultBlockState());
    }

    void remove(CompoundTag field) {
        fields.remove(field);
        setDirty();
    }

    @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime()%5!=0) return;
        get(level).advance(level);
    }

    public void advance(ServerLevel level) {
        if (fields.isEmpty()) return;
        for (var field : List.copyOf(fields)) {
            BlockPos pos=BlockPos.of(field.getLong("at"));
            if (!level.isLoaded(pos)) continue;
            BlockState root=level.getBlockState(pos);
            if (root.isAir() || !field.getString("root").equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(root.getBlock()).toString())) {
                if (field.getBoolean("blade")) BladeRules.returnEdge(level,field,pos);
                remove(field);
                continue;
            }
            int left=field.getInt("time");
            ServerPlayer owner=level.getEntity(field.getUUID("owner")) instanceof ServerPlayer local
                    ? local:level.getServer().getPlayerList().getPlayer(field.getUUID("owner"));
            if ("growth".equals(field.getString("kind"))) {
                if (owner==null || owner.level()!=level || owner.isSpectator() || !owner.mayBuild()
                        || owner.distanceToSqr(pos.getX()+.5,pos.getY(),pos.getZ()+.5)>64*64) continue;
                if (left%20==0 && !grow(level,owner,root,field)) {
                    remove(field);
                    continue;
                }
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER,pos.getX()+.5,pos.getY()+field.getInt("height")+1.2,pos.getZ()+.5,8,1,.25,1,.02);
            } else {
                WorldConceptHandler.tickStormCloudAt(level,pos.getX()+.5,pos.getY()+2.8,pos.getZ()+.5,field.getBoolean("thunder"),owner);
                if (field.getBoolean("blade") && owner!=null && owner.level()==level)
                    BladeRules.rain(level,owner,pos);
            }
            if (left<=5) {
                if (field.getBoolean("blade")) BladeRules.returnEdge(level,field,pos);
                remove(field);
            } else field.putInt("time",left-5);
            setDirty();
        }
    }

    static boolean grow(ServerLevel level, ServerPlayer owner, BlockState root, CompoundTag field) {
        int height=field.getInt("height")+1;
        boolean changed=false;
        for (long packed:field.getLongArray("outline")) {
            BlockPos place=BlockPos.of(packed).above(height);
            if (!level.isInWorldBounds(place) || !level.isLoaded(place) || !level.isEmptyBlock(place)
                    || !level.getBlockState(place.below()).is(root.getBlock()) || !level.mayInteract(owner,place)
                    || !level.getWorldBorder().isWithinBounds(place) || !level.getEntities(null,new AABB(place)).isEmpty()) continue;
            var item=new ItemStack(root.getBlock());
            int slot=owner.getInventory().findSlotMatchingItem(item);
            if (!owner.isCreative() && slot<0) break;
            var snapshot=net.neoforged.neoforge.common.util.BlockSnapshot.create(level.dimension(),level,place);
            if (!level.setBlock(place,root.getBlock().defaultBlockState(),2)) continue;
            boolean denied;
            var previous=PLACING.get();
            PLACING.set(new Growth(level,place,owner));
            try {
                denied=net.neoforged.neoforge.event.EventHooks.onBlockPlace(owner,snapshot,Direction.UP);
            } finally {
                if (previous==null) PLACING.remove();
                else PLACING.set(previous);
            }
            if (denied || !owner.isCreative() && (slot<0
                    || !ItemStack.isSameItemSameComponents(item,owner.getInventory().getItem(slot)))) {
                snapshot.restore(2);
                continue;
            }
            if (!owner.isCreative()) owner.getInventory().getItem(slot).shrink(1);
            level.updateNeighborsAt(place,root.getBlock());
            level.levelEvent(2001,place,Block.getId(root));
            changed=true;
        }
        if (changed) field.putInt("height",height);
        return changed;
    }
}
