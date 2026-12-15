package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Real left-click and swing callbacks. Neither source is a vanilla projectile weapon. */
@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ModGestureGameTest {
    private static final String THROW="minecraft:item.trident.throw";
    private static final String SWEEP="minecraft:entity.player.attack.sweep";
    private static final String MODE="minecraft:entity.experience_orb.pickup";

    private record Cue(String id,Vec3 position,float volume,float pitch) {}

    public static final class GestureSoundProbe implements AutoCloseable {
        private final GameTestHelper h;
        private final ServerLevel level;
        private final ServerPlayer owner,other;
        private final ArrayList<Cue> sounds=new ArrayList<>();

        GestureSoundProbe(GameTestHelper h) {
            this.h=h;
            level=h.getLevel();
            var pos=h.absolutePos(new BlockPos(3,4,2));
            owner=player(h,pos);
            other=player(h,pos.east(4));
            MinecraftForge.EVENT_BUS.register(this);
        }

        @SubscribeEvent(priority=EventPriority.LOWEST)
        public void hearGesture(PlayLevelSoundEvent e) {
            if (e.isCanceled() || e.getLevel()!=level || e.getSound()==null) return;
            var id=BuiltInRegistries.SOUND_EVENT.getKey(e.getSound().value()).toString();
            if (!id.equals(THROW) && !id.equals(SWEEP) && !id.equals(MODE)) return;
            var pos=e instanceof PlayLevelSoundEvent.AtEntity at ? at.getEntity().position()
                    : ((PlayLevelSoundEvent.AtPosition)e).getPosition();
            sounds.add(new Cue(id,pos,e.getNewVolume(),e.getNewPitch()));
        }

        @Override public void close() { MinecraftForge.EVENT_BUS.unregister(this); }

        private void expect(String id,Vec3 at,float volume,float pitch) {
            h.assertTrue(!sounds.isEmpty(),"Missing "+id+" at "+at);
            Cue cue=sounds.remove(0);
            h.assertTrue(cue.id.equals(id) && cue.position.distanceToSqr(at)<1e-6
                    && cue.volume==volume && cue.pitch==pitch,"Expected "+id+" at "+at+" got "+cue);
        }

        private void quiet() { h.assertTrue(sounds.isEmpty(),"Unexpected gesture sounds "+sounds); }

        private ItemStack mount(ItemStack item,String slot) {
            var stick=new ItemStack(Items.STICK);
            give(h,held(owner,stick),reload(take(h,held(owner,item),"use_sound/item",slot)));
            stick=reload(stick);
            other.setItemInHand(MAIN_HAND,stick);
            return stick;
        }

        private void returnSound(ItemStack item,ItemStack stick,String id) {
            h.assertTrue(HitEffects.slots(level,stick,Part.USE_SOUND).stream().noneMatch(s->s.startsWith(id)),
                    "Stick learned a borrowed sound");
            give(h,held(owner,item),reload(take(h,held(owner,stick),"take/use_sound","")));
            h.assertTrue(!ToolRatings.altered(item) && MiningGrants.on(stick)==null,"Incomplete return");
            stick.use(level,other,MAIN_HAND);
            quiet();
        }

        private void launch(ItemStack axe,boolean audible) {
            var cow=h.spawn(EntityType.COW,h.relativePos(owner.blockPosition().south(2)));
            try {
                owner.attack(cow);
                h.assertTrue(cow.getHealth()==cow.getMaxHealth() && axe.getTag()!=null && axe.getTag().hasUUID("QiongQiThrown"),
                        "Lost left-click veto or missing boomerang "+axe);
                var shot=level.getEntity(axe.getTag().getUUID("QiongQiThrown"));
                h.assertTrue(shot!=null && ShotOwner.belongs(shot,owner.getUUID()),"Missing owned boomerang");
                shot.discard();
                // The source clears its own in-flight marker on the next inventory tick.
                axe.inventoryTick(level,owner,0,true);
                h.assertTrue(axe.getTag()==null || !axe.getTag().hasUUID("QiongQiThrown"),"Axe stuck in flight");
                if (audible) expect(THROW,owner.getEyePosition(),1.2f,.7f);
                expect(SWEEP,owner.getEyePosition(),1f,.6f);
                quiet();
            } finally { cow.discard(); }
        }

        private void changeMode(ItemStack bow,int mode,boolean audible) {
            owner.swinging=false;
            owner.swingTime=0;
            owner.swing(MAIN_HAND);
            h.assertTrue(!owner.swinging && bow.getTag()!=null && bow.getTag().getInt("bow_mode")==mode,
                    "Missing bow mode "+mode+" or swing veto "+bow);
            if (audible) expect(MODE,owner.position(),.5f,mode==1 ? .8f : .7f);
            quiet();
        }
    }

    @GameTest(template="arena",batch="mod_gesture",timeoutTicks=120)
    public static void qiongQiLeftClick(GameTestHelper h) {
        ready(h,()->{
            try (var probe=new GestureSoundProbe(h)) {
                var axe=tool("arcanevortex:qiong_qi_battle_axe");
                probe.owner.setItemInHand(MAIN_HAND,axe);
                probe.launch(axe,true);
                var stick=probe.mount(axe,THROW+"@left");
                probe.launch(axe,false);
                stick.use(probe.level,probe.other,MAIN_HAND);
                probe.expect(THROW,probe.other.getEyePosition(),1.2f,.7f);
                probe.quiet();
                probe.returnSound(axe,stick,THROW);
                probe.launch(axe,true);
            }
            System.out.println("MOD_GESTURE_LEFT arcanevortex:qiong_qi_battle_axe throw=1/0/1 sweep=1/1/1 owner=kept veto=kept stick=1/0");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="mod_gesture",timeoutTicks=120)
    public static void vanShBowSwing(GameTestHelper h) {
        ready(h,()->{
            try (var probe=new GestureSoundProbe(h)) {
                var bow=tool("arcanevortex:van_sh_bow");
                probe.owner.setItemInHand(MAIN_HAND,bow);
                probe.owner.setShiftKeyDown(true); // The original bow's own mode switch.
                probe.changeMode(bow,1,true);
                var stick=probe.mount(bow,MODE+"@swing");
                probe.changeMode(bow,2,false);
                stick.use(probe.level,probe.other,MAIN_HAND);
                probe.expect(MODE,probe.other.position(),.5f,.8f);
                probe.quiet();
                h.assertTrue(stick.getTag()==null || !stick.getTag().contains("bow_mode"),"Stick copied bow mode");
                probe.returnSound(bow,stick,MODE);
                probe.changeMode(bow,0,true);
            }
            System.out.println("MOD_GESTURE_SWING arcanevortex:van_sh_bow modes=1/2/0 sound=1/0/1 pitch=.8/.7 veto=kept stick=1/0");
            h.succeed();
        });
    }
}
