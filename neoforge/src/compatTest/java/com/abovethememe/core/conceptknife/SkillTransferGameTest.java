package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class SkillTransferGameTest {
    private static final String FIRE="iceandfire:fire_dragon";
    private static final String EGG="lay_egg|minecraft:chicken|Egg";

    private static ItemStack take(ServerPlayer p,String key) {
        var inv=p.getInventory();
        for (int i=0;i<inv.getContainerSize();i++)
            if (key.equals(ConceptRules.key(inv.getItem(i)))) return inv.removeItemNoUpdate(i);
        throw new AssertionError("No paper "+key);
    }
    private static ItemStack recut(GameTestHelper h,ServerPlayer p,ItemStack item) {
        var row=ItemMechanicInspector.collectItemEntries(item).stream()
                .filter(r->r.keyId().equals("ungraft:0")).findFirst().orElseThrow();
        var back=ItemMechanicInspector.severItemTrait(p,item,row.kind(),row.traitBit(),row.keyId());
        h.assertTrue(!back.isEmpty() && ConceptItemGrafting.getGraftedActiveSkills(item).isEmpty()
                && ConceptItemGrafting.getGraftedTraitsTag(item).isEmpty(),"Carrier still active");
        return back;
    }
    private static ItemStack apply(GameTestHelper h,ServerPlayer p,ItemStack item,ItemStack paper) {
        var slot=new Slot(p.getInventory(),8,0,0);
        slot.set(item);
        h.assertTrue(paper.getItem().overrideStackedOnOther(paper,slot,ClickAction.SECONDARY,p)
                && paper.isEmpty(),"Right click did not graft");
        return p.getInventory().removeItemNoUpdate(8);
    }
    private static void dragons(GameTestHelper h,Runnable task) {
        if (!SkillAssessment.installedDragon(FIRE)) {
            System.out.println("TRANSFER_SKIPPED no dragon");
            h.succeed();
        } else ready(h,task);
    }

    @GameTest(template="arena",batch="free_skill_meal",timeoutTicks=100)
    public static void dragonThroughStickAndFood(GameTestHelper h) {
        dragons(h,()->{
            var level=h.getLevel();
            var at=h.absolutePos(new BlockPos(5,4,3));
            var user=player(h,at);
            var dragon=(Mob)BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.tryParse(FIRE)).orElseThrow().create(level);
            var cap=SeveredCapabilityProvider.get(dragon).orElseThrow();
            var key=NativeMobMechanicEngine.detectNativeActiveSkill(dragon);
            h.assertTrue(key.startsWith("dragon_breath|"+FIRE+"|")
                    && ModMechanicInspector.severNativeActiveSkill(level,dragon,cap,key,user)
                    && !ModMechanicInspector.severNativeActiveSkill(level,dragon,cap,key,user),"Dragon cut");
            var stick=apply(h,user,new ItemStack(Items.STICK),take(user,key));
            h.assertTrue(ConceptItemGrafting.getGraftedActiveSkills(stick).contains(key),"Stick cannot cast");
            var plain=apply(h,user,new ItemStack(Items.APPLE,4),recut(h,user,stick));
            h.assertTrue(plain.getCount()==3 && !ConceptItemGrafting.hasAnyGraft(plain),"Attaching changed all apples");
            var apple=user.getInventory().items.stream().filter(s->s.is(Items.APPLE)).findFirst().orElseThrow();
            var saved=com.abovethememe.port.StackData.load(com.abovethememe.port.StackData.serializeNBT(apple));
            apple.shrink(1);
            h.assertTrue(saved.getCount()==1 && ConceptItemGrafting.getGraftedActiveSkills(saved).isEmpty(),"Hand cast");
            var meal=apply(h,user,new ItemStack(Items.MUSHROOM_STEW),recut(h,user,saved));
            var target=h.spawnWithNoFreeWill(EntityType.RAVAGER,5,4,8);
            var hp=target.getHealth();
            user.getFoodData().setFoodLevel(6);
            user.setItemInHand(MAIN_HAND,meal);
            meal.use(level,user,MAIN_HAND);
            user.stopUsingItem();
            h.assertTrue(target.getHealth()==hp && meal.getCount()==1
                    && !NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).contains(key),"Free interrupted cast");
            finish(user,meal);
            h.assertTrue(target.getHealth()<hp && target.isOnFire() && user.getMainHandItem().is(Items.BOWL)
                    && !ConceptItemGrafting.hasAnyGraft(user.getMainHandItem()),"No fire or bowl "+target.getHealth());
            System.out.println("TRANSFER_MEAL_OK dragon=1/0 stick=1/0 stack=3+1 interrupt=0 bowl=1 damage="+(hp-target.getHealth()));
            target.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="free_skill_stone",timeoutTicks=100)
    public static void splitDirectedStoneReloadAndRecover(GameTestHelper h) {
        dragons(h,()->{
            var level=h.getLevel();
            var at=h.absolutePos(new BlockPos(5,5,4));
            var user=player(h,at.north());
            var sheet=JsonTraitPaperItem.createNativeSkillPaper("dragon_breath|"+FIRE+"|Fire","dragon");
            var cues=new SkillChannels().cut(held(user,sheet),"cues");
            String key=ConceptRules.key(sheet);
            h.assertTrue(key.startsWith("skill_effect|"),"Split failed");
            var front=h.spawnWithNoFreeWill(EntityType.RAVAGER,5,4,9);
            var behind=h.spawnWithNoFreeWill(EntityType.COW,5,4,2);
            float hp=front.getHealth(),other=behind.getHealth();
            level.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
            user.setShiftKeyDown(true);
            user.setItemInHand(MAIN_HAND,sheet);
            var hit=new BlockHitResult(Vec3.atCenterOf(at).add(0,0,.5),Direction.SOUTH,at,false);
            h.assertTrue(sheet.getItem().useOn(new UseOnContext(user,MAIN_HAND,hit)).consumesAction()
                    && sheet.isEmpty(),"Stone refused effect");
            user.setShiftKeyDown(false);
            var store=BlockMechanicManager.BlockSeverSavedData.get(level).abilities;
            var snapshot=new CompoundTag();
            store.save(at.asLong(),snapshot);
            store.remove(at);
            h.assertTrue(store.load(at.asLong(),snapshot.getCompound("abilities")),"Reload");
            level.setBlockAndUpdate(at.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            store.tick(level,level.getGameTime());
            float loss=hp-front.getHealth();
            h.assertTrue(loss>0 && front.isOnFire() && behind.getHealth()==other && !behind.isOnFire(),"Wrong outlet "+snapshot);
            store.tick(level,level.getGameTime()+25);
            h.assertTrue(hp-front.getHealth()==loss,"Constant power recast");
            var row=BlockMechanicManager.collectBlockEntries(level,at).stream()
                    .filter(r->r.keyId().startsWith("block_ability:")).findFirst().orElseThrow();
            h.assertTrue(BlockMechanicManager.severBlockTrait(level,at,row.traitBit(),row.keyId(),user),"Stone recut");
            var recovered=take(user,key);
            h.assertTrue(!BlockSkillGrafts.cast(level,Vec3.atCenterOf(at),user.getUUID(),null,
                    ConceptRules.data(recovered),new Vec3(0,0,1)),"Cooldown vanished on cut");
            h.assertTrue(BlockSkillGrafts.cast(level,Vec3.atCenterOf(at),user.getUUID(),null,
                    ConceptRules.data(cues),new Vec3(0,0,1)) && hp-front.getHealth()==loss,"Cue dealt damage");
            System.out.println("TRANSFER_STONE_OK reload=south front="+loss+" behind=0 held=0 cue=0 recut=cooldown");
            front.discard();
            behind.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="free_skill_egg",timeoutTicks=100)
    public static void grantAndRecoverOnChicken(GameTestHelper h) {
        dragons(h,()->{
            var level=h.getLevel();
            var at=h.absolutePos(new BlockPos(5,4,3));
            var user=player(h,at.east());
            var hen=h.spawnWithNoFreeWill(EntityType.CHICKEN,5,4,3);
            var victim=h.spawnWithNoFreeWill(EntityType.RAVAGER,5,4,8);
            String key="dragon_breath|iceandfire:ice_dragon|Ice";
            var sheet=JsonTraitPaperItem.createNativeSkillPaper(key,"ice");
            user.setItemInHand(MAIN_HAND,sheet);
            sheet.getItem().interactLivingEntity(sheet,user,hen,MAIN_HAND);
            h.assertTrue(sheet.isEmpty() && victim.getTicksFrozen()==0,"Early cast");
            lay(h,hen,at);
            h.assertTrue(victim.getTicksFrozen()>0,"No breath on egg");
            ConceptKnifeDispatcher.severBorrowedTrait(level,user,hen,"active_skill:"+key);
            var original=take(user,key);
            h.assertTrue(!NativeMobMechanicEngine.collectAllAvailableActiveSkills(hen).contains(key)
                    && JsonTraitPaperItem.applyPaperPermanentlyToEntity(level,user,original)!=null
                    && NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).contains(key),"Cannot transfer to player");
            System.out.println("TRANSFER_HEN_OK egg=1 frozen="+victim.getTicksFrozen()+" recut=1 player=1");
            victim.discard();
            hen.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="free_skill_feed",timeoutTicks=100)
    public static void acceptedFeedOwnsCastAndFailedCastReturns(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var at=h.absolutePos(new BlockPos(5,4,3));
            var user=player(h,at);
            var cow=h.spawnWithNoFreeWill(EntityType.COW,5,4,4);
            var pig=h.spawnWithNoFreeWill(EntityType.PIG,6,4,4);
            var food=apply(h,user,new ItemStack(Items.WHEAT),JsonTraitPaperItem.createNativeSkillPaper(EGG,"hen"));
            user.setItemInHand(MAIN_HAND,food);
            user.interactOn(pig,MAIN_HAND);
            h.assertTrue(!food.isEmpty() && !pig.isInLove(),"Wrong animal");
            user.interactOn(cow,MAIN_HAND);
            var eggs=level.getEntitiesOfClass(ThrownEgg.class,cow.getBoundingBox().inflate(3));
            h.assertTrue(eggs.size()==1 && eggs.get(0).getOwner()==cow && food.isEmpty(),"Feeding cast "+eggs.size());
            user.getPersistentData().putLong(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN,level.getGameTime()+50);
            finish(user,apply(h,user,new ItemStack(Items.APPLE),JsonTraitPaperItem.createNativeSkillPaper(EGG,"hen")));
            h.assertTrue(user.getMainHandItem().isEmpty() && take(user,EGG).getCount()==1,"Failed cast not returned");
            h.assertTrue(level.getEntitiesOfClass(ThrownEgg.class,cow.getBoundingBox().inflate(3)).size()==1,"Double cast");
            System.out.println("TRANSFER_FEED_OK pig=0 cow=1 owner=cow cooldown=refund");
            h.succeed();
        });
    }

    public static final class AudioProbe {
        int sounds;
        @net.neoforged.bus.api.SubscribeEvent
        public void hear(net.neoforged.neoforge.event.PlayLevelSoundEvent event) {
            if (event.getSound()!=null) sounds++;
        }
    }

    @GameTest(template="arena",batch="free_skill_channels",timeoutTicks=100)
    public static void soundImageAndEffectStaySeparate(GameTestHelper h) {
        dragons(h,()->{
            var level=h.getLevel();
            var at=h.absolutePos(new BlockPos(5,5,3));
            var user=player(h,at.north());
            var victim=h.spawnWithNoFreeWill(EntityType.RAVAGER,5,4,8);
            var audio=new AudioProbe();
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(audio);
            try {
                for (String element:java.util.List.of("fire","ice","lightning")) {
                    String skill="dragon_breath|iceandfire:"+element+"_dragon|Dragon";
                    var damage=JsonTraitPaperItem.createNativeSkillPaper(skill,element);
                    var split=new SkillChannels();
                    var visual=split.cut(held(user,damage),"cues");
                    var original=ConceptRules.key(visual);
                    var sound=split.cut(held(user,visual),"sound");
                    var before=ConceptRules.key(sound);
                    h.assertTrue(!SkillAssessment.ready(original) && SkillAssessment.ready(before)
                            && SkillAssessment.ready(ConceptRules.key(visual)),"Track validity "+before);
                    var wand=apply(h,user,new ItemStack(Items.STICK),sound);
                    var returned=recut(h,user,wand);
                    var center=Vec3.atCenterOf(at);
                    var facing=new Vec3(0,0,1);
                    float hp=victim.getHealth();
                    audio.sounds=0;
                    h.assertTrue(BlockSkillGrafts.cast(level,center,user.getUUID(),null,ConceptRules.data(visual),facing)
                            && audio.sounds==0 && victim.getHealth()==hp,"Image invoked sound or damage");
                    h.assertTrue(BlockSkillGrafts.cast(level,center,user.getUUID(),null,ConceptRules.data(returned),facing)
                            && audio.sounds>0 && victim.getHealth()==hp,"Sound was silent or dealt damage "+audio.sounds);
                    int count=audio.sounds;
                    var book=SkillLedger.get(level.getServer());
                    var pair=book.tracks(before,ConceptRules.key(visual));
                    h.assertTrue(pair!=null && book.reunite(pair) && !SkillAssessment.ready(before)
                            && SkillAssessment.ready(original) && pair.remaining(level.getGameTime())==20,"Track replay");
                    h.assertTrue(BlockSkillGrafts.cast(level,center,user.getUUID(),null,ConceptRules.data(damage),facing)
                            && victim.getHealth()<hp,"No independent damage "+element);
                    System.out.println("TRANSFER_TRACK_OK "+element+" sound="+count+" imageAudio=0 trackDamage=0 effect="+(hp-victim.getHealth())+" stale=invalid");
                    victim.clearFire();
                    victim.setTicksFrozen(0);
                }
            } finally { net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(audio); }
            victim.discard();
            h.succeed();
        });
    }
}
