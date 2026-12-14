package com.abovethememe.core.anomaly;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.abovethememe.core.authorbrush.RealityLogRewriter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

/** Three reversible world laws. Only the authoring path may change them. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class AnomalyRules extends SavedData {
    private static final String DEBT="abovethememe:hurt_horse";
    private final java.util.Map<String,java.util.Set<java.util.UUID>> sources=new java.util.HashMap<>();
    private static final java.util.List<String> LAWS=java.util.List.of("马騳骉迁徙律","苦闷寻根律","善良代偿律");
    private boolean horse,roots,gift;

    public static AnomalyRules get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(AnomalyRules::new, (tag, provider) -> AnomalyRules.load(tag)), "abovethememe_three_laws");
    }

    public static AnomalyRules load(CompoundTag tag) {
        var r=new AnomalyRules();
        r.horse=tag.getBoolean("Horse");
        r.roots=tag.getBoolean("Roots");
        r.gift=tag.getBoolean("Gift");
        for (String name:LAWS) {
            var authors=tag.getList(name,net.minecraft.nbt.Tag.TAG_COMPOUND);
            for (int i=0;i<authors.size();i++) if (authors.getCompound(i).hasUUID("author"))
                r.sources.computeIfAbsent(name,k->new java.util.HashSet<>()).add(authors.getCompound(i).getUUID("author"));
        }
        return r;
    }

    @Override public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        tag.putBoolean("Horse",horse);
        tag.putBoolean("Roots",roots);
        tag.putBoolean("Gift",gift);
        sources.forEach((name,authors)->{
            var ids=new net.minecraft.nbt.ListTag();
            for (var id:authors) {
                var entry=new CompoundTag();
                entry.putUUID("author",id);
                ids.add(entry);
            }
            tag.put(name,ids);
        });
        return tag;
    }

    public static void write(ServerPlayer author,String name,boolean enabled) {
        ServerLevel level=author.serverLevel();
        if (!RealityLogRewriter.hasPermission(level.getServer(),author)) return;
        var r=get(level);
        if (!LAWS.contains(name)) return;
        // Legacy saves have one unowned switch. First authorized edit takes it over.
        var authors=r.sources.computeIfAbsent(name,k->new java.util.HashSet<>());
        if (enabled) authors.add(author.getUUID());
        else authors.remove(author.getUUID());
        boolean active=!authors.isEmpty();
        switch (name) {
            case "马騳骉迁徙律" -> r.horse=active;
            case "苦闷寻根律" -> r.roots=active;
            case "善良代偿律" -> r.gift=active;
            default -> { return; }
        }
        r.setDirty();
        String text=(enabled?"立律 · ":"撤回本人 · ")+name+(!enabled && active?" · 其他来源仍生效":"");
        author.displayClientMessage(Component.literal(text),true);
        RealityLogLedger.recordLawOverride(level,"ANOMALY",AboveTheMemeMod.MOD_ID,text);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void hurtHorse(LivingDamageEvent.Pre event) {
        if (event.getNewDamage()>0 && event.getEntity() instanceof AbstractHorse
                && event.getEntity().level() instanceof ServerLevel
                && event.getSource().getEntity() instanceof LivingEntity attacker)
            attacker.getPersistentData().putBoolean(DEBT,true);
    }

    public static boolean beforeHorseTransfer(ServerLevel level,LivingEntity oldHost,LivingEntity nextHost) {
        return !get(level).horse || nextHost.getPersistentData().getBoolean(DEBT);
    }

    public static boolean canRoot(ServerLevel level,BlockPos pos) {
        if (!get(level).roots) return true;
        Vec3 center=Vec3.atBottomCenterOf(pos).add(0,.25,0);
        for (ServerPlayer player:level.players()) {
            if (player.isSpectator() || !player.isAlive()) continue;
            Vec3 line=center.subtract(player.getEyePosition());
            if (line.lengthSqr()>32*32 || line.dot(player.getLookAngle()) < line.length()*.77) continue;
            if (level.clip(new ClipContext(player.getEyePosition(),center,ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE,player)).getType()==HitResult.Type.MISS) return false;
        }
        return true;
    }

    public static boolean spareLastGift(ServerLevel level,LivingEntity host) {
        if (!get(level).gift) return false;
        level.sendParticles(ParticleTypes.FALLING_SPORE_BLOSSOM,host.getX(),host.getY()+2,host.getZ(),24,1,.2,1,.01);
        RealityLogLedger.recordLawOverride(level,"FINAL_GIFT",AboveTheMemeMod.MOD_ID,"世界代偿 · "+host.getName().getString());
        return true;
    }
}
