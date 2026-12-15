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

    private static void mode(GameTestHelper h,RuleLayer.Focus focus,int before) {
        var row=ConceptRules.entries(focus).stream().filter(WavePicker::cadence).findFirst().orElseThrow();
        h.assertTrue(row.keyId().endsWith("/"+before),"Wrong mode "+row);
        var packet=new SeverTraitRequestPacket(focus.mode(),0,focus.pos(),row.kind(),row.traitBit(),row.keyId(),0);
        h.assertTrue(ConceptRules.cut(focus,packet) && !ConceptRules.cut(focus,packet),"Old cadence request applied twice");
    }

    private static ItemStack recorded(GameTestHelper h,ServerPlayer p,String tag) {
        var s=donor();
        ConceptRules.write(s).putString("mode",tag);
        three(h,p,s,false);
        var paper=take(h,held(p,s),"hold_shot/item",SHOT+suffix(s,Part.HOLD_SHOT));
        mode(h,held(p,paper),0);
        return reload(paper);
    }

    private static void advance(GameTestHelper h,int time) {
        var level=h.getLevel();
        var data=ActionSites.get(level).pulses;
        int now=level.getServer().getTickCount()+time;
        data.tick(level,now);
        data.tick(level,now);
    }

    private static void roundTrip(GameTestHelper h) {
        var runs=ActionSites.get(h.getLevel()).pulses;
        var state=new net.minecraft.nbt.CompoundTag();
        runs.save(state);
        h.assertTrue(!state.isEmpty(),"Nothing persisted");
        var copy=new PulseRuns();
        copy.load(state.copy());
        var loaded=new net.minecraft.nbt.CompoundTag();
        copy.save(loaded);
        h.assertTrue(state.equals(loaded),"Lost paused or active wave data");
        runs.load(loaded);
    }

    static void relay(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.south(7));
        var self=ConceptRules.self(p);
        var paper=recorded(h,p,"transfer");
        give(h,self,paper);
        var spec=NativeMobMechanicEngine.collectAllAvailableActiveSkills(p).stream().filter(UseGrants::skill)
                .findFirst().orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,p,spec),"Full skill");
        var first=level.getEntitiesOfClass(Entity.class,new AABB(pos).inflate(2),e->!e.isRemoved()
                && BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals(SHOT));
        h.assertTrue(first.size()==1,"Missing first shot");
        var tail=take(h,self,"rest","");
        var stale=tail.copy();
        roundTrip(h);
        give(h,ConceptRules.entity(p,q),reload(tail));
        h.assertTrue(!ConceptRules.apply(self,stale),"Old ticket replayed");
        level.addNewPlayer(q);
        h.assertTrue(level.getEntity(q.getUUID())==q,"Recipient not present");
        var id=q.getUUID();
        int t=0;
        for (;t<EVERY-1;t++) advance(h,t+1);
        count(h,q.position(),null,true,0);
        level.removePlayerImmediately(q,Entity.RemovalReason.UNLOADED_WITH_PLAYER);
        roundTrip(h);
        for (int i=0;i<6;i++) advance(h,++t);
        count(h,q.position(),null,true,0);
        var back=player(h,pos.south(7));
        back.setUUID(id);
        level.addNewPlayer(back);
        try {
            h.assertTrue(level.getEntity(id)==back,"Returning player not tracked");
            for (int i=0;i<=EVERY+2;i++) {
                advance(h,++t);
                count(h,back.position(),back,true,i==0 || i==EVERY ? 1 : 0);
            }
            h.assertTrue(first.get(0).isAlive() && ShotOwner.belongs(first.get(0),p.getUUID()),"First changed owner");
            count(h,p.position(),p,true,1);
            h.assertTrue(ConceptRules.entries(ConceptRules.self(back)).stream()
                    .noneMatch(e->e.keyId().startsWith("tool_rating:rest/")),"Already finished");
        } finally { level.removePlayerImmediately(back,Entity.RemovalReason.DISCARDED); }
        System.out.println("RELAY_REST "+SHOT+" original=1 recipient=2 gap="+EVERY+" absent=6 tracked=return save=ok stale=blocked");
        h.succeed();
    }

    private static ItemStack takeTail(GameTestHelper h,ServerPlayer p) {
        var inv=p.getInventory();
        ItemStack tail=ItemStack.EMPTY;
        for (int i=0;i<inv.getContainerSize();i++) {
            if (PulseRuns.tail(ConceptRules.key(inv.getItem(i)))) {
                h.assertTrue(tail.isEmpty(),"Duplicate remainder");
                tail=inv.removeItemNoUpdate(i);
            }
        }
        h.assertTrue(!tail.isEmpty(),"No remainder paper");
        return tail;
    }

    // Use the same folded list and selection packet as the in-game menu. Only
    // unspent times should be selectable, even on a caster who owns the skill.
    private static ItemStack splitTail(GameTestHelper h,RuleLayer.Focus f,String type,int when) {
        var rows=ConceptRules.extend(f,java.util.List.of());
        var packet=new OpenTraitSeverScreenPacket(f.mode(),0,BlockPos.ZERO,f.stack(),"Tail","qa",20,20,1,0,rows);
        var buf=wire(h);
        try {
            OpenTraitSeverScreenPacket.encode(packet,buf);
            rows=new java.util.ArrayList<>(OpenTraitSeverScreenPacket.decode(buf).entries());
        } finally { buf.release(); }
        String prefix=ToolRatings.PREFIX+"hold_shot/"+type+"/";
        var page=rows.stream().filter(e->WavePicker.page(e) && e.keyId().startsWith(prefix)).findFirst().orElseThrow();
        var picker=new WavePicker();
        h.assertTrue(picker.toggle(page),"No remaining wave picker");
        picker.expand(rows);
        var active=rows.stream().filter(e->e.keyId().startsWith(prefix) && !e.severed()
                && !WavePicker.page(e) && e.keyId().contains("/wave@held!")).toList();
        h.assertTrue(active.size()==2 && active.get(0).keyId().endsWith("!"+(FIRST+EVERY))
                && active.get(1).keyId().endsWith("!"+(FIRST+2*EVERY)),"Wrong remaining times "+active);
        var row=active.stream().filter(e->e.keyId().endsWith("!"+when)).findFirst().orElseThrow();
        var request=new SeverTraitRequestPacket(f.mode(),0,f.pos(),row.kind(),row.traitBit(),row.keyId(),0);
        h.assertTrue(ConceptRules.cut(f,request) && !ConceptRules.cut(f,request),"Missing or duplicate tail selection");
        return reload(takeTail(h,f.actor()));
    }

    private static void splitTimes(GameTestHelper h,ServerPlayer p,ServerPlayer q,int selected) {
        roundTrip(h);
        count(h,p.position(),null,true,0);
        count(h,q.position(),null,true,0);
        for (int i=1;i<=2*EVERY+2;i++) {
            advance(h,i);
            count(h,p.position(),p,true,(i==EVERY || i==2*EVERY) && i!=selected ? 1 : 0);
            count(h,q.position(),q,true,i==selected ? 1 : 0);
        }
    }

    static void splitLive(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.south(7));
        var self=ConceptRules.self(p);
        give(h,self,recorded(h,p,"split_live"));
        var spec=NativeMobMechanicEngine.collectAllAvailableActiveSkills(p).stream().filter(UseGrants::skill)
                .findFirst().orElseThrow();
        level.addNewPlayer(p);
        level.addNewPlayer(q);
        try {
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,p,spec),"Could not launch live burst");
            var tail=splitTail(h,self,"running",FIRST+2*EVERY);
            var stale=tail.copy();
            roundTrip(h);
            give(h,ConceptRules.entity(p,q),tail);
            h.assertTrue(!ConceptRules.apply(self,stale),"Selected wave used twice");
            count(h,p.position(),p,true,1); // The first shot still belongs to p.
            splitTimes(h,p,q,2*EVERY);

            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,p,spec),"Second burst missing");
            count(h,p.position(),p,true,1);
            splitTimes(h,p,q,-1);
        } finally {
            level.removePlayerImmediately(q,Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(p,Entity.RemovalReason.DISCARDED);
        }
        System.out.println("SPLIT_REST_LIVE "+SHOT+" original=110 other=001 next=111 gap="+EVERY+" saved=1 stale=blocked");
        h.succeed();
    }

    static void splitHeld(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.south(7));
        var stick=new ItemStack(Items.STICK);
        var host=held(p,stick);
        give(h,host,recorded(h,p,"split_held"));
        mode(h,host,1);
        p.setItemInHand(MAIN_HAND,stick);
        level.addNewPlayer(p);
        level.addNewPlayer(q);
        try {
            for (boolean mounted:new boolean[]{false,true}) {
                stick.use(level,p,MAIN_HAND);
                count(h,p.position(),p,true,1);
                var tail=takeTail(h,p);
                var holder=tail;
                if (mounted) {
                    holder=new ItemStack(Items.BOOK);
                    give(h,held(p,holder),tail);
                }
                var stale=holder.copy();
                int selected=mounted ? EVERY : 2*EVERY;
                var piece=splitTail(h,held(p,holder),"resume",FIRST+selected);
                roundTrip(h);
                if (mounted) {
                    q.setItemInHand(MAIN_HAND,stale);
                    h.assertTrue(!UseGrants.held(q,stale),"Old book resumed the previous ticket");
                    var book=reload(holder);
                    p.setItemInHand(MAIN_HAND,book);
                    book.use(level,p,MAIN_HAND);
                    h.assertTrue(MiningGrants.on(book)==null,"Spent book still armed");
                    p.setItemInHand(MAIN_HAND,stick);
                } else {
                    h.assertTrue(!ConceptRules.apply(ConceptRules.self(q),stale),"Old two-wave paper still valid");
                    give(h,ConceptRules.self(p),reload(holder));
                }
                give(h,ConceptRules.entity(p,q),piece);
                splitTimes(h,p,q,selected);
            }
        } finally {
            level.removePlayerImmediately(q,Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(p,Entity.RemovalReason.DISCARDED);
        }
        System.out.println("SPLIT_REST_HELD "+SHOT+" paper=110/001 book=101/010 gap="+EVERY+" saved=1 stale=blocked");
        h.succeed();
    }

    static void splitBlock(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,3));
        var p=player(h,pos.south(5));
        var q=player(h,pos.south(8));
        var stick=new ItemStack(Items.STICK);
        var held=held(p,stick);
        give(h,held,recorded(h,p,"split_block"));
        mode(h,held,1);
        p.setItemInHand(MAIN_HAND,stick);
        level.addNewPlayer(q);
        try {
            stick.use(level,p,MAIN_HAND);
            count(h,p.position(),p,true,1);
            var book=new ItemStack(Items.BOOK);
            give(h,held(p,book),takeTail(h,p));
            var stale=book.copy();
            var tail=take(h,held(p,book),"take/hold_shot","");
            h.assertTrue(!UseGrants.held(q,stale),"Former host replayed before handoff");
            level.setBlockAndUpdate(pos,Blocks.BRICKS.defaultBlockState());
            level.setBlockAndUpdate(pos.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            var wall=ConceptRules.block(p,pos).on(Direction.EAST);
            give(h,wall,tail);
            var second=splitTail(h,ConceptRules.block(p,pos).on(Direction.UP),"resume",FIRST+EVERY);
            var apple=new ItemStack(Items.APPLE);
            give(h,held(p,apple),second);
            q.getFoodData().setFoodLevel(7);
            start(h,q,apple);
            q.stopUsingItem();
            ActionSites.power(level,pos);
            for (int i=1;i<=2*EVERY+2;i++) advance(h,i);
            count(h,Vec3.atCenterOf(pos),null,true,0);
            count(h,q.position(),null,true,0);
            level.removeBlock(pos.west(),false);
            ActionSites.power(level,pos);
            level.setBlockAndUpdate(pos.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            ActionSites.power(level,pos);
            ActionSites.power(level,pos);
            finish(q,apple);
            h.assertTrue(apple.isEmpty(),"Unspent apple");
            roundTrip(h);
            for (int i=1;i<=2*EVERY+2;i++) {
                advance(h,20+i);
                count(h,q.position(),q,true,i==EVERY ? 1 : 0);
                var next=count(h,Vec3.atCenterOf(pos),null,true,i==2*EVERY ? 1 : 0);
                if (i==2*EVERY) h.assertTrue(next.getDeltaMovement().x>0,"Changed block face during split");
            }
        } finally { level.removePlayerImmediately(q,Entity.RemovalReason.DISCARDED); }
        System.out.println("SPLIT_REST_BLOCK "+SHOT+" stale_book=0 cancel=0 held_signal=0 eaten=010 east=001");
        h.succeed();
    }

    static void latch(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.south(7));
        var stick=new ItemStack(Items.STICK);
        var held=held(p,stick);
        give(h,held,recorded(h,p,"catch"));
        mode(h,held,1);
        p.setItemInHand(MAIN_HAND,stick);
        stick.use(level,p,MAIN_HAND);
        count(h,p.position(),p,true,1);
        h.assertTrue(!p.isUsingItem(),"Catch repeated");
        var tail=takeTail(h,p);
        mode(h,held,2);
        h.assertTrue(UseGrants.canHold(stick),"Failed to restore original mode");
        var stale=tail.copy();
        var apple=new ItemStack(Items.APPLE);
        give(h,held(p,apple),reload(tail));
        h.assertTrue(!ConceptRules.apply(ConceptRules.self(p),stale),"Paper replay while attached to food");
        apple=reload(apple);
        q.getFoodData().setFoodLevel(7);
        start(h,q,apple);
        q.stopUsingItem();
        for (int i=1;i<=4;i++) advance(h,i);
        count(h,q.position(),null,true,0);
        var again=take(h,held(p,apple),"take/hold_shot","");
        h.assertTrue(PulseRuns.tail(ConceptRules.key(again)),"Remaining process became whole");
        give(h,held(p,apple),again);
        level.addNewPlayer(q);
        try {
            finish(q,apple);
            h.assertTrue(apple.isEmpty(),"No apple spent");
            count(h,q.position(),null,true,0);
            for (int i=1;i<=2*EVERY+2;i++) {
                advance(h,4+i);
                count(h,q.position(),q,true,i==EVERY || i==2*EVERY ? 1 : 0);
                count(h,p.position(),null,true,0);
            }
        } finally { level.removePlayerImmediately(q,Entity.RemovalReason.DISCARDED); }
        System.out.println("RELAY_CATCH "+SHOT+" stick=1 auto=1 apple=0/2 recut=ok mode=hold stale=blocked");
        h.succeed();
    }

    static void installation(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var hen=h.spawn(EntityType.CHICKEN,new BlockPos(5,4,9));
        hen.setNoAi(true);
        var bird=ConceptRules.entity(p,hen);
        give(h,bird,recorded(h,p,"lifetime"));
        ActionRoutes.natural(hen,false);
        count(h,hen.position(),hen,true,1);
        // Taking the ability changes the next trigger. It does not steal the
        // pending two waves from an independent, already started action.
        level.setBlockAndUpdate(pos,Blocks.BRICKS.defaultBlockState());
        var site=ConceptRules.block(p,pos).on(Direction.EAST);
        give(h,site,take(h,bird,"take/hold_shot",""));
        ActionRoutes.natural(hen,false);
        count(h,hen.position(),null,true,0);
        roundTrip(h);
        for (int i=1;i<=2*EVERY+1;i++) {
            advance(h,i);
            count(h,hen.position(),hen,true,i%EVERY==0 && i<=2*EVERY ? 1 : 0);
        }
        level.setBlockAndUpdate(pos.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        ActionSites.power(level,pos);
        ActionSites.power(level,pos);
        var shot=count(h,Vec3.atCenterOf(pos),null,true,1);
        h.assertTrue(shot.getDeltaMovement().x>0,"First not east");
        var tail=take(h,site,"rest","");
        var book=new ItemStack(Items.BOOK);
        give(h,held(p,book),tail);
        p.setItemInHand(MAIN_HAND,book);
        level.addNewPlayer(p);
        try {
            book.use(level,p,MAIN_HAND);
            book.use(level,p,MAIN_HAND);
            h.assertTrue(MiningGrants.on(book)==null,"Spent one-shot remains attached");
            for (int i=1;i<=2*EVERY+1;i++) {
                advance(h,10+i);
                count(h,p.position(),p,true,i%EVERY==0 && i<=2*EVERY ? 1 : 0);
            }
        } finally { level.removePlayerImmediately(p,Entity.RemovalReason.DISCARDED); }
        System.out.println("RELAY_ROUTE "+SHOT+" chicken=3 after_take=0 redstone=1 book=2 spent=clear");
        h.succeed();
    }

    private static void balls(GameTestHelper h,BlockPos pos,LivingEntity owner,int expected) {
        var balls=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.Snowball.class,
                new AABB(pos).inflate(3),e->!e.isRemoved());
        h.assertTrue(balls.size()==expected,"Clock expected "+expected+" near "+pos+" found "+balls.size());
        for (var ball:balls) {
            if (owner!=null) h.assertTrue(ball.getOwner()==owner,"Last owner did not change");
            ball.discard();
        }
    }

    // This case runs in its own batch. Only the server's level tick advances
    // the recording, including while the receiving animal is unloaded.
    static void clock(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var s=donor();
        ConceptRules.write(s).putString("mode","timed_removal");
        start(h,p,s);
        for (int t:new int[]{0,6,14}) {
            effect(p,s,t,()->{
                var ball=EntityType.SNOWBALL.create(level);
                ball.setOwner(p);
                ball.setPos(p.getX(),p.getEyeY(),p.getZ());
                ball.setDeltaMovement(0,0,.23);
                h.assertTrue(level.addFreshEntity(ball),"Could not show wave");
            });
            balls(h,pos,p,1);
        }
        p.stopUsingItem();
        var sheet=take(h,held(p,s),"hold_shot/item","minecraft:snowball"+suffix(s,Part.HOLD_SHOT));
        mode(h,held(p,sheet),0);
        level.setBlockAndUpdate(pos,Blocks.BRICKS.defaultBlockState());
        var wall=ConceptRules.block(p,pos).on(Direction.EAST);
        give(h,wall,sheet);
        level.setBlockAndUpdate(pos.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        ActionSites.power(level,pos);
        balls(h,pos,null,1);
        h.assertTrue(ConceptRules.extend(wall,java.util.List.of()).get(0).keyId().startsWith("tool_rating:rest/"),
                "Pending time not first in block menu");
        h.runAfterDelay(3,()->balls(h,pos,null,0));
        h.runAfterDelay(9,()->{
            balls(h,pos,null,1);
            level.removeBlock(pos,false);
            level.setBlockAndUpdate(pos,Blocks.BRICKS.defaultBlockState());
            var tails=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new AABB(pos).inflate(2),e->PulseRuns.tail(ConceptRules.key(e.getItem())));
            h.assertTrue(tails.size()==1,"Expected one unfinished process on break, got "+tails.size());
            var last=tails.get(0).getItem().copy();
            tails.get(0).discard();
            var cage=pos.south(7);
            var hen=h.spawn(EntityType.CHICKEN,new BlockPos(5,4,9));
            hen.setNoAi(true);
            hen.setNoGravity(true);
            give(h,ConceptRules.entity(p,hen),last);
            var tag=hen.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            hen.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            h.assertTrue(level.getEntity(hen.getUUID())==null,"Still tracked");
            h.runAfterDelay(9,()->{
                balls(h,pos,null,0);
                balls(h,cage,null,0);
                var back=EntityType.CHICKEN.create(level);
                back.load(tag);
                h.assertTrue(back.getUUID().equals(hen.getUUID()) && level.addFreshEntity(back),"Animal did not return");
                h.runAfterDelay(2,()->balls(h,cage,null,0));
                h.runAfterDelay(8,()->{
                    balls(h,cage,back,1);
                    balls(h,pos,null,0);
                    System.out.println("RELAY_CLOCK controlled server_ticks=0,6,14 block=2 broken_tail=1 absent=9 animal=1 replacement=0");
                    h.succeed();
                });
            });
        });
    }
}
