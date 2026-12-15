package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.BlockMechanicManager.BlockSeverSavedData;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A block can carry the same six-block drop magnet as a high stack limit on a living host. */
final class MagneticBlocks {
    record Field(UUID id,CompoundTag original) {
        ItemStack sheet() {
            var paper=new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
            ConceptRules.replace(paper,original.copy());
            return paper;
        }
    }
    private final Map<Long,Field> fields=new HashMap<>();
    boolean empty() { return fields.isEmpty(); }
    void shift(BlockPos from,BlockPos to) { PistonTransit.shift(fields,from,to); }
    boolean bound(BlockPos pos) { return fields.containsKey(pos.asLong()); }
    Field at(BlockPos pos) { return fields.get(pos.asLong()); }

    static boolean supports(ItemStack stack) {
        if (!(stack.getItem() instanceof JsonTraitPaperItem) || ConceptRules.special(stack)) return false;
        String key=ConceptRules.key(stack);
        String prefix="item_prop:max_stack:";
        if (!key.startsWith(prefix) || !JsonTraitPaperItem.KIND_ITEM_SPECIAL.equals(
                ConceptRules.data(stack).getString(JsonTraitPaperItem.TAG_PAPER_KIND))) return false;
        try { return Integer.parseInt(key.substring(prefix.length()))>=16; }
        catch (NumberFormatException bad) { return false; }
    }

    static boolean install(Focus f,ItemStack paper) {
        if (!f.block() || !supports(paper) || f.level().getBlockState(f.pos()).isAir()
                || ConceptItemGrafting.hasAnyGraft(paper)) return false;
        var data=BlockSeverSavedData.get(f.level());
        var fields=data.pistons.sites.magnets.fields;
        if (fields.containsKey(f.pos().asLong())) return false;
        fields.put(f.pos().asLong(),new Field(UUID.randomUUID(),ConceptRules.data(paper).copy()));
        data.setDirty();
        return true;
    }

    ItemStack take(ServerLevel level,BlockPos pos) {
        var removed=fields.remove(pos.asLong());
        if (removed==null) return ItemStack.EMPTY;
        BlockSeverSavedData.get(level).setDirty();
        return removed.sheet();
    }

    void removed(ServerLevel level,BlockPos pos) {
        if (bound(pos)) Block.popResource(level,pos,take(level,pos));
    }

    void tick(ServerLevel level) {
        if (fields.isEmpty()) return;
        int bucket=(int)(level.getGameTime()%5);
        fields.forEach((key,field)->{
            if (Math.floorMod(key,5)!=bucket) return;
            int sign=DirectionRules.sign(field.original);
            if (sign==0) return;
            var pos=BlockPos.of(key);
            if (!level.isPositionEntityTicking(pos)) return;
            var center=Vec3.atCenterOf(pos);
            for (var drop:level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(6),Entity::isAlive)) {
                var delta=center.subtract(drop.position());
                if (delta.lengthSqr()>36 || delta.lengthSqr()<1e-6) continue;
                drop.setDeltaMovement(delta.normalize().scale(sign*.32));
                drop.hurtMarked=true;
            }
        });
    }

    void save(CompoundTag tag) {
        if (fields.isEmpty()) return;
        var list=new ListTag();
        fields.forEach((key,field)->{
            var row=new CompoundTag();
            row.putLong("pos",key);
            row.putUUID("id",field.id);
            row.put("paper",field.original.copy());
            list.add(row);
        });
        tag.put("dropMagnets",list);
    }
    void load(CompoundTag tag) {
        var list=tag.getList("dropMagnets",Tag.TAG_COMPOUND);
        for (int i=0;i<list.size();i++) {
            var row=list.getCompound(i);
            if (row.hasUUID("id") && row.contains("pos",Tag.TAG_LONG) && row.contains("paper",Tag.TAG_COMPOUND))
                fields.put(row.getLong("pos"),new Field(row.getUUID("id"),row.getCompound("paper").copy()));
        }
    }
}
