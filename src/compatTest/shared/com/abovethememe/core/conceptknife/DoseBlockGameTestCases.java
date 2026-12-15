package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;

/** Convert an already installed ordinary effect, then cut the same paper back out. */
final class DoseBlockGameTestCases {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final BlockPos pos;
    private final ServerPlayer owner;
    private final Focus host;
    private final BlockSkillGrafts legacy;

    DoseBlockGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        pos=h.absolutePos(new BlockPos(4,4,3));
        owner=player(h,pos.west(2));
        host=ConceptRules.block(owner,pos);
        legacy=BlockMechanicManager.BlockSeverSavedData.get(level).abilities;
    }

    private Cow witness(BlockPos at) {
        var cow=h.spawn(EntityType.COW,h.relativePos(at));
        cow.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
        cow.setNoAi(true);
        cow.setHealth(1);
        return cow;
    }

    private void edit(String prefix) {
        var rows=ConceptRules.entries(host).stream()
                .filter(r->!r.severed() && r.keyId().startsWith(DirectionRules.EDIT+prefix)).toList();
        h.assertTrue(rows.size()==1,"Expected one editable "+prefix+", got "+rows.size());
        String request=rows.get(0).keyId()+"/2";
        h.assertTrue(ActionRoutes.configure(host,request) && !ActionRoutes.configure(host,request),
                "Failed to edit or accepted stale row "+request);
    }

    private void signal(boolean high,Cow target,int hp) {
        level.setBlockAndUpdate(pos.north(),(high ? Blocks.REDSTONE_BLOCK : Blocks.AIR).defaultBlockState());
        h.assertTrue(level.hasNeighborSignal(pos)==high,"Missing redstone change");
        h.assertTrue(target.getHealth()==hp,"Power="+high+" expected "+hp+" HP, got "+target.getHealth());
        ActionSites.power(level,pos);
        legacy.tick(level,level.getGameTime());
        h.assertTrue(target.getHealth()==hp,"Duplicate signal or legacy cast changed HP to "+target.getHealth());
    }

    private void flip(int old,int next) {
        var key=ConceptRules.entries(host).stream().map(e->e.keyId())
                .filter(k->k.startsWith(DirectionRules.EDIT+"heal:"+old+":dose/")).findFirst().orElseThrow();
        h.assertTrue(ActionRoutes.configure(host,key+"/"+next),"Could not flip mounted effect");
    }

    void transfer() {
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        var paper=JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:instant_health"),0,1,"DoseBlock");
        var expected=BlockSkillGrafts.sanitize(ConceptRules.data(paper));
        h.assertTrue(!owner.getAbilities().instabuild
                && BlockSkillGrafts.install(level,owner,pos,paper,true,Direction.SOUTH).consumesAction()
                && paper.isEmpty(),"Survival install failed to consume the ordinary paper");

        // The editor is reopened without a clicked face after reloading the installed paper.
        var saved=new CompoundTag();
        legacy.save(pos.asLong(),saved);
        h.assertTrue(legacy.load(pos.asLong(),saved.getCompound("abilities"))
                && BlockSkillGrafts.foodEffects(level,pos).size()==1,"Installed effect failed to reload");
        edit("blockedge:0:direct/dose/");
        edit("recipient:0:direct/host/use_status/");
        h.assertTrue(BlockSkillGrafts.foodEffects(level,pos).isEmpty(),"Legacy automatic effect still installed");

        var near=witness(pos.south(3));
        var far=witness(pos.south(6));
        var side=witness(pos.east(2));
        owner.setHealth(2);
        var visitor=player(h,pos.above());
        visitor.setHealth(2);
        visitor.move(MoverType.SELF,new Vec3(0,-.1,0));
        ActionSites.stepped(level,pos,visitor);
        h.assertTrue(visitor.getHealth()==2 && near.getHealth()==1,"Stepping fired the redstone effect");
        signal(true,near,5);
        signal(false,near,5);
        signal(true,near,9);
        h.assertTrue(far.getHealth()==1 && side.getHealth()==1 && owner.getHealth()==2 && visitor.getHealth()==2,
                "Healing escaped the first target on the installed face");

        // The actual effect flips in place without losing the redstone edge, face or role.
        signal(false,near,9);
        flip(0,1);
        signal(true,near,3);
        signal(false,near,3);
        flip(1,0);
        signal(true,near,7);
        System.out.println("DOSE_FLIP heal=9 harm=3 restore=7 face=south");
        var back=take(h,host,"take/use_status","");
        h.assertTrue(back.getCount()==1 && !ConceptRules.special(back)
                && expected.equals(BlockSkillGrafts.sanitize(ConceptRules.data(back)))
                && MiningGrants.read(host)==null && BlockSkillGrafts.foodEffects(level,pos).isEmpty(),
                "Cut did not restore exactly one ordinary healing paper and clear its block");
        signal(false,near,7);
        signal(true,near,7);
        System.out.println("DOSE_BLOCK_HEAL face=south hp=1/5/5/9 duplicate=0 step=0 legacy=0 second=0 side=0 cut=1 after=7");
        owner.getAbilities().instabuild=true;
        var held=ActionRouteGameTest.held(owner,back);
        var choice=ConceptRules.entries(held).stream().map(e->e.keyId())
                .filter(k->k.startsWith(DirectionRules.EDIT+"recipient:0:direct/dose/")).findFirst().orElseThrow();
        h.assertTrue(ActionRoutes.configure(held,choice+"/2") && ConceptRules.apply(host.on(Direction.SOUTH),back)
                && back.getCount()==1,"Creative print consumed a paper");
        var cut=ConceptRules.entries(host).stream().map(e->e.keyId())
                .filter(k->k.startsWith(ToolRatings.PREFIX+"take/use_status/")).findFirst().orElseThrow();
        var request=new com.abovethememe.network.SeverTraitRequestPacket(host.mode(),0,pos,
                com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE,0,cut,0);
        h.assertTrue(ConceptRules.cut(host,request) && MiningGrants.read(host)==null
                && owner.getInventory().countItem(back.getItem())==0,"Creative print duplicated a paper");
        System.out.println("DOSE_BLOCK_PRINT retained=1 recovered=0 removed=1");
        h.succeed();
    }
}
