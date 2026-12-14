package com.abovethememe.gametest;

import com.abovethememe.core.conceptknife.*;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.world.InteractionHand;
import com.abovethememe.core.resonance.ActionMedia;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.port.Attachments;
import com.abovethememe.port.Port;
import com.abovethememe.port.StackData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class MutantMonstersGameTest {
    private static double attack(ItemStack stack) {
        return StackData.getAttributeModifiers(stack, EquipmentSlot.MAINHAND)
                .get(Attributes.ATTACK_DAMAGE.value()).stream().mapToDouble(m -> m.amount()).sum();
    }

    @GameTest(template = "arena", batch = "port_mutantmonsters")
    public static void moveRealHulkHammerModifierToApple(GameTestHelper h) {
        var hammer = new ItemStack(BuiltInRegistries.ITEM.getOptional(
                ResourceLocation.parse("mutantmonsters:hulk_hammer")).orElseThrow());
        var apple = new ItemStack(Items.APPLE);
        double nativeDamage = attack(hammer);
        h.assertTrue(nativeDamage > 0 && attack(apple) == 0, "Invalid controls");
        var row = ItemMechanicInspector.collectItemEntries(hammer).stream()
                .filter(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_ITEM_ATTR && e.keyId().contains("attack_damage"))
                .findFirst().orElseThrow();
        var paper = ItemMechanicInspector.severItemTrait(hammer, row.kind(), row.traitBit(), row.keyId());
        h.assertTrue(!paper.isEmpty() && attack(hammer) == 0, "Source retained its modifier");
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(apple, StackData.load(StackData.serializeNBT(paper))), "Graft rejected");
        var loaded = StackData.load(StackData.serializeNBT(apple));
        h.assertTrue(attack(loaded) == nativeDamage, "Loaded apple has " + attack(loaded) + ", expected " + nativeDamage);
        h.assertTrue(ItemMechanicInspector.severItemTrait(hammer, row.kind(), row.traitBit(), row.keyId()).isEmpty(),
                "Same ability could be cut twice");
        h.succeed();
    }

    private static int waves(net.minecraft.world.entity.player.Player player) {
        try {
            var poll=Class.forName("fuzs.mutantmonsters.world.level.SeismicWave")
                    .getMethod("poll",net.minecraft.world.entity.player.Player.class);
            int n=0;
            while(n<128 && poll.invoke(null,player)!=null) n++;
            return n;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @GameTest(template="arena",batch="port_mutantmonsters",timeoutTicks=120)
    public static void realGroundActionNeedsTopFaceAndPaysOriginalCost(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var level=h.getLevel();
            String id="mutantmonsters:hulk_hammer";
            var hammer=new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow());
            var user=new net.neoforged.neoforge.common.util.FakePlayer(level,
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"QuakeQA"));
            user.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            user.getAbilities().mayBuild=true;
            var pos=h.absolutePos(new net.minecraft.core.BlockPos(4,3,2));
            for(int i=0;i<9;i++)
                level.setBlockAndUpdate(pos.south(i),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            user.moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,0,0);
            var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
            var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos.south()).add(0,.5,0),
                    net.minecraft.core.Direction.UP,pos.south(),false);
            user.setItemInHand(hand,hammer);
            var up=new net.minecraft.world.item.context.UseOnContext(user,hand,hit);
            h.assertTrue(hammer.useOn(up).consumesAction() && hammer.getDamageValue()==1,"Native hammer control");
            int nativeWaves=waves(user);
            h.assertTrue(nativeWaves>0 && nativeWaves<128 && user.getCooldowns().isOnCooldown(hammer.getItem()),"Native wave or cooldown missing");
            user.getCooldowns().removeCooldown(hammer.getItem());
            var row=ItemMechanicInspector.collectItemEntries(hammer).stream().filter(e->e.keyId().equals("item_power:"+id))
                    .findFirst().orElseThrow();
            h.assertTrue(row.detail().contains("声明字段与实测相符")
                    && ItemMechanicInspector.collectItemEntries(hammer).stream()
                    .filter(e->e.keyId().equals("item_power:"+id)).count()==1,"Declaration missing or doubled "+row.detail());
            System.out.println("DECLARATION_OK "+id+" one native callback");
            var sheet=ItemMechanicInspector.severItemTrait(user,hammer,row.kind(),row.traitBit(),row.keyId());
            h.assertTrue(!sheet.isEmpty() && !hammer.useOn(up).consumesAction() && waves(user)==0 && hammer.getDamageValue()==1,
                    "Source can still use the hammer "+row.detail());
            var stick=new ItemStack(Items.STICK);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick,StackData.load(StackData.serializeNBT(sheet))),"Rejected host");
            user.setItemInHand(hand,stick);
            var side=new net.minecraft.world.item.context.UseOnContext(user,hand,hit.withDirection(net.minecraft.core.Direction.SOUTH));
            stick.useOn(side);
            h.assertTrue(waves(user)==0 && !user.getCooldowns().isOnCooldown(hammer.getItem()),"Wrong face");
            var action=new net.minecraft.world.item.context.UseOnContext(user,hand,hit);
            stick.useOn(action);
            int moved=waves(user);
            var proxy=ConceptItemGrafting.createGraftedProxyStack(stick);
            var state=ConceptItemGrafting.getGraftedTraitsTag(stick).getCompound(0).getCompound("paperTag");
            long left=state.getLong("power_ready")-level.getGameTime();
            h.assertTrue(moved>0 && moved<128 && proxy.is(hammer.getItem()) && proxy.getDamageValue()==2 && left==25,
                    "Real wave, wear and cooldown required "+moved+" proxy "+proxy+" dmg="+proxy.getDamageValue()+" remaining="+left);
            var checked=ItemMechanicInspector.collectItemEntries(hammer).stream().filter(e->e.keyId().equals("item_power:"+id))
                    .findFirst().orElseThrow();
            h.assertTrue(checked.title().contains("原生可用") && checked.detail().contains("minecraft:stick"),
                    "No evidence for verified transfer "+checked.title()+" "+checked.detail());
            var back=ItemMechanicInspector.severItemTrait(stick,OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,"ungraft:0");
            var book=new ItemStack(Items.BOOK);
            h.assertTrue(!back.isEmpty() && ConceptItemGrafting.graftTraitOntoItem(book,StackData.load(StackData.serializeNBT(back))),
                    "Return sheet missing");
            var receiver=new net.neoforged.neoforge.common.util.FakePlayer(level,
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"QuakeRelay"));
            receiver.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            receiver.getAbilities().mayBuild=true;
            receiver.moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,0,0);
            receiver.setItemInHand(hand,book);
            var retry=new net.minecraft.world.item.context.UseOnContext(receiver,hand,hit);
            book.useOn(retry);
            h.assertTrue(waves(receiver)==0 && ConceptItemGrafting.createGraftedProxyStack(book).getDamageValue()==2,"Cooldown reset by recut");
            h.runAfterDelay(26,()->{
                book.useOn(retry);
                int last=waves(receiver);
                h.assertTrue(last>0 && ConceptItemGrafting.createGraftedProxyStack(book).getDamageValue()==3,
                        "Cannot reuse after real cooldown");
                System.out.println("SKILL_PROOF hammer waves="+nativeWaves+"/"+moved+"/"+last+" sourceCut=0 face=up side=0 wear=1/2/3 cooldown=25 receiver=second");
                var returned=ItemMechanicInspector.severItemTrait(book,OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,"ungraft:0");
                h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(hammer,returned),"Mechanism failed to return to hammer");
                receiver.setItemInHand(hand,hammer);
                // FakePlayer is not ticked by the server player list. Advance the same elapsed vanilla cooldown.
                h.runAfterDelay(26,()->{
                    for (int tick=0;tick<26;tick++) receiver.getCooldowns().tick();
                    hammer.useOn(new net.minecraft.world.item.context.UseOnContext(receiver,hand,hit));
                    int restored=waves(receiver);
                    h.assertTrue(restored>0 && restored<128 && ConceptItemGrafting.createGraftedProxyStack(hammer).getDamageValue()==4,
                            "Return waves="+restored+" wear="+ConceptItemGrafting.createGraftedProxyStack(hammer).getDamageValue()+" cooldown="+receiver.getCooldowns().isOnCooldown(hammer.getItem()));
                    System.out.println("SKILL_RETURN "+id+" waves="+restored+" wear=4");
                    h.succeed();
                });
            });
        });
    }

    public static final class SoundProbe {
        int heard;
        @net.neoforged.bus.api.SubscribeEvent
        public void hear(net.neoforged.neoforge.event.PlayLevelSoundEvent event) {
            if (event.getSound()!=null && event.getSound().isBound()
                    && "mutantmonsters:entity.mutant_zombie.attack".equals(
                    String.valueOf(BuiltInRegistries.SOUND_EVENT.getKey(event.getSound().value())))) heard++;
        }
    }

    /** Controlled input using the mod's registered damage and sound, not a simulation of its AI. */
    @GameTest(template="arena",batch="mutant_action_channels",timeoutTicks=100)
    public static void splitRegisteredHitFromItsRecordedSound(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var level=h.getLevel();
            var player=KnifeRuleGameTest.actor(h);
            var type=net.minecraft.world.entity.EntityType.PIG;
            var source=h.spawnWithNoFreeWill(type,3,2,4);
            var target=h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.COW,6,2,4);
            var key=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,
                    ResourceLocation.parse("mutantmonsters:mutant_zombie_seismic_wave"));
            var damage=level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getHolderOrThrow(key);
            var sound=BuiltInRegistries.SOUND_EVENT.getOptional(ResourceLocation.parse("mutantmonsters:entity.mutant_zombie.attack")).orElseThrow();
            var probe=new SoundProbe();
            var bus=net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
            int[] flames={0};
            var viewer=PortFixtures.rider(level,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"MediaQA"),packet->{
                if (packet instanceof net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket particles
                        && particles.getParticle().getType()==net.minecraft.core.particles.ParticleTypes.FLAME) flames[0]++;
            });
            viewer.moveTo(source.getX(),source.getY()+1,source.getZ());
            level.players().add(viewer);
            bus.register(probe);
            try {
                h.assertTrue(target.hurt(new net.minecraft.world.damagesource.DamageSource(damage,source),3f),"Control hit failed");
                level.playSound(null,source,sound,net.minecraft.sounds.SoundSource.HOSTILE,.8f,1f);
                // Controlled visible signal, tagged to this exact caster. The sound and damage are registered by the mod.
                var previous=ActionMedia.swapEmitter(source);
                try {
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME,source.getX(),source.getY(),source.getZ(),4,0,0,0,0);
                } finally { ActionMedia.swapEmitter(previous); }
                var cap=com.abovethememe.capability.sever.SeveredCapabilityProvider.get(source).orElseThrow();
                var seen=DynamicModBehaviorSniffer.collectObservedEntries(source,cap).stream()
                        .filter(e->e.keyId().startsWith("observed_strike|"+key.location()+"|")).findFirst().orElseThrow();
                h.assertTrue(probe.heard==1 && ModMechanicInspector.severNativeActiveSkill(level,source,cap,seen.keyId(),player),
                        "Source not captured");
                var other=h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.COW,6,2,7);
                float hp=other.getHealth();
                h.assertTrue(!other.hurt(new net.minecraft.world.damagesource.DamageSource(damage,source),3f)
                        && other.getHealth()==hp,"Original hit still alive");
                ItemStack sheet=ItemStack.EMPTY;
                for (int i=1;i<36;i++) {
                    if (ConceptRules.key(player.getInventory().getItem(i)).startsWith("observed_strike|")) {
                        sheet=StackData.load(StackData.serializeNBT(player.getInventory().removeItemNoUpdate(i)));
                        break;
                    }
                }
                var focus=ConceptRules.item(player,OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM,sheet);
                String actualSkill=ConceptRules.key(sheet);
                var effect=new SkillChannels().cut(focus,"effect");
                var actor=h.spawnWithNoFreeWill(type,3,2,7);
                h.assertTrue(!effect.isEmpty() && NativeMobMechanicEngine.castSkillFromHost(level,actor,other,ConceptRules.key(sheet))
                        && probe.heard==2 && other.getHealth()==hp,"Sound-only channel failed "+ConceptRules.key(sheet)+" heard="+probe.heard);
                var second=h.spawnWithNoFreeWill(type,3,2,8);
                h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,second,other,ConceptRules.key(effect))
                        && probe.heard==2 && other.getHealth()==hp-3 && other.getLastDamageSource().is(key),"Effect-only channel failed");
                // Reassemble all three before spending cooldown, then take them apart and actually fire each track.
                var musician=h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG,8,2,7);
                var painter=h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG,8,2,8);
                var sourceHit=h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG,8,2,9);
                var fresh=h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG,8,2,10);
                var tracks=new SkillChannels();
                var sample=JsonTraitPaperItem.createNativeSkillPaper(actualSkill,"mutantmonsters");
                var recording=ConceptRules.item(player,OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM,sample);
                var body=tracks.cut(recording,"effect");
                String parent=ConceptRules.key(sample);
                var audio=tracks.cut(recording,"sound");
                h.assertTrue(!audio.isEmpty() && ConceptRules.key(sample).startsWith("skill_cues|particles/")
                        && !NativeMobMechanicEngine.castSkillFromHost(level,fresh,other,parent),
                        "Missing tracks or stale parent");
                var oldSound=ConceptRules.key(audio);
                player.setShiftKeyDown(true);
                player.setItemInHand(InteractionHand.MAIN_HAND,audio);
                player.setItemInHand(InteractionHand.OFF_HAND,body);
                h.assertTrue(!SkillChannels.join(player) && !body.isEmpty() && !audio.isEmpty(),"Audio joined to wrong half");
                player.setItemInHand(InteractionHand.OFF_HAND,sample);
                h.assertTrue(SkillChannels.join(player) && parent.equals(ConceptRules.key(player.getMainHandItem()))
                        && player.getOffhandItem().isEmpty(),"Could not restore combined cues");
                player.setItemInHand(InteractionHand.OFF_HAND,body);
                h.assertTrue(SkillChannels.join(player) && actualSkill.equals(ConceptRules.key(player.getMainHandItem()))
                        && player.getOffhandItem().isEmpty(),"Could not restore original");
                player.setShiftKeyDown(false);
                var joined=player.getMainHandItem();
                var current=ConceptRules.item(player,OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM,joined);
                var mech=tracks.cut(current,"effect");
                var lights=tracks.cut(current,"particles");
                var watcher=h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.COW,9,2,8);
                float life=watcher.getHealth();
                int sounds=probe.heard, visuals=flames[0];
                h.assertTrue(!NativeMobMechanicEngine.castSkillFromHost(level,fresh,watcher,oldSound),"Stale sound became usable");
                h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,musician,watcher,ConceptRules.key(joined))
                        && probe.heard==sounds+1 && flames[0]==visuals && watcher.getHealth()==life,"Audio leaked visuals or damage");
                h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,painter,watcher,ConceptRules.key(lights))
                        && probe.heard==sounds+1 && flames[0]==visuals+1 && watcher.getHealth()==life,"Particle track leaked sound or damage");
                h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,sourceHit,watcher,ConceptRules.key(mech))
                        && probe.heard==sounds+1 && flames[0]==visuals+1 && watcher.getHealth()<life,"Effect leaked media");
                player.setItemInHand(InteractionHand.OFF_HAND,lights);
                player.setShiftKeyDown(true);
                h.assertTrue(SkillChannels.join(player) && !NativeMobMechanicEngine.castSkillFromHost(
                        level,fresh,watcher,ConceptRules.key(player.getMainHandItem())),"Rejoining cleared cooldown");
                player.setShiftKeyDown(false);
                System.out.println("MEDIA_TRACKS mutantmonsters joined=true sound=1/0 particles=0/1 hp="+life+"->"+watcher.getHealth());
                musician.discard();
                painter.discard();
                sourceHit.discard();
                fresh.discard();
                watcher.discard();
                System.out.println("SKILL_PROOF registeredHit=mutant_zombie_seismic_wave sourceCut=0 cueSounds=1 cueDamage=0 effectDamage=3 effectSounds=0");
                h.succeed();
            } finally {level.players().remove(viewer);bus.unregister(probe);}
        });
    }
}
