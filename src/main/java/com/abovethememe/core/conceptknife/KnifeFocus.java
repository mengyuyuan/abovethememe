package com.abovethememe.core.conceptknife;

import com.abovethememe.util.EntityUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** Right clicks may land on the block behind a dropped item. Compare against the first visible hit. */
public record KnifeFocus(int mode, int id, BlockPos pos) {
    public static KnifeFocus pick(Player player) {
        var level = player.level();
        var eye = player.getEyePosition();
        var look = player.getLookAngle();
        var hit = level.clip(new ClipContext(eye,eye.add(look.scale(6.5)),
                ClipContext.Block.OUTLINE,ClipContext.Fluid.SOURCE_ONLY,player));
        if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(BlockPos.containing(eye))) {
            hit = level.clip(new ClipContext(eye,eye.add(look.scale(6.5)),
                    ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
        }
        boolean block = hit.getType() == HitResult.Type.BLOCK;
        double limit = block ? eye.distanceTo(hit.getLocation()) : 8;
        KnifeFocus target = block ? new KnifeFocus(MODE_BLOCK,-1,hit.getBlockPos().immutable()) : null;
        var box = player.getBoundingBox().expandTowards(look.scale(limit)).inflate(.6);
        for (var entity : level.getEntities(player,box,e -> e.isAlive() && !e.isSpectator())) {
            boolean drop = entity instanceof ItemEntity;
            var living = drop ? null : EntityUtils.unwrapLiving(entity);
            if (drop ? !ConceptKnifeDispatcher.isDissectableItemStack(((ItemEntity)entity).getItem())
                    : living == null || living == player || !living.isAlive()) continue;
            if (entity.isInvisibleTo(player)) continue;
            double reach = drop ? Math.min(limit,6.5) : limit;
            var bounds = entity.getBoundingBox().inflate(drop ? .32 : .08);
            var point = bounds.contains(eye) ? eye : bounds.clip(eye,eye.add(look.scale(reach))).orElse(null);
            if (point == null) continue;
            limit = point.distanceTo(eye);
            target = new KnifeFocus(drop ? MODE_ITEM_ENTITY : MODE_ENTITY,drop ? entity.getId() : living.getId(),BlockPos.ZERO);
        }
        return target;
    }
}
