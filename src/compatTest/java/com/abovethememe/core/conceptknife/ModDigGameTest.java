package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ModDigGameTest {
    private static final String SOUND="minecraft:block.deepslate.break";
    private static final String PEBBLE="phayriosisreborn:pebbleparticle";

    public static final class TremorWitness implements AutoCloseable {
        private final HitMediaGameTest.HitMediaWitness viewer;
        private final ArrayList<Vec3> sounds=new ArrayList<>();

        TremorWitness(ServerPlayer player) {
            viewer=new HitMediaGameTest.HitMediaWitness(player);
            MinecraftForge.EVENT_BUS.register(this);
        }

        @SubscribeEvent(priority=EventPriority.LOWEST)
        public void hearTremor(PlayLevelSoundEvent e) {
            if (e.isCanceled() || e.getLevel()!=viewer.level || e.getSound()==null
                    || !SOUND.equals(BuiltInRegistries.SOUND_EVENT.getKey(e.getSound().value()).toString())) return;
            sounds.add(e instanceof PlayLevelSoundEvent.AtEntity at ? at.getEntity().position()
                    : ((PlayLevelSoundEvent.AtPosition)e).getPosition());
        }

        void check(GameTestHelper h,Vec3 expected,boolean sound,boolean pebbles) {
            h.assertTrue(sounds.size()==(sound ? 1 : 0) && (!sound || sounds.get(0).distanceToSqr(expected)<1e-6),
                    "Tremor sound="+sound+" at "+expected+" got "+sounds);
            var bursts=viewer.particles.stream().filter(packet->
                    PEBBLE.equals(BuiltInRegistries.PARTICLE_TYPE.getKey(packet.getParticle().getType()).toString())).toList();
            h.assertTrue(bursts.size()==(pebbles ? 1 : 0),"Expected pebbles="+pebbles+" got "+bursts.size());
            if (pebbles) {
                var packet=bursts.get(0);
                var point=new Vec3(packet.getX(),packet.getY(),packet.getZ());
                h.assertTrue(packet.getCount()==10 && point.distanceToSqr(expected)<1e-6,
                        "Tremor pebbles at "+point+" expected "+expected+" count="+packet.getCount());
            }
            viewer.particles.clear();
            sounds.clear();
        }

        @Override public void close() {
            MinecraftForge.EVENT_BUS.unregister(this);
            viewer.close();
        }
    }

    private static void dig(GameTestHelper h,TremorWitness witness,ServerPlayer miner,ItemStack pick,
                            boolean damage,boolean sound,boolean pebbles) {
        var level=h.getLevel();
        var origin=miner.blockPosition().south(2);
        level.setBlockAndUpdate(origin,Blocks.STONE.defaultBlockState());
        miner.setItemInHand(MAIN_HAND,pick);
        int wear=pick.getDamageValue();
        // The real tool emits at the victim, one block east of the mined stone.
        var point=Vec3.atCenterOf(origin.east());
        var cow=EntityType.COW.create(level);
        cow.setPos(point);
        h.assertTrue(level.addFreshEntity(cow),"Missing tremor target");
        try {
            h.assertTrue(miner.gameMode.destroyBlock(origin) && level.isEmptyBlock(origin) && miner.getMainHandItem()==pick
                    && pick.getDamageValue()==wear+1,"Tremor lost mining or wear "+wear+" -> "+pick.getDamageValue());
            h.assertTrue(cow.getMaxHealth()-cow.getHealth()==(damage ? 3 : 0)
                    && (!damage || cow.getLastDamageSource().is(DamageTypes.IN_WALL)),"Original tremor hp="+cow.getHealth());
            witness.check(h,point,sound,pebbles);
        } finally { cow.discard(); }
    }

    private static void use(GameTestHelper h,TremorWitness witness,ServerPlayer other,ItemStack stick,
                            boolean damage,boolean sound,boolean pebbles) {
        var level=h.getLevel();
        var aim=other.blockPosition().above().south(4);
        level.setBlockAndUpdate(aim,Blocks.BRICKS.defaultBlockState());
        var target=EntityType.COW.create(level);
        target.moveTo(other.getX(),other.getEyeY()-target.getEyeHeight(),other.getZ()+2,180,0);
        h.assertTrue(level.addFreshEntity(target),"Missing new target");
        try {
            other.setItemInHand(MAIN_HAND,stick);
            stick.use(level,other,MAIN_HAND);
            h.assertTrue(target.getMaxHealth()-target.getHealth()==(damage ? 3 : 0)
                    && (!damage || target.getLastDamageSource().is(DamageTypes.IN_WALL)),
                    "Transferred tremor hp="+target.getHealth());
            h.assertTrue(level.getBlockState(aim).is(Blocks.BRICKS) && stick.getCount()==1,"Stick mined or was consumed");
            witness.check(h,Vec3.atCenterOf(aim.east()),sound,pebbles);
        } finally { target.discard(); }
    }

    @GameTest(template="arena",batch="mod_dig",timeoutTicks=140)
    public static void carapaceTremor(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(4,4,3)));
            var q=player(h,p.blockPosition().east(4));
            var pick=tool("phayriosisreborn:carapace_pickaxe");
            var source=held(p,pick);
            var stick=new ItemStack(Items.STICK);
            try (var witness=new TremorWitness(p)) {
                dig(h,witness,p,pick,true,true,true);
                give(h,held(p,stick),reload(take(h,source,"use_damage/item","target/minecraft:in_wall@mine")));
                dig(h,witness,p,pick,false,true,true);
                use(h,witness,q,stick,true,false,false);
                give(h,source,take(h,held(p,stick),"take/use_damage",""));

                give(h,held(p,stick),reload(take(h,source,"use_sound/item",SOUND+"@mine")));
                dig(h,witness,p,pick,true,false,true);
                use(h,witness,q,stick,false,true,false);
                give(h,held(p,stick),reload(take(h,source,"use_particle/item",PEBBLE+"@mine")));
                stick=reload(stick);
                dig(h,witness,p,pick,true,false,false);
                use(h,witness,q,stick,false,true,true);
                give(h,source,take(h,held(p,stick),"take/use_sound",""));
                dig(h,witness,p,pick,true,true,false);
                use(h,witness,q,stick,false,false,true);
                give(h,source,take(h,held(p,stick),"take/use_particle",""));
                use(h,witness,q,stick,false,false,false);
                dig(h,witness,p,pick,true,true,true);
                h.assertTrue(!ToolRatings.altered(pick) && MiningGrants.on(stick)==null,"Tremor holes after return");
            }
            System.out.println("MOD_DIG_TREMOR phayriosisreborn:carapace_pickaxe damage=3/0/3 sound=1/0/1 pebbles=10/0/10 wear=6 stick=new_target,new_block+east restored=yes");
            h.succeed();
        });
    }
}
