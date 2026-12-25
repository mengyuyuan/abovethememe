package com.abovethememe.core.conceptknife;

import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static com.abovethememe.core.conceptknife.ImpactTracks.*;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;

/** Only the hammer's own successful useOn call supplies the native strike.
 * Its delayed terrain interactions and hits always stay with the original action. */
public final class WaveCues implements RuleLayer {
    static final String PREFIX="wave:";
    private static final String HAMMER="mutantmonsters:hulk_hammer", KEY="item_power:"+HAMMER;
    // Lives inside the portable item snapshot, so every proxy sees the same holes.
    private static final String CUT="above$impact", MOUNT="abovethememe:wave_mount", TICKET="abovethememe:wave_paper";

    @Override public String prefix() { return PREFIX; }

    // An automatic server cast has no matching prediction on the eater's client.
    public static Player listenerException(Player except) {
        return ItemPowerActivation.inCallback() ? null : except;
    }

    public static boolean strike(Level level,BlockPos ground,ItemStack tool) {
        var data=ConceptRules.data(tool);
        int missing=data==null ? 0 : data.getCompound(CUT).getInt("missing");
        if (level instanceof ServerLevel server && (missing&RING)==0) flash(server,ground.above());
        return (missing&SOUND)==0;
    }

    private static void flash(ServerLevel level,BlockPos pos) {
        var pulse=new AuthorCalligraphyVfxPacket(AuthorCalligraphyVfxPacket.PHASE_HAMMER_RING,0,
                new UUID(0,0),-1,pos.getX()+.5,pos.getY()+.048,pos.getZ()+.5,0,1,0,16,
                pos.asLong()^level.getGameTime());
        for (var watcher:level.players())
            if (pos.distToCenterSqr(watcher.position())<=96*96) ModNetwork.sendToPlayer(watcher,pulse);
    }

    static void emit(ServerLevel level,BlockPos feet,ImpactTracks tracks) {
        if (tracks.sound()!=null) {
            var sound=BuiltInRegistries.SOUND_EVENT.get(ResourceLocation.tryParse("minecraft:entity.generic.explode"));
            if (sound!=null) level.playSound(null,feet.below(),sound,SoundSource.BLOCKS,.8f,.8f+level.random.nextFloat()*.4f);
        }
        if (tracks.ring()!=null) flash(level,feet);
    }

    static void natural(LivingEntity owner,boolean landing) {
        var data=owner.getPersistentData();
        if (data.contains(MOUNT) && landing!=(owner instanceof Chicken) && owner.level() instanceof ServerLevel level)
            emit(level,owner.blockPosition(),read(data.getCompound(MOUNT)));
    }

    private record Source(CompoundTag holes,Consumer<CompoundTag> write) {
        int missing() { return holes.getInt("missing")&BOTH; }
        UUID id() { return holes.hasUUID("origin") ? holes.getUUID("origin") : null; }
        void update(UUID id,int mask) {
            var next=new CompoundTag();
            if (mask!=0) {
                next.putUUID("origin",id);
                next.putInt("missing",mask);
            }
            write.accept(next);
        }
    }

    private static Source embedded(CompoundTag paper,Runnable changed) {
        var data=paper.getCompound(TAG_SOURCE_ITEM_NBT);
        return new Source(data.getCompound(CUT),next->{
            if (next.isEmpty()) data.remove(CUT);
            else data.put(CUT,next);
            if (data.isEmpty()) paper.remove(TAG_SOURCE_ITEM_NBT);
            else paper.put(TAG_SOURCE_ITEM_NBT,data);
            changed.run();
        });
    }

    private static Source source(Focus f) {
        var id=ActionRoutes.ticket(f);
        if (id!=null) {
            var book=ActionRoutes.book(f.level());
            var action=book.get(id,ActionRoutes.host(f));
            if (action!=null && KEY.equals(action.key()) && !action.busy) return embedded(action.source,book::dirty);
        }
        if (!f.item() || f.stack().getCount()!=1) return null;
        var stack=f.stack();
        if (KEY.equals(ConceptRules.key(stack))) return embedded(ConceptRules.data(stack),()->{});
        if (HAMMER.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())
                && !ItemMechanicInspector.isSpecialSevered(stack)) {
            var tag=ConceptRules.data(stack);
            return new Source(tag==null ? new CompoundTag() : tag.getCompound(CUT),next->{
                if (next.isEmpty()) ConceptRules.clear(stack,CUT);
                else ConceptRules.write(stack).put(CUT,next);
            });
        }
        var grafts=ConceptItemGrafting.getGraftedTraitsTag(stack);
        for (int i=0;i<grafts.size();i++) {
            var row=grafts.getCompound(i);
            if (KEY.equals(row.getString("keyId"))) return embedded(row.getCompound("paperTag"),()->{});
        }
        return null;
    }

    static void restore(ItemStack original, CompoundTag data) {
        if (!HAMMER.equals(BuiltInRegistries.ITEM.getKey(original.getItem()).toString())) return;
        var cut=data.getCompound(CUT);
        int missing=cut.getInt("missing") & BOTH;
        if (missing==0 || !cut.hasUUID("origin")) return;
        var holes=new CompoundTag();
        holes.putUUID("origin",cut.getUUID("origin"));
        holes.putInt("missing",missing);
        ConceptRules.write(original).put(CUT,holes);
    }

    static void transferred(ItemStack original) {
        // The snapshot on the power paper already owns the detached tracks' origin.
        var tag=ConceptRules.data(original);
        if (tag!=null && tag.contains(CUT)) ConceptRules.clear(original,CUT);
    }

    // Accept either application order. Reunited tracks follow the cast's actual success,
    // including cooldown and payment. A different tool's track keeps its own trigger.
    static void rejoin(ActionBook.Action action,LivingEntity owner) {
        var data=owner.getPersistentData();
        if (!data.contains(MOUNT)) return;
        var tracks=read(data.getCompound(MOUNT));
        var left=rejoin(action,tracks);
        if (tracks!=left) store(data,left);
    }

    static void rejoin(ActionBook.Action action,ServerLevel level,BlockPos pos) {
        var sites=ActionSites.get(level).cues;
        var tracks=sites.at(pos);
        var left=rejoin(action,tracks);
        if (tracks!=left) sites.set(level,pos,left);
    }

    private static ImpactTracks rejoin(ActionBook.Action action,ImpactTracks tracks) {
        if (tracks.mask()==0 || !KEY.equals(action.key())) return tracks;
        // Called while the action is being transferred. The transfer marks the book dirty.
        var source=embedded(action.source,()->{});
        var id=source.id();
        if (id==null) return tracks;
        int matches=(id.equals(tracks.sound()) ? SOUND : 0)|(id.equals(tracks.ring()) ? RING : 0);
        matches&=source.missing();
        if (matches==0) return tracks;
        source.update(id,source.missing()^matches);
        return tracks.select(BOTH^matches);
    }

    private static void store(CompoundTag data,ImpactTracks tracks) {
        if (tracks.mask()==0) data.remove(MOUNT);
        else data.put(MOUNT,tracks.save());
    }

    private record Mount(ImpactTracks tracks,Consumer<ImpactTracks> write,String when) {}

    private static Mount mount(Focus f) {
        if (f.block()) {
            var pos=ActionSites.base(f.level(),f.pos());
            if (!f.level().getBlockState(pos).hasProperty(BlockStateProperties.OPEN)) return null;
            var sites=ActionSites.get(f.level()).cues;
            return new Mount(sites.at(pos),tracks->sites.set(f.level(),pos,tracks),"打开时");
        }
        if (f.target() instanceof LivingEntity owner) {
            var data=owner.getPersistentData();
            return new Mount(read(data.getCompound(MOUNT)),tracks->store(data,tracks),owner instanceof Chicken ? "下蛋时" : "落地时");
        }
        return null;
    }

    private static UUID ticket(ItemStack stack) {
        var tag=ConceptRules.data(stack);
        return tag!=null && tag.hasUUID(TICKET) ? tag.getUUID(TICKET) : null;
    }
    private static String name(int mask) {
        return switch(mask) {
            case SOUND -> "落锤声";
            case RING -> "触地光圈";
            default -> "落锤声与光圈";
        };
    }
    static ItemStack sheet(UUID key,int mask) {
        var sheet=ConceptRules.paper(PREFIX+"paper/"+key,name(mask),
                "右键门或生物，或贴回同源震波。声画单独触发时没有冲击和损耗。");
        ConceptRules.write(sheet).putUUID(TICKET,key);
        return sheet;
    }

    private void options(List<TraitEntry> rows,String kind,int available,String identity,String hint) {
        for (int part=BOTH;part>0;part--) {
            if ((available&part)!=part || kind.equals("split") && part==BOTH) continue;
            String label=switch(kind) {
                case "mount" -> "[已嫁接] ";
                case "split" -> "[声画再切] ";
                default -> "[仅表现] ";
            };
            row(rows,kind+"/"+part+"/"+identity,label+name(part),hint);
        }
    }

    @Override public void list(Focus f,List<TraitEntry> rows) {
        if (f.item() && f.stack().getCount()==1 && ticket(f.stack())!=null) {
            var id=ticket(f.stack());
            if (ActionRoutes.book(f.level()).cues.get(id).mask()==BOTH)
                options(rows,"split",BOTH,id.toString(),"拆成两张纸，两条都保留自己的来源。");
            return;
        }
        var source=source(f);
        if (source!=null)
            options(rows,"cut",BOTH^source.missing(),source.id()+"/"+source.missing(),
                    "切走所选表现。震波、地形反馈、耐久和冷却留在原动作上。");
        var mount=mount(f);
        if (mount!=null && mount.tracks.mask()!=0)
            options(rows,"mount",mount.tracks.mask(),mount.tracks.sound()+"/"+mount.tracks.ring(),
                    mount.when+"播放。取回不影响其他接法。");
    }

    @Override public ItemStack cut(Focus f,String key) {
        var parts=key.split("/");
        if (parts.length<3) return ItemStack.EMPTY;
        int mask=switch(parts[1]) { case "1" -> SOUND; case "2" -> RING; case "3" -> BOTH; default -> 0; };
        if (mask==0) return ItemStack.EMPTY;
        var ledger=ActionRoutes.book(f.level()).cues;
        switch (parts[0]) {
            case "cut" -> {
                var source=source(f);
                if (source==null || (source.missing()&mask)!=0
                        || !key.equals("cut/"+mask+"/"+source.id()+"/"+source.missing())) return ItemStack.EMPTY;
                UUID id=source.id()==null ? UUID.randomUUID() : source.id();
                source.update(id,source.missing()|mask);
                return ledger.issue(new ImpactTracks(id,id).select(mask));
            }
            case "mount" -> {
                var mount=mount(f);
                if (mount==null || (mount.tracks.mask()&mask)!=mask
                        || !key.equals("mount/"+mask+"/"+mount.tracks.sound()+"/"+mount.tracks.ring())) return ItemStack.EMPTY;
                mount.write.accept(mount.tracks.select(BOTH^mask));
                return ledger.issue(mount.tracks.select(mask));
            }
            case "split" -> {
                if (!f.item() || f.stack().getCount()!=1 || mask==BOTH) return ItemStack.EMPTY;
                UUID id=ticket(f.stack());
                var tracks=ledger.get(id);
                if (tracks.mask()!=BOTH || !key.equals("split/"+mask+"/"+id)) return ItemStack.EMPTY;
                ledger.retire(id);
                var rest=ledger.issue(tracks.select(BOTH^mask));
                ConceptRules.replace(f.stack(),ConceptRules.data(rest).copy());
                return ledger.issue(tracks.select(mask));
            }
            default -> { return ItemStack.EMPTY; }
        }
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        UUID id=ticket(paper);
        if (id==null || !key.equals("paper/"+id)) return false;
        var ledger=ActionRoutes.book(f.level()).cues;
        var tracks=ledger.get(id);
        int mask=tracks.mask();
        if (mask==0) return false;
        var source=source(f);
        if (source!=null && tracks.belongsTo(source.id()) && (source.missing()&mask)==mask) {
            source.update(source.id(),source.missing()^mask);
        } else {
            var mount=mount(f);
            if (mount==null || (mount.tracks.mask()&mask)!=0) return false;
            mount.write.accept(mount.tracks.plus(tracks));
        }
        ledger.retire(id);
        return true;
    }
}
