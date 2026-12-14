package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ActionBook.Action;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.UUID;
import java.util.function.BooleanSupplier;

/** An optional replacement for ordinary tool wear. Each machine owns its own FE.
 * A connection carries an address, never a copy of that machine's charge. */
public final class ActionPower {
    private ActionPower() {}

    record Supply(UUID ticket,GlobalPos machine,Direction face,PowerOptions options,boolean removed) {
        static Supply wire(PowerOptions options) {
            return new Supply(UUID.randomUUID(),null,Direction.UP,options,false);
        }
        boolean loose() { return machine==null; }
        Supply edit(PowerOptions next) {
            return new Supply(UUID.randomUUID(),machine,face,next,removed);
        }
        String location() {
            if (loose()) return "待连接 · 右键机器供电面";
            var world=machine.dimension();
            String name=world.equals(Level.OVERWORLD) ? "主世界" : world.equals(Level.NETHER) ? "下界"
                    : world.equals(Level.END) ? "末地" : world.location().toString();
            return name+" "+machine.pos().toShortString()+" · "+switch(face) {
                case EAST -> "东"; case WEST -> "西"; case NORTH -> "北";
                case SOUTH -> "南"; case UP -> "上"; case DOWN -> "下";
            }+"面";
        }
        CompoundTag save() {
            var tag=new CompoundTag();
            tag.putUUID("ticket",ticket);
            tag.putInt("settings",options.bits());
            if (!loose()) {
                tag.putString("world",machine.dimension().location().toString());
                tag.putLong("pos",machine.pos().asLong());
                tag.putString("face",face.getName());
                tag.putBoolean("removed",removed);
            }
            return tag;
        }
        static Supply read(CompoundTag tag) {
            var options=new PowerOptions(tag.getInt("settings"));
            if (!tag.hasUUID("ticket") || !options.valid()) return null;
            var ticket=tag.getUUID("ticket");
            if (!tag.contains("world")) return new Supply(ticket,null,Direction.UP,options,false);
            var world=ResourceLocation.tryParse(tag.getString("world"));
            var face=Direction.byName(tag.getString("face"));
            if (world==null || face==null || !tag.contains("pos")) return null;
            return new Supply(ticket,GlobalPos.of(ResourceKey.create(Registries.DIMENSION,world),
                    BlockPos.of(tag.getLong("pos"))),face,options,tag.getBoolean("removed"));
        }
    }

    static String summary(ServerLevel level,Action a) {
        var line=a.supply;
        if (line==null) return "原消耗保留。右键机器供电面后，按次结算 FE。";
        if (line.loose()) return "连接纸在外 · 仍按原方式消耗";
        if (line.removed()) return "原机器已拆除 · 切下后重接";
        var from=level.getServer().getLevel(line.machine().dimension());
        String status="区块未加载";
        if (from!=null && from.isLoaded(line.machine().pos())) {
            try {
                var store=EnergyPort.find(from,line.machine().pos(),line.options().face(line.face()));
                status=store==null ? "该面没有 FE 接口" : store.getEnergyStored()+" / "+store.getMaxEnergyStored()+" FE";
            } catch (RuntimeException | LinkageError invalid) {
                status="接口不可用";
            }
        }
        return line.location()+"\n"+status+" · "+line.options().summary()
                +(a.payment==null ? "" : "\n"+a.payment);
    }

    // Bind the exemption strictly to the synthetic stack inside its onItemUseFirst/useOn pair.
    // Armor, held items on the actual player and other callbacks retain their own costs.
    private static final ThreadLocal<Wear> WEAR=new ThreadLocal<>();
    static final class Wear implements AutoCloseable {
        final ItemStack tool;
        boolean requested;
        Wear(ItemStack tool) { this.tool=tool; WEAR.set(this); }
        @Override public void close() { WEAR.remove(); }
    }
    public static boolean replacesWear(ItemStack stack,int amount) {
        if (amount<=0) return false;
        var current=WEAR.get();
        if (current==null || stack!=current.tool) return false;
        current.requested=true;
        return true;
    }

    static boolean run(ServerLevel here,Action action,BooleanSupplier callback) {
        var line=action.supply;
        if (line==null || line.loose()) return callback.getAsBoolean();
        if (line.removed()) return failed(action,"原机器已拆除");
        var from=here.getServer().getLevel(line.machine().dimension());
        var pos=line.machine().pos();
        if (from==null || !from.isLoaded(pos)) return failed(action,"供能区块未加载");
        var book=ActionRoutes.book(here);
        if (!book.reserve(line.machine())) return failed(action,"供能正在结算");
        try {
            var options=line.options();
            int amount=options.amount();
            var side=options.face(line.face());
            try {
                var port=EnergyPort.find(from,pos,side);
                if (port==null) return failed(action,"该面没有 FE 接口");
                if (!options.reverse()) {
                    int offered=port.extractEnergy(amount,true);
                    if (offered!=amount) {
                        if (port.getEnergyStored()<amount) return failed(action,"电量不足");
                        if (offered<=0) return failed(action,"此面不能输出所选电量");
                        return failed(action,"此面仅可输出 "+offered+" / "+amount+" FE，可改电量");
                    }
                }
            } catch (RuntimeException | LinkageError error) {
                AboveTheMemeMod.LOGGER.warn("Cannot inspect power at {}",line.machine(),error);
                return failed(action,"接口不可用");
            }
            // Do not withdraw for rejected uses, interrupted meals or cooldown. An output-only
            // device need not accept refunds. Synchronous nested actions cannot spend this balance.
            if (!callback.getAsBoolean()) return failed(action,"动作未发动");
            int actual=0;
            boolean noInput=false;
            try {
                if (action.supply==line) {
                    var port=EnergyPort.find(from,pos,side);
                    if (port!=null) {
                        actual=options.reverse() ? port.receiveEnergy(amount,false) : port.extractEnergy(amount,false);
                        noInput=options.reverse() && actual==0 && port.getEnergyStored()<port.getMaxEnergyStored();
                    }
                    var be=from.getBlockEntity(pos);
                    if (actual>0 && be!=null) be.setChanged();
                }
            } catch (RuntimeException | LinkageError error) {
                AboveTheMemeMod.LOGGER.warn("Cannot settle power at {}",line.machine(),error);
            }
            int rest=amount-actual;
            action.payment=noInput ? "该面未接收电量 · 可调整充电面" : (options.reverse() ? "充入 " : "扣除 ")+actual+" FE"
                    +(rest<=0 ? "" : (options.reverse() ? " · 溢出 " : " · 未扣足 ")+rest+" FE");
            return true;
        } finally {
            book.release(line.machine());
        }
    }

    private static boolean failed(Action action,String why) {
        action.payment=why+" · 未扣电";
        return false;
    }
}
