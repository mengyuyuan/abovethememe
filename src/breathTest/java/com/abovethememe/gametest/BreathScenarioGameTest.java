package com.abovethememe.gametest;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.*;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Run the same measurements with both optional dragon implementations. */
final class BreathScenarioGameTest {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final String element;
    private final BlockPos from;
    private final ServerPlayer actor;
    private final List<BlockPos> floor=new ArrayList<>();
    private final BreathMatrixGameTest.Probe probe=new BreathMatrixGameTest.Probe();
    private ItemStack full, sound, effect;
    private Mob dragon;
    private String key;
    private float originalDamage;
    private List<Integer> originalHits;
    private List<String> originalSounds;

    BreathScenarioGameTest(GameTestHelper h, String element) {
        this.h=h;
        this.level=h.getLevel();
        this.element=element;
        this.actor=KnifeRuleGameTest.actor(h);
        this.from=h.absolutePos(new BlockPos(5,3,2)).atY(136);
    }

    private void require(boolean value,String message) { h.assertTrue(value,element+" "+message); }

    private void floor() {
        for (var pos:floor) level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
    }
    private long changes() {
        return floor.stream().filter(p->!level.getBlockState(p).is(Blocks.STONE)
                || !level.getBlockState(p.above()).isAir()).count();
    }

    private Mob spawn(EntityType<? extends Mob> type,int distance) {
        Mob mob=type.create(level);
        var p=Vec3.atBottomCenterOf(from.south(distance));
        mob.moveTo(p.x,p.y,p.z,0,0);
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setPersistenceRequired();
        require(level.addFreshEntity(mob),"Cannot add "+type);
        return mob;
    }

    private void invoke(Mob victim, boolean cut) {
        try {
            var type=dragon.getClass();
            type.getField("burnProgress").setInt(dragon,40);
            var marker=type.getField("burnParticleX");
            marker.setDouble(dragon,-77777);
            var aim=victim.getBoundingBox().getCenter();
            BreathMatrixGameTest.breathe(dragon,aim);
            require((marker.getDouble(dragon)==-77777)==cut,"Original callback cut="+cut);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private ItemStack take(String wanted) {
        var inv=actor.getInventory();
        for (int i=1;i<36;i++) if (ConceptRules.key(inv.getItem(i)).equals(wanted))
            return BreathMatrixGameTest.reload(inv.removeItemNoUpdate(i));
        throw new AssertionError("Did not recover "+wanted);
    }

    void mounted() {
        var id=ResourceLocation.tryParse("iceandfire:fire_dragon");
        dragon=(Mob)BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElseThrow().create(level);
        var p=Vec3.atBottomCenterOf(from);
        dragon.moveTo(p.x,p.y,p.z,0,0);
        dragon.setNoAi(true);
        try { dragon.getClass().getMethod("setAgeInDays",int.class).invoke(dragon,60); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        require(level.addFreshEntity(dragon),"No mount");
        var victim=spawn(EntityType.RAVAGER,6);
        actor.moveTo(p);
        actor.getInventory().clearContent();
        var cap=SeveredCapabilityProvider.get(dragon).orElseThrow();
        try {
            com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(dragon).orElseThrow().setFullyTransformed(true);
            require(actor.startRiding(dragon,true),"Rider failed to mount");
            actor.setYRot(0);
            actor.yHeadRot=actor.yBodyRot=0;
            actor.setXRot(0);
            dragon.setYRot(actor.getYRot());
            dragon.yHeadRot=dragon.yBodyRot=actor.getYRot();
            dragon.setXRot(actor.getXRot()*.5f);
            float hp=victim.getHealth(),own=actor.getHealth();
            var drug=net.minecraft.world.item.Items.DRAGON_BREATH;
            var glass=net.minecraft.world.item.Items.GLASS_BOTTLE;
            Runnable jump=()->com.abovethememe.core.madubiao.EquineMemory.ride(level,dragon,actor,1,true,0);
            jump.run();
            require(victim.getHealth()==hp,"Free breath");
            actor.setItemInHand(MAIN_HAND,new ItemStack(drug,2));
            com.abovethememe.core.madubiao.EquineMemory.ride(level,dragon,actor,1,false,0);
            require(victim.getHealth()==hp,"No jump but fired");
            String key=NativeMobMechanicEngine.detectNativeActiveSkill(dragon);
            String cut="active_skill:"+key;
            cap.addSeveredKey(cut);
            jump.run();
            require(actor.getInventory().countItem(drug)==2 && victim.getHealth()==hp,"Severed breath fired");
            cap.getSeveredKeys().remove(cut);
            actor.getPersistentData().putLong(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN,level.getGameTime()+1);
            jump.run();
            require(actor.getInventory().countItem(drug)==2 && victim.getHealth()==hp,"Ignored rider cooldown");
            actor.getPersistentData().remove(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN);
            jump.run();
            require(actor.getInventory().countItem(drug)==1 && actor.getInventory().countItem(glass)==1,
                    "Missing payment or change");
            require(victim.getHealth()<hp && actor.getHealth()==own,"No actual damage or hurt rider "+victim.getHealth()+" rider="+actor.getHealth()+" line="+dragon.hasLineOfSight(victim)+" eye="+dragon.getEyePosition()+" target="+victim.position()+" look="+dragon.getLookAngle());
            float after=victim.getHealth();
            jump.run();
            actor.stopRiding();
            var replacement=KnifeRuleGameTest.actor(h);
            replacement.moveTo(p);
            require(replacement.startRiding(dragon,true),"Second rider");
            replacement.setItemInHand(MAIN_HAND,new ItemStack(drug));
            com.abovethememe.core.madubiao.EquineMemory.ride(level,dragon,replacement,1,true,0);
            require(replacement.getMainHandItem().is(drug) && actor.getInventory().countItem(drug)==1
                    && victim.getHealth()==after,"Cooldown reset on remount");
            replacement.stopRiding();
            System.out.println("CARE_DRAGON paid=1 bottle=1 cut=0 noJump=0 noItem=0 riderCd=1 changedRider=0 damage="+(hp-after));
        } finally {
            actor.stopRiding();
            dragon.discard();
            victim.discard();
        }
        h.succeed();
    }

    void start() {
        for (int x=-3;x<=3;x++) for (int z=4;z<=10;z++) floor.add(from.offset(x,-1,z));
        floor();
        var id=ResourceLocation.tryParse("iceandfire:"+element+"_dragon");
        dragon=(Mob)BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElseThrow().create(level);
        var p=Vec3.atBottomCenterOf(from);
        dragon.moveTo(p.x,p.y,p.z,0,0);
        try { dragon.getClass().getMethod("setAgeInDays",int.class).invoke(dragon,60); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        Mob victim=spawn(EntityType.RAVAGER,7);
        var cap=SeveredCapabilityProvider.get(dragon).orElseThrow();
        key=NativeMobMechanicEngine.detectNativeActiveSkill(dragon);
        require(key.startsWith("dragon_breath|"+id+"|"),"Wrong registration "+key);
        float hp=victim.getHealth();
        probe.begin(level,victim);
        try {invoke(victim,false);} finally {probe.end();}
        System.out.println("BREATH_NATIVE "+element+" elapsed=direct damage="+(hp-victim.getHealth())+
                " fire="+victim.isOnFire()+" frozen="+victim.getTicksFrozen()+" aggro="+(victim.getLastHurtByMob()==dragon)+
                " changed="+changes()+" audio="+probe.sounds);
        require(ModMechanicInspector.severNativeActiveSkill(level,dragon,cap,key,actor),"Cannot cut native");
        full=take(key);
        invoke(victim,true);
        victim.discard();
        clear();
        floor();
        phase(0);
    }

    private void clear() {
        for (var pos:floor) {
            level.removeBlock(pos.above(),false);
            level.removeBlock(pos,false);
        }
    }

    private void phase(int index) {
        var name=List.of("whole","cues","effect","joined").get(index);
        if (index==1) {
            actor.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            actor.setItemInHand(OFF_HAND,full);
            var focus=ConceptRules.item(actor,OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM,full);
            boolean reverse=element.equals("ice");
            var detached=KnifeRuleGameTest.take(h,focus,reverse ? "channel:effect" : "channel:cues");
            var rest=actor.getInventory().removeItemNoUpdate(40);
            effect=reverse ? detached : rest;
            sound=reverse ? rest : detached;
            require(ConceptRules.key(effect).startsWith("skill_effect|") && ConceptRules.key(sound).startsWith("skill_cues|"),"Wrong cut");
            require(ConceptItemGrafting.canGraft(new ItemStack(Items.APPLE),effect),"Apple did not accept directed effect");
            var other=JsonTraitPaperItem.createNativeSkillPaper(key,"same species");
            var misplaced=new SkillChannels().cut(ConceptRules.item(actor,OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM,other),"cues");
            require(!join(misplaced,effect),"Mixed different cuts of same species");
            require(!join(sound,sound.copy()),"Two cues merged");
            require(join(misplaced,other),"Unrelated pair consumed");
            actor.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        }
        var caster=spawn(EntityType.PIG,0);
        var victim=spawn(EntityType.RAVAGER,7);
        var sheet=index==1 ? sound : index==2 ? effect : full;
        String spec=ConceptRules.key(sheet);
        float hp=victim.getHealth();
        require(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level,caster,sheet)!=null,"Grant "+name);
        sheet.shrink(1);
        var cap=SeveredCapabilityProvider.get(caster).orElseThrow();
        var prior=DynamicModBehaviorSniffer.collectObservedEntries(caster,cap).stream().map(e->e.keyId()).toList();
        probe.begin(level,victim);
        boolean ok=NativeMobMechanicEngine.castSkillFromHost(level,caster,victim,spec);
        if (!ok) probe.end();
        require(ok,"Cast "+name+" "+spec);
        require(!NativeMobMechanicEngine.castSkillFromHost(level,caster,victim,spec),"Immediate repeat");
        h.runAfterDelay(19,()->{
            probe.end();
            float damage=hp-victim.getHealth();
            boolean fire=victim.isOnFire(), ice=victim.getTicksFrozen()>0;
            boolean revenge=victim.getLastHurtByMob()==caster;
            long blocks=changes();
            System.out.println("BREATH_PHASE "+element+" "+name+" damage="+damage+" fire="+fire+
                    " frozen="+ice+" changed="+blocks+" aggro="+revenge+" pulses="+probe.hits+
                    " audio="+probe.sounds+" actor="+BuiltInRegistries.ENTITY_TYPE.getKey(caster.getType()));
            boolean real=index!=1;
            require(blocks==0 && (damage>0)==real && revenge==real,"Damage, ownership or terrain "+name);
            require(fire==(real && element.equals("fire")) && ice==(real && element.equals("ice")),"Element "+name);
            if (index==0) {
                originalDamage=damage;
                originalHits=List.copyOf(probe.hits);
                originalSounds=List.copyOf(probe.sounds);
                require(originalHits.equals(List.of(0,2,4,6,8,10,12,14)) && originalSounds.size()==(element.equals("lightning")?12:4),
                        "Missing or mistimed damage or sound");
            }
            require(!real || damage==originalDamage,"Damage mismatch "+name);
            require(probe.hits.equals(real ? originalHits : List.of()),"Pulse mismatch "+name);
            require(probe.sounds.equals(index==2 ? List.of() : originalSounds),"Sound mismatch "+name);
            require(caster.getType()==EntityType.PIG && !caster.isInvisible(),"Caster model "+name);
            actor.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            var learned=DynamicModBehaviorSniffer.collectObservedEntries(caster,cap).stream()
                    .map(e->e.keyId()).filter(k->!prior.contains(k)).toList();
            require(learned.isEmpty(),"Delayed graft became a second ability "+learned);
            ConceptKnifeDispatcher.severBorrowedTrait(level,actor,caster,"active_skill:"+spec);
            var back=take(spec);
            if (index==1) sound=back;
            else if (index==2) effect=back;
            else full=back;
            caster.discard();
            victim.discard();
            if (index<2) phase(index+1);
            else if (index==2) {
                require(!join(sound,effect),"Merge reset cooldown");
                h.runAfterDelay(43,()->{
                    var staleA=sound.copy();
                    var staleB=effect.copy();
                    require(element.equals("ice") ? join(effect,sound) : join(sound,effect),"Join rejected");
                    full=actor.getInventory().removeItemNoUpdate(0);
                    require(ConceptRules.key(full).equals(key) && actor.getOffhandItem().isEmpty(),"Lost original");
                    require(!join(staleA,staleB) && !ConceptItemGrafting.canGraft(new ItemStack(Items.STICK),staleB)
                            && !NativeMobMechanicEngine.canCastSkillFromHost(ConceptRules.key(staleA)),"Pair used twice");
                    phase(3);
                });
            } else {
                require(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level,dragon,full)!=null,"Restore rejected");
                Mob last=spawn(EntityType.RAVAGER,7);
                invoke(last,false);
                last.discard();
                dragon.discard();
                clear();
                System.out.println("BREATH_RETURN "+element+" original=1/0/1 stale=0 crossed=0 early=0");
                h.succeed();
            }
        });
    }

    void interrupt() {
        var caster=spawn(EntityType.PIG,0);
        var victim=spawn(EntityType.RAVAGER,7);
        String spec="dragon_breath|iceandfire:ice_dragon|Ice";
        var paper=JsonTraitPaperItem.createNativeSkillPaper(spec,"Ice");
        require(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level,caster,paper)!=null,"Grant timed breath");
        require(NativeMobMechanicEngine.castSkillFromHost(level,caster,victim,spec),"Initial pulse");
        float first=victim.getHealth();
        var cap=SeveredCapabilityProvider.get(caster).orElseThrow();
        cap.setTimeFreezeTicks(80);
        h.runAfterDelay(6,()->{
            require(first<100 && victim.getHealth()==first,"Frozen caster still dealt damage");
            cap.setTimeFreezeTicks(0);
            h.runAfterDelay(4,()->{
                float resumed=victim.getHealth();
                require(resumed<first,"No pulse after thaw");
                for (int i=0;i<4;i++) level.setBlockAndUpdate(from.south(3).above(i),Blocks.STONE.defaultBlockState());
                h.runAfterDelay(4,()->{
                    for (int i=0;i<4;i++) level.removeBlock(from.south(3).above(i),false);
                    require(victim.getHealth()==resumed,"Pierced wall");
                    h.runAfterDelay(4,()->{
                        require(victim.getHealth()==resumed,"Cancelled breath restarted");
                        caster.discard();
                        victim.discard();
                        var next=spawn(EntityType.PIG,0);
                        var lost=spawn(EntityType.RAVAGER,7);
                        var second=JsonTraitPaperItem.createNativeSkillPaper(spec,"Ice");
                        require(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level,next,second)!=null
                                && NativeMobMechanicEngine.castSkillFromHost(level,next,lost,spec),"Second cast");
                        lost.discard();
                        var bystander=spawn(EntityType.RAVAGER,7);
                        h.runAfterDelay(18,()->{
                            require(bystander.getHealth()==100 && bystander.getTicksFrozen()==0,"Retargeted after loss");
                            bystander.discard();
                            next.discard();
                            System.out.println("BREATH_STOP freeze=0 resume=1 wall=0 restart=0 lost=0");
                            h.succeed();
                        });
                    });
                });
            });
        });
    }

    private int shots(ServerPlayer owner) {
        var projectiles=level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class,
                owner.getBoundingBox().inflate(10),p->p.getOwner()==owner);
        projectiles.forEach(p->p.discard());
        return projectiles.size();
    }

    void cost() {
        var recipient=KnifeRuleGameTest.actor(h);
        recipient.moveTo(Vec3.atBottomCenterOf(from));
        var id="iceandfire:lich_staff";
        var staff=new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(id)).orElseThrow());
        actor.setItemInHand(MAIN_HAND,staff);
        staff.use(level,actor,MAIN_HAND);
        actor.stopUsingItem();
        require(shots(actor)==1 && staff.getDamageValue()==1,"Staff baseline");
        var skill=ItemMechanicInspector.severItemTrait(actor,staff,OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                0,"item_power:"+id);
        var stick=new ItemStack(Items.STICK);
        require(ConceptItemGrafting.graftTraitOntoItem(stick,BreathMatrixGameTest.reload(skill)),"Staff graft");
        recipient.setItemInHand(MAIN_HAND,stick);
        stick.use(level,recipient,MAIN_HAND);
        require(shots(recipient)==0 && ConceptItemGrafting.createGraftedProxyStack(stick).getDamageValue()==1,
                "Transfer reset the original timer");
        h.runAfterDelay(6,()->{
            stick.use(level,recipient,MAIN_HAND);
            recipient.stopUsingItem();
            stick.use(level,recipient,MAIN_HAND);
            require(shots(recipient)==1 && ConceptItemGrafting.createGraftedProxyStack(stick).getDamageValue()==2,
                    "Duplicate or free cast");
            var user=KnifeRuleGameTest.actor(h);
            user.moveTo(Vec3.atBottomCenterOf(from));
            String bowId="iceandfire:dragonbone_bow";
            var bow=new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(bowId)).orElseThrow());
            var sheet=ItemMechanicInspector.severItemTrait(bow,OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,"item_power:"+bowId);
            var handle=new ItemStack(Items.STICK);
            require(ConceptItemGrafting.graftTraitOntoItem(handle,sheet),"Bow graft");
            user.setItemInHand(MAIN_HAND,handle);
            var spec=NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                    .filter(s->s.startsWith("item_power_cast|"+bowId+";MAINHAND|")).findFirst().orElseThrow();
            require(!NativeMobMechanicEngine.castSkillSpec(level,user,spec) && shots(user)==0
                    && ConceptItemGrafting.createGraftedProxyStack(handle).getDamageValue()==0,"Free bow charge");
            var ammo=BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse("iceandfire:dragonbone_arrow")).orElseThrow();
            user.getInventory().setItem(6,new ItemStack(ammo));
            require(NativeMobMechanicEngine.castSkillSpec(level,user,spec),"Could not charge after supplying ammo");
            h.runAfterDelay(12,()->{
                require(shots(user)==0 && NativeMobMechanicEngine.castSkillSpec(level,user,spec),"Cannot release");
                require(shots(user)==1 && user.getInventory().getItem(6).isEmpty() && user.getMainHandItem()==handle
                        && ConceptItemGrafting.createGraftedProxyStack(handle).getDamageValue()==1,"Bow settlement");
                require(!NativeMobMechanicEngine.castSkillSpec(level,user,spec) && shots(user)==0,"Repeated shot");
                System.out.println("BREATH_COST transfer=0 after=1 duplicate=0 wear=2 empty=0 restock=1 arrows=0 bowWear=1");
                h.succeed();
            });
        });
    }

    private boolean join(ItemStack a,ItemStack b) {
        String left=ConceptRules.key(a), right=ConceptRules.key(b);
        actor.setItemInHand(MAIN_HAND,a);
        actor.setItemInHand(OFF_HAND,b);
        actor.setShiftKeyDown(true);
        var result=a.use(level,actor,MAIN_HAND);
        actor.setShiftKeyDown(false);
        if (result.getResult().consumesAction()) return actor.getOffhandItem().isEmpty();
        require(a.getCount()==1 && b.getCount()==1 && left.equals(ConceptRules.key(a))
                && right.equals(ConceptRules.key(b)),"Rejected join changed sheets");
        actor.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        actor.setItemInHand(OFF_HAND,ItemStack.EMPTY);
        return false;
    }
}
