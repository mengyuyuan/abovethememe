package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import static com.abovethememe.core.conceptknife.ToolRecoveryGameTest.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Opt-in integration tests across independent game servers. Only test
 * identities, inventory and world records pass from one process to the next. */
final class RecoveryStages {
    private static final ResourceLocation STAFF=ResourceLocation.tryParse("iceandfire:lich_staff");
    private static final ResourceLocation SKULL=ResourceLocation.tryParse("iceandfire:dread_lich_skull");
    private static final ToolRatings RULE=new ToolRatings();

    static void run(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(5,4,2));
        if (!h.getLevel().isPositionEntityTicking(pos)) {
            if (h.getTick()>60) h.fail("Arena not tracking");
            else h.runAfterDelay(1,()->run(h));
            return;
        }
        try {
            String phase=Files.readString(Path.of("recovery-phase.txt")).strip();
            var state=phase.equals("seed") || phase.equals("wave_seed") ? new CompoundTag()
                    : TagParser.parseTag(Files.readString(Path.of("recovery-in.snbt")));
            if (phase.equals("wave_seed")) {
                WaveRecovery.seed(h);
                return;
            }
            if (phase.equals("wave_resume")) {
                WaveRecovery.resume(h,state);
                return;
            }
            var p=player(h);
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().mayBuild=true;
            p.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
            switch (phase) {
                case "seed" -> seed(h,p,state);
                case "absent" -> absent(h,p,state);
                case "restore" -> restore(h,p,state);
                default -> throw new IllegalArgumentException(phase);
            }
            finish(h,state);
        } catch (Exception failure) {
            throw new AssertionError("Recovery stage failed: "+failure,failure);
        }
    }

    static void finish(GameTestHelper h,CompoundTag state) {
        try {
            Files.writeString(Path.of("recovery-out.snbt"),state.toString(),StandardOpenOption.CREATE_NEW);
        } catch (java.io.IOException failure) {
            throw new AssertionError("Cannot save recovery result",failure);
        }
        h.succeed();
    }

    private static RuleLayer.Focus focus(ServerPlayer p,ItemStack item) {
        return ConceptRules.item(p,MODE_OFFHAND_ITEM,item);
    }

    private static ItemStack take(GameTestHelper h,ServerPlayer p,ItemStack donor,String path) {
        var src=focus(p,donor);
        var entries=ConceptRules.entries(src).stream().filter(r->!r.severed()
                && r.keyId().startsWith(ToolRatings.PREFIX+path+"/")).toList();
        h.assertTrue(entries.size()==1,"Wrong number of entries "+path+" "+entries);
        var sheet=RULE.cut(src,entries.get(0).keyId().substring(ToolRatings.PREFIX.length()));
        h.assertTrue(!sheet.isEmpty(),"Cannot detach "+path);
        return sheet;
    }

    private static void give(GameTestHelper h,ServerPlayer p,ItemStack host,ItemStack paper) {
        h.assertTrue(ConceptRules.apply(focus(p,host),paper) && paper.isEmpty(),"Transfer to "+host+" failed");
    }

    private static void shoot(GameTestHelper h,ServerPlayer p,ItemStack item,int expected) {
        p.setItemInHand(MAIN_HAND,item);
        p.getCooldowns().removeCooldown(item.getItem());
        item.use(h.getLevel(),p,MAIN_HAND);
        var list=h.getLevel().getEntities((Entity)null,new AABB(p.position(),p.position()).inflate(4),
                e->!e.isRemoved() && SKULL.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType())));
        h.assertTrue(list.size()==expected,"Expected "+expected+" skulls, got "+list.size());
        for (var e:list) {
            h.assertTrue(ShotOwner.belongs(e,p.getUUID()),"Wrong owner after restore");
            e.discard();
        }
    }

    private static ItemStack staff() {
        var stack=new ItemStack(BuiltInRegistries.ITEM.getOptional(STAFF).orElseThrow());
        ConceptRules.write(stack).putString("mode","recover");
        return stack;
    }

    private static void seed(GameTestHelper h,ServerPlayer p,CompoundTag state) {
        var first=staff();
        h.assertTrue(ObservedItemUse.declared(STAFF,first).isEmpty(),"Seed should not have a declaration");
        shoot(h,p,first,1);
        state.put("shot",save(take(h,p,first,"use_shot/item")));
        state.put("tone",save(take(h,p,first,"use_sound/item")));
        state.put("donor",save(first));
        var stick=new ItemStack(Items.STICK);
        var second=staff();
        shoot(h,p,second,1);
        give(h,p,stick,take(h,p,second,"use_shot/item"));
        state.put("stick",save(stick));
        var third=staff();
        var powers=ItemMechanicInspector.collectItemEntries(third).stream()
                .filter(r->r.keyId().equals("item_power:"+STAFF)).toList();
        h.assertTrue(powers.size()==1,"No unique native callback");
        var row=powers.get(0);
        var paper=ItemMechanicInspector.severItemTrait(p,third,row.kind(),row.traitBit(),row.keyId());
        h.assertTrue(!paper.isEmpty() && SkillAssessment.available(ConceptRules.data(paper)),"No whole paper");
        state.put("whole",save(paper));
        System.out.println("RECOVERY_SEED declared=no native=1 skull=1 shot+sound+whole+mounted=saved");
    }

    private static void absent(GameTestHelper h,ServerPlayer p,CompoundTag state) {
        h.assertTrue(!BuiltInRegistries.ITEM.containsKey(STAFF) && !BuiltInRegistries.ENTITY_TYPE.containsKey(SKULL),
                "The dependency is still present");
        var missing=ObservedItemUse.declared(STAFF,ItemStack.EMPTY);
        h.assertTrue(missing.contains("缺依赖 iceandfire"),"Expected missing declaration "+missing);
        var shot=load(state.getCompound("shot"));
        var target=new ItemStack(Items.BONE);
        h.assertTrue(ToolRatings.pending(shot).contains(SKULL.toString())
                && !ConceptRules.apply(focus(p,target),shot) && save(shot).equals(state.getCompound("shot"))
                && MiningGrants.on(target)==null,"Missing entity consumed its sheet or altered target");
        var whole=load(state.getCompound("whole"));
        h.assertTrue(!SkillAssessment.available(ConceptRules.data(whole)) &&
                !ConceptItemGrafting.graftTraitOntoItem(target,whole) && save(whole).equals(state.getCompound("whole")),
                "Whole power changed while unavailable");
        var stick=load(state.getCompound("stick"));
        h.assertTrue(ConceptRules.entries(focus(p,stick)).stream().anyMatch(r->r.detail().contains("缺少 "+SKULL)),
                "Missing resource did not appear on mounted carrier");
        shoot(h,p,stick,0);
        var back=take(h,p,stick,"take/use_shot");
        h.assertTrue(MiningGrants.on(stick)==null && ToolRatings.pending(back).contains(SKULL.toString()),
                "Unable to recover previously mounted sheet");
        state.put("back",save(back));
        state.put("stick",save(stick));
        state.put("shot",save(shot));
        state.put("whole",save(whole));
        var tone=load(state.getCompound("tone"));
        give(h,p,target,tone);
        p.setItemInHand(MAIN_HAND,target);
        h.assertTrue(UseGrants.held(p,target),"Available vanilla sound wrongly tied to the missing donor");
        state.put("tone",save(take(h,p,target,"take/use_sound")));
        System.out.println("RECOVERY_ABSENT item=absent entity=absent whole=unchanged shot=unchanged mounted=recovered vanilla_sound=played");
    }

    private static void restore(GameTestHelper h,ServerPlayer p,CompoundTag state) {
        var current=staff();
        shoot(h,p,current,1);
        var powers=ItemMechanicInspector.collectItemEntries(current).stream()
                .filter(r->r.keyId().equals("item_power:"+STAFF)).toList();
        h.assertTrue(powers.size()==1,"More than one execution entry");
        var report=powers.get(0).detail();
        h.assertTrue(report.contains("声明差异") && report.contains("结果实测 "+SKULL)
                && report.contains("版本待复核") && report.contains("声明字段与实测相符"),"Wrong report "+report);
        var whole=load(state.getCompound("whole"));
        h.assertTrue(SkillAssessment.available(ConceptRules.data(whole))
                && save(whole).equals(state.getCompound("whole")),"Original power did not return");
        var stick=load(state.getCompound("stick"));
        var shot=load(state.getCompound("shot"));
        h.assertTrue(ToolRatings.pending(shot).isEmpty(),"Old sheet still unavailable");
        give(h,p,stick,shot);
        shoot(h,p,stick,1);
        var original=load(state.getCompound("donor"));
        give(h,p,original,take(h,p,stick,"take/use_shot"));
        give(h,p,original,load(state.getCompound("tone")));
        h.assertTrue(!ToolRatings.altered(original),"Original holes survived return");
        shoot(h,p,original,1);
        var bone=new ItemStack(Items.BONE);
        give(h,p,bone,load(state.getCompound("back")));
        shoot(h,p,bone,1);
        System.out.println("RECOVERY_RESTORE native=1 declared=matched+stale+conflict original=1 detached=1 unmounted=1 whole=available");
    }
}
