package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;
import static net.minecraft.world.entity.EquipmentSlot.*;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class WearablePartGameTest {
    private static final String HELMET="mekanism:mekasuit_helmet";
    private static final ToolRatings LAYER=new ToolRatings();

    private static ItemStack take(GameTestHelper h,Focus f,String path) {
        var rows=ConceptRules.entries(f);
        var row=rows.stream().filter(r->!r.severed() && r.keyId().startsWith(ToolRatings.PREFIX+path+"/"))
                .findFirst().orElseThrow(()->new AssertionError("No "+path+" in "+rows.stream().map(r->r.keyId()).toList()));
        var key=row.keyId().substring(ToolRatings.PREFIX.length());
        var paper=LAYER.cut(f,key);
        h.assertTrue(!paper.isEmpty() && LAYER.cut(f,key).isEmpty(),"Empty or duplicate "+path);
        return paper;
    }
    private static void give(GameTestHelper h,Focus f,ItemStack paper) {
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty(),"Cannot apply "+ConceptRules.key(paper));
    }
    private static void cold(GameTestHelper h,LivingEntity owner,boolean walks,boolean warm,String phase) {
        boolean snow=PowderSnowBlock.canEntityWalkOnPowderSnow(owner);
        boolean freeze=owner.canFreeze();
        h.assertTrue(snow==walks && freeze!=warm,phase+" snow="+snow+" canFreeze="+freeze);
    }
    private static boolean mask(ServerPlayer p,EnderMan mob) {
        return CommonHooks.shouldSuppressEnderManAnger(mob,p,p.getItemBySlot(HEAD));
    }
    private static ItemStack helmet() {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(HELMET)).orElseThrow());
    }

    @GameTest(template="arena",batch="wearable_parts",timeoutTicks=100)
    public static void snowAndWarmthCanChangeOwnersIndependently(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var friend=player(h,pos.east(2));
            var boots=new ItemStack(Items.LEATHER_BOOTS);
            boots.setDamageValue(7);
            p.setItemSlot(FEET,boots);
            cold(h,p,true,true,"intact");
            var food=new ItemStack(Items.APPLE);
            give(h,held(p,food),take(h,held(p,boots),"snow_walk/item"));
            cold(h,p,false,true,"missing walk");
            var apple=com.abovethememe.port.StackData.load(com.abovethememe.port.StackData.serializeNBT(food));
            p.getInventory().setItem(13,apple);
            cold(h,p,false,true,"in bag");
            give(h,ConceptRules.entity(p,friend),take(h,held(p,boots),"warmth/item"));
            cold(h,p,false,false,"both missing");
            cold(h,friend,false,true,"friend");
            p.setItemInHand(OFF_HAND,p.getInventory().removeItemNoUpdate(13));
            cold(h,p,true,false,"offhand");
            h.assertTrue(boots.is(ItemTags.FREEZE_IMMUNE_WEARABLES) && !boots.canWalkOnPowderedSnow(p)
                    && !ToolWork.installed(apple),"Changed tags, native query or tool actions");
            give(h,held(p,boots),take(h,held(p,apple),"take/snow_walk"));
            give(h,held(p,boots),take(h,ConceptRules.self(friend),"take/warmth"));
            cold(h,p,true,true,"restored");
            cold(h,friend,false,false,"friend detached");
            h.assertTrue(boots.getDamageValue()==7 && !ToolRatings.altered(boots) && MiningGrants.on(apple)==null,
                    "Native repair changed wear or left residue");
            System.out.println("WEAR_SPLIT boots walk=apple offhand bag=off warmth=friend tags=kept restored wear=7");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="wearable_parts",timeoutTicks=100)
    public static void modMaskAndGoldAreSeparateEvenOnSharedArmorClasses(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var mob=EntityType.ENDERMAN.create(h.getLevel());
            var cow=EntityType.COW.create(h.getLevel());
            cow.moveTo(pos.getX()+2.5,pos.getY(),pos.getZ()+.5,0,0);
            var source=helmet();
            p.setItemSlot(HEAD,source);
            h.assertTrue(mask(p,mob) && PiglinAi.isWearingGold(p) && !p.canFreeze(),"Bad control "+HELMET);
            var src=held(p,source);
            h.assertTrue(ConceptRules.entries(src).stream().noneMatch(row->row.keyId().startsWith(ToolRatings.PREFIX+"snow_walk/")),
                    "Helmet offered the boot hook");
            var hat=new ItemStack(Items.IRON_HELMET);
            give(h,held(p,hat),take(h,src,"ender_mask/item"));
            h.assertTrue(!mask(p,mob) && PiglinAi.isWearingGold(p) && !p.canFreeze(),"Mask cut leaked");
            var under=pos.below();
            h.getLevel().setBlockAndUpdate(under,Blocks.BRICKS.defaultBlockState());
            var floor=ConceptRules.block(p,under);
            var animal=ConceptRules.entity(p,cow);
            give(h,animal,take(h,src,"piglin_neutral/item"));
            h.assertTrue(!PiglinAi.isWearingGold(p) && PiglinAi.isWearingGold(cow) && cow.canFreeze() && !p.canFreeze(),
                    "Cow acquired the wrong benefits");
            give(h,floor,take(h,animal,"take/piglin_neutral"));
            h.assertTrue(PiglinAi.isWearingGold(p) && !PiglinAi.isWearingGold(cow),"Floor ownership");
            give(h,src,take(h,floor,"take/piglin_neutral"));
            p.setItemSlot(HEAD,hat);
            h.assertTrue(mask(p,mob) && !PiglinAi.isWearingGold(p) && p.canFreeze(),"Mask carried siblings");
            give(h,src,take(h,held(p,hat),"take/ender_mask"));
            h.assertTrue(!mask(p,mob),"Mask leaked after removal");
            p.setItemSlot(HEAD,source);
            h.assertTrue(mask(p,mob) && PiglinAi.isWearingGold(p) && !p.canFreeze() && !ToolRatings.altered(source),"Restore");
            System.out.println("WEAR_MOD "+HELMET+" mask=iron_helmet gold=cow/floor freeze=source restored");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="wearable_parts",timeoutTicks=100)
    public static void cuttingAroundAnIntactWearablePowerPreservesEachHole(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var mob=EntityType.ENDERMAN.create(h.getLevel());
            var source=helmet();
            var mask=take(h,held(p,source),"ender_mask/item");
            var row=ItemMechanicInspector.collectItemEntries(source).stream()
                    .filter(r->r.keyId().equals("item_power:"+HELMET)).findFirst().orElseThrow();
            var whole=ItemMechanicInspector.severItemTrait(p,source,row.kind(),row.traitBit(),row.keyId());
            h.assertTrue(!whole.isEmpty(),"Cannot transfer remaining equipment rules");
            var warmth=take(h,held(p,whole),"warmth/paper");
            var stick=new ItemStack(Items.STICK);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick,whole),"Cannot graft remainder");
            p.setItemInHand(OFF_HAND,stick);
            h.assertTrue(!mask(p,mob) && p.canFreeze() && PiglinAi.isWearingGold(p),"Lost holes after mount");
            var graft=held(p,stick);
            var gold=take(h,graft,"piglin_neutral/graft");
            h.assertTrue(!PiglinAi.isWearingGold(p),"Re-cut failed");
            // A hole in the first source must not hide another intact copy in the other hand.
            var other=helmet();
            var duplicate=ItemMechanicInspector.severItemTrait(p,other,row.kind(),row.traitBit(),row.keyId());
            var second=new ItemStack(Items.FLINT);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(second,duplicate),"Second source rejected");
            p.setItemInHand(MAIN_HAND,stick);
            p.setItemInHand(OFF_HAND,second);
            h.assertTrue(mask(p,mob) && !p.canFreeze() && PiglinAi.isWearingGold(p),"First source hid intact copy");
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            p.setItemInHand(OFF_HAND,stick);
            give(h,graft,mask);
            h.assertTrue(mask(p,mob) && p.canFreeze() && !PiglinAi.isWearingGold(p),"Wrong restored mask");
            give(h,graft,gold);
            give(h,graft,warmth);
            h.assertTrue(mask(p,mob) && !p.canFreeze() && PiglinAi.isWearingGold(p) && MiningGrants.on(stick)==null,
                    "Did not restore embedded source");
            p.setItemInHand(OFF_HAND,ItemStack.EMPTY);
            h.assertTrue(!mask(p,mob) && p.canFreeze() && !PiglinAi.isWearingGold(p),"Unequipped stick leaked");
            System.out.println("WEAR_WHOLE "+HELMET+" cut=item/paper/graft restored=3 second=visible unequip=off");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="wearable_parts",timeoutTicks=100)
    public static void sameRuleTraversesFiveHostsWithoutLeavingCopies(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var friend=com.abovethememe.gametest.PortFixtures.rider(h.getLevel(),
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"WearRider"));
            friend.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            friend.moveTo(pos.getX()+2.5,pos.getY(),pos.getZ()+.5,0,0);
            var boots=new ItemStack(Items.LEATHER_BOOTS);
            var src=held(p,boots);
            var horse=EntityType.HORSE.create(h.getLevel());
            horse.moveTo(pos.getX()+2.5,pos.getY(),pos.getZ()+.5,0,0);
            h.getLevel().addFreshEntity(horse);
            var rider=ConceptRules.entity(p,friend);
            var mount=ConceptRules.entity(p,horse);
            give(h,rider,take(h,src,"warmth/item"));
            cold(h,friend,false,true,"recipient");
            give(h,mount,take(h,rider,"take/warmth"));
            cold(h,friend,false,false,"unmounted");
            cold(h,horse,false,true,"horse");
            h.assertTrue(friend.startRiding(horse,true),"Cannot mount horse");
            cold(h,friend,false,true,"mounted");
            friend.stopRiding();
            cold(h,friend,false,false,"dismount");
            var stick=new ItemStack(Items.STICK);
            var apple=new ItemStack(Items.APPLE);
            give(h,held(p,stick),take(h,mount,"take/warmth"));
            cold(h,horse,false,false,"horse detached");
            p.setItemInHand(OFF_HAND,stick);
            cold(h,p,false,true,"stick");
            give(h,held(p,apple),take(h,held(p,stick),"take/warmth"));
            cold(h,p,false,false,"stick detached");
            p.setItemInHand(OFF_HAND,apple);
            cold(h,p,false,true,"apple");
            var floor=ConceptRules.block(p,pos.below());
            h.getLevel().setBlockAndUpdate(pos.below(),Blocks.BRICKS.defaultBlockState());
            give(h,floor,take(h,held(p,apple),"take/warmth"));
            cold(h,p,false,true,"floor");
            p.moveTo(pos.getX()+1.5,pos.getY(),pos.getZ()+.5,0,0);
            cold(h,p,false,false,"step off");
            give(h,src,take(h,floor,"take/warmth"));
            p.setItemSlot(FEET,boots);
            cold(h,p,true,true,"native restored");
            h.assertTrue(!ToolRatings.altered(boots) && MiningGrants.on(stick)==null && MiningGrants.on(apple)==null
                    && MiningGrants.read(rider)==null && MiningGrants.read(mount)==null && MiningGrants.read(floor)==null,
                    "Left a phantom grant");
            horse.discard();
            System.out.println("WEAR_HOSTS warmth=player/horse/stick/apple/floor dismount=off stepOff=off restored");
            h.succeed();
        });
    }
}
