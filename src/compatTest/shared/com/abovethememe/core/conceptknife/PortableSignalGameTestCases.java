package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.minecraft.world.phys.AABB;

import java.util.List;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class PortableSignalGameTestCases {
    static final BlockState REPEATER=Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.DELAY,4);
    static final BlockState GLASS=Blocks.GLASS.defaultBlockState();
    static final class Rig {
        final ServerLevel level;
        final ServerPlayer p;
        final BlockPos a,b,other;
        final GameTestHelper h;
        final Focus self,source;
        final CircuitParts rules=new CircuitParts();
        Rig(GameTestHelper h,BlockState donor) {
            this.h=h;
            level=h.getLevel();
            a=h.absolutePos(new BlockPos(4,4,3));
            b=a.south(3).east(3);
            other=b.south(3);
            p=player(h,b.west(3));
            self=ConceptRules.self(p);
            source=block(a);
            place(a,donor);place(b,GLASS);place(other,GLASS);
            aim(b);
        }
        void place(BlockPos pos,BlockState state) {
            level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos,state);
        }
        void aim(BlockPos pos) {
            p.moveTo(pos.getX()-2.5,pos.getY()-1.1,pos.getZ()+.5,-90,0);
            p.setYHeadRot(-90);
        }
        void power(BlockPos pos,boolean on) {
            level.setBlockAndUpdate(pos,(on ? Blocks.REDSTONE_BLOCK : Blocks.AIR).defaultBlockState());
        }
        Focus block(BlockPos at) { return ConceptRules.block(p,at).on(Direction.WEST); }
        String row(Focus f,String key) {
            return ConceptRules.extend(f,List.of()).stream()
                    .filter(t->!t.severed() && t.keyId().startsWith("circuit:"+key+"/"))
                    .map(t->t.keyId().substring(CircuitParts.PREFIX.length())).findFirst().orElse("");
        }
        ItemStack take(Focus f,String key) {
            var path=row(f,key);
            h.assertTrue(!path.isEmpty(),"Missing "+key+" t="+h.getTick());
            var paper=rules.cut(f,path);
            h.assertTrue(!paper.isEmpty() && rules.cut(f,path).isEmpty(),"Duplicate or missing "+key);
            return reload(paper);
        }
        void give(Focus f,ItemStack sheet) {
            h.assertTrue(ConceptRules.apply(f,sheet) && sheet.isEmpty(),"Cannot give "+ConceptRules.key(sheet));
        }
        ItemStack tool(String part) {
            var stick=new ItemStack(Items.STICK);
            give(held(p,stick),take(source,"source/"+part));
            stick=reload(stick);
            p.setItemInHand(MAIN_HAND,stick);
            return stick;
        }
        void use(ItemStack stick) {
            h.assertTrue(stick.use(level,p,MAIN_HAND).getResult().consumesAction(),"Stick ignored");
        }
        int out(BlockPos pos) { return level.getBlockState(pos).getSignal(level,pos,Direction.EAST); }
        void expect(BlockPos pos,int n) {
            h.assertTrue(out(pos)==n,"Expected "+n+" got "+out(pos)+" at "+pos+" tick="+h.getTick());
        }
        void after(int ticks,Runnable task) { h.runAfterDelay(ticks,task); }
    }

    static void relay(GameTestHelper h) {
        var r=new Rig(h,Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING,Direction.EAST));
        var sheet=r.take(r.source,"source/pulse");
        var key=ConceptRules.key(sheet);
        r.give(r.self,sheet);
        var bird=h.spawn(EntityType.CHICKEN,h.relativePos(r.other.above()));
        bird.setNoAi(true);
        bird.setNoGravity(true);
        bird.moveTo(r.other.getX()+.5,r.other.getY()+1,r.other.getZ()+.5,90,0);
        bird.setYHeadRot(90);
        var mob=ConceptRules.entity(r.p,bird);
        int[] high={0,0};
        h.onEachTick(()->{
            if (r.out(r.b)==15) high[0]++;
            if (r.out(r.other)==15) high[1]++;
        });
        var cast=NativeMobMechanicEngine.collectAllAvailableActiveSkills(r.p).stream()
                .filter(SignalGrants::skill).findFirst().orElseThrow();
        NativeMobMechanicEngine.castActiveSkill(r.p,false);
        var stick=new ItemStack(Items.STICK);
        var item=held(r.p,stick);
        r.after(5,()->{
            h.assertTrue(high[0]==2 && r.row(r.block(r.b),"take/pulse").isEmpty(),"Bad player pulse "+high[0]);
            r.give(mob,r.take(r.self,"take/pulse"));
            h.assertTrue(!SignalGrants.cast(r.p,cast),"Stale player grant cast");
            bird.eggTime=1;
            bird.aiStep();
        });
        r.after(10,()->{
            h.assertTrue(high[1]==2 && bird.eggTime>1,"Bad laying pulse "+high[1]);
            r.give(item,r.take(mob,"take/pulse"));
            bird.eggTime=1;
            bird.aiStep();
            r.p.setItemInHand(MAIN_HAND,stick);
            r.use(stick);
        });
        r.after(15,()->{
            h.assertTrue(high[0]==4 && high[1]==2,"Bad item or stale chicken "+high[0]+"/"+high[1]);
            var stack=new ItemStack(Items.APPLE,5);
            var slot=new Slot(r.p.getInventory(),8,0,0);
            slot.set(stack);
            var paper=r.take(item,"take/pulse");
            h.assertTrue(ConceptRules.attach(paper,slot,ClickAction.SECONDARY,r.p) && paper.isEmpty()
                    && stack.getCount()==4 && SignalGrants.on(stack).isEmpty(),"Stack isolation");
            var apple=r.p.getInventory().items.stream().filter(s->s.is(Items.APPLE) && s.getCount()==1
                    && !SignalGrants.on(s).isEmpty()).findFirst().orElseThrow();
            r.p.getInventory().removeItemNoUpdate(r.p.getInventory().items.indexOf(apple));
            r.p.setItemInHand(MAIN_HAND,apple);
            r.p.getFoodData().setFoodLevel(8);
            apple.use(r.level,r.p,MAIN_HAND);
            apple.releaseUsing(r.level,r.p,22);
            r.p.stopUsingItem();
            h.assertTrue(!SignalGrants.on(apple).isEmpty() && r.row(r.self,"take/pulse").isEmpty(),"Aborted meal");
        });
        r.after(19,()->{
            h.assertTrue(high[0]==4,"Interruption triggered a pulse");
            var apple=r.p.getMainHandItem();
            apple.use(r.level,r.p,MAIN_HAND);
            apple.finishUsingItem(r.level,r.p);
            r.p.stopUsingItem();
            h.assertTrue(apple.isEmpty() && r.p.getFoodData().getFoodLevel()==12,"Food loss");
        });
        r.after(24,()->{
            h.assertTrue(high[0]==6,"Meal output "+high[0]);
            var second=new ItemStack(Items.CLOCK);
            r.give(held(r.p,second),r.take(r.self,"take/pulse"));
            r.p.setItemInHand(MAIN_HAND,second);
            r.use(second);
        });
        r.after(29,()->{
            h.assertTrue(high[0]==8,"Clock output "+high[0]);
            r.give(r.block(r.b),r.take(held(r.p,r.p.getMainHandItem()),"take/pulse"));
            r.power(r.b.east(),true);
        });
        r.after(35,()->{
            h.assertTrue(high[0]==10 && high[1]==2,"Block or duplicate pulse "+high[0]+"/"+high[1]);
            var paper=r.take(r.block(r.b),"take/pulse");
            h.assertTrue(key.equals(ConceptRules.key(paper)),"Identity changed");
            r.give(r.source,paper);
            h.assertTrue(!r.row(r.source,"source/pulse").isEmpty(),"Original still missing pulse");
            System.out.println("SIGNAL_RELAY player=2 egg=2 stick=2 stack=4+1 stop=0 meal=2 food=8/12 clock=2 glass=2 original=same");
            h.succeed();
        });
    }

    static void power(GameTestHelper h) {
        var r=new Rig(h,Blocks.REDSTONE_TORCH.defaultBlockState());
        var stick=r.tool("invert");
        r.use(stick);
        r.after(4,()->{
            r.expect(r.b,15);
            h.assertTrue(r.row(r.block(r.b),"take/invert").isEmpty(),"Projected block issued copy");
            r.power(r.b.east(),true);
        });
        r.after(8,()->{
            r.expect(r.b,0);
            r.power(r.b.east(),false);
        });
        r.after(12,()->{
            r.expect(r.b,15);
            r.aim(r.other);
            r.use(stick);
            r.expect(r.b,0);
        });
        r.after(16,()->{
            r.expect(r.other,15);
            r.p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        });
        r.after(19,()->{
            r.expect(r.other,0);
            r.p.setItemInHand(MAIN_HAND,stick);
            NativeMobMechanicEngine.castActiveSkill(r.p,false);
        });
        r.after(23,()->{
            r.expect(r.other,15);
            r.use(stick);
            r.expect(r.other,0);
            r.aim(r.b);
            r.use(stick);
        });
        r.after(27,()->{
            r.expect(r.b,15);
            r.place(r.b,Blocks.IRON_BLOCK.defaultBlockState());
            r.expect(r.b,0);
            var drops=r.level.getEntitiesOfClass(ItemEntity.class,new AABB(r.b).inflate(1),
                    e->ConceptRules.key(e.getItem()).startsWith("circuit:invert/"));
            h.assertTrue(drops.isEmpty(),"Projection dropped a duplicate");
            r.give(r.source,r.take(held(r.p,stick),"take/invert"));
            h.assertTrue(!SignalGrants.use(r.p,stick,null),"Old stick still fires");
            System.out.println("SIGNAL_INVERT input=15/0 output=0/15 moved=0/15 holster=0 key=15 toggle=0 break=0 drops=0");
            h.succeed();
        });
    }

    static void arithmetic(GameTestHelper h) {
        var compare=Blocks.COMPARATOR.defaultBlockState();
        var r=new Rig(h,compare.setValue(ComparatorBlock.MODE,ComparatorMode.SUBTRACT));
        var stick=r.tool("subtract");
        r.power(r.b.east(),true);
        r.place(r.b.north(),compare.setValue(ComparatorBlock.FACING,Direction.NORTH));
        r.place(r.b.north(2),Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL,6));
        r.use(stick);
        r.after(7,()->{
            r.expect(r.b,9);
            r.give(r.source,r.take(held(r.p,stick),"take/subtract"));
            r.expect(r.b,0);
            r.place(r.a,compare);
            r.give(r.self,r.take(r.source,"source/compare"));
            NativeMobMechanicEngine.castActiveSkill(r.p,false);
        });
        r.after(10,()->{
            r.expect(r.b,15);
            r.power(r.b.east(),false);
        });
        r.after(13,()->{
            r.expect(r.b,0);
            r.give(r.source,r.take(r.self,"take/compare"));
            System.out.println("SIGNAL_MATH tool=15-6:9 detach=0 player=15/0 returned=both");
            h.succeed();
        });
    }

    static void lock(GameTestHelper h) {
        var r=new Rig(h,REPEATER);
        var stick=r.tool("lock");
        r.power(r.b.east(),true);
        r.use(stick);
        r.after(3,()->{
            r.expect(r.b,15);
            r.place(r.b.north(),REPEATER.setValue(RepeaterBlock.FACING,Direction.NORTH).setValue(RepeaterBlock.DELAY,1));
            r.power(r.b.north(2),true);
        });
        r.after(7,()->r.power(r.b.east(),false));
        r.after(10,()->{
            r.expect(r.b,15);
            r.power(r.b.north(2),false);
        });
        r.after(15,()->{
            r.expect(r.b,0);
            r.give(r.source,r.take(held(r.p,stick),"take/lock"));
            System.out.println("SIGNAL_LOCK tool=15 side=held input=0 released=0");
            h.succeed();
        });
    }

    static void eye(GameTestHelper h) {
        var r=new Rig(h,Blocks.OBSERVER.defaultBlockState());
        var cow=h.spawn(EntityType.COW,h.relativePos(r.b.above()));
        cow.setNoAi(true);
        cow.setNoGravity(true);
        cow.moveTo(r.b.getX()+.5,r.b.getY()+1,r.b.getZ()+.5,90,0);
        var mob=ConceptRules.entity(r.p,cow);
        r.give(mob,r.take(r.source,"source/eye"));
        PistonDrive.landed(cow);
        int[] lit={0};
        h.onEachTick(()->{if (r.out(r.b)==15) lit[0]++;});
        r.place(r.b.north(),GLASS);
        r.after(6,()->{
            h.assertTrue(lit[0]==0,"Side triggered eye");
            r.place(r.b.east(),GLASS);
        });
        r.after(12,()->{
            h.assertTrue(lit[0]==2,"Eye pulse width "+lit[0]);
            r.give(r.source,r.take(mob,"take/eye"));
            r.level.removeBlock(r.b.east(),false);
        });
        r.after(18,()->{
            h.assertTrue(lit[0]==2,"Removed eye stayed active");
            System.out.println("SIGNAL_EYE landing_callback=cow side=0 rear=2 after_cut=0");
            h.succeed();
        });
    }

    static void delay(GameTestHelper h) {
        var r=new Rig(h,REPEATER);
        var stick=r.tool("delay");
        r.use(stick);
        r.after(3,()->{
            r.expect(r.b,0);
            r.give(r.self,r.take(held(r.p,stick),"take/delay"));
            r.aim(r.other);
            NativeMobMechanicEngine.castActiveSkill(r.p,false);
        });
        r.after(7,()->r.expect(r.b,0));
        r.after(9,()->{
            r.expect(r.b,15);
            r.expect(r.other,0);
        });
        r.after(12,()->{
            r.expect(r.b,0);
            r.expect(r.other,15);
        });
        r.after(15,()->{
            r.expect(r.other,0);
            r.give(r.source,r.take(r.self,"take/delay"));
            System.out.println("SIGNAL_DELAY tool=8 player=8 origin=once target=once");
            h.succeed();
        });
    }

    static void motor(GameTestHelper h) {
        var r=new Rig(h,REPEATER);
        r.place(r.b,Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING,Direction.EAST));
        r.place(r.b.east(),Blocks.STONE.defaultBlockState());
        var stick=r.tool("delay");
        r.use(stick);
        r.power(r.b.west(),true);
        r.after(7,()->{
            h.assertTrue(r.level.getBlockState(r.b.east(2)).is(Blocks.STONE),"No extension");
            r.power(r.b.west(),false);
        });
        r.after(10,()->{
            h.assertTrue(r.row(r.block(r.b),"take/delay").isEmpty(),"Motor copied tool timer");
            r.give(r.source,r.take(held(r.p,stick),"take/delay"));
        });
        r.after(13,()->h.assertTrue(r.level.getBlockState(r.b).getValue(PistonBaseBlock.EXTENDED),"Retracted early"));
        r.after(22,()->{
            h.assertTrue(r.level.getBlockState(r.b.east()).is(Blocks.STONE) && r.level.isEmptyBlock(r.b.east(2)),
                    "Motor lost delayed pull");
            h.assertTrue(CircuitParts.book(r.level).delay(r.b,0)==0,"Motor kept borrowed timer");
            System.out.println("SIGNAL_MOTOR tool=8 push=now removed_mid_wait=true pull=once left=0");
            h.succeed();
        });
    }

    static void place(GameTestHelper h) {
        var r=new Rig(h,Blocks.REDSTONE_TORCH.defaultBlockState());
        var stack=new ItemStack(Items.GLASS);
        var sheet=r.take(r.source,"source/invert");
        String key=ConceptRules.key(sheet);
        r.give(held(r.p,stack),sheet);
        r.p.getAbilities().instabuild=true;
        r.level.removeBlock(r.b,false);
        r.p.setItemInHand(MAIN_HAND,stack);
        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atBottomCenterOf(r.b),
                Direction.UP,r.b.below(),false);
        var result=stack.useOn(new net.minecraft.world.item.context.UseOnContext(r.p,MAIN_HAND,hit));
        h.assertTrue(result.consumesAction() && r.level.getBlockState(r.b).is(Blocks.GLASS),"Placement failed");
        stack.setCount(1);
        h.assertTrue(SignalGrants.on(stack).isEmpty(),"Creative copied circuit");
        r.after(5,()->{
            var state=r.level.getBlockState(r.b);
            h.assertTrue(state.getSignal(r.level,r.b,Direction.DOWN)==15 && r.out(r.b)==0,"Wrong placement face");
            var back=r.take(r.block(r.b),"take/invert");
            h.assertTrue(key.equals(ConceptRules.key(back)),"Placement changed paper");
            r.give(r.source,back);
            System.out.println("SIGNAL_PLACE creative=1 held=0 face=up strength=15 original=same");
            h.succeed();
        });
    }

    static void menu(GameTestHelper h) {
        var r=new Rig(h,Blocks.REDSTONE_TORCH.defaultBlockState());
        var chest=com.abovethememe.item.JsonTraitPaperItem.createBlockUiPaper("minecraft:chest","箱子",null,false,null,"",0L);
        var stack=new ItemStack(Items.STICK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stack,chest),"Chest installation");
        var paper=r.take(r.source,"source/invert");
        var key=ConceptRules.key(paper);
        h.assertTrue(key.equals(RightClickBinding.conflict(stack,paper)),"Conflict missing");
        r.p.setItemInHand(MAIN_HAND,stack);
        r.give(held(r.p,stack),paper);
        RightClickBinding.bind(stack,key,RightClickBinding.KEY,RightClickBinding.label(key,stack));
        var skills=NativeMobMechanicEngine.collectAllAvailableActiveSkills(r.p);
        h.assertTrue(skills.stream().noneMatch(SignalGrants::skill),"Duplicated key");
        String cast=skills.stream().filter(RightClickBinding::skill).findFirst().orElseThrow();
        h.assertTrue(RightClickBinding.cast(r.p,cast),"Bound cast failed");
        r.after(4,()->{
            r.expect(r.b,15);
            r.give(r.source,r.take(held(r.p,stack),"take/invert"));
            r.expect(r.b,0);
            h.assertTrue(!RightClickBinding.cast(r.p,cast) && RightClickBinding.menu(stack),"Stale key or lost menu");
            System.out.println("SIGNAL_MENU key=15 remove=0 old_key=false menu=preserved");
            h.succeed();
        });
    }
}
