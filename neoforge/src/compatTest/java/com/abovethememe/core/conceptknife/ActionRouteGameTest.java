package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ActionRouteGameTest {
    private static final String HAMMER="mutantmonsters:hulk_hammer";

    static ServerPlayer player(GameTestHelper h,BlockPos at) {
        var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"RouteQA"));
        p.setGameMode(GameType.SURVIVAL);
        p.getAbilities().mayBuild=true;
        p.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
        p.setYHeadRot(0);
        p.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        return p;
    }
    static Focus held(ServerPlayer p,ItemStack stack) {
        return ConceptRules.item(p,MODE_OFFHAND_ITEM,stack);
    }
    static void edit(GameTestHelper h,Focus f,int choice) {
        var option=ConceptRules.entries(f).stream().filter(r->r.keyId().startsWith("wiring:")).findFirst().orElseThrow();
        var packet=new SeverTraitRequestPacket(f.mode(),0,f.pos(),KIND_RULE,0,option.keyId()+"/"+choice,0);
        h.assertTrue(ConceptRules.cut(f,packet),"Route edit failed "+choice+" "+option);
    }
    static ItemStack cut(GameTestHelper h,Focus f) {
        var row=ConceptRules.entries(f).stream().filter(r->r.keyId().startsWith("relay:take/")).findFirst().orElseThrow();
        var key=row.keyId().substring(6);
        var route=new ActionRoutes();
        var paper=route.cut(f,key);
        h.assertTrue(!paper.isEmpty() && route.cut(f,key).isEmpty(),"Missing or repeated cut");
        return paper;
    }
    static void attach(GameTestHelper h,Focus f,ItemStack paper) {
        var stale=paper.copy();
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty(),"Attach failed "+ConceptRules.key(stale));
        h.assertTrue(!ConceptRules.apply(held(f.actor(),new ItemStack(Items.BOOK)),stale),"Replayed old paper");
    }
    static void finish(ServerPlayer p,ItemStack apple) {
        p.getFoodData().setFoodLevel(8);
        p.setItemInHand(MAIN_HAND,apple);
        apple.use(p.level(),p,MAIN_HAND);
        var result=apple.finishUsingItem(p.level(),p);
        p.stopUsingItem();
        p.setItemInHand(MAIN_HAND,result);
    }
    static ItemStack split(GameTestHelper h,ServerPlayer p,ItemStack paper) {
        var stack=new ItemStack(Items.APPLE,5);
        var slot=new Slot(p.getInventory(),8,0,0);
        slot.set(stack);
        h.assertTrue(ConceptRules.attach(paper,slot,ClickAction.SECONDARY,p) && paper.isEmpty()
                && stack.getCount()==4 && ActionRoutes.meal(p,stack)==null,"Did not isolate one apple");
        return p.getInventory().items.stream().filter(s->s.is(Items.APPLE) && ActionRoutes.meal(p,s)!=null)
                .findFirst().orElseThrow();
    }
    static void ready(GameTestHelper h,Runnable task) {
        var start=h.absolutePos(new BlockPos(5,4,2));
        if (h.getLevel().isPositionEntityTicking(start) && h.getLevel().isPositionEntityTicking(start.south(8))) task.run();
        else if (h.getTick()<40) h.runAfterDelay(1,()->ready(h,task));
        else h.fail("No entity tracking");
    }
    static ItemStack restored(ItemStack original) {
        if (original.isEmpty() || !HAMMER.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(original.getItem()).toString()) || ItemMechanicInspector.isSpecialSevered(original)
                || !ConceptItemGrafting.getGraftedTraitsTag(original).isEmpty())
            throw new AssertionError("Expected a native hammer without duplicate components");
        return original;
    }

    static void tickHammer(ServerPlayer user) {
        try {
            var c=Class.forName("fuzs.mutantmonsters.handler.PlayerEventsHandler");
            java.lang.reflect.Method tick;
            try { tick=c.getMethod("onEndPlayerTick",net.minecraft.world.entity.player.Player.class); }
            catch (NoSuchMethodException ex) { tick=c.getMethod("onPlayerTick$End",net.minecraft.world.entity.player.Player.class); }
            // Fake players do not enter the player list. Deliver the original mod's own player event.
            for (int i=0;i<16;i++) tick.invoke(null,user);
        } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
    }

    @GameTest(template="arena",batch="action_routes",timeoutTicks=110)
    public static void nativeToolThroughMealAndChicken(GameTestHelper h) {
        if (ItemPowerActivation.resolve(HAMMER)==null) {
            System.out.println("ROUTE_HAMMER_UNAVAILABLE");
            h.succeed();
            return;
        }
        ready(h,()->{
            var at=h.absolutePos(new BlockPos(5,4,2));
            var level=h.getLevel();
            var p=player(h,at);
            for (int i=0;i<=8;i++) for(int x=-1;x<2;x++)
                level.setBlockAndUpdate(at.offset(x,-1,i),Blocks.STONE.defaultBlockState());
            var target=h.spawn(EntityType.COW,h.relativePos(at.south(3)));
            target.moveTo(at.getX()+.5,at.getY(),at.getZ()+3.5,0,0);
            target.setNoAi(true);
            h.assertTrue(level.getEntity(target.getUUID())==target && level.getEntitiesOfClass(
                    net.minecraft.world.entity.LivingEntity.class,new net.minecraft.world.phys.AABB(at.south(3))).contains(target),
                    "Missing on-path witness "+target.position());
            float max=target.getHealth();
            var hammer=new ItemStack(ItemPowerActivation.resolve(HAMMER));
            var row=ItemMechanicInspector.collectItemEntries(hammer).stream()
                    .filter(r->r.keyId().equals("item_power:"+HAMMER)).findFirst().orElseThrow();
            var paper=ItemMechanicInspector.severItemTrait(p,hammer,row.kind(),row.traitBit(),row.keyId());
            edit(h,held(p,paper),0);
            var apple=split(h,p,paper);
            var id=ActionRoutes.meal(p,apple);
            var snapshot=apple.copy();
            p.getInventory().removeItemNoUpdate(p.getInventory().items.indexOf(apple));
            p.setItemInHand(MAIN_HAND,apple);
            p.getFoodData().setFoodLevel(8);
            apple.use(level,p,MAIN_HAND);
            apple.releaseUsing(level,p,22);
            p.stopUsingItem();
            h.assertTrue(id.equals(ActionRoutes.meal(p,apple)) && p.getFoodData().getFoodLevel()==8
                    && !p.getCooldowns().isOnCooldown(hammer.getItem()),"Abort spent the ability");
            finish(p,apple);
            System.out.println("ROUTE_PROBE base="+at+" player="+p.position()+" yaw="+p.getYRot()+" cow="+target.position());
            tickHammer(p);
            var book=ActionRoutes.book(level);
            var seat=p.getPersistentData().getUUID(ActionRoutes.TICKET);
            var action=book.get(seat,ActionBook.LIVING);
            h.assertTrue(p.getFoodData().getFoodLevel()>8 && ActionRoutes.meal(p,snapshot)==null
                    && action.source.getLong(ItemPowerActivation.READY)>level.getGameTime()
                    && target.getHealth()<max,"No real wave or cooldown "+action.source+" hp="+target.getHealth());
            var first=target.getHealth();
            var saved=new ActionBook(()->{});
            saved.read(book.write(new CompoundTag()));
            h.assertTrue(saved.get(seat,ActionBook.LIVING).source.equals(action.source)
                    && saved.get(id,ActionBook.ITEM)==null,"Lost payment or old carrier revived on reload");
            var hen=h.spawn(EntityType.CHICKEN,h.relativePos(at));
            hen.setNoAi(true);
            hen.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
            var bird=ConceptRules.entity(p,hen);
            attach(h,bird,cut(h,ConceptRules.self(p)));
            var birdAction=book.get(hen.getPersistentData().getUUID(ActionRoutes.TICKET),ActionBook.LIVING);
            var before=birdAction.source.copy();
            hen.eggTime=1;
            hen.aiStep();
            h.assertTrue(before.equals(birdAction.source) && hen.eggTime>1,"Cooldown reset or egg was blocked");
            h.runAfterDelay(28,()->{
                var second=h.spawn(EntityType.COW,h.relativePos(at.south(3)));
                target.discard();
                second.moveTo(at.getX()+.5,at.getY(),at.getZ()+3.5,0,0);
                second.setNoAi(true);
                hen.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
                hen.setYHeadRot(0);
                hen.eggTime=1;
                hen.aiStep();
                h.runAfterDelay(14,()->{
                    h.assertTrue(second.getHealth()<second.getMaxHealth() && hen.eggTime>1,
                            "Chicken did not release the original mod's wave "+birdAction.source);
                    var back=cut(h,bird);
                    attach(h,held(p,hammer),back);
                    var actual=restored(hammer);
                    h.assertTrue(!actual.isEmpty() && actual.getDamageValue()==2,"Original tool payment "+actual);
                    System.out.println("ROUTE_HAMMER_OK apple="+max+"->"+first+" egg="+second.getMaxHealth()
                            +"->"+second.getHealth()+" wear="+actual.getDamageValue()+" oldTicket=invalid");
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template="arena",batch="action_routes",timeoutTicks=65)
    public static void useOnceOrInheritWithNoSecondCopy(GameTestHelper h) {
        var at=h.absolutePos(new BlockPos(4,3,3));
        var level=h.getLevel();
        for (int mode=1;mode<=3;mode++) {
            var p=player(h,at.east(mode));
            var f=ConceptRules.self(p);
            var apple=new ItemStack(Items.APPLE);
            var paper=PistonParts.Part.PUSH.sheet();
            edit(h,held(p,paper),Math.min(mode,2));
            attach(h,held(p,apple),paper);
            var old=ActionRoutes.meal(p,apple);
            var load=at.east(mode).above().south(2);
            level.setBlockAndUpdate(load,Blocks.STONE.defaultBlockState());
            if (mode==3) level.setBlockAndUpdate(load.south(),Blocks.OBSIDIAN.defaultBlockState());
            finish(p,apple);
            h.assertTrue(ActionRoutes.book(level).get(old,ActionBook.ITEM)==null,"Stale serving");
            if (mode==1) {
                h.assertTrue(level.getBlockState(load).is(Blocks.STONE),"Inherit-only meal fired");
                var back=cut(h,f);
                edit(h,held(p,back),ActionSettings.RESTORE);
                h.assertTrue(ConceptRules.key(back).equals("piston:push"),"Restore lost original");
            } else {
                h.assertTrue(!p.getPersistentData().hasUUID(ActionRoutes.TICKET),"One-shot inherited");
                long returned=p.getInventory().items.stream().filter(ActionRoutes::routed).count();
                h.assertTrue(returned==(mode==3 ? 1 : 0),"Wrong recovery count "+returned);
            }
        }
        h.runAfterDelay(6,()->{
            h.assertTrue(level.getBlockState(at.east(2).above().south(3)).is(Blocks.STONE),"One-shot never fired");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="action_routes",timeoutTicks=85)
    public static void reverseTwiceAndKeepTheSameRisingEdge(GameTestHelper h) {
        var at=h.absolutePos(new BlockPos(4,3,3));
        var level=h.getLevel();
        var p=player(h,at);
        var paper=PistonParts.Part.PUSH.sheet();
        level.setBlockAndUpdate(at,Blocks.STONE_BRICKS.defaultBlockState());
        var wall=ConceptRules.block(p,at).on(Direction.EAST);
        var original=new ActionSettings(0).with(ActionSettings.WALL,ActionSettings.RISE);
        var flipped=original.with(ActionSettings.REVERSE,1);
        edit(h,held(p,paper),original.bits());
        attach(h,wall,paper);
        level.setBlockAndUpdate(at.east(),Blocks.GOLD_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(at.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.runAfterDelay(6,()->{
            h.assertTrue(level.getBlockState(at.east(2)).is(Blocks.GOLD_BLOCK),"Configured push missed");
            level.removeBlock(at.west(),false);
            edit(h,wall,flipped.bits());
            level.setBlockAndUpdate(at.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.runAfterDelay(6,()->{
                h.assertTrue(level.getBlockState(at.east()).is(Blocks.GOLD_BLOCK),"Reversal changed event or failed");
                level.removeBlock(at.west(),false);
                edit(h,wall,original.bits());
                level.setBlockAndUpdate(at.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
                h.runAfterDelay(6,()->{
                    h.assertTrue(level.getBlockState(at.east(2)).is(Blocks.GOLD_BLOCK),"Second flip failed");
                    var back=cut(h,wall);
                    edit(h,held(p,back),ActionSettings.RESTORE);
                    h.assertTrue(ConceptRules.key(back).equals("piston:push"),"Double flip changed source");
                    h.succeed();
                });
            });
        });
    }
    @GameTest(template="arena",batch="action_routes",timeoutTicks=85)
    public static void realFootstepDoesNotRepeatWhileStanding(GameTestHelper h) {
        ready(h,()->{
            var at=h.absolutePos(new BlockPos(4,3,4));
            var level=h.getLevel();
            var p=player(h,at);
            var floor=ConceptRules.block(p,at).on(Direction.EAST);
            level.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(at.east(),Blocks.GOLD_BLOCK.defaultBlockState());
            var paper=PistonParts.Part.PUSH.sheet();
            edit(h,held(p,paper),new ActionSettings(0).with(ActionSettings.WALL,ActionSettings.STEP).bits());
            attach(h,floor,paper);
            var pig=h.spawn(EntityType.PIG,h.relativePos(at.above()));
            pig.setNoAi(true);
            pig.moveTo(at.getX()+.5,at.getY()+1.01,at.getZ()+.5,0,0);
            pig.move(MoverType.SELF,new Vec3(.03,-.12,0));
            h.runAfterDelay(7,()->{
                h.assertTrue(level.getBlockState(at.east(2)).is(Blocks.GOLD_BLOCK),"Native footstep missed");
                level.removeBlock(at.east(2),false);
                level.setBlockAndUpdate(at.east(),Blocks.GOLD_BLOCK.defaultBlockState());
                pig.move(MoverType.SELF,new Vec3(.03,-.12,0));
                h.runAfterDelay(6,()->{
                    h.assertTrue(level.getBlockState(at.east()).is(Blocks.GOLD_BLOCK),"Standing fired twice");
                    cut(h,floor);
                    h.succeed();
                });
            });
        });
    }

    static ItemStack ability(GameTestHelper h,ServerPlayer user,ItemStack hammer,int mode) {
        var row=ItemMechanicInspector.collectItemEntries(hammer).stream()
                .filter(r->r.keyId().equals("item_power:"+HAMMER)).findFirst().orElseThrow();
        var paper=ItemMechanicInspector.severItemTrait(user,hammer,row.kind(),row.traitBit(),row.keyId());
        edit(h,held(user,paper),mode);
        return paper;
    }

    static ItemStack connection(GameTestHelper h,Focus f) {
        var key=ConceptRules.entries(f).stream().map(r->r.keyId())
                .filter(k->k.startsWith("trigger:cut/")).findFirst().orElseThrow();
        var request=new SeverTraitRequestPacket(f.mode(),0,f.pos(),KIND_RULE,0,key,0);
        h.assertTrue(ConceptRules.cut(f,request),"Could not isolate the connection at "+f.pos());
        var inv=f.actor().getInventory();
        for (int i=0;i<inv.getContainerSize();i++)
            if (ConceptRules.key(inv.getItem(i)).startsWith("trigger:")) return inv.removeItemNoUpdate(i);
        throw new AssertionError("No connection returned");
    }

    static void door(GameTestHelper h,BlockPos base) {
        var level=h.getLevel();
        var state=Blocks.OAK_DOOR.defaultBlockState();
        level.setBlock(base,state,2);
        level.setBlock(base.above(),state.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER),2);
        h.assertTrue(level.getBlockState(base).is(Blocks.OAK_DOOR),"Missing door");
    }

    static void openClose(GameTestHelper h,BlockPos base) {
        var level=h.getLevel();
        var door=(net.minecraft.world.level.block.DoorBlock)Blocks.OAK_DOOR;
        for (var open:new boolean[]{true,false}) {
            door.setOpen(null,level,level.getBlockState(base),base,open);
            h.assertTrue(door.isOpen(level.getBlockState(base))==open
                    && door.isOpen(level.getBlockState(base.above()))==open,"Door stopped working");
        }
    }

    static net.minecraft.world.entity.animal.Cow witness(GameTestHelper h,BlockPos start) {
        var at=start.south(3);
        var cow=h.spawn(EntityType.COW,h.relativePos(at));
        cow.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
        cow.setNoAi(true);
        return cow;
    }
    // Ice and Fire can replace the output of the same chicken laying call.
    static boolean laidEgg(net.minecraft.world.entity.item.ItemEntity item) {
        return item.getItem().is(Items.EGG) || "iceandfire:rotten_egg".equals(
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem().getItem()).toString());
    }
    static void lay(GameTestHelper h,net.minecraft.world.entity.animal.Chicken hen,BlockPos at) {
        hen.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
        hen.setYHeadRot(0);
        hen.eggTime=1;
        hen.aiStep();
        h.assertTrue(hen.eggTime>1 && h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                hen.getBoundingBox().inflate(1.5),ActionRouteGameTest::laidEgg).size()>0,"Egg did not drop");
    }

    @GameTest(template="arena",batch="door_link",timeoutTicks=190)
    public static void onlyMoveTheTrigger(GameTestHelper h) {
        if (ItemPowerActivation.resolve(HAMMER)==null) {
            System.out.println("DOOR_HAMMER_UNAVAILABLE");
            h.succeed();
            return;
        }
        ready(h,()->{
            var level=h.getLevel();
            var exit=h.absolutePos(new BlockPos(2,4,2));
            var base=exit.north();
            var yard=exit.east(7);
            for (var start:new BlockPos[]{exit,yard}) for (int z=-1;z<=8;z++) for (int x=-1;x<=1;x++)
                level.setBlockAndUpdate(start.offset(x,-1,z),Blocks.STONE.defaultBlockState());
            door(h,base);
            var p=player(h,exit.east(3));
            var frame=ConceptRules.block(p,base.above()).on(Direction.SOUTH);
            var lower=ConceptRules.block(p,base);
            var hammer=new ItemStack(ItemPowerActivation.resolve(HAMMER));
            attach(h,frame,ability(h,p,hammer,0));
            var book=ActionRoutes.book(level);
            var id=ActionSites.at(level,base);
            var a=book.get(id,ActionBook.BLOCK);
            var hen=h.spawn(EntityType.CHICKEN,h.relativePos(yard));
            hen.setNoAi(true);
            var chicken=ConceptRules.entity(p,hen);
            var first=witness(h,exit);
            openClose(h,base);
            h.runAfterDelay(28,()->{
                h.assertTrue(first.getHealth()<10,"Door wave did not launch "+a.source);
                first.discard();
                var second=witness(h,exit);
                var third=witness(h,yard);
                openClose(h,base);
                var wire=connection(h,lower);
                var stale=wire.copy();
                var paid=a.source.copy();
                openClose(h,base);
                ActionSites.flush(level);
                h.assertTrue(paid.equals(a.source),"Detached or queued event consumed a second charge");
                attach(h,chicken,wire);
                h.assertTrue(!ConceptRules.apply(lower,stale),"Old ticket stole the chicken's connection");
                var saved=new ActionBook(()->{});
                saved.read(book.write(new CompoundTag()));
                h.assertTrue(saved.ends.link(id).equals(book.ends.link(id))
                        && saved.triggeredBy(hen.getUUID()).equals(java.util.List.of(id)),"Lost trigger on read");
                openClose(h,base);
                ActionSites.flush(level);
                h.assertTrue(paid.equals(a.source),"Door stole event from chicken");
                lay(h,hen,yard);
                h.assertTrue(a.source.getLong(ItemPowerActivation.READY)>level.getGameTime(),"No remote cast");
                h.runAfterDelay(28,()->{
                    h.assertTrue(second.getHealth()<10 && third.getHealth()==10,"Wrong remote origin, door="
                            +second.getHealth()+" bird="+third.getHealth());
                    second.discard();
                    var fourth=witness(h,exit);
                    edit(h,chicken,1);
                    openClose(h,base);
                    lay(h,hen,yard);
                    h.runAfterDelay(28,()->{
                        h.assertTrue(third.getHealth()<10 && fourth.getHealth()==10,"Origin did not follow the chicken");
                        third.discard();
                        var back=connection(h,chicken);
                        h.assertTrue(book.triggeredBy(hen.getUUID()).isEmpty(),"Chicken stayed connected");
                        var last=a.source.copy();
                        lay(h,hen,yard);
                        h.assertTrue(a.source.equals(last),"Spent charge after disconnect");
                        attach(h,frame,back);
                        openClose(h,base);
                        h.runAfterDelay(28,()->{
                            h.assertTrue(fourth.getHealth()<10 && book.ends.link(id)==null,"Reconnection failed");
                            var invalid=connection(h,frame);
                            var old=invalid.copy();
                            attach(h,chicken,invalid);
                            var reclaimed=connection(h,lower);
                            h.assertTrue(book.triggeredBy(hen.getUUID()).isEmpty() && !ConceptRules.apply(chicken,old),
                                    "Original endpoint recovery failed");
                            level.removeBlock(base,false);
                            door(h,base);
                            h.assertTrue(!ConceptRules.apply(frame,reclaimed) && ActionSites.at(level,base)==null
                                    && book.get(id,ActionBook.BLOCK)==null,"Replacement door inherited old trigger");
                            openClose(h,base);
                            var drops=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                                    new net.minecraft.world.phys.AABB(base).inflate(2),e->ActionRoutes.routed(e.getItem()));
                            h.assertTrue(drops.size()==1,"Expected exactly one recovered ability "+drops.size());
                            attach(h,held(p,hammer),drops.get(0).getItem());
                            var wear=restored(hammer).getDamageValue();
                            h.assertTrue(wear==4,"Expected one payment per wave, got "+wear);
                            System.out.println("DOOR_LINK_OK local=1 remote=1 feet=1 rejoin=1 wear="+wear+" replacement=clean");
                            h.succeed();
                        });
                    });
                });
            });
        });
    }

    @GameTest(template="arena",batch="action_routes",timeoutTicks=90)
    public static void nativeHammerMealAlternatives(GameTestHelper h) {
        if (ItemPowerActivation.resolve(HAMMER)==null) {
            System.out.println("HAMMER_CHOICES_UNAVAILABLE");
            h.succeed();
            return;
        }
        ready(h,()->{
            var level=h.getLevel();
            var at=h.absolutePos(new BlockPos(5,4,2));
            for (int i=0;i<=8;i++) for(int x=-1;x<=1;x++)
                level.setBlockAndUpdate(at.offset(x,-1,i),Blocks.STONE.defaultBlockState());
            var cow=witness(h,at);
            for (int mode:new int[]{1,3,2}) {
                // The last two choices are both single-use. One lacks a surface.
                var p=player(h,mode==3 ? at.above(2) : at);
                var hammer=new ItemStack(ItemPowerActivation.resolve(HAMMER));
                var apple=split(h,p,ability(h,p,hammer,Math.min(mode,2)));
                var id=ActionRoutes.meal(p,apple);
                p.getInventory().removeItemNoUpdate(p.getInventory().items.indexOf(apple));
                finish(p,apple);
                tickHammer(p);
                h.assertTrue(ActionRoutes.book(level).get(id,ActionBook.ITEM)==null,"Meal was still usable");
                var receipt=p.getInventory().items.stream().filter(ActionRoutes::routed).toList();
                boolean attached=p.getPersistentData().hasUUID(ActionRoutes.TICKET);
                h.assertTrue(attached==(mode==1) && receipt.size()==(mode==3 ? 1 : 0),"Wrong result "+mode);
                if (mode==2) {
                    h.assertTrue(cow.getHealth()<10 && p.getCooldowns().isOnCooldown(hammer.getItem()),"No one-shot wave");
                } else {
                    h.assertTrue(cow.getHealth()==10 && !p.getCooldowns().isOnCooldown(hammer.getItem()),"Charged on no wave");
                    var back=mode==1 ? cut(h,ConceptRules.self(p)) : receipt.get(0);
                    attach(h,held(p,hammer),back);
                    var original=restored(hammer);
                    h.assertTrue(!original.isEmpty() && original.getDamageValue()==0,"Missing or charged unused tool");
                }
            }
            System.out.println("HAMMER_CHOICES_OK inherit=unspent once=hit failed=paper");
            h.succeed();
        });
    }
}
