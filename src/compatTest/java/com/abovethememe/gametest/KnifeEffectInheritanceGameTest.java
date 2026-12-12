package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer;
import com.abovethememe.core.conceptknife.ModMechanicInspector;
import com.abovethememe.core.conceptknife.NativeEffectInheritance;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeEffectInheritanceGameTest {
    private static final ResourceLocation CORE = ResourceLocation.fromNamespaceAndPath("cataclysm","void_core");
    private static final ResourceLocation RUNE = ResourceLocation.fromNamespaceAndPath("cataclysm","void_rune");

    private static List<Entity> runes(ServerLevel level, LivingEntity actor) {
        return level.getEntitiesOfClass(Entity.class, actor.getBoundingBox().inflate(17),
                e -> RUNE.equals(ForgeRegistries.ENTITY_TYPES.getKey(e.getType()))).stream()
                .sorted(Comparator.comparingDouble((Entity e) -> actor.distanceToSqr(e))).toList();
    }

    private static FakePlayer player(ServerLevel level, String name, Vec3 point) {
        var p = new FakePlayer(level, new GameProfile(UUID.randomUUID(),name));
        p.moveTo(point.x,point.y,point.z,0,0);
        return p;
    }

    private static void runToCompletion(ServerLevel level, List<Entity> formation) {
        for (int tick=0; tick<80; tick++) for (Entity rune : formation)
            if (!rune.isRemoved()) level.tickNonPassenger(rune);
    }

    private static void blockHost(GameTestHelper h, BlockPos pos, FakePlayer installer, ItemStack paper)
            throws ReflectiveOperationException {
        var level = h.getLevel();
        var before = level.getBlockState(pos);
        var center = Vec3.atCenterOf(pos);
        var operator = player(level,"RuneOperator",center.add(0,0,-2));
        var hit = new BlockHitResult(center.add(.5,0,0),Direction.EAST,pos,false);
        var target = h.spawnWithNoFreeWill(EntityType.COW,7,2,7);
        var ally = h.spawnWithNoFreeWill(EntityType.COW,7,2,7);
        target.setPos(Vec3.atBottomCenterOf(pos).add(5.52,0,0));
        ally.setPos(target.position());
        String ownerKey = NativeMobMechanicEngine.TAG_ALLIED_OWNER;
        ally.getPersistentData().putUUID(ownerKey,installer.getUUID());
        try {
            installer.moveTo(center.x,center.y,center.z+2);
            installer.getAbilities().mayBuild = true;
            installer.getAbilities().instabuild = false;
            installer.setShiftKeyDown(true);
            installer.setItemInHand(InteractionHand.MAIN_HAND,paper);
            level.setBlockAndUpdate(pos,Blocks.OAK_PLANKS.defaultBlockState());
            h.assertTrue(paper.getItem().useOn(new UseOnContext(installer,InteractionHand.MAIN_HAND,hit)).consumesAction()
                    && paper.isEmpty(),"The installed block did not consume one genuine paper");
            operator.setShiftKeyDown(true);
            var use = new PlayerInteractEvent.RightClickBlock(operator,InteractionHand.MAIN_HAND,pos,hit);
            MinecraftForge.EVENT_BUS.post(use);
            var formation = runes(level,operator);
            h.assertTrue(use.isCanceled() && formation.size()==10,"The block did not fire its formation");
            var first = formation.get(0);
            Object proxy = first.getClass().getMethod("getCaster").invoke(first);
            h.assertTrue(proxy instanceof ArmorStand stand && !stand.isAddedToWorld()
                            && stand.getPersistentData().hasUUID(ownerKey)
                            && stand.getPersistentData().getUUID(ownerKey).equals(installer.getUUID()),
                    "Block proxy lost its installer or inherited the operator's identity");
            for (var rune : formation)
                h.assertTrue(rune.getClass().getMethod("getCaster").invoke(rune)==proxy,"Inconsistent formation owner");
            float enemyHp = target.getHealth(), allyHp = ally.getHealth();
            runToCompletion(level,formation);
            h.assertTrue(target.getHealth()<enemyHp && target.getLastDamageSource()!=null
                            && target.getLastDamageSource().getEntity()==proxy && ally.getHealth()==allyHp,
                    "Block attack hit the installer’s ally or lost its own damage attribution");
            h.assertTrue(formation.stream().allMatch(Entity::isRemoved)
                            && NativeEffectInheritance.firstSample((LivingEntity)proxy).isEmpty()
                            && NativeEffectInheritance.firstSample(operator).isEmpty()
                            && NativeEffectInheritance.firstSample(installer).isEmpty(),"Replay residue or recursive sampling");
            AboveTheMemeMod.LOGGER.info("NATIVE_BLOCK installerProtected=true detached=true operatorDistinct=true hit={} recapture=false",
                    enemyHp-target.getHealth());
        } finally {
            target.discard();
            ally.discard();
            level.setBlockAndUpdate(pos,before);
            level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(1),
                    drop -> drop.getItem().getItem() instanceof JsonTraitPaperItem).forEach(Entity::discard);
        }
    }

    @GameTest(template = "arena", batch = "knife_native_matrix", timeoutTicks = 100)
    public static void nativeEffectMatrixRetainsTypedState(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> runNativeEffectMatrixRetainsTypedState(h));
    }

    private static void runNativeEffectMatrixRetainsTypedState(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var target = h.spawnWithNoFreeWill(EntityType.COW,9,2,4);
        int passed = 0;
        try {
            for (String name : List.of("cataclysm:flame_jet","cataclysm:phantom_halberd","cataclysm:flame_strike",
                    "cataclysm:lightning_storm","cataclysm:lightning_area_effect",
                    "legendary_monsters:fire_pillar","legendary_monsters:soul_arm")) {
                var id = ResourceLocation.tryParse(name);
                var type = ForgeRegistries.ENTITY_TYPES.getValue(id);
                var actor = h.spawnWithNoFreeWill(EntityType.SHEEP,2,2,4);
                var receiver = h.spawnWithNoFreeWill(EntityType.CHICKEN,3,2,4);
                Entity original = type.create(level);
                var cls = original.getClass();
                boolean field = name.endsWith("lightning_area_effect");
                boolean flame = name.endsWith("flame_strike");
                boolean storm = name.endsWith("lightning_storm");
                String relation = field || flame ? "Owner" : "Caster";
                cls.getMethod("set"+relation,LivingEntity.class).invoke(original,actor);
                if (id.getNamespace().equals("cataclysm"))
                    cls.getMethod("setDamage",float.class).invoke(original,7.25f);
                if (storm || flame) cls.getMethod("setHpDamage",float.class).invoke(original,.15f);
                if (storm) {
                    cls.getMethod("setSize",float.class).invoke(original,1.5f);
                    cls.getMethod("setDelay",int.class).invoke(original,13);
                }
                if (field || flame) {
                    cls.getMethod("setRadius",float.class).invoke(original,2.25f);
                    cls.getMethod("setDuration",int.class).invoke(original,105);
                    cls.getMethod("setWaitTime",int.class).invoke(original,12);
                }
                if (field) cls.getMethod("setRadiusPerTick",float.class).invoke(original,-.02f);
                if (flame) cls.getMethod("setSoul",boolean.class).invoke(original,true);
                original.setPos(target.position());
                h.assertTrue(level.addFreshEntity(original),"Native effect failed to spawn: "+name);
                String spec = NativeEffectInheritance.firstSample(actor);
                h.assertTrue(spec.startsWith("observed_native_effect|"+name+";"),"Could not freeze "+name);
                CompoundTag before = original.saveWithoutId(new CompoundTag());
                original.discard();
                actor.discard();
                h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,receiver,target,spec),"Cannot replay "+name);
                var moved = level.getEntitiesOfClass(Entity.class,target.getBoundingBox().inflate(4),
                        e -> e.getType()==type && NativeEffectInheritance.isReplay(e)).stream().findFirst().orElseThrow();
                h.assertTrue(cls.getMethod("get"+relation).invoke(moved)==receiver,"Stale caster for "+name);
                if (id.getNamespace().equals("cataclysm"))
                    h.assertTrue((float)cls.getMethod("getDamage").invoke(moved)==7.25f,"Lost damage: "+name);
                CompoundTag after = moved.saveWithoutId(new CompoundTag());
                for (String key : List.of("Warmup","WaitTime","Duration","Radius","RadiusPerTick","Hpdamage",
                        "delay","size","lifespan","is_soul")) {
                    if (before.contains(key)) h.assertTrue(before.get(key).equals(after.get(key)),name+" changed "+key);
                }
                moved.discard();
                receiver.discard();
                passed++;
            }
            AboveTheMemeMod.LOGGER.info("NATIVE_EFFECT_MATRIX verified={} typedOwner=true timedState=true",passed);
            h.succeed();
        } finally {
            target.discard();
        }
    }

    @GameTest(template = "arena", batch = "knife_native_runes", timeoutTicks = 100)
    public static void genuineVoidCoreFormationMovesThroughPaperToPlayerAndBlock(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> runGenuineVoidCoreFormationMovesThroughPaperToPlayerAndBlock(h));
    }

    private static void runGenuineVoidCoreFormationMovesThroughPaperToPlayerAndBlock(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(2,2,2));
        Vec3 start = Vec3.atBottomCenterOf(origin);
        var source = player(level,"RuneSource",start);
        var cutter = player(level,"RuneCutter",start.add(1,0,0));
        cutter.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        var recipient = player(level,"RuneReceiver",start.add(0,0,5));
        var core = ForgeRegistries.ITEMS.getValue(CORE);
        var area = new AABB(origin).inflate(20);
        // A continuous floor supports all ten native ground probes along +Z, then +X.
        var floor = new java.util.LinkedHashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        for (int i=0;i<=13;i++) {
            for (var p : List.of(origin.offset(0,-1,i),origin.offset(i,-1,5))) {
                floor.putIfAbsent(p,level.getBlockState(p));
                level.setBlockAndUpdate(p,Blocks.STONE.defaultBlockState());
            }
        }
        try {
            source.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(core));
            source.getMainHandItem().use(level,source,InteractionHand.MAIN_HAND);
            List<Entity> seen = runes(level,source);
            h.assertTrue(seen.size()==10 && seen.stream().noneMatch(e -> e instanceof Projectile || e instanceof LivingEntity),
                    "The genuine Cataclysm cast should create ten non-projectile runes, got "+seen.size());
            var original = seen.stream().map(e -> e.saveWithoutId(new CompoundTag())).toList();
            seen.forEach(Entity::discard);
            var cap = SeveredCapabilityProvider.get(source).orElseThrow();
            var entry = DynamicModBehaviorSniffer.collectObservedEntries(source,cap).stream()
                    .filter(e -> e.keyId().startsWith("observed_native_effect|cataclysm:void_rune|")).findFirst().orElseThrow();
            h.assertTrue(ModMechanicInspector.severNativeActiveSkill(level,source,cap,entry.keyId(),cutter),
                    "Native effect could not be cut");
            source.getCooldowns().removeCooldown(core);
            source.getMainHandItem().use(level,source,InteractionHand.MAIN_HAND);
            h.assertTrue(runes(level,source).isEmpty(),"The source still emitted its severed runes");
            var paper = cutter.getInventory().items.stream().filter(s -> s.getItem() instanceof JsonTraitPaperItem)
                    .findFirst().orElseThrow();
            // Two independent destinations start from the same serialized extraction.
            var blockPaper = ItemStack.of(paper.save(new CompoundTag()));
            var stick = new ItemStack(Items.STICK);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick,paper),"Effect paper failed to graft");
            recipient.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.of(stick.save(new CompoundTag())));
            String spec = NativeMobMechanicEngine.collectAllAvailableActiveSkills(recipient).stream()
                    .filter(k -> k.startsWith("observed_native_effect|")).findFirst().orElseThrow();
            var victim = h.spawnWithNoFreeWill(EntityType.COW,7,2,7);
            victim.setPos(recipient.position().add(5,0,0));
            var friend = h.spawnWithNoFreeWill(EntityType.COW,7,2,7);
            friend.setPos(victim.position());
            friend.getPersistentData().putUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER,recipient.getUUID());
            float friendHp = friend.getHealth();
            recipient.setYRot(-90);
            recipient.setYHeadRot(-90);
            h.assertTrue(NativeMobMechanicEngine.canCastSkillFromHost(spec),"The stick lost its transferable skill");
            NativeMobMechanicEngine.castActiveSkill(recipient,false);
            var moved = runes(level,recipient);
            h.assertTrue(moved.size()==seen.size(),"Transferred formation lost members: "+moved.size());
            for (int i=0;i<moved.size();i++) {
                var rune = moved.get(i);
                CompoundTag state = rune.saveWithoutId(new CompoundTag());
                h.assertTrue(rune.getClass().getMethod("getCaster").invoke(rune)==recipient
                        && NativeEffectInheritance.isReplay(rune)
                        && state.getInt("Warmup")==original.get(i).getInt("Warmup")
                        && state.getFloat("damage")==original.get(i).getFloat("damage")
                        && rune.position().distanceToSqr(recipient.position().add(1.25*(i+1),0,0))<.01,
                        "Rune lost caster, facing, delay or damage at "+i);
            }
            h.assertTrue(NativeEffectInheritance.firstSample(recipient).isEmpty(),"Replayed runes were captured again");
            float hp = victim.getHealth();
            runToCompletion(level,moved);
            h.assertTrue(victim.getHealth() < hp && victim.getLastDamageSource()!=null
                            && victim.getLastDamageSource().getEntity()==recipient,
                    "Native rune did not land a hit attributed to its recipient");
            h.assertTrue(moved.stream().allMatch(Entity::isRemoved),"A rune outlived its native lifespan");
            h.assertTrue(friend.getHealth()==friendHp && NativeEffectInheritance.firstSample(recipient).isEmpty()
                            && DynamicModBehaviorSniffer.observedStrike(recipient).isEmpty(),
                    "The wielded item hit an ally or re-recorded its impact");
            float lost = hp-victim.getHealth();
            friend.discard();
            victim.discard();
            blockHost(h,origin.offset(0,0,5),recipient,blockPaper);
            AboveTheMemeMod.LOGGER.info("NATIVE_RUNES source=cataclysm:void_core count={} cut=true hit={} block=true expired=true allyProtected=true",
                    moved.size(),lost);
            h.succeed();
        } finally {
            level.getEntitiesOfClass(Entity.class,area,e -> RUNE.equals(ForgeRegistries.ENTITY_TYPES.getKey(e.getType())))
                    .forEach(Entity::discard);
            floor.forEach(level::setBlockAndUpdate);
        }
    }

    @GameTest(template = "arena", batch = "knife_native_ice", timeoutTicks = 80)
    public static void legendaryMonstersIceSpikeRetainsWarmupAndHits(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> runLegendaryMonstersIceSpikeRetainsWarmupAndHits(h));
    }

    private static void runLegendaryMonstersIceSpikeRetainsWarmupAndHits(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var origin = h.spawnWithNoFreeWill(EntityType.SHEEP,2,2,4);
        var host = player(level,"IceReceiver",origin.position().add(2,0,0));
        var target = h.spawnWithNoFreeWill(EntityType.COW,8,2,4);
        var effectType = Class.forName("net.miauczel.legendary_monsters.entity.AnimatedMonster.Projectile.IceSpikeEntity");
        var spike = (Entity)effectType.getConstructor(Level.class,double.class,double.class,double.class,
                float.class,int.class,LivingEntity.class).newInstance(level,target.getX(),target.getY(),target.getZ(),
                .2f,6,origin);
        h.assertTrue(level.addFreshEntity(spike), "Legendary Monsters spike could not spawn");
        String spec = NativeEffectInheritance.firstSample(origin);
        h.assertTrue(spec.startsWith("observed_native_effect|legendary_monsters:ice_spike;"), "Missing native ice sample");
        spike.discard();
        origin.discard();
        h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,host,target,spec),"Ice spike replay failed");
        var replay = level.getEntitiesOfClass(Entity.class,target.getBoundingBox().inflate(4),
                e -> e.getType()==spike.getType() && NativeEffectInheritance.isReplay(e)).stream().findFirst().orElseThrow();
        h.assertTrue(effectType.getMethod("getCaster").invoke(replay)==host
                && replay.saveWithoutId(new CompoundTag()).getInt("Warmup")==6,"Ice spike owner or timing changed");
        target.setPos(replay.position());
        var friend = h.spawnWithNoFreeWill(EntityType.COW,8,2,4);
        friend.setPos(replay.position());
        friend.getPersistentData().putUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER,host.getUUID());
        float friendHp = friend.getHealth();
        float hp = target.getHealth();
        for (int i=0;i<5;i++) level.tickNonPassenger(replay);
        h.assertTrue(hp==target.getHealth(),"Ice spike fired before the captured warmup ended");
        for (int i=0;i<120&&!replay.isRemoved();i++) level.tickNonPassenger(replay);
        h.assertTrue(target.getHealth() < hp && !target.getActiveEffects().isEmpty() && replay.isRemoved(),
                "The native ice spike did not hit, inflict its status or expire");
        h.assertTrue(friend.getHealth()==friendHp && friend.getActiveEffects().isEmpty(),
                "Status or damage reached an allied occupant of the same spike");
        h.assertTrue(NativeEffectInheritance.firstSample(host).isEmpty()
                        && DynamicModBehaviorSniffer.observedStrike(host).isEmpty()
                        && DynamicModBehaviorSniffer.observedEffects(host).isEmpty(),
                "The transferred spike taught its own damage or status to the recipient");
        AboveTheMemeMod.LOGGER.info("NATIVE_SPIKE type=legendary_monsters:ice_spike delay=6 hit={} effects={} expired=true",
                hp-target.getHealth(),target.getActiveEffects().size());
        friend.discard();
        target.discard();
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_native_pillars", timeoutTicks = 100)
    public static void transferredPillarsRespectAlliesBeforeDirectSideEffects(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> runTransferredPillarsRespectAlliesBeforeDirectSideEffects(h));
    }

    private static void runTransferredPillarsRespectAlliesBeforeDirectSideEffects(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var paladin = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.tryParse("legendary_monsters:posessed_paladin"));
        for (String kind : List.of("fire_pillar","soul_arm")) {
            var type = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.fromNamespaceAndPath("legendary_monsters",kind));
            var actor = h.spawnWithNoFreeWill(EntityType.SHEEP,2,2,4);
            var caster = (LivingEntity)paladin.create(level);
            caster.setPos(actor.position().add(2,0,0));
            caster.setHealth(caster.getMaxHealth()/2);
            var original = type.create(level);
            original.getClass().getMethod("setCaster",LivingEntity.class).invoke(original,actor);
            original.setPos(actor.position().add(6,0,0));
            h.assertTrue(level.addFreshEntity(original),"Missing source "+kind);
            String spec = NativeEffectInheritance.firstSample(actor);
            original.discard();
            actor.discard();
            for (boolean protectedAtImpact : new boolean[]{true,false}) {
                var occupant = h.spawnWithNoFreeWill(EntityType.COW,8,2,4);
                float hp = occupant.getHealth(), before = caster.getHealth();
                h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,caster,occupant,spec),"Cannot cast "+kind);
                var replay = level.getEntitiesOfClass(Entity.class,occupant.getBoundingBox().inflate(4),
                        e -> e.getType()==type && NativeEffectInheritance.isReplay(e)).stream().findFirst().orElseThrow();
                occupant.setPos(replay.position());
                // Change allegiance after casting, before the first damaging tick.
                if (protectedAtImpact)
                    occupant.getPersistentData().putUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER,caster.getUUID());
                runToCompletion(level,List.of(replay));
                if (protectedAtImpact) {
                    h.assertTrue(occupant.getHealth()==hp && !occupant.isOnFire() && before==caster.getHealth(),
                            "A protected occupant was burned or drained by "+kind);
                } else {
                    h.assertTrue(occupant.getHealth()<hp && ("fire_pillar".equals(kind)
                                    ? occupant.getRemainingFireTicks()>0 : before<caster.getHealth()),
                            "Lost native hostile effect "+kind);
                }
                replay.discard();
                occupant.discard();
            }
            h.assertTrue(NativeEffectInheritance.firstSample(caster).isEmpty(),"Re-recorded "+kind);
            caster.discard();
        }
        AboveTheMemeMod.LOGGER.info("NATIVE_PILLARS clericDrain=true fire=true protectedAtImpact=true recapture=false");
        h.succeed();
    }
}
