package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ObservedItemUse.Trigger;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/** Data packs can describe an existing entry. Only the native dispatcher
 * decides whether an action exists and can be extracted or executed. */
final class ToolDeclarations extends SimpleJsonResourceReloadListener {
    private static volatile Map<ResourceLocation,List<Action>> byItem=Map.of();

    ToolDeclarations() {
        super(new Gson(),"concept_knife/actions");
    }

    @Override protected void apply(Map<ResourceLocation,JsonElement> resources,ResourceManager manager,ProfilerFiller profiler) {
        Map<ResourceLocation,List<Action>> next=new HashMap<>();
        resources.entrySet().stream().sorted(Map.Entry.comparingByKey(Comparator.comparing(ResourceLocation::toString)))
                .forEach(entry->{
                    try {
                        var action=parse(entry.getKey(),entry.getValue().getAsJsonObject());
                        next.computeIfAbsent(action.item(),k->new ArrayList<>()).add(action);
                    } catch (RuntimeException invalid) {
                        AboveTheMemeMod.LOGGER.warn("Skipping concept action {} ({})",entry.getKey(),invalid.getMessage());
                    }
                });
        next.replaceAll((id,rows)->List.copyOf(rows));
        byItem=Map.copyOf(next);
    }

    static String describe(ResourceLocation item,CompoundTag fields,Map<Trigger,CompoundTag> notes,
                           Function<String,String> version) {
        var actions=byItem.get(item);
        if (actions==null) return "";
        List<String> lines=new ArrayList<>();
        for (var action:actions) if (action.matches(fields))
            lines.add(action.report(notes,version));
        return String.join("\n",lines);
    }

    private static String text(JsonObject obj,String key) {
        String value=GsonHelper.getAsString(obj,key);
        if (value.isBlank() || value.length()>160 || value.codePoints().anyMatch(Character::isISOControl)
                || value.contains("§")) throw new IllegalArgumentException(key);
        return value;
    }

    private static int count(JsonObject obj,String field) {
        if (!obj.has(field)) return -1;
        int value=obj.getAsJsonPrimitive(field).getAsBigDecimal().intValueExact();
        if (value<0) throw new IllegalArgumentException(field);
        return value;
    }

    private static ResourceLocation id(String value) {
        var parsed=ResourceLocation.tryParse(value);
        if (parsed==null || !value.contains(":")) throw new IllegalArgumentException("registry id");
        return parsed;
    }

    static Action parse(ResourceLocation name,JsonObject obj) {
        if (count(obj,"schema")!=1) throw new IllegalArgumentException("schema");
        var item=id(text(obj,"item"));
        var trigger=Trigger.valueOf(text(obj,"trigger").toUpperCase(Locale.ROOT));
        var variants=new TreeMap<String,String>();
        if (obj.has("variant")) {
            for (var field:obj.getAsJsonObject("variant").entrySet()) {
                if (!field.getValue().isJsonPrimitive()) throw new IllegalArgumentException("variant");
                variants.put(field.getKey(),field.getValue().getAsString());
            }
        }
        String hand=obj.has("hand") ? text(obj,"hand") : "";
        String face=obj.has("face") ? text(obj,"face") : "";
        if (!hand.isEmpty() && !hand.equals("main") && !hand.equals("off")) throw new IllegalArgumentException("hand");
        if (!face.isEmpty() && net.minecraft.core.Direction.byName(face)==null) throw new IllegalArgumentException("face");
        var requires=new ArrayList<String>();
        if (obj.has("requires")) for (var dep:obj.getAsJsonArray("requires")) {
            String required=dep.getAsString();
            if (!required.matches("[a-z0-9_]{1,64}")) throw new IllegalArgumentException("requires");
            requires.add(required);
        }
        return new Action(name,item,trigger,Map.copyOf(variants),List.copyOf(requires),
                obj.has("version") ? text(obj,"version") : "",hand,face,count(obj,"hold"),
                obj.has("output") ? id(text(obj,"output")).toString() : "",
                count(obj,"cooldown"),count(obj,"wear"),count(obj,"cost"));
    }

    record Action(ResourceLocation name,ResourceLocation item,Trigger trigger,Map<String,String> variants,
                  List<String> requires,String version,String hand,String face,int hold,String output,
                  int cooldown,int wear,int cost) {
        boolean matches(CompoundTag fields) {
            for (var field:variants.entrySet()) {
                var actual=fields.get(field.getKey());
                if (actual==null || !actual.getAsString().equals(field.getValue())) return false;
            }
            return true;
        }

        private boolean inputs(CompoundTag note) {
            return (hand.isEmpty() || note.getBoolean("Offhand")==hand.equals("off"))
                    && (face.isEmpty() || note.getString("Face").equals(face))
                    && (hold<0 || note.contains("Hold") && note.getInt("Hold")==hold);
        }

        private static void check(List<String> conflicts,List<String> unknown,CompoundTag note,
                                  String field,String label,int value) {
            if (value<0) return;
            if (!note.contains(field)) unknown.add(label);
            else if (note.getInt(field)!=value) conflicts.add(label+"实测 "+note.getInt(field));
        }

        String report(Map<Trigger,CompoundTag> notes,Function<String,String> versions) {
            var line=new StringBuilder("声明 · ").append(name).append(" · ").append(trigger.label);
            if (!hand.isEmpty()) line.append(hand.equals("off") ? " · 副手" : " · 主手");
            if (!face.isEmpty()) line.append(" · ").append(face);
            if (hold>=0) line.append(" · 按住 ").append(hold).append(" 刻");
            if (!output.isEmpty()) line.append(" → ").append(output);
            if (cooldown>=0) line.append(" · 冷却 ").append(cooldown).append(" 刻");
            if (wear>=0) line.append(" · 耐久 -").append(wear);
            if (cost>=0) line.append(" · 件数 -").append(cost);
            var missing=requires.stream().filter(mod->versions.apply(mod).isEmpty()).toList();
            if (!missing.isEmpty()) return line+" · 缺依赖 "+String.join("、",missing);
            String installed=versions.apply(item.getNamespace());
            if (!version.isEmpty() && !version.equals(installed))
                return line+" · 版本待复核 "+version+" → "+(installed.isEmpty() ? "未知" : installed);
            for (var sample:UseHistory.examples(notes.get(trigger))) {
                if (!inputs(sample)) continue;
                if (!installed.isEmpty() && !installed.equals(sample.getString("SourceVersion"))) continue;
                List<String> diff=new ArrayList<>(), unknown=new ArrayList<>();
                if (!output.isEmpty()) {
                    if (!sample.contains("Output")) unknown.add("结果");
                    else if (!output.equals(sample.getString("Output"))) diff.add("结果实测 "+sample.getString("Output"));
                }
                check(diff,unknown,sample,"Cooldown","冷却",cooldown);
                check(diff,unknown,sample,"Wear","耐久",wear);
                check(diff,unknown,sample,"Cost","件数",cost);
                if (!diff.isEmpty()) line.append(" · 声明差异 ").append(String.join("、",diff));
                if (!unknown.isEmpty()) line.append(" · 待确认 ").append(String.join("、",unknown));
                if (diff.isEmpty() && unknown.isEmpty()) line.append(" · 声明字段与实测相符");
                return line.toString();
            }
            return line+" · 此用法待实测";
        }
    }
}
