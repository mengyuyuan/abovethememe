package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.minecraft.world.phys.AABB;

import java.util.List;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;

final class CircuitGameTestCases {
    private static final BlockState REPEATER=Blocks.REPEATER.defaultBlockState()
            .setValue(RepeaterBlock.FACING,Direction.WEST).setValue(RepeaterBlock.DELAY,4);
    private static final BlockState OBSERVER=Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING,Direction.WEST);
    private static final BlockState GLASS=Blocks.GLASS.defaultBlockState();

    private static final class Rig {
        final GameTestHelper h;
        final ServerLevel level;
        final BlockPos a,b;
        final ServerPlayer actor;
        Rig(GameTestHelper h,BlockState donor,BlockState host) {
            this.h=h;
            level=h.getLevel();
            a=h.absolutePos(new BlockPos(4,4,4));
            b=a.south(5);
            actor=player(h,a.south(2));
            place(a,donor);
            place(b,host);
        }
        void place(BlockPos pos,BlockState state) {
            level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos,state);
        }
        Focus at(BlockPos pos) { return ConceptRules.block(actor,pos).on(Direction.EAST); }
        ItemStack cut(BlockPos pos,String path) {
            var f=at(pos);
            var rows=ConceptRules.extend(f,List.of());
            var row=rows.stream().filter(r->!r.severed() && r.keyId().startsWith("circuit:"+path+"/"))
                    .findFirst().orElseThrow(()->new AssertionError("missing "+path));
            var directory=new ConceptDirectory(rows);
            h.assertTrue(directory.matches(row,"#26"),"Not in redstone");
            if (path.contains("delay") || path.contains("pulse")) h.assertTrue(directory.matches(row,"#20"),"No time category");
            String key=row.keyId().substring(CircuitParts.PREFIX.length());
            var rules=new CircuitParts();
            var paper=rules.cut(f,key);
            h.assertTrue(!paper.isEmpty() && rules.cut(f,key).isEmpty(),"Duplicate "+key);
            return reload(paper);
        }
        void give(BlockPos pos,ItemStack paper) {
            h.assertTrue(ConceptRules.apply(at(pos),paper) && paper.isEmpty(),"Graft failed "+ConceptRules.key(paper));
        }
        void power(BlockPos pos,boolean high) {
            level.setBlockAndUpdate(pos,(high ? Blocks.REDSTONE_BLOCK : Blocks.AIR).defaultBlockState());
        }
        int out(BlockPos pos) { return level.getBlockState(pos).getSignal(level,pos,Direction.WEST); }
        void expect(BlockPos pos,int n,String text) {
            h.assertTrue(out(pos)==n,text+" expected="+n+" actual="+out(pos)+" at="+h.getTick());
        }
        void later(int t,Runnable r) { h.runAfterDelay(t,r); }
    }

    static void delay(GameTestHelper h) {
        var r=new Rig(h,REPEATER,GLASS);
        var extra=r.b.east(4);
        r.place(extra,GLASS);
        r.power(r.a.west(),true);
        r.later(2,()->{
            r.give(r.b,r.cut(r.a,"source/delay"));
            var trip=new WireTransit(r.a.west(),r.a.east(),Direction.EAST);
            for (int i=0;i<4;i++) trip.advance(r.level);
            h.assertTrue(trip.remaining()==0,"Current kept a delay");
            r.power(r.b.west(),true);
        });
        r.later(5,()->{
            r.expect(r.a,0,"Already scheduled native edge fired too early");
            var paper=r.cut(r.b,"take/delay");
            r.give(extra,paper);
            var tag=new CompoundTag();
            var book=CircuitParts.book(r.level);
            book.save(tag);
            book.load(tag);
            r.power(extra.west(),true);
        });
        r.later(9,()->{
            r.expect(r.a,15,"Original scheduled edge");
            r.expect(r.b,0,"Moved timer fired early");
            r.power(r.a.west(),false);
        });
        r.later(11,()->{
            r.expect(r.a,0,"Stripped repeater retains delay");
            r.expect(r.b,15,"Departed edge lost on reload");
            r.expect(extra,0,"Copied old edge");
        });
        r.later(15,()->{
            r.expect(r.b,0,"Orphan retained power");
            r.expect(extra,15,"New edge never arrived");
            r.give(r.a,r.cut(extra,"take/delay"));
            var trip=new WireTransit(r.a.west(),r.a.east(),Direction.EAST);
            for (int i=0;i<4;i++) trip.advance(r.level);
            h.assertTrue(trip.remaining()==8,"Original delay not restored");
            System.out.println("CIRCUIT_DELAY native=8 stripped=0 old=once reload=ok new=next current=0/8");
            h.succeed();
        });
    }

    static void pulses(GameTestHelper h) {
        var r=new Rig(h,REPEATER.setValue(RepeaterBlock.DELAY,2),GLASS);
        r.give(r.b,r.cut(r.a,"source/delay"));
        r.power(r.b.west(),true);
        r.later(2,()->r.power(r.b.west(),false));
        r.later(4,()->r.power(r.b.west(),true));
        r.later(6,()->r.power(r.b.west(),false));
        int[] highs={0},rises={0},last={0};
        h.onEachTick(()->{
            int n=r.out(r.b);
            if (n==15) {
                highs[0]++;
                if (last[0]==0) rises[0]++;
                h.assertTrue(r.level.getDirectSignal(r.b,Direction.NORTH)==0,"signal went sideways");
            }
            last[0]=n;
        });
        r.later(14,()->{
            h.assertTrue(highs[0]==4 && rises[0]==2,"pulse shape "+highs[0]+"/"+rises[0]);
            r.level.setBlockAndUpdate(r.b,Blocks.IRON_BLOCK.defaultBlockState());
            var drops=r.level.getEntitiesOfClass(ItemEntity.class,new AABB(r.b).inflate(1),
                    e->ConceptRules.key(e.getItem()).startsWith("circuit:delay/"));
            h.assertTrue(drops.size()==1,"Lost or duplicate refund "+drops.size());
            System.out.println("CIRCUIT_TRAIN delay=4 highs=4 rises=2 side=0 replacement=refund1");
            h.succeed();
        });
    }

    static void eye(GameTestHelper h) {
        var r=new Rig(h,OBSERVER,GLASS);
        var pulse=r.b.east(4);
        r.place(pulse,GLASS);
        r.give(r.b,r.cut(r.a,"source/eye"));
        r.give(pulse,r.cut(r.a,"source/pulse"));
        r.level.setBlockAndUpdate(r.b.north(),Blocks.STONE.defaultBlockState());
        r.level.setBlockAndUpdate(r.a.west(),Blocks.STONE.defaultBlockState());
        int[] counts={0,0,0};
        h.onEachTick(()->{
            if (r.out(r.a)>0) counts[2]++;
            if (r.out(r.b)>0) {
                counts[0]++;
                h.assertTrue(h.getTick()>=7 && r.out(r.b)==15 && r.level.getDirectSignal(r.b,Direction.NORTH)==0,"Wrong watch face");
            }
            if (r.out(pulse)>0) counts[1]++;
        });
        r.later(6,()->{
            r.level.setBlockAndUpdate(r.b.west(),Blocks.STONE.defaultBlockState());
            r.power(pulse.west(),true);
        });
        r.later(12,()->{
            h.assertTrue(counts[2]==0,"Stripped observer pulsed");
            h.assertTrue(counts[0]==2 && counts[1]==2,"Pulse widths "+counts[0]+"/"+counts[1]);
            r.give(r.a,r.cut(r.b,"take/eye"));
            r.give(r.a,r.cut(pulse,"take/pulse"));
            r.level.removeBlock(r.a.west(),false);
        });
        r.later(15,()->{
            r.expect(r.a,15,"Restored observer");
            System.out.println("CIRCUIT_EYE front=west back=east side=0 observation=2 pulse=2 restored=15");
            h.succeed();
        });
    }


    static void locks(GameTestHelper h) {
        var r=new Rig(h,REPEATER.setValue(RepeaterBlock.DELAY,1),GLASS);
        for (var pos:List.of(r.a,r.b)) {
            r.place(pos.north(),REPEATER.setValue(RepeaterBlock.FACING,Direction.NORTH).setValue(RepeaterBlock.DELAY,1));
            r.power(pos.north(2),true);
        }
        r.later(4,()->{
            h.assertTrue(r.level.getBlockState(r.a).getValue(RepeaterBlock.LOCKED),"Original not locked");
            r.give(r.b,r.cut(r.a,"source/lock"));
            r.power(r.a.west(),true);
            r.power(r.b.west(),true);
        });
        r.later(9,()->{
            r.expect(r.a,15,"Original kept lock");
            r.expect(r.b,0,"Receiver ignored lock");
            r.power(r.b.north(2),false);
        });
        r.later(14,()->{
            r.expect(r.b,15,"Receiver did not unlock");
            r.give(r.a,r.cut(r.b,"take/lock"));
            h.assertTrue(r.level.getBlockState(r.a).getValue(RepeaterBlock.LOCKED),"Lock not restored");
            r.expect(r.b,0,"Removed lock still transmitting");
            System.out.println("CIRCUIT_LOCK side=diode native=15 held=0 released=15 restored=true");
            h.succeed();
        });
    }

    static void compare(GameTestHelper h) {
        var comparator=Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING,Direction.WEST);
        var r=new Rig(h,comparator.setValue(ComparatorBlock.MODE,ComparatorMode.SUBTRACT),GLASS);
        var source=r.a.east(4);
        var host=r.b.east(4);
        r.place(source,comparator);
        r.place(host,GLASS);
        for (var pos:List.of(r.a,r.b)) {
            r.power(pos.west(),true);
            r.place(pos.north(),comparator.setValue(ComparatorBlock.FACING,Direction.NORTH));
            r.place(pos.north(2),Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL,6));
        }
        for (var pos:List.of(source,host)) {
            r.place(pos.west(),Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE.defaultBlockState().setValue(BlockStateProperties.POWER,8));
            r.power(pos.north(),true);
        }
        r.later(7,()->{
            r.expect(r.a,9,"Native difference");
            r.expect(source,0,"Native comparison");
            r.give(r.b,r.cut(r.a,"source/subtract"));
            r.give(host,r.cut(source,"source/compare"));
        });
        r.later(12,()->{
            r.expect(r.a,15,"Stripped difference");
            r.expect(r.b,9,"Grafted difference");
            r.expect(source,8,"Stripped comparison");
            r.expect(host,0,"Grafted comparison");
            r.power(host.north(),false);
        });
        r.later(15,()->{
            r.expect(host,8,"Comparison output");
            r.give(source,r.cut(host,"take/compare"));
            r.give(r.a,r.cut(r.b,"take/subtract"));
        });
        r.later(19,()->{
            r.expect(source,0,"Restored comparison");
            r.expect(r.a,9,"Restored difference");
            System.out.println("CIRCUIT_COMPARE compare=8/15:0,8/0:8 subtract=15-6:9 stripped=8,15 restored=0,9");
            h.succeed();
        });
    }

    static void torch(GameTestHelper h) {
        var r=new Rig(h,Blocks.REDSTONE_TORCH.defaultBlockState(),GLASS);
        h.assertTrue(r.level.getBlockState(r.a).getValue(RedstoneTorchBlock.LIT),"Torch was not lit");
        r.give(r.b,r.cut(r.a,"source/invert"));
        r.later(5,()->{
            h.assertTrue(!r.level.getBlockState(r.a).getValue(RedstoneTorchBlock.LIT),"Torch still inverted");
            r.expect(r.b,15,"Inversion on");
            r.power(r.a.below(),true);
            r.power(r.b.west(),true);
        });
        r.later(10,()->{
            h.assertTrue(r.level.getBlockState(r.a).getValue(RedstoneTorchBlock.LIT),"Torch did not follow input");
            r.expect(r.b,0,"Inversion off");
            r.give(r.a,r.cut(r.b,"take/invert"));
        });
        r.later(15,()->{
            h.assertTrue(!r.level.getBlockState(r.a).getValue(RedstoneTorchBlock.LIT),"Inversion not restored");
            System.out.println("CIRCUIT_TORCH stripped=0/15 receiver=15/0 restored=0");
            h.succeed();
        });
    }

    static void motor(GameTestHelper h) {
        var r=new Rig(h,REPEATER,Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING,Direction.EAST));
        var next=r.a.east(4);
        r.place(next,GLASS);
        r.place(r.b.east(),Blocks.STONE.defaultBlockState());
        r.give(r.b,r.cut(r.a,"source/delay"));
        r.power(r.b.west(),true);
        r.later(7,()->{
            h.assertTrue(r.level.getBlockState(r.b.east(2)).is(Blocks.STONE),"Delay held extension");
            r.power(r.b.west(),false);
        });
        r.later(10,()->{
            r.give(next,r.cut(r.b,"take/delay"));
            var tag=new CompoundTag();
            var book=CircuitParts.book(r.level);
            book.save(tag);
            book.load(tag);
        });
        r.later(13,()->h.assertTrue(r.level.getBlockState(r.b).getValue(PistonBaseBlock.EXTENDED),"Retracted early"));
        r.later(22,()->{
            h.assertTrue(r.level.getBlockState(r.b.east()).is(Blocks.STONE) && r.level.isEmptyBlock(r.b.east(2)),
                    "Delayed retraction lost");
            r.expect(next,0,"Stolen timer copied pending input");
            r.give(r.a,r.cut(next,"take/delay"));
            System.out.println("CIRCUIT_MOTOR push=immediate pull=8 transfer=midway reload=once");
            h.succeed();
        });
    }

    static void wall(GameTestHelper h) {
        var r=new Rig(h,REPEATER,GLASS);
        r.give(r.b,ConceptRules.paper("piston:pull","回拉方块",""));
        r.give(r.b,r.cut(r.a,"source/delay"));
        r.place(r.b.east(2),Blocks.STONE.defaultBlockState());
        r.power(r.b.west(),true);
        r.power(r.b.west(),false);
        r.later(2,()->{
            r.give(r.a,r.cut(r.b,"take/delay"));
            var tag=new CompoundTag();
            var surfaces=PistonDrive.surfaces(r.level);
            surfaces.save(tag);
            surfaces.load(tag);
        });
        r.later(5,()->h.assertTrue(r.level.getBlockState(r.b.east(2)).is(Blocks.STONE),"Wall pulled early"));
        r.later(14,()->{
            h.assertTrue(r.level.getBlockState(r.b.east()).is(Blocks.STONE) && r.level.isEmptyBlock(r.b.east(2)),
                    "Timed wall lost pull");
            System.out.println("CIRCUIT_WALL pull=8 transfer=midway reload=once");
            h.succeed();
        });
    }
}
