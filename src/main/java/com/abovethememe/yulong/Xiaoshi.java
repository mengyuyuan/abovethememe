package com.abovethememe.yulong;

import com.abovethememe.capability.IAlienationCapability;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.core.madubiao.MadubiaoManager;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.XiaoshiPacket;
import com.abovethememe.photo.PhotoCatalog;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import com.abovethememe.registry.ModBlocks;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;

import static com.abovethememe.yulong.Briefing.*;

/** Server-side dispatch. No chat listener, no player scanning, no autonomous file or network access. */
public final class Xiaoshi {
    private Xiaoshi() {}
    private static final String KEY="abovethememe:xiaoshi", FIX="abovethememe:last_xiaoshi_fix";
    private static final int HORIZON = 18;

    // A structure fix is the chunk corner, often at y=0. The single lid is offset
    // by the rotation of the template. Resolve it only when the visitor is nearby.
    private static boolean nearby(ServerPlayer p, CompoundTag j) {
        var dest=BlockPos.of(j.getLong("Target"));
        double x=dest.getX()+.5-p.getX(), z=dest.getZ()+.5-p.getZ();
        if (p.level().dimension()==Transit.YULONG)
            return x*x+z*z<16 && Math.abs(dest.getY()-p.getY())<4;
        if (!"井盖".equals(j.getString("Waypoint"))) return x*x+z*z<HORIZON*HORIZON;
        if (x*x+z*z>12*12) return false;
        if (!j.getBoolean("Aligned")) {
            var level=p.serverLevel();
            boolean loaded=true;
            for (int dx : new int[]{-1,1}) for (int dz : new int[]{-1,1}) {
                var pos=dest.offset(dx,0,dz);
                if (!level.hasChunkAt(pos)) { loaded=false; continue; }
                int top=level.getHeight(Heightmap.Types.OCEAN_FLOOR,pos.getX(),pos.getZ());
                for (int i=1; i<=16; i++) {
                    var cell=new BlockPos(pos.getX(),top-i,pos.getZ());
                    if (!level.getBlockState(cell).is(ModBlocks.station(ModuleType.HATCH))) continue;
                    j.putLong("Target",cell.asLong());
                    j.putBoolean("Aligned",true);
                    send(p,j,"","",null,false);
                    return false;
                }
            }
            // The original entrance could have been dug up or built over.
            if (loaded && x*x+z*z<9) {
                clear(j);
                send(p,j,"","没找到井盖。可以在简报里直接展开临时门。",null,false);
            }
            return false;
        }
        return x*x+z*z<4 && Math.abs(dest.getY()+1-p.getY())<2.5;
    }

    static CompoundTag record(Player p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    }

    static CompoundTag data(Player p) {
        var file=record(p);
        return file.contains(KEY) ? file.getCompound(KEY) : null;
    }

    static void copy(Player old, ServerPlayer next) {
        FieldLog.copy(old,next);
        var journal=data(old);
        if (journal==null) return;
        var file=record(next);
        file.put(KEY,journal.copy());
        next.getPersistentData().put(Player.PERSISTED_NBT_TAG,file);
    }

    static CompoundTag connect(ServerPlayer p) {
        var file=record(p);
        if (!file.contains(KEY)) {
            file.put(KEY,new CompoundTag());
            p.getPersistentData().put(Player.PERSISTED_NBT_TAG,file);
        }
        return file.getCompound(KEY);
    }

    static void hint(ServerPlayer p,String text) {
        send(p,connect(p),"",text,null,false);
    }

    static boolean install(ServerPlayer p) {
        boolean fresh=data(p)==null;
        var j=connect(p);
        if (fresh) send(p,j,"","我在。打开值勤简报，随时可以展开 3614 号门。",null,false);
        else call(p,OPEN);
        return fresh;
    }

    private static void pin(ServerPlayer p, CompoundTag j, BlockPos dest, String title) {
        j.remove("Aligned");
        j.putString("World",p.level().dimension().location().toString());
        j.putLong("Target",dest.asLong());
        j.putString("Waypoint",title);
    }

    static void clear(CompoundTag j) {
        j.remove("World"); j.remove("Target"); j.remove("Waypoint"); j.remove("Aligned");
    }

    private static void select(CompoundTag j, Briefing q) {
        if (j.getInt("Job")!=q.ordinal()) clear(j);
        j.putInt("Job",q.ordinal());
    }

    private static int stage(CompoundTag j) { return j.getInt("Stage"); }

    private static void done(CompoundTag j, Briefing q, String line) {
        j.putString(q.name(),line);
        if (q==of(j.getInt("Job"))) clear(j);
    }

    public static void call(ServerPlayer p, int action) {
        var j=data(p);
        if (j==null) {
            if (action==OPEN) send(p,new CompoundTag(),"","一张纸、一块铜锭和一份红石粉可合成接入片。也可以掀开井盖，跳入蓝色薄膜。",null,false);
            return;
        }
        if (action==OPEN) {
            check(p,j,false);
            send(p,j,"","",null,true);
        } else if (action>=SELECT && action<SELECT+values().length) {
            select(j,of(action-SELECT));
            check(p,j,false);
            send(p,j,"","",null,true);
        } else if (action==HIDE) {
            clear(j);
            send(p,j,"","",null,true);
        } else if (action==TRANSIT && !p.isSpectator() && p.isAlive()) {
            Transit.field(p);
        } else if (action==GUIDE) {
            locate(p,j);
        }
    }

    private static void locate(ServerPlayer p, CompoundTag j) {
        var q=of(j.getInt("Job"));
        if (q==SHIFT && p.level().dimension()==Transit.YULONG) {
            var target=switch(stage(j)) {
                case 1 -> new BlockPos(-4,65,-26);
                case 2 -> new BlockPos(4,65,-26);
                case 3 -> new BlockPos(4,65,-32);
                default -> new BlockPos(0,65,6);
            };
            pin(p,j,target,switch(stage(j)) {
                case 1 -> "交班单";
                case 2 -> "扫描仪";
                case 3 -> "复原台";
                default -> "小时";
            });
            send(p,j,"","已标记"+j.getString("Waypoint")+"。",null,false);
            return;
        }
        if (q!=SHIFT && q!=PHOTO && q!=BOX) return;
        if (p.level().dimension()!=Level.OVERWORLD) {
            send(p,j,"","当前不在主世界，无法接收地表定位。",null,false);
            return;
        }
        // The player explicitly requested a fix. No per-tick locate and no loading a target to inspect it.
        long now=p.level().getGameTime();
        if (p.getPersistentData().contains(FIX) && now-p.getPersistentData().getLong(FIX)<60
                && now>=p.getPersistentData().getLong(FIX)) {
            send(p,j,"","正在校准。稍后再试。",null,false);
            return;
        }
        p.getPersistentData().putLong(FIX,now);
        String id=q==SHIFT?"yulong_station":q==PHOTO?"photo_studio":"silent_site";
        String name=q==SHIFT?"井盖":q==PHOTO?"留影馆":"失效收容台";
        var where=TagKey.create(Registries.STRUCTURE,ResourceLocation.fromNamespaceAndPath("abovethememe","signal/"+id));
        var pos=p.serverLevel().findNearestMapStructure(where,p.blockPosition(),4,false);
        if (pos==null) {
            clear(j);
            send(p,j,"","附近没有"+name+"的可靠信号。换个地方再试。",null,false);
            return;
        }
        pin(p,j,pos,name);
        send(p,j,"","已标记"+name+"所在区块。",null,false);
    }

    static void use(ServerPlayer p, BlockPos pos, ModuleType type) {
        if (type==ModuleType.RECEIVER) {
            var j=connect(p);
            select(j,SHIFT);
            clear(j);
            j.putInt("Stage",Math.max(1,stage(j)));
            send(p,j,"brief",j.contains(SHIFT.name())?"已接入。交班回执可在值勤记录里查阅。":SHIFT.next(stage(j))+"。",pos,false);
            return;
        }
        if (type==ModuleType.RECORDER) {
            var j=connect(p);
            select(j,SHIFT);
            clear(j);
            j.putInt("Stage",Math.max(2,stage(j)));
            send(p,j,"read","铜章已归还，离站一栏却是空的。\n请在观察窗前扫描 D-017。",pos,false);
            return;
        }
        if (type!=ModuleType.SCANNER && type!=ModuleType.MEDIC) return;
        var j=connect(p);
        var patient=p.serverLevel().getEntitiesOfClass(StationWitness.class,new AABB(pos).inflate(7,3,7),
                a->a.patient() && a.isAlive() && a.blockPosition().distSqr(pos)<=49).stream()
                .min(Comparator.comparingDouble(a->a.blockPosition().distSqr(pos))).orElse(null);
        if (patient==null) {
            send(p,j,"","七格内没有 D-017 的生命信号。请先查看留观室。",null,false);
            return;
        }
        var state=MadubiaoCapabilityProvider.get(patient).orElse(null);
        if (state==null) { send(p,j,"","读数不可用。",null,false); return; }
        select(j,SHIFT);
        clear(j);
        var pct=Math.round(state.getProgress());
        String result=(state.hasBadge()?"仍佩章":"未佩章")+"  ·  马化 "+pct+"%";
        if (stage(j)<2) {
            send(p,j,"scan",result+"。去琥珀色读卡器调取交班单。",pos,false,pct);
            return;
        }
        if (state.isFullyTransformed() || state.hasBadge()) {
            send(p,j,"scan",result+(state.isFullyTransformed()?"。完全异化，普通复原无效。":"。请先取下徽章。"),pos,false,pct);
            return;
        }
        if (state.getProgress()>0) {
            if (type!=ModuleType.MEDIC || stage(j)!=3 || !patient.getUUID().equals(j.hasUUID("Patient")?j.getUUID("Patient"):null)) {
                if (type==ModuleType.SCANNER) {
                    j.remove(SHIFT.name());
                    j.putUUID("Patient",patient.getUUID());
                    j.putInt("Stage",3);
                    j.putInt("Reading",pct);
                }
                send(p,j,"scan",result+(type==ModuleType.SCANNER?"\n请到白十字复原台。":"\n先在青色扫描仪复核本人。"),pos,false,pct);
                return;
            }
            MadubiaoManager.cureAndReverse(p.serverLevel(),patient);
            if (state.getProgress()>0) {
                send(p,j,"scan","复原未生效，请重新扫描。",pos,false,pct);
                return;
            }
            result="复原成功。马化从 "+pct+"% 降至 0%。";
        } else result="复查完成。D-017 已无马化残留，无需重复治疗。";
        j.remove("Patient");
        j.putInt("Stage",4);
        done(j,SHIFT,result);
        send(p,j,"saved",result,pos,false);
    }

    static void question(ServerPlayer p,StationWitness w) {
        if (!w.patient()) {
            var file=connect(p);
            String line=w.getZ()>35?"市区的升降台能带你上连廊。广场南面的蓝门直达中庭。"
                    : w.getZ()<-14 ? file.contains(SHIFT.name())?"刚复查过，他开始问食堂几点开门了。"
                    : "铜章早交了。你隔着玻璃扫一下，别只看交班单。"
                    : stage(file)==0?"球体下面的绿色装置能接入小时。井盖那头偶尔会掉进来石子。"
                    : "琥珀色门送你回去，紫色门通往空中连廊。";
            hint(p,"研究员  /  "+line);
            return;
        }
        var cap=MadubiaoCapabilityProvider.get(w).orElse(null);
        boolean sick=cap!=null && cap.getProgress()>0;
        p.displayClientMessage(net.minecraft.network.chat.Component.literal(sick ?
                "D-017   铜章早交了。可楼下一开饭，我还是先闻到干草。" :
                "D-017   今天……想吃碗面。"),true);
    }

    static void tick(ServerPlayer p) {
        Transit.tick(p);
        if (p.tickCount%20!=0 || p.isSpectator() || !p.isAlive()) return;
        FieldLog.observe(p);
        var j=data(p);
        if (j==null) return;
        check(p,j,true);
        if (j.contains("Target") && p.level().dimension().location().toString().equals(j.getString("World"))
                && nearby(p,j)) {
            String waypoint=j.getString("Waypoint");
            clear(j);
            send(p,j,"","已到"+waypoint+"附近。"+("井盖".equals(waypoint)?"右键掀开井盖，踏入薄膜。":of(j.getInt("Job")).next(stage(j))),null,false);
        }
    }

    static void restore(ServerPlayer p) {
        var j=data(p);
        if (j!=null) send(p,j,"","",null,false);
    }

    private static void check(ServerPlayer p,CompoundTag j,boolean alert) {
        var q=of(j.getInt("Job"));
        if (q==SHIFT || j.contains(q.name())) return;
        for (ItemStack stack : p.getHandSlots()) {
            boolean proof=switch(q) {
                case ECHO -> stack.is(ModItems.CONCEPT_KNIFE.get());
                case PHOTO -> stack.is(ModItems.LIVING_PHOTO.get()) && PhotoCatalog.id(stack)!=null;
                case BOX -> stack.is(ModItems.CONTAINMENT_BOX.get()) && ContainmentBoxItem.isSealed(stack);
                default -> false;
            };
            if (!proof) continue;
            String text=switch(q) {
                case ECHO -> "已核实概念刀。试试从黏性活塞上切下回拉。";
                case PHOTO -> "已读到相片编号。把时间拨回快门前，换个角度看看。";
                default -> "原盒封存信号稳定。你可以把它放进展示框。";
            };
            done(j,q,text);
            if (alert) send(p,j,"",text,null,false);
            return;
        }
    }

    private static int progress(IAlienationCapability cap) { return cap==null ? 0 : Math.round(cap.getAlienationProgress()); }

    private static void send(ServerPlayer p,CompoundTag journal,String panel,String text,BlockPos projector,boolean open) {
        send(p,journal,panel,text,projector,open,-1);
    }

    private static void send(ServerPlayer p,CompoundTag journal,String panel,String text,BlockPos projector,boolean open,int scan) {
        if (!text.isEmpty() && !open && data(p)!=null) journal.putString("Last",text.replace('\n',' '));
        if ("saved".equals(panel)) FieldLog.incident(p,"madubiao","复原台确认，D-017 的马化读数已经回落。");
        var n=journal.copy();
        if (scan>=0) n.putInt("ScanPct",scan);
        n.remove("Patient");
        n.remove("ReturnDimension");
        n.remove("ReturnCell");
        n.remove("Facing");
        n.putBoolean("InYulong",p.level().dimension()==Transit.YULONG);
        n.putBoolean("Open",open);
        if (projector!=null) n.putString("Panel",panel);
        n.putString("Text",text);
        if (projector!=null) n.putLong("Projector",projector.asLong());
        n.putIntArray("Condition",new int[]{
            progress(KindnessCapabilityProvider.get(p).orElse(null)),progress(MadubiaoCapabilityProvider.get(p).orElse(null)),
            progress(BitterMelancholyCapabilityProvider.get(p).orElse(null)),progress(MimicryCapabilityProvider.get(p).orElse(null))});
        ModNetwork.sendToPlayer(p,new XiaoshiPacket.Reply(n));
    }
}
