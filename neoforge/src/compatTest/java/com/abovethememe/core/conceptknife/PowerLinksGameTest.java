package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class PowerLinksGameTest {
    private static final String HAMMER="mutantmonsters:hulk_hammer";

    private static Block cube() {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.tryParse("mekanism:basic_energy_cube")).orElse(null);
    }
    private record Device(Focus output,Direction input) {
        int stored() {
            return EnergyPort.find(output.level(),output.pos(),output.face()).getEnergyStored();
        }
        int add(int n) {
            return EnergyPort.find(output.level(),output.pos(),input).receiveEnergy(n,false);
        }
        GlobalPos key() { return GlobalPos.of(output.level().dimension(),output.pos()); }
        int reverse() {
            return new PowerOptions(PowerOptions.DEFAULT|4).edit(2,input.ordinal()+1);
        }
    }

    private static Device device(GameTestHelper h,Focus target,int start) {
        var level=target.level();
        level.setBlockAndUpdate(target.pos(),cube().defaultBlockState());
        // BlockItem placement supplies the sided I/O configuration in 1.21.
        level.getBlockEntity(target.pos()).applyComponentsFromItemStack(new ItemStack(cube()));
        Direction input=null;
        for (var side:Direction.values()) {
            var port=EnergyPort.find(level,target.pos(),side);
            if (port!=null && port.receiveEnergy(start,true)==start && port.receiveEnergy(start,false)==start) {
                input=side;
                break;
            }
        }
        h.assertTrue(input!=null,"No exposed cube input");
        for (var side:Direction.values()) {
            var port=EnergyPort.find(level,target.pos(),side);
            if (port!=null && port.extractEnergy(20,true)==20) {
                var cell=new Device(target.on(side),input);
                h.assertTrue(cell.stored()==start,"Unexpected FE start "+cell.stored());
                return cell;
            }
        }
        throw new AssertionError("No exposed cube output");
    }

    private static ItemStack power(GameTestHelper h,Focus f,UUID id) {
        var key=ConceptRules.entries(f).stream().map(r->r.keyId())
                .filter(k->k.startsWith("supply:cut/"+id+"/")).findFirst().orElseThrow();
        var cut=new SeverTraitRequestPacket(f.mode(),0,f.pos(),KIND_RULE,0,key,0);
        h.assertTrue(ConceptRules.cut(f,cut),"Supply cut failed");
        var inv=f.actor().getInventory();
        for (int i=0;i<inv.getContainerSize();i++)
            if (ConceptRules.key(inv.getItem(i)).startsWith("supply:")) return inv.removeItemNoUpdate(i);
        throw new AssertionError("No supply wire");
    }
    private static void configure(GameTestHelper h,Focus f,int options) {
        var key=ConceptRules.entries(f).stream().map(r->r.keyId())
                .filter(k->k.startsWith("wiring:power:")).findFirst().orElseThrow();
        var change=new SeverTraitRequestPacket(f.mode(),0,f.pos(),KIND_RULE,0,key+"/"+options,0);
        h.assertTrue(ConceptRules.cut(f,change) && !ConceptRules.cut(f,change),"Settings missing or replayed");
    }

    @GameTest(template="arena",batch="external_power",timeoutTicks=205)
    public static void nativeWaveOnBorrowedPower(GameTestHelper h) {
        if (cube()==null || ItemPowerActivation.resolve(HAMMER)==null) {
            System.out.println("POWER_WAVE_UNAVAILABLE");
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
            var hammer=new ItemStack(ItemPowerActivation.resolve(HAMMER));
            attach(h,frame,ability(h,p,hammer,0));
            var book=ActionRoutes.book(level);
            var id=ActionSites.at(level,base);
            var cell=device(h,ConceptRules.block(p,exit.east(4).south(5)),80);
            var wire=power(h,frame,id);
            var stale=wire.copy();
            attach(h,cell.output,wire);
            h.assertTrue(!ConceptRules.apply(cell.output,stale),"Duplicated power wire");
            var hen=h.spawn(EntityType.CHICKEN,h.relativePos(yard));
            hen.setNoAi(true);
            var chicken=ConceptRules.entity(p,hen);
            var first=witness(h,exit);
            openClose(h,base);
            openClose(h,base);
            h.runAfterDelay(28,()->{
                h.assertTrue(first.getHealth()<10 && cell.stored()==60,"Door cooldown or power "+cell.stored());
                first.discard();
                var second=witness(h,exit);
                var third=witness(h,yard);
                var trigger=connection(h,frame);
                openClose(h,base);
                ActionSites.flush(level);
                h.assertTrue(cell.stored()==60,"Cut trigger charged");
                attach(h,chicken,trigger);
                lay(h,hen,yard);
                h.runAfterDelay(28,()->{
                    h.assertTrue(second.getHealth()<10 && third.getHealth()==10 && cell.stored()==40,"Remote power");
                    second.discard();
                    var fourth=witness(h,exit);
                    edit(h,chicken,1);
                    lay(h,hen,yard);
                    h.runAfterDelay(28,()->{
                        h.assertTrue(third.getHealth()<10 && fourth.getHealth()==10 && cell.stored()==20,"Wrong feet power");
                        third.discard();
                        attach(h,frame,connection(h,chicken));
                        openClose(h,base);
                        h.runAfterDelay(28,()->{
                            h.assertTrue(fourth.getHealth()<10 && cell.stored()==0,"Rejoin or debit failed");
                            fourth.discard();
                            var fifth=witness(h,exit);
                            openClose(h,base);
                            ActionSites.flush(level);
                            var action=book.find(id);
                            h.assertTrue(action.payment.contains("不足") && action.source.getLong(ItemPowerActivation.READY)
                                    <=level.getGameTime(),"Charge or cooldown despite empty cube "+action.payment);
                            h.runAfterDelay(12,()->{
                                h.assertTrue(fifth.getHealth()==10,"Empty cube fired");
                                var back=cut(h,frame);
                                h.assertTrue(book.supplies(cell.key()).size()==1,"Power was lost in transit");
                                attach(h,held(p,hammer),back);
                                var actual=ConceptItemGrafting.createGraftedProxyStack(hammer);
                                h.assertTrue(!actual.isEmpty() && actual.getDamageValue()==0 && book.supplies(cell.key()).isEmpty(),
                                        "Charged wear and FE, or leaked connection "+actual.getDamageValue());
                                level.removeBlock(base,false);
                                door(h,base);
                                h.assertTrue(ActionSites.at(level,base)==null,"Door replacement retained link");
                                System.out.println("POWER_WAVE_OK FE=80>60>40>20>0 hits=4 empty=blocked wear=0");
                                h.succeed();
                            });
                        });
                    });
                });
            });
        });
    }

    private static Focus install(GameTestHelper h,Focus wall) {
        wall.level().setBlockAndUpdate(wall.pos(),Blocks.STONE_BRICKS.defaultBlockState());
        var sheet=PistonParts.Part.PUSH.sheet();
        edit(h,held(wall.actor(),sheet),0);
        attach(h,wall.on(Direction.EAST),sheet);
        return wall;
    }
    private static void push(Focus wall,Block material) {
        var at=wall.pos();
        var level=wall.level();
        level.removeBlock(at.west(),false);
        level.setBlockAndUpdate(at.east(),material.defaultBlockState());
        level.removeBlock(at.east(2),false);
        level.setBlockAndUpdate(at.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        ActionSites.flush(level);
    }

    @GameTest(template="arena",batch="external_power",timeoutTicks=90)
    public static void pullAndPushShareOneBatteryAtDifferentRates(GameTestHelper h) {
        if (cube()==null) {
            System.out.println("POWER_TWO_RATES_UNAVAILABLE");
            h.succeed();
            return;
        }
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,3,3));
        var p=player(h,at.south(2));
        var push=install(h,ConceptRules.block(p,at));
        var pull=ConceptRules.block(p,at.south(5));
        level.setBlockAndUpdate(pull.pos(),Blocks.STONE_BRICKS.defaultBlockState());
        var sheet=PistonParts.Part.PULL.sheet();
        edit(h,held(p,sheet),0);
        attach(h,pull.on(Direction.EAST),sheet);
        var cell=device(h,ConceptRules.block(p,at.east(5)),160);
        var pushId=ActionSites.at(level,push.pos());
        var pullId=ActionSites.at(level,pull.pos());
        var pushLine=power(h,push,pushId);
        configure(h,held(p,pushLine),new PowerOptions(PowerOptions.DEFAULT).edit(0,1));
        attach(h,cell.output,pushLine);
        attach(h,cell.output,power(h,pull,pullId));
        h.assertTrue(ConceptRules.entries(cell.output).stream().filter(r->r.keyId().startsWith("supply:cut/")
                && r.detail().contains("另 1 个")).count()==2,"Missing shared battery preview");
        var front=pull.pos().east();
        level.setBlockAndUpdate(front.east(),Blocks.GOLD_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(pull.pos().west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        push(push,Blocks.STONE);
        // NeoForge Mekanism 10.7 reports only 4 FE for a 5 FE request at its default ratio.
        var action=ActionRoutes.book(level).find(pushId);
        h.assertTrue(cell.stored()==160 && action.payment!=null && action.payment.contains("4 / 5 FE")
                && level.getBlockState(at.east()).is(Blocks.STONE),"Short delivery changed the balance or moved the load: "
                +cell.stored()+" "+action.payment);
        configure(h,push,new PowerOptions(PowerOptions.DEFAULT).edit(0,3));
        push(push,Blocks.STONE);
        h.assertTrue(cell.stored()==60,"Rising edge did not cost exactly 100");
        level.removeBlock(pull.pos().west(),false);
        ActionSites.flush(level);
        h.assertTrue(cell.stored()==40,"Falling edge did not cost exactly 20");
        h.runAfterDelay(6,()->{
            h.assertTrue(level.getBlockState(at.east(2)).is(Blocks.STONE)
                    && level.getBlockState(front).is(Blocks.GOLD_BLOCK),"Wrong action paid");
            var loose=power(h,cell.output,pushId);
            h.assertTrue(!loose.isEmpty() && cell.stored()==40
                    && ConceptRules.entries(cell.output).stream().noneMatch(r->r.detail().contains("共用电源")),
                    "Cut changed balance or retained old preview");
            level.removeBlock(front,false);
            level.setBlockAndUpdate(front.east(),Blocks.IRON_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(pull.pos().west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            level.removeBlock(pull.pos().west(),false);
            ActionSites.flush(level);
            h.runAfterDelay(6,()->{
                h.assertTrue(level.getBlockState(front).is(Blocks.IRON_BLOCK) && cell.stored()==20,
                        "Pull no longer paid from its original account");
                System.out.println("POWER_TWO_RATES_OK FE=160>60>40 cut=40 remaining=20 push=100 pull=20+20 short=4/5 refused");
                h.succeed();
            });
        });
    }

    @GameTest(template="arena",batch="external_power",timeoutTicks=95)
    public static void sharedCubeAndSwitching(GameTestHelper h) {
        if (cube()==null) {
            System.out.println("POWER_SHARED_UNAVAILABLE");
            h.succeed();
            return;
        }
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,3,3));
        var p=player(h,at.south(2));
        var a=install(h,ConceptRules.block(p,at));
        var b=install(h,ConceptRules.block(p,at.south(5)));
        var first=device(h,ConceptRules.block(p,at.east(5)),80);
        var second=device(h,ConceptRules.block(p,at.east(5).south(5)),40);
        var book=ActionRoutes.book(level);
        var one=ActionSites.at(level,a.pos());
        var two=ActionSites.at(level,b.pos());
        attach(h,first.output,power(h,a,one));
        attach(h,first.output,power(h,b,two));
        var saved=new ActionBook(()->{});
        saved.read(book.write(new CompoundTag()));
        h.assertTrue(saved.supplies(first.key()).size()==2 && saved.find(one).supply.equals(book.find(one).supply),
                "Missing shared supply after read");
        push(a,Blocks.OBSIDIAN);
        h.assertTrue(first.stored()==80 && book.find(one).payment.contains("未发动"),"Blocked push drew power");
        push(a,Blocks.STONE);
        push(b,Blocks.GOLD_BLOCK);
        h.assertTrue(first.stored()==40,"Two moving blocks should cost 40 FE: "+first.stored());
        h.runAfterDelay(6,()->{
            h.assertTrue(level.getBlockState(at.east(2)).is(Blocks.STONE)
                    && level.getBlockState(b.pos().east(2)).is(Blocks.GOLD_BLOCK),"Failed first moves");
            var isolated=power(h,first.output,one);
            h.assertTrue(book.supplies(first.key()).equals(java.util.List.of(two)),"Lost second consumer");
            var old=isolated.copy();
            configure(h,held(p,isolated),second.reverse());
            h.assertTrue(!ConceptRules.apply(second.output,old),"Old wire accepted after edit");
            attach(h,second.output,isolated);
            push(a,Blocks.STONE);
            push(b,Blocks.GOLD_BLOCK);
            h.assertTrue(first.stored()==20 && second.stored()==60,"Reverse and shared payment "+first.stored()
                    +" "+second.stored()+" "+book.find(one).payment);
            h.runAfterDelay(6,()->{
                configure(h,a,second.reverse()^4);
                push(a,Blocks.STONE);
                h.assertTrue(second.stored()==40 && first.stored()==20,"Double flip moved the wrong balance");
                h.runAfterDelay(6,()->{
                    var atCell=second.output.pos();
                    level.removeBlock(atCell,false);
                    var fresh=device(h,second.output,80);
                    push(a,Blocks.STONE);
                    h.assertTrue(fresh.stored()==80 && level.getBlockState(at.east()).is(Blocks.STONE)
                            && book.find(one).supply.removed(),"Same-position replacement inherited power");
                    var restore=power(h,a,one);
                    attach(h,fresh.output,restore);
                    push(a,Blocks.STONE);
                    h.assertTrue(fresh.stored()==60 && first.stored()==20,"Rewiring new battery failed");
                    h.runAfterDelay(6,()->{
                        configure(h,a,fresh.reverse());
                        var input=EnergyPort.find(level,atCell,fresh.input);
                        int room=input.getMaxEnergyStored()-fresh.stored()-10;
                        h.assertTrue(fresh.add(room)==room,"Cannot prepare partial credit");
                        push(a,Blocks.STONE);
                        var payment=book.find(one).payment;
                        h.assertTrue(fresh.stored()==input.getMaxEnergyStored() && payment.contains("充入 10 FE")
                                && payment.contains("溢出 10 FE"),"Partial credit "+payment);
                        System.out.println("POWER_SHARED_OK blocked=0 shared=80>40>20 second=40>60>40 replacement=80>60 overflow=10");
                        h.succeed();
                    });
                });
            });
        });
    }
}
