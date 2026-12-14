package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.HitMediaGameTest.HitMediaWitness;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.HeldPulseGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class HeldPulseGameTestCases {
    private static final String SOUND="minecraft:entity.arrow.shoot";

    private static void start(GameTestHelper h,ServerPlayer p,ItemStack s) {
        p.stopUsingItem();
        p.setItemInHand(MAIN_HAND,s);
        p.getCooldowns().removeCooldown(s.getItem());
        s.use(p.level(),p,MAIN_HAND);
        h.assertTrue(p.getUseItem()==s,"Did not start holding "+s);
    }

    private static void tick(ServerPlayer p,ItemStack s,int elapsed) {
        s.onUseTick(p.level(),p,duration(s,p)-elapsed);
    }

    private static Entity count(GameTestHelper h,Vec3 at,LivingEntity actor,boolean borrowed,int expected) {
        var shots=h.getLevel().getEntitiesOfClass(Entity.class,new AABB(at,at).inflate(3),
                e->!e.isRemoved() && BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals(SHOT));
        h.assertTrue(shots.size()==expected,"Expected "+expected+" "+SHOT+" near "+at+", got "+shots.size());
        for (var e:shots) {
            h.assertTrue(KnifeCombatMemory.isReplay(e)==borrowed && (actor==null || ShotOwner.belongs(e,actor.getUUID())),
                    "Wrong replay flag or owner "+e);
            e.discard();
        }
        return shots.isEmpty() ? null : shots.get(0);
    }

    private static String suffix(ItemStack s,Part part) {
        return HeldPulse.suffix(UseEmissions.key(s,part));
    }

    private static Entity one(GameTestHelper h,ServerPlayer p,ItemStack s,boolean present) {
        start(h,p,s);
        for (int i=0;i<=FIRST;i++) tick(p,s,i);
        p.stopUsingItem();
        return count(h,p.position(),p,false,present ? 1 : 0);
    }

    static void modes(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(2));
        var s=donor();
        var from=held(p,s);
        variant(s,true);
        var pulse=one(h,p,s,true);
        var mark=modeOf(pulse);
        var sheet=take(h,from,"hold_shot/item",SHOT+suffix(s,Part.HOLD_SHOT));
        one(h,p,s,false);
        variant(s,false);
        one(h,p,s,true);
        h.assertTrue(ConceptRules.entries(from).stream().anyMatch(e->!e.severed()
                && e.keyId().startsWith(ToolRatings.PREFIX+"hold_shot/item/")),"Second mode was also removed");
        variant(s,true);
        one(h,p,s,false);
        var host=new ItemStack(Items.STICK);
        give(h,held(p,host),sheet);
        start(h,q,host);
        if (FIRST>0) tick(q,host,0);
        var replay=count(h,q.position(),q,true,1);
        h.assertTrue(mark.equals(modeOf(replay)),"Changed projectile mode "+mark+" -> "+modeOf(replay));
        q.stopUsingItem();
        give(h,from,take(h,held(p,host),"take/hold_shot",""));
        one(h,p,s,true);
        h.assertTrue(!ToolRatings.altered(s),"Mode marker remained");
        System.out.println("HELD_MODE "+SHOT+" sample="+mark+" selected=1/0/0/1 other=1 borrowed=1");
        h.succeed();
    }

    static void stream(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(3));
        var s=donor();
        var from=held(p,s);
        long before=resource(s);
        start(h,p,s);
        int events=0;
        for (int i=0;i<=5;i++) {
            tick(p,s,i);
            int expected=i>=FIRST && (i-FIRST)%EVERY==0 ? 1 : 0;
            count(h,p.position(),p,false,expected);
            events+=expected;
        }
        p.stopUsingItem();
        h.assertTrue(before-resource(s)==events,"Donor cost "+before+" -> "+resource(s));
        var shot=take(h,from,"hold_shot/item",SHOT+suffix(s,Part.HOLD_SHOT));
        start(h,p,s);
        for (int i=0;i<=FIRST;i++) tick(p,s,i);
        p.stopUsingItem();
        count(h,p.position(),null,false,0);
        h.assertTrue(before-resource(s)==events+1,"Cut erased resource use");
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),shot);
        stick=reload(stick);
        q.setYRot(-90);
        start(h,q,stick);
        for (int i=0;i<=5;i++) {
            if (i!=0) tick(q,stick,i-1);
            var e=count(h,q.position(),q,true,i>=FIRST && (i-FIRST)%EVERY==0 ? 1 : 0);
            if (e!=null) h.assertTrue(e.getDeltaMovement().x>0,"Wrong direction "+e.getDeltaMovement());
        }
        q.stopUsingItem();
        for (int i=5;i<9;i++) tick(q,stick,i);
        count(h,q.position(),null,true,0);
        h.assertTrue(HitEffects.slots(h.getLevel(),stick,Part.HOLD_SHOT).isEmpty(),"Host learned its own replay");
        give(h,from,take(h,held(p,stick),"take/hold_shot",""));
        h.assertTrue(duration(stick,q)==0,"Lingering use action");
        start(h,p,s);
        for (int i=0;i<=FIRST;i++) tick(p,s,i);
        count(h,p.position(),p,false,1);
        p.stopUsingItem();
        System.out.println("HELD_STREAM "+SHOT+" first="+FIRST+" period="+EVERY+" counts="+events+"/0/"+events+" release=0 return=1 spent="+(before-resource(s)));
        h.succeed();
    }

    static void hosts(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(2));
        var s=donor();
        ConceptRules.write(s).putString("mode","host_test");
        start(h,p,s);
        for (int i=0;i<=FIRST;i++) tick(p,s,i);
        p.stopUsingItem();
        count(h,p.position(),p,false,1);
        var friend=ConceptRules.entity(p,q);
        give(h,friend,take(h,held(p,s),"hold_shot/item",SHOT+suffix(s,Part.HOLD_SHOT)));
        var spec=NativeMobMechanicEngine.collectAllAvailableActiveSkills(q).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,q,spec),"No held skill");
        count(h,q.position(),q,true,1);
        var hen=EntityType.CHICKEN.create(level);
        hen.moveTo(p.getX(),p.getY(),p.getZ()+1,0,0);
        var bird=ConceptRules.entity(p,hen);
        give(h,bird,take(h,friend,"take/hold_shot",""));
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,q,spec),"Stale cast");
        ActionRoutes.natural(hen,false);
        count(h,hen.position(),hen,true,1);
        level.setBlockAndUpdate(pos,Blocks.BRICKS.defaultBlockState());
        var wall=ConceptRules.block(p,pos).on(Direction.EAST);
        give(h,wall,take(h,bird,"take/hold_shot",""));
        level.setBlockAndUpdate(pos.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        ActionSites.power(level,pos);
        ActionSites.power(level,pos);
        var out=count(h,Vec3.atCenterOf(pos),null,true,1);
        h.assertTrue(out.getDeltaMovement().x>0,"Wrong block face "+out.getDeltaMovement());
        var apple=new ItemStack(Items.APPLE);
        give(h,held(p,apple),take(h,wall,"take/hold_shot",""));
        q.getFoodData().setFoodLevel(8);
        start(h,q,apple);
        tick(q,apple,0);
        tick(q,apple,1);
        q.stopUsingItem();
        count(h,q.position(),null,true,0);
        finish(q,apple);
        count(h,q.position(),q,true,1);
        h.assertTrue(apple.isEmpty(),"No cost");
        System.out.println("HELD_HOSTS "+SHOT+" skill=1 stale=0 chicken=1 power=1/0 eat=0/1");
        h.succeed();
    }

    private static void effect(ServerPlayer p,ItemStack stack,int tick,Runnable action) {
        int left=duration(stack,p)-tick;
        try (var scope=AbilitySource.enter(p,stack,left)) {
            UseEmissions.tick(stack,p,left,action);
        }
    }

    static void split(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(2));
        var s=donor();
        ConceptRules.write(s).putString("mode","split");
        var from=held(p,s);
        start(h,p,s);
        var other=donor();
        ConceptRules.write(other).putString("mode","split");
        start(h,q,other);
        try (var witness=new HitMediaWitness(p)) {
            Runnable cloud=()->level.sendParticles(ParticleTypes.CLOUD,p.getX(),p.getEyeY(),p.getZ(),0,.25,.15,0,1);
            Runnable sound=()->level.playSound(null,p.getX(),p.getY(),p.getZ(),SoundEvents.ARROW_SHOOT,net.minecraft.sounds.SoundSource.PLAYERS,1,1);
            effect(p,s,1,cloud);
            effect(p,s,2,()->{sound.run();p.push(0,.3,0);});
            effect(q,other,6,cloud);
            effect(p,s,4,cloud);
            effect(p,s,6,()->{sound.run();p.push(0,.3,0);});
            witness.expect(h,3,SOUND,SOUND);
            var smoke=take(h,from,"hold_particle/item","minecraft:cloud"+suffix(s,Part.HOLD_PARTICLE));
            var lift=take(h,from,"hold_motion/item","/user/y"+suffix(s,Part.HOLD_MOTION));
            p.setDeltaMovement(Vec3.ZERO);
            effect(p,s,10,()->{cloud.run();p.push(0,.3,0);sound.run();});
            witness.expect(h,0,SOUND);
            expect(h,p,Vec3.ZERO,"Lift remained");
            var tone=take(h,from,"hold_sound/item",SOUND+suffix(s,Part.HOLD_SOUND));
            effect(p,s,11,sound);
            witness.expect(h,0);
            UseEmissions.invoke(s,p,false,true,()->{cloud.run();return true;});
            UseEmissions.invoke(s,p,true,true,()->{cloud.run();return true;});
            witness.expect(h,2);
            var bone=new ItemStack(Items.BONE);
            var host=held(p,bone);
            give(h,host,smoke);
            give(h,host,lift);
            give(h,host,tone);
            q.setDeltaMovement(Vec3.ZERO);
            start(h,q,bone);
            witness.expect(h,0);
            for (int i=1;i<=7;i++) {
                tick(q,bone,i-1);
                witness.expect(h,i%3==1 ? 1 : 0,i%4==2 ? new String[]{SOUND} : new String[0]);
                expect(h,q,new Vec3(0,i<2 ? 0 : i<6 ? .3 : .6,0),"Held lift "+i);
            }
            give(h,from,take(h,host,"take/hold_particle",""));
            tick(q,bone,7);
            tick(q,bone,8);
            tick(q,bone,9);
            witness.expect(h,0,SOUND);
            give(h,from,take(h,host,"take/hold_sound",""));
            give(h,from,take(h,host,"take/hold_motion",""));
            q.stopUsingItem();
            effect(p,s,12,()->{cloud.run();sound.run();p.push(0,.3,0);});
            witness.expect(h,1,SOUND);
            expect(h,p,new Vec3(0,.3,0),"Lift restore");
            p.stopUsingItem();
        }
        System.out.println("HELD_SPLIT controlled cloud=1,4,7 lift=2,6 sound=2,6,10 press/release=1/1 midcut=ok");
        h.succeed();
    }

    private static void three(GameTestHelper h,ServerPlayer p,ItemStack s,boolean missing) {
        start(h,p,s);
        for (int i=0;i<=FIRST+2*EVERY;i++) {
            tick(p,s,i);
            boolean due=i>=FIRST && (i-FIRST)%EVERY==0;
            count(h,p.position(),p,false,due && !(missing && i==FIRST+EVERY) ? 1 : 0);
        }
        p.stopUsingItem();
    }

    private static OpenTraitSeverScreenPacket.TraitEntry middle(GameTestHelper h,RuleLayer.Focus focus,boolean cut) {
        var entries=ConceptRules.extend(focus,java.util.List.of());
        var pkt=new OpenTraitSeverScreenPacket(focus.mode(),0,BlockPos.ZERO,focus.stack(),"Cycles","qa",20,20,1,0,entries);
        var buf=wire(h);
        try {
            OpenTraitSeverScreenPacket.encode(pkt,buf);
            var list=new java.util.ArrayList<>(OpenTraitSeverScreenPacket.decode(buf).entries());
            var menu=new WavePicker();
            var page=list.stream().filter(e->WavePicker.page(e) && e.keyId().startsWith("tool_rating:hold_shot/"))
                    .findFirst().orElseThrow();
            int total=list.size();
            int index=list.indexOf(page);
            h.assertTrue(menu.toggle(page),"Not a wave menu");
            menu.expand(list);
            h.assertTrue(list.size()==total+3 && menu.caption(page).equals("收起"),"Menu did not expand "+list.size()+"/"+total);
            for (int i=0;i<3;i++) {
                var row=list.get(index+1+i);
                h.assertTrue(row.keyId().endsWith("!"+(FIRST+i*EVERY)) && row.severed()==(cut && i==1)
                        && row.traitBit()==0,"Wrong wave "+row);
            }
            return list.get(index+2);
        } finally { buf.release(); }
    }

    static void oneWave(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(2));
        var s=donor();
        ConceptRules.write(s).putString("mode","middle");
        var f=held(p,s);
        three(h,p,s,false);
        var row=middle(h,f,false);
        var all=row.keyId().substring(ToolRatings.PREFIX.length(),row.keyId().lastIndexOf('!'));
        var packet=new SeverTraitRequestPacket(f.mode(),0,f.pos(),row.kind(),row.traitBit(),row.keyId(),0);
        h.assertTrue(ConceptRules.cut(f,packet) && !ConceptRules.cut(f,packet),"Stale single request");
        h.assertTrue(new ToolRatings().cut(f,all).isEmpty(),"Stale whole request");
        var inv=p.getInventory();
        ItemStack sheet=ItemStack.EMPTY;
        for (int i=0;i<inv.getContainerSize();i++) {
            if (ConceptRules.key(inv.getItem(i)).startsWith(ToolRatings.PREFIX+"hold_shot/")) {
                sheet=inv.removeItemNoUpdate(i);
                break;
            }
        }
        h.assertTrue(!sheet.isEmpty(),"Missing wave sheet");
        three(h,p,s,true);
        middle(h,f,true);
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),reload(sheet));
        q.setItemInHand(MAIN_HAND,stick);
        stick.use(q.level(),q,MAIN_HAND);
        h.assertTrue(!q.isUsingItem() && duration(stick,q)==0,"Single wave repeated");
        count(h,q.position(),q,true,1);
        give(h,f,take(h,held(p,stick),"take/hold_shot",""));
        h.assertTrue(!ToolRatings.altered(s),"Could not return middle wave");
        three(h,p,s,false);
        var apple=new ItemStack(Items.APPLE);
        give(h,held(p,apple),take(h,f,"hold_shot/item",SHOT+suffix(s,Part.HOLD_SHOT)+"!"+(FIRST+EVERY)));
        q.getFoodData().setFoodLevel(7);
        start(h,q,apple);
        q.stopUsingItem();
        count(h,q.position(),null,true,0);
        finish(q,apple);
        count(h,q.position(),q,true,1);
        System.out.println("WAVE_MIDDLE "+SHOT+" wire=3 middle="+(FIRST+EVERY)+" native=111/101/111 stick=1 apple=0/1 stale=blocked");
        h.succeed();
    }

    static void rhythm(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(2));
        var s=donor();
        ConceptRules.write(s).putString("mode","rhythm");
        var f=held(p,s);
        start(h,p,s);
        for (int t:new int[]{1,2,6,7,11,12}) {
            double strength=t%5==1 ? .25 : .875;
            effect(p,s,t,()->p.push(0,strength,0));
        }
        p.stopUsingItem();
        // A quick tap cannot replace an observed burst with just its first beat.
        start(h,p,s);
        effect(p,s,1,()->p.push(0,.25,0));
        p.stopUsingItem();
        var name="/user/y"+suffix(s,Part.HOLD_MOTION);
        var paper=take(h,f,"hold_motion/item",name);
        h.assertTrue(ConceptRules.entries(f).stream().noneMatch(r->r.keyId().contains(name+"!")),"Whole leaves children");
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),paper);
        stick=reload(stick);
        start(h,q,stick);
        for (int t=1;t<=22;t++) {
            q.setDeltaMovement(Vec3.ZERO);
            tick(q,stick,t-1);
            double y=t%5==1 ? .25 : t%5==2 ? .875 : 0;
            expect(h,q,new Vec3(0,y,0),"Irregular use tick "+t);
        }
        q.stopUsingItem();
        give(h,f,take(h,held(p,stick),"take/hold_motion",""));
        var strong=take(h,f,"hold_motion/item",name+"!2");
        start(h,p,s);
        for (int t:new int[]{1,2,6,7}) {
            p.setDeltaMovement(Vec3.ZERO);
            effect(p,s,t,()->p.push(0,.875,0));
            expect(h,p,new Vec3(0,t==2 ? 0 : .875,0),"Only remove exact tick "+t);
        }
        p.stopUsingItem();
        give(h,held(p,stick),strong);
        q.setDeltaMovement(Vec3.ZERO);
        stick.use(q.level(),q,MAIN_HAND);
        expect(h,q,new Vec3(0,.875,0),"Wrong individual impulse");
        var old=new net.minecraft.nbt.ListTag();
        var legacy=new net.minecraft.nbt.CompoundTag();
        legacy.putInt("above$firstTick",2);
        legacy.putInt("above$period",4);
        old.add(legacy);
        h.assertTrue(HeldWaves.due(old,2)!=null && HeldWaves.due(old,5)==null && HeldWaves.due(old,6)!=null,
                "Legacy hold changed");
        System.out.println("WAVE_RHYTHM controlled ticks=1,2,6,7,11,12 projected=16,17,21,22 lift=.25/.875 tap=preserved cut=2 legacy=ok");
        h.succeed();
    }

    private static void snow(GameTestHelper h,ServerPlayer user,boolean replay,int number) {
        var level=h.getLevel();
        var balls=level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Snowball.class,
                user.getBoundingBox().inflate(3),b->!b.isRemoved());
        h.assertTrue(balls.size()==number,"Volley expected "+number+" got "+balls.size());
        for (var ball:balls) {
            h.assertTrue(ball.getOwner()==user && KnifeCombatMemory.isReplay(ball)==replay
                    && Math.abs(ball.getDeltaMovement().length()-number)<1e-5,"Wrong wave payload "+ball);
            ball.discard();
        }
    }

    static void volleys(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(2));
        var s=donor();
        ConceptRules.write(s).putString("mode","volleys");
        start(h,p,s);
        for (int t:new int[]{0,2,7,9,14}) {
            int number=t%7==0 ? 1 : 2;
            effect(p,s,t,()->{
                for (int i=0;i<number;i++) {
                    var ball=EntityType.SNOWBALL.create(h.getLevel());
                    ball.setOwner(p);
                    ball.setPos(p.getX(),p.getEyeY(),p.getZ());
                    ball.setDeltaMovement(0,0,number);
                    h.assertTrue(h.getLevel().addFreshEntity(ball),"Missing snow");
                }
            });
            snow(h,p,false,number);
        }
        p.stopUsingItem();
        var f=held(p,s);
        var shot=take(h,f,"hold_shot/item","minecraft:snowball"+suffix(s,Part.HOLD_SHOT));
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),reload(shot));
        stick=reload(stick);
        start(h,q,stick);
        for (int t=0;t<=23;t++) {
            if (t>0) tick(q,stick,t-1);
            snow(h,q,true,t%7==0 ? 1 : t%7==2 ? 2 : 0);
        }
        q.stopUsingItem();
        give(h,f,take(h,held(p,stick),"take/hold_shot",""));
        var second=take(h,f,"hold_shot/item","minecraft:snowball"+suffix(s,Part.HOLD_SHOT)+"!2");
        give(h,held(p,stick),second);
        stick.use(q.level(),q,MAIN_HAND);
        snow(h,q,true,2);
        System.out.println("WAVE_VOLLEY controlled ticks=0,2,7,9,14 count=1/2 speed=1/2 selected=2 frozen=ok");
        h.succeed();
    }

    private static ItemStack separate(GameTestHelper h,RuleLayer.Focus host,int offset) {
        var options=ConceptRules.extend(host,java.util.List.of());
        var page=options.stream().filter(e->WavePicker.page(e) && e.keyId().contains("/wave@held"))
                .findFirst().orElseThrow();
        var pick=new WavePicker();
        pick.toggle(page);
        pick.expand(options);
        var entry=options.get(options.indexOf(page)+1+offset);
        h.assertTrue(!entry.severed(),"Wave already missing");
        String key=entry.keyId().substring(ToolRatings.PREFIX.length());
        var layer=new ToolRatings();
        var paper=layer.cut(host,key);
        h.assertTrue(!paper.isEmpty() && layer.cut(host,key).isEmpty(),"Missing or repeated wave");
        return paper;
    }

    static void recut(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(2));
        var s=donor();
        ConceptRules.write(s).putString("mode","recut");
        var from=held(p,s);
        three(h,p,s,false);
        var parent=take(h,from,"hold_shot/item",SHOT+suffix(s,Part.HOLD_SHOT));
        var page=held(p,parent);
        var second=separate(h,page,1);
        give(h,page,second);
        var stub=separate(h,page,1);
        var stick=new ItemStack(Items.STICK);
        var host=held(p,stick);
        give(h,host,reload(parent));
        start(h,q,stick);
        for (int i=0;i<=FIRST+2*EVERY;i++) {
            if (i>0) tick(q,stick,i-1);
            count(h,q.position(),q,true,i==FIRST || i==FIRST+2*EVERY ? 1 : 0);
        }
        q.stopUsingItem();
        give(h,host,stub);
        var detached=separate(h,host,1);
        var first=separate(h,host,0);
        var last=separate(h,host,2);
        var friend=ConceptRules.entity(p,q);
        give(h,friend,take(h,host,"take/hold_shot",""));
        q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        var spec=NativeMobMechanicEngine.collectAllAvailableActiveSkills(q).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(h.getLevel(),q,spec),"Empty parent repeated first pulse");
        count(h,q.position(),null,true,0);
        give(h,friend,last);
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(h.getLevel(),q,spec),"Last available wave missed");
        count(h,q.position(),q,true,1);
        give(h,friend,first);
        var remainder=take(h,friend,"take/hold_shot","");
        give(h,from,reload(remainder));
        three(h,p,s,true);
        give(h,from,detached);
        three(h,p,s,false);
        h.assertTrue(!ToolRatings.altered(s),"Lost hole when returning partial parent");
        System.out.println("WAVE_RECUT "+SHOT+" paper=101 stick=101 player=000/001 native=101/111 duplicate=blocked");
        h.succeed();
    }
}
