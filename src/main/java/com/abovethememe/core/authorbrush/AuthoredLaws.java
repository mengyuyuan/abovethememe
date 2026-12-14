package com.abovethememe.core.authorbrush;

import com.abovethememe.world.AuthorRealityWorldData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Last writer wins per key. Withdrawing a hidden source cannot replace the visible writer. */
public final class AuthoredLaws {
    public static final String RECALL="撤回本人法则";
    private final Map<String,History> histories=new LinkedHashMap<>();
    private record History(String base,LinkedHashMap<UUID,String> values) {
        String top(UUID omit) {
            String result=base;
            for (var entry:values.entrySet()) if (!entry.getKey().equals(omit)) result=entry.getValue();
            return result;
        }
    }
    private static String canonical(MinecraftServer server,String raw) {
        String key=raw.trim().toLowerCase(Locale.ROOT);
        if (key.equals("global_gravity")) return "global_gravity_scale";
        if (key.startsWith("mod_spawn:") || key.startsWith("gamerule:")
                || AuthorRealityWorldData.get(server).exportWorldLawMap().containsKey(key)) return key;
        return "gamerule:"+key;
    }
    private static String value(MinecraftServer server,String key) {
        var data=AuthorRealityWorldData.get(server);
        if (key.startsWith("mod_spawn:")) return String.valueOf(!data.isSpawnNamespaceBlocked(key.substring(10)));
        if (key.startsWith("gamerule:")) {
            for (var rule:AuthorWorldLawManager.collectAllGameRules(server))
                if (rule.name().equalsIgnoreCase(key.substring(9))) return rule.value();
            return null;
        }
        return switch(key) {
            case "global_damage_scale" -> Double.toString(data.getGlobalDamageScale());
            case "global_gravity_scale" -> Double.toString(data.getGlobalGravityScale());
            case "spread_rate" -> Double.toString(data.getInfectionSpreadRate());
            default -> data.exportWorldLawMap().get(key);
        };
    }
    public static boolean apply(MinecraftServer server,ServerPlayer author,String raw,String next) {
        var data=AuthorRealityWorldData.get(server);
        String key=canonical(server,raw);
        String before=value(server,key);
        if (before==null || !RealityLogRewriter.setLawValue(server,key,next)) return false;
        var journal=data.authoredLaws.histories;
        History history=journal.get(key);
        if (author==null) journal.remove(key);
        else {
            if (history==null || !before.equals(history.top(null))) {
                history=new History(before,new LinkedHashMap<>());
                journal.put(key,history);
            }
            history.values.remove(author.getUUID());
            history.values.put(author.getUUID(),value(server,key));
        }
        data.setDirty();
        return true;
    }
    record Plan(String note,String details,boolean ready) {}
    Plan recall(ServerPlayer author,String line,boolean commit) {
        var server=author.serverLevel().getServer();
        String raw=line.substring(RECALL.length()).trim().replaceFirst("[。.]$","");
        UUID writer=author.getUUID();
        if (raw.isBlank()) {
            var list=new StringBuilder("在句末补上要撤回的键名，每次一项");
            for (var entry:histories.entrySet()) {
                String mine=entry.getValue().values.get(writer);
                if (mine!=null) list.append('\n').append(entry.getKey()).append("  ·  本人 ").append(mine);
            }
            return new Plan("本人通过面板或剧本写入的法则",list.toString(),false);
        }
        String key=canonical(server,raw);
        var history=histories.get(key);
        if (history==null || !history.values.containsKey(writer)) return new Plan("「"+raw+"」没有本人的修改","",false);
        String current=value(server,key);
        boolean valid=history.top(null).equals(current);
        String after=valid?history.top(writer):current;
        String details="键名 · "+key+"\n本人写入 "+history.values.get(writer)+"  ·  现值 "+current+"  ·  撤回后 "+after
                +"\n"+(valid?"撤去本人这一项，保留其他执笔人的修改":"外部已改写，仅清理失效记录，保留现值");
        if (commit) {
            if (valid && !current.equals(after) && !RealityLogRewriter.setLawValue(server,key,after))
                return new Plan("此项已无法还原",details,false);
            history.values.remove(writer);
            if (!valid || history.values.isEmpty()) histories.remove(key);
            AuthorRealityWorldData.get(server).setDirty();
            WorldCodexFileSync.markDirty();
            ExternalRealityLogWatcher.markDirty();
        }
        return new Plan("",details,true);
    }
    public ListTag save() {
        var list=new ListTag();
        histories.forEach((key,history)->{
            var t=new CompoundTag();
            t.putString("key",key);
            t.putString("base",history.base);
            var layers=new ListTag();
            history.values.forEach((id,value)->{
                var layer=new CompoundTag();
                layer.putUUID("author",id);
                layer.putString("value",value);
                layers.add(layer);
            });
            t.put("sources",layers);
            list.add(t);
        });
        return list;
    }
    public void load(ListTag list) {
        histories.clear();
        for (int i=0;i<list.size();i++) {
            var t=list.getCompound(i);
            var sources=t.getList("sources",Tag.TAG_COMPOUND);
            var history=new History(t.getString("base"),new LinkedHashMap<>());
            for (int j=0;j<sources.size();j++) {
                var layer=sources.getCompound(j);
                if (layer.hasUUID("author")) history.values.put(layer.getUUID("author"),layer.getString("value"));
            }
            if (!history.values.isEmpty()) histories.put(t.getString("key"),history);
        }
    }
}
