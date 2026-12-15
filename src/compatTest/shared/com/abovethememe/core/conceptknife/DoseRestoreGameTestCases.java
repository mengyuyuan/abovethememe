package com.abovethememe.core.conceptknife;

import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class DoseRestoreGameTestCases {
    private static ItemStack dose() {
        return JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:regeneration"),0,173,"Restore");
    }

    private static String editor(RuleLayer.Focus f,String axis) {
        return row(f,axis+":0:direct/dose/");
    }

    private static String row(RuleLayer.Focus f,String prefix) {
        return ConceptRules.entries(f).stream().map(entry->entry.keyId())
                .filter(key->key.startsWith(DirectionRules.EDIT+prefix)).findFirst().orElseThrow();
    }

    static void restore(GameTestHelper h) {
        var at=h.absolutePos(new BlockPos(4,4,2));
        var owner=player(h,at);
        var friend=player(h,at.east());
        friend.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        var paper=dose();
        var expected=BlockSkillGrafts.sanitize(ConceptRules.data(paper));
        var sheet=held(owner,paper);
        h.assertTrue(ActionRoutes.configure(sheet,editor(sheet,"landing")+"/"+TriggerRoutes.USE)
                && ActionRoutes.configure(sheet,editor(sheet,"recipient")+"/"+RecipientRoutes.SELF),"Edit failed");
        ((JsonTraitPaperItem)paper.getItem()).interactLivingEntity(paper,owner,friend,MAIN_HAND);
        var original=MiningGrants.body(friend);
        h.assertTrue(paper.isEmpty() && original!=null && original.size()==1,"Expected one personal grant");
        var key=original.getAllKeys().iterator().next();

        var next=DoseRestoreGameTest.respawn(h,friend);
        var restored=MiningGrants.body(next);
        h.assertTrue(next.getUUID().equals(friend.getUUID()) && original.equals(restored)
                && original.getCompound(key)!=restored.getCompound(key),"Missing or aliased data on respawn");
        h.assertTrue(!ConceptKnifeDispatcher.hasConceptKnifeOrBrush(next)
                && NativeMobMechanicEngine.collectAllAvailableActiveSkills(next).stream().filter(UseGrants::skill).count()==1,
                "Unexpected post-respawn selector");
        NativeMobMechanicEngine.castActiveSkill(next,false);
        var effect=next.getEffect(MobEffects.REGENERATION);
        h.assertTrue(effect!=null && effect.getDuration()==173,"Respawn left an empty skill");
        var returned=take(h,ConceptRules.entity(owner,next),"take/use_status","");
        h.assertTrue(returned.getCount()==1 && !ConceptRules.special(returned)
                && expected.equals(BlockSkillGrafts.sanitize(ConceptRules.data(returned)))
                && MiningGrants.body(next)==null
                && NativeMobMechanicEngine.collectAllAvailableActiveSkills(next).stream().noneMatch(UseGrants::skill),
                "Post-respawn cut did not restore exactly one paper and remove the skill");
        System.out.println("DOSE_RESTORE_CLONE sameID=1 deepCopy=1 knife=0 skills=1 cast=173 recovered=1 remaining=0");
        h.succeed();
    }

    private static Cow witness(GameTestHelper h,BlockPos at) {
        var cow=h.spawn(EntityType.COW,h.relativePos(at));
        cow.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
        cow.setNoAi(true);
        cow.setNoGravity(true);
        cow.setHealth(1);
        return cow;
    }

    static void blockRole(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(4,4,3));
        var owner=player(h,pos.west(2));
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        var paper=JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:instant_health"),0,1,"Restore");
        h.assertTrue(BlockSkillGrafts.install(level,owner,pos,paper,true,Direction.SOUTH).consumesAction()
                && paper.isEmpty(),"Ordinary dose was not installed");
        var legacy=BlockMechanicManager.BlockSeverSavedData.get(level).abilities;
        var f=ConceptRules.block(owner,pos);
        String original=row(f,"recipient:0:direct/dose/block/");
        h.assertTrue(ActionRoutes.configure(f,original+"/"+RecipientRoutes.OTHER) && MiningGrants.read(f)==null,
                "Changing only the recipient migrated the dose");
        var saved=new CompoundTag();
        legacy.save(pos.asLong(),saved);
        h.assertTrue(legacy.load(pos.asLong(),saved.getCompound("abilities")),"Legacy host failed to reload");
        String other=row(f,"recipient:2:direct/dose/block/");
        h.assertTrue(other.equals(original.replace("recipient:0:","recipient:2:"))
                && BlockSkillGrafts.foodEffects(level,pos).size()==1,"Reload changed the paper or its role");

        var front=witness(h,pos.south(3));
        var side=witness(h,pos.east(2));
        level.setBlockAndUpdate(pos.north(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        legacy.tick(level,level.getGameTime());
        h.assertTrue(front.getHealth()==5 && side.getHealth()==1,"Legacy power ignored the selected face or fired twice");
        level.setBlockAndUpdate(pos.north(),Blocks.AIR.defaultBlockState());
        legacy.tick(level,level.getGameTime());
        h.assertTrue(ActionRoutes.configure(f,other+"/"+RecipientRoutes.ORIGINAL)
                && original.equals(row(f,"recipient:0:direct/dose/block/")) && MiningGrants.read(f)==null,
                "Resetting the recipient did not keep the installed dose");

        h.assertTrue(ActionRoutes.configure(f,editor(f,"blockedge")+"/2")
                && BlockSkillGrafts.foodEffects(level,pos).isEmpty() && MiningGrants.read(f)!=null,
                "An explicit power trigger did not migrate the dose");
        h.assertTrue(ActionRoutes.configure(f,row(f,"blockedge:2:direct/host/use_status/")+"/0")
                && MiningGrants.read(f)==null && BlockSkillGrafts.foodEffects(level,pos).size()==1,
                "Resetting the trigger did not restore the legacy host");
        h.runAfterDelay(21,()->{
            level.setBlockAndUpdate(pos.north(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            legacy.tick(level,level.getGameTime());
            h.assertTrue(front.getHealth()==5 && side.getHealth()==5,"Restored legacy power did not target the nearest cow");
            System.out.println("DOSE_RESTORE_ROLE legacy=1 reload=1 other=front original=nearest powerReset=1");
            h.succeed();
        });
    }

    static void wall(GameTestHelper h) {
        var level=h.getLevel();
        var p=player(h,h.absolutePos(new BlockPos(4,4,2)));
        p.setYRot(0);
        p.setXRot(0);
        var pos=p.blockPosition().south(3).above();
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        h.assertTrue(p.pick(6,1,false) instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK
                && hit.getBlockPos().equals(pos) && hit.getDirection()==Direction.NORTH,"Expected north face");
        var legacy=BlockMechanicManager.BlockSeverSavedData.get(level).abilities;
        var f=ConceptRules.block(p,pos);
        for (boolean missing:new boolean[]{true,false}) {
            var entry=new CompoundTag();
            BlockSkillGrafts.install(level,p,pos,dose(),true,Direction.SOUTH);
            legacy.save(pos.asLong(),entry);
            var old=entry.getCompound("abilities");
            if (missing) old.getList("papers",Tag.TAG_COMPOUND).getCompound(0).remove("face");
            h.assertTrue(legacy.load(pos.asLong(),old),"Legacy paper failed to load");
            ConceptKnifeDispatcher.handleTraitSeverRequest(p,new SeverTraitRequestPacket(f.mode(),0,pos,KIND_RULE,0,
                    editor(f,"blockedge")+"/2",0));
            var grants=MiningGrants.read(f);
            h.assertTrue(grants!=null && grants.size()==1,"No mounted wall dose");
            var grant=grants.getCompound(grants.getAllKeys().iterator().next());
            var direction=missing ? Direction.NORTH : Direction.SOUTH;
            h.assertTrue(TriggerRoutes.mode(grant)==TriggerRoutes.RISE
                    && direction.getName().equals(grant.getString("above$useFace")),"Wrong wall face "+grant);
            take(h,f,"take/use_status","");
        }
        System.out.println("DOSE_RESTORE_WALL aimed=north legacy=north saved=south");
        h.succeed();
    }
}
