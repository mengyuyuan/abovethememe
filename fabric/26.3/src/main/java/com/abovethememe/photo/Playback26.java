package com.abovethememe.photo;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat;
import net.minecraft.world.InteractionHand;
import java.util.List;

/** Maintain the film's stable wood indices across the split of boats into individual entity types. */
final class Playback26 {
    private Playback26() {}

    // 26.3 ClientLevel constructs entities with ID zero. Photo actors never get a
    // spawn packet, yet hashCode(), equipment and render state extraction need an ID.
    // Assign each new stand-in once, before its first use. Keep clear of the small
    // negative IDs used for sliced entities. Never register a projection in the world.
    private static final int FIRST_PROJECTION = -2_000_000;
    private static int nextProjection = FIRST_PROJECTION;

    static <T extends Entity> T projection(T fresh) {
        if (fresh == null) return null;
        if (nextProjection == Integer.MIN_VALUE) nextProjection = FIRST_PROJECTION;
        fresh.setId(nextProjection--);
        return fresh;
    }

    private static final List<EntityType<? extends AbstractBoat>> HULLS = List.of(
            EntityTypes.OAK_BOAT,EntityTypes.SPRUCE_BOAT,EntityTypes.BIRCH_BOAT,EntityTypes.JUNGLE_BOAT,
            EntityTypes.ACACIA_BOAT,EntityTypes.CHERRY_BOAT,EntityTypes.DARK_OAK_BOAT,EntityTypes.MANGROVE_BOAT,
            EntityTypes.BAMBOO_RAFT,EntityTypes.PALE_OAK_BOAT);
    private static final List<EntityType<? extends AbstractBoat>> CHESTS = List.of(
            EntityTypes.OAK_CHEST_BOAT,EntityTypes.SPRUCE_CHEST_BOAT,EntityTypes.BIRCH_CHEST_BOAT,EntityTypes.JUNGLE_CHEST_BOAT,
            EntityTypes.ACACIA_CHEST_BOAT,EntityTypes.CHERRY_CHEST_BOAT,EntityTypes.DARK_OAK_CHEST_BOAT,EntityTypes.MANGROVE_CHEST_BOAT,
            EntityTypes.BAMBOO_CHEST_RAFT,EntityTypes.PALE_OAK_CHEST_BOAT);

    static int hull(AbstractBoat boat) {
        boolean chest=boat instanceof AbstractChestBoat;
        return Math.max(0,(chest ? CHESTS : HULLS).indexOf(boat.getType())) | (chest ? PhotoRide.CHEST : 0);
    }
    static EntityType<? extends AbstractBoat> boat(int style) {
        int wood=style&255;
        return ((style & PhotoRide.CHEST)!=0 ? CHESTS : HULLS).get(wood < HULLS.size() ? wood : 0);
    }

    static void swing(LivingEntity actor,float amount) {
        swing(actor,amount,false);
    }
    static void swing(LivingEntity actor,float amount,boolean off) {
        var swing=actor.swingState;
        var hand=off?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
        swing.currentSwing=amount>0 ? new LivingEntity.SwingDescription(hand,
                actor.getItemInHand(hand).getAttackAnimation(),6) : null;
        swing.animation=swing.oldAnimation=amount;
        swing.ticks=(int)(amount*6);
    }
}
