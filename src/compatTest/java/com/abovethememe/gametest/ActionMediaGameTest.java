package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer;
import com.abovethememe.core.conceptknife.ModMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import com.abovethememe.core.conceptknife.SkillChannels;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ActionMediaGameTest {
    private static final ResourceLocation PUFF = ResourceLocation.fromNamespaceAndPath("spore", "puff");
    private static final ResourceLocation SPORES = ResourceLocation.fromNamespaceAndPath("spore", "spore_particle");
    private static final ResourceLocation RING = ResourceLocation.fromNamespaceAndPath("cataclysm", "ring_0");

    private record Sound(Vec3 point, float volume, float pitch) {}

    /** The transport ends here. Capture the actual particle packets emitted by ServerLevel. */
    public static final class Listener extends ServerGamePacketListenerImpl {
        private final List<ClientboundLevelParticlesPacket> particles = new ArrayList<>();

        Listener(ServerLevel level, FakePlayer viewer) {
            super(level.getServer(), new Connection(PacketFlow.SERVERBOUND), viewer);
        }

        @Override
        public void send(Packet<?> packet) {
            if (packet instanceof ClientboundLevelParticlesPacket p) {
                var type = ForgeRegistries.PARTICLE_TYPES.getKey(p.getParticle().getType());
                if (SPORES.equals(type) || RING.equals(type)) particles.add(p);
            }
        }
    }

    @GameTest(template = "arena", batch = "knife_media_player", timeoutTicks = 80)
    public static void samePlayerSameTickSameProjectileDifferentLaunchSounds(GameTestHelper h) {
        var level = h.getLevel();
        var first = h.spawnWithNoFreeWill(EntityType.CHICKEN, 8,2,4);
        var second = h.spawnWithNoFreeWill(EntityType.CHICKEN, 8,2,9);
        var victim = h.spawnWithNoFreeWill(EntityType.COW, 13,2,6);
        var caster = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"MediaThrower"));
        caster.moveTo(first.getX()-4,first.getY(),first.getZ());
        var handler = new Listener(level,caster);
        var cutter = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"MediaPicker"));
        cutter.moveTo(caster.getX()+1,caster.getY(),caster.getZ());
        cutter.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        var splash = new SoundProbe(level,ResourceLocation.fromNamespaceAndPath("minecraft","entity.splash_potion.throw"));
        var lingering = new SoundProbe(level,ResourceLocation.fromNamespaceAndPath("minecraft","entity.lingering_potion.throw"));
        MinecraftForge.EVENT_BUS.register(splash);
        MinecraftForge.EVENT_BUS.register(lingering);
        try {
            // Both genuine potion items play their own sound BEFORE creating the same EntityType.POTION.
            caster.setItemInHand(InteractionHand.MAIN_HAND,PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION),Potions.POISON));
            handler.handleUseItem(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 1));
            String a = DynamicModBehaviorSniffer.observedVolley(caster);
            var cap = SeveredCapabilityProvider.get(caster).orElseThrow();
            var key = DynamicModBehaviorSniffer.collectObservedEntries(caster,cap).stream()
                    .filter(e -> e.keyId().startsWith("observed_volley|minecraft:potion|")).findFirst().orElseThrow().keyId();
            h.assertTrue(ModMechanicInspector.severNativeActiveSkill(level,caster,cap,key,cutter),"Cannot freeze splash potion");
            caster.setItemInHand(InteractionHand.OFF_HAND,PotionUtils.setPotion(new ItemStack(Items.LINGERING_POTION),Potions.POISON));
            handler.handleUseItem(new ServerboundUseItemPacket(InteractionHand.OFF_HAND, 2));
            String b = DynamicModBehaviorSniffer.observedVolley(caster);
            h.assertTrue(!a.isEmpty() && !b.isEmpty() && !a.equals(b) && splash.sounds.size()==1 && lingering.sounds.size()==1,
                    "Expected two distinct actual potion uses in one server tick");
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,first,victim,a), "Cannot replay splash");
            h.assertTrue(splash.sounds.size()==2 && lingering.sounds.size()==1
                    && splash.sounds.get(1).point.distanceToSqr(first.position()) < 1, "Splash replay inherited a lingering sound");
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,second,victim,b), "Cannot replay lingering");
            h.assertTrue(splash.sounds.size()==2 && lingering.sounds.size()==2
                    && lingering.sounds.get(1).point.distanceToSqr(second.position()) < 1, "Lingering replay inherited a splash sound");
            AboveTheMemeMod.LOGGER.info("MEDIA_VARIANTS sameTick=true type=minecraft:potion splash={} lingering={}",
                    splash.sounds.size(), lingering.sounds.size());
            h.succeed();
        } finally {
            MinecraftForge.EVENT_BUS.unregister(splash);
            MinecraftForge.EVENT_BUS.unregister(lingering);
            level.getEntitiesOfClass(Projectile.class,first.getBoundingBox().inflate(16),
                    p -> p.getOwner()==caster || p.getOwner()==first || p.getOwner()==second).forEach(Projectile::discard);
            first.discard();
            second.discard();
            victim.discard();
        }
    }

    public static final class CastHook {
        private final ServerLevel level;
        private final FakePlayer source;
        private final ParticleOptions ring;

        CastHook(ServerLevel level, FakePlayer source) throws ReflectiveOperationException {
            this.level = level;
            this.source = source;
            Class<?> type = Class.forName("com.github.L_Ender.cataclysm.client.particle.Options.RingParticleOptions");
            ring = (ParticleOptions)type.getConstructor(float.class,float.class,int.class,int.class,int.class,
                    int.class,float.class,float.class,boolean.class,int.class)
                    .newInstance(.75f,-.25f,28,201,164,63,.7f,8.25f,true,1);
        }

        @SubscribeEvent
        public void onUse(PlayerInteractEvent.RightClickItem event) {
            if (event.getEntity()!=source) return;
            // Real Forge callback around the item use. The extra particle and late
            // cue are supplied by this integration fixture, never by the recorder.
            level.sendParticles(ring,source.getX(),source.getEyeY(),source.getZ(),1,0,0,0,.25);
            play(.8f);
        }

        void play(float pitch) {
            level.playSound(null,source,ForgeRegistries.SOUND_EVENTS.getValue(PUFF),SoundSource.PLAYERS,.72f,pitch);
        }
    }

    @GameTest(template = "arena", batch = "knife_media_tail", timeoutTicks = 110)
    public static void registeredRingAndDelayedSoundFollowTheirNewCaster(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var host = h.spawnWithNoFreeWill(EntityType.CHICKEN, 8,2,4);
        var target = h.spawnWithNoFreeWill(EntityType.COW, 13,2,4);
        var player = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"MediaStages"));
        player.moveTo(host.getX()-4,host.getY(),host.getZ());
        var handler = new Listener(level,player);
        var hook = new CastHook(level,player);
        var sounds = new SoundProbe(level,PUFF);
        MinecraftForge.EVENT_BUS.register(hook);
        level.players().add(player);
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND,PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION),Potions.POISON));
            handler.handleUseItem(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND,1));
            h.assertTrue(handler.particles.size()==1 && handler.particles.get(0).getParticle().equals(hook.ring),
                    "The actual modded ring did not reach the observer");
        } finally {
            level.players().remove(player);
            MinecraftForge.EVENT_BUS.unregister(hook);
        }
        level.getEntitiesOfClass(Projectile.class,host.getBoundingBox().inflate(16),p -> p.getOwner()==player)
                .forEach(Projectile::discard);
        String frozen = DynamicModBehaviorSniffer.observedVolley(player);
        h.assertTrue(!frozen.isEmpty(), "No live cast was observed");
        h.runAfterDelay(29, () -> {
            hook.play(1.45f);
            level.players().add(player);
            MinecraftForge.EVENT_BUS.register(sounds);
            try {
                h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,host,target,frozen),"Failed to replay stages");
                h.assertTrue(handler.particles.size()==2 && near(host,handler.particles.get(1))
                        && handler.particles.get(1).getParticle().equals(hook.ring), "Ring codec lost custom fields");
                h.assertTrue(sounds.sounds.size()==1 && sounds.sounds.get(0).pitch==.8f,"Late sound played too early");
            } catch (RuntimeException | Error failure) {
                MinecraftForge.EVENT_BUS.unregister(sounds);
                throw failure;
            } finally {
                level.players().remove(player);
            }
            level.getEntitiesOfClass(Projectile.class,host.getBoundingBox().inflate(16),p -> p.getOwner()==host)
                    .forEach(Projectile::discard);
            host.setPos(host.position().add(0,0,5));
        });
        h.runAfterDelay(62, () -> {
            try {
                h.assertTrue(sounds.sounds.size()==2 && sounds.sounds.get(1).pitch==1.45f
                        && sounds.sounds.get(1).point.distanceToSqr(host.position())<1, "Lost or misplaced late sound");
                AboveTheMemeMod.LOGGER.info("MEDIA_STAGES ring={} fields=10 delay=29 retargeted=true", RING);
                h.succeed();
            } finally {
                MinecraftForge.EVENT_BUS.unregister(sounds);
                host.discard();
                target.discard();
            }
        });
    }

    public static final class SoundProbe {
        final ServerLevel level;
        final ResourceLocation expected;
        final List<Sound> sounds = new ArrayList<>();
        SoundProbe(ServerLevel level, ResourceLocation expected) { this.level = level; this.expected = expected; }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void heard(PlayLevelSoundEvent event) {
            if (event.getLevel() != level || event.getSound() == null || event.isCanceled()
                    || !expected.equals(ForgeRegistries.SOUND_EVENTS.getKey(event.getSound().value()))) return;
            Vec3 at = event instanceof PlayLevelSoundEvent.AtEntity e ? e.getEntity().position()
                    : ((PlayLevelSoundEvent.AtPosition)event).getPosition();
            sounds.add(new Sound(at, event.getNewVolume(), event.getNewPitch()));
        }
    }

    /** This cast, including the sound after projectile creation, runs entirely in Spore. */
    @GameTest(template = "arena", batch = "knife_real_media", timeoutTicks = 80)
    public static void genuineSpitterCastReplaysItsSoundAtTheNewMuzzle(GameTestHelper h) {
        var level = h.getLevel();
        var type = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.fromNamespaceAndPath("spore","spitter"));
        var source = (Mob)type.create(level);
        var location = h.absolutePos(new BlockPos(5,2,5));
        source.moveTo(location.getX()+.5,location.getY(),location.getZ()+.5);
        source.setNoAi(true);
        h.assertTrue(level.addFreshEntity(source),"Spitter must spawn");
        var target = h.spawnWithNoFreeWill(EntityType.COW,5,2,14);
        var host = h.spawnWithNoFreeWill(EntityType.CHICKEN,12,2,8);
        var area = source.getBoundingBox().inflate(18);
        var probe = new SoundProbe(level,ResourceLocation.fromNamespaceAndPath("spore","spitter_spit"));
        MinecraftForge.EVENT_BUS.register(probe);
        try {
            ((RangedAttackMob)source).performRangedAttack(target,1f);
            var shots = level.getEntitiesOfClass(Projectile.class,area,p -> p.getOwner()==source);
            h.assertTrue(!shots.isEmpty() && probe.sounds.size()==1,"Missing genuine Spore attack or launch sound");
            var kind = shots.get(0).getType();
            shots.forEach(Projectile::discard);
            String frozen = DynamicModBehaviorSniffer.observedVolley(source);
            source.discard();
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,host,target,frozen),"Reception failed");
            var replay = level.getEntitiesOfClass(Projectile.class,area,p -> p.getOwner()==host && p.getType()==kind);
            h.assertTrue(replay.size()==shots.size() && probe.sounds.size()==2,
                    "Mismatched Spore shot count or missing original sound");
            var before = probe.sounds.get(0);
            var after = probe.sounds.get(1);
            h.assertTrue(before.point.distanceToSqr(source.position())<1 && after.point.distanceToSqr(host.position())<1
                    && before.pitch==after.pitch && before.volume==after.volume,"Launch sound was not retargeted");
            AboveTheMemeMod.LOGGER.info("MEDIA_LAUNCH source=spore:spitter shot={} sound={} count={} host=chicken",
                    ForgeRegistries.ENTITY_TYPES.getKey(kind),probe.expected,replay.size());
            h.succeed();
        } finally {
            MinecraftForge.EVENT_BUS.unregister(probe);
            level.getEntitiesOfClass(Projectile.class,area,p -> p.getOwner()==source || p.getOwner()==host)
                    .forEach(Projectile::discard);
            source.discard();
            host.discard();
            target.discard();
        }
    }

    @GameTest(template = "arena", batch = "knife_real_media", timeoutTicks = 80)
    public static void foreignCastMediaSurvivesPaperAndGear(GameTestHelper h) throws ReflectiveOperationException {
        ServerLevel level = h.getLevel();
        var type = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.fromNamespaceAndPath("spore","mound"));
        var source = (Mob)type.create(level);
        var location = h.absolutePos(new BlockPos(3,2,4));
        source.moveTo(location.getX()+.5,location.getY(),location.getZ()+.5);
        source.setNoAi(true);
        source.setNoGravity(true);
        h.assertTrue(level.addFreshEntity(source), "Spore mound must spawn");
        var victim = h.spawnWithNoFreeWill(EntityType.COW,3,2,10);
        var recipient = h.spawnWithNoFreeWill(EntityType.CHICKEN,11,2,4);
        var second = h.spawnWithNoFreeWill(EntityType.COW,14,2,4);
        var cutter = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"MediaCutter"));
        cutter.moveTo(source.getX()+1,source.getY(),source.getZ());
        cutter.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        var viewer = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"MediaViewer"));
        viewer.moveTo(source.getX()+3,source.getY(),source.getZ());
        var listener = new Listener(level,viewer);
        var probe = new SoundProbe(level,PUFF);
        MinecraftForge.EVENT_BUS.register(probe);
        level.players().add(viewer);
        try {
            // Compress two genuine Mound pulse ticks into the same observation window.
            // The mod itself emits both the puff and the nine-spore packet. The test
            // supplies a real registered acid strike between them to exercise binding.
            int max = (int)source.getClass().getMethod("getMaxCounter").invoke(source);
            source.getClass().getMethod("setCounter",int.class).invoke(source,max-3);
            source.tickCount = 19;
            level.tickNonPassenger(source);
            var acid = ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("spore","acid"));
            var damage = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(acid);
            h.assertTrue(victim.hurt(new DamageSource(damage,source),3.5f),"Original acid strike failed");
            source.tickCount = 39;
            level.tickNonPassenger(source);
            h.assertTrue(probe.sounds.size()==1 && listener.particles.size()==1,
                    "Expected original Spore sound + particles, got "+probe.sounds.size()+"/"+listener.particles.size());
            var before = listener.particles.get(0);
            var original = probe.sounds.get(0);
            h.assertTrue(before.getCount()==9 && original.point.distanceToSqr(source.position())<1,
                    "Wrong source or particle burst");
            var cap = SeveredCapabilityProvider.get(source).orElseThrow();
            var entry = DynamicModBehaviorSniffer.collectObservedEntries(source,cap).stream()
                    .filter(e -> e.keyId().startsWith("observed_strike|spore:acid|")).findFirst().orElseThrow();
            h.assertTrue(ModMechanicInspector.severNativeActiveSkill(level,source,cap,entry.keyId(),cutter),
                    "Severance of the observed action failed");
            ItemStack paper = ItemStack.EMPTY;
            for (int i=0;i<cutter.getInventory().getContainerSize();i++) {
                ItemStack item = cutter.getInventory().getItem(i);
                if (item.getItem() instanceof JsonTraitPaperItem && item.hasTag()
                        && item.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID).startsWith("observed_strike|spore:acid;"))
                    paper = item;
            }
            ItemStack carrier = new ItemStack(Items.STICK);
            h.assertTrue(!paper.isEmpty() && ConceptItemGrafting.graftTraitOntoItem(carrier,paper),
                    "Missing paper or failed graft");
            recipient.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.of(carrier.save(new CompoundTag())));
            source.discard();
            String skill = NativeMobMechanicEngine.collectAllAvailableActiveSkills(recipient).stream()
                    .filter(s -> s.startsWith("observed_strike|spore:acid;")).findFirst().orElseThrow();
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,recipient,second,skill),
                    "Recipient could not cast transferred skill");
            h.assertTrue(second.getLastDamageSource()!=null && second.getLastDamageSource().is(acid),
                    "Recipient did not reproduce the registered mechanic");
            h.assertTrue(probe.sounds.size()==2 && listener.particles.size()==2,
                    "Missing or duplicated replay. Sounds="+probe.sounds.size()+", particles="+listener.particles.size());
            var heard = probe.sounds.get(1);
            var seen = listener.particles.get(1);
            h.assertTrue(heard.point.distanceToSqr(recipient.position())<1
                            && heard.volume==original.volume && heard.pitch==original.pitch,
                    "Replay changed the sound origin, volume or pitch");
            h.assertTrue(near(recipient,seen) && seen.getParticle().getType()==before.getParticle().getType()
                            && seen.getCount()==before.getCount() && seen.getMaxSpeed()==before.getMaxSpeed(),
                    "The recipient did not emit the original particle type and burst");
            var split = new com.abovethememe.core.conceptknife.SkillChannels();
            var originalSheet = JsonTraitPaperItem.createNativeSkillPaper(skill,"spore:mound");
            var focus=com.abovethememe.core.conceptknife.ConceptRules.item(cutter,com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM,originalSheet);
            var effectSheet=split.cut(focus,"effect");
            h.assertFalse(effectSheet.isEmpty(),"Missing independent effect paper");
            var mute=h.spawnWithNoFreeWill(EntityType.PIG,10,2,5);
            var actor=h.spawnWithNoFreeWill(EntityType.PIG,10,2,6);
            var witness=h.spawnWithNoFreeWill(EntityType.COW,14,2,6);
            float healthy=witness.getHealth();
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,mute,witness,
                    originalSheet.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID))
                    && probe.sounds.size()==3 && listener.particles.size()==3 && witness.getHealth()==healthy,
                    "The separated mound recording must play without inflicting damage");
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,actor,witness,
                    effectSheet.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID))
                    && witness.getHealth()<healthy && witness.getLastDamageSource().is(acid)
                    && probe.sounds.size()==3 && listener.particles.size()==3,"Silent damage must not replay the recording");
            // Reassemble all three before spending cooldown, then take them apart and actually fire each track.
            var musician=h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG,8,2,7);
            var painter=h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG,8,2,8);
            var sourceHit=h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG,8,2,9);
            var fresh=h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG,8,2,10);
            var tracks=new SkillChannels();
            var sample=JsonTraitPaperItem.createNativeSkillPaper(skill,"spore:mound");
            var recording=ConceptRules.item(cutter,OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM,sample);
            var body=tracks.cut(recording,"effect");
            String parent=ConceptRules.key(sample);
            var audio=tracks.cut(recording,"sound");
            h.assertTrue(!audio.isEmpty() && ConceptRules.key(sample).startsWith("skill_cues|particles/")
                    && !NativeMobMechanicEngine.castSkillFromHost(level,fresh,witness,parent),
                    "Missing tracks or stale parent");
            var oldSound=ConceptRules.key(audio);
            cutter.setShiftKeyDown(true);
            cutter.setItemInHand(InteractionHand.MAIN_HAND,audio);
            cutter.setItemInHand(InteractionHand.OFF_HAND,body);
            h.assertTrue(!SkillChannels.join(cutter) && !body.isEmpty() && !audio.isEmpty(),"Audio joined to wrong half");
            cutter.setItemInHand(InteractionHand.OFF_HAND,sample);
            h.assertTrue(SkillChannels.join(cutter) && parent.equals(ConceptRules.key(cutter.getMainHandItem()))
                    && cutter.getOffhandItem().isEmpty(),"Could not restore combined cues");
            cutter.setItemInHand(InteractionHand.OFF_HAND,body);
            h.assertTrue(SkillChannels.join(cutter) && skill.equals(ConceptRules.key(cutter.getMainHandItem()))
                    && cutter.getOffhandItem().isEmpty(),"Could not restore original");
            cutter.setShiftKeyDown(false);
            var joined=cutter.getMainHandItem();
            var current=ConceptRules.item(cutter,OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM,joined);
            var mech=tracks.cut(current,"effect");
            var lights=tracks.cut(current,"particles");
            var watcher=h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.COW,9,2,8);
            float life=watcher.getHealth();
            int sounds=probe.sounds.size(), visuals=listener.particles.size();
            h.assertTrue(!NativeMobMechanicEngine.castSkillFromHost(level,fresh,watcher,oldSound),"Stale sound became usable");
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,musician,watcher,ConceptRules.key(joined))
                    && probe.sounds.size()==sounds+1 && listener.particles.size()==visuals && watcher.getHealth()==life,"Audio leaked visuals or damage");
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,painter,watcher,ConceptRules.key(lights))
                    && probe.sounds.size()==sounds+1 && listener.particles.size()==visuals+1 && watcher.getHealth()==life,"Particle track leaked sound or damage");
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,sourceHit,watcher,ConceptRules.key(mech))
                    && probe.sounds.size()==sounds+1 && listener.particles.size()==visuals+1 && watcher.getHealth()<life,"Effect leaked media");
            cutter.setItemInHand(InteractionHand.OFF_HAND,lights);
            cutter.setShiftKeyDown(true);
            h.assertTrue(SkillChannels.join(cutter) && !NativeMobMechanicEngine.castSkillFromHost(
                    level,fresh,watcher,ConceptRules.key(cutter.getMainHandItem())),"Rejoining cleared cooldown");
            cutter.setShiftKeyDown(false);
            System.out.println("MEDIA_TRACKS spore:mound joined=true sound=1/0 particles=0/1 hp="+life+"->"+watcher.getHealth());
            musician.discard();
            painter.discard();
            sourceHit.discard();
            fresh.discard();
            watcher.discard();
            mute.discard();
            actor.discard();
            witness.discard();
            AboveTheMemeMod.LOGGER.info("MEDIA_TRANSFER spore:mound -> paper -> stick -> chicken sound={} particles={} x{} damage={} originalRemoved=true",
                    PUFF,SPORES,seen.getCount(),acid.location());
            h.succeed();
        } finally {
            level.players().remove(viewer);
            MinecraftForge.EVENT_BUS.unregister(probe);
            source.discard();
            victim.discard();
            recipient.discard();
            second.discard();
        }
    }

    private static boolean near(Mob entity, ClientboundLevelParticlesPacket packet) {
        return entity.distanceToSqr(packet.getX(),packet.getY(),packet.getZ()) < 16;
    }
}
