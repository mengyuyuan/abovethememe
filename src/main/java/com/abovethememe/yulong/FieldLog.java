package com.abovethememe.yulong;

import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.core.aimu.AimuTattoo;
import com.abovethememe.core.egg.EggBond;
import com.abovethememe.core.longji.SpineBody;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.XiaoshiPacket;
import com.abovethememe.photo.PhotoCatalog;
import com.abovethememe.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/** Field observations are private, per player and per world. Only a deliberate handover is public. */
public final class FieldLog {
    private FieldLog() {}
    static final String FILE="abovethememe:observations";
    public static final int READ=240, WRITE=241, PIN=242;
    public static boolean archive(int action) { return action==READ || action==WRITE || action==PIN; }
    public static final int NOTE_LENGTH=120;
    public static final List<String> TOPICS=List.of("overview","kindness_sword","concept_knife","containment_box",
            "madubiao","bitter_potato","concept_samples","concept_graft_protocol","author_brush","aimu_tattoo",
            "quantum_egg","memory_camera","dragon_spine","nietzsche_finger","endstream_index","dayun_truck","impostor");

    private static CompoundTag book(ServerPlayer p) {
        var file=Xiaoshi.record(p);
        if (!file.contains(FILE)) {
            file.put(FILE,new CompoundTag());
            p.getPersistentData().put(Player.PERSISTED_NBT_TAG,file);
        }
        return file.getCompound(FILE);
    }

    static void copy(Player old,ServerPlayer player) {
        var source=Xiaoshi.record(old);
        if (!source.contains(FILE)) return;
        var file=Xiaoshi.record(player);
        file.put(FILE,source.getCompound(FILE).copy());
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG,file);
    }

    // Days and hours come from the dimension where the observation happened.
    private static String time(ServerPlayer p) {
        long at=Math.max(0,p.level().getDayTime());
        return String.format(Locale.ROOT,"第 %d 天  %02d:%02d",1+at/24000,(6+at/1000)%24,at%1000*60/1000);
    }

    private static CompoundTag see(ServerPlayer p,CompoundTag index,String key) {
        if (!index.contains(key)) {
            CompoundTag entry=new CompoundTag();
            entry.putString("Seen",time(p));
            index.put(key,entry);
        }
        return index.getCompound(key);
    }

    private static void witness(ServerPlayer p,CompoundTag index,String key,String event) {
        var line=see(p,index,key);
        if (line.contains("Witness")) return;
        line.putString("Witness",event);
        line.putString("At",time(p));
    }

    /** Keep two different recent incidents. Repeated sync, ticks and restored snapshots do not grow the log. */
    public static void incident(ServerPlayer p,String key,String event) {
        if(p==null || !TOPICS.contains(key) || event.isBlank()) return;
        var index=book(p);
        if ("overview".equals(key)) {
            var report=see(p,index,key);
            witness(p,index,key,"已收到你的第一份事故记录。");
            if(report.contains("Accident")) report.putString("Previous",report.getString("Accident"));
            report.putString("Accident",time(p)+"   "+event);
            return;
        }
        witness(p,index,key,event);
        var row=index.getCompound(key);
        if(event.equals(row.getString("Last"))) return;
        String when=time(p);
        if (row.contains("Last")) row.putString("Past",row.getString("When")+"   "+row.getString("Last"));
        row.putString("When",when);
        row.putString("Last",event);
        var summary=see(p,index,"overview");
        summary.putString("Latest",when+"   "+event);
    }

    public static void cut(ServerPlayer p) {
        var index=book(p);
        witness(p,index,"concept_knife","丝线断开的那一刻，切下来的部分折成了纸。");
        witness(p,index,"concept_samples","拿到第一份样本。纸上还留着原主的痕迹。");
    }

    public static void seam(ServerPlayer p,boolean restored) {
        incident(p,"concept_knife",restored?"切口合拢，原有特性恢复了。":"一份特性离开原主，在另一处生效。");
        var index=book(p);
        witness(p,index,"concept_graft_protocol",restored?"原件与缺口相符，特性归位。":"已核对一次嫁接回执。");
        witness(p,index,"concept_samples","特性纸已经用过一次。");
    }

    public static String topic(ItemStack stack) {
        if (stack.isEmpty()) return "";
        if (stack.is(ModItems.CONCEPT_KNIFE.get())) return "concept_knife";
        if (stack.is(ModItems.AUTHOR_BRUSH.get()) || stack.is(ModItems.MANUSCRIPT_PAGE.get())) return "author_brush";
        if (stack.is(ModItems.KINDNESS_SWORD.get())) return "kindness_sword";
        if (stack.is(ModItems.MADUBIAO_BADGE.get())) return "madubiao";
        if (stack.is(ModItems.AIMU_TATTOO.get())) return "aimu_tattoo";
        if (stack.is(ModItems.CONTAINMENT_BOX.get())) return "containment_box";
        if (stack.is(ModItems.BITTER_POTATO.get()) || stack.is(ModItems.COOKED_BITTER_POTATO.get())
                || stack.is(ModItems.CHARRED_BITTER_POTATO.get())) return "bitter_potato";
        if (stack.is(ModItems.DAYUN_SPAWN_EGG.get())) return "dayun_truck";
        if (stack.is(ModItems.IMPOSTOR_SPAWN_EGG.get()) || stack.is(ModItems.ABYSSAL_SOIL.get())
                || stack.is(ModItems.IMPOSTOR_WATERING_CAN.get())) return "impostor";
        if (stack.is(ModItems.JSON_TRAIT_PAPER.get()) || stack.is(ModItems.SEVERED_HEALTH_BAR.get())
                || stack.is(ModItems.SEVERED_HUD_BAR.get())) return "concept_samples";
        if (stack.is(ModItems.QUANTUM_EGG.get())) return "quantum_egg";
        if (stack.is(ModItems.MEMORY_CAMERA.get()) || stack.is(ModItems.LIVING_PHOTO.get())) return "memory_camera";
        if (stack.is(ModItems.DRAGON_SPINE.get())) return "dragon_spine";
        if (stack.is(ModItems.NIETZSCHE_FINGER.get())) return "nietzsche_finger";
        if (stack.is(ModItems.XIAOSHI_CHIP.get())) return "endstream_index";
        if (stack.is(ModItems.OOB_ARCHIVE_BOOK.get())) return "overview";
        return "";
    }

    static void observe(ServerPlayer p) {
        var file=Xiaoshi.record(p);
        var index=file.getCompound(FILE);
        for(var stack:p.getHandSlots()) {
            String key=topic(stack);
            if(key.isEmpty()) continue;
            see(p,index,key);
            if(key.equals("memory_camera") && PhotoCatalog.id(stack)!=null)
                witness(p,index,key,"手里的相片有了编号。纸背似乎还在走时。");
            if(key.equals("containment_box") && ContainmentBoxItem.isSealed(stack))
                witness(p,index,key,"封条闭合，手里的盒子有了重量。");
        }
        if(com.abovethememe.photo.Finger.attached(p))
            witness(p,index,"nietzsche_finger","手上多出了一根不属于你的手指。");
        if(p.level().dimension()==Transit.YULONG) witness(p,index,"endstream_index","穿过 3614 号门，抵达玉龙。");
        if(Flat2dCapabilityProvider.get(p).map(a->a.is2d()).orElse(false))
            witness(p,index,"dayun_truck","身体失去了厚度。墙面成了一条路。");
        if(SpineBody.giant(p)) witness(p,index,"dragon_spine","第九道龙影入体，手里的远程武器失去了意义。");
        if(AimuTattoo.marked(p)) witness(p,index,"aimu_tattoo","皮肤上的印记开始干涉自己的动作。");
        if(EggBond.wearing(p)) witness(p,index,"quantum_egg","口中多了一枚无法咬碎的蛋。");
        if(KindnessCapabilityProvider.get(p).map(a->a.getAlienationProgress()>0).orElse(false))
            witness(p,index,"kindness_sword","第一次在自己身上观察到善良同化。");
        if(MadubiaoCapabilityProvider.get(p).map(a->a.getAlienationProgress()>0).orElse(false))
            witness(p,index,"madubiao","马化读数第一次偏离了零。");
        if(BitterMelancholyCapabilityProvider.get(p).map(a->a.getAlienationProgress()>0).orElse(false))
            witness(p,index,"bitter_potato","苦闷开始影响你的感官。");
        // Do not name a nearby mimic or give away its identity.
        if(MimicryCapabilityProvider.get(p).map(a->a.getAlienationProgress()>0).orElse(false))
            witness(p,index,"impostor","你的认知同化读数已偏离零值。请勿与外貌相同的个体独处。");
        if (!index.isEmpty() && !file.contains(FILE)) {
            file.put(FILE,index);
            p.getPersistentData().put(Player.PERSISTED_NBT_TAG,file);
        }
    }

    public static void request(ServerPlayer p,XiaoshiPacket.Call call) {
        if(!TOPICS.contains(call.topic())) return;
        observe(p);
        var notes=StationNotes.get(p.serverLevel());
        var reply=new CompoundTag();
        reply.putString("Archive",call.topic());
        if (call.action()==WRITE) {
            boolean ok=notes.submit(p,call.topic(),call.note(),time(p));
            reply.putString("Receipt",ok?"已交班":"请写下可读的文字");
        }
        if (call.action()==PIN) {
            var index=book(p);
            var photos=index.getCompound("Illustrations");
            if(call.note().isEmpty()) {
                photos.remove(call.topic());
                reply.putString("Receipt","已取下插图");
            } else {
                try {
                    var id=java.util.UUID.fromString(call.note());
                    photos.putString(call.topic(),id.toString());
                    reply.putString("Receipt","已夹进个人档案");
                } catch (IllegalArgumentException invalid) { return; }
            }
            index.put("Illustrations",photos);
        }
        reply.put("Personal",book(p).copy());
        reply.put("Researchers",notes.read(call.topic()));
        ModNetwork.sendToPlayer(p,new XiaoshiPacket.Reply(reply));
    }
}
