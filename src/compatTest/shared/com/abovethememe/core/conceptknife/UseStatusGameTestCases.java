package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Controlled callbacks on a registered item with a real use countdown. */
final class UseStatusGameTestCases {
    private static final String USER="user/minecraft:speed", TARGET="target/minecraft:speed";
    private final GameTestHelper h;
    private final BlockPos pos;
    private final ServerPlayer actor,other;
    private final ItemStack tool;
    private final Focus source;

    UseStatusGameTestCases(GameTestHelper h,String mode) {
        this.h=h;
        pos=h.absolutePos(new BlockPos(5,4,3));
        actor=player(h,pos.north(1));
        other=player(h,pos.east(2));
        tool=HeldPulseGameTest.donor();
        ConceptRules.write(tool).putString("mode","status_"+mode);
        actor.setItemInHand(MAIN_HAND,tool);
        source=held(actor,tool);
    }

    private void invoke(int elapsed,Runnable action) {
        int remaining=elapsed<0 ? -1 : duration(tool,actor)-elapsed;
        try (var scope=AbilitySource.enter(actor,tool,remaining)) {
            UseEmissions.invoke(tool,actor,elapsed>=0,true,()->{
                action.run();
                return true;
            });
        }
    }

    private void hold(int tick,int length,boolean expected) {
        int remaining=duration(tool,actor)-tick;
        try (var scope=AbilitySource.enter(actor,tool,remaining)) {
            UseEmissions.tick(tool,actor,remaining,()->boost(length));
        }
        speed(actor,expected ? length : 0,"held "+tick);
    }

    private void boost(int ticks) {
        actor.forceAddEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,ticks,2,true,false,true),actor);
    }

    private void speed(LivingEntity entity,int ticks,String stage) {
        var effect=entity.getEffect(MobEffects.MOVEMENT_SPEED);
        boolean matches=ticks==0 ? effect==null : effect!=null && effect.getDuration()==ticks
                && effect.getAmplifier()==2 && effect.isAmbient() && !effect.isVisible() && effect.showIcon();
        h.assertTrue(matches,stage+" expected "+ticks+" ticks, got "+effect);
        entity.removeEffect(MobEffects.MOVEMENT_SPEED);
    }

    private void begin() {
        actor.startUsingItem(MAIN_HAND);
        h.assertTrue(actor.getUseItem()==tool && duration(tool,actor)>9,"No use countdown");
    }

    private ItemStack mount(ItemStack sheet) {
        var stick=new ItemStack(Items.STICK);
        give(h,held(actor,stick),reload(sheet));
        stick=reload(stick);
        other.setItemInHand(MAIN_HAND,stick);
        stick.use(other.level(),other,MAIN_HAND);
        return stick;
    }

    private void restore(ItemStack stick,String part) {
        give(h,source,take(h,held(actor,stick),"take/"+part,""));
        h.assertTrue(!ToolRatings.altered(tool) && MiningGrants.on(stick)==null,"Unrestored "+part);
        stick.use(other.level(),other,MAIN_HAND);
        speed(other,0,"former stick");
    }

    private void press(boolean user,boolean target) {
        var victim=EntityType.COW.create(h.getLevel());
        var second=EntityType.COW.create(h.getLevel());
        victim.addEffect(new MobEffectInstance(MobEffects.REGENERATION,500,3));
        invoke(-1,()->{
            boost(173);
            actor.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,60),actor);
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,80,1),actor);
            second.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,300,4),actor);
            victim.addEffect(new MobEffectInstance(MobEffects.REGENERATION,20,1),actor);
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,72),other);
        });
        speed(actor,user ? 173 : 0,"press user");
        h.assertTrue(actor.removeEffect(MobEffects.WEAKNESS),"Press lost its other effect");
        var effect=victim.getEffect(MobEffects.MOVEMENT_SPEED);
        h.assertTrue(target ? effect!=null && effect.getDuration()==80 && effect.getAmplifier()==1 : effect==null,
                "Press changed the wrong target "+effect);
        h.assertTrue(second.hasEffect(MobEffects.MOVEMENT_SPEED)==target,"Only first target changed");
        h.assertTrue(victim.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),"Foreign source was suppressed");
    }

    void phases() {
        press(true,true);
        var slots=HitEffects.slots(h.getLevel(),tool,Part.USE_STATUS);
        h.assertTrue(slots.equals(java.util.Set.of(USER,TARGET,"user/minecraft:weakness")),
                "Participant, rejected status or unrelated source leaked "+slots);
        var paper=take(h,source,"use_status/item",USER);
        press(false,true);
        begin();
        hold(3,63,true);
        actor.stopUsingItem();
        invoke(5,()->boost(105));
        speed(actor,105,"press cut affected release");
        var stick=mount(paper);
        speed(other,173,"transferred press");
        h.assertTrue(!other.hasEffect(MobEffects.WEAKNESS)
                && HitEffects.slots(h.getLevel(),stick,Part.USE_STATUS).isEmpty(),"Replayed or learned unrelated status");
        restore(stick,"use_status");
        press(true,true);
        var target=take(h,source,"use_status/item",TARGET);
        press(true,false);
        h.getLevel().setBlockAndUpdate(pos,Blocks.BRICKS.defaultBlockState());
        var floor=ConceptRules.block(actor,pos);
        give(h,floor,target);
        other.moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,0,0);
        other.move(MoverType.SELF,new Vec3(0,-.1,0));
        var applied=other.getEffect(MobEffects.MOVEMENT_SPEED);
        h.assertTrue(applied!=null && applied.getDuration()==80 && applied.getAmplifier()==1
                && !actor.hasEffect(MobEffects.MOVEMENT_SPEED),"Wrong visitor or original target retained");
        other.removeEffect(MobEffects.MOVEMENT_SPEED);
        ActionSites.stepped(h.getLevel(),pos,other);
        speed(other,0,"second step");
        give(h,source,take(h,floor,"take/use_status",""));
        press(true,true);
        h.assertTrue(!ToolRatings.altered(tool),"Press marker remained");
        System.out.println("USE_STATUS_PHASE controlled user=173 targets=80,300 visitor=80 weakness=kept rejected=ignored foreign=ignored held=63 release=105 step=1/0");
        h.succeed();
    }

    private void three(boolean middle) {
        begin();
        hold(1,41,true);
        hold(4,94,middle);
        hold(8,68,true);
        actor.stopUsingItem();
    }

    void waves() {
        three(true);
        String whole=USER+HeldPulse.suffix(UseEmissions.key(tool,Part.HOLD_STATUS));
        var middle=take(h,source,"hold_status/item",whole+"!4");
        h.assertTrue(HitEffects.slots(h.getLevel(),tool,Part.HOLD_STATUS).stream().noneMatch(whole::equals),
                "Single wave also offered whole sequence");
        three(false);
        var once=mount(middle);
        speed(other,94,"middle wave");
        h.assertTrue(!other.isUsingItem() && duration(once,other)==0,"Single wave entered continuous use");
        restore(once,"hold_status");
        three(true);
        var sheet=take(h,source,"hold_status/item",whole);
        begin();
        hold(1,41,false);
        hold(4,94,false);
        hold(8,68,false);
        actor.stopUsingItem();
        var stick=mount(sheet);
        h.assertTrue(other.getUseItem()==stick,"Wooden stick did not start the sequence");
        speed(other,0,"before first wave");
        for (int i=1;i<=8;i++) {
            stick.onUseTick(other.level(),other,duration(stick,other)-i+1);
            speed(other,switch (i) { case 1 -> 41; case 4 -> 94; case 8 -> 68; default -> 0; },"replay tick "+i);
        }
        other.stopUsingItem();
        h.assertTrue(HitEffects.slots(h.getLevel(),stick,Part.HOLD_STATUS).isEmpty(),"Graft learned a second copy");
        restore(stick,"hold_status");
        h.assertTrue(duration(stick,other)==0,"Former stick still holds");
        three(true);
        System.out.println("USE_STATUS_WAVES controlled ticks=1,4,8 durations=41,94,68 middle=111/101/111 stick=94 stream=000/111");
        h.succeed();
    }

    void releaseTiming() {
        invoke(5,()->boost(55));
        speed(actor,55,"first release");
        invoke(9,()->boost(129));
        speed(actor,129,"second release");
        var suffix="@5"+ReleaseSamples.mode(UseEmissions.key(tool,Part.RELEASE_STATUS));
        var shortRelease=take(h,source,"release_status/item",USER+suffix);
        h.assertTrue(!HitEffects.slots(h.getLevel(),tool,Part.RELEASE_STATUS).contains(USER),
                "Parent remained cuttable with a missing charge");
        invoke(5,()->boost(55));
        speed(actor,0,"short release not severed");
        invoke(9,()->boost(129));
        speed(actor,129,"other charge changed");
        invoke(-1,()->boost(173));
        speed(actor,173,"press changed");
        var stick=mount(shortRelease);
        speed(other,55,"short release on stick");
        restore(stick,"release_status");
        invoke(5,()->boost(55));
        speed(actor,55,"short release not restored");
        System.out.println("USE_STATUS_RELEASE controlled 5t=55/0/55 9t=129 press=173 stick=55");
        h.succeed();
    }
}
