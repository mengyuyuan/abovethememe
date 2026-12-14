package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class HitMediaGameTest {
    private static final String FLOP="minecraft:entity.guardian.flop";
    private static final String GUST="iceandfire:amphithere_gust";
    private static final String BLOCK="minecraft:item.shield.block";
    private static final String CLOUD="minecraft:cloud";
    private static final ToolRatings LAYER=new ToolRatings();

    private static ItemStack tool(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse("iceandfire:"+name)).orElseThrow());
    }
    private static Cow cow(ServerPlayer p) {
        var result=EntityType.COW.create(p.level());
        result.moveTo(p.getX(),p.getY(),p.getZ()+1,0,0);
        return result;
    }
    private static ItemStack take(GameTestHelper h,Focus f,String path,String id) {
        var rows=ConceptRules.entries(f);
        var row=rows.stream().filter(r->!r.severed() && r.keyId().startsWith(ToolRatings.PREFIX+path+"/")
                && r.keyId().endsWith(id)).findFirst().orElseThrow(()->new AssertionError(
                        "Missing "+path+" "+id+" from "+rows.stream().map(r->r.keyId()).toList()));
        String key=row.keyId().substring(ToolRatings.PREFIX.length());
        var paper=LAYER.cut(f,key);
        h.assertTrue(!paper.isEmpty() && LAYER.cut(f,key).isEmpty(),"Duplicate "+key);
        return paper;
    }
    private static void give(GameTestHelper h,Focus f,ItemStack paper) {
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty(),"Cannot apply "+ConceptRules.key(paper));
    }

    public static final class HitMediaWitness implements AutoCloseable {
        final ServerLevel level;
        final ServerPlayer viewer;
        final ArrayList<String> sounds=new ArrayList<>();
        final ArrayList<ClientboundLevelParticlesPacket> particles=new ArrayList<>();
        Vec3 point;
        float volume,pitch;
        HitMediaWitness(ServerPlayer source) {
            level=source.serverLevel();
            var profile=new GameProfile(UUID.randomUUID(),"ViewHit");
            viewer=new ServerPlayer(level.getServer(),level,profile,net.minecraft.server.level.ClientInformation.createDefault());
            viewer.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),
                    new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND) {
                        private final io.netty.channel.embedded.EmbeddedChannel local=new io.netty.channel.embedded.EmbeddedChannel();
                        @Override public io.netty.channel.Channel channel() { return local; }
                    },viewer,net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false)) {
                @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {
                    if (packet instanceof ClientboundLevelParticlesPacket burst) particles.add(burst);
                }
            };
            viewer.moveTo(source.getX(),source.getY(),source.getZ());
            level.players().add(viewer);
            NeoForge.EVENT_BUS.register(this);
        }
        @SubscribeEvent(priority=EventPriority.LOWEST)
        public void noteHitSound(PlayLevelSoundEvent e) {
            if (e.isCanceled() || e.getLevel()!=level || e.getSound()==null) return;
            String id=BuiltInRegistries.SOUND_EVENT.getKey(e.getSound().value()).toString();
            if (!id.equals(FLOP) && !id.equals(GUST) && !id.equals(BLOCK) && !id.equals("minecraft:entity.zombie.infect") && !id.equals("minecraft:entity.arrow.shoot")) return;
            point=e instanceof PlayLevelSoundEvent.AtEntity at ? at.getEntity().position()
                    : ((PlayLevelSoundEvent.AtPosition)e).getPosition();
            sounds.add(id);
            volume=e.getNewVolume();
            pitch=e.getNewPitch();
        }
        void expect(GameTestHelper h,int clouds,String... names) {
            long actual=particles.stream().filter(p->p.getParticle()==ParticleTypes.CLOUD).count();
            h.assertTrue(sounds.equals(java.util.List.of(names)) && actual==clouds,"Sounds "+sounds+" clouds="+actual);
            particles.clear();
            sounds.clear();
        }
        public void close() {
            NeoForge.EVENT_BUS.unregister(this);
            level.players().remove(viewer);
        }
    }

    @GameTest(template="arena",batch="hit_media",timeoutTicks=140)
    public static void paddleLosesOnlyItsFlop(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(3));
            var s=tool("hippocampus_slapper");
            var src=held(p,s);
            p.setItemInHand(MAIN_HAND,s);
            try (var probe=new HitMediaWitness(p)) {
                p.attack(cow(p));
                probe.expect(h,0,FLOP);
                var friend=ConceptRules.entity(p,q);
                give(h,friend,take(h,src,"hit_sound/item",FLOP));
                var target=cow(p);
                p.attack(target);
                probe.expect(h,0);
                h.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && target.hasEffect(MobEffects.CONFUSION),
                        "Sound cut removed a status");
                q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                var victim=cow(q);
                q.attack(victim);
                probe.expect(h,0,FLOP);
                h.assertTrue(probe.point.distanceToSqr(victim.position())<.001 && probe.volume==3 && probe.pitch==1
                        && !victim.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && !victim.hasEffect(MobEffects.CONFUSION),
                        "Wrong sound placement or effects "+probe.point+" "+probe.volume+" "+probe.pitch);
                give(h,src,take(h,friend,"take/hit_sound",""));
                p.attack(cow(p));
                probe.expect(h,0,FLOP);
                h.assertTrue(!ToolRatings.altered(s),"Flop did not return");
                System.out.println("MEDIA_PADDLE original=flop+slow+nausea cut=slow+nausea friend=flop volume=3 pitch=1 restored=once");
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_media",timeoutTicks=140)
    public static void separateGustShieldAndTwentyClouds(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var s=tool("amphithere_macuahuitl");
            var src=held(p,s);
            p.setItemInHand(MAIN_HAND,s);
            try (var probe=new HitMediaWitness(p)) {
                s.hurtEnemy(cow(p),p);
                probe.expect(h,20,GUST,BLOCK);
                var gust=take(h,src,"hit_sound/item",GUST);
                s.hurtEnemy(cow(p),p);
                probe.expect(h,20,BLOCK);
                var mist=take(h,src,"hit_particle/item",CLOUD);
                var shield=take(h,src,"hit_sound/item",BLOCK);
                var still=cow(p);
                s.hurtEnemy(still,p);
                probe.expect(h,0);
                h.assertTrue(still.getDeltaMovement().lengthSqr()>.01,"Media cut removed launch");
                var stick=new ItemStack(Items.STICK);
                give(h,held(p,stick),mist);
                stick=com.abovethememe.port.StackData.load(com.abovethememe.port.StackData.serializeNBT(stick));
                p.setItemInHand(MAIN_HAND,stick);
                var victim=cow(p);
                victim.moveTo(p.getX()+5,p.getY(),p.getZ(),0,0);
                MiningGrants.hit(p,victim);
                h.assertTrue(victim.getDeltaMovement().lengthSqr()==0 && probe.particles.stream()
                        .allMatch(a->a.getCount()==0 && a.getMaxSpeed()==1 && a.getX()>p.getX()+1),
                        "Cloud lost velocity or brought launch");
                probe.expect(h,20);
                var floor=ConceptRules.block(p,pos.below());
                h.getLevel().setBlockAndUpdate(pos.below(),Blocks.BRICKS.defaultBlockState());
                give(h,floor,gust);
                p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                p.attack(cow(p));
                probe.expect(h,0,GUST);
                give(h,src,take(h,floor,"take/hit_sound",""));
                give(h,src,shield);
                give(h,src,take(h,held(p,stick),"take/hit_particle",""));
                p.setItemInHand(MAIN_HAND,s);
                s.hurtEnemy(cow(p),p);
                probe.expect(h,20,GUST,BLOCK);
                h.assertTrue(!ToolRatings.altered(s),"Unreturned media");
                System.out.println("MEDIA_GUST gust=brick shield=separate clouds=20 saved_stick=20 original=launch restored=all");
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_media",timeoutTicks=140)
    public static void takeFromHitPaperAndGiveToApple(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var s=tool("amphithere_macuahuitl");
            var src=held(p,s);
            p.setItemInHand(MAIN_HAND,s);
            try (var probe=new HitMediaWitness(p)) {
                s.hurtEnemy(cow(p),p);
                probe.expect(h,20,GUST,BLOCK);
                var parent=take(h,src,"on_hit/item","");
                var self=ConceptRules.self(p);
                give(h,self,parent);
                p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                var full=cow(p);
                MiningGrants.hit(p,full);
                probe.expect(h,20,GUST,BLOCK);
                h.assertTrue(full.getDeltaMovement().lengthSqr()>.01,"Complete graft lost launch");
                parent=take(h,self,"take/on_hit","");
                var cloudPaper=take(h,held(p,parent),"hit_particle/hit/paper",CLOUD);
                give(h,self,parent);
                var sound=take(h,self,"hit_sound/hit/on_hit",GUST);
                p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                MiningGrants.hit(p,cow(p));
                probe.expect(h,0,BLOCK);
                give(h,src,take(h,self,"take/on_hit",""));
                p.setItemInHand(MAIN_HAND,s);
                s.hurtEnemy(cow(p),p);
                probe.expect(h,0,BLOCK);
                give(h,src,sound);
                var apple=new ItemStack(Items.APPLE);
                give(h,held(p,apple),cloudPaper);
                finish(p,apple);
                probe.expect(h,20);
                h.assertTrue(apple.isEmpty() && !p.hasEffect(MobEffects.CONFUSION),"Meal did not consume");
                System.out.println("MEDIA_PARENT complete=all paper=clouds body=gust returned=shield apple=20");
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_media",timeoutTicks=140)
    public static void otherEmitterAndParticleOptions(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var s=tool("hippocampus_slapper");
            ConceptRules.write(s).putString("mode","hit_media_scope");
            p.setItemInHand(MAIN_HAND,s);
            var victim=cow(p);
            var other=cow(p);
            try (var probe=new HitMediaWitness(p)) {
                HitEffects.call(s,p,victim,true,()->{
                    other.playSound(SoundEvents.GUARDIAN_FLOP,2,1);
                    victim.playSound(SoundEvents.SHIELD_BLOCK,1,1);
                    h.getLevel().sendParticles(DustParticleOptions.REDSTONE,victim.getX(),victim.getY()+1,
                            victim.getZ(),7,.1,.2,.3,.04);
                    h.getLevel().sendParticles(ParticleTypes.CLOUD,victim.getX(),victim.getY(),
                            victim.getZ(),0,0,0,1,.5);
                    return true;
                });
                probe.expect(h,1,FLOP,BLOCK);
                h.assertTrue(HitEffects.slots(h.getLevel(),s,ToolRatings.Part.SOUND).equals(java.util.Set.of(BLOCK)),
                        "Adjacent sound attributed");
                var src=held(p,s);
                take(h,src,"hit_sound/item",BLOCK);
                HitEffects.call(s,p,victim,true,()->{
                    other.playSound(SoundEvents.SHIELD_BLOCK,1,1);
                    victim.playSound(SoundEvents.SHIELD_BLOCK,1,1);
                    return true;
                });
                probe.expect(h,0,BLOCK);
                var stick=new ItemStack(Items.STICK);
                give(h,held(p,stick),take(h,src,"hit_particle/item",CLOUD));
                give(h,held(p,stick),take(h,src,"hit_particle/item","minecraft:dust"));
                p.setItemInHand(MAIN_HAND,stick);
                victim.moveTo(p.getX()+1,p.getY(),p.getZ(),0,0);
                var outer=tool("hippocampus_slapper");
                ConceptRules.write(outer).putString("mode","outer_media");
                p.setItemInHand(MAIN_HAND,outer);
                HitEffects.call(outer,p,victim,true,()->{
                    p.setItemInHand(MAIN_HAND,stick);
                    MiningGrants.hit(p,victim);
                    return true;
                });
                h.assertTrue(HitEffects.slots(h.getLevel(),outer,ToolRatings.Part.PARTICLE).isEmpty(),"Learned a replay");
                var dust=probe.particles.stream().filter(a->a.getParticle() instanceof DustParticleOptions).findFirst().orElseThrow();
                var cloud=probe.particles.stream().filter(a->a.getParticle()==ParticleTypes.CLOUD).findFirst().orElseThrow();
                h.assertTrue(dust.getCount()==7 && dust.getXDist()==.1f && dust.getZDist()==.3f &&
                        dust.getMaxSpeed()==.04f && Math.abs(cloud.getXDist()-1)<.001 &&
                        Math.abs(cloud.getZDist())<.001 && cloud.getMaxSpeed()==.5f &&
                        Math.abs(cloud.getX()-victim.getX())<.001,"Direction or spread lost");
                System.out.println("MEDIA_SCOPE same_position=isolated replay=ignored dust=7 directed=east speed=0.5");
            }
            h.succeed();
        });
    }
}
