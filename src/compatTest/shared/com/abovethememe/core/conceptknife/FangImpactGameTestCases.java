package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Control only the summon callback. The server ticks the real fangs and selects their victims. */
final class FangImpactGameTestCases {
    private static final String FANGS="minecraft:evoker_fangs";
    private static final int WARMUP=3;
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer actor,other;
    private final ItemStack tool;

    FangImpactGameTestCases(GameTestHelper h,String name) {
        this.h=h;
        level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(3,4,3));
        actor=player(h,pos);
        other=player(h,pos.east(3));
        tool=HeldPulseGameTest.donor();
        // A previous run in the same world must not seed the negative ownership check.
        ConceptRules.write(tool).putString("mode","fang_"+name+"_"+actor.getStringUUID());
        actor.setItemInHand(MAIN_HAND,tool);
    }

    private EvokerFangs summon(ServerPlayer owner) {
        var fangs=new EvokerFangs(level,actor.getX(),actor.getY(),actor.getZ()+2,0,WARMUP,owner);
        try (var scope=AbilitySource.enter(actor,tool,-1)) {
            boolean added=UseEmissions.invoke(tool,actor,false,true,()->level.addFreshEntity(fangs));
            if (added) return fangs;
            fangs.discard();
            return null;
        }
    }

    private void bite(EvokerFangs fangs,ServerPlayer owner,int damage) {
        h.assertTrue(fangs!=null && fangs.getOwner()==owner && level.getEntity(fangs.getUUID())==fangs,
                "Fangs missing or assigned to another caster");
        var cow=EntityType.COW.create(level);
        cow.setPos(fangs.position());
        try {
            h.assertTrue(level.addFreshEntity(cow),"Fang target missing");
            for (int i=0;i<WARMUP+7;i++) level.tickNonPassenger(fangs);
            h.assertTrue(cow.getHealth()==cow.getMaxHealth(),"Fangs skipped warmup");
            level.tickNonPassenger(fangs);
            var hit=cow.getLastDamageSource();
            h.assertTrue(!fangs.isRemoved() && cow.getMaxHealth()-cow.getHealth()==damage,
                    "Expected fang damage "+damage+" got hp="+cow.getHealth());
            if (damage>0) h.assertTrue(hit!=null && hit.getEntity()==owner && (owner==null
                    ? hit.is(DamageTypes.MAGIC) && hit.getDirectEntity()==null
                    : hit.is(DamageTypes.INDIRECT_MAGIC) && hit.getDirectEntity()==fangs),"Wrong fang source "+hit);
        } finally {
            cow.discard();
            fangs.discard();
        }
    }

    private ItemStack cutDamage() {
        String slot="target/minecraft:indirect_magic@shot/use/"+FANGS+ReleaseSamples.mode(ObservedItemUse.heldKey(tool));
        return take(h,held(actor,tool),"shot_damage/item",slot);
    }

    private ItemStack mount(ItemStack paper) {
        var stick=new ItemStack(Items.STICK);
        give(h,held(actor,stick),reload(paper));
        stick=reload(stick);
        other.setItemInHand(MAIN_HAND,stick);
        return stick;
    }

    void transfer() {
        bite(summon(actor),actor,6);
        var launched=summon(actor);
        var stick=mount(cutDamage());
        bite(launched,actor,6);
        bite(summon(actor),actor,0);
        var cow=EntityType.COW.create(level);
        cow.moveTo(other.getX(),other.getEyeY()-.8,other.getZ()+2,180,0);
        try {
            h.assertTrue(level.addFreshEntity(cow) && ConceptKnifeDispatcher.findAimedLiving(level,other,32)==cow,
                    "Missing stick target");
            stick.use(level,other,MAIN_HAND);
            var hit=cow.getLastDamageSource();
            h.assertTrue(cow.getMaxHealth()-cow.getHealth()==6 && hit!=null && hit.is(DamageTypes.INDIRECT_MAGIC)
                    && hit.getEntity()==other,"Detached fang damage lost its dose or caster");
            h.assertTrue(level.getEntitiesOfClass(EvokerFangs.class,cow.getBoundingBox().inflate(4)).isEmpty(),
                    "Damage-only graft summoned fangs");
        } finally { cow.discard(); }
        give(h,held(actor,tool),take(h,held(actor,stick),"take/shot_damage",""));
        h.assertTrue(!ToolRatings.altered(tool) && MiningGrants.on(stick)==null,"Return left a cut or graft");
        bite(summon(actor),actor,6);
        System.out.println("FANG_IMPACT_TRANSFER controlled real_ticks=11 damage=6/0/6 before_cut=6 stick=6 new_owner=1");
        h.succeed();
    }

    void owners() {
        bite(summon(null),null,6);
        bite(summon(other),other,6);
        h.assertTrue(!HitEffects.slots(level,tool,Part.USE_SHOT).contains(FANGS)
                && HitEffects.slots(level,tool,Part.SHOT_DAMAGE).isEmpty(),"Learned unowned or foreign fangs");
        bite(summon(actor),actor,6);
        var from=held(actor,tool);
        var stick=mount(take(h,from,"use_shot/item",FANGS));
        h.assertTrue(summon(actor)==null,"Cut summon still spawned fangs");
        bite(summon(null),null,6);
        bite(summon(other),other,6);
        stick.use(level,other,MAIN_HAND);
        var shots=level.getEntitiesOfClass(EvokerFangs.class,other.getBoundingBox().inflate(4));
        h.assertTrue(shots.size()==1,"Expected one transferred summon, got "+shots);
        bite(shots.get(0),other,6);
        give(h,from,take(h,held(actor,stick),"take/use_shot",""));
        h.assertTrue(!ToolRatings.altered(tool) && MiningGrants.on(stick)==null,"Summon did not return");
        bite(summon(actor),actor,6);
        System.out.println("FANG_IMPACT_OWNERS controlled learned_foreign=0 learned_unowned=0 own_cut=1 foreign=6 unowned=6 stick=6 restored=6");
        h.succeed();
    }
}
