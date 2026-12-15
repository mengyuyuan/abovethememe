package com.abovethememe.core.conceptknife;

import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** The server validates the individual keys as usual. Only the preview is
 * folded so a long channel cannot displace the other traits in the menu. */
public final class WavePicker {
    private static final String PAGE="!waves";
    private String expanded;

    public static boolean cadence(TraitEntry row) {
        return row.kind()==KIND_RULE && row.keyId()!=null && row.keyId().startsWith(ToolRatings.EDIT);
    }

    public static String nextMode(TraitEntry row) {
        String key=row.keyId();
        return key.endsWith("/0") ? "整轮" : key.endsWith("/1") ? "截留" : "还原";
    }

    public static boolean page(TraitEntry row) {
        String key=row.keyId();
        return row.kind()==KIND_RULE && key!=null && key.startsWith(ToolRatings.PREFIX+"hold_")
                && key.contains(PAGE);
    }

    static void fold(List<TraitEntry> entries) {
        var groups=new LinkedHashMap<String,List<TraitEntry>>();
        entries.removeIf(row->{
            String key=row.keyId();
            if (row.kind()!=KIND_RULE || key==null || !key.startsWith(ToolRatings.PREFIX+"hold_")
                    || !key.contains("@held") || HeldWaves.tick(key)<0) return false;
            groups.computeIfAbsent(key.substring(0,key.lastIndexOf('!')),k->new ArrayList<>()).add(row);
            return true;
        });
        groups.forEach((key,children)->{
            children.sort(java.util.Comparator.comparingInt(e->HeldWaves.tick(e.keyId())));
            int start=0;
            while (start<children.size()) {
                var row=children.get(start);
                String action=row.title().substring(row.title().indexOf("刻 · ")+4);
                StringBuilder text=new StringBuilder();
                int end=start;
                while (end<children.size()) {
                    var child=children.get(end);
                    var number=HeldWaves.tick(child.keyId())+(child.severed() ? "×" : "");
                    if (text.length()+number.length()>204) break;
                    if (!text.isEmpty()) text.append("、");
                    text.append(number);
                    end++;
                }
                int from=HeldWaves.tick(row.keyId());
                int to=HeldWaves.tick(children.get(end-1).keyId());
                entries.add(new TraitEntry(KIND_RULE,0,key+PAGE+from,
                        (PulseRuns.process(key) ? "[余波] " : "[单波] ")+from+"–"+to+" 刻 · "+action,
                        (PulseRuns.process(key) ? "选本轮尚未发出的一波，保留倒计时。" : "可选时刻，× 表示已切走。")
                                +"\n"+text,false,row.sourceItem()));
                start=end;
            }
        });
    }

    public String caption(TraitEntry entry) { return entry.keyId().equals(expanded) ? "收起" : "选波"; }

    public boolean toggle(TraitEntry row) {
        if (!page(row)) return false;
        expanded=row.keyId().equals(expanded) ? null : row.keyId();
        return true;
    }

    // Insert only after filtering and sorting, immediately below the chosen row.
    public void expand(List<TraitEntry> rows) {
        if (expanded==null) return;
        for (int i=0;i<rows.size();i++) {
            var page=rows.get(i);
            if (!expanded.equals(page.keyId())) continue;
            String key=expanded.substring(0,expanded.lastIndexOf(PAGE));
            String action=page.title().substring(page.title().indexOf("刻 · ")+4);
            var items=new ArrayList<TraitEntry>();
            String detail=page.detail();
            for (var value:detail.substring(detail.indexOf('\n')+1).split("、")) {
                boolean removed=value.endsWith("×");
                String tick=removed ? value.substring(0,value.length()-1) : value;
                if (tick.isEmpty() || !tick.chars().allMatch(Character::isDigit)) continue;
                items.add(new TraitEntry(KIND_RULE,0,key+"!"+tick,
                        (PulseRuns.process(key) ? "[余波] 第 " : "[单波] 第 ")+tick+" 刻 · "+action,
                        PulseRuns.process(key) ? "只取本轮的这一波，接手后按剩余时间发动一次。"
                                : "只取这一波，贴给新载体后立即发动一次。",removed,page.sourceItem()));
            }
            rows.addAll(i+1,items);
            return;
        }
    }
}
