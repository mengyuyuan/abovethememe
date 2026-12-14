package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Set;

/** Each detached operation lives on the same carrier as its removable paper.
 * The selector is a view. A stale entry can never cast a transferred grant. */
public final class UseGrants {
    private static final String CAST="use_piece|";
    private static final String POWERED="above$usePowered", FACE="above$useFace";
    private UseGrants() {}

    private static Part part(String key) {
        var part=Part.parse(key);
        return part!=null && part.activeUse() ? part : null;
    }

    private static String spec(String key,CompoundTag grant,Part part) {
        return CAST+key+"|"+part.label(part.slot(grant));
    }

    static boolean skill(String spec) { return spec!=null && spec.startsWith(CAST); }

    static void sync(LivingEntity entity,CompoundTag grants) {
        if (!(entity instanceof ServerPlayer)) return;
        SeveredCapabilityProvider.get(entity).ifPresent(cap->{
            boolean changed=cap.getBorrowedActiveSkills().removeIf(UseGrants::skill);
            for (String key:grants.getAllKeys()) {
                var part=part(key);
                if (part==null) continue;
                cap.addBorrowedActiveSkill(spec(key,grants.getCompound(key),part));
                changed=true;
            }
            if (!changed) return;
            SeveredCapabilityProvider.syncToPersistentData(entity,cap);
            ConceptKnifeDispatcher.syncSever(entity);
        });
    }

    // A host whose own right click opens a menu can still fire via the selector.
    static void appendHeld(Player player,Set<String> skills) {
        for (var hand:net.minecraft.world.InteractionHand.values()) {
            var host=player.getItemInHand(hand);
            var grants=MiningGrants.on(host);
            if (grants==null || DeathMeal.canEat(host)) continue;
            for (String key:grants.getAllKeys()) {
                var part=part(key);
                if (part!=null) skills.add(spec(key,grants.getCompound(key),part));
            }
        }
    }

    static boolean cast(ServerPlayer player,String spec) {
        if (!player.isAlive() || player.isSpectator()) return false;
        var grants=MiningGrants.body(player);
        if (fire(player,grants,spec)) return true;
        for (var hand:net.minecraft.world.InteractionHand.values()) {
            var host=player.getItemInHand(hand);
            grants=MiningGrants.on(host);
            if (grants!=null && !DeathMeal.canEat(host) && fire(player,grants,spec)) return true;
        }
        return false;
    }

    private static boolean fire(LivingEntity actor,CompoundTag grants,String selected) {
        if (grants==null || ItemPowerActivation.inCallback()) return false;
        boolean done=false;
        for (String key:List.copyOf(grants.getAllKeys())) {
            var part=part(key);
            if (part==null) continue;
            var state=grants.getCompound(key);
            if (selected!=null && !selected.equals(spec(key,state,part))) continue;
            done|=HitEffects.apply(part.channel(),actor,actor,state);
        }
        return done;
    }

    public static boolean held(Player player,ItemStack host) {
        var grants=MiningGrants.on(host);
        return grants!=null && !player.isSpectator() && !DeathMeal.canEat(host)
                && !ConceptItemGrafting.isInItemPowerProxy() && fire(player,grants,null);
    }

    static void natural(LivingEntity actor,boolean landing) {
        if (actor instanceof Player || (actor instanceof Chicken)==landing) return;
        fire(actor,MiningGrants.body(actor),null);
    }

    static boolean contact(CompoundTag grants) {
        if (grants==null) return false;
        for (String key:grants.getAllKeys()) {
            var part=part(key);
            if (part!=null && part.contact()) return true;
        }
        return false;
    }

    static void step(LivingEntity visitor,CompoundTag grants) {
        if (ItemPowerActivation.inCallback()) return;
        for (String key:List.copyOf(grants.getAllKeys())) {
            var part=part(key);
            if (part!=null && part.contact())
                HitEffects.apply(part.channel(),visitor,visitor,grants.getCompound(key));
        }
    }

    static void attach(ServerLevel level,BlockPos pos,Direction face,CompoundTag grants) {
        for (String key:grants.getAllKeys()) {
            var part=part(key);
            if (part==null || part.contact()) continue;
            var state=grants.getCompound(key);
            if (state.contains(FACE)) continue;
            state.putString(FACE,face.getName());
            state.putBoolean(POWERED,level.hasNeighborSignal(pos));
        }
    }

    static void power(ServerLevel level,BlockPos pos,CompoundTag grants) {
        if (grants==null || !level.isLoaded(pos)) return;
        boolean high=level.hasNeighborSignal(pos);
        for (String key:List.copyOf(grants.getAllKeys())) {
            var part=part(key);
            if (part==null || part.contact()) continue;
            var state=grants.getCompound(key);
            if (high==state.getBoolean(POWERED)) continue;
            state.putBoolean(POWERED,high);
            BlockMechanicManager.BlockSeverSavedData.get(level).setDirty();
            if (!high) continue;
            var face=Direction.byName(state.getString(FACE));
            if (face==null) face=Direction.UP;
            var eye=Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.7));
            var source=new ArmorStand(level,eye.x,eye.y,eye.z);
            source.moveTo(eye.x,eye.y-source.getEyeHeight(),eye.z,face.toYRot(),
                    face==Direction.UP ? -90 : face==Direction.DOWN ? 90 : 0);
            source.setYHeadRot(source.getYRot());
            HitEffects.apply(part.channel(),source,source,state);
        }
    }
}
