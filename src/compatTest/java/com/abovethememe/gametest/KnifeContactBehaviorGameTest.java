package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockEssence;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockSkillGrafts;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ContactBehavior;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.network.ContactMotionPacket;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeContactBehaviorGameTest {
    private static BlockState source(String name) {
        var id = ResourceLocation.tryParse(name);
        if (!ForgeRegistries.BLOCKS.containsKey(id)) throw new AssertionError("Missing test block "+name);
        return ForgeRegistries.BLOCKS.getValue(id).defaultBlockState();
    }

    @GameTest(template = "arena", batch = "knife_native_contact_snow", timeoutTicks = 100)
    public static void snowFreezesWithoutMeltingCarrierOrCopyingInventory(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5,2,5));
        var old = level.getBlockState(pos);
        var user = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"SnowInstaller"));
        user.getAbilities().mayBuild = true;
        var snow = Blocks.POWDER_SNOW.defaultBlockState();
        level.setBlockAndUpdate(pos,Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity)level.getBlockEntity(pos);
        chest.setItem(1,new ItemStack(Items.EMERALD,8));
        var burning = h.spawnWithNoFreeWill(EntityType.COW,7,3,5);
        var visitor = h.spawnWithNoFreeWill(EntityType.COW,5,3,5);
        try {
            burning.setSecondsOnFire(3);
            double x = burning.getX();
            h.assertTrue(ContactBehavior.apply(level,pos,snow,burning),"Snow callback missing");
            burning.move(MoverType.SELF,new Vec3(1,0,0));
            h.assertTrue(Math.abs(burning.getX()-x-.9)<.001,"Snow did not see the borrowed feet state");
            h.assertTrue(level.getBlockEntity(pos)==chest && chest.getItem(1).getCount()==8,
                    "Burning visitor melted the carrier");
            h.assertTrue(BlockSkillGrafts.install(level,user,pos,BlockEssence.paper(snow),true).consumesAction(),
                    "Cannot install a powder snow contact");
            visitor.setPos(Vec3.atBottomCenterOf(pos.above()));
            for (int i=0;i<4;i++) level.tickNonPassenger(visitor);
            h.assertTrue(visitor.getTicksFrozen()>0 && level.getBlockEntity(pos)==chest,
                    "The native freeze counter was reset before aiStep");
            int frozen = visitor.getTicksFrozen();
            visitor.setPos(visitor.position().add(3,0,0));
            level.tickNonPassenger(visitor);
            h.assertTrue(visitor.getTicksFrozen()<frozen,"Borrowed snow leaked after leaving the carrier");
            AboveTheMemeMod.LOGGER.info("NATIVE_SNOW multiplier=.9 frozen={} thaw=true burningChestIntact=true",frozen);
            h.succeed();
        } finally {
            burning.discard();
            visitor.discard();
            chest.clearContent();
            level.setBlockAndUpdate(pos,old);
        }
    }

    @GameTest(template = "arena", batch = "knife_native_contact_slide", timeoutTicks = 100)
    public static void realHoneyWallRoseAndDirectionalColumns(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5,3,5));
        var old = level.getBlockState(pos);
        var above = level.getBlockState(pos.above());
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        var user = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"WallInstaller"));
        user.getAbilities().mayBuild = true;
        var visitor = h.spawnWithNoFreeWill(EntityType.COW,6,3,5);
        try {
            h.assertTrue(BlockSkillGrafts.install(level,user,pos,BlockEssence.paper(Blocks.HONEY_BLOCK.defaultBlockState()),
                    true).consumesAction(),"Honey wall did not accept the original slide");
            visitor.setPos(pos.getX()+1+visitor.getBbWidth()*.5,pos.getY()+.25,pos.getZ()+.5);
            visitor.setOnGround(false);
            visitor.setDeltaMovement(.08,-.4,.04);
            visitor.fallDistance = 7;
            BlockSkillGrafts.contact(new LivingEvent.LivingTickEvent(visitor));
            h.assertTrue(visitor.getDeltaMovement().distanceToSqr(new Vec3(.01,-.05,.005))<1e-8
                    && visitor.fallDistance==0,"Falling alongside a solid wall missed native honey sliding");
            visitor.setPos(visitor.position().add(1,0,0));
            visitor.setDeltaMovement(0,-.4,0);
            BlockSkillGrafts.contact(new LivingEvent.LivingTickEvent(visitor));
            h.assertTrue(visitor.getDeltaMovement().y==-.4,"A distant wall slowed the fall");
            var rose = Blocks.WITHER_ROSE.defaultBlockState();
            h.assertTrue(ContactBehavior.apply(level,pos,rose,visitor),"Wither rose callback not verified");
            var wither = visitor.getEffect(MobEffects.WITHER);
            h.assertTrue(level.getDifficulty()==Difficulty.PEACEFUL ? wither==null : wither!=null && wither.getDuration()==40,
                    "Rose lost its native difficulty check or duration");
            var column = Blocks.BUBBLE_COLUMN.defaultBlockState();
            level.setBlockAndUpdate(pos.above(),Blocks.AIR.defaultBlockState());
            for (boolean down : new boolean[]{true,false}) {
                var source = column.setValue(BubbleColumnBlock.DRAG_DOWN,down);
                var tag = ItemStack.of(BlockEssence.paper(source).save(new CompoundTag())).getTag();
                visitor.setDeltaMovement(Vec3.ZERO);
                h.assertTrue(BlockEssence.source(tag)==source && ContactBehavior.apply(level,pos,source,visitor)
                        && Math.abs(visitor.getDeltaMovement().y-(down ? -.03 : .1))<1e-6,
                        "Wrong bubble surface direction or lost DRAG_DOWN");
            }
            level.setBlockAndUpdate(pos.above(),Blocks.STONE.defaultBlockState());
            visitor.setDeltaMovement(Vec3.ZERO);
            ContactBehavior.apply(level,pos,column.setValue(BubbleColumnBlock.DRAG_DOWN,false),visitor);
            h.assertTrue(Math.abs(visitor.getDeltaMovement().y-.06)<1e-6,"Submerged impulse changed");
            AboveTheMemeMod.LOGGER.info("NATIVE_SLIDE wall=-.05 rose={} bubbleSurface=.1/-.03 submerged=.06",
                    wither==null ? 0 : wither.getDuration());
            h.succeed();
        } finally {
            visitor.discard();
            level.setBlockAndUpdate(pos.above(),above);
            level.setBlockAndUpdate(pos,old);
        }
    }

    @GameTest(template = "arena", batch = "knife_native_contact_player", timeoutTicks = 60)
    public static void playerContactPacketCannotBindAnotherPlayerOrDimension(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5,2,5));
        var p = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"ContactReader"));
        var peer = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"ContactPeer"));
        p.setPos(Vec3.atBottomCenterOf(pos.above()));
        peer.setPos(p.position());
        double x = p.getX();
        h.assertTrue(ContactBehavior.apply(level,pos,Blocks.COBWEB.defaultBlockState(),p),
                "Player missed the borrowed web contact");
        p.move(MoverType.SELF,new Vec3(1,0,0));
        h.assertTrue(Math.abs(p.getX()-x-.25)<.001 && peer.getX()==x,
                "Player friction was lost or affected another player");
        var frame = new ContactMotionPacket(p.getId(),level.dimension().location(),pos,
                Block.getId(Blocks.COBWEB.defaultBlockState()),new Vec3(.25,.05,.25));
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ContactMotionPacket.encode(frame,buf);
            var replay = ContactMotionPacket.decode(buf);
            var foreign = new ContactMotionPacket(p.getId(),ResourceLocation.tryParse("minecraft:the_nether"),
                    pos,frame.stateId(),frame.stuck());
            h.assertTrue(replay.matches(p) && !replay.matches(peer) && !foreign.matches(p)
                    && replay.stuck().distanceToSqr(frame.stuck())<1e-9 && !buf.isReadable(),
                    "Motion packet crossed a player or dimension boundary");
            p.setPos(p.position().add(32,0,0));
            h.assertTrue(!replay.matches(p),"Stale movement crossed a teleport");
            AboveTheMemeMod.LOGGER.info("NATIVE_CONTACT_PLAYER speed=.25 isolated=true dimension=true staleDiscard=true");
            h.succeed();
        } finally {
            buf.release();
        }
    }

    @GameTest(template = "arena", batch = "knife_native_contact", timeoutTicks = 100)
    public static void nativeContactUsesSourceStateAndLeavesChestUntouched(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5,2,5));
        var original = level.getBlockState(pos);
        level.setBlockAndUpdate(pos,Blocks.CHEST.defaultBlockState());
        var state = level.getBlockState(pos);
        var chest = (ChestBlockEntity)level.getBlockEntity(pos);
        chest.setItem(0,new ItemStack(Items.DIAMOND,7));
        var visitor = h.spawnWithNoFreeWill(EntityType.COW,5,3,5);
        try {
            var fire = Blocks.SOUL_CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING,Direction.EAST);
            var sheet = ItemStack.of(BlockEssence.paper(fire).save(new CompoundTag()));
            h.assertTrue(BlockEssence.source(sheet.getTag())==fire,"Paper dropped a facing or lit property");
            var berry = Blocks.SWEET_BERRY_BUSH.defaultBlockState();
            var web = Blocks.COBWEB.defaultBlockState();
            var magma = Blocks.MAGMA_BLOCK.defaultBlockState();
            var cactus = Blocks.CACTUS.defaultBlockState();
            h.assertTrue(ContactBehavior.stepOn(magma) && ContactBehavior.inside(cactus)
                    && ContactBehavior.inside(fire) && ContactBehavior.inside(berry) && ContactBehavior.inside(web),
                    "Missing one of the five vanilla contacts");
            float hp = visitor.getHealth();
            visitor.setShiftKeyDown(true);
            ContactBehavior.apply(level,pos,magma,visitor);
            h.assertTrue(visitor.getHealth()==hp,"Sneaking no longer bypassed magma damage");
            visitor.setShiftKeyDown(false);
            ContactBehavior.apply(level,pos,magma,visitor);
            h.assertTrue(visitor.getHealth()==hp-1 && visitor.getLastDamageSource().is(DamageTypes.HOT_FLOOR),
                    "Magma did not preserve the native hot floor damage type");
            visitor.invulnerableTime = 0;
            ContactBehavior.apply(level,pos,cactus,visitor);
            h.assertTrue(visitor.getHealth()==hp-2 && visitor.getLastDamageSource().is(DamageTypes.CACTUS),
                    "Cactus damage changed type");
            visitor.invulnerableTime = 0;
            hp = visitor.getHealth();
            ContactBehavior.apply(level,pos,fire.setValue(CampfireBlock.LIT,false),visitor);
            h.assertTrue(hp==visitor.getHealth(),"A cold campfire hurt the visitor");
            h.assertTrue(ContactBehavior.apply(level,pos,fire,visitor) && visitor.getHealth()==hp-2,
                    "Soul campfire did not use its real lit fireDamage value");
            visitor.invulnerableTime = 0;
            hp = visitor.getHealth();
            visitor.xOld = visitor.getX()-.4;
            ContactBehavior.apply(level,pos,berry.setValue(SweetBerryBushBlock.AGE,0),visitor);
            h.assertTrue(visitor.getHealth()==hp,"Age-zero bush dealt damage");
            ContactBehavior.apply(level,pos,berry.setValue(SweetBerryBushBlock.AGE,3),visitor);
            h.assertTrue(visitor.getHealth()<hp,"Mature bush lost the native movement check");
            var other = h.spawnWithNoFreeWill(EntityType.COW,7,3,5);
            double x = other.getX();
            int disabled = BlockMechanicManager.BLOCK_STICKY | BlockMechanicManager.BLOCK_BOUNCE;
            BlockMechanicManager.setBlockFlag(level,pos,disabled);
            try {
                h.assertTrue(ContactBehavior.apply(level,pos,web,other),"Cobweb callback failed");
                other.move(MoverType.SELF,new Vec3(1,0,0));
                h.assertTrue(Math.abs(other.getX()-x-.25)<.001,"Local cuts suppressed a borrowed cobweb");
                other.setDeltaMovement(1,0,1);
                ContactBehavior.apply(level,pos,Blocks.SLIME_BLOCK.defaultBlockState(),other);
                h.assertTrue(Math.abs(other.getDeltaMovement().x-.4)<.001 && !ContactBehavior.inCallback(),
                        "Borrowed slime lost its slowdown or leaked its callback context");
                other.setDeltaMovement(1,0,1);
                Blocks.SLIME_BLOCK.stepOn(level,pos,Blocks.SLIME_BLOCK.defaultBlockState(),other);
                h.assertTrue(other.getDeltaMovement().x==1,"Ordinary contact bypassed the local cut");
            } finally {
                BlockMechanicManager.clearSpecificBlockFlag(level,pos,disabled);
                other.discard();
            }
            h.assertTrue(level.getBlockState(pos)==state && level.getBlockEntity(pos)==chest
                    && chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount()==7,"Contact changed the carrier");
            AboveTheMemeMod.LOGGER.info("NATIVE_CONTACT vanilla=6 fireDamage=2 age=true web=.25 slime=.4 chestIntact=true");
            h.succeed();
        } finally {
            visitor.discard();
            chest.clearContent();
            level.setBlockAndUpdate(pos,original);
        }
    }

    @GameTest(template = "arena", batch = "knife_native_contact_mod", timeoutTicks = 100)
    public static void realForeignContactRetainsMotionStatusAndTiming(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5,2,5));
        var original = level.getBlockState(pos);
        var visitor = h.spawnWithNoFreeWill(EntityType.COW,5,3,5);
        try {
            var ice = source("iceandfire:dragon_ice_spikes");
            var resin = source("iceandfire:myrmex_resin_sticky_desert");
            var slime = source("alexsmobs:banana_slug_slime_block");
            var frozen = source("spore:frozen_remains");
            var acid = source("spore:acid");
            for (var known : List.of(ice,resin,slime,frozen,acid))
                h.assertTrue(ContactBehavior.supports(known),"Missing native callback "+known);
            h.assertTrue(ContactBehavior.stepOn(ice) && ContactBehavior.inside(resin),"Wrong contact channels");
            var movement = new Vec3(.1,.2,.3);
            visitor.setDeltaMovement(movement);
            ContactBehavior.apply(level,pos,resin,visitor);
            h.assertTrue(visitor.getDeltaMovement().distanceToSqr(movement.scale(.4))<1e-9,"Resin lost its multiplier");
            visitor.setDeltaMovement(movement);
            ContactBehavior.apply(level,pos,slime,visitor);
            h.assertTrue(visitor.getDeltaMovement().distanceToSqr(movement.scale(.8))<1e-9,"Slug slime lost its multiplier");
            visitor.tickCount = 9;
            int ticks = visitor.getTicksFrozen();
            ContactBehavior.apply(level,pos,frozen,visitor);
            h.assertTrue(visitor.getTicksFrozen()==ticks,"Frost triggered too early");
            visitor.tickCount = 10;
            ContactBehavior.apply(level,pos,frozen,visitor);
            h.assertTrue(visitor.getTicksFrozen()==ticks+20,"Frost skipped its tenth-tick native check");
            ContactBehavior.apply(level,pos,acid,visitor);
            var corrosion = ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.tryParse("spore:corrosion"));
            h.assertTrue(visitor.hasEffect(corrosion) && visitor.getEffect(corrosion).getDuration()==100,
                    "Original Spore corrosion was not applied");
            float hp = visitor.getHealth();
            visitor.setDeltaMovement(movement);
            ContactBehavior.apply(level,pos,ice,visitor);
            h.assertTrue(visitor.getHealth()<hp && visitor.getDeltaMovement().x<0,"Ice spikes lost damage or knockback");
            for (var unsafe : List.of("cataclysm:end_stone_teleport_trap_bricks",
                    "cataclysm:obsidian_explosion_trap_bricks","spore:bile_lump")) {
                var trap = source(unsafe);
                h.assertTrue(!ContactBehavior.supports(trap) && !ContactBehavior.apply(level,pos,trap,visitor),
                        "An unsafe callback passed verification "+unsafe);
            }
            h.assertTrue(level.getBlockState(pos)==original,"Replaced carrier");
            AboveTheMemeMod.LOGGER.info("NATIVE_CONTACT_MOD iceKnockback=true resin=.4 slime=.8 frost=20 corrosion=100 rejected=3");
            h.succeed();
        } finally {
            visitor.discard();
        }
    }

    @GameTest(template = "arena", batch = "knife_native_contact_spore", timeoutTicks = 80)
    public static void sporeContactsKeepTheirOwnTargetChecksAndCadence(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5,2,5));
        var visitor = h.spawnWithNoFreeWill(EntityType.VILLAGER,5,3,5);
        var tar = source("spore:tar");
        var fang = source("spore:fang_lump");
        var vine = source("spore:blomfung");
        try {
            for (var block : List.of(tar,fang,vine))
                h.assertTrue(ContactBehavior.inside(block),"Unknown Spore callback "+block);
            visitor.tickCount = 19;
            float hp = visitor.getHealth();
            var marker = ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.tryParse("spore:marker"));
            var ignitable = ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.tryParse("spore:ignitable"));
            ContactBehavior.apply(level,pos,tar,visitor);
            h.assertTrue(visitor.hasEffect(ignitable) && visitor.getEffect(ignitable).getDuration()==100,"Tar lost ignition");
            ContactBehavior.apply(level,pos,fang,visitor);
            h.assertTrue(!visitor.hasEffect(marker) && hp==visitor.getHealth(),"Fangs struck too early");
            visitor.tickCount = 20;
            ContactBehavior.apply(level,pos,fang,visitor);
            h.assertTrue(visitor.hasEffect(marker) && visitor.getEffect(marker).getDuration()==600
                    && hp-visitor.getHealth()==visitor.getMaxHealth()/10,"Fangs lost the original mark or proportional hit");
            double x = visitor.getX();
            ContactBehavior.apply(level,pos,vine,visitor);
            visitor.move(MoverType.SELF,new Vec3(1,0,0));
            h.assertTrue(Math.abs(visitor.getX()-x-.8)<.001,"Fungal vine did not slow movement");
            AboveTheMemeMod.LOGGER.info("NATIVE_CONTACT_SPORE tar=100 marker=600 fang=10% vine=.8");
            h.succeed();
        } finally {
            visitor.discard();
        }
    }

    @GameTest(template = "arena", batch = "knife_native_contact_transfer", timeoutTicks = 100)
    public static void moddedContactSurvivesPaperItemAndBlockActivation(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(7,2,5));
        var original = level.getBlockState(pos);
        var user = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"ContactCaster"));
        user.getAbilities().instabuild = false;
        user.getAbilities().mayBuild = true;
        user.moveTo(pos.getX()-4.5,pos.getY()+1,pos.getZ()+.5,-90,9);
        user.setYHeadRot(-90);
        var visitor = h.spawnWithNoFreeWill(EntityType.COW,7,3,5);
        visitor.setPos(Vec3.atBottomCenterOf(pos.above()));
        level.setBlockAndUpdate(pos,Blocks.OAK_PLANKS.defaultBlockState());
        try {
            var resin = BlockEssence.paper(source("iceandfire:myrmex_resin_sticky_desert"));
            var sheet = ItemStack.of(resin.save(new CompoundTag()));
            h.assertTrue(BlockSkillGrafts.install(level,user,pos,sheet,true).consumesAction() && sheet.isEmpty(),
                    "Block rejected the native resin paper");
            var movement = new Vec3(.1,.2,.3);
            visitor.setDeltaMovement(movement);
            BlockSkillGrafts.contact(new LivingEvent.LivingTickEvent(visitor));
            h.assertTrue(visitor.getDeltaMovement().distanceToSqr(movement.scale(.4)) < 1e-9
                    && level.getBlockState(pos).is(Blocks.OAK_PLANKS),"Grafted planks lost the resin callback");
            var acid = BlockEssence.paper(source("spore:acid"));
            var stick = new ItemStack(Items.STICK);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick,acid),"Item rejected the original Spore paper");
            user.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.of(stick.save(new CompoundTag())));
            NativeMobMechanicEngine.castActiveSkill(user,false);
            var corrosion = ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.tryParse("spore:corrosion"));
            h.assertTrue(visitor.hasEffect(corrosion) && visitor.getEffect(corrosion).getDuration()==100
                    && user.getMainHandItem().is(Items.STICK) && !user.hasEffect(corrosion),
                    "Equipped contact misdirected or replaced its carrier");
            AboveTheMemeMod.LOGGER.info("NATIVE_CONTACT_TRANSFER planksResin=.4 stickAcid=100 paper=true");
            h.succeed();
        } finally {
            visitor.discard();
            level.setBlockAndUpdate(pos,original);
        }
    }
}
